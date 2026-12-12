package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.mapedit.MapSceneryClient;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;

/** Keep Wathe's night fog color independent of the fixed train-terrain renderer. */
@Mixin(BackgroundRenderer.class)
public abstract class MapSceneryFogColorMixin {
    @WrapMethod(method = "render")
    private static void sparkdlc$sceneryFogColor(Camera camera, float tickDelta, ClientWorld world,
                                                int viewDistance, float skyDarkness, Operation<Void> original) {
        MapSceneryClient.beginEffects();
        try { original.call(camera, tickDelta, world, viewDistance, skyDarkness); }
        finally { MapSceneryClient.endEffects(); }
    }
}
