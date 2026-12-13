package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/** Five by five lamps; each press flips a cross, all dark wins. / 5x5 灯阵；每次按动翻转十字，全灭即胜。 */
public final class LightsOutView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int size = s.getInt("size");
        int[] lit = s.getIntArray("lit");
        int gx = x + 180 - size * 27 / 2, gy = y + 52;
        for (int i = 0; i < size * size && i < lit.length; i++) {
            int cx = gx + (i % size) * 27, cy = gy + (i / size) * 27;
            c.fill(cx - 1, cy - 1, cx + 24, cy + 24, 0xFF666666);
            c.fill(cx, cy, cx + 23, cy + 23, lit[i] == 1 ? 0xFFE5C65C : 0xFF222222);
        }
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.lights_progress", s.getInt("moves"), s.getInt("limit")), x + 180, y + 42, 0xFFBBBBBB);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0) return false;
        int size = state.getInt("size");
        int gx = x + 180 - size * 27 / 2, gy = y + 52;
        int cx = (int) (mx - gx) / 27, cy = (int) (my - gy) / 27;
        if (cx < 0 || cx >= size || cy < 0 || cy >= size || mx < gx || my < gy) return false;
        ctx.send("toggle", cy * size + cx, 0);
        return true;
    }
}
