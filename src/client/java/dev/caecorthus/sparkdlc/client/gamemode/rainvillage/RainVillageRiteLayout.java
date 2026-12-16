package dev.caecorthus.sparkdlc.client.gamemode.rainvillage;

import net.minecraft.util.math.MathHelper;

/**
 * Where and how strongly the objectives of a Rain-Prayer Village round are drawn, as pure numbers: the keepsake row at
 * the top right ({@link RainVillageRiteHud}, GUI pixels) and the markers in the world ({@link RainVillageRiteMarkers}).
 * 祈雨村对局的目标画在哪里、画得多醒目，均为纯数值：右上角的信物行（{@link RainVillageRiteHud}，GUI 像素）与世界中的标记
 * （{@link RainVillageRiteMarkers}）。
 */
final class RainVillageRiteLayout {
    // ---- Keepsake row / 信物行 ----

    /** Side of an icon: the 32x32 art stays crisp at the even GUI scales. / 图标边长：32x32 的图在偶数 GUI 缩放下保持清晰。 */
    static final int ICON = 16;
    private static final int ICON_PITCH = 17;
    /** Side of the gold mark on an offered keepsake, in the icon's lower right corner. / 已供奉信物上金色标记的边长，位于图标右下角。 */
    static final int OFFERED_MARK = 8;
    private static final int COUNT_GAP = 4;
    /** Right edge shared with Wathe's money and the mana row above. / 与上方 Wathe 金币及魔力行相同的右边距。 */
    private static final int RIGHT_PADDING = 12;
    private static final int ROW_GAP = 5;
    /**
     * How far right of the centre the task compass reaches at most: half its width ({@code TaskNavigationHud}: 120 at
     * its 1.25 scale) and the little it moves right beside the top-left corner.
     * 任务罗盘向中线右侧最多伸出的距离：其宽度的一半（{@code TaskNavigationHud}：120 乘以其 1.25 倍缩放），加上它为避开左上角区块
     * 而右移的一点。
     */
    static final int COMPASS_REACH = 170;

    // ---- Markers / 标记 ----

    /** How far above its point a marker stands, in blocks. / 标记高出其位置的距离（格）。 */
    static final double MARKER_LIFT = 1.2D;
    /** An icon is this many label pixels wide and high, so the label under it starts here. / 图标为这么多标签像素见方，标签从其下方开始。 */
    static final int MARKER_HALF_ICON = 8;
    static final int MARKER_LABEL_Y = MARKER_HALF_ICON + 2;
    /**
     * Farthest distance a marker is drawn at: a farther one is pulled in along the line of sight at the same apparent
     * size, so the far plane never cuts it. / 标记实际绘制的最远距离：更远的标记沿视线拉近、视觉大小不变，不会被远裁剪面截断。
     */
    private static final double MAX_DRAW_DISTANCE = 48.0D;
    /** Size of one label pixel per block of distance: the marker keeps its size on screen. / 每格距离对应的一个标签像素的大小：标记在屏幕上大小不变。 */
    private static final float NEAR_PIXEL = 0.0035F;
    private static final float FAR_PIXEL = 0.0019F;
    private static final float HIGHLIGHT_PIXEL = 0.0042F;
    private static final float FAR_ALPHA = 0.45F;
    /** Between these distances a marker shrinks and fades, in blocks. / 标记在这两个距离之间缩小并变淡（格）。 */
    private static final double NEAR_DISTANCE = 12.0D;
    private static final double FAR_DISTANCE = 80.0D;
    /** Cosines of 10 and 4 degrees off the crosshair: where the label starts to show and where it shows in full. / 偏离准星 10 度与 4 度的余弦：标签开始出现与完全显示之处。 */
    private static final double FOCUS_FROM = 0.9848D;
    private static final double FOCUS_FULL = 0.9976D;

    private static final double PULSE_MS = 1200.0D;

    private RainVillageRiteLayout() {
    }

    /** Left edge of a row of {@code relics} icons and a count {@code countWidth} wide. / 由 {@code relics} 个图标与宽 {@code countWidth} 的计数组成的一行的左边缘。 */
    static int rowLeft(int screenWidth, int relics, int countWidth) {
        return countX(screenWidth, countWidth) - COUNT_GAP - relics * ICON_PITCH;
    }

    static int iconX(int rowLeft, int index) {
        return rowLeft + index * ICON_PITCH;
    }

    static int countX(int screenWidth, int countWidth) {
        return screenWidth - RIGHT_PADDING - countWidth;
    }

    /** Top of the row under what is stacked in the corner already. / 该行的顶部：位于角落已有各行的下方。 */
    static int rowTop(int columnBottom) {
        return columnBottom + ROW_GAP;
    }

    /**
     * The row's top under a top-centre element that reaches down to {@code bottom} (0 = not shown) and right to
     * {@code right}; unchanged where the two fit side by side.
     * 该行避开顶部正中元素后的顶部：该元素向下到达 {@code bottom}（0 表示未显示）、向右到达 {@code right}；两者并排放得下时不变。
     */
    static int under(int rowTop, int rowLeft, int bottom, int right) {
        return bottom <= 0 || rowLeft >= right + ROW_GAP ? rowTop : Math.max(rowTop, bottom + ROW_GAP);
    }

    /** 0..1 and back in {@value #PULSE_MS} ms. / 在 {@value #PULSE_MS} 毫秒内 0..1 往返一次。 */
    static float pulse(long millis) {
        return 0.5F + 0.5F * (float) Math.sin(millis % (long) PULSE_MS / PULSE_MS * Math.PI * 2.0D);
    }

    /** How directly the viewer looks at a marker, 0..1, from the cosine of the angle between the two. / 观看者有多正对标记，0..1，取自两者夹角的余弦。 */
    static float focus(double cosine) {
        return smooth((cosine - FOCUS_FROM) / (FOCUS_FULL - FOCUS_FROM));
    }

    /** The factor that pulls a marker in to the distance it is drawn at. / 把标记拉近到其绘制距离的系数。 */
    static double pull(double distance) {
        return Math.min(1.0D, MAX_DRAW_DISTANCE / distance);
    }

    /** Size in blocks of one label pixel of a marker drawn at {@code distance * pull(distance)}. / 在 {@code distance * pull(distance)} 处绘制的标记，其一个标签像素的大小（格）。 */
    static float markerScale(double distance, float focus, boolean highlighted, float pulse) {
        float pixel = highlighted ? HIGHLIGHT_PIXEL * (1.0F + 0.15F * pulse)
                : MathHelper.lerp(Math.max(focus, nearness(distance)), FAR_PIXEL, NEAR_PIXEL);
        return (float) (pixel * distance * pull(distance));
    }

    static float markerAlpha(double distance, float focus, boolean highlighted) {
        return highlighted ? 1.0F : MathHelper.lerp(Math.max(focus, nearness(distance)), FAR_ALPHA, 1.0F);
    }

    /** 1 up to {@link #NEAR_DISTANCE}, 0 from {@link #FAR_DISTANCE} on. / {@link #NEAR_DISTANCE} 以内为 1，{@link #FAR_DISTANCE} 以外为 0。 */
    private static float nearness(double distance) {
        return 1.0F - smooth((distance - NEAR_DISTANCE) / (FAR_DISTANCE - NEAR_DISTANCE));
    }

    private static float smooth(double t) {
        double clamped = MathHelper.clamp(t, 0.0D, 1.0D);
        return (float) (clamped * clamped * (3.0D - 2.0D * clamped));
    }
}
