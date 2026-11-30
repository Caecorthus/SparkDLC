package dev.caecorthus.sparkdlc.client.inventory.layout;

import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHudLayout;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Every rectangle of the in-round inventory screen (Wathe's {@code LimitedInventoryScreen}), as pure numbers. The
 * owner's sketch (spec §2b): one right column of 176 px panels with their left edges at {@code sx} — the 商店 shop
 * panel, the 背包 inventory panel under it, the 技能 action panel (or the Medium drawer) below — and left of the column
 * the 装备 equipment block spanning it; plus where the merged item tooltip goes. Painters, movers and the obstacle
 * widgets ({@code InventoryScreenZones}) all read this one result; nothing on the screen computes a position of its
 * own.
 * <p>The anchor stays Wathe's: {@code sx = (W - 176) / 2}, {@code sy = (H - 32) / 2}; hotbar items stay at
 * {@code (sx + 8 + 18i, sy + 8)} and backpack items at {@code (sx + 8 + 18i, sy - 14)}, so no slot hit-test moves.
 * A panel is a 3 px frame, a header line at {@code y + 3} (11 px) and content from {@code y + 15} with 4 px of side
 * padding; it ends 5 px (2 px of air and the frame) below its last content line, or 3 px below a label line (whose
 * glyph cell already has its blank bottom row). Zones are 4 px apart, 8 above the action panel.
 * <p>Pure: no Minecraft type, no state, no rendering call. Rectangles are (x, y, width, height), right/bottom exclusive.
 * <p>局内背包界面（Wathe 的 {@code LimitedInventoryScreen}）的全部矩形，均为纯数值。按所有者草图（规格 §2b）：右侧一列宽 176、
 * 左边缘均在 {@code sx} 的面板——“商店”面板、其下的“背包”面板、再下方的“技能”面板（或通灵师抽屉）——以及列左侧纵跨整列的
 * “装备”块；另有合并物品提示框的位置。绘制、移动与障碍控件（{@code InventoryScreenZones}）
 * 都读取这一份结果；界面上没有任何元素自行计算位置。
 * <p>锚点沿用 Wathe：{@code sx = (W - 176) / 2}、{@code sy = (H - 32) / 2}；快捷栏物品仍在 {@code (sx + 8 + 18i, sy + 8)}，
 * 背包物品仍在 {@code (sx + 8 + 18i, sy - 14)}，因此槽位命中检测不移动。面板为 3 像素边框、{@code y + 3} 处 11 像素高的标题行、
 * 从 {@code y + 15} 开始且左右各留 4 像素的内容；最后一行内容下方再留 5 像素（2 像素留白加边框），若最后一行是文字标签则只留
 * 3 像素（字形格自带空白底行）。区域之间相隔 4 像素，技能面板上方为 8 像素。
 * <p>纯函数：不含 Minecraft 类型、无状态、无绘制调用。矩形为 (x, y, 宽, 高)，右/下边不含。
 */
public final class InventoryScreenLayout {
    /** Wathe's strip footprint, which the anchor is computed from. / Wathe 热栏条尺寸，锚点据此计算。 */
    public static final int STRIP_WIDTH = 176;
    public static final int STRIP_HEIGHT = 32;
    /**
     * Panel furniture; {@code ExpressUi} aliases these, so painters and layout share one value.
     * 面板构件；{@code ExpressUi} 直接引用这些常量，绘制与布局共用同一取值。
     */
    public static final int FRAME = 3;
    public static final int PADDING = 4;
    public static final int INSET = FRAME + PADDING;
    public static final int CONTENT_TOP = 15;
    public static final int CONTENT_BOTTOM = 5;
    public static final int LABEL_BOTTOM = 3;
    /** Space between zones. / 区域间距。 */
    public static final int GAP = 4;
    /** Slot wells. / 槽位凹槽。 */
    public static final int WELL = 18;
    public static final int WIDE_WELL = 20;
    public static final int SLOT_PITCH = 18;
    public static final int ROW_SLOTS = 9;
    /** Inventory panel: header top above Wathe's strip top, rule offset. / 背包面板：标题顶边相对热栏顶边的偏移与刻线位置。 */
    public static final int BACKPACK_WELL_DY = -15;
    public static final int HOTBAR_WELL_DY = 7;
    public static final int RULE_DY = 4;
    /**
     * Equipment panel: four armour wells on the slot pitch, then the headset well at the bottom of the column; the
     * player's front portrait is 16x32 skin pixels at an integer scale, preferably 2..5; at scale 3 and up the content
     * is never shorter than scale 3 needs. / 装备面板：按槽位间距排列的四个护甲凹槽，耳机格位于该列底部；玩家正面像为 16x32
     * 皮肤像素、整数倍缩放（优先 2..5）；缩放 3 及以上时内容高度不少于 3 倍所需。
     */
    public static final int ARMOUR_WELLS = 4;
    public static final int COLUMN_HEIGHT = ARMOUR_WELLS * SLOT_PITCH;
    public static final int PORTRAIT_WIDTH = 16;
    public static final int PORTRAIT_HEIGHT = 32;
    public static final int PORTRAIT_MAX_SCALE = 5;
    public static final int PORTRAIT_MIN_SCALE = 2;
    public static final int PORTRAIT_MIN_CONTENT = 3 * PORTRAIT_HEIGHT;
    /**
     * The 装备 block never starts above this: the bottom of the top-left HUD's flag row (the mood flag and its
     * percentage, drawn while the screen is open), which sits over the block's columns.
     * 装备块的顶边不高于此值：左上角 HUD 旗帜行（心情旗帜及其百分比，界面打开时仍会绘制）的底边，它位于装备块所在的横向范围内。
     */
    public static final int EQUIPMENT_MIN_TOP = TopLeftHudLayout.WATHE_FLAG_Y + TopLeftHudLayout.FLAG_HEIGHT;
    /**
     * The top-left HUD's standing body health figure ({@code BodyHealthHudRules}), drawn while the screen is open
     * whenever it is shown in the HUD ({@link Contents#hudFigure}). The 装备 block keeps {@link #GAP} px right of it,
     * or below it, and the zones publish it as an obstacle for the docked guidebook.
     * 左上角 HUD 的站立身体健康示意图（{@code BodyHealthHudRules}），只要 HUD 显示它（{@link Contents#hudFigure}），界面打开时也会
     * 绘制。装备块与其右侧保持 {@link #GAP} 像素或位于其下方；区域把它作为停靠指南的障碍发布。
     */
    public static final Rect HUD_FIGURE = new Rect(BodyHealthHudRules.FIGURE_X, BodyHealthHudRules.FIGURE_Y,
            BodyHealthHudRules.FIGURE_WIDTH, BodyHealthHudRules.FIGURE_HEIGHT);
    /**
     * Shop panel (owner's sketch, spec §2b): the right column's width (176, left edge {@code sx}), wells on a 24 px
     * pitch, 7 to a row (7 * 24 - 6 = 162 = 176 - 2 * 7), the price label 1 px under the well, row pitch
     * well + 1 + label + 2. / 商店面板（所有者草图，规格 §2b）：右侧列宽（176，左边缘 {@code sx}），凹槽间距 24，每行 7 个
     * （7 * 24 - 6 = 162 = 176 - 2 * 7），价格标签在凹槽下方 1 像素，行距为凹槽 + 1 + 标签 + 2。
     */
    public static final int SHOP_PITCH = 24;
    public static final int SHOP_PER_ROW = 7;
    public static final int SHOP_WIDTH = STRIP_WIDTH;
    public static final int LABEL_GAP = 1;
    public static final int LABEL_HEIGHT = 9;
    public static final int SHOP_ROW_PITCH = WELL + LABEL_GAP + LABEL_HEIGHT + 2;
    /**
     * The shop never starts above this: the bottom of Wathe's top HUD band (money, round timer and first task line end
     * at y = 15), which stays drawn under the screen and sits right above the centred shop.
     * 商店顶边不高于此值：Wathe 顶部 HUD 带的底边（金币、回合计时与首行任务止于 y = 15）；界面打开时它仍会绘制，且正位于居中的商店上方。
     */
    public static final int SHOP_MIN_TOP = 16;
    /**
     * Action panel (owner's sketch, spec §2b): the right column's width (176, left edge {@code sx}), 8 px under the
     * inventory panel, wide wells on a 22 px pitch, at most 7 to a row (7 * 22 - 2 = 152 of the 162 px of content).
     * 技能面板（所有者草图，规格 §2b）：右侧列宽（176，左边缘 {@code sx}），位于背包面板下方 8 像素，宽凹槽间距 22，每行最多 7 个。
     */
    public static final int ACTION_PITCH = 22;
    public static final int ACTION_PER_ROW = 7;
    public static final int ACTION_WIDTH = STRIP_WIDTH;
    public static final int ACTION_CONTENT_WIDTH = ACTION_WIDTH - 2 * INSET;
    public static final int ACTION_GAP = 8;
    public static final int PROMPT_GAP = 3;
    public static final int PROMPT_LINE = 10;
    /** Page switch in a header tail: ◀ 9 px, 2 px, page text 20 px, 2 px, ▶ 9 px. / 标题尾部的翻页控件。 */
    public static final int PAGE_BUTTON = 9;
    public static final int PAGE_TEXT_WIDTH = 20;
    public static final int PAGE_TAIL_WIDTH = PAGE_BUTTON + 2 + PAGE_TEXT_WIDTH + 2 + PAGE_BUTTON;
    /** The tooltip keeps this far from the screen edges when clamped. / 提示框被夹紧时与屏幕边缘的距离。 */
    public static final int SCREEN_MARGIN = 2;
    /** Vanilla's hovered-tooltip positioner shift and tooltip frame. / 原版悬停提示定位器的偏移与提示框边框。 */
    static final int TOOLTIP_POSITIONER_SHIFT = 12;
    static final int TOOLTIP_FRAME = 4;

    private InventoryScreenLayout() {
    }

    /** A rectangle; right and bottom are exclusive. / 矩形，右边与下边不含。 */
    public record Rect(int x, int y, int width, int height) {
        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        public boolean intersects(Rect other) {
            return x < other.right() && other.x < right() && y < other.bottom() && other.y < bottom();
        }

        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }
    }

    /** A point (the top-left of a well, or a label's centre x and top y). / 点（凹槽左上角，或标签的中心 x 与顶边 y）。 */
    public record Point(int x, int y) {
    }

    /** A size. / 尺寸。 */
    public record Size(int width, int height) {
    }

    /**
     * What the action panel holds: {@code buttons} wide wells, {@code perRow} to a row (1..{@link #ACTION_PER_ROW}),
     * of which the first {@code lead} form rows of their own (the Magician's four actions above the roster),
     * {@code promptLines} MUTED text lines under the rows (wrapped to {@link #ACTION_CONTENT_WIDTH}), and
     * {@code pages} pages (> 1 puts page arrows in the header tail).
     * 技能面板的内容：{@code buttons} 个宽凹槽、每行 {@code perRow} 个（1..{@link #ACTION_PER_ROW}），其中前 {@code lead} 个
     * 自成一行或数行（魔术师的四个动作在名单上方）；行下方 {@code promptLines} 行提示文字（按 {@link #ACTION_CONTENT_WIDTH}
     * 换行）；共 {@code pages} 页（大于 1 时在标题尾部放翻页箭头）。
     */
    public record Action(int buttons, int perRow, int lead, int promptLines, int pages) {
        public Action {
            buttons = Math.max(0, buttons);
            perRow = Math.clamp(perRow, 1, ACTION_PER_ROW);
            lead = Math.clamp(lead, 0, buttons);
            promptLines = Math.max(0, promptLines);
            pages = Math.max(1, pages);
        }

        /** Buttons in rows of seven, one page, no prompt. / 每行七个、单页、无提示。 */
        public static Action buttons(int count) {
            return new Action(count, ACTION_PER_ROW, 0, 0, 1);
        }
    }

    /**
     * The variable blocks of the screen.
     * 界面中大小可变的部分。
     *
     * @param shopEntries  entries on the current semantic shop page, over all its display pages; 0 = no shop panel /
     *                     当前语义商店页的商品数（含其全部显示页）；0 表示没有商店面板
     * @param shopPages    semantic shop pages (2 for the Bandit's workbench page) / 语义商店页数（强盗改装页时为 2）
     * @param backpackRow  the backpack row 27-35 is shown above the hotbar / 是否显示快捷栏上方的背包行 27-35
     * @param equipment    the equipment panel is shown (armour slots apply) / 是否显示装备面板
     * @param headsetCell  the headset well is shown in the equipment panel / 装备面板是否显示耳机格
     * @param action       the action panel's contents, or null / 技能面板内容；没有则为 null
     * @param mediumDrawer the Medium drawer's size (it takes the action zone, without a frame of ours), or null /
     *                     通灵师抽屉的尺寸（占用技能区域，不再加我们的边框）；没有则为 null
     * @param hudFigure    the top-left HUD's body health figure ({@link #HUD_FIGURE}) is drawn / 左上角 HUD 的身体健康示意图正在绘制
     */
    public record Contents(int shopEntries, int shopPages, boolean backpackRow, boolean equipment, boolean headsetCell,
                           @Nullable Action action, @Nullable Size mediumDrawer, boolean hudFigure) {
        public Contents {
            shopEntries = Math.max(0, shopEntries);
            shopPages = Math.max(1, shopPages);
        }

        /** No shop, the backpack row, the equipment panel without headset, no action panel, no HUD figure. / 默认内容。 */
        public static final Contents DEFAULT = new Contents(0, 1, true, true, false, null, null, false);

        public Contents withShop(int entries, int pages) {
            return new Contents(entries, pages, backpackRow, equipment, headsetCell, action, mediumDrawer, hudFigure);
        }

        public Contents withBackpackRow(boolean shown) {
            return new Contents(shopEntries, shopPages, shown, equipment, headsetCell, action, mediumDrawer, hudFigure);
        }

        public Contents withEquipment(boolean shown, boolean headset) {
            return new Contents(shopEntries, shopPages, backpackRow, shown, headset, action, mediumDrawer, hudFigure);
        }

        public Contents withAction(@Nullable Action contents) {
            return new Contents(shopEntries, shopPages, backpackRow, equipment, headsetCell, contents, mediumDrawer,
                    hudFigure);
        }

        public Contents withMediumDrawer(@Nullable Size size) {
            return new Contents(shopEntries, shopPages, backpackRow, equipment, headsetCell, action, size, hudFigure);
        }

        public Contents withHudFigure(boolean shown) {
            return new Contents(shopEntries, shopPages, backpackRow, equipment, headsetCell, action, mediumDrawer, shown);
        }
    }

    /**
     * Page arrows and the page text between them in a header tail.
     * 标题尾部的翻页箭头及其间的页码。
     *
     * @param previous ◀ (9x9) / 上一页箭头
     * @param next     ▶ (9x9) / 下一页箭头
     * @param text     centre x and top y of the page text / 页码文字的中心 x 与顶边 y
     */
    public record Pages(Rect previous, Rect next, Point text) {
    }

    /**
     * The 背包 panel. {@code backpackWells} is empty when the row is not shown; the rule is drawn only with it.
     * 背包面板；不显示背包行时 {@code backpackWells} 为空，刻线也只在有背包行时绘制。
     */
    public record InventoryPanel(Rect bounds, List<Point> backpackWells, List<Point> hotbarWells, int ruleX1,
                                 int ruleX2, int ruleY) {
        public boolean hasRule() {
            return !backpackWells.isEmpty();
        }
    }

    /**
     * The 装备 panel: armour wells head, chest, legs, feet; the player portrait's rectangle and its integer scale (one
     * skin pixel = {@code portraitScale} GUI pixels); the headset well or null.
     * 装备面板：头、胸、腿、脚四个护甲凹槽；玩家正面像的矩形及其整数缩放（一个皮肤像素 = {@code portraitScale} 个 GUI 像素）；
     * 耳机凹槽（可为 null）。
     */
    public record EquipmentPanel(Rect bounds, List<Point> armourWells, Rect portrait, int portraitScale,
                                 @Nullable Point headsetWell) {
    }

    /**
     * The 商店 panel: one well per slot of a display page in reading order ({@code columns} = the wells of the first
     * row, at most {@link #SHOP_PER_ROW}), the centre x / top y of each price label, and the page arrows when there
     * are two semantic pages (the Bandit's) or the entries overflow. When the rows the entries need do not fit between
     * {@link #SHOP_MIN_TOP} and the inventory panel, the shop pages display-only: {@code pageSize} entries a page
     * (7 times the rows that fit at this screen size, whatever the entry count), {@code pageCount} pages, so entry
     * {@code i} is on page {@code i / pageSize} in well {@code i % pageSize}; the panel keeps one size on every page.
     * Purchase indexes never change.
     * 商店面板：一个显示页每个位置一个凹槽（阅读顺序；{@code columns} 为第一行的凹槽数，至多 {@link #SHOP_PER_ROW}）、每个价格
     * 标签的中心 x 与顶边 y，以及在有两个语义页（强盗）或商品溢出时的翻页箭头。商品所需的行数放不进 {@link #SHOP_MIN_TOP} 与
     * 背包面板之间时，商店仅在显示上分页：每页 {@code pageSize} 个（此界面尺寸下放得下的行数乘 7，与商品数无关），共
     * {@code pageCount} 页，第 {@code i} 个商品位于第 {@code i / pageSize} 页的第 {@code i % pageSize} 个凹槽；各页面板大小相同。
     * 购买下标不变。
     */
    public record ShopPanel(Rect bounds, int columns, int rows, List<Point> wells, List<Point> labels,
                            @Nullable Pages pages, int pageSize, int pageCount) {
        /** Display pages {@code entries} entries take at this size. / 此尺寸下 {@code entries} 个商品所占的显示页数。 */
        public int pagesFor(int entries) {
            return Math.max(1, Math.ceilDiv(entries, pageSize));
        }
    }

    /**
     * The action zone: the 技能 panel (wide wells in rows, a prompt box under them, page arrows) or, for the Medium,
     * the drawer's rectangle ({@code drawer} true, no wells, no prompt).
     * 技能区域：技能面板（成行的宽凹槽、其下的提示区、翻页箭头），或通灵师抽屉的矩形（{@code drawer} 为真，无凹槽与提示）。
     */
    public record ActionPanel(Rect bounds, boolean drawer, List<Point> buttons, @Nullable Rect prompt,
                              @Nullable Pages pages) {
    }

    /**
     * The whole screen. {@code tooltipCenterX} / {@code tooltipTop} is where the merged item tooltip's box goes
     * (its outer frame top, before clamping); {@link #tooltipOrigin} clamps a box of a given size. {@code hudFigure}
     * is the top-left HUD figure's rectangle while it is drawn ({@link #HUD_FIGURE}), else null; it is not a zone of
     * the screen ({@link #zones} leaves it out), only an obstacle.
     * 整个界面。{@code tooltipCenterX} / {@code tooltipTop} 为合并物品提示框（外框顶边，夹紧之前）的位置；{@link #tooltipOrigin}
     * 按给定尺寸夹紧。{@code hudFigure} 为左上角 HUD 示意图绘制时的矩形（{@link #HUD_FIGURE}），否则为 null；它不是界面的区域
     * （{@link #zones} 不含它），只是障碍。
     */
    public record Result(int screenWidth, int screenHeight, InventoryPanel inventory, @Nullable EquipmentPanel equipment,
                         @Nullable ShopPanel shop, @Nullable ActionPanel action, int tooltipCenterX, int tooltipTop,
                         @Nullable Rect hudFigure) {
        /** Every zone rectangle that is shown, inventory first. / 所有显示中的区域矩形，背包面板在前。 */
        public List<Rect> zones() {
            List<Rect> zones = new ArrayList<>(4);
            zones.add(inventory.bounds());
            if (equipment != null) zones.add(equipment.bounds());
            if (shop != null) zones.add(shop.bounds());
            if (action != null) zones.add(action.bounds());
            return zones;
        }

        /**
         * Top-left of a tooltip box (outer frame) of {@code width} x {@code height}: centred on the inventory panel,
         * {@link #tooltipTop} down, kept on screen.
         * 宽 {@code width}、高 {@code height} 的提示框（外框）左上角：以背包面板为中心，位于 {@link #tooltipTop}，并保持在屏幕内。
         */
        public Point tooltipOrigin(int width, int height) {
            int x = clamp(tooltipCenterX - width / 2, SCREEN_MARGIN, screenWidth - SCREEN_MARGIN - width);
            int y = clamp(tooltipTop, SCREEN_MARGIN, screenHeight - SCREEN_MARGIN - height);
            return new Point(x, y);
        }

        /**
         * The mouse point to hand vanilla's {@code drawTooltip} for a tooltip {@code contentWidth} px wide so its box
         * lands at the merged tooltip spot: vanilla's positioner adds (+12, -12) and the frame reaches 4 px above the
         * content. Item, armour and body-part tooltips all go there.
         * 传给原版 {@code drawTooltip} 的鼠标点，使内容宽 {@code contentWidth} 像素的提示框落在合并提示位置：原版定位器会加上
         * (+12, -12)，外框比内容高出 4 像素。物品、护甲与身体部位提示都放在这里。
         */
        public Point tooltipMouse(int contentWidth) {
            return new Point(tooltipCenterX - TOOLTIP_POSITIONER_SHIFT - contentWidth / 2,
                    tooltipTop + TOOLTIP_FRAME + TOOLTIP_POSITIONER_SHIFT);
        }
    }

    /**
     * Lays the screen out for a {@code screenWidth} x {@code screenHeight} GUI and Wathe's anchor ({@code sx},
     * {@code sy}), given the variable blocks.
     * 按界面尺寸、Wathe 锚点与可变内容排布整个界面。
     */
    public static Result compute(int screenWidth, int screenHeight, int sx, int sy, Contents contents) {
        InventoryPanel inventory = inventory(sx, sy, contents.backpackRow());
        Rect inv = inventory.bounds();
        ShopPanel shop = contents.shopEntries() > 0
                ? shop(sx, inv.y() - GAP, contents.shopEntries(), contents.shopPages()) : null;
        ActionPanel action = action(sx, inv.bottom() + ACTION_GAP, contents);
        // The right column (shop, inventory, action, all at sx) runs from the shop's top (else the inventory panel's)
        // to the lowest panel's bottom; the 装备 block spans it. 右侧列（商店、背包、技能，均位于 sx）从商店顶边（没有商店时
        // 为背包面板顶边）延伸到最低面板的底边；装备块纵跨该列。
        int columnTop = shop != null ? shop.bounds().y() : inv.y();
        int columnBottom = action != null ? Math.max(inv.bottom(), action.bounds().bottom()) : inv.bottom();
        EquipmentPanel equipment = contents.equipment()
                ? equipment(screenHeight, sx, columnTop, columnBottom, contents.headsetCell(), contents.hudFigure())
                : null;
        return new Result(screenWidth, screenHeight, inventory, equipment, shop, action, sx + STRIP_WIDTH / 2,
                columnBottom + GAP, contents.hudFigure() ? HUD_FIGURE : null);
    }

    /**
     * 背包: {@code (sx, sy - 30, 176, 60)} with the backpack row, {@code (sx, sy - 8, 176, 38)} without it.
     * 背包面板：有背包行时为 {@code (sx, sy - 30, 176, 60)}，否则为 {@code (sx, sy - 8, 176, 38)}。
     */
    static InventoryPanel inventory(int sx, int sy, boolean backpackRow) {
        int firstWellY = sy + (backpackRow ? BACKPACK_WELL_DY : HOTBAR_WELL_DY);
        int top = firstWellY - CONTENT_TOP;
        int bottom = sy + HOTBAR_WELL_DY + WELL + CONTENT_BOTTOM;
        List<Point> backpack = new ArrayList<>(ROW_SLOTS);
        List<Point> hotbar = new ArrayList<>(ROW_SLOTS);
        int wellX = sx + INSET;
        for (int i = 0; i < ROW_SLOTS; i++) {
            if (backpackRow) backpack.add(new Point(wellX + i * SLOT_PITCH, sy + BACKPACK_WELL_DY));
            hotbar.add(new Point(wellX + i * SLOT_PITCH, sy + HOTBAR_WELL_DY));
        }
        return new InventoryPanel(new Rect(sx, top, STRIP_WIDTH, bottom - top), List.copyOf(backpack),
                List.copyOf(hotbar), wellX, wellX + ROW_SLOTS * SLOT_PITCH, sy + RULE_DY);
    }

    /**
     * 装备 (spec §2b): right edge {@code sx - 4}; top and bottom are the column's ({@code columnTop} ..
     * {@code columnBottom}, the top cut at {@link #EQUIPMENT_MIN_TOP}, the top-left HUD's flag row) when that is
     * tall enough. A shorter column gets a block as tall as its portrait scale needs (content
     * {@code 32 * min(s, 3)}, so scale 3 and up always get 96, and at least the armour column) that keeps the column's
     * top and reaches below its bottom (§2b says centred; top-aligned keeps the edge flush with the shop or 背包 header
     * and never grows into the HUD corner). Inside: the player portrait (16x32 skin pixels at scale {@code s}) on the
     * left, vertically centred in the content; 4 px right of it the armour column head, chest, legs, feet on the slot
     * pitch from the content top, and the headset well at the bottom of the content. Width
     * {@code 7 + 16s + 4 + 18 + 7}.
     * <p>{@code s} is the largest of 2..5 that fits the content height and keeps the block at x >= 2 and, while the
     * top-left HUD figure is drawn ({@code hudFigure}) and the block starts above its bottom + 4, at least 4 px right of
     * it (the figure stays visible; the spec keeps it unchanged). When no such scale fits beside the figure, the block
     * starts 4 px under the figure instead; scale 1 is the last resort.
     * 装备块（规范 §2b）：右边缘 {@code sx - 4}；列足够高时上下边与列（{@code columnTop} .. {@code columnBottom}，顶边截于
     * {@link #EQUIPMENT_MIN_TOP}：左上角 HUD 的旗帜行）对齐。列较矮时，块高为其正面像缩放所需（内容 {@code 32 * min(s, 3)}，
     * 缩放 3 及以上总为 96，且不少于护甲列），保持列的顶边并延伸到列底边以下（§2b 写的是居中；顶边对齐使其与商店或背包标题齐平，
     * 且不会长进 HUD 角落）。内部：左侧为玩家正面像（16x32 皮肤像素、缩放 {@code s}），在内容区垂直居中；其右 4 像素为护甲列（头、
     * 胸、腿、脚，从内容顶边起按槽位间距排列），耳机格位于内容区底部。宽度 {@code 7 + 16s + 4 + 18 + 7}。
     * <p>{@code s} 取 2..5 中能放进内容高度、使块左边缘不小于 2，且在左上角 HUD 示意图绘制时（{@code hudFigure}）若块顶边高于
     * 示意图底边 + 4，则块位于示意图右侧至少 4 像素处的最大值（示意图保持可见；规范要求它不变）。示意图旁放不下任何缩放时，块改为
     * 从示意图下方 4 像素处开始；缩放 1 为最后手段。
     */
    static EquipmentPanel equipment(int screenHeight, int sx, int columnTop, int columnBottom, boolean headset,
                                    boolean hudFigure) {
        int top = Math.max(columnTop, EQUIPMENT_MIN_TOP);
        int underFigure = HUD_FIGURE.bottom() + GAP;
        // Beside the figure (the column's top) first, then under it, at every scale from 5 down to 2; scale 1 last, and
        // as the very last resort beside the column whatever it covers. 先在示意图旁（列顶边）、再在其下方，缩放从 5 到 2；
        // 最后为缩放 1，最终兜底则不论遮挡、放在列旁。
        EquipmentPanel panel = null;
        for (int s = PORTRAIT_MAX_SCALE; s >= PORTRAIT_MIN_SCALE && panel == null; s--) {
            panel = fittingEquipment(screenHeight, sx, top, columnBottom, headset, hudFigure, s);
        }
        for (int s = PORTRAIT_MAX_SCALE; s >= PORTRAIT_MIN_SCALE && panel == null && hudFigure && top < underFigure;
             s--) {
            panel = fittingEquipment(screenHeight, sx, underFigure, columnBottom, headset, true, s);
        }
        if (panel == null) {
            panel = fittingEquipment(screenHeight, sx, top, columnBottom, headset, hudFigure, 1);
        }
        if (panel == null && hudFigure && top < underFigure) {
            panel = fittingEquipment(screenHeight, sx, underFigure, columnBottom, headset, true, 1);
        }
        return panel != null ? panel : equipmentAt(screenHeight, sx, top, columnBottom, headset, 1);
    }

    /**
     * The 装备 block at portrait scale {@code scale} from {@code top}, or null when the portrait does not fit its
     * content or the block would cover the screen edge or the HUD figure.
     * 从 {@code top} 起、正面像缩放为 {@code scale} 的装备块；正面像放不进内容区，或块会越过屏幕边缘或遮住 HUD 示意图时为 null。
     */
    private static @Nullable EquipmentPanel fittingEquipment(int screenHeight, int sx, int top, int columnBottom,
                                                             boolean headset, boolean hudFigure, int scale) {
        EquipmentPanel panel = equipmentAt(screenHeight, sx, top, columnBottom, headset, scale);
        Rect bounds = panel.bounds();
        int minX = hudFigure && bounds.y() < HUD_FIGURE.bottom() + GAP ? HUD_FIGURE.right() + GAP : SCREEN_MARGIN;
        int content = bounds.height() - CONTENT_TOP - CONTENT_BOTTOM;
        return PORTRAIT_HEIGHT * scale <= content && bounds.x() >= minX ? panel : null;
    }

    private static EquipmentPanel equipmentAt(int screenHeight, int sx, int top, int columnBottom, boolean headset,
                                              int scale) {
        int armourColumn = COLUMN_HEIGHT + (headset ? GAP + WELL : 0);
        int content = Math.max(Math.max(columnBottom - top - CONTENT_TOP - CONTENT_BOTTOM,
                Math.min(PORTRAIT_HEIGHT * scale, PORTRAIT_MIN_CONTENT)), armourColumn);
        int height = CONTENT_TOP + content + CONTENT_BOTTOM;
        int width = equipmentWidth(scale);
        int x = sx - GAP - width;
        // Taller than the column: the block keeps the column's top and reaches below it (moved up only to stay on
        // screen). 比列高时：块保持列的顶边并向下延伸（仅为留在屏幕内才上移）。
        int y = Math.max(SCREEN_MARGIN, Math.min(top, screenHeight - SCREEN_MARGIN - height));
        int contentY = y + CONTENT_TOP;
        Rect portrait = new Rect(x + INSET, contentY + (content - PORTRAIT_HEIGHT * scale) / 2, PORTRAIT_WIDTH * scale,
                PORTRAIT_HEIGHT * scale);
        int columnX = portrait.right() + PADDING;
        List<Point> armour = new ArrayList<>(ARMOUR_WELLS);
        for (int i = 0; i < ARMOUR_WELLS; i++) {
            armour.add(new Point(columnX, contentY + i * SLOT_PITCH));
        }
        Point headsetWell = headset ? new Point(columnX, contentY + content - WELL) : null;
        return new EquipmentPanel(new Rect(x, y, width, height), List.copyOf(armour), portrait, scale, headsetWell);
    }

    /** Width of the 装备 block at portrait scale {@code scale}. / 正面像缩放为 {@code scale} 时装备块的宽度。 */
    static int equipmentWidth(int scale) {
        return INSET + PORTRAIT_WIDTH * scale + PADDING + WELL + INSET;
    }

    /**
     * 商店 (spec §2b): left edge {@code sx}, 176 wide, bottom edge at {@code bottom} (4 px above the inventory panel);
     * wells on a 24 px pitch from {@code sx + 7}, {@link #SHOP_PER_ROW} to a row, rows growing upward as far as
     * {@link #SHOP_MIN_TOP} (under Wathe's top HUD band) allows (at least one); entries beyond those rows go on further
     * display pages
     * ({@link ShopPanel#pageCount}). Height {@code 15 + rows * 30 - 2 + 3}. Every row, a partial last one included,
     * starts at the left inset, so the wells form one grid; the header always has room for the title and the page
     * arrows (162 px of content).
     * 商店面板（规格 §2b）：左边缘 {@code sx}、宽 176、底边位于 {@code bottom}（背包面板上方 4 像素）；凹槽自 {@code sx + 7} 起
     * 按 24 像素间距排列，每行 {@link #SHOP_PER_ROW} 个，各行向上增长，最高到 {@link #SHOP_MIN_TOP}（Wathe 顶部 HUD 带之下；至少一行）；放不下的商品
     * 进入后续显示页（{@link ShopPanel#pageCount}）。高度 {@code 15 + 行数 * 30 - 2 + 3}。每一行（含不满的最后一行）都从左内边距
     * 开始，凹槽构成同一网格；标题行总能放下标题与翻页箭头（内容宽 162 像素）。
     */
    static ShopPanel shop(int sx, int bottom, int entries, int pages) {
        int maxRows = Math.max(1, (bottom - SHOP_MIN_TOP - (CONTENT_TOP - 2 + LABEL_BOTTOM)) / SHOP_ROW_PITCH);
        int columns = Math.min(entries, SHOP_PER_ROW);
        int rows = Math.min(Math.ceilDiv(entries, SHOP_PER_ROW), maxRows);
        int pageSize = SHOP_PER_ROW * maxRows;
        int pageCount = Math.ceilDiv(entries, pageSize);
        int height = CONTENT_TOP + rows * SHOP_ROW_PITCH - 2 + LABEL_BOTTOM;
        int y = bottom - height;
        int shown = Math.min(entries, SHOP_PER_ROW * rows);
        List<Point> wells = new ArrayList<>(shown);
        List<Point> labels = new ArrayList<>(shown);
        for (int i = 0; i < shown; i++) {
            int wx = sx + INSET + (i % SHOP_PER_ROW) * SHOP_PITCH;
            int wy = y + CONTENT_TOP + (i / SHOP_PER_ROW) * SHOP_ROW_PITCH;
            wells.add(new Point(wx, wy));
            labels.add(new Point(wx + WELL / 2, wy + WELL + LABEL_GAP));
        }
        Rect bounds = new Rect(sx, y, SHOP_WIDTH, height);
        return new ShopPanel(bounds, columns, rows, List.copyOf(wells), List.copyOf(labels),
                pages > 1 || pageCount > 1 ? pages(bounds) : null, pageSize, pageCount);
    }

    /**
     * 技能 (or the Medium drawer): left edge {@code sx}, top {@code top} (the inventory panel's bottom + 8), 176 wide;
     * the drawer brings its own size. Rows are centred in the panel, the lead rows first; the prompt box spans the
     * content width under the rows. The panel never covers the inventory panel and needs no room left of {@code sx},
     * so it never meets the equipment block; the rows that fit on screen are {@link #actionRowsFit}.
     * 技能面板（或通灵师抽屉）：左边缘 {@code sx}，顶边 {@code top}（背包面板底边 + 8），宽 176；抽屉自带尺寸。各行在面板内居中，
     * 自成一组的前导行在前；提示区横跨行下方的内容宽度。面板不会遮住背包面板，也不占用 {@code sx} 左侧，因此不会碰到装备区；
     * 屏幕内能放下的行数见 {@link #actionRowsFit}。
     */
    static @Nullable ActionPanel action(int sx, int top, Contents contents) {
        Size drawer = contents.mediumDrawer();
        Action action = contents.action();
        if (drawer != null) {
            return new ActionPanel(new Rect(sx, top, drawer.width(), drawer.height()), true, List.of(), null, null);
        }
        if (action == null) {
            return null;
        }
        List<Integer> rows = new ArrayList<>();
        addRows(rows, action.lead(), action.perRow());
        addRows(rows, action.buttons() - action.lead(), action.perRow());
        int rowsHeight = rows.isEmpty() ? 0 : rows.size() * ACTION_PITCH - (ACTION_PITCH - WIDE_WELL);
        int promptHeight = action.promptLines() == 0 ? 0 : action.promptLines() * PROMPT_LINE - 1;
        int contentHeight = rowsHeight + (rowsHeight > 0 && promptHeight > 0 ? PROMPT_GAP : 0) + promptHeight;
        int height = CONTENT_TOP + Math.max(LABEL_HEIGHT, contentHeight) + CONTENT_BOTTOM;
        Rect bounds = new Rect(sx, top, ACTION_WIDTH, height);
        List<Point> buttons = new ArrayList<>(action.buttons());
        int rowY = top + CONTENT_TOP;
        for (int inRow : rows) {
            int left = sx + (ACTION_WIDTH - (inRow * ACTION_PITCH - (ACTION_PITCH - WIDE_WELL))) / 2;
            for (int i = 0; i < inRow; i++) {
                buttons.add(new Point(left + i * ACTION_PITCH, rowY));
            }
            rowY += ACTION_PITCH;
        }
        Rect prompt = promptHeight == 0 ? null : new Rect(sx + INSET,
                top + CONTENT_TOP + contentHeight - promptHeight, ACTION_CONTENT_WIDTH, promptHeight);
        return new ActionPanel(bounds, false, List.copyOf(buttons), prompt, action.pages() > 1 ? pages(bounds) : null);
    }

    /** The action zone's top for Wathe's anchor {@code sy}. / 按 Wathe 锚点 {@code sy} 计算的技能区域顶边。 */
    public static int actionTop(int sy, boolean backpackRow) {
        return inventory(0, sy, backpackRow).bounds().bottom() + ACTION_GAP;
    }

    private static void addRows(List<Integer> rows, int count, int perRow) {
        for (int left = count; left > 0; left -= perRow) {
            rows.add(Math.min(perRow, left));
        }
    }

    /**
     * How many rows of wide wells fit in the action panel under the inventory panel (anchor {@code sy}) with
     * {@code promptLines} prompt lines before the panel would leave the screen (at least 1). Rows past this go to
     * pages: the action panel never goes off screen.
     * 在背包面板（锚点 {@code sy}）下方、带 {@code promptLines} 行提示时，技能面板在离开屏幕之前能放下的宽凹槽行数（至少 1）。
     * 超出的行改为分页：技能面板永远不会超出屏幕。
     */
    public static int actionRowsFit(int screenHeight, int sy, boolean backpackRow, int promptLines) {
        int top = actionTop(sy, backpackRow);
        int prompt = promptLines == 0 ? 0 : PROMPT_GAP + promptLines * PROMPT_LINE - 1;
        int room = screenHeight - SCREEN_MARGIN - top - CONTENT_TOP - CONTENT_BOTTOM - prompt;
        return Math.max(1, (room + ACTION_PITCH - WIDE_WELL) / ACTION_PITCH);
    }

    /** Page arrows at the right end of a panel's header line. / 面板标题行右端的翻页箭头。 */
    static Pages pages(Rect panel) {
        int buttonY = panel.y() + 4;
        int nextX = panel.right() - INSET - PAGE_BUTTON;
        int previousX = nextX - 2 - PAGE_TEXT_WIDTH - 2 - PAGE_BUTTON;
        return new Pages(new Rect(previousX, buttonY, PAGE_BUTTON, PAGE_BUTTON),
                new Rect(nextX, buttonY, PAGE_BUTTON, PAGE_BUTTON),
                new Point(previousX + PAGE_BUTTON + 2 + PAGE_TEXT_WIDTH / 2, panel.y() + 4));
    }

    private static int clamp(int value, int min, int max) {
        return max < min ? min : Math.max(min, Math.min(max, value));
    }
}
