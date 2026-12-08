package dev.caecorthus.sparkdlc.role.civilian.maidsakuya;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;

/**
 * Maid Sakuya registration hub: the single line in RoleEvents. The role's parts are its listRoles category, the starter
 * revolver, coins, the shop rows and the time stop on the shared ability key (with its mover rule and kill penalty).
 * The Throwing Knife and 十四夜 are items of no role and are registered with the items; the time stop itself is the
 * core's ({@code timestop}).
 * 女仆长咲夜注册中心：RoleEvents 中唯一的一行。属于该职业的部分是 listRoles 分类、开局左轮、金币、商店条目，以及共享技能键上的
 * 时停（及其可行动规则与击杀惩罚）。飞刀与十四夜是不属于任何职业的物品，随物品注册；时停本身归核心（{@code timestop}）。
 */
public final class MaidSakuyaFeatureService {
    private static boolean registered;

    private MaidSakuyaFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, after the Magic Apprentice, not under the civilians (owner 2026-12-08).
        // 在 listRoles 中列于【联动-残月】、魔法学徒之后，而不是平民之下（所有者 2026-12-08）。
        RoleListCategories.assign(MaidSakuyaRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        MaidSakuyaLoadoutService.register();
        MaidSakuyaEconomyService.register();
        MaidSakuyaShopService.register();
        MaidSakuyaTimeStopService.register();
    }
}
