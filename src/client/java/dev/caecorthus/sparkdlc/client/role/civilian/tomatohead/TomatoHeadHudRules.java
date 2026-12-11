package dev.caecorthus.sparkdlc.client.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.util.TickTime;

/**
 * Pure presentation rules of the Tomato Head's owner-only corner line: "tomato form: Ns" while the form runs, else
 * "ready: press G" or "cooldown Ns" of the transform, from the form end tick every client has and the ready tick
 * synced only to the owner. Text only and only the local player's own state. "Ready" says nothing about the coins:
 * the server answers that press on the action bar. The line takes the Fiend Dash line's bottom-right layout as is
 * (the Barbarian's precedent); it is a skill line, so the Tomato item's cooldown is never shown here (owner
 * 2026-12-09: the corner shows skill cooldowns only).
 * 特码头仅本人可见的角落行的纯展示规则：形态期间显示“西红柿形态：N 秒”，否则显示变身的“就绪：按 G”或“冷却 N 秒”，依据所有客户端
 * 都有的形态结束刻与只同步给本人的就绪刻。只有文字，且只读本地玩家自己的状态。“就绪”不代表金币足够：服务端会在动作栏回复那次按键。
 * 直接沿用魔人疾驰行的右下角布局（野人先例）；这是技能行，因此西红柿物品的冷却从不显示在这里（所有者 2026-12-09：角落只显示技能
 * 冷却）。
 */
public final class TomatoHeadHudRules {
    public static final String READY_KEY = "hud.sparkdlc.tomato_head.transform.ready";
    public static final String COOLDOWN_KEY = "hud.sparkdlc.tomato_head.transform.cooldown";
    public static final String FORM_KEY = "hud.sparkdlc.tomato_head.form";
    /**
     * A lighter tint of the role's red #DC3030, readable as HUD text over the game world; the form line uses it too.
     * 职业红色 #DC3030 的浅色调，作为 HUD 文字叠在游戏画面上更易辨认；形态行同样使用它。
     */
    public static final int READY_COLOR = 0xFFF2645C;
    public static final int FORM_COLOR = READY_COLOR;
    /** Same muted grey as the Fiend's, the Athlete's and the Barbarian's cooldown lines. / 与魔人、运动员、野人冷却行相同的灰色。 */
    public static final int COOLDOWN_COLOR = FiendDashHudRules.COOLDOWN_COLOR;

    private TomatoHeadHudRules() {
    }

    /**
     * The line's translation key, whether it takes the ability-key hint, its seconds argument (negative = none) and
     * colour. / 该行的翻译键、是否带技能按键提示、秒数参数（负数表示无）与颜色。
     */
    public record Line(String key, boolean keyHint, int seconds, int color) {
        public boolean hasSeconds() {
            return seconds >= 0;
        }
    }

    /**
     * Drawn only on the Tomato Head's own client while they are playing and alive, in an ACTIVE round once Wathe's
     * round-start fade is over, with Wathe's train HUD shown and F1 off, and never while a Taotie has swallowed them.
     * 仅在特码头自己的客户端上、本人参与且存活、回合为 ACTIVE 且 Wathe 开局淡入结束、Wathe 列车 HUD 显示且未按 F1 时绘制；被饕餮
     * 吞下时从不绘制。
     */
    public static boolean showsHud(boolean hudHidden, boolean gameActive, int fade, boolean trainHudActive,
                                   boolean tomatoHead, boolean playingAndAlive, boolean swallowed) {
        return !hudHidden && gameActive && fade <= 0 && trainHudActive && tomatoHead && playingAndAlive && !swallowed;
    }

    /**
     * The form's remaining whole seconds (rounded up) while it runs; else ready (with the key hint) when no cooldown
     * remains, else the cooldown in whole seconds rounded up.
     * 形态进行中为其剩余秒数（向上取整）；否则无剩余冷却时为就绪（带按键提示），有冷却时为向上取整的冷却秒数。
     */
    public static Line line(int formTicksLeft, int cooldownTicks) {
        if (formTicksLeft > 0) {
            return new Line(FORM_KEY, false, TickTime.ceilSeconds(formTicksLeft), FORM_COLOR);
        }
        if (cooldownTicks > 0) {
            return new Line(COOLDOWN_KEY, false, TickTime.ceilSeconds(cooldownTicks), COOLDOWN_COLOR);
        }
        return new Line(READY_KEY, true, -1, READY_COLOR);
    }

    /** Left x of a right-aligned line. / 右对齐行的左侧 x。 */
    public static int rowX(int scaledWidth, int textWidth) {
        return FiendDashHudRules.rowX(scaledWidth, textWidth);
    }

    /**
     * Top y of the line, with the shared corner layout (see {@link FiendDashHudRules#rowY}).
     * 该行的顶部 y，使用共享的角落布局（见 {@link FiendDashHudRules#rowY}）。
     */
    public static int rowY(int scaledWidth, int scaledHeight, int measuredWidth, int fontHeight,
                           boolean sharedLineOccupied) {
        return FiendDashHudRules.rowY(scaledWidth, scaledHeight, measuredWidth, fontHeight, sharedLineOccupied);
    }

    /** The seconds the line is measured with, so it does not jitter as digits change. / 测量行宽所用的秒数，避免数字变化时抖动。 */
    public static int measuredSeconds(int seconds) {
        return FiendDashHudRules.measuredSeconds(seconds);
    }
}
