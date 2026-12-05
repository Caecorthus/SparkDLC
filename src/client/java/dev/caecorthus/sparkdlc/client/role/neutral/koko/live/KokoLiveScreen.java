package dev.caecorthus.sparkdlc.client.role.neutral.koko.live;

import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveFrame;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveInput;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveCloseC2SPayload;
import dev.caecorthus.sparkdlc.role.neutral.koko.net.KokoLiveInputC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * Koko's live screen: her stream's minigame, opened by the server's {@code koko_live_open} for one session and fed by
 * its {@code koko_live_frame}s. Presentation and input only: the arrow keys and WASD (and her movement key bindings)
 * become {@link KokoLiveInput} bits, sent as {@link KokoLiveInputC2SPayload} whenever a key is pressed (that key's bit
 * as the edge) or the held mask changes; the server simulates the game and decides the outcome. Leaving the screen any
 * way but the server's end packet (Esc, the close button, another screen replacing it, a disconnect) sends one
 * {@link KokoLiveCloseC2SPayload}: the server ends the stream as CLOSED (no traffic, the 30 s cooldown). Held keys are
 * released when the window loses focus, so the game never sees a key stuck down. Does not pause the game: the world
 * goes on around her while she streams, but she stands still: while the screen is open her body runs on a
 * {@link FrozenInput}, so a mod that passes movement keys through open screens (InvMove) cannot walk her with WASD.
 * 可可的直播界面：她直播的小游戏，由服务端针对某个会话的 {@code koko_live_open} 打开，并由其 {@code koko_live_frame} 持续
 * 喂入画面。只负责展示与输入：方向键与 WASD（以及她的移动键位）转换为 {@link KokoLiveInput} 位，每当有键按下（该键的位作为
 * 边沿）或按住掩码变化时以 {@link KokoLiveInputC2SPayload} 发送；游戏由服务端模拟并判定结果。除服务端结束包外以任何方式离开
 * 本界面（Esc、关闭按钮、被其他界面替换、断开连接）都会发送一次 {@link KokoLiveCloseC2SPayload}：服务端以 CLOSED 结束直播
 * （没有流量，进入 30 秒冷却）。窗口失去焦点时松开所有按住的键，游戏不会看到卡住的按键。不暂停游戏：她直播时世界照常运转，
 * 但她站着不动：界面打开期间她的本体使用 {@link FrozenInput}，让在界面中透传移动键的模组（InvMove）无法用 WASD 让她走动。
 */
public final class KokoLiveScreen extends Screen {
    private static final String KEY = "screen.sparkdlc.koko.live.";
    private static final int PAD = 8;
    private static final int HEADER_H = 14;
    private static final int GAP = 4;
    private static final int LINE_H = 10;
    private static final int BUTTON_W = 110;
    private static final int BUTTON_H = 20;
    private static final int MAX_GAME_W = 300;
    private static final int MIN_GAME_W = 120;
    private static final int MAX_GAME_H = 210;
    private static final int MIN_GAME_H = 60;
    private static final int SCREEN_MARGIN = 8;

    private static final int DIM = 0x66000000;
    private static final int PANEL = 0xF0101018;
    private static final int BORDER = 0xFF000000 | KokoRules.COLOR;
    private static final int LIVE_RED = 0xFFFF3B4A;
    private static final int HARD_TAG = 0xFFD92B45;
    private static final int TEXT = 0xFFEEF1F6;
    private static final int TEXT_2 = 0xFFB8BCC8;
    private static final int TEXT_3 = 0xFF80869A;

    private final int sessionId;
    private final KokoLiveHeldKeys keys = new KokoLiveHeldKeys();
    private KokoLiveFrame frame;
    private long frameTick;
    // Set once the close request went out or the server ended the session; guards "exactly once".
    // 关闭请求已发出或服务端已结束会话时置位；保证“只发送一次”。
    private boolean closed;
    // Her own input while the screen froze her body; null when not frozen. 界面冻结本体时她原本的输入；未冻结时为 null。
    private @Nullable Input savedInput;

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int gameW;
    private int gameH;

    public KokoLiveScreen(int sessionId, KokoLiveFrame frame) {
        super(Text.translatable(KEY + "title"));
        this.sessionId = sessionId;
        this.frame = frame;
        this.frameTick = KokoLiveClientState.clientTicks();
    }

    public int sessionId() {
        return sessionId;
    }

    /** A frame of this session from the server. / 服务端发来的本会话的一帧画面。 */
    public void acceptFrame(KokoLiveFrame next) {
        frame = next;
        frameTick = KokoLiveClientState.clientTicks();
    }

