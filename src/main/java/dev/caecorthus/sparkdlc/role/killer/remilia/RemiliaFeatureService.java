package dev.caecorthus.sparkdlc.role.killer.remilia;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;

import java.util.Set;

/**
 * Remilia registration hub: the single line in RoleEvents. The role's parts are its listRoles category, the death-cause
 * change on a corpse ({@link RemiliaDeathCauseService}) and the conversion of a player she killed into a servant
 * ({@link RemiliaConversionService}); the conversion's forced-cooldown store is in {@code cooldown.provider}. Her shop
 * and economy are an ordinary killer's.
 * 蕾米莉亚注册中心：RoleEvents 中唯一的一行。属于该职业的部分是 listRoles 分类、对尸体的死因更改（{@link RemiliaDeathCauseService}）
 * 以及把她杀死的玩家转换为仆从（{@link RemiliaConversionService}）；转换的强制冷却存储位于 {@code cooldown.provider}。她的商店与
 * 经济与普通杀手相同。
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
        // Owner 2026-12-11: Conscience conflicts with every 【联动-残月】 role; only the Cat Necromancer may hold it
        // (and passes it to the Cat Killers she raises). / 所有者 2026-12-11：善良与所有【联动-残月】职业冲突；只有猫娘召唤师
        // 可以持有（并传给她复活的猫娘杀手）。
        SparkTraitsApi.registerRoleExcludedTraits(RemiliaRules::isRemilia, Set.of(TraitIds.CONSCIENCE));
        RemiliaDeathCauseService.register();
        RemiliaConversionService.register();
    }
}
