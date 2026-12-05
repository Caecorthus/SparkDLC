package dev.caecorthus.sparkdlc.client.item.noose;

import dev.caecorthus.sparkdlc.item.noose.NooseRules;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.Locale;

/**
 * The Noose's HUD lines, from {@link NooseClientState} (read once per client tick). The victim sees, centred under the
 * crosshair, the seconds left and below it either "being rescued" or how to be freed. The rescuer sees a bar just
 * above the hotbar in the Hunter trap dismantle style ("label [■■□□] 2.3s"; the two never run at once, since both are
 * a held right-click). Centre-screen only, so neither the top-left owner ({@code TopLeftHudLayout}) nor the
 * bottom-right corner rows ({@code SaintHudLayoutRules}) are touched. Hidden with F1 and while a screen is open
 * ({@link HudRenderCallback} fires in both cases).
 * 套绳的 HUD 行，读取 {@link NooseClientState}（每个客户端 tick 读取一次）。受害者在准星下方居中看到剩余秒数，下面一行为
 * “正在被解救”或获救方法提示。解救者在快捷栏上方看到猎人陷阱拆除样式的进度条（“标签 [■■□□] 2.3s”；两者不会同时进行，
 * 因为都要按住右键）。只用屏幕中央，因此不涉及左上角的位置所有者（{@code TopLeftHudLayout}）与右下角的行
 * （{@code SaintHudLayoutRules}）。按 F1 或打开界面时隐藏（{@link HudRenderCallback} 在这两种情况下都会触发）。
 */
public final class NooseHud {
    private static final int COUNTDOWN_COLOR = 0xFFFF5555;
    private static final int RESCUED_COLOR = 0xFF55FF55;
    private static final int HINT_COLOR = 0xFFAAAAAA;
    private static final int BAR_TEXT_COLOR = 0xFFFFAA00;
    private static final int FILLED_COLOR = 0xFF55FF55;
    private static final int EMPTY_COLOR = 0xFFFF5555;
    private static final String FILLED_BLOCK = "■";
    private static final String EMPTY_BLOCK = "□";
    /** First victim line, below the crosshair. / 受害者第一行，位于准星下方。 */
    private static final int VICTIM_LINE_OFFSET = 24;
    private static final int LINE_HEIGHT = 11;
    /** Rescue bar height above the bottom, the Hunter dismantle bar's. / 解救进度条距底部的高度，同猎人拆除条。 */
    private static final int RESCUE_BAR_FROM_BOTTOM = 48;
    private static boolean registered;

    private NooseHud() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> render(context));
    }

    private static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden || client.currentScreen != null) {
            return;
        }
        if (NooseClientState.isHanging()) {
            renderVictim(context, client.textRenderer);
        } else if (NooseClientState.isRescuing() && !client.player.isSpectator()) {
            renderRescueBar(context, client.textRenderer);
        }
    }

    private static void renderVictim(DrawContext context, TextRenderer textRenderer) {
        int centerX = context.getScaledWindowWidth() / 2;
        int y = context.getScaledWindowHeight() / 2 + VICTIM_LINE_OFFSET;
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("hud.sparkdlc.noose.strangling", NooseClientState.secondsLeft()),
                centerX, y, COUNTDOWN_COLOR);
        if (NooseClientState.isBeingRescued()) {
            context.drawCenteredTextWithShadow(textRenderer, Text.translatable("hud.sparkdlc.noose.being_rescued"),
                    centerX, y + LINE_HEIGHT, RESCUED_COLOR);
        } else {
            context.drawCenteredTextWithShadow(textRenderer, Text.translatable("hud.sparkdlc.noose.help"),
                    centerX, y + LINE_HEIGHT, HINT_COLOR);
        }
    }

    private static void renderRescueBar(DrawContext context, TextRenderer textRenderer) {
        int ticks = NooseClientState.rescueTicks();
        int filled = NooseClientRules.rescueSegments(ticks);
        Text label = Text.translatable("hud.sparkdlc.noose.rescuing");
        String filledBlocks = FILLED_BLOCK.repeat(filled);
        String emptyBlocks = EMPTY_BLOCK.repeat(NooseClientRules.RESCUE_SEGMENTS - filled);
        String time = String.format(Locale.ROOT, " %.1fs",
                Math.max(0, NooseRules.RESCUE_TICKS - ticks) / 20.0F);
        String open = " [";
        String close = "]";
        int width = textRenderer.getWidth(label) + textRenderer.getWidth(open + filledBlocks + emptyBlocks + close)
                + textRenderer.getWidth(time);
        int x = (context.getScaledWindowWidth() - width) / 2;
        int y = context.getScaledWindowHeight() - RESCUE_BAR_FROM_BOTTOM;
        x = draw(context, textRenderer, label, x, y, BAR_TEXT_COLOR);
        x = draw(context, textRenderer, Text.literal(open), x, y, BAR_TEXT_COLOR);
        if (!filledBlocks.isEmpty()) {
            x = draw(context, textRenderer, Text.literal(filledBlocks), x, y, FILLED_COLOR);
        }
        if (!emptyBlocks.isEmpty()) {
            x = draw(context, textRenderer, Text.literal(emptyBlocks), x, y, EMPTY_COLOR);
        }
        x = draw(context, textRenderer, Text.literal(close), x, y, BAR_TEXT_COLOR);
        draw(context, textRenderer, Text.literal(time), x, y, BAR_TEXT_COLOR);
    }

    private static int draw(DrawContext context, TextRenderer textRenderer, Text text, int x, int y, int color) {
        context.drawTextWithShadow(textRenderer, text, x, y, color);
        return x + textRenderer.getWidth(text);
    }
}
