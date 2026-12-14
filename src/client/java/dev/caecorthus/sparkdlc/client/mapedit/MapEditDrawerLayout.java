package dev.caecorthus.sparkdlc.client.mapedit;

/**
 * Geometry of the floating-island workbench (the "atrium" direction): the real world fills the whole
 * window behind everything, a compact centered action capsule floats at the top of wide windows, and
 * the object tree and the property inspector float as two islands over the scene. The bottom edge
 * carries no persistent pill or chips — state lives in the capsule pill and the inspector — so the
 * whole bottom row of the scene belongs to the world. Narrow windows (below {@link #NARROW_WIDTH})
 * collapse the islands into an explicit-objects drawer and a bottom-anchored inspector sheet behind
 * one two-row toolbar band; the drawer and the sheet are mutually exclusive and the world stays
 * visible around them.
 * Nothing rearranges with the selection, label lengths or the toolbar rows — only the window size and,
 * for the inspector/sheet bottom edge, the measured content height the caller passes in. The on-demand
 * overlays (library, statistics, maintenance, draft management) are independent centered modal panels.
 * Pure and unit-tested — the screen holds no layout arithmetic.
 * <ul>
 * <li>The islands never tile the window: blank scene stays visible and clickable around them, so the
 *     hit rectangles are exactly the drawn rectangles and nothing else swallows clicks.</li>
 * <li>The inspector island grows downward from a fixed top anchor with its content and caps at the
 *     window-bound maximum; the narrow sheet grows upward from the bottom anchor the same way.</li>
 * <li>Every rectangle is bounded inside the window at every supported size, down to 320×180 logical
 *     pixels: scrolling takes over where content cannot fit, never overflow off screen.</li>
 * </ul>
 * 浮屿工作台几何（"浮屿"方向）：真实世界整屏垫在一切之下，宽窗顶部居中悬浮紧凑操作胶囊，对象树与属性检查器作为
 * 两座浮岛悬在场景上。底边不再有常驻胶囊或小片——状态归顶部胶囊药丸与检查器——整个场景底排都属于世界。
 * 窄窗（低于 {@link #NARROW_WIDTH}）把两岛收进显式的对象抽屉与底部锚定的检查底片，共用一条两行工具带；
 * 抽屉与底片互斥，世界在它们周围保持可见。任何部分都不随选中对象、标签长度
 * 或工具条行数重排——只有窗口尺寸参与；检查器/底片下缘还使用调用方传入的实测内容高度。按需覆盖层（地图库、统计、
 * 维护、草稿管理）是独立的居中模态面板。纯函数、有单元测试——界面本身不做布局算术。浮岛绝不平铺窗口：空白场景在周围
 * 保持可见可点，命中矩形恰为绘制矩形；检查器从固定顶锚点随内容向下生长并以窗口内最大高度封顶，窄窗底片从底部锚点向上
 * 生长；所有矩形在最小 320×180 逻辑像素内保持有界，放不下的内容走滚动，绝不溢出屏外。
 *
 * @param width   logical window width / 逻辑窗口宽度
 * @param height  logical window height / 逻辑窗口高度
 */
public record MapEditDrawerLayout(int width, int height) {
    /** Window width below which the compact narrow layout takes over. / 进入紧凑窄布局的窗口宽度阈值。 */
    public static final int NARROW_WIDTH = 480;
    /** Shared inset constant for margins inside panels. / 面板内部留白常量。 */
    public static final int MARGIN = 6;
    /** Shared gap between adjacent items. / 相邻项之间的间距。 */
    public static final int GAP = 4;
    /** Fixed height of the wide centered capsule. / 宽屏居中胶囊的固定高度。 */
    public static final int CAPSULE_HEIGHT = 26;
    /** Fixed height of the narrow two-row toolbar band. / 窄窗两行工具带的固定高度。 */
    public static final int NARROW_BAR_HEIGHT = 46;
    /** Outer margin of the floating islands. / 浮岛外缘留白。 */
    public static final int ISLAND_MARGIN = 8;
    /** Height of the small collapse tab floating above the narrow sheet. / 窄窗底片收起小舌的高度。 */
    public static final int SHEET_TAB_HEIGHT = 12;
    /** Breathing margin the floating content keeps from the window's bottom edge. It used to reserve
     * space for the bottom notice pill; the pill is gone — save/error/problem state now lives in the
     * top capsule pill and the inspector — so this is only the visual gap of the islands themselves.
     * 浮层内容距窗口底边的留白。这里曾为底部提示胶囊预留空间；胶囊已移除——保存/错误/问题状态现在归
     * 顶部胶囊药丸与检查器——此值只是浮岛自身的视觉间距。 */
    public static final int BOTTOM_MARGIN = 12;

