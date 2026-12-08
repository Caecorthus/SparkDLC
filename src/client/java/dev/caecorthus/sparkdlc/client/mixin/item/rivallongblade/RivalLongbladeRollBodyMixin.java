/*
 * Derived from StarRailExpress RivalBladeRollPlayerMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.rivallongblade;

import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeAnimations;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeMoves;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-person dodge roll of a duellist (the actor of a {@code FX_DODGE} CombatFx): a full forward roll,
 * {@code turn = 360·smoothstep(p)}, about a pivot 0.85 above the feet, turned to face the roll direction so every roll
 * reads as a forward roll. Matrix only, at {@code setupTransforms} TAIL (after vanilla's body yaw, before
 * {@code PlayerEntityRenderer}'s swim / glide lean): no hitbox or model part changes, so EMF poses are untouched.
 * 决斗者的第三人称闪避翻滚（{@code FX_DODGE} 战斗特效的施放者）：绕脚上方 0.85 处的枢轴整周前滚
 * {@code turn = 360·smoothstep(p)}，先转向翻滚方向，因此无论朝哪翻滚看起来都是前滚。只改矩阵，位于 {@code setupTransforms} TAIL
 * （原版身体朝向之后、{@code PlayerEntityRenderer} 游泳 / 滑翔倾斜之前）：不改碰撞箱与模型部件，EMF 姿势不受影响。
 */
@Mixin(LivingEntityRenderer.class)
public abstract class RivalLongbladeRollBodyMixin {
    @Inject(method = "setupTransforms", at = @At("TAIL"))
    private void sparkdlc$rivalLongbladeRoll(LivingEntity entity, MatrixStack matrices, float animationProgress,
                                             float bodyYaw, float tickDelta, float scale, CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayerEntity)) {
            return;
        }
        float progress = RivalLongbladeAnimations.rollProgress(entity.getUuid());
        if (progress < 0.0F) {
            return;
        }
        Vec3d dir = RivalLongbladeAnimations.rollDirection(entity.getUuid());
        if (dir == null || dir.horizontalLengthSquared() < 1.0E-6) {
            return;
        }
        float rollYaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(bodyYaw - rollYaw));
        matrices.translate(0.0F, 0.85F, 0.0F);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(RivalLongbladeMoves.rollTurn(progress)));
        matrices.translate(0.0F, -0.85F, 0.0F);
    }
}
