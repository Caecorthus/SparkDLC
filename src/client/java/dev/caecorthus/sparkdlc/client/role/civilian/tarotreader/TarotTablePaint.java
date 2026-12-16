package dev.caecorthus.sparkdlc.client.role.civilian.tarotreader;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerEntries.Section;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.Content;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.Panel;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.Rect;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotLedgerLayout.RunningHead;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

/**
 * Indigo cloth, cards and faction suits. Texture passes are independent of the caller's fill batches.
 * 靛蓝桌布、卡牌和阵营花色。贴图绘制独立于调用方的填充批次。
 */
public final class TarotTablePaint {
    public static final int INK = 0xFF110E26;
    public static final int CLOTH = 0xFF1D183D;
    public static final int SILK = 0xFF34267A;
    public static final int GOLD = 0xFFFFD678;
    public static final int PAPER = 0xFFFFF6CF;
    public static final int TEXT = 0xFFF2EFFF;
    public static final int MUTED = 0xFFC4BDE8;
    static final int SCRIM = 0x990A071A;
    private static final int THREAD = 0xFF5F548D;
    static final int SPECIAL = 0xFF79C7D4;
    private static final Identifier COMPARTMENT = SparkDLC.id("textures/gui/tarot/compartment.png");
    private static final Identifier EYE = SparkDLC.id("textures/gui/tarot/eye.png");
    private static final Identifier PHASES = SparkDLC.id("textures/gui/tarot/phases.png");
    private static final Identifier TURN = SparkDLC.id("textures/gui/tarot/turn.png");
    private static final String[] SUN = {
            "...#...", ".#...#.", "..###..", "#.###.#", "..###..", ".#...#.", "...#..."
    };
    private static final String[] MOON = {
            "..###..", ".##....", "##.....", "##.....", "###...#", ".#####.", "..###.."
    };
    private static final String[] SCALES = {
            "...#...", ".#####.", ".#.#.#.", "#..#..#", "##.#.##", "...#...", "..###.."
    };
    private static final String[] HAT = {
            "....##.", "...##..", "..###..", "..###..", ".#####.", ".......", "#######"
    };
    private static final String[] CROWN = {
            "...#...", "#..#..#", "##.#.##", ".#####.", ".#####.", ".......", ".#####."
    };
    private static final String[] STAR = {
            "...#...", "...#...", "..###..", "#######", "..###..", "...#...", "...#..."
    };
    private static final String[] MAGNIFIER = {
            "..###....", ".#...#...", "#.....#..", "#.....#..", "#.....#..", ".#...##..", "..###.##.", ".......##",
            "........#"
    };
    private static final String[] GEM = {"..#..", ".###.", "#####", ".###.", "..#.."};
    private static final String[] HOLLOW = {"..#..", ".#.#.", "#...#", ".#.#.", "..#.."};
    private static final String[] CHECK = {"....#", "...##", "#.##.", "###..", ".#..."};
    private static final String[] CROSS = {"#...#", ".#.#.", "..#..", ".#.#.", "#...#"};
    private static final String[] POINT = {"#....", "###..", "#####", "###..", "#...."};
    private static final String[] STARLET = {"..#..", "..#..", "#####", "..#..", "..#.."};

    private TarotTablePaint() {
    }

    static void cloth(DrawContext c, Panel panel) {
        Rect f = panel.frame();
        Rect bounds = panel.bounds();
        InventoryCardPaint.dropShadow(c, bounds.x(), bounds.y(), bounds.width(), bounds.height());
        c.fill(f.x(), f.y(), f.right(), f.bottom(), CLOTH);
        c.fill(f.x(), f.y(), f.right(), panel.viewTop(), SILK);
        c.fill(f.x(), f.y(), f.right(), f.y() + 1, THREAD);
        c.fill(f.x(), panel.footerRuleY(), f.right(), f.bottom(), INK);
        c.fill(f.x(), panel.footerRuleY(), f.right(), panel.footerRuleY() + 1, THREAD);
        c.fill(f.right() - 1, f.y(), f.right(), f.bottom(), INK);
    }

