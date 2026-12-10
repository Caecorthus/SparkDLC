package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;

/**
 * Dio registration hub: the single line in RoleEvents. The role's part so far is its listRoles category; every further
 * service of the role (shop, sunlight, feeding, the time stop skill, the Final Carnival) is registered from here,
 * after the line below. The deal itself is {@code role.DioJotaroPairingService}. Dio needs no mover rule: he moves in
 * his own time stop as its owner and is frozen by anyone else's.
 * 迪奥注册中心：RoleEvents 中唯一的一行。目前属于该职业的部分是 listRoles 分类；职业的其余服务（商店、日光、吸食、时停技能、
 * 最后的狂欢）都从这里注册，排在下面这一行之后。发牌本身在 {@code role.DioJotaroPairingService}。迪奥不需要可行动规则：
 * 自己发起的时停中他作为发起者行动，别人的时停会冻结他。
 */
public final class DioFeatureService {
    private static boolean registered;

    private DioFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under the killers (owner 2026-12-09: "放入「联动-残月」").
        // 在 listRoles 中列入【联动-残月】，而不是杀手（所有者 2026-12-09：“放入「联动-残月」”）。
        RoleListCategories.assign(DioRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
    }
}
