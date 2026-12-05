package dev.caecorthus.sparkdlc.client.item.m1903a4;

import java.util.List;

/**
 * Pure geometry of the M1903A4 reticle (no rendering state, no Minecraft types). It copies the telescope the real
 * rifle was issued with, the M73B1 (the Weaver 330C): a plain fine crosshair, two thin wires that cross at the centre
 * and run from rim to rim, with no dot, no posts and no range marks. The real M73B1 was a fixed 2.5x scope; the 1x-4x
 * range on the wheel is the owner's choice (2026-12-05), which is why the scope opens at 2.5x every round
 * ({@code M1903A4Rules.ZOOM_ROUND_START_MAGNIFICATION}). A wire reticle does not grow with the picture, so nothing
 * here depends on the magnification: the wires keep one thickness at every zoom.
 * <p>
 * Everything is in framebuffer (device) pixels, y down, half-open rectangles. The wire is
 * {@link #wirePixels} thick: one device pixel up to about 1620p, then {@code round(H / 1080)}, so it stays as thin as
 * a screen can show and never fattens with the GUI scale. The lens centre is a whole pixel boundary on an even
 * framebuffer and a pixel centre on an odd one; {@link #wireStart} puts the wire on whole pixels either way (exactly
 * centred when thickness and size have the same parity, else on the pixel right of / below the boundary, as vanilla's
 * crosshair does), so it is never blurred across two pixels. Each stroke is flanked by a faint light line
 * ({@link #HALO_COLOR}, the AXMC reticle's halo) so the black wire stays readable on a dark picture; no pixel is listed
 * twice, so the translucent colours never stack into a centre dot.
 * M1903A4 分划的纯几何（无渲染状态，不含 Minecraft 类型）。它照搬现实中该步枪配发的瞄准镜 M73B1（即 Weaver 330C）：朴素的
 * 细十字线，两根细丝在中心相交并从镜框一侧贯穿到另一侧，没有中心点、没有粗柱、没有测距刻度。现实中的 M73B1 是固定 2.5 倍
 * 瞄准镜；滚轮上的 1-4 倍范围是所有者的选择（2026-12-05），所以每局开镜为 2.5 倍
 * （{@code M1903A4Rules.ZOOM_ROUND_START_MAGNIFICATION}）。金属丝分划不随画面放大，因此这里的一切都与倍率无关：任何倍率下
 * 细丝粗细不变。
 * <p>
 * 所有数值均为帧缓冲（设备）像素，y 轴向下，矩形为半开区间。细丝粗 {@link #wirePixels}：约 1620p 以下为 1 个设备像素，之后为
 * {@code round(H / 1080)}，因此始终是屏幕能显示的最细线，且不会随 GUI 缩放变粗。帧缓冲尺寸为偶数时镜片中心是像素边界，为
 * 奇数时是像素中心；{@link #wireStart} 在两种情况下都把细丝放在整像素上（粗细与尺寸奇偶相同时精确居中，否则落在边界右侧 /
 * 下方的像素上，与原版准星一致），因此绝不会模糊成两个像素。每条线两侧各有一条微弱的浅色线（{@link #HALO_COLOR}，即 AXMC
 * 分划的光晕），让黑色细丝在暗画面上仍可辨认；没有像素被列出两次，因此半透明颜色不会在中心叠成一个点。
 */
public final class M1903A4ReticleGeometry {
    /** The wire: near-black {@code #101010} at 93 %, the AXMC's etched colour. / 细丝：近黑色，93% 不透明，与 AXMC 蚀刻色相同。 */
    public static final int WIRE_COLOR = 0xED101010;
    /** The flanking light line: {@code #ECE8DC} at 20 %. / 两侧的浅色线：{@code #ECE8DC}，20% 不透明。 */
    public static final int HALO_COLOR = 0x33ECE8DC;
    /** Framebuffer height at which the wire is one pixel thick. / 细丝为 1 像素粗时的帧缓冲高度。 */
    public static final double REFERENCE_HEIGHT_PX = 1080.0;
    /** Below this lens radius nothing is drawn. / 镜片半径小于该值时不绘制。 */
    public static final int MIN_LENS_RADIUS_PX = 4;

    private M1903A4ReticleGeometry() {
    }

    /**
     * Wire thickness in device pixels for a framebuffer {@code framebufferHeightPx} tall: {@code round(H / 1080)}, at
     * least 1 (so 1 px at 720p, 1080p and 1440p, 2 px at 4K). It does not take the magnification or the GUI scale.
     * 帧缓冲高为 {@code framebufferHeightPx} 时细丝的设备像素粗细：{@code round(H / 1080)}，至少为 1（720p、1080p、1440p 为
     * 1 像素，4K 为 2 像素）。与倍率和 GUI 缩放无关。
     */
    public static int wirePixels(double framebufferHeightPx) {
        if (!Double.isFinite(framebufferHeightPx)) {
            return 1;
        }
        return Math.max(1, (int) Math.round(framebufferHeightPx / REFERENCE_HEIGHT_PX));
    }

    /**
     * {@code centrePx} snapped to the nearest half pixel. The true lens centre is half the framebuffer size, so it is
     * always a multiple of 0.5; this removes the float error of the GUI-scale round trip before the wire is placed.
     * 把 {@code centrePx} 取整到最近的半像素。真实镜片中心是帧缓冲尺寸的一半，因此总是 0.5 的倍数；在放置细丝之前以此消除
     * GUI 缩放往返带来的浮点误差。
     */
    public static double snapCentre(double centrePx) {
        return Math.round(centrePx * 2.0) / 2.0;
    }

