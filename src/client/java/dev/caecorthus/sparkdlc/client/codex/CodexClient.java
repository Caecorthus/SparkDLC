package dev.caecorthus.sparkdlc.client.codex;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.codex.gui.RoleListScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * Role Codex: the key that opens the identity catalogue, and nothing else. The screen itself lists every role of the
 * pack (Chinese name next to its registered id, faction-filtered), lets the owner tick the traits that role may take,
 * and copies the {@code /wathe:forceRole} plus {@code /sparkdlc addTrait} lines for them, which is how a locked identity
 * is set up. The catalogue is rebuilt from the live registries and the pack's language files, so a DLC or an addon that
 * registers a role shows up without this mod being rebuilt.
 * 身份图鉴：只负责打开它的那个按键。界面本身列出整合包里全部身份（中文名紧挨注册名，按阵营过滤），可勾选该身份能用的词条，
 * 然后复制 {@code /wathe:forceRole} 与 {@code /sparkdlc addTrait} 命令，锁身份就是这样执行的。目录由运行时注册表与整合包
 * 语言文件动态重建，因此新注册身份的 DLC 或附属无需重编本模组就会出现在表里。
 */
public final class CodexClient {
    private static final String KEY_OPEN = "key.sparkdlc.open_codex";
    private static final String CATEGORY = "category.sparkdlc.codex";

    private static KeyBinding openKey;

    private CodexClient() {
    }

    public static void register() {
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                KEY_OPEN, InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(CodexClient::tick);
        SparkDLC.LOGGER.info("Role codex registered on {}.", KEY_OPEN);
    }

    private static void tick(MinecraftClient client) {
        if (openKey == null || client.currentScreen != null) {
            return;
        }
        if (openKey.wasPressed()) {
            client.setScreen(new RoleListScreen(null));
        }
    }
}
