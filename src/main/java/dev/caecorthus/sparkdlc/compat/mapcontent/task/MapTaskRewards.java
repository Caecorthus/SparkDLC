package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.role.neutral.newyearpig.NewYearPigTasks;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;

/** Map-owned base rewards; native role/trait completion listeners retain their own payouts. */
public final class MapTaskRewards {
    private MapTaskRewards() { }
    public static MapTaskConfiguration.TaskType nativeType(PlayerMoodComponent.Task task) {
        return MapTaskConfiguration.TaskType.valueOf(task.name());
    }
    public static boolean nativeEnabled(ServerPlayerEntity player, PlayerMoodComponent.Task task) {
        return NewYearPigTasks.canDo(player, task) && MapTaskService.taskEnabled(player.getServerWorld(), nativeType(task));
    }
    public static float nativeSanity(ServerPlayerEntity player, PlayerMoodComponent.Task task, float original) {
        var reward = MapTaskConfiguration.reward(MapTaskService.configuration(player.getServerWorld()), nativeType(task));
        return reward.mode() == MapTaskConfiguration.RewardMode.INHERIT ? original : reward.sanityPercent() / 100.0F;
    }
    private static boolean eligible(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player) && !player.isCreative() && !player.isSpectator();
    }
    public static void nativeCompleted(ServerPlayerEntity player, PlayerMoodComponent.Task task) {
        if (eligible(player) && nativeEnabled(player, task)) extras(player, MapTaskConfiguration.reward(MapTaskService.configuration(player.getServerWorld()), nativeType(task)));
    }
    public static void awardBase(ServerPlayerEntity player, MapTaskConfiguration.TaskType type) {
        if (!eligible(player)) return;
        var reward = MapTaskConfiguration.reward(MapTaskService.configuration(player.getServerWorld()), type);
        var role = GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player);
        if (role != null && role.getMoodType() == Role.MoodType.REAL && reward.sanityPercent() > 0) {
            var mood = PlayerMoodComponent.KEY.get(player); mood.setMood(mood.getMood() + reward.sanityPercent() / 100.0F); mood.sync();
        }
        extras(player, reward);
    }
    private static void extras(ServerPlayerEntity player, MapTaskConfiguration.Reward reward) {
        if (reward.coins() > 0) PlayerShopComponent.KEY.get(player).addToBalance(reward.coins());
        if (reward.tokens() > 0) {
            MapTaskService.roundId(player);
            var state = MapTaskPlayerComponent.KEY.get(player);
            state.tokens = Math.min(1_000_000, state.tokens + reward.tokens()); state.sync();
        }
    }
}
