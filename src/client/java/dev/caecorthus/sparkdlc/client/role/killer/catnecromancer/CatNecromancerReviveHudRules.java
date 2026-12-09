/*
 * Derived from StarRailExpress NecromancerHud at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.caecorthus.sparkdlc.util.TickTime;

/**
 * Pure presentation rules of the Cat Necromancer's owner-only revival line, from the two synced states the revival
 * reads: its own cooldown (synced only to it) and the round's shared revival pool (synced to everyone). "Cooling down
 * Ns" first, then "no revival left", else "N revivals: right-click a body" (StarRailExpress drew the cooldown and the
 * pool bottom right). The line never claims a revival will work: the killer side's free seat, the body and its owner's
 * answer are the server's to judge. Text only, the Fiend Dash line's bottom-right layout (the Maid Sakuya precedent); a
 * player has one role, so it never meets another role's line. Role-owned presentation; never the witch skill panel.
 * 猫娘召唤师仅本人可见的复活行的纯展示规则，取自复活所读的两项同步状态：它自己的冷却（只同步给本人）与本局共享的复活次数池
 * （同步给所有人）。先显示“冷却 N 秒”，其次“没有可用的复活次数”，否则“可复活 N 次：右键尸体”（StarRailExpress 也在右下角
 * 画冷却与次数）。该行从不保证复活一定成功：杀手方是否有空位、尸体与其主人的回答都由服务端判断。只有文字，沿用魔人疾驰行的
 * 右下角布局（女仆长咲夜先例）；一名玩家只有一个职业，因此不会与其他职业的行同时出现。属于职业自有展示，从不使用魔女技能面板。
 */
public final class CatNecromancerReviveHudRules {
    public static final String READY_KEY = "hud.sparkdlc.cat_necromancer.revive.ready";
    public static final String NONE_KEY = "hud.sparkdlc.cat_necromancer.revive.none";
    public static final String COOLDOWN_KEY = "hud.sparkdlc.cat_necromancer.revive.cooldown";
    /** Opaque Cat Necromancer role colour. / 不透明的猫娘召唤师职业色。 */
    public static final int READY_COLOR = 0xFF000000 | CatNecromancerRules.ROLE_COLOR;
    /** Same muted grey as the Fiend's, the Athlete's and the Maid Sakuya's cooldown lines. / 与魔人、运动员、女仆长咲夜冷却行相同的灰色。 */
    public static final int MUTED_COLOR = FiendDashHudRules.COOLDOWN_COLOR;

    private CatNecromancerReviveHudRules() {
    }

    /**
     * The line's translation key, its number argument (negative = none) and colour.
     * 该行的翻译键、数字参数（负数表示无）与颜色。
     */
    public record Line(String key, int number, int color) {
        public boolean hasNumber() {
            return number >= 0;
        }
    }

    /**
     * Drawn only on the Cat Necromancer's own client while it is playing and alive, in an ACTIVE round once Wathe's
     * round-start fade is over, with Wathe's train HUD shown and F1 off, and never while a Taotie has swallowed it.
     * 仅在猫娘召唤师自己的客户端上、其参与且存活、回合为 ACTIVE 且 Wathe 开局淡入结束、Wathe 列车 HUD 显示且未按 F1 时绘制；
     * 被饕餮吞下时从不绘制。
     */
    public static boolean showsHud(boolean hudHidden, boolean gameActive, int fade, boolean trainHudActive,
                                   boolean catNecromancer, boolean playingAndAlive, boolean swallowed) {
        return !hudHidden && gameActive && fade <= 0 && trainHudActive && catNecromancer && playingAndAlive
                && !swallowed;
    }

    /**
     * The cooldown in whole seconds rounded up while one remains, else "none left" for an empty pool, else the pool.
     * 仍有冷却时为向上取整的冷却秒数；否则复活次数池为空时为“没有可用的复活次数”；否则为池中的次数。
     */
    public static Line line(int cooldownTicks, int availableRevives) {
        if (cooldownTicks > 0) {
            return new Line(COOLDOWN_KEY, TickTime.ceilSeconds(cooldownTicks), MUTED_COLOR);
        }
        if (availableRevives <= 0) {
            return new Line(NONE_KEY, -1, MUTED_COLOR);
        }
        return new Line(READY_KEY, availableRevives, READY_COLOR);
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

    /** The number the line is measured with, so it does not jitter as digits change. / 测量行宽所用的数字，避免数字变化时抖动。 */
    public static int measuredNumber(int number) {
        return FiendDashHudRules.measuredSeconds(number);
    }
}
