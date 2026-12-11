package dev.caecorthus.sparkdlc.mixin.trait;

import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService;
import dev.doctor4t.wathe.util.GunShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reject new shots before Niko scheduling, ammunition, records or effects; already emitted attacks remain valid.
 *  在 Niko 补发调度、弹药、记录及特效之前拒绝新射击，不取消此前已发出的攻击。 */
@Mixin(value = GunShootPayload.Receiver.class, priority = 2200, remap = false)
public abstract class LastEscapeGunReceiverMixin {
    @Inject(method = "receive(Ldev/doctor4t/wathe/util/GunShootPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void sparkdlc$blockPhaseShot(GunShootPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        // Then the registered weapon-action blocks (SparkTraitsApi.registerWeaponActionBlock: the Decree Mage's
        // 禁止使用枪械 / 禁止使用物品), asked about the gun Wathe fires, the main-hand stack; the rule tells the shooter.
        // 其后是已登记的武器动作封锁（SparkTraitsApi.registerWeaponActionBlock：律令法师的“禁止使用枪械 / 物品”），以 Wathe
        // 开火所用的主手物品堆询问；由规则提示射手。
        if (LastEscapeService.isActive(context.player())
                || dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi.refusesWeaponActionByRule(
                        context.player(), context.player().getMainHandStack())) ci.cancel();
    }
}
