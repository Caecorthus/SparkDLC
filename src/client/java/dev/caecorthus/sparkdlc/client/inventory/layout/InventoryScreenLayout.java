package dev.caecorthus.sparkdlc.client.inventory.layout;

import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHudLayout;
import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout;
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
     * Equipment panel: a column of five vanilla slots, always all five for every player: the four armour slots on the
     * slot pitch from the content top, then the headset slot at the bottom of the content (right under the feet slot
     * when the content is exactly five rows tall). The player's front portrait is 16x32 skin pixels at an integer
     * scale, preferably 2..5 spanning the column exactly; when none does, scale 3 (or 2) with content never shorter
     * than scale 3 needs. The block is lean (2 px of padding inside its frame, 2 px between portrait and slots) so that
     * at 640 px and wider it fits between the guidebook's directory column and the right column.
     * 装备面板：一列五个原版槽位，所有玩家始终五个都有：四个护甲槽自内容顶边按槽位间距排列，耳机槽位于内容区底部（内容恰好五行高时
     * 紧贴脚部槽下方）。玩家正面像为 16x32 皮肤像素、整数倍缩放（优先 2..5 且恰好与列等高）；都不行时取缩放 3（或 2），内容高度不少于
     * 3 倍所需。装备块较为紧凑（边框内 2 像素内边距，正面像与槽位之间 2 像素），以便在 640 像素及更宽时放进指南目录列与右侧列之间。
     */
    public static final int ARMOUR_WELLS = 4;
    public static final int EQUIPMENT_SLOTS = ARMOUR_WELLS + 1;
    public static final int COLUMN_HEIGHT = EQUIPMENT_SLOTS * SLOT_PITCH;
    public static final int EQUIPMENT_PADDING = 2;
    public static final int EQUIPMENT_INSET = FRAME + EQUIPMENT_PADDING;
    public static final int PORTRAIT_GAP = 2;
    public static final int PORTRAIT_WIDTH = 16;
    public static final int PORTRAIT_HEIGHT = 32;
    public static final int PORTRAIT_MAX_SCALE = 5;
    public static final int PORTRAIT_MIN_SCALE = 2;
    public static final int PORTRAIT_MIN_CONTENT = 3 * PORTRAIT_HEIGHT;
    public static final int PORTRAIT_FALLBACK_SCALE = 3;
    /**
     * The 装备 block never starts above this: the bottom of the top-left HUD's flag row (the mood flag and its
     * percentage, drawn while the screen is open, in either HUD layout), which sits over the block's columns. The HUD's
     * body health figure needs no room: it is not drawn while the block is ({@code BodyHealthHud}; the block's portrait
     * shows the same per-part health).
     * 装备块的顶边不高于此值：左上角 HUD 旗帜行（心情旗帜及其百分比，界面打开时仍会绘制，两种 HUD 布局皆然）的底边，它位于装备块
     * 所在的横向范围内。HUD 的身体健康示意图无需让位：装备块绘制时它不绘制（{@code BodyHealthHud}；装备块的正面像显示同样的各部位
     * 血量）。
     */
    public static final int EQUIPMENT_MIN_TOP = TopLeftHudLayout.WATHE_FLAG_Y + TopLeftHudLayout.FLAG_HEIGHT;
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
     * The 装备 block keeps this far from the guidebook's docked directory column when it can: the guide's
     * {@code CLEARANCE} plus the 2 px every visible widget's footprint is padded by ({@code GuidebookLayout.widgetObstacle};
     * the block is published as a zone widget). / 装备块在可行时与指南停靠目录列保持的距离：指南的 {@code CLEARANCE} 加上每个可见
     * 控件占位外扩的 2 像素（{@code GuidebookLayout.widgetObstacle}；装备块以区域控件发布）。
     */
    static final int GUIDE_KEEP_CLEAR = GuidebookLayout.CLEARANCE - GuidebookLayout.widgetObstacle(0, 0, 1, 1).x();
    /**
     * The shop never starts above this: the bottom of Wathe's top HUD band (money, round timer and first task line end
     * at y = 15), which stays drawn under the screen and sits right above the centred shop.
     * 商店顶边不高于此值：Wathe 顶部 HUD 带的底边（金币、回合计时与首行任务止于 y = 15）；界面打开时它仍会绘制，且正位于居中的商店上方。
     */
    public static final int SHOP_MIN_TOP = 16;
    /**
     * Action panel (owner's sketch, spec §2b): the right column's width (176, left edge {@code sx}), 8 px under the
     * inventory panel, wide wells on a 22 px pitch from {@code sx + 7}, at most 7 to a row (7 * 22 - 2 = 152 of the
     * 162 px of content).
     * 技能面板（所有者草图，规格 §2b）：右侧列宽（176，左边缘 {@code sx}），位于背包面板下方 8 像素，宽凹槽自 {@code sx + 7} 起
     * 间距 22，每行最多 7 个。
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
    /**
     * The bottom HUD band the action panel stays above (rows past it go to pages): Minecraft's hotbar (22 px, still
     * drawn under the screen) and the role HUD line lifted above it when the right-aligned line would reach the hotbar
     * (5 px and the 9 px font, e.g. the Magician's {@code 当前选择玩家} hint), which sits over the column at a high GUI
     * scale.
     * 技能面板保持在其上方的底部 HUD 带（超出的行改为分页）：原版快捷栏（22 像素，界面打开时仍在其下绘制），以及右对齐提示会碰到
     * 快捷栏时被抬到其上方的职业 HUD 提示行（5 像素加 9 像素字高，例如魔术师的“当前选择玩家”提示），高 GUI 缩放下它正位于列的下方。
     */
    public static final int BOTTOM_HUD_BAND = 22 + 5 + 9;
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
     * @param equipment    the equipment panel is shown (armour and headset slots apply) / 是否显示装备面板（护甲槽与耳机槽）
     * @param action       the action panel's contents, or null / 技能面板内容；没有则为 null
     * @param mediumDrawer the Medium drawer's size (it takes the action zone, without a frame of ours), or null /
     *                     通灵师抽屉的尺寸（占用技能区域，不再加我们的边框）；没有则为 null
     */
    public record Contents(int shopEntries, int shopPages, boolean backpackRow, boolean equipment,
                           @Nullable Action action, @Nullable Size mediumDrawer) {
        public Contents {
            shopEntries = Math.max(0, shopEntries);
            shopPages = Math.max(1, shopPages);
        }

        /** No shop, the backpack row, the equipment panel, no action panel. / 默认内容。 */
        public static final Contents DEFAULT = new Contents(0, 1, true, true, null, null);

        public Contents withShop(int entries, int pages) {
            return new Contents(entries, pages, backpackRow, equipment, action, mediumDrawer);
        }

        public Contents withBackpackRow(boolean shown) {
            return new Contents(shopEntries, shopPages, shown, equipment, action, mediumDrawer);
        }

        public Contents withEquipment(boolean shown) {
            return new Contents(shopEntries, shopPages, backpackRow, shown, action, mediumDrawer);
        }

        public Contents withAction(@Nullable Action contents) {
            return new Contents(shopEntries, shopPages, backpackRow, equipment, contents, mediumDrawer);
        }

        public Contents withMediumDrawer(@Nullable Size size) {
            return new Contents(shopEntries, shopPages, backpackRow, equipment, action, size);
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
     * skin pixel = {@code portraitScale} GUI pixels); the headset well (always present).
     * 装备面板：头、胸、腿、脚四个护甲凹槽；玩家正面像的矩形及其整数缩放（一个皮肤像素 = {@code portraitScale} 个 GUI 像素）；
     * 耳机凹槽（始终存在）。
     */
    public record EquipmentPanel(Rect bounds, List<Point> armourWells, Rect portrait, int portraitScale,
                                 Point headsetWell) {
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
     * (its outer frame top, before clamping); {@link #tooltipOrigin} clamps a box of a given size. When the 装备 block
     * reaches below the column, a box centred there would cover the block's lower corner, so it moves right until its
     * left edge is {@link #GAP} px right of the block (the column's left edge), or, when it is too wide for that, under
     * the block.
     * 整个界面。{@code tooltipCenterX} / {@code tooltipTop} 为合并物品提示框（外框顶边，夹紧之前）的位置；{@link #tooltipOrigin}
     * 按给定尺寸夹紧。装备块延伸到列底边以下时，居中的提示框会盖住块的下角，因此提示框右移，直到左边缘距块 {@link #GAP} 像素
     * （即列的左边缘）；过宽而放不下时改放到块下方。
     */
    public record Result(int screenWidth, int screenHeight, InventoryPanel inventory, @Nullable EquipmentPanel equipment,
                         @Nullable ShopPanel shop, @Nullable ActionPanel action, int tooltipCenterX, int tooltipTop) {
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
            Point box = tooltipBox(width);
            int x = clamp(box.x(), SCREEN_MARGIN, screenWidth - SCREEN_MARGIN - width);
            int y = clamp(box.y(), SCREEN_MARGIN, screenHeight - SCREEN_MARGIN - height);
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
            Point box = tooltipBox(contentWidth + 2 * TOOLTIP_FRAME);
            return new Point(box.x() + TOOLTIP_FRAME - TOOLTIP_POSITIONER_SHIFT,
                    box.y() + TOOLTIP_FRAME + TOOLTIP_POSITIONER_SHIFT);
        }

        /**
         * Top-left of a tooltip box (outer frame) {@code width} wide before clamping: centred on the inventory panel at
         * {@link #tooltipTop}, kept off a 装备 block that reaches below the column (see the record's note).
         * 宽 {@code width} 的提示框（外框）在夹紧之前的左上角：以背包面板为中心、位于 {@link #tooltipTop}，并避开延伸到列底边以下的
         * 装备块（见本记录的说明）。
         */
        private Point tooltipBox(int width) {
            int x = tooltipCenterX - width / 2;
            int y = tooltipTop;
            if (equipment != null && equipment.bounds().bottom() + GAP > tooltipTop) {
                int clear = equipment.bounds().right() + GAP;
                if (x < clear) {
                    if (clear + width <= screenWidth - SCREEN_MARGIN) {
                        x = clear;
                    } else {
                        y = equipment.bounds().bottom() + GAP;
                    }
                }
            }
            return new Point(x, y);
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
                ? equipment(screenWidth, screenHeight, sx, columnTop, columnBottom) : null;
        return new Result(screenWidth, screenHeight, inventory, equipment, shop, action, sx + STRIP_WIDTH / 2,
                columnBottom + GAP);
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
     * {@code columnBottom}, the top cut at {@link #EQUIPMENT_MIN_TOP}, the top-left HUD's flag row). The portrait takes
     * the largest scale of 2..5 whose block fits that span exactly (portrait {@code 32s} and the five-slot column
     * inside the content); only when none does (a 背包-only column) the block takes scale 3, else 2 (content at least
     * 96 for scale 3, at least the slot column), centred on the column as §2b says, kept below the flag row and on
     * screen. Inside: the player portrait (16x32 skin pixels at scale {@code s}) on the left, vertically centred in the
     * content; 2 px right of it the slot column head, chest, legs, feet on the slot pitch from the content top, and the
     * headset slot at the bottom of the content. Width {@code 5 + 16s + 2 + 18 + 5}.
     * <p>The block keeps clear of the guidebook's docked directory column: the guide docks its directory in the screen's
     * left column ({@code GuidebookLayout.compute}) and cuts it at every visible widget there, the 装备 zone widget
     * included, so a block reaching into that column would push the directory down or fold it. The choice above is
     * therefore made first among the blocks whose left edge is at least {@link #GUIDE_KEEP_CLEAR} right of that column
     * (possible from 640 px wide on, where the guide then sits exactly where it sat before the redesign); only when no
     * block is, the same choice is made with the left edge merely at x >= 2, and scale 1 is the last resort. The
     * top-left HUD's body health figure is not drawn while the block is, so the block may cover its corner.
     * 装备块（规范 §2b）：右边缘 {@code sx - 4}；上下边与列（{@code columnTop} .. {@code columnBottom}，顶边截于
     * {@link #EQUIPMENT_MIN_TOP}：左上角 HUD 的旗帜行）对齐。正面像取 2..5 中能使块恰好放进该高度（内容区容纳 {@code 32s} 的正面像与
     * 五格槽位列）的最大缩放；只有都放不下时（只有背包的列），块才取缩放 3，不行则取 2（缩放 3 时内容至少 96，且不少于槽位列），按 §2b
     * 在列上垂直居中，并保持在旗帜行之下、屏幕之内。内部：左侧为玩家正面像（16x32 皮肤像素、缩放 {@code s}），在内容区垂直居中；其右
     * 2 像素为槽位列（头、胸、腿、脚，从内容顶边起按槽位间距排列），耳机槽位于内容区底部。宽度 {@code 5 + 16s + 2 + 18 + 5}。
     * <p>装备块避开指南的停靠目录列：指南把目录停靠在屏幕左侧列（{@code GuidebookLayout.compute}），并在该列中每个可见控件处截断，
     * 装备区域控件也算在内；伸进该列的装备块会把目录往下推或使其收起。因此上述选择先在左边缘距该列至少 {@link #GUIDE_KEEP_CLEAR}
     * 的块中进行（宽 640 像素起可行，此时指南恰好位于重新设计之前的位置）；没有这样的块时，才以左边缘 x >= 2 为条件做同样的选择，
     * 缩放 1 为最后手段。装备块绘制时左上角 HUD 的身体健康示意图不绘制，因此块可以覆盖其所在角落。
     */
    static EquipmentPanel equipment(int screenWidth, int screenHeight, int sx, int columnTop, int columnBottom) {
        int top = Math.max(columnTop, EQUIPMENT_MIN_TOP);
        int span = Math.max(0, columnBottom - top);
        EquipmentPanel clearOfGuide = equipmentFrom(screenHeight, sx, top, span, guideClearLeft(screenWidth, screenHeight));
        if (clearOfGuide != null) {
            return clearOfGuide;
        }
        EquipmentPanel onScreen = equipmentFrom(screenHeight, sx, top, span, SCREEN_MARGIN);
        return onScreen != null ? onScreen : equipmentAt(screenHeight, sx, top, span, 1);
    }

    /**
     * The first 装备 block whose left edge is at least {@code minX}: the largest scale 2..5 spanning the column exactly,
     * else scale 3, else 2, centred on the column; null when none is.
     * 左边缘不小于 {@code minX} 的第一个装备块：恰好与列等高的最大缩放 2..5，否则在列上居中的缩放 3，再否则 2；都不行时为 null。
     */
    private static @Nullable EquipmentPanel equipmentFrom(int screenHeight, int sx, int top, int span, int minX) {
        for (int s = PORTRAIT_MAX_SCALE; s >= PORTRAIT_MIN_SCALE; s--) {
            EquipmentPanel panel = equipmentAt(screenHeight, sx, top, span, s);
            int content = panel.bounds().height() - CONTENT_TOP - CONTENT_BOTTOM;
            if (panel.bounds().height() == span && PORTRAIT_HEIGHT * s <= content && panel.bounds().x() >= minX) {
                return panel;
            }
        }
        for (int s = PORTRAIT_FALLBACK_SCALE; s >= PORTRAIT_MIN_SCALE; s--) {
            if (sx - GAP - equipmentWidth(s) >= minX) {
                return equipmentAt(screenHeight, sx, top, span, s);
            }
        }
        return null;
    }

    /**
     * The left edge a 装备 block must keep to stay clear of the guidebook's docked directory column at this screen size
     * (see {@link #equipment}). / 在此界面尺寸下装备块避开指南停靠目录列所需的左边缘（见 {@link #equipment}）。
     */
    static int guideClearLeft(int screenWidth, int screenHeight) {
        return GuidebookLayout.compute(screenWidth, screenHeight).directory().right() + GUIDE_KEEP_CLEAR;
    }

    /**
     * The 装备 block at portrait scale {@code scale} for the column span {@code top .. top + span}: as tall as the span,
     * or taller when the portrait (at most scale 3's 96 px) or the slot column needs it, then centred on the span.
     * 列区间 {@code top .. top + span} 上、正面像缩放为 {@code scale} 的装备块：与区间等高；正面像（至多按缩放 3 的 96 像素）
     * 或槽位列需要更多时更高，此时在区间上居中。
     */
    private static EquipmentPanel equipmentAt(int screenHeight, int sx, int top, int span, int scale) {
        int content = Math.max(Math.max(span - CONTENT_TOP - CONTENT_BOTTOM,
                Math.min(PORTRAIT_HEIGHT * scale, PORTRAIT_MIN_CONTENT)), COLUMN_HEIGHT);
        int height = CONTENT_TOP + content + CONTENT_BOTTOM;
        int width = equipmentWidth(scale);
        int x = sx - GAP - width;
        // Taller than the column: centred on it, but never into the HUD's flag row and never off screen.
        // 比列高时：在列上居中，但不进入 HUD 旗帜行，也不越出屏幕。
        int centred = Math.max(EQUIPMENT_MIN_TOP, top - (height - span) / 2);
        int y = Math.max(SCREEN_MARGIN, Math.min(centred, screenHeight - SCREEN_MARGIN - height));
        int contentY = y + CONTENT_TOP;
        Rect portrait = new Rect(x + EQUIPMENT_INSET, contentY + (content - PORTRAIT_HEIGHT * scale) / 2,
                PORTRAIT_WIDTH * scale, PORTRAIT_HEIGHT * scale);
        int columnX = portrait.right() + PORTRAIT_GAP;
        List<Point> armour = new ArrayList<>(ARMOUR_WELLS);
        for (int i = 0; i < ARMOUR_WELLS; i++) {
            armour.add(new Point(columnX, contentY + i * SLOT_PITCH));
        }
        Point headsetWell = new Point(columnX, contentY + content - WELL);
        return new EquipmentPanel(new Rect(x, y, width, height), List.copyOf(armour), portrait, scale, headsetWell);
    }

    /** Width of the 装备 block at portrait scale {@code scale}. / 正面像缩放为 {@code scale} 时装备块的宽度。 */
    static int equipmentWidth(int scale) {
        return EQUIPMENT_INSET + PORTRAIT_WIDTH * scale + PORTRAIT_GAP + WELL + EQUIPMENT_INSET;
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
     * the drawer brings its own size. Every row, a short or partial one included, starts at the left inset
     * {@code sx + 7}, the x of the first 商店 and 背包 well, so the three panels' first wells line up; the lead rows
     * come first. The prompt box spans the content width under the rows (its lines stay centred). The panel never
     * covers the inventory panel and needs no room left of {@code sx}, so it never meets the equipment block; the rows
     * that fit on screen are {@link #actionRowsFit}.
     * 技能面板（或通灵师抽屉）：左边缘 {@code sx}，顶边 {@code top}（背包面板底边 + 8），宽 176；抽屉自带尺寸。每一行（含较短或不满
     * 的行）都从左内边距 {@code sx + 7} 开始，即商店与背包第一个凹槽的 x，三个面板的首个凹槽因此对齐；自成一组的前导行在前。提示区
     * 横跨行下方的内容宽度（提示文字仍居中）。面板不会遮住背包面板，也不占用 {@code sx} 左侧，因此不会碰到装备区；屏幕内能放下的
     * 行数见 {@link #actionRowsFit}。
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
        int left = sx + INSET;
        for (int inRow : rows) {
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
     * {@code promptLines} prompt lines before the panel would reach the bottom HUD band ({@link #BOTTOM_HUD_BAND}: the
     * hotbar and a role hint line lifted above it) (at least 1). Rows past this go to pages: the action panel never
     * goes off screen nor over that band (2 rows at 427x240, 4 at 640x360, without a prompt).
     * 在背包面板（锚点 {@code sy}）下方、带 {@code promptLines} 行提示时，技能面板在碰到底部 HUD 带（{@link #BOTTOM_HUD_BAND}：
     * 快捷栏及其上方被抬起的职业提示行）之前能放下的宽凹槽行数（至少 1）。超出的行改为分页：技能面板既不会超出屏幕，也不会盖住该带
     * （无提示时 427x240 为 2 行，640x360 为 4 行）。
     */
    public static int actionRowsFit(int screenHeight, int sy, boolean backpackRow, int promptLines) {
        int top = actionTop(sy, backpackRow);
        int prompt = promptLines == 0 ? 0 : PROMPT_GAP + promptLines * PROMPT_LINE - 1;
        int room = screenHeight - BOTTOM_HUD_BAND - top - CONTENT_TOP - CONTENT_BOTTOM - prompt;
        return Math.max(1, (room + ACTION_PITCH - WIDE_WELL) / ACTION_PITCH);
    }

    /**
     * How many paged buttons one page of the action panel holds at this screen size: {@link #ACTION_PER_ROW} times the
     * rows of {@link #actionRowsFit} left after the {@code lead} buttons' own rows (at least one row). A row's pager
     * pages by at most this many, so its page never needs more rows than the screen has.
     * 此界面尺寸下技能面板一页能容纳的分页按钮数：{@link #actionRowsFit} 的行数减去前 {@code lead} 个按钮自成的行后（至少一行），
     * 乘以 {@link #ACTION_PER_ROW}。行的翻页器每页至多放这么多，因此一页所需的行数绝不超过屏幕能容纳的行数。
     */
    public static int actionPageCapacity(int screenHeight, int sy, boolean backpackRow, int promptLines, int lead) {
        int rows = actionRowsFit(screenHeight, sy, backpackRow, promptLines);
        int leadRows = Math.ceilDiv(Math.max(0, lead), ACTION_PER_ROW);
        return ACTION_PER_ROW * Math.max(1, rows - leadRows);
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
