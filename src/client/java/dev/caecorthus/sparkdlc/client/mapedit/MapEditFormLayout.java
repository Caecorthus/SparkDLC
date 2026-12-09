package dev.caecorthus.sparkdlc.client.mapedit;

/**
 * Pure vertical geometry of the inspector's numeric input rows (XYZ plus the angle or bounds row).
 * Every position derives from the three real measurements — the caption line band, the input height
 * and the gaps — never from a hand-tuned absolute return value, so a hint or caption that follows the
 * rows always starts below the bottom edge of the last input by a real gap. The row stride is shared
 * by pose editors (two rows: coordinates then angles) and area editors (two rows: min then max).
 * 检查器数值输入行的纯几何（XYZ 加角度或边界行）。所有位置都由三个真实测量值推导——说明行高、
 * 输入框高度与间距——绝不使用手调的绝对返回值，因此跟随其后的提示或说明文字总是以下一行输入框
 * 底边加一个真实间距开始。姿态编辑器（两行：坐标然后角度）与区域编辑器（两行：min 然后 max）共用这个行距。
 *
 * @param lineHeight   height of one label line above an input / 输入框上方一行标签的高度
 * @param inputHeight  height of the input widget itself / 输入控件自身高度
 * @param rowGap       vertical gap between one input's bottom edge and the next row's label / 行间距
 * @param bottomGap    gap guaranteed between the last input's bottom edge and whatever follows / 末行输入框底边与后续内容的最小间距
 */
public record MapEditFormLayout(int lineHeight, int inputHeight, int rowGap, int bottomGap) {

    /** The production spacing: an 11 px label band, a 20 px input, 3 px between rows and 6 px after the last one. / 生产间距。 */
    public static final MapEditFormLayout STANDARD = new MapEditFormLayout(11, 20, 3, 6);

    /** Vertical stride between the first pixel of one row and the first pixel of the next. / 相邻两行首像素间的步距。 */
    public int rowStride() {
        return lineHeight + inputHeight + rowGap;
    }

    /** Top edge of the label of row {@code row} when the block starts at {@code startY}. / 第 row 行标签的上缘。 */
    public int rowTop(int startY, int row) {
        return startY + row * rowStride();
    }

    /** Top edge of the inputs of row {@code row}: the label band of that row sits directly above them. / 第 row 行输入框的上缘。 */
    public int inputTop(int startY, int row) {
        return rowTop(startY, row) + lineHeight;
    }

    /** Exclusive bottom edge of the inputs of row {@code row}. / 第 row 行输入框的开区间底边。 */
    public int inputBottom(int startY, int row) {
        return inputTop(startY, row) + inputHeight;
    }

    /**
     * The first vertical pixel the next content may occupy: the bottom edge of the last row's inputs
     * plus the guaranteed bottom gap. This is the value builders return as their new cursor — deriving
     * it here is what keeps the area hint and every following caption clear of the input rectangles.
     * 后续内容可占用的第一个纵向像素：末行输入框底边加保证间距。构建器把它作为新的纵向游标返回——
     * 正是这个推导让区域提示与每条后续说明文字避开输入框矩形。
     */
    public int rowsBottom(int startY, int rows) {
        return inputBottom(startY, rows - 1) + bottomGap;
    }
}
