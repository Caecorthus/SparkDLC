package dev.caecorthus.sparkdlc.role.civilian.saint;

import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Keeps Saint's good-role coin economy scoped to that exact role.
 * 将圣徒的好人金币初始化、任务收益与可见性严格限制在该职业内。
 */
public final class SaintEconomyService {
    public static final int INITIAL_MONEY = 0;
    public static final int TASK_MONEY_REWARD = 50;
    private static boolean registered;

    private SaintEconomyService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        CanSeeMoney.EVENT.register(SaintEconomyService::canSeeMoney);
    }

    public static void assignForRole(ServerPlayerEntity player, Role role) {
        if (shouldInitializeMoney(role)) {
            PlayerShopComponent.KEY.get(player).setBalance(INITIAL_MONEY);
        }
    }

    public static void onTaskComplete(ServerPlayerEntity player) {
        Role role = GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player);
        if (earnsTaskMoney(role)) {
            PlayerShopComponent.KEY.get(player).addToBalance(TASK_MONEY_REWARD);
        }
    }

    static boolean shouldInitializeMoney(@Nullable Role role) {
        return SaintRules.isSaint(role);
    }

    static boolean earnsTaskMoney(@Nullable Role role) {
        return SaintRules.isSaint(role);
    }

    static CanSeeMoney.Result moneyVisibilityResult(@Nullable Role role) {
        return SaintRules.isSaint(role) ? CanSeeMoney.Result.ALLOW : null;
    }

    /**
     * A trait shop must not expose coins on death or during STARTING, when money-only traits are rolled.
     * 词条商店不能让死亡的圣徒看到金币，也不能改变 STARTING 阶段抽取金币词条时的判定。
     */
    static CanSeeMoney.Result moneyVisibility(@Nullable Role role, boolean playingAndAlive) {
        if (!playingAndAlive) {
            return SaintRules.isSaint(role) ? CanSeeMoney.Result.DENY : null;
        }
        return moneyVisibilityResult(role);
    }

    private static CanSeeMoney.Result canSeeMoney(PlayerEntity player) {
        if (player == null) {
            return null;
        }
        return moneyVisibility(GameWorldComponent.KEY.get(player.getWorld()).getRole(player),
                GameFunctions.isPlayerPlayingAndAlive(player));
    }
}
