/*
 * Derived from StarRailExpress DecreeClient (renderHud, cameraPressure, tick) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostHudRules;
import dev.caecorthus.sparkdlc.util.TickTime;

/**
 * Pure presentation rules of what a decree looks like to someone inside its domain, with StarRailExpress's numbers:
 * the top-centre banners ("此地已被禁止…行为", typed two characters a tick, with the seconds left under it, fading in
 * and out, stacked in rows and then columns), and the moment of the cast (a white-gold wash over the screen and a
 * short tremble of the camera).
 * 身处领域内的人所看到的律令的纯展示规则，数值沿用 StarRailExpress：顶部正中的横幅（“此地已被禁止……行为”，每刻打出两个字，下方是剩余
 * 秒数，淡入淡出，先按行再按列堆叠），以及施放的一瞬间（覆盖全屏的白金色曝光与镜头的短促震颤）。
 */
public final class DecreeBannerRules {
    public static final String PROHIBITED_KEY = "hud.sparkdlc.decree_mage.prohibited";
    public static final String REMAINING_KEY = "hud.sparkdlc.decree_mage.remaining";

    /** Top of the first banner's text when nothing stands above it. / 上方没有内容时第一条横幅文字的顶部。 */
    public static final int REST_TOP = 20;
    public static final int ROW_PITCH = 26;
    public static final int MAX_CELL_WIDTH = 400;
    public static final int SIDE_MARGIN = 8;
    /** The glow starts this far above the text and ends this far below its top. / 光晕自文字上方这么远开始，到文字顶部下方这么远结束。 */
    public static final int GLOW_ABOVE = 3;
    public static final int GLOW_BELOW = 21;
    public static final int RULE_OFFSET = 18;
    public static final int TIME_OFFSET = 10;
    public static final int TEXT_PADDING = 8;
    public static final int REVEAL_PER_TICK = 2;
    public static final float FADE_IN_PER_TICK = 0.12F;
    public static final float FADE_OUT_PER_TICK = 0.08F;
    /** Below this alpha (0..255) the text is not drawn at all. / 低于此透明度（0..255）时完全不绘制文字。 */
    public static final int MIN_TEXT_ALPHA = 5;

    public static final int TEXT_RGB = 0xFFF8E7;
    public static final int TIME_RGB = 0xE3C77B;
    public static final int GLOW_RGB = 0xFFE3A0;
    public static final int RULE_RGB = 0xEBCB77;

    /** The cast's white-gold wash: 0.65 s, alpha 42 falling to 0 by a square. / 施放时的白金色曝光：0.65 秒，透明度自 42 按平方降到 0。 */
    public static final double FLASH_SECONDS = 0.65D;
    public static final int FLASH_ALPHA = 42;
    public static final int FLASH_RGB = 0xFFF2CC;
    /** The camera's tremble: 0.45 s, at most 2.2 cm. / 镜头震颤：0.45 秒，至多 2.2 厘米。 */
    public static final double PRESSURE_SECONDS = 0.45D;
    public static final double PRESSURE_BLOCKS = 0.022D;

    private DecreeBannerRules() {
    }

    /** Characters (code points) of the line shown at that age in ticks. / 在该年龄（刻）时显示的字符（码点）数。 */
    public static int revealCount(int ageTicks, int codePoints) {
        return Math.min(Math.max(0, codePoints), Math.max(0, ageTicks) * REVEAL_PER_TICK);
    }

    /** One tick of fading: in while the domain is around the player, out once it is not. / 一刻的淡入淡出：领域仍在玩家周围时淡入，否则淡出。 */
    public static float fade(float opacity, boolean present) {
        float next = opacity + (present ? FADE_IN_PER_TICK : -FADE_OUT_PER_TICK);
        return Math.max(0.0F, Math.min(1.0F, next));
    }

    /**
     * Top of the first banner's text: {@link #REST_TOP}, or under whatever reaches {@code reachAbove} at the top
     * centre (the task compass, the Sack Ghost's realm timer), glow included.
     * 第一条横幅文字的顶部：{@link #REST_TOP}；顶部正中有内容到达 {@code reachAbove} 时（任务罗盘、布袋鬼里世界倒计时）排在其下，
     * 含光晕。
     */
    public static int top(int reachAbove) {
        return SackGhostHudRules.under(REST_TOP - GLOW_ABOVE, reachAbove) + GLOW_ABOVE;
    }

    /** Banners per column: what fits above the middle of the screen, at least one. / 每列的横幅数：屏幕中线以上能放下的数量，至少一条。 */
    public static int rows(int scaledHeight, int top) {
        return Math.max(1, (scaledHeight / 2 - top - 4) / ROW_PITCH);
    }

    public static int columns(int count, int rows) {
        return Math.max(1, (count + rows - 1) / Math.max(1, rows));
    }

    public static int cellWidth(int scaledWidth, int columns) {
        return Math.max(1, Math.min(MAX_CELL_WIDTH, (scaledWidth - SIDE_MARGIN * 2) / Math.max(1, columns)));
    }

    /** Left x of banner {@code index}: columns are centred together, filled top to bottom first. / 第 index 条横幅的左侧 x：各列整体居中，先自上而下填满一列。 */
    public static int cellX(int index, int rows, int columns, int cellWidth, int scaledWidth) {
        return (scaledWidth - cellWidth * columns) / 2 + index / Math.max(1, rows) * cellWidth;
    }

    public static int cellY(int index, int rows, int top) {
        return top + index % Math.max(1, rows) * ROW_PITCH;
    }

    /** Alpha (0..255) of the soft glow behind a banner: 22 ± 5, breathing, times the banner's opacity. / 横幅背后柔光的透明度：22 ± 5 呼吸变化，乘以横幅不透明度。 */
    public static int glowAlpha(float age, float opacity) {
        return clampAlpha((int) ((22.0D + 5.0D * Math.sin(age * 0.12D)) * opacity));
    }

    public static int textAlpha(float opacity) {
        return clampAlpha((int) (255.0F * opacity));
    }

    /** Whole seconds left, rounded up. / 剩余整秒数，向上取整。 */
    public static int seconds(int ticksLeft) {
        return TickTime.ceilSeconds(ticksLeft);
    }

    /** Alpha (0..255) of the cast's wash that many seconds after the cast; 0 when over. / 施放后经过该秒数时曝光的透明度；结束后为 0。 */
    public static int flashAlpha(double elapsedSeconds) {
        if (!(elapsedSeconds >= 0.0D) || elapsedSeconds >= FLASH_SECONDS) {
            return 0;
        }
        return (int) (FLASH_ALPHA * Math.pow(1.0D - elapsedSeconds / FLASH_SECONDS, 2.0D));
    }

    /** How far (blocks) the camera trembles that many seconds after the cast; 0 when over. / 施放后经过该秒数时镜头震颤的幅度（格）；结束后为 0。 */
    public static float cameraPressure(double elapsedSeconds) {
        if (!(elapsedSeconds >= 0.0D) || elapsedSeconds >= PRESSURE_SECONDS) {
            return 0.0F;
        }
        return (float) (PRESSURE_BLOCKS * Math.pow(1.0D - elapsedSeconds / PRESSURE_SECONDS, 2.0D));
    }

    public static int argb(int alpha, int rgb) {
        return clampAlpha(alpha) << 24 | (rgb & 0xFFFFFF);
    }

    private static int clampAlpha(int alpha) {
        return Math.max(0, Math.min(255, alpha));
    }
}
