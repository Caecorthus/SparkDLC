package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Priest registration hub: the single line in RoleEvents. The order of the steps below is behaviour.
 * 神父注册中心：RoleEvents 中唯一的一行。下列步骤的顺序即行为。
 */
public final class PriestFeatureService {
    private static boolean registered;

    private PriestFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles (owner 2026-12-09); its toggle there is the God's Mission trait's switch
        // too (GodsMissionTrait). / 在 listRoles 中列于【联动-残月】（所有者 2026-12-09）；那里的开关同时是“神的使命”词条的开关
        // （GodsMissionTrait）。
        RoleListCategories.assign(PriestRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // Every role assignment and every Wathe reset starts from nothing: no typed line, no ramp. The conversion's own
        // RoleAssigned runs before the sequence begins, so it clears nothing the sequence set.
        // 每次身份分配与每次 Wathe 重置都从零开始：没有已打出的台词，没有加速累计。转变自身的 RoleAssigned 先于流程开始，因此不会
        // 清掉流程写入的任何状态。
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity) {
                PriestComponent.KEY.get(player).clear();
            }
        });
        ResetPlayer.EVENT.register(player -> PriestComponent.KEY.get(player).clear());
        // The sequence: payloads, replay lines, tick, the win rule and the core hooks.
        // 流程：数据包、回放文案、tick、胜负规则与核心钩子。
        PriestHeavenService.register();
    }
}
