package dev.caecorthus.sparkdlc.client.mixin.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesMusic;
import net.minecraft.client.sound.MusicTracker;
import net.minecraft.client.sound.SoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.jetbrains.annotations.Nullable;

/**
 * While the duel music plays, vanilla background music stops once and does not pick a new track. Cancelling the tick
 * instead of calling {@code stop()} every tick keeps vanilla's next-song delay from growing.
 * 决斗音乐播放期间，原版背景音乐停止一次，并且不会再选新曲目。取消每刻的处理而不是每刻调用 {@code stop()}，避免原版下一首的等待时间不断增加。
 */
@Mixin(MusicTracker.class)
public abstract class RivalBladesMusicTrackerMixin {
    @Shadow
    @Nullable
    private SoundInstance current;

    @Shadow
    public abstract void stop();

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$holdVanillaMusicDuringDuel(CallbackInfo ci) {
        if (!RivalBladesMusic.suppressesVanillaMusic()) {
            return;
        }
        if (this.current != null) {
            this.stop();
        }
        ci.cancel();
    }
}
