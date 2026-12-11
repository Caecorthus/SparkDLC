package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionRules;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapPoints;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightRules;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightService;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightSettingsComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * {@code /sparkdlc teamFight} (administrators; owner 2026-12-05): the set-up of the team fight mode
 * ({@code gamemode.teamfight}) and of the demolition mode built on it ({@code gamemode.demolition}). Team spawn
 * points, the team limit, the zone centre and the attacking team belong to the map the command is run in (a Wathe
 * map is a dimension); the part maxima and the armor sets are server-wide.
 * <ul>
 *     <li>no argument: what is set up here.</li>
 *     <li>{@code healthSet <body_part> <HP>}: the Operator's maximum of one part, from the next round on.</li>
 *     <li>{@code spawnPoint [x] [y] [z]}: adds the spawn point of the next team, any coordinate left out taken
 *     from where the administrator stands, facing as they face; {@code spawnPoint list | remove <team> | clear}.
 *     The point is stored where it is during a round: given in the reset template or the ready area it is moved
 *     into the play area, given outside all three it is refused ({@code TeamFightMapPoints}).</li>
 *     <li>{@code teams <num>}: the most teams a round here has; not more than this map's team spawn points.</li>
 *     <li>{@code armorSet}: opens the armor set editor.</li>
 *     <li>{@code zoneCenter [<x> <z>] | clear}: where the closing zone ends; the middle of the play area when
 *     cleared.</li>
 *     <li>{@code attackers <team>}: which of the two teams attacks in a demolition round here (owner 2026-12-06:
 *     chosen by the administrator, not drawn); team 1 when never set.</li>
 * </ul>
 * {@code /sparkdlc teamFight}（管理员；所有者 2026-12-05）：团队战模式（{@code gamemode.teamfight}）及建立在其上的爆破模式
 * （{@code gamemode.demolition}）的设置。团队出生点、队伍上限、缩圈圆心与进攻队伍属于执行命令时所在的地图（一张 Wathe 地图就是
 * 一个维度）；部位上限与护甲套全服通用。
 * <ul>
 *     <li>无参数：显示此处的设置。</li>
 *     <li>{@code healthSet <body_part> <HP>}：干员某一部位的上限，自下一局起生效。</li>
 *     <li>{@code spawnPoint [x] [y] [z]}：添加下一支队伍的出生点，省略的坐标取管理员所站位置，朝向取其朝向；
 *     {@code spawnPoint list | remove <team> | clear}。出生点按对局时的位置保存：在重置模板或准备区域中给出的点会被换算进
 *     游玩区域，三者之外的点被拒绝（{@code TeamFightMapPoints}）。</li>
 *     <li>{@code teams <num>}：此地图一局最多的队伍数；不能超过此地图的团队出生点数量。</li>
 *     <li>{@code armorSet}：打开护甲套编辑界面。</li>
 *     <li>{@code zoneCenter [<x> <z>] | clear}：缩圈最终收拢的位置；清除后取游玩区域中心。</li>
 *     <li>{@code attackers <team>}：此地图爆破对局中两支队伍里由哪一支进攻（所有者 2026-12-06：由管理员选定，而非随机）；
 *     从未设定时为第 1 队。</li>
 * </ul>
 */
