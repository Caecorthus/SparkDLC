package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.mapedit.MapSceneryClient;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wrap Wathe's fog selection so hiding the old train scenery does not select the stationary distance.
 * Let Wathe apply fog before terrain culling and keep its blindness and vanilla fallbacks intact.
 * 在 Wathe 选择雾距时恢复实际行进状态，避免隐藏旧外景导致地形误用静止距离。保留失明与原版雾的处理。
 */
@Mixin(value = WorldRenderer.class, priority = 1100)
public abstract class MapSceneryFogDistanceMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/BackgroundRenderer;applyFog(Lnet/minecraft/client/render/Camera;"
                    + "Lnet/minecraft/client/render/BackgroundRenderer$FogType;FZF)V"))
    private void sparkdlc$sceneryFogDistance(Camera camera, BackgroundRenderer.FogType type, float viewDistance,
                                              boolean thickFog, float tickDelta, Operation<Void> original) {
        MapSceneryClient.beginEffects();
        try { original.call(camera, type, viewDistance, thickFog, tickDelta); }
        finally { MapSceneryClient.endEffects(); }
    }
}
