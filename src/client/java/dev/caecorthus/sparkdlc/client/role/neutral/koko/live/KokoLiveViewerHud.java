package dev.caecorthus.sparkdlc.client.role.neutral.koko.live;

import dev.caecorthus.sparkdlc.client.tablet.TabletHeldHud;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveFrame;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.util.UUID;

/**
 * The split-screen viewer window: a small panel on the right edge, vertically centred, playing the latest frame of the
 * stream this client watches ({@link KokoLiveClientState}) under a "Koko is live · game" title with a blinking red dot.
 * The server decides who receives frames (living split-screen holders and spectators, never the streamer); this only
 * draws what arrived, and never for the local player's own stream (she has the full screen). Hidden with F1, on the end
 * packet and after one second without frames; it stays drawn under an open screen such as the tablet. When the held
 * tablet card ({@link TabletHeldHud}) is up, the window moves to its left. Called by {@code KokoClient} only on a
 * confirmed SparkDLC server.
 * 分屏观看小窗：屏幕右缘垂直居中的小面板，在带闪烁红点的“可可直播中 · 游戏”标题下播放本客户端正在观看的直播的最新画面
 * （{@link KokoLiveClientState}）。谁能收到画面由服务端决定（存活的分屏持有者与旁观者，从不包括主播本人）；这里只绘制收到的
 * 内容，且从不为本地玩家自己的直播绘制（她有全屏界面）。按 F1、收到结束包或连续一秒没有画面时隐藏；打开平板等界面时仍在其下
 * 绘制。手持平板卡片（{@link TabletHeldHud}）显示时，小窗移到它的左侧。仅在已确认的 SparkDLC 服务器上由 {@code KokoClient}
 * 调用。
 */
public final class KokoLiveViewerHud {
    private static final int GAME_W = 120;
    private static final int GAME_H = 96;
    private static final int TITLE_H = 12;
    private static final int PAD = 3;
    private static final int MARGIN_RIGHT = 6;
    private static final int CARD_GAP = 6;
    private static final int PANEL = 0xC0101018;
    private static final int BORDER = 0xA0000000 | KokoRules.COLOR;
    private static final int LIVE_RED = 0xFFFF3B4A;
    private static final int TEXT = 0xFFEEF1F6;

    private KokoLiveViewerHud() {
    }

    public static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) {
            return;
        }
        KokoLiveFrame frame = KokoLiveClientState.viewerFrame();
        if (frame == null) {
            return;
        }
        TextRenderer textRenderer = client.textRenderer;
        int boxW = GAME_W + 2 * PAD;
        int boxH = TITLE_H + GAME_H + 2 * PAD;
        int right = context.getScaledWindowWidth() - MARGIN_RIGHT;
        if (TabletHeldHud.visible(client)) {
            right = context.getScaledWindowWidth() - TabletHeldHud.occupiedWidth() - CARD_GAP;
        }
        int x = right - boxW;
        int y = Math.max(2, (context.getScaledWindowHeight() - boxH) / 2);
        context.fill(x - 1, y - 1, x + boxW + 1, y + boxH + 1, BORDER);
        context.fill(x, y, x + boxW, y + boxH, PANEL);

        int textY = y + PAD + (TITLE_H - 8) / 2 - 1;
        boolean dotOn = (Util.getMeasuringTimeMs() / 500L) % 2L == 0L;
        context.fill(x + PAD, textY + 2, x + PAD + 4, textY + 6, dotOn ? LIVE_RED : 0xFF7A1C24);
        Text title = Text.translatable("hud.sparkdlc.koko.live.viewer.title",
                Text.translatable(frame.kind().translationKey()));
        String shown = textRenderer.trimToWidth(title.getString(), boxW - 2 * PAD - 7);
        context.drawTextWithShadow(textRenderer, shown, x + PAD + 7, textY, TEXT);

        KokoLiveRenderer.render(context, textRenderer, frame, x + PAD, y + PAD + TITLE_H, GAME_W, GAME_H,
                KokoLiveClientState.ticksSince(KokoLiveClientState.viewerFrameTick(), tickCounter.getTickDelta(false)));
    }
}
