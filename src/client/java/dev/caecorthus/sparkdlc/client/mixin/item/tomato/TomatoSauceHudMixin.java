package dev.caecorthus.sparkdlc.client.mixin.item.tomato;

import dev.caecorthus.sparkdlc.client.item.tomato.TomatoSauceOverlay;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the tomato sauce first in the HUD pass, where the Perfumer's overlays are drawn
 * ({@code PerfumerOverlayHudMixin}): over the world, under the hotbar, the chat, every other HUD layer and every
 * screen. GameRenderer calls {@code InGameHud.render} even with F1, and this HEAD sits outside vanilla's hudHidden
 * gate, so F1 cannot wipe the sauce off. Listed after the other HEAD overlays, so the sauce lies over them. All gates
 * are in {@link TomatoSauceOverlay#render}; a player without sauce costs one component read.
 * 在 HUD 阶段最先绘制番茄酱，与调香师覆盖层的位置相同（{@code PerfumerOverlayHudMixin}）：位于世界画面之上，快捷栏、聊天、其他所有
 * HUD 层与所有界面之下。GameRenderer 在按下 F1 时仍会调用 {@code InGameHud.render}，而此 HEAD 位于原版 hudHidden 门控之外，因此 F1
 * 擦不掉番茄酱。列在其他 HEAD 覆盖层之后，因此番茄酱盖在它们上面。所有门槛都在 {@link TomatoSauceOverlay#render} 中；没有番茄酱的
 * 玩家只花费一次组件读取。
 */
@Mixin(InGameHud.class)
public abstract class TomatoSauceHudMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V",
            at = @At("HEAD")
    )
    private void sparkdlc$renderTomatoSauce(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        TomatoSauceOverlay.render(context, tickCounter.getTickDelta(true));
    }
}
