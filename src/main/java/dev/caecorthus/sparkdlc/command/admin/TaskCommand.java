package dev.caecorthus.sparkdlc.command.admin;

import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.util.TaskCompletePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class TaskCommand {
    private static final DynamicCommandExceptionType INVALID_TASK =
            new DynamicCommandExceptionType(task -> Text.literal("Unknown task: " + task));
    private static final List<String> TASK_SUGGESTIONS = List.of("Sleep", "Eat", "Drink", "Breathe_Air", "outside", "All");

    private TaskCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        registerTaskCommand(sparkdlc, "addTask", TaskAction.ADD);
        registerTaskCommand(sparkdlc, "deleteTask", TaskAction.DELETE);
        registerTaskCommand(sparkdlc, "completeTask", TaskAction.COMPLETE);
    }

    private static void registerTaskCommand(
            LiteralCommandNode<ServerCommandSource> sparkdlc,
            String literal,
            TaskAction action
    ) {
        sparkdlc.addChild(CommandManager.literal(literal)
                .requires(SparkDlcPermissions.admin())
                .then(CommandManager.argument("task", StringArgumentType.word())
                        .suggests(TaskCommand::suggestTasks)
                        .executes(context -> updateTasks(
                                context.getSource(),
                                List.of(context.getSource().getPlayerOrThrow()),
                                taskMode(context),
                                action
                        ))
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(context -> updateTasks(
                                        context.getSource(),
                                        EntityArgumentType.getPlayers(context, "targets"),
                                        taskMode(context),
                                        action
                                )))).build());
    }

    private static int updateTasks(
            ServerCommandSource source,
            Collection<ServerPlayerEntity> targets,
            TaskMode mode,
            TaskAction action
    ) {
        int changed = 0;
        for (ServerPlayerEntity target : targets) {
            changed += switch (action) {
                case ADD -> addTasks(target, mode);
                case DELETE -> deleteTasks(target, mode);
                case COMPLETE -> completeTasks(target, mode);
            };
        }
        int finalChanged = changed;
        source.sendFeedback(() -> Text.literal(action.feedbackVerb + " " + finalChanged + " task(s)."), true);
        return changed;
    }

    private static int addTasks(ServerPlayerEntity player, TaskMode mode) {
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        int changed = 0;
        for (PlayerMoodComponent.Task task : tasksToAdd(mode, mood.tasks.keySet())) {
            mood.tasks.put(task, createTask(task));
            mood.timesGotten.putIfAbsent(task, 1);
            mood.timesGotten.put(task, mood.timesGotten.get(task) + 1);
            changed++;
        }
        if (changed > 0) {
            mood.sync();
        }
        return changed;
    }

    private static int deleteTasks(ServerPlayerEntity player, TaskMode mode) {
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        int changed = 0;
        for (PlayerMoodComponent.Task task : tasksToAffect(mode, mood.tasks.keySet())) {
            if (mood.tasks.remove(task) != null) {
                changed++;
            }
        }
        if (changed > 0) {
            mood.sync();
        }
        return changed;
    }

    private static int completeTasks(ServerPlayerEntity player, TaskMode mode) {
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        Role role = game.getRole(player);
        boolean hasRealMood = role != null && role.getMoodType() == Role.MoodType.REAL;
        int changed = 0;
        for (PlayerMoodComponent.Task task : tasksToAffect(mode, mood.tasks.keySet())) {
            if (!mood.tasks.containsKey(task)) {
                continue;
            }
            if (hasRealMood) {
                mood.setMood(mood.getMood() + GameConstants.MOOD_GAIN);
            }
            ServerPlayNetworking.send(player, new TaskCompletePayload());
            TaskComplete.EVENT.invoker().onTaskComplete(player, task);
            mood.tasks.remove(task);
            changed++;
        }
        if (changed > 0) {
            mood.sync();
        }
        return changed;
    }

    private static TaskMode taskMode(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        String rawTask = StringArgumentType.getString(context, "task");
        TaskMode mode = parseTaskMode(rawTask);
        if (mode == null) {
            throw INVALID_TASK.create(rawTask);
        }
        return mode;
    }

    static TaskMode parseTaskMode(String task) {
        String name = task.toLowerCase(Locale.ROOT);
        if (name.equals("all")) {
            return TaskMode.all();
        }
        if (name.equals("breathe_air")) {
            name = "outside";
        }
        // Every Wathe task by its lower-case constant name, the appended StarRailExpress ones included.
        // 按小写常量名匹配每一种 Wathe 任务，包括追加的残月任务。
        for (PlayerMoodComponent.Task candidate : PlayerMoodComponent.Task.values()) {
            if (candidate.name().toLowerCase(Locale.ROOT).equals(name)) {
                return TaskMode.of(candidate);
            }
        }
        return null;
    }

    static List<PlayerMoodComponent.Task> tasksToAdd(TaskMode mode, Set<PlayerMoodComponent.Task> existingTasks) {
        List<PlayerMoodComponent.Task> candidates = mode.tasks();
        List<PlayerMoodComponent.Task> result = new ArrayList<>();
        for (PlayerMoodComponent.Task task : candidates) {
            // "All" adds Wathe's own four: an appended task is off on most maps and would be dropped the next tick.
            // It can still be added by name. / “All” 只添加 Wathe 自己的四种：追加任务在多数地图上是关闭的，添加后下一刻
            // 就会被移除；仍可按名称单独添加。
            if (mode.every() && task.ordinal() > PlayerMoodComponent.Task.DRINK.ordinal()) {
                continue;
            }
            if (!existingTasks.contains(task)) {
                result.add(task);
            }
        }
        return result;
    }

    static List<PlayerMoodComponent.Task> tasksToAffect(TaskMode mode, Set<PlayerMoodComponent.Task> existingTasks) {
        List<PlayerMoodComponent.Task> candidates = mode.tasks();
        List<PlayerMoodComponent.Task> result = new ArrayList<>();
        for (PlayerMoodComponent.Task task : candidates) {
            if (existingTasks.contains(task)) {
                result.add(task);
            }
        }
        return result;
    }

    private static PlayerMoodComponent.TrainTask createTask(PlayerMoodComponent.Task task) {
        return switch (task) {
            case SLEEP -> new PlayerMoodComponent.SleepTask(GameConstants.SLEEP_TASK_DURATION);
            case OUTSIDE -> new PlayerMoodComponent.OutsideTask(GameConstants.OUTSIDE_TASK_DURATION);
            case EAT -> new PlayerMoodComponent.EatTask();
            case DRINK -> new PlayerMoodComponent.DrinkTask();
            // An appended task builds a fresh instance from an empty tag through its own setFunction.
            // 追加的任务经其自身的 setFunction 从空标签构造新实例。
            default -> task.setFunction.apply(new NbtCompound());
        };
    }

    static CompletableFuture<Suggestions> suggestTasks(
            CommandContext<ServerCommandSource> context,
            SuggestionsBuilder builder
    ) {
        List<String> suggestions = new ArrayList<>(TASK_SUGGESTIONS);
        for (PlayerMoodComponent.Task task : PlayerMoodComponent.Task.values()) {
            String name = task.name().toLowerCase(Locale.ROOT);
            if (suggestions.stream().noneMatch(name::equalsIgnoreCase)) {
                suggestions.add(name);
            }
        }
        for (String suggestion : suggestions) {
            if (suggestion.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase())) {
                builder.suggest(suggestion);
            }
        }
        return builder.buildFuture();
    }

    /** The tasks one command names: a single task, or every task. / 一条命令指定的任务：单个任务或全部任务。 */
    record TaskMode(List<PlayerMoodComponent.Task> tasks, boolean every) {
        static TaskMode of(PlayerMoodComponent.Task task) {
            return new TaskMode(List.of(task), false);
        }

        static TaskMode all() {
            return new TaskMode(List.of(PlayerMoodComponent.Task.values()), true);
        }
    }

    private enum TaskAction {
        ADD("Added"),
        DELETE("Deleted"),
        COMPLETE("Completed");

        private final String feedbackVerb;

        TaskAction(String feedbackVerb) {
            this.feedbackVerb = feedbackVerb;
        }
    }
}
