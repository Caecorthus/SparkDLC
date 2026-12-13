package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/** The order ticket on top, six bottles below; pour them in the ticket's exact order. / 上方订单、下方六瓶配料；严格按订单顺序注入。 */
public final class MixDrinkView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int[] recipe = s.getIntArray("recipe"), poured = s.getIntArray("poured");
        int steps = Math.max(1, s.getInt("steps")), ingredients = s.getInt("ingredients");
        for (int i = 0; i < steps && i < recipe.length; i++) {
            int rx = x + 120 + i * 42, ry = y + 52;
            boolean done = i < s.getInt("correct");
            c.fill(rx - 2, ry - 2, rx + 30, ry + 26, done ? 0xFF71BB76 : 0xFF666666);
            c.fill(rx, ry, rx + 26, ry + 22, MinigameView.color(recipe[i]));
        }
        for (int i = 0; i < ingredients; i++) {
            int bx = x + 34 + i * 50, by = y + 118;
            c.fill(bx - 2, by - 2, bx + 32, by + 52, 0xFF666666);
            c.fill(bx, by, bx + 28, by + 48, 0xFF222222);
            c.fill(bx + 3, by + 14, bx + 25, by + 45, MinigameView.color(i));
            c.fill(bx + 9, by + 3, bx + 19, by + 14, 0xFF8A5533);
        }
        int correct = s.getInt("correct");
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.drink_progress", correct, steps), x + 180, y + 96, 0xFFE0CC86);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0 || my < y + 118 || my > y + 166) return false;
        int ingredient = (int) (mx - x - 34) / 50;
        if (mx < x + 34 || ingredient < 0 || ingredient >= state.getInt("ingredients")) return false;
        ctx.send("pour", ingredient, 0);
        return true;
    }
}
