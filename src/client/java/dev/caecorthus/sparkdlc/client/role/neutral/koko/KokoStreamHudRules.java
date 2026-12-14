package dev.caecorthus.sparkdlc.client.role.neutral.koko;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.util.TickTime;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure presentation rules of Koko's owner-only rows in the bottom-right corner, top to bottom: her traffic against the
 * round's win threshold (once reached, latched, "reached: you win with the winning side", owner 2026-12-13); her stream ("live · game", "available in N s", "needs 60 mana", "ready (press G)"); "cheered:
 * the next stream is hard" while she holds the mark; the 15 s "see everyone" countdown after a successful stream; her
 * corpse stream ("available in N s" / "ready"); her split-screen viewers; and her Speed III ("locked until N traffic",
 * "off (press N)", "on (press N)"). Inputs are the local player's own synced state only (her {@code KokoComponent}
 * against the client world clock, her mana, the round roster for the thresholds, the game of her own open stream), so
 * the rows never leak another player and never decide anything: the server alone starts a stream, a corpse stream or
 * the speed. They take the Fiend Dash line's corner layout (5 px padding, one row up over an occupied shared skill
 * line, lifted above the hotbar column at narrow GUI widths) and stack upwards from it; her mana stays in the shared
 * top-right mana row. Role-owned presentation; never the witch skill inventory panel and never the action bar. No
 * Minecraft client types, so it is unit-testable.
 * 可可右下角仅本人可见各行的纯展示规则，自上而下：流量与本局获胜阈值（达到后锁存，显示“已达标：随获胜方一同获胜”，所有者
 * 2026-12-13）；直播（“直播中 · 游戏”“N 秒后可用”“需要 60 魔力”
 * “就绪（按 G）”）；持有应援标记时的“应援中：下次直播为困难”；直播成功后 15 秒的“全员透视”倒计时；尸体直播（“N 秒后可用”/
 * “就绪”）；分屏观众人数；速度 III（“流量达到 N 解锁”“关闭（按 N）”“开启（按 N）”）。输入只有本地玩家自己的同步状态（依据
 * 客户端世界时钟读取的 KokoComponent、魔力、用于阈值的本局名单、她自己打开的直播的游戏），因此这些行不会泄露其他玩家，也不做
 * 任何判定：直播、尸体直播与速度是否生效只由服务端决定。沿用魔人疾驰行的角落布局（5 像素边距、共享技能行被占用时上移一行、
 * GUI 较窄时抬升到快捷栏列之上）并由此向上堆叠；她的魔力仍显示在右上角的共享魔力行。属于职业自有展示，从不使用魔女技能背包
 * 面板，也从不使用动作栏。不含 Minecraft 客户端类型，可做单元测试。
 */
public final class KokoStreamHudRules {
    public static final String TRAFFIC_KEY = "hud.sparkdlc.koko.traffic";
    /**
     * The traffic row once her threshold was reached this round: she now wins with the winning side.
     * 本局达到过阈值后的流量行：她现在会随获胜方一同获胜。
     */
    public static final String TRAFFIC_REACHED_KEY = "hud.sparkdlc.koko.traffic_reached";
    public static final String LIVE_KEY = "hud.sparkdlc.koko.stream.live";
    /** Live, but this client has not seen the game yet (no open packet). / 直播中，但本客户端尚未得知游戏。 */
    public static final String LIVE_UNKNOWN_KEY = "hud.sparkdlc.koko.stream.live_unknown";
    public static final String COOLDOWN_KEY = "hud.sparkdlc.koko.stream.cooldown";
    public static final String NO_MANA_KEY = "hud.sparkdlc.koko.stream.no_mana";
    public static final String READY_KEY = "hud.sparkdlc.koko.stream.ready";
    public static final String CHEERED_KEY = "hud.sparkdlc.koko.cheered";
    public static final String INSTINCT_ALL_KEY = "hud.sparkdlc.koko.instinct_all";
    public static final String CORPSE_COOLDOWN_KEY = "hud.sparkdlc.koko.corpse.cooldown";
    public static final String CORPSE_READY_KEY = "hud.sparkdlc.koko.corpse.ready";
    public static final String VIEWERS_KEY = "hud.sparkdlc.koko.viewers";
    public static final String SPEED_LOCKED_KEY = "hud.sparkdlc.koko.speed.locked";
    public static final String SPEED_OFF_KEY = "hud.sparkdlc.koko.speed.off";
    public static final String SPEED_ON_KEY = "hud.sparkdlc.koko.speed.on";
    /** Opaque Koko identity colour (ready, live, traffic, active states). / 不透明的可可身份色（就绪、直播中、流量、生效状态）。 */
    public static final int READY_COLOR = 0xFF000000 | KokoRules.COLOR;
    /** The muted grey of the other roles' cooldown lines; also locked and unavailable states. / 与其他职业冷却行相同的灰色。 */
    public static final int COOLDOWN_COLOR = FiendDashHudRules.COOLDOWN_COLOR;
    /** The cheered mark: a warm rose, so "the next stream is hard" stands out. / 应援标记：暖玫瑰色，使“下次直播为困难”醒目。 */
    public static final int CHEERED_COLOR = 0xFFFF7A9C;
    /** Traffic is measured at four digits, so the row does not shift when it reaches 1000. / 流量按四位数测量。 */
    public static final int MEASURE_TRAFFIC = 1000;
    /** Viewer counts are measured at two digits. / 观众人数按两位数测量。 */
    public static final int MEASURE_COUNT = 10;
    private static final int ROW_GAP = 2;

