package dev.caecorthus.sparkdlc.client.lonewalker;

import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;

/**
 * The Refugee's own countdown: while a comeback is queued, a red line sits just above the action bar and counts the
 * seconds down. Without it the two minutes of being dead are completely silent, and the player cannot tell whether the
 * trait fired at all.
 * <p>
 * 难民自己的倒计时：归来排队期间，动作栏上方有一行红字倒数秒数。没有它，死亡的两分钟里毫无反馈，
 * 玩家根本分不清词条到底触发没有。
 */
public final class RefugeeCountdownHud {

    /** Wathe's action bar sits at {@code height - 72} with a second line at {@code -82}; this sits above both. / 动作栏在底部，这一行压在其上方。 */
    private static final int TEXT_Y_FROM_BOTTOM = 98;
    private static final int COLOR = 0xFFFF5555;

    // Render-thread cache so a steady second does not build a new Text every frame.
    // 渲染线程缓存：秒数不变时不必每帧新建 Text。
    private static int cachedSeconds = Integer.MIN_VALUE;
    private static Text cachedText;

    private RefugeeCountdownHud() {
    }

    public static void register() {
        HudRenderCallback.EVENT.register(RefugeeCountdownHud::render);
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        // getNullable: a server without the component must not crash the client. / getNullable：服务端没有该组件时不得崩客户端。
        RefugeeComponent component = RefugeeComponent.KEY.getNullable(client.world);
        if (component == null) {
            return;
        }
        int ticks = component.countdownTicksFor(player.getUuid());
        if (ticks < 0) {
            return;
        }
        int seconds = (ticks + 19) / 20;
        Text text = textFor(seconds);

        TextRenderer renderer = client.textRenderer;
        int centerX = context.getScaledWindowWidth() / 2;
        int y = context.getScaledWindowHeight() - TEXT_Y_FROM_BOTTOM;
        context.drawTextWithShadow(renderer, text, centerX - renderer.getWidth(text) / 2, y, COLOR);
    }

    private static Text textFor(int seconds) {
        if (cachedText == null || cachedSeconds != seconds) {
            cachedSeconds = seconds;
            cachedText = Text.translatableWithFallback(
                    "hud.sparkwitch.refugee.countdown", "Back as the Lone Walker in %s s", seconds);
        }
        return cachedText;
    }
}
