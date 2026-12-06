package dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor;

import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import org.jetbrains.annotations.Nullable;

/**
 * Client only, pure geometry of the armor-set editor ("armory ledger"): a 420 x 250 sheet with the title strip, the
 * list of sets on the left (rows, scroll rod, "+ New set"), the right pane that shows either the selected set (name
 * box, delete button, five place rows) or the piece picker (back button, one row per choice: the stored piece, none,
 * and every fitting stack of the administrator's inventory), and the footer (count, status, Save, Cancel). Every coordinate is panel-local; {@link #of} centres the panel and scales it down
 * uniformly only when the scaled screen is too small. {@code ArmorSetScreen} paints with exactly these rects and
 * hit-tests through the same methods, so what is painted is what is clicked. No client types: the screen measures
 * label widths and passes them in. Right and bottom edges are exclusive, like {@code DrawContext.fill}.
 * 仅客户端，护甲套编辑界面（「军械登记簿」）的纯几何：420 × 250 的图纸，含标题栏、左侧套装列表（行、滚动条、「+ 新建套装」）、
 * 右侧窗格（显示所选套装：名称框、删除按钮、五个位置行；或显示部件选择器：返回按钮、每个选项一行，即已保存的部件、无，以及
 * 管理员背包中每个合适的物品堆）以及页脚（数量、
 * 状态、保存、取消）。所有坐标都是面板局部坐标；{@link #of} 让面板居中，仅在缩放后屏幕过小时整体等比缩小。
 * {@code ArmorSetScreen} 严格按这些矩形绘制并用同样的方法判定点击，绘制即命中。不含客户端类型，标签宽度由界面测量后传入。
 * 右缘与下缘为开区间（与 fill 一致）。
 */
public final class ArmorSetLayout {
    // ---- sheet ----
    public static final int PANEL_W = 420;
    public static final int PANEL_H = 250;
    public static final int SCREEN_MARGIN = 4;
    public static final int INNER = 3;
    public static final int ZONE_STEP = 40;
    public static final int TITLE_RULE_Y = 19;
    public static final int TITLE_ICON_X = 7;
    public static final int TITLE_ICON_Y = 5;
    public static final int TITLE_X = 20;
    public static final int TITLE_Y = 6;
    public static final int TITLE_RIGHT = 412;
    public static final int DIVIDER_X = 140;
    public static final int BODY_TOP = 20;
    public static final int FOOTER_RULE_Y = 224;

    // ---- buttons ----
    public static final int BUTTON_H = 12;
    public static final int BUTTON_PAD = 5;
    public static final int BUTTON_TEXT_Y = 2;
    public static final int BUTTON_MIN_W = 40;

    // ---- set list (left) ----
    public static final int LIST_LABEL_X = 8;
    public static final int LIST_LABEL_Y = 24;
    public static final int LIST_RULE_Y = 34;
    public static final int LIST_X = 5;
    public static final int LIST_RIGHT = 134;
    public static final int LIST_TOP = 35;
    public static final int LIST_ROW_H = 28;
    /** Exactly six rows, so a wheel step of one row lands on a row edge. 恰好六行，滚轮每步一行时落在行边界上。 */
    public static final int LIST_BOTTOM = LIST_TOP + 6 * LIST_ROW_H;
    public static final int LIST_ROD_X = 135;
    public static final int ROW_INDEX_X = 4;
    public static final int ROW_NAME_X = 18;
    public static final int ROW_NAME_Y = 4;
    public static final int ROW_STRIP_Y = 14;
    /** Tiny piece cells in a row: 12 px icons (items drawn at 3/4). 行内小格：12 像素图标（物品按 3/4 绘制）。 */
    public static final int MINI = 12;
    public static final int MINI_PITCH = 14;
    public static final int NEW_X = 8;
    public static final int NEW_Y = 207;
    public static final int NEW_W = 128;
    public static final int NEW_H = 13;

