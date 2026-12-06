package dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout.Rect;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import net.minecraft.client.gui.DrawContext;
import org.jetbrains.annotations.Nullable;

import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout.*;
import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui.TacticalPalette.*;

/**
 * Client only. The look of the armor-set editor in the team fight "blueprint" palette ({@code TacticalPalette}): a navy
 * sheet with pale hairlines, cyan accents for the selection, the hovered control and the primary button, dotted
 * outlines for what is empty or unavailable, warm amber for a chosen piece that left the inventory, and red only for a
 * name that cannot be saved or an armed delete.
 * Primitives are fill-only and never draw text; the screen draws text afterwards in the colours exposed here. Every
 * position comes from {@link ArmorSetLayout}.
 * 仅客户端。护甲套编辑界面采用团队战「蓝图」配色（{@code TacticalPalette}）的外观：海军蓝图纸、浅色细线；选中项、悬停控件与
 * 主按钮用青色强调；空位或不可用项为点线框；已离开背包的所选部件用暖琥珀色；红色只用于无法保存的名称与待确认的删除。原语只做填充、从不绘制文字；界面随后用这里
 * 给出的颜色绘制文字。所有位置都来自 {@link ArmorSetLayout}。
 */
public final class ArmorSetPaint {
    public static final int SHADOW = 0x66000000;
    /** Title strip and footer band: a touch darker than the body. 标题栏与页脚底带：比主体略深。 */
    public static final int BAND = InventoryCardPaint.mix(BODY, BODY_DK, 0.6);
    public static final int ALERT_FILL = InventoryCardPaint.mix(BODY, ALERT, 0.16);
    public static final int PRIMARY_FILL = InventoryCardPaint.mix(BODY, CYAN, 0.16);
    public static final int PRIMARY_HOT = InventoryCardPaint.mix(BODY, CYAN, 0.30);

