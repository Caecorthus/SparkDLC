package dev.caecorthus.sparkdlc.client.round.mapreset;

import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;

/**
 * Lobby HUD line for the gradual map load: the percentage once a slower reset has been visible a moment, then a
 * "map loaded" line with the time it took, arriving quietly after a settle window and leaving on its own fade.
 * Everything here is presentation-only; nothing is drawn during a vote, the round start or its blackout, and a world
 * change or disconnect drops every latch.
 * 渐进式地图加载的大厅 HUD 行：较慢的重置显示片刻后给出百分比，随后"地图加载完成"行带上本次用时，在稳定窗口后
 * 安静出现、按自身淡出离开。这里的一切只影响展示；投票、开局与黑幕期间不绘制，切换世界或断开连接丢弃全部锁存。
 */
public final class MapResetHud {
    /** Wathe's lobby gold, so the line reads as part of its lobby HUD. / Wathe 大厅金色，使这一行与其大厅 HUD 一致。 */
    private static final int PROGRESS_COLOR = 0xFFC5A244;
    private static final int COMPLETE_COLOR = 0xFF55FF55;
    /** A restrained grey for the load-time line under the success text. / 成功文本下方用时行的克制灰色。 */
    private static final int DURATION_COLOR = 0xFF999999;
    private static final int BAR_TRACK_COLOR = 0x80000000;
    /**
     * Wathe's lobby HUD is translated to y=6; its lowest line is the voting keybind hint at +28 (9 px font), ending at
     * y=43. The idle lobby lines end higher (+20 → y=35). 48 leaves a 5 px gap in both phases.
     * Wathe 大厅 HUD 平移到 y=6；最低的一行是投票按键提示（+28，字高 9 像素），止于 y=43。
     * 普通大厅信息止于更高处（+20 → y=35）。取 48 可在两种阶段下都留出 5 像素间距。
     */
    private static final int TEXT_Y = 48;
    private static final int BAR_WIDTH = 100;
    private static final int BAR_HEIGHT = 2;
    private static final int BAR_GAP = 2;
    /** Gap between the success line and its load-time line. / 成功行与用时行之间的间距。 */
    private static final int DURATION_GAP = 3;

    private static final MapResetHudTiming TIMING = new MapResetHudTiming();
    /** The world the timing was fed from; a change discards it so no success crosses maps. / 时序数据来源的世界；切换即丢弃，成功提示不会串地图。 */
    private static ClientWorld tickedWorld;
    private static volatile boolean resetPending;

    // Render-thread cache so a steady percentage does not build a new Text every frame.
    // 渲染线程缓存：百分比不变时不必每帧新建 Text。
    private static Text cachedProgressText;
    private static int cachedProgressValue = -1;
    private static Text cachedSuccessText;
    private static Text cachedDurationText;
    private static long cachedDurationMillis = -1;

