package dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Client only, pure geometry of the team fight loadout screen, a 420 x 250 "briefing sheet": the title strip, a left
 * rail of four section tabs (primary, secondary, gear, armor), the centre list with its header, filter chips and
 * scroll rod, the right detail pane (big icon, ammunition, the six attachment slots), and the footer with Confirm and
 * Cancel. Every coordinate is panel-local; {@link #of} centres the panel and scales it down uniformly only when the
 * scaled screen is too small. {@code LoadoutScreen} paints with exactly these rects and hit-tests through the same
 * methods, so what is painted is what is clicked; a restyle touches this class and {@code LoadoutPaint} only. No client
 * types: the screen measures label widths and passes them in. Right and bottom edges are exclusive, like
 * {@code DrawContext.fill}.
 * 仅客户端，团队战配装界面的纯几何，一张 420 × 250 的「简报单」：标题栏、左栏四个分区标签（主武器、副武器、随身装备、护甲）、
 * 带标题、筛选标签与滚动条的中间列表、右侧详情（大图标、弹药、六个配件槽），以及带确认与取消按钮的页脚。所有坐标都是面板局部
 * 坐标；{@link #of} 让面板居中，仅在缩放后屏幕过小时整体等比缩小。{@code LoadoutScreen} 严格按这些矩形绘制并用同样的方法判定
 * 点击，绘制即命中；换皮只需改动本类与 {@code LoadoutPaint}。不含客户端类型，标签宽度由界面测量后传入。右缘与下缘为开区间
 * （与 fill 一致）。
 */
public final class LoadoutLayout {
    // ---- sheet / 图纸 ----
    public static final int PANEL_W = 420;
    public static final int PANEL_H = 250;
    public static final int SCREEN_MARGIN = 4;
    public static final int INNER = 3;
    public static final int TITLE_RULE_Y = 18;
    public static final int TITLE_ICON_X = 7;
    public static final int TITLE_ICON_Y = 5;
    public static final int TITLE_X = 20;
    public static final int TITLE_Y = 6;
    public static final int TITLE_RIGHT = 8;
    public static final int FOOTER_RULE_Y = 228;
    public static final int CONTENT_TOP = 22;
    public static final int CONTENT_BOTTOM = 225;

    // ---- columns / 分栏 ----
    public static final int RAIL_X0 = 7;
    public static final int RAIL_X1 = 105;
    public static final int DIVIDER1_X = 108;
    public static final int LIST_X0 = 111;
    public static final int LIST_X1 = 275;
    public static final int DIVIDER2_X = 278;
    public static final int DETAIL_X0 = 281;
    public static final int DETAIL_X1 = 413;

    // ---- rail tabs / 左栏标签 ----
    public static final int TAB_H = 48;
    public static final int TAB_GAP = 3;
    public static final int TAB_LABEL_X = 7;
    public static final int TAB_LABEL_Y = 5;
    public static final int TAB_ICON_X = 4;
    public static final int TAB_ICON_Y = 15;
    public static final int TAB_TEXT_X = 28;
    public static final int TAB_NAME_Y = 16;
    public static final int TAB_DETAIL_Y = 27;
    public static final int TAB_STRIP_X = 7;
    public static final int TAB_STRIP_Y = 38;
    /** Half-size item icons in the strip: 8 px on a 9 px pitch. 标签底部的半尺寸物品图标：8 像素，间距 9 像素。 */
    public static final int MINI = 8;
    public static final int MINI_PITCH = 9;
    /** Attachment pips in a gun tab: 5 px on a 7 px pitch. 枪械标签中的配件点：5 像素，间距 7 像素。 */
    public static final int PIP = 5;
    public static final int PIP_PITCH = 7;

    // ---- section header (centre and detail) / 分区标题（中间与详情）----
    public static final int HEADER_TEXT_Y = 24;
    public static final int HEADER_RULE_Y = 34;

    // ---- chips / 筛选标签 ----
    public static final int CHIPS_Y = 37;
    public static final int CHIP_H = 11;
    public static final int CHIP_PAD = 4;
    public static final int CHIP_GAP = 3;
    public static final int CHIP_PITCH = CHIP_H + 3;
    public static final int CHIP_MIN_W = 18;
    public static final int CHIP_TEXT_Y = 2;

    // ---- list / 列表 ----
    public static final int LIST_TOP_PLAIN = 37;
    public static final int ROW_H = 23;
    /** Room right of the rows for the scroll rod. 行右侧留给滚动条的空间。 */
    public static final int GUTTER = 5;
    public static final int ROW_ICON_X = 3;
    public static final int ROW_ICON_Y = 3;
    public static final int ROW_TEXT_X = 22;
    public static final int ROW_LINE1_Y = 4;
    public static final int ROW_LINE2_Y = 13;
    public static final int ROW_RIGHT_PAD = 4;
    public static final int ROW_BAR_W = 2;
    public static final int GEAR_CHECK_X = 4;
    public static final int GEAR_CHECK_Y = 7;
    public static final int CHECK_BOX = 9;
    public static final int GEAR_ICON_X = 16;
    public static final int GEAR_TEXT_X = 36;
    public static final int ARMOR_TEXT_X = 6;
    public static final int PIECE_PITCH = 17;
    /** Tall enough that descenders clear the bottom line. 高度足以让下伸笔画不压到底线。 */
    public static final int TAG_H = 10;
    public static final int TAG_PAD = 2;
    public static final int ROD_INSET = 2;
    public static final int ROD_HIT = 5;
    public static final int THUMB_MIN = 10;

    // ---- detail / 详情 ----
    public static final int DETAIL_WELL_Y = 38;
    public static final int DETAIL_WELL_H = 52;
    /** The big gun icon is a 16 px item drawn 3x. 大枪械图标为 16 像素物品放大 3 倍。 */
    public static final int BIG_SCALE = 3;
    public static final int DETAIL_NAME_Y = 94;
    public static final int DETAIL_AMMO_Y = 105;
    public static final int SLOTS_LABEL_Y = 119;
    public static final int SLOTS_RULE_Y = 129;
    public static final int SLOTS_Y = 132;
    public static final int SLOT_COLS = 3;
    public static final int SLOT_GAP = 3;
    public static final int SLOT_H = 36;
    public static final int SLOT_WELL = 20;
    public static final int SLOT_WELL_Y = 3;
    public static final int SLOT_LABEL_Y = 26;
    public static final int DETAIL_HINT_Y = 213;
    public static final int DETAIL_LIST_Y = 38;
    public static final int CARRIED_ROW_H = 18;
    public static final int CARRIED_TEXT_X = 21;
    public static final int CARRIED_TEXT_Y = 5;
    public static final int SET_NAME_Y = 39;
    public static final int SET_RULE_Y = 48;
    public static final int PIECE_ROW_Y = 52;
    public static final int PIECE_ROW_H = 24;
    public static final int PIECE_TEXT_X = 25;
    public static final int PIECE_LABEL_Y = 2;
    public static final int PIECE_NAME_Y = 12;
    public static final int NOTE_LINE = 10;

    // ---- footer / 页脚 ----
    public static final int BUTTON_Y = 232;
    public static final int BUTTON_H = 14;
    public static final int BUTTON_PAD = 8;
    public static final int BUTTON_MIN_W = 52;
    public static final int BUTTON_GAP = 4;
    public static final int BUTTON_TEXT_Y = 3;
    public static final int HINT_X = 8;
    public static final int HINT_Y = 235;

    /** Panel-local rect; right and bottom are exclusive. 面板局部矩形；右缘与下缘为开区间。 */
    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return x + w;
        }

        public int bottom() {
            return y + h;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private final double originX;
    private final double originY;
    private final double scale;

    private LoadoutLayout(double originX, double originY, double scale) {
        this.originX = originX;
        this.originY = originY;
        this.scale = scale;
    }

    /**
     * Centred at 1:1 when the scaled screen has room, otherwise scaled down uniformly to fit with a margin.
     * 缩放后屏幕放得下时 1:1 居中，否则整体等比缩小以留出边距。
     */
    public static LoadoutLayout of(int screenWidth, int screenHeight) {
        double fit = Math.min((screenWidth - 2.0 * SCREEN_MARGIN) / PANEL_W,
                (screenHeight - 2.0 * SCREEN_MARGIN) / PANEL_H);
        double scale = Math.max(0.25, Math.min(1.0, fit));
        double width = PANEL_W * scale;
        double height = PANEL_H * scale;
        // Whole pixels at 1:1 keep every hairline crisp. / 1:1 时取整像素，细线保持清晰。
        double x = scale == 1.0 ? Math.floor((screenWidth - width) / 2) : (screenWidth - width) / 2;
        double y = scale == 1.0 ? Math.floor((screenHeight - height) / 2) : (screenHeight - height) / 2;
        return new LoadoutLayout(Math.max(0, x), Math.max(0, y), scale);
    }

    public double originX() {
        return originX;
    }

    public double originY() {
        return originY;
    }

    public double scale() {
        return scale;
    }

    /** Screen point to panel-local. 屏幕坐标转面板局部坐标。 */
    public double localX(double screenX) {
        return (screenX - originX) / scale;
    }

    public double localY(double screenY) {
        return (screenY - originY) / scale;
    }

    /** Panel-local to screen, rounded outwards for scissor rects. 面板局部转屏幕坐标（剪裁矩形向外取整）。 */
    public int screenLeft(int localX) {
        return (int) Math.floor(originX + localX * scale);
    }

    public int screenRight(int localX) {
        return (int) Math.ceil(originX + localX * scale);
    }

    public int screenTop(int localY) {
        return (int) Math.floor(originY + localY * scale);
    }

    public int screenBottom(int localY) {
        return (int) Math.ceil(originY + localY * scale);
    }

    public static Rect panel() {
        return new Rect(0, 0, PANEL_W, PANEL_H);
    }

    // ---- rail / 左栏 ----

    /** Tab {@code index} of the rail, top to bottom. 左栏第 index 个标签，自上而下。 */
    public static Rect tab(int index) {
        return new Rect(RAIL_X0, CONTENT_TOP + index * (TAB_H + TAB_GAP), RAIL_X1 - RAIL_X0, TAB_H);
    }

    public static int tabAt(double x, double y, int tabs) {
        for (int index = 0; index < tabs; index++) {
            if (tab(index).contains(x, y)) {
                return index;
            }
        }
        return -1;
    }

    public static Rect tabWell(Rect tab) {
        return new Rect(tab.x() + TAB_ICON_X, tab.y() + TAB_ICON_Y, SLOT_WELL, SLOT_WELL);
    }

    public static int tabTextWidth() {
        return RAIL_X1 - RAIL_X0 - TAB_TEXT_X - 4;
    }

    // ---- centre: header and chips / 中间：标题与筛选标签 ----

    public static int listWidth() {
        return LIST_X1 - LIST_X0;
    }

    /**
     * Filter chips flowed left to right from the chip row, wrapping onto further rows. A label's chip is never
     * narrower than {@link #CHIP_MIN_W}, nor wider than the list. 筛选标签自左向右排布，放不下时换行。
     */
    public static List<Rect> chips(int[] labelWidths) {
        List<Rect> rects = new ArrayList<>(labelWidths.length);
        int x = LIST_X0;
        int y = CHIPS_Y;
        for (int labelWidth : labelWidths) {
            int w = Math.min(listWidth(), Math.max(CHIP_MIN_W, labelWidth + 2 * CHIP_PAD));
            if (x > LIST_X0 && x + w > LIST_X1) {
                x = LIST_X0;
                y += CHIP_PITCH;
            }
            rects.add(new Rect(x, y, w, CHIP_H));
            x += w + CHIP_GAP;
        }
        return rects;
    }

    /** Rows of chips the rects take, 0 without chips. 筛选标签占用的行数，没有标签时为 0。 */
    public static int chipRows(List<Rect> chips) {
        return chips.isEmpty() ? 0 : (chips.getLast().y() - CHIPS_Y) / CHIP_PITCH + 1;
    }

    /** The "back to weapons" button on the chip row of the attachment list. 配件列表筛选行上的「返回」按钮。 */
    public static Rect back(int labelWidth) {
        return new Rect(LIST_X0, CHIPS_Y, Math.min(listWidth(), labelWidth + 2 * CHIP_PAD), CHIP_H);
    }

    // ---- centre: list / 中间：列表 ----

    /** The clipped list viewport below {@code chipRows} rows of chips. 位于若干行筛选标签之下的裁剪列表视口。 */
    public static Rect viewport(int chipRows) {
        int top = chipRows <= 0 ? LIST_TOP_PLAIN : CHIPS_Y + chipRows * CHIP_PITCH + 1;
        return new Rect(LIST_X0, top, listWidth(), Math.max(ROW_H, CONTENT_BOTTOM - top));
    }

    public static int contentHeight(int rows) {
        return Math.max(0, rows) * ROW_H;
    }

    public static int maxScroll(Rect viewport, int rows) {
        return Math.max(0, contentHeight(rows) - viewport.h());
    }

    public static int clampScroll(Rect viewport, int rows, int scroll) {
        return Math.max(0, Math.min(maxScroll(viewport, rows), scroll));
    }

    public static boolean scrolls(Rect viewport, int rows) {
        return maxScroll(viewport, rows) > 0;
    }

    /** Row {@code index} at the given scroll; may lie partly outside the viewport. 第 index 行；可能部分位于视口外。 */
    public static Rect row(Rect viewport, int index, int scroll) {
        return new Rect(viewport.x(), viewport.y() + index * ROW_H - scroll, viewport.w() - GUTTER, ROW_H);
    }

    /** Row index under the point inside the viewport, else -1. 视口内该点下的行号，否则为 -1。 */
    public static int rowAt(Rect viewport, double x, double y, int scroll, int rows) {
        if (!viewport.contains(x, y)) {
            return -1;
        }
        for (int index = 0; index < rows; index++) {
            if (row(viewport, index, scroll).contains(x, y)) {
                return index;
            }
        }
        return -1;
    }

    public static Rect rowIcon(Rect row, int iconX) {
        return new Rect(row.x() + iconX, row.y() + ROW_ICON_Y, 16, 16);
    }

    public static Rect gearCheck(Rect row) {
        return new Rect(row.x() + GEAR_CHECK_X, row.y() + GEAR_CHECK_Y, CHECK_BOX, CHECK_BOX);
    }

    /** Piece icon {@code index} of an armor row, right-aligned. 护甲行第 index 个部件图标，右对齐。 */
    public static Rect armorPiece(Rect row, int index, int pieces) {
        int x0 = row.right() - ROW_RIGHT_PAD - pieces * PIECE_PITCH + 1;
        return new Rect(x0 + index * PIECE_PITCH, row.y() + ROW_ICON_Y, 16, 16);
    }

    /** The 1 px rod right of the rows, or null when nothing scrolls. 行右侧 1 像素滚动条；不滚动时为 null。 */
    public static @Nullable Rect rod(Rect viewport, int rows) {
        if (!scrolls(viewport, rows)) {
            return null;
        }
        return new Rect(viewport.right() - ROD_INSET - 1, viewport.y() + 1, 1, viewport.h() - 2);
    }

    /** The wider strip that grabs the rod. 抓取滚动条的较宽区域。 */
    public static @Nullable Rect rodHit(Rect viewport, int rows) {
        Rect rod = rod(viewport, rows);
        return rod == null ? null : new Rect(viewport.right() - ROD_HIT, rod.y(), ROD_HIT, rod.h());
    }

    /** The thumb, 3 px wide and centred on the rod. 滑块，宽 3 像素，以滚动条为中心。 */
    public static @Nullable Rect thumb(Rect viewport, int rows, int scroll) {
        Rect rod = rod(viewport, rows);
        if (rod == null) {
            return null;
        }
        int height = thumbHeight(rod, viewport, rows);
        int max = maxScroll(viewport, rows);
        int y = rod.y() + (max == 0 ? 0 : clampScroll(viewport, rows, scroll) * (rod.h() - height) / max);
        return new Rect(rod.x() - 1, y, 3, height);
    }

    private static int thumbHeight(Rect rod, Rect viewport, int rows) {
        return Math.min(rod.h(), Math.max(THUMB_MIN, rod.h() * viewport.h() / Math.max(1, contentHeight(rows))));
    }

    /**
     * The scroll that puts the thumb's top at {@code thumbTop} (drag), clamped.
     * 使滑块顶边位于 {@code thumbTop} 的滚动量（拖动），已夹取。
     */
    public static int scrollForThumb(Rect viewport, int rows, double thumbTop) {
        Rect rod = rod(viewport, rows);
        if (rod == null) {
            return 0;
        }
        int travel = rod.h() - thumbHeight(rod, viewport, rows);
        if (travel <= 0) {
            return 0;
        }
        double fraction = (thumbTop - rod.y()) / travel;
        return clampScroll(viewport, rows, (int) Math.round(fraction * maxScroll(viewport, rows)));
    }

    // ---- detail / 详情 ----

    public static int detailWidth() {
        return DETAIL_X1 - DETAIL_X0;
    }

    public static Rect detailWell() {
        return new Rect(DETAIL_X0, DETAIL_WELL_Y, detailWidth(), DETAIL_WELL_H);
    }

    /** Top-left of the 3x gun icon, centred in the well. 3 倍枪械图标的左上角，居中于物品井。 */
    public static int bigIconX() {
        return DETAIL_X0 + (detailWidth() - 16 * BIG_SCALE) / 2;
    }

    public static int bigIconY() {
        return DETAIL_WELL_Y + (DETAIL_WELL_H - 16 * BIG_SCALE) / 2;
    }

    /** Attachment slot cell {@code ordinal}: three per row, two rows. 第 ordinal 个配件槽格：每行三个，共两行。 */
    public static Rect slot(int ordinal) {
        int w = (detailWidth() - (SLOT_COLS - 1) * SLOT_GAP) / SLOT_COLS;
        int col = ordinal % SLOT_COLS;
        int row = ordinal / SLOT_COLS;
        return new Rect(DETAIL_X0 + col * (w + SLOT_GAP), SLOTS_Y + row * (SLOT_H + SLOT_GAP), w, SLOT_H);
    }

    public static int slotAt(double x, double y, int slots) {
        for (int index = 0; index < slots; index++) {
            if (slot(index).contains(x, y)) {
                return index;
            }
        }
        return -1;
    }

    public static Rect slotWell(Rect slot) {
        return new Rect(slot.x() + (slot.w() - SLOT_WELL) / 2, slot.y() + SLOT_WELL_Y, SLOT_WELL, SLOT_WELL);
    }

    /** Row {@code index} of the carried-gear recap. 随身装备清单第 index 行。 */
    public static Rect carriedRow(int index) {
        return new Rect(DETAIL_X0, DETAIL_LIST_Y + index * CARRIED_ROW_H, detailWidth(), CARRIED_ROW_H);
    }

    /** Row {@code index} of the armor-set pieces, below the set name. 护甲套部件第 index 行，位于套名之下。 */
    public static Rect pieceRow(int index) {
        return new Rect(DETAIL_X0, PIECE_ROW_Y + index * PIECE_ROW_H, detailWidth(), PIECE_ROW_H - 2);
    }

    public static Rect pieceWell(Rect pieceRow) {
        return new Rect(pieceRow.x(), pieceRow.y(), SLOT_WELL, SLOT_WELL);
    }

    // ---- footer / 页脚 ----

    public static int buttonWidth(int labelWidth) {
        return Math.max(BUTTON_MIN_W, labelWidth + 2 * BUTTON_PAD);
    }

    /** Confirm sits at the right edge. 确认按钮位于右缘。 */
    public static Rect confirm(int labelWidth) {
        int w = buttonWidth(labelWidth);
        return new Rect(DETAIL_X1 - w, BUTTON_Y, w, BUTTON_H);
    }

    /** Cancel sits left of Confirm. 取消按钮位于确认按钮左侧。 */
    public static Rect cancel(int labelWidth, int confirmLabelWidth) {
        int w = buttonWidth(labelWidth);
        return new Rect(confirm(confirmLabelWidth).x() - BUTTON_GAP - w, BUTTON_Y, w, BUTTON_H);
    }
}
