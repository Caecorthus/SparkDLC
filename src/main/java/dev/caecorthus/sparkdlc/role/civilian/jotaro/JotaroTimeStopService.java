/*
 * Derived from StarRailExpress ModRolesInitialEventRegister (the jojo_timestop skill) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.jotaro;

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
 * Jotaro's time stop, 白金之星 世界 (owner 2026-12-09: "时停5s，冷却240s"), the Maid Sakuya's scaffold: the empty
 * {@code sparkdlc:use_jotaro_time_stop} payload (registered in the common initializer, so both sides know the type; only
 * the server receiver acts), the cooldown lifecycle and the kill penalty. A request that passes
 * {@link JotaroRules#timeStopVerdict} asks the core ({@link TimeStops#start}) for a 5 s time stop; only a time stop that
 * started spends the 240 s cooldown ({@link JotaroComponent}). Another time stop running is the core's refusal
 * ("时停不可覆盖其他时停"): the press is told so and spends nothing. The time stop itself (who freezes, what stands still,
 * how it ends) is the core's; the mover rule is registered by {@link JotaroFeatureService}.
 * 承太郎的时停「白金之星 世界」（所有者 2026-12-09：“时停5s，冷却240s”），沿用女仆长咲夜的支架：空的
 * {@code sparkdlc:use_jotaro_time_stop} 数据包（在通用初始化器中注册，两端都知道该类型；只有服务端接收器会执行）、冷却生命周期
 * 与击杀惩罚。通过 {@link JotaroRules#timeStopVerdict} 的请求会请核心（{@link TimeStops#start}）开始一次 5 秒时停；只有确实
 * 开始的时停才消耗 240 秒冷却（{@link JotaroComponent}）。已有别的时停在进行时由核心拒绝（“时停不可覆盖其他时停”）：给出提示，
 * 不消耗任何东西。时停本身（谁被冻结、什么静止、如何结束）归核心所有；可行动规则由 {@link JotaroFeatureService} 注册。
 */
public final class JotaroTimeStopService {
    static final String COOLDOWN_KEY = "message.sparkdlc.jotaro.time_stop.cooldown";
    static final String BUSY_KEY = "message.sparkdlc.jotaro.time_stop.busy";

    private static boolean registered;

    private JotaroTimeStopService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(UseJotaroTimeStopC2SPacket.ID, UseJotaroTimeStopC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseJotaroTimeStopC2SPacket.ID,
                (payload, context) -> tryUse(context.player()));
        // Every role assignment and every Wathe reset starts from "ready"; there is no opening cooldown.
        // 每次身份分配与每次 Wathe 重置都回到“就绪”；没有开局冷却。
        RoleAssigned.EVENT.register((player, role) -> JotaroComponent.KEY.get(player).clear());
        ResetPlayer.EVENT.register(player -> JotaroComponent.KEY.get(player).clear());
        KillPlayer.AFTER.register(JotaroTimeStopService::afterKill);
    }

    /**
     * Called on the server thread for every request; the payload guards already drop most refused ones, and every
     * gate is checked again against server state here.
     * 每个请求都在服务端线程调用；数据包拦截已丢弃大多数被拒请求，此处再按服务端状态检查每个门槛。
     */
    public static void tryUse(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        JotaroComponent state = JotaroComponent.KEY.get(player);
        int cooldown = state.timeStopCooldownRemaining(now);
        JotaroRules.TimeStopVerdict verdict = JotaroRules.timeStopVerdict(
                JotaroRules.isJotaro(game.getRole(player)),
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(player),
                ControlExpertStun.isStunned(player),
                SparkTraitsApi.isRoleSkillBlocked(player),
                cooldown <= 0,
                GrandWitchFearService.isPlayerFeared(player));
        switch (verdict) {
            case TRY_START -> start(player, state, now);
            case COOLING_DOWN -> tell(player, Text.translatable(COOLDOWN_KEY, TickTime.ceilSeconds(cooldown)));
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case REFUSE -> {
            }
        }
    }

    private static void start(ServerPlayerEntity player, JotaroComponent state, long now) {
        boolean started = TimeStops.start(player, JotaroRules.TIME_STOP_TICKS,
                Text.translatable(JotaroRules.TIME_STOP_TITLE_KEY).formatted(Formatting.GOLD, Formatting.BOLD),
                () -> state.setTimeStopReadyTick(JotaroRules.readyTickAfterStart(true, now, state.timeStopReadyTick())));
        if (!started) {
            tell(player, Text.translatable(BUSY_KEY));
        }
    }

    /**
     * The kill penalty, the Maid Sakuya's listener: a Jotaro who answers for a death ({@link DeathCause#of}, so a
     * bleed-out counts for the one who wounded) while any time stop runs freezes for the rest of it. Judged in
     * {@code KillPlayer.AFTER}, inside the kill. The role check comes first: no other role's kill asks the core.
     * 击杀惩罚，与女仆长咲夜的监听器相同：任何时停期间为一次死亡负责（{@link DeathCause#of}，因此流血致死记在造成伤口的人名下）
     * 的承太郎，在该时停剩余时间里被冻结。在击杀之内的 {@code KillPlayer.AFTER} 中判定。先判职业：其他职业的击杀不会询问核心。
     */
    static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        if (victim == null || deathReason == null) {
            return;
        }
        ServerPlayerEntity attacker = DeathCause.of(victim, deathReason).attacker();
        if (attacker == null || !JotaroRules.killCanCostMovement(attacker == victim,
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
