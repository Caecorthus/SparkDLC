package dev.caecorthus.sparkdlc.client.inventory.armor;

import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import org.jetbrains.annotations.Nullable;

/**
 * Slot ids and shift-click / pick-up planning for the four armor slots and the headset slot on Wathe's
 * {@code LimitedInventoryScreen} (D10, BEAR WP4). Slots are the real {@code PlayerScreenHandler} armor slots 5..8 and
 * the headset slot 46; only their on-screen position is ours, and that belongs to the 装备 panel of
 * {@code InventoryScreenLayout} (the former Wathe-bitmap 2x2 block and the separate headset cell, whose geometry lived
 * here, were replaced by it).
 * Wathe {@code LimitedInventoryScreen} 四个护甲槽与耳机槽（D10、BEAR WP4）的槽位编号与 Shift 点击 / 拾取规划。槽位就是原版
 * {@code PlayerScreenHandler} 的护甲槽 5..8 与 46 号耳机栏位，这里只决定规则；屏幕位置属于 {@code InventoryScreenLayout} 的
 * “装备”面板（此前在此计算几何的 Wathe 贴图 2x2 护甲块与独立耳机格已被它取代）。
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

    private LimitedInventoryArmorLayout() {
    }

    public static boolean isArmorSlotId(int slotId) {
        return slotId >= FIRST_ARMOR_SLOT_ID && slotId < FIRST_ARMOR_SLOT_ID + ARMOR_SLOT_COUNT;
    }

    public static boolean isHotbarSlotId(int slotId) {
        return slotId >= HOTBAR_START && slotId < HOTBAR_END;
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
     * The headset well of the 装备 panel is shown while it holds an item, the cursor or inventory holds an item it
     * accepts, or the shop sells one (the BEAR earplugs, the Blind ComTac). Every other player has no headset well.
     * 装备面板的耳机格在以下情况显示：其中有物品、光标或背包中有其可接受的物品、或商店出售此类物品（BEAR 耳塞、盲人 ComTac）。
     * 其他玩家没有耳机格。
     */
    public static boolean headsetShown(boolean occupied, boolean cursorAccepted, boolean ownsAccepted,
                                       boolean shopSellsAccepted) {
        return occupied || cursorAccepted || ownsAccepted || shopSellsAccepted;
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
