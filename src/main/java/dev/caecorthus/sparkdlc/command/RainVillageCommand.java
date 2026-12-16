package dev.caecorthus.sparkdlc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageMapComponent;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRules;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageService;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageSide;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import java.util.List;

/**
 * {@code /sparkdlc rainVillage} (administrators; owner 2026-12-13): the set-up of the Rain-Prayer Village mode
 * ({@code gamemode.rainvillage}) on the map the command is run in (a Wathe map is a dimension).
 * <ul>
 *     <li>no argument: what is set up here.</li>
 *     <li>{@code souls <count>}: how many Vengeful Souls a round here has, from the next round on; a round with too
 *     few players for it keeps at least one Operator ({@link RainVillageRules#soulCount}).</li>
 *     <li>{@code souls auto}: back to the default, the Sack Ghost alone.</li>
 *     <li>{@code spawnPoint <operators|souls> [x y z]}: adds a place of that side, where the administrator stands
 *     unless the position is given; {@code list}, {@code remove <number>} and {@code clear} under the same word. The
 *     Operators' are where they begin the round, the souls' are their lair, where they begin, return to when the
 *     underworld opens and come back to life. Without points a side stays where it is.</li>
 *     <li>{@code escape}: the Operators have escaped, so the round running here (from the lobby: the running match)
 *     ends as their win. For an administrator or a command block, until the mode has objectives of its own.</li>
 * </ul>
 * Every branch that changes the set-up is a {@link MapSetupEdit}: run in
 * the map editor's editing copy they are an edit of the map (the copy counts as changed, and they are refused while
 * the copy is frozen for a reset), as the set-up commands of the team fight and the demolition mode are.
 * Until 2026-12-15 {@code spawnPoint} took the world first ({@code spawnPoint surface operators}); those spellings are
 * kept as the same commands by the legacy layer ({@code legacy.LegacyCommandAliases}).
 * <p>
 * {@code /sparkdlc rainVillage}（管理员；所有者 2026-12-13）：祈雨村模式（{@code gamemode.rainvillage}）在执行命令时所在地图上的
 * 设置（一张 Wathe 地图就是一个维度）。
 * <ul>
 *     <li>无参数：显示此处的设置。</li>
 *     <li>{@code souls <count>}：此地图一局有多少名怨魂，自下一局起生效；玩家不足时对局至少保留一名干员
 *     （{@link RainVillageRules#soulCount}）。</li>
 *     <li>{@code souls auto}：恢复默认，只有布袋鬼一名怨魂。</li>
 *     <li>{@code spawnPoint <operators|souls> [x y z]}：添加该阵营的一个位置，未给出坐标时取管理员所站之处；同一个词之后还有
 *     {@code list}、{@code remove <number>} 与 {@code clear}。干员的是开局位置；怨魂的是巢穴，怨魂在那里开局、在里世界开启时
 *     返回、死后归来。没有位置的阵营留在原地。</li>
 *     <li>{@code escape}：干员已逃离，在此处进行的对局（在大厅执行时为正在进行的比赛）以干员获胜结束。供管理员或命令方块使用，直到
 *     本模式有自己的目标为止。</li>
 * </ul>
 * 每个改动设置的分支都是 {@link MapSetupEdit}：在地图编辑器的编辑副本里执行时，
 * 它是对地图的一次编辑（副本记为已改动，副本为重置而冻结时拒绝执行），与团队战和爆破模式的设置指令一致。
 * 2026-12-15 之前，{@code spawnPoint} 之后先写世界（{@code spawnPoint surface operators}）；兼容层把这些写法保留为同一条命令
 * （{@code legacy.LegacyCommandAliases}）。
 */
