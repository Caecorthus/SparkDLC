package dev.caecorthus.sparkdlc.guidebook.decor;

import static dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette.GOLD;
import static dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette.MINT;
import static dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette.NIGHT;
import static dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette.PANEL;
import static dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette.RAIL;
import static dev.caecorthus.sparkdlc.guidebook.decor.GuidePalette.TEXT;

import dev.caecorthus.sparkdlc.guidebook.GuidebookLayout.Region;

/**
 * Inventory drawer pixels shared with the offline guide preview. Only the backing is a cached texture.
 * 背包抽屉和离线预览共用的像素绘制。只有底板使用缓存纹理。
 */
public final class DrawerPaint {
    private static final int WITH_GEM = 17;

    private DrawerPaint() { }

    /** Local coordinates. The binding, grain and resize rail slide together. 局部坐标，装订边、纹理与拖动边一同滑动。 */
    public static void surface(PixelSink s, int width, int height, long seed, boolean decor) {
        s.fill(0, 0, width, height, 0xF4000000 | (NIGHT & 0xFFFFFF));
        if (decor) {
            DecorRandom grain = new DecorRandom(seed);
            for (int i = 0; i < width * height / 24; i++) {
                s.set(grain.nextInt(width), grain.nextInt(height), grain.chance(0.5) ? 0x06000000 : 0x0574CDBC);
            }
        }
        s.fill(0, 0, width, 22, PANEL);
        s.fill(0, 21, width, 22, RAIL);
        s.fill(0, 0, width, 1, RAIL);
        s.fill(0, height - 1, width, height, RAIL);
        s.fill(width - 2, 0, width, height, RAIL);
        if (decor) {
            s.fill(0, 1, 2, height - 1, MINT);
            s.fill(3, 1, 4, height - 1, RAIL);
            s.fill(width - 2, 1, width, 7, GOLD);
            s.fill(width - 2, height - 7, width, height - 1, GOLD);
        }
        // Grips above and below the moving handle stay inside the resize target.
        // 把手上、下方的防滑纹都落在调整宽度的热区内。
        if (height >= 72) {
            for (int i = 0; i < 3; i++) {
                int dy = 23 + i * 3;
                s.fill(width - 4, height / 2 - dy, width, height / 2 - dy + 1, MINT);
                s.fill(width - 4, height / 2 + dy, width, height / 2 + dy + 1, MINT);
            }
        }
    }

    public static void tab(PixelSink s, Region tab, boolean selected, boolean hovered) {
        if (!selected && !hovered) return;
        int colour = selected ? (hovered ? TEXT : MINT) : RAIL;
        s.fill(tab.x() + 1, tab.y() + 5, tab.right() - 1, tab.bottom() - 2, colour);
        s.fill(tab.x() + 3, tab.y() + 3, tab.right() - 3, tab.bottom() - 2, colour);
    }

    /** Omit the gem before squeezing a name below one double-sized glyph. 先省略宝石，至少留出一个双倍汉字的宽度。 */
    public static int titleInset(int measure) {
        return measure >= 44 ? WITH_GEM : 2;
    }

    /** The role caption continues the picture. The small window takes the role colour, the lower edge the group.
     * 身份题签接在扉画下沿。小窗取身份色，下沿取分组色。 */
    public static void ticket(PixelSink s, Region card, int theme, int faction) {
        int left = card.x(), right = card.right(), bottom = card.bottom();
        s.fill(left, card.y(), right, bottom - 3, PANEL);
        s.fill(left + 2, bottom - 3, right - 2, bottom - 1, PANEL);
        s.fill(left + 4, bottom - 1, right - 4, bottom, DecorPalette.opaque(faction));
        if (titleInset(card.width()) == WITH_GEM) {
            int x = left + 5, y = card.y() + 15;
            s.fill(x, y - 3, x + 8, y + 3, TEXT);
            s.fill(x + 1, y - 4, x + 7, y + 4, TEXT);
            s.fill(x + 1, y - 3, x + 7, y + 3, DecorPalette.opaque(theme));
            s.fill(x + 2, y - 2, x + 4, y, 0xBBFFFFFF);
        }
    }

    public static void toggle(PixelSink s, Region button, boolean folded, boolean hovered, boolean hasCaption) {
        int x = button.x(), y = button.y(), right = button.right(), bottom = button.bottom();
        int edge = hovered ? MINT : RAIL;
        s.fill(x, y, right - 2, bottom, edge);
        s.fill(right - 2, y + 2, right, bottom - 2, edge);
        s.fill(x + 1, y + 1, right - 2, bottom - 1, PANEL);
        s.fill(right - 2, y + 2, right - 1, bottom - 2, PANEL);
        int cx = x + button.width() / 2 - 1;
        int cy = y + (hasCaption ? 8 : button.height() / 2);
        for (int i = 0; i < 5; i++) {
            int dx = folded ? i - 2 : 2 - i;
            s.fill(cx + dx, cy - 4 + i, cx + dx + 2, cy - 3 + i, hovered ? GOLD : MINT);
            if (i < 4) s.fill(cx + dx, cy + 4 - i, cx + dx + 2, cy + 5 - i, hovered ? GOLD : MINT);
        }
    }
}
