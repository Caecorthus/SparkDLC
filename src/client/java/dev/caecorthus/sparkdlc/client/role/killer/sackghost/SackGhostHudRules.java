/*
 * Derived from StarRailExpress SackGhostClient (renderRoleHud) and SackGhostEffects (renderVeil) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.util.TickTime;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure presentation rules of the Sack Ghost's own HUD (no Minecraft client class, so a server game test can call
 * them): what is shown, in which words, colour and place. Four pieces, all owner-only and read from the owner-synced
 * {@code sparkdlc:sack_ghost_player} component:
 * <ul>
 *   <li>the bottom-right corner, skill cooldowns only (owner 2026-12-09): the draw row (ability key) and, from stage 3,
 *   the realm row (Role Skill 2) below it; the two rows use the shared corner layout and lift above the hotbar
 *   together;</li>
 *   <li>the status panel on the left edge, vertically centred between the top-left corner block and the bottom-left
 *   effect row: stage and progress, arts carried, substitute death, Shroud, Echo and the crosshair target;</li>
 *   <li>the gun warning at one fifth of the screen height, with the double-size sign when a gun is in hand;</li>
 *   <li>the Veil's cover: two black hands closing from both screen sides.</li>
 * </ul>
 * The client only shows what the server synced; it decides nothing.
 * 布袋鬼自有 HUD 的纯展示规则（不含 Minecraft 客户端类，服务端游戏测试可以直接调用）：显示什么、用什么文字、颜色和位置。共四部分，
 * 都仅本人可见，读取只同步给本人的 {@code sparkdlc:sack_ghost_player} 组件：
 * <ul>
 *   <li>右下角，只放技能冷却（所有者 2026-12-09）：抽取行（技能键），3 阶段起其下方是里世界行（职业技能 2）；两行使用共享的角落
 *   布局，并一同抬升到快捷栏之上；</li>
 *   <li>左侧边缘的状态面板，在左上角区块与左下角效果行之间垂直居中：阶段与进度、携带的诡物、替死、隐身、回响与准星目标；</li>
 *   <li>屏幕五分之一高度处的枪械警示，有人手持枪时再加一个两倍大的“危”；</li>
 *   <li>鬼遮眼的遮挡：两只黑手从屏幕两侧合拢。</li>
 * </ul>
 * 客户端只展示服务端同步的内容，不做任何判定。
 */
public final class SackGhostHudRules {
    // ---- Keys / 翻译键 ----
    public static final String DRAW_READY_KEY = "hud.sparkdlc.sack_ghost.draw.ready";
    public static final String DRAW_COOLDOWN_KEY = "hud.sparkdlc.sack_ghost.draw.cooldown";
    public static final String REALM_READY_KEY = "hud.sparkdlc.sack_ghost.realm.ready";
    public static final String REALM_COOLDOWN_KEY = "hud.sparkdlc.sack_ghost.realm.cooldown";
    public static final String REALM_ACTIVE_KEY = "hud.sparkdlc.sack_ghost.realm.active";
    public static final String STAGE_KEY = "hud.sparkdlc.sack_ghost.panel.stage";
    public static final String STAGE_MAX_KEY = "hud.sparkdlc.sack_ghost.panel.stage_max";
    /** The stage alone, where it follows the clock (Rain-Prayer Village). / 仅显示阶段，用于阶段跟随时钟之处（祈雨村）。 */
    public static final String STAGE_ONLY_KEY = "hud.sparkdlc.sack_ghost.panel.stage_only";
    public static final String ARTS_KEY = "hud.sparkdlc.sack_ghost.panel.arts";
    public static final String ESCAPE_READY_KEY = "hud.sparkdlc.sack_ghost.panel.escape.ready";
    public static final String ESCAPE_COOLDOWN_KEY = "hud.sparkdlc.sack_ghost.panel.escape.cooldown";
    public static final String ESCAPE_ACTIVE_KEY = "hud.sparkdlc.sack_ghost.panel.escape.active";
    public static final String SHROUD_KEY = "hud.sparkdlc.sack_ghost.panel.shroud";
    public static final String ECHO_KEY = "hud.sparkdlc.sack_ghost.panel.echo";
    public static final String TARGET_KEY = "hud.sparkdlc.sack_ghost.panel.target";
    public static final String TARGET_VIRTUAL_KEY = "hud.sparkdlc.sack_ghost.panel.target_virtual";
    public static final String TARGET_NO_MOOD_KEY = "hud.sparkdlc.sack_ghost.panel.target_no_mood";
    public static final String STATE_MARKED_KEY = "hud.sparkdlc.sack_ghost.panel.state.marked";
    public static final String STATE_STRIKE_KEY = "hud.sparkdlc.sack_ghost.panel.state.strike";
    public static final String STATE_STRIKE_VIRTUAL_KEY = "hud.sparkdlc.sack_ghost.panel.state.strike_virtual";
    public static final String STATE_DEVOUR_KEY = "hud.sparkdlc.sack_ghost.panel.state.devour";
    public static final String STATE_NEED_SAN_KEY = "hud.sparkdlc.sack_ghost.panel.state.need_san";
    public static final String THREAT_KEY = "hud.sparkdlc.sack_ghost.threat";
    public static final String THREAT_BODY_KEY = "hud.sparkdlc.sack_ghost.threat.body";
    public static final String THREAT_BODY_HELD_KEY = "hud.sparkdlc.sack_ghost.threat.body_held";
    public static final String DANGER_KEY = "hud.sparkdlc.sack_ghost.threat.danger";

