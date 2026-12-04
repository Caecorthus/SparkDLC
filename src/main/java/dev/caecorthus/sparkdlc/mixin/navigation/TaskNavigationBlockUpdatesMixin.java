package dev.caecorthus.sparkdlc.mixin.navigation;

import dev.caecorthus.sparkdlc.navigation.TaskNavigationService;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Invalidates only navigation data touched by a real world update; no active cache means no work. */
@Mixin(ServerWorld.class)
public abstract class TaskNavigationBlockUpdatesMixin {
    @Inject(method = "updateListeners", at = @At("TAIL"))
    private void sparkdlc$invalidateTaskNavigation(BlockPos pos, BlockState before, BlockState after,
                                                  int flags, CallbackInfo ci) {
        TaskNavigationService.onBlockChanged((ServerWorld) (Object) this, pos, before, after);
    }
}
