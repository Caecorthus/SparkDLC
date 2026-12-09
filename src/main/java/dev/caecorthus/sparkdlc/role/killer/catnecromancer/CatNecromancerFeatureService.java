package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;

/**
 * Cat Necromancer registration hub: the single line in RoleEvents. / 猫娘召唤师注册中心：RoleEvents 中唯一的一行。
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
    }
}