    // ---- Colours (StarRailExpress's panel) / 颜色（沿用 StarRailExpress 的面板） ----
    /** Stage row and a ready corner row. / 阶段行与就绪的角落行。 */
    public static final int STAGE_COLOR = 0xFFE7B3E5;
    public static final int STOCK_COLOR = 0xFFE1D6E8;
    public static final int IDLE_COLOR = 0xFFC3B8D0;
    /** The shade is running, or the realm is open. / 鬼影进行中，或里世界开启中。 */
    public static final int ACTIVE_COLOR = 0xFFFF9A97;
    /** Echo return window and the target line. / 回响返回窗口与目标行。 */
    public static final int TARGET_COLOR = 0xFFFFBC9E;
    /** Same muted grey as the other corner cooldown lines. / 与其他角落冷却行相同的灰色。 */
    public static final int COOLDOWN_COLOR = FiendDashHudRules.COOLDOWN_COLOR;
    public static final int PANEL_BACKGROUND = 0x68140D1D;
    public static final int PANEL_STRIPE = 0xC09A3454;
    public static final int BAR_BACKGROUND = 0x80332336;
    public static final int BAR_COLOR = 0xFFB44865;
    public static final int THREAT_COLOR = 0xFFFF7777;
    public static final int DANGER_COLOR = 0xFFFF2020;
    /** The Veil's hands: near-black, alpha 245 at full cover. / 鬼遮眼的黑手：近黑色，完全遮挡时透明度 245。 */
    public static final int VEIL_RGB = 0x030207;
    public static final int VEIL_ALPHA = 245;

    // ---- Panel geometry / 面板几何 ----
    public static final int PANEL_LEFT = 6;
    public static final int PANEL_PADDING = 4;
    public static final int PANEL_LINE_GAP = 2;
    /** The 2 px progress bar under the stage row, with its spacing. / 阶段行下方 2 像素的进度条及其间距。 */
    public static final int BAR_HEIGHT = 2;
    public static final int BAR_BLOCK = 5;
    public static final int PANEL_MIN_WIDTH = 80;
    public static final int PANEL_MAX_WIDTH = 210;
    /** The panel never takes more than this share of the screen width. / 面板宽度不超过屏幕宽度的这个比例。 */
    public static final float PANEL_MAX_SCREEN_SHARE = 0.36F;
    /** Kept clear above (top-left corner block) and below (effect row). / 与上方左上角区块、下方效果行保持的间距。 */
    public static final int PANEL_CLEARANCE = 6;
    /** Smaller at GUI scale 3 and above, as StarRailExpress. / GUI 缩放 3 及以上时缩小，与 StarRailExpress 相同。 */
    public static final float PANEL_SMALL_SCALE = 0.75F;

