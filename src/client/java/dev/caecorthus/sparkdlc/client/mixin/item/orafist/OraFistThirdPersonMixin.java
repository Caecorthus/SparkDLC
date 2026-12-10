/*
 * Derived from StarRailExpress OraGoldArmRenderer, OraGoldArmFeatureRenderer and the jojo client mixins at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.item.orafist;

import dev.caecorthus.sparkdlc.client.item.orafist.OraFistArms;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third person: a held Ora Fist is not drawn in the hand; the gold arm layer ({@code OraFistArmFeature}) is its look.
 * 第三人称：手持的欧拉一拳不画在手里；它的外观是金色手臂层（{@code OraFistArmFeature}）。
 */
@Mixin(HeldItemFeatureRenderer.class)
public abstract class OraFistThirdPersonMixin {
    @Inject(
            method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;Lnet/minecraft/util/Arm;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$hideHeldOraFist(LivingEntity entity, ItemStack stack,
                                          ModelTransformationMode transformationMode, Arm arm, MatrixStack matrices,
                                          VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (OraFistArms.isFist(stack)) {
            ci.cancel();
        }
    }
}
