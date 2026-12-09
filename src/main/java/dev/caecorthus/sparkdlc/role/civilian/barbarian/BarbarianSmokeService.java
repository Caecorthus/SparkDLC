/*
 * Derived from StarRailExpress BarbarianRoleData (useSmokeBreath) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

/**
 * The Barbarian's Smoke Breath (烟雾吐息, owner 2026-12-09), outside the witch skill dispatcher, on the Maid Sakuya's
 * time-stop pattern: registers the empty {@code sparkdlc:use_barbarian_smoke_breath} payload (common initializer, so
 * both sides know the type; only the server receiver acts), the replay line, the cooldown lifecycle and the round-end
 * sweep of the smoke balls. A request that passes {@link BarbarianSmokeRules#verdict} leaves a
 * {@link BarbarianSmokeEntity} at the Barbarian; only a ball that was really spawned costs the coins and starts the
 * 60 s cooldown ({@link BarbarianComponent}). What the ball does (Blindness, lifetime) is the entity's.
 * 野人的烟雾吐息（所有者 2026-12-09），位于魔女技能分发路径之外，沿用女仆长咲夜时停的写法：注册空的
 * {@code sparkdlc:use_barbarian_smoke_breath} 数据包（在通用初始化器中注册，两端都知道该类型；只有服务端接收器会执行）、回放文案、
 * 冷却生命周期，以及回合结束时对烟雾球的清扫。通过 {@link BarbarianSmokeRules#verdict} 的请求会在野人所在处留下一个
 * {@link BarbarianSmokeEntity}；只有确实生成的烟雾球才会扣金币并开始 60 秒冷却（{@link BarbarianComponent}）。烟雾球做什么
 * （失明、寿命）归实体所有。
 */
public final class BarbarianSmokeService {
    public static final String USED_KEY = "message.sparkdlc.barbarian.smoke_breath.used";
    public static final String COOLDOWN_KEY = "message.sparkdlc.barbarian.smoke_breath.cooldown";
    public static final String NO_COINS_KEY = "message.sparkdlc.barbarian.smoke_breath.no_coins";
    private static boolean registered;

    private BarbarianSmokeService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(UseBarbarianSmokeBreathC2SPacket.ID,
                UseBarbarianSmokeBreathC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseBarbarianSmokeBreathC2SPacket.ID,
                (payload, context) -> tryUse(context.player()));
        BarbarianReplay.register();
        // Every role assignment and every Wathe reset starts from "ready": the cooldown never follows a player into
        // another round or another role. There is no opening cooldown (StarRailExpress sets none). Only the smoke's
        // own tick is touched here; the berserk form has its own lifecycle.
        // 每次身份分配与每次 Wathe 重置都回到“就绪”：冷却不会跟着玩家进入下一局或另一个职业。没有开局冷却（StarRailExpress 未
        // 设置）。这里只动烟雾自己的就绪刻；魔了形态有它自己的生命周期。
        RoleAssigned.EVENT.register((player, role) -> BarbarianComponent.KEY.get(player).setSmokeReadyTick(0L));
        ResetPlayer.EVENT.register(player -> BarbarianComponent.KEY.get(player).setSmokeReadyTick(0L));
        // A ball also leaves by itself on its first tick outside an ACTIVE round; this sweep is the round edge.
        // 烟雾球在 ACTIVE 回合之外的第一刻也会自行消失；这里是回合边界的清扫。
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                BarbarianSmokeEntity.discardAll(serverWorld);
            }
        });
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
        BarbarianComponent state = BarbarianComponent.KEY.get(player);
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        int cooldown = state.smokeCooldownRemaining(now);
        BarbarianSmokeRules.Verdict verdict = BarbarianSmokeRules.verdict(
                BarbarianRules.isBarbarian(game.getRole(player)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(player),
                ControlExpertStun.isStunned(player),
                SparkTraitsApi.isRoleSkillBlocked(player),
                cooldown <= 0,
                GrandWitchFearService.isPlayerFeared(player),
                shop.getBalance() >= BarbarianRules.SMOKE_COST);
        switch (verdict) {
            case USE -> breathe(player, world, shop, state, now);
            case COOLING_DOWN -> refuse(player, Text.translatable(COOLDOWN_KEY, TickTime.ceilSeconds(cooldown)));
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case NO_COINS -> refuse(player, Text.translatable(NO_COINS_KEY, BarbarianRules.SMOKE_COST));
            case REFUSE -> {
            }
        }
    }

    private static void breathe(ServerPlayerEntity player, ServerWorld world, PlayerShopComponent shop,
                                BarbarianComponent state, long now) {
        if (BarbarianSmokeEntity.spawn(world, player) == null) {
            // No ball, no price. / 没有烟雾球就不收费。
            return;
        }
        // addToBalance with a negative amount, the house way for skill costs (Medium, Sherry, Prophet, Planner).
        // 以负数调用 addToBalance，与通灵师、橘雪莉、先知、规划大师的技能扣费方式相同。
        shop.addToBalance(-BarbarianRules.SMOKE_COST);
        state.setSmokeReadyTick(now + BarbarianRules.SMOKE_COOLDOWN_TICKS);
        world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS,
                1.0F, 0.7F);
        player.sendMessage(Text.translatable(USED_KEY).formatted(Formatting.GRAY), true);
        BarbarianReplay.recordSmokeBreath(player);
    }

    private static void refuse(ServerPlayerEntity player, Text message) {
        player.sendMessage(message.copy().formatted(Formatting.RED), true);
    }
}
