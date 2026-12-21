package dev.caecorthus.sparkdlc.client.role.civilian.tarotreader;

/**
 * The full card and its cloth ribbon share a centre line, clear of the crosshair even at 240 px.
 * 卡牌与结果带共用水平中线，即使在 240 像素高度下也避开准星。
 */
public final class TarotReadingSlipLayout {
    public static final int CARD_W = 21;
    public static final int CARD_H = 31;
    /**
     * Distance from the screen bottom to the slip's bottom edge; mirrors the private
     * {@code ControlExpertStatusHudRules.ACTION_BAR_CLEARANCE}, so the role HUDs keep one "above the actionbar" band.
     * 屏幕底部到结果条底边的距离；与私有的 {@code ControlExpertStatusHudRules.ACTION_BAR_CLEARANCE} 保持一致，
     * 使职业 HUD 只有一条"动作栏上方"的显示带。
     */
    public static final int ACTION_BAR_CLEARANCE = 76;
    public static final int SCREEN_MARGIN = 6;
    private static final int TEXT_X = CARD_W + 6;
    private static final int TAIL_W = 18;
    private static final int LINE_PITCH = 10;
    public static final long SOLID_MS = 6000L;
    public static final long FADE_MS = 1000L;
    /**
     * Vanilla draws text with alpha below 4 fully opaque (TextRenderer.tweakTransparency), so the slip stops at 4.
     * 原版会把透明度低于 4 的文字按不透明绘制（TextRenderer.tweakTransparency），因此结果条在 4 以下停止绘制。
     */
    public static final int MIN_ALPHA = 4;

    private TarotReadingSlipLayout() {
    }

    /** The widest sentence the slip shows on this screen. 此屏幕上结果条可显示的最宽句子。 */
    public static int textBudget(int screenWidth) {
        return screenWidth - 2 * SCREEN_MARGIN - TEXT_X - TAIL_W;
    }

    /**
     * Width left for the argument after the whole verdict; the argument is ellipsized to it, the verdict never is.
     * 完整结论文字之外留给参数的宽度；只按此宽度截断参数，从不截断结论。
     */
    public static int argumentBudget(int screenWidth, int verdictWidth) {
        return Math.max(0, textBudget(screenWidth) - verdictWidth);
    }

    public static Geometry geometry(int screenWidth, int screenHeight, int textWidth, int lines) {
        int width = TEXT_X + Math.max(0, textWidth) + TAIL_W;
        int x = Math.floorDiv(screenWidth - width, 2);
        int y = screenHeight - ACTION_BAR_CLEARANCE - CARD_H;
        return new Geometry(x, y, width, CARD_H, lines);
    }

    /**
     * Slip alpha {@code elapsedMs} after the reading arrived: solid for {@link #SOLID_MS}, then a linear fade over
     * {@link #FADE_MS}. Zero means "do not draw", including every value under {@link #MIN_ALPHA}.
     * 收到结果 {@code elapsedMs} 毫秒后的透明度：先完全显示 {@link #SOLID_MS}，再在 {@link #FADE_MS} 内线性渐隐。
     * 返回 0 表示不绘制，低于 {@link #MIN_ALPHA} 的值也返回 0。
     */
    public static int alpha(long elapsedMs) {
        long remaining = SOLID_MS + FADE_MS - Math.max(0L, elapsedMs);
        if (remaining >= FADE_MS) {
            return 0xFF;
        }
        int alpha = remaining <= 0L ? 0 : (int) (0xFF * remaining / FADE_MS);
        return alpha < MIN_ALPHA ? 0 : alpha;
    }

    /** Scales a colour's own alpha by {@code alpha} / 255. 按 {@code alpha} / 255 缩放颜色自身的透明度。 */
    public static int withAlpha(int argb, int alpha) {
        return (((argb >>> 24) * alpha / 0xFF) << 24) | (argb & 0xFFFFFF);
    }

    /** Atlas order: back, two faces, narrow back, edge, two narrow faces.
     * 图集依次为牌背、两种正面、侧转牌背、牌边和两种侧转正面。 */
    public static int cardFrame(long elapsedMs, boolean positive) {
        if (elapsedMs < 90L) {
            return 0;
        }
        if (elapsedMs < 155L) {
            return 3;
        }
        if (elapsedMs < 205L) {
            return 4;
        }
        if (elapsedMs < 270L) {
            return positive ? 5 : 6;
        }
        return positive ? 1 : 2;
    }

    /** Bounds include every visible pixel throughout the turn. / 外框含翻牌全过程的所有可见像素。 */
    public record Geometry(int x, int y, int width, int height, int lines) {
        public int ribbonX(int frame) {
            return x + CARD_W - switch (frame) {
                case 3, 5, 6 -> 5;
                case 4 -> 9;
                default -> 0;
            };
        }

        public int ribbonHeight() {
            return 19 + (lines - 1) * LINE_PITCH;
        }

        public int ribbonY() {
            return y + (height - ribbonHeight()) / 2;
        }

        public int textX() {
            return x + TEXT_X;
        }

        public int textY(int line) {
            return ribbonY() + 6 + line * LINE_PITCH;
        }
    }
}
