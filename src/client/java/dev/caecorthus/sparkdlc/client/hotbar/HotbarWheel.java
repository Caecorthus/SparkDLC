package dev.caecorthus.sparkdlc.client.hotbar;

import dev.caecorthus.sparkdlc.client.SparkDLCClient;
import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.mixin.hotbar.HotbarKeyPressAccessor;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

/**
 * The hotbar wheel: hold (or tap) one key and the hotbar opens as a wheel around the crosshair, one segment per hotbar
 * slot on the wheel; pointing with the mouse and letting go selects that slot. Which slots are on the wheel, and in
 * which order, is the player's choice ({@link HotbarWheelBindings}, edited in {@link HotbarWheelEditScreen}); by
 * default it is the whole hotbar, slot 1 at twelve o'clock. Client-only, no packet of its own: a pick is handed
 * to vanilla as one press of that slot's hotbar key ({@code options.hotbarKeys[i]}), read by
 * {@code MinecraftClient#handleInputEvents} in the same tick. So every rule that already governs the number keys
 * governs the wheel too, with nothing listed here: the Kidnapper and Partygoer key locks, the Serial Killer and M67
 * slot holds, the Engineer / Control Expert stuns, the remote views and Last Escape that drain input, and the server's
 * own answer to the selected-slot packet. While the wheel is open the mouse moves its pointer instead of the camera,
 * the left, right and middle buttons and the scroll wheel go to it (never to attack, use, pick-block or the hotbar),
 * and walking is untouched.
 * 快捷栏轮盘：按住（或轻点）一个按键，快捷栏就以准星为中心展开成轮盘，轮盘上每个快捷栏槽位一格；用鼠标指向并松开即选中该
 * 槽位。轮盘上有哪些槽位、按什么顺序由玩家决定（HotbarWheelBindings，在 HotbarWheelEditScreen 中编辑）；默认是整条快捷栏，
 * 1 号槽在 12 点方向。仅客户端，没有自己的数据包：选择以“按下该槽位的快捷栏数字键”（options.hotbarKeys[i]）一次的形式交给原版，由
 * MinecraftClient#handleInputEvents 在同一 tick 读取。因此所有已经约束数字键的规则也同样约束轮盘，这里无需逐个列出：绑匪与
 * 派对客的按键锁、连环杀手与 M67 的槽位锁定、工程师 / 控制专家的眩晕、清空输入的远程视角与绝境逃生，以及服务端对选槽数据包
 * 的应答。轮盘打开时鼠标移动的是指针而不是视角，鼠标左、右、中键与滚轮都交给轮盘（绝不会攻击、使用、选取方块或切换快捷栏），
 * 走路不受影响。
 */
public final class HotbarWheel {
    private static final String KEY_ID = "key.sparkdlc.hotbar_wheel";
    private static final HotbarWheelSession SESSION = new HotbarWheelSession();

    private static KeyBinding wheelKey;

    private HotbarWheel() {
    }