public final class RainVillageCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.rain_village.";

    private static final SimpleCommandExceptionType SPAWN_POINTS_FULL = new SimpleCommandExceptionType(
            Text.translatableWithFallback(KEY_PREFIX + "spawn.full",
                    "This list already has %s spawn points; remove one first", RainVillageRules.MAX_SPAWN_POINTS));
    private static final DynamicCommandExceptionType NO_SUCH_SPAWN_POINT = new DynamicCommandExceptionType(
            number -> Text.translatableWithFallback(KEY_PREFIX + "spawn.missing",
                    "There is no spawn point %s in this list", number));
    private static final SimpleCommandExceptionType NO_ROUND = new SimpleCommandExceptionType(
            Text.translatableWithFallback(KEY_PREFIX + "escape.no_round",
                    "No Rain-Prayer Village round is running here"));

    private RainVillageCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("rainVillage")
                .requires(SparkDlcPermissions.admin())
                .executes(context -> info(context.getSource()))
                .then(CommandManager.literal("souls")
                        .then(CommandManager.argument("count", IntegerArgumentType.integer(1))
                                .executes(MapSetupEdit.of(RainVillageCommand::setSouls)))
                        .then(CommandManager.literal("auto")
                                .executes(MapSetupEdit.of(context -> clearSouls(context.getSource())))))
                .then(spawnPoints())
                .then(CommandManager.literal("escape")
                        .executes(context -> escape(context.getSource()))).build());
    }

    private static LiteralArgumentBuilder<ServerCommandSource> spawnPoints() {
        return CommandManager.literal("spawnPoint")
                .then(spawnPoints("operators", RainVillageSide.OPERATORS))
                .then(spawnPoints("souls", RainVillageSide.VENGEFUL_SOULS));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> spawnPoints(String name, RainVillageSide side) {
        return CommandManager.literal(name)
                .executes(MapSetupEdit.of(context -> addSpawnPoint(context, side, 0)))
                .then(CommandManager.argument("x", DoubleArgumentType.doubleArg())
                        .then(CommandManager.argument("y", DoubleArgumentType.doubleArg())
                                .then(CommandManager.argument("z", DoubleArgumentType.doubleArg())
                                        .executes(MapSetupEdit.of(context -> addSpawnPoint(context, side, 3))))))
                .then(CommandManager.literal("list")
                        .executes(context -> listSpawnPoints(context.getSource(), side)))
                .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("number",
                                        IntegerArgumentType.integer(1, RainVillageRules.MAX_SPAWN_POINTS))
                                .executes(MapSetupEdit.of(context -> removeSpawnPoint(context, side)))))
                .then(CommandManager.literal("clear")
                        .executes(MapSetupEdit.of(context -> clearSpawnPoints(context.getSource(), side))));
    }

    private static int info(ServerCommandSource source) {
        int souls = map(source).souls();
        if (souls == RainVillageRules.AUTO_SOULS) {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.souls.auto",
                    "Rain-Prayer Village on this map: the Sack Ghost alone against the Operators"), false);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "info.souls",
                    "Rain-Prayer Village on this map: %s Vengeful Souls a round (at least one Operator is kept)",
                    souls), false);
        }
        for (RainVillageSide side : RainVillageSide.values()) {
            source.sendFeedback(() -> spawnCount(source, side), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int setSouls(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        int count = IntegerArgumentType.getInteger(context, "count");
        map(source).setSouls(count);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "souls.set",
                "A Rain-Prayer Village round on this map has %s Vengeful Souls (from the next round on)", count),
                true);
        return count;
    }

    private static int clearSouls(ServerCommandSource source) {
        map(source).setSouls(RainVillageRules.AUTO_SOULS);
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "souls.auto",
                "A Rain-Prayer Village round on this map starts with the Sack Ghost alone again"), true);
        return Command.SINGLE_SUCCESS;
    }

    // given: 0 is where the source stands, 3 the typed position. / given：0 为命令源所在位置，3 为输入的坐标。
    private static int addSpawnPoint(CommandContext<ServerCommandSource> context, RainVillageSide side, int given)
            throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        MapPointArguments.Resolved resolved = MapPointArguments.spawnPoint(context, given);
        TeamFightMapComponent.SpawnPoint point = resolved.point();
        int number = map(source).addSpawnPoint(side, point);
        if (number == 0) {
            throw SPAWN_POINTS_FULL.create();
        }
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.added",
                "%s: spawn point %s is %s, %s, %s", RainVillageService.sideName(side), number,
                MapPointArguments.number(point.x()), MapPointArguments.number(point.y()),
                MapPointArguments.number(point.z())), true);
        return number;
    }

    private static int listSpawnPoints(ServerCommandSource source, RainVillageSide side) {
        List<TeamFightMapComponent.SpawnPoint> points = map(source).spawnPoints(side);
        source.sendFeedback(() -> spawnCount(source, side), false);
        for (int index = 0; index < points.size(); index++) {
            TeamFightMapComponent.SpawnPoint point = points.get(index);
            int number = index + 1;
            source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "spawn.entry", "%s: %s, %s, %s",
                    number, MapPointArguments.number(point.x()), MapPointArguments.number(point.y()),
                    MapPointArguments.number(point.z())), false);
        }
        return points.size();
    }

    private static int removeSpawnPoint(CommandContext<ServerCommandSource> context, RainVillageSide side)
            throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        int number = IntegerArgumentType.getInteger(context, "number");
        if (!map(source).removeSpawnPoint(side, number)) {
            throw NO_SUCH_SPAWN_POINT.create(number);
        }
        source.sendFeedback(() -> spawnCount(source, side), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int clearSpawnPoints(ServerCommandSource source, RainVillageSide side) {
        int removed = map(source).spawnPoints(side).size();
        map(source).clearSpawnPoints(side);
        source.sendFeedback(() -> spawnCount(source, side), true);
        return removed;
    }

    private static Text spawnCount(ServerCommandSource source, RainVillageSide side) {
        return Text.translatableWithFallback(KEY_PREFIX + "spawn.count", "%s: %s spawn points",
                RainVillageService.sideName(side), map(source).spawnPoints(side).size());
    }

    private static int escape(ServerCommandSource source) throws CommandSyntaxException {
        if (!RainVillageService.escape(SlimeMaps.roundCommandWorld(source.getWorld()))) {
            throw NO_ROUND.create();
        }
        source.sendFeedback(() -> Text.translatableWithFallback(KEY_PREFIX + "escape.done",
                "The Operators have escaped; the round ends as their win"), true);
        return Command.SINGLE_SUCCESS;
    }

    private static RainVillageMapComponent map(ServerCommandSource source) {
        return RainVillageMapComponent.KEY.get(source.getWorld());
    }
}
