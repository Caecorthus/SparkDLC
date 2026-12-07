package dev.caecorthus.sparkdlc.client.inventory.armor;

import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHudLayout;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Pixel geometry, slot ids and shift-click / pick-up planning (hotbar and second row) for the four armor slots and the
 * headset slot on Wathe's {@code LimitedInventoryScreen} (D10, BEAR WP4); all five are shown for every player. Slots
 * are the real {@code PlayerScreenHandler} armor slots 5..8 and the headset slot 46; only their on-screen position is
 * ours: the equipment panel ({@link #panel}) left of the inventory block, a column of the five slots (owner
 * 2026-12-05; it replaced the 2026-11-30 brass 装备 block, which itself had replaced the Wathe-bitmap 2x2 armor block
 * and the separate headset cell). While the body health figure shows ({@code BodyHealthHudRules#visible}), the screen
 * draws it left of the slot column ({@link Panel#figure}; owner 2026-12-07: not in the HUD's top-left corner while the
 * inventory is open, and with no dark backdrop of its own, as on the HUD).
 * Wathe {@code LimitedInventoryScreen} 四个护甲槽与耳机槽（D10、BEAR WP4）的像素布局、槽位编号与 Shift 点击 / 拾取规划；五个槽位
 * 对所有玩家显示。槽位就是原版 {@code PlayerScreenHandler} 的护甲槽 5..8 与 46 号耳机栏位，这里只决定它们在屏幕上的位置：物品栏块
 * 左侧的装备面板（{@link #panel}），即五个槽位组成的一列（所有者 2026-12-05；它取代了 2026-11-30 的黄铜“装备”块，而后者取代了
 * Wathe 贴图的 2x2 护甲块与独立耳机格）。身体血量示意图显示时（{@code BodyHealthHudRules#visible}），界面把它画在槽位列左侧
 * （{@link Panel#figure}；所有者 2026-12-07：背包打开时不在 HUD 左上角显示，也不带自己的暗色底，与 HUD 上一样）。
 */
public final class LimitedInventoryArmorLayout {
    /**
     * {@code PlayerScreenHandler.EQUIPMENT_START}: head, chest, legs, feet follow in this order.
     * {@code PlayerScreenHandler.EQUIPMENT_START}：其后依次为头、胸、腿、脚。
     */
    public static final int FIRST_ARMOR_SLOT_ID = 5;
    public static final int ARMOR_SLOT_COUNT = 4;
    /** {@code PlayerScreenHandler.HOTBAR_START} / {@code HOTBAR_END} (exclusive). / 快捷栏起止槽位（终点不含）。 */
    public static final int HOTBAR_START = 36;
    public static final int HOTBAR_END = 45;
    /**
     * Handler slots of the second row (inventory 27-35, end exclusive).
     * 第二行对应的界面槽位（背包 27-35，终点不含）。
     */
    public static final int SECOND_ROW_START = 27;
    public static final int SECOND_ROW_END = 36;

    // ---- Equipment panel geometry (GUI pixels) / 装备面板几何（GUI 像素） ----

    /** Wathe's strip: {@code sx = (W - 176) / 2}, {@code sy = (H - 32) / 2}. / Wathe 热栏条尺寸。 */
    public static final int STRIP_WIDTH = 176, STRIP_HEIGHT = 32;
    /**
     * Height the second row adds above the strip (the value of {@code LimitedInventorySecondRow.ROW_PITCH}); the
     * inventory block is the strip plus that row, 176x54 from {@code sy - 22}.
     * 第二行在热栏上方增加的高度（与 {@code LimitedInventorySecondRow.ROW_PITCH} 同值）；物品栏块即热栏加该行，自
     * {@code sy - 22} 起 176x54。
     */
    public static final int SECOND_ROW_PITCH = 22;
    public static final int INVENTORY_BLOCK_HEIGHT = STRIP_HEIGHT + SECOND_ROW_PITCH;
    /** One slot square: the 16 px item cell and a 1 px edge round it. / 一个槽位方格：16 像素物品格加四周 1 像素边。 */
    public static final int SLOT = 18;
    /** The five slots: head, chest, legs, feet, headset. / 五个槽位：头、胸、腿、脚、耳机。 */
    public static final int SLOT_COUNT = ARMOR_SLOT_COUNT + 1;
    public static final int COLUMN_HEIGHT = SLOT_COUNT * SLOT;
    /** Space inside the panel's edge. / 面板边缘以内的留白。 */
    public static final int PADDING = 2;
    /** Between the panel and the strip's left edge. / 面板与热栏条左边缘之间。 */
    public static final int GAP = 4;
    public static final int SCREEN_MARGIN = 2;
    /**
     * The panel's lowest edge (exclusive) below {@code sy}: the role player-head rows start at {@code sy + 80}
     * ({@code InventoryButtonLayout.getPlayerRowY}) and their frames 7 px above that, as Wathe's shop frames do; one
     * pixel is left between.
     * 面板下边缘（不含）相对 {@code sy} 的最大值：职业玩家头像行位于 {@code sy + 80}（{@code InventoryButtonLayout.getPlayerRowY}），
     * 其边框与 Wathe 商店边框一样高出 7 像素；两者之间留 1 像素。
     */
    public static final int BAND_BOTTOM_DY = 80 - 7 - 1;
    /**
     * The panel's highest top edge relative to {@code sy}: the second row's top. Wathe's shop row ({@code sy - 46},
     * its 30 px frames from 7 px above an entry) ends one pixel above it, and wide shops reach left of {@code sx}.
     * 面板顶边相对 {@code sy} 的最高位置：第二行的顶边。Wathe 商店行（{@code sy - 46}，30 像素的边框自商品上方 7 像素起）在其上方
     * 1 像素处结束，且宽的商店会伸到 {@code sx} 左侧。
     */
    public static final int BAND_TOP_DY = -SECOND_ROW_PITCH;
    /**
     * The panel never starts above this: below Wathe's top HUD band (money, round timer, first task line, y 0..15) and
     * the top-left HUD's flag row.
     * 面板顶边不高于此值：位于 Wathe 顶部 HUD 带（金币、回合计时、首行任务，y 0..15）与左上角 HUD 旗帜行之下。
     */
    public static final int MIN_TOP = Math.max(16, TopLeftHudLayout.WATHE_FLAG_Y + TopLeftHudLayout.FLAG_HEIGHT);
    /** Panel size: the slot column and {@link #PADDING} round it. / 面板尺寸：槽位列及其四周的 {@link #PADDING}。 */
    public static final int PANEL_WIDTH = PADDING + SLOT + PADDING, PANEL_HEIGHT = PADDING + COLUMN_HEIGHT + PADDING;
    /**
     * Between the body figure's rectangle and the panel's left edge, as between the panel and the strip ({@link #GAP}).
     * 身体示意图矩形与面板左边缘之间，与面板和热栏条之间相同（{@link #GAP}）。
     */
    public static final int FIGURE_GAP = GAP;
    /**
     * The figure's top below the slot column's top: its head (16 px, drawn 15) is then centred on the helmet slot.
     * 示意图顶边低于槽位列顶边的距离：其头部（16 像素，绘制 15 像素）因此与头盔槽居中对齐。
     */
    public static final int FIGURE_DY = 1;

    private LimitedInventoryArmorLayout() {
    }

    /** A rectangle in GUI pixels. / GUI 像素中的矩形。 */
    public record Rect(int x, int y, int width, int height) {
        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        /** The far edges are exclusive. / 远边不含。 */
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    /**
     * The equipment panel: its bounds, the four armor slot squares (head, chest, legs, feet), the headset square
     * ({@link #SLOT} px each; the item is drawn 1 px in) and where the body health figure goes while it shows
     * ({@code figure}, {@code BodyHealthHudRules.FIGURE_WIDTH} x {@code FIGURE_HEIGHT}, left of {@code bounds}).
     * {@code bounds} is the slot column alone, the same whether or not the figure shows.
     * 装备面板：外框、四个护甲槽方格（头、胸、腿、脚）、耳机槽方格（各 {@link #SLOT} 像素；物品画在向内 1 像素处），以及身体血量
     * 示意图显示时的位置（{@code figure}，{@code BodyHealthHudRules.FIGURE_WIDTH} x {@code FIGURE_HEIGHT}，位于 {@code bounds} 左侧）。
     * {@code bounds} 只含槽位列，无论示意图是否显示都相同。
     */
    public record Panel(Rect bounds, List<Rect> armourSlots, Rect headsetSlot, Rect figure) {
        /**
         * The point is on the panel, or on the figure when {@code withFigure} (it shows).
         * 该点在面板上，或在 {@code withFigure}（示意图显示）时在示意图上。
         */
        public boolean covers(double px, double py, boolean withFigure) {
            return bounds.contains(px, py) || withFigure && figure.contains(px, py);
        }

        /** The slot square under the point: 0..3 armor, 4 headset, else -1. / 该点所在槽位方格：0..3 为护甲、4 为耳机，否则 -1。 */
        public int slotIndexAt(double px, double py) {
            for (int index = 0; index < armourSlots.size(); index++) {
                if (armourSlots.get(index).contains(px, py)) {
                    return index;
                }
            }
            return headsetSlot.contains(px, py) ? ARMOR_SLOT_COUNT : -1;
        }
    }

    /**
     * The equipment panel for a {@code screenWidth} x {@code screenHeight} GUI and Wathe's strip anchor ({@code sx},
     * {@code sy}), {@link #PANEL_WIDTH} x {@link #PANEL_HEIGHT}. Its right edge is {@link #GAP} left of {@code sx}; it
     * is centred on the 176x54 inventory block, then kept inside the band from the second row's top
     * ({@link #BAND_TOP_DY}, clear of Wathe's shop row) to above the role head rows ({@link #BAND_BOTTOM_DY}), below
     * {@link #MIN_TOP} and on screen. The slot column sits {@link #PADDING} in. The figure's rectangle is
     * {@link #FIGURE_GAP} left of the panel, {@link #FIGURE_DY} below the column's top, kept inside the screen margin
     * (a GUI is at least 320 px wide, which leaves room for it).
     * 在 {@code screenWidth} x {@code screenHeight} 的界面与 Wathe 热栏锚点 ({@code sx}, {@code sy}) 下的装备面板，尺寸为
     * {@link #PANEL_WIDTH} x {@link #PANEL_HEIGHT}。右边缘位于 {@code sx} 左侧 {@link #GAP} 处；先在 176x54 物品栏块上垂直居中，再限制在
     * 从第二行顶边（{@link #BAND_TOP_DY}，避开 Wathe 商店行）到职业头像行上方（{@link #BAND_BOTTOM_DY}）的区间内，并低于
     * {@link #MIN_TOP}、位于屏幕内。槽位列位于向内 {@link #PADDING} 处。示意图矩形位于面板左侧 {@link #FIGURE_GAP} 处、槽位列顶边
     * 以下 {@link #FIGURE_DY} 处，并保持在屏幕边距以内（界面宽度至少 320 像素，足以容纳）。
     */
    public static Panel panel(int screenWidth, int screenHeight, int sx, int sy) {
        int bandTop = Math.max(Math.max(sy + BAND_TOP_DY, MIN_TOP), SCREEN_MARGIN);
        int bandBottom = Math.min(sy + BAND_BOTTOM_DY, screenHeight - SCREEN_MARGIN);
        int x = Math.max(SCREEN_MARGIN, sx - GAP - PANEL_WIDTH);
        int centre = sy - SECOND_ROW_PITCH + INVENTORY_BLOCK_HEIGHT / 2;
        // Centred, then up out of the head rows, then down out of the shop row (that one wins on a short band).
        // 先居中，再上移离开头像行，最后下移离开商店行（区间不够高时以后者为准）。
        int y = Math.max(bandTop, Math.min(centre - PANEL_HEIGHT / 2, bandBottom - PANEL_HEIGHT));
        int columnX = x + PADDING;
        int columnY = y + PADDING;
        List<Rect> armour = new ArrayList<>(ARMOR_SLOT_COUNT);
        for (int index = 0; index < ARMOR_SLOT_COUNT; index++) {
            armour.add(new Rect(columnX, columnY + index * SLOT, SLOT, SLOT));
        }
        Rect headset = new Rect(columnX, columnY + ARMOR_SLOT_COUNT * SLOT, SLOT, SLOT);
        int figureX = Math.max(SCREEN_MARGIN, x - FIGURE_GAP - BodyHealthHudRules.FIGURE_WIDTH);
        Rect figure = new Rect(figureX, columnY + FIGURE_DY, BodyHealthHudRules.FIGURE_WIDTH,
                BodyHealthHudRules.FIGURE_HEIGHT);
        return new Panel(new Rect(x, y, PANEL_WIDTH, PANEL_HEIGHT), List.copyOf(armour), headset, figure);
    }

    public static boolean isArmorSlotId(int slotId) {
        return slotId >= FIRST_ARMOR_SLOT_ID && slotId < FIRST_ARMOR_SLOT_ID + ARMOR_SLOT_COUNT;
    }

    public static boolean isHotbarSlotId(int slotId) {
        return slotId >= HOTBAR_START && slotId < HOTBAR_END;
    }

    public static boolean isSecondRowSlotId(int slotId) {
        return slotId >= SECOND_ROW_START && slotId < SECOND_ROW_END;
    }

    /**
     * One vanilla {@code SWAP} click: {@code slotId} swapped with hotbar {@code button} (0..8).
     * 一次原版 {@code SWAP} 点击：{@code slotId} 与快捷栏第 {@code button} 格（0..8）互换。
     */
    public record Swap(int slotId, int button) {
    }

    /**
     * Plans a shift-click as one vanilla {@code SWAP} click, so the server applies the vanilla armor-slot rules
     * ({@code ArmorSlot.canInsert} / {@code canTakeItems}) to a single packet. A hotbar item whose preferred armor
     * slot is empty is equipped there (vanilla quick-move); a worn piece goes to the first empty hotbar slot, because
     * Wathe hides the main inventory that vanilla would fill. Everything else returns null and stays Wathe's plain
     * pick-up click.
     * 把 Shift 点击规划为一次原版 {@code SWAP} 点击，服务器对这一个数据包执行原版护甲槽规则。快捷栏物品的首选护甲槽
     * 为空时穿上（原版快速移动）；已穿的护甲移到第一个空快捷栏格，因为 Wathe 隐藏了原版会填入的主背包。其余情况返回
     * null，保持 Wathe 的普通拾取点击。
     *
     * @param clickedSlotId           handler slot id that was shift-clicked
     * @param clickedHasStack         that slot holds an item
     * @param preferredArmorSlotId    handler armor slot id (5..8) the clicked item prefers, or -1
     * @param preferredArmorSlotEmpty that armor slot is empty
     * @param firstEmptyHotbarButton  first empty hotbar index (0..8), or -1
     */
    public static @Nullable Swap planShiftClick(int clickedSlotId, boolean clickedHasStack, int preferredArmorSlotId,
                                                boolean preferredArmorSlotEmpty, int firstEmptyHotbarButton) {
        if (!clickedHasStack) {
            return null;
        }
        if (isHotbarSlotId(clickedSlotId)) {
            return isArmorSlotId(preferredArmorSlotId) && preferredArmorSlotEmpty
                    ? new Swap(preferredArmorSlotId, clickedSlotId - HOTBAR_START)
                    : null;
        }
        if (isArmorSlotId(clickedSlotId)) {
            return firstEmptyHotbarButton >= 0 && firstEmptyHotbarButton < HOTBAR_END - HOTBAR_START
                    ? new Swap(clickedSlotId, firstEmptyHotbarButton)
                    : null;
        }
        return null;
    }

    /**
     * A move as vanilla {@code PICKUP} clicks with an empty cursor: {@code fromSlotId} is picked up and put down in
     * {@code toSlotId}. For the moves a {@link Swap} cannot make: a {@code SWAP} click names a hotbar slot, and the
     * second row is not one.
     * 以空光标的原版 {@code PICKUP} 点击完成的一次移动：拿起 {@code fromSlotId}，放入 {@code toSlotId}。用于 {@link Swap} 做不到的
     * 移动：{@code SWAP} 点击指定的是快捷栏格，而第二行不是。
     */
    public record Move(int fromSlotId, int toSlotId) {
    }

    /**
     * Plans the shift-clicks {@link #planShiftClick} and {@link #planHeadsetShiftClick} leave out, the ones that start
     * or end in the second row (27-35): an item lying there goes into the empty slot of the 装备 panel it belongs in
     * ({@code equipSlotId}: its preferred armor slot, else the headset slot that accepts it), and a worn piece goes to
     * the first empty second-row slot when the hotbar has no room (with room the {@code SWAP} plans take it there).
     * Only with an empty cursor. Everything else returns null and stays Wathe's plain pick-up click.
     * 规划 {@link #planShiftClick} 与 {@link #planHeadsetShiftClick} 没有覆盖的 Shift 点击，即起点或终点在第二行（27-35）的那些：
     * 放在那里的物品进入“装备”面板中属于它的空槽（{@code equipSlotId}：其首选护甲槽，否则是接受它的耳机栏位）；快捷栏没有空位
     * 时，已穿戴的物品移到第二行第一个空格（有空位时由 {@code SWAP} 规划送去快捷栏）。只在光标为空时生效。其余情况返回 null，
     * 保持 Wathe 的普通拾取点击。
     *
     * @param clickedSlotId             handler slot id that was shift-clicked
     * @param clickedHasStack           that slot holds an item
     * @param cursorEmpty               nothing is on the cursor
     * @param equipSlotId               empty armor or headset slot id the clicked item goes into, or -1
     * @param firstEmptyHotbarButton    first empty hotbar index (0..8), or -1
     * @param firstEmptySecondRowSlotId first empty second-row handler slot id (27..35), or -1
     */
    public static @Nullable Move planShiftMove(int clickedSlotId, boolean clickedHasStack, boolean cursorEmpty,
                                               int equipSlotId, int firstEmptyHotbarButton,
                                               int firstEmptySecondRowSlotId) {
        if (!clickedHasStack || !cursorEmpty) {
            return null;
        }
        if (isSecondRowSlotId(clickedSlotId)) {
            return isArmorSlotId(equipSlotId) || isHeadsetSlotId(equipSlotId)
                    ? new Move(clickedSlotId, equipSlotId)
                    : null;
        }
        if (isArmorSlotId(clickedSlotId) || isHeadsetSlotId(clickedSlotId)) {
            return firstEmptyHotbarButton < 0 && isSecondRowSlotId(firstEmptySecondRowSlotId)
                    ? new Move(clickedSlotId, firstEmptySecondRowSlotId)
                    : null;
        }
        return null;
    }

    /**
     * Plans the shift-click of a second-row item that no 装备 plan took ({@link #planShiftMove} returned null) as one
     * vanilla {@code SWAP} with the first empty hotbar slot: vanilla's quick-move from the main inventory into the
     * hotbar, which Wathe's screen never sends (its press is always {@code PICKUP}). It is the very packet the number
     * key of that hotbar slot already sends on the hovered second-row slot, so every server slot guard (bound items,
     * the Psycho freeze of the second row) answers it unchanged. Unlike vanilla it does not top up a partial hotbar
     * stack. With no empty hotbar slot, a stack on the cursor or any other slot it returns null and stays Wathe's plain
     * pick-up click.
     * 把没有被“装备”规划接手（{@link #planShiftMove} 返回 null）的第二行物品的 Shift 点击，规划为与第一个空快捷栏格的一次原版
     * {@code SWAP}：即原版从主背包快速移动到快捷栏，而 Wathe 的界面从不发送它（其按下总是 {@code PICKUP}）。这与在悬停的第二行
     * 栏位上按该快捷栏格数字键发送的数据包完全相同，因此服务器的所有栏位限制（绑定物品、狂暴模式冻结第二行）照常作答。与原版
     * 不同，它不会补满快捷栏中未满的同类堆叠。没有空快捷栏格、光标上有物品堆或点击其他栏位时返回 null，保持 Wathe 的普通拾取点击。
     *
     * @param clickedSlotId          handler slot id that was shift-clicked
     * @param clickedHasStack        that slot holds an item
     * @param cursorEmpty            nothing is on the cursor
     * @param firstEmptyHotbarButton first empty hotbar index (0..8), or -1
     */
    public static @Nullable Swap planSecondRowToHotbar(int clickedSlotId, boolean clickedHasStack, boolean cursorEmpty,
                                                       int firstEmptyHotbarButton) {
        if (!clickedHasStack || !cursorEmpty || !isSecondRowSlotId(clickedSlotId)) {
            return null;
        }
        return firstEmptyHotbarButton >= 0 && firstEmptyHotbarButton < HOTBAR_END - HOTBAR_START
                ? new Swap(clickedSlotId, firstEmptyHotbarButton)
                : null;
    }

    /**
     * False only for picking a worn piece onto an empty cursor while no shown slot is free: on close the server returns
     * a cursor stack to the first free inventory slot, which would then be in the main inventory Wathe hides. Shown
     * slots are the hotbar plus the second row; this mod's {@code PlayerInventory#getEmptySlot} fills that row
     * before hidden 9-26.
     * 仅在没有空的显示栏位时用空光标拿起已穿护甲返回 false：关闭界面时服务器会把光标物品放回第一个空背包格，而那会是
     * Wathe 隐藏的主背包。显示栏位为快捷栏与第二行，本模组的
     * {@code PlayerInventory#getEmptySlot} 会先填第二行，再填隐藏的 9-26。
     */
    public static boolean mayPickUpArmor(int slotId, boolean slotHasStack, boolean cursorEmpty, boolean shownSlotFree) {
        return !isArmorSlotId(slotId) || !slotHasStack || !cursorEmpty || shownSlotFree;
    }

    /**
     * Armor slot id a cursor piece is put back into just before the screen closes, or -1. With no shown slot free,
     * closing would offer the cursor stack to the first free inventory slot, which is in the main inventory Wathe
     * hides; a piece whose own armor slot is empty goes back there instead. With a free shown slot (see
     * {@link #mayPickUpArmor}) vanilla's offer already lands there.
     * 关闭界面前光标上的护甲应放回的护甲槽 id，没有则为 -1。没有空的显示栏位时，关闭界面会把光标物品放进第一个空背包格，
     * 而那会是 Wathe 隐藏的主背包；其自身护甲槽为空的护甲改为放回该槽。有空的显示栏位时（见 {@link #mayPickUpArmor}）
     * 原版的放回本就落在那里。
     */
    public static int cursorReturnArmorSlotId(boolean cursorHasStack, int preferredArmorSlotId,
                                              boolean preferredArmorSlotEmpty, boolean shownSlotFree) {
        return cursorHasStack && !shownSlotFree && isArmorSlotId(preferredArmorSlotId)
                && preferredArmorSlotEmpty ? preferredArmorSlotId : -1;
    }

    /**
     * Handler armor slot id for an entity slot id (vanilla {@code 8 - EquipmentSlot.getEntitySlotId()}: feet 0 → 8,
     * head 3 → 5), or -1 when it is not a humanoid armor slot.
     * 实体槽位编号对应的护甲槽 id（原版 {@code 8 - getEntitySlotId()}），不是人形护甲槽时为 -1。
     */
    public static int armorSlotIdForEntitySlot(boolean humanoidArmor, int entitySlotId) {
        if (!humanoidArmor || entitySlotId < 0 || entitySlotId >= ARMOR_SLOT_COUNT) {
            return -1;
        }
        return FIRST_ARMOR_SLOT_ID + ARMOR_SLOT_COUNT - 1 - entitySlotId;
    }

    // ---- Headset cell (BEAR WP4, E1) ----

    /** Handler index of the headset slot ({@code HeadsetSlots.HANDLER_SLOT_ID}). / 耳机栏位的界面下标。 */
    public static final int HEADSET_SLOT_ID = HeadsetSlots.HANDLER_SLOT_ID;

    public static boolean isHeadsetSlotId(int slotId) {
        return slotId == HEADSET_SLOT_ID;
    }

    /**
     * Shift-click plan for the headset cell, as one vanilla {@code SWAP} (the server applies {@code canInsert}): an
     * accepted hotbar item goes into the empty headset slot; the worn item goes to the first empty hotbar slot.
     * Everything else returns null.
     * 耳机格的 Shift 点击规划，作为一次原版 {@code SWAP}（服务器执行 {@code canInsert}）：可接受的快捷栏物品放入空耳机栏位；
     * 已戴的物品移到第一个空快捷栏格。其余情况返回 null。
     */
    public static @Nullable Swap planHeadsetShiftClick(int clickedSlotId, boolean clickedHasStack,
                                                       boolean clickedAccepted, boolean headsetEmpty,
                                                       int firstEmptyHotbarButton) {
        if (!clickedHasStack) {
            return null;
        }
        if (isHotbarSlotId(clickedSlotId)) {
            return clickedAccepted && headsetEmpty ? new Swap(HEADSET_SLOT_ID, clickedSlotId - HOTBAR_START) : null;
        }
        if (isHeadsetSlotId(clickedSlotId)) {
            return firstEmptyHotbarButton >= 0 && firstEmptyHotbarButton < HOTBAR_END - HOTBAR_START
                    ? new Swap(HEADSET_SLOT_ID, firstEmptyHotbarButton)
                    : null;
        }
        return null;
    }

    /**
     * The armor pick-up rule ({@link #mayPickUpArmor}) for the headset slot: its item leaves on an empty cursor only
     * while a shown slot is free. / 耳机栏位的拾取规则（同 {@link #mayPickUpArmor}）：仅在有空的显示栏位时才能用空光标取下。
     */
    public static boolean mayPickUpHeadset(int slotId, boolean slotHasStack, boolean cursorEmpty,
                                           boolean shownSlotFree) {
        return !isHeadsetSlotId(slotId) || !slotHasStack || !cursorEmpty || shownSlotFree;
    }

    /**
     * The headset slot id an accepted cursor item is put back into before the screen closes (no shown slot free, the
     * headset slot empty), or -1. / 关闭界面前光标上可接受的物品应放回的耳机栏位 id（没有空的显示栏位且耳机栏位为空），否则 -1。
     */
    public static int cursorReturnHeadsetSlotId(boolean cursorAccepted, boolean headsetEmpty, boolean shownSlotFree) {
        return cursorAccepted && headsetEmpty && !shownSlotFree ? HEADSET_SLOT_ID : -1;
    }
}
