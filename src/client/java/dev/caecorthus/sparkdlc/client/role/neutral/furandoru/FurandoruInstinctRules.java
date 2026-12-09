/*
 * Derived from StarRailExpress RoleInstinctRegister (the Devil's Sister's own instinct) and InstinctManager (the
 * killers' default view of her) at commit eaabe9d (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see
 * THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruRules;

/**
 * Pure client rules of the Devil's Sister's two instinct clauses:
 * <ul>
 *   <li>her own instinct: while she lives and holds the instinct key, every other living player shows in
 *   {@link FurandoruRules#INSTINCT_COLOR} (StarRailExpress's green), and she gets the killers' instinct light;</li>
 *   <li>passive 3 (owner text: "在一定游戏时间内，你将无法被普通杀手直觉看到"): while
 *   {@link FurandoruRules#hiddenFromKillerInstinct} holds for the round clock, a living killer-side viewer's keyed
 *   instinct does not show her. Killer-side is a killer role (Remilia and her servants included) or an effective
 *   killer (the Impostor trait). Outlines that need no key are not instinct and stay: Remilia's 5-block sight of her,
 *   her own glow of passive 2, marks, Moments.</li>
 * </ul>
 * 恶魔之妹两条本能条款的客户端纯规则：
 * <ul>
 *   <li>她自己的本能：存活并按住本能键时，其他每名存活玩家都显示为 {@link FurandoruRules#INSTINCT_COLOR}（StarRailExpress 的
 *   绿色），并获得杀手式的本能亮度；</li>
 *   <li>被动 3（所有者原文：“在一定游戏时间内，你将无法被普通杀手直觉看到”）：倒计时满足
 *   {@link FurandoruRules#hiddenFromKillerInstinct} 期间，存活的杀手方观察者的按键本能看不到她。杀手方指杀手职业（包括蕾米莉亚
 *   与她的仆从）或有效杀手（内鬼词条）。无需按键的描边不是本能，照常显示：蕾米莉亚对她的 5 格视野、她自己被动 2 的发光、各种标记
 *   与时刻。</li>
 * </ul>
 */
public final class FurandoruInstinctRules {
    /** Koko's, the Lone Walker's and the Rival Blades' role-instinct level, below {@code skip()} (100). / 与可可、孤行者、对立双刃的职业本能同级，低于 skip()（100）。 */
    public static final int OWN_INSTINCT_PRIORITY = 90;

    private FurandoruInstinctRules() {
    }

    /**
     * Whether the killers' keyed instinct must not show a Devil's Sister to this viewer now.
     * 此刻杀手的按键本能是否不得向该观察者显示恶魔之妹。
     *
     * @param confirmedServer   the server is a confirmed SparkDLC server / 服务端已确认为 SparkDLC
     * @param viewerLiving      the viewer is playing and alive and not spectating or creative; everyone else (dead
     *                          spectators, creative players, Rift Gate occupants) keeps the full view
     *                          观察者参与且存活，且不处于旁观或创造模式；其余所有人（死亡旁观者、创造模式玩家、裂隙门内玩家）视野不变
     * @param viewerKillerSide  the viewer's role can use killer features, or the viewer is an effective killer
     *                          观察者的职业可使用杀手功能，或观察者是有效杀手
     * @param clockTicksLeft    ticks left on the round clock / 倒计时剩余刻数
     */
    public static boolean cloaks(boolean confirmedServer, boolean viewerLiving, boolean viewerKillerSide,
                                 long clockTicksLeft) {
        return confirmedServer && viewerLiving && viewerKillerSide
                && FurandoruRules.hiddenFromKillerInstinct(clockTicksLeft);
    }

    /**
     * Whether the local Devil's Sister gets the killers' instinct light: alive and holding the key.
     * 本地的恶魔之妹是否获得杀手式本能亮度：存活并按住本能键。
     */
    public static boolean usesKillerStyleInstinctLight(boolean confirmedServer, boolean furandoru,
                                                       boolean playingAndAlive, boolean instinctKeyHeld) {
        return confirmedServer && furandoru && playingAndAlive && instinctKeyHeld;
    }
}
