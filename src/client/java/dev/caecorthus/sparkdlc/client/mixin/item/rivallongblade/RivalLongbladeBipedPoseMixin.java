/*
 * Derived from StarRailExpress HumanoidModelRivalBladeMixin and RivalBladeRollModelMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.rivallongblade;

import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeAnimations;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeMoves;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladePoses;
import dev.caecorthus.sparkdlc.client.item.rivallongblade.RivalLongbladeKatanaCurves;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-person body of the awakened Rival Longblade ({@code RivalLongbladePoses}), every part written inside
 * {@code setAngles}, before EMF animates (the house's second posing pattern, as the Savior lightsaber's; no vanilla
 * {@code ArmPose} draws these swings):
 * <ul>
 * <li>{@code positionRightArm} / {@code positionLeftArm} TAIL: the blade arm takes the clash lock (block pose with a
 * tremor), the guard, or the current combo / heavy swing; StarRailExpress's angles. The Blind gate (priority 2000)
 * wraps these methods, so while it suppresses a player nothing here runs.</li>
 * <li>{@code animateArms} HEAD: vanilla's attack-swing arm and body twist are cancelled while the swinging hand holds
 * an awakened blade; the move animation is the swing.</li>
 * <li>{@code setAngles} TAIL (of {@code BipedEntityModel}, which {@code PlayerEntityModel.setAngles} calls first and
 * then copies sleeves, pants and jacket from): the dodge roll's tuck, {@code curl = sin(πp)} on head, body, arms and
 * legs; the hat is copied here because vanilla copied it before this point.</li>
 * </ul>
 *
 * 觉醒对立长刀的第三人称身体姿势（{@code RivalLongbladePoses}），所有部件都在 {@code setAngles} 之内、EMF 动画之前写入（本模组的
 * 第二种摆姿方式，与救世主光剑相同；原版没有能画出这些挥刀的 {@code ArmPose}）：
 * <ul>
 * <li>{@code positionRightArm} / {@code positionLeftArm} TAIL：持刀手臂采用拼刀锁刃（带抖动的格挡姿势）、格挡或当前连招 / 重击挥刀；
 * 角度沿用 StarRailExpress。盲人闸门（优先级 2000）包裹这两个方法，因此它屏蔽某名玩家时这里不会执行。</li>
 * <li>{@code animateArms} HEAD：挥手的那只手持觉醒长刀时，取消原版攻击挥臂与身体扭转；招式动画就是挥刀。</li>
 * <li>{@code setAngles} TAIL（{@code BipedEntityModel} 的，{@code PlayerEntityModel.setAngles} 先调用它，再从中复制袖子、裤腿与
 * 外套）：闪避翻滚的收身，{@code curl = sin(πp)} 作用于头、身体、手臂与腿；帽子层在此之前已被原版复制，所以这里重新复制。</li>
 * </ul>
 */
@Mixin(BipedEntityModel.class)
public abstract class RivalLongbladeBipedPoseMixin<T extends LivingEntity> {
    @Shadow
    @Final
    public ModelPart head;

    @Shadow
    @Final
    public ModelPart hat;

    @Shadow
    @Final
    public ModelPart body;

    @Shadow
    @Final
    public ModelPart rightArm;

    @Shadow
    @Final
    public ModelPart leftArm;

    @Shadow
    @Final
    public ModelPart rightLeg;

    @Shadow
    @Final
    public ModelPart leftLeg;

    @Inject(method = "positionRightArm(Lnet/minecraft/entity/LivingEntity;)V", at = @At("TAIL"))
    private void sparkdlc$rivalLongbladeRightArm(T entity, CallbackInfo ci) {
        sparkdlc$poseBladeArm(entity, this.rightArm, Arm.RIGHT);
    }

    @Inject(method = "positionLeftArm(Lnet/minecraft/entity/LivingEntity;)V", at = @At("TAIL"))
    private void sparkdlc$rivalLongbladeLeftArm(T entity, CallbackInfo ci) {
        sparkdlc$poseBladeArm(entity, this.leftArm, Arm.LEFT);
    }

    @Unique
    private void sparkdlc$poseBladeArm(T entity, ModelPart arm, Arm side) {
        Hand hand = RivalLongbladePoses.handOf(entity, side);
        if (!RivalLongbladePoses.awakenedIn(entity, hand)) {
            return;
        }
        int sign = side == Arm.RIGHT ? 1 : -1;
        float tickDelta = RivalLongbladePoses.tickDelta();
        if (RivalLongbladePoses.clashIn(entity, hand)) {
            float[] r = RivalLongbladeMoves.thirdPersonClashArm(entity.age + tickDelta);
            sparkdlc$set(arm, r[0], r[1] * sign, r[2] * sign);
            return;
        }
        float raise = RivalLongbladePoses.guardRaise(entity, hand, tickDelta);
        if (raise > 0.0F) {
            float[] r = RivalLongbladeKatanaCurves.thirdPersonBlock(raise);
            sparkdlc$set(arm, r[0], r[1] * sign, r[2] * sign);
            return;
        }
        float progress = RivalLongbladePoses.swingIn(entity, hand);
        if (progress >= 0.0F) {
            int move = RivalLongbladeAnimations.swingMove(entity.getUuid());
            float[] r = RivalLongbladeMoves.thirdPersonMoveArm(move, progress, sign, this.head.pitch);
            sparkdlc$set(arm, r[0], r[1], r[2]);
        }
    }

    @Unique
    private static void sparkdlc$set(ModelPart arm, float pitch, float yaw, float roll) {
        arm.pitch = pitch;
        arm.yaw = yaw;
        arm.roll = roll;
    }

    @Inject(method = "animateArms", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$rivalLongbladeNoVanillaSwing(T entity, float animationProgress, CallbackInfo ci) {
        if (((BipedEntityModel<?>) (Object) this).handSwingProgress > 0.0F
                && entity.preferredHand != null
                && RivalLongbladePoses.awakenedIn(entity, entity.preferredHand)) {
            ci.cancel();
        }
    }

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void sparkdlc$rivalLongbladeRollTuck(T entity, float limbAngle, float limbDistance, float animationProgress,
                                                 float headYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof PlayerEntity)) {
            return;
        }
        float progress = RivalLongbladeAnimations.rollProgress(entity.getUuid());
        if (progress < 0.0F) {
            return;
        }
        float curl = RivalLongbladeMoves.rollCurl(progress);
        if (curl <= 0.001F) {
            return;
        }
        this.head.pitch += 0.6F * curl;
        this.body.pitch += 0.25F * curl;
        this.rightArm.pitch -= 1.7F * curl;
        this.leftArm.pitch -= 1.7F * curl;
        this.rightArm.roll = 0.2F * curl;
        this.leftArm.roll = -0.2F * curl;
        this.rightLeg.pitch -= 1.2F * curl;
        this.leftLeg.pitch -= 1.2F * curl;
        this.hat.copyTransform(this.head);
    }
}
