package dev.caecorthus.sparkdlc.client.round.mapreset;

import java.util.Locale;

/**
 * Pure display timing of the lobby map-loading HUD line, with no Minecraft types so unit tests can drive it directly.
 * One client tick ≈ 50 ms. The rules, all presentation-only:
 * 大厅地图加载 HUD 行的纯展示时序，不依赖 Minecraft 类型，便于单元测试直接驱动。一个客户端 tick ≈ 50 毫秒。
 * 以下规则全部只影响展示：
 *
 * <ul>
 *   <li>a reset visible for less than {@link #PROGRESS_SETTLE_TICKS} never draws the bar, so a fast load is silent
 *       instead of flashing — 显示不足 {@link #PROGRESS_SETTLE_TICKS} 的重置不画进度条，快速加载因此静默而不闪烁；</li>
 *   <li>a watched 0-99 to 100 edge, or a fresh positive measured-duration edge on a client that already saw the component,
 *       latches success — 客户端观察到的 0-99 到 100 边沿，或已观察组件后出现的实测耗时边沿，都会锁存成功提示；</li>
 *   <li>the success waits out a settle window (so it survives a vote's tail or a teleport landing), then fades in,
 *       holds and fades out on its own clock, immune to the server dropping back to -1 — 成功提示先等过稳定窗口
 *       （从而挺过投票尾声或传送落地），随后按自己的时钟淡入、停留、淡出，服务端回落到 -1 不会打断文字；</li>
 *   <li>a new reset restarting inside the settle window proves the completion transient and cancels it — 稳定窗口内
 *       重新开始的重置证明那次完成是瞬态，取消它；</li>
 *   <li>voting, the round start or the blackout suppress everything, and cancel a success that never became visible —
 *       投票、开局或黑幕会压住一切，并取消尚未露面的成功提示。</li>
 * </ul>
 */
public final class MapResetHudTiming {
    /** ~300 ms: a completion faster than this never shows the bar. / 约 300 毫秒：比这更快的完成不显示进度条。 */
    public static final int PROGRESS_SETTLE_TICKS = 6;
    /** ~600 ms after the real 100 before the success fades in. / 真实 100 之后约 600 毫秒稳定窗口，成功提示才开始淡入。 */
    public static final int SUCCESS_SETTLE_TICKS = 12;
    /** ~250 ms fade-in. / 约 250 毫秒淡入。 */
    public static final int SUCCESS_FADE_IN_TICKS = 5;
    /** ~1.8 s hold. / 约 1.8 秒停留。 */
    public static final int SUCCESS_HOLD_TICKS = 36;
    /** ~250 ms fade-out. / 约 250 毫秒淡出。 */
    public static final int SUCCESS_FADE_OUT_TICKS = 5;

    private static final int END_TICKS = SUCCESS_SETTLE_TICKS + SUCCESS_FADE_IN_TICKS + SUCCESS_HOLD_TICKS + SUCCESS_FADE_OUT_TICKS;
    private static final int INACTIVE = -1;
    private static final int COMPLETE = 100;

    public enum Mode { HIDDEN, PROGRESS, SUCCESS }

    /** Whether the duration line measures in whole milliseconds or seconds. / 时长行以整毫秒还是秒计。 */
    public enum DurationText { MS, SECONDS }

    /** Ticks the reset-in-progress value has been observed for, or -1 when none is. / 重置进行中数值已连续观察的 tick 数，未观察时为 -1。 */
    private int progressSince = -1;
    private int progress;
    /** Ticks since the success latched, or -1 when none is latched. / 成功锁存以来的 tick 数，未锁存时为 -1。 */
    private int latchAge = -1;
    private long loadMillis = -1;
    private long previousLoadMillis = -1;
    private boolean observedSnapshot;
    private boolean rearm;
    private boolean suppressed;

