package dev.caecorthus.sparkdlc.client.mapedit;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

/**
 * Small vector glyphs for the workbench chrome, rasterized on the CPU into per-physical-pixel
 * coverage masks and emitted as one native GUI quad per covered pixel run. Every sub-pixel sample
 * is a binary inside/outside test against the union of all segments and boxes, so overlapping
 * strokes and round-cap joins can never stack alpha: interior pixels are fully opaque and only the
 * outermost physical pixel of a shape carries partial coverage. Masks are cached per glyph and
 * physical size; vertices are snapped so the draw matrix translation lands on exact physical pixel
 * boundaries at any integer GUI scale. Every glyph is our own geometry authored on a 10×10 grid:
 * no font glyphs, no emoji, no borrowed icon sheets, no new resources or dependencies.
 * 工作台界面的小型矢量图标：CPU 按物理像素栅格化为覆盖 mask，每个被覆盖像素段只发射一个原生 GUI quad。
 * 所有亚像素采样都是对线段/方块并集的二值内外测试——重叠笔画与圆端点转角绝不叠加 alpha：内部像素
 * 全不透明，仅形状最外一物理像素带部分覆盖。mask 按字形与物理尺寸缓存；顶点吸附到物理像素边界，
 * 任意整数 GUI 缩放都对齐。所有字形都是我们在 10×10 网格上自绘的几何——不使用字体字形、emoji、
 * 外来图标素材，也不新增任何资源或依赖。
 */
public final class MapEditIcons {
    /** The glyph inventory. Grid coordinates are 0..10 inside the drawn square. / 图标清单。 */
    public enum Icon {
        SAVE, PUBLISH, MORE, CLOSE, EYE, EYE_OFF, PLAY, EXIT, FOLDER, CLOCK, MAP, ROOM, PIN, AREA, CUBE, STATS, CHECK,
        TASKS, ROLES, WEATHER, LOOP
    }

    private record Line(float x1, float y1, float x2, float y2) { }
    private record Box(float x, float y, float w, float h) { }

    private static final Map<Icon, List<Line>> LINES = new EnumMap<>(Icon.class);
    private static final Map<Icon, List<Box>> BOXES = new EnumMap<>(Icon.class);