    // ---- Warning and Veil / 警示与鬼遮眼 ----
    public static final int THREAT_MIN_Y = 12;
    /**
     * Blank rows between two things stacked at the top centre (compass, realm timer panel, gun warning).
     * 顶部正中上下排列的两样内容（罗盘、里世界倒计时面板、枪械警示）之间的空白行数。
     */
    public static final int TOP_CENTRE_GAP = 3;
    public static final int THREAT_SIDE_MARGIN = 8;
    public static final int DANGER_OFFSET_Y = 14;
    public static final float DANGER_SCALE = 2.0F;
    /** The hands close over this many ticks and let go over the last few. / 黑手用这么多刻合拢，并在最后几刻松开。 */
    public static final int VEIL_CLOSE_TICKS = 12;
    public static final int VEIL_RELEASE_TICKS = 5;
    /** A count rising by at most this is a sync correction, not a new Veil. / 计数上升不超过它时视为同步修正而非新的鬼遮眼。 */
    public static final int VEIL_RESYNC_SLACK = 10;

    private SackGhostHudRules() {
    }

    /** Which key name a line's first argument is. / 一行的第一个参数是哪个按键的名称。 */
    public enum KeyHint {
        NONE,
        /** The shared ability key (G by default). / 共享技能键（默认 G）。 */
        ABILITY,
        /** Role Skill 2 (N by default). / 职业技能 2（默认 N）。 */
        SECONDARY
    }

    /**
     * One HUD line: translation key, the key name it starts with (if any), up to three numbers, and an optional
     * nested translation appended as the last argument (the target line's state word).
     * 一行 HUD：翻译键、开头的按键名（如果有）、至多三个数字，以及可选的、作为最后一个参数的嵌套翻译（目标行的状态词）。
     */
    public record Line(String key, KeyHint keyHint, List<Integer> numbers, @Nullable String stateKey, int color) {
        public Line {
            numbers = List.copyOf(numbers);
        }

        static Line of(String key, int color, Integer... numbers) {
            return new Line(key, KeyHint.NONE, List.of(numbers), null, color);
        }

        static Line keyed(String key, KeyHint hint, int color) {
            return new Line(key, hint, List.of(), null, color);
        }
    }

    /**
     * The synced state the HUD reads; {@code arts} is counted over the local inventory and cursor.
     * HUD 读取的同步状态；{@code arts} 由本地背包与鼠标上的物品统计。
     */
    public record State(int stage, float fear, int population, int drawCooldown, int realmCooldown, boolean realmOpen,
                        int realmRemaining, int markCount, int escapeCooldown, int escapeRemaining,
                        int shroudRemaining, int echoRemaining, int arts, int threat, boolean bodyThreat) {
    }

    /**
     * The crosshair target as the ghost's target line knows it: {@code known} false when the aimed player is not on
     * the line (not an enemy, or beyond 64 blocks); {@code san} below 0 = no real mood, then {@code virtualHealth};
     * {@code marked} = this realm has marked it.
     * 布袋鬼目标行所知的准星目标：瞄准的玩家不在目标行上（不是敌人，或超过 64 格）时 {@code known} 为 false；{@code san} 小于 0
     * 表示没有真实心情值，此时看 {@code virtualHealth}；{@code marked} 表示本次里世界已标记它。
     */
    public record Target(boolean known, int san, int virtualHealth, boolean marked) {
        public static final Target NONE = new Target(false, 0, 0, false);

        public Target(boolean known, int san, int virtualHealth) {
            this(known, san, virtualHealth, false);
        }
    }

    /**
     * Drawn only on the Sack Ghost's own client while it is playing and alive in an ACTIVE round the server started
     * for it (stage above 0), once Wathe's round-start fade is over, with Wathe's train HUD shown and F1 off, and never
     * while a Taotie has swallowed it.
     * 仅在布袋鬼自己的客户端上绘制：其参与且存活、回合为 ACTIVE 且服务端已为它启动本局（阶段大于 0）、Wathe 开局淡入结束、
     * Wathe 列车 HUD 显示且未按 F1；被饕餮吞下时从不绘制。
     */
    public static boolean showsHud(boolean hudHidden, boolean gameActive, int fade, boolean trainHudActive,
                                   boolean sackGhost, boolean playingAndAlive, boolean swallowed, int stage) {
        return !hudHidden && gameActive && fade <= 0 && trainHudActive && sackGhost && playingAndAlive && !swallowed
                && stage > SackGhostRules.STAGE_NOT_STARTED;
    }