    // ---- right pane ----
    public static final int PANE_X = 147;
    public static final int PANE_RIGHT = 410;
    public static final int HEAD_Y = 24;
    public static final int BOX_Y = 23;
    public static final int BOX_H = 14;
    /** Inset of the text inside the name box. 名称框内文字的内边距。 */
    public static final int BOX_TEXT_DX = 4;
    public static final int BOX_TEXT_DY = 3;
    public static final int NAME_LABEL_Y = 26;
    public static final int NAME_STATUS_Y = 40;
    public static final int PANE_RULE_Y = 51;
    public static final int PLACE_X = 145;
    public static final int PLACE_RIGHT = 412;
    public static final int PLACE_TOP = 55;
    public static final int PLACE_PITCH = 30;
    public static final int PLACE_H = 28;
    public static final int PLACE_LABEL_DX = 5;
    public static final int PLACE_LABEL_W = 47;
    public static final int WELL = 20;
    public static final int PLACE_WELL_DY = 4;
    public static final int PLACE_TEXT_GAP = 6;
    public static final int PLACE_LINE1_Y = 5;
    public static final int PLACE_LINE2_Y = 16;
    public static final int CHEVRON_RIGHT = 8;
    public static final int HINT_Y = 210;

    // ---- picker ----
    public static final int PICKER_INFO_Y = 40;
    public static final int CHOICE_X = 147;
    public static final int CHOICE_RIGHT = 406;
    public static final int CHOICE_TOP = 53;
    /** One choice row: a 20 px well and two text lines. 一个选项行：20 像素物品井与两行文字。 */
    public static final int CHOICE_ROW_H = 22;
    /** Exactly seven rows, so a wheel step of one row lands on a row edge. 恰好七行，滚轮每步一行时落在行边界上。 */
    public static final int CHOICE_BOTTOM = CHOICE_TOP + 7 * CHOICE_ROW_H;
    public static final int CHOICE_ROD_X = 407;
    public static final int CHOICE_WELL_DX = 3;
    public static final int CHOICE_WELL_DY = 1;
    public static final int CHOICE_TEXT_GAP = 6;
    public static final int CHOICE_LINE1_Y = 3;
    public static final int CHOICE_LINE2_Y = 12;
    public static final int CHOICE_TEXT_PAD = 5;
    public static final int PICKER_HINT_Y = 212;

    // ---- footer ----
    public static final int FOOTER_Y = 229;
    public static final int FOOTER_H = 14;
    public static final int COUNT_X = 8;
    public static final int FOOTER_TEXT_Y = 232;
    public static final int FOOTER_GAP = 4;

    // ---- scroll ----
    public static final int ROD_W = 3;
    public static final int THUMB_MIN = 10;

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

    private ArmorSetLayout(double originX, double originY, double scale) {
        this.originX = originX;
        this.originY = originY;
        this.scale = scale;
    }

