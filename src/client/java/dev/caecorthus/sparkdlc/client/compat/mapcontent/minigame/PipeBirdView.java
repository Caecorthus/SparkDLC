package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** The channel flight view: bird, pipe gaps and the survival meter. / 管道飞行画面：鸟、管道缺口与存活进度条。 */
public final class PipeBirdView implements MinigameView {
    private static final int WIDTH = 320, HEIGHT = 170, GAP = 66, PIPE_W = 34;

    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int bx = x + 20, by = y + 46;
        c.fill(bx, by, bx + WIDTH, by + HEIGHT, 0xFF1B2B33);
        for (var tag : s.getList("pipes", 10)) {
            var pipe = (NbtCompound) tag;
            int px = bx + pipe.getInt("x"), gap = pipe.getInt("gap");
            c.fill(px, by, px + PIPE_W, by + gap, 0xFF4E7A4E);
            c.fill(px, by + gap + GAP, px + PIPE_W, by + HEIGHT, 0xFF4E7A4E);
        }
        int birdY = by + s.getInt("birdY");
        c.fill(bx + 65, birdY - 6, bx + 79, birdY + 6, 0xFFE0CC86);
        c.fill(bx + 75, birdY - 2, bx + 82, birdY + 2, 0xFFE08858);
        int survive = Math.max(1, s.getInt("survive"));
        int elapsed = s.getInt("elapsed");
        c.fill(x + 60, y + 30, x + 300, y + 34, 0xFF333333);
        c.fill(x + 60, y + 30, x + 60 + 240 * Math.min(elapsed, survive) / survive, y + 34, 0xFF71BB76);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        // Only clicks on the playfield flap, so the screen's buttons still work. / 只有点在游戏区才扑翅，屏幕按钮仍可用。
        int bx = x + 20, by = y + 46;
        if (button != 0 || mx < bx || mx >= bx + WIDTH || my < by || my >= by + HEIGHT) return false;
        ctx.stream("flap", 0, 0);
        return true;
    }

    @Override public boolean keyPressed(MinigameViewContext ctx, NbtCompound state, int key) {
        if (key != GLFW.GLFW_KEY_SPACE && key != GLFW.GLFW_KEY_UP && key != GLFW.GLFW_KEY_W) return false;
        ctx.stream("flap", 0, 0);
        return true;
    }
}
