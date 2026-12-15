package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/** Eight numbered tiles around the hole; clicking a neighbour of the gap slides it in. / 八块数字滑块围着空格；点击空格邻块使其滑入。 */
public final class SlidePuzzleView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int size = s.getInt("size");
        int[] tiles = s.getIntArray("tiles");
        int cell = 40;
        int gx = x + 180 - size * cell / 2, gy = y + 50;
        c.fill(gx - 3, gy - 3, gx + size * cell + 3, gy + size * cell + 3, 0xFF666666);
        c.fill(gx, gy, gx + size * cell, gy + size * cell, 0xFF161616);
        for (int i = 0; i < size * size && i < tiles.length; i++) {
            if (tiles[i] == size * size - 1) continue;
            int cx = gx + (i % size) * cell, cy = gy + (i / size) * cell;
            c.fill(cx + 1, cy + 1, cx + cell - 1, cy + cell - 1, MinigameView.color(tiles[i]));
            c.drawCenteredTextWithShadow(text, Text.literal(Integer.toString(tiles[i] + 1)), cx + cell / 2, cy + cell / 2 - 4, 0xFF222222);
        }
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.puzzle_progress", s.getInt("moves"), s.getInt("limit")), x + 180, y + 40, 0xFFBBBBBB);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0) return false;
        int size = state.getInt("size");
        int cell = 40;
        int gx = x + 180 - size * cell / 2, gy = y + 50;
        int cx = (int) (mx - gx) / cell, cy = (int) (my - gy) / cell;
        if (mx < gx || my < gy || cx < 0 || cx >= size || cy < 0 || cy >= size) return false;
        ctx.send("slide", cy * size + cx, 0);
        return true;
    }
}
