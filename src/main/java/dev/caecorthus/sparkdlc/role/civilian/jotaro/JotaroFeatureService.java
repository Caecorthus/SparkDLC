package dev.caecorthus.sparkdlc.role.civilian.jotaro;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.doctor4t.wathe.cca.GameWorldComponent;

/**
 * Jotaro registration hub: the single line in RoleEvents. The role's parts are its listRoles category and its mover
 * rule; every further service of the role (loadout, economy, shop, the time stop skill, the gun-cooldown passive, the
 * death drop) is registered from here, after the lines below. The deal itself is {@code role.DioJotaroPairingService};
 * the Ora Fist and the Ripple are items of no role and are registered with the items.
 * 承太郎注册中心：RoleEvents 中唯一的一行。属于该职业的部分是 listRoles 分类与可行动规则；职业的其余服务（开局物品、经济、商店、
 * 时停技能、枪械冷却被动、死亡掉落）都从这里注册，排在下面几行之后。发牌本身在 {@code role.DioJotaroPairingService}；
 * 欧拉一拳与波纹之力不属于任何职业，随物品注册。
 */
public final class JotaroFeatureService {
    private static boolean registered;

    private JotaroFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under the civilians (owner 2026-12-09: "放入「联动-残月」").
        // 在 listRoles 中列入【联动-残月】，而不是平民（所有者 2026-12-09：“放入「联动-残月」”）。
        RoleListCategories.assign(JotaroRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // Every Jotaro moves in any time stop (owner 2026-12-09: "像钟表匠一样免疫时停"), through the core's mover rule
        // list. / 每名承太郎在任何时停中都能行动（所有者 2026-12-09：“像钟表匠一样免疫时停”），经由核心的可行动规则列表。
        TimeStops.registerMoverRule((player, owner) -> JotaroRules.movesDuringTimeStop(
                GameWorldComponent.KEY.get(player.getWorld()).getRole(player)));
        // The role's own services, in the Maid Sakuya's order: kit, coins, shop, the time stop skill, then the two
        // passives (gun cooldown ×2, the revolver left on death).
        // 职业自有的服务，顺序与女仆长咲夜相同：开局物品、金币、商店、时停技能，然后是两项被动（枪械冷却 ×2、死亡留下的左轮）。
        JotaroLoadoutService.register();
        JotaroEconomyService.register();
        JotaroShopService.register();
        JotaroTimeStopService.register();
        JotaroPassiveService.register();
    }
}
