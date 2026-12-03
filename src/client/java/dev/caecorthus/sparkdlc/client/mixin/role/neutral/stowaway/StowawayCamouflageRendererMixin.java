package dev.caecorthus.sparkdlc.client.mixin.role.neutral.stowaway;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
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

/** Render-only compression in the player's local Z axis. / 仅渲染时压缩玩家模型本地 Z 轴。 */
@Mixin(PlayerEntityRenderer.class)
public abstract class StowawayCamouflageRendererMixin {
    @ModifyReturnValue(method = "getTexture(Lnet/minecraft/client/network/AbstractClientPlayerEntity;)Lnet/minecraft/util/Identifier;",
            at = @At("RETURN"))
    private Identifier sparkdlc$camouflageSkin(Identifier original, AbstractClientPlayerEntity player) {
        return StowawayCamouflageTextures.texture(player, original);
    }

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
