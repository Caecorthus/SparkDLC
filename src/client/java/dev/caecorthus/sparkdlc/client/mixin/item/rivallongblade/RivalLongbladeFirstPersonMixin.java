/*
 * Derived from StarRailExpress ItemInHandRendererRivalBladeMixin and RivalBladeRollHandMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.rivallongblade;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeAnimations;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeKatanaCurves;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeMoves;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladePoses;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First-person poses of the awakened Rival Longblade ({@code RivalLongbladePoses}) in
 * {@code HeldItemRenderer.renderFirstPersonItem}:
 * <ul>
 * <li>After the method's {@code matrices.push()}: the local player's dodge roll pulls the hands down,
 * {@code translate(0, -0.35c, 0.12c)} and {@code 15c°} about X. Inside the push, so each hand gets it once
 * (StarRailExpress applied it at HEAD, outside the push, where the main hand's offset leaked into the off hand's).</li>
 * <li>The idle branch's swing bob ({@code translate} ordinal 12) and {@code applySwingOffset} are skipped while a
 * swing or clash of ours runs on this hand; the move takes their place.</li>
 * <li>Item use with {@code UseAction.NONE} (the parry): its {@code applyEquipOffset} (ordinal 2) is applied at rest,
 * so the guard sits on the plain hand anchor {@code (side·0.56, −0.52, −0.72)} without the re-equip dip.</li>
 * <li>Before the general branch's {@code renderItem} (ordinal 1, the house hook of the blade stance and the rifles'
 * aim poses; each answers for its own item): clash lock with tremor (main hand), else guard
 * ({@code KatanaAnim.applyFirstPersonBlock}), else the current move. Spec §7.6 numbers.</li>
 * </ul>
 *
 * 觉醒对立长刀在 {@code HeldItemRenderer.renderFirstPersonItem} 中的第一人称姿势（{@code RivalLongbladePoses}）：
 * <ul>
 * <li>方法的 {@code matrices.push()} 之后：本机闪避翻滚把手往下收，{@code translate(0, -0.35c, 0.12c)} 并绕 X 轴 {@code 15c°}。位于
 * push 之内，因此每只手各应用一次（StarRailExpress 在 push 之外的 HEAD 应用，主手的偏移会漏到副手上）。</li>
 * <li>本模组的挥刀或拼刀在这只手上进行时，跳过闲置分支的挥手晃动（{@code translate} 序号 12）与 {@code applySwingOffset}，由招式代替。</li>
 * <li>{@code UseAction.NONE} 的物品使用（格挡）：其 {@code applyEquipOffset}（序号 2）按静止状态应用，格挡落在普通手部锚点
 * {@code (side·0.56, −0.52, −0.72)} 上，没有重新装备的下沉。</li>
 * <li>通用分支 {@code renderItem}（序号 1，刀架势与步枪瞄准姿势共用的注入点；各自只对自己的物品作答）之前：拼刀锁刃震颤（主手），否则
 * 格挡，否则当前招式。数值见规格 §7.6。</li>
 * </ul>
 */
@Mixin(HeldItemRenderer.class)
public abstract class RivalLongbladeFirstPersonMixin {
    @Inject(method = "renderFirstPersonItem",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;push()V",
                    ordinal = 0, shift = At.Shift.AFTER))
    private void sparkdlc$rivalRollHands(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                         float swingProgress, ItemStack item, float equipProgress,
                                         MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                         CallbackInfo ci) {
        if (player != MinecraftClient.getInstance().player) {
            return;
        }
        float progress = RivalLongbladeAnimations.rollProgress(player.getUuid());
        if (progress < 0.0F) {
            return;
        }
        float curl = RivalLongbladeMoves.rollCurl(progress);
        if (curl <= 0.001F) {
            return;
        }
        matrices.translate(0.0F, -0.35F * curl, 0.12F * curl);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(15.0F * curl));
    }

    @WrapOperation(method = "renderFirstPersonItem",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;translate(FFF)V",
                    ordinal = 12))
    private void sparkdlc$rivalNoSwingBob(MatrixStack matrices, float x, float y, float z, Operation<Void> original,
                                          @Local(argsOnly = true) AbstractClientPlayerEntity player,
                                          @Local(argsOnly = true) Hand hand) {
        if (!RivalLongbladePoses.replacesVanillaSwing(player, hand)) {
            original.call(matrices, x, y, z);
        }
    }

    @WrapOperation(method = "renderFirstPersonItem",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;applySwingOffset(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/util/Arm;F)V"))
    private void sparkdlc$rivalNoSwingOffset(HeldItemRenderer renderer, MatrixStack matrices, Arm arm,
                                             float swingProgress, Operation<Void> original,
                                             @Local(argsOnly = true) AbstractClientPlayerEntity player,
                                             @Local(argsOnly = true) Hand hand) {
        if (!RivalLongbladePoses.replacesVanillaSwing(player, hand)) {
            original.call(renderer, matrices, arm, swingProgress);
        }
    }

    @WrapOperation(method = "renderFirstPersonItem",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;applyEquipOffset(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/util/Arm;F)V",
                    ordinal = 2))
    private void sparkdlc$rivalGuardAnchor(HeldItemRenderer renderer, MatrixStack matrices, Arm arm,
                                           float equipProgress, Operation<Void> original,
                                           @Local(argsOnly = true) AbstractClientPlayerEntity player,
                                           @Local(argsOnly = true) Hand hand) {
        boolean guard = RivalLongbladePoses.guardRaise(player, hand, RivalLongbladePoses.tickDelta()) > 0.0F;
        original.call(renderer, matrices, arm, guard ? 0.0F : equipProgress);
    }

    @Inject(method = "renderFirstPersonItem",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
                    ordinal = 1, shift = At.Shift.BEFORE))
    private void sparkdlc$rivalFirstPersonPose(AbstractClientPlayerEntity player, float tickDelta, float pitch,
                                               Hand hand, float swingProgress, ItemStack item, float equipProgress,
                                               MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                               CallbackInfo ci) {
        if (!RivalLongbladePoses.isAwakened(item) || player.isUsingRiptide()) {
            return;
        }
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        int side = arm == Arm.RIGHT ? 1 : -1;
        if (RivalLongbladePoses.clashIn(player, hand)) {
            RivalLongbladeMoves.applyFirstPersonClash(matrices, side, player.age + tickDelta);
            return;
        }
        float raise = RivalLongbladePoses.guardRaise(player, hand, tickDelta);
        if (raise > 0.0F) {
            RivalLongbladeKatanaCurves.applyFirstPersonBlock(matrices, raise, side);
            return;
        }
        float progress = RivalLongbladePoses.swingIn(player, hand);
        if (progress >= 0.0F) {
            RivalLongbladeMoves.applyFirstPersonMove(matrices,
                    RivalLongbladeAnimations.swingMove(player.getUuid()), progress);
        }
    }
}
