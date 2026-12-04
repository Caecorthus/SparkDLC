package dev.caecorthus.sparkdlc.mixin.navigation;

import dev.caecorthus.sparkdlc.navigation.TaskNavigationService;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Feeds task navigation every block change the server tells clients about: {@code World#setBlockState} calls
 * {@link ServerWorld#updateListeners} after a change with NOTIFY_LISTENERS in a ticking chunk, and Wathe's syncing block
 * entities (plates, doors) call it with an unchanged state to resync. Injected at TAIL, after vanilla has updated the
 * mobs' paths. The service sorts the change into door, geometry or task-point content, invalidates only navigation data
 * near it, and does nothing while no navigation cache exists for the world. Whole-chunk loads and unloads arrive
 * through chunk events instead.
 * 把服务端告知客户端的每次方块变化交给任务导航：World#setBlockState 在带 NOTIFY_LISTENERS 的变化发生于可 tick 区块时
 * 调用 ServerWorld#updateListeners，Wathe 的同步型方块实体（餐盘、门）也以不变的状态调用它来重新同步。注入在 TAIL，即原版
 * 更新完生物路径之后。服务把变化归类为门、几何或任务点内容，只让附近的导航数据失效；该世界没有导航缓存时什么也不做。
 * 整区块的加载与卸载改由区块事件传入。
 */
@Mixin(ServerWorld.class)
public abstract class TaskNavigationBlockUpdatesMixin {
    @Inject(method = "updateListeners", at = @At("TAIL"))
    private void sparkdlc$invalidateTaskNavigation(BlockPos pos, BlockState before, BlockState after,
                                                  int flags, CallbackInfo ci) {
        TaskNavigationService.onBlockChanged((ServerWorld) (Object) this, pos, before, after);
    }
}