    private KokoStreamHudRules() {
    }

    /** Which corner row a line is; one text cache per row. / 一行属于哪个角落行；每行一个文本缓存。 */
    public enum Slot { TRAFFIC, STREAM, CHEERED, INSTINCT_ALL, CORPSE, VIEWERS, SPEED }

    /** What the line's translation arguments are. / 该行的翻译参数是什么。 */
    public enum Argument {
        /** No argument. / 无参数。 */
        NONE,
        /** A key's display text (see {@link KeyHint}). / 按键的显示文本（见 KeyHint）。 */
        KEY,
        /** A countdown in whole seconds. / 整秒倒计时。 */
        SECONDS,
        /** A fixed mana amount. / 固定的魔力数值。 */
        MANA,
        /** Her traffic and the round's win threshold ({@link Line#goal}). / 她的流量与本局获胜阈值。 */
        TRAFFIC,
        /** A plain number (viewers, the speed threshold). / 普通数字（观众数、速度阈值）。 */
        COUNT,
        /** The translated game name ({@link Line#gameKey}). / 翻译后的游戏名（gameKey）。 */
        GAME
    }

    /** Which key a {@link Argument#KEY} line names. / KEY 行显示的是哪个按键。 */
    public enum KeyHint { NONE, ABILITY, ROLE_SKILL_2 }

    /**
     * A row: its slot, translation key, the kind of its argument, that argument's number, colour, for the traffic row
     * the round's win threshold (0 elsewhere), for the live row the game's translation key, and the key it names.
     * Everything the text depends on is part of the record, so the cached text is rebuilt when any of it changes.
     * 一行：所属行位、翻译键、参数类别、该参数的数值、颜色，流量行的本局获胜阈值（其余为 0），直播行的游戏翻译键，以及它显示的
     * 按键。文本依赖的一切都在记录里，因此其中任何一项变化时缓存的文本都会重建。
     */
    public record Line(Slot slot, String key, Argument argument, int value, int color, int goal,
                       @Nullable String gameKey, KeyHint keyHint) {
        static Line of(Slot slot, String key, Argument argument, int value, int color) {
            return new Line(slot, key, argument, value, color, 0, null, KeyHint.NONE);
        }

        static Line withKey(Slot slot, String key, KeyHint keyHint, int color) {
            return new Line(slot, key, Argument.KEY, 0, color, 0, null, keyHint);
        }
    }

    /**
     * Everything the rows read, already taken from her synced state. {@code liveGameKey} is the game of her own open
     * stream (null when this client has not seen it); tick counts are remaining ticks (0 = none).
     * 各行读取的全部数据，已从她的同步状态取出。liveGameKey 是她自己打开的直播的游戏（本客户端尚未得知时为 null）；刻数均为剩余
     * 刻数（0 表示没有）。
     */
    public record State(int traffic, int winTraffic, boolean winReached, int speedTraffic, boolean live,
                        @Nullable String liveGameKey,
                        int streamCooldownTicks, boolean hasManaSystem, int mana, boolean cheered,
                        int instinctAllTicks, int corpseCooldownTicks, int viewers, boolean speedUnlocked,
                        boolean speedOn) {
    }

