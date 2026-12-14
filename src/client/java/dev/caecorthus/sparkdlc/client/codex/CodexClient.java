package dev.caecorthus.sparkdlc.client.codex;

import dev.caecorthus.sparkdlc.client.codex.gui.RoleListScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;

/**
 * Role Codex: the key that opens the identity catalogue (unbound by default) and the queue that sends its lock
 * commands. The screen lists every role of the pack (Chinese name next to its registered id), lets the operator tick the
 * traits that role may take, and copies or sends the {@code /wathe:forceRole} plus {@code /sparkdlc addTrait} lines for
 * them. The commands go out one every five ticks from a client tick here, not from the screen, so closing the codex
 * never drops the rest of a batch; leaving the server clears it.
 * 身份图鉴：打开它的按键（默认未绑定）以及发送锁定指令的队列。界面列出整合包里全部身份（中文名紧挨注册名），可勾选该身份能用的
 * 词条，并复制或发送 {@code /wathe:forceRole} 与 {@code /sparkdlc addTrait} 指令。指令由这里的客户端刻每 5 刻发一条，而不是由
 * 界面发送，因此关闭图鉴不会丢掉一批指令的剩余部分；离开服务器时清空。
 */
public final class CodexClient {
    private static final String KEY_OPEN = "key.sparkdlc.open_codex";
    private static final String CATEGORY = "category.sparkdlc.codex";
    private static final int SEND_INTERVAL_TICKS = 5;

    private static final Deque<String> PENDING = new ArrayDeque<>();
    private static int delay;
    private static KeyBinding openKey;

    private CodexClient() {
    }

    public static void register() {
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                KEY_OPEN, InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(CodexClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            PENDING.clear();
            delay = 0;
        });
    }

    /** Whether a key press is the codex binding, which also closes the screen. / 按键是否为图鉴绑定键（也用于关闭界面）。 */
    public static boolean matchesOpenKey(int keyCode, int scanCode) {
        return openKey != null && !openKey.isUnbound() && openKey.matchesKey(keyCode, scanCode);
    }

    /** Queues commands (no leading slash) after any still pending. / 把指令（不带前导斜杠）排在尚未发送的指令之后。 */
    public static void send(Collection<String> commands) {
        PENDING.addAll(commands);
    }

    private static void tick(MinecraftClient client) {
        if (openKey != null && client.currentScreen == null && openKey.wasPressed()) {
            client.setScreen(new RoleListScreen(null));
        }
        if (PENDING.isEmpty() || delay-- > 0) {
            return;
        }
        if (client.player == null || client.player.networkHandler == null) {
            PENDING.clear();
            return;
        }
        client.player.networkHandler.sendChatCommand(PENDING.removeFirst());
        delay = SEND_INTERVAL_TICKS - 1;
    }
}
