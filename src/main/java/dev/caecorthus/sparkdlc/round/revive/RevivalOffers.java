package dev.caecorthus.sparkdlc.round.revive;

import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

/**
 * Owns one pending decision per dead player on the server thread: the core's contract for asking a dead round player
 * whether they want to come back (the T-Virus, the Charon's Soul Moment). It names no role: a role calls
 * {@link #offer} and does its own revival in the callback after re-checking its own state there.
 * 服务端主线程上每名死者只保留一份待答复邀请：这是核心向本局死者询问是否愿意复活的契约（T病毒、卡戎的亡魂时刻）。它不引用
 * 任何职业：职业调用 {@link #offer}，并在回调中重新核对自身状态后自行完成复活。
 *
 * <p>Only the offered player can answer, once, with the token the offer sent, while the round is ACTIVE, they are
 * still a dead spectator of it in the same world and the 15 s have not run out; an acceptance that fails those checks
 * counts as a refusal. The callback runs exactly once with {@code false} on a refusal, a timeout, a disconnect, a
 * revival by other means, the round leaving ACTIVE (both checked every tick; Wathe still counts STOPPING as playing,
 * so a callback that acts on {@code false} must check the round itself) or {@link #cancel}. A round boundary
 * ({@code ON_FINISH_INITIALIZE} / {@code ON_FINISH_FINALIZE}) or a server stop closes the screen WITHOUT calling back;
 * nothing is spent before the callback, so the caller loses nothing. A player whose death is final
 * ({@link FinalDeaths}) is never offered anything, and an acceptance of an offer made before the seal is a refusal.
 * 只有被邀请的玩家能答复，且只能答复一次，须带上邀请发出的令牌，并且对局仍为 ACTIVE、他仍是该局同一世界中的死亡旁观者、15 秒
 * 未到；不满足这些条件的“接受”按拒绝处理。拒绝、超时、断线、被其他方式复活、对局离开 ACTIVE（二者每刻检查；Wathe 仍把
 * STOPPING 视为进行中，因此在 {@code false} 时仍要行动的回调必须自行检查对局）或 {@link #cancel} 时，回调以
 * {@code false} 恰好执行一次。回合边界（{@code ON_FINISH_INITIALIZE} / {@code ON_FINISH_FINALIZE}）或停服只关闭界面、不回调；
 * 回调之前什么都不消耗，因此调用方不会有损失。死亡已成终局（{@link FinalDeaths}）的玩家不会收到任何邀请；封存之前发出的邀请即使被接受
 * 也按拒绝处理。</p>
 */
public final class RevivalOffers {
    private static final int TIMEOUT_TICKS = 15 * 20;
    private static final Map<ServerPlayerEntity, Pending> OFFERS = new HashMap<>();

    private RevivalOffers() {}

    private record Pending(UUID token, ServerWorld world, int expires, Consumer<Boolean> answer) {}

    private static boolean registered;

    /**
     * Start-up step of the shared core (listeners, so not from the packet hub): expiry, disconnect and the round and
     * server boundaries.
     * 共享核心的启动步骤（注册的是监听器，因此不放在数据包注册中心）：过期、断线以及回合与服务器边界。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(RevivalOffers::expire);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> finish(handler.player, false));
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> discardWorld(world));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> discardWorld(world));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerWorld world : server.getWorlds()) discardWorld(world);
        });
    }

    /**
     * Opens the confirm screen on a dead participant's client. Returns the token, or {@code null} (no callback) when
     * the player cannot answer now: not a dead spectator of an ACTIVE round, dead for good ({@link FinalDeaths}),
     * already holding an offer, or unable to receive the payload.
     * 在本局死亡参与者的客户端打开确认界面。返回令牌；玩家当前无法答复时返回 {@code null}（不回调）：不是 ACTIVE 对局中的死亡
     * 旁观者、死亡已成终局（{@link FinalDeaths}）、已有一份邀请，或无法接收该数据包。
     */
    public static @Nullable UUID offer(ServerPlayerEntity player, Consumer<Boolean> answer) {
        if (!canAnswer(player) || OFFERS.containsKey(player)
                || !ServerPlayNetworking.canSend(player, RevivalOfferPackets.Offer.ID)) return null;
        UUID token = UUID.randomUUID();
        OFFERS.put(player, new Pending(token, player.getServerWorld(),
                player.getServerWorld().getServer().getTicks() + TIMEOUT_TICKS, answer));
        ServerPlayNetworking.send(player, new RevivalOfferPackets.Offer(token, true));
        return token;
    }

    /**
     * Whether this player holds an offer that is not answered yet. A feature whose own offer must not be lost asks
     * this and tries again later instead of sending into the {@code null} of {@link #offer}.
     * 该玩家是否持有一份尚未答复的邀请。不能丢失自己那份邀请的功能先问这里并稍后再试，而不是撞上 {@link #offer} 的 {@code null}。
     */
    public static boolean hasOpenOffer(ServerPlayerEntity player) {
        return OFFERS.containsKey(player);
    }

    /** Withdraws the offer with this token, if it is still open; its callback runs with {@code false}.
     * 撤回仍未答复的该令牌邀请；其回调以 {@code false} 执行。 */
    public static void cancel(ServerPlayerEntity player, UUID token) {
        Pending pending = OFFERS.get(player);
        if (pending != null && pending.token().equals(token)) finish(player, false);
    }

    static void answer(ServerPlayerEntity player, UUID token, boolean accepted) {
        Pending pending = OFFERS.get(player);
        if (pending == null || !pending.token().equals(token)) return;
        finish(player, accepted && stillValid(player, pending));
    }

    private static void expire(MinecraftServer server) {
        for (var row : List.copyOf(OFFERS.entrySet())) {
            if (row.getValue().world().getServer() == server && !stillValid(row.getKey(), row.getValue())) {
                cancel(row.getKey(), row.getValue().token());
            }
        }
    }

    private static boolean stillValid(ServerPlayerEntity player, Pending pending) {
        return player.getServerWorld() == pending.world()
                && pending.world().getServer().getTicks() - pending.expires() < 0
                && canAnswer(player);
    }

    private static boolean canAnswer(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && game.hasAnyRole(player.getUuid()) && game.isPlayerDead(player.getUuid()) && player.isSpectator()
                && !FinalDeaths.isSealed(player.getUuid());
    }

    private static void discardWorld(net.minecraft.world.World world) {
        for (var row : List.copyOf(OFFERS.entrySet())) {
            if (row.getValue().world() == world) close(row.getKey());
        }
    }

    private static void finish(ServerPlayerEntity player, boolean accepted) {
        Pending pending = close(player);
        if (pending != null) pending.answer().accept(accepted);
    }

    private static @Nullable Pending close(ServerPlayerEntity player) {
        Pending pending = OFFERS.remove(player);
        if (pending != null && ServerPlayNetworking.canSend(player, RevivalOfferPackets.Offer.ID)) {
            ServerPlayNetworking.send(player, new RevivalOfferPackets.Offer(pending.token(), false));
        }
        return pending;
    }
}
