package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithRoomDestination;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithSwapperFallAttribution;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.config.datapack.RoomConfig;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

/**
 * The Fiend's push immunity (owner request 2026-12-13), server only: a death-saver, a {@code KillPlayer.BEFORE}
 * listener in its own phase before the default one (so it answers before the traits' and roles' savers, a Last Stand
 * among them, and spends none of them). A train fall is a death of position, not an attack: Wathe's fall check calls
 * the kill itself in both damage modes, so the dormant immunity ({@code sparkdlc:dormant_fiend}) lets it through
 * ({@link FiendRules#mayDie}, a feigning Fiend's fall excepted, which never gets here) and this saver answers it, like
 * the Rival Blades' train-fall rescue. When {@link FiendRules#rescuesPushedFall} says so (a dormant Fiend that never
 * had a moment this round, a fall credited to another player by the kill's killer, which already carries Wathe's last
 * attacker or the {@code FirePokerFallAttributionService} pusher, or by {@link WraithSwapperFallAttribution}, and a
 * room spawn from {@link WraithRoomDestination}, or else a pusher standing on the ground beside whom it can land), the
 * death is cancelled, the Fiend is moved there (7-arg teleport, zero velocity and fall distance), paid {@link FiendRules#PUSH_RESCUE_GOLD} and told on the action bar, and
 * a replay line is recorded. A cancelled death is no death, so {@link FiendRules#DEATH_GOLD} is not paid as well.
 * Anything else (an uncredited fall, a self-push, neither a room spawn nor a standing pusher, after a moment) returns {@code null} and
 * the fall kills as before.
 * 魔人的推车免疫（所有者 2026-12-13 需求），仅服务端：一个死亡拯救，即位于默认阶段之前的自有阶段中的 {@code KillPlayer.BEFORE}
 * 监听（因此它先于词条与职业的拯救作答，其中包括背水一战，也不会消耗它们）。坠车是位置造成的死亡，不是攻击：两种伤害模式下都是
 * Wathe 的坠落检查自己调用击杀，所以休眠免疫（{@code sparkdlc:dormant_fiend}）放行它（{@link FiendRules#mayDie}；假死中魔人的坠落
 * 除外，它根本到不了这里），由本拯救作答，与对立双刃的坠车救回相同。当 {@link FiendRules#rescuesPushedFall} 成立时（本回合从未
 * 开启过时刻的休眠魔人；坠车记在其他玩家名下，依据是击杀自带的击杀者，它已是 Wathe 的最后攻击者或
 * {@code FirePokerFallAttributionService} 的推人者，或 {@link WraithSwapperFallAttribution}；且 {@link WraithRoomDestination}
 * 给出房间出生点，否则有站在地面上的推人者可供落在其身边），取消死亡，把魔人送到那里（7 参数传送，清零速度与摔落距离），支付 {@link FiendRules#PUSH_RESCUE_GOLD}
 * 并在动作栏提示，同时记录一行回放。被取消的死亡不是死亡，因此不会再支付 {@link FiendRules#DEATH_GOLD}。其余情况（无人记功的坠落、
 * 自己推自己、既无房间出生点也无站立的推人者、开启过时刻之后）返回 {@code null}，坠车照常致死。
 */
public final class FiendPushRescueService {
    /**
     * The saver's own phase of {@code KillPlayer.BEFORE}, before the default one. / 该拯救在 {@code KillPlayer.BEFORE}
     * 中的自有阶段，排在默认阶段之前。
     */
    static final Identifier RESCUE_PHASE = SparkDLC.id("fiend_push_rescue");
    /** Replay global event of a rescue. / 一次救回的回放全局事件。 */
    public static final Identifier RESCUE_EVENT_ID = SparkDLC.id("fiend_push_rescue");
    static final String RESCUED_KEY = "message.sparkdlc.fiend.push_rescued";

    private static boolean registered;

