/*
 * Port of StarRailExpress's org.agmas.noellesroles.content.block.scene.CoffinBlock and
 * CoffinBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The mummy behavior is owned by the
 * scene climate of a live round; the block keeps the exact original geometry, pairing rules
 * and entity payload.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;
import org.jetbrains.annotations.Nullable;

/**
 * Coffin: horizontal {@code facing} plus the bed-style {@code part}, exactly the stored state
 * family — the head half lies one block ahead of the foot in the facing direction, like the
 * original. Half a block high (0.55), pairs break together, and only the foot half carries the
 * entity with the historical {@code Mummy}/{@code NearbyTicks}/{@code CooldownTicks} keys.
 * <p>
 * 棺材：水平 facing 加床式 part，精确的存储状态族——头半格沿 facing 方向位于足半格前一格，与原版一致。
 * 高 0.55 格，两半成对破坏，仅足半格携带实体，键为历史 Mummy/NearbyTicks/CooldownTicks。
 */
public class OriginalCoffinBlock extends Block implements BlockEntityProvider {
    public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    public static final EnumProperty<BedPart> PART = Properties.BED_PART;

    private static final VoxelShape SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 8.8, 16.0);

    public OriginalCoffinBlock(Settings settings) {
        super(settings.nonOpaque());
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(PART, BedPart.FOOT));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        Direction facing = ctx.getHorizontalPlayerFacing();
        BlockPos headPos = ctx.getBlockPos().offset(facing);
        return ctx.getWorld().getBlockState(headPos).canReplace(ctx)
                ? getDefaultState().with(FACING, facing).with(PART, BedPart.FOOT)
                : null;
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
        world.setBlockState(pos.offset(state.get(FACING)), state.with(PART, BedPart.HEAD), Block.NOTIFY_ALL);
    }

    @Override
    public boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        BlockPos other = otherHalf(pos, state);
        BlockState otherState = world.getBlockState(other);
        return otherState.isOf(this) && otherState.get(PART) != state.get(PART)
                || state.get(PART) == BedPart.FOOT;
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
            WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        if (direction == neighborDirection(state.get(PART), state.get(FACING))
                && (!neighborState.isOf(this) || neighborState.get(PART) == state.get(PART))) {
            return Blocks.AIR.getDefaultState();
        }
        return super.getStateForNeighborUpdate(state, direction, neighborState, world, pos, neighborPos);
    }

    private static Direction neighborDirection(BedPart part, Direction facing) {
        return part == BedPart.FOOT ? facing : facing.getOpposite();
    }

    private static BlockPos otherHalf(BlockPos pos, BlockState state) {
        return pos.offset(neighborDirection(state.get(PART), state.get(FACING)));
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return state.get(PART) == BedPart.FOOT ? new Entity(pos, state) : null;
    }

    /**
     * The foot half's payload under {@code noellesroles:coffin}: the bound mummy uuid and the
     * two dwell counters. The live mummy behavior belongs to the scene climate; this entity
     * only keeps the data exactly as the archive stores it.
     * <p>
     * 足半格在 noellesroles:coffin 实体类型下的载荷：绑定的木乃伊 UUID 与两个驻留计数。活体木乃伊
     * 行为归场景气候；本实体只按归档原样保存数据。
     */
    public static class Entity extends BlockEntity {
        private @Nullable UUID mummyUuid;
        private int nearbyTicks;
        private int cooldownTicks;

        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.NR, OriginalSceneBlocks.COFFIN), pos, state);
        }

        public @Nullable UUID mummyUuid() {
            return mummyUuid;
        }

        public int nearbyTicks() {
            return nearbyTicks;
        }

        public int cooldownTicks() {
            return cooldownTicks;
        }

        @Override
        protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.writeNbt(nbt, registryLookup);
            if (mummyUuid != null) {
                nbt.putUuid("Mummy", mummyUuid);
            }
            nbt.putInt("NearbyTicks", nearbyTicks);
            nbt.putInt("CooldownTicks", cooldownTicks);
        }

        @Override
        protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.readNbt(nbt, registryLookup);
            mummyUuid = nbt.containsUuid("Mummy") ? nbt.getUuid("Mummy") : null;
            nearbyTicks = nbt.getInt("NearbyTicks");
            cooldownTicks = nbt.getInt("CooldownTicks");
        }
    }
}
