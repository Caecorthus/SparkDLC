/*
 * Port of StarRailExpress's io.wifi.starrailexpress.content.block.RemoteRedstoneBlock and
 * RemoteRedstoneBlockEntity, licensed GPL-3.0 by their authors;
 * original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC with the original wiring behavior intact:
 * the local redstone level drives the lit property, a delayed sync pushes it as the partner's
 * triggered property, and a triggered but locally unpowered relay feeds a strong 15.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.RedstoneTorchBlock;
import net.minecraft.block.Waterloggable;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Remote redstone relay: the torch family {@code lit} plus {@code triggered},
 * {@code pending_neighbor_update}, {@code pending_remote_sync} and {@code waterlogged}, exactly
 * the stored state family. A relay without local input outputs a strong 15 while remotely
 * triggered; local input rides the lit property and is forwarded to the bound partner one
 * scheduled tick later. The binding itself is the entity's relative {@code target} triple,
 * verbatim from the archive.
 * <p>
 * 远程红石继电器：火把族 lit 加 triggered、pending_neighbor_update、pending_remote_sync 与
 * waterlogged，精确的存储状态族。本地无输入的继电器在远程触发时输出 15 级强信号；本地输入经 lit
 * 属性承载，并在延迟一个计划 tick 后转发给绑定对端。绑定本身是实体相对坐标 target 三元组，与归档
 * 逐字一致。
 */
public class OriginalRemoteRedstoneBlock extends RedstoneTorchBlock implements BlockEntityProvider, Waterloggable {
    public static final BooleanProperty WATERLOGGED = Properties.WATERLOGGED;
    public static final BooleanProperty TRIGGERED = BooleanProperty.of("triggered");
    public static final BooleanProperty PENDING_NEIGHBOR_UPDATE = BooleanProperty.of("pending_neighbor_update");
    public static final BooleanProperty PENDING_REMOTE_SYNC = BooleanProperty.of("pending_remote_sync");

    public OriginalRemoteRedstoneBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(LIT, false).with(WATERLOGGED, false).with(TRIGGERED, false)
                .with(PENDING_NEIGHBOR_UPDATE, false).with(PENDING_REMOTE_SYNC, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(WATERLOGGED, LIT, TRIGGERED, PENDING_NEIGHBOR_UPDATE, PENDING_REMOTE_SYNC);
    }

    // -----------------------------------------------------------------------------------------------------------
    // Redstone output: no local input plus a remote trigger means a full signal.
    // 红石输出：本地无输入加远程触发即满格信号。
    // -----------------------------------------------------------------------------------------------------------

    @Override
    protected int getWeakRedstonePower(BlockState state, BlockView world, BlockPos pos, Direction direction) {
        return !state.get(LIT) && state.get(TRIGGERED) ? 15 : 0;
    }

    // -----------------------------------------------------------------------------------------------------------
    // Local input tracking, verbatim from the original. / 本地输入跟踪，逐字移植自原作。
    // -----------------------------------------------------------------------------------------------------------

    @Override
    protected void neighborUpdate(BlockState state, World world, BlockPos pos, Block sourceBlock, BlockPos sourcePos,
            boolean notify) {
        if (world.isClient || pos.equals(sourcePos)) {
            return;
        }
        // A remote trigger owns the line; local changes are ignored while it lasts.
        // 远程触发占用线路期间忽略本地变化。
        if (state.get(TRIGGERED)) {
            return;
        }
        boolean powered = world.isReceivingRedstonePower(pos);
        boolean lit = state.get(LIT);
        if (powered != lit) {
            BlockState newState = state.with(LIT, powered)
                    .with(PENDING_REMOTE_SYNC, true)
                    .with(PENDING_NEIGHBOR_UPDATE, true);
            world.setBlockState(pos, newState, Block.NOTIFY_LISTENERS);
            if (world instanceof ServerWorld serverWorld && !serverWorld.getBlockTickScheduler().isQueued(pos, this)) {
                serverWorld.scheduleBlockTick(pos, this, 1);
            }
        }
    }

