package dev.caecorthus.sparkdlc.item.grenade;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * Pure blast sampling and straight-ray reach. A blast reaches a point only along the straight segment from its
 * centre: every block the segment crosses uses up reach by its hardness, and a block that is too hard stops it.
 * 纯几何的爆炸采样与直线射程。爆炸只沿中心到目标点的直线到达：途经的每个方块按硬度消耗射程，过硬的方块直接挡住。
 */
public final class GrenadeBlastGeometry {
    public static final int SAMPLE_COUNT = 27;
    public static final int HIT_THRESHOLD = 9;
    /** A block at least this hard stops a blast ray. / 硬度达到此值的方块挡住爆炸射线。 */
    public static final double STOPPING_HARDNESS = 5.0;
    private static final double ROUNDING_EPSILON = 1e-10;

    private GrenadeBlastGeometry() {
    }

    public record Point(double x, double y, double z) {
    }

    public record Bounds(double minX, double minY, double minZ,
                         double maxX, double maxY, double maxZ) {
    }

    /** The blocks a ray crosses. / 射线途经的方块。 */
    @FunctionalInterface
    public interface Space {
        /**
         * Reach the closed segment uses inside blocks on top of its own length: for each block it crosses, the length
         * inside times {@code reachPerBlock(hardness) - 1}. 0 in open air, +∞ when a stopping block touches the
         * segment. Endpoints count; a zero-length query tests the point itself.
         * 闭线段在方块内额外消耗的射程（不含线段自身长度）：每个途经方块取其内部长度乘以
         * {@code reachPerBlock(硬度) - 1}。空气中为 0，碰到挡住射线的方块为 +∞。端点计入；零长度查询检查该点本身。
         */
        double extraReach(Point from, Point to);
    }

    /**
     * Reach one block of ray length uses inside a block of this hardness, open air using 1: (5 + h) / (5 − h).
     * Hardness 0 adds nothing, Wathe furniture (0.5) uses 1.22, planks and marble (2) 2.33, a wooden door (3) 4,
     * hardness 4 uses 9, and the cost grows without bound towards 5. Hardness 5 and above, negative hardness
     * (unbreakable: bedrock, and Wathe's steel, wood panelling and hull glass) and NaN stop the ray (+∞).
     * 射线在该硬度方块内每走 1 格消耗的射程（空气为 1）：(5 + h) / (5 − h)。硬度 0 不额外消耗，Wathe 家具（0.5）
     * 为 1.22，木板与大理石（2）为 2.33，木门（3）为 4，硬度 4 为 9，越接近 5 越趋于无穷。硬度 ≥ 5、负硬度
     * （不可破坏：基岩，以及 Wathe 的钢材、木饰面与船体玻璃）和 NaN 直接挡住射线（+∞）。
     */
    public static double reachPerBlock(double hardness) {
        if (!(hardness >= 0.0) || hardness >= STOPPING_HARDNESS) {
            return Double.POSITIVE_INFINITY;
        }
        return (STOPPING_HARDNESS + hardness) / (STOPPING_HARDNESS - hardness);
    }

