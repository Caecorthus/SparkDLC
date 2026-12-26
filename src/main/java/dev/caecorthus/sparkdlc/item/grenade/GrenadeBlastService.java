package dev.caecorthus.sparkdlc.item.grenade;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockCollisionSpliterator;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static dev.caecorthus.sparkdlc.item.grenade.GrenadeBlastGeometry.*;

/**
 * The blast cover judgment: straight rays from the centre whose reach shrinks with the hardness of the blocks they
 * cross ({@link GrenadeBlastGeometry}). {@link #filterVictims} judges players for the Wathe grenade, the M67, the bomb
 * drone and the Perfumer's cooling oil; {@link #targetCover} judges every other target of a sphere blast, and every
 * target in the cube of a Potion Gunner shell ({@code PotionBlastCover}).
 *
 * <p>Where the body-health pool covers a player ({@code Attacks.landsOnPool}, the one gate of an attack) the three
 * damaging sphere blasts and the TR shell do not ask whether that player is caught: they cast
 * {@link GrenadeBlastRules#BODY_RAY_COUNT} rays with the same hardness rule at the body-part boxes, and each ray damages
 * the part it strikes first ({@link #victims}, {@link #victimsForForeignLoop}, {@link #bodyRays};
 * {@link BlastRayGeometry}, {@link BlastBodyRays}). Which players a blast reaches is the one thing that depends on the
 * mode here; how each is struck is the attack's ({@link BlastBodyRays#strike}). Every other player and every non-player
 * target keeps the rules above, and the cooling oil, which is no damaging blast, always does.</p>
 *
 * 爆炸遮挡判定：从中心出发的直线射线，射程随途经方块的硬度缩短。{@link #filterVictims} 为 Wathe 手雷、M67、炸弹无人机与
 * 调香师风油精判定玩家；{@link #targetCover} 判定球形爆炸的其余所有目标，以及药炮手炮弹立方体内的所有目标
 * （{@code PotionBlastCover}）。
 *
 * <p>部位血量池覆盖某名玩家时（{@code Attacks.landsOnPool}，攻击唯一的关口），三种造成伤害的球形爆炸与 TR 弹不再询问该玩家是否被
 * 波及：它们按同样的硬度规则向部位箱体投出 {@link GrenadeBlastRules#BODY_RAY_COUNT} 条射线，每条射线对其最先击中的部位造成伤害
 * （{@link #victims}、{@link #victimsForForeignLoop}、{@link #bodyRays}；{@link BlastRayGeometry}、{@link BlastBodyRays}）。这里只有
 * “爆炸触及哪些玩家”取决于模式；每人如何被击中由攻击决定（{@link BlastBodyRays#strike}）。其余玩家与所有非玩家目标沿用上述规则；
 * 风油精不是造成伤害的爆炸，始终沿用上述规则。</p>
 */
public final class GrenadeBlastService {
    private static final double COLLISION_EPSILON = 1.0e-5;
    /**
     * How far beyond the radius a target's snapshot reaches: a target is measured from its reference point, so its
     * samples can lie past the sphere (a Partygoer's head above feet at the edge).
     * 目标快照超出半径的距离：目标按参照点计量，其采样点可能位于球外（脚在边缘的派对客的头部）。
     */
    private static final double TARGET_SNAPSHOT_MARGIN = 2.5;

    private GrenadeBlastService() {
    }

    // Geometry only: preserve candidate order and leave protection/attribution to the caller.
    // 只筛选几何命中并保留候选顺序，保护与击杀归属仍由调用方处理。
    public static List<ServerPlayerEntity> filterVictims(ServerWorld world, Entity grenade,
                                                        List<ServerPlayerEntity> candidates,
                                                        double radius) {
        Vec3d center = grenade.getBoundingBox().getCenter();
        Point origin = new Point(center.x, center.y, center.z);
        return filterVictims(candidates, origin, radius, new SnapshotOnDemand(world, grenade, origin, radius));
    }

    // The first death can end the duel inside Wathe's loop. Keep self-hits and the original rival only.
    // Wathe 循环中的首个死亡就可能结束决斗。投掷时正在决斗的手雷只能命中自己和当时的宿敌。
    private static List<ServerPlayerEntity> duelTargets(Entity grenade, List<ServerPlayerEntity> candidates) {
        Duellist duel = RivalDuelWorldComponent.grenadeDuel(grenade);
        if (duel == null) {
            return candidates;
        }
        return candidates.stream().filter(player -> player.getUuid().equals(duel.id())
                || player.getUuid().equals(duel.rival())).toList();
    }

