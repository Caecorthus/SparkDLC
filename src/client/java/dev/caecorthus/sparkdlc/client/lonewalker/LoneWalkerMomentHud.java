package dev.caecorthus.sparkdlc.client.lonewalker;

import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerMomentManager;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;

/**
 * The Moment's own readout, pinned under the round timer: a label, a percentage, and a thin bar filling left to right.
 * <p>
 * 时刻自己的读数，钉在回合计时器下方：一行标签、一个百分比、一条从左往右填的细条。
 * <p>
 * The timer itself is already replaced upstream of this code ({@link LoneWalkerMomentManager#start} writes
 * {@code GameTimeComponent}), so this only adds the description the requirement asks for — every player except the
 * Lone Walker sees it, because the Lone Walker already reads the clock directly.
 * <p>
 * 计时器本身已由上游替换（{@link LoneWalkerMomentManager#start} 直接写入 {@code GameTimeComponent}），
 * 所以这里只补需求要的那行描述——除孤行者本人外所有人都看得到，因为孤行者直接读时钟。
 */
public final class LoneWalkerMomentHud {

    /** Vanilla's timer sits at y=6 with a 9px font; this clears it by a few pixels. / 原版计时器在 y=6、字高 9，这里让出几像素。 */
    private static final int TEXT_Y = 22;

    private static final int BAR_Y = 34;
    private static final int BAR_WIDTH = 120;
    private static final int BAR_HEIGHT = 3;

    /** Purgatory's own colour upstream, deep blood red. / 上游炼狱效果的颜色，深血红。 */
    private static final int FILTER_RGB = 0x8B0000;
    private static final float FILTER_MAX_ALPHA = 0.42F;
    /** Fraction of the moment spent ramping the filter up. / 用于把滤镜拉满的时间占比。 */
    private static final float FILTER_RAMP_END = 0.15F;
    /** Fraction of the moment spent fading it back out. / 用于把滤镜褪回去的时间占比。 */
    private static final float FILTER_FADE_START = 0.2F;

    private static final int TEXT_COLOR = 0xFFFFD0D0;
    private static final int BAR_FILL = 0xFFD03030;
    private static final int BAR_TRACK = 0x60FFFFFF;

    private static int cachedPercent = Integer.MIN_VALUE;
    private static Text cachedLabel;

    private LoneWalkerMomentHud() {
    }

    public static void register() {
        HudRenderCallback.EVENT.register(LoneWalkerMomentHud::render);
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        RefugeeComponent component = RefugeeComponent.KEY.getNullable(client.world);
        if (component == null || !component.isMomentActive()) {
            return;
        }
        float progress = LoneWalkerMomentManager.progress(client.world);
        drawBloodFilter(context, progress);
        int percent = Math.round(progress * 100.0F);
        TextRenderer renderer = client.textRenderer;
        int centerX = context.getScaledWindowWidth() / 2;

        Text label = labelFor(percent);
        context.drawTextWithShadow(renderer, label, centerX - renderer.getWidth(label) / 2, TEXT_Y, TEXT_COLOR);

        int left = centerX - BAR_WIDTH / 2;
        context.fill(left, BAR_Y, left + BAR_WIDTH, BAR_Y + BAR_HEIGHT, BAR_TRACK);
        int filled = Math.round(BAR_WIDTH * (percent / 100.0F));
        if (filled > 0) {
            context.fill(left, BAR_Y, left + filled, BAR_Y + BAR_HEIGHT, BAR_FILL);
        }
    }

    /**
     * The blood filter: a full-screen wash plus darkened top and bottom bands, ramping in fast and fading back out
     * before the clock ends — the same shape as StarRailExpress's overlay.
     * 血色滤镜：全屏染色加上下加深的暗角，开场快速拉满、结束前褪回——与 StarRailExpress 的叠层同一形状。
     */
    private static void drawBloodFilter(DrawContext context, float progress) {
        float ramp = Math.min(1.0F, progress / FILTER_RAMP_END);
        float fadeOut = Math.min(1.0F, (1.0F - progress) / FILTER_FADE_START);
        float alpha = FILTER_MAX_ALPHA * ramp * ramp * fadeOut;
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        if (a <= 1) {
            return;
        }
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        context.fill(0, 0, width, height, (a << 24) | FILTER_RGB);
        int edgeAlpha = Math.round(a * 0.75F);
        int bandHeight = Math.max(14, Math.round(height * 0.16F));
        int edgeColor = (edgeAlpha << 24) | FILTER_RGB;
        context.fill(0, 0, width, bandHeight, edgeColor);
        context.fill(0, height - bandHeight, width, height, edgeColor);
    }

    private static Text labelFor(int percent) {
        if (cachedLabel == null || cachedPercent != percent) {
            cachedPercent = percent;
            cachedLabel = Text.translatableWithFallback(
                    "hud.sparkwitch.lone_walker.moment", "Lone Walker Moment - %s%%", percent);
        }
        return cachedLabel;
    }
}
