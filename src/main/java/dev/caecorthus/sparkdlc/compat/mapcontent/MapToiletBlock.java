/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block.ToiletBlock and
 * CouchBlock (old trainmurdermystery content lineage), licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The original's toilet-poison item belongs
 * to the role content the DLC does not ship, so poison can only arrive through stored NBT —
 * but once present it behaves fully: a seated player is poisoned dead after the same 40 ticks.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The old-TMM light toilet: horizontal {@code facing} plus the {@code arms} enum with the couch
 * placement logic (sneak-place forces the single armrest shape, placing beside a same-facing
 * couch picks the matching left/right armrest). Sitting mounts the invisible seat; a poisoned
 * toilet kills its sitter two seconds in, then resets — see the entity for the countdown.
 * <p>
 * 旧 TMM 亮马桶：水平 facing 加 arms 枚举与沙发放置逻辑（潜行放置强制单体扶手形，贴着同朝向沙发放置
 * 自动选左右扶手）。右键坐上隐形座位；被下毒的马桶会在坐稳两秒后毒杀乘坐者并重置——倒计时见方块实体。
 */
public class MapToiletBlock extends MapMountableBlock implements BlockEntityProvider {
    public static final EnumProperty<CouchArms> ARMS = EnumProperty.of("arms", CouchArms.class);
    private static final VoxelShape SHAPE = Block.createCuboidShape(1.0, 0.0, 1.0, 15.0, 13.0, 15.0);

    public MapToiletBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState()
                .with(ARMS, CouchArms.SINGLE)
                .with(Properties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    public Vec3d getNorthFacingSitPos(World world, BlockState state, BlockPos pos) {
        return new Vec3d(0.5, SHAPE.getMax(Direction.Axis.Y), 0.5);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(ARMS, Properties.HORIZONTAL_FACING);
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        BlockState state = getDefaultState()
                .with(Properties.HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing().getOpposite())
                .with(ARMS, CouchArms.NO_ARMS);
        BlockState clicked = ctx.getWorld().getBlockState(ctx.getBlockPos().offset(ctx.getSide().getOpposite()));
        if (ctx.shouldCancelInteraction()) {
            state = state.with(ARMS, CouchArms.SINGLE);
        } else if (clicked.getBlock() instanceof MapToiletBlock
                && clicked.get(Properties.HORIZONTAL_FACING).equals(state.get(Properties.HORIZONTAL_FACING))) {
            if (clicked.get(Properties.HORIZONTAL_FACING).rotateYClockwise().equals(ctx.getSide())) {
                state = state.with(ARMS, CouchArms.RIGHT);
            } else if (clicked.get(Properties.HORIZONTAL_FACING).rotateYCounterclockwise().equals(ctx.getSide())) {
                state = state.with(ARMS, CouchArms.LEFT);
            }
        }
        return state;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        ActionResult result = super.onUse(state, world, pos, player, hit);
        if (result.isAccepted() && !world.isClient
                && world.getBlockEntity(pos) instanceof MapToiletBlockEntity toilet
                && player.getVehicle() instanceof MapSeatEntity seat
                && pos.equals(seat.getSeatPos())) {
            toilet.playerSat(player.getUuid());
        }
        return result;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MapToiletBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(World world, BlockState state,
            BlockEntityType<T> type) {
        if (world.isClient || type != MapContentBlocks.toiletEntityType()) {
            return null;
        }
        return (w, p, s, entity) -> MapToiletBlockEntity.serverTick(w, p, s, (MapToiletBlockEntity) entity);
    }

    static Settings toiletSettings() {
        return Settings.copy(Blocks.QUARTZ_BLOCK).nonOpaque().strength(1.5F, 6.0F);
    }
}
