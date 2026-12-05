package dev.caecorthus.sparkdlc.client.mixin.voice;

import dev.caecorthus.sparkdlc.client.voice.SpeakerAudibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Observes the direct filter Sound Physics Remastered (optional mod) actually applied to a source; never changes the
 * audio. {@code @Pseudo} with a string target and {@code require = 0} keep it inert when the mod is absent or its
 * {@code setEnvironment} signature changes; then the HUD stays empty for spatial voice rather than guess.
 * 观察可选模组 Sound Physics Remastered 实际施加到声源上的直达滤波；从不改变音频。{@code @Pseudo}、字符串目标与
 * {@code require = 0} 使该模组缺席或其 {@code setEnvironment} 签名变化时本 mixin 形同不存在；此时列表对空间语音
 * 保持为空，而不是猜测。
 */
@Pseudo
@Mixin(targets = "com.sonicether.soundphysics.SoundPhysics", remap = false)
public abstract class SpeakerSoundPhysicsMixin {
    @Inject(method = "setEnvironment(IFFFFFFFFFF)V", at = @At("TAIL"), require = 0)
    private static void sparkdlc$observeVoiceEnvironment(int source,
            float send0, float send1, float send2, float send3,
            float sendCutoff0, float sendCutoff1, float sendCutoff2, float sendCutoff3,
            float directCutoff, float directGain, CallbackInfo ci) {
        SpeakerAudibility.recordEnvironment(source, directCutoff, directGain);
    }
}
