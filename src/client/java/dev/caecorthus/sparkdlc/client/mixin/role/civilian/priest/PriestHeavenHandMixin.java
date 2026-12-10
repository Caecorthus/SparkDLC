/*
 * Derived from StarRailExpress PriestHeavenHandMixin at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.mixin.role.civilian.priest;

import dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestHeavenClient;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No first-person hands and no held item while the camera hangs overhead (StarRailExpress
 * {@code PriestHeavenHandMixin}): {@code renderHand} is cancelled at HEAD, the seam of the Sack Ghost forms and the
 * Raven's crow, because a shader pack's own hand pass also goes through it. The same method draws the in-wall, fire
 * and underwater overlays, which would be the player's and not the camera's, so they go too. The first statement is
 * the gate: one phase read. Vanilla target, remap = true.
 * 镜头悬在上方期间不显示第一人称的手与手持物（StarRailExpress {@code PriestHeavenHandMixin}）：在 HEAD 取消 {@code renderHand}，与
 * 布袋鬼形态、黑羽鸦乌鸦所用的接缝相同，因为光影包自己的手部绘制也经由它。同一方法还绘制墙内、着火与水下遮挡，它们属于玩家而不是
 * 镜头，因此一并不画。第一条语句即闸门：读取一次阶段。原版目标，remap = true。
 */
@Mixin(GameRenderer.class)
public abstract class PriestHeavenHandMixin {
    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$hideHandsUnderPriestHeavenCamera(CallbackInfo ci) {
        if (!PriestHeavenClient.isOverheadCamera()) {
            return;
        }
        ci.cancel();
    }
}
