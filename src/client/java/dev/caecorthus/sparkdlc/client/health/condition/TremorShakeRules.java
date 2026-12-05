package dev.caecorthus.sparkdlc.client.health.condition;

/**
 * Pure rules of the Tremor scope shake (owner 2026-12-01: 战栗 → 开镜时会小幅不规则抖动): while the local player has the
 * {@code sparkdlc:tremor} effect and looks through a scope, or aims down the sights of a TACZ gun (owner 2026-12-05:
 * 颤栗会导致使用 TACZ 枪械瞄准时抖动; {@link #magnificationFovMultiplier}), the view shakes a little and irregularly. Each axis is a
 * sum of three sines with incommensurate frequencies (so the pattern never visibly repeats) and weights that add up
 * to 1, so an axis never exceeds its amplitude: a slow drift, a wobble and a fast jitter of several hertz, the jitter
 * weighted enough to read as a shake rather than a drift.
 * <p>
 * The yaw and pitch amplitudes are apparent: degrees of the view as it looks through the scope, the same share of the
 * picture at every magnification. The angle added to the view is that times the scope's FOV multiplier
 * ({@link #shake(double, float)}), because the rotation is applied before the scope's zoom, which enlarges it again.
 * Fixed world angles (the first version, 0.45°) were invisible (owner 2026-12-05: 开镜完全没有抖动): under 1 % of the
 * picture at the M32's 1.25x, and a jitter of about 0.5 % of the lens at the USEC's 4x. The roll reads the same at every
 * zoom and is not scaled. Vanilla's Distortion Effects slider does not reduce it (owner 2026-12-05). Visual only,
 * like the USEC bolt sway: the player's rotation, the crosshair ray and every server check are untouched.
 * 战栗开镜抖动的纯规则（所有者 2026-12-01：战栗 → 开镜时会小幅不规则抖动）：本地玩家带有 {@code sparkdlc:tremor} 效果并通过
 * 瞄准镜观察，或用 TACZ 枪械举枪瞄准（所有者 2026-12-05：颤栗会导致使用 TACZ 枪械瞄准时抖动；{@link #magnificationFovMultiplier}）
 * 时，视角会小幅、不规则地抖动。每个轴是三个频率互不可公度的正弦之和（图案不会明显重复），权重之和为 1，因此任何轴都
 * 不会超过其幅度：慢漂移、中速晃动与每秒数次的快速抖动，快速抖动的权重足够大，看起来是抖而不是飘。
 * <p>
 * 偏航与俯仰幅度是表观幅度：透过瞄准镜看到的画面中的角度，在任何倍率下占画面的比例相同。加到视角上的角度为它乘以瞄准镜的
 * FOV 乘数（{@link #shake(double, float)}），因为旋转在瞄准镜放大之前施加，放大会把它再次放大。固定的世界角度（第一版 0.45°）
 * 看不出来（所有者 2026-12-05：开镜完全没有抖动）：M32 的 1.25 倍下不到画面的 1%，USEC 的 4 倍下快速抖动约为镜片的 0.5%。
 * 滚转在任何倍率下观感相同，不做缩放。原版“视觉扭曲效果”滑块不会减弱它（所有者 2026-12-05）。仅为视觉效果，与 USEC
 * 拉栓晃动相同：玩家朝向、准星射线与所有服务端检查都不受影响。
 */
public final class TremorShakeRules {
    public static final double TICKS_PER_SECOND = 20.0;
    /**
     * Peak apparent yaw, degrees as seen through the scope (&gt; 0 turns the view right): about 6 % of a 70° picture.
     * 表观偏航峰值（透过瞄准镜看到的角度，&gt; 0 视角右转）：约为 70° 画面的 6%。
     */
    public static final double YAW_AMPLITUDE_DEGREES = 4.5;
    /** Peak apparent pitch, degrees (&gt; 0 tilts the view up). / 表观俯仰峰值（度，&gt; 0 视角上抬）。 */
    public static final double PITCH_AMPLITUDE_DEGREES = 4.0;
    /** Peak roll, degrees (&gt; 0 rolls the camera clockwise). / 滚转峰值（度，&gt; 0 镜头顺时针滚转）。 */
    public static final double ROLL_AMPLITUDE_DEGREES = 0.6;
    /** Envelope rise when scoping in or aiming with Tremor, ticks. / 带战栗开镜或瞄准时包络的上升时间（tick）。 */
    public static final int FADE_IN_TICKS = 4;
    /** Envelope fall when the scope, the aim or Tremor ends, ticks. / 开镜、瞄准或战栗结束时包络的下降时间（tick）。 */
    public static final int FADE_OUT_TICKS = 6;

