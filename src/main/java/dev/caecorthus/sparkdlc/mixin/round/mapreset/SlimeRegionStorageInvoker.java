package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import java.nio.file.Path;
import net.minecraft.world.storage.RegionBasedStorage;
import net.minecraft.world.storage.StorageKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Open a native Anvil reader for one consistent saved-map snapshot. / 为原地图快照打开原生 Anvil 读取器。 */
@Mixin(RegionBasedStorage.class)
public interface SlimeRegionStorageInvoker {
    @Invoker("write")
    void sparkdlc$write(net.minecraft.util.math.ChunkPos position, net.minecraft.nbt.NbtCompound tag) throws java.io.IOException;

    @Invoker("<init>")
    static RegionBasedStorage sparkdlc$open(StorageKey key, Path directory, boolean dsync) {
        throw new AssertionError("mixin constructor invoker");
    }
}
