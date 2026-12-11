package dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui;

/**
 * The colours of the dual role pick: the cool "blueprint" recipe of the USEC attachment screen. The team fight
 * screens left it for the grey {@code TeamFightPalette} (owner 2026-12-07). ARGB, drawn with
 * fills only and the vanilla font without shadow.
 * 双身份选择界面的配色：沿用 USEC 改装界面冷色调的“蓝图”配方。团队战各界面已改用灰色的
 * {@code TeamFightPalette}（所有者 2026-12-07）。ARGB；只用填充绘制，文字用不带阴影的原版字体。
 */
public final class TacticalPalette {
    public static final int SCRIM = 0xB003080F;
    public static final int BODY = 0xFF0E1F33;
    public static final int BODY_DK = 0xFF0A1828;
    public static final int LINE = 0xFFD3E9F6;
    public static final int LINE_DIM = 0xFF7DA2BF;
    public static final int LINE_FAINT = 0xFF33557A;
    public static final int CYAN = 0xFF8FD8F5;
    public static final int CYAN_DK = 0xFF3E7FA6;
    public static final int TEXT = 0xFFE6F2FA;
    public static final int TEXT_HI = 0xFFFFFFFF;
    public static final int MUTED = 0xFF9CB8CE;
    public static final int FAINT = 0xFF6E8EAA;
    public static final int OFF = 0xFF4F6E8C;
    public static final int READY = 0xFFA9E98C;
    public static final int WARN = 0xFFE3CC94;
    public static final int ALERT = 0xFFF2838B;
    public static final int HOVER = 0x308FD8F5;
    public static final int ROW_HOVER = 0x148FD8F5;
    public static final int SELECTED = 0x508FD8F5;
    public static final int TIP_BG = 0xF40A1726;

    private TacticalPalette() {
    }
}
