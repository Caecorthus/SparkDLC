package dev.caecorthus.sparkdlc.client.role.killer.dio;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.role.killer.dio.DioRules;
import dev.caecorthus.sparkdlc.util.TickTime;

/**
 * Pure rules of Dio's owner-only HUD: two rows in the bottom-right corner (the time stop below, feeds and the Final
 * Carnival above) and the "feed" hint under the crosshair. Presentation only: the server decides every use.
 * 迪奥仅本人可见 HUD 的纯规则：右下角两行（下行时停，上行吸食次数与最后的狂欢）以及准星下方的“吸食”提示。仅用于展示：一切使用
 * 都由服务端决定。
 */
public final class DioHudRules {
    public static final String TIME_STOP_READY_KEY = "hud.sparkdlc.dio.time_stop.ready";
    public static final String TIME_STOP_COOLDOWN_KEY = "hud.sparkdlc.dio.time_stop.cooldown";
    public static final String TIME_STOP_NO_CHARGES_KEY = "hud.sparkdlc.dio.time_stop.no_charges";
    public static final String FEEDS_KEY = "hud.sparkdlc.dio.feeds";
    public static final String CARNIVAL_READY_KEY = "hud.sparkdlc.dio.final_carnival.ready";
    public static final String CARNIVAL_ACTIVE_KEY = "hud.sparkdlc.dio.final_carnival.active";
    public static final String FEED_HINT_KEY = "hud.sparkdlc.dio.feed.hint";
    public static final String FEEDING_KEY = "hud.sparkdlc.dio.feed.feeding";

    public static final int READY_COLOR = 0xFF000000 | DioRules.ROLE_COLOR;
    public static final int IDLE_COLOR = 0xFF8C99A6;
    public static final int CARNIVAL_COLOR = 0xFFE0303A;
    public static final int HINT_COLOR = 0xFFFFFFFF;
    /** The hint's top edge, below the crosshair. / 提示的上沿，位于准星下方。 */
    public static final int HINT_OFFSET_Y = 12;

    private DioHudRules() {
    }

    /**
     * One row: its key, whether the first argument is the ability-key text, the counted-down seconds (negative =
     * none) and a second number (negative = none).
     * 一行：翻译键、第一个参数是否为技能键文本、倒数的秒数（负数 = 没有）以及第二个数字（负数 = 没有）。
     */
    public record Line(String key, boolean keyHint, int seconds, int count, int color) {
    }

    /**
     * Drawn only on Dio's own client while he is playing and alive, in an ACTIVE round once Wathe's round-start fade
     * is over, with Wathe's train HUD shown and F1 off, and never while a Taotie has swallowed him.
     * 仅在迪奥本人的客户端、其参与对局且存活时绘制：ACTIVE 回合、Wathe 开局渐变结束之后、Wathe 列车 HUD 显示且未按 F1，
     * 被饕餮吞下时不绘制。
     */
    public static boolean showsHud(boolean hudHidden, boolean gameActive, int fade, boolean trainHudActive,
                                   boolean dio, boolean playingAndAlive, boolean swallowed) {
        return !hudHidden && gameActive && fade <= 0 && trainHudActive && dio && playingAndAlive && !swallowed;
    }

    /** The lower row: the time stop's cooldown first, then its charges. / 下行：先看时停冷却，再看次数。 */
    public static Line timeStopLine(int cooldownTicks, int charges) {
        int shown = Math.max(0, charges);
        if (cooldownTicks > 0) {
            return new Line(TIME_STOP_COOLDOWN_KEY, false, TickTime.ceilSeconds(cooldownTicks), shown, IDLE_COLOR);
        }
        if (shown <= 0) {
            return new Line(TIME_STOP_NO_CHARGES_KEY, false, -1, -1, IDLE_COLOR);
        }
        return new Line(TIME_STOP_READY_KEY, true, -1, shown, READY_COLOR);
    }

    /** The upper row: the running Carnival, else the feeds (and whether the Carnival waits). / 上行：进行中的狂欢，否则是吸食次数（以及狂欢是否已备好）。 */
    public static Line carnivalLine(int carnivalTicks, boolean carnivalActive, boolean carnivalReady, int feeds) {
        if (carnivalActive) {
            return new Line(CARNIVAL_ACTIVE_KEY, false, TickTime.ceilSeconds(Math.max(0, carnivalTicks)), -1,
                    CARNIVAL_COLOR);
        }
        return new Line(carnivalReady ? CARNIVAL_READY_KEY : FEEDS_KEY, false, -1, Math.max(0, feeds),
                carnivalReady ? CARNIVAL_COLOR : IDLE_COLOR);
    }

    /**
     * The "feed" hint: Dio, not feeding already, an empty main hand, looking at a body nobody fed on, in reach. The
     * server checks all of it again, and what makes a body real besides.
     * “吸食”提示：迪奥、尚未在吸食、主手为空、正看着一具没被吸食过的尸体，且在距离之内。服务端会重新检查这一切，以及尸体是否
     * 真实。
     */
    public static boolean showsFeedHint(boolean feeding, boolean emptyMainHand, boolean lookingAtBody, boolean fed,
                                        double distanceSquared) {
        return !feeding && emptyMainHand && lookingAtBody && !fed
                && distanceSquared <= DioRules.FEED_RANGE * DioRules.FEED_RANGE;
    }

    public static int rowX(int scaledWidth, int textWidth) {
        return FiendDashHudRules.rowX(scaledWidth, textWidth);
    }

    /**
     * Top y of corner row {@code index} (0 = the corner slot, 1 = the row above), with the shared corner layout: both
     * rows lift above the hotbar together when the widest would overlap it.
     * 第 {@code index} 行的顶部 y（0 = 角落位，1 = 上一行），使用共享的角落布局：最宽的一行会与快捷栏重叠时，两行一同抬升到
     * 快捷栏之上。
     */
    public static int rowY(int index, int scaledWidth, int scaledHeight, int widestMeasuredWidth, int fontHeight) {
        int lower = FiendDashHudRules.rowY(scaledWidth, scaledHeight, widestMeasuredWidth, fontHeight, false);
        return lower - Math.max(0, index) * (fontHeight + FiendDashHudRules.ROW_GAP);
    }

    public static int measuredSeconds(int seconds) {
        return seconds < 0 ? seconds : FiendDashHudRules.measuredSeconds(seconds);
    }
}
