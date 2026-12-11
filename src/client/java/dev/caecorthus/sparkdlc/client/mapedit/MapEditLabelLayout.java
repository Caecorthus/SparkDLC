package dev.caecorthus.sparkdlc.client.mapedit;

import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.jetbrains.annotations.Nullable;

/** Pure screen-space positioning for sharp point labels. / 清晰点位标签的纯屏幕空间定位。 */
public final class MapEditLabelLayout {
    private MapEditLabelLayout() { }

    public record Anchor(double x, double y) { }
    public record Rect(int x, int y, int width, int height) {
        public boolean overlaps(Rect other) {
            return x < other.x + other.width + 3 && x + width + 3 > other.x
                    && y < other.y + other.height + 3 && y + height + 3 > other.y;
        }
    }

    /** Project only in-front, visible anchors; text itself remains in the unscaled GUI coordinate system.
     * / 只投影镜头前可见锚点，文字自身保持在未缩放的GUI坐标系。 */
    public static @Nullable Anchor project(Matrix4fc projection, double x, double y, double z, int width, int height) {
        if (width <= 0 || height <= 0 || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
        Vector4f clip = projection.transform(new Vector4f((float) x, (float) y, (float) z, 1));
        if (!Float.isFinite(clip.w) || clip.w <= 0.05f) return null;
        double nx = clip.x / clip.w, ny = clip.y / clip.w, nz = clip.z / clip.w;
        if (!Double.isFinite(nx) || !Double.isFinite(ny) || !Double.isFinite(nz)
                || nx < -1 || nx > 1 || ny < -1 || ny > 1 || nz < -1 || nz > 1) return null;
        return new Anchor((nx * 0.5 + 0.5) * width, (0.5 - ny * 0.5) * height);
    }

    /** Snap the whole label to integer GUI pixels and keep all of it inside the window. / 整个标签对齐整数GUI像素，并完整留在窗口内。 */
    public static Rect place(Anchor anchor, int textWidth, int fontHeight, int screenWidth, int screenHeight) {
        int w = Math.max(1, Math.min(Math.max(1, screenWidth - 4), textWidth + 8));
        int h = Math.max(1, Math.min(Math.max(1, screenHeight - 4), fontHeight + 6));
        int x = Math.max(2, Math.min((int) Math.round(anchor.x - w / 2.0), screenWidth - w - 2));
        int y = Math.max(2, Math.min((int) Math.round(anchor.y - h - 3), screenHeight - h - 2));
        return new Rect(x, y, w, h);
    }
}
