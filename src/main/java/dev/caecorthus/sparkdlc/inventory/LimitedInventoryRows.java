package dev.caecorthus.sparkdlc.inventory;

import java.util.function.IntPredicate;

/**
 * Slot rules of the two-row limited inventory shown during a Wathe round: the hotbar (0-8) plus vanilla's bottom main
 * row (27-35), which vanilla already draws directly above the hotbar. Main 9-26 stay hidden; role features park
 * role items there (filling upward from 9), so they are deliberately not exposed.
 * Wathe 对局中两行受限物品栏的槽位规则：快捷栏（0-8）加原版紧贴快捷栏上方的主背包底行（27-35）。
 * 主背包 9-26 保持隐藏；各职业功能会把职业物品从 9 往后藏在这里，因此刻意不暴露。
 */
public final class LimitedInventoryRows {
    public static final int ROW_SIZE = 9;
    /** First main slot of the second row (vanilla's bottom main row). / 第二行的第一个主背包栏位（原版主背包最下一行）。 */
    public static final int SECOND_ROW_START = 27;
    /** Exclusive end of the second row. / 第二行的结束下标（不含）。 */
    public static final int SECOND_ROW_END = SECOND_ROW_START + ROW_SIZE;
    public static final int MAIN_SIZE = 36;

    private static final int[] EMPTY_SLOT_ORDER = emptySlotOrder();

    private LimitedInventoryRows() {
    }

    public static boolean isSecondRowIndex(int index) {
        return index >= SECOND_ROW_START && index < SECOND_ROW_START + ROW_SIZE;
    }

    /**
     * Visible slots first (hotbar, then second row), then hidden 9-26, so overflow keeps vanilla capacity instead of
     * being lost or dropped; {@code -1} when full. A non-vanilla main size falls back to vanilla's ascending scan.
     * 先可见槽位（快捷栏、第二行），再隐藏的 9-26，溢出时保持原版容量而不是丢失或掉落；满时返回 {@code -1}。
     * 主背包尺寸非原版时退回原版升序扫描。
     */
    public static int firstEmptySlot(int mainSize, IntPredicate isEmpty) {
        if (mainSize != MAIN_SIZE) {
            for (int index = 0; index < mainSize; index++) {
                if (isEmpty.test(index)) {
                    return index;
                }
            }
            return -1;
        }
        for (int index : EMPTY_SLOT_ORDER) {
            if (isEmpty.test(index)) {
                return index;
            }
        }
        return -1;
    }

    /**
     * Whether a shop purchase is refused: the buyer is in the limited inventory and holds a stack on the cursor. That
     * stack has no slot of its own while it is held; a purchase that fills the last shown slot would send it to the
     * hidden slots 9-26 when the screen closes ({@link LimitedInventoryShopGuard}).
     * 是否拒绝一次商店购买：买家处于受限物品栏中，且光标上拿着物品堆。被拿着的物品堆没有属于自己的栏位；若购买占满最后一个显示
     * 栏位，关闭界面时它就会被送进隐藏的 9-26（{@link LimitedInventoryShopGuard}）。
     */
    public static boolean refusesPurchase(boolean limitedInventory, boolean cursorHoldsStack) {
        return limitedInventory && cursorHoldsStack;
    }

    /** First empty second-row slot, or {@code -1}. / 第二行第一个空槽位；没有则返回 {@code -1}。 */
    public static int firstEmptySecondRowSlot(IntPredicate isEmpty) {
        for (int index = SECOND_ROW_START; index < SECOND_ROW_START + ROW_SIZE; index++) {
            if (isEmpty.test(index)) {
                return index;
            }
        }
        return -1;
    }

    private static int[] emptySlotOrder() {
        int[] order = new int[MAIN_SIZE];
        int next = 0;
        for (int index = 0; index < ROW_SIZE; index++) {
            order[next++] = index;
        }
        for (int index = SECOND_ROW_START; index < SECOND_ROW_START + ROW_SIZE; index++) {
            order[next++] = index;
        }
        for (int index = ROW_SIZE; index < SECOND_ROW_START; index++) {
            order[next++] = index;
        }
        return order;
    }
}
