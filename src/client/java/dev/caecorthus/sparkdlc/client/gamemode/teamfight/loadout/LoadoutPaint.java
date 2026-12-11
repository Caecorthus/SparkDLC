package dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutLayout.Rect;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import net.minecraft.client.gui.DrawContext;

import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.loadout.LoadoutLayout.*;
import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui.TeamFightPalette.*;

/**
 * Client only. The look of the loadout screen in the plain grey of {@code TeamFightPalette} (owner 2026-12-07: simple,
 * a grey ground): flat fills, few lines, a lighter surface and a white bar for what is chosen, no decoration. Every
 * shape of the screen lives here and every position in {@link LoadoutLayout}, so a restyle touches these two classes
 * (and the palette) only. Primitives are fill-only and never draw text; the screen draws text afterwards in the
 * colours chosen here.
 * 仅客户端。配装界面采用 {@code TeamFightPalette} 的朴素灰色外观（所有者 2026-12-07：简洁风，灰底）：平涂填充、尽量少的线条，
 * 已选内容用更亮的表面与白色边条，不加装饰。界面的所有图形都在此处、所有位置都在 {@link LoadoutLayout}，换皮只需改动这两个类
 * （与配色类）。原语只做填充、从不绘制文字；界面随后用这里选定的颜色绘制文字。
 */