    public static MapEditDrawerLayout of(int width, int height) {
        return new MapEditDrawerLayout(width, height);
    }

    /** True when the window uses the compact narrow layout. / 窗口是否使用紧凑窄布局。 */
    public boolean narrow() {
        return width < NARROW_WIDTH;
    }

    // ------------------------------------------------------------- content band (between the chrome zones)

    /** First vertical pixel below the top chrome: under the capsule on wide windows, under the two-row
     * band on narrow ones. / 顶部界面之下的第一个纵向像素。 */
    public int contentTop() {
        return narrow() ? NARROW_BAR_HEIGHT + GAP : capsuleBottom() + 6;
    }

    /** Bottom edge of the floating content zone, keeping only the islands' own breathing margin. / 浮层内容区下缘。 */
    public int contentBottom() {
        return Math.max(contentTop(), height - BOTTOM_MARGIN);
    }

    // ------------------------------------------------------------- top chrome: centered capsule or narrow band


    public int capsuleTop() {
        return 6;
    }

    public int capsuleBottom() {
        return capsuleTop() + CAPSULE_HEIGHT;
    }

    /** Capsule width: one fixed generous size so buttons never migrate when the dirty state changes.
     * Sized for the state pill, save and publish with a full label in both languages, eight icon buttons and
     * the two group gaps. / 胶囊宽度：固定宽度，脏状态变化时按钮绝不迁移；容下状态药丸、中英文完整标签的保存与发布、
     * 八个图标按钮与两处分组间隙。 */
    public int capsuleWidth() {
        return Math.min(420, width - 16);
    }

    public int capsuleLeft() {
        return (width - capsuleWidth()) / 2;
    }

    public int capsuleRight() {
        return capsuleLeft() + capsuleWidth();
    }

    /** True when the point falls on the centered capsule of a wide window. / 命中宽屏居中胶囊。 */
    public boolean capsuleHit(double x, double y) {
        return x >= capsuleLeft() && x < capsuleRight() && y >= capsuleTop() && y < capsuleBottom();
    }

    /** Bottom edge of the top chrome. / 顶部界面下缘。 */
    public int toolbarBottom() {
        return narrow() ? NARROW_BAR_HEIGHT : capsuleBottom();
    }

    /**
     * Top edge of toolbar row {@code row}: the narrow band carries two fixed rows, the wide capsule one.
     * The row-count parameter survives only so existing callers compile. / 工具条行上缘：窄带固定两行、
     * 宽胶囊一行；行数参数仅为兼容保留。
     */
    public int rowTop(int rows, int row) {
        return narrow() ? 5 + Math.max(0, Math.min(1, row)) * 20 : capsuleTop() + 4;
    }

    /** True when the point falls on the top chrome: the full-width band when narrow, only the capsule
     * itself when wide — the scene beside the capsule stays open for picking. / 命中顶部界面：窄窗为全宽
     * 工具带，宽窗仅胶囊本身——胶囊两侧的场景保持可点选。 */
    public boolean toolbarHit(int rows, double x, double y) {
        if (narrow()) return x >= 0 && x < width && y >= 0 && y < NARROW_BAR_HEIGHT;
        return capsuleHit(x, y);
    }

    // ------------------------------------------------------------- object tree island / narrow objects drawer

    /** Left edge of the tree surface: the island edge on wide windows, the drawer edge on narrow ones. /
     * 对象树表面左缘：宽窗浮岛边，窄窗抽屉边。 */
    public int treeLeft() { return ISLAND_MARGIN; }

