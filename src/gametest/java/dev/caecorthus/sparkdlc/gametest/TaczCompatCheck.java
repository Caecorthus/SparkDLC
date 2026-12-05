package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.client.compat.tacz.TaczSharedKeys;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;

/**
 * The TACZ Refabricated part of the client audit. It only runs when TACZ is on the audit's runtime (a yarn-named copy
 * on {@code localRuntime}; Loom cannot remap its jar); without it the audit says so and goes on. With TACZ's default
 * keys it presses the keys TACZ shares the way the mouse and keyboard handlers do and checks that every binding on
 * them is held and clicked once, that a plain R is refused to the unload key and given to the reload key, and that
 * the hooks into TACZ's press dispatch and into its local crawl (no prone position on a static rope) were merged into
 * their classes.
 * 客户端审计中关于 TACZ Refabricated 的部分。只有审计的运行环境里有 TACZ 时才执行（{@code localRuntime} 上放一份 yarn 命名的
 * 副本；Loom 无法重映射它的 jar）；没有时审计会说明并继续。在 TACZ 默认按键下，它按鼠标与键盘处理器
 * 的方式按下 TACZ 共用的按键，检查这些按键上的每个绑定都被按住且只被点击一次，单按 R 不给卸弹键而给换弹键，以及注入 TACZ
 * 按下分发的钩子和注入其本地趴下逻辑的钩子（静力绳上不能趴下）都已合并进各自的类。
 */
final class TaczCompatCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    private TaczCompatCheck() {
    }

    static void run(MinecraftClient client) {
        if (!FabricLoader.getInstance().isModLoaded("tacz")) {
            LOGGER.info("[SparkDLC client audit] TACZ Refabricated is not on this runtime; its compatibility was not "
                    + "checked");
            return;
        }
        KeyBinding shoot = binding(client, "key.tacz.shoot.desc");
        KeyBinding aim = binding(client, "key.tacz.aim.desc");
        KeyBinding reload = binding(client, "key.tacz.reload.desc");
        KeyBinding unload = binding(client, "key.tacz.unload.desc");
        KeyBinding config = binding(client, "key.tacz.open_config.desc");

        heldAndClickedTogether(InputUtil.Type.MOUSE.createFromCode(GLFW.GLFW_MOUSE_BUTTON_LEFT),
                client.options.attackKey, shoot);
        heldAndClickedTogether(InputUtil.Type.MOUSE.createFromCode(GLFW.GLFW_MOUSE_BUTTON_RIGHT),
                client.options.useKey, aim);

        InputUtil.Key r = InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_R);
        expect(TaczSharedKeys.needsModifier(unload), "the unload key shares R and must take Alt");
        expect(TaczSharedKeys.needsModifier(config), "the config key shares T and must take Alt");
        expect(!TaczSharedKeys.needsModifier(reload), "the reload key never takes Alt");
        expect(!TaczSharedKeys.allowsPress(reload), "a reload key that is not held must not act");
        KeyBinding.setKeyPressed(r, true);
        try {
            expect(TaczSharedKeys.allowsPress(reload), "a plain R must reach the reload key");
            expect(!TaczSharedKeys.allowsPress(unload), "a plain R must not reach the unload key");
        } finally {
            KeyBinding.setKeyPressed(r, false);
        }

        expect(merged("com.tacz.guns.client.input.GunInputHandler", "sparkdlc$gatePressAction"),
                "the press gate was not merged into TACZ's GunInputHandler");
        expect(merged("com.tacz.guns.client.gameplay.LocalPlayerCrawl", "sparkdlc$noCrawlOnStaticRope"),
                "the static rope's crawl refusal was not merged into TACZ's LocalPlayerCrawl");
        LOGGER.info("[SparkDLC client audit] TACZ Refabricated: shared keys press every binding, a plain R reloads, "
                + "the crawl refusal on a static rope is in place");
    }

    /** Whether a handler of one of the mod's mixins is in the TACZ class. / 本模组某个 mixin 的处理方法是否已在该 TACZ 类中。 */
    private static boolean merged(String taczClass, String handler) {
        boolean merged = false;
        try {
            for (Method method : Class.forName(taczClass).getDeclaredMethods()) {
                merged |= method.getName().contains(handler);
            }
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("TACZ's class " + taczClass + " is gone", exception);
        }
        return merged;
    }

    private static void heldAndClickedTogether(InputUtil.Key key, KeyBinding vanilla, KeyBinding tacz) {
        expect(TaczSharedKeys.sharers(key) != null, key + " is not seen as shared with TACZ");
        while (vanilla.wasPressed()) {
            // Clicks left over from the title screen. / 标题界面遗留的点击。
        }
        KeyBinding.setKeyPressed(key, true);
        KeyBinding.onKeyPressed(key);
        try {
            expect(vanilla.isPressed() && tacz.isPressed(),
                    key + " must hold both " + vanilla.getTranslationKey() + " and " + tacz.getTranslationKey());
            expect(vanilla.wasPressed(), key + " must click " + vanilla.getTranslationKey());
            expect(!vanilla.wasPressed(), key + " must click " + vanilla.getTranslationKey() + " once only");
        } finally {
            KeyBinding.setKeyPressed(key, false);
        }
        expect(!vanilla.isPressed() && !tacz.isPressed(), key + " released must release both bindings");
    }

    private static KeyBinding binding(MinecraftClient client, String translationKey) {
        for (KeyBinding binding : client.options.allKeys) {
            if (translationKey.equals(binding.getTranslationKey())) {
                return binding;
            }
        }
        throw new IllegalStateException("TACZ key binding " + translationKey + " is not registered");
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException("TACZ compatibility: " + message);
        }
    }
}
