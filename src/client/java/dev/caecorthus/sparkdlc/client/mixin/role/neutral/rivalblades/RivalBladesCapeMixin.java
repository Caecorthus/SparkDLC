package dev.caecorthus.sparkdlc.client.mixin.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesCloakFeature;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.CapeFeatureRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides the vanilla cape of a player who wears the Rival Blades cloak, so the two never overlap.
 * 穿着对立双刃披风的玩家不再绘制原版披风，两者不会重叠。
 */
@Mixin(CapeFeatureRenderer.class)
public abstract class RivalBladesCapeMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/client/network/AbstractClientPlayerEntity;FFFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$hideCapeUnderRivalCloak(MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                                  int light, AbstractClientPlayerEntity player, float limbAngle,
                                                  float limbDistance, float tickDelta, float animationProgress,
                                                  float headYaw, float headPitch, CallbackInfo ci) {
        if (RivalBladesCloakFeature.wears(player)) {
            ci.cancel();
        }
    }
}
