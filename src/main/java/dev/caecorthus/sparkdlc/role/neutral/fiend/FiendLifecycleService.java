package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/**
 * Fiend Moment lifecycle, server only. Ends the moment on the moment Fiend's final death (a Last Stand
 * interception keeps the Fiend in play, and the win listener catches any later death; a disconnect,
 * {@code wathe:escaped}, ends it as "ended", not "slain") or on a role change away from the Fiend; clears it and the
 * spent-Fiend ledger silently at round start (player reset outside ACTIVE, then finish-initialize), at finalize and at
 * server stop, so neither ever leaks across rounds (the ledger is also bound to the match id). A Taotie swallow is
 * detected by the win listener. Every death of a Fiend that really happens, whatever the reason, pays it
 * {@link FiendRules#DEATH_GOLD} at once (owner request 2026-12-13; {@link FiendRules#paysForDeath}), so a revived Fiend
 * has it. Every other player, role and event is untouched.
 * 魔人时刻生命周期，仅服务端。时刻中的魔人最终死亡（背水一战的拦截会让魔人留在对局中，之后的死亡由胜负监听器兜底；
 * 断线 {@code wathe:escaped} 以「已结束」而非「已被击杀」结束）或职业变为非魔人时结束时刻；在开局（非 ACTIVE 时的玩家重置、
 * 随后的初始化完成）、结算与服务器停止时静默清除时刻与「已耗尽魔人」登记表，因此二者绝不会跨回合残留（登记表同时绑定
 * 对局 id）。饕餮吞噬由胜负监听器检测。魔人每一次真正发生的死亡（无论原因）都立即向它支付 {@link FiendRules#DEATH_GOLD}
 * （所有者 2026-12-13 需求；{@link FiendRules#paysForDeath}），因此被复活的魔人能拿到。其他玩家、职业与事件均不受影响。
 */
final class FiendLifecycleService {
    static final String DEATH_GOLD_KEY = "message.sparkdlc.fiend.reward.death";
    private static boolean registered;

    private FiendLifecycleService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.AFTER.register(FiendLifecycleService::afterKill);
        RoleAssigned.EVENT.register(FiendLifecycleService::onRoleAssigned);
        ResetPlayer.EVENT.register(FiendLifecycleService::onReset);
        GameEvents.ON_FINISH_INITIALIZE.register(FiendLifecycleService::clearWorld);
        GameEvents.ON_FINISH_FINALIZE.register(FiendLifecycleService::clearWorld);
        ServerLifecycleEvents.SERVER_STOPPED.register(FiendLifecycleService::onServerStopped);
    }

    private static void afterKill(ServerPlayerEntity victim, ServerPlayerEntity killer, Identifier deathReason) {
        if (victim == null) {
            return;
        }
        payDeathGold(victim);
        FiendMomentWorldComponent moment = FiendMomentWorldComponent.get(victim.getServerWorld());
        boolean momentFiend = moment.isMomentFiend(victim.getUuid());
        if (!momentFiend) {
            return;
        }
        if (FiendMomentRules.endsOnDeath(momentFiend, SparkTraitsApi.isLastStandDeathIntercepted(victim))) {
            FiendMomentService.end(victim.getServerWorld(), FiendMomentRules.deathEnd(moment.isComplete(),
                    GameConstants.DeathReasons.ESCAPED.equals(deathReason)));
        }
    }

    /**
     * The death reward: Wathe fires {@code KillPlayer.AFTER} only for a death it committed (a cancelled or protected
     * one returns before it, a feign is no kill), and a Last Stand interception is no real death. The coins stay
     * hidden while the Fiend is dead ({@link FiendEconomyService}) and show again once it is revived.
     * 死亡奖励：Wathe 只为它确实执行的死亡触发 {@code KillPlayer.AFTER}（被取消或被保护的死亡在此之前返回，假死不是击杀），
     * 被背水一战拦截的死亡也不是真正的死亡。魔人死亡期间金币仍被隐藏（{@link FiendEconomyService}），被复活后重新显示。
     */
    private static void payDeathGold(ServerPlayerEntity victim) {
        boolean roundActive = GameWorldComponent.KEY.get(victim.getServerWorld()).getGameStatus()
                == GameWorldComponent.GameStatus.ACTIVE;
        if (!FiendRules.paysForDeath(FiendParticipation.isFiend(victim), roundActive,
                SparkTraitsApi.isLastStandDeathIntercepted(victim))) {
            return;
        }
        PlayerShopComponent.KEY.get(victim).addToBalance(FiendRules.DEATH_GOLD);
        victim.sendMessage(Text.translatable(DEATH_GOLD_KEY, FiendRules.DEATH_GOLD).formatted(Formatting.GOLD), true);
    }

    private static void onRoleAssigned(PlayerEntity player, Role role) {
        if (!(player instanceof ServerPlayerEntity serverPlayer)) {
            return;
        }
        FiendMomentWorldComponent moment = FiendMomentWorldComponent.get(serverPlayer.getServerWorld());
        if (FiendMomentRules.endsOnRoleAssigned(moment.isMomentFiend(serverPlayer.getUuid()),
                FiendParticipation.isFiendRole(role))) {
            FiendMomentService.end(serverPlayer.getServerWorld(), FiendMomentRules.EndReason.ENDED);
        }
    }

    private static void onReset(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        FiendMomentWorldComponent moment = FiendMomentWorldComponent.get(world);
        boolean gameActive = GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
        if (FiendMomentRules.clearsOnReset(moment.isActive(), moment.isMomentFiend(player.getUuid()), gameActive)) {
            FiendMomentService.end(world, FiendMomentRules.EndReason.SILENT);
        }
        if (!gameActive) {
            moment.clearSpent();
        }
        FiendMomentEffects.forget(player.getUuid());
    }

    private static void clearWorld(World world, GameWorldComponent game) {
        if (world instanceof ServerWorld serverWorld) {
            FiendMomentService.end(serverWorld, FiendMomentRules.EndReason.SILENT);
            FiendMomentWorldComponent.get(serverWorld).clearSpent();
        }
    }

    private static void onServerStopped(MinecraftServer server) {
        FiendMomentEffects.forgetAll();
    }
}