public final class LoadoutPaint {
    private static final int ROW_RULE = 0xFF313131;
    private static final int THUMB = 0xFF6A6A6A;
    private static final int THUMB_HOT = 0xFF9A9A9A;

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
            case ON, HOT, CHOSEN -> primary ? INK : TEXT_HI;
        };
    }

    // ---- sheet / 底板 ----

    public static void scrim(DrawContext c, int width, int height) {
        c.fill(0, 0, width, height, SCRIM);
    }

    /**
     * The sheet: a grey body with a one-pixel frame, the title rule, the two column dividers and the footer rule.
     * 底板：带一像素外框的灰色底、标题线、两条分栏线与页脚线。
     */
    public static void sheet(DrawContext c) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(0, 0, PANEL_W, PANEL_H, BODY);
            rect(c, 0, 0, PANEL_W, PANEL_H, LINE);
            c.fill(1, TITLE_RULE_Y, PANEL_W - 1, TITLE_RULE_Y + 1, LINE_FAINT);
            c.fill(DIVIDER1_X, TITLE_RULE_Y + 1, DIVIDER1_X + 1, FOOTER_RULE_Y, LINE_FAINT);
            c.fill(DIVIDER2_X, TITLE_RULE_Y + 1, DIVIDER2_X + 1, FOOTER_RULE_Y, LINE_FAINT);
            c.fill(1, FOOTER_RULE_Y, PANEL_W - 1, FOOTER_RULE_Y + 1, LINE_FAINT);
        });
    }

    /** A section header's rule from {@code x0} to {@code x1}. 分区标题线。 */
    public static void headerRule(DrawContext c, int x0, int x1) {
        c.fill(x0, HEADER_RULE_Y, x1, HEADER_RULE_Y + 1, LINE_FAINT);
    }

    /** A thin rule at {@code y}. 位于 {@code y} 的细线。 */
    public static void rule(DrawContext c, int x0, int x1, int y) {
        c.fill(x0, y, x1, y + 1, LINE_FAINT);
    }

    // ---- rail / 左栏 ----

    /**
     * A section tab: the active one is a lighter surface with a white bar on its left edge; a hovered one is softly
     * lit; the rest lie flat on the sheet. 分区标签：当前标签为更亮的表面并带白色左边条；悬停标签微亮；其余平铺在底板上。
     */
    public static void tab(DrawContext c, Rect tab, boolean active, boolean hovered) {
        InventoryCardPaint.batch(c, () -> {
            if (active) {
                c.fill(tab.x(), tab.y(), tab.right(), tab.bottom(), CHOSEN_FILL);
                c.fill(tab.x(), tab.y(), tab.x() + 2, tab.bottom(), ACCENT);
            } else if (hovered) {
                c.fill(tab.x(), tab.y(), tab.right(), tab.bottom(), RAISED);
            }
        });
    }

    /**
     * Six attachment pips: filled white when fitted, an outline when free, a dim dot when the slot takes nothing.
     * 六个配件点：已安装为实心白色，可装为空心框，不能装任何配件为暗点。
     */
    public static void pips(DrawContext c, int x, int y, boolean[] usable, boolean[] fitted) {
        InventoryCardPaint.batch(c, () -> {
            for (int i = 0; i < usable.length; i++) {
                int px = x + i * PIP_PITCH;
                if (fitted[i]) {
                    c.fill(px, y, px + PIP, y + PIP, ACCENT);
                } else if (usable[i]) {
                    rect(c, px, y, PIP, PIP, FAINT);
                } else {
                    c.fill(px + 2, y + 2, px + 3, y + 3, LINE);
                }
            }
        });
    }

    // ---- chips and buttons / 标签与按钮 ----

    /** A filter chip or the back chip: a flat surface, lighter when chosen. 筛选标签或返回标签：平涂表面，已选时更亮。 */
    public static void chip(DrawContext c, Rect chip, State state) {
        c.fill(chip.x(), chip.y(), chip.right(), chip.bottom(), switch (state) {
            case OFF -> BODY_DK;
            case ON -> RAISED;
            case HOT -> RAISED_HOT;
            case CHOSEN -> CHOSEN_FILL;
        });
        if (state == State.CHOSEN) {
            c.fill(chip.x(), chip.bottom() - 1, chip.right(), chip.bottom(), ACCENT);
        }
    }

    /**
     * Footer button. The primary one (Confirm) is a light plate with dark text; the other a flat grey surface.
     * 页脚按钮。主按钮（确认）为浅色底板配深色文字，其他为平涂灰色表面。
     */
    public static void button(DrawContext c, Rect b, State state, boolean primary) {
        boolean hot = state == State.HOT;
        int fill = state == State.OFF ? BODY_DK : primary ? (hot ? PRIMARY_HOT : PRIMARY) : (hot ? RAISED_HOT
                : RAISED);
        c.fill(b.x(), b.y(), b.right(), b.bottom(), fill);
    }

    /**
     * The Refit button: a flat grey surface like the Cancel button; the screen adds the wrench and label.
     * 改装按钮：与取消按钮相同的平涂灰色表面；扳手与文字由界面绘制。
     */
    public static void refitButton(DrawContext c, Rect b, State state) {
        c.fill(b.x(), b.y(), b.right(), b.bottom(), switch (state) {
            case OFF -> BODY_DK;
            case HOT -> RAISED_HOT;
            default -> RAISED;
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
     * A melee radio tile: the lighter chosen surface when it is the weapon carried, softly lit on hover, inset
     * otherwise; a radio ring at its top-left, filled when chosen.
     * 近战单选卡片：为所携带武器时为更亮的已选表面，悬停时微亮，其余为内嵌底色；左上角为单选圈，选中时实心。
     */
    public static void meleeTile(DrawContext c, Rect tile, State state) {
        boolean chosen = state == State.CHOSEN;
        boolean hot = state == State.HOT;
        InventoryCardPaint.batch(c, () -> {
            c.fill(tile.x(), tile.y(), tile.right(), tile.bottom(), chosen ? CHOSEN_FILL : hot ? RAISED : BODY_DK);
            int rx = tile.x() + RADIO_X;
            int ry = tile.y() + RADIO_Y;
            InventoryCardPaint.bitmap(c, rx, ry, chosen ? ACCENT : hot ? MUTED : FAINT, RADIO);
            if (chosen) {
                InventoryCardPaint.bitmap(c, rx + 2, ry + 2, ACCENT, RADIO_DOT);
            }
        });
    }

    /**
     * One − or + button of a stepper: a flat surface with its glyph; dim when the step would leave 1..max.
     * 步进器的一个 − 或 + 按钮：带图形的平涂表面；步进会超出 1..上限时变暗。
     */
    public static void stepButton(DrawContext c, Rect b, boolean plus, State state) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(b.x(), b.y(), b.right(), b.bottom(), switch (state) {
                case OFF -> BODY_DK;
                case HOT -> RAISED_HOT;
                default -> RAISED;
            });
            int color = switch (state) {
                case OFF -> OFF;
                case HOT -> TEXT_HI;
                default -> TEXT;
            };
            if (plus) {
                InventoryCardPaint.bitmap(c, b.x() + (b.w() - 5) / 2, b.y() + (b.h() - 5) / 2, color, PLUS);
            } else {
                InventoryCardPaint.bitmap(c, b.x() + (b.w() - 5) / 2, b.y() + b.h() / 2, color, MINUS);
            }
        });
    }

    // ---- list / 列表 ----

    /**
     * A list row: the chosen one is the lighter surface with a white bar on its left edge, a hovered one softly lit,
     * and a faint rule underneath. 列表行：已选行为更亮的表面并带白色左边条，悬停行微亮，行下有细线。
     */
    public static void row(DrawContext c, Rect row, boolean chosen, boolean hovered) {
        InventoryCardPaint.batch(c, () -> {
            if (chosen) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, CHOSEN_FILL);
                c.fill(row.x(), row.y(), row.x() + ROW_BAR_W, row.bottom() - 1, ACCENT);
            }
            if (hovered) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, HOVER);
            }
            c.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), ROW_RULE);
        });
    }

    /** The 7 x 5 check mark of a chosen row. 已选行的 7 × 5 勾号。 */
    public static void check(DrawContext c, int x, int y, int color) {
        InventoryCardPaint.batch(c, () -> InventoryCardPaint.bitmap(c, x, y, color, CHECK));
    }

    /** A toggle box: an inset square, filled white with a dark check when on. 开关方框：内嵌方块，开启时为白底深色勾号。 */
    public static void checkbox(DrawContext c, Rect box, boolean on, boolean hovered) {
        InventoryCardPaint.batch(c, () -> {
            if (on) {
                c.fill(box.x(), box.y(), box.right(), box.bottom(), ACCENT);
                InventoryCardPaint.bitmap(c, box.x() + 1, box.y() + 2, INK, CHECK);
            } else {
                c.fill(box.x(), box.y(), box.right(), box.bottom(), BODY_DK);
                rect(c, box.x(), box.y(), box.w(), box.h(), hovered ? MUTED : LINE);
            }
        });
    }

    /** A type tag: a flat grey plate the screen writes the type into. 类型标签：平涂灰色底板，由界面写入类型。 */
    public static void tag(DrawContext c, int x, int y, int textWidth) {
        c.fill(x, y, x + textWidth + 2 * TAG_PAD, y + TAG_H, RAISED);
    }

    public static int tagWidth(int textWidth) {
        return textWidth + 2 * TAG_PAD;
    }

    public static void scrollbar(DrawContext c, Rect rod, Rect thumb, boolean hot) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(rod.x(), rod.y(), rod.right(), rod.bottom(), LINE_FAINT);
            c.fill(thumb.x(), thumb.y(), thumb.right(), thumb.bottom(), hot ? THUMB_HOT : THUMB);
        });
    }

    // ---- wells / 物品井 ----

    /**
     * An item well: a plain dark square; a hairline frame on hover, a dotted one when off.
     * 物品井：朴素的深色方块；悬停时加细线框，不可用时为点线框。
     */
    public static void well(DrawContext c, Rect well, State state) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(well.x(), well.y(), well.right(), well.bottom(), BODY_DK);
            switch (state) {
                case OFF -> dottedRect(c, well.x(), well.y(), well.w(), well.h(), LINE);
                case HOT -> rect(c, well.x(), well.y(), well.w(), well.h(), FAINT);
                default -> {
                }
            }
        });
    }

    /** The big detail well: a plain dark panel behind the gun. 详情大物品井：枪后方的朴素深色面板。 */
    public static void bigWell(DrawContext c, Rect well) {
        c.fill(well.x(), well.y(), well.right(), well.bottom(), BODY_DK);
    }

    /** Empty socket: a dashed square of {@code size}. 空插座：边长为 size 的虚线方框。 */
    public static void socket(DrawContext c, int x, int y, int size) {
        InventoryCardPaint.batch(c, () -> dashedRect(c, x, y, size, size, LINE, 2, 1));
    }

    // ---- tooltip / 提示框 ----

    /**
     * Tooltip frame around content (x, y, w, h): a dark plate with a hairline frame; the rule under the first line
     * only with more lines. 包住内容区的提示框：带细线框的深色底板；有多行时才在第一行下画分隔线。
     */
    public static void tooltip(DrawContext c, int x, int y, int w, int h, boolean ruled) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(x - 4, y - 4, x + w + 4, y + h + 4, TIP_BG);
            rect(c, x - 4, y - 4, w + 8, h + 8, LINE);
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
}
