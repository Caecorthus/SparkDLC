package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/** A shelf of eight wares; during the peek the four wanted ones glow, then picking starts. / 八件货物的货架；展示阶段四件目标高亮，随后开始拣选。 */
public final class ItemChecklistView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int pool = s.getInt("pool");
        int[] picked = s.getIntArray("picked");
        int[] targets = s.getIntArray("targets");
        boolean peek = s.getInt("phase") == 0;
        for (int i = 0; i < pool; i++) {
            int ix = x + 30 + (i % 4) * 78, iy = y + 62 + (i / 4) * 52;
            boolean wanted = false;
            if (peek) for (int target : targets) if (target == i) wanted = true;
            boolean taken = i < picked.length && picked[i] == 1;
            int frame = wanted ? 0xFFE0CC86 : taken ? 0xFF444444 : 0xFF666666;
            c.fill(ix - 2, iy - 2, ix + 42, iy + 40, frame);
            c.fill(ix, iy, ix + 40, iy + 38, taken ? 0xFF161616 : MinigameView.color(i));
            if (taken) c.drawCenteredTextWithShadow(text, "×", ix + 20, iy + 14, 0xFF555555);
        }
        String phase = peek ? "memorize" : "pick";
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.checklist_" + phase, s.getInt("correct")), x + 180, y + 46, 0xFFE0CC86);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0 || state.getInt("phase") == 0) return false;
        int pool = state.getInt("pool");
        for (int i = 0; i < pool; i++) {
            int ix = x + 30 + (i % 4) * 78, iy = y + 62 + (i / 4) * 52;
            if (mx >= ix && mx < ix + 40 && my >= iy && my < iy + 38) {
                ctx.send("pick", i, 0);
                return true;
            }
        }
        return false;
    }
}
