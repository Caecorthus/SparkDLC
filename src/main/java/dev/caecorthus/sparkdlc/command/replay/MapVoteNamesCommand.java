package dev.caecorthus.sparkdlc.command.replay;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.replay.MapVoteNamesComponent;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code /sparkdlc mapVoteNames [on|off | log [<count>]]}: who voted for which map ({@link MapVoteNamesComponent}).
 * {@code on} / {@code off} change the server-wide switch of the named map vote, that is, whether a round's replay
 * names the players who voted for the drawn map; without an argument the command shows it. A change applies from the
 * next replay made; the replay already stored for {@code /replay} keeps what it showed. {@code log} shows the latest
 * vote, or the latest {@code count}, oldest first: the date and time it ended (the server's time zone), the map drawn
 * and every ballot by map. The log is kept whatever the switch says, because a vote is always named to administrators
 * (owner 2026-12-15). Administrator tool (node {@code sparkdlc.command.admin}). Feedback uses translation keys with
 * English fallbacks so dedicated-server consoles stay readable.
 * {@code /sparkdlc mapVoteNames [on|off | log [<count>]]}：谁把票投给了哪张地图（{@link MapVoteNamesComponent}）。
 * {@code on} / {@code off} 修改实名地图投票的全服开关，即一局的回放是否点名把票投给抽中地图的玩家；不带参数时显示当前状态。
 * 改动从下一份生成的回放起生效；已为 {@code /replay} 存下的回放保持原样。{@code log} 显示最近一次投票，或最近 {@code count}
 * 次（从旧到新）：结束的日期与时间（服务器时区）、抽中的地图，以及按地图列出的每一张选票。无论开关如何日志都会保留，因为投票对
 * 管理员始终实名（所有者 2026-12-15）。属于管理工具（节点 {@code sparkdlc.command.admin}）。反馈使用带英文回退的翻译键，保证
 * 专用服务器控制台可读。
 */
public final class MapVoteNamesCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.mapvotenames.";
    private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private MapVoteNamesCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("mapVoteNames")
                .requires(SparkDlcPermissions.admin())
                .executes(context -> showStatus(context.getSource()))
                .then(CommandManager.literal("on")
                        .executes(context -> setNamed(context.getSource(), true)))
                .then(CommandManager.literal("off")
                        .executes(context -> setNamed(context.getSource(), false)))
                .then(CommandManager.literal("log")
                        .executes(context -> showLog(context.getSource(), 1))
                        .then(CommandManager.argument("count",
                                        IntegerArgumentType.integer(1, MapVoteNamesComponent.MAX_LOGGED_VOTES))
                                .executes(context -> showLog(
                                        context.getSource(),
                                        IntegerArgumentType.getInteger(context, "count")
                                ))))
                .build());
    }

    private static int showStatus(ServerCommandSource source) {
        if (state(source).isNamed()) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.enabled",
                    "Named map vote is on: the replay names who voted for the drawn map"
            ), false);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.disabled",
                    "Named map vote is off: the replay does not show who voted for the drawn map"
                            + " (administrators still see every vote with /sparkdlc mapVoteNames log)"
            ), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int setNamed(ServerCommandSource source, boolean named) {
        state(source).setNamed(named);
        if (named) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "enabled",
                    "Named map vote turned on: replays name who voted for the drawn map from the next one"
            ), true);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "disabled",
                    "Named map vote turned off: replays no longer show who voted for the drawn map from the next one"
                            + " (administrators still see every vote with /sparkdlc mapVoteNames log)"
            ), true);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int showLog(ServerCommandSource source, int count) {
        List<MapVoteNamesComponent.Vote> votes = state(source).latest(count);
        if (votes.isEmpty()) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "log.empty",
                    "No map vote has been recorded yet"
            ), false);
            return 0;
        }
        for (MapVoteNamesComponent.Vote vote : votes) {
            String time = LOG_TIME.format(Instant.ofEpochMilli(vote.endedAtMillis()).atZone(ZoneId.systemDefault()));
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "log.vote",
                    "[%s] Map vote, drew %s",
                    time, vote.drawn().toString()
            ), false);
            if (vote.ballots().isEmpty()) {
                source.sendFeedback(() -> Text.translatableWithFallback(
                        KEY_PREFIX + "log.no_ballots",
                        "  nobody voted"
                ), false);
            }
            votersByMap(vote).forEach((map, voters) -> source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "log.map",
                    "  %s: %s",
                    map.toString(), String.join(", ", voters)
            ), false));
        }
        return votes.size();
    }

    /**
     * The voters of each map that got a ballot, in the log's order; a voter whose name was unknown is shown by UUID.
     * 每张得票地图的投票者，沿用日志的顺序；名字未知的投票者以 UUID 显示。
     */
    private static Map<Identifier, List<String>> votersByMap(MapVoteNamesComponent.Vote vote) {
        Map<Identifier, List<String>> byMap = new LinkedHashMap<>();
        for (MapVoteNamesComponent.Ballot ballot : vote.ballots()) {
            byMap.computeIfAbsent(ballot.map(), map -> new ArrayList<>())
                    .add(ballot.name().isEmpty() ? ballot.voter().toString() : ballot.name());
        }
        return byMap;
    }

    private static MapVoteNamesComponent state(ServerCommandSource source) {
        return MapVoteNamesComponent.KEY.get(source.getServer().getScoreboard());
    }
}
