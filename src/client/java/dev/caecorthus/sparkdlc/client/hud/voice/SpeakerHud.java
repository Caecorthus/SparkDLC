package dev.caecorthus.sparkdlc.client.hud.voice;

import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHud;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;

/**
 * Left-centred speaking rows with Tab-sized faces, short names and a static speaker icon.
 * 屏幕左侧居中的说话行：Tab 列表大小的头像、截短的名字与静态喇叭图标。
 */
public final class SpeakerHud {
    private static final SpeakerHudLayout.Animation ANIMATION = new SpeakerHudLayout.Animation();
    private static final Map<UUID, SpeakerHudClient.Row> PRESENTED = new LinkedHashMap<>();
    private static long lastFrame;

    private SpeakerHud() { }

    static void clear() {
        ANIMATION.clear();
        PRESENTED.clear();
        lastFrame = 0;
    }

    static void register() {
        HudRenderCallback.EVENT.register(SpeakerHud::render);
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.options.hudHidden || client.currentScreen != null
                || client.options.playerListKey.isPressed() || !SparkDlcServerConnection.isConfirmedServer()
                || !SparkDlcClientSettings.voiceSpeakerHud() || !SpeakerHudClient.activePlayer(client)) {
            clear();
            return;
        }
        List<SpeakerHudClient.Row> rows = SpeakerHudClient.rows();
        if (rows.isEmpty() && PRESENTED.isEmpty()) {
            lastFrame = 0;
            return;
        }
        int desiredWidth = 44;
        for (var row : rows) desiredWidth = Math.max(desiredWidth,
                client.textRenderer.getWidth(SpeakerHudLayout.displayName(row.name().getString())) + SpeakerHudLayout.ROW_PADDING);
        var layout = SpeakerHudLayout.fit(context.getScaledWindowWidth(), context.getScaledWindowHeight(),
                TopLeftHud.layout().maxBottom() + 5, rows.size(), desiredWidth);
        List<SpeakerHudLayout.Animation.Target> targets = new ArrayList<>(rows.size());
        Set<UUID> current = new HashSet<>();
        Set<UUID> overflow = new HashSet<>();
        for (int i = layout.count(); i < rows.size(); i++) overflow.add(rows.get(i).identity());
        for (int i = 0; i < layout.count(); i++) {
            var row = rows.get(i);
            current.add(row.identity());
            PRESENTED.put(row.identity(), row);
            int width = SpeakerHudLayout.rowWidth(client.textRenderer.getWidth(
                    SpeakerHudLayout.displayName(row.name().getString())), layout.width());
            targets.add(new SpeakerHudLayout.Animation.Target(row.identity(), layout.rowX(i), layout.rowY(i), width));
        }
        // Eligibility changes remove identity immediately; an ordinary pause in speech can finish its exit animation.
        var previous = PRESENTED.entrySet().iterator();
        while (previous.hasNext()) {
            var entry = previous.next();
            if (overflow.contains(entry.getKey())
                    || !current.contains(entry.getKey()) && !SpeakerHudClient.mayAnimateExit(entry.getValue())) {
                ANIMATION.discard(entry.getKey());
                previous.remove();
            }
        }
        long now = System.nanoTime();
        double elapsed = lastFrame == 0 ? 0 : (now - lastFrame) / 1_000_000_000.0;
        lastFrame = now;
        Set<UUID> retained = new HashSet<>();
        context.enableScissor(0, TopLeftHud.layout().maxBottom() + 3,
                context.getScaledWindowWidth(), context.getScaledWindowHeight() - 28);
        try {
            for (var frame : ANIMATION.update(targets, elapsed)) {
                retained.add(frame.identity());
                SpeakerHudClient.Row row = PRESENTED.get(frame.identity());
                if (row != null) draw(context, row, frame);
            }
        } finally {
            context.disableScissor();
        }
        PRESENTED.keySet().retainAll(retained);
    }

    private static void draw(DrawContext context, SpeakerHudClient.Row row, SpeakerHudLayout.Animation.Frame frame) {
        if (frame.opacity() < 0.005f || frame.width() < 36) return;
        var font = MinecraftClient.getInstance().textRenderer;
        int width = Math.round(frame.width());
        context.getMatrices().push();
        context.getMatrices().translate(frame.x(), frame.y(), 0);
        context.setShaderColor(1, 1, 1, frame.opacity());
        try {
            background(context, -2, -2, width, SpeakerHudLayout.ROW_HEIGHT - 1);
            PlayerSkinDrawer.draw(context, row.skin(), 1, 0, SpeakerHudLayout.HEAD_SIZE);
            String name = InventoryCardPaint.ellipsize(font,
                    SpeakerHudLayout.displayName(row.name().getString()), width - SpeakerHudLayout.ROW_PADDING);
            context.drawTextWithShadow(font, Text.literal(name), 13, 0, 0xFF000000 | row.color());
            speaker(context, width - 12, 0);
        } finally {
            context.setShaderColor(1, 1, 1, 1);
            context.getMatrices().pop();
        }
    }

    private static void background(DrawContext context, int x, int y, int width, int height) {
        for (int band = 0; band < 8; band++) {
            int left = x + band * width / 8;
            int right = x + (band + 1) * width / 8;
            int top = (48 - band * 5) << 24 | 0x172433;
            int bottom = (30 - band * 3) << 24 | 0x101B29;
            context.fillGradient(left, y + 1, right, y + height - 1, top, bottom);
        }
        context.fill(x, y + 1, x + 1, y + height - 1, 0x50A3BBCD);
    }

    private static void speaker(DrawContext context, int x, int y) {
        int color = 0xFFC2D7C9;
        context.fill(x, y + 2, x + 2, y + 5, color);
        context.fill(x + 2, y + 1, x + 3, y + 6, color);
        context.fill(x + 3, y, x + 4, y + 7, color);
        context.fill(x + 5, y + 1, x + 6, y + 2, color);
        context.fill(x + 6, y + 2, x + 7, y + 5, color);
        context.fill(x + 5, y + 5, x + 6, y + 6, color);
    }
}
