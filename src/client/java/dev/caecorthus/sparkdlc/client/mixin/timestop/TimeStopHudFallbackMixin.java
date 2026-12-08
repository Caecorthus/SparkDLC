package dev.caecorthus.sparkdlc.client.mixin.timestop;

import dev.caecorthus.sparkdlc.client.timestop.TimeStopScreenFilter;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code InGameHud.render} HEAD, under every HUD layer: the time stop's grey veil, drawn only while its post pass
 * cannot run (an Iris shader pack, or a failed shader load); the Noose view's fallback point
 * ({@code NooseStrangleHudFallbackMixin}).
 * {@code InGameHud.render} 的 HEAD，位于所有 HUD 层之下：时停的灰色叠层，仅在其后处理无法运行时绘制（Iris 光影包或着色器加载
 * 失败）；与套绳视图的回退位置相同（{@code NooseStrangleHudFallbackMixin}）。
 */
@Mixin(InGameHud.class)
public abstract class TimeStopHudFallbackMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void sparkdlc$renderTimeStopFallback(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        TimeStopScreenFilter.renderHudFallback(context, tickCounter.getTickDelta(true));
    }
}
