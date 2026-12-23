package dev.caecorthus.sparkdlc.role.civilian.seeker.hit;

import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.role.WeaponRay;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Frozen contract: nearest-wins device ray helpers (owner decision Q4). The nearest thing on the ray wins: a device
 * closer than the player target absorbs the hit and shields the player; a closer player is hit exactly as before.
 * Device boxes grow only by their small targeting margin ({@link SeekerDeviceEntity#targetingMargin()}, car ~0.15,
 * camera ~0.05); rays stop at the first COLLIDER block. Side-neutral: the client wrappers use it to pick a device
 * target (the server then validates that id), the server hooks use it to decide nearest-wins themselves. A shooter's
 * own devices are always transparent to them (server: owner UUID; client: the owner-synced device ids, or a guest
 * device's synced placer).
 * 冻结契约：“最近者命中”的设备射线辅助方法（所有者决定 Q4）。射线上最近的物体命中：比玩家目标更近的设备吸收这次命中
 * 并挡住玩家；更近的玩家则与原来完全一样被命中。设备箱体只按很小的瞄准余量扩大（小车约 0.15、摄像头约 0.05）；
 * 射线在第一个 COLLIDER 方块处停止。两端通用：客户端包装用它选出设备目标（随后由服务端校验该 id），服务端钩子自行用它
 * 判定最近者。射手自己的设备对其始终透明（服务端看拥有者 UUID；客户端看仅同步给拥有者的设备 id，访客设备则看其同步的
 * 放置者）。
 */
public final class SeekerDeviceRaycast {
    /** Search-box padding around a ray segment. / 射线段搜索箱的外扩量。 */
    private static final double SEARCH_PADDING = 1.0;

    private SeekerDeviceRaycast() {
    }

    /** A device hit on a segment: entry point and squared distance from the segment start. / 线段上的设备命中。 */
    public record DeviceHit(SeekerDeviceEntity device, Vec3d point, double distanceSquared) {
    }

    /**
     * Client target wrappers (revolver, derringer, knife, Demon Hunter): returns {@code original} unless a Seeker
     * device lies nearer on the look ray within {@code range}, then that device's EntityHitResult. Side-neutral.
     * The ray uses Wathe's own aim ({@code getRotationVec(0)}, the vanilla collision helper's tick delta) and its
     * length is the original result's distance, so extended ranges (the Marksman trait) are kept automatically;
     * {@code range} is only the fallback when the original carries no usable position.
     * 客户端目标包装（左轮、德林加、刀、猎魔枪）：除非视线上 {@code range} 内有更近的搜寻者设备，
     * 否则原样返回 {@code original}；有则返回该设备的 EntityHitResult。射线使用与 Wathe 相同的朝向，长度取原结果的距离，
     * 因此自动保留延长后的射程（神射手词条）；{@code range} 仅在原结果无可用位置时作为兜底。
     */
    public static HitResult preferNearerDevice(Entity shooter, HitResult original, double range) {
        if (shooter == null || original == null) {
            return original;
        }
        Vec3d start = shooter.getEyePos();
        Vec3d look = shooter.getRotationVec(0.0F);
        double limit = WeaponRay.referenceDistance(start, look, original, range);
        if (!(limit > 0.0)) {
            return original;
        }
        World world = shooter.getWorld();
        Vec3d unclipped = start.add(look.multiply(limit));
        Predicate<SeekerDeviceEntity> eligible = device -> !isOwnDevice(shooter, device);
        // Wathe's crosshair asks every frame: when no eligible device is inside the unclipped search box, none can be
        // inside the block-clipped one (same segment, shorter), so skip the block raycast and keep {@code original}.
        // Wathe 准星每帧都会询问：未截断的搜索箱内没有合格设备时，按方块截断后（同一线段、更短）的搜索箱内也不可能有，
        // 因此跳过方块射线并保留 {@code original}。
        if (!hasDeviceNear(world, start, unclipped, eligible)) {
            return original;
        }
        Vec3d end = WeaponRay.clipToBlocks(world, start, unclipped, shooter);
        // Strictly nearer than the original hit: on a tie the player (or block) keeps the shot.
        // 必须严格近于原命中点：距离相同时仍由玩家（或方块）承受这一枪。
        DeviceHit hit = nearestDevice(world, start, end, limit * limit, eligible);
        if (hit == null) {
            return original;
        }
        return new EntityHitResult(hit.device(), hit.point());
    }

    /** Pure nearest-wins comparison on squared distances. / 基于平方距离的纯“最近者命中”比较。 */
    public static boolean deviceWins(double deviceDistanceSquared, double targetDistanceSquared) {
        return deviceDistanceSquared < targetDistanceSquared;
    }

    // ---- Shared helpers (side-neutral) ----

    /**
     * The nearest eligible device on {@code start → end} (the caller clips to blocks) that beats {@code playerTarget}.
     * {@code start → end} 上击败 {@code playerTarget} 的最近合格设备（调用方负责按方块截断）。
     */
    @Nullable
    static DeviceHit blockingHit(Entity shooter, Vec3d start, Vec3d end, @Nullable Entity playerTarget,
                                 Predicate<SeekerDeviceEntity> eligible) {
        if (shooter == null) {
            return null;
        }
        WeaponRay ray = WeaponRay.clipped(shooter, start, end, playerTarget);
        return nearestDevice(shooter.getWorld(), start, ray.end(), ray.beatSquared(), eligible);
    }

    /**
     * Nearest live eligible device whose margin-grown box meets {@code start → end} strictly nearer than
     * {@code beatDistanceSquared}. / 扩大余量后的箱体与线段相交、且严格近于给定距离的最近存活合格设备。
     */
    @Nullable
    static DeviceHit nearestDevice(World world, Vec3d start, Vec3d end, double beatDistanceSquared,
                                   Predicate<SeekerDeviceEntity> eligible) {
        if (world == null) {
            return null;
        }
        Box search = new Box(start, end).expand(SEARCH_PADDING);
        var devices = world.getEntitiesByClass(SeekerDeviceEntity.class, search,
                device -> device.isAlive() && !device.isRemoved() && eligible.test(device));
        return new WeaponRay(start, end, beatDistanceSquared).nearest(devices, SeekerDeviceRaycast::targetBox,
                DeviceHit::new);
    }

    /**
     * Whether {@link #nearestDevice} could find anything on {@code start → end}: a live eligible device in the same
     * padded search box. / {@link #nearestDevice} 在该线段上是否可能找到设备：同一外扩搜索箱内存在存活的合格设备。
     */
    private static boolean hasDeviceNear(World world, Vec3d start, Vec3d end, Predicate<SeekerDeviceEntity> eligible) {
        return world != null && !world.getEntitiesByClass(SeekerDeviceEntity.class,
                new Box(start, end).expand(SEARCH_PADDING),
                device -> device.isAlive() && !device.isRemoved() && eligible.test(device)).isEmpty();
    }

    /**
     * Squared ray entry of the nearest Seeker device {@code attacker} may break on {@code start → end}, using the
     * device rays' own filter (not the attacker's own device, {@link SeekerDamageRules#mayBreak} with the owner as
     * proxy) and margin-grown box; positive infinity when none. A device the attacker may not break is transparent to
     * its server rays, so it shields neither puppet nor crow.
     * {@code start → end} 上 {@code attacker} 可打坏的最近搜寻者设备的射线入射平方距离，沿用设备射线自身的过滤（非攻击者
     * 自己的设备，以拥有者为代理的 {@link SeekerDamageRules#mayBreak}）与扩大余量后的箱体；没有时为正无穷。攻击者不能打坏的
     * 设备对其服务端射线透明，因此也挡不住皮套或乌鸦。
     */
    public static double breakableDeviceSquared(ServerPlayerEntity attacker, Vec3d start, Vec3d end) {
        World world = attacker.getWorld();
        List<SeekerDeviceEntity> devices = world.getEntitiesByClass(SeekerDeviceEntity.class,
                new Box(start, end).expand(SEARCH_PADDING), device -> device.isAlive() && !device.isRemoved());
        if (devices.isEmpty()) {
            return Double.POSITIVE_INFINITY;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        double nearest = Double.POSITIVE_INFINITY;
        for (SeekerDeviceEntity device : devices) {
            double distance = WeaponRay.entryDistanceSquared(start, end, targetBox(device));
            if (distance >= 0.0 && distance < nearest && !isOwnDevice(attacker, device)
                    && SeekerDamageRules.mayBreak(attacker, SeekerDeviceService.findOwner(device), game)) {
                nearest = distance;
            }
        }
        return nearest;
    }

    /**
     * Distance on what {@code target} is hit through: a player's hit volumes
     * ({@link PlayerHitVolumes}: its vanilla box, or with health mode on its body-part boxes, owner 2026-12-03), so a
     * device is weighed against the part the shot really meets; any other entity's own box.
     * 对 {@code target} 被命中所依据的体积调用 {@link WeaponRay#targetDistanceSquared(Vec3d, Vec3d, Box)}：玩家为其命中体积
     * （{@link PlayerHitVolumes}：原版碰撞箱；健康模式开启时为其身体部位箱体，所有者 2026-12-03），因此设备与射击真正碰到的
     * 部位相比较；其他实体为其自身箱体。
     */
    public static double targetDistanceSquared(Vec3d start, Vec3d end, Entity target) {
        return WeaponRay.targetDistanceSquared(start, end, target);
    }

    /** The device box grown by its own small targeting margin. / 按设备自身小余量扩大的箱体。 */
    static Box targetBox(SeekerDeviceEntity device) {
        return device.getBoundingBox().expand(Math.max(0.0, device.targetingMargin()));
    }

    /**
     * Side-neutral ownership: the server knows the owner UUID; the owner's client knows its own device ids from the
     * owner-only {@code sparkdlc:seeker_status} sync (other clients never learn ownership). A guest device's client
     * copy carries its placer instead ({@link SeekerDeviceEntity#guestPlacerUuid()}).
     * 两端通用的归属判断：服务端知道拥有者 UUID；拥有者客户端通过仅同步给本人的组件得知自己的设备 id（其他客户端无从得知）。
     * 访客设备的客户端副本则携带其放置者（{@link SeekerDeviceEntity#guestPlacerUuid()}）。
     */
    public static boolean isOwnDevice(@Nullable Entity shooter, @Nullable SeekerDeviceEntity device) {
        if (shooter == null || device == null) {
            return false;
        }
        UUID owner = device.ownerUuid();
        if (owner != null) {
            return owner.equals(shooter.getUuid());
        }
        if (device.isGuestDevice()) {
            return shooter.getUuid().equals(device.guestPlacerUuid());
        }
        if (!(shooter instanceof PlayerEntity player)) {
            return false;
        }
        int id = device.getId();
        SeekerStatusComponent component = SeekerStatusComponent.KEY.get(player);
        return id == component.carEntityId() || component.hasCamera(id);
    }
}
