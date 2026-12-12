package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import net.minecraft.server.world.ServerChunkLoadingManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Publish newly loaded chunks to the save pass. / 让保存流程看见刚载入的区块。 */
@Mixin(ServerChunkLoadingManager.class)
public interface SlimeChunkLoadingManagerInvoker {
    @Invoker("updateHolderMap")
    boolean sparkdlc$updateHolderMap();
}
