package dev.caecorthus.sparkdlc.economy;

import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side economy hooks for the role kits.
 * 职业套件的服务端金币逻辑。
 */
public final class RoleEconomyService {
    private static boolean registered;

    private RoleEconomyService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        CanSeeMoney.EVENT.register(RoleEconomyService::canSeeMoney);
        TaskComplete.EVENT.register((player, taskType) -> onTaskComplete(player));
    }

    public static void assignForRole(ServerPlayerEntity player, Role role) {
        if (RoleEconomyRules.shouldInitializeGoodMoney(role)) {
            PlayerShopComponent.KEY.get(player).setBalance(RoleEconomyRules.INITIAL_GOOD_ROLE_MONEY);
        }
    }

    /**
     * Pays the role's own +50 even to an Impostor trait holder; the Impostor trait's +50 stacks on top (owner rule).
     * 即使是内鬼词条持有者也发放职业自带的 +50；内鬼词条的 +50 另行叠加（所有者规则）。
     */
    public static void onTaskComplete(ServerPlayerEntity player) {
        Role role = GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player);
        if (RoleEconomyRules.earnsTaskMoney(role)) {
            PlayerShopComponent.KEY.get(player).addToBalance(RoleEconomyRules.TASK_MONEY_REWARD);
        }
    }

    /**
     * Whether {@code player} sees the coin counter, asked by both sides: a good-money role or an Impostor trait holder
     * while playing and alive, and a Wraith-family role while it is an active Wraith (which Wathe records as dead).
     * {@code player} 是否能看到金币计数，两端都会询问：参与且存活的好人金币职业或内鬼词条持有者，以及处于激活冤魂状态的冤魂系
     * 职业（Wathe 把它记为死亡）。
     */
    public static boolean isMoneyVisible(PlayerEntity player) {
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (GameFunctions.isPlayerPlayingAndAlive(player)) {
            return RoleEconomyRules.isGoodMoneyRole(role) || SparkTraitsApi.hasActiveTrait(player, TraitIds.IMPOSTOR);
        }
        return RoleEconomyRules.isWraithMoneyRole(role) && WraithStateService.isActive(player);
    }

    static @Nullable CanSeeMoney.Result moneyVisibilityResult(@Nullable Role role) {
        return RoleEconomyRules.isGoodMoneyRole(role) ? CanSeeMoney.Result.ALLOW : null;
    }

    private static CanSeeMoney.Result canSeeMoney(PlayerEntity player) {
        if (player == null) {
            return null;
        }
        return isMoneyVisible(player) ? CanSeeMoney.Result.ALLOW : null;
    }
}
