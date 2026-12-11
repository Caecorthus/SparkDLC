package dev.caecorthus.sparkdlc.client.guidebook;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import dev.caecorthus.sparkdlc.client.mixin.guidebook.RecipeBookWidgetAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.recipebook.RecipeBookProvider;
import net.minecraft.client.gui.screen.recipebook.RecipeBookWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * The rebindable "open guide" key. Reaching it differs by what is open: with no screen, presses are counted by the
 * keyboard handler and drained on the client tick; inside one of the two vanilla inventory screens the keybind is
 * registered per screen, because the screen itself must decide to pass the key (a text field owns it otherwise).
 * Wathe's limited inventory uses the same screen key hook beside its role and trait drawer, and so does Wathe's map
 * vote screen while votes are taken ({@code GuidebookInventoryButton}).
 * The guide closes on the same key, like the inventory key on an inventory.
 * 可重绑的“打开指南”按键。触发路径取决于当前打开的内容：没有界面时按键由键盘处理计数并在客户端 tick 中消费；
 * 在背包界面内按键按界面注册，文本框聚焦时保留文字输入。Wathe 受限背包同样通过按键挂接打开完整指南，
 * 与左侧的身份与词条抽屉并存；Wathe 的地图投票界面在投票进行时也是如此（{@code GuidebookInventoryButton}）。
 * 指南也可用同一按键关闭，如同背包键关闭背包。
 */
public final class GuidebookKeybind {
    private static final String KEY_ID = "key.sparkdlc.open_guidebook";

    private static KeyBinding openKey;
    private static boolean gameplayPress;

    private GuidebookKeybind() {
    }

    /** Registered once from {@link GuidebookInventoryButton#register()}. 由 {@link GuidebookInventoryButton#register()} 调用一次。 */
    public static void register() {
        // Listed under Wathe's own key category (" SPARK 谋杀之谜"), beside the other match keys, not a category of
        // its own. / 放在 Wathe 自己的按键分类（“ SPARK 谋杀之谜”）里，与其他对局按键在一起，不另立分类。
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                KEY_ID,
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_X,
                "category.wathe.keybinds"
        ));
        ClientTickEvents.END_CLIENT_TICK.register(GuidebookKeybind::tick);
    }

    public static KeyBinding keyBinding() {
        return openKey;
    }

    public static boolean matches(int key, int scanCode) {
        return openKey != null && openKey.matchesKey(key, scanCode);
    }

    /** Record the physical press before vanilla routes a shared key to just one binding.
     * X also loads creative toolbars; rebuilding vanilla's key map can send every press there instead of here.
     * 在原版同键映射分配事件之前记录按下沿；X 与创造工具栏共用，按键表重建后事件可能只分配给工具栏。
     */
    public static void onKey(long window, int key, int scanCode, int action) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (action == GLFW.GLFW_PRESS && window == client.getWindow().getHandle()
                && client.world != null && client.currentScreen == null && matches(key, scanCode)) {
            gameplayPress = true;
        }
    }

    /** Empties the press queue after a screen consumed the key, so the tick handler cannot act on it again.
     * 在界面已消费该键后排空按键队列，使 tick 处理不会再次响应。 */
    public static void drain() {
        gameplayPress = false;
        if (openKey != null) {
            while (openKey.wasPressed()) {
                // Discard the consumed press. 丢弃已被消费的按键。
            }
        }
    }

    /**
     * Registered per inventory screen: opens the full guide over it, unless a text field has focus. Returns true
     * when the press was consumed (the screen must not see it). 按背包界面注册：在其上打开完整指南，文本框聚焦时除外。
     * 返回 true 表示按键已被消费（界面不应再看到它）。
     */
    public static boolean onScreenKeyPress(Screen screen, int key, int scanCode) {
        if (!matches(key, scanCode) || typing(screen)) {
            return false;
        }
        drain();
        GuidebookClientState.tick(MinecraftClient.getInstance());
        MinecraftClient.getInstance().setScreen(new GuidebookScreen(screen));
        return true;
    }

    /**
     * Whether a text field of the screen has the keyboard. The creative search box and the recipe book's search take
     * focus without becoming the screen's focused element, so each is checked directly.
     * 界面中是否有文本框正在接收输入。创造模式搜索框与配方书搜索框获得焦点时并不成为界面的焦点元素，因此逐个检查。
     */
    private static boolean typing(Screen screen) {
        if (screen.getFocused() instanceof TextFieldWidget) {
            return true;
        }
        for (Element child : screen.children()) {
            if (child instanceof TextFieldWidget field && field.isFocused()) {
                return true;
            }
        }
        if (screen instanceof RecipeBookProvider provider) {
            RecipeBookWidget book = provider.getRecipeBookWidget();
            TextFieldWidget search = book == null ? null : ((RecipeBookWidgetAccessor) book).sparkdlc$searchField();
            return book != null && book.isOpen() && search != null && search.isFocused();
        }
        return false;
    }

    /**
     * Hooks key presses of one inventory screen so the guide key reaches it. 挂接一个背包界面的按键，使指南键能触达。
     */
    public static void hook(Screen screen) {
        ScreenKeyboardEvents.allowKeyPress(screen).register((current, key, scanCode, modifiers) ->
                !onScreenKeyPress(current, key, scanCode));
    }

    /** Physical presses and the binding queue coalesce into one opening on the client tick.
     * Screens own their typing and drain the guide's press when they use it.
     * 物理按下沿和绑定队列在客户端 tick 中合并为一次打开；界面保留文字输入，并排空已消费的指南键。
     */
    private static void tick(MinecraftClient client) {
        if (openKey == null) {
            return;
        }
        boolean pressed = gameplayPress;
        gameplayPress = false;
        while (openKey.wasPressed()) {
            pressed = true;
        }
        if (!pressed || client.currentScreen != null || client.world == null) {
            return;
        }
        GuidebookClientState.tick(client);
        client.setScreen(new GuidebookScreen(null));
    }
}
