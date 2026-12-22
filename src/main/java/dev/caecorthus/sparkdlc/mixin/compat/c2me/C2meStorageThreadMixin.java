package dev.caecorthus.sparkdlc.mixin.compat.c2me;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.storage.ChunkCompressionFormat;
import net.minecraft.world.storage.RegionFile;
import net.minecraft.world.storage.StorageKey;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C2ME opens region files directly. Keep its cache, scheduler, stale-write checks and flush queue,
 * substituting only the backing store for a mounted terrain, entity or POI channel.
 * C2ME 直接打开区域文件。保留缓存、调度、过期写入检查和刷盘队列，只替换已挂载的地形、实体或 POI 存储。
 */
@Pseudo
@Mixin(targets = "com.ishland.c2me.rewrites.chunkio.common.C2MEStorageThread")
public abstract class C2meStorageThreadMixin {
    @Unique private SlimeChunkIo.ChunkStorage sparkdlc$mount;
    @Unique private Path sparkdlc$directory;

    @Inject(method = "<init>", at = @At(value = "INVOKE",
            target = "Lcom/ishland/c2me/rewrites/chunkio/common/C2MEStorageThread;start()V"))
    private void sparkdlc$bind(StorageKey key, Path directory, boolean dsync, CallbackInfo ci) {
        sparkdlc$directory = directory;
        sparkdlc$mount = SlimeChunkIo.find(directory);
    }

    // Four consumers below, including the asynchronous commit lambda. A mount never opens an .mca.
    // 下方四个调用点（包括异步提交的 lambda）都接管挂载路径，避免创建空的 .mca。
    @WrapOperation(method = "*", at = @At(value = "INVOKE",
            target = "Lcom/ishland/c2me/base/mixin/access/IRegionBasedStorage;invokeGetRegionFile", remap = false),
            require = 4, allow = 4)
    private @Nullable RegionFile sparkdlc$region(@Coerce Object storage, ChunkPos pos, Operation<RegionFile> original) {
        return sparkdlc$mount == null ? original.call(storage, pos) : null;
    }

    @WrapOperation(method = "scheduleChunkRead", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/storage/RegionFile;getChunkInputStream(Lnet/minecraft/util/math/ChunkPos;)Ljava/io/DataInputStream;"))
    private @Nullable DataInputStream sparkdlc$read(@Nullable RegionFile file, ChunkPos pos,
            Operation<DataInputStream> original) throws IOException {
        return sparkdlc$mount == null ? original.call(file, pos) : sparkdlc$mount.openInput(pos);
    }

    @WrapOperation(method = "writeChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/storage/RegionFile;delete(Lnet/minecraft/util/math/ChunkPos;)V"))
    private void sparkdlc$delete(@Nullable RegionFile file, ChunkPos pos, Operation<Void> original) throws IOException {
        if (sparkdlc$mount != null) {
            sparkdlc$mount.write(pos, null);
        } else {
            SlimeChunkIo.awaitSourceWrite(sparkdlc$directory);
            original.call(file, pos);
        }
    }

    @WrapOperation(method = "writeChunk", at = @At(value = "INVOKE",
            target = "Lcom/ishland/c2me/base/mixin/access/IRegionFile;getCompressionFormat", remap = false))
    private ChunkCompressionFormat sparkdlc$format(@Coerce @Nullable Object file, Operation<ChunkCompressionFormat> original) {
        return sparkdlc$mount == null ? original.call(file) : ChunkCompressionFormat.UNCOMPRESSED;
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE",
            target = "Lcom/ishland/c2me/base/mixin/access/IRegionFile;invokeWriteChunk", remap = false))
    private void sparkdlc$commit(@Coerce @Nullable Object file, ChunkPos pos, ByteBuffer frame,
            Operation<Void> original) throws IOException {
        if (sparkdlc$mount == null) {
            SlimeChunkIo.awaitSourceWrite(sparkdlc$directory);
            original.call(file, pos, frame);
            return;
        }
        // The length includes the codec byte. Only the mount may compress the raw NBT it receives.
        // 长度字段包含压缩类型字节。传给挂载层的 NBT 必须是原文，由挂载层决定是否压缩。
        ByteBuffer data = frame.slice();
        if (data.remaining() <= 5 || data.getInt() != data.remaining()
                || data.get() != ChunkCompressionFormat.UNCOMPRESSED.getId()) {
            throw new IOException("Unexpected C2ME region frame for " + pos);
        }
        sparkdlc$mount.writeSerialized(pos, data);
    }
}
