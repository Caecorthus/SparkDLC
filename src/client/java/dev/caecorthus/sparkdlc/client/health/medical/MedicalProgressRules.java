package dev.caecorthus.sparkdlc.client.health.medical;

import dev.caecorthus.sparkdlc.client.health.BodyPortraitRules;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure geometry and timing of the progress drawn on a body figure part while an inventory medical use runs
 * ({@link InventoryMedicalUse}): a 1 px ring around the part, in the place of the hover outline, that fills clockwise
 * from the top-left corner as a timed use goes on, and a pulse for a medkit, which has no end. No Minecraft type, no
 * state.
 * 背包医疗使用进行中（{@link InventoryMedicalUse}）时身体示意图部位上进度绘制的纯几何与计时：部位外一圈 1 像素的环（位于悬停轮廓
 * 的位置），计时使用进行时从左上角顺时针填满；急救包没有终点，改为脉动。不含 Minecraft 类型、无状态。
 */
public final class MedicalProgressRules {
    /** Ticks of one medkit pulse (one treatment step). / 急救包一次脉动的刻数（即一步治疗）。 */
    public static final int PULSE_TICKS = 20;
    /** Lowest and highest alpha of the pulse. / 脉动的最低与最高不透明度。 */
    public static final int PULSE_MIN_ALPHA = 0x50, PULSE_MAX_ALPHA = 0xFF;

    private MedicalProgressRules() {
    }

    /**
     * The fraction of a timed use done after {@code elapsedTicks} (partial ticks included) of {@code useTicks}, in
     * 0..1; 1 for a use time of 0 or less.
     * 经过 {@code elapsedTicks}（含不足一刻的部分）后，{@code useTicks} 的计时使用完成的比例，取 0..1；使用时间不为正时为 1。
     */
    public static float fraction(float elapsedTicks, int useTicks) {
        if (useTicks <= 0) {
            return 1.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, elapsedTicks / useTicks));
    }

    /**
     * The pulse's alpha after {@code elapsedTicks}: a cosine from {@link #PULSE_MAX_ALPHA} at each step down to
     * {@link #PULSE_MIN_ALPHA} half a step later.
     * 经过 {@code elapsedTicks} 后脉动的不透明度：余弦曲线，每一步时为 {@link #PULSE_MAX_ALPHA}，半步后降到
     * {@link #PULSE_MIN_ALPHA}。
     */
    public static int pulseAlpha(float elapsedTicks) {
        double phase = (elapsedTicks % PULSE_TICKS) / PULSE_TICKS;
        double wave = 0.5 + 0.5 * Math.cos(phase * 2.0 * Math.PI);
        return (int) Math.round(PULSE_MIN_ALPHA + (PULSE_MAX_ALPHA - PULSE_MIN_ALPHA) * wave);
    }

    /** Pixels in the 1 px ring around a {@code width} x {@code height} box. / 环绕该尺寸方框的 1 像素环的像素数。 */
    public static int ringLength(int width, int height) {
        if (width <= 0 || height <= 0) {
            return 0;
        }
        int outerWidth = width + 2;
        int outerHeight = height + 2;
        return 2 * outerWidth + 2 * outerHeight - 4;
    }

    /**
     * The rectangles (GUI pixels) of the first {@code fraction} of the 1 px ring around the box at ({@code x},
     * {@code y}) of {@code width} x {@code height}: the ring sits one pixel outside the box, where the hover outline
     * is, and fills clockwise from its top-left corner (top edge, right edge, bottom edge, left edge). At most four
     * rectangles; none for a fraction of 0 or an empty box.
     * 环绕 ({@code x}, {@code y}) 处 {@code width} x {@code height} 方框的 1 像素环中前 {@code fraction} 部分的矩形（GUI 像素）：
     * 环位于方框外一像素（即悬停轮廓的位置），从左上角顺时针填充（上边、右边、下边、左边）。至多四个矩形；比例为 0 或方框为空时没有。
     */
    public static List<BodyPortraitRules.Area> ring(int x, int y, int width, int height, float fraction) {
        int length = ringLength(width, height);
        int lit = Math.round(Math.max(0.0F, Math.min(1.0F, fraction)) * length);
        List<BodyPortraitRules.Area> pieces = new ArrayList<>(4);
        if (lit <= 0) {
            return pieces;
        }
        int left = x - 1;
        int top = y - 1;
        int right = x + width;
        int bottom = y + height;
        int outerWidth = width + 2;
        int outerHeight = height + 2;
        // Top edge, left to right, corners included. / 上边，从左到右，含两角。
        int run = Math.min(lit, outerWidth);
        pieces.add(new BodyPortraitRules.Area(left, top, run, 1));
        lit -= run;
        // Right edge, top to bottom, below the top-right corner. / 右边，从上到下，位于右上角之下。
        run = Math.min(lit, outerHeight - 1);
        if (run > 0) {
            pieces.add(new BodyPortraitRules.Area(right, top + 1, 1, run));
            lit -= run;
        }
        // Bottom edge, right to left, left of the bottom-right corner. / 下边，从右到左，位于右下角左侧。
        run = Math.min(lit, outerWidth - 1);
        if (run > 0) {
            pieces.add(new BodyPortraitRules.Area(right - run, bottom, run, 1));
            lit -= run;
        }
        // Left edge, bottom to top, between the two left corners. / 左边，从下到上，位于左侧两角之间。
        run = Math.min(lit, outerHeight - 2);
        if (run > 0) {
            pieces.add(new BodyPortraitRules.Area(left, bottom - run, 1, run));
        }
        return pieces;
    }
}
