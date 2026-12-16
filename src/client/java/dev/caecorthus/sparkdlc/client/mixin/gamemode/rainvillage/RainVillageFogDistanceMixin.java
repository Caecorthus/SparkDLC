package dev.caecorthus.sparkdlc.client.mixin.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.client.gamemode.rainvillage.RainVillageUnderworldLook;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pulls the terrain fog in for the underworld of a Rain-Prayer Village round, at the call site
 * {@code SackGhostRealmFogMixin} uses and for its reason: Sodium overwrites the body of {@code setupTerrain}, not the
 * call. Both only ever shorten the fog, so their order does not matter. {@code require = 0}: the fog is cosmetic.
 * 为祈雨村对局的里世界拉近地形雾，注入点与理由同 {@code SackGhostRealmFogMixin}：Sodium 覆写的是 {@code setupTerrain} 的方法体，
 * 而不是这次调用。两者都只会缩短雾，因此先后顺序无关紧要。{@code require = 0}：雾只是表现层。
 */
@Mixin(WorldRenderer.class)
public abstract class RainVillageFogDistanceMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;"
            + "setupTerrain(Lnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/Frustum;ZZ)V"),
            require = 0)
    private void sparkdlc$applyUnderworldFog(CallbackInfo ci) {
        RainVillageUnderworldLook.beforeTerrainSetup();
    }
}
