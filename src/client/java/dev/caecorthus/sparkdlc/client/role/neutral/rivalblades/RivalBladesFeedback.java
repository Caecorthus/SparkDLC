/*
 * Derived from StarRailExpress RivalBladesClientState (shake, fade), RivalBladesHud (crosshair punch),
 * ScreenEdgeFeedback and RivalBladeCameraShakeMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.rivalblades;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

/**
 * The duel's screen feedback, all client-side and wall-clock timed (StarRailExpress's numbers, spec §7.7): a camera
 * shake (applied as a view rotation by {@code RivalBladesViewShakeMixin}, so aim never moves), a crosshair punch (four
 * ticks spreading out around the crosshair), a screen-edge flash and a black fade. Render thread only.
 * 决斗的屏幕反馈，全部在客户端、按真实时间计时（StarRailExpress 的数值，规格 §7.7）：镜头震动（由
 * {@code RivalBladesViewShakeMixin} 作为视角旋转施加，准星朝向不会改变）、准星冲击（准星周围四道向外扩散的刻线）、屏幕边缘闪光与
 * 黑幕。仅渲染线程。
 */
public final class RivalBladesFeedback {
    private static final float MAX_SHAKE = 1.5F;
    private static final long PUNCH_MS = 180L;
    private static final int EDGE_STRIPS = 24;

    private static float shakeIntensity;
    private static long shakeDurationMs = 1L;
    private static long shakeEndMs;
    private static boolean shakeRotational;

    private static float punchStrength;
    private static long punchEndMs;

    private static int edgeRgb;
    private static float edgeIntensity;
    private static long edgeDurationMs = 1L;
    private static long edgeEndMs;

    private static float fadeBlack;

    private RivalBladesFeedback() {
    }

    /** Clears every effect (disconnect, round edges). / 清除所有效果（断线、回合两端）。 */
    static void reset() {
        shakeIntensity = 0.0F;
        shakeEndMs = 0L;
        shakeRotational = false;
        punchStrength = 0.0F;
        punchEndMs = 0L;
        edgeIntensity = 0.0F;
        edgeEndMs = 0L;
        fadeBlack = 0.0F;
    }

    // ---- Shake / 震屏 ----

    /**
     * Starts or strengthens a shake of {@code intensity} (≤ 1.5) for {@code durationMs}; {@code rotational} adds the
     * slow sway of blade clashes. / 开始或加强一次强度为 {@code intensity}（≤ 1.5）、时长 {@code durationMs} 的震屏；
     * {@code rotational} 叠加拼刀的低频晃动。
     */
    static void shake(float intensity, long durationMs, boolean rotational) {
        if (intensity <= 0.01F) {
            return;
        }
        long now = System.currentTimeMillis();
        shakeIntensity = Math.max(amplitudeAt(now), Math.min(intensity, MAX_SHAKE));
        shakeDurationMs = Math.max(60L, durationMs);
        shakeEndMs = Math.max(shakeEndMs, now + shakeDurationMs);
        shakeRotational = shakeRotational || rotational;
    }

    private static float amplitudeAt(long now) {
        if (now >= shakeEndMs || shakeIntensity <= 0.001F) {
            shakeIntensity = 0.0F;
            shakeRotational = false;
            return 0.0F;
        }
        float remain = (float) (shakeEndMs - now) / (float) Math.max(1L, shakeDurationMs);
        return shakeIntensity * Math.min(1.0F, remain);
    }

    /**
     * The shake as view yaw / pitch offsets in degrees right now, or null when none: StarRailExpress's wave
     * ({@code t = (ms % 10000)·0.09}). / 此刻的震屏，以视角偏航 / 俯仰偏移（度）表示；没有震屏时为 null。
     */
    public static float[] shakeAngles() {
        long now = System.currentTimeMillis();
        float amp = amplitudeAt(now);
        if (amp <= 0.001F) {
            return null;
        }
        float t = (now % 10000L) * 0.09F;
        float yaw = MathHelper.sin(t * 2.1F) * amp * 1.4F;
        float pitch = MathHelper.cos(t * 2.7F) * amp * 1.2F;
        if (shakeRotational) {
            yaw += MathHelper.sin(t * 0.83F) * amp * 2.6F;
            pitch += MathHelper.cos(t * 1.17F) * amp * 1.1F;
        }
        return new float[]{yaw, pitch};
    }

    // ---- Crosshair punch, edge flash, fade / 准星冲击、边缘闪光、黑幕 ----