    /**
     * First pixel of a wire {@code thickness} px thick centred on {@code centrePx}: {@code floor(centre - t / 2 + 0.5)}.
     * A 1-px wire on an even framebuffer takes the pixel right of (below) the centre boundary; on an odd one, the
     * centre pixel itself.
     * 以 {@code centrePx} 为中心、粗 {@code thickness} 像素的细丝的第一个像素：{@code floor(centre - t / 2 + 0.5)}。帧缓冲为偶数
     * 尺寸时 1 像素细丝取中心边界右侧（下方）的像素；为奇数尺寸时取中心像素本身。
     */
    public static int wireStart(double centrePx, int thickness) {
        return (int) Math.floor(centrePx - thickness / 2.0 + 0.5);
    }

    /**
     * The whole reticle for one frame, in absolute framebuffer pixels. The arms reach {@code floor(lensRadiusPx)}
     * pixels out from the crossing on every side, that is from rim to rim. An unusable centre, radius or height, or a
     * lens under {@link #MIN_LENS_RADIUS_PX}, yields {@link Layout#EMPTY}.
     * 一帧的完整分划，使用帧缓冲绝对像素。四条臂自交点向每一侧伸出 {@code floor(lensRadiusPx)} 像素，即从镜框到镜框。中心、
     * 半径或高度不可用，或镜片小于 {@link #MIN_LENS_RADIUS_PX} 时返回 {@link Layout#EMPTY}。
     *
     * @param centreXPx           lens centre x, framebuffer px / 镜片中心 x（帧缓冲像素）
     * @param centreYPx           lens centre y, framebuffer px / 镜片中心 y（帧缓冲像素）
     * @param lensRadiusPx        lens radius, framebuffer px / 镜片半径（帧缓冲像素）
     * @param framebufferHeightPx framebuffer height, for {@link #wirePixels} / 帧缓冲高度，用于 {@link #wirePixels}
     */
    public static Layout layout(double centreXPx, double centreYPx, double lensRadiusPx, double framebufferHeightPx) {
        if (!Double.isFinite(centreXPx) || !Double.isFinite(centreYPx) || !Double.isFinite(lensRadiusPx)
                || !Double.isFinite(framebufferHeightPx) || !(framebufferHeightPx > 0.0)
                || lensRadiusPx >= Integer.MAX_VALUE / 4.0) {
            return Layout.EMPTY;
        }
        int reach = (int) Math.floor(lensRadiusPx);
        if (reach < MIN_LENS_RADIUS_PX) {
            return Layout.EMPTY;
        }
        int t = wirePixels(framebufferHeightPx);
        // Column of the vertical wire and row of the horizontal one. / 竖丝所在的列与横丝所在的行。
        int vx = wireStart(snapCentre(centreXPx), t);
        int hy = wireStart(snapCentre(centreYPx), t);
        int left = vx - reach;
        int right = vx + t + reach;
        int top = hy - reach;
        int bottom = hy + t + reach;

        // The horizontal wire is whole; the vertical one is two arms that stop at it, so the crossing is drawn once.
        // 横丝是完整的一条；竖丝是止于横丝的上下两段，因此交点只画一次。
        List<Rect> wires = List.of(
                new Rect(left, hy, right, hy + t),
                new Rect(vx, top, vx + t, hy),
                new Rect(vx, hy + t, vx + t, bottom));

        // One light line of the wire's own thickness along each side of each arm: per quadrant, the strip beside the
        // horizontal wire (it owns the corner block) and the strip beside the vertical arm.
        // 每条臂的每一侧各有一条与细丝同粗的浅色线：每个象限包括横丝旁的一条（含拐角块）与竖丝旁的一条。
        int h = t;
        List<Rect> halo = List.of(
                new Rect(left, hy - h, vx, hy),
                new Rect(vx - h, top, vx, hy - h),
                new Rect(vx + t, hy - h, right, hy),
                new Rect(vx + t, top, vx + t + h, hy - h),
                new Rect(left, hy + t, vx, hy + t + h),
                new Rect(vx - h, hy + t + h, vx, bottom),
                new Rect(vx + t, hy + t, right, hy + t + h),
                new Rect(vx + t, hy + t + h, vx + t + h, bottom));
        return new Layout(t, wires, halo);
    }

    /** Filled rectangle [x0, x1) x [y0, y1), framebuffer px. / 填充矩形 [x0, x1) x [y0, y1)，帧缓冲像素。 */
    public record Rect(int x0, int y0, int x1, int y1) {
    }

    /**
     * Draw lists: the renderer fills {@code halo} in {@link #HALO_COLOR}, then {@code wires} in {@link #WIRE_COLOR}.
     * No two rectangles of the two lists share a pixel.
     * 绘制列表：渲染器先以 {@link #HALO_COLOR} 填充 {@code halo}，再以 {@link #WIRE_COLOR} 填充 {@code wires}。两个列表中的
     * 任意两个矩形都不共用像素。
     *
     * @param wirePixels wire thickness, device px / 细丝粗细（设备像素）
     */
    public record Layout(int wirePixels, List<Rect> wires, List<Rect> halo) {
        public static final Layout EMPTY = new Layout(0, List.of(), List.of());
    }
}
