package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;

/** Left terminals and their shuffled twins on the right; click one of each to lay a wire. / 左列端子与右列乱序同色端子；各点一个接通一根线。 */
public final class LinkMatchView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int wires = s.getInt("wires");
        int[] right = s.getIntArray("right"), links = s.getIntArray("links");
        for (int i = 0; i < wires; i++) {
            int ly = y + 58 + i * 30, lx = x + 56, rx = x + 288;
            if (i < links.length && links[i] >= 0) {
                int ry = y + 58 + links[i] * 30;
                int wire = MinigameView.color(i) & 0x00FFFFFF | 0xAA000000;
                int mid = x + 172;
                c.fill(lx + 14, ly + 7, mid + 1, ly + 11, wire);
                c.fill(mid - 1, Math.min(ly, ry) + 7, mid + 3, Math.max(ly, ry) + 11, wire);
                c.fill(mid + 1, ry + 7, rx + 2, ry + 11, wire);
            }
        }
        for (int i = 0; i < wires; i++) {
            int ly = y + 58 + i * 30, lx = x + 56, rx = x + 288;
            boolean linked = i < links.length && links[i] >= 0;
            boolean selected = ctx.selected() == i;
            c.fill(lx - 2, ly - 2, lx + 18, ly + 18, selected ? 0xFFE0CC86 : 0xFF666666);
            c.fill(lx, ly, lx + 16, ly + 16, MinigameView.color(i));
            if (i < right.length) {
                c.fill(rx - 2, ly - 2, rx + 18, ly + 18, 0xFF666666);
                c.fill(rx, ly, rx + 16, ly + 16, MinigameView.color(right[i]));
            }
            if (linked) c.drawCenteredTextWithShadow(text, "✓", x + 180, ly + 4, 0xFF71BB76);
        }
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0) return false;
        int wires = state.getInt("wires");
        int[] links = state.getIntArray("links");
        for (int i = 0; i < wires; i++) {
            int ly = y + 58 + i * 30;
            if (my >= ly && my < ly + 16) {
                if (mx >= x + 56 && mx < x + 72 && !(i < links.length && links[i] >= 0)) {
                    ctx.selected(ctx.selected() == i ? -1 : i);
                    return true;
                }
                if (mx >= x + 288 && mx < x + 304 && ctx.selected() >= 0) {
                    ctx.send("link", ctx.selected(), i);
                    ctx.selected(-1);
                    return true;
                }
            }
        }
        return false;
    }
}
