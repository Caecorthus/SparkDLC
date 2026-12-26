package dev.caecorthus.sparkdlc.client.mixin.role.civilian.attendant;

import dev.caecorthus.sparkdlc.client.role.civilian.attendant.flashlight.FlashlightLights;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * WorldRenderer and the first-person hand read packed light from the dispatcher. Apply the beam here, after the
 * individual renderer has resolved its light, even if another light source short-circuited EntityRenderer#getLight.
 * Only block light rises; sky light and any brighter value are kept. Client-only and visual: no gameplay state.
 * 世界实体和第一人称手部都从分发器取得打包光照。等各渲染器算完再叠加手电光，其他光源提前返回 EntityRenderer#getLight
 * 也不会漏掉。仅提升方块光，保留天空光和更亮的原值。仅客户端视觉效果，不涉及玩法状态。
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class FlashlightEntityLightMixin {
    @ModifyReturnValue(method = "getLight", at = @At("RETURN"))
    private int sparkdlc$applyFlashlightBlockLight(
            int packedLight, @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) float tickDelta
    ) {
        int blockLight = LightmapTextureManager.getBlockLightCoordinates(packedLight);
        int boosted = FlashlightLights.boostBlockLight(entity, tickDelta, blockLight);
        if (boosted == blockLight) {
            return packedLight;
        }
        return LightmapTextureManager.pack(boosted, LightmapTextureManager.getSkyLightCoordinates(packedLight));
    }
}
