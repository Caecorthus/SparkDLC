package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;

/** A tuning dial: drag the needle onto the target band and keep it there while the lock fills. / 调谐旋钮：拖动指针进入目标频段并保持，锁定条随之充满。 */
public final class SignalCalibrationView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int dx = x + 40, dy = y + 88, width = 280;
        int frequency = s.getInt("frequency"), target = s.getInt("target"), hold = s.getInt("hold");
        c.fill(dx - 4, dy - 18, dx + width + 4, dy + 42, 0xFF161616);
        int band = width * 2 / 100;
        int targetX = dx + target * width / 100;
        c.fill(targetX - band, dy - 12, targetX + band, dy + 36, 0x445D8FE4);
        for (int i = 0; i <= 10; i++) c.fill(dx + i * width / 10, dy + 26, dx + i * width / 10 + 1, dy + 34, 0xFF555555);
        int needle = dx + frequency * width / 100;
        boolean locked = Math.abs(frequency - target) <= 2;
        c.fill(needle - 1, dy - 14, needle + 2, dy + 38, locked ? 0xFF71BB76 : 0xFFFFFFFF);
        c.fill(x + 100, y + 152, x + 260, y + 158, 0xFF333333);
        c.fill(x + 100, y + 152, x + 100 + 160 * Math.min(hold, 40) / 40, y + 158, 0xFF71BB76);
        c.drawCenteredTextWithShadow(text, Text.translatable("screen.sparkdlc.minigame.signal_state", locked ? "✓" : "…"), x + 180, y + 64, 0xFFE0CC86);
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0 || my < y + 60 || my > y + 140) return false;
        ctx.selected(1);
        tune(ctx, mx, x);
        return true;
    }

    private static void tune(MinigameViewContext ctx, double mx, int x) {
        int width = 280;
        int value = Math.max(0, Math.min(100, (int) ((mx - x - 40) * 100 / width)));
        ctx.stream("tune", value, 0);
    }

    @Override public void tick(MinigameViewContext ctx, NbtCompound state) { }
}
