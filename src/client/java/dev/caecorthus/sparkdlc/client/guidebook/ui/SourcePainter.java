package dev.caecorthus.sparkdlc.client.guidebook.ui;

import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;
import dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette;
import dev.caecorthus.sparkdlc.guidebook.source.SourceGrid;
import dev.caecorthus.sparkdlc.guidebook.source.SourceTokenKind;
import dev.caecorthus.sparkdlc.guidebook.source.SourceViewLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Stateless drawing of the guidebook's source view ("查看源码"): a dark editor panel over the reader's sheet, with a
 * file strip, a line-number gutter, syntax-coloured code on a fixed grid and a status line. Geometry comes from
 * {@link SourceViewLayout}; state and input stay with {@code client.guidebook.source.SourceView}.
 * 指南书源码视图（“查看源码”）的无状态绘制：盖在正文纸张上的深色编辑器面板，含文件栏、行号栏、铺在等宽网格上的语法着色
 * 代码与状态行。几何来自 {@link SourceViewLayout}；状态与输入由 {@code client.guidebook.source.SourceView} 负责。
 */
public final class SourcePainter {
    // ---- editor palette (night train), ARGB / 编辑器配色（夜车）
    public static final int BACKGROUND = 0xFF0D202C;
    public static final int GUTTER = GuidePalette.NIGHT;
    public static final int GUTTER_RULE = GuidePalette.RAIL;
    public static final int LINE_NUMBER = 0xFF94AFB8;
    public static final int CHROME = GuidePalette.PANEL;
    public static final int CHROME_EDGE = GuidePalette.EDGE;
    public static final int CHROME_TEXT = GuidePalette.TEXT;
    public static final int CHROME_MUTED = GuidePalette.MUTED;
    public static final int CHROME_OFF = 0xFF69868D;
    public static final int CHROME_HOVER = 0x3285E3CB;
    public static final int ACCENT = GuidePalette.MINT;
    public static final int ORIGIN_TAG = GuidePalette.GOLD;
    public static final int LIST = GuidePalette.NIGHT;
    public static final int LIST_EDGE = 0xFF618F94;
    public static final int LIST_CURRENT = 0xFF28555C;
    private static final int THUMB = 0xFF658890;
    private static final int THUMB_HOT = GuidePalette.GOLD;
    private static final int TRACK = GuidePalette.NIGHT;
    /** Left and right inset of the status text. 状态行文字的左右留白。 */
    public static final int STATUS_INSET = 8;

    /** The code font: built-in GNU Unifont, half a GUI pixel per font pixel. 代码字体：内置 GNU Unifont，每个字体像素为半个 GUI 像素。 */
    public static final Style CODE_FONT = Style.EMPTY.withFont(Identifier.ofVanilla("uniform"));

    private static final String[] ARROW_LEFT = {"..#", ".#.", "#..", ".#.", "..#"};
    private static final String[] ARROW_RIGHT = {"#..", ".#.", "..#", ".#.", "#.."};
    private static final String[] CARET_DOWN = {"#####", ".###.", "..#.."};

    private SourcePainter() {
    }

    /** One colour per token kind. 每个类别一种颜色。 */
    public static int color(SourceTokenKind kind) {
        return switch (kind) {
            case PLAIN, OPERATOR -> 0xFFDAE9E9;
            case KEYWORD -> 0xFFF7A37F;
            case TYPE -> 0xFF9DD4FF;
            case METHOD -> GuidePalette.GOLD;
            case CONSTANT -> 0xFFD8ABFF;
            case STRING -> 0xFFB4E696;
            case NUMBER -> 0xFF95DAD3;
            case COMMENT -> 0xFF93ACAF;
            case DOC_COMMENT -> 0xFF9BC5B4;
            case ANNOTATION -> 0xFFFFCD89;
        };
    }

    /**
     * Characters of the built-in {@code minecraft:uniform} font (GNU Unifont, which also covers the CJK of comments),
     * each drawn alone and centred on its own grid cell. The game's fonts are proportional (Unifont's glyphs are
     * cropped to their ink), so a line drawn as one string would not keep its columns. A glyph wider than half a cell
     * pair takes two cells. One instance per view; it caches per code point.
     * 内置 {@code minecraft:uniform} 字体（GNU Unifont，也覆盖注释里的汉字）的字符，逐个绘制并在各自的网格单元内居中。游戏字体
     * 是比例字体（Unifont 字形会按墨迹裁剪），整行作为一个字符串绘制无法保持列对齐。宽度超过半角的字形占两个单元。每个视图
     * 一个实例，按码点缓存。
     */
    public static final class Glyphs {
        /** A half-width Unifont glyph advances at most this far. 半角 Unifont 字形的最大步进。 */
        private static final int HALF_ADVANCE = 5;
        private final TextRenderer font;
        private final Glyph[] ascii = new Glyph[128];
        private final Map<Integer, Glyph> others = new HashMap<>();

