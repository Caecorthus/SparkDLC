package dev.caecorthus.sparkdlc.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.doctor4t.wathe.api.event.KillPlayer;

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
        // Smoke Breath: payload, replay line, cooldown lifecycle, round-end sweep of the smoke balls.
        // 烟雾吐息：数据包、回放文案、冷却生命周期，以及回合结束时对烟雾球的清扫。
        BarbarianSmokeService.register();
        // The berserk form: its lifecycle (role change, reset, round end), upkeep and expiry. It registers no
        // KillPlayer.BEFORE listener, so the protection's hook below keeps its place in the kill order. The gun-pickup
        // ban is a mixin (BarbarianGunPickupMixin) and needs no registration.
        // 魔了形态：其生命周期（身份变更、重置、回合结束）、维持与到期。它不注册 KillPlayer.BEFORE 监听器，因此下面的保护钩子在
        // 击杀顺序中的位置不变。禁止捡枪是一个 mixin（BarbarianGunPickupMixin），无需注册。
        BarbarianBerserkService.register();
        // The protection's classic hook: a KillPlayer.BEFORE listener of the roles' step, after the Devil's Sister's
        // rule (immunity 20 in SparkDLC.registerProtections). Keep it the last line of this hub.
        // 保护的原模式钩子：职业步骤中的 KillPlayer.BEFORE 监听，排在恶魔之妹的规则之后（SparkDLC.registerProtections 中的第 20 项
        // 免疫）。保持为本中心的最后一行。
        KillPlayer.BEFORE.register(ClassicProtection.before(BarbarianProtection.PROTECTION));
    }
}