    /** A crosshair punch of {@code strength} (0..1.6). / 一次强度为 {@code strength}（0..1.6）的准星冲击。 */
    static void punch(float strength) {
        punchStrength = Math.max(currentPunch(), MathHelper.clamp(strength, 0.0F, 1.6F));
        punchEndMs = System.currentTimeMillis() + PUNCH_MS;
    }

    private static float currentPunch() {
        long remain = punchEndMs - System.currentTimeMillis();
        if (remain <= 0L) {
            punchStrength = 0.0F;
            return 0.0F;
        }
        return punchStrength * ((float) remain / (float) PUNCH_MS);
    }

    /** A screen-edge flash of colour {@code rgb}. / 一次颜色为 {@code rgb} 的屏幕边缘闪光。 */
    static void edgeFlash(int rgb, long durationMs, float intensity) {
        edgeRgb = rgb & 0xFFFFFF;
        edgeDurationMs = Math.max(80L, durationMs);
        edgeEndMs = System.currentTimeMillis() + edgeDurationMs;
        edgeIntensity = MathHelper.clamp(intensity, 0.0F, 1.0F);
    }

    /** Darkens the screen at once to at least {@code strength}; it fades by {@link #tickFade}. / 立即压黑屏幕。 */
    static void fadeToBlack(float strength) {
        fadeBlack = Math.max(fadeBlack, MathHelper.clamp(strength, 0.0F, 1.0F));
    }

    /** Client tick: the black fade falls by {@code speed}. / 客户端刻：黑幕按 {@code speed} 回落。 */
    static void tickFade(float speed) {
        if (fadeBlack > 0.0F) {
            fadeBlack = Math.max(0.0F, fadeBlack - speed);
        }
    }

    static float fadeBlack() {
        return fadeBlack;
    }

    /** HUD pass: edge flash, then the crosshair punch. / HUD 绘制：边缘闪光，然后是准星冲击。 */
    static void render(DrawContext context) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        renderEdge(context, width, height);
        renderPunch(context, width, height);
    }

    private static void renderEdge(DrawContext context, int width, int height) {
        long remain = edgeEndMs - System.currentTimeMillis();
        if (remain <= 0L || edgeIntensity <= 0.0F) {
            return;
        }
        float strength = edgeIntensity * (float) remain / (float) edgeDurationMs;
        int depth = Math.max(8, Math.round(Math.min(width, height) * 0.16F));
        // Strips fading toward the centre: densest at the edge. / 向中心渐隐的条带：边缘最浓。
        for (int i = 0; i < EDGE_STRIPS; i++) {
            float fall = 1.0F - (float) i / EDGE_STRIPS;
            int alpha = Math.round(strength * fall * fall * 200.0F);
            if (alpha <= 0) {
                continue;
            }
            int color = alpha << 24 | edgeRgb;
            int a = depth * i / EDGE_STRIPS;
            int b = depth * (i + 1) / EDGE_STRIPS;
            if (b <= a) {
                continue;
            }
            context.fill(0, a, width, b, color);
            context.fill(0, height - b, width, height - a, color);
            context.fill(a, b, b, height - b, color);
            context.fill(width - b, b, width - a, height - b, color);
        }
    }

    private static void renderPunch(DrawContext context, int width, int height) {
        float punch = currentPunch();
        MinecraftClient client = MinecraftClient.getInstance();
        if (punch <= 0.01F || !client.options.getPerspective().isFirstPerson() || client.currentScreen != null) {
            return;
        }
        int cx = width / 2;
        int cy = height / 2;
        int gap = 4 + Math.round(punch * 6.0F);
        int len = 3;
        int alpha = Math.round(MathHelper.clamp(punch, 0.0F, 1.0F) * 230.0F);
        int color = alpha << 24 | 0xFFFFFF;
        context.fill(cx - gap - len, cy, cx - gap, cy + 1, color);
        context.fill(cx + gap + 1, cy, cx + gap + 1 + len, cy + 1, color);
        context.fill(cx, cy - gap - len, cx + 1, cy - gap, color);
        context.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + len, color);
    }

    /** Full-screen black on top of everything this feature draws. / 覆盖本功能所绘全部内容的全屏黑幕。 */
    static void renderBlack(DrawContext context, float black) {
        if (black <= 0.002F) {
            return;
        }
        int alpha = Math.round(MathHelper.clamp(black, 0.0F, 1.0F) * 255.0F);
        context.fill(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(), alpha << 24);
    }
}
