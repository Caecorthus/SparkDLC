/*
 * Derived from StarRailExpress PriestHeavenClient and BroadcasterHud at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.priest;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestHeavenPhase;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.joml.Matrix4f;

import java.util.List;

/**
 * The sequence's full-screen HUD, the same for everyone (StarRailExpress {@code PriestHeavenClient#renderHud}): the
 * chanting countdown at the top during CHANTING; during ACCELERATING a clock face over the whole screen (disc, two
 * rings, 60 marks, three hands) that turns faster and faster, a golden flash, the round clock at the top and, in the
 * last 15 s, that clock big and shaking in the middle; in FINALE the stopped face and "time stop". For 10 s after the
 * conversion and after the start of the acceleration, the broadcast line in a dark box at the top (StarRailExpress
 * {@code BroadcasterHud}; never a chat line). Drawn from the module's {@code HudRenderCallback}, so it lies over the
 * rest of the HUD and F1 hides it.
 * 流程的全屏 HUD，所有人看到的都一样（StarRailExpress {@code PriestHeavenClient#renderHud}）：咏诵阶段顶部显示咏诵倒计时；加速阶段显示
 * 铺满屏幕、越转越快的钟面（圆盘、两道圆环、60 个刻度、三根指针）、金色闪光、顶部的对局时钟，最后 15 秒该时钟放大并在屏幕中央抖动；
 * 终章显示停住的钟面与“时间停止”。转变后与加速开始后的 10 秒内，顶部的深色底框中显示播报文字（StarRailExpress
 * {@code BroadcasterHud}；从不写入聊天栏）。由模块的 {@code HudRenderCallback} 绘制，因此位于其余 HUD 之上，按 F1 会隐藏。
 */
final class PriestHeavenHud {
    private PriestHeavenHud() {
    }