    /**
     * Drawn only on Koko's own client while she is playing and alive (so never as a spectator), in an ACTIVE round
     * once Wathe's round-start fade is over, with Wathe's train HUD shown and F1 off, and never while a Taotie has
     * swallowed her (the server refuses a swallowed stream).
     * 仅在可可自己的客户端上、其参与且存活（因此旁观时从不绘制）、回合为 ACTIVE 且 Wathe 开局淡入结束、Wathe 列车 HUD 显示
     * 且未按 F1 时绘制；被饕餮吞下时从不绘制（服务端拒绝被吞下时的直播）。
     */
    public static boolean showsHud(boolean hudHidden, boolean gameActive, int fade, boolean trainHudActive,
                                   boolean koko, boolean playingAndAlive, boolean swallowed) {
        return !hudHidden && gameActive && fade <= 0 && trainHudActive && koko && playingAndAlive && !swallowed;
    }

    /** Whole seconds, rounded up, never negative. / 向上取整的整秒数，不为负。 */
    public static int seconds(int ticks) {
        return TickTime.ceilSeconds(ticks);
    }

    /**
     * The rows, top to bottom. The cheered and "see everyone" rows appear only while they apply; every other row is
     * always there, so the column keeps its height.
     * 各行，自上而下。应援行与“全员透视”行只在生效时出现；其余各行始终存在，使这一列高度稳定。
     */
    public static List<Line> lines(State state) {
        List<Line> lines = new ArrayList<>(7);
        lines.add(trafficLine(state.traffic(), state.winTraffic(), state.winReached()));
        lines.add(streamLine(state.live(), state.liveGameKey(), state.streamCooldownTicks(), state.hasManaSystem(),
                state.mana()));
        if (state.cheered()) {
            lines.add(Line.of(Slot.CHEERED, CHEERED_KEY, Argument.NONE, 0, CHEERED_COLOR));
        }
        if (state.instinctAllTicks() > 0) {
            lines.add(Line.of(Slot.INSTINCT_ALL, INSTINCT_ALL_KEY, Argument.SECONDS, seconds(state.instinctAllTicks()),
                    READY_COLOR));
        }
        lines.add(corpseLine(state.live(), state.corpseCooldownTicks()));
        lines.add(Line.of(Slot.VIEWERS, VIEWERS_KEY, Argument.COUNT, Math.max(0, state.viewers()),
                state.viewers() > 0 ? READY_COLOR : COOLDOWN_COLOR));
        lines.add(speedLine(state.speedUnlocked(), state.speedOn(), state.speedTraffic()));
        return lines;
    }

    /**
     * The traffic row: "traffic N / threshold", and once the threshold was reached this round (latched, whatever she
     * spent since) "traffic N / threshold · reached: you win with the winning side". She never wins alone.
     * 流量行：“流量 N / 阈值”；本局达到过阈值后（锁存，无论之后花掉多少）为“流量 N / 阈值 · 已达标：随获胜方一同获胜”。她从不
     * 独自获胜。
     */
    public static Line trafficLine(int traffic, int winTraffic, boolean winReached) {
        return new Line(Slot.TRAFFIC, winReached ? TRAFFIC_REACHED_KEY : TRAFFIC_KEY, Argument.TRAFFIC,
                Math.max(0, traffic), READY_COLOR, winTraffic, null, KeyHint.NONE);
    }

    /**
     * The stream row, in priority order: live (the game when known), cooling down (every end starts the 30 s cooldown,
     * the deal the 60 s opening one), ready without {@link KokoRules#STREAM_MANA} mana, ready.
     * 直播行，按优先级：直播中（已知时显示游戏）、冷却中（每次结束开始 30 秒冷却，发牌时为开局 60 秒）、就绪但魔力不足
     * {@link KokoRules#STREAM_MANA}、就绪。
     */
    public static Line streamLine(boolean live, @Nullable String liveGameKey, int cooldownTicks, boolean hasManaSystem,
                                  int mana) {
        if (live) {
            return liveGameKey == null
                    ? Line.of(Slot.STREAM, LIVE_UNKNOWN_KEY, Argument.NONE, 0, READY_COLOR)
                    : new Line(Slot.STREAM, LIVE_KEY, Argument.GAME, 0, READY_COLOR, 0, liveGameKey, KeyHint.NONE);
        }
        if (cooldownTicks > 0) {
            return Line.of(Slot.STREAM, COOLDOWN_KEY, Argument.SECONDS, seconds(cooldownTicks), COOLDOWN_COLOR);
        }
        if (!hasManaSystem || mana < KokoRules.STREAM_MANA) {
            return Line.of(Slot.STREAM, NO_MANA_KEY, Argument.MANA, KokoRules.STREAM_MANA, COOLDOWN_COLOR);
        }
        return Line.withKey(Slot.STREAM, READY_KEY, KeyHint.ABILITY, READY_COLOR);
    }

