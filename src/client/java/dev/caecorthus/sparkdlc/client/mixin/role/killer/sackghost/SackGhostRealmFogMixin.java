package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmFog;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pulls the terrain fog in for a non-killer inside an open Sack Ghost realm, right before the single
 * {@code setupTerrain} call in {@code WorldRenderer#render}, after vanilla's (or Wathe's wrapped)
 * {@code BackgroundRenderer#applyFog(FOG_TERRAIN)}. Targets the call site, which Sodium's {@code setupTerrain}
 * overwrite leaves in place (the Blind's and the blackout line vision's fog hooks use the same point; this one is off
 * whenever either of theirs is on: the Blind view, or Blindness). {@code require = 0}: the fog is cosmetic, so a
 * renderer mod that removes the call costs only the fog. A no-op outside a realm.
 * 在 {@code WorldRenderer#render} 中唯一一次 {@code setupTerrain} 调用之前（原版或 Wathe 包装后的
 * {@code BackgroundRenderer#applyFog(FOG_TERRAIN)} 之后），为身处布袋鬼里世界的非杀手拉近地形雾。注入点是调用处，Sodium 覆写
 * {@code setupTerrain} 方法体不影响它（盲人与熄灯线条视野的雾钩子用的是同一位置；它们任一生效时——盲人视图或失明——本钩子关闭）。
 * {@code require = 0}：雾只是表现层，渲染模组移除该调用时只会没有雾。没有里世界时不做任何事。
 */
@Mixin(WorldRenderer.class)
public abstract class SackGhostRealmFogMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;"
            + "setupTerrain(Lnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/Frustum;ZZ)V"),
            require = 0)
    private void sparkdlc$applySackGhostRealmFog(CallbackInfo ci) {
        SackGhostRealmFog.beforeTerrainSetup();
    }
}
