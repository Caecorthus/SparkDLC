package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.net.RivalBladesNetworking;

/**
 * Rival Blades registration hub: the single line in RoleEvents. The role's parts are its listRoles category, its
 * payloads and the duel ({@link RivalDuelService}: pairing, round state, cleanup). The longblade is an item of no role
 * and is registered with the items.
 * 对立双刃注册中心：RoleEvents 中唯一的一行。属于该职业的部分是 listRoles 分类、数据包与决斗（{@link RivalDuelService}：配对、
 * 对局状态、清理）。长刀是不属于任何职业的物品，随物品注册。
 */
public final class RivalBladesFeatureService {
    private static boolean registered;

    private RivalBladesFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, after the Maid Sakuya, not under the neutrals (owner 2026-12-08).
        // 在 listRoles 中列于【联动-残月】、女仆长咲夜之后，而不是中立之下（所有者 2026-12-08）。
        RoleListCategories.assign(RivalBladesRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        RivalBladesNetworking.register();
        RivalDuelService.register();
    }
}
