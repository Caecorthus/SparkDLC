package dev.caecorthus.sparkdlc.item.grenade;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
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
 * 爆炸遮挡判定：从中心出发的直线射线，射程随途经方块的硬度缩短。{@link #filterVictims} 为 Wathe 手雷、M67、炸弹无人机与
 * 调香师风油精判定玩家；{@link #targetCover} 判定球形爆炸的其余所有目标，以及药炮手炮弹立方体内的所有目标
 * （{@code PotionBlastCover}）。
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
        List<ServerPlayerEntity> nearby = candidates.stream().filter(player ->
                GrenadeBlastRules.containsSphere(player.getX() - origin.x(), player.getY() - origin.y(),
                        player.getZ() - origin.z(), radius)).toList();
        if (nearby.isEmpty()) {
            return List.of();
        }
        Space space = new BlockSpace(world, grenade, origin, radius);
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
