package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm.SackGhostRealmFx;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code InGameHud.render} HEAD, under every HUD layer: the Sack Ghost realm's dark-red breathing screen edge, and
 * the vignette that stands in for the realm's post shader while that cannot run (an Iris shader pack, or a failed
 * shader load); the time stop's fallback point ({@code TimeStopHudFallbackMixin}).
 * {@code InGameHud.render} 的 HEAD，位于所有 HUD 层之下：布袋鬼里世界的暗红呼吸屏幕边缘，以及后处理着色器无法运行时（Iris 光影包或
 * 着色器加载失败）代替它的暗角；与时停的回退位置相同（{@code TimeStopHudFallbackMixin}）。
 */
@Mixin(InGameHud.class)
public abstract class SackGhostRealmHudEdgeMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void sparkdlc$renderSackGhostRealmEdge(DrawContext context, RenderTickCounter tickCounter,
                                                   CallbackInfo ci) {
        SackGhostRealmFx.renderEdge(context, tickCounter.getTickDelta(false));
    }
}
