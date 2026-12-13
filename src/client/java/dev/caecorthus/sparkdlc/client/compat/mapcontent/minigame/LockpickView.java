package dev.caecorthus.sparkdlc.client.compat.mapcontent.minigame;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;

/** Five tumbler tracks; the moving pick must be clicked inside the pale notch. / 五条弹子轨道；要在拨片进入浅色缺口时点击。 */
public final class LockpickView implements MinigameView {
    @Override public void render(MinigameViewContext ctx, DrawContext c, TextRenderer text, NbtCompound s, int x, int y, int mx, int my, float delta) {
        int pins = s.getInt("pins"), pin = s.getInt("pin");
        for (int i = 0; i < pins; i++) {
            int tx = x + 42 + i * 58, top = y + 52, bottom = y + 152;
            boolean solved = i < pin, current = i == pin;
            c.fill(tx - 8, top - 4, tx + 8, bottom + 4, solved ? 0xFF3D6B45 : current ? 0xFF666666 : 0xFF3A3A3A);
            if (current) {
                int height = bottom - top;
                int targetY = top + (100 - s.getInt("target")) * height / 100;
                int half = s.getInt("width") * height / 200;
                c.fill(tx - 7, targetY - half, tx + 7, targetY + half, 0x66E0CC86);
                int posY = top + (100 - s.getInt("pos")) * height / 100;
                c.fill(tx - 6, posY - 2, tx + 6, posY + 2, 0xFFFFFFFF);
            }
            if (solved) c.drawCenteredTextWithShadow(text, "✓", tx, bottom + 10, 0xFF71BB76);
        }
    }

    @Override public boolean mouseClicked(MinigameViewContext ctx, NbtCompound state, double mx, double my, int button, int x, int y) {
        if (button != 0 || my < y + 44 || my > y + 168) return false;
        ctx.send("click", 0, 0);
        return true;
    }
}
