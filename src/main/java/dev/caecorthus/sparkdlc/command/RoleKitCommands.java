package dev.caecorthus.sparkdlc.command;

import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.round.mapreset.api.LobbySettings;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.tablet.TabletWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCaseRules;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCaseService;
import dev.caecorthus.sparkdlc.tablet.TabletRules;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.UUID;

/**
 * Registers the role kits' administrator commands.
 * 注册职业套件的管理命令。
 */
public final class RoleKitCommands {
    private static final int DEFAULT_COMMAND_LEVEL = 2;

    /**
     * 调试开关：执行 setPlayerAlive 时是否同时把目标切换为冒险模式。
     *
     * <p>默认关闭，命令只修改 Wathe 的 deadPlayers 逻辑标记，保留目标当前的创造/旁观模式。
     * 如果后续测试需要让目标立即拥有普通玩家的可行动模式，把这里改为 true 即可。</p>
     */
    private static final boolean SET_ALIVE_CHANGES_TO_ADVENTURE = false;

    private RoleKitCommands() {
    }

    /**
     * The tablet's and the Detective's settings below are server-wide ({@link LobbySettings}): a change is written to
     * the lobby and every world a round can be in, never to an editing copy of the map editor, and a round takes the
     * lobby's values when it starts.
     * 下面平板与侦探的设置是全服设置（{@link LobbySettings}）：改动写入大厅以及可能进行对局的每个世界，绝不写入地图编辑器的
     * 编辑副本；对局开始时取用大厅的值。
     */
    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("emergencyMeetingChances")
                .requires(source -> source.hasPermissionLevel(DEFAULT_COMMAND_LEVEL))
                .then(CommandManager.argument("num", IntegerArgumentType.integer(0))
                        .executes(context -> setEmergencyMeetingChances(
                                context.getSource(),
                                IntegerArgumentType.getInteger(context, "num")
                        ))).build());
        registerVoteTimeCommand(sparkdlc, "voteTime");
        registerDetectiveCaseLimitCommand(sparkdlc, "detectiveCaseLimit");
        registerTabletChatIntervalCommand(sparkdlc, "tabletChatInterval");

        registerPlayerStateCommand(sparkdlc, "setPlayerAlive", true);
        registerPlayerStateCommand(sparkdlc, "setPlayerDead", false);
    }

    private static int setEmergencyMeetingChances(ServerCommandSource source, int chances) {
        for (ServerWorld world : LobbySettings.written(source.getServer())) {
            TabletWorldComponent.KEY.get(world).setEmergencyMeetingChances(chances);
        }
        source.sendFeedback(
                () -> Text.translatable("commands.sparkdlc.emergency_meeting_chances.success", chances),
                true
        );
        return chances;
    }

    private static void registerVoteTimeCommand(LiteralCommandNode<ServerCommandSource> sparkdlc, String literal) {
        sparkdlc.addChild(CommandManager.literal(literal)
                .requires(source -> source.hasPermissionLevel(DEFAULT_COMMAND_LEVEL))
                .then(CommandManager.argument("sec", IntegerArgumentType.integer(1, Integer.MAX_VALUE / 20))
                        .executes(context -> setVoteTime(
                                context.getSource(),
                                IntegerArgumentType.getInteger(context, "sec")
                        ))).build());
    }

    private static int setVoteTime(ServerCommandSource source, int seconds) {
        int ticks = TabletRules.ticksFromSeconds(seconds);
        for (ServerWorld world : LobbySettings.written(source.getServer())) {
            TabletWorldComponent.KEY.get(world).setMeetingDurationTicks(ticks);
        }
        source.sendFeedback(
                () -> Text.translatable("commands.sparkdlc.vote_time.success", seconds),
                true
        );
        return seconds;
    }

    private static void registerDetectiveCaseLimitCommand(LiteralCommandNode<ServerCommandSource> sparkdlc, String literal) {
        sparkdlc.addChild(CommandManager.literal(literal)
                .requires(source -> source.hasPermissionLevel(DEFAULT_COMMAND_LEVEL))
                .executes(context -> queryDetectiveCaseLimit(context.getSource()))
                .then(CommandManager.argument("num", IntegerArgumentType.integer(
                                DetectiveCaseRules.MIN_SUSPECT_LIMIT,
                                DetectiveCaseRules.MAX_SUSPECT_LIMIT
                        ))
                        .executes(context -> setDetectiveCaseLimit(
                                context.getSource(),
                                IntegerArgumentType.getInteger(context, "num")
                        ))).build());
    }

    private static int queryDetectiveCaseLimit(ServerCommandSource source) {
        int limit = DetectiveCaseService.getSuspectLimit(LobbySettings.read(source.getWorld()));
        source.sendFeedback(
                () -> Text.translatable("commands.sparkdlc.detective_case_limit.query", limit),
                false
        );
        return limit;
    }

    private static int setDetectiveCaseLimit(ServerCommandSource source, int limit) {
        DetectiveCaseService.setSuspectLimit(source.getServer(), limit);
        source.sendFeedback(
                () -> Text.translatable("commands.sparkdlc.detective_case_limit.success", limit),
                true
        );
        return limit;
    }

    /**
     * Minimum seconds between two tablet chat messages of one player (any channel, decimals allowed, 0 = no limit);
     * without an argument it reports the current value. Saved with the world, applies at once.
     * 同一玩家两条平板聊天消息之间的最短秒数（不分频道，可用小数，0 为不限制）；不带参数时显示当前值。随世界保存，立即生效。
     */
    private static void registerTabletChatIntervalCommand(LiteralCommandNode<ServerCommandSource> sparkdlc, String literal) {
        sparkdlc.addChild(CommandManager.literal(literal)
                .requires(source -> source.hasPermissionLevel(DEFAULT_COMMAND_LEVEL))
                .executes(context -> queryTabletChatInterval(context.getSource()))
                .then(CommandManager.argument("sec", DoubleArgumentType.doubleArg(0.0, TabletRules.MAX_CHAT_INTERVAL_SECONDS))
                        .executes(context -> setTabletChatInterval(
                                context.getSource(),
                                DoubleArgumentType.getDouble(context, "sec")
                        ))).build());
    }

    private static int queryTabletChatInterval(ServerCommandSource source) {
        int ticks = TabletWorldComponent.KEY.get(LobbySettings.read(source.getWorld())).chatIntervalTicks();
        source.sendFeedback(() -> ticks <= 0
                        ? Text.translatable("commands.sparkdlc.tablet_chat_interval.query_off")
                        : Text.translatable("commands.sparkdlc.tablet_chat_interval.query", secondsLabel(ticks)),
                false);
        return ticks;
    }

    private static int setTabletChatInterval(ServerCommandSource source, double seconds) {
        int ticks = TabletRules.ticksFromSeconds(seconds);
        for (ServerWorld world : LobbySettings.written(source.getServer())) {
            TabletWorldComponent.KEY.get(world).setChatIntervalTicks(ticks);
        }
        source.sendFeedback(() -> ticks <= 0
                        ? Text.translatable("commands.sparkdlc.tablet_chat_interval.off")
                        : Text.translatable("commands.sparkdlc.tablet_chat_interval.success", secondsLabel(ticks)),
                true);
        return ticks;
    }

    /** Ticks as seconds without trailing zeros: 20 → "1", 30 → "1.5", 1 → "0.05". / tick 转为不带多余零的秒数。 */
    private static String secondsLabel(int ticks) {
        return BigDecimal.valueOf(ticks).divide(BigDecimal.valueOf(20)).stripTrailingZeros().toPlainString();
    }

    /**
     * 注册用于测试 Wathe 存活状态的两个管理员命令。
     *
     * <p>这里使用在线玩家参数，而不是直接调用真正的 killPlayer：调试命令只修改
     * deadPlayers，不生成尸体、不清空背包、不发放击杀奖励，也不触发死亡事件。</p>
     */
    private static void registerPlayerStateCommand(
            LiteralCommandNode<ServerCommandSource> sparkdlc,
            String literal,
            boolean alive
    ) {
        sparkdlc.addChild(CommandManager.literal(literal)
                .requires(source -> source.hasPermissionLevel(DEFAULT_COMMAND_LEVEL))
                .then(CommandManager.argument("player", EntityArgumentType.player())
                        .executes(context -> setPlayerState(
                                context.getSource(),
                                EntityArgumentType.getPlayer(context, "player"),
                                alive
                        ))).build());
    }

    /**
     * 修改指定玩家的 Wathe 逻辑存活状态。
     *
     * <p>命令允许在对局未开始时执行，方便提前准备测试数据；此时会额外提示“当前不在对局”，
     * 因为 isPlayerPlayingAndAlive 仍然会被 isRunning 条件判定为 false。玩家必须已经拥有 Wathe
     * 职业，否则修改 deadPlayers 没有任何实际效果，也会造成调试误判。</p>
     */
    private static int setPlayerState(
            ServerCommandSource source,
            ServerPlayerEntity target,
            boolean alive
    ) {
        GameWorldComponent game = GameWorldComponent.KEY.get(target.getWorld());
        UUID uuid = target.getUuid();

        if (!game.hasAnyRole(uuid)) {
            source.sendError(Text.translatable("commands.sparkdlc.player_state.no_role", target.getName()));
            return 0;
        }

        HashSet<UUID> deadPlayers = ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers();
        boolean currentlyAlive = !deadPlayers.contains(uuid);

        if (currentlyAlive == alive) {
            if (alive && SET_ALIVE_CHANGES_TO_ADVENTURE) {
                // 即使目标原本已经是逻辑存活状态，开启开关后执行命令仍会统一切换为冒险模式。
                target.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
            }
            source.sendFeedback(
                    () -> Text.translatable(
                            alive
                                    ? "commands.sparkdlc.player_state.already_alive"
                                    : "commands.sparkdlc.player_state.already_dead",
                            target.getName()
                    ),
                    false
            );
        } else if (alive) {
            // 只移除 Wathe 的死亡 UUID。这里不恢复背包、尸体或死亡时的其他状态。
            deadPlayers.remove(uuid);
            game.sync();

            if (SET_ALIVE_CHANGES_TO_ADVENTURE) {
                // 可选调试行为：开启常量后，逻辑复活时一并切换到冒险模式。
                target.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
            }

            source.sendFeedback(
                    () -> Text.translatable("commands.sparkdlc.player_alive.success", target.getName()),
                    true
            );
        } else {
            // 只加入 Wathe 的死亡 UUID，不调用真正的 killPlayer，避免产生死亡副作用。
            game.markPlayerDead(uuid);
            game.sync();
            source.sendFeedback(
                    () -> Text.translatable("commands.sparkdlc.player_dead.success", target.getName()),
                    true
            );
        }

        if (!alive) {
            // 准心词条显示使用死亡快照；该调用只记录词条，不触发真实死亡流程。
            // 即使目标已经是非存活状态，重复执行命令也会补写快照，方便修复旧状态或重新同步。
            SparkTraitsApi.snapshotDeathTraitsForDebug(target);
        }

        // 通知词条功能重新同步词条可见性。
        SparkTraitsApi.syncTraitVisibility(target);

        if (!game.isRunning()) {
            source.sendFeedback(
                    () -> Text.translatable("commands.sparkdlc.player_state.game_not_running"),
                    false
            );
        }

        return 1;
    }
}
