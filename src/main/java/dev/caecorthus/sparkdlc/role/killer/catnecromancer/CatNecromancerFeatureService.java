package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;

/**
 * Cat Necromancer registration hub: the single line in RoleEvents. The role's parts are its listRoles category, the
 * revival with its pool and cooldown ({@link CatNecromancerReviveService}) and the lockpick-only shop
 * ({@link CatNecromancerShopService}); the revival's forced-cooldown store is in {@code cooldown.provider}.
 * 猫娘召唤师注册中心：RoleEvents 中唯一的一行。属于该职业的部分是 listRoles 分类、带复活池与冷却的复活
 * （{@link CatNecromancerReviveService}）以及只卖开锁器的商店（{@link CatNecromancerShopService}）；复活的强制冷却存储位于
 * {@code cooldown.provider}。
 */
public final class CatNecromancerFeatureService {
    private static boolean registered;

    private CatNecromancerFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under the killers (owner 2026-12-09).
        // 在 listRoles 中列于【联动-残月】，而不是杀手之下（所有者 2026-12-09）。
        RoleListCategories.assign(CatNecromancerRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        CatNecromancerReviveService.register();
        CatNecromancerShopService.register();
    }
}
