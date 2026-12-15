/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block_entity.ZiplineBlockEntity,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The archive-format contract is kept bit for
 * bit: connections persist as relative [dx, dy, dz] int arrays under "Connections", and the
 * pre-relative absolute "ConnectedPositions" compounds of the 1.0 era still migrate on read.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIntArray;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Zipline anchor payload entity: the wire endpoints of one anchor post. Connections persist as
 * offsets relative to this post, exactly the format the archived block entities store, because a
 * layer copy rewrites only x/y/z — absolute endpoints would wire the copy back onto the template
 * area. The absolute-position view is cached per change and swapped as a whole, so a renderer
 * reading it mid-frame can never catch a mutation.
 * <p>
 * 滑索锚点数据实体：一根锚柱的索道端点。连接以相对本柱的偏移持久化，与归档方块实体存储格式完全一致——
 * 整区复制只改写 x/y/z，绝对端点会让复制出的索道反连回模板区。绝对坐标视图按次缓存并整体替换，
 * 渲染器中途读取绝不会撞上修改。
 */
public class MapZiplineBlockEntity extends BlockEntity {
    private static final String CONNECTIONS_KEY = "Connections";
    /** The pre-relative absolute-coordinate format of the 1.0 era, migrated on read. / 1.0 时期绝对坐标格式，读取时迁移。 */
    private static final String LEGACY_CONNECTIONS_KEY = "ConnectedPositions";

    private final Set<Vec3i> connectionOffsets = new HashSet<>();
    /** Absolute endpoints, rebuilt whole on every change. / 绝对端点，每次改动整体重建。 */
    @Nullable
    private Set<BlockPos> resolvedCache;

    public MapZiplineBlockEntity(BlockPos pos, BlockState state) {
        super(MapZiplineBlock.entityType(), pos, state);
    }

    public Set<BlockPos> getConnectedPositions() {
        Set<BlockPos> cached = resolvedCache;
        if (cached == null) {
            Set<BlockPos> positions = new LinkedHashSet<>(connectionOffsets.size());
            for (Vec3i offset : connectionOffsets) {
                positions.add(pos.add(offset));
            }
            cached = Collections.unmodifiableSet(positions);
            resolvedCache = cached;
        }
        return cached;
    }

    public void addConnection(BlockPos target) {
        Vec3i offset = toOffset(target);
        if (offset != null && connectionOffsets.add(offset)) {
            onConnectionsChanged();
        }
    }

    public void removeConnection(BlockPos target) {
        Vec3i offset = toOffset(target);
        if (offset != null && connectionOffsets.remove(offset)) {
            onConnectionsChanged();
        }
    }

    private void onConnectionsChanged() {
        resolvedCache = null;
        markDirty();
        sync();
    }

    public boolean hasAnyConnection() {
        return !connectionOffsets.isEmpty();
    }

    @Nullable
    private Vec3i toOffset(BlockPos target) {
        Vec3i offset = target.subtract(pos);
        return offset.equals(Vec3i.ZERO) ? null : offset;
    }

    private void sync() {
        World world = this.world;
        if (world != null && !world.isClient) {
            world.updateListeners(pos, getCachedState(), getCachedState(), net.minecraft.block.Block.NOTIFY_ALL);
        }
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        NbtList list = new NbtList();
        for (Vec3i offset : connectionOffsets) {
            list.add(new NbtIntArray(new int[] { offset.getX(), offset.getY(), offset.getZ() }));
        }
        nbt.put(CONNECTIONS_KEY, list);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        connectionOffsets.clear();
        resolvedCache = null;
        NbtElement connectionsTag = nbt.get(CONNECTIONS_KEY);
        if (connectionsTag instanceof NbtList connections) {
            // Int arrays are the live format; some archives carry the same triplets as plain int
            // lists, and both are read leniently — the connections are offsets either way.
            // int 数组是现行格式；部分归档以普通 int 列表携带同样的三元组，两者都宽容读取——
            // 无论如何这些连接都是偏移量。
            for (NbtElement element : connections) {
                if (element instanceof NbtIntArray intArray) {
                    int[] offset = intArray.getIntArray();
                    if (offset.length == 3) {
                        addOffset(new Vec3i(offset[0], offset[1], offset[2]));
                    }
                } else if (element instanceof NbtList triplet && triplet.size() >= 3) {
                    addOffset(new Vec3i(intAt(triplet, 0), intAt(triplet, 1), intAt(triplet, 2)));
                }
            }
        } else if (nbt.contains(LEGACY_CONNECTIONS_KEY, NbtElement.LIST_TYPE)) {
            for (NbtElement element : nbt.getList(LEGACY_CONNECTIONS_KEY, NbtElement.COMPOUND_TYPE)) {
                if (element instanceof NbtCompound posTag) {
                    addOffset(toOffset(new BlockPos(posTag.getInt("X"), posTag.getInt("Y"), posTag.getInt("Z"))));
                }
            }
        }
    }

    private static int intAt(NbtList list, int index) {
        NbtElement element = list.get(index);
        return element instanceof net.minecraft.nbt.AbstractNbtNumber number ? number.intValue() : 0;
    }

    private void addOffset(@Nullable Vec3i offset) {
        if (offset != null && !offset.equals(Vec3i.ZERO)) {
            connectionOffsets.add(offset);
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