    static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        PriestHeavenPhase phase = PriestHeavenClient.phase();
        if (client.player == null || phase == PriestHeavenPhase.IDLE) {
            return;
        }
        TextRenderer font = client.textRenderer;
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float accelElapsed = PriestHeavenClient.accelElapsed(tickDelta);
        boolean lastSeconds = PriestHeavenViewRules.inLastSeconds(phase, accelElapsed);
        if (phase.cinematic()) {
            renderClockFace(context, width, height, PriestHeavenClient.clockAngle());
            if (phase == PriestHeavenPhase.ACCELERATING && !lastSeconds) {
                context.drawCenteredTextWithShadow(font,
                        PriestHeavenViewRules.formatTime(PriestHeavenClient.shownVisualTime()), width / 2, 16,
                        0xEEF4E4A6);
            }
            context.fill(0, 0, width, height, PriestHeavenViewRules.flashColor(phase, accelElapsed));
        }
        if (phase == PriestHeavenPhase.CHANTING) {
            context.drawCenteredTextWithShadow(font, Text.translatable("hud.sparkdlc.priest.chanting",
                    String.valueOf(PriestHeavenViewRules.chantSeconds(PriestHeavenClient.chantRemain()))),
                    width / 2, 18, PriestHeavenViewRules.CLOCK_COLOR);
        }
        if (lastSeconds) {
            renderDramaticTime(context, font, width, height, accelElapsed);
        } else if (phase == PriestHeavenPhase.FINALE) {
            context.drawCenteredTextWithShadow(font, Text.translatable("hud.sparkdlc.priest.time_stop"),
                    width / 2, height / 2 - 20, 0xFFFFFFFF);
        }
        Text broadcast = PriestHeavenClient.broadcast();
        if (broadcast != null) {
            renderBroadcast(context, font, width, broadcast, PriestHeavenViewRules.broadcastTop(phase, lastSeconds));
        }
    }

    /**
     * The broadcast banner (StarRailExpress {@code BroadcasterHud#renderBroadcast}, one message): the line wrapped at
     * 60 % of the screen, centred, on a half-transparent black box 4 px larger on every side.
     * 播报横幅（StarRailExpress {@code BroadcasterHud#renderBroadcast}，单条消息）：文字在屏幕宽度的 60% 处换行并居中，
     * 底下是四边各大 4 像素的半透明黑色底框。
     */
    private static void renderBroadcast(DrawContext context, TextRenderer font, int width, Text broadcast, int top) {
        List<OrderedText> lines = font.wrapLines(broadcast, (int) (width * PriestHeavenViewRules.BROADCAST_WIDTH_SHARE));
        if (lines.isEmpty()) {
            return;
        }
        int textWidth = 0;
        for (OrderedText line : lines) {
            textWidth = Math.max(textWidth, font.getWidth(line));
        }
        int step = font.fontHeight + PriestHeavenViewRules.BROADCAST_LINE_GAP;
        int textHeight = step * lines.size() - PriestHeavenViewRules.BROADCAST_LINE_GAP;
        int left = (width - textWidth) / 2;
        int padding = PriestHeavenViewRules.BROADCAST_PADDING;
        context.fill(left - padding, top - padding, left + textWidth + padding, top + textHeight + padding,
                PriestHeavenViewRules.BROADCAST_BACKGROUND);
        for (int i = 0; i < lines.size(); i++) {
            context.drawCenteredTextWithShadow(font, lines.get(i), width / 2, top + step * i, 0xFFFFFFFF);
        }
    }

    private static void renderClockFace(DrawContext context, int width, int height, float angle) {
        float cx = width / 2.0F;
        float cy = height / 2.0F;
        float radius = Math.min(cx, cy) - 22.0F;
        // Raw geometry: flush what the HUD has batched first, so the face lies over it. / 直接绘制几何：先提交 HUD 已缓存的内容。
        context.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Fans and strips wind either way on screen; draw both faces. / 扇形与条带在屏幕上的绕向不定；两面都绘制。
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();

        drawDisc(matrix, cx, cy, radius + 10.0F, 0x22000000);
        drawRing(matrix, cx, cy, radius - 8.0F, radius, 0xE6F4E4A6);
        drawRing(matrix, cx, cy, radius - 20.0F, radius - 16.0F, 0x88E8D48B);

        BufferBuilder marks = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        for (int i = 0; i < 60; i++) {
            double a = Math.toRadians(angle + i * 6.0);
            boolean major = i % 5 == 0;
            spoke(marks, matrix, cx, cy, a, major ? radius - 30.0F : radius - 14.0F, radius - 2.0F,
                    major ? 5.0F : 2.2F, major ? 0xF0F4E4A6 : 0x99E8D48B);
        }
        spoke(marks, matrix, cx, cy, Math.toRadians(angle * 0.03), 0.0F, radius * 0.46F, 7.0F, 0xF0FFFFFF);
        spoke(marks, matrix, cx, cy, Math.toRadians(angle * 0.2), 0.0F, radius * 0.68F, 4.4F, 0xF5F4E4A6);
        spoke(marks, matrix, cx, cy, Math.toRadians(angle), -14.0F, radius * 0.88F, 2.4F, 0xFFFFE08A);
        BufferRenderer.drawWithGlobalProgram(marks.end());

        drawDisc(matrix, cx, cy, 6.0F, 0xFFFFF4C8);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void drawDisc(Matrix4f matrix, float cx, float cy, float radius, int color) {
        BufferBuilder buffer = Tessellator.getInstance()
                .begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
        buffer.vertex(matrix, cx, cy, 0.0F).color(color);
        int segments = 64;
        for (int i = 0; i <= segments; i++) {
            double a = Math.PI * 2.0 * i / segments;
            buffer.vertex(matrix, cx + (float) Math.sin(a) * radius, cy - (float) Math.cos(a) * radius, 0.0F)
                    .color(color);
        }
        BufferRenderer.drawWithGlobalProgram(buffer.end());
    }

    private static void drawRing(Matrix4f matrix, float cx, float cy, float inner, float outer, int color) {
        BufferBuilder buffer = Tessellator.getInstance()
                .begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
        int segments = 96;
        for (int i = 0; i <= segments; i++) {
            double a = Math.PI * 2.0 * i / segments;
            float sin = (float) Math.sin(a);
            float cos = (float) Math.cos(a);
            buffer.vertex(matrix, cx + sin * inner, cy - cos * inner, 0.0F).color(color);
            buffer.vertex(matrix, cx + sin * outer, cy - cos * outer, 0.0F).color(color);
        }
        BufferRenderer.drawWithGlobalProgram(buffer.end());
    }

    /** One bar from {@code inner} to {@code outer} along {@code angle} (0 = up, clockwise). / 沿某角度的一根条（0 为上，顺时针）。 */
    private static void spoke(BufferBuilder buffer, Matrix4f matrix, float cx, float cy, double angle,
                              float inner, float outer, float width, int color) {
        float nx = (float) Math.sin(angle);
        float ny = (float) -Math.cos(angle);
        float px = -ny * width * 0.5F;
        float py = nx * width * 0.5F;
        float ix = cx + nx * inner;
        float iy = cy + ny * inner;
        float ox = cx + nx * outer;
        float oy = cy + ny * outer;
        buffer.vertex(matrix, ix - px, iy - py, 0.0F).color(color);
        buffer.vertex(matrix, ox - px, oy - py, 0.0F).color(color);
        buffer.vertex(matrix, ox + px, oy + py, 0.0F).color(color);
        buffer.vertex(matrix, ix + px, iy + py, 0.0F).color(color);
    }

    private static void renderDramaticTime(DrawContext context, TextRenderer font, int width, int height,
                                           float accelElapsed) {
        float intensity = PriestHeavenViewRules.dramaticIntensity(accelElapsed);
        float scale = PriestHeavenViewRules.dramaticScale(intensity);
        float angle = PriestHeavenClient.clockAngle();
        String time = PriestHeavenViewRules.formatTime(PriestHeavenClient.shownVisualTime());
        int cx = width / 2 + PriestHeavenViewRules.dramaticJitterX(angle, intensity);
        int cy = height / 2 - 10 + PriestHeavenViewRules.dramaticJitterY(angle, intensity);
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(cx, cy, 0.0F);
        matrices.scale(scale, scale, 1.0F);
        context.drawCenteredTextWithShadow(font, time, 1, -3, 0x88FF3030);
        context.drawCenteredTextWithShadow(font, time, -1, -5, 0x8830E0FF);
        context.drawCenteredTextWithShadow(font, time, 0, -4, 0xFFFFF4C8);
        matrices.pop();
        context.drawCenteredTextWithShadow(font, Text.translatable("hud.sparkdlc.priest.accel"),
                width / 2, cy + (int) (18 * Math.min(scale, 5.5F)), 0xFFFFE08A);
    }
}
