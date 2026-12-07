package dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout.Rect;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import net.minecraft.client.gui.DrawContext;
import org.jetbrains.annotations.Nullable;

import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout.*;
import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui.TeamFightPalette.*;

/**
 * Client only. The look of the armor-set editor in the plain grey of {@code TeamFightPalette}, the same as the loadout
 * screen (owner 2026-12-07: simple, a grey ground): flat fills, few lines, a lighter surface and a white bar for the
 * selection, dashed outlines for what is empty, warm amber for a chosen piece that left the inventory, and red only
 * for a name that cannot be saved or an armed delete.
 * Primitives are fill-only and never draw text; the screen draws text afterwards in the colours exposed here. Every
 * position comes from {@link ArmorSetLayout}.
 * 仅客户端。护甲套编辑界面采用 {@code TeamFightPalette} 的朴素灰色外观，与配装界面一致（所有者 2026-12-07：简洁风，灰底）：
 * 平涂填充、尽量少的线条；选中项为更亮的表面加白色边条；空位为虚线框；已离开背包的所选部件用暖琥珀色；红色只用于无法保存的名称
 * 与待确认的删除。原语只做填充、从不绘制文字；界面随后用这里给出的颜色绘制文字。所有位置都来自 {@link ArmorSetLayout}。
 */
public final class ArmorSetPaint {
    private static final int ALERT_FILL = InventoryCardPaint.mix(RAISED, ALERT, 0.18);
    private static final int ALERT_HOT = InventoryCardPaint.mix(RAISED, ALERT, 0.32);
    private static final int ROW_RULE = 0xFF313131;
    private static final int THUMB = 0xFF6A6A6A;
    private static final int THUMB_HOT = 0xFF9A9A9A;

    // ---- glyphs ----
    static final String[] QUESTION = {".###.", "#...#", "...#.", "..#..", ".....", "..#.."};

    /** Button states. 按钮状态。 */
    public enum ButtonState {
        OFF,
        ON,
        HOT
    }

    /** Button roles: plain, primary (Save), danger (an armed delete). 按钮角色：普通、主要（保存）、危险（待确认删除）。 */
    public enum Tone {
        PLAIN,
        PRIMARY,
        DANGER
    }

    private ArmorSetPaint() {
    }

    // ---- text colours / 文字颜色 ----

    public static int buttonTextColor(ButtonState state, Tone tone) {
        if (state == ButtonState.OFF) {
            return OFF;
        }
        return switch (tone) {
            case PLAIN -> TEXT_HI;
            case PRIMARY -> INK;
            case DANGER -> state == ButtonState.HOT ? TEXT_HI : ALERT;
        };
    }

    // ---- sheet / 底板 ----

    public static void scrim(DrawContext c, int width, int height) {
        c.fill(0, 0, width, height, SCRIM);
    }

