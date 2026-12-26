package dev.caecorthus.sparkdlc.role.killer.timestealer;

import dev.caecorthus.sparkdlc.SparkDLC;
import java.util.UUID;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * Victim-owned, server-only Time Theft curse ({@code sparkdlc:time_theft}), modelled on the Black Raven mark. The
 * stage is derived from absolute world ticks and the server counter alone decides the death. The only thing synced is
 * one boolean, "you cast this curse", and only to the caster (owner 2026-12-14, "窃时现在会高亮被窃时的玩家": the
 * caster sees the victim through walls while the curse runs, {@code TimeTheftClientHighlight}); the victim and every
 * other client receive nothing, so the victim still only perceives vanilla Slowness and private chimes. A caster's
 * client is told at the start, on starting to track the victim (CCA's own tracking sync), and once more with
 * {@code false} when the curse ends, whatever ends it. Frozen NBT keys: {@code Stealer} (absent = not stolen),
 * {@code Match}, {@code StolenAt}, {@code Stage} (0-4).
 * 由受害者持有的窃时诅咒（{@code sparkdlc:time_theft}），参照黑羽鸦标记。阶段由绝对世界 tick 推算，死亡只由服务端计数
 * 决定。唯一同步的是一个布尔值“这道诅咒是你施下的”，且只发给施咒者（所有者 2026-12-14，“窃时现在会高亮被窃时的玩家”：
 * 诅咒进行期间施咒者能隔墙看到受害者，{@code TimeTheftClientHighlight}）；受害者与其他客户端收不到任何数据，因此受害者
 * 仍只感知原版缓慢与私有钟声。施咒者的客户端在诅咒开始时、开始追踪受害者时（CCA 自带的追踪同步）得到通知，诅咒结束时
 * （无论因何结束）再收到一次 {@code false}。冻结的 NBT 键：{@code Stealer}（缺省表示未被窃）、{@code Match}、
 * {@code StolenAt}、{@code Stage}（0-4）。
 */
public final class TimeTheftPlayerComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<TimeTheftPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("time_theft"),
            TimeTheftPlayerComponent.class
    );
    private static final int MAX_STORED_STAGE = TimeStealerRules.LETHAL_STAGE - 1;

    private final PlayerEntity player;
    private @Nullable UUID stealerUuid;
    private @Nullable UUID matchId;
    /** Server world time of the theft. / 被窃时的服务端世界时间。 */
    private long stolenAt;
    /** Last applied non-lethal stage (0-4). / 最近已施加的非致死阶段（0-4）。 */
    private int stage;
    /**
     * Whether the last applied stage established the curse's own Slowness node ({@code TimeTheftSlowness.apply}).
     * Deliberately not persisted (the NBT keys stay frozen): after a reload it is false, so the removal conservatively
     * leaves a bounded curse node to expire rather than risk a foreign one.
     * 最近施加的阶段是否确立了诅咒自己的缓慢节点（{@code TimeTheftSlowness.apply}）。刻意不持久化（NBT 键保持冻结）：
     * 重新加载后为 false，移除时保守地任有界的诅咒节点自然到期，而不冒险删除外来节点。
     */
    private boolean slownessOwned;
    /**
     * Client only: the local player cast the curse on this player. Volatile because the instinct highlight that reads
     * it may run off the render thread (Entity Culling).
     * 仅客户端：本地玩家对该玩家施下了诅咒。设为 volatile，因为读取它的本能高亮可能不在渲染线程上运行（Entity Culling）。
     */
    private volatile boolean castByViewer;

    public TimeTheftPlayerComponent(PlayerEntity player) {
        this.player = player;
    }

    public boolean isStolen() {
        return stealerUuid != null;
    }

    public @Nullable UUID stealer() {
        return stealerUuid;
    }

    public @Nullable UUID matchId() {
        return matchId;
    }

    public long stolenAt() {
        return stolenAt;
    }

    public int stage() {
        return stage;
    }

    public boolean slownessOwned() {
        return slownessOwned;
    }

    /** Client: the local player cast the running curse on this player. / 客户端：本地玩家对该玩家施下了进行中的诅咒。 */
    public boolean castByViewer() {
        return castByViewer;
    }

    public void setSlownessOwned(boolean owned) {
        slownessOwned = owned;
    }

    /** Server: starts a curse; refuses an already stolen victim (no re-steal). / 服务端：开始诅咒；已被窃者拒绝（不可重复窃取）。 */
    public boolean start(UUID stealer, @Nullable UUID match, long stolenAtTick) {
        if (isStolen() || stealer == null) {
            return false;
        }
        stealerUuid = stealer;
        matchId = match;
        stolenAt = Math.max(0L, stolenAtTick);
        stage = 0;
        slownessOwned = false;
        if (player instanceof ServerPlayerEntity) {
            KEY.sync(player);
        }
        return true;
    }

    public void setStage(int appliedStage) {
        stage = Math.clamp(appliedStage, 0, MAX_STORED_STAGE);
    }

    public boolean clear() {
        boolean changed = stealerUuid != null || matchId != null || stolenAt != 0L || stage != 0;
        UUID formerStealer = stealerUuid;
        stealerUuid = null;
        matchId = null;
        stolenAt = 0L;
        stage = 0;
        slownessOwned = false;
        if (formerStealer != null && player instanceof ServerPlayerEntity) {
            // shouldSyncWith no longer names the caster, so he is named here and told "false".
            // shouldSyncWith 已不再指向施咒者，因此在这里点名他并告知 false。
            KEY.sync(player, this, recipient -> formerStealer.equals(recipient.getUuid()));
        }
        return changed;
    }

    /** Only the caster of the running curse. / 只发给进行中诅咒的施咒者。 */
    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        return stealerUuid != null && stealerUuid.equals(recipient.getUuid());
    }

    /** One boolean: whether {@code recipient} cast the running curse. / 一个布尔值：{@code recipient} 是否施下了进行中的诅咒。 */
    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeBoolean(stealerUuid != null && stealerUuid.equals(recipient.getUuid()));
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        castByViewer = buf.readBoolean();
    }

    @Override
    public void serverTick() {
        if (!isStolen()) {
            return;
        }
        if (player instanceof ServerPlayerEntity serverPlayer) {
            TimeTheftRuntime.tick(serverPlayer, this);
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (stealerUuid != null) {
            tag.putUuid("Stealer", stealerUuid);
        }
        if (matchId != null) {
            tag.putUuid("Match", matchId);
        }
        tag.putLong("StolenAt", stolenAt);
        tag.putInt("Stage", stage);
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        UUID restoredStealer = tag.containsUuid("Stealer") ? tag.getUuid("Stealer") : null;
        if (stealerUuid != null && !stealerUuid.equals(restoredStealer)) {
            // The rewind's normal sync cannot reach the former caster to turn off the highlight.
            // 回溯后的常规同步无法通知原施咒者关闭高亮。
            clear();
        }
        stealerUuid = restoredStealer;
        matchId = tag.containsUuid("Match") ? tag.getUuid("Match") : null;
        stolenAt = Math.max(0L, tag.getLong("StolenAt"));
        stage = Math.clamp(tag.getInt("Stage"), 0, MAX_STORED_STAGE);
    }
}
