/*
 * Original work of SparkDLC: a stationary invisible marker entity used as the vanilla
 * camera entity for security-monitor viewing. SRE's client-virtual-camera network protocol
 * is replaced here by vanilla ServerPlayerEntity#setCameraEntity, so the client renders the
 * world from this marker without touching the player's body, movement or game mode.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/**
 * The security camera's eye: invisible, invulnerable, motionless and never saved. Its yaw and
 * pitch are the camera block's facing. {@code maxTrackingRange} is widened so the client keeps
 * seeing it even while the player's body stands further away than a normal entity would allow.
 * Canonical id {@code sparkdlc:mapcontent_camera_view}.
 * <p>
 * 安防摄像头的“眼睛”：隐形、无懈、静止且不入存档。其偏航/俯仰即摄像头方块的朝向。
 * maxTrackingRange 加宽，以便玩家身体站得比普通实体追踪距离更远时客户端仍能看见它。
 * 规范 ID sparkdlc:mapcontent_camera_view。
 */
public class MapCameraViewEntity extends Entity {
    public static final EntityType<MapCameraViewEntity> TYPE = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of("sparkdlc", "mapcontent_camera_view"),
            EntityType.Builder.<MapCameraViewEntity>create(MapCameraViewEntity::new, SpawnGroup.MISC)
                    .dimensions(0.0F, 0.0F)
                    .maxTrackingRange(10)
                    .build("sparkdlc:mapcontent_camera_view")
    );

    public MapCameraViewEntity(EntityType<?> type, World world) {
        super(type, world);
        setInvisible(true);
        setInvulnerable(true);
        setNoGravity(true);
    }

    /** Forces class initialisation during mod init. / 在模组初始化时强制加载本类。 */
    public static void register() {
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }

    /** Never persisted: a marker is re-created when someone watches again. / 从不入档：再次观看时重建。 */
    @Override
    public boolean saveNbt(NbtCompound nbt) {
        return false;
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    public boolean shouldRender(double cameraX, double cameraY, double cameraZ) {
        return false;
    }
}