    /** The eye means a question is selected. It is independent of the target and its history.
     * 眼睛只表示已选中问题，与目标或占卜历史无关。 */
    static void spread(DrawContext c, Panel panel, int titleEnd, int paidX, boolean selected) {
        Rect f = panel.frame();
        int x = panel.bounds().x();
        int space = paidX - 16 - titleEnd;
        textures(255, () -> {
            if (panel.windowWidth() > 0) {
                boolean small = f.height() <= 216;
                c.drawTexture(COMPARTMENT, x, f.y(), small ? 96 : 0, (small ? 216 : 300) - f.height(),
                        panel.windowWidth(), f.height(), 192, 300);
                if (selected) {
                    c.drawTexture(EYE, x + 32, f.bottom() - 63, 0, 0, 33, 53, 33, 53);
                }
                if (space >= 104) {
                    c.drawTexture(PHASES, titleEnd + (space - 104) / 2, f.y() + 1, 0, 0, 104, 22, 104, 44);
                }
            } else if (space >= 52) {
                c.drawTexture(PHASES, titleEnd + (space - 52) / 2, f.y() + 1, selected ? 52 : 0, 22, 52, 22, 104, 44);
            }
        });
    }

    /** The table's backing and title band, fills only. / 表格底板与标题带，仅含填充。 */
    public static void snapshot(DrawContext c, TarotDivinationHudLayout.Geometry g, int backing) {
        int left = g.backingLeft();
        int right = g.backingRight();
        int top = g.backingTop();
        int bottom = g.backingBottom();
        int seam = g.separatorY();
        InventoryCardPaint.roundedFill(c, left, top, right - left, bottom - top, 0xE01D183D);
        if (backing >>> 24 != 0) {
            InventoryCardPaint.roundedFill(c, left, top, right - left, bottom - top, backing);
        }
        InventoryCardPaint.roundedFill(c, left, top, right - left, seam - top, SILK);
        c.fill(left, seam, right, seam + 1, THREAD);
    }

    /** The strips forming the notch never overlap during the fade. / 渐隐时组成缺口的各条色带不重叠。 */
    public static void ribbon(DrawContext c, TarotReadingSlipLayout.Geometry g, int frame, boolean positive, int alpha) {
        int x = g.ribbonX(frame);
        int y = g.ribbonY();
        int end = g.x() + g.width();
        int bottom = y + g.ribbonHeight();
        int accent = TarotReadingSlipLayout.withAlpha(positive ? 0xFF81FFD1 : 0xFFFF99A1, alpha);
        int silk = TarotReadingSlipLayout.withAlpha(CLOTH, alpha);
        int edge = TarotReadingSlipLayout.withAlpha(THREAD, alpha);
        c.fill(x, y, end, y + 1, edge);
        c.fill(x, bottom - 1, end, bottom, edge);
        c.fill(x, y + 1, end - 1, y + 5, silk);
        c.fill(x, bottom - 5, end - 1, bottom - 1, silk);
        c.fill(x, y + 5, end - 3, bottom - 5, silk);
        c.fill(end - 3, y + 5, end - 2, y + 7, silk);
        c.fill(end - 3, bottom - 7, end - 2, bottom - 5, silk);
        InventoryCardPaint.bitmap(c, end - 12, y + g.ribbonHeight() / 2 - 2, accent, positive ? CHECK : CROSS);
    }

    /** Native-size silhouettes keep the card still about its vertical axis. / 按原尺寸逐帧绘制，翻牌轴线固定。 */
    public static void turn(DrawContext c, int x, int y, int frame, int alpha) {
        int w = TarotReadingSlipLayout.CARD_W;
        int h = TarotReadingSlipLayout.CARD_H;
        textures(alpha, () -> c.drawTexture(TURN, x, y, frame * w, 0, w, h, 7 * w, h));
    }