    /** Weights of the slow drift, the middle wobble and the fast jitter; they add up to 1. / 慢漂移、中速晃动与快速抖动的权重，总和为 1。 */
    static final double[] WEIGHTS = {0.35, 0.35, 0.30};
    // Frequencies in Hz, pairwise incommensurate within and across axes. / 频率（Hz），轴内与轴间两两不可公度。
    static final double[] YAW_HZ = {0.53, 2.17, 5.71};
    static final double[] PITCH_HZ = {0.67, 2.63, 6.29};
    static final double[] ROLL_HZ = {0.41, 1.87, 4.93};
    // Phases in radians, so the three axes do not start together. / 相位（弧度），使三个轴不同时起步。
    static final double[] YAW_PHASE = {0.0, 2.1, 4.4};
    static final double[] PITCH_PHASE = {1.3, 5.2, 0.7};
    static final double[] ROLL_PHASE = {3.6, 0.9, 2.8};

    private TremorShakeRules() {
    }

    /**
     * The full-strength view rotation at {@code ticks} (a continuous client-tick clock: the tick count plus the frame's
     * tickDelta) through a scope of FOV multiplier {@code fovMultiplier} ({@code ScopeRules#zoomFactor}, 0.25 = 4x):
     * yaw and pitch are the apparent amplitudes times it, the roll is not scaled.
     * 时刻 {@code ticks}（连续的客户端 tick 时钟：tick 数加上本帧的 tickDelta）、透过 FOV 乘数为 {@code fovMultiplier}
     * （{@code ScopeRules#zoomFactor}，0.25 = 4 倍）的瞄准镜时的满强度视角旋转：偏航与俯仰为表观幅度乘以它，滚转不缩放。
     */
    public static Angles shake(double ticks, float fovMultiplier) {
        double seconds = ticks / TICKS_PER_SECOND;
        double zoom = Math.max(0.0, Math.min(1.0, fovMultiplier));
        return new Angles(
                (float) (YAW_AMPLITUDE_DEGREES * zoom * axis(seconds, YAW_HZ, YAW_PHASE)),
                (float) (PITCH_AMPLITUDE_DEGREES * zoom * axis(seconds, PITCH_HZ, PITCH_PHASE)),
                (float) (ROLL_AMPLITUDE_DEGREES * axis(seconds, ROLL_HZ, ROLL_PHASE)));
    }

    /**
     * The FOV multiplier that stands for a sight of the given magnification (TACZ's aiming zoom: 1 = iron sights
     * without zoom, 4 = a 4x scope), for {@link #shake(double, float)}: {@code 1 / magnification}, since a view
     * rotation looks that many times larger through the sight. A magnification below 1 or not a number counts as 1.
     * 与给定倍率的瞄具（TACZ 的瞄准倍率：1 = 不放大的机瞄，4 = 4 倍镜）相当的 FOV 乘数，供 {@link #shake(double, float)}
     * 使用：{@code 1 / 倍率}，因为视角旋转透过瞄具看起来会被放大这么多倍。倍率小于 1 或不是数值时按 1 计。
     */
    public static float magnificationFovMultiplier(float magnification) {
        if (!Float.isFinite(magnification) || magnification <= 1.0F) {
            return 1.0F;
        }
        return 1.0F / magnification;
    }

    /** One axis in [-1, 1]. / 单个轴，取值 [-1, 1]。 */
    static double axis(double seconds, double[] hz, double[] phase) {
        double sum = 0.0;
        for (int i = 0; i < WEIGHTS.length; i++) {
            sum += WEIGHTS[i] * Math.sin(2.0 * Math.PI * hz[i] * seconds + phase[i]);
        }
        return sum;
    }

    /**
     * The envelope one client tick later: up by {@code 1 / FADE_IN_TICKS} while active, down by
     * {@code 1 / FADE_OUT_TICKS} otherwise, within [0, 1].
     * 一个客户端 tick 之后的包络：激活时每 tick 上升 {@code 1 / FADE_IN_TICKS}，否则下降 {@code 1 / FADE_OUT_TICKS}，限制在 [0, 1]。
     */
    public static float stepEnvelope(float envelope, boolean active) {
        float next = active ? envelope + 1.0F / FADE_IN_TICKS : envelope - 1.0F / FADE_OUT_TICKS;
        return Math.max(0.0F, Math.min(1.0F, next));
    }

    /**
     * A view rotation in degrees. / 视角旋转（度）。
     *
     * @param yaw   &gt; 0 turns the view right / &gt; 0 视角右转
     * @param pitch &gt; 0 tilts the view up / &gt; 0 视角上抬
     * @param roll  &gt; 0 rolls the camera clockwise / &gt; 0 镜头顺时针滚转
     */
    public record Angles(float yaw, float pitch, float roll) {
        public static final Angles ZERO = new Angles(0.0F, 0.0F, 0.0F);

        public boolean isZero() {
            return yaw == 0.0F && pitch == 0.0F && roll == 0.0F;
        }

        public Angles scaled(float factor) {
            if (factor <= 0.0F) {
                return ZERO;
            }
            return new Angles(yaw * factor, pitch * factor, roll * factor);
        }
    }
}
