package dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui;

/**
 * The colours of the team fight screens (the loadout screen and the armor-set editor): a plain grey sheet (owner
 * 2026-12-07: "简洁风，比如灰底"), white for what is chosen, a light primary button, no hue except the three status
 * colours. Kept here so the two screens stay one look. ARGB, drawn with fills only and the vanilla font without shadow.
 * 团队战各界面（配装界面与护甲套编辑界面）的配色：朴素的灰色底板（所有者 2026-12-07：「简洁风，比如灰底」），已选内容用白色，
 * 主按钮为浅色，除三种状态色外不带色相。集中放在这里以保持两个界面观感一致。ARGB；只用填充绘制，文字用不带阴影的原版字体。
 */
public final class TeamFightPalette {
    public static final int SCRIM = 0xA0000000;
    /** The sheet. 底板。 */
    public static final int BODY = 0xFF2A2A2A;
    /** Item wells and inset boxes, a step darker than the sheet. 物品井与内嵌框，比底板深一级。 */
    public static final int BODY_DK = 0xFF212121;
    /** A raised surface: tabs and buttons at rest. 凸起表面：静止时的标签与按钮。 */
    public static final int RAISED = 0xFF333333;
    /** The raised surface under the mouse. 鼠标下的凸起表面。 */
    public static final int RAISED_HOT = 0xFF3D3D3D;
    /** The chosen surface: the active tab, a chosen row or tile. 已选表面：当前标签、已选行或卡片。 */
    public static final int CHOSEN_FILL = 0xFF404040;
    public static final int LINE = 0xFF505050;
    public static final int LINE_FAINT = 0xFF3A3A3A;
    /** The one accent: white, for what is chosen. 唯一的强调色：白色，用于已选内容。 */
    public static final int ACCENT = 0xFFF0F0F0;
    public static final int TEXT = 0xFFDDDDDD;
    public static final int TEXT_HI = 0xFFFFFFFF;
    public static final int MUTED = 0xFF9A9A9A;
    public static final int FAINT = 0xFF767676;
    public static final int OFF = 0xFF555555;
    public static final int READY = 0xFF9CCB8F;
    public static final int WARN = 0xFFD9BE84;
    public static final int ALERT = 0xFFE08484;
    public static final int HOVER = 0x14FFFFFF;
    public static final int TIP_BG = 0xF41C1C1C;
    /** The primary button (Confirm, Save) at rest and under the mouse. 主按钮（确认、保存）静止与悬停时。 */
    public static final int PRIMARY = 0xFFE4E4E4;
    public static final int PRIMARY_HOT = 0xFFFFFFFF;
    /** Dark ink on the light primary button and inside a ticked box. 浅色主按钮与已勾选方框上的深色。 */
    public static final int INK = 0xFF1E1E1E;

    private TeamFightPalette() {
    }
}
