package dev.caecorthus.sparkdlc.client.mixin.mapedit;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.client.mapedit.MapSceneryClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;

/** Camera effects retain the inherited movement rules while only the old scenery draw is suppressed. */
@Mixin(Camera.class)
public abstract class MapSceneryCameraMixin {
    @WrapMethod(method = "update")
    private void sparkdlc$sceneryCameraEffects(BlockView area, Entity focusedEntity, boolean thirdPerson,
                                              boolean inverseView, float tickDelta, Operation<Void> original) {
        MapSceneryClient.beginEffects();
        try { original.call(area, focusedEntity, thirdPerson, inverseView, tickDelta); }
        finally { MapSceneryClient.endEffects(); }
    }
}
