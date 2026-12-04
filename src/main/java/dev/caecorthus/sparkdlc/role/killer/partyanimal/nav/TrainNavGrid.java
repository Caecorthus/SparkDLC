package dev.caecorthus.sparkdlc.role.killer.partyanimal.nav;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.Arrays;

/**
 * Walkable-cell grid of the train, built lazily from collision boxes. The Partygoer hunts on it with its own fixed
 * body ({@link #PARTYGOER_BODY}); task navigation builds one instance per player body (scaled width, height and step).
 * Each instance evaluates exactly one {@link Body}, and its caches are its own. Vanilla pathfinding cannot be used: it
 * only knows vanilla doors and treats every non-full block (windows, railings, wall panels) as walkable.
 * 列车的可行走网格，按碰撞箱懒加载。派对客用自己固定的体型（PARTYGOER_BODY）在上面追人；任务导航按每种玩家体型（缩放后
 * 的宽度、高度与台阶）各建一个实例。每个实例只求值一个 Body，缓存归实例自有。不能用原版寻路：它只认识原版门，并把所有
 * 非整格方块（车窗、栏杆、墙板）当成可走。
 *
 * <p>A cell is the block holding the feet. It is standable when the centre column (as wide as the body: 0.6 for the
 * Partygoer, like a player) has a floor no higher than a slab inside the block, or a full-height top just below it, and
 * the body's height of clear headroom above that floor (1.8 for the Partygoer). A move between neighbouring cells sweeps
 * the same column from centre to centre, so thin panels on a shared face and diagonal corner cuts are caught. Doors never
 * collide, train doors included: the Partygoer opens them all, and task navigation decides each door per player on top
 * of the grid. Rises above the body's step (0.6 for the Partygoer) are only allowed on stairs. The one-column reach of
 * {@link #invalidate(int, int, int)}, {@link #forgetMovesAround} and the loaded checks assumes the body's half-width is
 * at most half a block; callers with wider bodies clamp them.
 * 单元格是脚所在的方块。中心柱（与体型同宽：派对客为 0.6，与玩家相同）在本格内有不高于台阶板的地面，或下方方块顶面接近
 * 整格，且地面以上有体型高度的净空（派对客为 1.8）时可站立。相邻格之间的移动从中心到中心扫掠同样的柱体，因此能识别公共面
 * 上的薄墙板与斜向切角。门不产生碰撞，列车外门也一样：派对客全都推得开，任务导航则在网格之上按玩家逐扇判定。超过体型台阶
 * 高度（派对客为 0.6）的上升只允许在楼梯上。invalidate、forgetMovesAround 与加载检查只覆盖左右各一列，前提是体型半宽不超过
 * 半格；体型更宽的调用方自行限制。</p>
 *
 * <p>Ladders, the way a player uses them: a ladder block with headroom is a cell even in mid-air (feet on its bottom,
 * holding the rung), and so is the block just above the top rung (feet level with the top of the ladder). It climbs
 * straight up or down between those; on and off the ladder it walks by the usual step and stairs rules.
 * 梯子按玩家的用法处理：有净空的梯子方块即使悬空也是一个格子（脚在方块底部，抓着横档），最上一档正上方的方块也是（脚与梯子顶端齐平）。
 * 在这些格子之间直上直下；上下梯子时按普通台阶与楼梯规则行走。</p>
 */
