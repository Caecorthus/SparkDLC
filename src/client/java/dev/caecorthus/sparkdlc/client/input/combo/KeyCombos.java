package dev.caecorthus.sparkdlc.client.input.combo;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Key combinations: a {@link KeyBinding} may ask for Ctrl, Alt and / or Shift to be held with its key ("Alt + V").
 * Vanilla Fabric has no such thing (Forge and NeoForge do), so this class keeps the modifiers of every binding and
 * {@code KeyBindingComboMixin} applies them to vanilla's own key delivery. It works for every binding in the Controls
 * screen, the mod's or not; a binding without modifiers behaves exactly as in vanilla.
 *
 * <p>Rules, for a key press of {@code K}:</p>
 * <ul>
 * <li>A binding with modifiers (a <em>combination</em>) on {@code K} is <em>active</em> when all its modifiers are
 * held; of several active ones only those with the most modifiers count (Ctrl + Alt + K beats Alt + K).</li>
 * <li>When a combination is active, it alone is pressed and clicked: the plain bindings on {@code K} get nothing, so
 * Alt + R does not also reload. Otherwise the plain bindings get the press as in vanilla, whatever modifier is held
 * (Shift + W still walks).</li>
 * <li>A held combination is released when {@code K} or one of its modifiers is released.</li>
 * <li>Whoever got the press of {@code K} keeps the key until it comes up: the repeats the keyboard sends while it is
 * held never reach the other side, so letting go of Alt before R does not start a reload, and pressing Alt while R is
 * held does not unload.</li>
 * <li>{@code matchesKey} / {@code matchesMouse} (keys read inside a screen) follow the same rule
 * ({@link #receives}); a combination's name is shown with its modifiers ("Alt + R"); two bindings are equal
 * ({@code KeyBinding.equals}: the conflict mark of the Controls screen, and the rules of Wathe and of the mod that
 * extend a key lock to every binding on the locked key) only when key and modifiers are both the same.</li>
 * </ul>
 *
 * <p>Vanilla's key table holds one binding per key. {@link #rebuild} keeps combinations out of it, so vanilla's own
 * delivery only ever reaches plain bindings and the mixin delivers the combinations.</p>
 *
 * <p>Which modifiers are held is followed from the key events themselves ({@link #onRawKey}, fed by
 * {@code KeyboardComboModifierMixin} before any screen sees the event), not asked from GLFW: it is the same input the
 * bindings are driven by, GLFW releases every key when the window loses focus, and a scripted check can press Alt.</p>
 *
 * <p>A binding's modifiers follow its key: binding it to its default key gives the default modifiers (none, unless
 * {@link #registerDefault} named some), binding it to another key gives none, and the capture screen then sets the
 * ones the player held. So vanilla's "Reset" buttons restore a default combination, and chosen modifiers never move
 * to another key by themselves ({@code KeyComboStore} keeps them together with the key they were chosen for).</p>
 *
 * 组合键：一个 {@link KeyBinding} 可以要求在按键的同时按住 Ctrl、Alt 和 / 或 Shift（“Alt + V”）。原版 Fabric 没有这个概念
 * （Forge 与 NeoForge 有），因此本类记录每个绑定的修饰键，由 {@code KeyBindingComboMixin} 把它们作用到原版自己的按键分发上。
 * 它对“按键设置”界面里的每个绑定都有效，不论是否属于本模组；没有修饰键的绑定与原版行为完全一致。
 *
 * <p>按下按键 {@code K} 时的规则：</p>
 * <ul>
 * <li>{@code K} 上带修饰键的绑定（<em>组合键</em>）在其全部修饰键都被按住时<em>生效</em>；若有多个同时生效，只取修饰键最多的
 * （Ctrl + Alt + K 优先于 Alt + K）。</li>
 * <li>有组合键生效时，只有它被按下、被点击：{@code K} 上的普通绑定什么都收不到，所以 Alt + R 不会同时换弹。否则普通绑定按原版
 * 方式收到这次按下，不管按住了什么修饰键（Shift + W 仍然前进）。</li>
 * <li>松开 {@code K} 或任一修饰键时，按住中的组合键被松开。</li>
 * <li>谁收到了 {@code K} 的这次按下，在它松开之前这个按键就归谁：按住期间键盘发来的连发不会到达另一方，所以先松开 Alt 再松开 R
 * 不会开始换弹，按住 R 时再按 Alt 也不会卸弹。</li>
 * <li>{@code matchesKey} / {@code matchesMouse}（界面内读取按键）遵循同样的规则（{@link #receives}）；组合键的显示名称带上
 * 修饰键（“Alt + R”）；两个绑定只有在按键与修饰键都相同时才相等（{@code KeyBinding.equals}：“按键设置”界面的冲突标记，以及
 * Wathe 与本模组中把按键锁扩展到被锁按键上所有绑定的规则）。</li>
 * </ul>
 *
 * <p>原版的按键表每个按键只放一个绑定。{@link #rebuild} 不让组合键留在表里，因此原版自己的分发只会到达普通绑定，组合键由 mixin
 * 分发。</p>
 *
 * <p>哪些修饰键被按住，是从按键事件本身记录的（{@link #onRawKey}，由 {@code KeyboardComboModifierMixin} 在任何界面看到事件之前
 * 送入），而不是向 GLFW 查询：它与驱动绑定的是同一份输入，窗口失去焦点时 GLFW 会松开所有按键，脚本化的检查也能“按下”Alt。</p>
 *
 * <p>绑定的修饰键跟随它的按键：绑到默认按键时取默认修饰键（没有，除非 {@link #registerDefault} 指定过），绑到别的按键时没有
 * 修饰键，随后由捕获界面设置玩家按住的那些。因此原版的“重置”按钮能恢复默认组合键，所选的修饰键也不会自己跑到别的按键上
 * （{@code KeyComboStore} 把它们与选择时所在的按键一起保存）。</p>
 */
public final class KeyCombos {
    public static final int CTRL = 1;
    public static final int ALT = 1 << 1;
    public static final int SHIFT = 1 << 2;
    private static final int ALL = CTRL | ALT | SHIFT;

    private static final String CTRL_NAME = "key.sparkdlc.modifier.ctrl";
    private static final String ALT_NAME = "key.sparkdlc.modifier.alt";
    private static final String SHIFT_NAME = "key.sparkdlc.modifier.shift";
    private static final String JOINER = " + ";
    private static final KeyBinding[] NONE = new KeyBinding[0];

    /** Default modifiers by translation key. / 按翻译键记录的默认修饰键。 */
    private static final Map<String, Integer> DEFAULTS = new HashMap<>();
    /** Modifiers of every binding whose key was set at least once. / 每个至少设置过一次按键的绑定的修饰键。 */
    private static final Map<KeyBinding, Integer> CHOSEN = new IdentityHashMap<>();

    // HashMaps, as vanilla's key table: a lookup with a null key answers null. / 与原版按键表一样用 HashMap：以 null 查询得到 null。
    private static Map<InputUtil.Key, KeyBinding[]> combosByKey = new HashMap<>();
    /** Keys that are down, and whether their press went to a combination. / 按下中的按键，以及它的按下是否交给了组合键。 */
    private static final Map<InputUtil.Key, Boolean> OWNERS = new HashMap<>();
    private static boolean stale = true;
    /** Bit {@code key - GLFW_KEY_LEFT_SHIFT} for each held modifier key. / 每个按住的修饰键占一位。 */
    private static int heldKeys;

    private KeyCombos() {
    }

    // ---- modifiers of a binding / 绑定的修饰键 ----

    /**
     * Makes {@code modifiers} the default of the binding with that translation key, for as long as it is on its
     * default key. For a binding of another mod that has a combination upstream. Call it while the client
     * initializes: the options file is read after that, and a binding's modifiers are settled when its key is read.
     * 把 {@code modifiers} 设为该翻译键对应绑定的默认修饰键（仅当它处于默认按键时）。用于其他模组中上游本就是组合键的绑定。
     * 须在客户端初始化期间调用：选项文件在此之后读取，而绑定的修饰键在读入它的按键时就确定了。
     */
    public static void registerDefault(String translationKey, int modifiers) {
        DEFAULTS.put(translationKey, modifiers & ALL);
        stale = true;
    }

    public static int defaultOf(KeyBinding binding) {
        return DEFAULTS.getOrDefault(binding.getTranslationKey(), 0);
    }

    /** The modifiers {@code binding} takes, 0 for a plain binding. / {@code binding} 需要的修饰键，普通绑定为 0。 */
    public static int modifiersOf(KeyBinding binding) {
        Integer chosen = CHOSEN.get(binding);
        // Never bound since it was made: still on its default key. / 创建后从未绑定过：仍在默认按键上。
        return chosen != null ? chosen : defaultOf(binding);
    }

    public static boolean isCombo(KeyBinding binding) {
        return modifiersOf(binding) != 0;
    }

    /**
     * What a binding gets from its key alone: its default modifiers on its default key, none elsewhere.
     * 绑定仅凭按键得到的修饰键：在默认按键上为默认修饰键，其他按键上没有。
     */
    public static int impliedBy(KeyBinding binding, InputUtil.Key key) {
        return key.equals(binding.getDefaultKey()) ? defaultOf(binding) : 0;
    }

    /** {@code KeyBinding.setBoundKey} ran. / {@code KeyBinding.setBoundKey} 已执行。 */
    public static void onRebound(KeyBinding binding, InputUtil.Key key) {
        CHOSEN.put(binding, impliedBy(binding, key));
        stale = true;
    }

    /**
     * Sets the modifiers of {@code binding} for the key it is on now. The key table is brought up to date at the next
     * key event; call {@code KeyBinding.updateKeysByCode()} to have it at once.
     * 为 {@code binding} 当前所在的按键设置修饰键。按键表在下一次按键事件时更新；需要立即生效时调用
     * {@code KeyBinding.updateKeysByCode()}。
     */
    public static void set(KeyBinding binding, int modifiers) {
        CHOSEN.put(binding, modifiers & ALL);
        stale = true;
    }

    // ---- held modifiers / 按住的修饰键 ----

    /** CTRL, ALT or SHIFT for a modifier key of either side, else 0. / 左右任一侧的修饰键返回对应常量，否则为 0。 */
    public static int modifierOfKey(int glfwKey) {
        return switch (glfwKey) {
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> CTRL;
            case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> ALT;
            case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> SHIFT;
            default -> 0;
        };
    }

    /** The modifiers held now. / 当前按住的修饰键。 */
    public static int held() {
        int held = 0;
        if ((heldKeys & (bit(GLFW.GLFW_KEY_LEFT_CONTROL) | bit(GLFW.GLFW_KEY_RIGHT_CONTROL))) != 0) {
            held |= CTRL;
        }
        if ((heldKeys & (bit(GLFW.GLFW_KEY_LEFT_ALT) | bit(GLFW.GLFW_KEY_RIGHT_ALT))) != 0) {
            held |= ALT;
        }
        if ((heldKeys & (bit(GLFW.GLFW_KEY_LEFT_SHIFT) | bit(GLFW.GLFW_KEY_RIGHT_SHIFT))) != 0) {
            held |= SHIFT;
        }
        return held;
    }

    /** True for a plain binding, and for a combination whose modifiers are all held. / 普通绑定为真；组合键在修饰键全部按住时为真。 */
    public static boolean heldFor(KeyBinding binding) {
        return (modifiersOf(binding) & ~held()) == 0;
    }

    /**
     * A key event of the game window, before anything handled it. Follows the modifier keys and, when the last key of
     * a modifier comes up, releases the combinations that need it.
     * 游戏窗口的一次按键事件，在任何处理之前。记录修饰键状态；某个修饰键的最后一个按键松开时，松开需要它的组合键。
     */
    public static void onRawKey(int glfwKey, int action) {
        int modifier = modifierOfKey(glfwKey);
        if (modifier == 0 || action == GLFW.GLFW_REPEAT) {
            return;
        }
        if (action == GLFW.GLFW_PRESS) {
            heldKeys |= bit(glfwKey);
            return;
        }
        heldKeys &= ~bit(glfwKey);
        if ((held() & modifier) == 0) {
            releaseUnheld();
        }
    }

    /** Releases every combination whose modifiers are not all held. / 松开修饰键没有全部按住的所有组合键。 */
    private static void releaseUnheld() {
        for (KeyBinding[] combos : combosByKey.values()) {
            for (KeyBinding combo : combos) {
                if (!heldFor(combo)) {
                    combo.setPressed(false);
                }
            }
        }
    }

    // ---- delivery / 分发 ----

    /**
     * The combinations on {@code key}, or {@code null}. The array is shared: callers must not change it.
     * {@code key} 上的组合键，没有则为 {@code null}。数组为共享对象，调用方不得修改。
     */
    public static KeyBinding[] combosOn(InputUtil.Key key) {
        refresh();
        return combosByKey.get(key);
    }

    /**
     * The combinations a press of {@code key} goes to now (see the class comment), or {@code null} when it goes to
     * the plain bindings.
     * 此刻按下 {@code key} 应交给的组合键（见类注释）；应交给普通绑定时为 {@code null}。
     */
    public static KeyBinding[] activeOn(InputUtil.Key key) {
        KeyBinding[] combos = combosOn(key);
        if (combos == null) {
            return null;
        }
        int held = held();
        int most = 0;
        int count = 0;
        for (KeyBinding combo : combos) {
            int modifiers = modifiersOf(combo);
            if ((modifiers & ~held) != 0) {
                continue;
            }
            int size = Integer.bitCount(modifiers);
            if (size > most) {
                most = size;
                count = 1;
            } else if (size == most) {
                count++;
            }
        }
        if (count == 0) {
            return null;
        }
        KeyBinding[] active = new KeyBinding[count];
        int next = 0;
        for (KeyBinding combo : combos) {
            int modifiers = modifiersOf(combo);
            if ((modifiers & ~held) == 0 && Integer.bitCount(modifiers) == most) {
                active[next++] = combo;
            }
        }
        return active;
    }

    /**
     * Whether a press of its key would reach {@code binding} now: a combination when it is among the active ones, a
     * plain binding when no combination on its key is active. Always true for a plain binding on a key without
     * combinations.
     * 此刻按下其按键是否会到达 {@code binding}：组合键须在生效者之列；普通绑定须所在按键上没有生效的组合键。所在按键上没有
     * 组合键的普通绑定恒为真。
     */
    public static boolean receives(KeyBinding binding) {
        KeyBinding[] active = activeOn(boundKeyOf(binding));
        if (active == null) {
            return !isCombo(binding);
        }
        for (KeyBinding combo : active) {
            if (combo == binding) {
                return true;
            }
        }
        return false;
    }

    /**
     * A press event of {@code key} (the first one or a repeat): the combinations it goes to, an empty array when it
     * goes to nobody (the key's first press went to a combination that is no longer active), or {@code null} when
     * vanilla delivers it to the plain binding. The side that got the first press owns the key until
     * {@link #keyReleased}.
     * {@code key} 的一次按下事件（首次按下或连发）：返回应交给的组合键；谁都不给时返回空数组（首次按下交给了组合键，而它已不再
     * 生效）；由原版交给普通绑定时返回 {@code null}。得到首次按下的一方在 {@link #keyReleased} 之前拥有该按键。
     */
    public static KeyBinding[] pressTargets(InputUtil.Key key) {
        KeyBinding[] active = activeOn(key);
        Boolean ownedByCombo = OWNERS.get(key);
        if (ownedByCombo == null) {
            if (active == null && combosByKey.isEmpty()) {
                // Nobody has a combination: nothing to remember. / 没有任何组合键：无需记录。
                return null;
            }
            ownedByCombo = active != null;
            OWNERS.put(key, ownedByCombo);
        }
        if (!ownedByCombo) {
            return null;
        }
        return active != null ? active : NONE;
    }

    /** {@code key} came up: it has no owner any more. Returns its combinations, or {@code null}. / {@code key} 已松开：不再有归属。返回其上的组合键，没有则为 {@code null}。 */
    public static KeyBinding[] keyReleased(InputUtil.Key key) {
        OWNERS.remove(key);
        return combosOn(key);
    }

    /**
     * Every binding was released at once ({@code KeyBinding.unpressAll}, when a screen opens): the screen may take the
     * release events, so no key keeps an owner.
     * 所有绑定被一次性松开（界面打开时的 {@code KeyBinding.unpressAll}）：松开事件可能被界面吃掉，因此不保留任何按键的归属。
     */
    public static void forgetOwners() {
        OWNERS.clear();
    }

    /**
     * Vanilla rebuilt its key table ({@code KeyBinding.updateKeysByCode}): group the combinations by key again and
     * take them out of the table, giving each key a combination held to the plain binding vanilla would have put
     * there without it (the last one in {@code all}).
     * 原版重建了按键表（{@code KeyBinding.updateKeysByCode}）：重新按按键给组合键分组，并把它们移出按键表；原本被组合键占据的
     * 按键改放“没有该组合键时原版会放进去的普通绑定”（{@code all} 中的最后一个）。
     */
    public static void rebuild(Collection<KeyBinding> all, Map<InputUtil.Key, KeyBinding> keyTable) {
        stale = false;
        Map<InputUtil.Key, List<KeyBinding>> grouped = new HashMap<>();
        for (KeyBinding binding : all) {
            InputUtil.Key key = boundKeyOf(binding);
            if (isCombo(binding) && !InputUtil.UNKNOWN_KEY.equals(key)) {
                grouped.computeIfAbsent(key, ignored -> new ArrayList<>(1)).add(binding);
            }
        }
        if (grouped.isEmpty()) {
            combosByKey = new HashMap<>();
            return;
        }
        Map<InputUtil.Key, KeyBinding[]> byKey = new HashMap<>();
        grouped.forEach((key, combos) -> byKey.put(key, combos.toArray(KeyBinding[]::new)));
        combosByKey = byKey;

        Set<InputUtil.Key> vacated = new HashSet<>();
        keyTable.entrySet().removeIf(entry -> {
            if (isCombo(entry.getValue())) {
                vacated.add(entry.getKey());
                return true;
            }
            return false;
        });
        if (vacated.isEmpty()) {
            return;
        }
        for (KeyBinding binding : all) {
            if (!isCombo(binding)) {
                InputUtil.Key key = boundKeyOf(binding);
                if (vacated.contains(key)) {
                    keyTable.put(key, binding);
                }
            }
        }
    }

    /**
     * Modifiers changed since the key table was built: have vanilla rebuild it, which comes back to {@link #rebuild}.
     * 自按键表建立以来修饰键有变化：让原版重建它，随后回到 {@link #rebuild}。
     */
    private static void refresh() {
        if (stale) {
            stale = false;
            KeyBinding.updateKeysByCode();
        }
    }

    // ---- names / 名称 ----

    /** {@code keyName} with the modifiers of {@code binding} in front. / 在 {@code keyName} 前加上 {@code binding} 的修饰键。 */
    public static Text label(KeyBinding binding, Text keyName) {
        return label(modifiersOf(binding), keyName);
    }

    /** "Ctrl + Alt + Shift + {@code keyName}", with the modifiers given. / 按给定修饰键拼出 “Ctrl + Alt + Shift + 按键名”。 */
    public static Text label(int modifiers, Text keyName) {
        if ((modifiers & ALL) == 0) {
            return keyName;
        }
        MutableText text = Text.empty();
        if ((modifiers & CTRL) != 0) {
            text.append(Text.translatable(CTRL_NAME)).append(JOINER);
        }
        if ((modifiers & ALT) != 0) {
            text.append(Text.translatable(ALT_NAME)).append(JOINER);
        }
        if ((modifiers & SHIFT) != 0) {
            text.append(Text.translatable(SHIFT_NAME)).append(JOINER);
        }
        return text.append(keyName);
    }

    /** "ctrl+alt", "" for none; the stored form. / 保存用的形式，例如 "ctrl+alt"，没有修饰键时为 ""。 */
    public static String encode(int modifiers) {
        StringBuilder text = new StringBuilder();
        if ((modifiers & CTRL) != 0) {
            text.append("ctrl");
        }
        if ((modifiers & ALT) != 0) {
            text.append(text.isEmpty() ? "" : "+").append("alt");
        }
        if ((modifiers & SHIFT) != 0) {
            text.append(text.isEmpty() ? "" : "+").append("shift");
        }
        return text.toString();
    }

    /** Reverse of {@link #encode}; unknown words are ignored. / {@link #encode} 的逆运算；不认识的词被忽略。 */
    public static int decode(String stored) {
        int modifiers = 0;
        for (String word : stored.toLowerCase(Locale.ROOT).split("\\+")) {
            switch (word.trim()) {
                case "ctrl" -> modifiers |= CTRL;
                case "alt" -> modifiers |= ALT;
                case "shift" -> modifiers |= SHIFT;
                default -> {
                }
            }
        }
        return modifiers;
    }

    private static InputUtil.Key boundKeyOf(KeyBinding binding) {
        return KeyBindingHelper.getBoundKeyOf(binding);
    }

    private static int bit(int glfwKey) {
        return 1 << (glfwKey - GLFW.GLFW_KEY_LEFT_SHIFT);
    }
}
