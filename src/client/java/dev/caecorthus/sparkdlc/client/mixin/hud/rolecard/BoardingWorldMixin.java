package dev.caecorthus.sparkdlc.client.mixin.hud.rolecard;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caecorthus.sparkdlc.client.hud.rolecard.BoardingHud;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Gate only the main view's world pass. Wathe's HUD, the boarding shot and other camera passes still run.
 * 只控制主视角的世界绘制，保留 Wathe 的 HUD、登车镜头和其他相机的绘制。
 */
@Mixin(GameRenderer.class)
public abstract class BoardingWorldMixin {
    @WrapWithCondition(
            method = "render(Lnet/minecraft/client/render/RenderTickCounter;Z)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/GameRenderer;renderWorld(Lnet/minecraft/client/render/RenderTickCounter;)V")
    )
    private boolean sparkdlc$renderBoardingBackground(GameRenderer renderer, RenderTickCounter ticks) {
        return BoardingHud.shouldRenderWorld();
    }
}
