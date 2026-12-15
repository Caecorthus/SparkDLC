package dev.caecorthus.sparkdlc.guidebook.decor;

import static dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette.*;

import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;

/**
 * Fixed, short strokes shared by the live guide and the offline compositor. The detailed illustrations are cached.
 * 实时指南与离线预览共用的简短笔画。细节繁多的插图另行缓存。
 */
public final class GuidePrint {
    private GuidePrint() {
    }

    /** A punched corner, in whole GUI pixels. 整像素切角。 */
    public static void cut(PixelSink s, int x, int y, int w, int h, int ink) {
        s.fill(x + 2, y, x + w - 2, y + h, ink);
        s.fill(x, y + 2, x + 2, y + h - 2, ink);
        s.fill(x + w - 2, y + 2, x + w, y + h - 2, ink);
    }

    public static void frame(PixelSink s, Region r, boolean reader, boolean trim) {
        int x = r.x(), y = r.y(), w = r.width(), h = r.height();
        cut(s, x + 2, y + 3, w, h, 0x68030B12);
        cut(s, x, y, w, h, EDGE);
        cut(s, x + 1, y + 1, w - 2, h - 2, RAIL);
        cut(s, x + 2, y + 2, w - 4, h - 4, NIGHT);
        s.fill(x + 3, y + 3, r.right() - 3, y + 20, PANEL);
        s.fill(x + 3, y + 20, r.right() - 3, y + 21, RAIL);
        if (trim) {
            s.fill(x + 4, y + 1, r.right() - 4, y + 2, 0xFF66888A);
            s.fill(x + 4, y + 1, x + 24, y + 2, GOLD);
            s.fill(r.right() - 24, y + 1, r.right() - 4, y + 2, GOLD);
        }
        if (reader) {
            s.fill(x + 5, y + 22, r.right() - 5, r.bottom() - 5, PAPER);
            s.fill(x + 5, r.bottom() - 6, r.right() - 5, r.bottom() - 5, PAPER_EDGE);
            s.fill(x + 5, y + 22, x + 7, r.bottom() - 6, PAPER_EDGE);
        } else {
            s.fill(x + 3, r.bottom() - 21, r.right() - 3, r.bottom() - 3, PANEL);
        }
    }

    /** A route line links the two sides of the binding. 装订扣把左右两页连接成册。 */
    public static void binding(PixelSink s, int x, int cy) {
        s.fill(x - 7, cy - 2, x + 3, cy + 3, EDGE);
        s.fill(x - 6, cy - 1, x + 2, cy + 2, 0xFF996D42);
        s.fill(x - 6, cy - 1, x + 2, cy, GOLD);
    }

    public static void control(PixelSink s, Region box, boolean lit, boolean close) {
        cut(s, box.x(), box.y(), box.width(), box.height(), lit ? (close ? 0xFFAC4545 : MINT) : NIGHT);
    }

    public static void well(PixelSink s, Region r, boolean focused) {
        cut(s, r.x() - 1, r.y() - 1, r.width() + 2, r.height() + 2, focused ? MINT : RAIL);
        cut(s, r.x(), r.y(), r.width(), r.height(), EDGE);
    }

    public static void row(PixelSink s, int x, int right, int y, int h, int depth,
                           boolean expanded, boolean selected, boolean hot, boolean focused) {
        if (selected || hot || depth == 0) {
            s.fill(x, y, right, y + h, selected ? MINT : hot ? RAIL : expanded ? 0xFF254954 : PANEL);
        }
        if (depth == 0 && expanded) {
            s.fill(x, y, x + 2, y + h, GOLD);
        } else if (depth == 2 && !selected) {
            s.fill(x + 8, y, x + 9, y + h, RAIL);
            s.fill(x + 9, y + h / 2, x + 12, y + h / 2 + 1, RAIL);
        }
        if (focused) {
            s.fill(x, y, right, y + 1, GOLD);
            s.fill(x, y + h - 1, right, y + h, GOLD);
        }
    }

    /** The small lozenge retains the authored hue even against the selected row. 菱形在选中底色上仍保留条目原色。 */
    public static void jewel(PixelSink s, int x, int y, int rgb) {
        s.fill(x + 1, y, x + 4, y + 5, FAINT);
        s.fill(x, y + 1, x + 5, y + 4, FAINT);
        s.fill(x + 1, y + 1, x + 4, y + 4, DecorPalette.opaque(rgb));
        s.set(x + 1, y + 1, TEXT);
    }

    public static void scroll(PixelSink s, int x, int y, int h, int top, int thumb, boolean hot, boolean paper) {
        s.fill(x + 1, y, x + 2, y + h, paper ? PAPER_EDGE : RAIL);
        s.fill(x, top, x + 3, top + thumb, paper ? hot ? NIGHT : TEAL : hot ? GOLD : MINT);
        int mid = top + thumb / 2;
        s.fill(x, mid - 1, x + 3, mid, paper ? PAPER : NIGHT);
        s.fill(x, mid + 1, x + 3, mid + 2, paper ? PAPER : NIGHT);
    }

    public static void tooltip(PixelSink s, int x, int y, int w, int h) {
        cut(s, x - 4, y - 4, w + 8, h + 8, EDGE);
        cut(s, x - 3, y - 3, w + 6, h + 6, PANEL);
        s.fill(x - 3, y - 2, x - 2, y + h + 2, MINT);
    }

    /** A seven-pixel station marker. 七像素车站标记。 */
    public static void station(PixelSink s, int x, int y, int ink) {
        s.fill(x + 1, y - 1, x + 4, y + 6, ink);
        s.fill(x - 1, y + 1, x + 6, y + 4, ink);
        s.fill(x, y, x + 5, y + 5, ink);
    }

    /** Action ticket with a separate compartment for the play or code sign. 带独立播放或代码标志的操作票。 */
    public static void action(PixelSink s, int x, int y, int w, int h, boolean source, boolean hot, boolean dark) {
        int ink = source ? PANEL : TEAL;
        cut(s, x, y, w, h, dark ? hot ? TEAL : RAIL : hot ? MINT : source ? 0xFFDCE3E1 : 0xFFCEE8DB);
        cut(s, x, y, 20, h, dark ? NIGHT : ink);
        s.fill(x + 18, y, x + 20, y + h, dark ? NIGHT : ink);
        s.fill(x + w - 4, y + 3, x + w - 3, y + h - 3, dark ? MINT : ink);
    }
}
