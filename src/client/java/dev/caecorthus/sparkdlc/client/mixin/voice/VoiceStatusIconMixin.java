package dev.caecorthus.sparkdlc.client.mixin.voice;

import dev.caecorthus.sparkdlc.client.voice.VoiceGroupHudArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SVC draws its status icon before the effect row in the same HUD layer. Group heads use a separate path.
 * SVC 在同一 HUD 层先于效果行绘制状态图标；群组头像走另一条路径。
 */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.RenderEvents", remap = false)
public abstract class VoiceStatusIconMixin {
    @Inject(method = "renderIcon", at = @At("TAIL"), require = 0)
    private void sparkdlc$observeStatusIcon(CallbackInfo ci) {
        VoiceGroupHudArea.markStatusIcon();
    }
}
