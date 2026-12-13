package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** The maze grid with its walls; arrow keys walk the marker toward the exit corner. / 迷宫格与墙壁；方向键把棋子推向出口角。 */
public final class MazeView implements MinigameView {
    private static final int CELL = 20;

    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int size = s.getInt("size");
        int gx = x + 180 - size * CELL / 2, gy = y + 52;
        int[] walls = s.getIntArray("walls");
        c.fill(gx - 3, gy - 3, gx + size * CELL + 3, gy + size * CELL + 3, 0xFF666666);
        c.fill(gx, gy, gx + size * CELL, gy + size * CELL, 0xFF161616);
        for (int cell = 0; cell < size * size && cell < walls.length; cell++) {
            int cx = gx + (cell % size) * CELL, cy = gy + (cell / size) * CELL;
            int bits = walls[cell];
            if ((bits & 1) != 0) c.fill(cx, cy, cx + CELL, cy + 2, 0xFF8C8C8C);
            if ((bits & 4) != 0) c.fill(cx, cy + CELL - 2, cx + CELL, cy + CELL, 0xFF8C8C8C);
            if ((bits & 8) != 0) c.fill(cx, cy, cx + 2, cy + CELL, 0xFF8C8C8C);
            if ((bits & 2) != 0) c.fill(cx + CELL - 2, cy, cx + CELL, cy + CELL, 0xFF8C8C8C);
        }
        int pos = s.getInt("pos");
        c.fill(gx + (pos % size) * CELL + 5, gy + (pos / size) * CELL + 5, gx + (pos % size) * CELL + 15, gy + (pos / size) * CELL + 15, 0xFFE0CC86);
        int ex = size - 1, ez = size - 1;
        c.fill(gx + ex * CELL + 7, gy + ez * CELL + 7, gx + ex * CELL + 13, gy + ez * CELL + 13, 0xFF71BB76);
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.maze_progress", s.getInt("moves"), s.getInt("limit")), x + 180, y + 42, 0xFFBBBBBB);
    }

    @Override public boolean keyPressed(MinigameViewContext ctx, NbtCompound state, int key) {
        int dir = switch (key) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> 0;
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> 1;
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> 2;
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> 3;
            default -> -1;
        };
        if (dir < 0) return false;
        ctx.send("move", dir, 0);
        return true;
    }
}
