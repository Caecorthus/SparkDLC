/*
 * Port of StarRailExpress's org.agmas.noellesroles.content.block.LotteryMachineBlock and
 * LotteryMachineBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The draw itself — payment, weighted pick,
 * delivery — is owned by the scene commerce of a live round; the block keeps the exact original
 * geometry, pairing rules, translucent rendering and entity payload.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.EnumProperty;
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
 * Lottery machine: horizontal {@code facing} plus the {@code half} of a two-block-tall machine,
 * exactly the stored state family — upper half directly above the lower, like the original.
 * Full-cube shape, translucent like the original registration, and only the lower half carries
 * the entity with the historical {@code drawCost}/{@code drawCurrency}/{@code shop} keys.
 * <p>
 * 抽奖机：水平 facing 加两格高机器的 half，精确的存储状态族——上半格位于下半格正上方，与原版一致。
 * 整格形状，与原作注册一致的半透明渲染，仅下半格携带实体，键为历史 drawCost/drawCurrency/shop。
 */
public class OriginalLotteryMachineBlock extends Block implements BlockEntityProvider {
    /**
     * Payment and prizes stay with the scene service on the server; the block only claims the click on
     * both sides, so a usable held item is not used as well. / 付款与奖品仍由服务端场景服务处理；方块只在
     * 两端认领这次点击，免得手上的可用物品被一并使用。
     */
    @Override
    protected net.minecraft.util.ActionResult onUse(BlockState state, net.minecraft.world.World world, BlockPos pos,
            net.minecraft.entity.player.PlayerEntity player, net.minecraft.util.hit.BlockHitResult hit) {
        return net.minecraft.util.ActionResult.SUCCESS;
    }

    public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = Properties.DOUBLE_BLOCK_HALF;

    public OriginalLotteryMachineBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.fullCube();
    }

    @Override
    protected VoxelShape getSidesShape(BlockState state, BlockView world, BlockPos pos) {
        return VoxelShapes.fullCube();
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        BlockPos pos = ctx.getBlockPos();
        return pos.getY() < ctx.getWorld().getTopY() - 1 && ctx.getWorld().getBlockState(pos.up()).canReplace(ctx)
                ? getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite())
                : null;
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
        world.setBlockState(pos.up(), state.with(HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
            WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        DoubleBlockHalf half = state.get(HALF);
        Direction toOther = half == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
        if (direction == toOther
                && (!neighborState.isOf(this)
                        || neighborState.get(FACING) != state.get(FACING)
                        || neighborState.get(HALF) == half)) {
            return Blocks.AIR.getDefaultState();
        }
        return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return state.get(HALF) == DoubleBlockHalf.LOWER ? new Entity(pos, state) : null;
    }

    /**
     * The machine payload under {@code noellesroles:lottery_machine}: {@code drawCost},
     * {@code drawCurrency} and the {@code shop} prize list — written and read exactly as the
     * attachments store them, with the entries deep-copied before parsing so unknown item ids
     * round-trip byte-faithful. The draws themselves belong to the scene commerce.
     * <p>
     * noellesroles:lottery_machine 下的机器载荷：drawCost、drawCurrency 与 shop 奖池列表——读写与附件
     * 存储完全一致，条目在解析前深拷贝，因此未知物品 ID 按字节忠实往返。抽奖本身归场景交易层。
     */
    public static class Entity extends BlockEntity {
        /** One prize row of the historical shop list. / 历史商店列表的一行奖品。 */
        public record Entry(ItemStack stack, int price, String currency, int weight) {
        }

        private final List<Entry> items = new ArrayList<>();
        private final List<NbtCompound> rawEntries = new ArrayList<>();
        private int drawCost;
        private String drawCurrency = "";
        private String boundFile;

        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.NR, OriginalSceneBlocks.LOTTERY_MACHINE), pos, state);
        }

        public int drawCost() {
            return drawCost;
        }

        public String drawCurrency() {
            return drawCurrency;
        }

        public List<Entry> entries() {
            return new ArrayList<>(items);
        }

        @Override
        protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.writeNbt(nbt, registryLookup);
            nbt.putInt("drawCost", drawCost);
            nbt.putString("drawCurrency", drawCurrency);
            NbtList list = new NbtList();
            for (NbtCompound raw : rawEntries) {
                list.add(raw.copy());
            }
            for (int i = rawEntries.size(); i < items.size(); i++) {
                Entry entry = items.get(i);
                NbtCompound tag = new NbtCompound();
                tag.putInt("price", entry.price());
                tag.putString("currency", entry.currency());
                tag.putInt("weight", entry.weight());
                if (!entry.stack().isEmpty()) {
                    tag.put("item", entry.stack().encode(registryLookup));
                }
                list.add(tag);
            }
            nbt.put("shop", list);
            if (boundFile != null) {
                nbt.putString("boundFile", boundFile);
            }
        }

        @Override
        protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.readNbt(nbt, registryLookup);
            drawCost = nbt.getInt("drawCost");
            drawCurrency = nbt.getString("drawCurrency");
            boundFile = nbt.contains("boundFile") ? nbt.getString("boundFile") : null;
            items.clear();
            rawEntries.clear();
            if (nbt.contains("shop", NbtElement.LIST_TYPE)) {
                NbtList list = nbt.getList("shop", NbtElement.COMPOUND_TYPE);
                for (NbtElement element : list) {
                    if (!(element instanceof NbtCompound entry)) {
                        continue;
                    }
                    rawEntries.add(entry.copy());
                    ItemStack stack = entry.contains("item")
                            ? ItemStack.fromNbtOrEmpty(registryLookup, entry.getCompound("item"))
                            : ItemStack.EMPTY;
                    items.add(new Entry(stack, entry.getInt("price"), entry.getString("currency"), entry.getInt("weight")));
                }
            }
        }

        @Override
        public @Nullable BlockEntityUpdateS2CPacket toUpdatePacket() {
            return BlockEntityUpdateS2CPacket.create(this);
        }

        @Override
        public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registryLookup) {
            return createNbt(registryLookup);
        }
    }
}
