package dev.caecorthus.sparkdlc.client.health.condition;

/**
 * Pure rules of the Pain view (owner 2026-12-01: 疼痛 → 画面锐化; 2026-12-04: 疼痛加一个画面效果：屏幕边缘模糊并且画面锐化):
 * while the local player has the {@code sparkdlc:pain} effect, the world picture is sharpened by an unsharp mask on
 * luminance only (no colour shift) and blurs toward the screen edges, both faded in and out together over
 * {@link #FADE_TICKS}. The level advances once per client tick and is interpolated per frame; {@link PainVisionRenderer}
 * turns it into the shader's {@code Sharpen} and {@code EdgeBlur}. The shape of the clear centre and the blur radius are
 * constants of the shaders ({@code sparkdlc_body_pain_vision}, {@code sparkdlc_body_pain_blur}).
 * 疼痛视野的纯规则（所有者 2026-12-01：疼痛 → 画面锐化；2026-12-04：疼痛加一个画面效果：屏幕边缘模糊并且画面锐化）：本地玩家带有
 * {@code sparkdlc:pain} 效果时，世界画面经过只作用于亮度的反锐化掩模（不改变颜色）而变锐，并向屏幕边缘逐渐模糊，两者一同在
 * {@link #FADE_TICKS} 内渐入渐出。强度等级每个客户端 tick 推进一次、每帧插值；{@link PainVisionRenderer} 把它换算成着色器的
 * {@code Sharpen} 与 {@code EdgeBlur}。清晰中心的形状与模糊半径是着色器（{@code sparkdlc_body_pain_vision}、
 * {@code sparkdlc_body_pain_blur}）中的常量。
 */
public final class PainVisionRules {
    /** Fade in and fade out time: 10 ticks = 0.5 s. / 渐入与渐出时间：10 tick = 0.5 秒。 */
    public static final int FADE_TICKS = 10;
    /**
     * Unsharp-mask amount at full level: the luminance detail (pixel minus its 3x3 Gaussian blur, capped in the shader)
     * is added back this many times. Strong (owner 2026-12-04: 0.75 was "真的不明显"): every edge gets a visible
     * bright and dark halo and textures turn crunchy; the shader's detail cap keeps the halos from blowing out.
     * 满强度时的反锐化掩模系数：亮度细节（像素减去其 3x3 高斯模糊，着色器中有上限）按此倍数加回。强（所有者 2026-12-04：0.75
     * “真的不明显”）：每条边缘都有明显的亮暗光晕，纹理变得生硬；着色器的细节上限使光晕不会过曝。
     */
    public static final float MAX_SHARPEN = 3.0F;
    /**
     * Share of the blurred picture at full level where the edge mask is full (the corners): all of it.
     * 满强度时、边缘遮罩完全处（四角）模糊画面所占的比例：全部。
     */
    public static final float MAX_EDGE_BLUR = 1.0F;
    /**
     * Below this strength (0..1) the passes are skipped and their processor released.
     * 低于此强度（0..1）时跳过这些 pass 并释放处理器。
     */
    public static final float MIN_VISIBLE_STRENGTH = 0.01F;

    private PainVisionRules() {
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
     * The strength (0..1) for a (possibly interpolated) level, eased with a smoothstep so the fade has no visible
     * kink at either end. / （可能经过插值的）等级对应的强度（0..1），用 smoothstep 缓动，使渐变两端没有可见的折点。
     */
    public static float strength(float level) {
        float t = Math.max(0.0F, Math.min(1.0F, level));
        return t * t * (3.0F - 2.0F * t);
    }

    /** The shader's {@code Sharpen} at a strength. / 某强度下着色器的 {@code Sharpen}。 */
    public static float sharpen(float strength) {
        return MAX_SHARPEN * strength;
    }

    /** The shader's {@code EdgeBlur} at a strength. / 某强度下着色器的 {@code EdgeBlur}。 */
    public static float edgeBlur(float strength) {
        return MAX_EDGE_BLUR * strength;
    }
}
