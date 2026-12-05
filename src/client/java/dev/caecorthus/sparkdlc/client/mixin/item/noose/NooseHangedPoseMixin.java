package dev.caecorthus.sparkdlc.client.mixin.item.noose;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.item.noose.NooseClientRules;
import dev.caecorthus.sparkdlc.item.noose.NooseEntity;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A player hanged by the Noose rides it (the vehicle holds it in the air), but is drawn standing: the first
 * {@code hasVehicle()} of {@code LivingEntityRenderer.render}, the one stored in {@code model.riding}, answers false
 * for a passenger of a {@link NooseEntity}, so legs and arms hang straight. The later {@code hasVehicle()} that gates
 * the limb swing is left alone, so limb angle and speed stay 0 and nothing swings. The head is drawn drooping forward
 * {@link NooseClientRules#HANGED_HEAD_PITCH} in line with the body, whatever the victim looks at, so the neck loop
 * the renderer draws in that same frame sits under the jaw. Same seam as the Partygoer carry
 * ({@code PartygoerCarriedPoseMixin}); both wrap the same call and chain.
 * 被套绳吊起的玩家骑乘在套绳上（由载具把它固定在半空），但画成站姿：{@code LivingEntityRenderer.render} 中第一次
 * {@code hasVehicle()}（写入 {@code model.riding} 的那次）对 {@link NooseEntity} 的乘客返回 false，因此双腿与双臂自然下垂。
 * 之后控制肢体摆动的 {@code hasVehicle()} 保持原样，肢体角度与速度仍为 0，不会摆动。头部固定前倾
 * {@link NooseClientRules#HANGED_HEAD_PITCH}、与身体同向绘制（与受害者实际看向何处无关），使渲染器按同一坐标系绘制的颈部绳圈
 * 正好兜在下颌下。与派对客抱人（{@code PartygoerCarriedPoseMixin}）使用同一接缝；
 * 两者包装同一调用并串联。
 */
@Mixin(LivingEntityRenderer.class)
public abstract class NooseHangedPoseMixin {
    @WrapOperation(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;hasVehicle()Z", ordinal = 0)
    )
    private boolean sparkdlc$hangedIsNotSitting(LivingEntity entity, Operation<Boolean> original) {
        return original.call(entity) && !(entity.getVehicle() instanceof NooseEntity);
    }

    @WrapOperation(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/entity/model/EntityModel;setAngles(Lnet/minecraft/entity/Entity;FFFFF)V")
    )
    private void sparkdlc$hangedHeadDroops(EntityModel<?> model, Entity entity, float limbAngle, float limbDistance,
                                           float animationProgress, float headYaw, float headPitch,
                                           Operation<Void> original) {
        if (entity.getVehicle() instanceof NooseEntity) {
            original.call(model, entity, limbAngle, limbDistance, animationProgress, 0.0F,
                    NooseClientRules.HANGED_HEAD_PITCH);
            return;
        }
        original.call(model, entity, limbAngle, limbDistance, animationProgress, headYaw, headPitch);
    }
}
