package dev.caecorthus.sparkdlc.client.gui.style;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.StringVisitable;
import org.jetbrains.annotations.Nullable;

import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.BRASS_HI;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.BRASS_LO;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.EDGE;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.FAINT;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.POLISHED;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.RIM_HI;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.WELL;
import static dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint.WELL_SHADE;

/**
 * The one look of the in-round inventory screen (Wathe's {@code LimitedInventoryScreen}): panels, slot wells, hover,
 * selection, veils, category tabs, labels, rules, page arrows and empty-slot silhouettes, all in the Harpy Express
 * dark tokens of {@link InventoryCardPaint} (no token of its own except the few translucent overlays below). Pure
 * {@code DrawContext} fills, no textures. Every fill-only primitive submits itself as one batch
 * ({@link InventoryCardPaint#batch}); text is always drawn outside a batch, because batched vertices are flushed per
 * render layer rather than in call order. {@link #hover} and {@link #veil} are drawn over items: their fills use
 * {@code RenderLayer.getGuiOverlay()} (no depth test, like vanilla's and Wathe's slot highlight) and the veil's text
 * is lifted to {@link #OVER_ITEMS_Z}; every other primitive is drawn at z 0 under items. Geometry: a well of
 * {@code size} has its 1 px outline on (x, y)..(x + size, y + size) and the item at (x + 1, y + 1) for an 18 px well,
 * (x + 2, y + 2) for a 20 px one.
 * <p>局内背包界面（Wathe 的 {@code LimitedInventoryScreen}）唯一的外观：面板、槽位凹槽、悬停、选中、遮罩、分类角标、文字标签、
 * 刻线、翻页箭头与空槽剪影，全部使用 {@link InventoryCardPaint} 的哈比特快暗色令牌（除下列几个半透明叠层外不新增令牌）。纯
 * {@code DrawContext} 填充，无贴图。每个纯填充原语自行作为一个批次提交（{@link InventoryCardPaint#batch}）；文字始终在批次外
 * 绘制，因为批次顶点按渲染层而非调用顺序提交。{@link #hover} 与 {@link #veil} 画在物品之上：其填充使用
 * {@code RenderLayer.getGuiOverlay()}（无深度测试，与原版及 Wathe 的槽位高亮相同），遮罩文字抬到 {@link #OVER_ITEMS_Z}；
 * 其余原语在 z 0 处画在物品之下。
 * 几何：尺寸为 {@code size} 的凹槽，1 像素外框位于 (x, y)..(x + size, y + size)，18 像素凹槽的物品位于 (x + 1, y + 1)，
 * 20 像素凹槽的位于 (x + 2, y + 2)。
 */
public final class ExpressUi {
    // The furniture sizes are aliases of InventoryScreenLayout's compile-time constants, so the painters and the
    // layout cannot drift apart (the layout stays pure: constants are inlined, nothing of it is loaded at run time).
    // 构件尺寸是 InventoryScreenLayout 编译期常量的别名，绘制与布局不会各自漂移（布局保持纯净：常量被内联，运行时不加载它）。
    /** Slot well (hotbar, backpack, equipment, headset, shop entry). / 普通槽位凹槽。 */
    public static final int WELL_SIZE = InventoryScreenLayout.WELL;
    /** Wide well (role heads and action buttons: a 16 px face with 2 px of air). / 宽凹槽（头像与技能按钮）。 */
    public static final int WIDE_WELL_SIZE = InventoryScreenLayout.WIDE_WELL;
    /** Panel frame thickness and the padding inside it; content x starts at {@code x + INSET}. / 面板边框厚度与内边距。 */
    public static final int FRAME = InventoryScreenLayout.FRAME;
    public static final int PADDING = InventoryScreenLayout.PADDING;
    public static final int INSET = InventoryScreenLayout.INSET;
    /** Header line: {@code y + 3}, 11 px tall; content starts at {@code y + CONTENT_TOP}. / 标题行与内容起始偏移。 */
    public static final int HEADER_Y = 3;
    public static final int HEADER_HEIGHT = 11;
    public static final int CONTENT_TOP = InventoryScreenLayout.CONTENT_TOP;
    /** Bottom of a panel below its last content line: 2 px of air plus the frame. / 内容下方的底边：2 像素留白加边框。 */
    public static final int CONTENT_BOTTOM = InventoryScreenLayout.CONTENT_BOTTOM;
    /** Page arrow footprint. / 翻页箭头尺寸。 */
    public static final int PAGE_BUTTON_SIZE = InventoryScreenLayout.PAGE_BUTTON;
    /** Label line height under a well. / 凹槽下方文字标签的行高。 */
    public static final int LABEL_HEIGHT = InventoryScreenLayout.LABEL_HEIGHT;
    /**
     * Z of the text a primitive draws over items (the veil's seconds): above item models (150) and vanilla's stack
     * counts (200), below tooltips (400). / 原语画在物品之上的文字（遮罩秒数）所用的 z：高于物品模型与原版数量，低于提示框。
     */
    public static final float OVER_ITEMS_Z = 300.0F;