    private FiendPushRescueService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.BEFORE.addPhaseOrdering(RESCUE_PHASE, Event.DEFAULT_PHASE);
        KillPlayer.BEFORE.register(RESCUE_PHASE, FiendPushRescueService::beforeKill);
    }

    static @Nullable KillPlayer.KillResult beforeKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                                      Identifier reason) {
        // Cheap gates first: every other death and every other player returns at once.
        // 先做开销小的判断：其他任何死亡与其他任何玩家立即返回。
        if (victim == null || !GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(reason)
                || !FiendParticipation.isDormantFiend(victim)) {
            return null;
        }
        boolean hadMoment = FiendMomentWorldComponent.get(victim.getServerWorld()).hadMoment(victim.getUuid());
        UUID creditor = FiendRules.fallCreditor(victim.getUuid(), killer == null ? null : killer.getUuid(),
                WraithSwapperFallAttribution.peekResponsibleUuid(victim));
        if (creditor == null || !FiendRules.rescuesPushedFall(true, hadMoment, reason, creditor, true)) {
            return null;
        }
        RoomConfig.SpawnPoint spawn = WraithRoomDestination.resolve(victim);
        // No room spawn (a legacy map, a room without spawn points): the Fiend lands beside its pusher instead, who is
        // still on the train, so the owner's immunity holds on every map. No standing pusher either: the fall kills.
        // 没有房间出生点（旧地图、房间未配置出生点）时，魔人改为落在推它的人身边（对方仍在车上），使主人要求的免疫在任何地图都成立。
        // 推人者也不在场时，坠落照常致死。
        ServerPlayerEntity beside = spawn == null ? standingPusher(victim, creditor) : null;
        if (spawn == null && beside == null) {
            return null;
        }
        victim.stopRiding();
        if (spawn != null) {
            WraithRoomDestination.placeInRoom(victim, spawn);
        } else {
            victim.teleport(beside.getServerWorld(), beside.getX(), beside.getY(), beside.getZ(), Set.of(),
                    victim.getYaw(), victim.getPitch());
            victim.setVelocity(Vec3d.ZERO);
            victim.velocityModified = true;
            victim.fallDistance = 0.0F;
        }
        victim.extinguish();
        try {
            reward(victim, creditor);
        } catch (RuntimeException exception) {
            SparkDLC.LOGGER.error("Fiend push rescue reward failed; the fall stays cancelled.", exception);
        }
        return KillPlayer.KillResult.cancel();
    }

    /**
     * The pusher, when it stands in the Fiend's world as a living player on the ground above the fall line (the play
     * area's floor, as {@code RivalDuelShields} checks it).
     * 推人者在魔人所在世界、存活、站在地面且位于坠落线（游玩区域底面，与 {@code RivalDuelShields} 的判定相同）之上时返回它。
     */
    private static @Nullable ServerPlayerEntity standingPusher(ServerPlayerEntity fiend, UUID pusherId) {
        ServerPlayerEntity pusher = fiend.getServer() == null ? null
                : fiend.getServer().getPlayerManager().getPlayer(pusherId);
        if (pusher == null || pusher.getServerWorld() != fiend.getServerWorld()
                || !GameFunctions.isPlayerPlayingAndAlive(pusher) || pusher.isSpectator() || !pusher.isOnGround()) {
            return null;
        }
        Box playArea = MapVariablesWorldComponent.KEY.get(pusher.getServerWorld()).getPlayArea();
        return playArea != null && pusher.getY() < playArea.minY ? null : pusher;
    }

    private static void reward(ServerPlayerEntity fiend, UUID pusher) {
        PlayerShopComponent.KEY.get(fiend).addToBalance(FiendRules.PUSH_RESCUE_GOLD);
        fiend.sendMessage(Text.translatable(RESCUED_KEY, FiendRules.PUSH_RESCUE_GOLD).formatted(Formatting.GOLD), true);
        NbtCompound data = new NbtCompound();
        data.putUuid(FiendReplayFormatters.FIEND_KEY, fiend.getUuid());
        data.putUuid(FiendReplayFormatters.PUSHER_KEY, pusher);
        GameRecordManager.recordGlobalEvent(fiend.getServerWorld(), RESCUE_EVENT_ID, fiend, data);
    }
}
