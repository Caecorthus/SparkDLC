package dev.caecorthus.sparkdlc.block.teleport;

import dev.caecorthus.sparkdlc.SparkDlcBlockEntities;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import org.jetbrains.annotations.Nullable;

/**
 * Where a teleport pad sends a player, kept as an offset from the pad itself, and whether the pad announces its use.
 * A map template, the match copies made from it and the lobby map reset all copy block entity data together with the
 * blocks, so an offset keeps pointing at the same landing or partner pad wherever the whole map is copied to.
 * <p>
 * 传送点要把玩家送去的位置，以相对传送点自身的偏移保存，另记录传送点是否提示有人传送。地图模板、由模板生成的对局副本以及
 * 大厅地图重置都会把方块实体数据连同方块一起复制，因此无论整张地图被复制到哪里，偏移都仍然指向同一个落点或配对传送点。
 */
public class TeleportPadBlockEntity extends BlockEntity {
    private static final String TARGET_KEY = "target";
    private static final String ANNOUNCE_KEY = "announce";

    @Nullable
    private Vec3i offset;
    private boolean announce;

    public TeleportPadBlockEntity(BlockPos pos, BlockState state) {
        super(SparkDlcBlockEntities.teleportPad(), pos, state);
    }

    /** The linked block, or null when the pad has no link. / 绑定的方块；未绑定时为 null。 */
    @Nullable
    public BlockPos target() {
        return offset == null ? null : pos.add(offset);
    }

    /** Server: links the pad to {@code target}, or unlinks it with null. / 服务端：把传送点绑定到 {@code target}，传 null 则解除绑定。 */
    void setTarget(@Nullable BlockPos target) {
        offset = target == null || target.equals(pos) ? null : target.subtract(pos);
        markDirty();
    }

    /** Whether everyone in the world is told when someone teleports from this pad. / 有人从这里传送时是否告知本世界的所有人。 */
    public boolean announces() {
        return announce;
    }

    void setAnnounce(boolean announce) {
        this.announce = announce;
        markDirty();
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.readNbt(nbt, registries);
        int[] stored = nbt.getIntArray(TARGET_KEY);
        offset = stored.length == 3 && (stored[0] != 0 || stored[1] != 0 || stored[2] != 0)
                ? new Vec3i(stored[0], stored[1], stored[2]) : null;
        announce = nbt.getBoolean(ANNOUNCE_KEY);
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.writeNbt(nbt, registries);
        if (offset != null) {
            nbt.putIntArray(TARGET_KEY, new int[]{offset.getX(), offset.getY(), offset.getZ()});
        }
        if (announce) {
            nbt.putBoolean(ANNOUNCE_KEY, true);
        }
    }
}