    static {
        // Floppy: notched outline plus the shutter rectangle. / 保存：带斜角的盘片轮廓与金属滑盖。
        glyph(Icon.SAVE)
                .line(2, 1.2f, 6.8f, 1.2f).line(6.8f, 1.2f, 8.6f, 3).line(8.6f, 3, 8.6f, 8.8f)
                .line(8.6f, 8.8f, 1.4f, 8.8f).line(1.4f, 8.8f, 1.4f, 1.2f).line(1.4f, 1.2f, 2, 1.2f)
                .line(3.2f, 1.2f, 3.2f, 4).line(3.2f, 4, 6.6f, 4).line(6.6f, 4, 6.6f, 1.2f)
                .done();
        // Publish: a tray with an upward arrow leaving it. / 发布：向上离开托盘的箭头。
        glyph(Icon.PUBLISH)
                .line(1, 6.6f, 1, 8.8f).line(1, 8.8f, 9, 8.8f).line(9, 8.8f, 9, 6.6f)
                .line(5, 6.4f, 5, 1.6f).line(2.8f, 3.8f, 5, 1.6f).line(7.2f, 3.8f, 5, 1.6f)
                .done();
        // Overflow menu: three dots. / 更多：三点。
        glyph(Icon.MORE).box(1.6f, 4.3f, 1.5f, 1.5f).box(4.25f, 4.3f, 1.5f, 1.5f).box(6.9f, 4.3f, 1.5f, 1.5f).done();
        // Close: a plain cross. / 关闭：叉。
        glyph(Icon.CLOSE).line(2.6f, 2.6f, 7.4f, 7.4f).line(7.4f, 2.6f, 2.6f, 7.4f).done();
        // Eye: the preview-visible state. / 眼睛：预览可见状态。
        eye(Icon.EYE);
        // Eye with a slash: the fold-tools-away state. / 带斜线的眼睛：收起浮层状态。
        eye(Icon.EYE_OFF).line(2, 8.4f, 8, 1.6f).done();
        // Simulation: a play triangle. / 模拟：播放三角。
        glyph(Icon.PLAY).line(3.2f, 2, 3.2f, 8).line(3.2f, 8, 8, 5).line(8, 5, 3.2f, 2).done();
        // Exit to the lobby: a door with an arrow leaving it. / 回大厅：带出门箭头的门。
        glyph(Icon.EXIT)
                .line(1.4f, 1.4f, 5.6f, 1.4f).line(5.6f, 1.4f, 5.6f, 8.6f).line(5.6f, 8.6f, 1.4f, 8.6f).line(1.4f, 8.6f, 1.4f, 1.4f)
                .line(3.8f, 5, 8.8f, 5).line(6.8f, 3.2f, 8.8f, 5).line(6.8f, 6.8f, 8.8f, 5)
                .done();
        // Folder: the map files. / 文件夹：地图文件。
        glyph(Icon.FOLDER)
                .line(1, 2.4f, 3.8f, 2.4f).line(3.8f, 2.4f, 4.9f, 3.9f).line(4.9f, 3.9f, 9, 3.9f)
                .line(9, 3.9f, 9, 8.2f).line(9, 8.2f, 1, 8.2f).line(1, 8.2f, 1, 2.4f)
                .done();
        // Clock: the version history. / 时钟：版本历史。
        glyph(Icon.CLOCK)
                .line(5, 1.4f, 7.6f, 2.4f).line(7.6f, 2.4f, 8.6f, 5).line(8.6f, 5, 7.6f, 7.6f).line(7.6f, 7.6f, 5, 8.6f)
                .line(5, 8.6f, 2.4f, 7.6f).line(2.4f, 7.6f, 1.4f, 5).line(1.4f, 5, 2.4f, 2.4f).line(2.4f, 2.4f, 5, 1.4f)
                .line(5, 5, 5, 2.9f).line(5, 5, 6.9f, 5.9f)
                .done();
        // Folded map: the map library and map-level rows. / 折图：地图库与地图级行。
        glyph(Icon.MAP)
                .line(1, 2.2f, 9, 2.2f).line(9, 2.2f, 9, 7.8f).line(9, 7.8f, 1, 7.8f).line(1, 7.8f, 1, 2.2f)
                .line(3.9f, 2.2f, 3.4f, 7.8f).line(6.4f, 2.2f, 6.1f, 7.8f)
                .done();
        // House: a room. / 房子：房间。
        glyph(Icon.ROOM)
                .line(2, 4.5f, 5, 1.5f).line(5, 1.5f, 8, 4.5f)
                .line(8, 4.5f, 8, 8.5f).line(8, 8.5f, 2, 8.5f).line(2, 8.5f, 2, 4.5f)
                .done();
        // Pin: a spawn point. / 图钉：落点。
        glyph(Icon.PIN)
                .line(5, 1.6f, 7.7f, 4.3f).line(7.7f, 4.3f, 5, 8.6f).line(5, 8.6f, 2.3f, 4.3f).line(2.3f, 4.3f, 5, 1.6f)
                .box(4.4f, 3.7f, 1.2f, 1.2f)
                .done();
        // Selection area: a square with corner handles. / 选区：带角点的方框。
        glyph(Icon.AREA)
                .line(2.3f, 2.3f, 7.7f, 2.3f).line(7.7f, 2.3f, 7.7f, 7.7f).line(7.7f, 7.7f, 2.3f, 7.7f).line(2.3f, 7.7f, 2.3f, 2.3f)
                .box(1.1f, 1.1f, 1.6f, 1.6f).box(7.3f, 1.1f, 1.6f, 1.6f).box(1.1f, 7.3f, 1.6f, 1.6f).box(7.3f, 7.3f, 1.6f, 1.6f)
                .done();
        // Isometric cube: the fallback block mark. / 等轴立方体：方块回退标记。
        glyph(Icon.CUBE)
                .line(5, 1, 8.6f, 3).line(8.6f, 3, 8.6f, 7).line(8.6f, 7, 5, 9).line(5, 9, 1.4f, 7).line(1.4f, 7, 1.4f, 3).line(1.4f, 3, 5, 1)
                .line(5, 5, 8.6f, 3).line(5, 5, 1.4f, 3).line(5, 5, 5, 9)
                .done();
        // Bars: statistics. / 柱条：统计。
        glyph(Icon.STATS)
                .box(1.4f, 5.6f, 1.9f, 3.2f).box(4.05f, 3.5f, 1.9f, 5.3f).box(6.7f, 1.6f, 1.9f, 7.2f)
                .done();
        // Check: availability toggles. / 对勾：可用性开关。
        glyph(Icon.CHECK).line(1.8f, 5.2f, 4.1f, 7.4f).line(4.1f, 7.4f, 8.3f, 2.6f).done();
        // Checklist: the map's tasks and interactions. / 清单：本图的任务与互动。
        Builder tasks = glyph(Icon.TASKS);
        for (float y : new float[]{2.2f, 5f, 7.8f}) {
            tasks.line(1.2f, y, 2f, y + 0.8f).line(2f, y + 0.8f, 3.4f, y - 0.8f).line(4.8f, y, 8.8f, y);
        }
        tasks.done();
        // Person: roles and traits. / 人像：身份与词条。
        glyph(Icon.ROLES)
                .line(5, 1.4f, 6.4f, 2f).line(6.4f, 2f, 6.8f, 3.2f).line(6.8f, 3.2f, 6.4f, 4.4f).line(6.4f, 4.4f, 5, 5)
                .line(5, 5, 3.6f, 4.4f).line(3.6f, 4.4f, 3.2f, 3.2f).line(3.2f, 3.2f, 3.6f, 2f).line(3.6f, 2f, 5, 1.4f)
                .line(1.6f, 8.8f, 2.2f, 6.9f).line(2.2f, 6.9f, 3.6f, 6.1f).line(3.6f, 6.1f, 6.4f, 6.1f)
                .line(6.4f, 6.1f, 7.8f, 6.9f).line(7.8f, 6.9f, 8.4f, 8.8f)
                .done();
        // Cloud: weather and atmosphere. / 云：天气与氛围。
        glyph(Icon.WEATHER)
                .line(2.2f, 7.6f, 7.8f, 7.6f).line(7.8f, 7.6f, 8.9f, 6.6f).line(8.9f, 6.6f, 8.7f, 5.2f).line(8.7f, 5.2f, 7.4f, 4.6f)
                .line(7.4f, 4.6f, 6.6f, 3f).line(6.6f, 3f, 5, 2.4f).line(5, 2.4f, 3.6f, 3f).line(3.6f, 3f, 3f, 4.3f)
                .line(3f, 4.3f, 1.6f, 4.9f).line(1.6f, 4.9f, 1.1f, 6.3f).line(1.1f, 6.3f, 2.2f, 7.6f)
                .done();
        // Repeat arrows: the looping scenery. / 循环箭头：循环外景。
        glyph(Icon.LOOP)
                .line(1.6f, 5.6f, 1.6f, 3.2f).line(1.6f, 3.2f, 8.2f, 3.2f).line(6.8f, 1.8f, 8.2f, 3.2f).line(6.8f, 4.6f, 8.2f, 3.2f)
                .line(8.4f, 4.4f, 8.4f, 6.8f).line(8.4f, 6.8f, 1.8f, 6.8f).line(3.2f, 5.4f, 1.8f, 6.8f).line(3.2f, 8.2f, 1.8f, 6.8f)
                .done();
    }

