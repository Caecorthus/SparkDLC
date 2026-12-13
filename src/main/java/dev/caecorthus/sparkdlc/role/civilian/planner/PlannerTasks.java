package dev.caecorthus.sparkdlc.role.civilian.planner;

import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumePurpleTasks;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;

/**
 * The only writes the planner makes to Wathe's task map ({@code PlayerMoodComponent.tasks}), server thread only and
 * never from inside a {@code TaskComplete} listener (Wathe calls those while it iterates the map). Every task added is
 * a NATIVE Wathe task with Wathe's own durations, so eating, drinking, sleeping and fresh air fulfil it exactly as
 * they fulfil a dealt task, and its completion is an ordinary {@code TaskComplete} for every listener. A recommendation
 * is told apart only by the marker in {@link PlannerComponent}. {@code timesGotten} is left untouched, so Wathe's
 * later task odds do not change (the Bell Ringer Echo precedent).
 * 规划大师对 Wathe 任务表（{@code PlayerMoodComponent.tasks}）的全部写入，只在服务端线程，且从不在 {@code TaskComplete} 监听器
 * 内执行（Wathe 在遍历该表时调用这些监听器）。添加的都是使用 Wathe 自身时长的原生任务，因此吃、喝、睡与出去透气会像完成
 * 发放的任务一样完成它，完成时对所有监听器都是普通的 {@code TaskComplete}。推荐只靠 {@link PlannerComponent} 中的标记区分。
 * 不改动 {@code timesGotten}，因此 Wathe 之后的任务概率不变（沿用敲钟人回响的先例）。
 */
final class PlannerTasks {
    private PlannerTasks() {
    }

    static PlayerMoodComponent.TrainTask create(PlayerMoodComponent.Task type) {
        return switch (type) {
            case SLEEP -> new PlayerMoodComponent.SleepTask(GameConstants.SLEEP_TASK_DURATION);
            case OUTSIDE -> new PlayerMoodComponent.OutsideTask(GameConstants.OUTSIDE_TASK_DURATION);
            case EAT -> new PlayerMoodComponent.EatTask();
            case DRINK -> new PlayerMoodComponent.DrinkTask();
        };
    }

    /**
     * A Bell Ringer Echo or 夏目安安's purple tasks hold the player's task map (the Echo task must stay the only one;
     * the purple tasks replace every task until done), so neither a recommendation nor a task slip may touch it.
     * 敲钟人回响或夏目安安的紫色任务占用玩家的任务表（回响任务必须是唯一任务；紫色任务在完成前取代全部任务），因此推荐与
     * 任务单都不得改动它。
     */
    static boolean isLocked(PlayerEntity player) {
        return BellRingerEchoRuntime.holdsNormalTasks(player) || NatsumePurpleTasks.hasPurple(player);
    }

    /**
     * Adds a recommended task: the marker (with the exact task object) is written before the mood sync, so the owner's
     * HUD never shows it as an ordinary task line (the Bell Ringer Echo order).
     * 添加推荐任务：标记（连同该任务对象）先于情绪同步写入，因此本人 HUD 不会把它显示成普通任务行（与敲钟人回响的顺序相同）。
     */
    static void addRecommendation(ServerPlayerEntity target, PlayerMoodComponent.Task type, long endTick) {
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(target);
        PlayerMoodComponent.TrainTask task = create(type);
        mood.tasks.put(type, task);
        PlannerComponent.KEY.get(target).setRecommendation(task, endTick);
        mood.sync();
    }

    /**
     * Silent drop: clears the marker and removes the task it marked, with no pay and no {@code TaskComplete}. A task of
     * the same type that replaced it (a Bell Ringer Echo task, a rerolled task) is not the recommendation and stays.
     * 静默清除：清除标记并移除其标记的任务，不结算，也不触发 {@code TaskComplete}。替换了它的同类型任务（敲钟人回响任务、
     * 重排后的任务）不是推荐，予以保留。
     */
    static void dropRecommendation(ServerPlayerEntity player) {
        PlannerComponent state = PlannerComponent.KEY.get(player);
        PlayerMoodComponent.Task type = state.recommendedType();
        if (type == null) {
            return;
        }
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        // Never touch a map a Bell Ringer Echo holds (after a relog the marker matches by type only).
        // 从不改动被敲钟人回响占用的任务表（重新登录后标记只按类型匹配）。
        boolean held = !isLocked(player) && state.holdsRecommendation(mood.tasks);
        state.clearRecommendation();
        if (held && mood.tasks.remove(type) != null) {
            mood.sync();
        }
    }

    /**
     * Task slip: replaces every task with {@code types} (fresh native tasks, so sleep and fresh-air progress restarts)
     * and drops the recommendation marker, since the marked task is gone.
     * 任务单：用 {@code types} 替换全部任务（全新的原生任务，因此睡觉与透气的进度重新开始），并清除推荐标记，因为被标记的任务
     * 已不存在。
     */
    /** How many of Wathe's own four tasks the mood holds. / 持有 Wathe 自己四种任务中的几种。 */
    static int builtInCount(PlayerMoodComponent mood) {
        int count = 0;
        for (PlayerMoodComponent.Task type : mood.tasks.keySet()) {
            if (!ExtraMoodTasks.isExtra(type)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Replaces the held built-in tasks with fresh ones of {@code types}; appended StarRailExpress tasks keep their
     * progress. / 用 {@code types} 的新任务替换持有的内置任务；追加的残月任务保留进度。
     */
    static void replaceAll(ServerPlayerEntity target, List<PlayerMoodComponent.Task> types) {
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(target);
        PlannerComponent.KEY.get(target).clearRecommendation();
        mood.tasks.keySet().removeIf(type -> !ExtraMoodTasks.isExtra(type));
        for (PlayerMoodComponent.Task type : types) {
            mood.tasks.put(type, create(type));
        }
        mood.sync();
    }
}
