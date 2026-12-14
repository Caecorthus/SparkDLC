package dev.caecorthus.sparkdlc.client.health.ward;

/** Geometry and animation of one whole-body ward. All times are monotonic milliseconds.
 * 整身灵障的布局与动画，时间均为单调递增的毫秒数。 */
public final class WardHudRules {
    static final int VEIL_MARGIN = 4;
    static final int CHARM_WIDTH = 7, CHARM_HEIGHT = 9, TEXT_GAP = 2;
    static final float TITLE_SCALE = 0.75F;
    private static final int HIT_MS = 320, GAIN_MS = 500, BREAK_MS = 640;

    private WardHudRules() {
    }

    public enum Cue { STILL, HIT, GAIN, BREAK }

    /** A player's peak lasts from the first positive reading to the next zero. Joining at a positive value is quiet.
     * 峰值从首次读到正数保留到下次归零。初次看到已有灵障的玩家时静态显示。 */
    public record Reading(int points, int peak, Cue cue, long changedAt, String digits) {
        public static Reading initial(int points) {
            return new Reading(points, points, Cue.STILL, 0L, Integer.toString(points));
        }

        public Reading observe(int next, long now) {
            if (next == points) {
                return this;
            }
            Cue change = next == 0 ? Cue.BREAK : next > points ? Cue.GAIN : Cue.HIT;
            return new Reading(next, next == 0 ? 0 : Math.max(peak, next), change, now, Integer.toString(next));
        }

        public Frame frame(long now) {
            int duration = switch (cue) {
                case STILL -> 0;
                case HIT -> HIT_MS;
                case GAIN -> GAIN_MS;
                case BREAK -> BREAK_MS;
            };
            float t = duration == 0 ? 1.0F : Math.clamp((now - changedAt) / (float) duration, 0.0F, 1.0F);
            if (points == 0 && t >= 1.0F) {
                return Frame.HIDDEN;
            }
            float strength = 1.0F - t * t * (3.0F - 2.0F * t);
            return new Frame(digits, peak == 0 ? 0.0F : (float) points / peak,
                    t >= 1.0F ? Cue.STILL : cue, strength);
        }
    }

    public record Frame(String digits, float fractionOfPeak, Cue cue, float strength) {
        private static final Frame HIDDEN = new Frame("", 0.0F, Cue.STILL, 0.0F);

        public boolean visible() {
            return !digits.isEmpty();
        }

        float opacity() {
            return cue == Cue.BREAK ? strength : 1.0F;
        }
    }

    static int badgeWidth(int digitWidth) {
        return CHARM_WIDTH + TEXT_GAP + digitWidth + 1; // Includes the text shadow. / 包含文字阴影。
    }

    record Caption(float titleX, int titleY, float numberX, int numberY, float numberScale) {
    }

    /** Two lines below the foot ripple, both centred in the veil. Long values keep every digit.
     * 符名和点数在脚下水纹下分两行居中，长数值保留每一位。 */
    static Caption caption(int x, int y, int figureWidth, int figureHeight, int nameWidth, int digitWidth) {
        int center = x + figureWidth / 2;
        int top = y + figureHeight + VEIL_MARGIN - 1; // The veil ends in a clear row. / 雨幕最后一行透明。
        float scale = Math.min(1.0F, (figureWidth + 2 * VEIL_MARGIN) / (float) (digitWidth + 1));
        return new Caption(center - badgeWidth(nameWidth) * TITLE_SCALE / 2, top,
                center - (digitWidth + 1) * scale / 2, top + Math.round(CHARM_HEIGHT * TITLE_SCALE), scale);
    }

    record BadgePlacement(float x, float y, float scale, boolean vertical) {
        int left() {
            return (int) Math.floor(vertical ? x - CHARM_HEIGHT * scale : x);
        }
    }

    /** In the equipment screen the effects button sits at the feet. Hang the count left of the veil, along its
     * edge in a narrow window. / 装备界面的脚下有效果按钮。数值挂在灵障左侧，窗口较窄时沿边缘竖排。 */
    static BadgePlacement inventoryBadge(int x, int y, int figureHeight, int width) {
        int right = x - VEIL_MARGIN - 1;
        if (width <= right - 1) {
            return new BadgePlacement(right - width, y + (figureHeight - CHARM_HEIGHT) / 2, 1.0F, false);
        }
        float scale = Math.min(figureHeight / (float) width, Math.clamp(right / (float) CHARM_HEIGHT, 0.75F, 1.0F));
        return new BadgePlacement(Math.max(right, CHARM_HEIGHT * scale), y + (figureHeight - width * scale) / 2,
                scale, true);
    }
}
