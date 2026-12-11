/*
 * Derived from StarRailExpress OraGoldArmRenderer, OraGoldArmFeatureRenderer and the jojo client mixins at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.orafist;

import dev.caecorthus.sparkdlc.client.item.orafist.OraFistArms;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-person flurry: while a player's Ora Fist rush runs (the synced side of {@code sparkdlc:ora_fist}), both arms
 * punch in turn. Applied at the end of the biped pose, before the player model copies the arms to the sleeves.
 * 第三人称连打：玩家的欧拉连打进行时（{@code sparkdlc:ora_fist} 同步的状态），双臂轮流出拳。在双足模型姿势的末尾应用，早于玩家模型
 * 把手臂复制到袖子。
 */
@Mixin(BipedEntityModel.class)
public abstract class OraFistRushPoseMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightArm;

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void sparkdlc$oraFistFlurry(T entity, float limbAngle, float limbDistance, float animationProgress,
                                        float headYaw, float headPitch, CallbackInfo ci) {
        if (OraFistArms.isRushing(entity)) {
            OraFistArms.poseFlurry(rightArm, animationProgress, true);
            OraFistArms.poseFlurry(leftArm, animationProgress, false);
        }
    }
}
