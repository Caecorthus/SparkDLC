package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionMapComponent;
import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionRules;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import java.util.List;

/**
 * {@code /sparkdlc demolition} (administrators; owner 2026-12-13: the demolition mode's commands are apart from the
 * team fight's): the set-up of the demolition mode ({@code gamemode.demolition}) on the map the command is run in (a
 * Wathe map is a dimension). Nothing here touches the team fight's set-up of the same map, and the subcommands of
 * {@code /sparkdlc teamFight} touch nothing here. The Operator's part maxima and the armor sets are not a mode's:
 * they stay {@code /sparkdlc teamFight healthSet} and {@code armorSet}.
 * <ul>
 *     <li>no argument: what is set up here.</li>
 *     <li>{@code spawnPoint [x] [y] [z]}: adds the spawn point of the next of the mode's two teams, any coordinate
 *     left out taken from where the administrator stands, facing as they face;
 *     {@code spawnPoint list | remove <team> | clear}. Stored where it is during a round, exactly as the team
 *     fight's ({@link MapPointArguments#spawnPoint}). The teams use them once both have one; until then they start
 *     where Wathe puts them.</li>
 *     <li>{@code attackers <team>}: which of the two teams attacks first in a match here (owner 2026-12-06: chosen
 *     by the administrator, not drawn); team 1 when never set.</li>
 * </ul>
 * A map set up before the split keeps what it had: the spawn points of the team fight's teams 1 and 2 and the
 * attacking team became this mode's own ({@link DemolitionMapComponent#of}).
 * <p>
 * Every branch that changes the set-up ({@code spawnPoint} and its {@code remove} / {@code clear},
 * {@code attackers}) is a {@link MapSetupEdit}: run in the map editor's editing copy it is an edit of the map and is
 * refused while the copy is being reset.
 * <p>
 * {@code /sparkdlc demolition}（管理员；所有者 2026-12-13：爆破模式的指令与团队战的分开）：在执行命令时所在的地图上（一张 Wathe
 * 地图就是一个维度）设置爆破模式（{@code gamemode.demolition}）。这里的任何操作都不影响同一张地图的团队战设置，
 * {@code /sparkdlc teamFight} 的各条子命令也不影响这里。干员的部位上限与护甲套不属于某个模式：它们仍是
 * {@code /sparkdlc teamFight healthSet} 与 {@code armorSet}。
 * <ul>
 *     <li>无参数：显示此处的设置。</li>
 *     <li>{@code spawnPoint [x] [y] [z]}：为本模式两支队伍中的下一支添加出生点，省略的坐标取管理员所站位置，朝向取其朝向；
 *     {@code spawnPoint list | remove <team> | clear}。与团队战的出生点一样按对局时的位置保存
 *     （{@link MapPointArguments#spawnPoint}）。两支队伍都有出生点之后才会使用它们；在此之前队伍在 Wathe 安排的位置开局。</li>
 *     <li>{@code attackers <team>}：此地图一场比赛中两支队伍里由哪一支先进攻（所有者 2026-12-06：由管理员选定，而非随机）；
 *     从未设定时为第 1 队。</li>
 * </ul>
 * 拆分之前设置好的地图保留原有内容：团队战第 1、2 队的出生点与进攻队伍已成为本模式自己的设置
 * （{@link DemolitionMapComponent#of}）。
 * <p>
 * 改动设置的每个分支（{@code spawnPoint} 及其 {@code remove} / {@code clear}、{@code attackers}）都是 {@link MapSetupEdit}：
 * 在地图编辑器的编辑副本里执行时算作对地图的一次编辑，副本重置期间会被拒绝。
 */
