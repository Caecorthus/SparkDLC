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
 * Stable CCA contract {@code sparkdlc:health_mode}: the server-wide switch of the body-health system, on by default
 * (since 2026-12-05; it was off before). Saved with the scoreboard (key {@code Enabled}, with {@code Version} 1 beside
 * it; a missing key reads as on) and synced to every client, so both sides answer {@link #isEnabled(World)} the
 * same way. A client's copy starts off and follows the server from the first sync, so a server without the mod
 * never shows the system. A save from before the new default (no {@code Version}) also loads as on, whatever it held:
 * the owner chose to turn the system on in every existing world once; from the next save on the value is kept. Changed
 * by {@code /sparkdlc:healthMode on|off}. The switch only says whether the system is shown and, later, applied; it
 * never clears {@link BodyHealthComponent} values.
 * 稳定 CCA 契约 {@code sparkdlc:health_mode}：部位血量系统的全服开关，默认开启（自 2026-12-05 起；此前默认关闭）。
 * 随计分板保存（键 {@code Enabled}，旁边带 {@code Version} 1；缺失的键按开启读取）并同步给所有客户端，因此两端对
 * {@link #isEnabled(World)} 的回答一致。客户端副本初始为关闭，自首次同步起跟随服务端，因此未装本模组的服务器
 * 永不显示该系统。新默认值之前的存档（没有 {@code Version}）无论保存了什么也按开启读取：所有者选择在每个现有世界中
 * 统一开启一次该系统；自下一次保存起保留其值。由 {@code /sparkdlc:healthMode on|off} 修改。开关只决定该系统是否
 * 显示以及日后是否生效；它从不清除 {@link BodyHealthComponent} 的数值。
 */
public final class HealthModeComponent implements AutoSyncedComponent {
    public static final ComponentKey<HealthModeComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("health_mode"),
            HealthModeComponent.class
    );

    private static final String ENABLED_KEY = "Enabled";
    /**
     * Save format marker: 1 since health mode became on by default (2026-12-05). A save without it predates that and
     * its {@code Enabled} is not read.
     * 存档格式标记：自血量模式默认开启起（2026-12-05）为 1。没有它的存档早于该变更，其 {@code Enabled} 不被读取。
     */
    private static final String VERSION_KEY = "Version";
    private static final int VERSION = 1;

    /** Server default when nothing is saved. / 未保存任何值时的服务端默认值。 */
    private static final boolean DEFAULT_ENABLED = true;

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
