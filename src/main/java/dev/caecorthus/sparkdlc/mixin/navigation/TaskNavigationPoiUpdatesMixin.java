package dev.caecorthus.sparkdlc.mixin.navigation;

import dev.caecorthus.sparkdlc.navigation.TaskNavigationService;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.block_entity.DoorBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Watches public supply changes; the owner compares visible contents before waking navigation. */
@Mixin(BlockEntity.class)
public abstract class TaskNavigationPoiUpdatesMixin {
    @Inject(method = "markDirty()V", at = @At("TAIL"))
    private void sparkdlc$refreshNavigationContents(CallbackInfo ci) {
        BlockEntity entity = (BlockEntity) (Object) this;
        if ((entity instanceof BeveragePlateBlockEntity || entity instanceof DoorBlockEntity)
                && entity.getWorld() instanceof ServerWorld world) {
            TaskNavigationService.onPoiChanged(world, entity.getPos());
        }
    }
}
