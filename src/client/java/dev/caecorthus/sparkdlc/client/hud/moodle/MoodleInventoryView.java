package dev.caecorthus.sparkdlc.client.hud.moodle;

import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

/**
 * Puts {@link MoodleEffectsButton} into Wathe's in-round inventory, which lists no effects of its own: the HUD row shows
 * a few and a "+N" circle, and the button opens every effect by category (owner 2026-12-07: "所有的效果都可以在背包里
 * 查看", then "在身体部位血量 GUI 旁边或左下角加一个按钮"). The button is shown only while the player has an effect.
 * 把 {@link MoodleEffectsButton} 放进 Wathe 的局内背包（它自身不列出效果）：HUD 效果行只显示几个和一个“+N”圆圈，按钮则按分类
 * 打开全部效果（所有者 2026-12-07：“所有的效果都可以在背包里查看”，随后“在身体部位血量 GUI 旁边或左下角加一个按钮”）。仅在玩家有
 * 效果时显示按钮。
 */
public final class MoodleInventoryView {
    private MoodleInventoryView() {
    }

    /** Registers the screen hook. / 注册界面挂接。 */
    public static void register() {
        ScreenEvents.AFTER_INIT.register(MoodleInventoryView::afterInit);
    }

    private static void afterInit(MinecraftClient client, Screen screen, int width, int height) {
        if (!(screen instanceof LimitedInventoryScreen)) {
            return;
        }
        int[] position = MoodleEffectsButton.position(client, screen);
        MoodleEffectsButton button = new MoodleEffectsButton(position[0], position[1], screen);
        button.refresh(client, screen);
        Screens.getButtons(screen).add(button);
        // Fabric re-registers on every init. Shown or hidden before the frame; its tooltip after everything else.
        // Fabric 每次初始化都会重新注册。每帧绘制前决定显示与否；提示框在其他内容之后绘制。
        ScreenEvents.beforeRender(screen).register((current, context, mouseX, mouseY, delta) -> button.refresh(client, current));
        ScreenEvents.afterRender(screen).register((current, context, mouseX, mouseY, delta) ->
                button.renderTooltip(context, client.textRenderer));
    }
}
