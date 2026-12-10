/*
 * Derived from StarRailExpress DecreeClient (shouldGlow) at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules;

/**
 * Pure decision of the two outlines a domain gives to a player standing in it (owner 2026-12-09): the domain's caster
 * ("身处某一领域内时，你能看到该领域施法者的轮廓"), and, in a 禁止隐身 domain, every invisible player within 15 blocks
 * of its caster ("让范围内的隐身者在领域内能被看见轮廓").
 * 领域给予身处其中玩家的两种描边的纯判定（所有者 2026-12-09）：该领域的施法者，以及在“禁止隐身”领域中距施法者 15 格内的每名隐身玩家。
 */
public final class DecreeOutlineRules {
    /** No outline from this rule. / 本规则不给描边。 */
    public static final int NONE = -1;
    /** The caster: the role's pale gold. / 施法者：职业的淡金色。 */
    public static final int CASTER_COLOR = DecreeMageRules.ROLE_COLOR;
    /**
     * A revealed invisible player: the white-gold of the cast's flash, so it is not mistaken for the mage.
     * 被揭示的隐身玩家：施放闪光的白金色，以免被误认为法师。
     */
    public static final int INVISIBLE_COLOR = DecreeBannerRules.FLASH_RGB;

    private DecreeOutlineRules() {
    }

    /**
     * What one running domain the viewer stands in gives to a target that is not the viewer.
     * {@code casterDistanceSquared} is the target's squared distance to the domain's caster, NaN when the caster is
     * not loaded on this client (then nobody but the caster is revealed).
     * 观察者身处的一个进行中领域，给予一名不是观察者本人的目标什么。{@code casterDistanceSquared} 为目标到该领域施法者的平方距离，
     * 施法者未在本客户端加载时为 NaN（此时只揭示施法者本人）。
     */
    public static int color(boolean viewerInDomain, boolean targetIsCaster, boolean invisibilityDomain,
                            boolean targetInvisible, boolean targetSpectator, double casterDistanceSquared) {
        if (!viewerInDomain) {
            return NONE;
        }
        if (targetIsCaster) {
            return CASTER_COLOR;
        }
        return revealsInvisible(true, invisibilityDomain, targetInvisible, targetSpectator, casterDistanceSquared)
                ? INVISIBLE_COLOR : NONE;
    }

    /**
     * Whether a 禁止隐身 domain the viewer stands in shows an invisible target: also what lifts the "no highlight on
     * an invisible Phantom" rule. / 观察者身处的“禁止隐身”领域是否显示隐身目标：这同时解除“隐身幽灵不被高亮”的规则。
     */
    public static boolean revealsInvisible(boolean viewerInDomain, boolean invisibilityDomain, boolean targetInvisible,
                                           boolean targetSpectator, double casterDistanceSquared) {
        return viewerInDomain && invisibilityDomain && targetInvisible && !targetSpectator
                && Decree.inRange(casterDistanceSquared);
    }
}
