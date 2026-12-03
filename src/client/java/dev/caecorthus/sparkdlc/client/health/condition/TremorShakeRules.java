package dev.caecorthus.sparkdlc.client.health.condition;

/**
 * Pure rules of the Tremor scope shake (owner 2026-12-01: 战栗 → 开镜时会小幅不规则抖动): while the local player has the
 * {@code sparkdlc:tremor} effect and looks through a scope, the view shakes a little and irregularly. Each axis is a
 * sum of three sines with incommensurate frequencies (so the pattern never visibly repeats) and weights that add up
 * to 1, so an axis never exceeds its amplitude. The angles are world degrees added to the view before the scope's FOV
 * zoom, so the magnification enlarges yaw and pitch like real optics (0.45° is about 4 % of the view height at 6×);
 * the roll reads the same at every zoom and is kept smaller. Visual only, like the USEC bolt sway: the player's
 * rotation, the crosshair ray and every server check are untouched.
 * 战栗开镜抖动的纯规则（所有者 2026-12-01：战栗 → 开镜时会小幅不规则抖动）：本地玩家带有 {@code sparkdlc:tremor} 效果并通过
 * 瞄准镜观察时，视角会小幅、不规则地抖动。每个轴是三个频率互不可公度的正弦之和（图案不会明显重复），权重之和为 1，因此任何轴都
 * 不会超过其幅度。角度为世界角度（度），在瞄准镜的 FOV 放大之前加到视角上，因此放大倍率会像真实光学一样放大偏航与俯仰（6 倍时
 * 0.45° 约为视野高度的 4%）；滚转在任何倍率下观感相同，因此取得更小。仅为视觉效果，与 USEC 拉栓晃动相同：玩家朝向、准星射线
 * 与所有服务端检查都不受影响。
 */
public final class TremorShakeRules {
    public static final double TICKS_PER_SECOND = 20.0;
    /** Peak yaw, degrees (&gt; 0 turns the view right). / 偏航峰值（度，&gt; 0 视角右转）。 */
    public static final double YAW_AMPLITUDE_DEGREES = 0.45;
    /** Peak pitch, degrees (&gt; 0 tilts the view up). / 俯仰峰值（度，&gt; 0 视角上抬）。 */
    public static final double PITCH_AMPLITUDE_DEGREES = 0.40;
    /** Peak roll, degrees (&gt; 0 rolls the camera clockwise). / 滚转峰值（度，&gt; 0 镜头顺时针滚转）。 */
    public static final double ROLL_AMPLITUDE_DEGREES = 0.20;
    /** Envelope rise when scoping in with Tremor, ticks. / 带战栗开镜时包络的上升时间（tick）。 */
    public static final int FADE_IN_TICKS = 4;
    /** Envelope fall when the scope or Tremor ends, ticks. / 开镜或战栗结束时包络的下降时间（tick）。 */
    public static final int FADE_OUT_TICKS = 6;

    /** Weights of the slow drift, the middle wobble and the fast jitter; they add up to 1. / 慢漂移、中速晃动与快速抖动的权重，总和为 1。 */
    static final double[] WEIGHTS = {0.50, 0.32, 0.18};
    // Frequencies in Hz, pairwise incommensurate within and across axes. / 频率（Hz），轴内与轴间两两不可公度。
    static final double[] YAW_HZ = {0.47, 1.31, 2.93};
    static final double[] PITCH_HZ = {0.59, 1.73, 3.37};
    static final double[] ROLL_HZ = {0.37, 1.09, 2.51};
    // Phases in radians, so the three axes do not start together. / 相位（弧度），使三个轴不同时起步。
    static final double[] YAW_PHASE = {0.0, 2.1, 4.4};
    static final double[] PITCH_PHASE = {1.3, 5.2, 0.7};
    static final double[] ROLL_PHASE = {3.6, 0.9, 2.8};

    private TremorShakeRules() {
    }

    /**
     * The full-strength shake at {@code ticks} (a continuous client-tick clock: the tick count plus the frame's
     * tickDelta). / 时刻 {@code ticks}（连续的客户端 tick 时钟：tick 数加上本帧的 tickDelta）的满强度抖动。
     */
    public static Angles shake(double ticks) {
        double seconds = ticks / TICKS_PER_SECOND;
        return new Angles(
                (float) (YAW_AMPLITUDE_DEGREES * axis(seconds, YAW_HZ, YAW_PHASE)),
                (float) (PITCH_AMPLITUDE_DEGREES * axis(seconds, PITCH_HZ, PITCH_PHASE)),
                (float) (ROLL_AMPLITUDE_DEGREES * axis(seconds, ROLL_HZ, ROLL_PHASE)));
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
     * Accessibility: the shake follows vanilla's Distortion Effects slider (Screen Effect Scale), 0 turns it off.
     * 无障碍：抖动跟随原版“视觉扭曲效果”滑块（屏幕效果缩放），为 0 时关闭。
     */
    public static float accessibilityScale(double distortionEffectScale) {
        return (float) Math.max(0.0, Math.min(1.0, distortionEffectScale));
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
