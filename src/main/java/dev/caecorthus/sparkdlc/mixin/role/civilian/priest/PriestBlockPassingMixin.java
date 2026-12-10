package dev.caecorthus.sparkdlc.mixin.role.civilian.priest;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestMobility;
import dev.caecorthus.sparkdlc.util.RaycastShapeScope;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.EntityShapeContext;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A living Priest walks through doors and blocks ("转变后可穿透门与方块"): for the Priest's own collision queries, on both
 * sides, a block keeps only the collision boxes the Priest can stand on or step onto
 * ({@link PriestMobility#passableShape}: the floor stays, so the Priest never falls out of the map). Nobody else's
 * shape changes, and neither does the block: its state, its use, its outline and its rendering are untouched.
 *
 * <p>Movement only: a COLLIDER ray reuses the caster's shape context, so queries inside {@link RaycastShapeScope} keep
 * the real shape and the Priest's sight, aim and interaction still stop at walls. A hook that already returned an
 * empty shape at HEAD (the door-passing exemptions) is not reached again, and an empty shape is returned as it is.</p>
 *
 * 存活的神父能穿过门与方块（“转变后可穿透门与方块”）：仅对神父自己的碰撞查询、在两端，方块只保留神父能站上或迈上的碰撞箱
 * （{@link PriestMobility#passableShape}：地板保留，因此神父不会掉出地图）。其他任何人看到的形状都不变，方块本身也不变：其状态、
 * 交互、轮廓与渲染均不受影响。
 *
 * <p>仅限移动：COLLIDER 射线沿用施放者的形状上下文，因此 {@link RaycastShapeScope} 内的查询保留真实形状，神父的视线、瞄准与交互
 * 仍会被墙挡住。已在 HEAD 返回空形状的钩子（各穿门豁免）不会再经过这里，空形状原样返回。</p>
 */
@Mixin(AbstractBlock.AbstractBlockState.class)
public abstract class PriestBlockPassingMixin {
    @ModifyReturnValue(
            method = "getCollisionShape(Lnet/minecraft/world/BlockView;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/block/ShapeContext;)Lnet/minecraft/util/shape/VoxelShape;",
            at = @At("RETURN")
    )
    private VoxelShape sparkdlc$priestPassesBlocks(VoxelShape original, BlockView world, BlockPos pos,
                                                   ShapeContext context) {
        // Hot path (every collision-shape query on both sides): an empty shape and a non-player context return before
        // any component or thread-local read; the result for everyone but a living Priest is unchanged.
        // 热路径（双端每次碰撞形状查询）：空形状与非玩家上下文在读取任何组件或线程局部变量前即返回；除存活神父外，所有人的结果不变。
        if (!original.isEmpty()
                && context instanceof EntityShapeContext entityContext
                && entityContext.getEntity() instanceof PlayerEntity player
                && PriestMobility.isMobile(player)
                && !RaycastShapeScope.isRaycast()) {
            return PriestMobility.passableShape(original, pos.getY(), PriestMobility.feetY(player));
        }
        return original;
    }
}