    private MapEditIcons() { }

    private static Builder glyph(Icon icon) { return new Builder(icon); }

    private static Builder eye(Icon icon) {
        return glyph(icon)
                .line(1, 5, 3.4f, 2.9f).line(3.4f, 2.9f, 6.6f, 2.9f).line(6.6f, 2.9f, 9, 5)
                .line(1, 5, 3.4f, 7.1f).line(3.4f, 7.1f, 6.6f, 7.1f).line(6.6f, 7.1f, 9, 5)
                .box(4.35f, 4.35f, 1.3f, 1.3f);
    }

    private static final class Builder {
        private final Icon icon;
        Builder(Icon icon) { this.icon = icon; }
        Builder line(float x1, float y1, float x2, float y2) {
            LINES.computeIfAbsent(icon, key -> new ArrayList<>()).add(new Line(x1, y1, x2, y2));
            return this;
        }
        Builder box(float x, float y, float w, float h) {
            BOXES.computeIfAbsent(icon, key -> new ArrayList<>()).add(new Box(x, y, w, h));
            return this;
        }
        void done() { }
    }

    // Coverage-mask pipeline. / 覆盖 mask 管线。
    private static final int SUBSAMPLES = 8; // 8×8 area samples per physical pixel. / 每物理像素 8×8 面积采样。
    private static final int CACHE_LIMIT = 96; // Bounded regardless of sizes/rotations seen. / 有界缓存。
    private static final int CACHEABLE_PIXELS = 64; // Huge one-off sizes rasterize uncached. / 超大一次性尺寸不缓存。
    private static final int SMALL_ICON_PIXELS = 12; // Below this EYE_OFF drops its pupil. / 小于此尺寸省略瞳孔。
    private static final int ROTATION_STEPS = 24; // Chevron cache quantization over 90°. / 箭头旋转缓存量化。
    private static final int CHEVRON_KIND = Icon.values().length;
    private static final Map<Long, byte[]> MASKS = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, byte[]> eldest) { return size() > CACHE_LIMIT; }
    };

    /** Build common masks during client startup, before first-hover/menu frames. / 客户端启动时预建常用mask，避免首次hover或菜单帧承担栅格化。 */
    public static void warmup(double density) {
        float thickness = physicalThickness(density);
        for (Icon icon : Icon.values()) {
            maskFor(icon, Math.max(1, (int) Math.round(9 * density)), thickness);
            maskFor(icon, Math.max(1, (int) Math.round(10 * density)), thickness);
        }
        int chevronSize = Math.max(1, (int) Math.round(10 * density));
        chevronMask(chevronSize, thickness, 0);
        chevronMask(chevronSize, thickness, 1);
    }
    /**
     * Draws {@code icon} inside the square at {@code (x, y)} of {@code size} logical pixels.
     * / 在 (x, y) 的 size 见方内绘制图标。
     */
    public static void draw(DrawContext context, Icon icon, float x, float y, float size, int color) {
        if ((color >>> 24) == 0 || size <= 0) return;
        if (!LINES.containsKey(icon) && !BOXES.containsKey(icon)) return;
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        double windowScale = MinecraftClient.getInstance().getWindow().getScaleFactor();
        double effScale = effectiveScale(windowScale, matrix);
        int physSize = Math.max(1, Math.round(size * (float) effScale));
        byte[] mask = maskFor(icon, physSize, physicalThickness(effScale));
        emit(context.getVertexConsumers().getBuffer(RenderLayer.getGui()),
                matrix, mask, physSize, windowScale, x, y, size, color);
        // Flush before the caller changes scissor or shader state, matching DrawContext.fill. /
        // 在调用方改变剪裁或着色状态前提交，与 DrawContext.fill 语义一致。
        MapEditSurface.finishPrimitive(context);
    }

    /**
     * The fold chevron, rotated smoothly between pointing right (collapsed, rotation {@code 0}) and
     * pointing down (expanded, rotation {@code 1}). Rotation stays continuous; the coverage mask is
     * cached at quantized angles far finer than one animation frame, so edge softening spans exactly
     * one physical pixel without snapping. / 折叠箭头：rotation 0 指向右（收起），1 指向下（展开）；
     * 旋转保持连续，mask 按远细于单帧动画步进的角度量化缓存，边缘柔化恰为一物理像素且无跳变。
     */
    public static void drawChevron(DrawContext context, float x, float y, float size, double rotation, int color) {
        if ((color >>> 24) == 0 || size <= 0) return;
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        double windowScale = MinecraftClient.getInstance().getWindow().getScaleFactor();
        double effScale = effectiveScale(windowScale, matrix);
        int physSize = Math.max(1, Math.round(size * (float) effScale));
        byte[] mask = chevronMask(physSize, physicalThickness(effScale), rotation);
        emit(context.getVertexConsumers().getBuffer(RenderLayer.getGui()),
                matrix, mask, physSize, windowScale, x, y, size, color);
        MapEditSurface.finishPrimitive(context);
    }

    /** One logical pixel; single-density optical hint preserves a readable diagonal core. / 一逻辑像素；单密度光学提示保留斜线亮色核心。 */
    private static float physicalThickness(double effScale) { return (float) Math.max(1.25, effScale); }

    /**
     * Physical pixels per logical unit after the whole transform chain: the window's GUI scale
     * multiplied by the matrix's own uniform scale. A ZoomedDrawContext at GUI scale 3 carries a
     * 2/3 matrix scale, so the effective density is 2 — the icon rasterizes at the same physical
     * resolution as plain GUI scale 2 instead of upscaling a blurry 3× mask. / 整条变换链后的
     * 逻辑单位物理像素密度：窗口 GUI 缩放乘矩阵自身的 uniform scale。GUI3 下 ZoomedDrawContext
     * 携带 2/3 矩阵缩放，有效密度为 2——图标按与 GUI2 相同的物理分辨率栅格化，而非放大 3x 模糊 mask。
     */
    private static double effectiveScale(double windowScale, Matrix4f matrix) {
        return windowScale * matrix.m00();
    }

    /** Coverage mask for a static glyph, cached per icon/physical size/thickness. / 静态字形覆盖 mask。 */
    private static byte[] maskFor(Icon icon, int physSize, float thickness) {
        long key = key(icon.ordinal(), physSize, thickness, 0);
        byte[] cached = MASKS.get(key);
        if (cached != null) return cached;
        List<Box> boxes = BOXES.get(icon);
        // At tiny sizes the pupil fuses with the slash into a blob; the slash alone reads as "off".
        // 极小尺寸下瞳孔与斜线糊成一团，省略瞳孔后斜线自身即可表达"关闭"。
        if (icon == Icon.EYE_OFF && physSize <= SMALL_ICON_PIXELS) boxes = null;
        byte[] mask = rasterize(flatten(LINES.get(icon)), flattenBoxes(boxes), physSize, thickness);
        if (physSize <= CACHEABLE_PIXELS) MASKS.put(key, mask);
        return mask;
    }

    /** Coverage mask for the rotating chevron, quantized just below animation-frame granularity. / 旋转箭头 mask。 */
    private static byte[] chevronMask(int physSize, float thickness, double rotation) {
        int quantized = (int) Math.round(rotation * ROTATION_STEPS);
        long key = key(CHEVRON_KIND, physSize, thickness, quantized);
        byte[] cached = MASKS.get(key);
        if (cached != null) return cached;
        double angle = Math.toRadians(quantized * 90.0 / ROTATION_STEPS);
        double cos = Math.cos(angle), sin = Math.sin(angle);
        float[][] strokes = {{3.2f, 2.4f, 6.8f, 5}, {6.8f, 5, 3.2f, 7.6f}};
        float[] segments = new float[8];
        for (int i = 0; i < strokes.length; i++) {
            for (int end = 0; end < 2; end++) {
                double gx = strokes[i][end * 2] - 5, gy = strokes[i][end * 2 + 1] - 5;
                segments[i * 4 + end * 2] = 5 + (float) (gx * cos - gy * sin);
                segments[i * 4 + end * 2 + 1] = 5 + (float) (gx * sin + gy * cos);
            }
        }
        byte[] mask = rasterize(segments, null, physSize, thickness);
        if (physSize <= CACHEABLE_PIXELS) MASKS.put(key, mask);
        return mask;
    }

    private static long key(int kind, int physSize, float thickness, int rotation) {
        return ((long) kind << 48) | ((long) physSize << 32) | ((long) Math.round(thickness * 16) << 16) | (rotation & 0xFFFFL);
    }

    private static float[] flatten(List<Line> lines) {
        if (lines == null) return null;
        float[] out = new float[lines.size() * 4];
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            out[i * 4] = line.x1(); out[i * 4 + 1] = line.y1(); out[i * 4 + 2] = line.x2(); out[i * 4 + 3] = line.y2();
        }
        return out;
    }

    private static float[] flattenBoxes(List<Box> boxes) {
        if (boxes == null) return null;
        float[] out = new float[boxes.size() * 4];
        for (int i = 0; i < boxes.size(); i++) {
            Box box = boxes.get(i);
            out[i * 4] = box.x(); out[i * 4 + 1] = box.y(); out[i * 4 + 2] = box.w(); out[i * 4 + 3] = box.h();
        }
        return out;
    }

    /**
     * Rasterizes the union of grid-space capsule segments and boxes into a physSize² coverage mask
     * (0..255 per physical pixel). Every sample is a single binary test against the whole union, so
     * duplicated or overlapping primitives contribute exactly nothing extra. Segments are capsules:
     * round caps and continuous joins fall out of the distance test itself. Degenerate zero-length
     * segments are skipped. / 把网格空间的胶囊线段与方块并集栅格化为 physSize² 覆盖 mask（每物理像素
     * 0..255）。每个采样都是对整体并集的一次二值测试，重复或重叠图元不会增加任何覆盖。线段为胶囊形，
     * 圆端点与连续转角由距离测试自然形成；零长度退化线段跳过。
     */
    private static byte[] rasterize(float[] segments, float[] boxes, int physSize, float thickness) {
        float unit = physSize / 10f, radius = thickness / 2f, radiusSq = radius * radius;
        // Hint rectangular marks to whole physical pixels, retaining equal dot widths and opaque cores.
        // 矩形标记按物理像素提示：保持同宽圆点/柱条的实心像素，避免小尺寸全部化成灰边。
        if (boxes != null) {
            boxes = boxes.clone();
            for (int i = 0; i < boxes.length; i += 4) {
                if (boxes[i + 2] <= 0 || boxes[i + 3] <= 0) continue;
                float w = Math.max(1, Math.round(boxes[i + 2] * unit));
                float h = Math.max(1, Math.round(boxes[i + 3] * unit));
                boxes[i] = Math.round((boxes[i] + boxes[i + 2] / 2) * unit - w / 2) / unit;
                boxes[i + 1] = Math.round((boxes[i + 1] + boxes[i + 3] / 2) * unit - h / 2) / unit;
                boxes[i + 2] = w / unit; boxes[i + 3] = h / unit;
            }
        }
        byte[] mask = new byte[physSize * physSize];
        for (int py = 0; py < physSize; py++) for (int px = 0; px < physSize; px++) {
            int hits = 0;
            for (int sy = 0; sy < SUBSAMPLES; sy++) for (int sx = 0; sx < SUBSAMPLES; sx++) {
                float x = px + (sx + 0.5f) / SUBSAMPLES, y = py + (sy + 0.5f) / SUBSAMPLES;
                if (covered(segments, boxes, x, y, unit, radius, radiusSq)) hits++;
            }
            mask[py * physSize + px] = (byte) ((hits * 255 + 32) / 64);
        }
        return mask;
    }

    private static boolean covered(float[] segments, float[] boxes, float x, float y, float unit, float radius, float radiusSq) {
        if (segments != null) for (int i = 0; i < segments.length; i += 4) {
            float x1 = segments[i] * unit, y1 = segments[i + 1] * unit;
            float dx = (segments[i + 2] - segments[i]) * unit, dy = (segments[i + 3] - segments[i + 1]) * unit;
            float lengthSq = dx * dx + dy * dy;
            if (lengthSq < 1.0e-8f) continue;
            float t = Math.max(0, Math.min(1, ((x - x1) * dx + (y - y1) * dy) / lengthSq));
            float cx = x1 + t * dx - x, cy = y1 + t * dy - y;
            if (cx * cx + cy * cy <= radiusSq) return true;
        }
        if (boxes != null) for (int i = 0; i < boxes.length; i += 4) {
            if (x >= boxes[i] * unit && x <= (boxes[i] + boxes[i + 2]) * unit
                    && y >= boxes[i + 1] * unit && y <= (boxes[i + 1] + boxes[i + 3]) * unit) return true;
        }
        return false;
    }

    /**
     * Emits the mask as native GUI quads: horizontal runs of equal coverage become a single quad,
     * exactly one quad layer per pixel so nothing can blend twice. When the matrix is a uniform
     * scale plus translation — identity, or the zoomed wrapper's 2/3 scale — vertices are snapped
     * after transformation onto exact screen physical pixels, then inverse-transformed back into
     * local coordinates. Any other matrix shape falls back to uniform logical spacing, keeping
     * correct coverage with unaligned edges. / 把 mask 发射为原生 GUI quad：行内相同覆盖的连续像素
     * 合并为一个 quad，每像素仅一层，绝无重复混合。矩阵为 uniform scale 加平移——单位阵或缩放 wrapper
     * 的 2/3——顶点在变换后吸附到屏幕物理像素，再逆变换回局部坐标。其他矩阵形态退化为均匀逻辑间距，
     * 覆盖仍正确。
     */
    private static void emit(VertexConsumer consumer, Matrix4f matrix, byte[] mask, int physSize,
                             double windowScale, float x, float y, float size, int color) {
        float ox, oy, pitch;
        float m00 = matrix.m00();
        if (m00 > 1.0e-4 && Math.abs(matrix.m11() - m00) < 1.0e-4
                && Math.abs(matrix.m01()) < 1.0e-4 && Math.abs(matrix.m10()) < 1.0e-4) {
            // Aligned path: physical screen = (logical·m00 + translation)·windowScale. / 对齐路径：屏幕物理=（逻辑×m00+平移）×窗口缩放。
            double eff = windowScale * m00, tx = matrix.m30(), ty = matrix.m31();
            ox = (float) ((Math.round((x * m00 + tx) * windowScale) / windowScale - tx) / m00);
            oy = (float) ((Math.round((y * m00 + ty) * windowScale) / windowScale - ty) / m00);
            pitch = (float) (1.0 / eff);
        } else {
            ox = x; oy = y; pitch = size / physSize;
        }
        int baseAlpha = color >>> 24, rgb = color & 0xFFFFFF;
        for (int row = 0; row < physSize; row++) {
            int col = 0;
            while (col < physSize) {
                int coverage = mask[row * physSize + col] & 0xFF, end = col + 1;
                while (end < physSize && (mask[row * physSize + end] & 0xFF) == coverage) end++;
                if (coverage > 0) {
                    int alpha = (baseAlpha * coverage + 127) / 255;
                    if (alpha > 0) quad(consumer, matrix, ox + col * pitch, oy + row * pitch,
                            ox + end * pitch, oy + (row + 1) * pitch, (alpha << 24) | rgb);
                }
                col = end;
            }
        }
    }

    /** Four vertices in the same winding as the GUI fill quads. / 与 GUI 填充同绕序的四顶点。 */
    private static void quad(VertexConsumer consumer, Matrix4f matrix, float x1, float y1, float x2, float y2, int color) {
        consumer.vertex(matrix, x1, y1, 0).color(color);
        consumer.vertex(matrix, x1, y2, 0).color(color);
        consumer.vertex(matrix, x2, y2, 0).color(color);
        consumer.vertex(matrix, x2, y1, 0).color(color);
    }
}
