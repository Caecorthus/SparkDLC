package dev.caecorthus.sparkdlc.client.hud.mapintro;

/** Pure timing for the round-start map briefing. / 开局地图简报的纯计时规则。 */
public final class MapIntroRules {
    public static final int BLOCK_COUNT = 4;
    public static final int BLOCK_STAGGER_TICKS = 8;
    public static final int BLOCK_FADE_TICKS = 10;
    /**
     * Seven seconds before the common fade-out; clears before the existing role card rises.
     * 共同淡出前停留七秒；在现有身份卡升起之前消失。
     */
    public static final int HOLD_TICKS = 140;
    public static final int EXIT_FADE_TICKS = 20;
    public static final int END_TICKS = HOLD_TICKS + EXIT_FADE_TICKS;

    private MapIntroRules() {
    }

    /** Alpha of one block, including the final whole-card fade. / 单个区块的透明度，包含最后的整体淡出。 */
    public static float blockAlpha(float age, int block) {
        if (block < 0 || block >= BLOCK_COUNT || age < 0.0F || age > END_TICKS) {
            return 0.0F;
        }
        float start = block * BLOCK_STAGGER_TICKS;
        float local = easeOut((age - start) / BLOCK_FADE_TICKS);
        if (age < start) {
            local = 0.0F;
        }
        float exitProgress = Math.max(0.0F, Math.min(1.0F, (age - HOLD_TICKS) / EXIT_FADE_TICKS));
        float exit = 1.0F - exitProgress * exitProgress * (3.0F - 2.0F * exitProgress);
        return Math.max(0.0F, Math.min(1.0F, local * exit));
    }

    public static boolean active(float age) {
        return age >= 0.0F && age <= END_TICKS;
    }

    static float easeOut(float value) {
        float t = Math.max(0.0F, Math.min(1.0F, value));
        float inverse = 1.0F - t;
        return 1.0F - inverse * inverse * inverse;
    }
}
