package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;

import java.util.UUID;

/**
 * Round-scoped Fiend Moment ({@code sparkdlc:fiend_moment}), synced to every player. Server authority: only the
 * server starts or clears the moment and decides completion from its absolute deadline. The packet carries only a
 * presence flag, the Fiend UUID, the remaining ticks and the remaining Dash cooldown (the real value only to the
 * moment Fiend, 0 to everyone else), never absolute server time or the match id; the server resyncs on every change.
 * Clients count both down locally for presentation and never decide an outcome or a Dash use. Never persisted: a
 * world reload drops the moment. The server also keeps the match-bound spent-Fiend ledger here (Fiends taken out of
 * their moment by a Taotie swallow) and the match-bound set of Fiends that started a moment (no push immunity after it,
 * 2026-12-13); neither is ever synced or persisted.
 * 本局魔人时刻（{@code sparkdlc:fiend_moment}），同步给所有玩家。服务端权威：只有服务端开始或清除时刻，并依据其
 * 绝对截止 tick 判定完成。数据包只携带存在标记、魔人 UUID、剩余 tick 与疾驰剩余冷却（真实值只发给时刻中的魔人，
 * 其他人为 0），绝不含服务端绝对时间或对局 id；每次变化由服务端重新同步。客户端仅为展示在本地倒数二者，从不决定
 * 胜负或疾驰的使用。从不持久化：世界重载后时刻丢失。服务端还在此保存绑定对局的「已耗尽魔人」登记表（因饕餮吞噬
 * 而退出时刻的魔人），以及绑定对局的「开启过时刻的魔人」集合（此后不再有推车免疫，2026-12-13）；二者都从不同步也从不持久化。
 */
