/*
 * Behavioral port of StarRailExpress's io.wifi.starrailexpress.content.block.entity.SeatEntity,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC; valid seats are the mountable map-content
 * blocks instead of the original mod's class hierarchy.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.entity.Dismounting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * An invisible one-block seat: it discards itself the moment it carries no passenger or its
 * block stops being a seat. Canonical id {@code sparkdlc:mapcontent_seat}.
 * <p>
 * 隐形的单格座位实体：无人乘坐或其方块不再是座位时自行消亡。规范 ID sparkdlc:mapcontent_seat。
 */
public class MapSeatEntity extends Entity {
    public static final EntityType<MapSeatEntity> TYPE = Registry.register(
            Registries.ENTITY_TYPE,
            net.minecraft.util.Identifier.of("sparkdlc", "mapcontent_seat"),
            EntityType.Builder.<MapSeatEntity>create(MapSeatEntity::new, SpawnGroup.MISC)
                    .dimensions(0.0F, 0.0F)
                    .maxTrackingRange(3)
                    .build("sparkdlc:mapcontent_seat")
    );

    @Nullable
    private BlockPos seatPos;

    public MapSeatEntity(EntityType<?> type, World world) {
        super(type, world);
    }

    /** Forces class initialisation during mod init. / 在模组初始化时强制加载本类。 */
    public static void register() {
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("seatPos")) {
            NbtHelper.toBlockPos(nbt, "seatPos").ifPresent(this::setSeatPos);
        }
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        if (this.getSeatPos() != null) {
            nbt.put("seatPos", NbtHelper.fromBlockPos(this.getSeatPos()));
        }
    }

    @Override
    public void tick() {
        if (!this.getWorld().isClient) {
            if (this.getSeatPos() == null || !this.hasPassengers()
                    || !(this.getWorld().getBlockState(this.getSeatPos()).getBlock() instanceof MapMountableBlock)) {
                this.removeAllPassengers();
                this.discard();
            }
        }
        super.tick();
    }

    /** Vanilla stands the rider on the seat, too high for a two-block stall. / 两格高的隔间里，原版站上座面会顶头。 */
    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        if (seatPos != null) {
            World world = getWorld();
            Direction front = world.getBlockState(seatPos).getOrEmpty(Properties.HORIZONTAL_FACING).orElse(Direction.NORTH);
            for (Direction side : new Direction[]{front, front.rotateYClockwise(), front.rotateYCounterclockwise(),
                    front.getOpposite()}) {
                Vec3d exit = Dismounting.findRespawnPos(passenger.getType(), world, seatPos.offset(side), true);
                if (exit != null) {
                    return exit;
                }
            }
        }
        return super.updatePassengerForDismount(passenger);
    }

    @Override
    public boolean shouldRender(double cameraX, double cameraY, double cameraZ) {
        return false;
    }

    public @Nullable BlockPos getSeatPos() {
        return seatPos;
    }

    public void setSeatPos(@Nullable BlockPos seatPos) {
        this.seatPos = seatPos;
    }
}
