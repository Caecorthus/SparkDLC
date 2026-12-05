package dev.caecorthus.sparkdlc.client.mixin.item.noose;

import dev.caecorthus.sparkdlc.client.item.noose.NooseStrangleView;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code InGameHud.render} HEAD, under every HUD layer: the hanged victim's grey tint and vignette, drawn only while the
 * strangle post pass cannot run (an Iris shader pack, or a failed shader load); the Riftwalker grey view's fallback
 * point ({@code RiftSessionInGameHudMixin}). It shows with F1 too, as the post pass would.
 * {@code InGameHud.render} 的 HEAD，位于所有 HUD 层之下：被吊受害者的灰色叠层与暗角，仅在勒杀后处理无法运行时绘制（Iris
 * 光影包或着色器加载失败）；与裂隙行者灰色视图的回退位置相同（{@code RiftSessionInGameHudMixin}）。与后处理一样，按 F1 时也显示。
 */
@Mixin(InGameHud.class)
public abstract class NooseStrangleHudFallbackMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void sparkdlc$renderNooseStrangleFallback(DrawContext context, RenderTickCounter tickCounter,
                                                      CallbackInfo ci) {
        NooseStrangleView.renderHudFallback(context, tickCounter.getTickDelta(true));
    }
}
