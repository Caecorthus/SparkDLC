package dev.caecorthus.sparkdlc.role.civilian.magicapprentice;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;

/**
 * Magic Apprentice registration hub: the single line in RoleEvents. The role's parts are the starter wand, coins, the
 * spell shop and its listRoles category; the wand itself (casting, mana, spell switch, death drop) is the item's own
 * feature and is registered with the items.
 * 魔法学徒注册中心：RoleEvents 中唯一的一行。属于该职业的部分是开局法杖、金币、法术商店与 listRoles 分类；法杖本身（施法、
 * 魔力、切换法术、死亡掉落）是物品自己的功能，随物品注册。
 */
public final class MagicApprenticeFeatureService {
    private static boolean registered;

    private MagicApprenticeFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under the civilians (owner 2026-12-08).
        // 在 listRoles 中列于【联动-残月】，而不是平民之下（所有者 2026-12-08）。
        RoleListCategories.assign(MagicApprenticeRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        MagicApprenticeLoadoutService.register();
        MagicApprenticeEconomyService.register();
        MagicApprenticeShopService.register();
    }
}
