package dev.caecorthus.sparkdlc.client.role.civilian.tarotreader;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.net.OpenTarotDivinationSelectorS2CPacket;
import net.minecraft.client.gui.DrawContext;

/**
 * Ledger primitives used by the Medium, and the Tarot Reader's stamp and role colour rules.
 * Callers batch the fills and draw text afterwards.
 * 通灵师使用的账簿图元，以及塔罗牌师的印记和职业色规则。调用方批量填充后绘制文字。
 */
public final class TarotLedgerPaint {
    // ---- tokens (values = the guidebook's ExpressPalette) ----
    public static final int BAND = 0xFF381406, SELECT = 0xFF4E2614, ETCH_LIGHT = 0x80542818;
    public static final int BUTTON_HOVER = 0xFF3A1A0B;
    /**
     * Lighter than Assist's modal scrim (0xC4): the round keeps running behind the selector, so the world stays
     * readable.
     * 比 Assist 模态遮罩（0xC4）更浅：选择时对局仍在进行，世界画面需保持可读。
     */
    public static final int LEDGER_SCRIM = 0xA8070302;
    private static final double GEM_MIN_CONTRAST = 2.0;
    private static final double GEM_LIFT = 0.35;

    private static final String[] CROSS = {"#...#", ".#.#.", "..#..", ".#.#.", "#...#"};

    private TarotLedgerPaint() {
    }

    // ---- frame ----
    /** Footprint (x+3, y+3)..(x+w-3, y+21): BAND to y+19, then a BRASS_LO rule at y+19 and an EDGE rule at y+20. */
    public static void titleBand(DrawContext c, int x, int y, int w) {
        c.fill(x + 3, y + 3, x + w - 3, y + 19, BAND);
        c.fill(x + 3, y + 19, x + w - 3, y + 20, InventoryCardPaint.BRASS_LO);
        c.fill(x + 3, y + 20, x + w - 3, y + 21, InventoryCardPaint.EDGE);
    }

    /** Footprint (x1, y)..(x2, y+2): EDGE line over an ETCH_LIGHT line (the footer rule). */
    public static void etched(DrawContext c, int x1, int x2, int y) {
        c.fill(x1, y, x2, y + 1, InventoryCardPaint.EDGE);
        c.fill(x1, y + 1, x2, y + 2, ETCH_LIGHT);
    }

    // ---- footer ----
    /**
     * Footprint (x, y)..(x+w, y+KEYCAP_H): sunken pill, w from {@link TarotLedgerLayout#keycapWidth}; the caller draws
     * the label at (x+KEYCAP_LABEL_X, y+KEYCAP_LABEL_Y) in FAINT without shadow.
     */
    public static void keycap(DrawContext c, int x, int y, int w) {
        sunkenPill(c, x, y, w, TarotLedgerLayout.KEYCAP_H);
    }

    /** Label colour for {@link #tagButton}, drawn at (x+BUTTON_LABEL_X, y+BUTTON_LABEL_Y) without shadow. */
    public static int tagButtonLabelColor(boolean enabled, boolean hovered) {
        if (!enabled) {
            return InventoryCardPaint.FAINT;
        }
        return hovered ? InventoryCardPaint.TEXT_HI : InventoryCardPaint.POLISHED;
    }

    /**
     * Footprint (x, y)..(x+w, y+BUTTON_H), w from {@link TarotLedgerLayout#buttonWidth}, with the play icon at
     * (x+BUTTON_ICON_X, y+BUTTON_ICON_Y). Enabled = the raised pill recipe (hover warms the body to BUTTON_HOVER and
     * coins the top edge); disabled = the sunken slot with a BRASS_LO icon, hover ignored.
     * 启用时为凸起价签（悬停加深底色、顶边变金币色）；禁用时为凹槽，忽略悬停。
     */
    public static void tagButton(DrawContext c, int x, int y, int w, boolean enabled, boolean hovered) {
        int h = TarotLedgerLayout.BUTTON_H;
        int iconX = x + TarotLedgerLayout.BUTTON_ICON_X;
        int iconY = y + TarotLedgerLayout.BUTTON_ICON_Y;
        if (!enabled) {
            sunkenPill(c, x, y, w, h);
            InventoryCardPaint.play(c, iconX, iconY, InventoryCardPaint.BRASS_LO);
            return;
        }
        int top = hovered ? InventoryCardPaint.COIN : InventoryCardPaint.BRASS_HI;
        int bottom = InventoryCardPaint.BRASS_LO;
        InventoryCardPaint.roundedFill(c, x, y, w, h, hovered ? BUTTON_HOVER : InventoryCardPaint.TIP_BG);
        c.fill(x + 1, y, x + w - 1, y + 1, top);
        c.fill(x + 1, y + h - 1, x + w - 1, y + h, bottom);
        c.fillGradient(x, y + 1, x + 1, y + h - 1, top, bottom);
        c.fillGradient(x + w - 1, y + 1, x + w, y + h - 1, top, bottom);
        InventoryCardPaint.play(c, iconX, iconY, InventoryCardPaint.COIN);
    }