    /**
     * The sheet: a grey body with a one-pixel frame, the title and footer rules, the column divider and the list's
     * header and bottom rules. 底板：带一像素外框的灰色底、标题线与页脚线、分栏线，以及列表的表头线与底线。
     */
    public static void sheet(DrawContext c) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(0, 0, PANEL_W, PANEL_H, BODY);
            rect(c, 0, 0, PANEL_W, PANEL_H, LINE);
            c.fill(1, TITLE_RULE_Y, PANEL_W - 1, TITLE_RULE_Y + 1, LINE_FAINT);
            c.fill(1, FOOTER_RULE_Y, PANEL_W - 1, FOOTER_RULE_Y + 1, LINE_FAINT);
            c.fill(DIVIDER_X, BODY_TOP, DIVIDER_X + 1, FOOTER_RULE_Y, LINE_FAINT);
            c.fill(INNER + 1, LIST_RULE_Y, DIVIDER_X, LIST_RULE_Y + 1, LINE_FAINT);
            c.fill(INNER + 1, LIST_BOTTOM, DIVIDER_X, LIST_BOTTOM + 1, LINE_FAINT);
        });
    }

    /** A faint pane rule. 窗格内的淡分隔线。 */
    public static void rule(DrawContext c, int x1, int x2, int y) {
        c.fill(x1, y, x2, y + 1, LINE_FAINT);
    }

    // ---- set list / 套装列表 ----

    /**
     * A set row: the selection is the lighter surface with a 2 px white bar on the left (red when its name cannot be
     * saved), hover a soft light; a faint rule closes every row.
     * 套装行：选中为更亮的表面加左侧 2 像素白色竖条（名称无法保存时为红色），悬停微亮；每行以淡线收尾。
     */
    public static void listRow(DrawContext c, Rect row, boolean selected, boolean hovered, boolean invalid) {
        InventoryCardPaint.batch(c, () -> {
            if (selected) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, CHOSEN_FILL);
                c.fill(row.x(), row.y(), row.x() + 2, row.bottom() - 1, invalid ? ALERT : ACCENT);
            } else if (hovered) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, HOVER);
            }
            if (invalid && !selected) {
                c.fill(row.x(), row.y(), row.x() + 1, row.bottom() - 1, ALERT);
            }
            c.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), ROW_RULE);
        });
    }

    /**
     * A tiny piece cell; an empty one is a dotted outline, a chosen piece that left the inventory a warm one.
     * 小格；空格为点线框，已离开背包的所选部件为暖色点线框。
     */
    public static void mini(DrawContext c, Rect cell, boolean filled, boolean missing) {
        InventoryCardPaint.batch(c, () -> {
            if (filled) {
                c.fill(cell.x(), cell.y(), cell.right(), cell.bottom(), BODY_DK);
            } else {
                dottedRect(c, cell.x(), cell.y(), cell.w(), cell.h(), missing ? WARN : LINE);
            }
        });
    }

    // ---- controls / 控件 ----

    /**
     * A flat button without an outline: OFF is an inset surface; PLAIN a grey surface, lighter when hot; PRIMARY a
     * light plate with dark text; DANGER a red-tinted surface.
     * 无描边的扁平按钮：OFF 为内嵌底色；PLAIN 为灰色表面，悬停更亮；PRIMARY 为浅色底板配深色文字；DANGER 为偏红的表面。
     */
    public static void button(DrawContext c, Rect r, ButtonState state, Tone tone) {
        boolean hot = state == ButtonState.HOT;
        int fill;
        if (state == ButtonState.OFF) {
            fill = BODY_DK;
        } else {
            fill = switch (tone) {
                case PRIMARY -> hot ? PRIMARY_HOT : PRIMARY;
                case DANGER -> hot ? ALERT_HOT : ALERT_FILL;
                case PLAIN -> hot ? RAISED_HOT : RAISED;
            };
        }
        c.fill(r.x(), r.y(), r.right(), r.bottom(), fill);
    }

    /**
     * The fuse under an armed delete button, shrinking as the confirmation window runs out ({@code left} in 0..1).
     * 待确认删除按钮下方的引信线，随确认时限流逝而缩短（{@code left} 取 0..1）。
     */
    public static void fuse(DrawContext c, Rect button, float left) {
        int w = Math.round(button.w() * Math.max(0.0F, Math.min(1.0F, left)));
        if (w > 0) {
            c.fill(button.x(), button.bottom() + 1, button.x() + w, button.bottom() + 2, ALERT);
        }
    }

    /**
     * The name box: an inset field; red edge when its text cannot be saved, white when focused, else a hairline.
     * 名称框：内嵌输入框；文字无法保存时边框为红，获得焦点时为白，否则为细线。
     */
    public static void box(DrawContext c, Rect r, boolean focused, boolean invalid, boolean hovered) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(r.x(), r.y(), r.right(), r.bottom(), BODY_DK);
            int edge = invalid ? ALERT : focused ? ACCENT : hovered ? FAINT : LINE;
            rect(c, r.x(), r.y(), r.w(), r.h(), edge);
        });
    }

    // ---- places / 位置 ----

    /** How a place tile is drawn. 位置格的绘制状态。 */
    public enum TileState {
        /** Nothing held, not hovered. 未拿任何东西，未悬停。 */
        IDLE,
        /** Nothing held, hovered. 未拿任何东西，悬停。 */
        HOVERED,
        /** Something held: a target. 拿着东西：可放置的目标。 */
        TARGET,
        /** Something held, under the cursor: where it lands. 拿着东西且在光标下：将放下的位置。 */
        TARGET_HOT
    }

    /**
     * A place tile: flat on the sheet; hovered softly lit. While something is held every tile is a target (dashed
     * grey edge) and the one under the cursor is lit (the chosen surface and a white edge).
     * 位置格：平铺在底板上；悬停时微亮。拿着东西时每个位置格都是目标（灰色虚线边框），光标下的那个被点亮（已选表面加白色边框）。
     */
    public static void placeTile(DrawContext c, Rect r, TileState state) {
        InventoryCardPaint.batch(c, () -> {
            switch (state) {
                case IDLE -> {
                }
                case HOVERED -> c.fill(r.x(), r.y(), r.right(), r.bottom(), RAISED);
                case TARGET -> {
                    c.fill(r.x(), r.y(), r.right(), r.bottom(), HOVER);
                    dashedRect(c, r.x(), r.y(), r.w(), r.h(), FAINT, 3, 2);
                }
                case TARGET_HOT -> {
                    c.fill(r.x(), r.y(), r.right(), r.bottom(), CHOSEN_FILL);
                    rect(c, r.x(), r.y(), r.w(), r.h(), ACCENT);
                }
            }
        });
    }

    /** Item well: a plain dark square, framed when hot. 物品井：朴素的深色方块，悬停时加框。 */
    public static void well(DrawContext c, Rect well, boolean hot) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(well.x(), well.y(), well.right(), well.bottom(), BODY_DK);
            if (hot) {
                rect(c, well.x(), well.y(), well.w(), well.h(), FAINT);
            }
        });
    }

    /** Empty socket: a dashed 16 x 16 outline. 空插座：16 × 16 虚线框。 */
    public static void socket(DrawContext c, int x, int y) {
        InventoryCardPaint.batch(c, () -> dashedRect(c, x, y, 16, 16, LINE, 2, 1));
    }

    /**
     * A chosen inventory slot that is now empty: a warm dashed socket with a question mark.
     * 现已为空的所选背包栏位：暖色虚线框加问号。
     */
    public static void unknown(DrawContext c, int x, int y) {
        InventoryCardPaint.batch(c, () -> {
            dashedRect(c, x, y, 16, 16, WARN, 2, 1);
            InventoryCardPaint.bitmap(c, x + 6, y + 5, WARN, QUESTION);
        });
    }

    // ---- inventory / 背包 ----

    /**
     * An inventory cell, a vanilla-sized slot: an inset square with a faint frame, so neighbouring cells stay apart;
     * hovered softly lit; the cell the held stack comes from the chosen surface with a white frame; the source of the
     * hovered place a white frame.
     * 背包格子，原版大小的格子：带淡色边框的内嵌方块，使相邻格子分得开；悬停微亮；所拿物品堆的来源格为已选表面加白色边框；
     * 悬停位置的来源格为白色边框。
     */
    public static void cell(DrawContext c, Rect r, boolean hovered, boolean heldFrom, boolean source) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(r.x(), r.y(), r.right(), r.bottom(), heldFrom ? CHOSEN_FILL : hovered ? RAISED : BODY_DK);
            rect(c, r.x(), r.y(), r.w(), r.h(), heldFrom || source ? ACCENT : LINE_FAINT);
        });
    }

    /**
     * The tick in a cell's top-left corner when the selected set takes a piece from it, drawn above the item.
     * 选中套装有部件取自该格时，格子左上角的标记，绘制在物品之上。
     */
    public static void usedMark(DrawContext c, Rect r) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(r.x(), r.y(), r.x() + 4, r.y() + 1, ACCENT);
            c.fill(r.x(), r.y() + 1, r.x() + 1, r.y() + 4, ACCENT);
        });
    }

    // ---- scroll / 滚动 ----

    /**
     * Scroll rod: a 1 px centre track and a full-width thumb, brighter while hovered or dragged.
     * 滚动条：1 像素的居中轨道与满宽滑块，悬停或拖动时更亮。
     */
    public static void scrollbar(DrawContext c, Rect rod, @Nullable Rect thumb, boolean hot) {
        InventoryCardPaint.batch(c, () -> {
            int mid = rod.x() + rod.w() / 2;
            c.fill(mid, rod.y(), mid + 1, rod.bottom(), LINE_FAINT);
            if (thumb != null) {
                c.fill(thumb.x(), thumb.y(), thumb.right(), thumb.bottom(), hot ? THUMB_HOT : THUMB);
            }
        });
    }

    // ---- tooltip / 提示框 ----

    /**
     * Tooltip frame around content (x, y, w, h): a dark plate with a hairline frame.
     * 包住内容区的提示框：带细线框的深色底板。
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
