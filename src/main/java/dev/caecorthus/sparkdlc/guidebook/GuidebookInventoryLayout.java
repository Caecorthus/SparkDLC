package dev.caecorthus.sparkdlc.guidebook;

import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;
import java.util.List;

/** Clear side columns for the live inventory reader. / 实时背包阅读区的左右空白栏。 */
public record GuidebookInventoryLayout(Region role, Region traits) {
    public static final int MARGIN = 6;
    public static final int GAP = 4;
    public static final int HEADER = 20;
    private static final int MAX_WIDTH = 236;

    /** Frame geometry of the role panel: the 16 px band ends at y+19, the engraved rule at y+19/20. 角色面板外框几何。 */
    public static final int BAND_HEIGHT = 22;
    /** Expanded frame overhead beyond the sheet viewport: 21 top + 2+2 viewport rims + 3+3 sheet edges. 展开态高出视口的部分。 */
    public static final int EXPANDED_OVERHEAD = 31;
    /** Band text inset: chevron (4..9) + gap, then the title at x+13. 标题带文字内缩。 */
    public static final int TITLE_X = 13;
    /** Right padding of the folded band after the title. 收起标题带文字右侧留白。 */
    public static final int TITLE_PAD_RIGHT = 7;
    /** Sheet text measure inside a column of this width: reader insets (5+11+11+5). 版心宽度。 */
    public static int measure(int width) {
        return Math.max(24, width - 32);
    }

    /**
     * Height of the expanded panel: frame overhead plus the smaller of the scroll content and the room the column
     * leaves (never below the band). 展开面板高度：外框 overhead 加滚动内容与栏内空间中的较小值（不低于标题带）。
     */
    public static int expandedHeight(int areaHeight, int contentHeight) {
        int maxViewport = Math.max(0, areaHeight - EXPANDED_OVERHEAD);
        int viewport = Math.max(1, Math.min(maxViewport, contentHeight));
        return Math.max(BAND_HEIGHT, Math.min(areaHeight, viewport + EXPANDED_OVERHEAD));
    }

    /** Width of the folded band: chevron, title and its two margins, never wider than the column. 收起标题带宽度。 */
    public static int foldedWidth(int areaWidth, int titleWidth) {
        return Math.max(1, Math.min(areaWidth, TITLE_X + TITLE_PAD_RIGHT + Math.max(0, titleWidth)));
    }

    /**
     * The animated rect at {@code openness} (0 folded, 1 expanded, easing already applied): anchored at the
     * column's top-left, width and height grow out of the folded band; content typesetting never follows it.
     * 给定展开度时的动画矩形：锚定栏左上角，宽与高从收起的标题带生长；正文排版不跟随。
     */
    public static Region animatedBounds(Region area, int expandedHeight, int foldedWidth, float openness) {
        float t = Math.max(0.0F, Math.min(1.0F, openness));
        int width = Math.round(foldedWidth + (area.width() - foldedWidth) * t);
        int height = Math.round(BAND_HEIGHT + (expandedHeight - BAND_HEIGHT) * t);
        return new Region(area.x(), area.y(), Math.max(1, width), Math.max(1, height));
    }

    /**
     * The physical image of a rect scaled towards its own top-left corner by 1/{@code zoom}, rounded outwards:
     * what the half-size rule (GUI scale 3) covers on screen. 绕自身左上角按 1/zoom 缩放后的物理矩形（向外取整）：
     * 半尺寸规则（GUI 缩放 3）在屏幕上覆盖的区域。
     */
    public static Region physical(Region rect, int zoom) {
        int z = Math.max(1, zoom);
        return new Region(rect.x(), rect.y(), Math.max(0, Math.ceilDiv(rect.width(), z)),
                Math.max(0, Math.ceilDiv(rect.height(), z)));
    }

    public static final int DRAWER_RAIL = 18;
    public static final int DRAWER_MIN_WIDTH = 132;
    public static final int RESIZE_EDGE = 5;
    /** Leave a full, unscaled line for the guide key. 为完整指南按键提示留一行原字号空间。 */
    public static final int FULL_GUIDE_FOOTER = 14;
    public static final int SCROLL_STEP = 24;
    // A shorter viewport skips text between wheel notches. / 视口小于滚轮步长时，滚动会跳过正文。
    private static final int DRAWER_MIN_HEIGHT = EXPANDED_OVERHEAD + FULL_GUIDE_FOOTER + SCROLL_STEP;