    /** Hover wash over a well's interior. / 悬停时覆盖凹槽内部的光晕。 */
    public static final int HOVER_FILL = 0x40FFBF49;
    /** Inner ring of a selected well. / 选中凹槽的内圈。 */
    public static final int SELECTED_INNER = 0x80D4AF37;
    /** Veil over an unavailable or cooling-down well. / 不可用或冷却中凹槽的遮罩。 */
    public static final int VEIL_FILL = 0xAA000000;
    /** Shop entry categories (they replace Wathe's coloured shop_slot badges). / 商店分类色（替代 Wathe 的彩色角标）。 */
    public static final int CATEGORY_WEAPON = InventoryCardPaint.VELVET;
    public static final int CATEGORY_POISON = 0xFF4FA83D;
    public static final int CATEGORY_TOOL = 0xFF4A7FD4;

    private ExpressUi() {
    }

    /** Direction of a {@link #pageButton}. / 翻页箭头方向。 */
    public enum Direction { PREVIOUS, NEXT }

    /** Empty-slot silhouettes, drawn in {@code FAINT} inside an 18 px well. / 空槽剪影，以 FAINT 色画在 18 像素凹槽内。 */
    public enum Silhouette {
        HEAD(
                "................",
                "................",
                "................",
                ".....######.....",
                "...##......##...",
                "..#..........#..",
                "..#..........#..",
                "..#..........#..",
                "..#...####...#..",
                "..#..#....#..#..",
                "..#..#....#..#..",
                "..####....####..",
                "................",
                "................",
                "................",
                "................"),
        CHEST(
                "................",
                "................",
                "..###......###..",
                ".#...#....#...#.",
                "#.....####.....#",
                "#..............#",
                ".##..........##.",
                "...#........#...",
                "...#........#...",
                "...#........#...",
                "...#........#...",
                "...#........#...",
                "...##########...",
                "................",
                "................",
                "................"),
        LEGS(
                "................",
                "................",
                "...##########...",
                "...#........#...",
                "...#........#...",
                "...#...##...#...",
                "...#..#..#..#...",
                "...#..#..#..#...",
                "...#..#..#..#...",
                "...#..#..#..#...",
                "...#..#..#..#...",
                "...####..####...",
                "................",
                "................",
                "................",
                "................"),
        FEET(
                "................",
                "................",
                "................",
                "................",
                ".####......####.",
                ".#..#......#..#.",
                ".#..#......#..#.",
                ".#..#......#..#.",
                "##..#......#..##",
                "#...#......#...#",
                "#####......#####",
                "................",
                "................",
                "................",
                "................",
                "................"),
        HEADSET(
                "................",
                "................",
                "....########....",
                "...#........#...",
                "..#..........#..",
                ".#............#.",
                ".#............#.",
                ".#............#.",
                "###..........###",
                "#.#..........#.#",
                "#.#..........#.#",
                "#.#..........#.#",
                "###..........###",
                "................",
                "................",
                "................");

        private final String[] rows;

        Silhouette(String... rows) {
            this.rows = rows;
        }
    }

    // ---- panels ----

    /**
     * Mahogany panel ({@link InventoryCardPaint#panel}) with a section header on its first content line: the brass
     * {@code title} left at {@code x + INSET}, the engraved rule, and the right-aligned {@code tail} (money, page,
     * count; may be null). Content starts at {@code y + CONTENT_TOP}.
     * 红木面板加首行分节标题：黄铜标题、刻线与右对齐尾注（可为 null）。内容从 {@code y + CONTENT_TOP} 开始。
     */
    public static void panel(DrawContext c, TextRenderer f, int x, int y, int w, int h, String title,
                             @Nullable StringVisitable tail) {
        panel(c, f, x, y, w, h, title, tail, 0);
    }

