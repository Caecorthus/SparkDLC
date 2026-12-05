package dev.caecorthus.sparkdlc.client.compat.tacz;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which physical keys a TACZ Refabricated key binding shares with another key binding, and what follows from it.
 *
 * <p>Vanilla keeps one key binding per physical key ({@code KeyBinding.KEY_TO_BINDINGS}): of several bindings on one
 * key only the last one put into that map is pressed and clicked. TACZ comes from (Neo)Forge, where every binding on
 * a key is, and its Fabric port binds shoot to the left button, aim to the right button, crawl to C, both reload and
 * unload to R and its config screen to T without changing that rule. So with the port installed either the vanilla
 * attack key or TACZ's shoot key was dead (the same for use and aim, whichever lost the map), and so on for every
 * shared key. The port's README asks players to add a key-conflict mod; SparkDLC closes the gap for the keys TACZ is
 * on, and for nothing else:</p>
 *
 * <ul>
 * <li>{@link #sharers(InputUtil.Key)} names every binding on a key that at least one TACZ binding is bound to and at
 * least one other binding too; {@code TaczSharedKeyBindingMixin} presses and clicks them all. A key no TACZ binding is
 * on keeps the vanilla rule, so two bindings of other mods on one key still resolve as before.</li>
 * <li>{@link #needsModifier(KeyBinding)}: TACZ's unload and config keys are Alt+R and Alt+T upstream; Fabric has no
 * key modifiers and the port dropped them, which made a plain R unload the magazine (its dispatcher asks unload first
 * and stops there) and a plain T open the config screen. While such a binding shares its key, it takes Alt again.
 * A player who gives it a key of its own gets that key without Alt.</li>
 * </ul>
 *
 * TACZ Refabricated 的按键与其他按键绑定共用了哪些物理按键，以及由此带来的处理。
 *
 * <p>原版每个物理按键只保留一个按键绑定（{@code KeyBinding.KEY_TO_BINDINGS}）：同一按键上的多个绑定，只有最后放进该表的那个
 * 会被按下、被点击。TACZ 来自 (Neo)Forge，那里同一按键上的每个绑定都会生效；它的 Fabric 移植版把射击绑在左键、瞄准绑在右键、
 * 趴下绑在 C、换弹和卸弹都绑在 R、配置界面绑在 T，却没有改变这条规则。于是装上移植版后，原版攻击键和 TACZ 射击键必有一个失效
 * （使用键与瞄准键同理，谁没进表谁失效），其余共用按键也一样。移植版的 README 让玩家另装按键冲突模组；SparkDLC 只为 TACZ
 * 所在的按键补上这个缺口，别的一概不动：</p>
 *
 * <ul>
 * <li>{@link #sharers(InputUtil.Key)} 给出某个按键上的全部绑定——前提是至少有一个 TACZ 绑定和至少一个其他绑定都绑在它上面；
 * {@code TaczSharedKeyBindingMixin} 让它们全部被按下、被点击。没有 TACZ 绑定的按键仍按原版规则处理，因此其他模组的两个绑定
 * 共用一个按键时，结果与以前相同。</li>
 * <li>{@link #needsModifier(KeyBinding)}：TACZ 的卸弹键和配置键在上游是 Alt+R 与 Alt+T；Fabric 没有组合键，移植版把修饰键
 * 去掉了，结果单按 R 变成卸弹（它的分发器先问卸弹并就此停止），单按 T 会打开配置界面。这类绑定与别的绑定共用按键时，重新需要
 * 按住 Alt。玩家给它单独分配一个按键后，该按键不需要 Alt。</li>
 * </ul>
 */
public final class TaczSharedKeys {
    /** Category of every TACZ key binding; how a binding is known to be TACZ's. / TACZ 全部按键绑定的分类，据此识别 TACZ 的绑定。 */
    static final String CATEGORY = "key.category.tacz";
    /** Alt+R upstream. / 上游为 Alt+R。 */
    static final String UNLOAD_KEY = "key.tacz.unload.desc";
    /** Alt+T upstream. / 上游为 Alt+T。 */
    static final String OPEN_CONFIG_KEY = "key.tacz.open_config.desc";

    private static Map<InputUtil.Key, KeyBinding[]> groups = Map.of();
    private static KeyBinding[] groupedFrom;
    private static boolean stale = true;

    private TaczSharedKeys() {
    }

    /**
     * A key was rebound or the key table was rebuilt: the groups are worked out again when next asked for.
     * 有按键被改绑，或按键表被重建：下次查询时重新计算分组。
     */
    public static void markStale() {
        stale = true;
    }

    /**
     * Every key binding bound to {@code key}, or {@code null} unless a TACZ binding and at least one other binding
     * share it. The array is shared: callers must not change it.
     * 绑定在 {@code key} 上的全部按键绑定；除非有 TACZ 绑定与至少一个其他绑定共用该按键，否则返回 {@code null}。数组为共享对象，
     * 调用方不得修改。
     */
    public static KeyBinding[] sharers(InputUtil.Key key) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.options == null) {
            return null;
        }
        KeyBinding[] all = client.options.allKeys;
        // Fabric API swaps the array for a longer one when it adds the bindings of mods.
        // Fabric API 加入模组的按键绑定时，会把该数组换成更长的新数组。
        if (stale || all != groupedFrom) {
            groups = group(all);
            groupedFrom = all;
            stale = false;
        }
        return groups.get(key);
    }

    /**
     * Whether {@code binding} is TACZ's unload or config key and shares its key with another binding, so that it takes
     * Alt as it does upstream.
     * {@code binding} 是否为 TACZ 的卸弹键或配置键，且与别的绑定共用按键——此时与上游一样需要按住 Alt。
     */
    public static boolean needsModifier(KeyBinding binding) {
        String id = binding.getTranslationKey();
        if (!UNLOAD_KEY.equals(id) && !OPEN_CONFIG_KEY.equals(id)) {
            return false;
        }
        return sharers(KeyBindingHelper.getBoundKeyOf(binding)) != null;
    }

    /**
     * Whether TACZ may run the press action of {@code binding} for the key press being handled. Two rules:
     * the binding must read as held, which is how every key lock of Wathe and of this mod (a stun, a remote view,
     * Wathe's suppressed keys) reaches TACZ's own press dispatch, which never asks {@code wasPressed}; and
     * {@link #needsModifier(KeyBinding)} bindings take Alt.
     * TACZ 是否可以为当前处理的这次按键执行 {@code binding} 的按下动作。两条规则：该绑定必须读作“按住”，Wathe 与本模组的各种
     * 按键锁（定身、远程视角、Wathe 压制的按键）正是借此作用到 TACZ 自己的按下分发上——它从不询问 {@code wasPressed}；
     * 另外 {@link #needsModifier(KeyBinding)} 的绑定需要按住 Alt。
     */
    public static boolean allowsPress(KeyBinding binding) {
        if (!binding.isPressed()) {
            return false;
        }
        return !needsModifier(binding) || Screen.hasAltDown();
    }

    private static Map<InputUtil.Key, KeyBinding[]> group(KeyBinding[] all) {
        Map<InputUtil.Key, List<KeyBinding>> byKey = new HashMap<>();
        for (KeyBinding binding : all) {
            InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(binding);
            if (!InputUtil.UNKNOWN_KEY.equals(key)) {
                byKey.computeIfAbsent(key, ignored -> new ArrayList<>(2)).add(binding);
            }
        }
        Map<InputUtil.Key, KeyBinding[]> shared = new HashMap<>();
        byKey.forEach((key, bindings) -> {
            if (bindings.size() > 1 && bindings.stream().anyMatch(TaczSharedKeys::isTacz)) {
                shared.put(key, bindings.toArray(KeyBinding[]::new));
            }
        });
        return shared;
    }

    private static boolean isTacz(KeyBinding binding) {
        return CATEGORY.equals(binding.getCategory());
    }
}