    /**
     * The player victims of one sphere blast around the centre of {@code grenade}'s box, of the blast's own
     * {@code candidates} ({@link BlastVictims}). No candidate on the body-health pool
     * ({@code Attacks.landsOnPool}: health mode off, or nobody of them in a running round): {@link #filterVictims}
     * of the whole list, then the throw-time duel restriction. Otherwise the candidates the pool does not cover
     * still go through {@link #filterVictims}, and the ones it covers are judged by the blast's rays instead
     * ({@link BlastRayGeometry}, reach {@code radius}, the length of a ray as its measure): their bodies, and only
     * theirs, stop and receive rays. A covered candidate in a Last Escape window is left out altogether, neither
     * struck nor in the way, as a knife stab is refused on one. One block snapshot serves both rules.
     * 以 {@code grenade} 碰撞箱中心为爆心的一次球形爆炸在其自身 {@code candidates} 中的玩家受害者（{@link BlastVictims}）。没有任何
     * 候选者在部位血量池上时（{@code Attacks.landsOnPool}：血量模式关闭，或他们都不在进行中的对局里）：就是对整个列表的
     * {@link #filterVictims}，再按投掷时的决斗配对筛选。否则血量池未覆盖的候选者仍走 {@link #filterVictims}，被覆盖的候选者改由爆炸的射线
     * 判定（{@link BlastRayGeometry}，射程为 {@code radius}，以射线长度为量值）：只有他们的身体会挡住并承受射线。处于脱险窗口
     * 的被覆盖候选者完全不参与，既不被击中也不挡路，正如小刀的刺击会被其拒绝。两条规则共用一份方块快照。
     */
    public static BlastVictims victims(ServerWorld world, Entity grenade, List<ServerPlayerEntity> candidates,
                                       double radius) {
        List<ServerPlayerEntity> covered = candidates.stream().filter(Attacks::landsOnPool).toList();
        if (covered.isEmpty()) {
            return new BlastVictims(duelTargets(grenade, filterVictims(world, grenade, candidates, radius)),
                    BlastBodyRays.NONE, grenade.getBoundingBox().getCenter());
        }
        Vec3d center = grenade.getBoundingBox().getCenter();
        Point origin = new Point(center.x, center.y, center.z);
        Space space = new SnapshotOnDemand(world, grenade, origin, radius);
        List<ServerPlayerEntity> outright = filterVictims(
                candidates.stream().filter(candidate -> !covered.contains(candidate)).toList(), origin, radius, space);
        BlastBodyRays rays = BlastBodyRays.cast(
                covered.stream().filter(body -> !SparkTraitsApi.isLastEscapeActive(body)).toList(), origin, space,
                radius, BlastRayGeometry.Metric.SPHERE);
        List<ServerPlayerEntity> hits = candidates.stream()
                .filter(candidate -> rays.on(candidate) != null || outright.contains(candidate)).toList();
        return new BlastVictims(duelTargets(grenade, hits), rays, center);
    }

    /**
     * {@link #victims} for a blast whose kill loop belongs to other code (the Wathe grenade: Wathe's loop, which
     * other features wrap). {@code original} is that loop's own list of players; the bodies the pool covers are read
     * from the world (alive and in survival or adventure, the blast's own liveness test), because a ray can strike
     * a body whose feet the loop's list left out. No such body in the world: {@link #filterVictims} of
     * {@code original}, restricted to the original duel if any. Otherwise the rays land here, as one hit by
     * {@code killer} with {@code deathReason} at {@code damagePerRay} vanilla points per ray, and the players
     * returned are the ones the loop still has to
     * kill ({@link BlastVictims#settleAhead}): a survivor is not among them.
     * 供击杀循环属于其他代码的爆炸使用的 {@link #victims}（Wathe 手雷：循环属于 Wathe，并被其他功能包装）。{@code original} 是该
     * 循环自己的玩家列表；血量池覆盖的身体则从世界中读取（存活且处于生存或冒险模式，即爆炸自身的存活判定），因为射线可能击中脚
     * 不在该列表范围内的身体。没有这样的身体时：对 {@code original} 做 {@link #filterVictims}，再按投掷时的决斗配对筛选。否则射线在这里落下，
     * 作为由 {@code killer} 以 {@code deathReason} 负责的一击，每条 {@code damagePerRay} 点原版伤害；返回的是仍须由该循环击杀的
     * 玩家（{@link BlastVictims#settleAhead}）：幸存者不在其中。
     */
    public static List<ServerPlayerEntity> victimsForForeignLoop(ServerWorld world, Entity grenade,
                                                                 List<ServerPlayerEntity> original, double radius,
                                                                 float damagePerRay,
                                                                 @Nullable ServerPlayerEntity killer,
                                                                 Identifier deathReason) {
        List<ServerPlayerEntity> covered = world.getPlayers(player ->
                GameFunctions.isPlayerAliveAndSurvival(player) && Attacks.landsOnPool(player));
        if (covered.isEmpty()) {
            return duelTargets(grenade, filterVictims(world, grenade, original, radius));
        }
        List<ServerPlayerEntity> candidates = world.getPlayers(player ->
                original.contains(player) || covered.contains(player));
        return victims(world, grenade, candidates, radius).settleAhead(damagePerRay, killer, deathReason);
    }

