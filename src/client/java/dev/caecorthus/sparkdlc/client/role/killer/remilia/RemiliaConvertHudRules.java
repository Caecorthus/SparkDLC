/*
 * Derived from StarRailExpress CommonClientHudRenderer (the Remilia line) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.remilia;

import dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendDashHudRules;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.util.TickTime;

/**
 * Pure presentation rules of Remilia's owner-only conversion line, from the one state the conversion reads on her
 * side: her own cooldown (synced only to her). "Cooling down Ns" while it runs, else "the next player you kill becomes
 * a servant" (StarRailExpress drew both bottom right). The line never promises a servant: who can be converted and the
 * dead player's answer are the server's. Text only, the Fiend Dash line's bottom-right layout (the Cat Necromancer
 * precedent); a player has one role, so it never meets another role's line. Role-owned presentation; never the witch
 * skill panel.
 * 蕾米莉亚仅本人可见的转换行的纯展示规则，取自转换在她这一侧所读的唯一状态：她自己的冷却（只同步给本人）。冷却期间显示
 * “冷却 N 秒”，否则显示“下一个被你杀死的人会变成仆从”（StarRailExpress 也在右下角画这两行）。该行从不保证一定产生仆从：谁能被
 * 转换、死者如何回答都由服务端判断。只有文字，沿用魔人疾驰行的右下角布局（猫娘召唤师先例）；一名玩家只有一个职业，因此不会与其他
 * 职业的行同时出现。属于职业自有展示，从不使用魔女技能面板。
 */
public final class RemiliaConvertHudRules {
    public static final String READY_KEY = "hud.sparkdlc.remilia.convert.ready";
    public static final String READY_CONSCIENCE_KEY = "hud.sparkdlc.remilia.convert.ready.conscience";
    public static final String COOLDOWN_KEY = "hud.sparkdlc.remilia.convert.cooldown";
    /** Opaque Remilia role colour. / 不透明的蕾米莉亚职业色。 */
    public static final int READY_COLOR = 0xFF000000 | RemiliaRules.ROLE_COLOR;
    /** Same muted grey as the Fiend's, the Maid Sakuya's and the Cat Necromancer's cooldown lines. / 与魔人、女仆长咲夜、猫娘召唤师冷却行相同的灰色。 */
    public static final int MUTED_COLOR = FiendDashHudRules.COOLDOWN_COLOR;

    private RemiliaConvertHudRules() {
    }

    /**
     * The line's translation key, its seconds argument (negative = none) and colour.
     * 该行的翻译键、秒数参数（负数表示无）与颜色。
     */
    public record Line(String key, int seconds, int color) {
        public boolean hasSeconds() {
            return seconds >= 0;
        }
    }

    /**
     * Drawn only on Remilia's own client while she is playing and alive, in an ACTIVE round once Wathe's round-start
     * fade is over, with Wathe's train HUD shown and F1 off, and never while a Taotie has swallowed her.
     * 仅在蕾米莉亚自己的客户端上、其参与且存活、回合为 ACTIVE 且 Wathe 开局淡入结束、Wathe 列车 HUD 显示且未按 F1 时绘制；
     * 被饕餮吞下时从不绘制。
     */
    public static boolean showsHud(boolean hudHidden, boolean gameActive, int fade, boolean trainHudActive,
                                   boolean remilia, boolean playingAndAlive, boolean swallowed) {
        return !hudHidden && gameActive && fade <= 0 && trainHudActive && remilia && playingAndAlive && !swallowed;
    }

    /**
     * The cooldown in whole seconds rounded up while one remains, else the ready line, which tells a Remilia holding
     * Conscience that killers do not count ({@link RemiliaRules#sparesKiller}).
     * 仍有冷却时为向上取整的冷却秒数，否则为就绪行；持有善良的蕾米莉亚的就绪行说明杀手不算（{@link RemiliaRules#sparesKiller}）。
     */
    public static Line line(int cooldownTicks, boolean conscience) {
        if (cooldownTicks > 0) {
            return new Line(COOLDOWN_KEY, TickTime.ceilSeconds(cooldownTicks), MUTED_COLOR);
        }
        return new Line(conscience ? READY_CONSCIENCE_KEY : READY_KEY, -1, READY_COLOR);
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
