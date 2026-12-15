package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/** Four keys; the tune lights up in playback, then the player repeats it. / 四个琴键；播放阶段旋律逐个点亮，随后由玩家复奏。 */
public final class PlayMusicView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int elapsed = s.getInt("elapsed"), stride = Math.max(1, s.getInt("noteTicks"));
        int length = Math.max(1, s.getInt("length"));
        int lit = -1;
        if (s.getInt("phase") == 0 && s.contains("sequence")) {
            int[] sequence = s.getIntArray("sequence");
            int index = elapsed / stride;
            if (index >= 0 && index < sequence.length && elapsed % stride < stride * 3 / 4) lit = sequence[index];
        }
        for (int i = 0; i < 4; i++) {
            int kx = x + 48 + i * 70, ky = y + 78;
            boolean hot = lit == i;
            c.fill(kx, ky, kx + 52, ky + 74, hot ? 0xFFFFFFFF : MinigameView.color(i));
            c.fill(kx + 3, ky + 3, kx + 49, ky + 71, hot ? MinigameView.color(i) : 0xFF222222);
            c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.note." + i), kx + 26, ky + 32, hot ? 0xFFFFFFFF : MinigameView.color(i));
        }
        String phase = s.getInt("phase") == 0 ? "listen" : "repeat";
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.music_" + phase, s.getInt("correct"), length), x + 180, y + 56, 0xFFE0CC86);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0 || state.getInt("phase") != 1 || my < y + 78 || my > y + 152) return false;
        int note = (int) (mx - x - 48) / 70;
        if (mx < x + 48 || note < 0 || note > 3) return false;
        ctx.send("note", note, 0);
        return true;
    }
}
