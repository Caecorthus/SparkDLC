package dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutLayout.Rect;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import net.minecraft.client.gui.DrawContext;

import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutLayout.*;
import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui.TacticalPalette.*;

/**
 * Client only. The look of the loadout screen in the team fight "blueprint" palette ({@code TacticalPalette}): a navy
 * sheet with pale hairlines, cyan accents for what is chosen, dotted outlines for what cannot be used, crop-marked
 * item wells and dashed empty sockets. Every shape of the screen lives here and every position in
 * {@link LoadoutLayout}, so a restyle touches these two classes only. Primitives are fill-only and never draw text;
 * the screen draws text afterwards in the colours chosen here.
 * 仅客户端。配装界面采用团队战「蓝图」配色（{@code TacticalPalette}）的外观：海军蓝图纸、浅色细线、已选内容用青色强调、不可用内容
 * 为点线框、带裁切角标的物品井与虚线空插座。界面的所有图形都在此处、所有位置都在 {@link LoadoutLayout}，换皮只需改动这两个类。
 * 原语只做填充、从不绘制文字；界面随后用这里选定的颜色绘制文字。
 */
public final class LoadoutPaint {
    public static final int SHADOW = 0x66000000;
    /** Chosen-thing fill: BODY with 12% cyan. 已选内容填充：BODY 混入 12% 青色。 */
    public static final int CHOSEN_FILL = InventoryCardPaint.mix(BODY, CYAN, 0.12);
    public static final int GRID = InventoryCardPaint.mix(BODY_DK, LINE_FAINT, 0.35);
    public static final int ROW_RULE = InventoryCardPaint.mix(BODY, LINE_FAINT, 0.5);
    public static final int CONFIRM_FILL = InventoryCardPaint.mix(BODY, CYAN_DK, 0.55);
    public static final int CONFIRM_HOT = InventoryCardPaint.mix(BODY, CYAN, 0.45);

    static final String[] RETICLE = {"...###...", ".##.#.##.", ".#..#..#.", "#.......#", "###...###",
            "#.......#", ".#..#..#.", ".##.#.##.", "...###..."};
    static final String[] CHECK = {"......#", ".....#.", "#...#..", ".#.#...", "..#...."};
    /** A wrench, the Refit button's glyph, 7 x 7. 扳手，改装按钮的图形，7 × 7。 */
    static final String[] WRENCH = {"....#.#", "....###", "...##..", "..##...", ".##....", "##.....", "#......"};
    static final String[] RADIO = {"..###..", ".#...#.", "#.....#", "#.....#", "#.....#", ".#...#.", "..###.."};
    static final String[] RADIO_DOT = {".#.", "###", ".#."};
    static final String[] MINUS = {"#####"};
    static final String[] PLUS = {"..#..", "..#..", "#####", "..#..", "..#.."};

    /** Interactive states. 交互状态。 */
    public enum State {
        OFF,
        ON,
        HOT,
        CHOSEN
    }

    private LoadoutPaint() {
    }

    // ---- text colours / 文字颜色 ----

    public static int labelColor(State state) {
        return switch (state) {
            case OFF -> OFF;
            case ON -> MUTED;
            case HOT -> TEXT;
            case CHOSEN -> TEXT_HI;
        };
    }

    public static int buttonText(State state, boolean primary) {
        return switch (state) {
            case OFF -> OFF;
            case ON -> primary ? TEXT_HI : TEXT;
            case HOT, CHOSEN -> TEXT_HI;
        };
    }

    // ---- sheet / 图纸 ----

    public static void scrim(DrawContext c, int width, int height) {
        c.fill(0, 0, width, height, SCRIM);
    }

