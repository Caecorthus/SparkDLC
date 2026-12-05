package dev.caecorthus.sparkdlc.mixin.item.gun;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.item.gun.WatheGunPunishments;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.util.GunShootPayload;
import dev.doctor4t.wathe.util.Scheduler;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wathe's gun receiver, where the body-health pool takes the shot: the innocent-shot punishment Wathe decides before
 * its target kill waits for that kill and is carried out only if the victim died ({@link WatheGunPunishments}, owner
 * 2026-11-30). Five hooks, none of which changes a decision: the whole call is one frame; the
 * {@code ShouldPunishGunShooter} call names the target (whatever the chained Saint / Judge / Dominator wrappers
 * answer, the result is passed on untouched); the backfire chance reads as never while the punishment is held; the
 * two {@code Scheduler.schedule} calls (the custom punishment and the gun drop) are held; the passenger mood cost
 * after the target kill is skipped unless the victim died. With the pool not taking the shot every hook is a
 * pass-through and Wathe is what it was. Class-level {@code remap = false} (Wathe and Fabric members only).
 * Wathe 枪械接收器上、血量池接下这一枪时的钩子：Wathe 在目标击杀之前决定的误伤惩罚等待该击杀，只在受害者死亡时执行
 * （{@link WatheGunPunishments}，所有者 2026-11-30）。五个钩子都不改变任何判定：整个调用是一帧；{@code ShouldPunishGunShooter}
 * 调用给出目标（无论串联的圣徒 / 法官 / 支配者包装如何作答，结果都原样传递）；惩罚被扣下时走火概率读作“永不”；两处
 * {@code Scheduler.schedule} 调用（自定义惩罚与缴枪）被扣下；目标击杀之后的乘客理智扣减只在受害者死亡时执行。血量池不接这一枪
 * 时每个钩子都直接放行，Wathe 保持原样。类级
 * {@code remap = false}（只涉及 Wathe 与 Fabric 成员）。
 */
@Mixin(value = GunShootPayload.Receiver.class, remap = false)
public abstract class GunShootPayloadPunishmentMixin {
    @WrapMethod(method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V")
    private void sparkdlc$punishmentFrame(GunShootPayload payload, ServerPlayNetworking.Context context,
                                          Operation<Void> original) {
        WatheGunPunishments.Frame frame = WatheGunPunishments.open(context.player(), payload.target());
        boolean returned = false;
        try {
            original.call(payload, context);
            returned = true;
        } finally {
            WatheGunPunishments.close(frame, returned);
        }
    }

    @WrapOperation(method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/api/event/ShouldPunishGunShooter;shouldPunish(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/entity/player/PlayerEntity;)Ldev/doctor4t/wathe/api/event/ShouldPunishGunShooter$PunishResult;"),
            require = 1, allow = 1)
    private ShouldPunishGunShooter.PunishResult sparkdlc$noteTarget(
            ShouldPunishGunShooter event, PlayerEntity shooter, PlayerEntity victim,
            Operation<ShouldPunishGunShooter.PunishResult> original) {
        WatheGunPunishments.aimedAt(victim);
        return original.call(event, shooter, victim);
    }

    @WrapOperation(method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/GameWorldComponent;getBackfireChance()F"),
            require = 1, allow = 1)
    private float sparkdlc$holdBackfire(GameWorldComponent game, Operation<Float> original) {
        return WatheGunPunishments.backfireChance(original.call(game));
    }

    @WrapOperation(method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/util/Scheduler;schedule(Ljava/lang/Runnable;I)Ldev/doctor4t/wathe/util/Scheduler$ScheduledTask;"),
            require = 2, allow = 2)
    private Scheduler.ScheduledTask sparkdlc$holdPunishment(Runnable task, int delay,
                                                            Operation<Scheduler.ScheduledTask> original) {
        // Wathe drops the returned task; a held one has none. / Wathe 丢弃返回的任务；被扣下的任务没有返回值。
        return WatheGunPunishments.hold(task, delay) ? null : original.call(task, delay);
    }

    /**
     * The passenger mood cost after the target kill (the receiver's one {@code setMood}; the gun drop's
     * {@code setMood(0)} is in its own lambda) is skipped for a shot the pool took whose victim did not die
     * ({@link WatheGunPunishments#sparesMoodCost}); the chained Saint / Judge / focus hooks on the same call decide
     * every other shot as before. / 目标击杀之后的乘客理智扣减（接收器中唯一的 {@code setMood}；缴枪的
     * {@code setMood(0)} 位于其自身的 lambda 中）：血量池接下且受害者未死亡的一枪跳过它；同一调用上串联的圣徒 / 法官 / 专注
     * 钩子照旧判定其余每一枪。
     */
    @WrapOperation(method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At(value = "INVOKE", target = "Ldev/doctor4t/wathe/cca/PlayerMoodComponent;setMood(F)V"),
            require = 1, allow = 1)
    private void sparkdlc$moodCostFollowsTheDeath(PlayerMoodComponent mood, float amount,
                                                  Operation<Void> original) {
        if (!WatheGunPunishments.sparesMoodCost()) {
            original.call(mood, amount);
        }
    }
}