    /** Width of the tree surface: a quarter of the window clamped, bounded so the drawer always leaves
     * scene visible on narrow windows. / 对象树表面宽度：窗口四分之一并收敛；窄窗抽屉始终给场景留出空间。 */
    public int treeWidth() {
        if (narrow()) return Math.max(112, Math.min(200, width - 110));
        return Math.max(148, Math.min(196, width / 4));
    }

    /** Right edge of the tree surface. / 对象树表面右缘。 */
    public int treeRight() {
        return treeLeft() + treeWidth();
    }

    /** The tree island/drawer hangs below the top chrome. / 对象树浮岛/抽屉悬于顶部界面之下。 */
    public int treeTop() {
        return contentTop();
    }

    public int treeBottom() {
        return Math.max(treeTop() + 40, contentBottom() - 4);
    }

        /** Short object lists shrink the floating island; long lists retain a bounded scroll viewport. / 短清单让对象浮岛收高，长清单保持有界滚动。 */
        public int treeBottomFor(int contentHeight) {
            return Math.min(treeBottom(), treeTop() + Math.max(48, contentHeight));
        }

        /** Hit only the painted, content-sized tree surface. / 仅命中实际绘制、按内容收高的对象表面。 */
        public boolean treeHit(int contentHeight, double x, double y) {
            return x >= treeLeft() && x < treeRight() && y >= treeTop() && y < treeBottomFor(contentHeight);
        }

    /** True when the point falls on the tree surface — the visibility decision (narrow drawer open or
     * not) belongs to the caller, the geometry only answers where the surface is. / 命中对象树表面。
     * 可见性（窄窗抽屉是否展开）由调用方决定，几何只回答表面在哪里。 */
    public boolean treeHit(double x, double y) {
        return x >= treeLeft() && x < treeRight() && y >= treeTop() && y < treeBottom();
    }

    // ------------------------------------------------------------- inspector island / narrow bottom sheet

    public int inspectorRight() { return narrow() ? sheetLeft() + sheetWidth() : width - ISLAND_MARGIN; }

    /** Width of the inspector surface: one third of the window clamped on wide windows, the sheet width
     * on narrow ones. / 检查器表面宽度：宽窗为窗口三分之一并收敛，窄窗为底片宽度。 */
    public int inspectorWidth() {
        if (narrow()) return sheetWidth();
        return Math.max(164, Math.min(224, width / 3));
    }

    public int inspectorLeft() {
        return inspectorRight() - inspectorWidth();
    }

    /** Width of the narrow bottom sheet: nearly the full window, but always inset. / 窄窗底片宽度。 */
    public int sheetWidth() {
        return Math.max(160, Math.min(320, width - 16));
    }

    public int sheetLeft() {
        return (width - sheetWidth()) / 2;
    }

    /** The inspector island hangs from the same fixed top anchor as the tree; the narrow sheet top
     * depends on how much content it carries. / 检查器浮岛与对象树共用固定顶锚点；窄窗底片顶边随内容变化。 */
    public int inspectorTopFor(int contentHeight) {
        if (narrow()) return sheetTopFor(contentHeight);
        return contentTop();
    }

    /** Compatibility alias: the row-count parameter is ignored, the content height drives the adaptive
     * bottom edge. / 兼容别名：行数参数被忽略，内容高度驱动自适应下缘。 */
    public int inspectorTop(int rows, int contentHeight) {
        return inspectorTopFor(contentHeight);
    }

    /** Maximum inspector height: the window-bound span from the top anchor to the content bottom on wide
     * windows, the bounded sheet height on narrow ones. / 检查器最大高度。 */
    public int inspectorMaxHeight() {
        if (narrow()) return sheetMaxHeight();
        return Math.max(48, contentBottom() - contentTop());
    }

    /** Legacy alias kept for callers that still pass a row count. / 旧行数调用方的兼容别名。 */
    public int inspectorMaxHeight(int rows) {
        return inspectorMaxHeight();
    }

    /** Adaptive inspector height: grows with the measured content, capped so it never leaves the window
     * and never covers the notice pill — the cap always wins over the minimum at cramped heights. /
     * 自适应检查器高度：随实测内容生长并封顶在窗口内——逼仄高度下封顶恒优先于最小值。 */
    public int inspectorHeightFor(int contentHeight) {
        return Math.min(inspectorMaxHeight(), Math.max(48, contentHeight));
    }

