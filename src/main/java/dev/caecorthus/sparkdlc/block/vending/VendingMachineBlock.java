package dev.caecorthus.sparkdlc.block.vending;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A two-block-tall vending machine, a map-maker prop. Right-click either half to open its shop; a creative-mode
 * operator sneak-right-clicks it (empty hand) to edit the goods instead (see {@link VendingMachineService}). Only the
 * lower half has a block entity; the upper half forwards every use to it. Like the sabotage fixtures it cannot be
 * broken outside creative and drops nothing. Breaking one half removes the other, as with a door.
 * <p>
 * 两格高的售货机，供地图作者使用的道具。右键任意半边打开商店；创造模式的管理员空手潜行右键则改为编辑货品（见
 * {@link VendingMachineService}）。只有下半部分带方块实体，上半部分把所有使用转交给它。与破坏系统的设施一样，创造模式以外
 * 无法破坏，也不掉落。破坏一半时另一半随之消失，与门相同。
 */
public class VendingMachineBlock extends Block implements BlockEntityProvider {
    public static final MapCodec<VendingMachineBlock> CODEC = createCodec(VendingMachineBlock::new);
    public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = Properties.DOUBLE_BLOCK_HALF;

    // Cabinet 14 wide, 15 deep, flush with the back of the block; the front faces FACING.
    // 机身宽 14、深 15，背面贴齐方块背面；正面朝向 FACING。
    private static final VoxelShape NORTH = Block.createCuboidShape(1, 0, 1, 15, 16, 16);
    private static final VoxelShape SOUTH = Block.createCuboidShape(1, 0, 0, 15, 16, 15);
    private static final VoxelShape EAST = Block.createCuboidShape(0, 0, 1, 15, 16, 15);
    private static final VoxelShape WEST = Block.createCuboidShape(1, 0, 1, 16, 16, 15);

    public VendingMachineBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState()
                .with(FACING, Direction.NORTH)
                .with(HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return switch (state.get(FACING)) {
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            default -> NORTH;
        };
    }

    /** The lower half of the machine {@code state} at {@code pos} belongs to. / {@code pos} 处方块所属售货机的下半部分。 */
    public static BlockPos lowerPos(BlockState state, BlockPos pos) {
        return state.get(HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos;
    }

    @Override
    @Nullable
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        BlockPos pos = ctx.getBlockPos();
        World world = ctx.getWorld();
        if (pos.getY() >= world.getTopY() - 1 || !world.getBlockState(pos.up()).canReplace(ctx)) {
            return null;
        }
        return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        world.setBlockState(pos.up(), state.with(HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
    }

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        if (state.get(HALF) == DoubleBlockHalf.UPPER) {
            BlockState below = world.getBlockState(pos.down());
            return below.isOf(this) && below.get(HALF) == DoubleBlockHalf.LOWER;
        }
        return true;
    }

    /** One half without the other turns to air, so a broken machine never leaves a floating half. / 缺了另一半的半边变成空气，破坏后不会留下悬空的半台。 */
    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                                   WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        DoubleBlockHalf half = state.get(HALF);
        if (direction.getAxis() == Direction.Axis.Y
                && (half == DoubleBlockHalf.LOWER) == (direction == Direction.UP)) {
            boolean partner = neighborState.isOf(this) && neighborState.get(HALF) != half
                    && neighborState.get(FACING) == state.get(FACING);
            return partner ? state : net.minecraft.block.Blocks.AIR.getDefaultState();
        }
        return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (player instanceof ServerPlayerEntity serverPlayer && world instanceof ServerWorld serverWorld) {
            BlockPos lower = lowerPos(state, pos);
            if (player.shouldCancelInteraction() && VendingMachineService.mayEdit(player)) {
                VendingMachineService.openEditor(serverPlayer, serverWorld, lower);
            } else {
                VendingMachineService.openShop(serverPlayer, serverWorld, lower);
            }
        }
        return ActionResult.success(world.isClient);
    }

    /**
     * A machine item that carries copied goods (Ctrl + pick block in creative) says how many filled slots it will
     * stock a placed machine with, since it looks like a plain one otherwise.
     * 带有复制货品的售货机物品（创造模式 Ctrl + 鼠标中键）会注明放下后带上多少个有货的货位，否则它看起来和普通物品一样。
     */
    @Override
    public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType options) {
        super.appendTooltip(stack, context, tooltip, options);
        int stocked = VendingMachineBlockEntity.stockedSlots(stack);
        if (stocked > 0) {
            tooltip.add(Text.translatable("block.sparkdlc.vending_machine.stocked", stocked).formatted(Formatting.GRAY));
        }
    }

    @Override
    @Nullable
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return state.get(HALF) == DoubleBlockHalf.LOWER ? new VendingMachineBlockEntity(pos, state) : null;
    }

    @Override
    protected BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(FACING, rotation.rotate(state.get(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(FACING)));
    }
}