    /**
     * The server ended this session (end packet): close without sending a close request back.
     * 服务端已结束本会话（结束包）：关闭界面，不再回发关闭请求。
     */
    public void endByServer() {
        closed = true;
        if (client != null && client.currentScreen == this) {
            client.setScreen(null);
        }
    }

    // ============================================================================================ layout

    @Override
    protected void init() {
        int chrome = PAD + HEADER_H + GAP + GAP + LINE_H + LINE_H + GAP + BUTTON_H + 2 + LINE_H + PAD;
        gameW = Math.max(MIN_GAME_W, Math.min(MAX_GAME_W, width - 2 * (PAD + SCREEN_MARGIN)));
        gameH = Math.max(MIN_GAME_H, Math.min(MAX_GAME_H, height - 2 * SCREEN_MARGIN - chrome));
        panelW = gameW + 2 * PAD;
        panelH = chrome + gameH;
        panelX = (width - panelW) / 2;
        panelY = Math.max(SCREEN_MARGIN / 2, (height - panelH) / 2);
        addDrawableChild(ButtonWidget.builder(Text.translatable(KEY + "close"), button -> close())
                .dimensions(panelX + (panelW - BUTTON_W) / 2, buttonY(), BUTTON_W, BUTTON_H)
                .build());
    }

    private int gameX() {
        return panelX + PAD;
    }

    private int gameY() {
        return panelY + PAD + HEADER_H + GAP;
    }

    private int descY() {
        return gameY() + gameH + GAP;
    }

    private int buttonY() {
        return descY() + 2 * LINE_H + GAP;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /**
     * Freezes her body once the screen is shown ({@code onDisplayed} runs once, unlike {@code init}, which a resize repeats).
     * 界面显示后冻结她的本体（{@code onDisplayed} 只运行一次，不像 {@code init} 会因窗口缩放重复运行）。
     */
    @Override
    public void onDisplayed() {
        super.onDisplayed();
        ClientPlayerEntity player = client == null ? null : client.player;
        if (player != null && savedInput == null && !(player.input instanceof FrozenInput)) {
            savedInput = player.input;
            player.input = new FrozenInput();
        }
    }

    /** Gives her own input back, if ours is still installed. / 若仍是本界面装上的输入，则还给她原本的输入。 */
    private void unfreeze() {
        ClientPlayerEntity player = client == null ? null : client.player;
        if (player != null && savedInput != null && player.input instanceof FrozenInput) {
            player.input = savedInput;
        }
        savedInput = null;
    }

    // ============================================================================================ lifecycle

    @Override
    public void tick() {
        super.tick();
        // Focus lost (alt-tab, an OS dialog): key releases would never arrive, so release everything now.
        // 失去焦点（切换窗口、系统对话框）时收不到按键松开事件，因此立即全部松开。
        if (client != null && !client.isWindowFocused() && keys.releaseAll()) {
            sendInput(0);
        }
    }

    /**
     * Any removal but the server's end (Esc, the close button, a replacing screen, a disconnect) closes the stream.
     * 除服务端结束外的任何移除（Esc、关闭按钮、被替换、断开连接）都会关闭直播。
     */
    @Override
    public void removed() {
        keys.releaseAll();
        unfreeze();
        if (!closed) {
            closed = true;
            if (ClientPlayNetworking.canSend(KokoLiveCloseC2SPayload.ID)) {
                ClientPlayNetworking.send(new KokoLiveCloseC2SPayload(sessionId));
            }
        }
        super.removed();
    }

    // ============================================================================================ input

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Before super: the arrow keys would otherwise move widget focus. 先于 super：否则方向键会移动控件焦点。
        int bit = bitFor(keyCode, scanCode);
        if (bit != 0) {
            if (keys.press(keyCode, bit)) {
                sendInput(bit);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (bitFor(keyCode, scanCode) != 0) {
            if (keys.release(keyCode)) {
                sendInput(0);
            }
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    /** The held mask plus the edge of the key just pressed (0 for a release). / 按住掩码加上刚按下键的边沿（松开时为 0）。 */
    private void sendInput(int pressed) {
        if (closed || !ClientPlayNetworking.canSend(KokoLiveInputC2SPayload.ID)) {
            return;
        }
        ClientPlayNetworking.send(new KokoLiveInputC2SPayload(sessionId, (byte) keys.mask(), (byte) pressed));
    }

    /**
     * The arrow keys and WASD by key code, plus her movement key bindings (other keyboard layouts, rebound keys).
     * 方向键与 WASD 按键码，以及她的移动键位（其他键盘布局、改过的键位）。
     */
    private int bitFor(int keyCode, int scanCode) {
        switch (keyCode) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> {
                return KokoLiveInput.UP;
            }
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> {
                return KokoLiveInput.DOWN;
            }
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> {
                return KokoLiveInput.LEFT;
            }
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> {
                return KokoLiveInput.RIGHT;
            }
            default -> {
            }
        }
        if (client == null) {
            return 0;
        }
        GameOptions options = client.options;
        if (options.forwardKey.matchesKey(keyCode, scanCode)) {
            return KokoLiveInput.UP;
        }
        if (options.backKey.matchesKey(keyCode, scanCode)) {
            return KokoLiveInput.DOWN;
        }
        if (options.leftKey.matchesKey(keyCode, scanCode)) {
            return KokoLiveInput.LEFT;
        }
        if (options.rightKey.matchesKey(keyCode, scanCode)) {
            return KokoLiveInput.RIGHT;
        }
        return 0;
    }

    // ============================================================================================ render

    /** No vanilla blur: a light dim, then the panel; the close button draws on top. 不使用原版模糊：浅色遮罩后绘制面板，关闭按钮在其上。 */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, DIM);
        context.fill(panelX - 1, panelY - 1, panelX + panelW + 1, panelY + panelH + 1, BORDER);
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, PANEL);
        renderHeader(context);
        float tickDelta = client == null ? 0f : client.getRenderTickCounter().getTickDelta(false);
        KokoLiveRenderer.render(context, textRenderer, frame, gameX(), gameY(), gameW, gameH,
                KokoLiveClientState.ticksSince(frameTick, tickDelta));
        int centerX = panelX + panelW / 2;
        int maxWidth = panelW - 2 * PAD;
        String kind = frame.kind().name().toLowerCase(Locale.ROOT);
        drawCentered(context, Text.translatable(KEY + "desc." + kind), centerX, descY(), maxWidth, TEXT_2);
        drawCentered(context, Text.translatable(KEY + "controls"), centerX, descY() + LINE_H, maxWidth, TEXT_3);
        drawCentered(context, Text.translatable(KEY + "close_hint", KokoRules.COOLDOWN_TICKS / 20), centerX,
                buttonY() + BUTTON_H + 2, maxWidth, TEXT_3);
    }

