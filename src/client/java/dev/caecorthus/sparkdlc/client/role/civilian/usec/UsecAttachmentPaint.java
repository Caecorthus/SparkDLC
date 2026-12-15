package dev.caecorthus.sparkdlc.client.role.civilian.usec;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentLayout.Rect;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.BoltStatus;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Card;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Label;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoType;
import net.minecraft.client.gui.DrawContext;
import org.jetbrains.annotations.Nullable;

import static dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentLayout.*;

/** Brass fittings, felt, switches and tray icons. / 枪盒的黄铜包角、绒布、按钮和托盘图标。 */
final class UsecAttachmentPaint {
    static final int TEXT = 0xFFFFF3D8;
    static final int GOLD = 0xFFF6C47D;
    static final int MUTED = 0xFFACC2BB;
    private static final int EDGE = 0xFF0B1316;
    private static final int DARK = 0xFF132024;
    private static final int BRONZE = 0xFF9D6E43;
    private static final int STEEL = 0xFF516567;
    private static final int SHINE = 0xFF96B1AF;

    enum ButtonState {
        OFF, ON, HOT
    }

    private UsecAttachmentPaint() {
    }

    static void scrim(DrawContext c, int width, int height) {
        c.fill(0, 0, width, height, 0xB0081013);
    }

    static void shadow(DrawContext c) {
        c.fill(2, 3, PANEL_W + 2, PANEL_H + 3, 0x66000000);
    }

    static void highlight(DrawContext c, Rect rect) {
        for (int i = 0; i < 2; i++) {
            int x = i == 0 ? rect.x() : rect.right() - 1;
            int start = i == 0 ? x : x - 3;
            c.fill(start, rect.y(), start + 4, rect.y() + 1, GOLD);
            c.fill(x, rect.y(), x + 1, rect.y() + 4, GOLD);
            c.fill(start, rect.bottom() - 1, start + 4, rect.bottom(), GOLD);
            c.fill(x, rect.bottom() - 4, x + 1, rect.bottom(), GOLD);
        }
    }

    static void stationPlate(DrawContext c, Rect area, boolean hovered) {
        c.fill(area.x(), area.y(), area.right(), area.bottom(), hovered ? 0xFF304542 : 0xFF223336);
        c.fill(area.x(), area.y(), area.right(), area.y() + 1, hovered ? GOLD : 0xFF4B605C);
    }

