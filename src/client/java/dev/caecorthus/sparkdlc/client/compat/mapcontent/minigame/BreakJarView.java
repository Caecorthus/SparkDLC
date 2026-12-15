package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;

/** Jars fall toward the floor line; clicking one chips it, twice or thrice breaks it. / 罐子朝地面坠落；点击使其开裂，两到三下击碎。 */
public final class BreakJarView implements MinigameView {
    private static final int SIZE = 24;

    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int top = y + 46, floor = y + 172;
        c.fill(x + 8, floor, x + 352, floor + 3, 0xFF554433);
        for (var tag : s.getList("jars", 10)) {
            var jar = (NbtCompound) tag;
            int total = Math.max(1, jar.getInt("total"));
            int jy = top + (total - jar.getInt("left")) * (floor - top - SIZE) / total;
            int jx = x + 8 + jar.getInt("x");
            int shade = jar.getInt("hits") == 0 ? 0xFFBB7744 : jar.getInt("hits") == 1 ? 0xFFDD9966 : 0xFFFFBB88;
            c.fill(jx, jy, jx + SIZE, jy + SIZE, shade);
            c.fill(jx + 4, jy - 3, jx + SIZE - 4, jy, 0xFF8A5533);
            if (jar.getInt("hits") > 0) c.drawCenteredTextWithShadow(text, "×", jx + SIZE / 2, jy + SIZE / 2 - 4, 0xFF442200);
        }
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0) return false;
        int top = y + 46, floor = y + 172;
        for (var tag : state.getList("jars", 10)) {
            var jar = (NbtCompound) tag;
            int total = Math.max(1, jar.getInt("total"));
            int jy = top + (total - jar.getInt("left")) * (floor - top - SIZE) / total;
            int jx = x + 8 + jar.getInt("x");
            if (mx >= jx - 3 && mx < jx + SIZE + 3 && my >= jy - 3 && my < jy + SIZE + 3) {
                ctx.send("hit", jar.getInt("slot"), 0);
                return true;
            }
        }
        return false;
    }
}
