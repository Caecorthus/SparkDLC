/*
 * Derived from StarRailExpress InstinctManager (the Sack Ghost branches of getDefaultKillerAliveInstinct) at commit
 * 0b90bbf (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;

/**
 * Pure rules of what the Sack Ghost's own instinct (the killers' keyed instinct, for a viewer whose real role is the
 * Sack Ghost) shows of another player. No client class is touched here, so a server game test can call it;
 * {@link SackGhostInstinct} gathers the inputs and applies the verdict.
 * <ul>
 * <li>Outside its realm: an enemy with real mood at {@link #LOW_SAN_LIMIT} SAN or less (it can be devoured) is
 * {@link Verdict#CYAN}; everyone else is {@link Verdict#DEFAULT}, the killers' instinct as it is.</li>
 * <li>While its own realm is open: only the killer team is shown ({@link Verdict#KILLER} / {@link Verdict#KILLER_SIDE},
 * StarRailExpress's red / orange); every other player is {@link Verdict#HIDDEN}, and nobody is cyan.</li>
 * </ul>
 * A viewer who is not a living Sack Ghost always gets {@link Verdict#DEFAULT}: no other role's instinct is decided
 * here.
 * 布袋鬼自身本能（杀手的按键本能，观察者的真实职业为布袋鬼时）如何显示另一名玩家的纯规则。这里不触及任何客户端类，因此服务端游戏测试
 * 可以直接调用；{@link SackGhostInstinct} 负责收集输入并执行结论。
 * <ul>
 * <li>里世界之外：有真实心情值且 SAN 不高于 {@link #LOW_SAN_LIMIT}（可被魂噬）的敌人为 {@link Verdict#CYAN}；其余人为
 * {@link Verdict#DEFAULT}，即杀手本能原样。</li>
 * <li>自己的里世界开启期间：只显示杀手阵营（{@link Verdict#KILLER} / {@link Verdict#KILLER_SIDE}，即 StarRailExpress 的红 / 橙）；
 * 其他玩家一律 {@link Verdict#HIDDEN}，也没有人显示青色。</li>
 * </ul>
 * 观察者不是存活的布袋鬼时永远是 {@link Verdict#DEFAULT}：这里不决定任何其他职业的本能。
 */
public final class SackGhostInstinctRules {
    /** Outline of a devourable enemy (StarRailExpress's realm cyan). / 可被魂噬的敌人的描边色（沿用 StarRailExpress 的里世界青色）。 */
    public static final int LOW_SAN_COLOR = 0x7FE7E0;
    /**
     * 15: the SAN number of {@link SackGhostRules#DEVOUR_MOOD_THRESHOLD}, as {@code SackGhostComponent.targetMoods()}
     * holds it. / 15：{@link SackGhostRules#DEVOUR_MOOD_THRESHOLD} 对应的 SAN 数，与 {@code SackGhostComponent.targetMoods()} 中的一致。
     */
    public static final int LOW_SAN_LIMIT = SackGhostRules.sanOf(SackGhostRules.DEVOUR_MOOD_THRESHOLD);
    /**
     * Priority of the cyan answer in Wathe's {@code GetInstinctHighlight} event: one above the default (0), the Bell
     * Ringer's level. It beats Wathe's killer default and the keyed answers at 0, and loses to every role outline (90),
     * every {@code skip()} (100) and everything above.
     * 青色答复在 Wathe {@code GetInstinctHighlight} 事件中的优先级：比默认值（0）高一级，与敲钟人相同。它压过 Wathe 的杀手默认逻辑与
     * 优先级 0 的按键答复，输给所有职业描边（90）、所有 {@code skip()}（100）以及更高的答复。
     */
    public static final int LOW_SAN_PRIORITY = 1;

    /** What the Sack Ghost's instinct does with one other player. / 布袋鬼的本能对另一名玩家的处理。 */
    public enum Verdict {
        /** Not this role's business: the instinct answers as for any killer. / 与本职业无关：本能按任意杀手的方式作答。 */
        DEFAULT,
        /**
         * Realm: the keyed instinct does not show this player (keyless highlights are not the instinct's and stay).
         * 里世界：按键本能不显示这名玩家（免按键的高亮不属于本能，保持不变）。
         */
        HIDDEN,
        /** Outside the realm: outlined {@link #LOW_SAN_COLOR}. / 里世界之外：以 {@link #LOW_SAN_COLOR} 描边。 */
        CYAN,
        /**
         * Realm: a killer, StarRailExpress's red. Shown as the killers' instinct already shows a killer (Wathe's red,
         * or the colour a fellow killer already has there: the Commander's grey, a disguise).
         * 里世界：杀手，即 StarRailExpress 的红色。按杀手本能已有的方式显示（Wathe 的红色，或同伙杀手在本能中已有的颜色：指挥官的
         * 灰色、伪装色）。
         */
        KILLER,
        /**
         * Realm: on the killers' side without killer rights, StarRailExpress's orange. Shown in the colour the killers'
         * instinct already gives such a player (the Impostor's blue); SparkDLC's instinct has no orange for them
         * (orange is the Commander's threat mark).
         * 里世界：属于杀手一方但没有杀手权限，即 StarRailExpress 的橙色。按杀手本能已经给这类玩家的颜色显示（内鬼的蓝色）；SparkDLC 的
         * 本能里没有给他们的橙色（橙色是指挥官的威胁标记）。
         */
        KILLER_SIDE
    }

    private SackGhostInstinctRules() {
    }

    /**
     * The verdict for one other player.
     * 对另一名玩家的结论。
     *
     * @param viewerIsSackGhost  the local viewer's REAL role is the Sack Ghost and it is playing and alive
     *                           本地观察者的真实职业是布袋鬼，且在局存活
     * @param ownRealmOpen       the viewer's own realm is open / 观察者自己的里世界开启中
     * @param targetHasRealMood  the viewer's target line knows the target and it has real mood
     *                           观察者的目标行中有该目标，且它有真实心情值
     * @param targetSan          the target's SAN 0..100 on that line (ignored without real mood)
     *                           目标在该行上的 SAN 0..100（没有真实心情值时忽略）
     * @param targetIsKillerTeam the target's effective faction is the killers' / 目标的有效阵营是杀手
     * @param targetIsKiller     the target has killer rights (Wathe's {@code canUseKillerFeatures})
     *                           目标拥有杀手权限（Wathe 的 {@code canUseKillerFeatures}）
     */
    public static Verdict decide(boolean viewerIsSackGhost, boolean ownRealmOpen, boolean targetHasRealMood,
                                 int targetSan, boolean targetIsKillerTeam, boolean targetIsKiller) {
        if (!viewerIsSackGhost) {
            return Verdict.DEFAULT;
        }
        if (ownRealmOpen) {
            if (!targetIsKillerTeam) {
                return Verdict.HIDDEN;
            }
            return targetIsKiller ? Verdict.KILLER : Verdict.KILLER_SIDE;
        }
        return !targetIsKillerTeam && lowSan(targetHasRealMood, targetSan) ? Verdict.CYAN : Verdict.DEFAULT;
    }

    /**
     * Whether a target-line entry is a devourable mood: real mood, 0..{@link #LOW_SAN_LIMIT} SAN.
     * 目标行上的一项是否是可魂噬的心情值：有真实心情值，且 SAN 在 0..{@link #LOW_SAN_LIMIT}。
     */
    public static boolean lowSan(boolean hasRealMood, int san) {
        return hasRealMood && san >= 0 && san <= LOW_SAN_LIMIT;
    }
}
