/*
 * Derived from StarRailExpress SackGhostHandRenderMixin at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostFormRenderer;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player in any Sack Ghost form (realm ghost, shade, Shroud) sees no first-person hands and no held item:
 * {@code renderHand} is cancelled at HEAD, the seam the Black Raven's crow uses
 * ({@code BlackRavenCrowGameRendererMixin}), because a shader pack's own hand pass also goes through it. Swapping the
 * held stack for an empty one would still draw the arm. The light mist at the screen's lower edges that
 * StarRailExpress drew inside the hand pass is drawn on the HUD instead ({@code SackGhostEdgeMistHudMixin}). The first
 * statement is the gate: one flags read of the local player.
 * 处于任一布袋鬼形态（里世界鬼形态、鬼影、隐身）的玩家看不到第一人称的手与手持物：在 HEAD 取消 {@code renderHand}，与黑羽鸦乌鸦所用的
 * 接缝相同（{@code BlackRavenCrowGameRendererMixin}），因为光影包自己的手部绘制也经由它。只把手持物换成空物品仍会画出手臂。
 * StarRailExpress 在手部绘制里画的屏幕下缘轻雾改为画在 HUD 上（{@code SackGhostEdgeMistHudMixin}）。第一条语句即闸门：读取一次本地
 * 玩家的标记。
 */
@Mixin(GameRenderer.class)
public abstract class SackGhostGameRendererMixin {
    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$hideHandsInSackGhostForm(CallbackInfo ci) {
        if (!SackGhostFormRenderer.hidesLocalHands()) {
            return;
        }
        ci.cancel();
    }
}
