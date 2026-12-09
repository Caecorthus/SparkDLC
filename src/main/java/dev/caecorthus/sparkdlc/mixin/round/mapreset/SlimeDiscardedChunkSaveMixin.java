package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A map copy that is being closed saves nothing: vanilla's close serialises every loaded chunk on the
 * server thread first, and for a copy those records land in copy-on-write layers that
 * {@link NativeSlimeWorld#close()} discards right after. Only a copy inside its own close is affected;
 * every other world, and a copy that is still running, saves as vanilla does.
 * 正在关闭的地图副本什么都不保存：原版关闭时会先在服务器线程上序列化所有已加载区块，而副本的这些记录会落入
 * {@link NativeSlimeWorld#close()} 随即丢弃的写时复制层。只影响正处于自身关闭过程中的副本；
 * 其他世界以及仍在运行的副本照原版保存。
 */
@Mixin(ServerChunkLoadingManager.class)
public abstract class SlimeDiscardedChunkSaveMixin {
    @Shadow @Final ServerWorld world;

    @Inject(method = "save(Lnet/minecraft/world/chunk/Chunk;)Z", at = @At("HEAD"), cancellable = true, require = 1)
    private void sparkdlc$skipDiscardedChunk(Chunk chunk, CallbackInfoReturnable<Boolean> cir) {
        if (NativeSlimeWorld.discarding(world)) cir.setReturnValue(false);
    }
}
