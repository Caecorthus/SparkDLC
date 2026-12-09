package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.doctor4t.wathe.api.event.KillPlayer;

/**
 * Furandoru registration hub: the single line in RoleEvents. It registers her win rule
 * ({@link FurandoruWinService}), the starter Destruction Crowbar ({@link FurandoruLoadoutService}), passive 2
 * ({@link FurandoruLastStandService}), her coins ({@link FurandoruEconomyService}), her shop
 * ({@link FurandoruShopService}), her instinct and blackout sight ({@link FurandoruSightService}), and last the
 * classic hook of {@link FurandoruProtection}.
 * 恶魔之妹注册中心：RoleEvents 中唯一的一行。依次注册她的胜利规则（{@link FurandoruWinService}）、开局的破坏撬棍
 * （{@link FurandoruLoadoutService}）、被动 2（{@link FurandoruLastStandService}）、金币（{@link FurandoruEconomyService}）、
 * 商店（{@link FurandoruShopService}）、直觉与停电视野（{@link FurandoruSightService}），最后是 {@link FurandoruProtection}
 * 的原模式钩子。
 */
public final class FurandoruFeatureService {
    private static boolean registered;

    private FurandoruFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles, not under its faction (owner 2026-12-09).
        // 在 listRoles 中列于【联动-残月】，而不是其阵营之下（所有者 2026-12-09）。
        RoleListCategories.assign(FurandoruRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // Her own services. Each registers its listeners once; none of them is a KillPlayer.BEFORE listener, so the
        // protection hook below keeps its place in the kill order.
        // 她自己的各项服务。每项只注册一次监听器；其中没有 KillPlayer.BEFORE 监听器，因此下面的保护钩子在击杀顺序中的位置不变。
        FurandoruWinService.register();
        FurandoruLoadoutService.register();
        FurandoruLastStandService.register();
        FurandoruEconomyService.register();
        FurandoruShopService.register();
        FurandoruSightService.register();
        // The protection's classic hook: a KillPlayer.BEFORE listener of the roles' step, after the servant's rule (immunity 19 in
        // SparkDLC.registerProtections). Keep it the last line of this hub: services registered above must not move it.
        // 保护的原模式钩子：职业步骤中的 KillPlayer.BEFORE 监听，排在仆从的规则之后（SparkDLC.registerProtections 中的第 19 项免疫）。保持为本中心的最后一行：上面注册的服务不得改变其位置。
        KillPlayer.BEFORE.register(ClassicProtection.before(FurandoruProtection.PROTECTION));
    }
}
