/*
 * Derived from StarRailExpress SackGhostHandRenderMixin and SackGhostRenderer (drawFirstPerson) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostFormRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code InGameHud.render} HEAD, under every HUD layer (the fallback point of {@code TimeStopHudFallbackMixin}): the
 * light mist at the lower screen edges of the realm ghost's / the shade's own first-person view. It stands where the
 * hidden hands were ({@code SackGhostGameRendererMixin}), so it is drawn before the HUD and never covers it.
 * {@code SackGhostFormRenderer#renderEdgeMist} returns after one flags read for everyone else.
 * {@code InGameHud.render} 的 HEAD，位于所有 HUD 层之下（与 {@code TimeStopHudFallbackMixin} 的回退位置相同）：里世界鬼形态 / 鬼影自己
 * 第一人称视角下屏幕下缘的轻雾。它出现在被隐藏的手原本的位置（{@code SackGhostGameRendererMixin}），因此先于 HUD 绘制，从不遮挡 HUD。
 * 对其他所有人，{@code SackGhostFormRenderer#renderEdgeMist} 读取一次标记后即返回。
 */
@Mixin(InGameHud.class)
public abstract class SackGhostEdgeMistHudMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void sparkdlc$renderSackGhostEdgeMist(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        SackGhostFormRenderer.renderEdgeMist(context, tickCounter.getTickDelta(true));
    }
}
