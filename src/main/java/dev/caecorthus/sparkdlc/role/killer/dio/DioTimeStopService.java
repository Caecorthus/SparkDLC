/*
 * Derived from StarRailExpress DIORoleData (tryActivateTimeStop) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.TickTime;
import dev.doctor4t.wathe.cca.GameWorldComponent;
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
 * Dio's time stop, 「The World」 (owner 2026-12-09), on the Maid Sakuya's scaffold: the empty
 * {@code sparkdlc:use_dio_time_stop} payload and its server receiver. A request that passes
 * {@link DioRules#timeStopVerdict} asks the core ({@link TimeStops#start}) for a stop of 10 s plus 0.5 s for every stop
 * this Dio has started before; only a stop that started spends a charge, counts a use and sets the 15 s cooldown.
 * The cooldown is an absolute world tick and world time stands still while a stop runs, so the 15 s are counted from
 * the end of the stop. Another stop that runs refuses the request with a short line and spends nothing ("时停不可覆盖
 * 其他时停"). The stop itself (who freezes, what stands still, that it ends when its owner dies) is the core's.
 * 迪奥的时停「The World」（所有者 2026-12-09），沿用女仆长咲夜的脚手架：空的 {@code sparkdlc:use_dio_time_stop} 数据包及其服务端
 * 接收器。通过 {@link DioRules#timeStopVerdict} 的请求会请核心（{@link TimeStops#start}）开始一次 10 秒、此前每成功发动一次再加
 * 0.5 秒的时停；只有确实开始的时停才消耗一次充能、计一次发动并设置 15 秒冷却。冷却是绝对世界刻，而世界时间在时停期间静止，
 * 因此这 15 秒从时停结束算起。已有时停在进行时，请求被一行提示拒绝且不消耗任何东西（“时停不可覆盖其他时停”）。时停本身
 * （谁被冻结、什么静止、发起者死亡时结束）归核心所有。
 */
public final class DioTimeStopService {
    private static boolean registered;

    private DioTimeStopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(UseDioTimeStopC2SPacket.ID, UseDioTimeStopC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseDioTimeStopC2SPacket.ID,
                (payload, context) -> tryUse(context.player()));
    }

    /**
     * Called on the server thread for every request; every gate is read from server state, so the client only asks.
     * 每个请求都在服务端线程调用；每道门槛都从服务端状态读取，客户端只能“请求”。
     */
    public static void tryUse(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        // Cheapest exit first: no other role reads Dio's component or asks the core anything.
        // 最廉价的出口在前：其他职业不会读取迪奥的组件，也不会向核心询问任何事。
        if (!DioRules.isDio(game.getRole(player))) {
            return;
        }
        DioComponent state = DioComponent.KEY.get(player);
        int cooldown = state.timeStopCooldownRemaining(now);
        DioRules.TimeStopVerdict verdict = DioRules.timeStopVerdict(
                true,
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(),
                NoellesTaotieSeekerBridge.isSwallowed(player),
                ControlExpertStun.isStunned(player),
                SparkTraitsApi.isRoleSkillBlocked(player),
                TimeStops.isActive(player),
                cooldown <= 0,
                state.charges(),
                GrandWitchFearService.isPlayerFeared(player));
        switch (verdict) {
            case TRY_START -> start(player, state, now);
            case BUSY -> tell(player, Text.translatable("message.sparkdlc.dio.time_stop.busy"));
            case COOLING_DOWN -> tell(player, Text.translatable(
                    "message.sparkdlc.dio.time_stop.cooldown", TickTime.ceilSeconds(cooldown)));
            case NO_CHARGE -> tell(player, Text.translatable("message.sparkdlc.dio.time_stop.no_charges")
                    .formatted(Formatting.RED));
            case FEARED -> GrandWitchFearService.sendSkillBlocked(player);
            case REFUSE -> {
            }
        }
    }

    private static void start(ServerPlayerEntity player, DioComponent state, long now) {
        boolean started = TimeStops.start(player, DioRules.timeStopTicks(state.uses()),
                Text.translatable(DioRules.TIME_STOP_TITLE_KEY).formatted(Formatting.GOLD, Formatting.BOLD),
                () -> state.recordTimeStop(now + DioRules.TIME_STOP_COOLDOWN_TICKS));
        if (!started) {
            tell(player, Text.translatable("message.sparkdlc.dio.time_stop.busy"));
            return;
        }
        player.getServerWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 1.0F, 1.0F);
        tell(player, Text.translatable("message.sparkdlc.dio.time_stop.activate")
                .formatted(Formatting.GOLD, Formatting.BOLD));
    }

    private static void tell(ServerPlayerEntity player, Text message) {
        player.sendMessage(message, true);
    }
}
