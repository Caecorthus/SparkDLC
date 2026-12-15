package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;

/** The channel bed with scattered debris pieces to scrub away one click each. / 渠底散落的碎屑，每块点击一次刷除。 */
public final class CleanDebrisView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int bx = x + 20, by = y + 48;
        c.fill(bx, by, bx + 320, by + 140, 0xFF2E3230);
        for (int stripe = 0; stripe < 5; stripe++) c.fill(bx, by + 8 + stripe * 28, bx + 320, by + 10 + stripe * 28, 0xFF3A403D);
        int[] xs = s.getIntArray("xs"), ys = s.getIntArray("ys"), kinds = s.getIntArray("kinds"), cleared = s.getIntArray("cleared");
        for (int i = 0; i < xs.length; i++) {
            if (i < cleared.length && cleared[i] == 1) continue;
            int dx = bx + xs[i], dy = by + ys[i];
            int shade = i < kinds.length ? new int[]{0xFF6B5B3E, 0xFF556644, 0xFF6E4F4F}[kinds[i] % 3] : 0xFF6B5B3E;
            c.fill(dx, dy, dx + 10, dy + 7, shade);
            c.fill(dx + 2, dy - 2, dx + 6, dy, shade);
        }
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0) return false;
        int bx = x + 20, by = y + 48;
        int[] xs = state.getIntArray("xs"), ys = state.getIntArray("ys"), cleared = state.getIntArray("cleared");
        for (int i = 0; i < xs.length; i++) {
            if (i < cleared.length && cleared[i] == 1) continue;
            int dx = bx + xs[i], dy = by + ys[i];
            if (mx >= dx - 4 && mx < dx + 14 && my >= dy - 4 && my < dy + 11) {
                ctx.send("clean", i, 0);
                return true;
            }
        }
        return false;
    }
}
