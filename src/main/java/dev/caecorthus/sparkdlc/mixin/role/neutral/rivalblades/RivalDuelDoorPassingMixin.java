package dev.caecorthus.sparkdlc.mixin.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RaycastShapeScope;
import dev.doctor4t.wathe.block.DoorPartBlock;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.EntityShapeContext;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Both sides: pass closed doors during the duel and the escape after a pick. As in the Knight duel, only actual
 * doors count, because a living player on a closed floor trapdoor
 * would fall through it. Only movement changes; the door's own state, interaction and rendering are untouched, and
 * {@link RaycastShapeScope} keeps sight, aiming and weapon rays stopped by the door. Reads the synced duel table, so
 * client prediction agrees.
 * 双端：对立双刃在决斗中和选定阵营后的脱身期间可以穿过关闭的门。沿用骑士决斗的碰撞形状豁免：仅限真正的门，
 * 因为站在关闭的地板活板门上的活人会掉下去。只改移动；门的开关状态、交互与渲染不变，{@link RaycastShapeScope} 内的视线、
 * 瞄准与武器射线仍被门挡住。读取同步的决斗表，因此客户端预测一致。
 */
@Mixin(AbstractBlock.AbstractBlockState.class)
public abstract class RivalDuelDoorPassingMixin {
    @Inject(
            method = "getCollisionShape(Lnet/minecraft/world/BlockView;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/block/ShapeContext;)Lnet/minecraft/util/shape/VoxelShape;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sparkdlc$duellistsPassDoors(BlockView world, BlockPos pos, ShapeContext context,
                                             CallbackInfoReturnable<VoxelShape> cir) {
        // Hot path (every collision-shape query on both sides): cheapest side-effect-free tests first.
        // 热路径（双端每次碰撞形状查询）：无副作用的判断按开销从低到高排列。
        BlockState state = (BlockState) (Object) this;
        if ((state.getBlock() instanceof DoorPartBlock || state.getBlock() instanceof DoorBlock)
                && context instanceof EntityShapeContext entityContext
                && entityContext.getEntity() instanceof PlayerEntity player
                && sparkdlc$passesDoors(player)
                && !RaycastShapeScope.isRaycast()) {
            cir.setReturnValue(VoxelShapes.empty());
        }
    }

    private static boolean sparkdlc$passesDoors(PlayerEntity player) {
        RivalDuelWorldComponent.Phase phase = RivalDuelWorldComponent.phase(player);
        return phase == RivalDuelWorldComponent.Phase.DUELING
                || phase == RivalDuelWorldComponent.Phase.WON_DECIDED && SparkTraitsApi.isLastEscapeActive(player);
    }
}
