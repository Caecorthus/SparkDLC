package dev.caecorthus.sparkdlc.mixin.health;

import dev.caecorthus.sparkdlc.health.condition.BodyConditionArmStrain;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wathe's knife stab packet is a hand action no Fabric callback sees, so it rolls the arm strain at the HEAD of the server
 * receiver ({@link BodyConditionArmStrain#handAction}; at most once per tick, never cancels). Default priority: a guard
 * of a higher priority that later refuses the knife stab does not undo the attempt; one of the default priority listed
 * before this mixin that cancels at HEAD skips it. Wathe member: class-level {@code remap = false}.
 * Wathe 的刀刺数据包是 Fabric 回调看不到的手部动作，因此在服务端接收器 HEAD 掷手臂劳损（{@link BodyConditionArmStrain#handAction}；
 * 每刻最多一次，从不取消）。默认优先级：优先级更高、随后拒绝这次刀刺的守卫不会撤销这次尝试；默认优先级、在配置中排在本 mixin 之前
 * 并在 HEAD 取消的守卫会跳过它。Wathe 成员：类级 {@code remap = false}。
 */
@Mixin(value = KnifeStabPayload.Receiver.class, remap = false)
public abstract class KnifeStabPayloadArmStrainMixin {
    @Inject(method = "receive(Ldev/doctor4t/wathe/util/KnifeStabPayload;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context;)V",
            at = @At("HEAD"))
    private void sparkdlc$strainArmOnKnifeStab(KnifeStabPayload payload, ServerPlayNetworking.Context context,
                                          CallbackInfo ci) {
        BodyConditionArmStrain.handAction(context.player());
    }
}
