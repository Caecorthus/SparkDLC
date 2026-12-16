package dev.caecorthus.sparkdlc.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;

/**
 * A three-legged bronze incense burner with three burning sticks, a decoration for map makers. Its front turns to
 * whoever places it. The handles reach 5/16 of a block into the neighbours on both sides; the shape stops at the
 * block's own edge, and the sticks have none.
 * <p>
 * 插着三支燃香的三足青铜香炉，供地图作者使用的装饰。正面朝向放置者。两侧把手各伸入相邻方块 5/16 格；碰撞箱止于本格边缘，
 * 燃香没有碰撞箱。
 */
public final class IncenseBurnerBlock extends HorizontalFacingBlock {
    public static final MapCodec<IncenseBurnerBlock> CODEC = createCodec(IncenseBurnerBlock::new);
    /** Handles to the east and west, the model as drawn. / 把手在东西两侧，即模型的原始朝向。 */
    private static final VoxelShape FACING_NORTH_SOUTH = createCuboidShape(0, 0, 1, 16, 8, 15);
    private static final VoxelShape FACING_EAST_WEST = createCuboidShape(1, 0, 0, 15, 8, 16);

    public IncenseBurnerBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalFacingBlock> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return state.get(FACING).getAxis() == Direction.Axis.X ? FACING_EAST_WEST : FACING_NORTH_SOUTH;
    }
}