    /**
     * Centred at 1:1 when the scaled screen has room, otherwise scaled down uniformly to fit with a margin.
     * 缩放后屏幕放得下时 1:1 居中，否则整体等比缩小以留出边距。
     */
    public static ArmorSetLayout of(int screenWidth, int screenHeight) {
        double fit = Math.min((screenWidth - 2.0 * SCREEN_MARGIN) / PANEL_W,
                (screenHeight - 2.0 * SCREEN_MARGIN) / PANEL_H);
        double scale = Math.max(0.25, Math.min(1.0, fit));
        double width = PANEL_W * scale;
        double height = PANEL_H * scale;
        // Whole pixels at 1:1 keep every hairline crisp. / 1:1 时取整像素，细线保持清晰。
        double x = scale == 1.0 ? Math.floor((screenWidth - width) / 2) : (screenWidth - width) / 2;
        double y = scale == 1.0 ? Math.floor((screenHeight - height) / 2) : (screenHeight - height) / 2;
        return new ArmorSetLayout(Math.max(0, x), Math.max(0, y), scale);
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

    /** A button sized to its label, never narrower than {@link #BUTTON_MIN_W}. 按标签定宽的按钮，不窄于最小宽度。 */
    public static int buttonWidth(int labelWidth) {
        return Math.max(BUTTON_MIN_W, labelWidth + 2 * BUTTON_PAD);
    }

    // ---- set list / 套装列表 ----

    /** The clipped list viewport. 裁剪后的列表视口。 */
    public static Rect list() {
        return new Rect(LIST_X, LIST_TOP, LIST_RIGHT - LIST_X, LIST_BOTTOM - LIST_TOP);
    }

    /** List row {@code index} at the given scroll; may lie partly outside the viewport. 第 index 行；可能部分在视口外。 */
    public static Rect listRow(int index, int scroll) {
        return new Rect(LIST_X, LIST_TOP + index * LIST_ROW_H - scroll, LIST_RIGHT - LIST_X, LIST_ROW_H);
    }

    /** The list row under the point inside the viewport, else -1. 视口内该点下的行号，否则为 -1。 */
    public static int listRowAt(double x, double y, int scroll, int rows) {
        if (!list().contains(x, y)) {
            return -1;
        }
        int index = (int) Math.floor((y - LIST_TOP + scroll) / LIST_ROW_H);
        return index >= 0 && index < rows ? index : -1;
    }

    /** The tiny cell of {@code piece} in a list row. 列表行中某位置的小格。 */
    public static Rect miniCell(Rect row, ArmorPiece piece) {
        return new Rect(row.x() + ROW_NAME_X + piece.ordinal() * MINI_PITCH, row.y() + ROW_STRIP_Y, MINI, MINI);
    }

    public static int listMaxScroll(int rows) {
        return maxScroll(Math.max(0, rows) * LIST_ROW_H, list().h());
    }

    public static Rect listRod() {
        return new Rect(LIST_ROD_X, LIST_TOP, ROD_W, LIST_BOTTOM - LIST_TOP);
    }

    public static Rect newButton() {
        return new Rect(NEW_X, NEW_Y, NEW_W, NEW_H);
    }

    // ---- set editor / 套装编辑 ----

    /** Delete button, right-aligned in the pane head; sized for the wider of its two labels. 删除按钮，按两种标签中较宽者定宽。 */
    public static Rect deleteButton(int labelWidth) {
        int w = buttonWidth(labelWidth);
        return new Rect(PANE_RIGHT - w, HEAD_Y, w, BUTTON_H);
    }

    /** The name box between the "Name" label and the delete button. 「名称」标签与删除按钮之间的名称框。 */
    public static Rect nameBox(int labelWidth, int deleteLabelWidth) {
        int x = PANE_X + labelWidth + 5;
        int right = deleteButton(deleteLabelWidth).x() - 6;
        return new Rect(x, BOX_Y, Math.max(20, right - x), BOX_H);
    }

    public static Rect placeRow(ArmorPiece piece) {
        return new Rect(PLACE_X, PLACE_TOP + piece.ordinal() * PLACE_PITCH, PLACE_RIGHT - PLACE_X, PLACE_H);
    }

    public static Rect placeWell(ArmorPiece piece) {
        Rect row = placeRow(piece);
        return new Rect(row.x() + PLACE_LABEL_DX + PLACE_LABEL_W, row.y() + PLACE_WELL_DY, WELL, WELL);
    }

    /** Left edge of a place row's item text. 位置行物品文字的左缘。 */
    public static int placeTextX(ArmorPiece piece) {
        return placeWell(piece).right() + PLACE_TEXT_GAP;
    }

    /** Right edge (exclusive) of a place row's item text, left of the chevron. 位置行物品文字的右缘（箭头左侧）。 */
    public static int placeTextRight(ArmorPiece piece) {
        return placeRow(piece).right() - CHEVRON_RIGHT - 6;
    }

    public static @Nullable ArmorPiece placeAt(double x, double y) {
        for (ArmorPiece piece : ArmorPiece.values()) {
            if (placeRow(piece).contains(x, y)) {
                return piece;
            }
        }
        return null;
    }

    // ---- picker / 选择器 ----

    public static Rect backButton(int labelWidth) {
        // The arrow glyph takes 4 px plus a 3 px gap before the label. / 箭头图形占 4 像素，与标签间隔 3 像素。
        return new Rect(PANE_X, HEAD_Y, buttonWidth(labelWidth + 7), BUTTON_H);
    }

    /** The clipped viewport of the choice rows. 裁剪后的选项行视口。 */
    public static Rect choices() {
        return new Rect(CHOICE_X, CHOICE_TOP, CHOICE_RIGHT - CHOICE_X, CHOICE_BOTTOM - CHOICE_TOP);
    }

    /** Choice row {@code index} at the given scroll; may lie partly outside the viewport. 第 index 个选项行；可能部分在视口外。 */
    public static Rect choiceRow(int index, int scroll) {
        return new Rect(CHOICE_X, CHOICE_TOP + index * CHOICE_ROW_H - scroll, CHOICE_RIGHT - CHOICE_X, CHOICE_ROW_H);
    }

    /** The choice row under the point inside the viewport, else -1. 视口内该点下的选项行，否则为 -1。 */
    public static int choiceAt(double x, double y, int scroll, int rows) {
        if (!choices().contains(x, y)) {
            return -1;
        }
        int index = (int) Math.floor((y - CHOICE_TOP + scroll) / CHOICE_ROW_H);
        return index >= 0 && index < rows ? index : -1;
    }

    /** The item well of a choice row. 选项行的物品井。 */
    public static Rect choiceWell(Rect row) {
        return new Rect(row.x() + CHOICE_WELL_DX, row.y() + CHOICE_WELL_DY, WELL, WELL);
    }

    /** Left edge of a choice row's text. 选项行文字的左缘。 */
    public static int choiceTextX(Rect row) {
        return choiceWell(row).right() + CHOICE_TEXT_GAP;
    }

    /** Right edge (exclusive) of a choice row's text. 选项行文字的右缘（开区间）。 */
    public static int choiceTextRight(Rect row) {
        return row.right() - CHOICE_TEXT_PAD;
    }

    public static int choiceMaxScroll(int rows) {
        return maxScroll(Math.max(0, rows) * CHOICE_ROW_H, choices().h());
    }

    public static Rect choiceRod() {
        return new Rect(CHOICE_ROD_X, CHOICE_TOP, ROD_W, CHOICE_BOTTOM - CHOICE_TOP);
    }

    // ---- footer / 页脚 ----

    public static Rect cancelButton(int labelWidth) {
        int w = buttonWidth(labelWidth);
        return new Rect(PANE_RIGHT - w, FOOTER_Y, w, FOOTER_H);
    }

    public static Rect saveButton(int labelWidth, int cancelLabelWidth) {
        int w = buttonWidth(labelWidth);
        return new Rect(cancelButton(cancelLabelWidth).x() - FOOTER_GAP - w, FOOTER_Y, w, FOOTER_H);
    }

    // ---- scrolling / 滚动 ----

    public static int maxScroll(int content, int viewport) {
        return Math.max(0, content - viewport);
    }

    public static int clamp(int scroll, int max) {
        return Math.max(0, Math.min(max, scroll));
    }

    /** The thumb in {@code rod}, or null when nothing scrolls. 滚动条滑块；无需滚动时为 null。 */
    public static @Nullable Rect thumb(Rect rod, int scroll, int max) {
        if (max <= 0) {
            return null;
        }
        int content = rod.h() + max;
        int height = Math.min(rod.h(), Math.max(THUMB_MIN, rod.h() * rod.h() / content));
        int y = rod.y() + clamp(scroll, max) * (rod.h() - height) / max;
        return new Rect(rod.x(), y, rod.w(), height);
    }

    /**
     * Scroll for a thumb whose top is dragged to {@code thumbTop}; the inverse of {@link #thumb}.
     * 把滑块顶部拖到 {@code thumbTop} 时对应的滚动量；与 {@link #thumb} 互逆。
     */
    public static int scrollForThumb(Rect rod, int max, double thumbTop) {
        Rect thumb = thumb(rod, 0, max);
        if (thumb == null) {
            return 0;
        }
        int travel = rod.h() - thumb.h();
        if (travel <= 0) {
            return 0;
        }
        return clamp((int) Math.round((thumbTop - rod.y()) * max / travel), max);
    }
}