    // ---- Corner rows / 角落两行 ----

    /** The draw row: the key hint when ready, else the seconds left. / 抽取行：就绪时为按键提示，否则为剩余秒数。 */
    public static Line drawRow(int drawCooldownTicks) {
        if (drawCooldownTicks > 0) {
            return Line.of(DRAW_COOLDOWN_KEY, COOLDOWN_COLOR, TickTime.ceilSeconds(drawCooldownTicks));
        }
        return Line.keyed(DRAW_READY_KEY, KeyHint.ABILITY, STAGE_COLOR);
    }

    /**
     * The realm row: none below stage 3; while open the seconds left and the mark count; else the cooldown seconds or
     * the key hint.
     * 里世界行：3 阶段以下没有；开启时为剩余秒数与标记人数；否则为冷却秒数或按键提示。
     */
    public static @Nullable Line realmRow(int stage, boolean realmOpen, int realmRemainingTicks, int markCount,
                                          int realmCooldownTicks) {
        if (!SackGhostRules.realmUnlocked(stage)) {
            return null;
        }
        if (realmOpen) {
            return Line.of(REALM_ACTIVE_KEY, ACTIVE_COLOR, TickTime.ceilSeconds(realmRemainingTicks),
                    Math.max(0, markCount));
        }
        if (realmCooldownTicks > 0) {
            return Line.of(REALM_COOLDOWN_KEY, COOLDOWN_COLOR, TickTime.ceilSeconds(realmCooldownTicks));
        }
        return Line.keyed(REALM_READY_KEY, KeyHint.SECONDARY, STAGE_COLOR);
    }

    /**
     * The corner's rows from the bottom up: the realm row (when there is one) in the corner slot and the draw row
     * above it; the draw row alone takes the corner slot.
     * 角落各行，自下而上：有里世界行时它占角落位、抽取行在其上方；只有抽取行时由它占角落位。
     */
    public static List<Line> cornerRows(State state) {
        Line draw = drawRow(state.drawCooldown());
        Line realm = realmRow(state.stage(), state.realmOpen(), state.realmRemaining(), state.markCount(),
                state.realmCooldown());
        return realm == null ? List.of(draw) : List.of(realm, draw);
    }

    /** Left x of a right-aligned corner row. / 右对齐角落行的左侧 x。 */
    public static int rowX(int scaledWidth, int textWidth) {
        return FiendDashHudRules.rowX(scaledWidth, textWidth);
    }

    /**
     * Top y of corner row {@code index} (0 = the corner slot, 1 = the row above), with the shared corner layout: all
     * rows lift above the hotbar together when the widest would overlap it.
     * 第 {@code index} 行角落行的顶部 y（0 = 角落位，1 = 上一行），使用共享的角落布局：最宽的一行会与快捷栏重叠时，各行一同
     * 抬升到快捷栏之上。
     */
    public static int rowY(int index, int scaledWidth, int scaledHeight, int widestMeasuredWidth, int fontHeight) {
        int lower = FiendDashHudRules.rowY(scaledWidth, scaledHeight, widestMeasuredWidth, fontHeight, false);
        return lower - Math.max(0, index) * (fontHeight + FiendDashHudRules.ROW_GAP);
    }

    // ---- Status panel / 状态面板 ----