    /** Keep the role reader at the pixel density of GUI scale 2. / 职业阅读区采用 GUI 2 倍的像素密度。 */
    public static double readerZoom(double guiScale) {
        return Math.abs(guiScale - 3.0) < 0.01 ? 1.5 : 1.0;
    }

    /** Screen coordinates to the reader's layout canvas, rounding obstacles outwards. / 障碍物向外取整到阅读坐标。 */
    public static Region canvas(Region bounds, double zoom) {
        int x = (int) Math.floor(bounds.x() * zoom), y = (int) Math.floor(bounds.y() * zoom);
        return new Region(x, y, (int) Math.ceil(bounds.right() * zoom) - x,
                (int) Math.ceil(bounds.bottom() * zoom) - y);
    }

    public static Region screen(Region bounds, double zoom) {
        int x = (int) Math.floor(bounds.x() / zoom), y = (int) Math.floor(bounds.y() / zoom);
        return new Region(x, y, (int) Math.ceil(bounds.right() / zoom) - x,
                (int) Math.ceil(bounds.bottom() / zoom) - y);
    }

    /** A left-edge drawer, capped by the actual inventory/shop obstacles. / 根据背包与商店实际边界限制左侧抽屉。 */
    public static GuidebookInventoryLayout drawer(int width, int height, int preferredWidth, List<Region> occupied) {
        int available = Math.max(0, Math.min(MAX_WIDTH + DRAWER_RAIL, width / 2 - GAP));
        int requested = preferredWidth > 0 ? Math.max(DRAWER_MIN_WIDTH, preferredWidth) : available;
        Region column = new Region(0, MARGIN, Math.min(available, requested), Math.max(0, height - 2 * MARGIN));
        return new GuidebookInventoryLayout(clearColumn(column, occupied, DRAWER_MIN_HEIGHT), new Region(0, 0, 0, 0));
    }

    public static Region drawerBounds(Region area, float openness) {
        float t = Math.max(0, Math.min(1, openness));
        int tab = Math.min(DRAWER_RAIL, area.width());
        return new Region(area.x(), area.y(), Math.round((area.width() - tab) * t), area.height());
    }

    /** The only visible control when closed, attached at the middle of the moving edge. / 贴住移动边缘正中的开关。 */
    public static Region drawerToggle(Region area, float openness) {
        Region body = drawerBounds(area, openness);
        int tab = Math.min(DRAWER_RAIL, area.width());
        int height = Math.min(38, area.height());
        return new Region(body.right(), area.y() + (area.height() - height) / 2, tab, height);
    }

    public static GuidebookInventoryLayout compute(int width, int height, List<Region> occupied) {
        int stripLeft = (width - 176) / 2;
        int columnWidth = Math.max(0, Math.min(MAX_WIDTH, stripLeft - MARGIN - GAP));
        int availableHeight = Math.max(0, height - 2 * MARGIN);
        Region left = new Region(MARGIN, MARGIN, columnWidth, availableHeight);
        Region right = new Region(Math.max(MARGIN, width - MARGIN - columnWidth), MARGIN,
                columnWidth, availableHeight);
        return new GuidebookInventoryLayout(clearColumn(left, occupied, HEADER), clearColumn(right, occupied, HEADER));
    }

    /** Find the first usable top, narrowing from the screen edge before considering a lower position.
     * 优先从顶端贴边放置，先收窄宽度避让控件，再考虑更低的位置。
     */
    private static Region clearColumn(Region column, List<Region> occupied, int minHeight) {
        boolean rightSide = column.x() > MARGIN;
        for (int top = column.y(); top + minHeight <= column.bottom(); top++) {
            Region best = null;
            for (int width = column.width(); width >= 48; width--) {
                int x = rightSide ? column.right() - width : column.x();
                int bottom = column.bottom();
                for (Region obstacle : occupied) {
                    if (obstacle.width() <= 0 || obstacle.height() <= 0
                            || x >= obstacle.right() + GAP || x + width <= obstacle.x() - GAP
                            || obstacle.bottom() + GAP <= top) continue;
                    bottom = Math.min(bottom, Math.max(top, obstacle.y() - GAP));
                }
                int height = bottom - top;
                if (height < minHeight) {
                    continue;
                }
                Region candidate = new Region(x, top, width, height);
                if (best == null || (long) width * height > (long) best.width() * best.height()) best = candidate;
            }
            if (best != null) return best;
        }
        return new Region(column.x(), column.y(), 0, 0);
    }
}