    /**
     * Registers the key, the tick, the HUD layer and the connection edges. Called once from the client entry point,
     * appended after every earlier listener.
     * 注册按键、tick、HUD 层与连接节点。由客户端入口调用一次，追加在所有更早的监听器之后。
     */
    public static void register() {
        // Listed under Wathe's own key category, beside the other match keys. Z is free in vanilla, Wathe,
        // NoellesRoles (G, H, Left Alt), this mod (B, N, X) and the optional mods (Iris takes R); two bindings on one
        // key would leave one of them dead. / 放在 Wathe 自己的按键分类里；Z 在原版、Wathe、NoellesRoles（G、H、左 Alt）、
        // 本模组（B、N、X）与可选模组（Iris 占用 R）中都未被占用；两个绑定共用一个按键会让其中一个失效。
        wheelKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                KEY_ID,
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_Z,
                "category.wathe.keybinds"
        ));
        // START: a pick becomes a hotbar key press that handleInputEvents reads later in this same tick.
        // 在 tick 开始时运行：选择变成的数字键按下，会在同一 tick 稍后由 handleInputEvents 读取。
        ClientTickEvents.START_CLIENT_TICK.register(HotbarWheel::tick);
        HudRenderCallback.EVENT.register(HotbarWheelHud::render);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                SparkDLCClient.runSessionCleanup(client, handler, HotbarWheel::reset));
    }

    /** True while the wheel is on screen. 轮盘显示中时为真。 */
    public static boolean isOpen() {
        return SESSION.isOpen();
    }

    static HotbarWheelSession session() {
        return SESSION;
    }

    /**
     * {@code Mouse#onMouseButton} HEAD: while the wheel is open it owns the presses of the left, right and middle
     * buttons (left picks, right closes, middle does nothing), so none reaches attack, use or pick-block. Side buttons
     * (voice chat push-to-talk and the like), a button the wheel key itself is bound to, every release and anything
     * once a screen is open pass, so a button held before the wheel opened still lets go.
     * {@code Mouse#onMouseButton} 的 HEAD：轮盘打开时它接管左、右、中键的按下（左键选中、右键关闭、中键无动作），任何按下
     * 都不会到达攻击、使用或选取方块。侧键（语音按键说话等）、轮盘键本身绑定的鼠标键、所有松开以及界面打开之后的输入都照常
     * 放行，使轮盘打开前按住的键仍能正常松开。
     *
     * @return true to cancel the vanilla handling / 为 true 时取消原版处理
     */
    public static boolean onMouseButton(int button, int action) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!takesInput(client) || action != GLFW.GLFW_PRESS || button > GLFW.GLFW_MOUSE_BUTTON_MIDDLE
                || wheelKey.matchesMouse(button)) {
            return false;
        }
        int picked = SESSION.click(button == GLFW.GLFW_MOUSE_BUTTON_LEFT, button == GLFW.GLFW_MOUSE_BUTTON_RIGHT,
                keyDown());
        choose(client, slotOf(segments(client), picked));
        return true;
    }

    /**
     * {@code Mouse#onMouseScroll} HEAD: while open, the scroll wheel steps the highlight instead of the hotbar (or a
     * scope's zoom). Same sign, discrete mode and sensitivity as vanilla's hotbar scroll.
     * {@code Mouse#onMouseScroll} 的 HEAD：打开时滚轮移动高亮，而不是切换快捷栏（或瞄准镜缩放）。符号、离散滚动与灵敏度
     * 与原版快捷栏滚动一致。
     *
     * @return true to cancel the vanilla handling / 为 true 时取消原版处理
     */
    public static boolean onMouseScroll(double vertical) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!takesInput(client)) {
            return false;
        }
        boolean discrete = client.options.getDiscreteMouseScroll().getValue();
        double notches = (discrete ? Math.signum(vertical) : vertical)
                * client.options.getMouseWheelSensitivity().getValue();
        ClientPlayerEntity player = client.player;
        SESSION.scroll(notches, player == null ? HotbarWheelSession.NONE
                : HotbarWheelBindings.indexOf(segments(client), player.getInventory().selectedSlot));
        return true;
    }

    /**
     * The look delta {@code Mouse#updateMouse} hands to {@code changeLookDirection}, after the vertical invert. While
     * open the wheel takes it (back in screen axes) and the camera stays still.
     * {@code Mouse#updateMouse} 交给 {@code changeLookDirection} 的视角位移（已含垂直反转）。打开时由轮盘接管（换回屏幕坐标），
     * 视角保持不动。
     *
     * @return true when the wheel took the delta / 轮盘接管了位移时为真
     */
    public static boolean onLook(double deltaX, double deltaY) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!takesInput(client)) {
            return false;
        }
        boolean inverted = client.options.getInvertYMouse().getValue();
        SESSION.point(deltaX, inverted ? -deltaY : deltaY);
        return true;
    }

    /**
     * Open and no screen in front. A screen opened by a key (Esc, E, T) takes the mouse at once, although the wheel
     * only closes at the next tick.
     * 已打开且前面没有界面。由按键（Esc、E、T）打开的界面立即接管鼠标，尽管轮盘要到下一个 tick 才关闭。
     */
    static boolean takesInput(MinecraftClient client) {
        return SESSION.isOpen() && wheelKey != null && client.currentScreen == null;
    }

    private static void tick(MinecraftClient client) {
        if (wheelKey == null) {
            return;
        }
        boolean pressed = false;
        while (wheelKey.wasPressed()) {
            pressed = true;
        }
        int[] segments = segments(client);
        int picked = SESSION.tick(allowed(client), wheelKey.isPressed(), pressed, Util.getMeasuringTimeMs(),
                segments.length);
        choose(client, slotOf(segments, picked));
    }

    /**
     * The slots on the wheel, segment by segment: the player's positions with the empty ones left out. With none
     * left the wheel does not open.
     * 轮盘上的槽位，逐格排列：玩家设定的各位置去掉空位置。一个都不剩时轮盘不会打开。
     */
    static int[] segments(MinecraftClient client) {
        return HotbarWheelBindings.visible(SparkDlcClientSettings.hotbarWheelSlots(), slotCount(client));
    }

    private static int slotOf(int[] segments, int segment) {
        return segment >= 0 && segment < segments.length ? segments[segment] : HotbarWheelSession.NONE;
    }

    /**
     * Hands a pick to vanilla as one press of that slot's hotbar key. Picking the slot already in hand does nothing.
     * 把选择以按下该槽位快捷栏数字键一次的形式交给原版。选中已在手中的槽位则什么也不做。
     */
    private static void choose(MinecraftClient client, int slot) {
        ClientPlayerEntity player = client.player;
        if (slot < 0 || player == null || slot >= slotCount(client) || slot == player.getInventory().selectedSlot) {
            return;
        }
        HotbarKeyPressAccessor key = (HotbarKeyPressAccessor) client.options.hotbarKeys[slot];
        key.sparkdlc$setTimesPressed(key.sparkdlc$getTimesPressed() + 1);
    }

    /** In a world, alive, not spectating, no screen or overlay, HUD shown and the mouse captured. 可显示轮盘的条件。 */
    private static boolean allowed(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        return player != null
                && client.world != null
                && client.currentScreen == null
                && client.getOverlay() == null
                && !client.options.hudHidden
                && client.mouse.isCursorLocked()
                && player.isAlive()
                && !player.isSpectator();
    }

    static int slotCount(MinecraftClient client) {
        return Math.min(PlayerInventory.getHotbarSize(), client.options.hotbarKeys.length);
    }

    private static boolean keyDown() {
        return wheelKey != null && wheelKey.isPressed();
    }

    private static void reset() {
        SESSION.reset();
        if (wheelKey != null) {
            wheelKey.setPressed(false);
            while (wheelKey.wasPressed()) {
                // Drain presses queued on the old session. 排空旧会话中排队的按下。
            }
        }
    }
}