    /**
     * As {@link #panel(DrawContext, TextRenderer, int, int, int, int, String, StringVisitable)}, keeping
     * {@code tailInset} px free at the right end of the header for controls the caller draws there itself (page
     * arrows): the tail and the rule end before them.
     * 同上，但在标题行右端为调用方自绘的控件（翻页箭头）留出 {@code tailInset} 像素；尾注与刻线在其左侧结束。
     */
    public static void panel(DrawContext c, TextRenderer f, int x, int y, int w, int h, String title,
                             @Nullable StringVisitable tail, int tailInset) {
        InventoryCardPaint.panel(c, x, y, w, h);
        InventoryCardPaint.sectionHeader(c, f, title, x + INSET, y + HEADER_Y, x + w - INSET - Math.max(0, tailInset),
                tail, 0, false);
    }

    // ---- wells ----

    /** 18x18 slot well; the item goes at (x + 1, y + 1). / 18x18 槽位凹槽，物品位于 (x + 1, y + 1)。 */
    public static void well(DrawContext c, int x, int y) {
        InventoryCardPaint.batch(c, () -> wellFills(c, x, y, WELL_SIZE));
    }

    /** 20x20 well for role heads and action buttons; the 16 px face goes at (x + 2, y + 2). / 20x20 宽凹槽。 */
    public static void wideWell(DrawContext c, int x, int y) {
        InventoryCardPaint.batch(c, () -> wellFills(c, x, y, WIDE_WELL_SIZE));
    }

    /**
     * {@code count} wells of {@code size} on a horizontal {@code pitch}, in one batch.
     * 以水平间距 {@code pitch} 排列的 {@code count} 个凹槽，一次批量提交。
     */
    public static void wellRow(DrawContext c, int x, int y, int count, int pitch, int size) {
        InventoryCardPaint.batch(c, () -> {
            for (int i = 0; i < count; i++) {
                wellFills(c, x + i * pitch, y, size);
            }
        });
    }

    private static void wellFills(DrawContext c, int x, int y, int size) {
        outline(c, x, y, size, EDGE);
        c.fill(x + 1, y + 1, x + size - 1, y + size - 1, WELL);
        // Pressed in: shade on the inner top-left, lit rim on the inner bottom-right. 凹陷感：内左上阴影，内右下亮边。
        c.fill(x + 1, y + 1, x + size - 1, y + 2, WELL_SHADE);
        c.fill(x + 1, y + 2, x + 2, y + size - 1, WELL_SHADE);
        c.fill(x + 2, y + size - 2, x + size - 1, y + size - 1, RIM_HI);
        c.fill(x + size - 2, y + 2, x + size - 1, y + size - 2, RIM_HI);
    }

    private static void outline(DrawContext c, int x, int y, int size, int color) {
        c.fill(x, y, x + size, y + 1, color);
        c.fill(x, y + size - 1, x + size, y + size, color);
        c.fill(x, y + 1, x + 1, y + size - 1, color);
        c.fill(x + size - 1, y + 1, x + size, y + size - 1, color);
    }

    /**
     * The one hover of the screen (slots, shop entries, heads, buttons): a warm wash over the interior and a
     * {@code BRASS_HI} line on the well's outline, drawn over the item through the GUI overlay layer (no depth test),
     * so it covers the item wherever the caller draws it.
     * 界面唯一的悬停样式：内部暖色光晕加凹槽外框上的 BRASS_HI 线；通过 GUI 叠加层（无深度测试）绘制，无论调用方何时绘制都覆盖在物品上。
     */
    public static void hover(DrawContext c, int x, int y, int size) {
        InventoryCardPaint.batch(c, () -> {
            RenderLayer overlay = RenderLayer.getGuiOverlay();
            c.fill(overlay, x + 1, y + 1, x + size - 1, y + size - 1, HOVER_FILL);
            c.fill(overlay, x, y, x + size, y + 1, BRASS_HI);
            c.fill(overlay, x, y + size - 1, x + size, y + size, BRASS_HI);
            c.fill(overlay, x, y + 1, x + 1, y + size - 1, BRASS_HI);
            c.fill(overlay, x + size - 1, y + 1, x + size, y + size - 1, BRASS_HI);
        });
    }

    /**
     * Selected well (the selected hotbar slot, the first choice of a two-step pick, an active toggle): a
     * {@code POLISHED} outline and a translucent gold inner ring.
     * 选中样式（当前快捷栏格、两步选择的第一项、开启的开关）：POLISHED 外框加半透明金色内圈。
     */
    public static void selected(DrawContext c, int x, int y, int size) {
        InventoryCardPaint.batch(c, () -> {
            outline(c, x, y, size, POLISHED);
            outline(c, x + 1, y + 1, size - 2, SELECTED_INNER);
        });
    }

