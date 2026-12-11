package dev.caecorthus.sparkdlc.guidebook.source;

import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;

/**
 * Geometry of the guidebook's source view inside the reader's sheet: a file strip on top, a status line at the bottom
 * and between them the line-number gutter, the code viewport and its scrollbar. All in GUI pixels; the code sits on a
 * grid of {@link #CELL} x {@link #LINE} pixels per column and line.
 * 指南书源码视图在正文纸张区域内的几何：顶部文件栏、底部状态行，中间是行号栏、代码视口与滚动条。单位为 GUI 像素；
 * 代码铺在每列 {@link #CELL}、每行 {@link #LINE} 像素的网格上。
 *
 * @param panel  the whole view (the sheet) / 整个视图（纸张区域）
 * @param gutter line numbers, right-aligned / 行号栏，右对齐
 * @param code   scissored code viewport / 被裁剪的代码视口
 * @param track  vertical scrollbar track, also its drag hit / 纵向滚动条轨道，同时是拖动热区
 */
public record SourceViewLayout(Region panel, Region strip, Region status, Region gutter, Region code, Region track) {
    /** Width of one column: half a Unifont glyph at the game's half scale. 一列的宽度：半角 Unifont 字形在游戏内的宽度。 */
    public static final int CELL = 4;
    public static final int LINE = 9;
    public static final int STRIP_HEIGHT = 15;
    public static final int STATUS_HEIGHT = 12;
    /** Space above the first line and left of the first column. 首行上方与首列左侧的留白。 */
    public static final int PAD = 3;
    public static final int TRACK_WIDTH = 6;
    /** Height of one row of the file list. 文件列表每行的高度。 */
    public static final int PICK_ROW = 11;
    private static final int MIN_THUMB = 12;

    public static SourceViewLayout of(Region sheet, int lineCount) {
        int digits = Math.max(2, String.valueOf(Math.max(1, lineCount)).length());
        int top = sheet.y() + STRIP_HEIGHT;
        int height = Math.max(0, sheet.height() - STRIP_HEIGHT - STATUS_HEIGHT);
        int gutterWidth = Math.min(digits * CELL + 8, Math.max(0, sheet.width() - TRACK_WIDTH));
        int codeX = sheet.x() + gutterWidth;
        int codeWidth = Math.max(0, sheet.width() - gutterWidth - TRACK_WIDTH);
        return new SourceViewLayout(sheet,
                new Region(sheet.x(), sheet.y(), sheet.width(), Math.min(STRIP_HEIGHT, sheet.height())),
                new Region(sheet.x(), top + height, sheet.width(), Math.max(0, sheet.bottom() - top - height)),
                new Region(sheet.x(), top, gutterWidth, height),
                new Region(codeX, top, codeWidth, height),
                new Region(codeX + codeWidth, top, TRACK_WIDTH, height));
    }

    /** Scroll content height for {@code lineCount} lines. lineCount 行对应的滚动内容高度。 */
    public static int contentHeight(int lineCount) {
        return PAD + lineCount * LINE + PAD;
    }

    public int maxScrollY(int lineCount) {
        return Math.max(0, contentHeight(lineCount) - code.height());
    }

    /** One spare column after the longest line. 最长一行之后多留一列。 */
    public int maxScrollX(int columns) {
        return Math.max(0, PAD + (columns + 1) * CELL - code.width());
    }

    /** First line with any pixel inside the viewport. 视口内露出任何像素的第一行。 */
    public int firstLine(int scrollY) {
        return Math.max(0, (scrollY - PAD) / LINE);
    }

    /** One past the last visible line. 最后一个可见行的下一行。 */
    public int endLine(int scrollY, int lineCount) {
        return Math.min(lineCount, Math.max(0, (scrollY + code.height() - PAD + LINE - 1) / LINE));
    }

    /** Screen y of a line's top. 某行顶边的屏幕 y。 */
    public int lineY(int line, int scrollY) {
        return code.y() + PAD + line * LINE - scrollY;
    }

    /** Screen x of a column's left edge. 某列左缘的屏幕 x。 */
    public int columnX(int column, int scrollX) {
        return code.x() + PAD + column * CELL - scrollX;
    }

    public int thumbSize(int lineCount) {
        return Math.min(track.height(),
                Math.max(MIN_THUMB, track.height() * code.height() / Math.max(1, contentHeight(lineCount))));
    }

