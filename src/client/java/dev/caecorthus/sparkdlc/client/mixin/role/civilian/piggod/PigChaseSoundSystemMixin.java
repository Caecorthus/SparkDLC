package dev.caecorthus.sparkdlc.client.mixin.role.civilian.piggod;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caecorthus.sparkdlc.client.mixin.minecraft.SoundSourceAccessor;
import dev.caecorthus.sparkdlc.client.role.civilian.piggod.PigChaseSound;
import net.minecraft.client.sound.Channel;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.client.sound.Source;
import org.lwjgl.openal.AL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Consumer;

/** Seek the static clip on the sound thread before playback. / 在声音线程开始播放前跳到追杀音乐的当前进度。 */
@Mixin(SoundSystem.class)
public abstract class PigChaseSoundSystemMixin {
    @WrapOperation(
            method = "play(Lnet/minecraft/client/sound/SoundInstance;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/sound/Channel$SourceManager;run(Ljava/util/function/Consumer;)V",
                    ordinal = 0)
    )
    private void sparkdlc$seekPigChase(Channel.SourceManager manager, Consumer<Source> setup, Operation<Void> original,
                                       @Local(argsOnly = true) SoundInstance sound) {
        if (sound instanceof PigChaseSound chase && chase.startSeconds() > 0 && !sound.getSound().isStreamed()) {
            setup = setup.andThen(source -> AL11.alSourcef(((SoundSourceAccessor) source).sparkdlc$getSourcePointer(),
                    AL11.AL_SEC_OFFSET, chase.startSeconds()));
        }
        original.call(manager, setup);
    }
}
