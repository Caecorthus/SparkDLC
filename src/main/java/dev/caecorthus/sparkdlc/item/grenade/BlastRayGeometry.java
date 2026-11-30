package dev.caecorthus.sparkdlc.item.grenade;

import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxRules;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPose;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

import static dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastGeometry.Point;
import static dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastGeometry.Space;

/**
 * Pure geometry of a blast on the bodies the body-health pool covers: no world and no entity, so it runs in a plain
 * test. Where the pool applies a blast does not ask "is this player caught"; it casts a fixed fan of rays from its
 * centre and each ray damages the body part it strikes first.
 *
 * <p>The rays: {@link GrenadeBlastRules#BODY_RAY_COUNT} directions spread evenly over the sphere
 * ({@link #directions}, a Fibonacci sphere: the same directions for every blast, no randomness). A ray is a straight
 * line. Among the bodies given, it strikes the one whose part box ({@code health.hitbox}, the seven boxes of each
 * body's pose) it enters first and stops there, so a body shields whatever is behind it; a centre inside a part box
 * sends every ray into that part. The ray then has to get there by the hardness rule of
 * {@link GrenadeBlastGeometry}: the reach it has used to the point it strikes, as the blast's {@link Metric} measures
 * it, plus what the blocks on the way add ({@code Space.extraReach}) must be within the blast's reach, and a stopping
 * block stops it. A ray that does not get there damages nobody: what lies behind that body is farther still. A
 * centre inside a stopping block strikes nothing. Blocks are asked only for rays that strike a body.</p>
 *
 * 爆炸作用于部位血量池所覆盖身体的纯几何：不涉及世界与实体，可在普通测试中运行。血量池适用时，爆炸不再询问“这名玩家是否被
 * 波及”；它从爆心投出一组固定的射线，每条射线对其最先击中的身体部位造成伤害。
 *
 * <p>射线：{@link GrenadeBlastRules#BODY_RAY_COUNT} 个在球面上均匀分布的方向（{@link #directions}，斐波那契球：每次爆炸的
 * 方向都相同，没有随机性）。射线是直线。在给定的身体中，它击中最先进入其部位箱体（{@code health.hitbox}，各身体姿态的七个
 * 箱体）的那个身体并就此停下，因此身体会挡住其后的一切；爆心位于某个部位箱体内时，所有射线都落在该部位上。射线还须按
 * {@link GrenadeBlastGeometry} 的硬度规则到达那里：到击中点已用去的射程（按爆炸的 {@link Metric} 量取）加上途经方块追加的
 * 消耗（{@code Space.extraReach}）不得超过爆炸的射程，挡住射线的方块直接将其挡下。到不了的射线不伤害任何人：那个身体之后的
 * 一切只会更远。爆心位于挡住射线的方块内时不击中任何东西。只有击中身体的射线才会查询方块。</p>
 */