    /**
     * The sheet: shadow, navy body, outer trim, inner frame with zone ticks, the title rule, the two column dividers,
     * the footer rule and the title reticle. 图纸：投影、海军蓝底、外框、带分区刻度的内框、标题线、两条分栏线、页脚线与标题准星。
     */
    public static void sheet(DrawContext c) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(PANEL_W, 2, PANEL_W + 1, PANEL_H, SHADOW);
            c.fill(2, PANEL_H, PANEL_W, PANEL_H + 1, SHADOW);
            c.fill(0, 0, PANEL_W, PANEL_H, BODY);
            rect(c, 0, 0, PANEL_W, PANEL_H, LINE_DIM);
            rect(c, INNER, INNER, PANEL_W - 2 * INNER, PANEL_H - 2 * INNER, LINE_FAINT);
            for (int x = INNER + 40; x < PANEL_W - INNER; x += 40) {
                c.fill(x, 1, x + 1, INNER, LINE_DIM);
                c.fill(x, PANEL_H - INNER, x + 1, PANEL_H - 1, LINE_DIM);
            }
            for (int y = INNER + 40; y < PANEL_H - INNER; y += 40) {
                c.fill(1, y, INNER, y + 1, LINE_DIM);
                c.fill(PANEL_W - INNER, y, PANEL_W - 1, y + 1, LINE_DIM);
            }
            c.fill(INNER + 1, TITLE_RULE_Y, PANEL_W - INNER - 1, TITLE_RULE_Y + 1, LINE);
            c.fill(DIVIDER1_X, TITLE_RULE_Y + 1, DIVIDER1_X + 1, FOOTER_RULE_Y, LINE_FAINT);
            c.fill(DIVIDER2_X, TITLE_RULE_Y + 1, DIVIDER2_X + 1, FOOTER_RULE_Y, LINE_FAINT);
            c.fill(INNER + 1, FOOTER_RULE_Y, PANEL_W - INNER - 1, FOOTER_RULE_Y + 1, LINE_DIM);
            InventoryCardPaint.bitmap(c, TITLE_ICON_X, TITLE_ICON_Y, CYAN, RETICLE);
        });
    }

    /** A section header's rule from {@code x0} to {@code x1}, with a cyan lead-in. 分区标题线，起头一段为青色。 */
    public static void headerRule(DrawContext c, int x0, int x1) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(x0, HEADER_RULE_Y, x1, HEADER_RULE_Y + 1, LINE_FAINT);
            c.fill(x0, HEADER_RULE_Y, Math.min(x1, x0 + 14), HEADER_RULE_Y + 1, CYAN);
        });
    }

    /** A thin rule at {@code y}. 位于 {@code y} 的细线。 */
    public static void rule(DrawContext c, int x0, int x1, int y) {
        c.fill(x0, y, x1, y + 1, LINE_FAINT);
    }

    // ---- rail / 左栏 ----

    /**
     * A section tab: the active one is tinted with a cyan bar on its left edge and a pale frame; a hovered one gets a
     * soft tint. 分区标签：当前标签带青色左边条、浅色外框与底色；悬停标签为淡底色。
     */
    public static void tab(DrawContext c, Rect tab, boolean active, boolean hovered) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(tab.x(), tab.y(), tab.right(), tab.bottom(), active ? CHOSEN_FILL : BODY);
            if (hovered && !active) {
                c.fill(tab.x() + 1, tab.y() + 1, tab.right() - 1, tab.bottom() - 1, ROW_HOVER);
            }
            rect(c, tab.x(), tab.y(), tab.w(), tab.h(), active ? LINE_DIM : hovered ? LINE_FAINT : BODY_DK);
            if (active) {
                c.fill(tab.x(), tab.y(), tab.x() + 2, tab.bottom(), CYAN);
            }
        });
    }

    /**
     * Six attachment pips: filled cyan when fitted, an outline when free, a dim dot when the slot takes nothing.
     * 六个配件点：已安装为实心青色，可装为空心框，不能装任何配件为暗点。
     */
    public static void pips(DrawContext c, int x, int y, boolean[] usable, boolean[] fitted) {
        InventoryCardPaint.batch(c, () -> {
            for (int i = 0; i < usable.length; i++) {
                int px = x + i * PIP_PITCH;
                if (fitted[i]) {
                    c.fill(px, y, px + PIP, y + PIP, CYAN);
                } else if (usable[i]) {
                    rect(c, px, y, PIP, PIP, LINE_DIM);
                } else {
                    c.fill(px + 2, y + 2, px + 3, y + 3, LINE_FAINT);
                }
            }
        });
    }

    // ---- chips and buttons / 标签与按钮 ----

    /** A filter chip or the back chip. 筛选标签或返回标签。 */
    public static void chip(DrawContext c, Rect chip, State state) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(chip.x(), chip.y(), chip.right(), chip.bottom(), switch (state) {
                case CHOSEN -> CHOSEN_FILL;
                case HOT -> InventoryCardPaint.mix(BODY, CYAN, 0.06);
                default -> BODY;
            });
            switch (state) {
                case OFF -> dottedRect(c, chip.x(), chip.y(), chip.w(), chip.h(), LINE_FAINT);
                case ON -> rect(c, chip.x(), chip.y(), chip.w(), chip.h(), LINE_FAINT);
                case HOT -> rect(c, chip.x(), chip.y(), chip.w(), chip.h(), LINE_DIM);
                case CHOSEN -> rect(c, chip.x(), chip.y(), chip.w(), chip.h(), CYAN);
            }
        });
    }

    /**
     * Footer button. The primary one (Confirm) is a filled cyan plate; the other a line box. HOT adds corner notches.
     * 页脚按钮。主按钮（确认）为青色实心底板，其他为线框。HOT 时加角点。
     */
    public static void button(DrawContext c, Rect b, State state, boolean primary) {
        InventoryCardPaint.batch(c, () -> {
            int x = b.x();
            int y = b.y();
            int w = b.w();
            int h = b.h();
            if (state == State.OFF) {
                c.fill(x, y, x + w, y + h, BODY);
                dottedRect(c, x, y, w, h, LINE_FAINT);
                return;
            }
            boolean hot = state == State.HOT;
            int fill = primary ? (hot ? CONFIRM_HOT : CONFIRM_FILL) : (hot ? InventoryCardPaint.mix(BODY, CYAN, 0.10)
                    : BODY);
            c.fill(x, y, x + w, y + h, fill);
            rect(c, x, y, w, h, primary || hot ? CYAN : LINE_DIM);
            if (hot) {
                c.fill(x - 1, y - 1, x, y, CYAN);
                c.fill(x + w, y - 1, x + w + 1, y, CYAN);
                c.fill(x - 1, y + h, x, y + h + 1, CYAN);
                c.fill(x + w, y + h, x + w + 1, y + h + 1, CYAN);
            }
        });
    }

    /**
     * The Refit button: an accented line box (cyan-dark frame, a cyan bar on its left edge, a faint cyan tint) so it
     * reads as an action apart from the footer pair; dotted when it cannot be used. The screen adds the wrench and
     * label. 改装按钮：带强调的线框（深青色框、左缘青色条、淡青底色），与页脚两个按钮区分开；不可用时为点线框。扳手与文字由界面绘制。
     */
    public static void refitButton(DrawContext c, Rect b, State state) {
        InventoryCardPaint.batch(c, () -> {
            if (state == State.OFF) {
                c.fill(b.x(), b.y(), b.right(), b.bottom(), BODY);
                dottedRect(c, b.x(), b.y(), b.w(), b.h(), LINE_FAINT);
                return;
            }
            boolean hot = state == State.HOT;
            c.fill(b.x(), b.y(), b.right(), b.bottom(), InventoryCardPaint.mix(BODY, CYAN, hot ? 0.16 : 0.07));
            rect(c, b.x(), b.y(), b.w(), b.h(), hot ? CYAN : CYAN_DK);
            c.fill(b.x(), b.y(), b.x() + 2, b.bottom(), CYAN);
        });
    }

    public static void wrench(DrawContext c, int x, int y, int color) {
        InventoryCardPaint.batch(c, () -> InventoryCardPaint.bitmap(c, x, y, color, WRENCH));
    }

    /** A sub-heading's rule from {@code x0} to {@code x1}, centred on a text line at {@code y}. 小标题细线，与位于 y 的文字行居中对齐。 */
    public static void subheadRule(DrawContext c, int x0, int x1, int y) {
        if (x1 > x0) {
            c.fill(x0, y + 4, x1, y + 5, LINE_FAINT);
        }
    }

    // ---- gear page / 随身装备页 ----

    /**
     * A melee radio tile: tinted and framed in cyan when it is the weapon carried, softly tinted on hover, a faint
     * frame otherwise; a radio ring at its top-left, filled when chosen.
     * 近战单选卡片：为所携带武器时带底色与青色框，悬停时为淡底色，其余为浅框；左上角为单选圈，选中时实心。
     */
    public static void meleeTile(DrawContext c, Rect tile, State state) {
        boolean chosen = state == State.CHOSEN;
        boolean hot = state == State.HOT;
        InventoryCardPaint.batch(c, () -> {
            c.fill(tile.x(), tile.y(), tile.right(), tile.bottom(), chosen ? CHOSEN_FILL : BODY);
            if (hot) {
                c.fill(tile.x() + 1, tile.y() + 1, tile.right() - 1, tile.bottom() - 1, ROW_HOVER);
            }
            rect(c, tile.x(), tile.y(), tile.w(), tile.h(), chosen ? CYAN : hot ? LINE_DIM : LINE_FAINT);
            int rx = tile.x() + RADIO_X;
            int ry = tile.y() + RADIO_Y;
            InventoryCardPaint.bitmap(c, rx, ry, chosen ? CYAN : hot ? LINE_DIM : LINE_FAINT, RADIO);
            if (chosen) {
                InventoryCardPaint.bitmap(c, rx + 2, ry + 2, CYAN, RADIO_DOT);
            }
        });
    }

    /**
     * One − or + button of a stepper: a line box with its glyph; dotted and dim when the step would leave 1..max.
     * 步进器的一个 − 或 + 按钮：带图形的线框；步进会超出 1..上限时为暗色点线框。
     */
    public static void stepButton(DrawContext c, Rect b, boolean plus, State state) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(b.x(), b.y(), b.right(), b.bottom(), state == State.HOT ? InventoryCardPaint.mix(BODY, CYAN, 0.16)
                    : BODY_DK);
            int color = switch (state) {
                case OFF -> OFF;
                case HOT -> TEXT_HI;
                default -> CYAN;
            };
            if (state == State.OFF) {
                dottedRect(c, b.x(), b.y(), b.w(), b.h(), LINE_FAINT);
            } else {
                rect(c, b.x(), b.y(), b.w(), b.h(), state == State.HOT ? CYAN : LINE_DIM);
            }
            if (plus) {
                InventoryCardPaint.bitmap(c, b.x() + (b.w() - 5) / 2, b.y() + (b.h() - 5) / 2, color, PLUS);
            } else {
                InventoryCardPaint.bitmap(c, b.x() + (b.w() - 5) / 2, b.y() + b.h() / 2, color, MINUS);
            }
        });
    }

    // ---- list / 列表 ----

    /**
     * A list row: the chosen one tinted with a cyan bar on its left edge, a hovered one softly tinted, and a faint
     * rule underneath. 列表行：已选行带底色与青色左边条，悬停行为淡底色，行下有细线。
     */
    public static void row(DrawContext c, Rect row, boolean chosen, boolean hovered) {
        InventoryCardPaint.batch(c, () -> {
            if (chosen) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, CHOSEN_FILL);
                c.fill(row.x(), row.y(), row.x() + ROW_BAR_W, row.bottom() - 1, CYAN);
            }
            if (hovered) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, chosen ? ROW_HOVER : HOVER);
            }
            c.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), ROW_RULE);
        });
    }

    /** The 7 x 5 check mark of a chosen row. 已选行的 7 × 5 勾号。 */
    public static void check(DrawContext c, int x, int y, int color) {
        InventoryCardPaint.batch(c, () -> InventoryCardPaint.bitmap(c, x, y, color, CHECK));
    }

    /** A toggle box; a check inside when on. 开关方框；开启时内有勾号。 */
    public static void checkbox(DrawContext c, Rect box, boolean on, boolean hovered) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(box.x(), box.y(), box.right(), box.bottom(), on ? CHOSEN_FILL : BODY_DK);
            rect(c, box.x(), box.y(), box.w(), box.h(), on ? CYAN : hovered ? LINE_DIM : LINE_FAINT);
            if (on) {
                InventoryCardPaint.bitmap(c, box.x() + 1, box.y() + 2, CYAN, CHECK);
            }
        });
    }

    /** A type tag: a hairline box the screen writes the type into. 类型标签：细线框，由界面写入类型。 */
    public static void tag(DrawContext c, int x, int y, int textWidth) {
        InventoryCardPaint.batch(c, () -> rect(c, x, y, textWidth + 2 * TAG_PAD, TAG_H, LINE_FAINT));
    }

    public static int tagWidth(int textWidth) {
        return textWidth + 2 * TAG_PAD;
    }

    public static void scrollbar(DrawContext c, Rect rod, Rect thumb, boolean hot) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(rod.x(), rod.y(), rod.right(), rod.bottom(), LINE_FAINT);
            c.fill(thumb.x(), thumb.y(), thumb.right(), thumb.bottom(), hot ? TEXT_HI : CYAN);
        });
    }

    // ---- wells / 物品井 ----

    /**
     * An item well: dark square with crop marks; cyan marks when chosen, a dotted outline when off.
     * 物品井：带裁切角标的深色方块；已选时角标为青色，不可用时为点线框。
     */
    public static void well(DrawContext c, Rect well, State state) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(well.x(), well.y(), well.right(), well.bottom(), BODY_DK);
            switch (state) {
                case OFF -> dottedRect(c, well.x(), well.y(), well.w(), well.h(), LINE_FAINT);
                case ON -> cropMarks(c, well.x(), well.y(), well.w(), well.h(), LINE_DIM);
                case HOT -> {
                    rect(c, well.x(), well.y(), well.w(), well.h(), LINE_FAINT);
                    cropMarks(c, well.x(), well.y(), well.w(), well.h(), LINE);
                }
                case CHOSEN -> {
                    rect(c, well.x(), well.y(), well.w(), well.h(), CYAN_DK);
                    cropMarks(c, well.x(), well.y(), well.w(), well.h(), CYAN);
                }
            }
        });
    }

    /**
     * The big detail well: a fine blueprint grid behind the gun, a centre cross and crop marks.
     * 详情大物品井：枪后方的细蓝图网格、中心十字与裁切角标。
     */
    public static void bigWell(DrawContext c, Rect well) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(well.x(), well.y(), well.right(), well.bottom(), BODY_DK);
            for (int x = well.x() + 6; x < well.right() - 1; x += 6) {
                c.fill(x, well.y() + 1, x + 1, well.bottom() - 1, GRID);
            }
            for (int y = well.y() + 6; y < well.bottom() - 1; y += 6) {
                c.fill(well.x() + 1, y, well.right() - 1, y + 1, GRID);
            }
            int cx = well.x() + well.w() / 2;
            int cy = well.y() + well.h() / 2;
            c.fill(well.x() + 1, cy, well.x() + 6, cy + 1, LINE_FAINT);
            c.fill(well.right() - 6, cy, well.right() - 1, cy + 1, LINE_FAINT);
            c.fill(cx, well.y() + 1, cx + 1, well.y() + 5, LINE_FAINT);
            c.fill(cx, well.bottom() - 5, cx + 1, well.bottom() - 1, LINE_FAINT);
            rect(c, well.x(), well.y(), well.w(), well.h(), LINE_FAINT);
            cropMarks(c, well.x(), well.y(), well.w(), well.h(), LINE_DIM);
        });
    }

    /** Empty socket: a dashed square of {@code size}. 空插座：边长为 size 的虚线方框。 */
    public static void socket(DrawContext c, int x, int y, int size) {
        InventoryCardPaint.batch(c, () -> dashedRect(c, x, y, size, size, LINE_FAINT, 2, 1));
    }

    // ---- tooltip / 提示框 ----

    /**
     * Blueprint tooltip frame around content (x, y, w, h); the rule under the first line only with more lines.
     * 包住内容区的蓝图风提示框；有多行时才在第一行下画分隔线。
     */
    public static void tooltip(DrawContext c, int x, int y, int w, int h, boolean ruled) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(x - 4, y - 4, x + w + 4, y + h + 4, TIP_BG);
            rect(c, x - 4, y - 4, w + 8, h + 8, CYAN_DK);
            cropMarks(c, x - 4, y - 4, w + 8, h + 8, CYAN);
            if (ruled) {
                c.fill(x, y + 10, x + w, y + 11, LINE_FAINT);
            }
        });
    }

    // ---- shapes / 图形 ----

    static void rect(DrawContext c, int x, int y, int w, int h, int color) {
        c.fill(x, y, x + w, y + 1, color);
        c.fill(x, y + h - 1, x + w, y + h, color);
        c.fill(x, y + 1, x + 1, y + h - 1, color);
        c.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static void dottedRect(DrawContext c, int x, int y, int w, int h, int color) {
        for (int k = 0; k < w; k += 2) {
            c.fill(x + k, y, x + k + 1, y + 1, color);
            c.fill(x + k, y + h - 1, x + k + 1, y + h, color);
        }
        for (int k = 0; k < h; k += 2) {
            c.fill(x, y + k, x + 1, y + k + 1, color);
            c.fill(x + w - 1, y + k, x + w, y + k + 1, color);
        }
    }

    private static void dashedRect(DrawContext c, int x, int y, int w, int h, int color, int on, int off) {
        for (int k = 0; k < w; k++) {
            if (k % (on + off) < on) {
                c.fill(x + k, y, x + k + 1, y + 1, color);
                c.fill(x + k, y + h - 1, x + k + 1, y + h, color);
            }
        }
        for (int k = 0; k < h; k++) {
            if (k % (on + off) < on) {
                c.fill(x, y + k, x + 1, y + k + 1, color);
                c.fill(x + w - 1, y + k, x + w, y + k + 1, color);
            }
        }
    }

    private static void cropMarks(DrawContext c, int x, int y, int w, int h, int color) {
        int[][] corners = {{x, y, 1, 1}, {x + w - 1, y, -1, 1}, {x, y + h - 1, 1, -1}, {x + w - 1, y + h - 1, -1, -1}};
        for (int[] corner : corners) {
            for (int k = 0; k < 3; k++) {
                c.fill(corner[0] + k * corner[2], corner[1], corner[0] + k * corner[2] + 1, corner[1] + 1, color);
                c.fill(corner[0], corner[1] + k * corner[3], corner[0] + 1, corner[1] + k * corner[3] + 1, color);
            }
        }
    }
}
