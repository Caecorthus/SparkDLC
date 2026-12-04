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
     * The nearest projection of {@code position} on the polyline: the arc length of the closest point and how far the
     * position deviates from it horizontally. An empty path projects nowhere (arc 0, deviation 0), a single vertex
     * onto itself. The segment loop allocates nothing: it runs every client tick over up to the whole sent window.
     * {@code position} 在折线上的最近投影：最近点的弧长，以及位置偏离它的水平距离。空路线不投影（弧长 0、偏离 0），单个
     * 顶点投影到其自身。逐段循环不产生任何分配：它在每个客户端刻遍历最多整段下发窗口。
     */
    public static Projection project(List<Vec3d> path, double[] cumulative, Vec3d position) {
        int count = path.size();
        if (count == 0) {
            return new Projection(0.0, 0.0);
        }
        if (count == 1) {
            return new Projection(0.0, horizontalDeviation(path.get(0), position));
        }
        double bestDistanceSq = Double.MAX_VALUE;
        double bestArc = 0.0;
        Vec3d first = path.get(0);
        double bestX = first.x;
        double bestZ = first.z;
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
            double px = a.x + dx * t;
            double py = a.y + dy * t;
            double pz = a.z + dz * t;
            double ox = position.x - px;
            double oy = position.y - py;
            double oz = position.z - pz;
            double distanceSq = ox * ox + oy * oy + oz * oz;
            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                bestArc = cumulative[segment] + segmentLength * t;
                bestX = px;
                bestZ = pz;
            }
        }
        double hx = bestX - position.x;
        double hz = bestZ - position.z;
        return new Projection(bestArc, Math.sqrt(hx * hx + hz * hz));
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
     * A projection of a position on the path: {@code arcLength} is where the nearest point sits along the route,
     * {@code deviation} the horizontal distance to it.
     * 位置在路线上的投影：{@code arcLength} 是最近点沿路线的弧长，{@code deviation} 是到它的水平距离。
     */
    public record Projection(double arcLength, double deviation) {
    }
}
