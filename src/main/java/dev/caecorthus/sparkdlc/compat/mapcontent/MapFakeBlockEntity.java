/*
 * Behavioral port of StarRailExpress's BreakingBridgeBlockEntity (as used by the fake block),
 * GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Fabric/Yarn port with the exact historical NBT keys: now_time/breaking_time/restoring_time/
 * breaking_stage/BlockState/BlockEntityTag.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryOps;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The fake block's payload, stored under the historical {@code noellesroles:breaking_bridge}
 * entity type: the disguise block state with its optional block-entity tag, the break countdown
 * ({@code now_time}/{@code breaking_time}), the restore delay and the breaking stage. The
 * countdown runs on the entity ticker; at zero the block goes broken and schedules its own
 * recovery, exactly the original's split of duties.
 * <p>
 * 假方块的数据，存于历史 noellesroles:breaking_bridge 实体类型下：伪装方块状态及其可选方块实体标签、
 * 断裂倒计时（now_time/breaking_time）、恢复延迟与断裂阶段。倒计时由实体 ticker 驱动；归零时方块进入
 * 断裂并自行安排恢复，职责划分与原作一致。
 */
public class MapFakeBlockEntity extends BlockEntity {
    public int breakingStage;
    public int nowTime = -1;
    public int breakingTime = 10;
    public int restoringTime = 80;
    @Nullable
    private BlockState displayState;
    @Nullable
    private NbtCompound blockEntityTag;

    public MapFakeBlockEntity(BlockPos pos, BlockState state) {
        super(MapContentBlocks.fakeBlockEntityType(), pos, state);
    }

    public @Nullable BlockState displayState() {
        return displayState;
    }

    public int nowTime() {
        return nowTime;
    }

    public void setDisplayState(@Nullable BlockState displayState) {
        this.displayState = displayState;
        sync();
    }

    private void sync() {
        markDirty();
        if (world != null) {
            world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
        }
    }

    public void tick(World world, BlockPos pos, BlockState state) {
        if (this.nowTime >= 0 && this.nowTime < this.breakingTime) {
            this.nowTime++;
            if (this.nowTime >= this.breakingTime) {
                this.nowTime = -1;
                broken(world, pos, state);
            }
        }
    }

    public void startBreaking(ServerWorld world, BlockPos pos) {
        this.nowTime = 0;
        if (this.breakingTime <= 0) {
            this.breakingTime = 1;
        }
        if (this.restoringTime <= 0) {
            this.restoringTime = 1;
        }
        net.minecraft.sound.SoundEvent sound = SoundEvents.BLOCK_WOOD_HIT;
        float pitch = 0.7f;
        float volume = 0.8f;
        if (displayState != null) {
            sound = displayState.getSoundGroup().getHitSound();
            pitch = displayState.getSoundGroup().getPitch();
            volume = displayState.getSoundGroup().getVolume();
        }
        world.playSound(null, pos, sound, SoundCategory.BLOCKS, volume, pitch);
        notifyPlayers(world, pos, getCachedState(), true, false);
        sync();
    }

    private void broken(World world, BlockPos pos, BlockState state) {
        if (world.isClient || !(world instanceof ServerWorld serverWorld)) {
            return;
        }
        this.nowTime = -1;
        notifyPlayers(serverWorld, pos, state, true, true);
        world.setBlockState(pos, state.with(MapFakeBlock.BROKEN, true), Block.NOTIFY_ALL);
        if (state.getBlock() instanceof MapFakeBlock fakeBlock) {
            fakeBlock.scheduleRecovery(serverWorld, pos, restoringTime);
        }
        sync();
    }

    public void recovered(ServerWorld world, BlockPos pos) {
        notifyPlayers(world, pos, getCachedState(), false, true);
    }

    private void notifyPlayers(ServerWorld world, BlockPos pos, BlockState state, boolean isBroken, boolean hasSound) {
        net.minecraft.sound.SoundEvent sound = isBroken ? SoundEvents.BLOCK_WOOD_BREAK : SoundEvents.BLOCK_WOOD_PLACE;
        float pitch = 0.7f;
        float volume = 0.8f;
        BlockState particles = displayState != null ? displayState : state;
        if (displayState != null) {
            sound = isBroken ? displayState.getSoundGroup().getBreakSound() : displayState.getSoundGroup().getPlaceSound();
            pitch = displayState.getSoundGroup().getPitch();
            volume = displayState.getSoundGroup().getVolume();
        }
        world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, particles),
                pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, isBroken ? 10 : 6, 0.3, 0.05, 0.3, 0.0);
        if (hasSound) {
            world.playSound(null, pos, sound, SoundCategory.BLOCKS, volume, pitch);
        }
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);
        if (displayState != null) {
            nbt.put("BlockState", NbtHelper.fromBlockState(displayState));
        }
        if (blockEntityTag != null) {
            nbt.put("BlockEntityTag", blockEntityTag.copy());
        }
        nbt.putInt("now_time", nowTime);
        nbt.putInt("breaking_stage", breakingStage);
        nbt.putInt("breaking_time", breakingTime);
        nbt.putInt("restoring_time", restoringTime);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);
        if (nbt.contains("BlockState")) {
            this.displayState = NbtHelper.toBlockState(registryLookup.getWrapperOrThrow(
                    net.minecraft.registry.RegistryKeys.BLOCK), nbt.getCompound("BlockState"));
        }
        if (nbt.contains("BlockEntityTag")) {
            this.blockEntityTag = nbt.getCompound("BlockEntityTag").copy();
        }
        if (nbt.contains("breaking_stage")) {
            this.breakingStage = nbt.getInt("breaking_stage");
        }
        if (nbt.contains("breaking_time")) {
            this.breakingTime = nbt.getInt("breaking_time");
        }
        if (nbt.contains("restoring_time")) {
            this.restoringTime = nbt.getInt("restoring_time");
        }
        if (nbt.contains("now_time")) {
            this.nowTime = nbt.getInt("now_time");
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
