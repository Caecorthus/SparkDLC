package dev.caecorthus.sparkdlc.client.mixin.minecraft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.sound.SoundLoadFailureLog;
import net.minecraft.client.sound.AudioStream;
import net.minecraft.client.sound.SoundLoader;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.client.sound.StaticSound;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.CompletableFuture;

/**
 * The two file loads of {@code SoundSystem#play} report a failure ({@link SoundLoadFailureLog}); the futures
 * themselves, and what vanilla chains on them, are unchanged.
 * {@code SoundSystem#play} 的两处文件加载在失败时写日志（{@link SoundLoadFailureLog}）；future 本身以及原版接在其后的
 * 回调都不变。
 */
@Mixin(SoundSystem.class)
public abstract class SoundSystemLoadFailureMixin {
    @WrapOperation(
            method = "play(Lnet/minecraft/client/sound/SoundInstance;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/sound/SoundLoader;loadStatic(Lnet/minecraft/util/Identifier;)Ljava/util/concurrent/CompletableFuture;"
            )
    )
    private CompletableFuture<StaticSound> sparkdlc$reportFailedStaticLoad(
            SoundLoader loader,
            Identifier file,
            Operation<CompletableFuture<StaticSound>> original
    ) {
        return SoundLoadFailureLog.watch(file, original.call(loader, file));
    }

    @WrapOperation(
            method = "play(Lnet/minecraft/client/sound/SoundInstance;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/sound/SoundLoader;loadStreamed(Lnet/minecraft/util/Identifier;Z)Ljava/util/concurrent/CompletableFuture;"
            )
    )
    private CompletableFuture<AudioStream> sparkdlc$reportFailedStreamedLoad(
            SoundLoader loader,
            Identifier file,
            boolean repeatInstantly,
            Operation<CompletableFuture<AudioStream>> original
    ) {
        return SoundLoadFailureLog.watch(file, original.call(loader, file, repeatInstantly));
    }
}