public final class BlastRayGeometry {
    private static final int PART_COUNT = BodyPart.values().length;
    /** The golden angle, π(3 − √5): the turn between two successive points of a Fibonacci sphere. / 黄金角：斐波那契球相邻两点间的转角。 */
    private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));
    private static final List<Vec3d> BODY_RAYS = directions(GrenadeBlastRules.BODY_RAY_COUNT);

    private BlastRayGeometry() {
    }

    /**
     * How a blast measures the reach a ray has used to a point, before blocks. In open air a ray ends where this
     * measure equals the blast's reach.
     * 爆炸如何量取射线到某点已用去的射程（不含方块）。在空旷处，射线在该量值等于爆炸射程的位置终止。
     */
    public enum Metric {
        /** The length of the ray: a ball of the blast's radius. / 射线自身的长度：以爆炸半径为半径的球。 */
        SPHERE {
            @Override
            public double measure(double dx, double dy, double dz) {
                return Math.sqrt(dx * dx + dy * dy + dz * dz);
            }
        },
        /**
         * The largest offset on one axis (Chebyshev), as {@code PotionBlastRings.cubeDistance} measures a point: an
         * axis-aligned cube whose half edge is the reach. A ray therefore ends where it leaves the cube, up to √3
         * times the reach away towards a corner.
         * 单轴上的最大偏移（切比雪夫距离），与 {@code PotionBlastRings.cubeDistance} 对一个点的量法相同：半边长等于射程的
         * 轴对齐立方体。射线因此在离开立方体处终止，朝角落方向最远可达射程的 √3 倍。
         */
        CUBE {
            @Override
            public double measure(double dx, double dy, double dz) {
                return Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
            }
        };

        /** The reach used to get from the centre to a point offset by {@code (dx, dy, dz)}. / 从爆心到偏移 {@code (dx, dy, dz)} 处已用去的射程。 */
        public abstract double measure(double dx, double dy, double dz);
    }

    /**
     * {@code count} unit vectors spread evenly over the sphere, always the same ones: point {@code i} sits at height
     * {@code 1 − (2i + 1) / count} and is turned by the golden angle from the one before it.
     * 在球面上均匀分布的 {@code count} 个单位向量，每次都相同：第 {@code i} 个点的高度为 {@code 1 − (2i + 1) / count}，并相对
     * 前一个点转过一个黄金角。
     */
    public static List<Vec3d> directions(int count) {
        List<Vec3d> directions = new ArrayList<>(Math.max(0, count));
        for (int i = 0; i < count; i++) {
            double y = 1.0 - (2.0 * i + 1.0) / count;
            double ring = Math.sqrt(Math.max(0.0, 1.0 - y * y));
            double turn = GOLDEN_ANGLE * i;
            directions.add(new Vec3d(Math.cos(turn) * ring, y, Math.sin(turn) * ring));
        }
        return List.copyOf(directions);
    }

    /** The {@link GrenadeBlastRules#BODY_RAY_COUNT} directions every blast casts. / 每次爆炸投出的 {@link GrenadeBlastRules#BODY_RAY_COUNT} 个方向。 */
    public static List<Vec3d> bodyRayDirections() {
        return BODY_RAYS;
    }

    /** {@link #cast(Point, List, List, Space, double, Metric)} with the directions every blast casts. / 使用每次爆炸投出的方向。 */
    public static int[][] cast(Point origin, List<BodyPose> bodies, Space space, double reach, Metric metric) {
        return cast(origin, BODY_RAYS, bodies, space, reach, metric);
    }

    /**
     * Casts {@code directions} (unit vectors) from {@code origin} at {@code bodies} and counts, for each body in the
     * order given, how many rays struck each of its parts: {@code result[body][BodyPart.ordinal()]}. See the class
     * comment for the rule. Of two bodies a ray enters at the same distance the earlier one is struck.
     * {@code space} is not asked at all when no body is within range.
     * 从 {@code origin} 沿 {@code directions}（单位向量）向 {@code bodies} 投出射线，并按给定顺序统计每个身体的各部位各被多少条
     * 射线击中：{@code result[身体][BodyPart.ordinal()]}。规则见类注释。射线在同一距离进入两个身体时，击中靠前的那个。范围内
     * 没有任何身体时完全不查询 {@code space}。
     */
    public static int[][] cast(Point origin, List<Vec3d> directions, List<BodyPose> bodies, Space space,
                               double reach, Metric metric) {
        int[][] rays = new int[bodies.size()][PART_COUNT];
        if (origin == null || !Double.isFinite(origin.x()) || !Double.isFinite(origin.y())
                || !Double.isFinite(origin.z()) || !Double.isFinite(reach) || reach < 0.0) {
            return rays;
        }
        Vec3d start = new Vec3d(origin.x(), origin.y(), origin.z());
        // No ray is longer than this: a cube's ray runs √3 times its reach into a corner.
        // 任何射线都不超过这个长度：立方体的射线朝角落可达射程的 √3 倍。
        double longest = metric == Metric.CUBE ? reach * Math.sqrt(3.0) : reach;
        List<Body> near = new ArrayList<>();
        for (int index = 0; index < bodies.size(); index++) {
            Body body = Body.of(index, bodies.get(index));
            if (body.gap(start) <= longest) {
                near.add(body);
            }
        }
        // A centre inside a stopping block strikes nothing. / 爆心位于挡住射线的方块内时不击中任何东西。
        if (near.isEmpty() || !Double.isFinite(space.extraReach(origin, origin))) {
            return rays;
        }
        for (Vec3d direction : directions) {
            double measure = metric.measure(direction.x, direction.y, direction.z);
            if (!(measure > 0.0)) {
                continue;
            }
            // Where this ray ends in open air. / 这条射线在空旷处的终点。
            double length = reach / measure;
            Body struck = null;
            BodyHitboxRules.Strike first = null;
            for (Body body : near) {
                double limit = first == null ? length : first.distance();
                if (!body.mayMeet(start, direction, limit)) {
                    continue;
                }
                BodyHitboxRules.Strike strike = BodyHitboxRules.strike(body.frame, body.boxes, start, direction,
                        limit);
                if (strike != null && (first == null || strike.distance() < first.distance())) {
                    struck = body;
                    first = strike;
                }
            }
            if (struck == null) {
                continue;
            }
            double distance = first.distance();
            Point point = new Point(origin.x() + direction.x * distance, origin.y() + direction.y * distance,
                    origin.z() + direction.z * distance);
            if (GrenadeBlastGeometry.rayReaches(origin, point, measure * distance, space, reach)) {
                rays[struck.index][first.part().ordinal()]++;
            }
        }
        return rays;
    }

    /** One body made ready for many rays: its frame, its seven boxes and the sphere around them. / 为大量射线准备好的一个身体。 */
    private record Body(int index, BodyHitboxRules.Frame frame, List<BodyHitboxRules.PartBox> boxes,
                        double x, double y, double z, double radius) {
        static Body of(int index, BodyPose pose) {
            BodyHitboxRules.Frame frame = BodyHitboxRules.frame(pose);
            List<BodyHitboxRules.PartBox> boxes = BodyHitboxRules.boxes(pose);
            double[] sphere = BodyHitboxRules.boundingSphere(frame, boxes);
            return new Body(index, frame, boxes, sphere[0], sphere[1], sphere[2], sphere[3]);
        }

        /** How far {@code start} is from the sphere around the body; 0 inside it. / {@code start} 到包围球的距离，在球内为 0。 */
        double gap(Vec3d start) {
            double dx = x - start.x;
            double dy = y - start.y;
            double dz = z - start.z;
            return Math.max(0.0, Math.sqrt(dx * dx + dy * dy + dz * dz) - radius);
        }

        /**
         * Whether a ray of {@code length} can touch the sphere around the body at all: the cheap test ahead of the
         * seven boxes. / 长度为 {@code length} 的射线是否可能碰到身体的包围球：在检测七个箱体之前的廉价判断。
         */
        boolean mayMeet(Vec3d start, Vec3d direction, double length) {
            double dx = x - start.x;
            double dy = y - start.y;
            double dz = z - start.z;
            double squared = dx * dx + dy * dy + dz * dz;
            double reach = radius * radius;
            if (squared <= reach) {
                return true;
            }
            double along = dx * direction.x + dy * direction.y + dz * direction.z;
            return along >= 0.0 && along - radius <= length && squared - along * along <= reach;
        }
    }
}