    /**
     * The rays of one blast at {@code bodies} ({@link BlastRayGeometry}), for a blast that picks its bodies itself
     * (a Potion Gunner shell: {@link BlastRayGeometry.Metric#CUBE} with half the cube edge as the reach). The caller
     * passes only players the pool covers and its own rules let it affect; they alone stop and receive rays.
     * {@code context} is the shape context of the block walk (null: none). The block snapshot is taken only if a
     * body is within range.
     * 一次爆炸投向 {@code bodies} 的射线（{@link BlastRayGeometry}），供自行挑选身体的爆炸使用（药炮手的炮弹：
     * {@link BlastRayGeometry.Metric#CUBE}，射程取立方体边长的一半）。调用方只传入血量池覆盖、且自身规则允许其影响的玩家；只有
     * 他们会挡住并承受射线。{@code context} 为方块遍历的形状上下文（null 即缺省）。只有范围内存在身体时才建立方块快照。
     */
    public static BlastBodyRays bodyRays(ServerWorld world, Vec3d center, double reach,
                                         BlastRayGeometry.Metric metric, @Nullable Entity context,
                                         List<ServerPlayerEntity> bodies) {
        Point origin = new Point(center.x, center.y, center.z);
        return BlastBodyRays.cast(bodies, origin, new SnapshotOnDemand(world, context, origin, reach), reach, metric);
    }

    private static List<ServerPlayerEntity> filterVictims(List<ServerPlayerEntity> candidates, Point origin,
                                                          double radius, Space space) {
        List<ServerPlayerEntity> nearby = candidates.stream().filter(player ->
                GrenadeBlastRules.containsSphere(player.getX() - origin.x(), player.getY() - origin.y(),
                        player.getZ() - origin.z(), radius)).toList();
        if (nearby.isEmpty()) {
            return List.of();
        }
        if (!Double.isFinite(space.extraReach(origin, origin))) {
            return List.of();
        }
        List<ServerPlayerEntity> victims = new ArrayList<>();
        for (ServerPlayerEntity player : nearby) {
            Box box = player.getBoundingBox();
            List<Point> points = samples(new Bounds(box.minX, box.minY, box.minZ,
                    box.maxX, box.maxY, box.maxZ));
            if (meetsHitThreshold(reachable(origin, points, space, radius).cardinality())) {
                victims.add(player);
            }
        }
        return victims;
    }

    /**
     * Cover for the non-player targets of one sphere blast, read lazily: the block snapshot is taken on the first
     * {@code reaches} call, so a blast with no target in range walks no blocks. {@code context} is the shape context of
     * the walk (null: absent, as a plain line of sight from a blast centre).
     * 一次球形爆炸中非玩家目标的遮挡判定，惰性读取：首次调用 {@code reaches} 时才建立方块快照，范围内没有目标的爆炸不遍历方块。
     * {@code context} 为遍历的形状上下文（null 即缺省，与爆心的普通视线相同）。
     */
    public static TargetCover targetCover(ServerWorld world, Vec3d center, double radius, @Nullable Entity context) {
        return new TargetCover(world, center, radius, context);
    }

    public static final class TargetCover {
        private final ServerWorld world;
        private final Point origin;
        private final double radius;
        private final @Nullable Entity context;
        private @Nullable Space space;

        private TargetCover(ServerWorld world, Vec3d center, double radius, @Nullable Entity context) {
            this.world = world;
            this.origin = new Point(center.x, center.y, center.z);
            this.radius = radius;
            this.context = context;
        }

