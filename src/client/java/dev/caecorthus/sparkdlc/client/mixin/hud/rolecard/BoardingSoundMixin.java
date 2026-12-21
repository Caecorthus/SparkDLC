package dev.caecorthus.sparkdlc.client.mixin.hud.rolecard;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.hud.rolecard.BoardingAudio;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keep the world silent during boarding without bypassing vanilla playback checks or event volume scaling.
 * 登车时保持世界静音，仍遵守原版播放条件和事件音量设置。
 */
@Mixin(SoundSystem.class)
public abstract class BoardingSoundMixin {
    @ModifyExpressionValue(
            method = "play(Lnet/minecraft/client/sound/SoundInstance;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sound/SoundInstance;canPlay()Z")
    )
    private boolean sparkdlc$allowBoardingSound(boolean allowed, @Local(argsOnly = true) SoundInstance sound) {
        return allowed && BoardingAudio.allows(sound);
    }
}
