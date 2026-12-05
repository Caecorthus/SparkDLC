package dev.caecorthus.sparkdlc.client.mixin;

import dev.caecorthus.sparkdlc.client.voice.SpeakerAudibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the actual installed Sound Physics filter after it has been applied; never change the audio. */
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
