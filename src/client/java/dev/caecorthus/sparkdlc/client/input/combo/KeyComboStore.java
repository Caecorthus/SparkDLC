package dev.caecorthus.sparkdlc.client.input.combo;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.config.SparkDlcConfigManager;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Where the chosen key combinations are kept: key {@value #KEY} of the one client settings file
 * {@code config/sparkdlc.json} ({@link SparkDlcConfigManager}), an object from a binding's translation key to
 * {@code {"key": "key.keyboard.v", "modifiers": "alt"}}: the modifiers ({@code "alt"}, {@code "ctrl+shift"},
 * {@code ""} for none) and the key they were chosen for. Vanilla's {@code options.txt} keeps holding the key itself
 * in vanilla's own format, so that file stays readable without the mod. An entry only applies while the binding is
 * still on that key: when the key was changed without the mod knowing (in {@code options.txt}, or in a session
 * without the mod), the modifiers do not move to the new key.
 *
 * <p>Only bindings whose modifiers differ from what their key implies ({@link KeyCombos#impliedBy}) are written: a
 * binding on its default key with its default modifiers, or on another key with none, has no entry. Entries of
 * bindings that are not registered in this run (their mod is not installed now) are kept as they are.</p>
 *
 * <p>Read after vanilla read {@code options.txt} and written whenever vanilla writes it
 * ({@code GameOptionsKeyComboMixin}).</p>
 *
 * 所选组合键的保存位置：唯一的客户端设置文件 {@code config/sparkdlc.json}（{@link SparkDlcConfigManager}）中的 {@value #KEY} 键，
 * 一个从绑定的翻译键到 {@code {"key": "key.keyboard.v", "modifiers": "alt"}} 的对象：修饰键（{@code "alt"}、
 * {@code "ctrl+shift"}，没有修饰键为 {@code ""}）以及选择它们时所在的按键。按键本身仍由原版的 {@code options.txt} 以原版格式
 * 保存，因此没有本模组时该文件照样可读。条目只在绑定仍处于那个按键时生效：按键在本模组不知情的情况下被改掉后（改了
 * {@code options.txt}，或在没有本模组的会话里改的），修饰键不会跟到新按键上。
 *
 * <p>只写入修饰键与其按键所隐含的（{@link KeyCombos#impliedBy}）不同的绑定：处于默认按键且为默认修饰键的绑定，或处于其他按键且
 * 没有修饰键的绑定，都没有条目。本次运行中未注册的绑定（它的模组现在没装）的条目原样保留。</p>
 *
 * <p>在原版读完 {@code options.txt} 之后读取，在原版每次写入它时写入（{@code GameOptionsKeyComboMixin}）。</p>
 */
public final class KeyComboStore {
    static final String KEY = "keyCombos";
    private static final String BOUND_KEY = "key";
    private static final String MODIFIERS = "modifiers";

    // Nothing is written before the first read: a write then would replace the stored combinations with the defaults.
    // 首次读取之前不写入：那时写入会用默认值覆盖已保存的组合键。
    private static boolean loaded;

    private KeyComboStore() {
    }

    /** Applies the stored modifiers to {@code bindings}. / 把保存的修饰键应用到 {@code bindings}。 */
    public static void load(KeyBinding[] bindings) {
        SparkDlcConfigManager settings = SparkDLCClient.configManager();
        if (settings == null) {
            return;
        }
        JsonObject stored = stored(settings);
        if (stored != null) {
            for (KeyBinding binding : bindings) {
                if (stored.get(binding.getTranslationKey()) instanceof JsonObject entry
                        && entry.get(BOUND_KEY) instanceof JsonPrimitive key && key.isString()
                        && entry.get(MODIFIERS) instanceof JsonPrimitive modifiers && modifiers.isString()
                        && key.getAsString().equals(binding.getBoundKeyTranslationKey())) {
                    KeyCombos.set(binding, KeyCombos.decode(modifiers.getAsString()));
                }
            }
        }
        loaded = true;
        KeyBinding.updateKeysByCode();
    }

    /** Writes the modifiers of {@code bindings} when they differ from the file. / {@code bindings} 的修饰键与文件不同时写入。 */
    public static void save(KeyBinding[] bindings) {
        SparkDlcConfigManager settings = SparkDLCClient.configManager();
        if (settings == null || !loaded) {
            return;
        }
        JsonObject stored = stored(settings);
        JsonObject current = new JsonObject();
        Set<String> registered = new HashSet<>();
        for (KeyBinding binding : bindings) {
            registered.add(binding.getTranslationKey());
        }
        if (stored != null) {
            for (Map.Entry<String, JsonElement> entry : stored.entrySet()) {
                if (!registered.contains(entry.getKey())) {
                    current.add(entry.getKey(), entry.getValue());
                }
            }
        }
        for (KeyBinding binding : bindings) {
            int modifiers = KeyCombos.modifiersOf(binding);
            if (modifiers != KeyCombos.impliedBy(binding, KeyBindingHelper.getBoundKeyOf(binding))) {
                JsonObject entry = new JsonObject();
                entry.addProperty(BOUND_KEY, binding.getBoundKeyTranslationKey());
                entry.addProperty(MODIFIERS, KeyCombos.encode(modifiers));
                current.add(binding.getTranslationKey(), entry);
            }
        }
        if (current.equals(stored == null ? new JsonObject() : stored)) {
            return;
        }
        settings.editOtherKeys(json -> {
            if (current.isEmpty()) {
                json.remove(KEY);
            } else {
                json.add(KEY, current);
            }
        });
        settings.save();
    }

    @Nullable
    private static JsonObject stored(SparkDlcConfigManager settings) {
        return settings.otherKeys().get(KEY) instanceof JsonObject object ? object : null;
    }
}
