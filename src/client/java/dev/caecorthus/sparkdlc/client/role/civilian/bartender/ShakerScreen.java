package dev.caecorthus.sparkdlc.client.role.civilian.bartender;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderRules;
import dev.caecorthus.sparkdlc.role.civilian.bartender.ShakerScreenHandler;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

/**
 * Drag between the lit ends, then hold to pour. Only direction and press/release go to the server, never a score.
 * 拖动摇壶往返于亮起的两端，再按住倒酒。只把方向、按下和松开发给服务端，不上传成绩。
 */
public final class ShakerScreen extends HandledScreen<ShakerScreenHandler> {
    private static final Identifier BAR = SparkDLC.id("textures/gui/cocktail_shaker.png");
    private static final int CENTER = 128;
    private static final int TRAVEL = 60;
    private static final int GLASS_BOTTOM = 129;
    private static final int GLASS_HEIGHT = 48;
    private static final int GOLD = 0xFFFFD574;
    private static final int CREAM = 0xFFFFF5D1;
    private static final int MINT = 0xFFA3D7C9;
    private static final int CORAL = 0xFFFFA585;

    private boolean dragging;
    private int offset;
    private int strokes;
    private int retryTicks;
    private int pourKey = GLFW.GLFW_KEY_UNKNOWN;
    private int lastFill = ShakerScreenHandler.IDLE;

    private ShakerScreen(ShakerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        backgroundWidth = 256;
        backgroundHeight = 180;
    }

    public static void register() {
        HandledScreens.register(ShakerScreenHandler.TYPE, ShakerScreen::new);
    }

    @Override
    protected void handledScreenTick() {
        if (strokes != handler.strokes()) {
            strokes = handler.strokes();
            client.player.playSound(SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 0.7F, 0.9F + strokes * 0.1F);
        }
        if (retryTicks > 0) {
            retryTicks--;
        }
        if (shaking() && dragging) {
            tryStroke();
        }
        int fill = handler.fill();
        if (fill >= 0 && lastFill < 0) {
            client.player.playSound(SoundEvents.ITEM_BOTTLE_EMPTY, 0.6F, 0.85F);
        } else if (fill < ShakerScreenHandler.IDLE && fill != lastFill) {
            client.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), 0.6F, 0.7F);
        }
        lastFill = fill;
    }

    private boolean shaking() {
        return handler.strokes() < BartenderRules.SHAKES;
    }

    private void send(int action) {
        client.interactionManager.clickButton(handler.syncId, action);
    }

    private void tryStroke() {
        int side = offset < 0 ? ShakerScreenHandler.LEFT : ShakerScreenHandler.RIGHT;
        if (retryTicks == 0 && Math.abs(offset) >= TRAVEL && side == handler.nextSide()) {
            send(side);
            retryTicks = BartenderRules.STROKE_TICKS;
        }
    }

    private void drag(double mouseX) {
        offset = MathHelper.clamp((int) mouseX - x - CENTER, -TRAVEL, TRAVEL);
        tryStroke();
    }

    private void pour(int key) {
        if (pourKey == GLFW.GLFW_KEY_UNKNOWN && handler.fill() < 0) {
            pourKey = key;
            send(ShakerScreenHandler.POUR);
        }
    }

    private void release(int key) {
        if (pourKey == key) {
            pourKey = GLFW.GLFW_KEY_UNKNOWN;
            send(ShakerScreenHandler.RELEASE);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (shaking()) {
                dragging = true;
                drag(mx);
            } else {
                pour(button);
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging && shaking()) {
            drag(mx);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = false;
            release(button);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (shaking() && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            offset = key == GLFW.GLFW_KEY_LEFT ? -TRAVEL : TRAVEL;
            tryStroke();
            return true;
        }
        if (!shaking() && key == GLFW.GLFW_KEY_SPACE) {
            pour(key);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            release(key);
            return true;
        }
        return super.keyReleased(key, scan, modifiers);
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        sprite(context, x, y, 0, 0, backgroundWidth, backgroundHeight);
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        context.drawCenteredTextWithShadow(textRenderer,
                Language.getInstance().reorder(textRenderer.trimToWidth(title, 190)), CENTER, 15, GOLD);
        if (shaking()) {
            drawStrokes(context);
        } else {
            drawPour(context);
        }
    }

    private void drawStrokes(DrawContext context) {
        for (int side = 0; side < 2; side++) {
            int u = 102 + (handler.nextSide() == side ? 40 : 0) + side * 20;
            int left = 30 + side * 172;
            sprite(context, left, 70, u, 184, 14, 19);
            sprite(context, left + 10, 70, u, 184, 14, 19);
        }
        for (int i = 0; i < BartenderRules.SHAKES; i++) {
            sprite(context, 82 + i * 16, 120, i < handler.strokes() ? 119 : 103, 233, 13, 13);
        }
        shaker(context, CENTER + offset, 78, 18.0F * offset / TRAVEL);
        hint(context, "shake", 145, CREAM);
        hint(context, "keys", 158, MINT);
    }

    private void drawPour(DrawContext context) {
        int ticks = handler.fill();
        int surface = level(Math.max(0, ticks));
        boolean inBand = BartenderRules.inPourBand(ticks);
        if (ticks >= 0) {
            context.fill(148, 65, 153, surface, 0xFFFFBE49);
            context.fill(149, 65, 151, surface, 0xFFFFE9A4);
            int height = GLASS_BOTTOM - surface;
            if (height > 0) {
                sprite(context, 130, surface, 186, 232 - height, 40, height);
                context.fill(130, surface, 170, surface + 2, 0xFFFFF5A1);
            }
        }
        shaker(context, 117, 56, ticks >= 0 ? 106 : 72);
        boolean blending = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        sprite(context, 126, GLASS_BOTTOM - 53, 42, 184, 48, 60);
        if (!blending) {
            RenderSystem.disableBlend();
        }
        mark(context, BartenderRules.MIN_POUR_TICKS, inBand);
        mark(context, BartenderRules.MAX_POUR_TICKS, inBand);
        if (ticks == ShakerScreenHandler.TOO_LITTLE) {
            hint(context, "short", 145, CORAL);
        } else if (ticks == ShakerScreenHandler.TOO_MUCH || ticks > BartenderRules.MAX_POUR_TICKS) {
            hint(context, "over", 145, CORAL);
        } else {
            hint(context, inBand ? "release" : "target", 145, inBand ? GOLD : CREAM);
        }
        hint(context, "pour", 158, MINT);
    }

    private static int level(int ticks) {
        return GLASS_BOTTOM - ticks * GLASS_HEIGHT / BartenderRules.FULL_GLASS_TICKS;
    }

    private static void mark(DrawContext context, int ticks, boolean inBand) {
        int y = level(ticks);
        int color = inBand ? 0xFFFFF9CD : GOLD;
        context.fill(114, y, 127, y + 2, color);
        context.fill(173, y, 186, y + 2, color);
    }

    private static void shaker(DrawContext context, int x, int y, float angle) {
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x, y, 0);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(angle));
        sprite(context, -18, -36, 0, 182, 36, 72);
        matrices.pop();
    }

    private static void sprite(DrawContext context, int x, int y, int u, int v, int w, int h) {
        context.drawTexture(BAR, x, y, u, v, w, h, 256, 256);
    }

    private void hint(DrawContext context, String key, int y, int color) {
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("screen.sparkdlc.shaker." + key),
                CENTER, y, color);
    }
}