    /** Blinking live dot, the game name, a HARD tag when hard, "LIVE" on the right. 闪烁的直播圆点、游戏名、困难标签与右侧“直播中”。 */
    private void renderHeader(DrawContext context) {
        int x = panelX + PAD;
        int textY = panelY + PAD + (HEADER_H - 8) / 2;
        boolean dotOn = (Util.getMeasuringTimeMs() / 500L) % 2L == 0L;
        context.fill(x, textY + 1, x + 6, textY + 7, dotOn ? LIVE_RED : 0xFF7A1C24);
        x += 10;
        Text live = Text.translatable(KEY + "live");
        int liveWidth = textRenderer.getWidth(live);
        int right = panelX + panelW - PAD;
        context.drawTextWithShadow(textRenderer, live, right - liveWidth, textY, LIVE_RED);
        Text name = Text.translatable(frame.kind().translationKey());
        Text hard = Text.translatable(KEY + "hard");
        int hardWidth = frame.hard() ? textRenderer.getWidth(hard) + 8 : 0;
        int nameRoom = Math.max(0, right - liveWidth - 8 - hardWidth - x);
        String shown = textRenderer.trimToWidth(name.getString(), nameRoom);
        context.drawTextWithShadow(textRenderer, shown, x, textY, TEXT);
        if (frame.hard()) {
            int tagX = x + textRenderer.getWidth(shown) + 6;
            context.fill(tagX, textY - 2, tagX + hardWidth - 2, textY + 9, HARD_TAG);
            context.drawText(textRenderer, hard, tagX + 3, textY, 0xFFFFFFFF, false);
        }
    }

    private void drawCentered(DrawContext context, Text text, int centerX, int y, int maxWidth, int color) {
        String line = textRenderer.trimToWidth(text.getString(), maxWidth);
        context.drawTextWithShadow(textRenderer, line, centerX - textRenderer.getWidth(line) / 2, y, color);
    }

    /**
     * Zero-movement input for her body while she streams: no walking, jumping or sneaking. Plain {@link Input}, not
     * {@code KeyboardInput}, so the hooks on {@code KeyboardInput#tick} never see it.
     * 直播期间她本体的零移动输入：不走动、不跳跃、不潜行。继承普通 {@link Input} 而非 {@code KeyboardInput}，因此
     * {@code KeyboardInput#tick} 上的钩子不会作用于它。
     */
    private static final class FrozenInput extends Input {
        private FrozenInput() {
            clear();
        }

        @Override
        public void tick(boolean slowDown, float slowDownFactor) {
            clear();
        }

        private void clear() {
            movementForward = 0.0F;
            movementSideways = 0.0F;
            pressingForward = false;
            pressingBack = false;
            pressingLeft = false;
            pressingRight = false;
            jumping = false;
            sneaking = false;
        }
    }
}