        public Glyphs(TextRenderer font) {
            this.font = font;
        }

        /** Grid cells the code point takes: 1 or 2. 该码点占的网格单元数：1 或 2。 */
        public int columns(int codePoint) {
            return glyph(codePoint).columns();
        }

        private Glyph glyph(int codePoint) {
            if (codePoint < ascii.length) {
                Glyph cached = ascii[codePoint];
                return cached != null ? cached : (ascii[codePoint] = measure(codePoint));
            }
            return others.computeIfAbsent(codePoint, this::measure);
        }

        private Glyph measure(int codePoint) {
            OrderedText text = OrderedText.styled(codePoint, CODE_FONT);
            int advance = font.getWidth(text);
            int columns = advance > HALF_ADVANCE ? 2 : 1;
            // The glyph is advance - 1 wide; half pixels are fine (one screen pixel at GUI scale 2).
            // 字形宽度为 advance - 1；允许半像素（GUI 缩放 2 时正好一个屏幕像素）。
            float inset = Math.max(0, (columns * SourceViewLayout.CELL - (advance - 1)) / 2f);
            return new Glyph(text, inset, columns);
        }

        void draw(Matrix4f matrix, VertexConsumerProvider consumers, int codePoint, int x, int y, int color) {
            Glyph glyph = glyph(codePoint);
            font.draw(glyph.text(), x + glyph.inset(), y, color, false, matrix, consumers,
                    TextRenderer.TextLayerType.NORMAL, 0, 0xF000F0);
        }

        private record Glyph(OrderedText text, float inset, int columns) {
        }
    }

    /**
     * Strip and status text, fitted once per file and size.
     * 文件栏与状态行的文字，每个文件、每种尺寸排一次。
     *
     * @param back    "返回正文", drawn only when the strip keeps the label / 仅在文件栏保留文字时绘制
     * @param tag      the upstream origin's name beside the file name, or null / 文件名旁的上游出处名；没有则为 null
     * @param upstream the file is an upstream's: its tab is underlined in the origin colour, also when the tag did
     *                 not fit / 上游文件：标签下划线用出处色，出处名放不下时也一样
     * @param count    "n / m", drawn only when the strip keeps it / 仅在文件栏保留计数时绘制
     * @param status   in {@link #CODE_FONT} / 使用 CODE_FONT
     */
    public record Chrome(OrderedText back, OrderedText name, int nameWidth, @Nullable OrderedText tag,
                         boolean upstream, OrderedText count, OrderedText status) {
    }

    /** What the pointer is over this frame. 本帧指针所在的控件。 */
    public record Hover(boolean back, boolean tab, boolean previous, boolean next, boolean thumb) {
    }

    /** One row of the file list. 文件列表的一行。 */
    public record PickRow(OrderedText name, @Nullable OrderedText origin, int originWidth) {
    }

