package dev.caecorthus.sparkdlc.client.navigation;

import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Pure geometry of a ground-hugging polyline path: arc lengths, the nearest projection of a moving position and
 * travelling points along the path. No Minecraft client state and no randomness, so every answer depends only on the
 * arguments and may be asked from tick or render code alike. The projection never snaps forward: a player that turns
 * back slides to a smaller arc again, because progress is measured by where the player is, never by a maximum.
 * 贴地折线路线的纯几何：弧长、移动位置的最近投影，以及沿线推进的取点。不依赖任何 Minecraft 客户端状态，也不含随机，
 * 因此每个答案只取决于参数，tick 与渲染代码都可以询问。投影绝不向前吸附：回头的玩家会重新滑回更小的弧长，
 * 因为进度按玩家所在位置计量，从不按历史最大值计量。
 */
public final class NavigationPath {
    private NavigationPath() {
    }

    /**
     * Cumulative 3D arc lengths of the path vertices; {@code cumulative[i]} is the length up to vertex i, the first
     * entry 0. Less than two vertices yields {@code {0}}.
     * 路线顶点的累计三维弧长；{@code cumulative[i]} 是到第 i 个顶点为止的长度，第一项为 0。顶点不足两个时返回 {@code {0}}。
     */
    public static double[] cumulativeLengths(List<Vec3d> path) {
        int count = path.size();
        double[] cumulative = new double[Math.max(count, 1)];
        for (int i = 1; i < count; i++) {
            cumulative[i] = cumulative[i - 1] + path.get(i).distanceTo(path.get(i - 1));
        }
        return cumulative;
    }

    /**
     * The nearest projection of {@code position} on the polyline: the arc length of the closest point, the point
     * itself and how far the position deviates from it horizontally. An empty or degenerate path projects onto its
     * only vertex (or nowhere, {@link #at} of an empty path is never valid input).
     * {@code position} 在折线上的最近投影：最近点的弧长、该点本身，以及位置偏离它的水平距离。空路线或退化路线投影到其
     * 唯一顶点上。
     */
    public static Projection project(List<Vec3d> path, double[] cumulative, Vec3d position) {
        int count = path.size();
        if (count == 0) {
            return new Projection(0.0, Vec3d.ZERO, 0.0);
        }
        if (count == 1) {
            Vec3d only = path.get(0);
            return new Projection(0.0, only, horizontalDeviation(only, position));
        }
        double bestDistanceSq = Double.MAX_VALUE;
        double bestArc = 0.0;
        Vec3d bestPoint = path.get(0);
        for (int segment = 0; segment < count - 1; segment++) {
            Vec3d a = path.get(segment);
            Vec3d b = path.get(segment + 1);
            double segmentLength = cumulative[segment + 1] - cumulative[segment];
            if (segmentLength <= 0.0) {
                continue;
            }
            double dx = b.x - a.x;
            double dy = b.y - a.y;
            double dz = b.z - a.z;
            double t = ((position.x - a.x) * dx + (position.y - a.y) * dy + (position.z - a.z) * dz)
                    / (segmentLength * segmentLength);
            t = Math.max(0.0, Math.min(1.0, t));
            Vec3d point = a.add(dx * t, dy * t, dz * t);
            double distanceSq = position.squaredDistanceTo(point);
            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                bestArc = cumulative[segment] + segmentLength * t;
                bestPoint = point;
            }
        }
        return new Projection(bestArc, bestPoint, horizontalDeviation(bestPoint, position));
    }

    /** Horizontal (x/z) distance between two positions. / 两个位置之间的水平（x/z）距离。 */
    public static double horizontalDeviation(Vec3d onPath, Vec3d position) {
        double dx = onPath.x - position.x;
        double dz = onPath.z - position.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * The point at {@code arc} blocks along the path, clamped to both ends. A degenerate or empty input yields
     * {@code null} when there is no vertex at all.
     * 沿路线 {@code arc} 格处的点，超出两端时截断。没有任何顶点时返回 {@code null}。
     */
    public static Vec3d at(List<Vec3d> path, double[] cumulative, double arc) {
        int count = path.size();
        if (count == 0) {
            return null;
        }
        if (count == 1 || arc <= 0.0) {
            return path.get(0);
        }
        double total = cumulative[count - 1];
        if (arc >= total) {
            return path.get(count - 1);
        }
        int segment = 0;
        while (segment < count - 2 && cumulative[segment + 1] < arc) {
            segment++;
        }
        double segmentLength = cumulative[segment + 1] - cumulative[segment];
        if (segmentLength <= 0.0) {
            return path.get(segment);
        }
        double t = (arc - cumulative[segment]) / segmentLength;
        Vec3d a = path.get(segment);
        Vec3d b = path.get(segment + 1);
        return a.add((b.x - a.x) * t, (b.y - a.y) * t, (b.z - a.z) * t);
    }

    /**
     * The arc length of the next horizontal turn strictly at or after {@code fromArc}, or {@code -1} when the rest of
     * the path keeps one horizontal direction. A turn is the vertex where two consecutive segments' horizontal
     * headings differ by more than a few degrees; purely vertical steps neither make nor break one, because stairs
     * and ladders must not read as corners. Intended for the HUD arrow: a look-ahead that stops here can never point
     * across a corner into a wall.
     * 不早于 {@code fromArc} 的下一个水平转角处的弧长；余下路线保持同一水平方向时为 {@code -1}。转角是相邻两段的
     * 水平朝向相差超过数度的顶点；纯垂直的台阶既不构成也不打断转角，因为楼梯与梯子不应被读作拐角。供 HUD 箭头
     * 使用：止步于此的前瞻绝不会隔着拐角指向墙内。
     */
    public static double nextTurnArc(List<Vec3d> path, double[] cumulative, double fromArc) {
        int count = path.size();
        if (count < 2) {
            return -1.0;
        }
        double total = cumulative[count - 1];
        if (fromArc >= total) {
            return -1.0;
        }
        int segment = 0;
        while (segment < count - 2 && cumulative[segment + 1] < fromArc) {
            segment++;
        }
        double referenceX = 0.0;
        double referenceZ = 0.0;
        boolean haveReference = false;
        for (int s = segment; s < count - 1; s++) {
            double length = horizontalLength(path.get(s), path.get(s + 1));
            if (length < 1.0e-6) {
                continue;
            }
            double hx = (path.get(s + 1).x - path.get(s).x) / length;
            double hz = (path.get(s + 1).z - path.get(s).z) / length;
            if (haveReference && hx * referenceX + hz * referenceZ < 0.999) {
                // The heading changes at the vertex where segment s starts. / 朝向在第 s 段的起点顶点处改变。
                return cumulative[s];
            }
            referenceX = hx;
            referenceZ = hz;
            haveReference = true;
        }
        return -1.0;
    }

    /** Horizontal (x/z) length of one segment. / 单段的水平（x/z）长度。 */
    private static double horizontalLength(Vec3d a, Vec3d b) {
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * A projection of a position on the path: {@code arcLength} is where the nearest point sits along the route,
     * {@code point} the nearest point itself, {@code deviation} the horizontal distance to it.
     * 位置在路线上的投影：{@code arcLength} 是最近点沿路线的弧长，{@code point} 是最近点本身，{@code deviation} 是到它的水平距离。
     */
    public record Projection(double arcLength, Vec3d point, double deviation) {
    }
}