    /**
     * The panel's lines, top to bottom. The first is always the stage row (the progress bar hangs under it).
     * 面板各行，自上而下。第一行总是阶段行（进度条挂在它下面）。
     */
    public static List<Line> panelLines(State state, Target target) {
        List<Line> lines = new ArrayList<>(6);
        int fear = Float.isFinite(state.fear()) ? Math.max(0, (int) state.fear()) : 0;
        if (state.stage() >= SackGhostRules.MAX_STAGE) {
            lines.add(Line.of(STAGE_MAX_KEY, STAGE_COLOR, state.stage(), fear));
        } else {
            lines.add(Line.of(STAGE_KEY, STAGE_COLOR, state.stage(), fear,
                    SackGhostRules.stageThreshold(Math.max(SackGhostRules.MIN_STAGE, state.stage()) + 1,
                            state.population())));
        }
        lines.add(Line.of(ARTS_KEY, STOCK_COLOR, Math.max(0, state.arts()), SackGhostRules.MAX_ART_ITEMS));
        if (state.escapeRemaining() > 0) {
            lines.add(Line.of(ESCAPE_ACTIVE_KEY, ACTIVE_COLOR, TickTime.ceilSeconds(state.escapeRemaining())));
        } else if (state.escapeCooldown() > 0) {
            lines.add(Line.of(ESCAPE_COOLDOWN_KEY, IDLE_COLOR, TickTime.ceilSeconds(state.escapeCooldown())));
        } else {
            lines.add(Line.of(ESCAPE_READY_KEY, IDLE_COLOR));
        }
        if (state.shroudRemaining() > 0) {
            lines.add(Line.of(SHROUD_KEY, IDLE_COLOR, TickTime.ceilSeconds(state.shroudRemaining())));
        }
        if (state.echoRemaining() > 0) {
            lines.add(Line.of(ECHO_KEY, TARGET_COLOR, TickTime.ceilSeconds(state.echoRemaining())));
        }
        Line targetLine = targetLine(target, state.realmOpen());
        if (targetLine != null) {
            lines.add(targetLine);
        }
        return lines;
    }

    /** The stage row without its sanity count. / 不含心情值计数的阶段行。 */
    public static Line stageOnlyLine(State state) {
        return Line.of(STAGE_ONLY_KEY, STAGE_COLOR, state.stage());
    }

    /**
     * The crosshair target's line. In the realm a marked target reads "marked" (the mark is synced with the target
     * line); otherwise a real-mood target reads "melee drains" and a no-real-mood target shows its virtual health,
     * which only the realm melee lowers. Outside the realm: "can be devoured" at 15 SAN or less, else what the devour needs; a
     * target without real mood cannot be devoured at all.
     * 准星目标行。里世界中已被标记的目标显示“已标记”（标记随目标行同步）；否则有真实心情值的目标显示“近战削心情值”，没有真实
     * 心情值的目标显示只会被里世界近战削减的虚拟血量。里世界之外：心情值不高于 15 时显示“可魂噬”，否则显示魂噬的条件；没有真实心情值的
     * 目标根本不能魂噬。
     */
    public static @Nullable Line targetLine(Target target, boolean realmOpen) {
        if (target == null || !target.known()) {
            return null;
        }
        boolean realMood = target.san() >= 0;
        if (realmOpen) {
            if (realMood) {
                return new Line(TARGET_KEY, KeyHint.NONE, List.of(target.san()),
                        target.marked() ? STATE_MARKED_KEY : STATE_STRIKE_KEY, TARGET_COLOR);
            }
            return new Line(TARGET_VIRTUAL_KEY, KeyHint.NONE, List.of(target.virtualHealth()),
                    target.marked() || target.virtualHealth() <= 0 ? STATE_MARKED_KEY : STATE_STRIKE_VIRTUAL_KEY,
                    TARGET_COLOR);
        }
        if (!realMood) {
            return Line.of(TARGET_NO_MOOD_KEY, TARGET_COLOR);
        }
        return new Line(TARGET_KEY, KeyHint.NONE, List.of(target.san()),
                target.san() <= SackGhostRules.sanOf(SackGhostRules.DEVOUR_MOOD_THRESHOLD)
                        ? STATE_DEVOUR_KEY : STATE_NEED_SAN_KEY, TARGET_COLOR);
    }

    /** Fill of the stage progress bar, 0..1. / 阶段进度条的填充比例 0..1。 */
    public static float stageProgress(State state) {
        return SackGhostRules.stageProgress(state.stage(), state.fear(), state.population());
    }

    /** The panel is drawn at 0.75 at GUI scale 3 and above. / GUI 缩放 3 及以上时面板按 0.75 绘制。 */
    public static float panelScale(double guiScale) {
        return guiScale >= 3.0D ? PANEL_SMALL_SCALE : 1.0F;
    }

