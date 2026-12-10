package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules;
import dev.caecorthus.sparkdlc.util.TickTime;

/**
 * Pure presentation rules of the Decree Mage's owner-only corner line: "ready: press G" or "cooldown Ns" of the
 * decree, from the ready tick synced only to the owner. Text only and only the local player's own state. "Ready" says
 * nothing about the coins or the words left: the list screen shows those. The line takes the Fiend Dash line's
 * bottom-right layout as is (the Tomato Head's precedent); the corner shows skill cooldowns only (owner 2026-12-09).
 * 律令法师仅本人可见的角落行的纯展示规则：律令的“就绪：按 G”或“冷却 N 秒”，依据只同步给本人的就绪刻。只有文字，且只读本地玩家自己的
 * 状态。“就绪”不代表金币足够或还有词语可用：这些由词库界面显示。直接沿用魔人疾驰行的右下角布局（特码头先例）；角落只显示技能冷却
 * （所有者 2026-12-09）。
 */
public final class DecreeMageHudRules {
    public static final String READY_KEY = "hud.sparkdlc.decree_mage.ready";
    public static final String COOLDOWN_KEY = "hud.sparkdlc.decree_mage.cooldown";
    /** The role's own pale gold. / 职业自身的淡金色。 */
    public static final int READY_COLOR = 0xFF000000 | DecreeMageRules.ROLE_COLOR;
    /** Same muted grey as the Fiend's, the Barbarian's and the Tomato Head's cooldown lines. / 与魔人、野人、特码头冷却行相同的灰色。 */
    public static final int COOLDOWN_COLOR = FiendDashHudRules.COOLDOWN_COLOR;

    private DecreeMageHudRules() {
    }

    /** The line's key, whether it takes the ability-key hint, its seconds (negative = none) and colour. / 该行的键、是否带按键提示、秒数（负数为无）与颜色。 */
    public record Line(String key, boolean keyHint, int seconds, int color) {
        public boolean hasSeconds() {
            return seconds >= 0;
        }
    }

    /**
     * Drawn only on the Decree Mage's own client while they are playing and alive, in an ACTIVE round once Wathe's
     * round-start fade is over, with Wathe's train HUD shown and F1 off, and never while a Taotie has swallowed them.
     * 仅在律令法师自己的客户端上、本人参与且存活、回合为 ACTIVE 且 Wathe 开局淡入结束、Wathe 列车 HUD 显示且未按 F1 时绘制；被饕餮
     * 吞下时从不绘制。
     */
    public static boolean showsHud(boolean hudHidden, boolean gameActive, int fade, boolean trainHudActive,
                                   boolean decreeMage, boolean playingAndAlive, boolean swallowed) {
        return !hudHidden && gameActive && fade <= 0 && trainHudActive && decreeMage && playingAndAlive && !swallowed;
    }

    /** Ready (with the key hint) when no cooldown remains, else the cooldown in whole seconds rounded up. / 无剩余冷却时为就绪（带按键提示），否则为向上取整的冷却秒数。 */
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
