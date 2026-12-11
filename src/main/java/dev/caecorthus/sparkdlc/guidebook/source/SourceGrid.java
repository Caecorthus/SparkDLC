package dev.caecorthus.sparkdlc.guidebook.source;

import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Highlighted source laid on a fixed character grid for the viewer: every character has a start column, and a wide
 * character (a CJK ideograph in a comment) takes two columns, so columns line up as in an editor. Built once per file.
 * 铺在等宽字符网格上的高亮源码，供查看器绘制：每个字符都有起始列，宽字符（注释里的汉字）占两列，因此各列像编辑器里一样对齐。
 * 每个文件只构建一次。
 */
public final class SourceGrid {
    public static final SourceGrid EMPTY = new SourceGrid(new Row[0], 0);
    private static final SourceTokenKind[] KINDS = SourceTokenKind.values();

    private final Row[] rows;
    private final int columns;

    private SourceGrid(Row[] rows, int columns) {
        this.rows = rows;
        this.columns = columns;
    }

    /**
     * @param columnsOf how many columns (1 or 2) a code point takes; the caller knows the font
     *                  / 一个码点占几列（1 或 2）；由了解字体的调用方决定
     */
    public static SourceGrid of(List<SourceLine> lines, IntUnaryOperator columnsOf) {
        Row[] rows = new Row[lines.size()];
        int widest = 0;
        for (int index = 0; index < rows.length; index++) {
            List<SourceSpan> spans = lines.get(index).spans();
            int count = 0;
            for (SourceSpan span : spans) {
                count += span.text().codePointCount(0, span.text().length());
            }
            int[] codePoints = new int[count];
            int[] starts = new int[count];
            byte[] kinds = new byte[count];
            int at = 0;
            int column = 0;
            for (SourceSpan span : spans) {
                String text = span.text();
                byte kind = (byte) span.kind().ordinal();
                for (int offset = 0; offset < text.length(); ) {
                    int codePoint = text.codePointAt(offset);
                    offset += Character.charCount(codePoint);
                    codePoints[at] = codePoint;
                    starts[at] = column;
                    kinds[at] = kind;
                    at++;
                    column += codePoint == ' ' ? 1 : Math.max(1, Math.min(2, columnsOf.applyAsInt(codePoint)));
                }
            }
            rows[index] = new Row(codePoints, starts, kinds, column);
            widest = Math.max(widest, column);
        }
        return new SourceGrid(rows, widest);
    }

    public int lineCount() {
        return rows.length;
    }

    /** Columns of the longest line. 最长一行的列数。 */
    public int columns() {
        return columns;
    }

    public Row row(int line) {
        return rows[line];
    }

    /**
     * One line: parallel arrays of code point, start column and kind, in reading order.
     * 一行：码点、起始列与类别三个平行数组，按阅读顺序排列。
     */
    public static final class Row {
        private final int[] codePoints;
        private final int[] starts;
        private final byte[] kinds;
        private final int columns;

        private Row(int[] codePoints, int[] starts, byte[] kinds, int columns) {
            this.codePoints = codePoints;
            this.starts = starts;
            this.kinds = kinds;
            this.columns = columns;
        }

        public int length() {
            return codePoints.length;
        }

        public int codePoint(int index) {
            return codePoints[index];
        }

        public int column(int index) {
            return starts[index];
        }

        /** Columns the character at {@code index} takes. 第 index 个字符占的列数。 */
        public int span(int index) {
            return (index + 1 < starts.length ? starts[index + 1] : columns) - starts[index];
        }

        public SourceTokenKind kind(int index) {
            return KINDS[kinds[index]];
        }

        public int columns() {
            return columns;
        }

        /** Index of the first character that ends after {@code column}; {@link #length()} when none does.
         * 第一个结束位置超过 column 的字符下标；没有时为 length()。 */
        public int firstVisible(int column) {
            int low = 0;
            int high = starts.length;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (starts[middle] + span(middle) <= column) {
                    low = middle + 1;
                } else {
                    high = middle;
                }
            }
            return low;
        }
    }
}
