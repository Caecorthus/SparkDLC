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
 * 稳定 CCA 契约 {@code sparkdlc:health_mode}：部位血量系统的全服开关，默认关闭（自 2026-12-07 起；2026-12-05 至
 * 2026-12-07 默认开启，此前默认关闭）。随计分板保存（键 {@code Enabled}，旁边带 {@code Version} 2；缺失的键按关闭读取）
 * 并同步给所有客户端，因此两端对 {@link #isEnabled(World)} 的回答一致。客户端副本初始为关闭，自首次同步起跟随服务端。
 * {@code Version} 低于 2 的存档（没有该键，或默认开启期间写下的 1）无论保存了什么都按关闭读取：所有者选择在每个现有世界中
 * 统一关闭一次该系统，正如 2026-12-05 曾统一开启一次；自 {@code Version} 2 的存档起保留其值，因此之后的 {@code on}
 * 在重启后依然有效。由 {@code /sparkdlc healthMode on|off} 修改。开关只决定该系统是否显示以及日后是否生效；它从不清除
 * {@link BodyHealthComponent} 的数值。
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
     * Server default: a fresh server, a save without the key, a save below {@link #VERSION}.
     * 服务端默认值：全新服务端、没有该键的存档、低于 {@link #VERSION} 的存档。
     */
    private static final boolean DEFAULT_ENABLED = false;

    private final Scoreboard scoreboard;
    private boolean enabled;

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

    /** Server only: stores the switch and syncs a change. / 仅服务端：保存开关，有变化时同步。 */
    public void setEnabled(boolean enabled) {
        if (enabled != this.enabled) {
            this.enabled = enabled;
            KEY.sync(scoreboard);
        }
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
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        tag.putBoolean(ENABLED_KEY, enabled);
        tag.putInt(VERSION_KEY, VERSION);
    }
}