        /** {@link GrenadeBlastGeometry#targetReached} from {@code reference}. / 以 {@code reference} 为参照点。 */
        public boolean reaches(Vec3d reference, List<Vec3d> samples) {
            return reaches(Math.sqrt(reference.squaredDistanceTo(origin.x(), origin.y(), origin.z())), samples);
        }

        /**
         * {@link GrenadeBlastGeometry#targetReached} with the reference distance given; a cube blast passes the
         * target's distance as its cube measures it. / 直接给出参照点距离；立方体爆炸传入按其立方体量法计的距离。
         */
        public boolean reaches(double referenceDistance, List<Vec3d> samples) {
            if (!(referenceDistance <= radius + COLLISION_EPSILON) || !Double.isFinite(radius) || radius < 0.0) {
                return false;
            }
            if (space == null) {
                space = new BlockSpace(world, context, origin, radius + TARGET_SNAPSHOT_MARGIN);
            }
            List<Point> points = new ArrayList<>(samples.size());
            for (Vec3d sample : samples) {
                points.add(new Point(sample.x, sample.y, sample.z));
            }
            return targetReached(origin, referenceDistance, points, space, radius);
        }
    }

    /**
     * The {@link BlockSpace} of one blast, taken on the first query and then kept: a blast with nothing in range
     * walks no blocks, and its player rules share one snapshot.
     * 一次爆炸的 {@link BlockSpace}，首次查询时建立并保留：范围内没有目标的爆炸不遍历方块，其各条玩家规则共用同一份快照。
     */
    private static final class SnapshotOnDemand implements Space {
        private final ServerWorld world;
        private final @Nullable Entity context;
        private final Point origin;
        private final double extent;
        private @Nullable BlockSpace snapshot;

        private SnapshotOnDemand(ServerWorld world, @Nullable Entity context, Point origin, double extent) {
            this.world = world;
            this.context = context;
            this.origin = origin;
            this.extent = extent;
        }

        @Override
        public double extraReach(Point from, Point to) {
            if (snapshot == null) {
                snapshot = new BlockSpace(world, context, origin, extent);
            }
            return snapshot.extraReach(from, to);
        }
    }

    /** One snapshot of the block collision boxes around a blast, each with its hardness cost. / 爆炸周围方块碰撞箱及其硬度消耗的快照。 */
    private static final class BlockSpace implements Space {
        private final List<Collider>[] cells;
        private final int minX, minY, minZ, maxX, maxY, maxZ, height, depth;
        private int queryId;

        @SuppressWarnings("unchecked")
        private BlockSpace(ServerWorld world, @Nullable Entity grenade, Point origin, double extent) {
            Box bounds = new Box(origin.x() - extent, origin.y() - extent, origin.z() - extent,
                    origin.x() + extent, origin.y() + extent, origin.z() + extent).expand(COLLISION_EPSILON);
            minX = floor(bounds.minX);
            minY = floor(bounds.minY);
            minZ = floor(bounds.minZ);
            maxX = floor(bounds.maxX);
            maxY = floor(bounds.maxY);
            maxZ = floor(bounds.maxZ);
            height = maxY - minY + 1;
            depth = maxZ - minZ + 1;
            // The blast occupies a small fixed neighborhood; use direct cell indexing.
            // 爆炸仅覆盖局部小范围，用连续数组直接定位碰撞单元。
            cells = (List<Collider>[]) new List<?>[(maxX - minX + 1) * height * depth];
            // The same walk as world.getBlockCollisions, keeping each shape's block so its hardness can be read.
            // The blast entity's context (or none) keeps player-only door passing from changing blast geometry.
            // 与 world.getBlockCollisions 相同的遍历，但保留每个碰撞形状所属的方块以读取其硬度。
            // 使用爆炸实体的上下文（或缺省上下文），避免玩家穿门能力改变爆炸的遮挡形状。
            Iterator<BlockShape> shapes = new BlockCollisionSpliterator<>(world, grenade, bounds, false,
                    (pos, shape) -> new BlockShape(shape,
                            reachPerBlock(world.getBlockState(pos).getHardness(world, pos))));
            while (shapes.hasNext()) {
                BlockShape block = shapes.next();
                for (Box box : block.shape().getBoundingBoxes()) {
                    index(box.expand(COLLISION_EPSILON), block.reachPerBlock());
                }
            }
            // Missing chunks stop the blast; the collision walk does not request chunk loads.
            // 未加载区块挡住爆炸，碰撞遍历不请求加载区块。
            for (int x = floor(bounds.minX) >> 4; x <= floor(bounds.maxX) >> 4; x++) {
                for (int z = floor(bounds.minZ) >> 4; z <= floor(bounds.maxZ) >> 4; z++) {
                    if (!world.isChunkLoaded(x, z)) {
                        index(new Box(Math.max(bounds.minX, x * 16.0), bounds.minY,
                                Math.max(bounds.minZ, z * 16.0), Math.min(bounds.maxX, (x + 1) * 16.0),
                                bounds.maxY, Math.min(bounds.maxZ, (z + 1) * 16.0)).expand(COLLISION_EPSILON),
                                Double.POSITIVE_INFINITY);
                    }
                }
            }
        }