    /**
     * Unavailable / cooling-down veil over the interior; with {@code ticks > 0} the seconds left (ceil, at least 1)
     * are centred in white with a shadow. One style for shop cooldown, role cooldown and out of stock (ticks 0). Drawn
     * over the item like {@link #hover}. / 不可用/冷却遮罩；{@code ticks > 0} 时居中显示剩余秒数（向上取整，至少 1），白色带阴影。商店冷却、职业冷却与缺货（ticks 为 0）
     * 共用这一种样式。与 {@link #hover} 一样画在物品之上。
     */
    public static void veil(DrawContext c, TextRenderer f, int x, int y, int size, int ticks) {
        InventoryCardPaint.batch(c, () -> c.fill(RenderLayer.getGuiOverlay(), x + 1, y + 1, x + size - 1,
                y + size - 1, VEIL_FILL));
        if (ticks > 0) {
            String text = veilSeconds(ticks) + "s";
            c.getMatrices().push();
            c.getMatrices().translate(0.0F, 0.0F, OVER_ITEMS_Z);
            c.drawText(f, text, x + (size - f.getWidth(text) + 1) / 2, y + (size - 8) / 2, 0xFFFFFFFF, true);
            c.getMatrices().pop();
        }
    }

    /** Seconds shown on a veil: {@code ceil(ticks / 20)}, at least 1. / 遮罩上显示的秒数：向上取整，至少 1。 */
    public static int veilSeconds(int ticks) {
        return Math.max(1, (ticks + 19) / 20);
    }

    /**
     * 3x3 category tab in the well's top-left corner, inside the outline ({@link #CATEGORY_WEAPON},
     * {@link #CATEGORY_POISON}, {@link #CATEGORY_TOOL}).
     * 凹槽左上角外框内的 3x3 分类角标。
     */
    public static void categoryTab(DrawContext c, int x, int y, int rgb) {
        int color = 0xFF000000 | rgb;
        InventoryCardPaint.batch(c, () -> c.fill(x + 1, y + 1, x + 4, y + 4, color));
    }

    /** One empty-slot silhouette inside the 18 px well at (x, y). / 在 (x, y) 处 18 像素凹槽内画空槽剪影。 */
    public static void silhouette(DrawContext c, int x, int y, Silhouette kind) {
        InventoryCardPaint.batch(c, () -> InventoryCardPaint.bitmap(c, x + 1, y + 1, FAINT, kind.rows));
    }

    // ---- text and furniture ----

    /**
     * 9 px label centred on {@code centerX} without shadow, for the line under a well ({@code TEXT} normal,
     * {@code ALERT_TEXT} unaffordable, {@code READY_TEXT} discounted, {@code MANA} mana). Icon glyphs keep their own
     * colours. Returns the drawn width.
     * 以 {@code centerX} 居中、无阴影的 9 像素标签，用于凹槽下方一行；图标字形保持原色。返回绘制宽度。
     */
    public static int label(DrawContext c, TextRenderer f, int centerX, int y, StringVisitable text, int color) {
        int width = f.getWidth(text);
        return InventoryCardPaint.iconText(c, f, text, centerX - width / 2, y, color, false);
    }

    /** Engraved divider from x1 (inclusive) to x2 (exclusive): {@code BRASS_LO} over {@code EDGE}. / 刻线分隔。 */
    public static void rule(DrawContext c, int x1, int x2, int y) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(x1, y, x2, y + 1, BRASS_LO);
            c.fill(x1, y + 1, x2, y + 2, EDGE);
        });
    }

    /** 9x9 page arrow for a panel header tail; disabled arrows are {@code FAINT}. / 9x9 翻页箭头，禁用时为 FAINT。 */
    public static void pageButton(DrawContext c, int x, int y, Direction dir, boolean enabled) {
        pageButton(c, x, y, dir, enabled, false);
    }

    /** As above; an enabled hovered arrow is {@code POLISHED}. / 同上；可用且悬停时为 POLISHED。 */
    public static void pageButton(DrawContext c, int x, int y, Direction dir, boolean enabled, boolean hovered) {
        int color = !enabled ? FAINT : hovered ? POLISHED : BRASS_HI;
        InventoryCardPaint.batch(c, () -> {
            for (int row = 0; row < PAGE_BUTTON_SIZE; row++) {
                int len = 5 - Math.abs(row - 4);
                // NEXT points right: columns 2..2+len; PREVIOUS mirrors it. 向右箭头从第 2 列起；向左为镜像。
                int x1 = dir == Direction.NEXT ? x + 2 : x + PAGE_BUTTON_SIZE - 2 - len;
                c.fill(x1, y + row, x1 + len, y + row + 1, color);
            }
        });
    }
}
