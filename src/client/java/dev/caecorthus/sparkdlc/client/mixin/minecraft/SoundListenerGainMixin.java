package dev.caecorthus.sparkdlc.client.mixin.minecraft;

import dev.caecorthus.sparkdlc.client.sound.ListenerGain;
import net.minecraft.client.sound.SoundListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The master gain reaches OpenAL only as a value it accepts ({@link ListenerGain}). Every caller of
 * {@code SoundManager#updateSoundVolume(MASTER, …)} ends here, Wathe's round fade included, so the guard is at the
 * vanilla method and not at one caller. The field the vanilla method writes afterwards gets the same value.
 * 主增益只以 OpenAL 能接受的值到达 OpenAL（{@link ListenerGain}）。所有调用
 * {@code SoundManager#updateSoundVolume(MASTER, …)} 的地方都汇到这里，包括 Wathe 的回合淡出，所以保护放在原版方法上，
 * 而不是某一个调用处。原版方法随后写入的字段得到同一个值。
 */
@Mixin(SoundListener.class)
public abstract class SoundListenerGainMixin {
    @Shadow
    private float volume;

    @ModifyVariable(method = "setVolume(F)V", at = @At("HEAD"), argsOnly = true)
    private float sparkdlc$keepMasterGainValid(float requested) {
        return ListenerGain.accepted(requested, this.volume);
    }
}
