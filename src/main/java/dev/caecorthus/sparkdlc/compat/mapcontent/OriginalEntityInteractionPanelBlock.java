/*
 * Port of StarRailExpress's io.wifi.starrailexpress.content.block.EntityInteractionPanelBlock,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The trigger runtime is owned by the scene
 * signals of a live round; the block keeps the exact original state family, geometry, light
 * and redstone-output contract.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.Waterloggable;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;
import org.jetbrains.annotations.Nullable;

/**
 * Entity interaction panel: the six-way {@code facing} plus {@code powered} and
 * {@code waterlogged}, exactly the stored state family. A wall-hugging sheet a tenth of a
 * pixel thick on the face it attaches to (the original mirrors the up/down shapes, which this
 * port keeps verbatim), invisible, no collision, full brightness. It dies when the block it
 * clings to goes away, like the original. {@code powered} is the redstone-output state the
 * scene signals write, feeding a weak 15 into every neighbor while set.
 * <p>
 * 实体交互镶板：六向 facing 加 powered 与 waterlogged，精确的存储状态族。紧贴附着面的 0.1 像素薄片
 * （原作对上下两面做了镜像，本移植逐字保留），隐形，无碰撞，全亮度。依附方块消失时随之消亡，与原版
 * 一致。powered 是场景信号写入的红石输出状态，置位时向每个邻居输送 15 级弱信号。
 */
public class OriginalEntityInteractionPanelBlock extends Block implements BlockEntityProvider, Waterloggable {
    public static final DirectionProperty FACING = Properties.FACING;
    public static final BooleanProperty POWERED = Properties.POWERED;
    public static final BooleanProperty WATERLOGGED = Properties.WATERLOGGED;

    private static final VoxelShape UP_SHAPE = Block.createCuboidShape(0.0, 15.9, 0.0, 16.0, 16.0, 16.0);
    private static final VoxelShape DOWN_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 0.1, 16.0);
    private static final VoxelShape EAST_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 0.1, 16.0, 16.0);
    private static final VoxelShape WEST_SHAPE = Block.createCuboidShape(15.9, 0.0, 0.0, 16.0, 16.0, 16.0);
    private static final VoxelShape SOUTH_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 16.0, 0.1);
    private static final VoxelShape NORTH_SHAPE = Block.createCuboidShape(0.0, 0.0, 15.9, 16.0, 16.0, 16.0);
    private static final Map<Direction, VoxelShape> SHAPES_FOR_DIRECTIONS = new EnumMap<>(Direction.class);

    static {
        // The up/down assignment mirrors the original exactly (up gets the floor sheet).
        // 上下两面的指定与原作完全一致（上方向取地板薄片）。
        SHAPES_FOR_DIRECTIONS.put(Direction.NORTH, NORTH_SHAPE);
        SHAPES_FOR_DIRECTIONS.put(Direction.EAST, EAST_SHAPE);
        SHAPES_FOR_DIRECTIONS.put(Direction.SOUTH, SOUTH_SHAPE);
        SHAPES_FOR_DIRECTIONS.put(Direction.WEST, WEST_SHAPE);
        SHAPES_FOR_DIRECTIONS.put(Direction.UP, DOWN_SHAPE);
        SHAPES_FOR_DIRECTIONS.put(Direction.DOWN, UP_SHAPE);
    }

    public OriginalEntityInteractionPanelBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(POWERED, false).with(WATERLOGGED, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED, WATERLOGGED);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPES_FOR_DIRECTIONS.getOrDefault(state.get(FACING), VoxelShapes.fullCube());
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.empty();
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.INVISIBLE;
    }

    @Override
    public float getAmbientOcclusionLightLevel(BlockState state, BlockView world, BlockPos pos) {
        return 1.0F;
    }

    @Override
    public boolean isTransparent(BlockState state, BlockView world, BlockPos pos) {
        return true;
    }

    @Override
    public boolean emitsRedstonePower(BlockState state) {
        return true;
    }

    @Override
    public int getWeakRedstonePower(BlockState state, BlockView world, BlockPos pos, Direction direction) {
        return state.get(POWERED) ? 15 : 0;
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.get(WATERLOGGED) ? Fluids.WATER.getStill(false) : super.getFluidState(state);
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        FluidState fluidState = ctx.getWorld().getFluidState(ctx.getBlockPos());
        return getDefaultState().with(FACING, ctx.getSide())
                .with(WATERLOGGED, fluidState.getFluid() == Fluids.WATER);
    }

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        Direction facing = state.get(FACING);
        BlockPos attachedPos = pos.offset(facing.getOpposite());
        return Block.isFaceFullSquare(world.getBlockState(attachedPos).getSidesShape(world, attachedPos), facing);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
            WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        if (state.get(WATERLOGGED)) {
            world.scheduleFluidTick(pos, Fluids.WATER, Fluids.WATER.getTickRate(world));
        }
        Direction facing = state.get(FACING);
        if (direction == facing.getOpposite() && !state.canPlaceAt(world, pos)) {
            return Blocks.AIR.getDefaultState();
        }
        return state;
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new OriginalEntityInteractionBlockEntity(pos, state);
    }
}
