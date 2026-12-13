package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;

/** The reader slot; press and drag the card through in one steady stroke. / 读卡槽；按住并把卡以一记匀速拖动划过。 */
public final class SwipeCardView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int sx = x + 50, sy = y + 96, width = 260;
        c.fill(sx - 6, sy - 14, sx + width + 6, sy + 30, 0xFF161616);
        c.fill(sx - 2, sy - 4, sx + width + 2, sy + 12, 0xFF3A3A3A);
        int progress = s.getInt("progress");
        c.fill(sx + progress, sy - 10, sx + progress + 34, sy + 24, 0xFFE0CC86);
        c.fill(sx + progress + 3, sy - 7, sx + progress + 31, sy + 21, 0xFF5D8FE4);
        c.fill(x + 100, y + 152, x + 260, y + 158, 0xFF333333);
        int need = Math.max(1, s.getInt("need"));
        c.fill(x + 100, y + 152, x + 100 + 160 * Math.min(s.getInt("smooth"), need) / need, y + 158, 0xFF71BB76);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        // The card has to be grabbed where it is drawn. / 必须在卡片所在处按住。
        int card = x + 50 + state.getInt("progress");
        if (button != 0 || my < y + 80 || my > y + 130 || mx < card || mx > card + 34) return false;
        ctx.selected(1);
        ctx.stream("swipe", Math.max(0, Math.min(260, (int) mx - x - 50)), 0);
        return true;
    }

}
