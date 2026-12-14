package dev.caecorthus.sparkdlc.client.health.spectator;

import dev.caecorthus.sparkdlc.health.BodyPart;

import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.Locale;

/**
 * Pure rules of the spectator health HUD (owner 2026-12-03: a spectator of a running round may see the health of the
 * living players, without covering any other HUD, and nicely drawn): when it shows, how long the focus card lingers and
 * slides, the card's body grid, and where the roster of the living sits. Two pieces, placed where a spectator's screen
 * is empty (survey of Wathe, NoellesRoles and this mod, 2026-12-03):
 * <ul>
 * <li>the focus card, in the top-left corner at the body figure's own origin ({@code BodyHealthHudRules.FIGURE_X/Y};
 * the figure, Wathe's mood flag and the task rows are drawn for living players only), for the living player the
 * spectator looks at or watches through their eyes;</li>
 * <li>the roster of every living participant, on the right edge, vertically centred but kept below the top-right
 * money, team-purse and mana rows a dead killer or witch may still see ({@link #ROSTER_MIN_TOP}) and above vanilla's
 * bottom-right subtitles ({@link #ROSTER_BOTTOM_CLEAR}).</li>
 * </ul>
 * Below the crosshair is Wathe's own name and role block, top-centre the round timer and the boss bars, bottom-left the
 * chat and bottom-centre the spectator menu; none of them is touched. All lengths are GUI pixels. Pure: no Minecraft
 * type, no state.
 * 旁观者血量 HUD 的纯规则（所有者 2026-12-03：进行中对局的旁观者可以查看存活玩家的血量，不得遮挡其他 HUD，可以做得精美一些）：
 * 何时显示、焦点卡停留与滑入滑出的时长、卡片中的身体网格，以及存活名单的位置。两部分都放在旁观者屏幕上空着的位置（2026-12-03 对
 * Wathe、NoellesRoles 与本模组的调查）：
 * <ul>
 * <li>焦点卡：位于左上角、与身体示意图相同的原点（{@code BodyHealthHudRules.FIGURE_X/Y}；示意图、Wathe 的心情旗帜与任务行只为
 * 存活玩家绘制），显示旁观者正看着、或正以其视角观看的那名存活玩家；</li>
 * <li>存活名单：列出每名存活参与者，位于右侧边缘，垂直居中，但保持在死亡杀手或巫师仍可能看到的右上角金钱、团队钱包与魔力行之下
 * （{@link #ROSTER_MIN_TOP}），并在原版右下角字幕之上（{@link #ROSTER_BOTTOM_CLEAR}）。</li>
 * </ul>
 * 准星下方是 Wathe 自己的名字与职业块，顶部中央是回合计时与 Boss 栏，左下角是聊天，底部中央是旁观菜单；这些都不受影响。所有长度
 * 单位为 GUI 像素。纯函数：不含 Minecraft 类型、无状态。
 */
public final class SpectatorHealthRules {
    /**
     * Reach of the crosshair pick, in blocks: well past Wathe's own 8-block spectator name reach, since a spectator flies
     * at a distance. / 准星选取的距离（方块）：远超 Wathe 自身旁观者名字显示的 8 格，因为旁观者往往在远处飞行。
     */
    public static final double PICK_RANGE = 32.0;
    /** Ticks the card stays after the crosshair leaves its player. / 准星离开其玩家后卡片停留的刻数。 */
    public static final int LINGER_TICKS = 40;
    /** Ticks the card takes to slide in or out. / 卡片滑入或滑出所需的刻数。 */
    public static final int SLIDE_TICKS = 4;

    /** Top-left corner of the focus card: the body figure's origin. / 焦点卡左上角：身体示意图的原点。 */
    public static final int CARD_X = 6, CARD_Y = 6;
    /** Side of the face in the card's header, and of the well around it. / 卡片标题中头像的边长及其凹槽的边长。 */
    public static final int CARD_FACE = 16, CARD_FACE_WELL = 20;
    /** GUI pixels per skin pixel of the card's portrait. / 卡片正面像每个皮肤像素对应的 GUI 像素。 */
    public static final int PORTRAIT_SCALE = 2;
    /** Rows and columns of the body grid. / 身体网格的行数与列数。 */
    public static final int GRID_ROWS = 5, GRID_COLUMNS = 3;
    /** Row pitch of the body grid: a text line, a gap and a 2-pixel bar. / 身体网格的行距：一行文字、一个间隙与 2 像素的条。 */
    public static final int GRID_ROW_PITCH = 13;
    /** Space between two grid columns. / 两个网格列之间的间距。 */
    public static final int GRID_GAP = 6;

