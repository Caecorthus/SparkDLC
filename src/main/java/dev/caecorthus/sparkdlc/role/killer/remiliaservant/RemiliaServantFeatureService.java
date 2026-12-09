package dev.caecorthus.sparkdlc.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.doctor4t.wathe.api.event.KillPlayer;

/**
 * RemiliaServant registration hub: the single line in RoleEvents. / 大小姐的仆从注册中心：RoleEvents 中唯一的一行。
 */
public final class RemiliaServantFeatureService {
    private static boolean registered;

    private RemiliaServantFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under its faction (owner 2026-12-09).
        // 在 listRoles 中列于【联动-残月】，而不是其阵营之下（所有者 2026-12-09）。
        RoleListCategories.assign(RemiliaServantRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // The protection's classic hook: a KillPlayer.BEFORE listener of the roles' step, after the Cat Killer's rule (immunity 18 in
        // SparkDLC.registerProtections). Keep it the last line of this hub: services registered above must not move it.
        // 保护的原模式钩子：职业步骤中的 KillPlayer.BEFORE 监听，排在猫娘杀手的规则之后（SparkDLC.registerProtections 中的第 18 项免疫）。保持为本中心的最后一行：上面注册的服务不得改变其位置。
        KillPlayer.BEFORE.register(ClassicProtection.before(RemiliaServantProtection.PROTECTION));
    }
}
