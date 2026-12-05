package dev.caecorthus.sparkdlc.client.role.civilian.medium;

/**
 * Pure geometry of the 招魂 drawer in Wathe's inventory screen (owner pick 2026-11-13: face tiles). The drawer takes
 * the inventory's 技能 action zone ({@link #in}: the zone's position and its fixed width): rows of 20 px tiles on a
 * 22 px pitch (at most {@link #MAX_ROWS}, as many columns as the width holds), paged when they do not all fit, then a
 * two-line message band (the hint, the paid question or the shortage, and the "they won't notice" note) above the
 * footer (pager and confirm button). Every rect and hit test lives here, so what is clicked is exactly what is
 * painted; it holds no client types and the drawer passes measured label widths in. GUI px; right and bottom edges are
 * exclusive, like {@code DrawContext.fill}.
 * Wathe 背包界面中招魂抽屉的纯几何（所有者 2026-11-13 选定：头像格）。抽屉占据背包的“技能”区域（{@link #in}：区域的位置与
 * 固定宽度）：20 像素头像格、22 像素间距排成若干行（至多 {@link #MAX_ROWS} 行，列数为宽度能容纳的列数），放不下时分页；其下为
 * 两行消息带（提示、付费问句或金币不足，以及「对方不会察觉」），再下为页脚（翻页与确认按钮）。所有矩形与命中判定都在此处，
 * 保证点击区域与绘制位置一致；不含客户端类型，标签宽度由抽屉测量后传入。单位为 GUI 像素，右缘与下缘为开区间（与 fill 一致）。
 */
public final class MediumHauntLayout {
    public static final int BOTTOM_GAP = 6;
    public static final int TILE = 20;
    public static final int PITCH = 22;
    public static final int LIST_INSET = 8;
    public static final int VIEW_TOP = 25;
    public static final int VIEW_PAD = 3;
    /**
     * The message band between the grid and the footer rule: {@link #MESSAGE_LINES} lines on a {@link #LINE_H} pitch,
     * {@link #MESSAGE_TOP} below the band's top. / 网格与页脚刻线之间的消息带：{@link #MESSAGE_LINES} 行，行距
     * {@link #LINE_H}，首行距带顶 {@link #MESSAGE_TOP}。
     */
    public static final int MESSAGE_H = 22;
    public static final int MESSAGE_LINES = 2;
    public static final int LINE_H = 10;
    public static final int MESSAGE_TOP = 2;
    public static final int FOOTER_H = 22;
    public static final int MAX_ROWS = 4;
    // Footer, counted up from the drawer bottom (the Tarot ledger's footer grammar). / 页脚，自抽屉底边向上计（塔罗台账页脚语法）。
    public static final int FOOTER_RULE_Y = 21;
    public static final int FOOTER_ROW_Y = 17;
    public static final int FOOTER_INSET = 7;
    public static final int FOOTER_TEXT_Y = 3;
    public static final int ARROW_W = 9;
    public static final int ARROW_H = 11;
    public static final int ARROW_Y = 1;
    public static final int PAGE_TEXT_GAP = 3;
    public static final int BUTTON_H = 13;
    /** Play icon + label padding of the confirm tag button. / 确认价签按钮的图标与文字留白。 */
    public static final int BUTTON_LABEL_X = 12;
    public static final int BUTTON_PAD_R = 6;
    // Title band. / 标题带。
    public static final int TITLE_ICON_X = 7;
    public static final int TITLE_Y = 7;
    public static final int TITLE_X = 18;
    public static final int CHIP_Y = 5;
    public static final int CHIP_PAD = 3;
    public static final int TITLE_GAP = 6;

    private MediumHauntLayout() {
    }

