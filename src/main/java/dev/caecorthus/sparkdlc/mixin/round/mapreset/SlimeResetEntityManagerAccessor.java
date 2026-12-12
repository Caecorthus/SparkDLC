package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.function.Consumer;
import net.minecraft.server.world.ServerEntityManager;
import net.minecraft.world.entity.EntityLike;
import net.minecraft.world.storage.ChunkDataAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Schedules and polls real entity segments, including newly populated segments. */
@Mixin(ServerEntityManager.class)
public interface SlimeResetEntityManagerAccessor<T extends EntityLike> {
    @Invoker("getLoadedChunks")
    LongSet sparkdlc$resetLoadedChunks();

    @Invoker("trySave")
    boolean sparkdlc$resetSaveEntities(long position, Consumer<T> consumer);

    @Invoker("scheduleRead")
    void sparkdlc$resetReadEntities(long position);

    @Accessor("dataAccess")
    ChunkDataAccess<T> sparkdlc$resetEntityData();
}
