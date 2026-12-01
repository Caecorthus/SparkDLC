package dev.caecorthus.sparkdlc.client.health.condition;

/**
 * Pure rules of the Pain screen sharpening (owner 2026-12-01: 疼痛 → 画面锐化): while the local player has the
 * {@code sparkdlc:pain} effect, the world picture is sharpened by an unsharp mask on luminance only (no colour shift),
 * faded in and out over {@link #FADE_TICKS}. The level advances once per client tick and is interpolated per frame;
 * {@link PainSharpenRenderer} turns it into the shader's {@code Amount}.
 * 疼痛画面锐化的纯规则（所有者 2026-12-01：疼痛 → 画面锐化）：本地玩家带有 {@code sparkdlc:pain} 效果时，世界画面经过只作用于
 * 亮度的反锐化掩模（不改变颜色）而变锐，并在 {@link #FADE_TICKS} 内渐入渐出。强度等级每个客户端 tick 推进一次、每帧插值；
 * {@link PainSharpenRenderer} 把它换算成着色器的 {@code Amount}。
 */
public final class PainSharpenRules {
    /** Fade in and fade out time: 10 ticks = 0.5 s. / 渐入与渐出时间：10 tick = 0.5 秒。 */
    public static final int FADE_TICKS = 10;
    /**
     * Unsharp-mask amount at full level: the luminance detail (pixel minus its 3x3 Gaussian blur) is added back
     * this many times. Moderate: edges crisp up visibly without halos turning white.
     * 满强度时的反锐化掩模系数：亮度细节（像素减去其 3x3 高斯模糊）按此倍数加回。中等强度：边缘明显变锐，但光晕不会发白。
     */
    public static final float MAX_AMOUNT = 0.75F;
    /** Below this amount the pass is skipped and its processor released. / 低于此系数时跳过该 pass 并释放处理器。 */
    public static final float MIN_VISIBLE_AMOUNT = 0.01F;

    private PainSharpenRules() {
    }

    /**
     * The level one client tick later: toward 1 while pained, toward 0 otherwise, by {@code 1 / FADE_TICKS}.
     * 一个客户端 tick 之后的等级：疼痛时趋向 1，否则趋向 0，每 tick 变化 {@code 1 / FADE_TICKS}。
     */
    public static float stepLevel(float level, boolean pained) {
        float step = 1.0F / FADE_TICKS;
        float next = pained ? level + step : level - step;
        return Math.max(0.0F, Math.min(1.0F, next));
    }

    /**
     * The shader amount for a (possibly interpolated) level, eased with a smoothstep so the fade has no visible
     * kink at either end. / （可能经过插值的）等级对应的着色器系数，用 smoothstep 缓动，使渐变两端没有可见的折点。
     */
    public static float amount(float level) {
        float t = Math.max(0.0F, Math.min(1.0F, level));
        return MAX_AMOUNT * t * t * (3.0F - 2.0F * t);
    }
}