public final class TrainNavGrid {
    public static final double HALF_WIDTH = 0.3;
    public static final double HEIGHT = 1.8;
    public static final double STEP = 0.6;
    public static final double MAX_RISE = 1.05;
    public static final double MAX_DROP = 1.05;
    /**
     * The Partygoer's own body: the grid's original fixed dimensions and walking rules.
     * 派对客自身的体型：网格原本固定的尺寸与行走规则。
     */
    public static final Body PARTYGOER_BODY = new Body(HALF_WIDTH, HEIGHT, STEP);
    /**
     * Path cost of one block climbed, about the Partygoer's hunting speed over the ladder speed, so a walk round is
     * preferred; every body of the grid uses it. / 每爬一格的路径代价，约为派对客追人速度与爬梯速度之比，能绕着走就不爬；
     * 网格的所有体型都使用它。
     */
    public static final double CLIMB_COST = 2.5;
    private static final double SLAB_MAX = 0.5625;
    private static final double FULL_MIN = 0.9375;
    private static final double CLEARANCE = 0.05;
    private static final double EPS = 1.0E-4;
    private static final int[][] DIRECTIONS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };
    private static final int[] DY_ORDER = {0, 1, -1};
    private static final double UNKNOWN_FLOOR = Double.NEGATIVE_INFINITY;
    private static final long[] NO_EDGES = new long[0];

    /**
     * The moving body's collision shape and walking ability: half the width of the column swept through moves, the
     * clear height it needs above the floor, and its step height (rises and drops within it are free anywhere).
     * Walking only, for every user of this grid: there are no jump edges at all, so no map setting can ever put a
     * hop across a one-block wall into a route. The Partygoer navigates with {@link #PARTYGOER_BODY}.
     * 移动体的碰撞形状与行走能力：扫掠柱体宽度的一半、地面以上需要的净空高度、台阶高度（此范围内的升降在任何地形都自由）。
     * 本网格对所有使用者都只建模步行：完全不存在跳跃边，因此任何地图设置都不会把翻越单格墙的一跳写进路线。派对客使用
     * PARTYGOER_BODY 导航。
     */
    public record Body(double halfWidth, double height, double step) {
        public Body {
            if (!(halfWidth > 0.0) || !(height > 0.0) || !(step >= 0.0)) {
                throw new IllegalArgumentException("Invalid navigation body");
            }
        }
    }

    private final NavBlocks blocks;
    private final double halfWidth;
    private final double height;
    private final double step;
    private final int scanBelow;
    private final int scanAbove;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;
    private final Long2ObjectOpenHashMap<double[][]> boxCache = new Long2ObjectOpenHashMap<>();
    private final Long2DoubleOpenHashMap floorCache = new Long2DoubleOpenHashMap();
    /**
     * Per cell, the {@link #neighbors} answer as (cell, cost bits) pairs, so repeated searches skip the collision sweeps.
     * 每格的 neighbors 结果，按（格子, 代价位）成对存放，重复搜索时不再做碰撞扫掠。
     */
    private final Long2ObjectOpenHashMap<long[]> edgeCache = new Long2ObjectOpenHashMap<>();

    /** Bounds are inclusive block coordinates (Wathe's play area). / 边界为闭区间方块坐标（Wathe 游玩区）。 */
    public TrainNavGrid(NavBlocks blocks, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this(blocks, minX, minY, minZ, maxX, maxY, maxZ, PARTYGOER_BODY);
    }

    /**
     * Same grid for a different body; every cache is per grid instance, so a body change never reads another body's
     * answers. / 同一网格按其他体型构建；缓存都是网格实例自有的，更换体型绝不会读到另一种体型的结果。
     */
    public TrainNavGrid(NavBlocks blocks, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Body body) {
        this.blocks = blocks;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
        this.halfWidth = body.halfWidth();
        this.height = body.height();
        this.step = body.step();
        // A cell's floor reads its own column from one block below to ceil(height) above, so a changed block affects
        // the floors scanBelow rows below it; a move reads its two endpoints' floors plus the swept body, reaching
        // scanBelow + 1 rows below. / 一格的地面读取本列下方一格到 ceil(height) 上方，因此变化的方块影响其下方 scanBelow
        // 行的地面；一次移动读取两端格的地面以及扫掠体，向下再多一行。
        this.scanBelow = (int) Math.ceil(height);
        this.scanAbove = 2;
        floorCache.defaultReturnValue(UNKNOWN_FLOOR);
    }

    /** The body this grid evaluates. / 本网格求值所用的体型。 */
    public double bodyHalfWidth() {
        return halfWidth;
    }

    public double bodyHeight() {
        return height;
    }

    // ---- Cell keys (same packing as BlockPos#asLong) / 单元格键（与 BlockPos#asLong 相同的打包方式） ----

    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
    }

    public static int x(long key) {
        return (int) (key >> 38);
    }

    public static int y(long key) {
        return (int) (key << 52 >> 52);
    }

    public static int z(long key) {
        return (int) (key << 26 >> 38);
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    // ---- Standing / 站立 ----

    /** Absolute feet height in the cell, or NaN when nothing can stand there. / 该格内的绝对脚高，不可站立时为 NaN。 */
    public double floor(int x, int y, int z) {
        long key = key(x, y, z);
        double cached = floorCache.get(key);
        if (cached != UNKNOWN_FLOOR) {
            return cached;
        }
        double floor = computeFloor(x, y, z);
        if (blocks.isLoaded(x, z)) {
            floorCache.put(key, floor);
        }
        return floor;
    }

    public double floor(long key) {
        return floor(x(key), y(key), z(key));
    }

    public boolean isStandable(int x, int y, int z) {
        return !Double.isNaN(floor(x, y, z));
    }

    public boolean isStandable(long key) {
        return isStandable(x(key), y(key), z(key));
    }

    private double computeFloor(int x, int y, int z) {
        if (!contains(x, y, z)) {
            return Double.NaN;
        }
        double floor;
        double here = centreTop(x, y, z);
        if (here >= 0.0) {
            if (here > SLAB_MAX) {
                return Double.NaN;
            }
            floor = y + here;
        } else {
            double below = centreTop(x, y - 1, z);
            if (below >= FULL_MIN) {
                floor = y - 1 + below;
            } else if (isLadder(x, y, z) || isLadder(x, y - 1, z)) {
                // Holding a rung, or at the top of the ladder. / 抓着横档，或爬到了梯子顶端。
                floor = y;
            } else {
                return Double.NaN;
            }
        }
        if (floor < minY) {
            return Double.NaN;
        }
        double cx = x + 0.5;
        double cz = z + 0.5;
        if (anyCollision(cx - halfWidth, floor + CLEARANCE, cz - halfWidth,
                cx + halfWidth, floor + height, cz + halfWidth)) {
            return Double.NaN;
        }
        return floor;
    }

    /**
     * Highest top among this block's boxes that reach into the centre column, in [0, 1]; -1 when none do.
     * 本方块伸入中心柱的碰撞箱的最高顶面，范围 [0, 1]；没有则为 -1。
     */
    private double centreTop(int x, int y, int z) {
        double top = -1.0;
        double lo = 0.5 - halfWidth;
        double hi = 0.5 + halfWidth;
        for (double[] box : boxes(x, y, z)) {
            if (box[0] < hi - EPS && box[3] > lo + EPS && box[2] < hi - EPS && box[5] > lo + EPS) {
                top = Math.max(top, box[4]);
            }
        }
        return top;
    }

    // ---- Moving / 移动 ----

    /**
     * Whether this grid's body can walk (or climb) from cell a to the neighbouring cell b (at most one block apart on
     * each axis).
     * 本网格的体型能否从 a 走（或爬）到相邻的 b（每个轴最多相差一格）。
     */
    public boolean canMove(int ax, int ay, int az, int bx, int by, int bz) {
        double fa = floor(ax, ay, az);
        double fb = floor(bx, by, bz);
        if (Double.isNaN(fa) || Double.isNaN(fb)) {
            return false;
        }
        if (ax == bx && az == bz) {
            // Up or down the ladder from a rung: both cells already have their headroom.
            // 从横档沿梯子上下：两格各自的净空都已检查过。
            return Math.abs(by - ay) == 1 && isLadder(ax, Math.min(ay, by), az);
        }
        double rise = fb - fa;
        if (rise > MAX_RISE || -rise > MAX_DROP) {
            return false;
        }
        // Rises and drops within the body's step are free anywhere; beyond it they need stairs at either end. No body
        // ever jumps here: a route never crosses a one-block wall by hopping, whatever the map's jump setting says.
        // 台阶高度内的升降在任何地形都自由，超出则需要任一端是楼梯。这里任何移动体都不跳跃：无论地图跳跃设置如何，
        // 路线绝不会靠一跳翻越单格墙。
        if (Math.abs(rise) > step && !onStairs(ax, az, fa) && !onStairs(bx, bz, fb)) {
            return false;
        }
        double bottom = Math.max(fa, fb) + CLEARANCE;
        return !anyCollision(Math.min(ax, bx) + 0.5 - halfWidth, bottom, Math.min(az, bz) + 0.5 - halfWidth,
                Math.max(ax, bx) + 0.5 + halfWidth, bottom + height - CLEARANCE, Math.max(az, bz) + 0.5 + halfWidth);
    }

    private boolean onStairs(int x, int z, double floor) {
        return (blocks.flags(x, (int) Math.floor(floor - 0.01), z) & NavBlocks.FLAG_STAIRS) != 0;
    }

    /** Whether the cell's feet block is a ladder. / 该格脚部方块是否为梯子。 */
    public boolean isLadder(int x, int y, int z) {
        return (blocks.flags(x, y, z) & NavBlocks.FLAG_LADDER) != 0;
    }

    public boolean isLadder(long cell) {
        return isLadder(x(cell), y(cell), z(cell));
    }

    /**
     * Calls {@code sink} for every reachable neighbour of {@code cell} with its step cost (distance, plus a little for
     * height changes so flat routes win; {@link #CLIMB_COST} per block up or down a ladder).
     * 对 cell 的每个可达邻格调用 sink，并给出步进代价（水平距离，高度变化略加代价，让平路优先；沿梯子每上下一格为 CLIMB_COST）。
     */
    public void neighbors(long cell, NeighborSink sink) {
        long[] edges = edgeCache.get(cell);
        if (edges == null) {
            edges = computeEdges(cell);
            if (aroundLoaded(x(cell), z(cell))) {
                edgeCache.put(cell, edges);
            }
        }
        for (int i = 0; i < edges.length; i += 2) {
            sink.accept(edges[i], Double.longBitsToDouble(edges[i + 1]));
        }
    }

    private long[] computeEdges(long cell) {
        int x = x(cell);
        int y = y(cell);
        int z = z(cell);
        double from = floor(x, y, z);
        if (Double.isNaN(from)) {
            return NO_EDGES;
        }
        long[] edges = new long[(DIRECTIONS.length + 2) * 2];
        int size = 0;
        for (int[] direction : DIRECTIONS) {
            int nx = x + direction[0];
            int nz = z + direction[1];
            for (int dy : DY_ORDER) {
                int ny = y + dy;
                if (!isStandable(nx, ny, nz)) {
                    continue;
                }
                if (canMove(x, y, z, nx, ny, nz)) {
                    double horizontal = direction[0] != 0 && direction[1] != 0 ? Math.sqrt(2.0) : 1.0;
                    edges[size++] = key(nx, ny, nz);
                    edges[size++] = Double.doubleToRawLongBits(
                            horizontal + 0.5 * Math.abs(floor(nx, ny, nz) - from));
                }
                break;
            }
        }
        for (int dy = 1; dy >= -1; dy -= 2) {
            if (isLadder(x, Math.min(y, y + dy), z) && canMove(x, y, z, x, y + dy, z)) {
                edges[size++] = key(x, y + dy, z);
                edges[size++] = Double.doubleToRawLongBits(CLIMB_COST);
            }
        }
        return size == edges.length ? edges : Arrays.copyOf(edges, size);
    }

    /**
     * A cell's moves read only the columns next to it, so they can be cached once all nine are loaded.
     * 一格的移动只读取其相邻各列，九列都已加载时即可缓存。
     */
    private boolean aroundLoaded(int x, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!blocks.isLoaded(x + dx, z + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Nearest standable cell to a world position (feet), searching the block, the one below and above, then the ring
     * around them; {@link Long#MIN_VALUE} when there is none.
     * 离世界坐标（脚部）最近的可站立格：先查本格、下方与上方，再查周围一圈；都没有时返回 Long.MIN_VALUE。
     */
    public long snap(double x, double y, double z) {
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y + 0.01);
        int bz = (int) Math.floor(z);
        long best = Long.MIN_VALUE;
        double bestDistance = Double.MAX_VALUE;
        for (int dy : DY_ORDER) {
            if (isStandable(bx, by + dy, bz)) {
                return key(bx, by + dy, bz);
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                for (int dy : DY_ORDER) {
                    if (!isStandable(bx + dx, by + dy, bz + dz)) {
                        continue;
                    }
                    double ex = bx + dx + 0.5 - x;
                    double ey = floor(bx + dx, by + dy, bz + dz) - y;
                    double ez = bz + dz + 0.5 - z;
                    double distance = ex * ex + ey * ey + ez * ez;
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = key(bx + dx, by + dy, bz + dz);
                    }
                }
            }
        }
        return best;
    }

    public int flags(int x, int y, int z) {
        return blocks.flags(x, y, z);
    }

    /** Forget everything (blocks changed, e.g. a door was chopped away). / 清空缓存（方块已变化，如门被拆）。 */
    public void invalidate() {
        boxCache.clear();
        floorCache.clear();
        edgeCache.clear();
    }

    /**
     * Forget what depends on the block at (x, y, z), e.g. one half of a chopped-down door. A cell's floor reads its own
     * column from one block below to ceil(body height) above; its moves read the columns next to it from two below to
     * ceil(body height) + 1 above. So the floors of this column from ceil(height) rows below to one row above are
     * forgotten, and the moves of the 3 × 3 columns around it from ceil(height) + 1 rows below to two rows above. For the
     * Partygoer's 1.8-high body that is two below to one above, and three below to two above.
     * 忘掉依赖 (x, y, z) 处方块的缓存，例如被拆门的一半。一格的地面读取本列下方一格到上方 ceil(体型高度) 格；其移动读取相邻
     * 各列下方两格到上方 ceil(体型高度) + 1 格。因此忘掉本列从下方 ceil(高度) 行到上方一行的地面，以及周围 3 × 3 列从下方
     * ceil(高度) + 1 行到上方两行的移动。对派对客 1.8 高的体型，即下方两行到上方一行，以及下方三行到上方两行。
     */
    public void invalidate(int x, int y, int z) {
        boxCache.remove(key(x, y, z));
        for (int cy = y - scanBelow; cy <= y + scanAbove - 1; cy++) {
            floorCache.remove(key(x, cy, z));
        }
        for (int cx = x - 1; cx <= x + 1; cx++) {
            for (int cz = z - 1; cz <= z + 1; cz++) {
                for (int cy = y - scanBelow - 1; cy <= y + scanAbove; cy++) {
                    edgeCache.remove(key(cx, cy, cz));
                }
            }
        }
    }

    /**
     * Whether every column a cell's moves can read is loaded. When it is, the cell's {@link #neighbors} answer is
     * complete and cacheable; when it is not, some unwalkable-looking neighbor may only be unexplored terrain.
     * 一格的移动能读取的各列是否都已加载。已加载时该格的 neighbors 结果完整且可缓存；未加载时，某些看似不可走的邻格
     * 可能只是尚未探索的地形。
     */
    public boolean allAroundLoaded(int x, int z) {
        return aroundLoaded(x, z);
    }

    public boolean allAroundLoaded(long cell) {
        return aroundLoaded(x(cell), z(cell));
    }

    /**
     * Columns [fromX..toX] x [fromZ..toZ] stopped being loaded (their chunk dropped out): forget the cached moves that
     * read them. Their stair flags now read as absent, as they always did for uncached moves; floors and boxes stay
     * cached as before.
     * [fromX..toX] x [fromZ..toZ] 各列不再加载（所在区块退出）：忘掉读取过它们的缓存移动。这些列的楼梯标记现在读作不存在，
     * 与未缓存的移动一贯的结果一致；地面与碰撞箱仍按原样缓存。
     */
    public void forgetMovesAround(int fromX, int fromZ, int toX, int toZ) {
        // Cells outside the bounds never move and read no column inside them. / 边界外的格子不会移动，也不读取边界内的列。
        int x0 = Math.max(fromX - 1, minX);
        int x1 = Math.min(toX + 1, maxX);
        int z0 = Math.max(fromZ - 1, minZ);
        int z1 = Math.min(toZ + 1, maxZ);
        if (x0 > x1 || z0 > z1 || edgeCache.isEmpty()) {
            return;
        }
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = minY; y <= maxY; y++) {
                    edgeCache.remove(key(x, y, z));
                }
            }
        }
    }

    private boolean anyCollision(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        int x0 = (int) Math.floor(minX);
        int x1 = (int) Math.floor(maxX - EPS);
        int y0 = (int) Math.floor(minY);
        int y1 = (int) Math.floor(maxY - EPS);
        int z0 = (int) Math.floor(minZ);
        int z1 = (int) Math.floor(maxZ - EPS);
        for (int bx = x0; bx <= x1; bx++) {
            for (int by = y0; by <= y1; by++) {
                for (int bz = z0; bz <= z1; bz++) {
                    for (double[] box : boxes(bx, by, bz)) {
                        if (box[0] + bx < maxX - EPS && box[3] + bx > minX + EPS
                                && box[1] + by < maxY - EPS && box[4] + by > minY + EPS
                                && box[2] + bz < maxZ - EPS && box[5] + bz > minZ + EPS) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private double[][] boxes(int x, int y, int z) {
        long key = key(x, y, z);
        double[][] cached = boxCache.get(key);
        if (cached == null) {
            cached = blocks.boxes(x, y, z);
            if (blocks.isLoaded(x, z)) {
                boxCache.put(key, cached);
            }
        }
        return cached;
    }

    @FunctionalInterface
    public interface NeighborSink {
        void accept(long cell, double cost);
    }
}
