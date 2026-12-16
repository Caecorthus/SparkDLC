package dev.caecorthus.sparkdlc.client.mixin.item.handcuffs;

import dev.caecorthus.sparkdlc.client.item.handcuffs.CuffedPose;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ties a cuffed player's arms behind the back ({@link CuffedPose}). TAIL of {@code BipedEntityModel#setAngles} runs
 * after vanilla's arm poses, Wathe's gun hold ({@code positionRightArm/LeftArm} TAIL), the sneak lean and the idle
 * sway, and before {@code PlayerEntityModel#setAngles} copies the arms onto the sleeves and the armour layer copies
 * the biped state, so sleeves and armour follow. Priority 1500 puts it after the other poses on this TAIL (the lit
 * flashlight, the Ora Fist rush and the Rival Longblade, all at the default 1000): tied arms win. Neither
 * {@code getArmPose} (Wathe's gun hold ignores it) nor {@code positionRightArm/LeftArm} (the Blind's gate replaces
 * them for other players) would do: this hook is not gated, so a Blind viewer sees the tied arms too.
 * 把被铐玩家的双臂反绑在背后（{@link CuffedPose}）。{@code BipedEntityModel#setAngles} 的 TAIL 晚于原版手臂姿势、Wathe 的持枪姿势
 * （{@code positionRightArm/LeftArm} 的 TAIL）、潜行前倾与待机晃动，并早于 {@code PlayerEntityModel#setAngles} 把手臂复制到袖子、
 * 盔甲层复制双足模型状态，因此袖子与盔甲同步跟随。优先级 1500 使其排在同一 TAIL 上其他姿势之后（已开启的手电、欧拉连打与对立
 * 长刀，均为默认的 1000）：反绑的双臂优先。{@code getArmPose}（Wathe 的持枪姿势无视它）与 {@code positionRightArm/LeftArm}
 * （盲人的闸门会为其他玩家替换它们）都不合适：这个钩子不受闸门约束，因此盲人观察者同样看到反绑的双臂。
 */
@Mixin(value = BipedEntityModel.class, priority = 1500)
public abstract class CuffedArmPoseMixin {
    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void sparkdlc$tieCuffedArms(LivingEntity entity, float limbAngle, float limbDistance,
                                        float animationProgress, float headYaw, float headPitch, CallbackInfo ci) {
        CuffedPose.apply((BipedEntityModel<?>) (Object) this, entity);
    }
}
