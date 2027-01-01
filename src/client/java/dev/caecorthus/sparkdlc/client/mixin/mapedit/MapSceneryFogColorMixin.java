package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.mapedit.MapEnvironmentClient;
import dev.caecorthus.sparkdlc.client.mapedit.MapSceneryClient;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep Wathe's night fog color independent of the fixed train-terrain renderer. */
@Mixin(BackgroundRenderer.class)
public abstract class MapSceneryFogColorMixin {
    // Replace only the air sample, before vanilla blends sky, weather and status effects.
    // 只调整空气中的雾色采样，保留原版后续的天空、天气与状态效果混合。
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/CubicSampler;sampleColor(Lnet/minecraft/util/math/Vec3d;"
                    + "Lnet/minecraft/util/CubicSampler$RgbFetcher;)Lnet/minecraft/util/math/Vec3d;"))
    private static Vec3d sparkdlc$mapNightFog(Vec3d color, Camera camera, float tickDelta, ClientWorld world,
                                               int viewDistance, float skyDarkness) {
        return MapEnvironmentClient.nightFogColor(world, color);
    }

    @WrapMethod(method = "render")
    private static void sparkdlc$sceneryFogColor(Camera camera, float tickDelta, ClientWorld world,
                                                int viewDistance, float skyDarkness, Operation<Void> original) {
        MapSceneryClient.beginEffects();
        try { original.call(camera, tickDelta, world, viewDistance, skyDarkness); }
        finally { MapSceneryClient.endEffects(); }
    }
}
