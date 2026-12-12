package dev.caecorthus.sparkdlc.mixin.role.civilian.priest;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestMobility;
import dev.caecorthus.sparkdlc.util.RaycastShapeScope;
import dev.doctor4t.wathe.block.DoorPartBlock;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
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

/**
 * On both sides a living Priest can walk through Wathe and vanilla doors. A COLLIDER ray reuses the player's
 * shape context, so keep the door solid inside {@link RaycastShapeScope}.
 * 双端仅允许存活的神父穿过 Wathe 门和原版门。COLLIDER 射线沿用玩家的形状上下文，射线查询时保留门的碰撞形状。
 */
@Mixin(AbstractBlock.AbstractBlockState.class)
public abstract class PriestDoorPassingMixin {
    @ModifyReturnValue(
            method = "getCollisionShape(Lnet/minecraft/world/BlockView;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/block/ShapeContext;)Lnet/minecraft/util/shape/VoxelShape;",
            at = @At("RETURN")
    )
    private VoxelShape sparkdlc$priestPassesDoors(VoxelShape original, BlockView world, BlockPos pos,
                                                  ShapeContext context) {
        Block block = ((BlockState) (Object) this).getBlock();
        if ((block instanceof DoorPartBlock || block instanceof DoorBlock)
                && context instanceof EntityShapeContext entityContext
                && entityContext.getEntity() instanceof PlayerEntity player
                && PriestMobility.isMobile(player)
                && !RaycastShapeScope.isRaycast()) {
            return VoxelShapes.empty();
        }
        return original;
    }
}
