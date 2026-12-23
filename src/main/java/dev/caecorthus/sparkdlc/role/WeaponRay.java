package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Function;

/**
 * A weapon segment and the squared distance an interceptor must beat. The weapon supplies eligible targets and
 * their own margins; a tie keeps the original hit, or the first of two equally near interceptors.
 * 武器线段及拦截者必须胜过的平方距离。武器提供合格目标和各自的瞄准余量；同距保留原命中，拦截者之间同距则先到者优先。
 */
public record WeaponRay(Vec3d start, Vec3d end, double beatSquared) {
    private static final double LOS_EPSILON = 1.0E-4;
    private static final double SAMPLE_INSET = 0.01;

    /** Builds the weapon's own result once, without intersecting the winning box twice. / 只构造最终命中，不重复求交。 */
    @FunctionalInterface
    public interface Hit<T, R> {
        R at(T target, Vec3d point, double distanceSquared);
    }

    public <T> @Nullable T nearest(Iterable<? extends T> candidates, Function<? super T, Box> boxOf) {
        return nearest(candidates, boxOf, (target, point, distance) -> target);
    }

    public <T, R> @Nullable R nearest(Iterable<? extends T> candidates, Function<? super T, Box> boxOf,
                                      Hit<T, R> hit) {
        T selected = null;
        Vec3d point = null;
        double closest = beatSquared;
        for (T candidate : candidates) {
            Optional<Vec3d> entry = entryPoint(start, end, boxOf.apply(candidate));
            if (entry.isEmpty()) {
                continue;
            }
            double distance = start.squaredDistanceTo(entry.get());
            if (distance < closest) {
                selected = candidate;
                point = entry.get();
                closest = distance;
            }
        }
        return selected == null ? null : hit.at(selected, point, closest);
    }

    /** Current aim, unlike Wathe's interpolated pick at tick delta 0. / 当前朝向，区别于 Wathe 插值为 0 的选取。 */
    public static WeaponRay onLook(PlayerEntity shooter, @Nullable Entity target, double range) {
        Vec3d start = shooter.getEyePos();
        Vec3d end = start.add(shooter.getRotationVec(1.0F).multiply(range));
        return clipped(shooter, start, end, target);
    }

    public static WeaponRay clipped(Entity shooter, Vec3d start, Vec3d end, @Nullable Entity target) {
        Vec3d clipped = clipToBlocks(shooter.getWorld(), start, end, shooter);
        double beat = target == null ? Double.POSITIVE_INFINITY : targetDistanceSquared(start, clipped, target);
        return new WeaponRay(start, clipped, beat);
    }

    /** A start inside the box counts as an immediate hit. / 起点在箱内时视为立即命中。 */
    public static Optional<Vec3d> entryPoint(Vec3d start, Vec3d end, Box box) {
        return box.contains(start) ? Optional.of(start) : box.raycast(start, end);
    }

    public static double entryDistanceSquared(Vec3d start, Vec3d end, Box box) {
        return entryPoint(start, end, box).map(start::squaredDistanceTo).orElse(-1.0);
    }

    public static double squaredDistanceToBox(Vec3d point, Box box) {
        double dx = Math.max(Math.max(box.minX - point.x, 0.0), point.x - box.maxX);
        double dy = Math.max(Math.max(box.minY - point.y, 0.0), point.y - box.maxY);
        double dz = Math.max(Math.max(box.minZ - point.z, 0.0), point.z - box.maxZ);
        return dx * dx + dy * dy + dz * dz;
    }

    public static double targetDistanceSquared(Vec3d start, Vec3d end, Box box) {
        double entry = entryDistanceSquared(start, end, box);
        return entry >= 0.0 ? entry : squaredDistanceToBox(start, box);
    }

    /** A rewound pick can miss the current volumes; compare their closest point then. / 回溯选取可能错过当前体积，此时取最近点。 */
    public static double playerDistanceSquared(Vec3d start, Vec3d end, PlayerEntity player, double growth) {
        double entry = PlayerHitVolumes.entrySquared(player, start, end, growth);
        return entry >= 0.0 ? entry : PlayerHitVolumes.squaredDistanceTo(player, start, growth);
    }

    public static double targetDistanceSquared(Vec3d start, Vec3d end, Entity target) {
        return target instanceof PlayerEntity player ? playerDistanceSquared(start, end, player, 0.0)
                : targetDistanceSquared(start, end, target.getBoundingBox());
    }

    /**
     * Wathe reports feet for an entity hit. Measure entry into the actual hit volumes, keeping extended gun ranges.
     * Wathe 的实体命中坐标在脚下；改用实际命中体积的入射点，保留延长后的枪械射程。
     */
    public static double referenceDistance(Vec3d start, Vec3d look, HitResult original, double range) {
        if (original instanceof EntityHitResult hit) {
            Entity target = hit.getEntity();
            double closest = target instanceof PlayerEntity player ? PlayerHitVolumes.squaredDistanceTo(player, start, 0.0)
                    : squaredDistanceToBox(start, target.getBoundingBox());
            double reach = Math.max(range, Math.sqrt(closest) + 2.0);
            return Math.sqrt(targetDistanceSquared(start, start.add(look.multiply(reach)), target));
        }
        Vec3d position = original.getPos();
        if (position != null) {
            double distance = start.distanceTo(position);
            if (Double.isFinite(distance) && distance > 0.0) {
                return distance;
            }
        }
        return range;
    }

    /** An aim in the targeting margin still needs sight of the real box. / 擦过瞄准余量仍须看得见实体本身。 */
    public static Optional<Vec3d> aimPoint(Vec3d eye, Vec3d end, Box box, Box targetBox) {
        Optional<Vec3d> direct = entryPoint(eye, end, box);
        if (direct.isPresent()) {
            return direct;
        }
        Box in = insetBox(box);
        return entryPoint(eye, end, targetBox).map(point -> new Vec3d(
                MathHelper.clamp(point.x, in.minX, in.maxX),
                MathHelper.clamp(point.y, in.minY, in.maxY),
                MathHelper.clamp(point.z, in.minZ, in.maxZ)));
    }

    public static Box insetBox(Box box) {
        double inset = Math.min(SAMPLE_INSET,
                Math.min(box.getLengthX(), Math.min(box.getLengthY(), box.getLengthZ())) / 2.0);
        return box.expand(-inset);
    }

    public static Vec3d clipToBlocks(World world, Vec3d start, Vec3d end, @Nullable Entity context) {
        HitResult block = world.raycast(raycastContext(start, end, context));
        return block.getType() == HitResult.Type.MISS ? end : block.getPos();
    }

    public static boolean segmentClear(World world, Vec3d from, Vec3d to, @Nullable Entity context) {
        if (from.squaredDistanceTo(to) < LOS_EPSILON * LOS_EPSILON) {
            return true;
        }
        HitResult hit = world.raycast(raycastContext(from, to, context));
        return hit.getType() == HitResult.Type.MISS
                || from.squaredDistanceTo(hit.getPos()) >= from.squaredDistanceTo(to) - LOS_EPSILON;
    }

    private static RaycastContext raycastContext(Vec3d from, Vec3d to, @Nullable Entity context) {
        return context == null
                ? new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE,
                ShapeContext.absent())
                : new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE,
                context);
    }
}
