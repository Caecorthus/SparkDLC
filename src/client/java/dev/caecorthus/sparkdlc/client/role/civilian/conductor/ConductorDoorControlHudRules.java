package dev.caecorthus.sparkdlc.client.role.civilian.conductor;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorRules;
import dev.caecorthus.sparkdlc.util.TickTime;

/**
 * Pure presentation rules of the Conductor's owner-only door-control line: "ready" with both keys, or the cooldown in
 * seconds, from the ready tick synced only to the Conductor. A skill cooldown, so it belongs in the bottom-right
 * corner (owner 2026-12-09: that corner shows active-skill cooldowns only); it takes the Fiend Dash line's layout as
 * is, like the Maid Sakuya's. The running control is announced to everyone on the action bar and is not repeated here.
 * 列车长仅本人可见的车门控制行的纯展示规则：依据只同步给列车长的就绪刻，显示带两个按键的“就绪”或冷却秒数。它是技能冷却，因此
 * 属于右下角（所有者 2026-12-09：右下角只显示主动技能冷却）；与女仆长咲夜一样直接沿用魔人疾驰行的布局。进行中的控制已在动作栏
 * 告知所有人，这里不再重复。
 */
public final class ConductorDoorControlHudRules {
    public static final String READY_KEY = "hud.sparkdlc.conductor.door_control.ready";
    /** The two keys inside the ready line: "%s open / %s close". / 就绪行里的两个按键。 */
    public static final String KEYS_KEY = "hud.sparkdlc.conductor.door_control.keys";
    public static final String COOLDOWN_KEY = "hud.sparkdlc.conductor.door_control.cooldown";
    public static final int READY_COLOR = 0xFF000000 | ConductorRules.ROLE_COLOR;
    /** Same muted grey as the other cooldown lines. / 与其他冷却行相同的灰色。 */
    public static final int COOLDOWN_COLOR = 0xFF8C99A6;

    private ConductorDoorControlHudRules() {
    }

    /** Translation key, whether it takes the key hint, seconds (negative = none), colour. / 翻译键、是否带按键提示、秒数（负数为无）、颜色。 */
    public record Line(String key, boolean keyHint, int seconds, int color) {
        public boolean hasSeconds() {
            return seconds >= 0;
        }
    }

    /**
     * Only on the Conductor's own client while playing and alive, in an ACTIVE round after Wathe's opening fade, with
     * Wathe's train HUD shown and F1 off, and never while swallowed (the server refuses a swallowed request).
     * 仅在列车长自己的客户端上、在局存活、回合为 ACTIVE 且 Wathe 开局淡入结束、Wathe 列车 HUD 显示且未按 F1 时绘制；被吞下时从不
     * 绘制（服务端会拒绝被吞下时的请求）。
     */
    public static boolean showsHud(boolean hudHidden, boolean gameActive, int fade, boolean trainHudActive,
                                   boolean conductor, boolean playingAndAlive, boolean swallowed) {
        return !hudHidden && gameActive && fade <= 0 && trainHudActive && conductor && playingAndAlive && !swallowed;
    }

    public static Line line(int cooldownTicks) {
        if (cooldownTicks > 0) {
            return new Line(COOLDOWN_KEY, false, TickTime.ceilSeconds(cooldownTicks), COOLDOWN_COLOR);
        }
        return new Line(READY_KEY, true, -1, READY_COLOR);
    }

    public static int rowX(int scaledWidth, int textWidth) {
        return FiendDashHudRules.rowX(scaledWidth, textWidth);
    }

    public static int rowY(int scaledWidth, int scaledHeight, int measuredWidth, int fontHeight,
                           boolean sharedLineOccupied) {
        return FiendDashHudRules.rowY(scaledWidth, scaledHeight, measuredWidth, fontHeight, sharedLineOccupied);
    }

    public static int measuredSeconds(int seconds) {
        return FiendDashHudRules.measuredSeconds(seconds);
    }
}