    /** InventoryCardPaint.pill's sunken recipe at any height: WELL, WELL_SHADE top row, RIM_HI bottom lip. */
    private static void sunkenPill(DrawContext c, int x, int y, int w, int h) {
        InventoryCardPaint.roundedFill(c, x, y, w, h, InventoryCardPaint.WELL);
        c.fill(x + 1, y, x + w - 1, y + 1, InventoryCardPaint.WELL_SHADE);
        c.fill(x + 1, y + h - 1, x + w - 1, y + h, InventoryCardPaint.RIM_HI);
    }

    // ---- marks ----
    /**
     * Footprint 5x5 at (x, y): hollow brass diamond for a passenger row, bright when hovered or selected. It carries no
     * colour and no alive/dead tint (leak guard). 乘客行的空心黄铜菱形，不带颜色、不区分生死（防泄露）。
     */
    public static void playerBullet(DrawContext c, int x, int y, boolean bright) {
        InventoryCardPaint.diamondOutline(c, x, y, bright ? InventoryCardPaint.BRASS_HI : InventoryCardPaint.BRASS_LO);
    }

    /**
     * Footprint (x, y)..(x+6, y+6): a 5x5 check (yes) or cross (no) over its (+1, +1) vanilla-shadow copy. The shape
     * carries the verdict; the colour only adds weight. 勾（是）或叉（否）加原版阴影；形状表达结论，颜色只作强调。
     */
    public static void stamp(DrawContext c, int x, int y, boolean check, int argb) {
        if (check) {
            InventoryCardPaint.check(c, x + 1, y + 1, shadow(argb));
            InventoryCardPaint.check(c, x, y, argb);
        } else {
            InventoryCardPaint.bitmap(c, x + 1, y + 1, shadow(argb), CROSS);
            InventoryCardPaint.bitmap(c, x, y, argb, CROSS);
        }
    }

    /**
     * Stamp colour of a received reading: READY_TEXT when assigned or alive, ALERT_TEXT when dead, MUTED when not
     * assigned. 已分配或存活为绿色，死亡为警示红，未分配为暗淡色。
     */
    public static int stampColor(int mode, boolean positive) {
        if (positive) {
            return InventoryCardPaint.READY_TEXT;
        }
        return mode == OpenTarotDivinationSelectorS2CPacket.MODE_SURVIVAL
                ? InventoryCardPaint.ALERT_TEXT : InventoryCardPaint.MUTED;
    }

    /**
     * The role colour with alpha forced opaque (Wathe and this mod's colours carry alpha 0x00, two NoellesRoles
     * colours 0xC0), lifted 35% toward white when its contrast against BODY is below 2.0:1.
     * 强制不透明（Wathe 与本模组的颜色 alpha 为 0x00，两个 NoellesRoles 颜色为 0xC0）；与 BODY 对比度低于 2.0:1 时
     * 向白色提亮 35%。
     */
    static int gemCore(int rgb) {
        int core = 0xFF000000 | rgb;
        return contrast(core, InventoryCardPaint.BODY) < GEM_MIN_CONTRAST
                ? InventoryCardPaint.mix(core, 0xFFFFFFFF, GEM_LIFT) : core;
    }

    /** WCAG contrast ratio of two colours (alpha ignored), 1.0 .. 21.0. */
    static double contrast(int a, int b) {
        double la = relativeLuminance(a);
        double lb = relativeLuminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** WCAG relative luminance of the RGB channels. */
    static double relativeLuminance(int rgb) {
        return 0.2126 * linear((rgb >> 16) & 0xFF) + 0.7152 * linear((rgb >> 8) & 0xFF) + 0.0722 * linear(rgb & 0xFF);
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    /** Vanilla text-shadow colour, alpha kept (same rule as the HUD pips). 原版文字阴影颜色，保留透明度。 */
    private static int shadow(int argb) {
        return (argb & 0xFF000000) | ((argb & 0xFCFCFC) >> 2);
    }
}
