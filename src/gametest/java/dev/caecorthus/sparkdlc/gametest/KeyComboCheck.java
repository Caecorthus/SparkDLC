package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.client.input.combo.KeyComboStore;
import dev.caecorthus.sparkdlc.client.input.combo.KeyCombos;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The key combination part of the client audit ({@link KeyCombos}). It puts two vanilla bindings on one key, one
 * plain (advancements) and one as "Alt + key" (social interactions), and drives them the way the keyboard handler
 * does: the key alone must reach only the plain one, with Alt only the combination; releasing Alt must release it;
 * the name, the conflict test, the reset rule and the settings file must all know the modifier. Everything is put
 * back at the end, the settings file included.
 * 客户端审计中关于组合键的部分（{@link KeyCombos}）。它把两个原版绑定放到同一个按键上，一个是普通绑定（进度），一个是
 * “Alt + 按键”（社交），并按键盘处理器的方式驱动它们：单按该键只能到达普通绑定，按住 Alt 时只能到达组合键；松开 Alt 必须松开
 * 组合键；名称、冲突判断、重置规则和设置文件都必须认得修饰键。结束时一切复原，包括设置文件。
 */
final class KeyComboCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    private KeyComboCheck() {
    }

    static void run(MinecraftClient client) {
        KeyBinding plain = client.options.advancementsKey;
        KeyBinding combo = client.options.socialInteractionsKey;
        InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(plain);
        InputUtil.Key comboKeyBefore = KeyBindingHelper.getBoundKeyOf(combo);
        int comboModifiersBefore = KeyCombos.modifiersOf(combo);
        expect(key.getCategory() == InputUtil.Type.KEYSYM && !key.equals(comboKeyBefore)
                && KeyCombos.modifiersOf(plain) == 0, "the audit's own options must leave the two test keys apart");
        try {
            combo.setBoundKey(key);
            expect(KeyCombos.modifiersOf(combo) == 0, "a binding moved to another key must start without modifiers");
            expect(plain.equals(combo), "two plain bindings on one key must still conflict");
            KeyCombos.set(combo, KeyCombos.ALT);
            KeyBinding.updateKeysByCode();

            String name = combo.getBoundKeyLocalizedText().getString();
            expect(name.equals("Alt + " + key.getLocalizedText().getString()), "the combination is shown as " + name);
            expect(!plain.equals(combo), "the same key with other modifiers must not conflict");
            expect(!combo.isDefault(), "a binding with modifiers of its own is not at its default");

            drain(plain, combo);
            press(key);
            expect(plain.isPressed() && !combo.isPressed(), "the key alone must hold the plain binding only");
            expect(plain.wasPressed() && !combo.wasPressed(), "the key alone must click the plain binding only");
            expect(!combo.matchesKey(key.getCode(), 0), "the combination must not match its key without Alt");
            KeyBinding.setKeyPressed(key, false);

            KeyCombos.onRawKey(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_PRESS);
            press(key);
            expect(combo.isPressed() && !plain.isPressed(), "Alt + key must hold the combination only");
            expect(combo.wasPressed() && !combo.wasPressed(), "Alt + key must click the combination once");
            expect(!plain.wasPressed(), "Alt + key must not click the plain binding");
            expect(combo.matchesKey(key.getCode(), 0), "the combination must match its key while Alt is held");
            KeyCombos.onRawKey(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_RELEASE);
            expect(!combo.isPressed(), "releasing Alt must release the combination");
            // The key is still down and the keyboard keeps repeating it: the press went to the combination, so the
            // repeats reach nobody. / 按键仍按着，键盘持续连发：这次按下已交给组合键，连发谁都不给。
            press(key);
            expect(!plain.isPressed() && !plain.wasPressed() && !combo.isPressed() && !combo.wasPressed(),
                    "a repeat after Alt was released must reach neither binding");
            KeyBinding.setKeyPressed(key, false);

            // The other way round: the key first, Alt while it is held. / 反过来：先按键，按住期间再按 Alt。
            press(key);
            KeyCombos.onRawKey(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_PRESS);
            press(key);
            expect(plain.isPressed() && !combo.isPressed() && !combo.wasPressed(),
                    "Alt pressed while the key is held must not start the combination");
            KeyBinding.setKeyPressed(key, false);
            expect(!plain.isPressed(), "releasing the key must release the plain binding");
            KeyCombos.onRawKey(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_RELEASE);
            drain(plain, combo);

            // The settings file: written, then read back over a binding that lost its modifier.
            // 设置文件：写入，然后在丢掉修饰键的绑定上读回。
            KeyComboStore.save(client.options.allKeys);
            KeyCombos.set(combo, 0);
            KeyComboStore.load(client.options.allKeys);
            expect(KeyCombos.modifiersOf(combo) == KeyCombos.ALT, "the modifier did not come back from the settings");

            expect(KeyCombos.decode(KeyCombos.encode(KeyCombos.CTRL | KeyCombos.ALT | KeyCombos.SHIFT))
                    == (KeyCombos.CTRL | KeyCombos.ALT | KeyCombos.SHIFT), "encode / decode lost a modifier");
        } finally {
            KeyCombos.onRawKey(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_RELEASE);
            KeyBinding.setKeyPressed(key, false);
            combo.setBoundKey(comboKeyBefore);
            KeyCombos.set(combo, comboModifiersBefore);
            KeyBinding.updateKeysByCode();
            KeyComboStore.save(client.options.allKeys);
            drain(plain, combo);
        }
        expect(KeyBindingHelper.getBoundKeyOf(combo).equals(comboKeyBefore)
                && KeyCombos.modifiersOf(combo) == comboModifiersBefore, "the test binding was not put back");
        LOGGER.info("[SparkDLC client audit] key combinations: Alt + key reaches the combination only, the key alone "
                + "the plain binding only");
    }

    /** As {@code Keyboard.onKey} does for a press. / 与 {@code Keyboard.onKey} 处理按下时相同。 */
    private static void press(InputUtil.Key key) {
        KeyBinding.setKeyPressed(key, true);
        KeyBinding.onKeyPressed(key);
    }

    private static void drain(KeyBinding... bindings) {
        for (KeyBinding binding : bindings) {
            while (binding.wasPressed()) {
                // Clicks left over from before. / 之前遗留的点击。
            }
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("Key combinations: " + message);
        }
    }
}
