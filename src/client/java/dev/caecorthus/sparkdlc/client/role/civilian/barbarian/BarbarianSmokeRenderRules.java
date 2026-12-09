/*
 * Derived from StarRailExpress YouluSmokeBallRenderer (the Barbarian's smoke) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.barbarian;

/**
 * Pure look of the Barbarian's smoke ball, StarRailExpress's numbers: it fades in over {@link #APPEAR_TICKS}, pulses
 * slowly, and in the last 18 % of its life dissipates: the radius grows to ×2.8 (quadratic), the colour goes to light
 * grey, the alpha to 0, and past 35 % of the dissipation it rises up to 2 blocks (quadratic). The inner sphere fades a
 * little faster than the outer one.
 * 野人烟雾球的纯外观规则，沿用 StarRailExpress 的数值：在 {@link #APPEAR_TICKS} 内淡入，缓慢起伏，并在寿命最后 18% 消散：半径按
 * 平方曲线膨胀到 2.8 倍，颜色变为浅灰，透明度降到 0，消散进度超过 35% 后按平方曲线上升至多 2 格。内层球比外层消散得稍快。
 */
final class BarbarianSmokeRenderRules {
    static final int APPEAR_TICKS = 15;
    static final float DISSIPATION_START = 0.82F;
    static final float MAX_RADIUS_MULTIPLIER = 2.8F;
    static final float MAX_RISE = 2.0F;
    static final float RISE_THRESHOLD = 0.35F;
    static final float INNER_DISSIPATE_SPEED = 1.15F;
    static final float INNER_RADIUS_FACTOR = 0.9F;
    /** Outer sphere: colour and alpha at rest. / 外层球：静止时的颜色与透明度。 */
    static final int[] OUTER_COLOR = {25, 25, 30};
    static final int OUTER_ALPHA = 170;
    /** Inner sphere. / 内层球。 */
    static final int[] INNER_COLOR = {15, 15, 18};
    static final int INNER_ALPHA = 220;
    /** Light grey the smoke thins out to. / 烟雾变淡后的浅灰色。 */
    static final int[] FADE_COLOR = {180, 180, 185};

    private BarbarianSmokeRenderRules() {
    }

    /** 0 → 1 over the first {@link #APPEAR_TICKS}, smoothed. / 前 {@link #APPEAR_TICKS} 刻内平滑地从 0 到 1。 */
    static float appearAlpha(float age) {
        return smoothstep(Math.clamp(age / APPEAR_TICKS, 0.0F, 1.0F));
    }

    /** Slow breathing of the radius, always on. / 半径的缓慢起伏，始终存在。 */
    static float pulse(float age) {
        return (float) Math.sin(age * 0.05) * 0.03F + 1.0F;
    }

    /** 0 until 82 % of the life is over, then linear to 1. / 寿命的 82% 之前为 0，其后线性到 1。 */
    static float dissipation(float age, int maxLifetime) {
        if (maxLifetime <= 0) {
            return 0.0F;
        }
        float life = age / maxLifetime;
        if (life <= DISSIPATION_START) {
            return 0.0F;
        }
        return Math.min(1.0F, (life - DISSIPATION_START) / (1.0F - DISSIPATION_START));
    }

    static float radiusMultiplier(float dissipation) {
        return 1.0F + (MAX_RADIUS_MULTIPLIER - 1.0F) * dissipation * dissipation;
    }

    static float rise(float dissipation) {
        if (dissipation <= RISE_THRESHOLD) {
            return 0.0F;
        }
        float up = Math.min(1.0F, (dissipation - RISE_THRESHOLD) / (1.0F - RISE_THRESHOLD));
        return MAX_RISE * up * up;
    }

    /** How far the inner sphere has thinned out for an outer dissipation. / 外层消散进度对应的内层变淡程度。 */
    static float innerFade(float dissipation) {
        return smoothstep(Math.min(1.0F, dissipation * INNER_DISSIPATE_SPEED));
    }

    static float smoothstep(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    static int lerpChannel(int from, int to, float t) {
        return (int) (from + (to - from) * t);
    }

    static int alpha(int rest, float fade, float appearAlpha) {
        return Math.clamp((int) (rest * (1.0F - fade) * appearAlpha), 0, 255);
    }
}
