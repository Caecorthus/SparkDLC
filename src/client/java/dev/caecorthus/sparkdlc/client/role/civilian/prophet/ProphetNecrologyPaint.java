package dev.caecorthus.sparkdlc.client.role.civilian.prophet;

import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetLayout.Book;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetLayout.Rect;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetNecrologyBookScreen.Tab;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.Label;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetPaint.Mark;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Embroidered cover, index ribbons and a single leaf of the reader's records. / 刺绣封面、索引缎带与阅读者的一页记录。 */
final class ProphetNecrologyPaint {
    static final int GOLD_INK = 0xFF844609;
    private final ProphetPaint paint;
    private final TextRenderer font;
    private final Label title;
    private final Label names;
    private final Label prophecies;
    private final Label done;
    private final List<OrderedText> emptyNames;
    private final List<OrderedText> emptyProphecies;
    private int page = -1;
    private int count;
    private Label indicator;

    ProphetNecrologyPaint(ProphetLayout layout, TextRenderer font, Text title, Text names, Text prophecies) {
        this.paint = new ProphetPaint(layout, "necrology", font);
        this.font = font;
        this.title = paint.fit(title, 58);
        this.names = paint.fit(names, Book.NAMES.w() - 36);
        this.prophecies = paint.fit(prophecies, Book.PROPHECIES.w() - 36);
        done = paint.fit(ScreenTexts.DONE, Book.DONE.w() - 8);
        emptyNames = font.wrapLines(Text.translatable("gui.sparkdlc.prophet_necrology.names.empty"), Book.TEXT.w());
        emptyProphecies = font.wrapLines(Text.translatable("gui.sparkdlc.prophet_necrology.prophecies.empty"),
                Book.TEXT.w());
    }

    void pageNumber(int current, int pages) {
        if (page != current || count != pages) {
            page = current;
            count = pages;
            indicator = paint.fit(Text.translatable("book.pageIndicator", page + 1, count), Book.INDICATOR.w());
        }
    }

    void draw(DrawContext c, Tab tab, List<List<OrderedText>> rows, double x, double y, @Nullable Rect focus) {
        boolean first = tab == Tab.NAMES;
        boolean back = page > 0;
        boolean next = page + 1 < count;
        paint.draw(c, () -> {
            ProphetPaint.batch(c, () -> {
                int line = 0;
                for (int i = 0; i + 1 < rows.size(); i++) {
                    line += rows.get(i).size() + ProphetNecrologyPages.ROW_GAP_LINES;
                    int rule = Book.TEXT.y() + line * Book.LINE_HEIGHT - 6;
                    c.fill(Book.TEXT.x(), rule, Book.TEXT.right() - 5, rule + 1, 0xFFF0DDBD);
                }
                tab(c, Book.NAMES, first, hot(Book.NAMES, x, y, focus));
                tab(c, Book.PROPHECIES, !first, hot(Book.PROPHECIES, x, y, focus));
                if (hot(Book.DONE, x, y, focus)) {
                    ProphetPaint.ribbon(c, Book.DONE, ProphetPaint.GOLD);
                } else {
                    ProphetPaint.fill(c, Book.DONE, ProphetPaint.HOVER);
                }
                if (back && hot(Book.PREVIOUS, x, y, focus)) {
                    ProphetPaint.ribbon(c, Book.PREVIOUS, ProphetPaint.GOLD);
                }
                if (next && hot(Book.NEXT, x, y, focus)) {
                    ProphetPaint.ribbon(c, Book.NEXT, ProphetPaint.GOLD);
                }
            });
            paint.title(c, title, 71, 15);
            ProphetPaint.mark(c, first ? Mark.EYE : Mark.QUILL, 22, (first ? Book.PROPHECIES : Book.NAMES).y() + 4);
            paint.text(c, names, 44, Book.NAMES.y() + 8, first ? ProphetPaint.INK : ProphetPaint.CREAM);
            paint.text(c, prophecies, 44, Book.PROPHECIES.y() + 8, first ? ProphetPaint.CREAM : ProphetPaint.INK);
            paint.centered(c, done, Book.DONE, hot(Book.DONE, x, y, focus) ? ProphetPaint.INK : ProphetPaint.CREAM);
            paint.text(c, first ? names : prophecies, Book.TEXT.x(), 17, ProphetPaint.INK);
            paint.centered(c, indicator, Book.INDICATOR, ProphetPaint.DIM);
            if (back) {
                ProphetPaint.mark(c, Mark.BACK, Book.PREVIOUS.x() + 4, Book.PREVIOUS.y() + 3);
            }
            if (next) {
                ProphetPaint.mark(c, Mark.NEXT, Book.NEXT.x() + 4, Book.NEXT.y() + 3);
            }
            drawRows(c, rows, first);
        });
    }

    private static boolean hot(Rect area, double x, double y, @Nullable Rect focus) {
        return area == focus || area.contains(x, y);
    }

    private static void tab(DrawContext c, Rect area, boolean selected, boolean hot) {
        if (selected) {
            ProphetPaint.ribbon(c, area, ProphetPaint.GOLD);
            for (int i = 0; i < 4; i++) {
                c.fill(area.x() + 12 + i, area.y() + 8 + i, area.x() + 14 + i, area.bottom() - 8 - i,
                        ProphetPaint.INK);
            }
        } else if (hot) {
            ProphetPaint.fill(c, area, ProphetPaint.HOVER);
            c.fill(area.x(), area.y() + 2, area.x() + 2, area.bottom() - 2, ProphetPaint.CREAM);
        }
    }

    /** Draws rows top-down with a one-line gap, never past the last book line. / 自上而下绘制各行并空一行，不超出书页末行。 */
    private void drawRows(DrawContext c, List<List<OrderedText>> rows, boolean first) {
        int line = 0;
        if (rows.isEmpty()) {
            drawLines(c, first ? emptyNames : emptyProphecies, 0, ProphetPaint.DIM);
            return;
        }
        for (List<OrderedText> row : rows) {
            drawLines(c, row, line, ProphetPaint.INK);
            line += row.size() + ProphetNecrologyPages.ROW_GAP_LINES;
        }
    }

    private void drawLines(DrawContext c, List<OrderedText> row, int line, int color) {
        for (OrderedText text : row) {
            if (line >= ProphetNecrologyPages.MAX_PAGE_LINES) {
                return;
            }
            c.drawText(font, text, Book.TEXT.x(), Book.TEXT.y() + line * Book.LINE_HEIGHT, color, false);
            line++;
        }
    }
}
