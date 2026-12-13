package dev.caecorthus.sparkdlc.client.mixin.role.neutral.stowaway;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawayCamouflageTextures;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Render-only compression in the player's local Z axis, the camouflaged first-person arm and the hidden outer skin
 * layers. The world texture is {@link StowawayCamouflageSkinMixin} (a HEAD answer, so no hallucination or disguise
 * that returns early can replace it).
 * 仅渲染时压缩玩家模型本地 Z 轴、变色的第一人称手臂与隐藏外层皮肤。世界中的贴图见 {@link StowawayCamouflageSkinMixin}（HEAD
 * 作答，因此任何提前返回的幻觉或伪装都无法替换它）。
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class StowawayCamouflageRendererMixin {
    @ModifyExpressionValue(method = "renderArm",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/SkinTextures;texture()Lnet/minecraft/util/Identifier;"))
    private Identifier sparkdlc$camouflageArm(Identifier original,
            @Local(argsOnly = true) AbstractClientPlayerEntity player) {
        return StowawayCamouflageTextures.texture(player, original);
    }

    @Inject(method = "scale(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/util/math/MatrixStack;F)V",
            at = @At("TAIL"))
    private void sparkdlc$thinModel(AbstractClientPlayerEntity player, MatrixStack matrices, float amount, CallbackInfo ci) {
        if (StowawayCamouflageTextures.disguised(player)) matrices.scale(1.0F, 1.0F, 0.5F);
    }

    @Inject(method = "setModelPose", at = @At("TAIL"))
    private void sparkdlc$hideOuterSkin(AbstractClientPlayerEntity player, CallbackInfo ci) {
        if (!StowawayCamouflageTextures.disguised(player)) return;
        PlayerEntityModel<?> model = ((PlayerEntityRenderer) (Object) this).getModel();
        model.hat.visible = model.jacket.visible = false;
        model.leftSleeve.visible = model.rightSleeve.visible = false;
        model.leftPants.visible = model.rightPants.visible = false;
    }
}
