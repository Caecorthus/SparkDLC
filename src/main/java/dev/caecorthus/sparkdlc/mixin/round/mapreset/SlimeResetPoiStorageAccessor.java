package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.world.storage.ChunkPosKeyedStorage;
import net.minecraft.world.storage.SerializingRegionBasedStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Snapshots dirty POI section topology and awaits asynchronous native writes. */
@Mixin(SerializingRegionBasedStorage.class)
public interface SlimeResetPoiStorageAccessor {
    @Accessor("unsavedElements")
    LongLinkedOpenHashSet sparkdlc$resetUnsavedSections();

    @Accessor("storageAccess")
    ChunkPosKeyedStorage sparkdlc$resetStorage();
}
