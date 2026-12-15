package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/** The register row: left click hands a coin out, right click takes one back. / 收银行：左键递出一枚硬币，右键收回一枚。 */
public final class MakeChangeView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int[] values = s.getIntArray("values"), till = s.getIntArray("till"), given = s.getIntArray("given");
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.change_due", s.getInt("due")), x + 180, y + 52, 0xFFE0CC86);
        int total = 0;
        for (int i = 0; i < given.length && i < values.length; i++) total += given[i] * values[i];
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.change_given", total), x + 180, y + 68, total == s.getInt("due") ? 0xFF71BB76 : 0xFFFFFFFF);
        for (int i = 0; i < values.length; i++) {
            int cx = x + 46 + i * 70, cy = y + 106;
            c.fill(cx - 2, cy - 2, cx + 44, cy + 44, 0xFF666666);
            c.fill(cx, cy, cx + 40, cy + 40, 0xFF333026);
            c.fill(cx + 6, cy + 6, cx + 34, cy + 34, 0xFFE5C65C);
            c.drawCenteredTextWithShadow(text, Text.literal(Integer.toString(values[i])), cx + 20, cy + 16, 0xFF554400);
            c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.change_stock", given.length > i ? given[i] : 0, till.length > i ? till[i] : 0), cx + 20, cy + 48, 0xFFBBBBBB);
        }
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0 && button != 1) return false;
        if (my < y + 106 || my > y + 146) return false;
        int slot = (int) (mx - x - 46) / 70;
        if (mx < x + 46 || slot < 0 || slot > 3) return false;
        ctx.send(button == 0 ? "give" : "take", slot, 0);
        return true;
    }
}
