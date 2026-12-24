package dev.caecorthus.sparkdlc.round.start;

import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;

import java.util.function.IntPredicate;

/**
 * Pure rules for the round-start empty hand ({@link RoundStartHandGuard}).
 * 开局空手（{@link RoundStartHandGuard}）的纯规则。
 */
public final class RoundStartHandRules {
    /**
     * The hotbar slot Wathe's client selects when it sees the round start (WatheClient START_WORLD_TICK sets
     * {@code selectedSlot = 8}). Starting gear fills the hotbar from slot 0 and can reach this slot too.
     * Wathe 客户端看到开局时选中的快捷栏位（WatheClient 的 START_WORLD_TICK 写入 {@code selectedSlot = 8}）；
     * 开局物品从 0 号栏开始填充，也可能填到这一格。
     */
    public static final int HIDDEN_SLOT = 8;
    /**
     * How long after the round start a stack that lands in the selected hidden slot is moved out. Same length as
     * Wathe's fade-out after the start, so the guard ends before anyone can see the train.
     * 开局后多长时间内，落入被选中的隐藏栏位的物品会被移走。与 Wathe 开局后的淡出时长相同，因此在任何人看得见车厢之前结束。
     */
    public static final int GUARD_TICKS = 40;
    public static final int NO_SLOT = -1;

    private RoundStartHandRules() {
    }

    /**
     * First free hotbar slot, then the visible second row. When both are full the stack stays in hand, never hidden.
     * 先找快捷栏空位，再找可见第二行。两行全满时保留手中物品，不能塞进隐藏栏位。
     */
    public static int destinationSlot(IntPredicate emptySlot) {
        for (int slot = 0; slot < HIDDEN_SLOT; slot++) {
            if (emptySlot.test(slot)) {
                return slot;
            }
        }
        return LimitedInventoryRows.firstEmptySecondRowSlot(emptySlot);
    }
}
