package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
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
        // "无碰撞体积": a living Priest pushes nobody and is pushed by nobody, on both sides (the predicate reads the
        // synced role). Blocks are the collision-shape mixin's. / “无碰撞体积”：存活的神父不推挤任何人、也不被任何人推挤，
        // 两端一致（判定读取同步的身份）。方块部分由碰撞形状 mixin 负责。
        SparkFactionApi.registerEntityCollisionExemption(
                entity -> entity instanceof PlayerEntity player && PriestMobility.isMobile(player));
        // A Priest stands inside blocks all the time: no suffocation hurt (the Partygoer's precedent).
        // 神父随时都会站在方块里：不受窒息伤害（沿用派对客的先例）。
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.isOf(DamageTypes.IN_WALL) && entity instanceof PlayerEntity player
                        && PriestMobility.isMobile(player)));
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
