package dev.caecorthus.sparkdlc.role.killer.catkiller;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;

/**
 * Cat Killer registration hub: the single line in RoleEvents. / 猫娘杀手注册中心：RoleEvents 中唯一的一行。
 */
public final class CatKillerFeatureService {
    private static boolean registered;

    private CatKillerFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under the killers (owner 2026-12-09).
        // 在 listRoles 中列于【联动-残月】，而不是杀手之下（所有者 2026-12-09）。
        RoleListCategories.assign(CatKillerRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
    }
}
