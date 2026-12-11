package dev.caecorthus.sparkdlc.role.civilian.maidsakuya;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

/**
 * Stable CCA contract {@code sparkdlc:maid_sakuya_player} (NEVER_COPY): the absolute world tick at which the Maid
 * Sakuya's time stop is ready again, synced only to its owner (whose HUD counts it down against the client world clock;
 * the client never predicts it). NBT keeps it across a mid-round relog and a server restart; role assignment and
 * Wathe's {@code ResetPlayer} clear it. The forced-cooldown store {@code sparkdlc:maid_sakuya_time_stop} only ever
 * raises it. The time stop itself is the core's state ({@code timestop.api.TimeStops}), never kept here.
 * 稳定 CCA 契约 {@code sparkdlc:maid_sakuya_player}（NEVER_COPY）：女仆长咲夜时停再次就绪的绝对世界刻，只同步给本人（本人 HUD
 * 依据客户端世界时钟倒数；客户端从不预测）。NBT 使其在局中重新登录与服务器重启后保留；身份分配与 Wathe 的 {@code ResetPlayer}
 * 会清空它。强制冷却存储 {@code sparkdlc:maid_sakuya_time_stop} 只会把它推后。时停本身是核心的状态
 * （{@code timestop.api.TimeStops}），从不保存在这里。
 */
public final class MaidSakuyaComponent implements AutoSyncedComponent {
    public static final ComponentKey<MaidSakuyaComponent> KEY = ComponentRegistry.getOrCreate(
            MaidSakuyaRules.ROLE_ID.withSuffixedPath("_player"), MaidSakuyaComponent.class);
    static final String TIME_STOP_READY_TICK = "TimeStopReadyTick";

    private final PlayerEntity player;
    private long timeStopReadyTick;

    public MaidSakuyaComponent(PlayerEntity player) {
        this.player = player;
    }

    public long timeStopReadyTick() {
        return timeStopReadyTick;
    }

    /** Ticks until the time stop is ready at world time {@code now}; 0 when ready. / 在世界时间 now 时距时停就绪的刻数，就绪为 0。 */
    public int timeStopCooldownRemaining(long now) {
        return (int) Math.clamp(timeStopReadyTick - now, 0L, Integer.MAX_VALUE);
    }

    /** Server only: moves the ready tick and syncs a change. / 仅服务端：设置就绪刻，有变化时同步。 */
    public void setTimeStopReadyTick(long tick) {
        long next = Math.max(0L, tick);
        if (next != timeStopReadyTick) {
            timeStopReadyTick = next;
            sync();
        }
    }

    /** Server only: a fresh round, ready. / 仅服务端：新的一局，就绪。 */
    public void clear() {
        setTimeStopReadyTick(0L);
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
        buf.writeVarLong(timeStopReadyTick);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        timeStopReadyTick = Math.max(0L, buf.readVarLong());
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        timeStopReadyTick = Math.max(0L, tag.getLong(TIME_STOP_READY_TICK));
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (timeStopReadyTick > 0L) {
            tag.putLong(TIME_STOP_READY_TICK, timeStopReadyTick);
        }
    }
}