    public static List<Point> samples(Bounds bounds) {
        List<Point> points = new ArrayList<>(SAMPLE_COUNT);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                for (int z = 0; z < 3; z++) {
                    points.add(new Point(sample(bounds.minX(), bounds.maxX(), x),
                            sample(bounds.minY(), bounds.maxY(), y),
                            sample(bounds.minZ(), bounds.maxZ(), z)));
                }
            }
        }
        return List.copyOf(points);
    }

    private static double sample(double minimum, double maximum, int index) {
        double fraction = (index + .5) / 3.0;
        return minimum + (maximum - minimum) * fraction;
    }

    public static double segmentLength(Point from, Point to) {
        double dx = to.x() - from.x();
        double dy = to.y() - from.y();
        double dz = to.z() - from.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Reach the straight ray from origin to target uses: its length plus what the blocks on it add. / 直线射线消耗的射程。 */
    public static double rayReach(Point origin, Point target, Space space) {
        if (!valid(origin) || !valid(target)) {
            return Double.POSITIVE_INFINITY;
        }
        return segmentLength(origin, target) + space.extraReach(origin, target);
    }

    /** Whether the straight ray gets from origin to target within the blast's reach. / 直线射线能否在射程内到达目标。 */
    public static boolean rayReaches(Point origin, Point target, Space space, double reach) {
        return valid(origin) && valid(target) && validBudget(reach)
                // Length first: it is free, and a point out of range needs no block walk.
                // 先比直线长度：无需遍历方块，超出范围的点直接排除。
                && within(segmentLength(origin, target), reach)
                && within(rayReach(origin, target, space), reach);
    }

    /**
     * {@link #rayReaches(Point, Point, Space, double)} for a blast that measures its own length: the ray has used
     * {@code measuredLength} of the reach to get to {@code target} (a sphere blast passes the segment length, a cube
     * blast the distance as its cube measures it), and the blocks on the straight segment add theirs on top.
     * 供自行量取长度的爆炸使用的 {@link #rayReaches(Point, Point, Space, double)}：射线到达 {@code target} 已用去射程
     * {@code measuredLength}（球形爆炸传入线段长度，立方体爆炸传入按其立方体量法计的距离），直线段上的方块再在其上追加消耗。
     */
    public static boolean rayReaches(Point origin, Point target, double measuredLength, Space space, double reach) {
        return valid(origin) && valid(target) && validBudget(reach) && measuredLength >= 0.0
                && within(measuredLength, reach)
                && within(measuredLength + space.extraReach(origin, target), reach);
    }

    public static BitSet reachable(Point origin, List<Point> samples, Space space, double reach) {
        BitSet reached = new BitSet(samples.size());
        // A centre inside a stopping block reaches nothing. / 中心位于挡住射线的方块内时不命中任何点。
        if (!valid(origin) || !validBudget(reach) || !within(space.extraReach(origin, origin), reach)) {
            return reached;
        }
        for (int i = 0; i < samples.size(); i++) {
            if (rayReaches(origin, samples.get(i), space, reach)) {
                reached.set(i);
            }
        }
        return reached;
    }

    public static boolean meetsHitThreshold(int reachableSamples) {
        return reachableSamples >= HIT_THRESHOLD;
    }

    /**
     * Non-player blast targets (devices, puppets, crows, drones, Partygoers) keep their own reference point and
     * samples: a target is caught when its reference point is {@code referenceDistance} from the centre and some
     * sample's ray adds at most the reach left over. In open air this is the plain sphere on the reference point;
     * a stopping block on every sample ray protects as a blocked line of sight did; soft blocks shorten the reach.
     * A Potion Gunner shell asks the same for everything in its cube, players included, with half the cube edge as the
     * reach and the target's distance as the cube measures it ({@code PotionBlastCover}).
     * 非玩家爆炸目标（设备、皮套、乌鸦、无人机、派对客）沿用各自的参照点与采样点：参照点距爆心
     * {@code referenceDistance}，且任一采样点射线的额外消耗不超过剩余射程时被波及。空旷处即参照点上的普通球形判定；
     * 每条采样射线都被挡住时与原先视线被挡一样受保护；软方块只缩短射程。药炮手的炮弹对其立方体内的一切目标（含玩家）
     * 作同样判定：射程取立方体边长的一半，距离按立方体的量法计（{@code PotionBlastCover}）。
     */
    public static boolean targetReached(Point origin, double referenceDistance, List<Point> samples, Space space,
                                        double reach) {
        if (!valid(origin) || !validBudget(reach) || !(referenceDistance >= 0.0)
                || !within(referenceDistance, reach)) {
            return false;
        }
        double spare = reach - referenceDistance;
        for (Point sample : samples) {
            if (valid(sample) && within(space.extraReach(origin, sample), spare)) {
                return true;
            }
        }
        return false;
    }

    private static boolean valid(Point point) {
        return point != null && Double.isFinite(point.x())
                && Double.isFinite(point.y()) && Double.isFinite(point.z());
    }

    private static boolean validBudget(double budget) {
        return Double.isFinite(budget) && budget >= 0;
    }

    private static boolean within(double length, double budget) {
        return Double.isFinite(length) && length <= budget + ROUNDING_EPSILON;
    }
}