    /**
     * Backgrounds (over the reader's paper), the file strip and the status line.
     * 各块底色（盖在正文纸张上）、文件栏与状态行。
     *
     * @param pickable   more than one file: the tab shows its caret / 多于一个文件时标签带小箭头
     * @param pickerOpen the list is open: the tab is lit / 列表已打开时标签点亮
     */
    public static void panel(DrawContext c, TextRenderer f, SourceViewLayout l, SourceViewLayout.Strip s,
                             Chrome chrome, Hover hover, boolean pickable, boolean pickerOpen, boolean hasPrevious,
                             boolean hasNext) {
        Region p = l.panel();
        c.fill(p.x(), p.y(), p.right(), p.bottom(), BACKGROUND);
        Region g = l.gutter();
        c.fill(g.x(), g.y(), g.right() - 1, g.bottom(), GUTTER);
        c.fill(g.right() - 1, g.y(), g.right(), g.bottom(), GUTTER_RULE);
        Region t = l.track();
        c.fill(t.x(), t.y(), t.right(), t.bottom(), TRACK);

        Region strip = l.strip();
        c.fill(strip.x(), strip.y(), strip.right(), strip.bottom() - 1, CHROME);
        c.fill(strip.x(), strip.bottom() - 1, strip.right(), strip.bottom(), CHROME_EDGE);
        int textY = strip.y() + (strip.height() - 1 - 8) / 2;
        int iconY = strip.y() + (strip.height() - 1 - 5) / 2;
        button(c, s.back(), hover.back());
        ExpressPaint.bitmap(c, s.back().x() + 5, iconY, hover.back() ? CHROME_TEXT : ACCENT, ARROW_LEFT);
        if (s.backLabel()) {
            c.drawText(f, chrome.back(), s.back().x() + 13, textY, hover.back() ? 0xFFFFFFFF : ACCENT, false);
        }
        Region tab = s.tab();
        if (tab.width() > 0) {
            c.fill(tab.x(), tab.y(), tab.right(), tab.bottom(), pickerOpen ? LIST : BACKGROUND);
            if (hover.tab() && pickable && !pickerOpen) {
                c.fill(tab.x(), tab.y(), tab.right(), tab.bottom(), CHROME_HOVER);
            }
            c.fill(tab.x(), tab.bottom() - 2, tab.right(), tab.bottom(), chrome.upstream() ? ORIGIN_TAG : ACCENT);
            int x = tab.x() + 5;
            c.drawText(f, chrome.name(), x, textY, CHROME_TEXT, false);
            x += chrome.nameWidth();
            if (chrome.tag() != null) {
                c.drawText(f, chrome.tag(), x + 6, textY, ORIGIN_TAG, false);
            }
            if (pickable) {
                ExpressPaint.bitmap(c, tab.right() - 9, iconY + 1, hover.tab() || pickerOpen ? CHROME_TEXT
                        : CHROME_MUTED, CARET_DOWN);
            }
        }
        if (s.count().width() > 0) {
            c.drawText(f, chrome.count(), s.count().x(), textY, CHROME_MUTED, false);
        }
        button(c, s.previous(), hover.previous() && hasPrevious);
        ExpressPaint.bitmap(c, s.previous().x() + 6, iconY, !hasPrevious ? CHROME_OFF : hover.previous() ? 0xFFFFFFFF
                : CHROME_TEXT, ARROW_LEFT);
        button(c, s.next(), hover.next() && hasNext);
        ExpressPaint.bitmap(c, s.next().x() + 6, iconY, !hasNext ? CHROME_OFF : hover.next() ? 0xFFFFFFFF
                : CHROME_TEXT, ARROW_RIGHT);

        Region status = l.status();
        if (status.height() > 0) {
            c.fill(status.x(), status.y(), status.right(), status.y() + 1, CHROME_EDGE);
            c.fill(status.x(), status.y() + 1, status.right(), status.bottom(), CHROME);
            c.fill(status.x(), status.y() + 1, status.x() + 3, status.bottom(), chrome.upstream() ? ORIGIN_TAG : ACCENT);
            // Clear of the frame's corner plates, which overlap the sheet's bottom corners. 避开压在纸张底角上的角板。
            c.drawText(f, chrome.status(), status.x() + STATUS_INSET, status.y() + 1 + (status.height() - 1 - 8) / 2,
                    CHROME_TEXT, false);
        }
    }

    private static void button(DrawContext c, Region box, boolean lit) {
        if (lit) {
            c.fill(box.x(), box.y(), box.right(), box.bottom(), CHROME_HOVER);
        }
    }

    /**
     * Line numbers, the visible part of the code and the scrollbars. Only lines and columns inside the viewport are
     * drawn; each part is scissored to its own box.
     * 行号、代码的可见部分与滚动条。只绘制视口内的行与列；各部分裁剪在自己的区域内。
     */
    public static void code(DrawContext c, Glyphs glyphs, SourceViewLayout l, SourceGrid grid, int scrollX,
                            int scrollY, boolean thumbHot) {
        int lines = grid.lineCount();
        int first = l.firstLine(scrollY);
        int end = l.endLine(scrollY, lines);
        Region g = l.gutter();
        Region code = l.code();
        if (g.width() > 1 && g.height() > 0) {
            c.enableScissor(g.x(), g.y(), g.right() - 1, g.bottom());
            Matrix4f matrix = c.getMatrices().peek().getPositionMatrix();
            VertexConsumerProvider consumers = c.getVertexConsumers();
            int right = g.right() - 5;
            for (int line = first; line < end; line++) {
                int y = l.lineY(line, scrollY);
                int x = right;
                for (int number = line + 1; number > 0; number /= 10) {
                    x -= SourceViewLayout.CELL;
                    glyphs.draw(matrix, consumers, '0' + number % 10, x, y, LINE_NUMBER);
                }
            }
            c.disableScissor();
        }
        if (code.width() > 0 && code.height() > 0) {
            c.enableScissor(code.x(), code.y(), code.right(), code.bottom());
            Matrix4f matrix = c.getMatrices().peek().getPositionMatrix();
            VertexConsumerProvider consumers = c.getVertexConsumers();
            int firstColumn = Math.max(0, (scrollX - SourceViewLayout.PAD) / SourceViewLayout.CELL);
            int endColumn = (scrollX + code.width() - SourceViewLayout.PAD) / SourceViewLayout.CELL + 1;
            for (int line = first; line < end; line++) {
                SourceGrid.Row row = grid.row(line);
                int y = l.lineY(line, scrollY);
                int length = row.length();
                for (int index = row.firstVisible(firstColumn); index < length; index++) {
                    int column = row.column(index);
                    if (column >= endColumn) {
                        break;
                    }
                    int codePoint = row.codePoint(index);
                    if (codePoint != ' ') {
                        glyphs.draw(matrix, consumers, codePoint, l.columnX(column, scrollX), y,
                                color(row.kind(index)));
                    }
                }
            }
            c.disableScissor();
        }
        Region t = l.track();
        if (l.maxScrollY(lines) > 0 && t.height() > 0) {
            int thumb = l.thumbSize(lines);
            int y = l.thumbY(scrollY, lines);
            c.fill(t.x() + 1, y, t.right() - 1, y + thumb, thumbHot ? THUMB_HOT : THUMB);
        }
        int maxX = l.maxScrollX(grid.columns());
        if (maxX > 0 && code.width() > 24) {
            // A thin position bar; horizontal scrolling is by wheel. 细的位置条；横向滚动使用滚轮。
            int total = maxX + code.width();
            int bar = Math.max(12, code.width() * code.width() / total);
            int x = code.x() + (int) ((long) scrollX * (code.width() - bar) / maxX);
            c.fill(x, code.bottom() - 2, x + bar, code.bottom(), THUMB);
        }
    }