    /** Gap kept from the screen's right edge. / 与屏幕右边缘保持的间距。 */
    public static final int ROSTER_MARGIN = 6;
    /**
     * Highest top of the roster: below Wathe's money (y 6..15), the killer team purse row and the witch mana row that
     * follow it. / 名单顶部的最高位置：在 Wathe 的金钱（y 6..15）及其下方的杀手团队钱包行与巫师魔力行之下。
     */
    public static final int ROSTER_MIN_TOP = 44;
    /**
     * Space kept free at the bottom of the screen: vanilla's subtitles grow upwards from there.
     * 屏幕底部保留的空间：原版字幕从这里向上排列。
     */
    public static final int ROSTER_BOTTOM_CLEAR = 48;
    /** Pitch of a roster row. / 名单每行的行距。 */
    public static final int ROSTER_ROW = 11;
    /** Width of a roster name and of its health bar. / 名单中名字与血量条的宽度。 */
    public static final int ROSTER_NAME_WIDTH = 72, ROSTER_BAR_WIDTH = 34;
    /** Narrowest roster name on a narrow screen. / 窄屏上名单名字的最小宽度。 */
    public static final int ROSTER_NAME_MIN_WIDTH = 24;
    /**
     * Half-width kept free around the screen's centre line: Wathe's name, role and trait lines under the crosshair are
     * centred there (0.6 scale: a 16-character name is about 29 px each side), with room to spare.
     * 屏幕中线两侧保留的半宽：Wathe 在准星下方的名字、职业与词条行以此居中（0.6 倍缩放：16 个字符的名字每侧约 29 像素），并留有余量。
     */
    public static final int CENTRE_CLEAR = 48;
    /**
     * Space kept free left of the screen's centre line at the top: Wathe's round timer starts 16 px left of it (y 6..15,
     * rolling digits to y 26). / 顶部屏幕中线左侧保留的空间：Wathe 的回合计时从中线左侧 16 像素处开始（y 6..15，滚动数字至 y 26）。
     */
    public static final int TIMER_CLEAR = 20;

    /** Roster order: by name, ignoring case, so rows never jump. / 名单顺序：按名字排列、忽略大小写，行不会跳动。 */
    public static final Comparator<String> ROSTER_ORDER = Comparator.comparing(name -> name.toLowerCase(Locale.ROOT));

    private SpectatorHealthRules() {
    }

    /** Gap kept from an obstacle a panel steps around. / 面板避让障碍时保留的间距。 */
    public static final int OBSTACLE_GAP = 4;

    /** One cell of the body grid. / 身体网格中的一格。 */
    public record GridCell(int column, int row) {
    }

    /** A screen point. / 屏幕上的一点。 */
    public record Point(int x, int y) {
    }

    /**
     * A screen rectangle another HUD occupies (Simple Voice Chat's group heads, {@code client.voice.VoiceGroupHudArea}).
     * 另一个 HUD 占用的屏幕矩形（Simple Voice Chat 的群组头像，{@code client.voice.VoiceGroupHudArea}）。
     */
    public record Obstacle(int x, int y, int width, int height) {
        /** Whether it touches the rectangle given. / 是否与给定矩形相交。 */
        public boolean touches(int otherX, int otherY, int otherWidth, int otherHeight) {
            return x < otherX + otherWidth && otherX < x + width && y < otherY + otherHeight && otherY < y + height;
        }

        /** A column (taller than wide) rather than a row. / 是一列（高大于宽）而不是一行。 */
        public boolean upright() {
            return height >= width;
        }
    }

    /**
     * Whether the spectator HUD is drawn: a confirmed SparkDLC server with the health mode on, F1 off, Wathe's train HUD
     * on (the same round HUD gate as the living player's body figure) and the local player watching
     * ({@code health.BodyHealthSpectators#watches}: a spectator of a running round).
     * 旁观者 HUD 是否绘制：已确认的 SparkDLC 服务器且健康模式开启、未按 F1、Wathe 列车 HUD 开启（与存活玩家身体示意图相同的回合 HUD
     * 门槛），且本地玩家正在观看（{@code health.BodyHealthSpectators#watches}：进行中对局的旁观者）。
     */
    public static boolean shows(boolean confirmedServer, boolean healthMode, boolean hudHidden, boolean trainHudActive,
                                boolean watching) {
        return confirmedServer && healthMode && !hudHidden && trainHudActive && watching;
    }

