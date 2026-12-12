package dev.caecorthus.sparkdlc.client.compat.tacz;

import dev.caecorthus.sparkdlc.client.input.combo.KeyCombos;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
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
 * <li>{@link #sharers(InputUtil.Key)} names every plain binding on a key that at least one TACZ binding is bound to
 * and at least one other binding too; {@code TaczSharedKeyBindingMixin} presses and clicks them all. A key no TACZ
 * binding is on keeps the vanilla rule, so two bindings of other mods on one key still resolve as before. Key
 * combinations ({@link KeyCombos}) are not sharers: they are delivered by their own rule, and a press that goes to
 * one never reaches the plain bindings of that key.</li>
 * <li>{@link #registerDefaultCombos()}: TACZ's unload and config keys are Alt+R and Alt+T upstream; Fabric has no
 * key modifiers and the port dropped them, which made a plain R unload the magazine (its dispatcher asks unload first
 * and stops there) and a plain T open the config screen. They get Alt back as their default combination, so the
 * Controls screen shows "Alt + R" / "Alt + T" and a player can change key and modifiers there like any other.</li>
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
 * <li>{@link #sharers(InputUtil.Key)} 给出某个按键上的全部普通绑定——前提是至少有一个 TACZ 绑定和至少一个其他绑定都绑在它上面；
 * {@code TaczSharedKeyBindingMixin} 让它们全部被按下、被点击。没有 TACZ 绑定的按键仍按原版规则处理，因此其他模组的两个绑定
 * 共用一个按键时，结果与以前相同。组合键（{@link KeyCombos}）不算共用者：它们按自己的规则分发，交给组合键的那次按下不会再到达
 * 该按键上的普通绑定。</li>
 * <li>{@link #registerDefaultCombos()}：TACZ 的卸弹键和配置键在上游是 Alt+R 与 Alt+T；Fabric 没有组合键，移植版把修饰键
 * 去掉了，结果单按 R 变成卸弹（它的分发器先问卸弹并就此停止），单按 T 会打开配置界面。这里把 Alt 作为它们的默认组合键还给它们，
 * 于是“按键设置”界面显示“Alt + R”/“Alt + T”，玩家可以像改其他按键一样在那里改按键和修饰键。</li>
 * </ul>
 */
public final class TaczSharedKeys {
    /** Category of every TACZ key binding; how a binding is known to be TACZ's. / TACZ 全部按键绑定的分类，据此识别 TACZ 的绑定。 */
    static final String CATEGORY = "key.category.tacz";
    /** Alt+R upstream. / 上游为 Alt+R。 */
    static final String UNLOAD_KEY = "key.tacz.unload.desc";
    /** Alt+T upstream. / 上游为 Alt+T。 */
    static final String OPEN_CONFIG_KEY = "key.tacz.open_config.desc";
    /** TACZ's interact key (O by default): how a player uses things with a gun in hand. / TACZ 的交互键（默认 O）：持枪时使用物体的方式。 */
    static final String INTERACT_KEY = "key.tacz.interact.desc";

    private static Map<InputUtil.Key, KeyBinding[]> groups = Map.of();
    private static KeyBinding[] groupedFrom;
    private static boolean stale = true;
    private static KeyBinding interactKey;
    private static KeyBinding[] interactKeySoughtIn;

    private TaczSharedKeys() {
    }

    /**
     * TACZ handles these actions with a gun in the main hand and leaves them to vanilla otherwise.
     * Both rows in Controls can share the input. Other bindings on the same key still need a warning.
     * 主手持枪时由 TACZ 处理这两组动作，其他时候交给原版。设置界面中双方都可共用按键，同键的其他绑定仍需提示。
     */
    public static boolean isSharedActionPair(KeyBinding first, KeyBinding second) {
        return matchesVanillaAction(first, second) || matchesVanillaAction(second, first);
    }

    private static boolean matchesVanillaAction(KeyBinding vanilla, KeyBinding tacz) {
        return isTacz(tacz) && switch (tacz.getTranslationKey()) {
            case "key.tacz.shoot.desc" -> "key.attack".equals(vanilla.getTranslationKey());
            case "key.tacz.aim.desc" -> "key.use".equals(vanilla.getTranslationKey());
            default -> false;
        };
    }

    /**
     * A key was rebound or the key table was rebuilt: the groups are worked out again when next asked for.
     * 有按键被改绑，或按键表被重建：下次查询时重新计算分组。
     */
    public static void markStale() {
        stale = true;
    }

    /**
     * Every plain key binding (no key combination) bound to {@code key}, or {@code null} unless a TACZ binding and at
     * least one other binding are among them. The array is shared: callers must not change it.
     * 绑定在 {@code key} 上的全部普通按键绑定（不含组合键）；除非其中有 TACZ 绑定和至少一个其他绑定，否则返回 {@code null}。
     * 数组为共享对象，调用方不得修改。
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
     * Gives TACZ's unload and config keys the Alt they have upstream as their default combination; nothing is
     * registered without TACZ. Called while the client initializes, before the options file is read.
     * 把上游就有的 Alt 作为默认组合键还给 TACZ 的卸弹键和配置键；没有 TACZ 时什么都不注册。在客户端初始化期间、读取选项文件之前
     * 调用。
     */
    public static void registerDefaultCombos() {
        if (!FabricLoader.getInstance().isModLoaded(TaczCrawl.MOD_ID)) {
            return;
        }
        KeyCombos.registerDefault(UNLOAD_KEY, KeyCombos.ALT);
        KeyCombos.registerDefault(OPEN_CONFIG_KEY, KeyCombos.ALT);
    }

    /**
     * Whether TACZ may run the press action of {@code binding} for the key press being handled: the binding must
     * read as held. TACZ's own press dispatch only compares bound keys and never asks {@code wasPressed}, so this is
     * how it comes to obey what decides a binding's state everywhere else: every key lock of Wathe and of this mod
     * (a stun, a remote view, Wathe's suppressed keys) and the key combinations, by which a plain R holds the reload
     * key and Alt+R the unload key, never both.
     * TACZ 是否可以为当前处理的这次按键执行 {@code binding} 的按下动作：该绑定必须读作“按住”。TACZ 自己的按下分发只比较绑定的
     * 按键，从不询问 {@code wasPressed}；借此它才服从其他地方决定绑定状态的一切：Wathe 与本模组的各种按键锁（定身、远程视角、
     * Wathe 压制的按键），以及组合键——单按 R 只按住换弹键，Alt+R 只按住卸弹键，绝不会两者同时。
     */
    public static boolean allowsPress(KeyBinding binding) {
        return binding.isPressed();
    }

    /**
     * Whether TACZ's interact key reads as held; false without TACZ. With a gun in the main hand TACZ cancels the
     * vanilla use key, and this key is its way to use things then. The binding is found by its translation key among
     * the registered bindings, once per key table (Fabric API swaps the table when it adds the bindings of mods), so
     * no TACZ class is named and a table without the binding is not searched again.
     * TACZ 的交互键是否读作“按住”；没有 TACZ 时为 false。主手持枪时 TACZ 会取消原版使用键，此时这个键就是它使用物体的方式。
     * 该绑定按翻译键在已注册的绑定中查找，每张按键表只找一次（Fabric API 加入模组的按键绑定时会换表），因此不点名任何 TACZ 类，
     * 没有该绑定的按键表也不会被重复搜索。
     */
    public static boolean interactKeyHeld() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.options == null) {
            return false;
        }
        KeyBinding[] all = client.options.allKeys;
        if (all != interactKeySoughtIn) {
            KeyBinding found = null;
            for (KeyBinding binding : all) {
                if (INTERACT_KEY.equals(binding.getTranslationKey())) {
                    found = binding;
                    break;
                }
            }
            interactKey = found;
            interactKeySoughtIn = all;
        }
        return interactKey != null && interactKey.isPressed();
    }

    private static Map<InputUtil.Key, KeyBinding[]> group(KeyBinding[] all) {
        Map<InputUtil.Key, List<KeyBinding>> byKey = new HashMap<>();
        for (KeyBinding binding : all) {
            InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(binding);
            if (!InputUtil.UNKNOWN_KEY.equals(key) && !KeyCombos.isCombo(binding)) {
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