    /** The panel's box on screen (already scaled), and the scale its content is drawn at. / 面板在屏幕上的矩形与内容缩放。 */
    public record Panel(int x, int y, int width, int height, float scale, int innerWidth, int innerHeight) {
        public int bottom() {
            return y + height;
        }
    }

    /**
     * Lays the panel out: as wide as its widest line (80..210 unscaled, never more than 36 % of the screen), on the
     * left edge, vertically centred, then pushed down to stay {@link #PANEL_CLEARANCE} below {@code topLimit} (the
     * deepest pixel of the top-left corner block) and up to stay as far above {@code bottomLimit} (the top of the
     * bottom-left effect row). When both cannot hold, the corner block wins: the panel starts right under it.
     * 布置面板：宽度取最宽的一行（未缩放 80..210，且不超过屏幕宽度的 36%），贴左侧边缘并垂直居中；随后下移以保持在
     * {@code topLimit}（左上角区块最低的像素）之下 {@link #PANEL_CLEARANCE}，上移以同样的距离避开 {@code bottomLimit}
     * （左下角效果行的顶边）。两者无法同时满足时以左上角区块为准：面板紧接在它下面。
     */
    public static Panel panel(int scaledWidth, int scaledHeight, int widestLineWidth, int lineCount, int fontHeight,
                              int topLimit, int bottomLimit, float scale) {
        float safeScale = scale > 0.0F ? scale : 1.0F;
        int cap = Math.max(PANEL_MIN_WIDTH,
                Math.min(PANEL_MAX_WIDTH, (int) (scaledWidth * PANEL_MAX_SCREEN_SHARE / safeScale)));
        int innerWidth = Math.clamp(widestLineWidth + PANEL_PADDING * 2, PANEL_MIN_WIDTH, cap);
        int innerHeight = PANEL_PADDING * 2 + Math.max(1, lineCount) * (fontHeight + PANEL_LINE_GAP) + BAR_BLOCK;
        int width = (int) Math.ceil(innerWidth * safeScale);
        int height = (int) Math.ceil(innerHeight * safeScale);
        int minY = topLimit + PANEL_CLEARANCE;
        int maxY = bottomLimit - PANEL_CLEARANCE - height;
        int y = (scaledHeight - height) / 2;
        y = Math.min(y, maxY);
        y = Math.max(y, minY);
        return new Panel(PANEL_LEFT, y, width, height, safeScale, innerWidth, innerHeight);
    }

    /** How much a line is squeezed to fit the panel's text column, 0..1. / 为放进面板文字栏而对一行施加的缩放 0..1。 */
    public static float lineFit(int innerWidth, int lineWidth) {
        return Math.min(1.0F, (innerWidth - PANEL_PADDING * 2.0F) / Math.max(1, lineWidth));
    }

    // ---- Gun warning / 枪械警示 ----

    /**
     * The warning's key: none without a threat; around the ghost one text for both levels; around the body
     * "carrying" or "holding".
     * 警示的翻译键：没有威胁时没有；在布袋鬼周围时两级共用一句；在本体周围时区分“带着”与“拿着”。
     */
    public static @Nullable String threatKey(int threat, boolean bodyThreat) {
        if (threat <= SackGhostRules.THREAT_NONE) {
            return null;
        }
        if (!bodyThreat) {
            return THREAT_KEY;
        }
        return threat >= SackGhostRules.THREAT_HELD ? THREAT_BODY_HELD_KEY : THREAT_BODY_KEY;
    }

    /** The double-size sign shows only when a gun is in hand. / 只有有人手持枪时才显示两倍大的“危”。 */
    public static boolean showsDanger(int threat) {
        return threat >= SackGhostRules.THREAT_HELD;
    }

    /** Resting top y of the warning text: a fifth of the screen height. / 警示文字静止时的顶部 y：屏幕高度的五分之一。 */
    public static int threatY(int scaledHeight) {
        return Math.max(THREAT_MIN_Y, scaledHeight / 5);
    }