    /**
     * Where {@code part} sits in the body grid: a front view like the portrait beside it (the player's RIGHT limbs in
     * the LEFT column), head, chest and abdomen down the middle, arms beside the chest, legs and feet in the two outer
     * columns below. The switch is exhaustive on purpose: a new body part must get a cell here before the mod compiles.
     * {@code part} 在身体网格中的位置：与旁边的正面像一样为正视（玩家的右侧肢体在左列），头、胸、腹位于中列，手臂在胸部两侧，腿与脚在
     * 下方两侧的外列。此 switch 有意写成穷尽形式：新增身体部位时必须先在此处给出格子，模组才能编译。
     */
    public static GridCell gridCell(BodyPart part) {
        return switch (part) {
            case HEAD -> new GridCell(1, 0);
            case RIGHT_ARM -> new GridCell(0, 1);
            case CHEST -> new GridCell(1, 1);
            case LEFT_ARM -> new GridCell(2, 1);
            case ABDOMEN -> new GridCell(1, 2);
            case RIGHT_LEG -> new GridCell(0, 3);
            case LEFT_LEG -> new GridCell(2, 3);
            case RIGHT_FOOT -> new GridCell(0, 4);
            case LEFT_FOOT -> new GridCell(2, 4);
        };
    }

    /**
     * The short label key of {@code part} in the grid: the side is the column, so both arms read "arm".
     * {@code part} 在网格中的简短标签键：左右由所在列表示，因此两条手臂都写作“臂”。
     */
    public static String gridLabelKey(BodyPart part) {
        String kind = switch (part) {
            case HEAD -> "head";
            case CHEST -> "chest";
            case ABDOMEN -> "abdomen";
            case LEFT_ARM, RIGHT_ARM -> "arm";
            case LEFT_LEG, RIGHT_LEG -> "leg";
            case LEFT_FOOT, RIGHT_FOOT -> "foot";
        };
        return "hud.sparkdlc.spectator_health.part." + kind;
    }

    /**
     * Whether the card at {@code cardX} keeps its grid labels: only while its right edge stays clear of Wathe's round
     * timer ({@link #TIMER_CLEAR}); without them the grid is numbers in a body shape beside the portrait, as wide as the
     * room left. / 位于 {@code cardX} 的卡片是否保留网格标签：仅当其右边缘不碰到 Wathe 的回合计时（{@link #TIMER_CLEAR}）时保留；没有标签时网格是
     * 正面像旁按身体形状排列的数字，宽度取剩余空间。
     */
    public static boolean cardLabelsFit(int screenWidth, int cardX, int cardWidthWithLabels) {
        return cardX + cardWidthWithLabels <= cardRightLimit(screenWidth);
    }

    /** Rightmost edge the card may reach: clear of Wathe's round timer. / 卡片右边缘的最大位置：避开 Wathe 的回合计时。 */
    public static int cardRightLimit(int screenWidth) {
        return screenWidth / 2 - TIMER_CLEAR;
    }

    /**
     * Top-left corner of the card: ({@link #CARD_X}, {@link #CARD_Y}), moved right of an upright obstacle it would touch
     * (Simple Voice Chat's default column of heads at the left edge) or below a flat one.
     * 卡片左上角：({@link #CARD_X}, {@link #CARD_Y})；若会碰到竖直的障碍（Simple Voice Chat 默认位于左边缘的头像列）则移到其右侧，
     * 碰到水平的障碍则移到其下方。
     */
    public static Point cardOrigin(int width, int height, @Nullable Obstacle obstacle) {
        int x = CARD_X;
        int y = CARD_Y;
        if (obstacle != null && obstacle.touches(x, y, width, height)) {
            if (obstacle.upright()) {
                x = obstacle.x() + obstacle.width() + OBSTACLE_GAP;
            } else {
                y = obstacle.y() + obstacle.height() + OBSTACLE_GAP;
            }
        }
        return new Point(x, y);
    }

    /**
     * Top-left corner of the roster placed at ({@code x}, {@code y}): moved left of an upright obstacle it would touch or
     * below a flat one. / 放在 ({@code x}, {@code y}) 的名单左上角：若会碰到竖直的障碍则移到其左侧，碰到水平的障碍则移到其下方。
     */
    public static Point rosterOrigin(int x, int y, int width, int height, @Nullable Obstacle obstacle) {
        if (obstacle != null && obstacle.touches(x, y, width, height)) {
            if (obstacle.upright()) {
                return new Point(obstacle.x() - OBSTACLE_GAP - width, y);
            }
            return new Point(x, obstacle.y() + obstacle.height() + OBSTACLE_GAP);
        }
        return new Point(x, y);
    }

    /**
     * Width of the roster's name column: the full {@link #ROSTER_NAME_WIDTH} unless that would bring the roster's left
     * edge within {@link #CENTRE_CLEAR} of the centre line, never below {@link #ROSTER_NAME_MIN_WIDTH};
     * {@code otherWidth} is the roster's width without its name column.
     * 名单名字列的宽度：通常为完整的 {@link #ROSTER_NAME_WIDTH}，除非那样会让名单左边缘进入中线 {@link #CENTRE_CLEAR} 范围内；不小于
     * {@link #ROSTER_NAME_MIN_WIDTH}；{@code otherWidth} 为名单除名字列外的宽度。
     */
    public static int rosterNameWidth(int screenWidth, int otherWidth) {
        int room = rosterWidthLimit(screenWidth) - otherWidth;
        return Math.max(ROSTER_NAME_MIN_WIDTH, Math.min(ROSTER_NAME_WIDTH, room));
    }