public final class TeamFightCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.teamfight.";

    private static final DynamicCommandExceptionType UNKNOWN_PART = new DynamicCommandExceptionType(
            part -> Text.translatableWithFallback(KEY_PREFIX + "unknown_part", "Unknown body part: %s", part));
    private static final Dynamic2CommandExceptionType TOO_MANY_TEAMS = new Dynamic2CommandExceptionType(
            (teams, points) -> Text.translatableWithFallback(KEY_PREFIX + "teams.too_many",
                    "This map has %2$s team spawn points, so it cannot have %1$s teams", teams, points));
    private static final DynamicCommandExceptionType SPAWN_POINTS_FULL = new DynamicCommandExceptionType(
            max -> Text.translatableWithFallback(KEY_PREFIX + "spawn.full",
                    "This map already has %s team spawn points", max));
    private static final DynamicCommandExceptionType NO_SUCH_SPAWN_POINT = new DynamicCommandExceptionType(
            team -> Text.translatableWithFallback(KEY_PREFIX + "spawn.missing",
                    "Team %s has no spawn point on this map", team));
    private static final DynamicCommandExceptionType OUTSIDE_PLAY_AREA = new DynamicCommandExceptionType(
            point -> Text.translatableWithFallback(KEY_PREFIX + "outside",
                    "%s is not in this map's play area, reset template or ready area, so it would be outside the "
                            + "round; stand where the point should be, or name coordinates inside one of them", point));
    private static final SimpleCommandExceptionType NO_ZONE_CENTER = new SimpleCommandExceptionType(
            Text.translatableWithFallback(KEY_PREFIX + "zone.none", "This map has no zone centre set"));

    private TeamFightCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("teamFight")
                .requires(SparkDlcPermissions.admin())
                .executes(context -> info(context.getSource()))
                .then(CommandManager.literal("healthSet")
                        .then(CommandManager.argument("body_part", StringArgumentType.word())
                                .suggests(TeamFightCommand::suggestParts)
                                .then(CommandManager.argument("HP",
                                                IntegerArgumentType.integer(1, BodyHealthRules.MAX_BASE))
                                        .executes(TeamFightCommand::healthSet))))
                .then(CommandManager.literal("spawnPoint")
                        .executes(context -> addSpawnPoint(context, 0))
                        .then(CommandManager.argument("x", DoubleArgumentType.doubleArg())
                                .executes(context -> addSpawnPoint(context, 1))
                                .then(CommandManager.argument("y", DoubleArgumentType.doubleArg())
                                        .executes(context -> addSpawnPoint(context, 2))
                                        .then(CommandManager.argument("z", DoubleArgumentType.doubleArg())
                                                .executes(context -> addSpawnPoint(context, 3)))))
                        .then(CommandManager.literal("list")
                                .executes(context -> listSpawnPoints(context.getSource())))
                        .then(CommandManager.literal("remove")
                                .then(CommandManager.argument("team", IntegerArgumentType.integer(1))
                                        .executes(TeamFightCommand::removeSpawnPoint)))
                        .then(CommandManager.literal("clear")
                                .executes(context -> clearSpawnPoints(context.getSource()))))
                .then(CommandManager.literal("teams")
                        .then(CommandManager.argument("num", IntegerArgumentType.integer(TeamFightRules.MIN_TEAMS))
                                .executes(TeamFightCommand::setTeams)))
                .then(CommandManager.literal("armorSet")
                        .executes(context -> {
                            TeamFightService.openArmorSets(context.getSource().getPlayerOrThrow());
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(CommandManager.literal("zoneCenter")
                        .executes(context -> setZoneCenter(context, false))
                        .then(CommandManager.argument("x", DoubleArgumentType.doubleArg())
                                .then(CommandManager.argument("z", DoubleArgumentType.doubleArg())
                                        .executes(context -> setZoneCenter(context, true))))
                        .then(CommandManager.literal("clear")
                                .executes(context -> clearZoneCenter(context.getSource()))))
                .then(CommandManager.literal("attackers")
                        .then(CommandManager.argument("team",
                                        IntegerArgumentType.integer(1, DemolitionRules.TEAMS))
                                .executes(TeamFightCommand::setAttackers))).build());
    }

    private static int info(ServerCommandSource source) {
        TeamFightMapComponent map = map(source);
        TeamFightSettingsComponent settings = TeamFightSettingsComponent.get(source.getServer());
        int points = map.spawnPoints().size();
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.map",
                "Team fight on this map: %s team spawn points, at most %s teams",
                points, TeamFightRules.teamCount(map.teams(), points, Integer.MAX_VALUE)), false);
        TeamFightMapComponent.ZoneCenter center = map.zoneCenter();
        if (center == null) {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.zone.default",
                    "Zone centre: the middle of the play area"), false);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.zone",
                    "Zone centre: %s, %s", number(center.x()), number(center.z())), false);
        }
        StringBuilder parts = new StringBuilder();
        for (BodyPart part : BodyPart.values()) {
            if (!parts.isEmpty()) {
                parts.append(", ");
            }
            parts.append(part.id()).append(' ').append(settings.partMax(part));
        }
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.health",
                "Operator health: %s", parts.toString()), false);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.armor",
                "Armor sets: %s", settings.armorSets().size()), false);
        int attackers = DemolitionRules.attackers(map.attackers());
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.attackers",
                "Demolition on this map: team %s attacks, team %s defends",
                attackers, DemolitionRules.defenders(attackers)), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int healthSet(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        String raw = StringArgumentType.getString(context, "body_part");
        BodyPart part = BodyPart.byId(raw);
        if (part == null) {
            throw UNKNOWN_PART.create(raw);
        }
        int value = IntegerArgumentType.getInteger(context, "HP");
        TeamFightSettingsComponent.get(context.getSource().getServer()).setPartMax(part, value);
        context.getSource().sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "health.set",
                "The Operator's %s maximum is now %s (from the next round on)", part.id(), value), true);
        return value;
    }

    // given: how many of x, y, z were typed; the rest is where the source stands. / given：输入了 x、y、z 中的前几个；其余取命令源所在位置。
    private static int addSpawnPoint(CommandContext<ServerCommandSource> context, int given)
            throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        Vec3d at = source.getPosition();
        double x = given >= 1 ? DoubleArgumentType.getDouble(context, "x") : at.x;
        double y = given >= 2 ? DoubleArgumentType.getDouble(context, "y") : at.y;
        double z = given >= 3 ? DoubleArgumentType.getDouble(context, "z") : at.z;
        // Stored in play-area coordinates: a point given in the reset template or the ready area is moved to where
        // it is during a round, and one that is in none of them is refused (TeamFightMapPoints).
        // 以游玩区域坐标保存：在重置模板或准备区域中给出的点被换算到对局时的位置，不在任何区域内的点被拒绝。
        TeamFightMapPoints.Resolved resolved = TeamFightMapPoints.resolve(source.getWorld(), new Vec3d(x, y, z),
                false);
        if (resolved == null) {
            throw OUTSIDE_PLAY_AREA.create(number(x) + ", " + number(y) + ", " + number(z));
        }
        Vec3d point = resolved.point();
        // Vec2f rotation of a command source: x is the pitch, y the yaw. / 命令源的 Vec2f 朝向：x 为俯仰，y 为偏航。
        int team = map(source).addSpawnPoint(new TeamFightMapComponent.SpawnPoint(point.x, point.y, point.z,
                source.getRotation().y, source.getRotation().x));
        if (team == 0) {
            throw SPAWN_POINTS_FULL.create(TeamFightMapComponent.MAX_SPAWN_POINTS);
        }
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "spawn.added" + suffix(resolved.origin()),
                "Team %s spawns at %s, %s, %s on this map" + fallbackSuffix(resolved.origin()),
                team, number(point.x), number(point.y), number(point.z)), true);
        return team;
    }

    private static int listSpawnPoints(ServerCommandSource source) {
        List<TeamFightMapComponent.SpawnPoint> points = map(source).spawnPoints();
        if (points.isEmpty()) {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.none",
                    "This map has no team spawn points; teams start where Wathe puts them"), false);
            return 0;
        }
        for (int index = 0; index < points.size(); index++) {
            TeamFightMapComponent.SpawnPoint point = points.get(index);
            int team = index + 1;
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.entry",
                    "Team %s: %s, %s, %s", team, number(point.x()), number(point.y()), number(point.z())), false);
        }
        return points.size();
    }

    private static int removeSpawnPoint(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        int team = IntegerArgumentType.getInteger(context, "team");
        TeamFightMapComponent map = map(source);
        if (!map.removeSpawnPoint(team)) {
            throw NO_SUCH_SPAWN_POINT.create(team);
        }
        int left = map.spawnPoints().size();
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.removed",
                "Removed the spawn point of team %s; the teams after it moved up (%s left)", team, left), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int clearSpawnPoints(ServerCommandSource source) {
        int removed = map(source).spawnPoints().size();
        map(source).clearSpawnPoints();
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.cleared",
                "Removed %s team spawn points from this map", removed), true);
        return removed;
    }

    private static int setTeams(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        int teams = IntegerArgumentType.getInteger(context, "num");
        TeamFightMapComponent map = map(source);
        int points = map.spawnPoints().size();
        if (teams > points) {
            throw TOO_MANY_TEAMS.create(teams, points);
        }
        map.setTeams(teams);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "teams.set",
                "A team fight on this map has at most %s teams", teams), true);
        return teams;
    }

    private static int setZoneCenter(CommandContext<ServerCommandSource> context, boolean given)
            throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        double x = given ? DoubleArgumentType.getDouble(context, "x") : source.getPosition().x;
        double z = given ? DoubleArgumentType.getDouble(context, "z") : source.getPosition().z;
        // Play-area coordinates, like a spawn point; only x and z count. / 与出生点一样使用游玩区域坐标；只看 x 与 z。
        TeamFightMapPoints.Resolved resolved = TeamFightMapPoints.resolve(source.getWorld(),
                new Vec3d(x, source.getPosition().y, z), true);
        if (resolved == null) {
            throw OUTSIDE_PLAY_AREA.create(number(x) + ", " + number(z));
        }
        Vec3d point = resolved.point();
        map(source).setZoneCenter(new TeamFightMapComponent.ZoneCenter(point.x, point.z));
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "zone.set" + suffix(resolved.origin()),
                "The zone of this map closes on %s, %s" + fallbackSuffix(resolved.origin()),
                number(point.x), number(point.z)), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int setAttackers(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        int team = IntegerArgumentType.getInteger(context, "team");
        map(source).setAttackers(team);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "attackers.set",
                "In a demolition round on this map team %s attacks and team %s defends (from the next round on)",
                team, DemolitionRules.defenders(team)), true);
        return team;
    }

    // The lang key suffix and English tail that say a point was moved into the play area.
    // 说明某个点已被换算进游玩区域的语言键后缀与英文尾句。
    private static String suffix(TeamFightMapPoints.Origin origin) {
        return switch (origin) {
            case PLAY_AREA -> "";
            case TEMPLATE -> ".from_template";
            case READY_AREA -> ".from_ready";
        };
    }

    private static String fallbackSuffix(TeamFightMapPoints.Origin origin) {
        return switch (origin) {
            case PLAY_AREA -> "";
            case TEMPLATE -> " (given in the reset template, moved to the play area)";
            case READY_AREA -> " (given in the ready area, moved to the play area)";
        };
    }

    private static int clearZoneCenter(ServerCommandSource source) throws CommandSyntaxException {
        TeamFightMapComponent map = map(source);
        if (map.zoneCenter() == null) {
            throw NO_ZONE_CENTER.create();
        }
        map.setZoneCenter(null);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "zone.cleared",
                "The zone of this map closes on the middle of the play area again"), true);
        return Command.SINGLE_SUCCESS;
    }

    private static TeamFightMapComponent map(ServerCommandSource source) {
        return TeamFightMapComponent.KEY.get(source.getWorld());
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static CompletableFuture<Suggestions> suggestParts(CommandContext<ServerCommandSource> context,
                                                               SuggestionsBuilder builder) {
        for (BodyPart part : BodyPart.values()) {
            if (part.id().startsWith(builder.getRemainingLowerCase())) {
                builder.suggest(part.id());
            }
        }
        return builder.buildFuture();
    }
}