    /**
     * Called by the bound partner to push its input level onto this relay's triggered state,
     * verbatim from the original — including the quirk that releasing the trigger forces lit on.
     * 由绑定对端调用，把其输入电平推到本继电器的触发态，逐字移植自原作——包括解除触发会强制点亮
     * lit 的怪癖。
     */
    public void onRemoteTrigger(BlockState state, World world, BlockPos pos, boolean triggered) {
        if (world.isClient) {
            return;
        }
        if (triggered && state.get(LIT)) {
            return;
        }
        if (triggered == state.get(TRIGGERED)) {
            return;
        }
        BlockState newState = state.with(TRIGGERED, triggered).with(PENDING_NEIGHBOR_UPDATE, true);
        if (!triggered) {
            newState = newState.with(LIT, true);
        }
        world.setBlockState(pos, newState, Block.NOTIFY_LISTENERS);
        if (world instanceof ServerWorld serverWorld && !serverWorld.getBlockTickScheduler().isQueued(pos, this)) {
            serverWorld.scheduleBlockTick(pos, this, 1);
        }
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        boolean needRemoteSync = state.get(PENDING_REMOTE_SYNC);
        boolean needNeighborUpdate = state.get(PENDING_NEIGHBOR_UPDATE);
        BlockState newState = state;

        // 1. Forward the local input level to the bound partner. / 将本地输入电平转发给绑定对端。
        if (needRemoteSync) {
            newState = newState.with(PENDING_REMOTE_SYNC, false);
            if (world.getBlockEntity(pos) instanceof Entity entity && entity.targetOffset() != null) {
                BlockPos targetPos = pos.add(entity.targetOffset());
                if (world.getBlockEntity(targetPos) instanceof Entity) {
                    BlockState targetState = world.getBlockState(targetPos);
                    if (targetState.getBlock() instanceof OriginalRemoteRedstoneBlock targetBlock) {
                        targetBlock.onRemoteTrigger(targetState, world, targetPos, newState.get(LIT));
                    }
                }
            }
        }

        // 2. Re-notify the neighborhood so the output level settles. / 重新通报邻域，使输出电平落定。
        if (needNeighborUpdate) {
            newState = newState.with(PENDING_NEIGHBOR_UPDATE, false);
            world.updateNeighbors(pos, this);
            world.updateComparators(pos, this);
        }

        if (needRemoteSync || needNeighborUpdate) {
            world.setBlockState(pos, newState, Block.NOTIFY_LISTENERS);
        }
    }

    // -----------------------------------------------------------------------------------------------------------
    // Waterlogging and entity plumbing. / 含水与实体管线。
    // -----------------------------------------------------------------------------------------------------------

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.get(WATERLOGGED) ? Fluids.WATER.getStill(false) : super.getFluidState(state);
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            if (world.getBlockEntity(pos) instanceof Entity) {
                world.removeBlockEntity(pos);
            }
            super.onStateReplaced(state, world, pos, newState, moved);
        }
    }

    /**
     * The relay binding under the legacy {@code trainmurdermystery:remote_redstone} type: the
     * relative {@code target} triple ({@code x/y/z} ints), verbatim from the archive. A missing
     * or empty triple means unbound, exactly like the original's nullable position.
     * <p>
     * 旧 trainmurdermystery:remote_redstone 类型下的继电器绑定：相对坐标 target 三元组（x/y/z 整数），
     * 与归档逐字一致。缺失或空三元组表示未绑定，与原作的可空位置完全一致。
     */
    public static class Entity extends BlockEntity {
        private @Nullable BlockPos targetOffset;

        public Entity(BlockPos pos, BlockState state) {
            super(OriginalSceneBlocks.entityType(OriginalSceneBlocks.TMM, OriginalSceneBlocks.REMOTE_REDSTONE), pos, state);
        }

        public @Nullable BlockPos targetOffset() {
            return targetOffset;
        }

        @Override
        protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.writeNbt(nbt, registryLookup);
            NbtCompound target = new NbtCompound();
            if (targetOffset != null) {
                target.putInt("x", targetOffset.getX());
                target.putInt("y", targetOffset.getY());
                target.putInt("z", targetOffset.getZ());
            }
            nbt.put("target", target);
        }

        @Override
        protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
            super.readNbt(nbt, registryLookup);
            if (nbt.contains("target")) {
                NbtCompound target = nbt.getCompound("target");
                targetOffset = target.contains("x") && target.contains("y") && target.contains("z")
                        ? new BlockPos(target.getInt("x"), target.getInt("y"), target.getInt("z"))
                        : null;
            } else {
                targetOffset = null;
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
