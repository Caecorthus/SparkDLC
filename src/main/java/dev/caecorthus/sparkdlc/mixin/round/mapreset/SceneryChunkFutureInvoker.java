package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import net.minecraft.server.world.OptionalChunk;
import net.minecraft.server.world.ServerChunkManager;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.concurrent.CompletableFuture;

/** Requests a chunk future without the public synchronous method's server-thread task pumping. */
@Mixin(ServerChunkManager.class)
public interface SceneryChunkFutureInvoker {
    @Invoker("getChunkFuture")
    CompletableFuture<OptionalChunk<Chunk>> sparkdlc$requestSceneryChunk(int x, int z, ChunkStatus status, boolean create);
}