    /**
     * Top y of the warning text under whatever stands above it at the top centre: {@code reachAbove} is the screen y
     * the realm timer panel or the task compass reaches (0 = neither is shown). At 1/5 height alone the warning sat
     * on the realm panel (y 38..53) on every screen under 280 scaled pixels.
     * 警示文字位于顶部正中其上方内容之下时的顶部 y：{@code reachAbove} 为里世界倒计时面板或任务罗盘到达的屏幕 y（0 表示两者都
     * 未显示）。仅取五分之一高度时，在缩放后高度不足 280 像素的屏幕上警示会压在里世界面板（y 38..53）上。
     */
    public static int threatY(int scaledHeight, int reachAbove) {
        return under(threatY(scaledHeight), reachAbove);
    }

    /**
     * Top y of a top-centre element that rests at {@code restY} and gives way downwards to what reaches
     * {@code reachAbove} (0 = nothing above), keeping {@link #TOP_CENTRE_GAP}.
     * 静止于 {@code restY} 的顶部正中元素的顶部 y：其上方内容到达 {@code reachAbove}（0 表示上方没有内容）时向下让位，并保持
     * {@link #TOP_CENTRE_GAP}。
     */
    public static int under(int restY, int reachAbove) {
        return reachAbove <= 0 ? restY : Math.max(restY, reachAbove + TOP_CENTRE_GAP);
    }

    /** Squeeze of the warning so it stays inside the screen, 0..1. / 让警示留在屏幕内的缩放 0..1。 */
    public static float threatFit(int scaledWidth, int textWidth) {
        return Math.min(1.0F, (scaledWidth - THREAT_SIDE_MARGIN * 2.0F) / Math.max(1, textWidth));
    }

    // ---- Veil cover / 鬼遮眼遮挡 ----

    /**
     * The cover's shape at one moment: how far the hands are closed (0..1 over the first 12 ticks) and how opaque
     * they are (fading over the last 5 ticks).
     * 某一时刻的遮挡形状：黑手合拢的程度（前 12 刻由 0 到 1）与不透明度（最后 5 刻淡出）。
     */
    public record Veil(float close, float release) {
        /** ARGB of the hands. / 黑手的 ARGB。 */
        public int color() {
            return ((int) (VEIL_ALPHA * release) << 24) | VEIL_RGB;
        }

        /** How far a hand reaches in from its screen edge. / 黑手从屏幕边缘伸入的距离。 */
        public float reach(int scaledWidth) {
            return scaledWidth * (0.08F + close * 0.46F);
        }
    }

    /**
     * The cover for {@code remaining} ticks left of a Veil that started with {@code total}; none when nothing is left.
     * 一次共 {@code total} 刻的鬼遮眼还剩 {@code remaining} 刻时的遮挡；没有剩余时没有遮挡。
     */
    public static @Nullable Veil veil(int remaining, int total, float tickDelta) {
        if (remaining <= 0) {
            return null;
        }
        float age = Math.max(0, total - remaining) + Math.clamp(tickDelta, 0.0F, 1.0F);
        return new Veil(Math.clamp(age / VEIL_CLOSE_TICKS, 0.0F, 1.0F),
                Math.clamp(remaining / (float) VEIL_RELEASE_TICKS, 0.0F, 1.0F));
    }

    /**
     * The Veil's full length as the client knows it (the server syncs the remaining ticks only): the count a cover
     * started with, replaced when the count jumps up by more than {@link #VEIL_RESYNC_SLACK} (a renewed Veil closes
     * again from there); a smaller rise is a sync correcting the local countdown and must not reopen the hands.
     * 客户端所知的鬼遮眼总时长（服务端只同步剩余刻数）：一次遮挡开始时的计数；计数上跳超过 {@link #VEIL_RESYNC_SLACK} 时替换
     * （被刷新的鬼遮眼从那里重新合拢）；更小的上升只是同步在修正本地倒数，不能让黑手重新张开。
     */
    public static int veilTotal(int previousTotal, int previousRemaining, int remaining) {
        if (remaining <= 0) {
            return 0;
        }
        if (previousRemaining <= 0 || remaining > previousRemaining + VEIL_RESYNC_SLACK) {
            return remaining;
        }
        return Math.max(previousTotal, remaining);
    }
}
