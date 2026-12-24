package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesNetworking;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;

import java.util.Set;

/**
 * Rival Blades registration hub: the single line in RoleEvents. The role's parts are its listRoles category, its
 * payloads and the duel ({@link RivalDuelService}: pairing, round state, cleanup). The longblade is an item of no role
 * and is registered with the items.
 * 对立双刃注册中心：RoleEvents 中唯一的一行。属于该职业的部分是 listRoles 分类、数据包与决斗（{@link RivalDuelService}：配对、
 * 对局状态、清理）。长刀是不属于任何职业的物品，随物品注册。
 */
public final class RivalBladesFeatureService {
    private static boolean registered;

    private RivalBladesFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, after the Maid Sakuya, not under the neutrals (owner 2026-12-08).
        // 在 listRoles 中列于【联动-残月】、女仆长咲夜之后，而不是中立之下（所有者 2026-12-08）。
        RoleListCategories.assign(RivalBladesRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // Never Childish (owner 2026-12-12): a Childish duellist's cloak draws wrong and its blows miss the head. A
        // role change through SparkTraitsApi.replaceTraitsIneligibleForCurrentRole drops it too; the round-start
        // partner seat never goes to a Childish player (RivalDuelService.pairRound).
        // 永不获得幼稚（所有者 2026-12-12）：幼稚决斗者的披风显示异常，也砍不到头。经
        // SparkTraitsApi.replaceTraitsIneligibleForCurrentRole 的换身份同样会去掉它；开局的搭档座位从不给幼稚玩家
        // （RivalDuelService.pairRound）。
        // Conditional settlement no longer excludes Refugee at the draw, before the Blade has picked a side.
        // 改为按选边情况参与结算后，开局抽取时不再自动排除难民，须在职业侧保留限制。
        SparkTraitsApi.registerRoleExcludedTraits(RivalBladesRules::isRivalBlades, Set.of(TraitIds.CHILDISH, TraitIds.REFUGEE));
        RivalBladesNetworking.register();
        RivalDuelService.register();
        // The duel combat: lunges, clashes, the gun evasion's classic hook and their cleanup (after the duel's own
        // listeners). / 决斗战斗：突进、拼刀、枪击闪避的原模式钩子及其清理（在决斗自身的监听之后）。
        dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladesCombatService.register();
    }
}
