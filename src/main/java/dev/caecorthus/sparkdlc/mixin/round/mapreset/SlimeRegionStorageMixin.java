package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.scanner.NbtScanner;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.storage.RegionBasedStorage;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep the native chunk pipeline; replace its region IO only for an explicitly mounted Slime instance.
 * 保留原生区块管线，仅对已挂载 Slime 副本替换区域 IO；原图仍使用原生 Anvil 存储。
 */
@Mixin(RegionBasedStorage.class)
public abstract class SlimeRegionStorageMixin {
    @Shadow @Final private Path directory;
    @Unique private @Nullable SlimeChunkIo.ChunkStorage sparkdlc$instanceStorage;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void sparkdlc$bindInstance(CallbackInfo ci) {
        sparkdlc$instanceStorage = SlimeChunkIo.find(directory);
    }

    @Inject(method = "getTagAt", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$readSlime(ChunkPos position, CallbackInfoReturnable<NbtCompound> cir) throws IOException {
        var storage = sparkdlc$instanceStorage;
        if (storage != null) cir.setReturnValue(storage.read(position));
    }

    @Inject(method = "write", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$writeSlime(ChunkPos position, @Nullable NbtCompound tag, CallbackInfo ci) throws IOException {
        var storage = sparkdlc$instanceStorage;
        if (storage != null) {
            storage.write(position, tag);
            ci.cancel();
        } else {
            SlimeChunkIo.awaitSourceWrite(directory);
        }
    }

    @Inject(method = "scanChunk", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$scanSlime(ChunkPos position, NbtScanner scanner, CallbackInfo ci) throws IOException {
        var storage = sparkdlc$instanceStorage;
        if (storage != null) {
            storage.scan(position, scanner);
            ci.cancel();
        }
    }
}
