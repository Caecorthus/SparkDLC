package dev.caecorthus.sparkdlc.client.mixin.role.jiahao.sphinxhao;

import dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao.SphinxHaoDanceRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Clear only the client's two visual swim samples. Otherwise the last upright beat is followed by a second,
 * vanilla rise from prone as the accumulated lean fades out. The synced pose and the camera never change.
 * 只清掉客户端游泳动画的前后两帧，避免街舞收势后又趴下起身一次。实际姿势与镜头仍由原版处理。
 */
@Mixin(LivingEntity.class)
public abstract class SphinxHaoDanceLeanMixin {
    @Shadow private float leaningPitch;
    @Shadow private float lastLeaningPitch;

    @Inject(method = "updateLeaningPitch", at = @At("TAIL"))
    private void sparkdlc$skipDanceLean(CallbackInfo ci) {
        if (leaningPitch > 0 && (Object) this instanceof AbstractClientPlayerEntity player
                && SphinxHaoDanceRenderer.remaining(player) > 0) {
            lastLeaningPitch = leaningPitch = 0;
        }
    }
}
