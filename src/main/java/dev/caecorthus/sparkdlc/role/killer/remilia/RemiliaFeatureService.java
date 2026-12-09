package dev.caecorthus.sparkdlc.role.killer.remilia;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;

/**
 * Remilia registration hub: the single line in RoleEvents. / 蕾米莉亚注册中心：RoleEvents 中唯一的一行。
 */
public final class RemiliaFeatureService {
    private static boolean registered;

    private RemiliaFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under its faction (owner 2026-12-09).
        // 在 listRoles 中列于【联动-残月】，而不是其阵营之下（所有者 2026-12-09）。
        RoleListCategories.assign(RemiliaRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
    }
}