    private static void textures(int alpha, Runnable draw) {
        float[] color = RenderSystem.getShaderColor();
        float red = color[0];
        float green = color[1];
        float blue = color[2];
        float opacity = color[3];
        boolean blending = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.enableBlend();
        try {
            if (!blending) {
                RenderSystem.defaultBlendFunc();
            }
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha / 255.0F);
            draw.run();
        } finally {
            RenderSystem.setShaderColor(red, green, blue, opacity);
            if (!blending) {
                RenderSystem.disableBlend();
            }
        }
    }

    /** Retain the registry hue while keeping dark factions legible. / 保留注册色相，同时提亮深色阵营。 */
    public static int suitColor(int rgb) {
        return InventoryCardPaint.mix(0xFF000000 | rgb, TEXT, 0.25D);
    }

    /** A common suit on the jump tab, section head and count. / 跳转标签、分区和人数共用同一花色。 */
    public static void suit(DrawContext c, Section section, int x, int y, int color) {
        String[] glyph = switch (section) {
            case CIVILIAN -> SUN;
            case KILLER -> MOON;
            case NEUTRAL -> SCALES;
            case WITCH -> HAT;
            case JIAHAO -> CROWN;
            case SPECIAL -> STAR;
            case PLAYERS -> throw new IllegalArgumentException("Passengers have no faction");
        };
        InventoryCardPaint.bitmap(c, x, y, color, glyph);
    }

    static void tab(DrawContext c, Rect tab, Section section, int color, boolean present, boolean active, boolean hot) {
        int x = tab.x();
        int y = tab.y();
        if (!present) {
            InventoryCardPaint.diamondOutline(c, x + 3, y + 4, 0xFF9284C6);
            return;
        }
        InventoryCardPaint.roundedFill(c, x, y, tab.width(), tab.height(), hot ? PAPER : active ? color : CLOTH);
        suit(c, section, x + TarotLedgerLayout.TAB_MARK_X, y + TarotLedgerLayout.TAB_MARK_Y,
                active || hot ? INK : color);
        if (active) {
            c.fill(x + 3, y + 12, x + 8, y + 13, INK);
        }
        if (hot) {
            c.fill(x + 2, y, x + 9, y + 1, GOLD);
        }
    }

    static void search(DrawContext c, Panel panel, boolean focused, boolean clear, boolean hot) {
        Rect well = panel.well();
        InventoryCardPaint.roundedFill(c, well.x(), well.y(), well.width(), well.height(), INK);
        if (focused) {
            c.fill(well.x() + 1, well.bottom() - 1, well.right() - 1, well.bottom(), GOLD);
        }
        magnifier(c, well.x() + TarotLedgerLayout.MAGNIFIER_INSET, well.y() + 2, focused ? GOLD : MUTED);
        if (clear) {
            if (hot) {
                InventoryCardPaint.roundedFill(c, panel.clearX() - 2, panel.clearY() - 2, 9, 9, SILK);
            }
            InventoryCardPaint.bitmap(c, panel.clearX(), panel.clearY(), hot ? GOLD : TEXT, CROSS);
        }
    }

    static void magnifier(DrawContext c, int x, int y, int color) {
        InventoryCardPaint.bitmap(c, x, y, color, MAGNIFIER);
    }

    static void coin(DrawContext c, int x, int y) {
        InventoryCardPaint.roundedFill(c, x, y, 8, 8, 0xFFD6962E);
        InventoryCardPaint.roundedFill(c, x, y, 7, 7, GOLD);
        c.fill(x + 2, y + 1, x + 3, y + 5, PAPER);
        c.fill(x + 4, y + 2, x + 5, y + 6, 0xFFAE651D);
    }

    static void header(DrawContext c, Panel panel, Section section, int y, int color, boolean identity) {
        c.fill(panel.viewport().x(), y, panel.rodX(), y + TarotLedgerLayout.HEADER_H, INK);
        if (identity) {
            suit(c, section, panel.headerMarkX() - 1, y + TarotLedgerLayout.HEADER_MARK_Y, color);
        }
    }

    static void track(DrawContext c, Panel panel, Content content, int scroll, @Nullable RunningHead head) {
        int x = panel.rodX();
        int left = panel.viewport().x();
        if (head != null) {
            int fade = TarotLedgerLayout.topFade(panel, head, scroll);
            if (fade > 0) {
                int top = head.bottom();
                c.fillGradient(left, top, x, top + fade, CLOTH, CLOTH & 0xFFFFFF);
            }
        }
        int fade = TarotLedgerLayout.bottomFade(panel, content, scroll);
        if (fade > 0) {
            int bottom = panel.viewBottom();
            c.fillGradient(left, bottom - fade, x, bottom, CLOTH & 0xFFFFFF, CLOTH);
        }
        c.fill(x + 1, panel.viewTop(), x + 2, panel.viewBottom(), THREAD);
    }

    static void tick(DrawContext c, int x, int y, int color) {
        c.fill(x, y, x + TarotLedgerLayout.GUTTER, y + 1, color);
    }

    static void thumb(DrawContext c, Rect thumb, boolean hot) {
        int x = thumb.x();
        int y = thumb.y();
        c.fill(x, y, thumb.right(), thumb.bottom(), hot ? PAPER : GOLD);
        c.fill(x, y + 1, x + 1, thumb.bottom() - 1, PAPER);
        if (hot) {
            c.fill(x, y + 2, thumb.right(), y + 3, INK);
        }
    }

    static void stamp(DrawContext c, int x, int y, int mode, boolean positive) {
        int tint = InventoryCardPaint.mix(TarotLedgerPaint.stampColor(mode, positive), TEXT, 0.45D);
        InventoryCardPaint.roundedFill(c, x - 2, y - 2, 9, 9, positive ? 0xFF15404A : 0xFF522040);
        InventoryCardPaint.bitmap(c, x, y, tint, positive ? CHECK : CROSS);
    }

    static void row(DrawContext c, Rect r, boolean selected, boolean hot, int tint, boolean player) {
        int x = r.x() + TarotLedgerLayout.CELL_GEM_X;
        int y = r.y() + TarotLedgerLayout.CELL_GEM_Y;
        if (selected) {
            InventoryCardPaint.roundedFill(c, r.x(), r.y(), r.width(), r.height(), hot ? PAPER : GOLD);
            InventoryCardPaint.bitmap(c, x, y, INK, POINT);
            if (hot) {
                c.fill(r.x() + 1, r.bottom() - 1, r.right() - 1, r.bottom(), 0xFFC78744);
            }
        } else {
            if (hot) {
                c.fill(r.x(), r.y(), r.right(), r.bottom(), 0xFF493D83);
                c.fill(r.x(), r.y() + 1, r.x() + 1, r.bottom() - 1, MUTED);
            }
            mark(c, x, y, tint, player);
        }
    }

    static void mark(DrawContext c, int x, int y, int tint, boolean player) {
        if (player) {
            InventoryCardPaint.bitmap(c, x, y, GOLD, HOLLOW);
        } else {
            InventoryCardPaint.bitmap(c, x, y, tint, GEM);
            c.fill(x + 2, y + 1, x + 3, y + 2, PAPER);
        }
    }

    static void footer(DrawContext c, Rect key, Rect button, boolean enabled, boolean hot) {
        InventoryCardPaint.roundedOutline(c, key.x(), key.y(), key.width(), key.height(), THREAD);
        int x = button.x();
        int y = button.y();
        int w = button.width();
        int h = button.height();
        InventoryCardPaint.roundedFill(c, x, y, w, h, enabled ? hot ? PAPER : GOLD : 0xFF342F53);
        if (enabled) {
            c.fill(x + 1, y + h - 1, button.right() - 1, y + h, 0xFFC78744);
            InventoryCardPaint.bitmap(c, x + 4, y + 4, INK, hot ? POINT : STARLET);
        } else {
            InventoryCardPaint.diamondOutline(c, x + 4, y + 4, MUTED);
        }
    }

    static void tooltip(DrawContext c, Rect box) {
        InventoryCardPaint.roundedFill(c, box.x() - 4, box.y() - 4, box.width() + 8, box.height() + 8, INK);
        InventoryCardPaint.roundedOutline(c, box.x() - 4, box.y() - 4, box.width() + 8, box.height() + 8, MUTED);
    }
}
