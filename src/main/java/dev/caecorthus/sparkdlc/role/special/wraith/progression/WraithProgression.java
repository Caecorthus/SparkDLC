package dev.caecorthus.sparkdlc.role.special.wraith.progression;

import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.windspirit.WindSpiritRules;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Owns Wraith task progress and the promotion it unlocks.
 * 统一负责冤魂任务进度及其解锁的晋升流程。
 */
public final class WraithProgression {
    private static boolean registered;

    private WraithProgression() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        TaskComplete.EVENT.register(WraithProgression::onTaskComplete);
        // A restricted Wraith may use only plates, trays and free beds (WraithParticipation), so it is never dealt a
        // StarRailExpress task done at a lectern, a seat or a note block. / 受限冤魂只能使用餐盘、托盘与空床
        // （WraithParticipation），因此不会被发放需在讲台、座位或音符盒完成的残月任务。
        ExtraMoodTasks.registerBar((player, kind) -> kind.usesBlock && WraithStateService.isRestricted(player));
        ServerDisconnectCleanup.register((player, server) -> WraithTaskRuntime.onDisconnect(player));
        ServerTickEvents.END_SERVER_TICK.register(WraithPromotionQueue::finishPromotions);
    }

    public static WraithTaskSnapshot capture(PlayerEntity player) {
        return WraithTaskSnapshot.capture(player);
    }

    public static void restoreForActivation(ServerPlayerEntity player, WraithTaskSnapshot snapshot) {
        WraithTaskRuntime.restoreForActivation(player, snapshot);
    }

    public static void resumePlayer(ServerPlayerEntity player) {
        WraithTaskRuntime.resumePlayer(player);
        WraithPromotionQueue.resumePlayer(player);
    }

    public static void clearPlayer(ServerPlayerEntity player) {
        WraithPromotionQueue.clearPlayer(player);
        WraithTaskRuntime.clearPlayer(player);
    }

    public static void clearAll() {
        WraithPromotionQueue.clearAll();
        WraithTaskRuntime.clearAll();
    }

    /** Runs Wathe's task loop without running any mood behavior. */
    public static void tick(PlayerMoodComponent component, PlayerEntity player) {
        WraithTaskRuntime.tick(component, player);
    }

    /**
     * Preserves NoellesRoles' native-killer exclusion except for the promoted Saboteur identity.
     * 保留 NoellesRoles 的原生杀手过滤，仅对晋升后的破坏者放行。
     */
    public static boolean shouldExcludeFromAssassinGuess(Role role) {
        return WraithPromotionRoles.shouldExcludeFromAssassinGuess(role);
    }

    private static void onTaskComplete(ServerPlayerEntity player, PlayerMoodComponent.Task taskType) {
        WraithPlayerComponent wraith = WraithPlayerComponent.KEY.get(player);
        if (!wraith.isActive()) {
            return;
        }
        boolean canSeeMoney = CanSeeMoney.EVENT.invoker().canSee(player) == CanSeeMoney.Result.ALLOW;
        boolean promotedWindSpirit = wraith.isPromoted() && WindSpiritRules.isWindSpirit(player);
        int taskReward = WraithPromotionEconomyPolicy.taskReward(true, canSeeMoney, promotedWindSpirit);
        if (taskReward > 0) {
            PlayerShopComponent.KEY.maybeGet(player)
                    .ifPresent(shop -> shop.addToBalance(taskReward));
        }
        int completions = wraith.recordTaskCompletion();
        WraithPromotionQueue.queueIfReady(player, completions);
    }
}