    public int thumbY(int scrollY, int lineCount) {
        return track.y() + (int) ((long) scrollY * (track.height() - thumbSize(lineCount))
                / Math.max(1, maxScrollY(lineCount)));
    }

    /** Scroll that centres the thumb on pointer y. 使滑块中心对准指针 y 的滚动量。 */
    public int scrollForThumb(double pointerY, int lineCount) {
        int thumb = thumbSize(lineCount);
        double fraction = (pointerY - track.y() - thumb / 2.0) / Math.max(1, track.height() - thumb);
        return (int) Math.round(Math.max(0, Math.min(1, fraction)) * maxScrollY(lineCount));
    }

    /**
     * The file strip, left to right: back, the file tab (name, caret; opens the list), then the "n / m" count and the
     * previous / next buttons at the right. On a narrow strip the back label goes first (the arrow stays), then the
     * count. 文件栏自左向右：返回、文件标签（文件名与小箭头，点击打开列表），右侧是“n / m”计数与上一个 / 下一个按钮。
     * 栏太窄时先省略返回文字（箭头保留），再省略计数。
     *
     * @param backLabel  the back button also shows its label / 返回按钮是否带文字
     * @param count      zero width when dropped / 被省略时宽度为 0
     * @param nameRoom   pixels left for the file name inside the tab / 标签内留给文件名的宽度
     */
    public record Strip(Region back, boolean backLabel, Region tab, int nameRoom, Region count, Region previous,
                        Region next) {
        public static final int BUTTON = 13;
        private static final int BACK_ICON = 13;
        private static final int TAB_CHROME = 5 + 4 + 5 + 4;
        private static final int MIN_NAME = 60;

        public static Strip fit(Region strip, int backLabelWidth, int nameWidth, int countWidth) {
            int y = strip.y();
            int h = strip.height() - 1;
            Region next = new Region(strip.right() - 1 - BUTTON, y, BUTTON, h);
            Region previous = new Region(next.x() - BUTTON, y, BUTTON, h);
            int backFull = BACK_ICON + backLabelWidth + 4;
            int room = previous.x() - strip.x();
            int wanted = Math.min(nameWidth, MIN_NAME) + TAB_CHROME;
            boolean label = room - backFull - countWidth - 9 >= wanted;
            boolean counted = room - (label ? backFull : BACK_ICON) - countWidth - 9 >= wanted;
            Region back = new Region(strip.x(), y, label ? backFull : BACK_ICON, h);
            Region count = new Region(previous.x() - (counted ? countWidth + 3 : 0), y, counted ? countWidth : 0, h);
            int tabX = back.right() + 1;
            int tabRoom = Math.max(0, count.x() - 6 - tabX);
            int tabWidth = Math.min(tabRoom, nameWidth + TAB_CHROME);
            return new Strip(back, label, new Region(tabX, y, tabWidth, h), Math.max(0, tabWidth - TAB_CHROME), count,
                    previous, next);
        }
    }

    /**
     * The drop-down file list under the tab, kept inside the code area; it scrolls when the files do not fit.
     * 文件标签下方的下拉文件列表，限制在代码区内；文件放不下时可滚动。
     *
     * @param box  outer box (1 px border) / 外框（1 像素边）
     * @param rows visible row count / 可见行数
     */
    public record Picker(Region box, int rows) {
        public static Picker fit(SourceViewLayout layout, Region tab, int files, int widestRow) {
            int left = layout.panel().x() + 2;
            int right = layout.panel().right() - 2;
            int width = Math.min(right - left, Math.max(tab.width(), widestRow + 2));
            int x = Math.max(left, Math.min(tab.x(), right - width));
            int y = layout.strip().bottom() - 1;
            int room = layout.status().y() - 2 - y - 2;
            int rows = Math.max(1, Math.min(files, room / PICK_ROW));
            return new Picker(new Region(x, y, width, rows * PICK_ROW + 2), rows);
        }

        public Region inner() {
            return new Region(box.x() + 1, box.y() + 1, box.width() - 2, box.height() - 2);
        }

        public int maxScroll(int files) {
            return Math.max(0, files - rows);
        }

        /** File index under the pointer, or -1. 指针下的文件下标；没有则为 -1。 */
        public int rowAt(double x, double y, int scroll, int files) {
            if (!inner().contains(x, y)) {
                return -1;
            }
            int row = ((int) Math.floor(y) - inner().y()) / PICK_ROW + scroll;
            return row < files ? row : -1;
        }
    }
}
