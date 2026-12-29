package dev.caecorthus.sparkdlc.client.mixin.role.jiahao.sphinxhao;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao.SphinxHaoDanceRenderer;
import dev.caecorthus.sparkdlc.client.trait.render.ChildishPlayerRendering;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Between vanilla animation and drawing, including the held items. Restore the shared model before drawing labels.
 * 原版算完姿势后再接管玩家和手持物的绘制，姓名牌绘制前还原复用的模型。第一人称单独绘制手臂时不走此路径。
 */
@Mixin(LivingEntityRenderer.class)
public abstract class SphinxHaoDancePoseMixin {
    @Inject(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/model/EntityModel;setAngles(Lnet/minecraft/entity/Entity;FFFFF)V", shift = At.Shift.AFTER)
    )
    private void sparkdlc$poseDance(LivingEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                                     VertexConsumerProvider consumers, int light, CallbackInfo ci,
                                     @Share("danceRestore") LocalRef<Runnable> restore) {
        if (entity instanceof AbstractClientPlayerEntity player && (Object) this instanceof PlayerEntityRenderer renderer) {
            restore.set(SphinxHaoDanceRenderer.pose(player, renderer.getModel(), matrices, tickDelta));
        }
    }

    @WrapWithCondition(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/feature/FeatureRenderer;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/entity/Entity;FFFFFF)V")
    )
    private boolean sparkdlc$skipDanceCape(FeatureRenderer<?, ?> layer, MatrixStack matrices,
                                            VertexConsumerProvider consumers, int light, Entity entity,
                                            float limbAngle, float limbDistance, float tickDelta, float progress,
                                            float headYaw, float headPitch, @Share("danceRestore") LocalRef<Runnable> restore) {
        return restore.get() == null || !ChildishPlayerRendering.isCapeLayer(layer.getClass());
    }

    @Inject(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;pop()V")
    )
    private void sparkdlc$restoreDance(CallbackInfo ci, @Share("danceRestore") LocalRef<Runnable> restore) {
        if (restore.get() != null) {
            restore.get().run();
        }
    }
}
