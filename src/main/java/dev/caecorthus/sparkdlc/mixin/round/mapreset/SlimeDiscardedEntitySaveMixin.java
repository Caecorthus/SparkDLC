package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.storage.ChunkDataList;
import net.minecraft.world.storage.EntityChunkDataAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The entity half of {@link SlimeDiscardedChunkSaveMixin}: the entity manager of a closing world writes
 * every loaded entity section once more, which for a discarded map copy is serialising entities for nothing.
 * {@link SlimeDiscardedChunkSaveMixin} 的实体部分：世界关闭时实体管理器会把所有已加载的实体分段再写一遍，
 * 对即将丢弃的地图副本来说是白白序列化实体。
 */
@Mixin(EntityChunkDataAccess.class)
public abstract class SlimeDiscardedEntitySaveMixin {
    @Shadow @Final private ServerWorld world;

    @Inject(method = "writeChunkData", at = @At("HEAD"), cancellable = true, require = 1)
    private void sparkdlc$skipDiscardedEntities(ChunkDataList<Entity> dataList, CallbackInfo ci) {
        if (NativeSlimeWorld.discarding(world)) ci.cancel();
    }
}
