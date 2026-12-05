package dev.caecorthus.sparkdlc.client.role.neutral.koko.live;

import java.util.HashMap;
import java.util.Map;

/**
 * Pure tracker of the minigame keys held on Koko's live screen: physical key code to {@code KokoLiveInput} bit. Two
 * keys may share a bit (W and the up arrow), so the held mask is the union of the held keys and releasing one of them
 * keeps the bit. A key already held (GLFW key repeat) is not a new press. No Minecraft types.
 * 可可直播界面上按住的小游戏按键的纯跟踪器：物理键码到 {@code KokoLiveInput} 位。两个键可能对应同一位（W 与上方向键），因此
 * 按住掩码是所有按住键的并集，松开其中一个仍保留该位。已按住的键（GLFW 按键重复）不算新的按下。不含 Minecraft 类型。
 */
final class KokoLiveHeldKeys {
    private final Map<Integer, Integer> held = new HashMap<>();

    /** The held {@code KokoLiveInput} mask. / 按住的 KokoLiveInput 掩码。 */
    int mask() {
        int mask = 0;
        for (int bit : held.values()) {
            mask |= bit;
        }
        return mask;
    }

    /** True for a new press (send it), false for a key repeat. / 新的按下返回 true（需发送），按键重复返回 false。 */
    boolean press(int keyCode, int bit) {
        return held.putIfAbsent(keyCode, bit) == null;
    }

    /** True when the held mask changed. / 按住掩码变化时返回 true。 */
    boolean release(int keyCode) {
        int before = mask();
        return held.remove(keyCode) != null && mask() != before;
    }

    /** Releases everything; true when anything was held. / 全部松开；此前有按住的键时返回 true。 */
    boolean releaseAll() {
        boolean any = !held.isEmpty();
        held.clear();
        return any;
    }
}