    /** The single muted line of a file whose text is not in the bundle. 文本不在包内的文件所显示的一行灰字。 */
    public static void missing(DrawContext c, TextRenderer f, SourceViewLayout l, OrderedText line) {
        Region code = l.code();
        if (code.width() <= 0 || code.height() <= 0) {
            return;
        }
        c.enableScissor(code.x(), code.y(), code.right(), code.bottom());
        c.drawText(f, line, code.x() + SourceViewLayout.PAD + 2, code.y() + SourceViewLayout.PAD + 2, CHROME_MUTED,
                false);
        c.disableScissor();
    }

    /**
     * The drop-down file list: current file tinted, hovered row washed, an upstream file's origin at the right.
     * The caller lifts it above the code (text sits slightly in front of fills of the same depth).
     * 下拉文件列表：当前文件着色，悬停行加亮，上游文件的出处靠右显示。调用方需把它抬到代码之上（同一深度下文字略高于色块）。
     */
    public static void picker(DrawContext c, TextRenderer f, SourceViewLayout.Picker picker, List<PickRow> rows,
                              int scroll, int current, int hovered) {
        Region box = picker.box();
        c.fill(box.x(), box.y(), box.right(), box.bottom(), LIST_EDGE);
        Region in = picker.inner();
        c.fill(in.x(), in.y(), in.right(), in.bottom(), LIST);
        boolean scrollable = rows.size() > picker.rows();
        int right = in.right() - (scrollable ? 4 : 0);
        c.enableScissor(in.x(), in.y(), in.right(), in.bottom());
        for (int slot = 0; slot < picker.rows() && slot + scroll < rows.size(); slot++) {
            int index = slot + scroll;
            PickRow row = rows.get(index);
            int y = in.y() + slot * SourceViewLayout.PICK_ROW;
            if (index == current) {
                c.fill(in.x(), y, right, y + SourceViewLayout.PICK_ROW, LIST_CURRENT);
                c.fill(in.x(), y, in.x() + 2, y + SourceViewLayout.PICK_ROW, ACCENT);
            }
            if (index == hovered) {
                c.fill(in.x(), y, right, y + SourceViewLayout.PICK_ROW, CHROME_HOVER);
            }
            int nameEnd = c.drawText(f, row.name(), in.x() + 4, y + 3, index == current ? 0xFFFFFFFF : CHROME_TEXT,
                    false);
            int originX = right - 4 - row.originWidth();
            if (row.origin() != null && nameEnd + 4 <= originX) {
                c.drawText(f, row.origin(), originX, y + 3, ORIGIN_TAG, false);
            }
        }
        c.disableScissor();
        if (scrollable) {
            int track = in.height();
            int thumb = Math.max(8, track * picker.rows() / rows.size());
            int y = in.y() + scroll * (track - thumb) / Math.max(1, picker.maxScroll(rows.size()));
            c.fill(in.right() - 3, in.y(), in.right(), in.bottom(), TRACK);
            c.fill(in.right() - 3, y, in.right(), y + thumb, THUMB_HOT);
        }
    }
}
