package dev.caecorthus.sparkdlc.role.neutral.taotie;

import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Taotie economy (owner 2026-12-13, the Pathogen model): +{@link TaotieRules#TASK_MONEY_REWARD} per completed task
 * (Wathe gives the FAKE-mood Taotie tasks; nothing paid it before), no starting balance, and the coin counter while
 * alive. Registered on both sides by {@link TaotieHeadFeatureService}; {@code TaskComplete} only fires on the server.
 * 饕餮经济（所有者 2026-12-13，沿用病原体的模式）：每完成一个任务 +{@link TaotieRules#TASK_MONEY_REWARD}（Wathe 会给假理智的
 * 饕餮派任务，此前没有任何东西为此付钱），没有初始金币，存活时显示金币。由 {@link TaotieHeadFeatureService} 在两端注册；
 * {@code TaskComplete} 只在服务端触发。
 */
public final class TaotieEconomyService {
    private static boolean registered;

    private TaotieEconomyService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        TaskComplete.EVENT.register((player, task) -> onTaskComplete(player));
        CanSeeMoney.EVENT.register(TaotieEconomyService::canSeeMoney);
    }

    private static void onTaskComplete(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (TaotieRules.earnsTaskMoney(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                GameFunctions.isPlayerPlayingAndAlive(player),
                game.getRole(player),
                player.isSpectator(),
                player.isCreative())) {
            PlayerShopComponent.KEY.get(player).addToBalance(TaotieRules.TASK_MONEY_REWARD);
        }
    }

    /** Synced role and death facts only, so both sides agree. / 只读取已同步的身份与死亡信息，两端结果一致。 */
    private static @Nullable CanSeeMoney.Result canSeeMoney(@Nullable PlayerEntity player) {
        if (player == null) {
            return null;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        Boolean visible = TaotieRules.moneyVisible(game.getRole(player), game.isPlayerDead(player.getUuid()));
        if (visible == null) {
            return null;
        }
        return visible ? CanSeeMoney.Result.ALLOW : CanSeeMoney.Result.DENY;
    }
}
