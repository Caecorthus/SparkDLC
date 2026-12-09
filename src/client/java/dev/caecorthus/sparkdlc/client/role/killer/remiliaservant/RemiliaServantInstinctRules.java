/*
 * Derived from StarRailExpress THRedHouseRoles (the servant's instinct type) and TouhouInstincts at commit eaabe9d
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;

/**
 * Pure rules of what Remilia's Servant sees (owner text: "杀手透视只能区分吸血鬼大小姐和其他玩家"): through its killer
 * instinct every player is a plain passenger, in Wathe's own passenger green, except Remilia in her role colour; and no
 * player but Remilia is its "cohort". Client presentation only: the servant is a killer on the server and the other
 * killers see it as one.
 * 大小姐的仆从所见的纯规则（所有者原文：“杀手透视只能区分吸血鬼大小姐和其他玩家”）：在它的杀手本能里，除了以身份色显示的蕾米莉亚，
 * 每名玩家都是普通乘客，用 Wathe 自己的乘客绿；除蕾米莉亚外，没有任何玩家是它的“同伙”。仅为客户端展示：仆从在服务端是杀手，
 * 其他杀手也把它当作杀手。
 */
public final class RemiliaServantInstinctRules {
    /**
     * Wathe's native instinct colour of a player who is no killer ({@code WatheClient.getInstinctHighlight}; not a
     * constant there). / Wathe 原生本能中非杀手玩家的颜色（{@code WatheClient.getInstinctHighlight}；那里不是常量）。
     */
    public static final int PASSENGER_COLOR = 0x4EDD35;
    /** Remilia's role colour. / 蕾米莉亚的身份色。 */
    public static final int REMILIA_COLOR = RemiliaRules.ROLE_COLOR;
    /**
     * Above the Undercover's and the Grand Witch's hides (110) and every show: NoellesRoles' Undercover (0), the
     * Coroner disguise (0), the Impostor trait's (Wathe's {@code PRIORITY_HIGH}, 100).
     * 高于卧底与大魔女的隐藏（110）以及所有显示：NoellesRoles 卧底（0）、验尸官伪装（0）、内鬼词条（Wathe 的
     * {@code PRIORITY_HIGH}，100）。
     */
    public static final int COHORT_HIDE_PRIORITY = 120;

    private RemiliaServantInstinctRules() {
    }

    /**
     * Whether the servant's view replaces the colour Wathe resolved for another player: only for a living servant
     * holding the instinct key (as Wathe's keyed gate reads it for this target), and only where something outlines
     * the target at all, so every hide stays a hide.
     * 仆从的视图是否替换 Wathe 为另一名玩家解析出的颜色：仅当观察者是存活的仆从并按住本能键（以 Wathe 针对该目标的按键入口为准），
     * 且该目标本来就有描边时，因此所有隐藏仍然是隐藏。
     *
     * @param resolvedColor what Wathe's {@code getInstinctHighlight} answered, -1 for no outline
     */
    public static boolean replaces(boolean viewerLivingServant, boolean instinctKeyHeld, int resolvedColor) {
        return viewerLivingServant && instinctKeyHeld && resolvedColor != -1;
    }

    /** The one colour question the servant's instinct answers. / 仆从本能唯一回答的颜色问题。 */
    public static int color(boolean targetIsRemilia) {
        return targetIsRemilia ? REMILIA_COLOR : PASSENGER_COLOR;
    }

    /**
     * Whether a living servant's "cohort" label on {@code target} is hidden: for everyone but Remilia (whose label
     * Wathe's own killer-to-killer rule shows).
     * 存活仆从看 {@code target} 时是否隐藏“同伙”标签：除蕾米莉亚外一律隐藏（她的标签由 Wathe 自身的杀手对杀手规则显示）。
     */
    public static boolean hidesCohort(boolean viewerLivingServant, boolean targetIsRemilia) {
        return viewerLivingServant && !targetIsRemilia;
    }
}
