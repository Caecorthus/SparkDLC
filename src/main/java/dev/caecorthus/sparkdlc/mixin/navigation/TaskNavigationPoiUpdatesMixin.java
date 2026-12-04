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

/**
 * Watches the block entities whose state can change a navigation answer without any block changing: Wathe's plates
 * (what they hold) and doors (open, jammed, blasted, key). {@link BlockEntity#markDirty()} is the one call every change
 * of theirs goes through; TAIL, server worlds only. The service compares what is publicly visible before waking anybody
 * — a plate's public content signature, a door's last seen state — so a hidden change such as a poisoning wakes no
 * navigation at all.
 * 监视那些无需任何方块变化就能改变导航答案的方块实体：Wathe 的餐盘（放着什么）与门（开启、卡死、被炸、钥匙）。
 * BlockEntity#markDirty() 是它们每次变化都会经过的调用；注入在 TAIL，仅限服务端世界。服务在唤醒任何人之前先比较公开可见
 * 的部分——餐盘的公开内容签名、门上次看到的状态——因此下毒这类隐藏变化完全不会唤醒导航。
 */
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
