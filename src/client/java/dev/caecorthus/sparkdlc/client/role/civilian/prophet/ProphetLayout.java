package dev.caecorthus.sparkdlc.client.role.civilian.prophet;

/**
 * Both folios use integer zoom. Painting and hit tests share local, half-open rectangles. Vanilla widgets and
 * scissors need their screen coordinates. / 两本册子均按整数倍缩放。绘制与点击共用左闭右开的局部矩形，
 * 原版控件与裁剪区使用屏幕坐标。
 */
record ProphetLayout(int x, int y, int w, int h, int scale) {
    record Rect(int x, int y, int w, int h) {
        int right() {
            return x + w;
        }

        int bottom() {
            return y + h;
        }

        boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }
    }

    private static ProphetLayout center(int width, int height, int w, int h) {
        int scale = width >= w * 2 + 8 && height >= h * 2 + 8 ? 2 : 1;
        return new ProphetLayout((width - w * scale) / 2, (height - h * scale) / 2, w, h, scale);
    }

    double localX(double mouseX) {
        return (mouseX - x) / scale;
    }

    double localY(double mouseY) {
        return (mouseY - y) / scale;
    }

    Rect screen(Rect area) {
        return new Rect(x + area.x * scale, y + area.y * scale, area.w * scale, area.h * scale);
    }

    static final class Book {
        static final Rect NAMES = new Rect(14, 129, 114, 24);
        static final Rect PROPHECIES = new Rect(14, 156, 114, 24);
        static final Rect DONE = new Rect(14, 188, 114, 22);
        static final Rect PREVIOUS = new Rect(154, 188, 25, 22);
        static final Rect NEXT = new Rect(268, 188, 25, 22);
        static final Rect INDICATOR = new Rect(PREVIOUS.right(), 188, NEXT.x - PREVIOUS.right(), 22);
        static final Rect TEXT = new Rect(158, 39, 136, 140);
        static final int LINE_HEIGHT = 10;

        private Book() {
        }

        static ProphetLayout of(int width, int height) {
            return center(width, height, 312, 224);
        }
    }

    static final class Prophecy {
        private static final int BAR = 3;
        private static final int GUTTER = 4;
        static final int ROW_HEIGHT = 26;
        static final int LABEL_INSET = 22;
        static final int NAME_INSET = 26;

        final ProphetLayout frame;
        final Rect list;
        final Rect grid;
        final Rect confirm;
        final Rect cancel;
        final int cellHeight;
        private final Rect[] cells;
        final int rowWidth;
        final int maxListScroll;
        final int maxGridScroll;

        Prophecy(int width, int height, int victims, int causes) {
            // Each sheet has its own illustration, spine and writing area. / 每种尺寸都有独立的插画、书脊和书写区。
            boolean large = width >= 522 && height >= 296 && (width < 836 || height < 472);
            boolean small = width < 422;
            int w = large ? 514 : small ? 312 : 414;
            int h = large ? 288 : 232;
            int spine = large ? 184 : small ? 114 : 154;
            int top = large ? 72 : 64;
            frame = center(width, height, w, h);
            list = new Rect(9, top, spine - 24, large ? 7 * ROW_HEIGHT : 5 * ROW_HEIGHT);
            grid = new Rect(spine + 9, top, w - spine - 25, h - 48 - top);
            cellHeight = grid.h / 6;
            maxListScroll = Math.max(0, victims * ROW_HEIGHT - list.h);
            maxGridScroll = Math.max(0, (causes + 1) / 2 * cellHeight - grid.h);
            rowWidth = contentWidth(list, maxListScroll);
            // Leave room for the long English penalty label. / 给英文的惩罚死因留足宽度。
            int available = contentWidth(grid, maxGridScroll) - GUTTER;
            int leftWidth = available / 2 + 4;
            cells = new Rect[causes];
            for (int i = 0; i < causes; i++) {
                boolean left = i % 2 == 0;
                cells[i] = new Rect(left ? grid.x : grid.x + leftWidth + GUTTER, grid.y + i / 2 * cellHeight,
                        left ? leftWidth : available - leftWidth, cellHeight);
            }
            cancel = new Rect(grid.x, h - 32, small ? 50 : 66, 20);
            confirm = new Rect(cancel.right() + 5, cancel.y, grid.right() - cancel.right() - 5, cancel.h);
        }

        private static int contentWidth(Rect area, int maxScroll) {
            return area.w - (maxScroll > 0 ? BAR + 2 : 0);
        }

        Rect row(int index, int scroll) {
            return new Rect(list.x, list.y + index * ROW_HEIGHT - scroll, rowWidth, ROW_HEIGHT);
        }

        int rowAt(double x, double y, int scroll) {
            return list.contains(x, y) && x < list.x + rowWidth ? (int) (y - list.y + scroll) / ROW_HEIGHT : -1;
        }

        Rect cell(int index, int scroll) {
            Rect r = cells[index];
            return scroll == 0 ? r : new Rect(r.x, r.y - scroll, r.w, r.h);
        }

        int cellAt(double x, double y, int scroll) {
            if (!grid.contains(x, y)) {
                return -1;
            }
            for (int i = 0; i < cells.length; i++) {
                if (cells[i].contains(x, y + scroll)) {
                    return i;
                }
            }
            return -1;
        }

        static Rect thumb(Rect area, int scroll, int maxScroll) {
            int h = Math.max(8, area.h * area.h / (area.h + maxScroll));
            return new Rect(area.right() - BAR, area.y + scroll * (area.h - h) / maxScroll, BAR, h);
        }
    }
}
