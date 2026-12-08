/*
 * Derived from StarRailExpress ItemInHandRendererRivalBladeMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.rivallongblade;

import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeAnimations;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeKatanaCurves;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeMoves;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladePoses;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-person blade angle of the awakened Rival Longblade, the companion of the arm poses of
 * {@code RivalLongbladeBipedPoseMixin}: in the hand's frame, at {@code HeldItemRenderer.renderItem} HEAD for the
 * third-person modes only, the blade turns with the clash lock, the guard or the current move (StarRailExpress's
 * angles). Keyed on the stack being drawn, so a blade Wathe displays as something else is left alone.
 * 觉醒对立长刀的第三人称刀身角度，配合 {@code RivalLongbladeBipedPoseMixin} 的手臂姿势：在手部坐标系中、
 * {@code HeldItemRenderer.renderItem} HEAD 处（仅第三人称模式），刀身随拼刀锁刃、格挡或当前招式转动（角度沿用
 * StarRailExpress）。以正在绘制的物品堆为准，因此被 Wathe 显示为其他物品的刀不受影响。
 */
@Mixin(HeldItemRenderer.class)
public abstract class RivalLongbladeThirdPersonItemMixin {
    @Inject(method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"))
    private void sparkdlc$rivalThirdPersonBlade(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
                                                boolean leftHanded, MatrixStack matrices,
                                                VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (mode != ModelTransformationMode.THIRD_PERSON_RIGHT_HAND
                && mode != ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || !RivalLongbladePoses.isAwakened(stack)) {
            return;
        }
        Hand hand = RivalLongbladePoses.handOf(entity, leftHanded ? Arm.LEFT : Arm.RIGHT);
        int side = leftHanded ? -1 : 1;
        if (RivalLongbladePoses.clashIn(entity, hand)) {
            RivalLongbladeKatanaCurves.applyThirdPersonBlockItem(matrices, 1.0F, side);
            return;
        }
        float raise = RivalLongbladePoses.guardRaise(entity, hand, RivalLongbladePoses.tickDelta());
        if (raise > 0.0F) {
            RivalLongbladeKatanaCurves.applyThirdPersonBlockItem(matrices, raise, side);
            return;
        }
        float progress = RivalLongbladePoses.swingIn(entity, hand);
        if (progress >= 0.0F) {
            RivalLongbladeMoves.applyThirdPersonMoveItem(matrices,
                    RivalLongbladeAnimations.swingMove(entity.getUuid()), progress, side);
        }
    }
}