public final class FiendMomentWorldComponent implements AutoSyncedComponent, ClientTickingComponent {
    public static final ComponentKey<FiendMomentWorldComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("fiend_moment"), FiendMomentWorldComponent.class);

    private final World world;
    private final FiendMomentState state = new FiendMomentState();
    /** Server only, never synced or persisted. / 仅服务端，从不同步或持久化。 */
    private final FiendSpentLedger spent = new FiendSpentLedger();
    /**
     * Server only, never synced or persisted: every Fiend that started a moment in this match, which turns its push
     * immunity off for the rest of the round (owner request 2026-12-13).
     * 仅服务端，从不同步或持久化：本对局中开启过时刻的每个魔人，其推车免疫在本回合剩余时间内因此失效（所有者 2026-12-13 需求）。
     */
    private final FiendSpentLedger momentHolders = new FiendSpentLedger();
    private @Nullable UUID clientFiend;
    private int clientRemainingTicks;
    private int clientDashCooldownTicks;

    public FiendMomentWorldComponent(World world) {
        this.world = world;
    }

    public static FiendMomentWorldComponent get(World world) {
        return KEY.get(world);
    }

    /**
     * Raw moment check by UUID only (no role check); see {@link FiendParticipation#isMomentFiend} for the role-gated one.
     * 仅按 UUID 判断时刻归属（不检查职业）；需要职业门槛时使用 {@link FiendParticipation#isMomentFiend}。
     */
    public static boolean isMomentFiend(@Nullable PlayerEntity player) {
        return player != null && KEY.get(player.getWorld()).isMomentFiend(player.getUuid());
    }

    /**
     * Server only: whether this player is a spent Fiend in the current Wathe match (its moment was ended by a Taotie
     * swallow). Always false on the client, where the ledger is never synced.
     * 仅服务端：该玩家在当前 Wathe 对局中是否为已耗尽的魔人（其时刻因饕餮吞噬而结束）。客户端恒为 false，登记表从不同步。
     */
    public static boolean isSpentFiend(@Nullable PlayerEntity player) {
        return player != null && KEY.get(player.getWorld()).isSpent(player.getUuid());
    }

    /** Server only; a no-op on the client. / 仅服务端；客户端调用无效果。 */
    public void start(UUID fiend, int durationTicks, @Nullable UUID matchId) {
        if (world.isClient) {
            return;
        }
        state.start(fiend, world.getTime(), durationTicks, matchId);
        momentHolders.mark(fiend, matchId);
        KEY.sync(world);
    }

    /** Server only; a no-op on the client or when no moment is active. / 仅服务端；客户端或无时刻时无效果。 */
    public void clear() {
        if (world.isClient || !state.isActive()) {
            return;
        }
        state.clear();
        KEY.sync(world);
    }

    public boolean isActive() {
        return world.isClient ? clientFiend != null : state.isActive();
    }

    public @Nullable UUID fiend() {
        return world.isClient ? clientFiend : state.fiend();
    }

    public boolean isMomentFiend(@Nullable UUID player) {
        return player != null && player.equals(fiend());
    }

    public int remainingTicks() {
        return world.isClient ? clientRemainingTicks : state.remainingTicks(world.getTime());
    }

    /** Server-authoritative; always false on the client. / 服务端权威；客户端恒为 false。 */
    public boolean isComplete() {
        return !world.isClient && state.isComplete(world.getTime());
    }

    /** Server-only match binding; never synced, so always null on the client. / 仅服务端的对局绑定；从不同步，客户端恒为 null。 */
    public @Nullable UUID matchId() {
        return world.isClient ? null : state.matchId();
    }

    /**
     * Server only: marks a Fiend spent for that match; nothing is synced. A no-op on the client.
     * 仅服务端：将魔人登记为该对局中已耗尽；不进行任何同步。客户端调用无效果。
     */
    public void markSpent(UUID player, @Nullable UUID matchId) {
        if (!world.isClient) {
            spent.mark(player, matchId);
        }
    }

    /** Server only, bound to the current Wathe match; always false on the client. / 仅服务端，绑定当前 Wathe 对局；客户端恒为 false。 */
    public boolean isSpent(@Nullable UUID player) {
        return !world.isClient && !spent.isEmpty() && spent.isSpent(player, FiendMatch.currentId());
    }

    /**
     * Remaining Dash cooldown: server state, or on the client the synced value counted down locally (only the moment
     * Fiend's own client receives a non-zero value). 0 without a moment.
     * 疾驰剩余冷却：服务端为真实状态；客户端为同步值的本地倒数（只有时刻中魔人自己的客户端会收到非零值）。无时刻时为 0。
     */
    public int dashCooldownTicks() {
        return world.isClient ? clientDashCooldownTicks : state.dashCooldownRemaining(world.getTime());
    }

    /** Server-authoritative; always false on the client. / 服务端权威；客户端恒为 false。 */
    public boolean isDashReady() {
        return !world.isClient && state.isDashReady(world.getTime());
    }

    /** Server only; 0 on the client. / 仅服务端；客户端为 0。 */
    public long dashReadyTick() {
        return world.isClient ? 0L : state.dashReadyTick();
    }

    /**
     * Server only: moves the absolute Dash ready tick and resyncs; a no-op on the client or without a moment.
     * 仅服务端：设置疾驰的绝对就绪 tick 并重新同步；客户端或无时刻时无效果。
     */
    public void setDashReadyTick(long readyTick) {
        if (world.isClient || !state.isActive()) {
            return;
        }
        state.setDashReadyTick(readyTick);
        KEY.sync(world);
    }

    /**
     * Server only, bound to the current Wathe match: whether this player has started a Fiend Moment in it, running or
     * over (owner request 2026-12-13: the push immunity ends with the first moment). Always false on the client.
     * 仅服务端，绑定当前 Wathe 对局：该玩家是否已在本对局中开启过魔人时刻，无论仍在进行还是已结束（所有者 2026-12-13 需求：推车免疫随
     * 第一次时刻结束）。客户端恒为 false。
     */
    public boolean hadMoment(@Nullable UUID player) {
        return !world.isClient && !momentHolders.isEmpty() && momentHolders.isSpent(player, FiendMatch.currentId());
    }

    /**
     * Server only: forgets every spent Fiend and every moment holder (round boundary).
     * 仅服务端：遗忘所有已耗尽魔人与所有开启过时刻的魔人（回合边界）。
     */
    public void clearSpent() {
        if (!world.isClient) {
            spent.clear();
            momentHolders.clear();
        }
    }

    @Override
    public void clientTick() {
        if (clientFiend != null && clientRemainingTicks > 0) {
            clientRemainingTicks--;
        }
        if (clientFiend != null && clientDashCooldownTicks > 0) {
            clientDashCooldownTicks--;
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity player) {
        return true;
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        UUID fiend = state.fiend();
        buf.writeBoolean(fiend != null);
        if (fiend != null) {
            buf.writeUuid(fiend);
            buf.writeVarInt(state.remainingTicks(world.getTime()));
            // Dash cooldown goes only to the moment Fiend; everyone else reads 0.
            // 疾驰冷却只发给时刻中的魔人；其他人读到 0。
            buf.writeVarInt(fiend.equals(recipient.getUuid()) ? state.dashCooldownRemaining(world.getTime()) : 0);
        }
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        if (buf.readBoolean()) {
            clientFiend = buf.readUuid();
            clientRemainingTicks = Math.max(0, buf.readVarInt());
            clientDashCooldownTicks = Math.max(0, buf.readVarInt());
        } else {
            clientFiend = null;
            clientRemainingTicks = 0;
            clientDashCooldownTicks = 0;
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        state.clear();
        spent.clear();
        momentHolders.clear();
        clientFiend = null;
        clientRemainingTicks = 0;
        clientDashCooldownTicks = 0;
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
    }
}
