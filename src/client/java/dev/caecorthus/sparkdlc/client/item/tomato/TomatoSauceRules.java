/*
 * Derived from StarRailExpress TomatoSauceHud at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.tomato;

/**
 * Pure rules of the tomato sauce over the screen of a player a Tomato hit: who sees it and how opaque it is
 * (StarRailExpress's curve: in over 12 ticks, out over 16, at most 0.88). No Minecraft client class is named here, so
 * the game tests can read it on the test server.
 * 被西红柿砸中的玩家屏幕上番茄酱的纯规则：谁能看到它、它有多不透明（StarRailExpress 的曲线：12 刻淡入、16 刻淡出、最高 0.88）。
 * 这里不引用任何 Minecraft 客户端类，因此游戏测试可以在测试服务端读取它。
 */
public final class TomatoSauceRules {
    /** The texture's own size; it is stretched over the whole screen. / 贴图自身的尺寸；绘制时拉伸铺满整个屏幕。 */
    public static final int TEXTURE_WIDTH = 800;
    public static final int TEXTURE_HEIGHT = 450;
    public static final int FADE_IN_TICKS = 12;
    public static final int FADE_OUT_TICKS = 16;
    public static final float MAX_ALPHA = 0.88F;
    /** Below this nothing is drawn. / 低于该值时不绘制。 */
    public static final float MIN_DRAWN_ALPHA = 0.01F;

    private TomatoSauceRules() {
    }

    /**
     * Drawn on a confirmed server for the local player while it is playing and alive (a spectator or a dead player
     * never sees it, like the Perfumer's and the Holy Flash's overlays) and sauce is left.
     * 在已确认的服务器上，本地玩家参与且存活（旁观者与死亡玩家永远看不到，与调香师、圣光闪的覆盖层相同）并仍有番茄酱时绘制。
     */
    public static boolean shows(boolean confirmedServer, boolean playingAndAlive, int sauceTicksLeft) {
        return confirmedServer && playingAndAlive && sauceTicksLeft > 0;
    }

    /**
     * The world tick this splat's fade-in counts from. A hit while sauce is still on only moves the end tick
     * ({@code TomatoVictimComponent} never shortens it), and the running splat keeps its start, so the screen does not
     * clear and fade in again; otherwise the splat started {@code sauceTicks} before its end.
     * 本次糊屏淡入的起算世界刻。番茄酱尚在时再次被砸中只会推后结束刻（{@code TomatoVictimComponent} 从不缩短它），进行中的糊屏保留其
     * 起点，屏幕不会先变清再重新淡入；否则糊屏开始于结束刻之前 {@code sauceTicks} 刻。
     */
    public static long splatStart(long previousStart, long previousEnd, long end, long now, int sauceTicks) {
        boolean running = previousEnd > now && previousStart <= now && previousEnd <= end;
        return running ? previousStart : end - sauceTicks;
    }

    /**
     * Opacity {@code elapsed} ticks into a splat with {@code remaining} ticks left: both fades at once, whichever is
     * lower, times {@link #MAX_ALPHA}.
     * 糊屏开始后 {@code elapsed} 刻、剩余 {@code remaining} 刻时的不透明度：淡入与淡出同时计算，取较小者，再乘以 {@link #MAX_ALPHA}。
     */
    public static float alpha(float elapsed, float remaining) {
        if (elapsed <= 0.0F || remaining <= 0.0F) {
            return 0.0F;
        }
        float fadeIn = Math.min(1.0F, elapsed / FADE_IN_TICKS);
        float fadeOut = Math.min(1.0F, remaining / FADE_OUT_TICKS);
        return Math.min(fadeIn, fadeOut) * MAX_ALPHA;
    }
}
