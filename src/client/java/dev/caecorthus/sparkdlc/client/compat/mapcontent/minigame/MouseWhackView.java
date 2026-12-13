package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/** Nine burrows; mice pop up and dive back, hits and misses count on the server. / 九个洞；老鼠探头又缩回，打中与打空都由服务端计数。 */
public final class MouseWhackView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        boolean[] up = new boolean[9];
        for (var tag : s.getList("mice", 10)) {
            var mouse = (NbtCompound) tag;
            int hole = mouse.getInt("hole");
            if (hole >= 0 && hole < 9) up[hole] = true;
        }
        for (int i = 0; i < 9; i++) {
            int hx = x + 62 + (i % 3) * 80, hy = y + 56 + (i / 3) * 44;
            c.fill(hx - 2, hy - 2, hx + 42, hy + 26, 0xFF666666);
            c.fill(hx, hy, hx + 40, hy + 24, 0xFF2B2118);
            if (up[i]) {
                c.fill(hx + 10, hy - 10, hx + 30, hy + 14, 0xFF9A7B5A);
                c.fill(hx + 13, hy - 6, hx + 16, hy - 3, 0xFF222222);
                c.fill(hx + 24, hy - 6, hx + 27, hy - 3, 0xFF222222);
            }
        }
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.whack_progress", s.getInt("correct"), s.getInt("goal")), x + 180, y + 44, 0xFFE0CC86);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0) return false;
        for (int i = 0; i < 9; i++) {
            int hx = x + 62 + (i % 3) * 80, hy = y + 56 + (i / 3) * 44;
            if (mx >= hx - 4 && mx < hx + 44 && my >= hy - 14 && my < hy + 26) {
                ctx.send("whack", i, 0);
                return true;
            }
        }
        return false;
    }
}