    /**
     * The corpse stream row: its own cooldown, else ready; greyed while live, when the server refuses it.
     * 尸体直播行：自身的冷却，否则就绪；直播期间服务端会拒绝，因此显示为灰色。
     */
    public static Line corpseLine(boolean live, int corpseCooldownTicks) {
        if (corpseCooldownTicks > 0) {
            return Line.of(Slot.CORPSE, CORPSE_COOLDOWN_KEY, Argument.SECONDS, seconds(corpseCooldownTicks),
                    COOLDOWN_COLOR);
        }
        return Line.of(Slot.CORPSE, CORPSE_READY_KEY, Argument.NONE, 0, live ? COOLDOWN_COLOR : READY_COLOR);
    }

    /**
     * The Speed III row: locked until {@code speedTraffic}, then off or on, toggled with her Role Skill 2 key.
     * 速度 III 行：流量达到 speedTraffic 前为锁定，之后为关闭或开启，用她的“职业技能 2”键切换。
     */
    public static Line speedLine(boolean unlocked, boolean on, int speedTraffic) {
        if (!unlocked) {
            return Line.of(Slot.SPEED, SPEED_LOCKED_KEY, Argument.COUNT, speedTraffic, COOLDOWN_COLOR);
        }
        return on ? Line.withKey(Slot.SPEED, SPEED_ON_KEY, KeyHint.ROLE_SKILL_2, READY_COLOR)
                : Line.withKey(Slot.SPEED, SPEED_OFF_KEY, KeyHint.ROLE_SKILL_2, COOLDOWN_COLOR);
    }

    /** Left x of a right-aligned row. / 右对齐行的左侧 x。 */
    public static int rowX(int scaledWidth, int textWidth) {
        return FiendDashHudRules.rowX(scaledWidth, textWidth);
    }

    /**
     * Top y of the bottom row, with the shared corner layout (see {@link FiendDashHudRules#rowY}). All rows are
     * measured together, so a wide row lifts the whole column.
     * 最下面一行的顶部 y，使用共享的角落布局（见 {@link FiendDashHudRules#rowY}）。所有行一起测量，因此较宽的一行会让整列一同
     * 抬升。
     */
    public static int bottomRowY(int scaledWidth, int scaledHeight, int measuredWidth, int fontHeight,
                                 boolean sharedLineOccupied) {
        return FiendDashHudRules.rowY(scaledWidth, scaledHeight, measuredWidth, fontHeight, sharedLineOccupied);
    }

    /** Top y of the row {@code rowsAbove} rows above the bottom one. / 位于最下行之上 rowsAbove 行的那一行的顶部 y。 */
    public static int rowY(int bottomRowY, int rowsAbove, int fontHeight) {
        return bottomRowY - rowsAbove * (fontHeight + ROW_GAP);
    }

    /**
     * The number a row is measured with: a countdown at {@link FiendDashHudRules#MEASURE_SECONDS} or more, traffic at
     * {@link #MEASURE_TRAFFIC} or more and a count at {@link #MEASURE_COUNT} or more, so the lift decision does not flip
     * as a digit comes or goes.
     * 测量行宽所用的数值：倒计时按不少于 {@link FiendDashHudRules#MEASURE_SECONDS}、流量按不少于 {@link #MEASURE_TRAFFIC}、
     * 人数按不少于 {@link #MEASURE_COUNT} 测量，使抬升判断不会因数字位数变化而来回跳动。
     */
    public static int measuredValue(Line line) {
        return switch (line.argument()) {
            case SECONDS -> FiendDashHudRules.measuredSeconds(line.value());
            case TRAFFIC -> Math.max(line.value(), MEASURE_TRAFFIC);
            case COUNT -> Math.max(line.value(), MEASURE_COUNT);
            default -> line.value();
        };
    }
}
