package dev.caecorthus.sparkdlc.client.mixin.hud.rolecard;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caecorthus.sparkdlc.client.hud.rolecard.BoardingAudio;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.sound.SoundCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Wathe's first master write is the fade: vanilla stops all sources before the listener gain guard runs.
 * Leave the second write (normal volume) and the player's own slider alone.
 * Wathe 第一次写主音量是淡出，原版在监听者增益保护生效前就会停掉全部声音。第二次写入（恢复音量）和玩家滑块不受影响。
 */
@Mixin(value = WatheClient.class, remap = false)
public abstract class BoardingFadeMixin {
    @WrapWithCondition(
            method = "lambda$onInitializeClient$15",
            at = @At(value = "INVOKE", ordinal = 0, remap = true,
                    target = "Lnet/minecraft/client/sound/SoundManager;updateSoundVolume(Lnet/minecraft/sound/SoundCategory;F)V")
    )
    private static boolean sparkdlc$applyRoundFade(SoundManager sounds, SoundCategory category, float volume) {
        return !BoardingAudio.active();
    }
}
