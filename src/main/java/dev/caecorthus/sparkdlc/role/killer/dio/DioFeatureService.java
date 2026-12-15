package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Set;

/**
 * Dio registration hub: the single line in RoleEvents. Registers, in this order, the listRoles category, the state
 * lifecycle, the shop, the feed, the time stop skill, the daylight burn, the Final Carnival and the entrance clip. The
 * deal itself is {@code role.DioJotaroPairingService}. Dio moves in his own time stop as its owner and is frozen by
 * anyone else's; the one mover rule registered here admits the Time Keeper into Dio's stops only
 * ({@link DioRules#movesInDiosTimeStop}). The Carnival's pool exclusion and pierce floor are registered with the other
 * attack rules in {@code SparkDLC.registerProtections}.
 * 迪奥注册中心：RoleEvents 中唯一的一行。依次注册 listRoles 分类、状态生命周期、商店、吸食、时停技能、日光灼烧、最后的狂欢与
 * 出场语音。发牌本身在 {@code role.DioJotaroPairingService}。自己发起的时停中迪奥作为发起者行动，别人的时停会冻结他；这里注册的唯一
 * 可行动规则只让计时员在迪奥的时停中行动（{@link DioRules#movesInDiosTimeStop}）。
 * 狂欢的血量池排除规则与穿透下限随其他攻击规则一起在 {@code SparkDLC.registerProtections} 中注册。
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
        // The Time Keeper moves in Dio's time stops, the Priest does not (owner 2026-12-12), by real roles, through the
        // core's mover rule list. / 计时员能在迪奥的时停中行动，神父不能（所有者 2026-12-12），按真实职业判定，经由核心的可行动规则列表。
        TimeStops.registerMoverRule((player, owner) -> {
            GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
            return DioRules.movesInDiosTimeStop(game.getRole(player), game.getRole(owner));
        });
        // Owner 2026-12-11, 2026-12-15: Conscience conflicts with every 【联动-残月】 role but the Cat Necromancer and
        // Remilia, who pass theirs to the Cat Killers and servants they make. / 所有者 2026-12-11、2026-12-15：善良与
        // 【联动-残月】职业冲突，只有猫娘召唤师与蕾米莉亚可以持有，并传给她们造出的猫娘杀手与仆从。
        SparkTraitsApi.registerRoleExcludedTraits(DioRules::isDio, Set.of(TraitIds.CONSCIENCE));

        // Whatever the role keeps on a player ends with the role and with Wathe's reset. A role assignment keeps
        // "the Carnival was used this round", so a Dio who is revived as a Dio does not get a second one; Wathe's
        // reset and the round's end clear that too.
        // 职业保存在玩家身上的一切随职业与 Wathe 的重置而结束。身份分配会保留“本局已用过狂欢”，因此被复活为迪奥的迪奥不会得到
        // 第二次；Wathe 的重置与回合结束会把它一并清掉。
        RoleAssigned.EVENT.register((player, role) -> reset(player, false));
        ResetPlayer.EVENT.register(player -> reset(player, true));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            for (PlayerEntity player : world.getPlayers()) {
                reset(player, true);
            }
        });

        DioShopService.register();
        DioFeedService.register();
        DioTimeStopService.register();
        DioSunlightService.register();
        DioCarnival.register();
        DioEntrance.register();
    }

    private static void reset(PlayerEntity player, boolean newRound) {
        DioComponent state = DioComponent.KEY.get(player);
        if (player instanceof ServerPlayerEntity serverPlayer) {
            DioCarnival.end(serverPlayer);
            DioFeedService.cancel(serverPlayer, state);
        }
        if (newRound) {
            state.clearAll();
        } else {
            state.clearRole();
        }
    }
}