        private void index(Box box, double reachPerBlock) {
            Collider collider = new Collider(box, reachPerBlock);
            for (int x = Math.max(minX, floor(box.minX)); x <= Math.min(maxX, floor(box.maxX)); x++) {
                for (int y = Math.max(minY, floor(box.minY)); y <= Math.min(maxY, floor(box.maxY)); y++) {
                    for (int z = Math.max(minZ, floor(box.minZ)); z <= Math.min(maxZ, floor(box.maxZ)); z++) {
                        int cell = cellIndex(x, y, z);
                        if (cells[cell] == null) cells[cell] = new ArrayList<>();
                        cells[cell].add(collider);
                    }
                }
            }
        }

        @Override
        public double extraReach(Point from, Point to) {
            int currentQuery = ++queryId;
            double length = segmentLength(from, to);
            double extra = 0.0;
            for (int x = Math.max(minX, floor(Math.min(from.x(), to.x())));
                 x <= Math.min(maxX, floor(Math.max(from.x(), to.x()))); x++) {
                for (int y = Math.max(minY, floor(Math.min(from.y(), to.y())));
                     y <= Math.min(maxY, floor(Math.max(from.y(), to.y()))); y++) {
                    for (int z = Math.max(minZ, floor(Math.min(from.z(), to.z())));
                         z <= Math.min(maxZ, floor(Math.max(from.z(), to.z()))); z++) {
                        List<Collider> colliders = cells[cellIndex(x, y, z)];
                        if (colliders == null) {
                            continue;
                        }
                        for (Collider collider : colliders) {
                            if (collider.lastQuery == currentQuery) {
                                continue;
                            }
                            collider.lastQuery = currentQuery;
                            double inside = insideFraction(collider.box, from, to);
                            if (inside < 0.0) {
                                continue;
                            }
                            if (collider.reachPerBlock == Double.POSITIVE_INFINITY) {
                                return Double.POSITIVE_INFINITY;
                            }
                            extra += inside * length * (collider.reachPerBlock - 1.0);
                        }
                    }
                }
            }
            return extra;
        }

        private int cellIndex(int x, int y, int z) {
            return ((x - minX) * height + y - minY) * depth + z - minZ;
        }

        // Closed segment/slab intersection includes endpoints, tangent faces and zero-length queries, so a stopping
        // block leaves no zero-width gap. Returns the fraction of the segment inside the box, or -1 when it misses.
        // 闭线段与盒体相交检测包含端点、贴面和零长度查询，挡住射线的方块之间不留零宽缝。
        // 返回线段位于盒内的比例，未相交时返回 -1。
        private static double insideFraction(Box box, Point from, Point to) {
            double enter = 0.0;
            double exit = 1.0;
            for (int axis = 0; axis < 3; axis++) {
                double start = axis == 0 ? from.x() : axis == 1 ? from.y() : from.z();
                double end = axis == 0 ? to.x() : axis == 1 ? to.y() : to.z();
                double min = axis == 0 ? box.minX : axis == 1 ? box.minY : box.minZ;
                double max = axis == 0 ? box.maxX : axis == 1 ? box.maxY : box.maxZ;
                double delta = end - start;
                if (delta == 0.0) {
                    if (start < min || start > max) {
                        return -1.0;
                    }
                } else {
                    double a = (min - start) / delta;
                    double b = (max - start) / delta;
                    enter = Math.max(enter, Math.min(a, b));
                    exit = Math.min(exit, Math.max(a, b));
                    if (enter > exit) {
                        return -1.0;
                    }
                }
            }
            return exit - enter;
        }

        private static int floor(double value) {
            return (int) Math.floor(value);
        }

        private record BlockShape(VoxelShape shape, double reachPerBlock) {
        }

        private static final class Collider {
            private final Box box;
            private final double reachPerBlock;
            private int lastQuery;

            private Collider(Box box, double reachPerBlock) {
                this.box = box;
                this.reachPerBlock = reachPerBlock;
            }
        }
    }
}
