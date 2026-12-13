package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;

/** Boxes on the belt, three colour bins below: pick a box, then its bin. / 传送带上的箱子与下方三个颜色货位：先点箱子，再点货位。 */
public final class BoxSortView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int[] types = s.getIntArray("types"), bins = s.getIntArray("bins");
        int count = s.getInt("count");
        for (int i = 0; i < count && i < types.length; i++) {
            if (i < bins.length && bins[i] >= 0) continue;
            int bx = x + 22 + (i % 4) * 80, by = y + 56 + (i / 4) * 40;
            boolean selected = ctx.selected() == i;
            c.fill(bx - 2, by - 2, bx + 38, by + 30, selected ? 0xFFE0CC86 : 0xFF666666);
            c.fill(bx, by, bx + 36, by + 28, MinigameView.color(types[i]));
            c.fill(bx + 14, by, bx + 22, by + 28, 0x88000000);
        }
        for (int bin = 0; bin < 3; bin++) {
            int sx = x + 42 + bin * 100, sy = y + 142;
            c.fill(sx - 2, sy - 2, sx + 62, sy + 34, 0xFF666666);
            c.fill(sx, sy, sx + 60, sy + 32, 0xFF161616);
            c.fill(sx, sy + 24, sx + 60, sy + 32, MinigameView.color(bin));
        }
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0) return false;
        int[] types = state.getIntArray("types"), bins = state.getIntArray("bins");
        int count = state.getInt("count");
        for (int bin = 0; bin < 3; bin++) {
            int sx = x + 42 + bin * 100, sy = y + 142;
            if (mx >= sx && mx < sx + 60 && my >= sy && my < sy + 32 && ctx.selected() >= 0) {
                ctx.send("place", ctx.selected(), bin);
                ctx.selected(-1);
                return true;
            }
        }
        for (int i = 0; i < count && i < types.length; i++) {
            if (i < bins.length && bins[i] >= 0) continue;
            int bx = x + 22 + (i % 4) * 80, by = y + 56 + (i / 4) * 40;
            if (mx >= bx && mx < bx + 36 && my >= by && my < by + 28) {
                ctx.selected(ctx.selected() == i ? -1 : i);
                return true;
            }
        }
        return false;
    }
}
