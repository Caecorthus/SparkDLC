/*
 * Derived from StarRailExpress THRedHouseRoles (the servant's instinct type) and TouhouInstincts at commit eaabe9d
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Pure rules of what Remilia's Servant sees (owner text: "杀手透视只能区分吸血鬼大小姐和其他玩家"). Ordinary servants
 * see Remilia in her role colour and everyone else in passenger green. Conscience servants keep Conscience instinct
 * except for Remilia in range. Only an ordinary servant reads as a teammate to other killers ({@link #killerInstinctColor}).
 * 大小姐的仆从所见的纯规则（所有者原文：“杀手透视只能区分吸血鬼大小姐和其他玩家”）。普通仆从看蕾米莉亚是身份色，
 * 其余玩家是乘客绿。善良仆从除范围内的蕾米莉亚外沿用善良本能。其他杀手只把普通仆从当同伙（{@link #killerInstinctColor}）。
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
    /**
     * The servant's role colour: how the killers' instinct draws a living servant (owner 2026-12-14:
     * "大小姐的仆从现在在杀手本能里是职业色（防止杀手不知道这是仆从被砍死）").
     * 仆从的职业色：杀手本能里存活仆从的颜色（所有者 2026-12-14：“大小姐的仆从现在在杀手本能里是职业色（防止杀手不知道这是仆从被砍死）”）。
     */
    public static final int SERVANT_COLOR = RemiliaServantRules.ROLE_COLOR;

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

    /** A distant mark must not identify Remilia to a Conscience servant. / 远处的标记不能让善良仆从认出蕾米莉亚。 */
    public static int color(boolean viewerEffectiveKiller, boolean targetIsRemilia, double distanceSquared,
                            int resolvedColor) {
        if (!viewerEffectiveKiller) {
            return targetIsRemilia && SparkTraitsApi.withinConscienceInstinctRange(distanceSquared)
                    ? REMILIA_COLOR : resolvedColor;
        }
        return targetIsRemilia ? REMILIA_COLOR : PASSENGER_COLOR;
    }

    /**
     * The colour the killers' instinct gives {@code target}, or null to leave it to the usual killer colours (Wathe's
     * red for a fellow killer): a living servant other than the viewer, not spectating or in creative (Wathe's own
     * exclusion), is {@link #SERVANT_COLOR}; one holding Conscience is no teammate, so it is null and reads as the
     * civilian green of every Conscience killer (owner 2026-12-15 made such servants possible); every other player,
     * a plain killer and Remilia included, is null. Asked only where the killers' held instinct already colours a
     * player, after every hide, so only the colour changes.
     * 杀手本能给 {@code target} 的颜色；返回 null 表示交给通常的杀手颜色（同伙杀手为 Wathe 的红色）：观察者以外、未处于旁观或创造模式
     * （Wathe 自身的排除）的存活仆从为
     * {@link #SERVANT_COLOR}；持有善良的仆从不是同伙，因此为 null，与所有善良杀手一样显示为好人绿（所有者 2026-12-15 起才会有这样的
     * 仆从）；其他所有玩家（包括普通杀手和蕾米莉亚）为 null。只在杀手按住的本能已经为玩家着色、且所有隐藏都判过之后
     * 询问，因此只改变颜色。
     */
    public static @Nullable Integer killerInstinctColor(boolean targetIsServant, boolean targetConscience,
                                                        boolean targetPlayingAndAlive,
                                                        boolean targetSpectatingOrCreative, boolean targetIsViewer) {
        return targetIsServant && !targetConscience && targetPlayingAndAlive && !targetSpectatingOrCreative && !targetIsViewer
                ? SERVANT_COLOR : null;
    }

    /**
     * The trait HEAD's question ({@code client/mixin/trait/WatheClientMixin}, beside the Commander's) for a viewer
     * that sees by killer instinct: {@link #killerInstinctColor(boolean, boolean, boolean, boolean, boolean)} on the synced real
     * role, life and game mode of {@code target}. Common classes only, so a server game test can call it.
     * 词条 HEAD（{@code client/mixin/trait/WatheClientMixin}，与指挥官的并列）为按杀手本能观察的观察者提出的问题：按 {@code target}
     * 同步的真实职业、存活状态与游戏模式调用 {@link #killerInstinctColor(boolean, boolean, boolean, boolean, boolean)}。只用通用类，因此服务端游戏测试可以调用。
     */
    public static @Nullable Integer killerInstinctColor(PlayerEntity viewer, PlayerEntity target,
                                                        GameWorldComponent game) {
        return killerInstinctColor(RemiliaServantRules.isServant(game.getRole(target)),
                SparkTraitsApi.isConscienceVisibleToInstinct(target),
                GameFunctions.isPlayerPlayingAndAlive(target), GameFunctions.isPlayerSpectatingOrCreative(target),
                viewer == target);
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
