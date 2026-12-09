package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;

/**
 * Barbarian registration hub: the single line in RoleEvents. The order of the services below is behaviour; the hub
 * ends with the classic hook of the role's protection.
 * 野人注册中心：RoleEvents 中唯一的一行。下列服务的顺序即行为；注册中心以该职业保护的原模式钩子结尾。
 */
public final class BarbarianFeatureService {
    private static boolean registered;

    private BarbarianFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles (owner 2026-12-09). / 在 listRoles 中列于【联动-残月】（所有者 2026-12-09）。
        RoleListCategories.assign(BarbarianRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // STREAM-SMOKE: BarbarianSmokeService.register() goes here.
        // STREAM-BERSERK: lifecycle, gun rule, berserk, expiry, then the protection's classic hook last, go here.
    }
}
