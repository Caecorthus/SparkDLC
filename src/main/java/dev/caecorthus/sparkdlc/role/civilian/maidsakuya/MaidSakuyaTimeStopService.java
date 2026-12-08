/*
 * Derived from StarRailExpress ModRolesInitialEventRegister (the maid_sakuya_timestop skill) at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.maidsakuya;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The Maid Sakuya's time stop, 符卡：幻世「The World」 (owner 2026-12-08), outside the witch skill dispatcher, on the
 * Discoverer's Night Vision pattern: registers the empty {@code sparkdlc:use_maid_sakuya_time_stop} payload (common
 * initializer, so both sides know the type; only the server receiver acts), the cooldown lifecycle, the mover rule and
 * the kill penalty. A request that passes {@link MaidSakuyaRules#timeStopVerdict} asks the core
 * ({@link TimeStops#start}) for a 5 s time stop announced with the spell card's title; only a time stop that started
 * spends the 240 s cooldown ({@link MaidSakuyaComponent}). The time stop itself (who freezes, what stands still, how it
 * ends) is the core's; this class only calls its contract.
 * 女仆长咲夜的时停「符卡：幻世「The World」」（所有者 2026-12-08），位于魔女技能分发路径之外，沿用探索者夜视的写法：注册空的
 * {@code sparkdlc:use_maid_sakuya_time_stop} 数据包（在通用初始化器中注册，两端都知道该类型；只有服务端接收器会执行）、冷却生命
 * 周期、可行动规则与击杀惩罚。通过 {@link MaidSakuyaRules#timeStopVerdict} 的请求会请核心（{@link TimeStops#start}）开始一次
 * 5 秒、以符卡标题播报的时停；只有确实开始的时停才消耗 240 秒冷却（{@link MaidSakuyaComponent}）。时停本身（谁被冻结、什么静止、
 * 如何结束）归核心所有；本类只调用其契约。
 */
public final class MaidSakuyaTimeStopService {
    private static boolean registered;

    private MaidSakuyaTimeStopService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(UseMaidSakuyaTimeStopC2SPacket.ID, UseMaidSakuyaTimeStopC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseMaidSakuyaTimeStopC2SPacket.ID,
                (payload, context) -> tryUse(context.player()));
        // Every role assignment and every Wathe reset starts from "ready": the cooldown never follows a player into
        // another round or another role. There is no opening cooldown (StarRailExpress sets none).
        // 每次身份分配与每次 Wathe 重置都回到“就绪”：冷却不会跟着玩家进入下一局或另一个职业。没有开局冷却（StarRailExpress 未设置）。
        RoleAssigned.EVENT.register((player, role) -> MaidSakuyaComponent.KEY.get(player).clear());
        ResetPlayer.EVENT.register(player -> MaidSakuyaComponent.KEY.get(player).clear());
        KillPlayer.AFTER.register(MaidSakuyaTimeStopService::afterKill);
        registerMoverRule();
    }

    /**
     * Every Maid Sakuya moves in any time stop (owner 2026-12-08), through the core's mover rule list.
     * 每名女仆长咲夜在任何时停中都能行动（所有者 2026-12-08），经由核心的可行动规则列表。
     */
    private static void registerMoverRule() {
        TimeStops.MoverRule rule = (player, owner) -> MaidSakuyaRules.movesDuringTimeStop(
                GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
        // TEMP(sakuya-merge): the time stop core is a stub that throws on this branch; remove this try/catch once the
        // core branch is merged, so a failing registration fails the start-up again.
        // TEMP(sakuya-merge)：本分支上时停核心是会抛异常的桩；合并核心分支后删除此 try/catch，使注册失败重新让启动失败。
        try {
            TimeStops.registerMoverRule(rule);
        } catch (UnsupportedOperationException stubbedCore) {
            // Nothing to register into yet. / 尚无可注册的目标。
        }
    }

    /**
     * Called on the server thread for every request. The safe-time, stun, daze, Seeker-session, Riftwalker-session,
     * Knight duel and Fear payload guards already drop most refused requests; this re-checks every gate against server
     * state, so the client can only ask.
     * 每个请求都在服务端线程调用。安全时间、眩晕、饕餮眩晕、搜寻者会话、隙行者会话、骑士决斗与恐惧的数据包拦截已丢弃大多数被拒
     * 请求；此处按服务端状态重新检查每个门槛，客户端只能“请求”。
     */
    public static void tryUse(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        MaidSakuyaComponent state = MaidSakuyaComponent.KEY.get(player);
        int cooldown = state.timeStopCooldownRemaining(now);
        MaidSakuyaRules.TimeStopVerdict verdict = MaidSakuyaRules.timeStopVerdict(
                MaidSakuyaRules.isMaidSakuya(game.getRole(player)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(player),
                ControlExpertStun.isStunned(player),
                SparkTraitsApi.isRoleSkillBlocked(player),
                cooldown <= 0,
                GrandWitchFearService.isPlayerFeared(player));
        switch (verdict) {
            case TRY_START -> start(player, state, now);
            case COOLING_DOWN -> tell(player, Text.translatable(
                    "message.sparkdlc.maid_sakuya.time_stop.cooldown", TickTime.ceilSeconds(cooldown)));
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case REFUSE -> {
            }
        }
    }

    private static void start(ServerPlayerEntity player, MaidSakuyaComponent state, long now) {
        boolean started = TimeStops.start(player, MaidSakuyaRules.TIME_STOP_TICKS,
                Text.translatable(MaidSakuyaRules.TIME_STOP_TITLE_KEY).formatted(Formatting.GOLD, Formatting.BOLD));
        state.setTimeStopReadyTick(MaidSakuyaRules.readyTickAfterStart(started, now, state.timeStopReadyTick()));
        if (!started) {
            tell(player, Text.translatable("message.sparkdlc.maid_sakuya.time_stop.busy"));
        }
    }

    /**
     * The kill penalty: a Maid Sakuya who answers for a death ({@link DeathCause#of}, so a bleed-out counts for the one
     * who wounded) while a time stop runs freezes for the rest of it. Judged in {@code KillPlayer.AFTER}, inside the
     * kill, where {@code DeathCause.of} is valid. A knife thrown in a time stop lands after it, so that kill costs
     * nothing. The role check comes first: no other role's kill asks the core anything.
     * 击杀惩罚：时停期间为一次死亡负责（{@link DeathCause#of}，因此流血致死记在造成伤口的人名下）的女仆长咲夜，在该时停剩余时间里
     * 被冻结。在击杀之内的 {@code KillPlayer.AFTER} 中判定，此处 {@code DeathCause.of} 有效。时停中掷出的飞刀在时停结束后才命中，
     * 因此那次击杀不受惩罚。先判职业：其他职业的击杀不会向核心询问任何事。
     */
    static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        if (victim == null || deathReason == null) {
            return;
        }
        ServerPlayerEntity attacker = DeathCause.of(victim, deathReason).attacker();
        if (attacker == null || !MaidSakuyaRules.killCanCostMovement(attacker == victim,
                GameWorldComponent.KEY.get(attacker.getWorld()).getRole(attacker))) {
            return;
        }
        if (TimeStops.isActive(attacker)) {
            TimeStops.revokeMovement(attacker);
        }
    }

    private static void tell(ServerPlayerEntity player, Text message) {
        player.sendMessage(message, true);
    }
}
