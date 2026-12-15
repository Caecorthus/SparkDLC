package dev.caecorthus.sparkdlc.component;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyMapResetRules;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Server-wide progress of the lobby map reset, synced so clients can draw it and hold Wathe's auto-start countdown.
 * Runtime state only: a reset never survives a restart, so nothing is saved.
 * 全服大厅地图重置的进度，同步给客户端用于绘制进度并让 Wathe 自动开局倒计时停住。
 * 仅运行时状态：重置不会跨越重启，因此不持久化。
 */
public final class LobbyMapResetComponent implements AutoSyncedComponent {
    public static final ComponentKey<LobbyMapResetComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("map_reset"),
            LobbyMapResetComponent.class
    );

    private final Scoreboard scoreboard;
    private int progress = LobbyMapResetRules.INACTIVE;
    private long loadDurationMillis = -1;
    private boolean autoStartHeld;
    private int autoStartPlayers;

    public LobbyMapResetComponent(Scoreboard scoreboard) {
        this.scoreboard = scoreboard;
    }

    public LobbyMapResetComponent(Scoreboard scoreboard, @Nullable MinecraftServer server) {
        this(scoreboard);
    }

    /** -1 none, 0-99 resetting, 100 just completed. / -1 无，0-99 重置中，100 刚完成。 */
    public int getProgress() {
        return progress;
    }

    /** Actual native map preparation time; -1 until a measured load has completed. */
    public long getLoadDurationMillis() {
        return loadDurationMillis;
    }

    public boolean isResetting() {
        return LobbyMapResetRules.isResetting(progress);
    }

    /**
     * Whether the server parks the lobby's auto-start countdown at its start value (no selected map that can host a
     * round, a round running, no ready area). Clients tick their own copy of the countdown and park it on this.
     * 服务端是否把大厅的自动开局倒计时停在起始值（没有可开局的选中地图、对局进行中、没有准备区）。客户端自行 tick
     * 倒计时副本，并据此停住它。
     */
    public boolean isAutoStartHeld() {
        return autoStartHeld;
    }

    public void setAutoStartHeld(boolean held) {
        if (held != autoStartHeld) {
            autoStartHeld = held;
            KEY.sync(scoreboard);
        }
    }

    /**
     * The players the lobby's automatic start waits for, set by the lobby rules; 0 keeps the game mode's own
     * threshold. Synced so the countdown and its "starts at N players" line agree on both sides.
     * 大厅自动开始等待的人数，由大厅规则设置；0 表示沿用游戏模式自身门槛。同步给客户端，使倒计时与“达到 N 人开始”提示两端一致。
     */
    public int getAutoStartPlayers() {
        return autoStartPlayers;
    }

    /**
     * The players the countdown and its HUD line wait for. Never below {@code modeMinimum}, the game mode's own
     * count: a start with fewer is refused ({@code SlimeMaps.interceptStart}), so a lower threshold would count down
     * to a refusal again and again. / 倒计时及其 HUD 提示等待的人数。绝不低于游戏模式自身的人数 {@code modeMinimum}：
     * 人数更少的开局会被拒绝（{@code SlimeMaps.interceptStart}），更低的门槛只会让倒计时一次次数到被拒绝。
     */
    public int autoStartThreshold(int modeMinimum) {
        return Math.max(autoStartPlayers, modeMinimum);
    }

    public void setAutoStartPlayers(int players) {
        int value = Math.max(0, players);
        if (value != autoStartPlayers) {
            autoStartPlayers = value;
            KEY.sync(scoreboard);
        }
    }

    public void setProgress(int progress) {
        setProgress(progress, -1);
    }

    public void setProgress(int progress, long loadDurationMillis) {
        int clamped = Math.max(LobbyMapResetRules.INACTIVE, Math.min(LobbyMapResetRules.COMPLETE, progress));
        long measured = Math.max(-1, loadDurationMillis);
        if (clamped != this.progress || measured != this.loadDurationMillis) {
            this.progress = clamped;
            this.loadDurationMillis = measured;
            KEY.sync(scoreboard);
        }
    }

    /**
     * Optional on clients, like the anti-fast-round component: the server enforces everything on its own.
     * 与防速通组件一样对客户端可选：所有限制都由服务端独立执行。
     */
    @Override
    public boolean isRequiredOnClient() {
        return false;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(progress + 1);
        buf.writeVarLong(loadDurationMillis + 1);
        buf.writeBoolean(autoStartHeld);
        buf.writeVarInt(autoStartPlayers);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        this.progress = Math.max(
                LobbyMapResetRules.INACTIVE,
                Math.min(LobbyMapResetRules.COMPLETE, buf.readVarInt() - 1)
        );
        loadDurationMillis = buf.isReadable() ? Math.max(-1, buf.readVarLong() - 1) : -1;
        // Appended field: a packet from a server without it simply ends here. / 追加字段：没有它的服务端发来的包到此为止。
        autoStartHeld = buf.isReadable() && buf.readBoolean();
        autoStartPlayers = buf.isReadable() ? Math.max(0, buf.readVarInt()) : 0;
    }

    @Override
    public void readFromNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }

    @Override
    public void writeToNbt(NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
