/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block_entity.SecurityMonitorBlockEntity,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC with the exact historical NBT table:
 * CameraPositions { Size, Pos_<i>: int[3] }.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The monitor's camera binding table: {@code CameraPositions} with a {@code Size} count and one
 * {@code Pos_<i>} int-array triple per bound camera, read and written verbatim like the
 * original, plus a non-persisted cycling cursor for the readout interaction.
 * <p>
 * 监控台的摄像头绑定表：CameraPositions 以 Size 计数，每个绑定摄像头一条 Pos_<i> int 三元组，
 * 读写格式与原作完全一致；另有不持久化的轮播游标供查阅交互使用。
 */
public class MapSecurityMonitorBlockEntity extends BlockEntity {
    private final List<BlockPos> cameraPositions = new ArrayList<>();
    private int cycleCursor;

    public MapSecurityMonitorBlockEntity(BlockPos pos, BlockState state) {
        super(MapContentBlocks.securityMonitorEntityType(), pos, state);
    }

    public void addCameraPosition(BlockPos pos) {
        if (!cameraPositions.contains(pos)) {
            cameraPositions.add(pos.toImmutable());
            markDirty();
        }
    }

    public List<BlockPos> getCameraPositions() {
        return new ArrayList<>(cameraPositions);
    }

    public boolean removeCameraPosition(BlockPos pos) {
        boolean removed = cameraPositions.remove(pos);
        if (removed) {
            markDirty();
        }
        return removed;
    }

    public void clearCameraPositions() {
        if (!cameraPositions.isEmpty()) {
            cameraPositions.clear();
            markDirty();
        }
    }

    public @Nullable Direction getCameraDirectionAt(World world, BlockPos pos) {
        BlockState cameraState = world.getBlockState(pos);
        if (cameraState.getBlock() instanceof MapCameraBlock) {
            return cameraState.get(net.minecraft.state.property.Properties.HORIZONTAL_FACING);
        }
        return null;
    }

    /** Advances the readout cursor and returns the index to show. / 推进查阅游标并返回应展示的序号。 */
    public int nextCycleIndex(int size) {
        int index = Math.floorMod(cycleCursor, Math.max(1, size));
        cycleCursor = (index + 1) % Math.max(1, size);
        return index;
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);
        NbtCompound positionsTag = new NbtCompound();
        positionsTag.putInt("Size", cameraPositions.size());
        for (int i = 0; i < cameraPositions.size(); i++) {
            BlockPos pos = cameraPositions.get(i);
            positionsTag.putIntArray("Pos_" + i, new int[]{pos.getX(), pos.getY(), pos.getZ()});
        }
        nbt.put("CameraPositions", positionsTag);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);
        if (nbt.contains("CameraPositions")) {
            NbtCompound positionsTag = nbt.getCompound("CameraPositions");
            int size = positionsTag.getInt("Size");
            cameraPositions.clear();
            for (int i = 0; i < size; i++) {
                if (positionsTag.contains("Pos_" + i)) {
                    int[] posArray = positionsTag.getIntArray("Pos_" + i);
                    if (posArray.length == 3) {
                        cameraPositions.add(new BlockPos(posArray[0], posArray[1], posArray[2]));
                    }
                }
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
