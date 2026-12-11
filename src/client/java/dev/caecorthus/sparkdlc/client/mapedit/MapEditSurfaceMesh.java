package dev.caecorthus.sparkdlc.client.mapedit;

import java.util.ArrayList;
import java.util.List;

/**
 * Rounded GUI surfaces with an explicit one-physical-pixel coverage fringe. Coordinates are local to the
 * rectangle; callers apply their current GUI matrix and color. No client, texture or GL state is held here.
 * 圆角 GUI 表面带明确的一物理像素覆盖过渡；坐标相对矩形，调用方沿用当前 GUI 矩阵与颜色，不持有客户端、纹理或 GL 状态。
 */
public final class MapEditSurfaceMesh {
    private static final int MAX_CORNER_STEPS = 32;

    private MapEditSurfaceMesh() { }

    public record Vertex(float x, float y, float opacity) { }
    public record Quad(Vertex a, Vertex b, Vertex c, Vertex d) { }
    public record Mesh(List<Quad> quads, double coverageWidth) {
        public Mesh {
            quads = List.copyOf(quads);
        }
    }

    /** Fill the interior once; adjacent coverage bands meet without overlapping. / 内部仅填充一次，相邻覆盖环共边且不重叠。 */
    public static Mesh fill(int width, int height, int radius, double scale) {
        double coverage = coverageWidth(scale);
        if (width <= 0 || height <= 0) return new Mesh(List.of(), coverage);
        double r = clampRadius(width, height, radius);
        int steps = cornerSteps(r, scale);
        double half = coverage / 2.0;
        Vertex[] outer = contour(width, height, r, -half, 0.0f, steps);
        Vertex[] boundary = contour(width, height, r, 0.0, 0.5f, steps);
        Vertex[] inner = contour(width, height, r, half, 1.0f, steps);
        List<Quad> quads = new ArrayList<>(inner.length * 3);
        Vertex center = new Vertex(width / 2.0f, height / 2.0f, 1.0f);
        for (int i = 0; i < inner.length; i++) {
            // Repeated center makes a triangle using GUI's existing QUADS topology and winding.
            // 重复中心点使已有 GUI QUADS 拓扑承载三角形，绕序与 GUI 填充保持一致。
            quads.add(new Quad(center, inner[(i + 1) % inner.length], inner[i], center));
        }
        band(quads, outer, boundary);
        band(quads, boundary, inner);
        return new Mesh(quads, coverage);
    }

    /** A hollow closed ring, one physical pixel wide, with coverage on both sides. / 空心闭合描边宽一物理像素，内外两侧均有覆盖过渡。 */
    public static Mesh stroke(int width, int height, int radius, double scale) {
        double coverage = coverageWidth(scale);
        if (width <= 0 || height <= 0) return new Mesh(List.of(), coverage);
        double r = clampRadius(width, height, radius);
        int steps = cornerSteps(r, scale);
        double half = coverage / 2.0;
        double[] offsets = {-half, 0.0, half, coverage, coverage + half};
        float[] opacity = {0.0f, 0.5f, 1.0f, 0.5f, 0.0f};
        List<Quad> quads = new ArrayList<>((steps + 1) * 16);
        Vertex[] previous = contour(width, height, r, offsets[0], opacity[0], steps);
        for (int i = 1; i < offsets.length; i++) {
            Vertex[] next = contour(width, height, r, offsets[i], opacity[i], steps);
            band(quads, previous, next);
            previous = next;
        }
        return new Mesh(quads, coverage);
    }

    /** Logical coverage adapts to GUI scale, preserving a one-pixel physical transition. / 逻辑覆盖宽随 GUI 比例变化，物理过渡始终一像素。 */
    public static double coverageWidth(double scale) {
        return 1.0 / normalizedScale(scale);
    }

    private static double normalizedScale(double scale) {
        return Double.isFinite(scale) && scale > 0.0 && Double.isFinite(1.0 / scale) ? scale : 1.0;
    }

    private static double clampRadius(int width, int height, int radius) {
        return Math.max(0.0, Math.min(radius, Math.min(width, height) / 2.0));
    }

    private static int cornerSteps(double radius, double scale) {
        if (radius == 0.0) return 1;
        // Subpixel chord error falls as steps squared; the cap bounds work even for unusual windows.
        // 弦误差随细分数平方下降；上限让异常大窗口也保持有界生成开销。
        double estimate = Math.ceil(2.5 * Math.sqrt(radius * normalizedScale(scale)));
        return (int) Math.max(4.0, Math.min(MAX_CORNER_STEPS, estimate));
    }

    private static Vertex[] contour(int width, int height, double radius, double inset, float opacity, int steps) {
        double left = Math.min(inset, width / 2.0), top = Math.min(inset, height / 2.0);
        double right = Math.max(width - inset, width / 2.0), bottom = Math.max(height - inset, height / 2.0);
        double r = Math.max(0.0, Math.min(radius - inset, Math.min(right - left, bottom - top) / 2.0));
        Vertex[] result = new Vertex[4 * (steps + 1)];
        for (int corner = 0; corner < 4; corner++) {
            double cx = corner < 2 ? right - r : left + r;
            double cy = corner == 0 || corner == 3 ? top + r : bottom - r;
            for (int step = 0; step <= steps; step++) {
                double angle = -Math.PI / 2.0 + corner * Math.PI / 2.0 + step * Math.PI / (2.0 * steps);
                result[corner * (steps + 1) + step] = new Vertex(
                        (float) (cx + r * Math.cos(angle)), (float) (cy + r * Math.sin(angle)), opacity);
            }
        }
        return result;
    }

    private static void band(List<Quad> result, Vertex[] outer, Vertex[] inner) {
        for (int i = 0; i < outer.length; i++) {
            int next = (i + 1) % outer.length;
            result.add(new Quad(outer[i], inner[i], inner[next], outer[next]));
        }
    }
}