    /** The narrow sheet height: grows with content from the bottom anchor, capped below the toolbar band
     * with room for the collapse tab and the notice pill. / 窄窗底片高度：从底部锚点随内容向上生长。 */
    public int sheetHeightFor(int contentHeight) {
        return Math.min(sheetMaxHeight(), Math.max(48, contentHeight));
    }

    /** Maximum narrow sheet height: the band, the collapse tab and small gaps stay clear at every
     * window height. / 窄窗底片最大高度：工具带与收起舌始终不被覆盖。 */
    public int sheetMaxHeight() {
        return Math.max(48, height - NARROW_BAR_HEIGHT - SHEET_TAB_HEIGHT - BOTTOM_MARGIN - 10);
    }

    /** Top edge of the narrow sheet for a measured content height. / 窄窗底片上缘。 */
    public int sheetTopFor(int contentHeight) {
        return sheetBottom() - sheetHeightFor(contentHeight);
    }

    /** Bottom edge of the narrow sheet: floating just above the window's bottom breathing margin. / 窄窗底片下缘。 */
    public int sheetBottom() {
        return height - BOTTOM_MARGIN + 6;
    }

    /** Bottom edge of the inspector surface. / 检查器表面下缘。 */
    public int inspectorBottomFor(int contentHeight) {
        return inspectorTopFor(contentHeight) + inspectorHeightFor(contentHeight);
    }

    /** True when the point falls on the inspector surface — visibility (narrow sheet open or not)
     * belongs to the caller. / 命中检查器表面；可见性由调用方决定。 */
    public boolean inspectorHit(int contentHeight, double x, double y) {
        return x >= inspectorLeft() && x < inspectorRight()
                && y >= inspectorTopFor(contentHeight) && y < inspectorBottomFor(contentHeight);
    }

    /** Compatibility alias for the legacy row-count signature. / 旧行数签名兼容别名。 */
    public boolean inspectorHit(int rows, int contentHeight, double x, double y) {
        return inspectorHit(contentHeight, x, y);
    }

    /** The small collapse tab floats centered above the narrow sheet's top edge. / 收起小舌浮在窄窗底片顶边中央。 */
    public int sheetTabLeft() {
        return sheetLeft() + sheetWidth() / 2 - 24;
    }

    public int sheetTabTop(int contentHeight) {
        return sheetTopFor(contentHeight) - SHEET_TAB_HEIGHT;
    }

    /** True when the point falls on the collapse tab of the narrow sheet. / 命中窄窗底片的收起小舌。 */
    public boolean sheetTabHit(int contentHeight, double x, double y) {
        return narrow() && x >= sheetTabLeft() && x < sheetTabLeft() + 48
                && y >= sheetTabTop(contentHeight) && y < sheetTabTop(contentHeight) + SHEET_TAB_HEIGHT + 2;
    }

    // ------------------------------------------------------------- full-window world bounds

    /** The world spans the window behind floating chrome. / 世界在悬浮界面后铺满窗口。 */
    public int worldLeft() { return 0; }

    public int worldRight() { return width; }

    public int worldWidth() { return width; }

    public int worldTop() { return 0; }

    public int worldBottom() { return height; }

    /** Window containment only; the screen excludes its currently visible chrome. / 只检查窗口边界；界面按当前可见浮层排除遮挡。 */
    public boolean worldHit(double x, double y) {
        return x >= 0 && x < width && y >= 0 && y < height;
    }

    // ------------------------------------------------------------- on-demand overlays

    /** Overlay width: one size at every window, bounded inside the window. / 覆盖层宽度。 */
    public int overlayWidth() {
        return Math.min(392, width - MARGIN * 2);
    }

    /** Overlays stay centered in the window regardless of the island positions. / 覆盖层在窗口内左右居中。 */
    public int overlayLeft() {
        return (width - overlayWidth()) / 2;
    }

    public int overlayRight() {
        return overlayLeft() + overlayWidth();
    }

