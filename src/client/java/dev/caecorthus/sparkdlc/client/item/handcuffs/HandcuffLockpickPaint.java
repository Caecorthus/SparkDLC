package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickLayout.Notch;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockRules;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import static dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickLayout.CENTER;
import static dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickLayout.HEIGHT;
import static dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickLayout.TRACK_LEFT;
import static dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickLayout.TRACK_WIDTH;
import static dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickLayout.TRACK_Y;
import static dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickLayout.WIDTH;
import static dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickLayout.pinX;
import static dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickLayout.strikeX;
import static dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffLockpickScreen.KEY;
import static dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket.FAILED;
import static dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket.PLAYING;
import static dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket.SOLVED;

/**
 * Cutaway of the cuff lock. The five spring pins share one enlarged timing track.
 * 手铐锁体剖面。五枚弹簧弹子共用一条放大的拨片轨道。
 */
final class HandcuffLockpickPaint {
    private static final Identifier LOCK = SparkDLC.id("textures/gui/handcuffs/lock.png");
    private static final int EDGE = 0xFF080E15;
    private static final int GOLD = 0xFFFFCC70;
    private static final int MINT = 0xFF8AFFCE;
    private static final int RED = 0xFFFF8169;
    private static final int IVORY = 0xFFFFECCC;
    private static final Text STRIKES = Text.translatable(KEY + "strikes");
    private static final Text HINT = Text.translatable(KEY + "hint");
    private static final Text OPEN = Text.translatable(KEY + "solved");
    private static final Text LOCKED = Text.translatable(KEY + "failed");

    private HandcuffLockpickPaint() {
    }

    static void draw(DrawContext c, TextRenderer font, Text title, HandcuffLockpickS2CPacket state,
                     int pinsSet, float time, float reaction) {
        boolean solved = state.status() == SOLVED;
        int strikes = state.status() == FAILED ? HandcuffLockRules.MAX_STRIKES : solved ? 0 : state.strikes();
        casing(c, solved ? Math.round(12 * (1.0F - reaction)) : 0);
        header(c, font, title, strikes);
        pins(c, pinsSet, state.status() == FAILED, state.lastPickSet() || solved ? reaction : 0.0F);
        well(c, 14, 83, WIDTH - 14, 126);
        if (state.status() == PLAYING) {
            track(c, state, time, strikes > 0 ? reaction : 0.0F);
            c.drawText(font, HINT, CENTER - font.getWidth(HINT) / 2, 134, 0xFFD4DFDB, true);
        } else {
            result(c, font, solved);
        }
    }

    private static void casing(DrawContext c, int release) {
        sprite(c, -54 - release, 55 + release, 0, 40, 56, 30);
        sprite(c, WIDTH - 2 + release, 55 + release, 56, 40, 56, 30);
        c.fill(5, 6, WIDTH - 1, HEIGHT + 4, 0x60000000);
        c.fill(5, 0, WIDTH - 5, HEIGHT, EDGE);
        c.fill(0, 5, WIDTH, HEIGHT - 5, EDGE);
        c.fillGradient(2, 6, WIDTH - 2, HEIGHT - 6, 0xFF98AAB0, 0xFF34414C);
        c.fillGradient(6, 2, WIDTH - 6, HEIGHT - 2, 0xFFACBDC1, 0xFF313F4B);
        c.fillGradient(4, 7, WIDTH - 4, HEIGHT - 7, 0xFF455662, 0xFF192631);
        c.fillGradient(7, 4, WIDTH - 7, HEIGHT - 4, 0xFF455662, 0xFF192631);
        c.fill(7, 7, WIDTH - 7, HEIGHT - 7, 0xFF916537);
        c.fillGradient(8, 8, WIDTH - 8, HEIGHT - 8, 0xFF2C3B46, 0xFF15212C);
        c.fill(12, 2, 55, 3, 0xFFD1D6CD);
        c.fill(174, 3, 182, 4, 0xFF607483);
        bolts(c, 10);
        bolts(c, WIDTH - 22);
    }

    private static void bolts(DrawContext c, int x) {
        sprite(c, x, 12, 112, 0, 12, 12);
        sprite(c, x, HEIGHT - 24, 112, 0, 12, 12);
    }

    private static void endPlate(DrawContext c, int left) {
        c.fillGradient(left, 34, left + 14, 75, 0xFF5B6A72, 0xFF293643);
        c.fill(left + 2, 34, left + 3, 75, 0xFF76848A);
        sprite(c, left + 1, 38, 112, 0, 12, 12);
        sprite(c, left + 1, 59, 112, 0, 12, 12);
    }

    private static void header(DrawContext c, TextRenderer font, Text title, int strikes) {
        sprite(c, 26, 11, 0, 72, 24, 16);
        c.drawText(font, title, 55, 15, IVORY, true);
        int titleEnd = 55 + font.getWidth(title);
        int labelX = strikeX(0) - 9 - font.getWidth(STRIKES);
        int room = labelX - titleEnd;
        if (room >= 23) {
            int half = room >= 60 ? 25 : 6;
            sprite(c, (titleEnd + labelX) / 2 - half, 10, 73 - half, 72, 2 * half + 1, 16);
        }
        c.drawText(font, STRIKES, labelX, 15, strikes > 0 ? RED : IVORY, true);
        for (int i = 0; i < HandcuffLockRules.MAX_STRIKES; i++) {
            sprite(c, strikeX(i) - 6, 13, 112, i < strikes ? 24 : 12, 12, 12);
        }
    }