    private MapResetHud() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(MapResetHud::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetPending = true);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetPending = true);
        HudRenderCallback.EVENT.register(MapResetHud::render);
    }

    private static void tick(MinecraftClient client) {
        if (resetPending) {
            resetPending = false;
            forget();
        }
        ClientWorld world = client.world;
        if (world != tickedWorld) {
            forget();
            tickedWorld = world;
        }
        if (world == null || client.player == null) {
            return;
        }
        LobbyMapResetComponent reset = LobbyMapResetComponent.KEY.get(world.getScoreboard());
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        boolean suppressed = MapVotingComponent.KEY.get(world.getScoreboard()).isVotingActive()
                || game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE
                || game.getFade() > 0;
        TIMING.tick(suppressed ? -1 : reset.getProgress(), suppressed, reset.getLoadDurationMillis());
    }

    /** Drops the latch, the observation and every cached line. / 丢弃锁存、观察与全部文本缓存。 */
    private static void forget() {
        TIMING.reset();
        tickedWorld = null;
        cachedProgressText = null;
        cachedProgressValue = -1;
        cachedSuccessText = null;
        cachedDurationText = null;
        cachedDurationMillis = -1;
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        // Fabric draws this after the Tab list, unlike Wathe's lobby lines, so step aside while it is open.
        // Fabric 在 Tab 列表之后绘制此回调（Wathe 大厅文字在其下方），因此列表打开时让开。
        if (player == null || client.world == null || client.world != tickedWorld || client.options.hudHidden
                || client.options.playerListKey.isPressed()) {
            return;
        }
        MapResetHudTiming.Mode mode = TIMING.mode();
        if (mode == MapResetHudTiming.Mode.HIDDEN) {
            return;
        }

        TextRenderer renderer = client.textRenderer;
        int centerX = context.getScaledWindowWidth() / 2;
        if (mode == MapResetHudTiming.Mode.PROGRESS) {
            int progress = TIMING.progress();
            Text text = progressText(progress);
            context.drawTextWithShadow(renderer, text, centerX - renderer.getWidth(text) / 2, TEXT_Y, PROGRESS_COLOR);
            int barLeft = centerX - BAR_WIDTH / 2;
            int barTop = TEXT_Y + renderer.fontHeight + BAR_GAP;
            context.fill(barLeft, barTop, barLeft + BAR_WIDTH, barTop + BAR_HEIGHT, BAR_TRACK_COLOR);
            int filled = BAR_WIDTH * progress / 100;
            if (filled > 0) {
                context.fill(barLeft, barTop, barLeft + filled, barTop + BAR_HEIGHT, PROGRESS_COLOR);
            }
            return;
        }

        float alpha = TIMING.alpha(tickCounter.getTickDelta(false));
        int color = textColor(COMPLETE_COLOR, alpha);
        if (color == 0) {
            return;
        }
        Text text = successText();
        context.drawTextWithShadow(renderer, text, centerX - renderer.getWidth(text) / 2, TEXT_Y, color);
        long millis = TIMING.loadMillis();
        if (millis < 0) {
            return;
        }
        int durationColor = textColor(DURATION_COLOR, alpha);
        if (durationColor != 0) {
            Text duration = durationText(millis);
            context.drawTextWithShadow(renderer, duration, centerX - renderer.getWidth(duration) / 2,
                    TEXT_Y + renderer.fontHeight + DURATION_GAP, durationColor);
        }
    }

    /**
     * Vanilla turns near-zero text alpha opaque; skip those frames instead.
     * 原版会把接近零的文字透明度当作不透明；改为跳过这些帧。
     */
    static int textColor(int argb, float alpha) {
        int opacity = Math.round(Math.max(0, Math.min(1, alpha)) * (argb >>> 24));
        return opacity < 4 ? 0 : (opacity << 24) | (argb & 0xFFFFFF);
    }

    private static Text progressText(int progress) {
        if (cachedProgressText == null || cachedProgressValue != progress) {
            cachedProgressText = Text.translatableWithFallback(
                    "hud.sparkdlc.map_reset.progress", "Loading map %s%%", progress);
            cachedProgressValue = progress;
        }
        return cachedProgressText;
    }

    private static Text successText() {
        if (cachedSuccessText == null) {
            cachedSuccessText = Text.translatableWithFallback("hud.sparkdlc.map_reset.complete", "Map loaded");
        }
        return cachedSuccessText;
    }

    private static Text durationText(long millis) {
        if (cachedDurationText == null || cachedDurationMillis != millis) {
            String value = MapResetHudTiming.durationValue(millis);
            cachedDurationText = MapResetHudTiming.durationUnit(millis) == MapResetHudTiming.DurationText.MS
                    ? Text.translatableWithFallback("hud.sparkdlc.map_reset.duration.ms", "This map loaded in %s ms", value)
                    : Text.translatableWithFallback("hud.sparkdlc.map_reset.duration.seconds", "This map loaded in %s s", value);
            cachedDurationMillis = millis;
        }
        return cachedDurationText;
    }
}
