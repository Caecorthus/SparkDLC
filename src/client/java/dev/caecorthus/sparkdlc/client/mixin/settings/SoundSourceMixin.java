package dev.caecorthus.sparkdlc.client.mixin.settings;

import net.minecraft.client.sound.Source;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets an event sound boosted past 100 % ({@link SoundSystemMixin}, up to 2) actually play louder. OpenAL clamps a
 * source's gain to its {@code AL_MAX_GAIN}, which defaults to 1, so the cap is raised to the gain being set whenever
 * that gain is above 1. Vanilla never sets a gain above 1, so every other sound is unchanged.
 * 让事件音量超过 100%（{@link SoundSystemMixin}，最高 2）的声音真的变响。OpenAL 会把音源增益钳制到
 * {@code AL_MAX_GAIN}（默认 1），所以设置的增益大于 1 时把上限同步抬高。原版从不设置大于 1 的增益，其他声音不受影响。
 */
@Mixin(Source.class)
public abstract class SoundSourceMixin {
    @Shadow
    @Final
    private int pointer;

    @Inject(method = "setVolume(F)V", at = @At("HEAD"))
    private void sparkdlc$raiseMaxGainForBoostedVolume(float volume, CallbackInfo ci) {
        AL10.alSourcef(this.pointer, AL10.AL_MAX_GAIN, Math.max(1.0F, volume));
    }
}