    // ---- glyphs ----
    static final String[] SHIELD = {"#########", "#.......#", "#.#####.#", "#.#####.#", "#.#####.#", ".#.###.#.",
            ".#..#..#.", "..#...#..", "...###..."};
    static final String[] ARROW_L = {"...#", "..##", ".###", "..##", "...#"};
    static final String[] CHEVRON_R = {"#...", "##..", ".##.", "..##", ".##.", "##..", "#..."};
    static final String[] QUESTION = {".###.", "#...#", "...#.", "..#..", ".....", "..#.."};
    static final String[] CHECK = {"....#", "...#.", "#.#..", ".#..."};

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
            case PLAIN -> state == ButtonState.HOT ? TEXT_HI : TEXT;
            case PRIMARY -> TEXT_HI;
            case DANGER -> state == ButtonState.HOT ? TEXT_HI : ALERT;
        };
    }

    // ---- sheet / 图纸 ----

    public static void scrim(DrawContext c, int width, int height) {
        c.fill(0, 0, width, height, SCRIM);
    }

    /**
     * The sheet: shadow, navy body, outer trim with zone ticks, inner frame, darker title and footer bands with their
     * rules, the column divider, the list header rule and the shield mark. 图纸：投影、海军蓝底、带分区刻度的外框、内框、
     * 较深的标题与页脚底带及其分隔线、分栏线、列表表头线与盾形标记。
     */
    public static void sheet(DrawContext c) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(PANEL_W, 2, PANEL_W + 1, PANEL_H, SHADOW);
            c.fill(2, PANEL_H, PANEL_W, PANEL_H + 1, SHADOW);
            c.fill(0, 0, PANEL_W, PANEL_H, BODY);
            c.fill(INNER + 1, INNER + 1, PANEL_W - INNER - 1, TITLE_RULE_Y, BAND);
            c.fill(INNER + 1, FOOTER_RULE_Y + 1, PANEL_W - INNER - 1, PANEL_H - INNER - 1, BAND);
            rect(c, 0, 0, PANEL_W, PANEL_H, LINE_DIM);
            for (int k = 1; INNER + ZONE_STEP * k < PANEL_W - INNER; k++) {
                int x = INNER + ZONE_STEP * k;
                c.fill(x, 1, x + 1, INNER, LINE_DIM);
                c.fill(x, PANEL_H - INNER, x + 1, PANEL_H - 1, LINE_DIM);
            }
            for (int k = 1; INNER + ZONE_STEP * k < PANEL_H - INNER; k++) {
                int y = INNER + ZONE_STEP * k;
                c.fill(1, y, INNER, y + 1, LINE_DIM);
                c.fill(PANEL_W - INNER, y, PANEL_W - 1, y + 1, LINE_DIM);
            }
            rect(c, INNER, INNER, PANEL_W - 2 * INNER, PANEL_H - 2 * INNER, LINE);
            c.fill(INNER + 1, TITLE_RULE_Y, PANEL_W - INNER - 1, TITLE_RULE_Y + 1, LINE);
            c.fill(INNER + 1, FOOTER_RULE_Y, PANEL_W - INNER - 1, FOOTER_RULE_Y + 1, LINE);
            c.fill(DIVIDER_X, BODY_TOP, DIVIDER_X + 1, FOOTER_RULE_Y, LINE);
            c.fill(INNER + 1, LIST_RULE_Y, DIVIDER_X, LIST_RULE_Y + 1, LINE_DIM);
            c.fill(INNER + 1, LIST_BOTTOM, DIVIDER_X, LIST_BOTTOM + 1, LINE_DIM);
            InventoryCardPaint.bitmap(c, TITLE_ICON_X, TITLE_ICON_Y, CYAN, SHIELD);
        });
    }

    /** A faint pane rule. 窗格内的淡分隔线。 */
    public static void rule(DrawContext c, int x1, int x2, int y) {
        c.fill(x1, y, x2, y + 1, LINE_FAINT);
    }

    // ---- set list / 套装列表 ----

    /**
     * A set row: the selection is a cyan tint with a 2 px cyan bar on the left, hover a faint tint; a faint rule closes
     * every row. 套装行：选中为青色底色加左侧 2 像素青色竖条，悬停为淡底色；每行以淡线收尾。
     */
    public static void listRow(DrawContext c, Rect row, boolean selected, boolean hovered, boolean invalid) {
        InventoryCardPaint.batch(c, () -> {
            if (selected) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, SELECTED);
                c.fill(row.x(), row.y(), row.x() + 2, row.bottom() - 1, invalid ? ALERT : CYAN);
            } else if (hovered) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, ROW_HOVER);
            }
            if (invalid && !selected) {
                c.fill(row.x(), row.y(), row.x() + 1, row.bottom() - 1, ALERT);
            }
            c.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), LINE_FAINT);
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
                dottedRect(c, cell.x(), cell.y(), cell.w(), cell.h(), missing ? WARN : LINE_FAINT);
            }
        });
    }

    // ---- controls / 控件 ----

    /**
     * A flat button: OFF is a dotted outline; PLAIN is a dim box that turns cyan when hot; PRIMARY is cyan-filled;
     * DANGER is red. Hot buttons get corner notches. 扁平按钮：OFF 为点线框；PLAIN 为暗色线框，悬停变青；PRIMARY 为青色填充；
     * DANGER 为红色。悬停按钮带角点。
     */
    public static void button(DrawContext c, Rect r, ButtonState state, Tone tone) {
        int x = r.x();
        int y = r.y();
        int w = r.w();
        int h = r.h();
        InventoryCardPaint.batch(c, () -> {
            c.fill(x, y, x + w, y + h, BODY);
            if (state == ButtonState.OFF) {
                dottedRect(c, x, y, w, h, LINE_FAINT);
                return;
            }
            boolean hot = state == ButtonState.HOT;
            int edge;
            switch (tone) {
                case PRIMARY -> {
                    c.fill(x + 1, y + 1, x + w - 1, y + h - 1, hot ? PRIMARY_HOT : PRIMARY_FILL);
                    edge = hot ? TEXT_HI : CYAN;
                }
                case DANGER -> {
                    c.fill(x + 1, y + 1, x + w - 1, y + h - 1, ALERT_FILL);
                    edge = ALERT;
                }
                default -> {
                    if (hot) {
                        c.fill(x + 1, y + 1, x + w - 1, y + h - 1, HOVER);
                    }
                    edge = hot ? CYAN : LINE_DIM;
                }
            }
            rect(c, x, y, w, h, edge);
            if (hot) {
                c.fill(x - 1, y - 1, x, y, edge);
                c.fill(x + w, y - 1, x + w + 1, y, edge);
                c.fill(x - 1, y + h, x, y + h + 1, edge);
                c.fill(x + w, y + h, x + w + 1, y + h + 1, edge);
            }
        });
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

    /** The "Back" arrow inside its button. 「返回」按钮内的箭头。 */
    public static void backArrow(DrawContext c, int x, int y, int color) {
        InventoryCardPaint.batch(c, () -> InventoryCardPaint.bitmap(c, x, y, color, ARROW_L));
    }

    /**
     * The name box: dark well, red edge when its text cannot be saved, cyan when focused, else dim.
     * 名称框：深色底；文字无法保存时边框为红，获得焦点时为青，否则为暗色。
     */
    public static void box(DrawContext c, Rect r, boolean focused, boolean invalid, boolean hovered) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(r.x(), r.y(), r.right(), r.bottom(), BODY_DK);
            int edge = invalid ? ALERT : focused ? CYAN : hovered ? LINE : LINE_DIM;
            rect(c, r.x(), r.y(), r.w(), r.h(), edge);
            if (focused) {
                cropMarks(c, r.x() - 1, r.y() - 1, r.w() + 2, r.h() + 2, invalid ? ALERT : CYAN);
            }
        });
    }

    // ---- places / 位置 ----

    /**
     * A place row: a faint box with a chevron at the right; hovered it takes a soft tint, a cyan edge and a cyan
     * chevron. 位置行：淡色线框，右侧有箭头；悬停时加浅底色、青色边框与青色箭头。
     */
    public static void placeRow(DrawContext c, Rect r, boolean hovered) {
        InventoryCardPaint.batch(c, () -> {
            if (hovered) {
                c.fill(r.x() + 1, r.y() + 1, r.right() - 1, r.bottom() - 1, ROW_HOVER);
            }
            rect(c, r.x(), r.y(), r.w(), r.h(), hovered ? CYAN_DK : LINE_FAINT);
            // The label column ends with a faint divider. / 标签列以一条淡竖线结束。
            int divider = r.x() + PLACE_LABEL_DX + PLACE_LABEL_W - 4;
            c.fill(divider, r.y() + 4, divider + 1, r.bottom() - 4, LINE_FAINT);
            InventoryCardPaint.bitmap(c, r.right() - CHEVRON_RIGHT - 1, r.y() + (r.h() - CHEVRON_R.length) / 2,
                    hovered ? CYAN : LINE_DIM, CHEVRON_R);
        });
    }

    /** Item well: dark square with crop marks. 物品井：带裁切角标的深色方块。 */
    public static void well(DrawContext c, Rect well, boolean hot) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(well.x(), well.y(), well.right(), well.bottom(), BODY_DK);
            cropMarks(c, well.x(), well.y(), well.w(), well.h(), hot ? CYAN : LINE_DIM);
        });
    }

    /** Empty socket: a dashed 16 x 16 outline. 空插座：16 × 16 虚线框。 */
    public static void socket(DrawContext c, int x, int y) {
        InventoryCardPaint.batch(c, () -> dashedRect(c, x, y, 16, 16, LINE_FAINT, 2, 1));
    }

    /**
     * A chosen piece that is no longer in the inventory slot it was picked from: a warm dashed socket with a question
     * mark. 已不在其被选取的背包栏位中的所选部件：暖色虚线框加问号。
     */
    public static void unknown(DrawContext c, int x, int y) {
        InventoryCardPaint.batch(c, () -> {
            dashedRect(c, x, y, 16, 16, WARN, 2, 1);
            InventoryCardPaint.bitmap(c, x + 6, y + 5, WARN, QUESTION);
        });
    }

    /** "None": a dashed socket struck through. 「无」：被斜线划掉的虚线框。 */
    public static void none(DrawContext c, int x, int y) {
        InventoryCardPaint.batch(c, () -> {
            dashedRect(c, x, y, 16, 16, LINE_FAINT, 2, 1);
            line(c, x + 3, y + 12, x + 12, y + 3, LINE_DIM);
        });
    }

    // ---- picker rows / 选择器行 ----

    /**
     * A choice row, drawn like a set row: the current choice is a cyan tint with a 2 px cyan bar on the left, hover a
     * faint tint with a 1 px bar; a faint rule closes every row.
     * 选项行，画法与套装行一致：当前选择为青色底色加左侧 2 像素青色竖条，悬停为淡底色加 1 像素竖条；每行以淡线收尾。
     */
    public static void choiceRow(DrawContext c, Rect row, boolean hovered, boolean current) {
        InventoryCardPaint.batch(c, () -> {
            if (current) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, SELECTED);
                c.fill(row.x(), row.y(), row.x() + 2, row.bottom() - 1, CYAN);
            } else if (hovered) {
                c.fill(row.x(), row.y(), row.right(), row.bottom() - 1, HOVER);
                c.fill(row.x(), row.y(), row.x() + 1, row.bottom() - 1, CYAN_DK);
            }
            c.fill(row.x(), row.bottom() - 1, row.right(), row.bottom(), LINE_FAINT);
        });
    }

    /** The check over the current well's top-right corner, drawn above the item. 当前物品井右上角的对勾，绘制在物品之上。 */
    public static void currentMark(DrawContext c, Rect r) {
        InventoryCardPaint.batch(c, () -> {
            c.fill(r.right() - 7, r.y(), r.right(), r.y() + 6, CYAN);
            InventoryCardPaint.bitmap(c, r.right() - 6, r.y() + 1, BODY_DK, CHECK);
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
                c.fill(thumb.x(), thumb.y(), thumb.right(), thumb.bottom(), hot ? CYAN : CYAN_DK);
            }
        });
    }

    // ---- tooltip / 提示框 ----

    /** Blueprint tooltip frame around content (x, y, w, h). 包住内容区的蓝图风提示框。 */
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

    /** 1 px Bresenham line, endpoints inclusive. 1 像素 Bresenham 直线，含端点。 */
    private static void line(DrawContext c, int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        int x = x0;
        int y = y0;
        while (true) {
            c.fill(x, y, x + 1, y + 1, color);
            if (x == x1 && y == y1) {
                return;
            }
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y += sy;
            }
        }
    }
}
