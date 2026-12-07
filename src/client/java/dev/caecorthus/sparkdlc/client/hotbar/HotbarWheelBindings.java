package dev.caecorthus.sparkdlc.client.hotbar;

import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig;
import java.util.Arrays;

/**
 * The player's choice of which hotbar slot each wheel position picks ({@code hotbarWheelSlots} in
 * {@code config/sparkdlc.json}, 0-based slots, -1 for empty), plain array work with no rendering or input. A position
 * is a place on the editing wheel, clockwise from twelve o'clock; the wheel in play shows only the positions that pick
 * a slot, in the same order, so emptying a position leaves fewer, larger segments.
 * 玩家为轮盘每个位置选的快捷栏槽位（config/sparkdlc.json 中的 hotbarWheelSlots，槽位从 0 起，空为 -1），只做数组运算，
 * 不涉及绘制与输入。位置是编辑界面轮盘上自 12 点起顺时针的一格；游戏中的轮盘只按同样顺序显示选了槽位的位置，因此清空一个
 * 位置后，剩下的格更少、更大。
 */
public final class HotbarWheelBindings {
    /** A position that picks nothing. 不选任何槽位的位置。 */
    public static final int EMPTY = SparkDlcClientConfig.HOTBAR_WHEEL_EMPTY;

    private HotbarWheelBindings() {
    }

    /**
     * {@code slots} with {@code position} set to {@code slot} (or {@link #EMPTY}). A slot already at another position
     * swaps with it, so no slot is on the wheel twice. The argument is left alone.
     * 把 position 设为 slot（或 EMPTY）后的新数组。该槽位已在其他位置时两者互换，因此任何槽位都不会在轮盘上出现两次。不修改参数。
     */
    public static int[] bind(int[] slots, int position, int slot) {
        int[] result = slots.clone();
        if (position < 0 || position >= result.length) {
            return result;
        }
        int previous = result[position];
        if (slot != EMPTY) {
            for (int other = 0; other < result.length; other++) {
                if (other != position && result[other] == slot) {
                    result[other] = previous;
                }
            }
        }
        result[position] = slot;
        return result;
    }

    /**
     * The wheel in play: the slots the positions pick, in position order, empty positions and slots at or past
     * {@code slotCount} left out.
     * 游戏中的轮盘：各位置所选槽位按位置顺序排列，去掉空位置以及不小于 slotCount 的槽位。
     */
    public static int[] visible(int[] slots, int slotCount) {
        return Arrays.stream(slots).filter(slot -> slot >= 0 && slot < slotCount).toArray();
    }

    /** The position of {@code slot} on {@code segments}, or -1. 槽位在数组中的下标，没有时为 -1。 */
    public static int indexOf(int[] segments, int slot) {
        for (int i = 0; i < segments.length; i++) {
            if (segments[i] == slot) {
                return i;
            }
        }
        return -1;
    }

    public static boolean isDefault(int[] slots) {
        return Arrays.equals(slots, SparkDlcClientConfig.defaultHotbarWheelSlots());
    }
}
