package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeWorldContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.ChunkSerializer;
import net.minecraft.world.chunk.ProtoChunk;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.storage.StorageKey;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ChunkSerializer.class)
public abstract class SlimeChunkContextMixin {
    @WrapMethod(method = "serialize")
    private static NbtCompound sparkdlc$bindSavedChunkWorld(ServerWorld world, Chunk chunk, Operation<NbtCompound> original) {
        try (var ignored = SlimeWorldContext.enter(world)) {
            return original.call(world, chunk);
        }
    }

    @WrapMethod(method = "deserialize")
    private static ProtoChunk sparkdlc$bindChunkWorld(ServerWorld world, PointOfInterestStorage poi, StorageKey key,
                                                     ChunkPos position, NbtCompound tag, Operation<ProtoChunk> original) {
        try (var ignored = SlimeWorldContext.enter(world)) {
            return original.call(world, poi, key, position, tag);
        }
    }
}
