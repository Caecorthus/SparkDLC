package dev.caecorthus.sparkdlc.round.start;

import java.util.function.IntPredicate;

/**
 * Pure rules for the round-start empty hand ({@link RoundStartHandGuard}).
 * 开局空手（{@link RoundStartHandGuard}）的纯规则。
 */
public final class RoundStartHandRules {
    /**
     * The hotbar slot Wathe's client selects when it sees the round start (WatheClient START_WORLD_TICK sets
     * {@code selectedSlot = 8}); round-start items fill the hotbar from slot 0, so it is the empty one.
     * Wathe 客户端看到开局时选中的快捷栏位（WatheClient 的 START_WORLD_TICK 写入 {@code selectedSlot = 8}）；
     * 开局物品从 0 号栏开始填充，因此它是空的那一格。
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
     * Where a stack found in the selected hidden slot goes: the leftmost empty hotbar slot other than the hidden one,
     * or {@link #NO_SLOT} when the rest of the hotbar is full (the stack then stays; nothing is dropped or destroyed).
     * 在被选中的隐藏栏位里发现的物品去往何处：隐藏栏位以外最左侧的空快捷栏位；其余快捷栏都满时为 {@link #NO_SLOT}
     * （物品留在原处，不丢出也不销毁）。
     */
    public static int destinationSlot(IntPredicate emptySlot) {
        for (int slot = 0; slot < HIDDEN_SLOT; slot++) {
            if (emptySlot.test(slot)) {
                return slot;
            }
        }
        return NO_SLOT;
    }
}