    /** Width clear of the crosshair labels at the right edge. / 右侧不遮挡准星标签的可用宽度。 */
    static int rosterWidthLimit(int screenWidth) {
        return screenWidth - ROSTER_MARGIN - (screenWidth / 2 + CENTRE_CLEAR);
    }

    /**
     * Ticks left to linger after a tick: full while the focus is held, one less otherwise, never below 0.
     * 一刻之后剩余的停留刻数：持有焦点时为满值，否则减一，不低于 0。
     */
    public static int lingerAfterTick(int linger, boolean held) {
        return held ? LINGER_TICKS : Math.max(0, linger - 1);
    }

    /**
     * Slide progress after a tick, {@code 0..SLIDE_TICKS}: up while the card is wanted, down while it is not.
     * 一刻之后的滑动进度，{@code 0..SLIDE_TICKS}：需要卡片时增加，不需要时减少。
     */
    public static int slideAfterTick(int slide, boolean wanted) {
        return wanted ? Math.min(SLIDE_TICKS, slide + 1) : Math.max(0, slide - 1);
    }

    /**
     * How far the card is in, {@code 0..1}, eased out (fast, then settling): the slide between the last tick's and this
     * tick's progress at {@code tickDelta}.
     * 卡片滑入的程度 {@code 0..1}，缓出（先快后慢）：在上一刻与本刻进度之间按 {@code tickDelta} 插值。
     */
    public static float slideIn(int previous, int current, float tickDelta) {
        float t = (previous + (current - previous) * Math.max(0.0F, Math.min(1.0F, tickDelta))) / SLIDE_TICKS;
        t = Math.max(0.0F, Math.min(1.0F, t));
        float inverse = 1.0F - t;
        return 1.0F - inverse * inverse * inverse;
    }

    /**
     * Top of the roster: centred on the screen, then kept within {@link #ROSTER_MIN_TOP} and the bottom clearance when
     * there is room for both. / 名单顶部：在屏幕上居中，再在两者都放得下时限制在 {@link #ROSTER_MIN_TOP} 与底部留空之间。
     */
    public static int rosterTop(int screenHeight, int panelHeight) {
        int top = (screenHeight - panelHeight) / 2;
        int lowest = screenHeight - ROSTER_BOTTOM_CLEAR - panelHeight;
        return Math.max(ROSTER_MIN_TOP, Math.min(top, lowest));
    }

    /**
     * How many rows the roster draws for {@code players} living players when {@code fit} rows fit: all of them when
     * they fit, otherwise one row fewer than fit, the last row saying how many are left out; at least one row.
     * 有 {@code players} 名存活玩家、可容纳 {@code fit} 行时名单绘制的玩家行数：放得下时全部绘制，否则比可容纳行数少一行，最后一行
     * 写出未列出的人数；至少一行。
     */
    public static int rosterPlayerRows(int players, int fit) {
        if (players <= fit) {
            return players;
        }
        return Math.max(1, fit - 1);
    }

    /**
     * Rows that fit between {@link #ROSTER_MIN_TOP} and the bottom clearance, for a panel whose rows start
     * {@code contentTop} below its top and end {@code contentBottom} above its bottom; at least 2.
     * 在 {@link #ROSTER_MIN_TOP} 与底部留空之间能放下的行数，面板的行从其顶部向下 {@code contentTop} 处开始、在其底部之上
     * {@code contentBottom} 处结束；至少 2 行。
     */
    public static int rosterFit(int screenHeight, int contentTop, int contentBottom) {
        int room = screenHeight - ROSTER_MIN_TOP - ROSTER_BOTTOM_CLEAR - contentTop - contentBottom;
        return Math.max(2, room / ROSTER_ROW);
    }

    /**
     * Fill of a bar of {@code width} for {@code current} of {@code max}: 0 at zero or below, at least 1 pixel while any
     * health is left, {@code width} when full. / {@code max} 中有 {@code current} 时宽为 {@code width} 的条的填充宽度：
     * 为零或以下时为 0，只要还有血量至少 1 像素，满血时为 {@code width}。
     */
    public static int barFill(int current, int max, int width) {
        if (current <= 0 || width <= 0) {
            return 0;
        }
        if (max <= 0 || current >= max) {
            return width;
        }
        return Math.max(1, Math.round(width * (current / (float) max)));
    }
}