    static void trayRow(DrawContext c, Rect row, boolean hovered) {
        c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, hovered ? 0xFF304542 : 0xFF1C2B2F);
        if (hovered) {
            c.fill(row.x(), row.y(), row.x() + 2, row.bottom() - 1, GOLD);
        }
    }

    static void scrollbar(DrawContext c, Rect thumb) {
        c.fill(thumb.x(), TRAY.y(), thumb.right(), TRAY.bottom(), EDGE);
        c.fill(thumb.x(), thumb.y(), thumb.right(), thumb.bottom(), GOLD);
    }

    static int ammoColor(UsecAmmoType type) {
        return InventoryCardPaint.mix(0xFF000000 | type.color(), 0xFFFFF2D6, 0.52);
    }

    static int statusColor(BoltStatus status) {
        return switch (status) {
            case READY -> 0xFF94F3BC;
            case EMPTY -> MUTED;
            case BOLTING -> GOLD;
            case LOCKED -> 0xFFFF9C86;
        };
    }

    static void lamp(DrawContext c, int x, int color) {
        c.fill(x - 1, 13, x + 6, 20, EDGE);
        c.fill(x, 14, x + 5, 19, color);
        c.fill(x, 14, x + 2, 16, TEXT);
    }

    static void gauge(DrawContext c, int x, float progress, int color) {
        c.fill(x, 14, x + 64, 19, EDGE);
        c.fill(x + 1, 15, x + 1 + Math.round(progress * 62), 18, color);
        for (int i = 8; i < 64; i += 8) {
            c.fill(x + i, 15, x + i + 1, 18, EDGE);
        }
    }

    static void iconWell(DrawContext c, Rect well, Card card, @Nullable UsecAmmoType ammo, boolean occupied) {
        int x = well.x();
        int y = well.y();
        if (!occupied) {
            recess(c, x, y, card);
            return;
        }
        switch (card) {
            case CHAMBER -> {
                if (ammo != null) {
                    UsecAttachmentRifleArt.round(c, x + 1, y + 7, ammo);
                }
            }
            case MAGAZINE -> {
                c.fill(x + 4, y + 3, x + 18, y + 18, EDGE);
                c.fill(x + 5, y + 4, x + 17, y + 16, STEEL);
                c.fill(x + 5, y + 2, x + 15, y + 4, EDGE);
                c.fill(x + 6, y + 3, x + 14, y + 4, SHINE);
                c.fill(x + 5, y + 5, x + 17, y + 7, 0xFF323F45);
                for (int i = 7; i < 17; i += 4) {
                    c.fill(x + i, y + 8, x + i + 2, y + 15, DARK);
                }
                c.fill(x + 3, y + 16, x + 19, y + 17, SHINE);
            }
            case MUZZLE -> {
                c.fill(x + 1, y + 6, x + 21, y + 14, EDGE);
                c.fill(x + 2, y + 7, x + 20, y + 12, STEEL);
                c.fill(x + 2, y + 7, x + 20, y + 8, SHINE);
                c.fill(x + 5, y + 7, x + 6, y + 13, GOLD);
                for (int i = 9; i <= 18; i += 3) {
                    c.fill(x + i, y + 9, x + i + 1, y + 12, DARK);
                }
            }
        }
    }

    private static void recess(DrawContext c, int x, int y, Card card) {
        switch (card) {
            case CHAMBER -> {
                c.fill(x + 1, y + 7, x + 13, y + 13, EDGE);
                c.fill(x + 13, y + 8, x + 20, y + 12, EDGE);
                c.fill(x + 3, y + 7, x + 4, y + 13, STEEL);
            }
            case MAGAZINE -> {
                c.fill(x + 5, y + 3, x + 17, y + 17, EDGE);
                c.fill(x + 4, y + 16, x + 18, y + 18, STEEL);
            }
            case MUZZLE -> {
                c.fill(x + 1, y + 6, x + 21, y + 14, EDGE);
                c.fill(x + 5, y + 6, x + 6, y + 14, STEEL);
            }
        }
    }

    static void orderArrow(DrawContext c, int x, int y) {
        c.fill(x, y + 3, x + 9, y + 4, GOLD);
        for (int i = 0; i < 3; i++) {
            c.fill(x + 4 + i, y + i, x + 6 + i, y + i + 1, GOLD);
            c.fill(x + 4 + i, y + 6 - i, x + 6 + i, y + 7 - i, GOLD);
        }
    }

    static void pocket(DrawContext c, int x, int y, @Nullable UsecAmmoType type) {
        if (type == null) {
            c.fill(x + 2, y + 3, x + 19, y + 5, STEEL);
            return;
        }
        int color = 0xFF000000 | type.color();
        c.fill(x, y + 9, x + 21, y + 11, color);
        if (type == UsecAmmoType.AP) {
            c.fill(x + 9, y + 9, x + 12, y + 11, DARK);
        }
    }

    /** Return the foreground for the painted switch. / 返回与按钮底色配套的文字颜色。 */
    static int buttonFace(DrawContext c, Rect rect, Label label, ButtonState state) {
        boolean fit = label == Label.ATTACH || label == Label.INSERT || label == Label.CHAMBER;
        int x = rect.x();
        int y = rect.y();
        int right = rect.right();
        int bottom = rect.bottom();
        if (state == ButtonState.OFF) {
            c.fill(x, y, right, bottom, DARK);
            return 0xFF829193;
        }
        boolean hot = state == ButtonState.HOT;
        c.fill(x, y, right, bottom, hot ? GOLD : fit ? BRONZE : 0xFF203134);
        c.fill(x, y, right, bottom - 2, hot ? TEXT : fit ? GOLD : 0xFF374B4E);
        c.fill(x, y, right, y + 1, hot || fit ? TEXT : 0xFF647F7E);
        if (fit || hot) {
            return DARK;
        }
        return switch (label) {
            case LOAD_AP -> ammoColor(UsecAmmoType.AP);
            case LOAD_FMJ -> ammoColor(UsecAmmoType.FMJ);
            default -> TEXT;
        };
    }
}