public final class DemolitionCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.demolition.";

    private static final SimpleCommandExceptionType SPAWN_POINTS_FULL = new SimpleCommandExceptionType(
            Text.translatableWithFallback(KEY_PREFIX + "spawn.full",
                    "Both teams already have a demolition spawn point on this map; remove one first"));
    private static final DynamicCommandExceptionType NO_SUCH_SPAWN_POINT = new DynamicCommandExceptionType(
            team -> Text.translatableWithFallback(KEY_PREFIX + "spawn.missing",
                    "Team %s has no demolition spawn point on this map", team));

    private DemolitionCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("demolition")
                .requires(SparkDlcPermissions.admin())
                .executes(context -> info(context.getSource()))
                .then(CommandManager.literal("spawnPoint")
                        .executes(MapSetupEdit.of(context -> addSpawnPoint(context, 0)))
                        .then(CommandManager.argument("x", DoubleArgumentType.doubleArg())
                                .executes(MapSetupEdit.of(context -> addSpawnPoint(context, 1)))
                                .then(CommandManager.argument("y", DoubleArgumentType.doubleArg())
                                        .executes(MapSetupEdit.of(context -> addSpawnPoint(context, 2)))
                                        .then(CommandManager.argument("z", DoubleArgumentType.doubleArg())
                                                .executes(MapSetupEdit.of(context -> addSpawnPoint(context, 3))))))
                        .then(CommandManager.literal("list")
                                .executes(context -> listSpawnPoints(context.getSource())))
                        .then(CommandManager.literal("remove")
                                .then(CommandManager.argument("team",
                                                IntegerArgumentType.integer(1, DemolitionRules.TEAMS))
                                        .executes(MapSetupEdit.of(DemolitionCommand::removeSpawnPoint))))
                        .then(CommandManager.literal("clear")
                                .executes(MapSetupEdit.of(context -> clearSpawnPoints(context.getSource())))))
                .then(CommandManager.literal("attackers")
                        .then(CommandManager.argument("team",
                                        IntegerArgumentType.integer(1, DemolitionRules.TEAMS))
                                .executes(MapSetupEdit.of(DemolitionCommand::setAttackers)))).build());
    }

    private static int info(ServerCommandSource source) {
        DemolitionMapComponent map = map(source);
        int attackers = DemolitionRules.attackers(map.attackers());
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.sides",
                "Demolition on this map: team %s attacks first, team %s defends",
                attackers, DemolitionRules.defenders(attackers)), false);
        listSpawnPoints(source);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.operator",
                "Operator health and armor sets are set with /sparkdlc teamFight healthSet and armorSet"), false);
        return Command.SINGLE_SUCCESS;
    }

    // given: how many of x, y, z were typed; the rest is where the source stands. / given：输入了 x、y、z 中的前几个；其余取命令源所在位置。
    private static int addSpawnPoint(CommandContext<ServerCommandSource> context, int given)
            throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        DemolitionMapComponent map = map(source);
        // Refused before the point is looked at: with both points set there is nothing to add wherever it is.
        // 在检查点之前就拒绝：两个出生点都已设置时，无论点在哪里都无可添加。
        if (map.spawnPoints().size() >= DemolitionRules.TEAMS) {
            throw SPAWN_POINTS_FULL.create();
        }
        MapPointArguments.Resolved resolved = MapPointArguments.spawnPoint(context, given);
        TeamFightMapComponent.SpawnPoint point = resolved.point();
        int team = map.addSpawnPoint(point);
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "spawn.added" + MapPointArguments.suffix(resolved.origin()),
                "Team %s's demolition spawn point on this map is %s, %s, %s"
                        + MapPointArguments.fallbackSuffix(resolved.origin()),
                team, MapPointArguments.number(point.x()), MapPointArguments.number(point.y()),
                MapPointArguments.number(point.z())), true);
        // One point alone is not played on yet. / 只有一个出生点时还不会使用它。
        if (map.spawnPoints().size() < DemolitionRules.TEAMS) {
            source.sendFeedback(DemolitionCommand::incomplete, false);
        }
        return team;
    }

    private static int listSpawnPoints(ServerCommandSource source) {
        List<TeamFightMapComponent.SpawnPoint> points = map(source).spawnPoints();
        if (points.isEmpty()) {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.none",
                    "This map has no demolition spawn points; the teams start where Wathe puts them"), false);
            return 0;
        }
        for (int index = 0; index < points.size(); index++) {
            TeamFightMapComponent.SpawnPoint point = points.get(index);
            int team = index + 1;
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.entry",
                    "Team %s: %s, %s, %s", team, MapPointArguments.number(point.x()),
                    MapPointArguments.number(point.y()), MapPointArguments.number(point.z())), false);
        }
        if (points.size() < DemolitionRules.TEAMS) {
            source.sendFeedback(DemolitionCommand::incomplete, false);
        }
        return points.size();
    }

    private static Text incomplete() {
        return Text.translatableWithFallback(KEY_PREFIX + "spawn.incomplete",
                "Only one team has a spawn point; until the other has one too, both start where Wathe puts them");
    }

    private static int removeSpawnPoint(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        int team = IntegerArgumentType.getInteger(context, "team");
        DemolitionMapComponent map = map(source);
        if (!map.removeSpawnPoint(team)) {
            throw NO_SUCH_SPAWN_POINT.create(team);
        }
        int left = map.spawnPoints().size();
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.removed",
                "Removed the demolition spawn point of team %s (%s left)", team, left), true);
        // Only team 1's point has one after it. / 只有第 1 队的出生点后面还有别的出生点。
        if (team <= left) {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.moved_up",
                    "The spawn point that was team %s's is now team %s's", team + 1, team), true);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int clearSpawnPoints(ServerCommandSource source) {
        DemolitionMapComponent map = map(source);
        int removed = map.spawnPoints().size();
        map.clearSpawnPoints();
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.cleared",
                "Removed %s demolition spawn points from this map", removed), true);
        return removed;
    }

    private static int setAttackers(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        int team = IntegerArgumentType.getInteger(context, "team");
        map(source).setAttackers(team);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "attackers.set",
                "In a demolition match on this map team %s attacks first and team %s defends (from the next match "
                        + "on)", team, DemolitionRules.defenders(team)), true);
        return team;
    }

    private static DemolitionMapComponent map(ServerCommandSource source) {
        return DemolitionMapComponent.of(source.getWorld());
    }
}
