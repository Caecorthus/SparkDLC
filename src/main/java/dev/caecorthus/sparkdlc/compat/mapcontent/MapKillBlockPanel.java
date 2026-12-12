/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.KillBlockPanel,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC on the multipart panel mechanics of
 * io.wifi.starrailexpress.content.block.BarrierPanelBlock (same project, GPL-3.0).
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.Waterloggable;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import org.jetbrains.annotations.Nullable;

/**
 * Kill panel: the six-direction multipart plate the attachments store ({@code down/east/north/
 * south/up/west} plus {@code waterlogged}), one thin plate per attached face. Any living entity
 * of a playing survival player touching it dies of {@code sparkdlc:fell_out_of_train}, the
 * death reason the original kill blocks share.
 * <p>
 * 杀戮面板：附件存储的六向 multipart 薄板（down/east/north/south/up/west 加 waterlogged），每个附着面一块
 * 薄板。触碰到它的对局中生存玩家死于 sparkdlc:fell_out_of_train——原作杀戮方块共用的死因。
 */
public class MapKillBlockPanel extends Block implements Waterloggable {
    private static final VoxelShape DOWN_SHAPE = Block.createCuboidShape(0.0, 14.0, 0.0, 16.0, 16.0, 16.0);
    private static final VoxelShape UP_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 2.0, 16.0);
    private static final VoxelShape NORTH_SHAPE = Block.createCuboidShape(0.0, 0.0, 14.0, 16.0, 16.0, 16.0);
    private static final VoxelShape SOUTH_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 16.0, 2.0);
    private static final VoxelShape WEST_SHAPE = Block.createCuboidShape(14.0, 0.0, 0.0, 16.0, 16.0, 16.0);
    private static final VoxelShape EAST_SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 2.0, 16.0, 16.0);

    public MapKillBlockPanel(Settings settings) {
        super(settings);
        BlockState state = getDefaultState();
        for (BooleanProperty face : faces()) {
            state = state.with(face, false);
        }
        setDefaultState(state.with(Properties.WATERLOGGED, false));
    }

    static BooleanProperty[] faces() {
        return new BooleanProperty[]{Properties.DOWN, Properties.UP, Properties.NORTH, Properties.SOUTH,
                Properties.WEST, Properties.EAST};
    }

    static BooleanProperty faceProperty(Direction direction) {
        return switch (direction) {
            case DOWN -> Properties.DOWN;
            case UP -> Properties.UP;
            case NORTH -> Properties.NORTH;
            case SOUTH -> Properties.SOUTH;
            case WEST -> Properties.WEST;
            case EAST -> Properties.EAST;
        };
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.DOWN, Properties.UP, Properties.NORTH, Properties.SOUTH, Properties.WEST,
                Properties.EAST, Properties.WATERLOGGED);
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        Direction face = ctx.getSide();
        BlockState existing = ctx.getWorld().getBlockState(ctx.getBlockPos());
        boolean water = ctx.getWorld().getFluidState(ctx.getBlockPos()).isOf(Fluids.WATER);
        if (existing.getBlock() instanceof MapKillBlockPanel) {
            return existing.with(faceProperty(face), true);
        }
        return getDefaultState().with(faceProperty(face), true).with(Properties.WATERLOGGED, water);
    }

    @Override
    protected boolean canReplace(BlockState state, ItemPlacementContext context) {
        if (context.getStack().isOf(asItem()) && !state.get(faceProperty(context.getSide()))) {
            return true;
        }
        return super.canReplace(state, context);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        VoxelShape shape = VoxelShapes.empty();
        if (state.get(Properties.DOWN)) shape = VoxelShapes.union(shape, DOWN_SHAPE);
        if (state.get(Properties.UP)) shape = VoxelShapes.union(shape, UP_SHAPE);
        if (state.get(Properties.NORTH)) shape = VoxelShapes.union(shape, NORTH_SHAPE);
        if (state.get(Properties.SOUTH)) shape = VoxelShapes.union(shape, SOUTH_SHAPE);
        if (state.get(Properties.WEST)) shape = VoxelShapes.union(shape, WEST_SHAPE);
        if (state.get(Properties.EAST)) shape = VoxelShapes.union(shape, EAST_SHAPE);
        return shape.isEmpty() ? UP_SHAPE : shape;
    }

    @Override
    protected void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
        if (!world.isClient && entity instanceof ServerPlayerEntity player
                && (GameFunctions.isPlayerAliveAndSurvival(player) || GameFunctions.isPlayerPlayingAndAlive(player))) {
            MapHazardStrike.strike(player, false, null, MapContentBlocks.DEATH_FELL, false);
        }
        super.onEntityCollision(state, world, pos, entity);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.get(Properties.WATERLOGGED) ? Fluids.WATER.getStill(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
            WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        if (state.get(Properties.WATERLOGGED)) {
            world.scheduleFluidTick(pos, Fluids.WATER, Fluids.WATER.getTickRate(world));
        }
        return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
    }
}
