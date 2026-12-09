package dev.caecorthus.sparkdlc.client.lonewalker;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerMomentRules;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * The client half of the Lone Walker Moment, driven only by the synced Moment window of {@link RefugeeComponent}: the
 * readout under the round timer (a label with the percentage and a thin bar), the blood filter, and the music.
 * The percentage is {@code (now - start) / (end - start)} with end = start + 150 s, so it reaches 100 % at the timeout
 * whatever the round clock says.
 * <p>
 * The music plays on every client while the Moment runs (not attenuated, AMBIENT: Wathe locks MUSIC) and stops the tick
 * the window closes, so the rewind, a Lone Walker win and the round end all stop it the same way.
 * 孤行者时刻的客户端部分，只由 {@link RefugeeComponent} 同步的时刻时间窗驱动：回合计时器下方的读数（带百分比的标签与一条细进度条）、
 * 血色滤镜与音乐。百分比为 {@code (now - start) / (end - start)}，end = start + 150 秒，因此无论回合时钟如何，它都在超时时到达
 * 100%。音乐在时刻进行期间于每个客户端播放（无衰减，AMBIENT：Wathe 锁定了 MUSIC），时间窗关闭的那一 tick 停止，因此回溯、孤行者
 * 获胜与对局结束都以同样方式停止它。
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
    private static @Nullable SoundInstance music;

    private LoneWalkerMomentHud() {
    }

    public static void register() {
        HudRenderCallback.EVENT.register(LoneWalkerMomentHud::render);
        ClientTickEvents.END_CLIENT_TICK.register(LoneWalkerMomentHud::tickMusic);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> setMusic(client, false));
    }

    private static void tickMusic(MinecraftClient client) {
        setMusic(client, client.world != null && RefugeeComponent.get(client.world).isMomentActive());
    }

    private static void setMusic(MinecraftClient client, boolean playing) {
        if (playing && music == null) {
            music = new PositionedSoundInstance(SparkDlcSounds.LONE_WALKER_MUSIC.getId(), SoundCategory.AMBIENT,
                    1.0F, 1.0F, SoundInstance.createRandom(), false, 0, SoundInstance.AttenuationType.NONE,
                    0.0, 0.0, 0.0, true);
            client.getSoundManager().play(music);
        } else if (!playing && music != null) {
            client.getSoundManager().stop(music);
            music = null;
        }
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden) {
            return;
        }
        RefugeeComponent component = RefugeeComponent.get(client.world);
        if (!component.isMomentActive()) {
            return;
        }
        float progress = LoneWalkerMomentRules.progress(client.world.getTime(),
                component.momentStartTick(), component.momentEndTick());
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
     * before the timeout — the same shape as StarRailExpress's overlay.
     * 血色滤镜：全屏染色加上下加深的暗角，开场快速拉满、超时前褪回——与 StarRailExpress 的叠层同一形状。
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
            cachedLabel = Text.translatable("hud.sparkdlc.lone_walker.moment", percent);
        }
        return cachedLabel;
    }
}
