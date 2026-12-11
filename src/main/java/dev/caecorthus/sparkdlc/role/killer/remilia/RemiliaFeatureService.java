package dev.caecorthus.sparkdlc.role.killer.remilia;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;

/**
 * Remilia registration hub: the single line in RoleEvents. The role's parts are its listRoles category, the death-cause
 * change on a corpse ({@link RemiliaDeathCauseService}) and the conversion of a player she killed into a servant
 * ({@link RemiliaConversionService}); the conversion's forced-cooldown store is in {@code cooldown.provider}. Her shop
 * and economy are an ordinary killer's, at the 【联动-残月】 killers' prices: every row 30% off but the static rope
 * deployer ({@code role.CrossoverKillerShopDiscount}, owner 2026-12-11).
 * 蕾米莉亚注册中心：RoleEvents 中唯一的一行。属于该职业的部分是 listRoles 分类、对尸体的死因更改（{@link RemiliaDeathCauseService}）
 * 以及把她杀死的玩家转换为仆从（{@link RemiliaConversionService}）；转换的强制冷却存储位于 {@code cooldown.provider}。她的商店与
 * 经济与普通杀手相同，价格为【联动-残月】杀手的价格：除包芯静力绳放置器外每个条目打 7 折（{@code role.CrossoverKillerShopDiscount}，
 * 所有者 2026-12-11）。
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
        RemiliaDeathCauseService.register();
        RemiliaConversionService.register();
    }
}
