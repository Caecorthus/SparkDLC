package dev.caecorthus.sparkdlc.entity;

import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Sweep the M67 along its actual path. Moving a whole axis at a time can put it in the jamb before it reaches the door.
 * 沿 M67 的实际轨迹扫掠。逐轴走完整段位移会让它还没到门口就撞上门框。
 */
final class M67BlockSweep {
    private static final double EPSILON = 1.0E-7D;

    private M67BlockSweep() {
    }

    /**
     * Each impact clips one or more axes. Sweep the tangent for the rest of the tick so a landing keeps the full
     * horizontal step, including any contact with a second face. A door closing over the grenade leaves no free start.
     * 每次碰撞截断至少一个轴，剩余时间沿切向继续扫掠。落地当刻保留整段水平位移，仍会撞上第二个面。
     * 若关门夹住手雷，起点已在障碍物内，返回 null。
     */
    static @Nullable Vec3d clip(Box box, Vec3d movement, List<Box> obstacles) {
        Vec3d moved = Vec3d.ZERO;
        for (int pass = 0; pass < 3; pass++) {
            double first = 1.0D;
            boolean hitX = false;
            boolean hitY = false;
            boolean hitZ = false;
            for (Box obstacle : obstacles) {
                Interval x = overlap(obstacle.minX - box.maxX, obstacle.maxX - box.minX, movement.x);
                Interval y = overlap(obstacle.minY - box.maxY, obstacle.maxY - box.minY, movement.y);
                Interval z = overlap(obstacle.minZ - box.maxZ, obstacle.maxZ - box.minZ, movement.z);
                double enter = Math.max(x.enter(), Math.max(y.enter(), z.enter()));
                double exit = Math.min(x.exit(), Math.min(y.exit(), z.exit()));
                if (enter >= first || exit <= Math.max(0.0D, enter)) {
                    continue;
                }
                if (enter < 0.0D) {
                    return null;
                }
                first = enter;
                // A floor seam is not a vertical face. / 地板接缝不是竖直挡面。
                hitY = y.enter() == enter;
                hitX = !hitY && x.enter() == enter;
                hitZ = !hitY && z.enter() == enter;
            }
            if (first == 1.0D) {
                return moved.add(movement);
            }
            Vec3d step = movement.multiply(first);
            moved = moved.add(step);
            box = box.offset(step);
            double remaining = 1.0D - first;
            movement = movement.multiply(hitX ? 0.0D : remaining, hitY ? 0.0D : remaining, hitZ ? 0.0D : remaining);
            if (movement.lengthSquared() == 0.0D) {
                break;
            }
        }
        return moved;
    }

    /** Time interval inside one axis of the expanded obstacle. / 在扩张后的障碍物内沿单轴重叠的时间区间。 */
    private static Interval overlap(double min, double max, double movement) {
        // Snap a flush face before division, even for a very small component of motion.
        // 除法前消除贴面处的舍入误差，即使该轴位移很小也不会放大误差。
        min = Math.abs(min) < EPSILON ? 0.0D : min;
        max = Math.abs(max) < EPSILON ? 0.0D : max;
        if (movement == 0.0D) {
            return min < 0.0D && max > 0.0D ? Interval.ALWAYS : Interval.NEVER;
        }
        return movement > 0.0D
                ? new Interval(min / movement, max / movement) : new Interval(max / movement, min / movement);
    }

    private record Interval(double enter, double exit) {
        private static final Interval ALWAYS = new Interval(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
        private static final Interval NEVER = new Interval(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);
    }
}
