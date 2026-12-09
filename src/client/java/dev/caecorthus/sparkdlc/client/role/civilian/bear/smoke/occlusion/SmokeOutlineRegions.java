package dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.occlusion;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Screen rectangles that hold every outline-layer pixel of one world pass, so the smoke occlusion march and the outline
 * mask only touch the part of the smoke where an outline can actually be (most of a smoke-filled view holds none).
 * Each outline draw is bounded on the CPU from its own vertices under the draw-time {@code ProjMat * ModelViewMat}
 * (what {@code rendertype_outline.vsh} applies), grown by {@link #MARGIN} for rasterisation and the entity_outline
 * chain's spread, and merged into at most {@link #MAX_REGIONS} rectangles. A draw with a vertex at or behind the eye
 * plane is bounded by the part of its box inside the view ({@link #eyeClipped()}). A draw it cannot bound (no float
 * position, a non-finite one, its box reaching the eye itself inside the view) makes the pass unbounded, and so does
 * a pass whose outlines were never seen: callers then fall back to the whole smoke rectangle (fail closed). Render
 * thread only; pure apart from reading vertex memory.
 * 一次世界渲染中所有描边层像素所在的屏幕矩形，使烟雾遮挡步进与描边遮罩只处理烟中真正可能有描边的部分（充满烟的画面
 * 大多没有描边）。每次描边绘制都在 CPU 上按其自身顶点与绘制时的 {@code ProjMat * ModelViewMat}（即
 * {@code rendertype_outline.vsh} 所用变换）求出边界，外扩 {@link #MARGIN}（光栅化与 entity_outline 后处理的扩散），并合并为
 * 至多 {@link #MAX_REGIONS} 个矩形。有顶点位于眼平面处或其后方的绘制，按其包围盒位于视野内的部分求界
 * （{@link #eyeClipped()}）。无法求出边界的绘制（没有浮点位置、位置非有限值、包围盒在视野内触及眼睛本身）会使本次渲染变为
 * 无界，从未见到描边绘制的渲染也一样：调用方此时退回整个烟雾矩形（失败即遮挡）。仅限渲染线程；除读取顶点内存外为纯逻辑。
 */
public final class SmokeOutlineRegions {
    /** Rectangles kept per pass; more draws are merged into them. / 每次渲染保留的矩形数；更多的绘制并入其中。 */
    public static final int MAX_REGIONS = 4;
    /**
     * Pixels added around a draw's vertex bounds: one for rasterisation, the entity_outline chain's reach
     * ({@link SmokeOcclusionMath#SILHOUETTE_SEARCH_RADIUS}) and one spare.
     * 绘制顶点边界外扩的像素：光栅化 1 像素、entity_outline 后处理的扩散（{@link SmokeOcclusionMath#SILHOUETTE_SEARCH_RADIUS}）
     * 及 1 像素余量。
     */
    public static final int MARGIN = SmokeOcclusionMath.SILHOUETTE_SEARCH_RADIUS + 2;
    private static final float MIN_W = 1.0E-4F;

    /**
     * Box faces as cyclic corner lists; corner {@code c} takes the max of x, y, z where bit 0, 1, 2 of {@code c} is set.
     * 包围盒各面按环序排列的角下标；角 {@code c} 在第 0、1、2 位为 1 处取 x、y、z 的最大值。
     */
    private static final int[][] FACES = {{0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 1, 3, 2},
            {4, 5, 7, 6}};

    private final List<int[]> regions = new ArrayList<>(MAX_REGIONS + 1);
    private boolean seen;
    private boolean unbounded;
    private boolean eyeClipped;

    /** Starts a new pass. / 开始新的一次渲染。 */
    public void reset() {
        regions.clear();
        seen = false;
        unbounded = false;
        eyeClipped = false;
    }

    /** No usable bounds: no outline draw was seen, or one could not be bounded. / 无可用边界：未见描边绘制，或某次绘制无法求界。 */
    public boolean unbounded() {
        return unbounded || !seen;
    }

    /** The merged pixel rectangles {@code [x0, y0, x1, y1)}; valid when not {@link #unbounded()}. / 合并后的像素矩形。 */
    public List<int[]> regions() {
        return regions;
    }

    /**
     * Some draw of this pass had a vertex at or behind the eye plane and was bounded by clipping its box to the view
     * (such a pass used to be unbounded). / 本次渲染中有绘制的顶点位于眼平面处或其后方，并通过把其包围盒裁到视野内求界
     * （这样的渲染过去是无界的）。
     */
    public boolean eyeClipped() {
        return eyeClipped;
    }

    /** Marks the pass unbounded (fail closed). / 把本次渲染标为无界（失败即遮挡）。 */
    public void markUnbounded() {
        seen = true;
        unbounded = true;
    }

    /**
     * Bounds one draw of {@code vertexCount} vertices at native address {@code address} ({@code stride} bytes apart,
     * three floats of position at {@code positionOffset}) under {@code clipFromVertex}, in a {@code width x height}
     * pass. / 在 {@code width x height} 的渲染中，按 {@code clipFromVertex} 求一次绘制的边界：{@code vertexCount} 个顶点
     * 位于本机地址 {@code address}，间隔 {@code stride} 字节，位置为 {@code positionOffset} 处的三个浮点数。
     */
    public void addDraw(Matrix4f clipFromVertex, long address, int stride, int positionOffset, int vertexCount,
                        int width, int height) {
        seen = true;
        if (unbounded || vertexCount <= 0) {
            return;
        }
        // Model-space box first (cheap), then its eight corners; only a box that reaches the eye plane needs every
        // vertex, and only a vertex at or behind it needs the box clipped to the view.
        // 先求模型空间包围盒（廉价），再投影其 8 个角；只有触及眼平面的盒子才需要逐顶点投影，只有顶点位于眼平面处或其后方时
        // 才需要把包围盒裁到视野内。
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        long p = address + positionOffset;
        for (int i = 0; i < vertexCount; i++, p += stride) {
            float x = MemoryUtil.memGetFloat(p);
            float y = MemoryUtil.memGetFloat(p + 4);
            float z = MemoryUtil.memGetFloat(p + 8);
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }
        float[] ndc = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
                Float.NEGATIVE_INFINITY};
        boolean ok = true;
        for (int c = 0; c < 8 && ok; c++) {
            ok = project(clipFromVertex, (c & 1) == 0 ? minX : maxX, (c & 2) == 0 ? minY : maxY,
                    (c & 4) == 0 ? minZ : maxZ, ndc);
        }
        if (!ok) {
            ndc[0] = Float.POSITIVE_INFINITY;
            ndc[1] = Float.POSITIVE_INFINITY;
            ndc[2] = Float.NEGATIVE_INFINITY;
            ndc[3] = Float.NEGATIVE_INFINITY;
            p = address + positionOffset;
            boolean inFront = true;
            for (int i = 0; i < vertexCount && inFront; i++, p += stride) {
                inFront = project(clipFromVertex, MemoryUtil.memGetFloat(p), MemoryUtil.memGetFloat(p + 4),
                        MemoryUtil.memGetFloat(p + 8), ndc);
            }
            if (!inFront) {
                ndc[0] = Float.POSITIVE_INFINITY;
                ndc[1] = Float.POSITIVE_INFINITY;
                ndc[2] = Float.NEGATIVE_INFINITY;
                ndc[3] = Float.NEGATIVE_INFINITY;
                if (!boundInView(clipFromVertex, minX, minY, minZ, maxX, maxY, maxZ, ndc)) {
                    unbounded = true;
                    return;
                }
                eyeClipped = true;
                if (ndc[0] > ndc[2]) {
                    // No part of the box is in view, so the draw puts nothing on screen. / 包围盒没有任何部分在视野内，
                    // 该绘制不在屏幕上留下任何东西。
                    return;
                }
            }
        }
        if (!(ndc[0] <= ndc[2]) || !(ndc[1] <= ndc[3])) {
            // NaN positions: cannot be bounded. / 位置为 NaN：无法求界。
            unbounded = true;
            return;
        }
        int x0 = (int) Math.floor((Math.max(-1.0F, ndc[0]) * 0.5F + 0.5F) * width) - MARGIN;
        int y0 = (int) Math.floor((Math.max(-1.0F, ndc[1]) * 0.5F + 0.5F) * height) - MARGIN;
        int x1 = (int) Math.ceil((Math.min(1.0F, ndc[2]) * 0.5F + 0.5F) * width) + MARGIN;
        int y1 = (int) Math.ceil((Math.min(1.0F, ndc[3]) * 0.5F + 0.5F) * height) + MARGIN;
        x0 = Math.max(0, x0);
        y0 = Math.max(0, y0);
        x1 = Math.min(width, x1);
        y1 = Math.min(height, y1);
        if (x1 > x0 && y1 > y0) {
            add(new int[]{x0, y0, x1, y1});
        }
    }

    /**
     * Adds a pixel rectangle, merging so at most {@link #MAX_REGIONS} remain.
     * 加入一个像素矩形，合并后至多保留 {@link #MAX_REGIONS} 个。
     */
    void add(int[] rect) {
        int[] merged = rect;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < regions.size(); i++) {
                if (touches(regions.get(i), merged)) {
                    merged = union(regions.remove(i), merged);
                    changed = true;
                    break;
                }
            }
        }
        regions.add(merged);
        while (regions.size() > MAX_REGIONS) {
            // Merge the pair whose union adds the least area. / 合并并集面积增加最少的一对。
            int bestA = 0;
            int bestB = 1;
            long best = Long.MAX_VALUE;
            for (int a = 0; a < regions.size(); a++) {
                for (int b = a + 1; b < regions.size(); b++) {
                    long growth = area(union(regions.get(a), regions.get(b)))
                            - area(regions.get(a)) - area(regions.get(b));
                    if (growth < best) {
                        best = growth;
                        bestA = a;
                        bestB = b;
                    }
                }
            }
            int[] b = regions.remove(bestB);
            int[] a = regions.remove(bestA);
            add(union(a, b));
        }
    }

    /**
     * Grows {@code ndc} by the part of the box inside the view pyramid {@code |x| <= w, |y| <= w} (clip space): each of
     * the six faces is clipped to the pyramid's four side planes and what survives is projected. GL produces a fragment
     * only from a point of a primitive with {@code w > 0} inside that pyramid (the viewport), and every such point lies
     * in the box, so in {@code P = box ∩ pyramid}. A vertex of {@code P} either lies on a box face, and so is a vertex of
     * that face's clipped polygon, or lies on three side planes, where {@code x = y = w = 0}. A point of {@code P} with
     * {@code w > 0} is a convex combination of the vertices; the {@code x = y = w = 0} ones add nothing, so its
     * {@code (x / w, y / w)} is a weighted mean of the face vertices' projections (weights {@code λ·w > 0}) and lies in
     * their bounds. No near plane, depth range or depth clamp is assumed. Returns false (cannot bound) for a non-finite
     * corner or a surviving vertex at the eye ({@code w <= MIN_W}); leaves {@code ndc} as it was when nothing survives.
     * 用包围盒位于视锥侧面 {@code |x| <= w, |y| <= w}（裁剪空间）以内的部分扩大 {@code ndc}：6 个面各自裁到视锥的 4 个侧平面，
     * 再投影剩下的部分。GL 只会从图元上 {@code w > 0} 且位于该视锥（视口）内的点生成片元，这些点都在包围盒内，因而在
     * {@code P = 包围盒 ∩ 视锥} 内。{@code P} 的顶点要么位于包围盒某个面上（因而是该面裁剪后多边形的顶点），要么位于三个侧平面上，
     * 此处 {@code x = y = w = 0}。{@code P} 中 {@code w > 0} 的点是各顶点的凸组合；{@code x = y = w = 0} 的顶点不贡献任何量，
     * 因此其 {@code (x / w, y / w)} 是各面顶点投影的加权平均（权重 {@code λ·w > 0}），落在它们的边界之内。不依赖近平面、
     * 深度范围或深度钳制。角坐标非有限值、或剩下的顶点位于眼睛处（{@code w <= MIN_W}）时返回 false（无法求界）；没有任何部分
     * 剩下时 {@code ndc} 保持不变。
     */
    private static boolean boundInView(Matrix4f m, float minX, float minY, float minZ, float maxX, float maxY,
                                       float maxZ, float[] ndc) {
        // Clip-space x, y, w of the eight corners (z plays no part). / 8 个角的裁剪空间 x、y、w（z 不参与）。
        float[] corners = new float[8 * 3];
        for (int c = 0; c < 8; c++) {
            float x = (c & 1) == 0 ? minX : maxX;
            float y = (c & 2) == 0 ? minY : maxY;
            float z = (c & 4) == 0 ? minZ : maxZ;
            float cx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
            float cy = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
            float cw = m.m03() * x + m.m13() * y + m.m23() * z + m.m33();
            if (!Float.isFinite(cx) || !Float.isFinite(cy) || !Float.isFinite(cw)) {
                return false;
            }
            corners[c * 3] = cx;
            corners[c * 3 + 1] = cy;
            corners[c * 3 + 2] = cw;
        }
        // A convex quad gains at most one vertex per plane: 4 + 4. / 凸四边形每个平面至多多一个顶点：4 + 4。
        float[] polygon = new float[8 * 3];
        float[] clipped = new float[8 * 3];
        for (int[] face : FACES) {
            int count = face.length;
            for (int i = 0; i < count; i++) {
                System.arraycopy(corners, face[i] * 3, polygon, i * 3, 3);
            }
            for (int plane = 0; plane < 4 && count > 0; plane++) {
                count = clip(polygon, count, plane, clipped);
                float[] swap = polygon;
                polygon = clipped;
                clipped = swap;
            }
            for (int i = 0; i < count; i++) {
                float w = polygon[i * 3 + 2];
                if (!(w > MIN_W)) {
                    return false;
                }
                float px = polygon[i * 3] / w;
                float py = polygon[i * 3 + 1] / w;
                ndc[0] = Math.min(ndc[0], px);
                ndc[1] = Math.min(ndc[1], py);
                ndc[2] = Math.max(ndc[2], px);
                ndc[3] = Math.max(ndc[3], py);
            }
        }
        return true;
    }

    /**
     * Sutherland-Hodgman step: keeps the part of a convex polygon ({@code x, y, w} triples) where side plane
     * {@code plane} (0: {@code w + x}, 1: {@code w - x}, 2: {@code w + y}, 3: {@code w - y}) is at least 0.
     * Sutherland-Hodgman 一步：保留凸多边形（{@code x, y, w} 三元组）中侧平面 {@code plane}（0：{@code w + x}，
     * 1：{@code w - x}，2：{@code w + y}，3：{@code w - y}）不小于 0 的部分。
     */
    private static int clip(float[] in, int count, int plane, float[] out) {
        int kept = 0;
        for (int i = 0; i < count; i++) {
            int j = i + 1 == count ? 0 : i + 1;
            float a = side(in, i, plane);
            float b = side(in, j, plane);
            if (a >= 0.0F) {
                System.arraycopy(in, i * 3, out, kept * 3, 3);
                kept++;
            }
            if ((a >= 0.0F) != (b >= 0.0F)) {
                float t = a / (a - b);
                for (int k = 0; k < 3; k++) {
                    out[kept * 3 + k] = in[i * 3 + k] + t * (in[j * 3 + k] - in[i * 3 + k]);
                }
                kept++;
            }
        }
        return kept;
    }

    private static float side(float[] polygon, int vertex, int plane) {
        float w = polygon[vertex * 3 + 2];
        float v = polygon[vertex * 3 + (plane < 2 ? 0 : 1)];
        return (plane & 1) == 0 ? w + v : w - v;
    }

    private static boolean project(Matrix4f m, float x, float y, float z, float[] ndc) {
        float w = m.m03() * x + m.m13() * y + m.m23() * z + m.m33();
        if (!(w > MIN_W)) {
            return false;
        }
        float cx = (m.m00() * x + m.m10() * y + m.m20() * z + m.m30()) / w;
        float cy = (m.m01() * x + m.m11() * y + m.m21() * z + m.m31()) / w;
        ndc[0] = Math.min(ndc[0], cx);
        ndc[1] = Math.min(ndc[1], cy);
        ndc[2] = Math.max(ndc[2], cx);
        ndc[3] = Math.max(ndc[3], cy);
        return true;
    }

    private static boolean touches(int[] a, int[] b) {
        return a[0] <= b[2] && b[0] <= a[2] && a[1] <= b[3] && b[1] <= a[3];
    }

    private static int[] union(int[] a, int[] b) {
        return new int[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[2], b[2]), Math.max(a[3], b[3])};
    }

    private static long area(int[] r) {
        return (long) (r[2] - r[0]) * (r[3] - r[1]);
    }

    /**
     * {@code a} intersected with {@code b}, or null when they do not overlap. / {@code a} 与 {@code b} 的交集；不重叠时为 null。
     */
    public static int[] intersect(int[] a, int[] b) {
        int x0 = Math.max(a[0], b[0]);
        int y0 = Math.max(a[1], b[1]);
        int x1 = Math.min(a[2], b[2]);
        int y1 = Math.min(a[3], b[3]);
        return x1 > x0 && y1 > y0 ? new int[]{x0, y0, x1, y1} : null;
    }
}