    /** Overlay vertical span: a fixed inset below the top chrome, independent of everything else. / 覆盖层纵向范围。 */
    public int overlayTop(int rows) {
        return contentTop() + 2;
    }

    public int overlayBottom(int rows) {
        return Math.max(overlayTop(rows) + 48, height - 8);
    }

    public boolean overlayHit(int rows, double x, double y) {
        return x >= overlayLeft() && x < overlayRight() && y >= overlayTop(rows) && y < overlayBottom(rows);
    }

    // ------------------------------------------------------------- hit regions

    /**
     * Any chrome surface assuming every layer is visible: the top chrome, the tree surface, the
     * inspector surface and an open overlay. Blank scene never counts as chrome — clicking it picks in
     * the world; the bottom edge no longer carries a persistent notice pill or scene chips, so it is
     * world like everywhere else outside the drawn rectangles. The narrow visibility decisions arrive
     * as parameters: {@code panelOpen} gates the narrow sheet, {@code navOpen} gates the narrow drawer;
     * both surfaces are always present on wide windows. / 假定各层可见时的界面表面命中：顶部界面、对象树
     * 表面、检查器表面与打开的覆盖层。空白场景永不算界面——点击即在世界取点；底边不再有常驻提示胶囊
     * 或场景小片，因此与绘制矩形之外的任何位置一样属于世界。窄窗可见性以参数传入。
     */
    public boolean contains(int rows, boolean panelOpen, int contentHeight, boolean overlayOpen,
                            boolean navOpen, double x, double y) {
        boolean tree = narrow() ? navOpen : true;
        boolean inspector = narrow() ? panelOpen : true;
        return toolbarHit(rows, x, y)
                || tree && treeHit(x, y)
                || inspector && inspectorHit(contentHeight, x, y)
                || inspector && sheetTabHit(contentHeight, x, y)
                || overlayOpen && overlayHit(rows, x, y);
    }

    /** Compatibility alias assuming the narrow drawer is open. / 兼容别名：假定窄窗抽屉展开。 */
    public boolean contains(int rows, boolean panelOpen, int contentHeight, boolean overlayOpen, double x, double y) {
        return contains(rows, panelOpen, contentHeight, overlayOpen, true, x, y);
    }

    // ------------------------------------------------------------- shared text centering

    /** Horizontal text position that centers a string of {@code textWidth} inside a fixed rectangle. Overflow
     * bleeds symmetrically on both sides instead of snapping to an edge, so short and long labels share one
     * centerline. / 固定矩形内文字水平居中位置；超宽文字两侧对称溢出而不吸附边缘，短长文本共用同一条中线。 */
    public static int buttonTextX(int left, int width, int textWidth) {
        return left + (width - textWidth) / 2;
    }

    /** Vertical text position that centers glyphs of {@code fontHeight} inside a fixed rectangle. / 固定矩形内文字垂直居中位置。 */
    public static int buttonTextY(int top, int height, int fontHeight) {
        return top + (height - fontHeight) / 2;
    }

    /** Top of the complete two-line entry block, centered as one group. / 双行条目作为整体垂直居中。 */
    public static int twoLineTextY(int top, int height, int fontHeight) {
        return buttonTextY(top, height, fontHeight * 2 + 2) + 1;
    }

    // ------------------------------------------------------------- shared coordinate columns (X/Y/Z numeric fields)

    /**
     * Width of one of the three coordinate columns inside {@code contentWidth}: two gaps split evenly, so the
     * three columns are exactly equal at every width. An inspector padded by 6+6 px keeps each column at least
     * 43 px wide even at its narrowest 164 px. / 三列坐标中每列的宽度：两个间距均分剩余宽度，任何宽度下三列严格相等。
     * 检查器两侧各 6 像素留白时，即使最窄的 164 像素列内每列也至少 43 像素宽。
     */
    public static int coordinateWidth(int contentWidth) {
        return (contentWidth - 2 * GAP) / 3;
    }

    /** Left edge of coordinate column {@code index} (0..2) of width {@code w} starting at {@code left}. / 第 index 列的左缘。 */
    public static int coordinateX(int left, int w, int index) {
        return left + index * (w + GAP);
    }

    }
