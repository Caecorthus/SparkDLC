package dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor;

import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSetEdit;
import org.jetbrains.annotations.Nullable;

/**
 * Client only, pure geometry of the armor-set editor ("armory ledger"): a 420 x 250 sheet with the title strip, the
 * list of sets on the left (rows, scroll rod, "+ New set"), the right pane with the selected set (name box, delete
 * button, the five places as a row of drop tiles) above the administrator's own inventory (the worn group: four armor
 * slots, worn headset and off hand; the main inventory, 3 x 9; the hotbar), two hint lines, and the footer (count,
 * status, Save, Cancel). Every coordinate is panel-local; {@link #of} centres the panel and scales it down uniformly
 * only when the scaled screen is too small. {@code ArmorSetScreen} paints with exactly these rects and hit-tests
 * through the same methods, so what is painted is what is clicked. No client types: the screen measures label widths
 * and passes them in. Right and bottom edges are exclusive, like {@code DrawContext.fill}.
 * 仅客户端，护甲套编辑界面（「军械登记簿」）的纯几何：420 × 250 的图纸，含标题栏、左侧套装列表（行、滚动条、「+ 新建套装」）、
 * 右侧窗格（所选套装：名称框、删除按钮、一排五个可放置的位置格；其下为管理员自己的背包：穿戴组即四个护甲槽、佩戴的耳机与副手，
 * 3 × 9 的主背包，以及快捷栏）、两行提示，以及页脚（数量、状态、保存、取消）。所有坐标都是面板局部坐标；{@link #of} 让面板居中，
 * 仅在缩放后屏幕过小时整体等比缩小。{@code ArmorSetScreen} 严格按这些矩形绘制并用同样的方法判定点击，绘制即命中。不含客户端类型，
 * 标签宽度由界面测量后传入。右缘与下缘为开区间（与 fill 一致）。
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

    // ---- right pane: name ----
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
    public static final int RULE_X = 145;
    public static final int RULE_RIGHT = 412;

    // ---- right pane: the five places, one row of tiles ----
    public static final int PLACE_TOP = 55;
    public static final int PLACE_W = 49;
    public static final int PLACE_H = 44;
    public static final int PLACE_GAP = 4;
    /** The row of five tiles, centred in the pane. 五个位置格组成的一排，在窗格中居中。 */
    public static final int PLACE_X = PANE_X + (PANE_RIGHT - PANE_X - (5 * PLACE_W + 4 * PLACE_GAP)) / 2;
    public static final int PLACE_LABEL_DY = 2;
    public static final int WELL = 20;
    public static final int PLACE_WELL_DY = 11;
    public static final int PLACE_TAG_DY = 34;
    /** Horizontal text inset inside a tile. 位置格内文字的水平内边距。 */
    public static final int PLACE_TEXT_PAD = 2;

    // ---- right pane: the administrator's inventory ----
    public static final int INV_LABEL_Y = 103;
    public static final int INV_TOP = 113;
    /** A vanilla-sized slot: 16 px item and a 1 px frame. 原版大小的格子：16 像素物品加 1 像素边框。 */
    public static final int CELL = 18;
    public static final int INV_COLS = 9;
    public static final int HOTBAR_GAP = 4;
    public static final int WORN_GROUP_GAP = 8;
    /** Worn group (2 columns) + gap + 9 columns, centred in the pane. 穿戴组（2 列）+ 间隔 + 9 列，在窗格中居中。 */
    public static final int INV_W = 2 * CELL + WORN_GROUP_GAP + INV_COLS * CELL;
    public static final int WORN_X = PANE_X + (PANE_RIGHT - PANE_X - INV_W) / 2;
    public static final int WORN2_X = WORN_X + CELL;
    public static final int MAIN_X = WORN2_X + CELL + WORN_GROUP_GAP;
    public static final int HOTBAR_Y = INV_TOP + 3 * CELL + HOTBAR_GAP;
    public static final int INV_BOTTOM = HOTBAR_Y + CELL;
    public static final int HINT_TOP = 193;
    public static final int HINT_PITCH = 9;
    /** Hint lines that fit above the footer rule. 页脚分隔线以上放得下的提示行数。 */
    public static final int HINT_LINES = 3;
    /** Every slot code a cell stands for, in no particular order. 每个格子对应的栏位编码，无特定顺序。 */
    private static final int[] CELL_SLOTS = cellSlots();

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

    /** The drop tile of a place: label, well, origin tag. 某位置的放置格：标签、物品井、来源标签。 */
    public static Rect placeTile(ArmorPiece piece) {
        return new Rect(PLACE_X + piece.ordinal() * (PLACE_W + PLACE_GAP), PLACE_TOP, PLACE_W, PLACE_H);
    }

    /** The item well centred in a place tile. 位置格中居中的物品井。 */
    public static Rect placeWell(ArmorPiece piece) {
        Rect tile = placeTile(piece);
        return new Rect(tile.x() + (tile.w() - WELL) / 2, tile.y() + PLACE_WELL_DY, WELL, WELL);
    }

    public static @Nullable ArmorPiece placeAt(double x, double y) {
        for (ArmorPiece piece : ArmorPiece.values()) {
            if (placeTile(piece).contains(x, y)) {
                return piece;
            }
        }
        return null;
    }

    // ---- inventory / 背包 ----

    private static int[] cellSlots() {
        int[] slots = new int[ArmorSetModel.OFF_HAND + 2];
        for (int slot = 0; slot <= ArmorSetModel.OFF_HAND; slot++) {
            slots[slot] = slot;
        }
        slots[ArmorSetModel.OFF_HAND + 1] = ArmorSetEdit.WORN_HEADSET;
        return slots;
    }

    /**
     * The cell of an {@link ArmorSetEdit} slot code: 0-8 the hotbar, 9-35 the main inventory (3 rows of 9), 36-39 the
     * armor column (head on top, feet at the bottom, as in vanilla), {@link ArmorSetEdit#WORN_HEADSET} beside the head
     * and 40 (off hand) beside the feet. Null for any other code.
     * {@link ArmorSetEdit} 栏位编码对应的格子：0-8 为快捷栏，9-35 为主背包（3 行 9 列），36-39 为护甲列（与原版一样头在上、脚在下），
     * {@link ArmorSetEdit#WORN_HEADSET} 在头部旁，40（副手）在脚部旁。其他编码为 null。
     */
    public static @Nullable Rect inventoryCell(int slot) {
        if (slot >= 0 && slot < ArmorSetModel.HOTBAR_SIZE) {
            return new Rect(MAIN_X + slot * CELL, HOTBAR_Y, CELL, CELL);
        }
        if (slot >= ArmorSetModel.HOTBAR_SIZE && slot < ArmorSetModel.MAIN_SIZE) {
            int index = slot - ArmorSetModel.HOTBAR_SIZE;
            return new Rect(MAIN_X + index % INV_COLS * CELL, INV_TOP + index / INV_COLS * CELL, CELL, CELL);
        }
        if (slot >= ArmorSetModel.ARMOR_FEET && slot <= ArmorSetModel.ARMOR_HEAD) {
            return new Rect(WORN_X, INV_TOP + (ArmorSetModel.ARMOR_HEAD - slot) * CELL, CELL, CELL);
        }
        if (slot == ArmorSetEdit.WORN_HEADSET) {
            return new Rect(WORN2_X, INV_TOP, CELL, CELL);
        }
        if (slot == ArmorSetModel.OFF_HAND) {
            return new Rect(WORN2_X, INV_TOP + 3 * CELL, CELL, CELL);
        }
        return null;
    }

    /** Every slot code that has a cell. 每个有格子的栏位编码。 */
    public static int[] inventorySlots() {
        return CELL_SLOTS.clone();
    }

    /**
     * The slot code of the cell under the point, else {@link ArmorSetModel#NOTHING}.
     * 该点下格子的栏位编码，否则为 {@link ArmorSetModel#NOTHING}。
     */
    public static int inventoryCellAt(double x, double y) {
        if (x < WORN_X || x >= MAIN_X + INV_COLS * CELL || y < INV_TOP || y >= INV_BOTTOM) {
            return ArmorSetModel.NOTHING;
        }
        for (int slot : CELL_SLOTS) {
            Rect cell = inventoryCell(slot);
            if (cell != null && cell.contains(x, y)) {
                return slot;
            }
        }
        return ArmorSetModel.NOTHING;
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
