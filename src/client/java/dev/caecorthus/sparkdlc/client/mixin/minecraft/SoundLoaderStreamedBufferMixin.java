package dev.caecorthus.sparkdlc.client.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caecorthus.sparkdlc.client.sound.StreamedSoundBuffer;
import net.minecraft.client.sound.SoundLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.IOException;
import java.io.InputStream;

/**
 * Every streamed sound is read into memory where vanilla opens it: the supplier of {@code SoundLoader#loadStreamed}
 * ({@code method_19745}, a worker thread). The sound thread then decodes from memory and no longer holds a mod jar's
 * file channel when vanilla interrupts it ({@link StreamedSoundBuffer}). An {@code IOException} from the read lands
 * in vanilla's own catch around the open call, so a file that cannot be read fails the load exactly as before.
 * 所有流式声音在原版打开它的地方（{@code SoundLoader#loadStreamed} 的 supplier，即 {@code method_19745}，工作线程）
 * 读入内存。声音线程随后从内存解码，被原版打断时不再握着模组 jar 的文件通道（{@link StreamedSoundBuffer}）。读取抛出的
 * {@code IOException} 落在原版包住 open 调用的 catch 里，读不出来的文件和以前一样让加载失败。
 */
@Mixin(SoundLoader.class)
public abstract class SoundLoaderStreamedBufferMixin {
    @ModifyExpressionValue(
            method = "method_19745(Lnet/minecraft/util/Identifier;Z)Lnet/minecraft/client/sound/AudioStream;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/resource/ResourceFactory;open(Lnet/minecraft/util/Identifier;)Ljava/io/InputStream;"
            )
    )
    private InputStream sparkdlc$readStreamedSoundIntoMemory(InputStream resource) throws IOException {
        return StreamedSoundBuffer.inMemory(resource);
    }
}
