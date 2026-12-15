package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;

/** A 4x4 grid of face-down cards; two matching faces in a row stay open. / 4x4 背面朝上的卡牌阵；连续翻开两张同面即保持消除。 */
public final class MemoryMatchView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int[] state = s.getIntArray("state"), cards = s.getIntArray("cards");
        for (int i = 0; i < 16 && i < state.length; i++) {
            int cx = x + 58 + (i % 4) * 62, cy = y + 44 + (i / 4) * 36;
            int face = state[i];
            int fill = face == 0 ? 0xFF3A4A66 : face == 1 && i < cards.length ? MinigameView.color(cards[i]) : 0xFF1E3B28;
            c.fill(cx - 2, cy - 2, cx + 44, cy + 30, face == 1 ? 0xFFE0CC86 : 0xFF666666);
            c.fill(cx, cy, cx + 42, cy + 28, fill);
            if (face == 0) c.drawCenteredTextWithShadow(text, "?", cx + 21, cy + 10, 0xFF8FA3CC);
        }
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0) return false;
        int[] states = state.getIntArray("state");
        for (int i = 0; i < 16 && i < states.length; i++) {
            int cx = x + 58 + (i % 4) * 62, cy = y + 44 + (i / 4) * 36;
            if (mx >= cx && mx < cx + 42 && my >= cy && my < cy + 28) {
                if (states[i] == 0) ctx.send("flip", i, 0);
                return true;
            }
        }
        return false;
    }
}