    /**
     * Advances the timing by one client tick. {@code progress} is the synced value (-1 none, 0-99 resetting, 100 just
     * completed); pass {@code INACTIVE} while suppressed so nothing is observed during a vote or the round start.
     * 将时序推进一个客户端 tick。{@code progress} 为同步值（-1 无、0-99 重置中、100 刚完成）；受压制期间（投票或开局）
     * 传 {@code INACTIVE}，使这段时间不产生任何观察。
     */
    public void tick(int progress, boolean suppressed, long loadMillis) {
        boolean suppressing = suppressed && !this.suppressed;
        this.suppressed = suppressed;
        progress = Math.max(INACTIVE, Math.min(COMPLETE, progress));

        if (latchAge >= 0) {
            latchAge++;
            if (latchAge >= END_TICKS
                    || (suppressing && latchAge <= SUCCESS_SETTLE_TICKS)
                    || (progress < COMPLETE && progress >= 0 && latchAge <= SUCCESS_SETTLE_TICKS)) {
                latchAge = -1;
                this.loadMillis = -1;
            } else if (latchAge <= SUCCESS_SETTLE_TICKS && loadMillis >= 0) {
                this.loadMillis = loadMillis;
            }
        }

        // The completion edge is judged on the observation accumulated up to the previous tick; the observation itself
        // updates afterwards. Suppression is a blind spot, not a freeze: a completion whose counting stopped at a vote
        // or the round start and stayed at 100 in the meantime never proves anything, so observation drops entirely.
        // 完成边沿依据截至上一 tick 积累的观察判断，观察本身在其后更新。压制是盲区而非冻结：计数止于投票或开局、
        // 期间一直停在 100 的"完成"什么也证明不了，因此压制期观察完全清零。
        boolean completing = progress == COMPLETE && !suppressed;
        boolean measuredCompletion = observedSnapshot && previousLoadMillis < 0 && loadMillis >= 0;
        boolean edge = completing && !rearm && (progressSince >= 0 || measuredCompletion) && latchAge < 0;
        if (progress >= 0 && progress < COMPLETE && !suppressed) {
            progressSince++;
            this.progress = progress;
        } else {
            progressSince = -1;
        }
        if (progress < COMPLETE) {
            rearm = false;
        } else if (edge) {
            rearm = true;
            latchAge = 1;
            this.loadMillis = loadMillis >= 0 ? loadMillis : -1;
        }
        previousLoadMillis = loadMillis >= 0 ? loadMillis : -1;
        observedSnapshot = true;
    }

    /** Drops every latch and observation: a world change, a disconnect or a join. / 丢弃全部锁存与观察：切换世界、断线或加入时调用。 */
    public void reset() {
        progressSince = -1;
        latchAge = -1;
        loadMillis = -1;
        previousLoadMillis = -1;
        observedSnapshot = false;
        rearm = false;
        suppressed = false;
    }

    /** What the HUD draws this frame; suppression hides without advancing the clocks. / 本帧 HUD 应绘制的内容；压制只隐藏，不推进时钟。 */
    public Mode mode() {
        if (suppressed) {
            return Mode.HIDDEN;
        }
        if (latchAge > SUCCESS_SETTLE_TICKS) {
            return Mode.SUCCESS;
        }
        if (progressSince >= PROGRESS_SETTLE_TICKS && latchAge < 0) {
            return Mode.PROGRESS;
        }
        return Mode.HIDDEN;
    }

    /** Opacity of the success line; the fade-in and fade-out interpolate by partial tick. / 成功提示行的透明度；淡入淡出按帧间小数插值。 */
    public float alpha(float tickDelta) {
        if (mode() != Mode.SUCCESS) {
            return 0;
        }
        float age = latchAge + tickDelta;
        int fadeInEnd = SUCCESS_SETTLE_TICKS + SUCCESS_FADE_IN_TICKS;
        int holdEnd = fadeInEnd + SUCCESS_HOLD_TICKS;
        if (age < fadeInEnd) {
            return (age - SUCCESS_SETTLE_TICKS) / SUCCESS_FADE_IN_TICKS;
        }
        if (age < holdEnd) {
            return 1;
        }
        if (age < END_TICKS) {
            return 1 - (age - holdEnd) / SUCCESS_FADE_OUT_TICKS;
        }
        return 0;
    }

    /** The percentage of the reset in progress. / 进行中重置的百分比。 */
    public int progress() {
        return progress;
    }

    /** Milliseconds the completed load took, or -1 while unknown; only meaningful in {@link Mode#SUCCESS}. / 本次加载耗时毫秒数，未知为 -1；仅在 {@link Mode#SUCCESS} 下有意义。 */
    public long loadMillis() {
        return latchAge >= 0 ? loadMillis : -1;
    }

    /** Whether a duration this long is written in whole milliseconds or in seconds. / 这一时长以整毫秒还是秒书写。 */
    public static DurationText durationUnit(long millis) {
        return millis < 1000 ? DurationText.MS : DurationText.SECONDS;
    }

    /** The formatted amount of a duration: a plain integer below one second, two decimals above. / 时长的格式化数值：一秒以下为整数，以上为两位小数。 */
    public static String durationValue(long millis) {
        return millis < 1000
                ? Long.toString(millis)
                : String.format(Locale.ROOT, "%.2f", millis / 1000.0);
    }
}
