package dev.caecorthus.sparkdlc.role.civilian.priest;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.CommonTickingComponent;

/**
 * Stable CCA contract {@code sparkdlc:priest_player} (NEVER_COPY), StarRailExpress's {@code PriestRoleData}: what one
 * Priest carries besides the role.
 * <ul>
 * <li>{@code lyricIndex}: the chant lines typed so far, 0..{@link PriestLyrics#COUNT}; server-written, synced to the
 * owner only.</li>
 * <li>{@code autoSprint}: StarRailExpress's "run by itself while the chant screen is open" flag; server-written,
 * synced to the owner only. As in StarRailExpress nothing raises it (its chant screen stops the player instead), so it
 * is false in play; it is carried because the speed and the client's auto-run read it.</li>
 * <li>{@code sprintTicks}: the speed ramp 0..{@link PriestMobility#SPEED_RAMP_TICKS}, never synced: each side counts
 * its own in {@link #tick} (the owning client from its input, so its speed needs no round trip; the server from the
 * position it accepted), which is what StarRailExpress's client and server ticks do.</li>
 * </ul>
 * Nothing is saved: a Priest who leaves ends the sequence. Role assignment and Wathe's {@code ResetPlayer} clear it.
 * 稳定 CCA 契约 {@code sparkdlc:priest_player}（NEVER_COPY），即 StarRailExpress 的 {@code PriestRoleData}：一名神父在职业之外
 * 携带的状态。
 * <ul>
 * <li>{@code lyricIndex}：已打出的咏诵句数 0..{@link PriestLyrics#COUNT}；由服务端写入，只同步给本人。</li>
 * <li>{@code autoSprint}：StarRailExpress 的“咏诵界面打开时自动奔跑”标记；由服务端写入，只同步给本人。与 StarRailExpress 一样
 * 没有任何代码把它置为真（它的咏诵界面反而让玩家停下），因此游戏中它为假；保留它是因为移速与客户端的自动奔跑会读取它。</li>
 * <li>{@code sprintTicks}：加速累计 0..{@link PriestMobility#SPEED_RAMP_TICKS}，从不同步：两端各自在 {@link #tick} 中计数
 * （本人客户端依据自己的输入，因此其移速无需往返；服务端依据它接受的位置），与 StarRailExpress 的客户端、服务端 tick 做法相同。</li>
 * </ul>
 * 不存盘：神父离开即结束流程。身份分配与 Wathe 的 {@code ResetPlayer} 会清空它。
 */
public final class PriestComponent implements AutoSyncedComponent, CommonTickingComponent {
    public static final ComponentKey<PriestComponent> KEY = ComponentRegistry.getOrCreate(
            PriestRules.ROLE_ID.withSuffixedPath("_player"), PriestComponent.class);
    /** A position change below this (squared, horizontal) is standing still. / 水平位置变化（平方）低于此值视为静止。 */
    private static final double MOVED_SQUARED_EPSILON = 1.0E-6D;

    private final PlayerEntity player;
    private int lyricIndex;
    private boolean autoSprint;
    private int sprintTicks;
    /** Server only: where the player stood at the last tick. / 仅服务端：上一 tick 玩家所在位置。 */
    private double lastX = Double.NaN;
    private double lastZ = Double.NaN;

    public PriestComponent(PlayerEntity player) {
        this.player = player;
    }

    public int lyricIndex() {
        return lyricIndex;
    }

    public boolean autoSprint() {
        return autoSprint;
    }

    /** This side's speed ramp, in ticks. / 本端的加速累计（tick）。 */
    public int sprintTicks() {
        return sprintTicks;
    }

    /** Server only: sets the typed-line count and syncs a change. / 仅服务端：设置已打出的句数，有变化时同步。 */
    public void setLyricIndex(int index) {
        int next = Math.clamp(index, 0, PriestLyrics.COUNT);
        if (next != lyricIndex) {
            lyricIndex = next;
            sync();
        }
    }

    /** Server only: sets the auto-run flag and syncs a change. / 仅服务端：设置自动奔跑标记，有变化时同步。 */
    public void setAutoSprint(boolean value) {
        if (value != autoSprint) {
            autoSprint = value;
            sync();
        }
    }

    /** Server only: back to nothing (role assignment, reset, the end of a sequence). / 仅服务端：清空。 */
    public void clear() {
        sprintTicks = 0;
        lastX = Double.NaN;
        lastZ = Double.NaN;
        if (lyricIndex != 0 || autoSprint) {
            lyricIndex = 0;
            autoSprint = false;
            sync();
        }
    }

    /**
     * Both sides, every player tick: the ramp of a mobile Priest (StarRailExpress {@code tickMobility} /
     * {@code clientTick}). Anyone else, and a Priest the sequence holds still, keeps none. A client counts only for its
     * own player.
     * 两端、每个玩家 tick：可行动神父的加速累计（StarRailExpress {@code tickMobility} / {@code clientTick}）。其他任何人、以及被
     * 流程定住的神父都不累计。客户端只为自己的玩家计数。
     */
    @Override
    public void tick() {
        boolean client = player.getWorld().isClient();
        if (client && !player.isMainPlayer()) {
            return;
        }
        if (!PriestMobility.isMobile(player)) {
            sprintTicks = 0;
            lastX = Double.NaN;
            lastZ = Double.NaN;
            return;
        }
        if (PriestHeavenView.holdsStill(player)) {
            return;
        }
        if (autoSprint) {
            player.setSprinting(true);
        }
        boolean moving = autoSprint || PriestMobility.showsMovement(player);
        if (!client) {
            double x = player.getX();
            double z = player.getZ();
            if (!Double.isNaN(lastX)) {
                double dx = x - lastX;
                double dz = z - lastZ;
                moving |= dx * dx + dz * dz > MOVED_SQUARED_EPSILON;
            }
            lastX = x;
            lastZ = z;
        }
        sprintTicks = PriestMobility.nextSprintTicks(sprintTicks, moving);
    }

    private void sync() {
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return recipient == player;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeVarInt(lyricIndex);
        buf.writeBoolean(autoSprint);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        lyricIndex = Math.clamp(buf.readVarInt(), 0, PriestLyrics.COUNT);
        autoSprint = buf.readBoolean();
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Never saved; see the class comment. / 从不存盘；见类注释。
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        // Never saved; see the class comment. / 从不存盘；见类注释。
    }
}
