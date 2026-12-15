package dev.caecorthus.sparkdlc.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.KillPlayer;

import java.util.Set;

/**
 * Remilia's Servant registration hub: the single line in RoleEvents. The role's parts are its listRoles category, the
 * 180 s of life with the water and light check ({@link RemiliaServantLifeService}, {@link RemiliaServantEnvironment}),
 * StarRailExpress's knife, revolver, grenade and blackout shop ({@link RemiliaServantShopService}) and the classic hook of
 * {@link RemiliaServantProtection}. A servant is made only by Remilia's conversion ({@code role.killer.remilia}).
 * 大小姐的仆从注册中心：RoleEvents 中唯一的一行。属于该职业的部分是 listRoles 分类、180 秒寿命及水与光照检查
 * （{@link RemiliaServantLifeService}、{@link RemiliaServantEnvironment}）、与残月相同、卖刀、左轮、手雷与关灯的商店（{@link RemiliaServantShopService}）
 * 以及 {@link RemiliaServantProtection} 的原模式钩子。仆从只能由蕾米莉亚的转换产生（{@code role.killer.remilia}）。
 */
public final class RemiliaServantFeatureService {
    private static boolean registered;

    private RemiliaServantFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under its faction (owner 2026-12-09).
        // 在 listRoles 中列于【联动-残月】，而不是其阵营之下（所有者 2026-12-09）。
        RoleListCategories.assign(RemiliaServantRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // Owner 2026-12-11, 2026-12-15: Conscience conflicts with every 【联动-残月】 role but the Cat Necromancer and
        // Remilia, who pass theirs to the Cat Killers and servants they make. / 所有者 2026-12-11、2026-12-15：善良与
        // 【联动-残月】职业冲突，只有猫娘召唤师与蕾米莉亚可以持有，并传给她们造出的猫娘杀手与仆从。
        SparkTraitsApi.registerRoleExcludedTraits(RemiliaServantRules::isServant, Set.of(TraitIds.CONSCIENCE));
        RemiliaServantLifeService.register();
        RemiliaServantShopService.register();
        // The protection's classic hook: a KillPlayer.BEFORE listener of the roles' step, after the Cat Killer's rule (immunity 18 in
        // SparkDLC.registerProtections). Keep it the last line of this hub: services registered above must not move it.
        // 保护的原模式钩子：职业步骤中的 KillPlayer.BEFORE 监听，排在猫娘杀手的规则之后（SparkDLC.registerProtections 中的第 18 项免疫）。保持为本中心的最后一行：上面注册的服务不得改变其位置。
        KillPlayer.BEFORE.register(ClassicProtection.before(RemiliaServantProtection.PROTECTION));
    }
}
