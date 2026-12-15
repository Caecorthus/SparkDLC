package dev.caecorthus.sparkdlc.client.codex.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** 暖色（焦糖 / 金）配色与绘制工具。 */
public final class Theme {

    public static final int BG_TOP = 0xF0140F0B;
    public static final int BG_BOTTOM = 0xF01C1510;
    public static final int PANEL = 0xF0211915;
    public static final int BORDER = 0xFF4C3B2C;
    public static final int CARD = 0xFF2A201A;
    public static final int CARD_HOVER = 0xFF3C2E23;
    public static final int CARD_SUNK = 0xFF17110D;
    public static final int ACCENT = 0xFFF2B04A;
    public static final int ACCENT_SOFT = 0xFFB98A3C;
    public static final int TEXT = 0xFFF0E4D6;
    public static final int TEXT_DIM = 0xFFA38E7B;
    public static final int OK = 0xFF86D08C;
    public static final int DANGER = 0xFFE4665E;

    private Theme() {
    }

    public static TextRenderer font() {
        return MinecraftClient.getInstance().textRenderer;
    }

    public static void backdrop(DrawContext ctx) {
        ctx.fillGradient(0, 0, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), BG_TOP, BG_BOTTOM);
    }

    public static void fillRounded(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        for (int dy = 0; dy < r; dy++) {
            int cut = r - (int) Math.round(Math.sqrt(Math.max(0.0, (double) r * r - (double) (r - dy - 1) * (r - dy - 1))));
            ctx.fill(x + cut, y + dy, x + w - cut, y + dy + 1, color);
            ctx.fill(x + cut, y + h - dy - 1, x + w - cut, y + h - dy, color);
        }
        if (h - 2 * r > 0) {
            ctx.fill(x, y + r, x + w, y + h - r, color);
        }
    }

    public static void panel(DrawContext ctx, int x, int y, int w, int h) {
        fillRounded(ctx, x + 1, y + 2, w, h, 8, 0x55000000);
        fillRounded(ctx, x, y, w, h, 8, BORDER);
        fillRounded(ctx, x + 1, y + 1, w - 2, h - 2, 7, PANEL);
        ctx.fillGradient(x + 8, y + 1, x + w - 8, y + 3, 0x33F2B04A, 0x00F2B04A);
    }

    public static void card(DrawContext ctx, int x, int y, int w, int h, int color) {
        fillRounded(ctx, x, y, w, h, 4, color);
    }

    public static void outline(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x + 4, y, x + w - 4, y + 1, color);
        ctx.fill(x + 4, y + h - 1, x + w - 4, y + h, color);
        ctx.fill(x, y + 4, x + 1, y + h - 4, color);
        ctx.fill(x + w - 1, y + 4, x + w, y + h - 4, color);
    }

    public static void text(DrawContext ctx, String s, int x, int y, int color) {
        ctx.drawTextWithShadow(font(), Text.literal(s), x, y, color);
    }

    public static void textRight(DrawContext ctx, String s, int rightX, int y, int color) {
        ctx.drawTextWithShadow(font(), Text.literal(s), rightX - font().getWidth(s), y, color);
    }

    public static void textClipped(DrawContext ctx, String s, int x, int y, int maxWidth, int color) {
        String out = s;
        if (font().getWidth(out) > maxWidth) {
            while (out.length() > 1 && font().getWidth(out + "…") > maxWidth) {
                out = out.substring(0, out.length() - 1);
            }
            out = out + "…";
        }
        text(ctx, out, x, y, color);
    }
}
