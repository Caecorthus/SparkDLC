package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import net.minecraft.util.Identifier;

/**
 * Numbers of the Refugee revival and the Lone Walker Moment (StarRailExpress, owner-approved), and the pure arithmetic
 * on them. No world access, so both sides and the tests read the same rules.
 * 难民复活与孤行者时刻的数值（StarRailExpress，所有者认可）及其纯计算。不访问世界，两端与测试读同一套规则。
 */
public final class LoneWalkerMomentRules {
    /** A dead Refugee comes back two minutes later. / 难民死亡两分钟后归来。 */
    public static final int REVIVE_DELAY_TICKS = 120 * 20;
    /** The Moment times out 150 s after the revival and kills the Lone Walker. / 时刻在复活后 150 秒超时，处死孤行者。 */
    public static final int MOMENT_TICKS = 150 * 20;
    /** The round clock is set to the time it had plus 120 s. / 回合时钟设为原有时间加 120 秒。 */
    public static final int CLOCK_BONUS_TICKS = 120 * 20;
    /** Everyone else's camera is turned to the newborn Lone Walker for three seconds. / 其他人的镜头转向新生孤行者三秒。 */
    public static final int FOCUS_TICKS = 3 * 20;
    /** The Lone Walker glows for five minutes. / 孤行者发光五分钟。 */
    public static final int GLOW_TICKS = 5 * 60 * 20;
    /** Everyone: Darkness at the entrance, then Night Vision to see it. / 全员：登场时黑暗，随后夜视以看清登场。 */
    public static final int DARKNESS_TICKS = 40;
    public static final int NIGHT_VISION_TICKS = 100;
    /**
     * The entrance blackout lasts five seconds, then every lamp comes back by itself (owner 2026-12-11; it was Wathe's
     * own 30-40 s). / 登场停电持续五秒，随后所有灯自行亮回（所有者 2026-12-11；原为 Wathe 自身的 30-40 秒）。
     */
    public static final int OPENING_BLACKOUT_TICKS = 5 * 20;

    /** The timeout death: no attack, forced, trait-terminal. / 超时死亡：不是攻击，强制，天赋终结。 */
    public static final Identifier TIMEOUT_DEATH_REASON = SparkDlcDeathReasons.LONE_WALKER_TIMEOUT;
    /** Replay cause of the Refugee's promotion. / 难民转化的回放原因。 */
    public static final Identifier REVIVAL_CAUSE = SparkDLC.id("refugee_revival");
    /** Replay cause of a role put back by the rewind. / 回溯恢复身份的回放原因。 */
    public static final Identifier REWIND_CAUSE = SparkDLC.id("lone_walker_rewind");

    private LoneWalkerMomentRules() {
    }

    /**
     * Seconds left before a queued revival, rounded up; the chat reminder fires when this is 60, 30 or 10 on a
     * second boundary.
     * 距排队复活还剩的秒数（向上取整）；在整秒且为 60、30 或 10 时发出提醒。
     */
    public static int secondsLeft(long now, long revivalTick) {
        return (int) ((Math.max(0L, revivalTick - now) + 19) / 20);
    }

    public static boolean isCountdownReminder(long now, long revivalTick) {
        long left = revivalTick - now;
        if (left <= 0 || left % 20 != 0) {
            return false;
        }
        long seconds = left / 20;
        return seconds == 60 || seconds == 30 || seconds == 10;
    }

    /**
     * How far the Moment has run, 0 at the revival and 1 at the timeout; 0 when no Moment is running.
     * 时刻进行的比例：复活时为 0，超时时为 1；没有时刻时为 0。
     */
    public static float progress(long now, long startTick, long endTick) {
        if (startTick < 0 || endTick <= startTick) {
            return 0.0F;
        }
        float done = (float) (now - startTick) / (float) (endTick - startTick);
        return Math.max(0.0F, Math.min(1.0F, done));
    }
}
