package dev.caecorthus.sparkdlc.role.witch;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.witch.accomplice.shop.AccompliceShopService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchActiveSkillService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchShopReplayService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchShopService;
import dev.doctor4t.wathe.api.Role;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Facade for Witch faction registration and role-assignment side effects.
 * 魔女阵营注册和身份分配副作用的门面，具体策略由独立 policy 承担。
 */
public final class WitchFactionFeatureService {
    private static boolean registered;

    private WitchFactionFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        SparkFactionApi.registerEconomyPolicy(WitchFactionEconomyPolicy::economyDecision);
        SparkFactionApi.registerInstinctPolicy((viewer, target, gameComponent) ->
                WitchInstinctPolicy.instinctHighlight(viewer, target, gameComponent,
                        SparkDlcServerConnection.isConfirmedServer()));
        WitchFactionProtectionPolicy.register();
        // Delay this global Wathe replacement until server startup, after all mod initializers.
        // 将这个 Wathe 全局替换延迟到服务端启动阶段，确保所有模组初始化器已经完成。
        ServerLifecycleEvents.SERVER_STARTING.register(server -> GrandWitchShopReplayService.register());
        GrandWitchShopService.register();
        AccompliceShopService.register();
    }

    /**
     * A role other than the Grand Witch retires only the role's own state (the legacy sword window and its music).
     * The Ceremonial Sword itself is an item and is never taken from a living holder because of the holder's role
     * (owner 2026-12-01; the any-holder rule of 2026-11-30): a role change keeps it, like every other kept item.
     * Death, reset and round end still delete it ({@link #clearPlayerRuntime}).
     * 非大魔女的身份只清理该职业自身的状态（旧的仪礼剑窗口及其配乐）。仪礼剑本身是物品，绝不因持有者的职业而从存活的
     * 持有者手中收走（所有者 2026-12-01；2026-11-30 的“谁持有谁能用”规则）：更换身份时与其他保留物品一样保留。
     * 死亡、重置与对局结束时仍会删除它（{@link #clearPlayerRuntime}）。
     */
    public static void assignForRole(ServerPlayerEntity player, Role role) {
        WitchFactionEconomyPolicy.assignStartingLoadout(player, role);
        if (!WitchFactionRules.isGrandWitch(role)) {
            GrandWitchActiveSkillService.finishCeremonialSwordWindow(player, WitchPlayerComponent.KEY.get(player));
        }
    }

    public static void clearPlayerRuntime(ServerPlayerEntity player) {
        GrandWitchActiveSkillService.clearCeremonialSword(player, false);
    }
}
