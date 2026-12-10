package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Decree Mage registration hub: the single line in RoleEvents. The order of the steps below is behaviour.
 * 律令法师注册中心：RoleEvents 中唯一的一行。下列步骤的顺序即行为。
 */
public final class DecreeMageFeatureService {
    private static boolean registered;

    private DecreeMageFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Listed under 【联动-残月】 in listRoles (owner 2026-12-09). / 在 listRoles 中列于【联动-残月】（所有者 2026-12-09）。
        RoleListCategories.assign(DecreeMageRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // sparkdlc:decree_range, the marker effect of a domain. / sparkdlc:decree_range，领域的标记效果。
        DecreeEffects.register();
        // The cast request (common initializer, so both sides know the type; only the server receiver acts, and
        // Fabric already runs it on the server thread) and the replay line.
        // 施放请求（在通用初始化器中注册，两端都知道该类型；只有服务端接收器会执行，Fabric 已在服务端线程上运行它）与回放文案。
        PayloadTypeRegistry.playC2S().register(DecreeCastC2SPayload.ID, DecreeCastC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DecreeCastC2SPayload.ID,
                (payload, context) -> DecreeMageCastService.tryCast(context.player(), payload.decreeId()));
        DecreeMageReplay.register();
        // Every role assignment and every Wathe reset forgets the used decrees and the cooldown: neither follows a
        // player into another round or another role. A dealt Decree Mage then starts the 80 s opening cooldown (the
        // Planner's pattern: roles are dealt at the round's start).
        // 每次身份分配与每次 Wathe 重置都会忘记已用律令与冷却：二者都不会跟着玩家进入下一局或另一个职业。抽到律令法师的玩家随后开始
        // 80 秒开局冷却（沿用规划大师的写法：身份在开局时分配）。
        RoleAssigned.EVENT.register((player, role) -> {
            DecreeMageComponent state = DecreeMageComponent.KEY.get(player);
            if (player instanceof ServerPlayerEntity serverPlayer && DecreeMageRules.isDecreeMage(role)) {
                state.reset(serverPlayer.getServerWorld().getTime() + DecreeMageRules.OPENING_COOLDOWN_TICKS);
            } else {
                state.clear();
            }
        });
        ResetPlayer.EVENT.register(player -> DecreeMageComponent.KEY.get(player).clear());
        // The domains: the impact payload, the world tick and every end. Its RoleAssigned and ResetPlayer listeners
        // end the player's own domain. / 领域：冲击数据包、世界刻与各种结束。其 RoleAssigned 与 ResetPlayer 监听器会结束该玩家
        // 自己的领域。
        DecreeDomainService.register();
        // 禁止释放技能: every role skill of a bound player is off, on both sides (the predicate reads the owner-synced
        // DecreeBoundComponent only). The mage's own cast obeys it as well.
        // “禁止释放技能”：被约束玩家的所有职业技能失效，两端一致（谓词只读取同步给本人的 DecreeBoundComponent）。法师自己的施放同样服从。
        SparkTraitsApi.registerRoleSkillBlock(player -> Decrees.isRestricted(player, Decree.SKILL));
        // 禁止使用物品 / 禁止使用枪械 / 禁止使用刀具: the weapon-action block and the interaction guards, on both sides.
        // “禁止使用物品 / 枪械 / 刀具”：武器动作封锁与交互守卫，两端一致。
        DecreeItemUse.register();
        // 禁止杀人: the classic hook of DecreeMurderProtection, a KillPlayer.BEFORE listener of the roles' step after
        // the Barbarian's rule (the last immunity in SparkDLC.registerProtections). No protection hook of this hub may
        // be registered before it.
        // “禁止杀人”：DecreeMurderProtection 的原模式钩子，职业步骤中排在野人规则之后的 KillPlayer.BEFORE 监听
        // （SparkDLC.registerProtections 中的最后一项免疫）。本中心的任何保护钩子都不得注册在它之前。
        dev.doctor4t.wathe.api.event.KillPlayer.BEFORE.register(dev.caecorthus.sparkdlc.attack.api.ClassicProtection
                .before(DecreeMurderProtection.PROTECTION));
    }
}
