package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/** The chopping board: guide lines ahead, the sweeping blade line, click to cut. / 砧板：前方参考线、扫动刀标线，点击下刀。 */
public final class SliceFoodView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int bx = x + 30, by = y + 64, width = 300;
        c.fill(bx - 4, by - 8, bx + width + 4, by + 66, 0xFF6B5B3E);
        c.fill(bx, by - 4, bx + width, by + 62, 0xFF8A7550);
        int[] lines = s.getIntArray("lines");
        int cut = s.getInt("cut"), cuts = Math.max(1, s.getInt("cuts"));
        for (int i = 0; i < lines.length; i++) {
            if (i < cut) continue;
            int lx = bx + lines[i];
            c.fill(lx - 1, by - 4, lx + 2, by + 62, i == cut ? 0xFFE0CC86 : 0x88E0CC86);
        }
        int cursor = s.getInt("cursor");
        c.fill(bx + cursor - 1, by - 10, bx + cursor + 2, by + 66, 0xFFFFFFFF);
        for (int i = 0; i < cuts; i++) {
            c.fill(x + 130 + i * 22, y + 142, x + 146 + i * 22, y + 150, i < cut ? 0xFF71BB76 : 0xFF444444);
        }
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.slice_progress", cut, cuts), x + 180, y + 46, 0xFFE0CC86);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0 || mx < x + 26 || mx > x + 338 || my < y + 50 || my > y + 134) return false;
        ctx.send("slice", 0, 0);
        return true;
    }
}