    /**
     * The drawer in the inventory's action zone: left edge {@code x}, top {@code y}, exactly {@code width} wide (the
     * zone's), as many rows as fit above {@link #BOTTOM_GAP} of a {@code screenHeight} tall screen (at least 1, at most
     * {@link #MAX_ROWS}), as many columns as the width holds; the rest goes to pages.
     * 位于背包技能区域中的抽屉：左边缘 {@code x}、顶边 {@code y}、宽度正好为 {@code width}（区域宽度），行数为高
     * {@code screenHeight} 的屏幕在 {@link #BOTTOM_GAP} 之上能放下的行数（至少 1，至多 {@link #MAX_ROWS}），列数为宽度能容纳的
     * 列数；其余分页。
     */
    public static Layout in(int x, int y, int width, int screenHeight, int count) {
        int avail = screenHeight - BOTTOM_GAP - y;
        int rowsFit = Math.max(1, Math.min(MAX_ROWS,
                (avail - VIEW_TOP - VIEW_PAD - MESSAGE_H - FOOTER_H + (PITCH - TILE)) / PITCH));
        int maxCols = Math.max(1, (width - 2 * LIST_INSET + (PITCH - TILE)) / PITCH);
        int n = Math.max(0, count);
        int rows = Math.min(rowsFit, Math.max(1, ceilDiv(n, maxCols)));
        int cols = Math.min(maxCols, Math.max(1, ceilDiv(n, rows)));
        int height = VIEW_TOP + rows * PITCH - (PITCH - TILE) + VIEW_PAD + MESSAGE_H + FOOTER_H;
        int gridWidth = cols * PITCH - (PITCH - TILE);
        int perPage = rows * cols;
        return new Layout(new Rect(x, y, width, height), rows, cols, perPage, Math.max(1, ceilDiv(n, perPage)),
                x + (width - gridWidth) / 2, y + VIEW_TOP);
    }

    private static int ceilDiv(int a, int b) {
        return b <= 0 ? 0 : (a + b - 1) / b;
    }

    public record Rect(int x, int y, int width, int height) {
        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        public boolean contains(double pointX, double pointY) {
            return pointX >= x && pointX < right() && pointY >= y && pointY < bottom();
        }
    }

    /** The drawer frame, its grid and paging. / 抽屉外框、网格与分页。 */
    public record Layout(Rect frame, int rows, int cols, int perPage, int pages, int gridX, int gridY) {
        public int clampPage(int page) {
            return Math.max(0, Math.min(pages - 1, page));
        }

        /** Tile {@code slot} (0-based on the page). / 本页第 {@code slot} 个头像格（从 0 开始）。 */
        public Rect tile(int slot) {
            return new Rect(gridX + (slot % cols) * PITCH, gridY + (slot / cols) * PITCH, TILE, TILE);
        }

        /**
         * The page slot under the pointer, or -1; the 2 px gaps between tiles hit nothing, so a click there never
         * selects a neighbour.
         * 指针下的本页格位，没有则为 -1；格间 2 像素间隔不命中，点在那里绝不会选中相邻的人。
         */
        public int slotAt(double mouseX, double mouseY) {
            int localX = (int) Math.floor(mouseX) - gridX;
            int localY = (int) Math.floor(mouseY) - gridY;
            if (localX < 0 || localY < 0) {
                return -1;
            }
            int col = localX / PITCH;
            int row = localY / PITCH;
            if (col >= cols || row >= rows || localX % PITCH >= TILE || localY % PITCH >= TILE) {
                return -1;
            }
            return row * cols + col;
        }

        public int ruleY() {
            return frame.bottom() - FOOTER_RULE_Y;
        }

        public int footerRowY() {
            return frame.bottom() - FOOTER_ROW_Y;
        }

        public int footerTextY() {
            return footerRowY() + FOOTER_TEXT_Y;
        }

        /** Shown only when {@link #pages} is above 1. / 仅在页数大于 1 时显示。 */
        public Rect previousArrow() {
            return new Rect(frame.x() + FOOTER_INSET, footerRowY() + ARROW_Y, ARROW_W, ARROW_H);
        }

        public int pageTextX() {
            return previousArrow().right() + PAGE_TEXT_GAP;
        }

        public Rect nextArrow(int pageTextWidth) {
            return new Rect(pageTextX() + pageTextWidth + PAGE_TEXT_GAP, footerRowY() + ARROW_Y, ARROW_W, ARROW_H);
        }

        /** The confirm tag button, right-aligned in the footer row. / 确认价签按钮，在页脚行右对齐。 */
        public Rect button(int labelWidth) {
            int width = BUTTON_LABEL_X + labelWidth + BUTTON_PAD_R;
            return new Rect(frame.right() - FOOTER_INSET - width, footerRowY(), width, BUTTON_H);
        }

        /**
         * Top of message line {@code line} (0-based) in the band between the grid and the footer rule.
         * 网格与页脚刻线之间消息带中第 {@code line} 行（从 0 开始）的顶边。
         */
        public int messageY(int line) {
            return frame.bottom() - FOOTER_H - MESSAGE_H + MESSAGE_TOP + line * LINE_H;
        }

        /** Left edge of the message band, at the footer inset. / 消息带左缘，位于页脚内边距处。 */
        public int messageX() {
            return frame.x() + FOOTER_INSET;
        }

        /** Width of the message band, inset like the footer. / 消息带宽度，内边距与页脚相同。 */
        public int messageWidth() {
            return frame.width() - 2 * FOOTER_INSET;
        }
    }
}
