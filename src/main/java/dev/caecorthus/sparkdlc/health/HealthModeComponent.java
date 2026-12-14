package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:health_mode}: the server-wide switch of the body-health system, off by default
 * (since 2026-12-07; it was on by default from 2026-12-05 to 2026-12-07, off before). Saved with the scoreboard (key
 * {@code Enabled}, with {@code Version} 2 beside it; a missing key reads as off) and synced to every client, so both
 * sides answer {@link #isEnabled(World)} the same way. A client's copy starts off and follows the server from the
 * first sync. A save below {@code Version} 2 (none, or the 1 written while the default was on) loads as off whatever
 * it held: the owner chose to turn the system off in every existing world once, as it had been turned on once on
 * 2026-12-05; from a Version 2 save on the value is kept, so a later {@code on} survives a restart. Changed by
 * {@code /sparkdlc healthMode on|off}. The switch only says whether the system is shown and, later, applied; it never
 * clears {@link BodyHealthComponent} values.
 * <p>
 * A round that needs the system on a server that has it off turns the switch on for itself
 * ({@link #requireForRound()}) and owes turning it back off ({@link #releaseFromRound()}). That debt is kept here,
 * beside the switch (key {@code ForcedByRound}, written only when true, a missing key reads as false; server only,
 * never synced), because the switch outlives every world a round is played in: after a crash, or when the world of the
 * round is thrown away, the saved switch still says that a round turned it on, and whoever finds no such round any
 * more turns it off. The debt implies the switch is on. {@link #setEnabled} is the explicit setting (the command, and a
 * mode that keeps its own account, as the team fight does) and forgets the debt: an explicit choice is the server's
 * own and no round undoes it.
 * 稳定 CCA 契约 {@code sparkdlc:health_mode}：部位血量系统的全服开关，默认关闭（自 2026-12-07 起；2026-12-05 至
 * 2026-12-07 默认开启，此前默认关闭）。随计分板保存（键 {@code Enabled}，旁边带 {@code Version} 2；缺失的键按关闭读取）
 * 并同步给所有客户端，因此两端对 {@link #isEnabled(World)} 的回答一致。客户端副本初始为关闭，自首次同步起跟随服务端。
 * {@code Version} 低于 2 的存档（没有该键，或默认开启期间写下的 1）无论保存了什么都按关闭读取：所有者选择在每个现有世界中
 * 统一关闭一次该系统，正如 2026-12-05 曾统一开启一次；自 {@code Version} 2 的存档起保留其值，因此之后的 {@code on}
 * 在重启后依然有效。由 {@code /sparkdlc healthMode on|off} 修改。开关只决定该系统是否显示以及日后是否生效；它从不清除
 * {@link BodyHealthComponent} 的数值。
 * <p>
 * 需要该系统的对局在开关关闭的服务器上会为自己打开开关（{@link #requireForRound()}），并欠下把它关回去的一笔账
 * （{@link #releaseFromRound()}）。这笔账就记在这里、开关旁边（键 {@code ForcedByRound}，仅在为 true 时写入，缺失的键按 false
 * 读取；仅服务端，从不同步），因为开关比对局所在的任何世界都活得久：崩溃之后，或对局所在的世界被丢弃之后，已保存的开关仍然写明
 * 它是由某一局打开的，谁发现这样的对局已不存在，谁就把它关掉。有这笔账就意味着开关是开着的。{@link #setEnabled} 是明确的设定
 * （命令，以及像团队战那样自行记账的模式），它会忘掉这笔账：明确的选择属于服务器自己，不会被任何对局撤销。
 */
public final class HealthModeComponent implements AutoSyncedComponent {
    public static final ComponentKey<HealthModeComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("health_mode"),
            HealthModeComponent.class
    );

    private static final String ENABLED_KEY = "Enabled";
    /**
     * Save format marker: 2 since health mode went back to off by default (2026-12-07); 1 was written while it was on
     * by default (2026-12-05 to 2026-12-07). The {@code Enabled} of a save below 2 is not read: it loads as the default.
     * 存档格式标记：自血量模式恢复默认关闭起（2026-12-07）为 2；1 写于默认开启期间（2026-12-05 至 2026-12-07）。
     * 低于 2 的存档不读取其 {@code Enabled}，按默认值载入。
     */
    private static final String VERSION_KEY = "Version";
    private static final int VERSION = 2;
    /**
     * Written only when true: a round turned the switch on and owes turning it off (see the class note).
     * 仅在为 true 时写入：开关由某一局打开，该局欠着把它关掉（见类说明）。
     */
    private static final String FORCED_BY_ROUND_KEY = "ForcedByRound";

    /**
     * Server default: a fresh server, a save without the key, a save below {@link #VERSION}.
     * 服务端默认值：全新服务端、没有该键的存档、低于 {@link #VERSION} 的存档。
     */
    private static final boolean DEFAULT_ENABLED = false;

    private final Scoreboard scoreboard;
    private boolean enabled;
    // Server only, saved, never synced; true only while the switch is on. / 仅服务端，存盘，从不同步；只有开关开着时才可能为 true。
    private boolean forcedByRound;

    public HealthModeComponent(Scoreboard scoreboard, @Nullable MinecraftServer server) {
        this.scoreboard = scoreboard;
        // Only a server scoreboard takes the default; a client's copy waits for the sync.
        // 只有服务端计分板采用默认值；客户端副本等待同步。
        this.enabled = server != null && DEFAULT_ENABLED;
    }

    /**
     * Side-agnostic: whether the body-health system is on, read from the scoreboard of {@code world}. A client
     * answers from its synced copy, which is off until the first sync arrives.
     * 两端通用：部位血量系统是否开启，读自 {@code world} 的计分板。客户端依据同步副本作答，首次同步到达前视为关闭。
     */
    public static boolean isEnabled(World world) {
        return KEY.get(world.getScoreboard()).isEnabled();
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Server only: the explicit setting. Stores the switch, syncs a change, and forgets a round's debt
     * ({@link #isForcedByRound()}): after it the switch is as the caller set it and no round turns it off (a running
     * round that needs it simply requires it again).
     * 仅服务端：明确的设定。保存开关，有变化时同步，并忘掉对局欠下的账（{@link #isForcedByRound()}）：此后开关就是调用方设定的
     * 样子，不会再被任何对局关掉（仍需要它的进行中对局会重新要求开启）。
     */
    public void setEnabled(boolean enabled) {
        this.forcedByRound = false;
        if (enabled != this.enabled) {
            this.enabled = enabled;
            KEY.sync(scoreboard);
        }
    }

    /**
     * Server only: whether a round turned the switch on and still owes turning it off.
     * 仅服务端：开关是否由某一局打开，且该局仍欠着把它关掉。
     */
    public boolean isForcedByRound() {
        return forcedByRound;
    }

    /**
     * Server only: a round needs the system. A switch that is off is turned on and the round owes turning it off; a
     * switch that is on already is left as it is, with whatever debt it had.
     * 仅服务端：某一局需要该系统。关着的开关会被打开，并由对局欠下关掉它的账；本就开着的开关保持原样，原有的账也不变。
     */
    public void requireForRound() {
        if (!enabled) {
            enabled = true;
            forcedByRound = true;
            KEY.sync(scoreboard);
        }
    }

    /**
     * Server only: pays a round's debt: the switch a round turned on is turned off. Nothing happens when no round
     * owes it, so a switch the server itself has on stays on.
     * 仅服务端：归还对局欠下的账：由对局打开的开关被关掉。没有对局欠账时什么也不做，因此服务器自己开着的开关保持开启。
     */
    public void releaseFromRound() {
        if (forcedByRound) {
            forcedByRound = false;
            if (enabled) {
                enabled = false;
                KEY.sync(scoreboard);
            }
        }
    }

    /**
     * Server only: drops a round's debt and leaves the switch on, for a round that hands the debt to another keeper
     * of its own account (the Rain-Prayer Village to a team fight still running).
     * 仅服务端：丢掉对局欠下的账而让开关保持开启，供把这笔账转交给另一个自行记账者的对局使用（祈雨村转交给仍在进行的团队战）。
     */
    public void forgetRoundDebt() {
        forcedByRound = false;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeBoolean(enabled);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        this.enabled = buf.readBoolean();
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        boolean current = tag.getInt(VERSION_KEY) >= VERSION;
        this.enabled = current && tag.contains(ENABLED_KEY, NbtElement.NUMBER_TYPE)
                ? tag.getBoolean(ENABLED_KEY)
                : DEFAULT_ENABLED;
        // Only a switch that is on can be owed. / 只有开着的开关才可能被欠着。
        this.forcedByRound = this.enabled && tag.getBoolean(FORCED_BY_ROUND_KEY);
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        tag.putBoolean(ENABLED_KEY, enabled);
        tag.putInt(VERSION_KEY, VERSION);
        if (forcedByRound) {
            tag.putBoolean(FORCED_BY_ROUND_KEY, true);
        }
    }
}
