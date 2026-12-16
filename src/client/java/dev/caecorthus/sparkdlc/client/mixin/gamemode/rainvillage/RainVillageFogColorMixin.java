package dev.caecorthus.sparkdlc.client.mixin.gamemode.rainvillage;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.gamemode.rainvillage.RainVillageUnderworldLook;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Tints the fog of the underworld of a Rain-Prayer Village round where vanilla samples the biome's: the branch for
 * open air only, so water and lava keep their fog, and ahead of the rain, Blindness, Darkness and night-vision steps,
 * which go on from this colour.
 * 在原版采样生物群系雾色处为祈雨村对局的里世界染色：只有身处空气中的分支，因此水与岩浆保留自己的雾；且位于雨、失明、黑暗与夜视
 * 各步骤之前，它们在此颜色上继续处理。
 */
@Mixin(BackgroundRenderer.class)
public abstract class RainVillageFogColorMixin {
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/CubicSampler;sampleColor(Lnet/minecraft/util/math/Vec3d;"
                    + "Lnet/minecraft/util/CubicSampler$RgbFetcher;)Lnet/minecraft/util/math/Vec3d;"), require = 0)
    private static Vec3d sparkdlc$underworldFogColor(Vec3d vanilla,
                                                     @Local(argsOnly = true, ordinal = 0) float tickDelta) {
        return RainVillageUnderworldLook.fogColor(vanilla, tickDelta);
    }
}