    private static void well(DrawContext c, int left, int top, int right, int bottom) {
        c.fill(left - 1, top, right + 1, bottom + 1, 0xFF526570);
        c.fill(left - 1, top - 1, right + 1, bottom, EDGE);
        c.fillGradient(left + 1, top + 1, right - 1, bottom - 1, 0xFF090F17, 0xFF1A2732);
    }

    private static void pins(DrawContext c, int pinsSet, boolean failed, float lift) {
        well(c, 14, 32, WIDTH - 14, 77);
        c.fill(17, 64, WIDTH - 17, 66, 0xFF5C442C);
        c.fill(17, 64, WIDTH - 17, 65, 0xFFAD8044);
        for (int i = 0; i < HandcuffLockRules.PINS; i++) {
            int x = pinX(i);
            boolean set = i < pinsSet;
            boolean active = i == pinsSet;
            int accent = set ? MINT : failed ? RED : GOLD;
            int metal = set ? 48 : active ? (failed ? 72 : 24) : 0;
            c.fill(x - 13, 33, x + 13, 76, EDGE);
            if (active) {
                c.fillGradient(x - 12, 33, x + 12, 76, 0xFF191A1D, failed ? 0xFF63292A : 0xFF634322);
            }
            if (set || active) {
                c.fill(x - 12, 75, x + 12, 77, accent);
            }
            sprite(c, x - 12, 34, metal, 0, 24, 40);
            if (i == pinsSet - 1 && lift > 0.0F) {
                int y = 48 - Math.round((1.0F - lift) * 16);
                sparkle(c, x - 11, y, MINT);
                sparkle(c, x + 12, y + 9, IVORY);
                c.fillGradient(x - 12, 59, x + 12, 75, 0x0074FFD0, (int) (lift * 170) << 24 | 0x74FFD0);
            }
        }
        endPlate(c, 19);
        endPlate(c, WIDTH - 33);
    }

    private static void sparkle(DrawContext c, int x, int y, int color) {
        c.fill(x, y - 3, x + 1, y + 4, color);
        c.fill(x - 2, y, x + 3, y + 1, color);
    }

    private static void track(DrawContext c, HandcuffLockpickS2CPacket state, float time, float strike) {
        int position = HandcuffLockRules.position((int) time, state.speed());
        boolean aligned = HandcuffLockRules.sets(position, state.target(), state.width());
        int y = TRACK_Y;
        c.fill(TRACK_LEFT, y, TRACK_LEFT + TRACK_WIDTH + 1, y + 2, 0xFF556673);
        for (int i = 0; i <= 20; i++) {
            int x = TRACK_LEFT + TRACK_WIDTH * i / 20;
            int height = i % 5 == 0 ? 7 : 3;
            c.fill(x, y - height, x + 1, y, 0xFF798B94);
        }
        notch(c, Notch.of(state.target(), state.width()), aligned);
        if (strike > 0.0F) {
            int flash = (int) (strike * 112) << 24 | 0xFF4529;
            c.fill(15, 84, WIDTH - 15, 125, flash);
        }
        int pick = HandcuffLockpickAnimation.pickX(time, state.speed());
        sprite(c, pick - 7, y - 14 + Math.round(strike * 4), 96, 0, 15, 32);
    }

    private static void notch(DrawContext c, Notch notch, boolean aligned) {
        int left = notch.left();
        int right = notch.right();
        int color = aligned ? MINT : GOLD;
        c.fillGradient(left, 89, right + 1, 118, aligned ? 0xFF18594D : 0xFF643913,
                aligned ? 0xFF349678 : 0xFFB7792B);
        c.fill(left, 88, left + 2, 119, color);
        c.fill(right - 1, 88, right + 1, 119, color);
        for (int y = 88; y <= 117; y += 29) {
            c.fill(left - 2, y, left + 6, y + 2, color);
            c.fill(right - 5, y, right + 3, y + 2, color);
        }
    }

    private static void result(DrawContext c, TextRenderer font, boolean solved) {
        int color = solved ? MINT : RED;
        Text text = solved ? OPEN : LOCKED;
        c.fillGradient(15, 84, WIDTH - 15, 125, EDGE, solved ? 0xFF194840 : 0xFF50242B);
        int width = font.getWidth(text);
        c.fill(29, TRACK_Y, CENTER - width - 12, TRACK_Y + 1, color);
        c.fill(CENTER + width + 12, TRACK_Y, WIDTH - 29, TRACK_Y + 1, color);
        c.getMatrices().push();
        c.getMatrices().translate(CENTER - width, TRACK_Y - 8, 0);
        c.getMatrices().scale(2.0F, 2.0F, 1.0F);
        c.drawText(font, text, 0, 0, color, true);
        c.getMatrices().pop();
        sprite(c, CENTER - 12, 130, solved ? 24 : 0, 72, 24, 16);
    }

    // The atlas uses only fully opaque and discarded pixels. / 图集只用完全不透明或被丢弃的像素。
    private static void sprite(DrawContext c, int x, int y, int u, int v, int width, int height) {
        c.drawTexture(LOCK, x, y, (float) u, (float) v, width, height, 128, 96);
    }
}
