package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Budgeted reset capture uses native serialization without the world's blocking flush. */
@Mixin(ServerChunkLoadingManager.class)
public interface SlimeResetChunkStorageAccessor {
    @Invoker("entryIterator")
    Iterable<ChunkHolder> sparkdlc$resetChunks();

    @Invoker("save")
    boolean sparkdlc$resetSave(Chunk chunk);

}
