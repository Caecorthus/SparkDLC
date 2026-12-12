package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import net.minecraft.world.storage.ChunkPosKeyedStorage;
import net.minecraft.world.storage.EntityChunkDataAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the future-form native IO barrier rather than EntityChunkDataAccess.awaitAll's join. */
@Mixin(EntityChunkDataAccess.class)
public interface SlimeResetEntityStorageAccessor {
    @Accessor("storage")
    ChunkPosKeyedStorage sparkdlc$resetStorage();
}
