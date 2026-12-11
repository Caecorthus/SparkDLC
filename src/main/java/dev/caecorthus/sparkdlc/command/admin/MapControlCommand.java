package dev.caecorthus.sparkdlc.command.admin;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.mapedit.MapEditService;
import dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * {@code /sparkdlc mapControl [<map> (on|off)]}: lists the maps of Wathe's map registry with their state, or opens or
 * closes one map for the map vote (see {@link MapControl}). The state is saved with the world. It is the same switch
 * as the one in the map editor, for the sources that have no screen: the server console, RCON, command blocks and
 * functions. A change goes through the very server path the editor's maintenance packet uses
 * ({@link MapMaintenanceService#updateVoteAvailability}), so it is refused for the same reasons — turning a map on
 * validates its published template and configuration first, and the reasons are printed — and editors that are open
 * see the new state at once. Closing needs a map the registry knows; opening also takes a closed map the registry no
 * longer lists, so a stale entry can be cleared. {@code <map>} is the registry id or the dimension id of the map.
 * Feedback uses translation keys with English fallbacks so dedicated-server consoles stay readable.
 * {@code /sparkdlc mapControl [<map> (on|off)]}：列出 Wathe 地图注册表中的地图及其状态，或为地图投票开启/关闭某张地图
 * （见 {@link MapControl}）。状态随存档保存。它与地图编辑器里的开关是同一个，供没有界面的命令源使用：服务器控制台、RCON、
 * 命令方块与函数。修改走的正是编辑器维护数据包所用的服务端路径（{@link MapMaintenanceService#updateVoteAvailability}），
 * 因此会因同样的原因被拒绝——开启地图前先校验其已发布的模板与配置，并输出原因——已打开的编辑器也会立即看到新状态。
 * 关闭时地图必须在注册表中；开启时也接受注册表已不再列出的已关闭地图，以便清除残留项。{@code <map>} 可以是地图的注册 id，
 * 也可以是其维度 id。反馈使用带英文回退的翻译键，保证专用服务器控制台可读。
 */
public final class MapControlCommand {
    public static final String LITERAL = "mapControl";
    private static final String KEY_PREFIX = "commands.sparkdlc.mapcontrol.";
    /** The one reason of the maintenance path that is no validation problem. / 维护路径中唯一不属于校验问题的原因。 */
    private static final String UNKNOWN_MAP_REASON = "UNKNOWN_MAP";

    private static final DynamicCommandExceptionType UNKNOWN_MAP = new DynamicCommandExceptionType(map ->
            Text.translatableWithFallback(KEY_PREFIX + "unknown", "Unknown map: %s", String.valueOf(map)));

    private static final SuggestionProvider<ServerCommandSource> MAP_SUGGESTIONS = (context, builder) ->
            CommandSource.suggestIdentifiers(listedMaps(context.getSource().getServer()), builder);

    private MapControlCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal(LITERAL)
                .requires(SparkDlcPermissions.admin())
                .executes(context -> showStatus(context.getSource()))
                .then(CommandManager.argument("map", IdentifierArgumentType.identifier())
                        .suggests(MAP_SUGGESTIONS)
                        .then(CommandManager.literal("on")
                                .executes(context -> update(context.getSource(),
                                        IdentifierArgumentType.getIdentifier(context, "map"), true)))
                        .then(CommandManager.literal("off")
                                .executes(context -> update(context.getSource(),
                                        IdentifierArgumentType.getIdentifier(context, "map"), false)))).build());
    }

    /**
     * The registered maps by registry id, then every closed key no registered map covers (a leftover that only
     * {@code on} can clear).
     * 按注册 id 列出的已注册地图，以及不被任何已注册地图覆盖的已关闭键（只有 {@code on} 能清除的残留项）。
     */
    private static Set<Identifier> listedMaps(MinecraftServer server) {
        Set<Identifier> maps = new TreeSet<>(MapRegistry.getInstance().getMapIds());
        Set<Identifier> covered = new HashSet<>();
        for (Identifier map : maps) {
            covered.addAll(MapControl.keysCovering(map));
        }
        for (Identifier closed : MapControl.state(server).disabledMaps()) {
            if (!covered.contains(closed)) {
                maps.add(closed);
            }
        }
        return maps;
    }

    private static int showStatus(ServerCommandSource source) {
        MinecraftServer server = source.getServer();
        Set<Identifier> maps = listedMaps(server);
        if (maps.isEmpty()) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.empty", "No maps are registered"), false);
            return 0;
        }
        List<Identifier> closedMaps = new ArrayList<>();
        for (Identifier map : maps) {
            if (MapControl.isClosed(server, map)) {
                closedMaps.add(map);
            }
        }
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "status.header", "Maps (%s closed):", closedMaps.size()), false);
        for (Identifier map : maps) {
            Text name = displayName(map);
            boolean closed = closedMaps.contains(map);
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + (closed ? "status.closed" : "status.open"),
                    closed ? "  %s (%s): off" : "  %s (%s): on",
                    name, map.toString()), false);
        }
        return maps.size();
    }

    private static int update(ServerCommandSource source, Identifier map, boolean open) throws CommandSyntaxException {
        MinecraftServer server = source.getServer();
        boolean wasClosed = MapControl.isClosed(server, map);
        // The editor's packet handler does exactly these two calls. / 编辑器的数据包处理器做的正是这两步调用。
        NbtCompound result = MapMaintenanceService.updateVoteAvailability(server, map, open);
        MapEditService.broadcastMapList(server);

        NbtList reasons = result.getList("reasons", NbtElement.STRING_TYPE);
        List<String> problems = new ArrayList<>();
        for (int index = 0; index < reasons.size(); index++) {
            problems.add(reasons.getString(index));
        }
        if (problems.contains(UNKNOWN_MAP_REASON)) {
            throw UNKNOWN_MAP.create(map);
        }
        Text name = displayName(map);
        if (!problems.isEmpty()) {
            source.sendError(Text.translatableWithFallback(KEY_PREFIX + "refused",
                    "Cannot turn on %s: it is not ready for a round", name));
            for (String problem : problems) {
                source.sendError(Text.translatableWithFallback(KEY_PREFIX + "refused.line", "  - %s",
                        problemText(problem)));
            }
            return 0;
        }
        if (wasClosed == result.getBoolean("voteClosed")) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + (open ? "already_open" : "already_closed"),
                    open ? "%s is already on" : "%s is already off",
                    name), false);
            return 0;
        }
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + (open ? "opened" : "closed"),
                open ? "%s turned on: it takes part in map votes from the next vote"
                        : "%s turned off: it is left out of map votes from the next vote",
                name), true);
        return Command.SINGLE_SUCCESS;
    }

    /**
     * One reason the open-validation gave ({@code SlimeMapImports.OpenProblem}, by name as the maintenance result
     * carries it), in words. A reason this list does not know yet is shown by its name rather than hidden.
     * 开启校验给出的一条原因（{@code SlimeMapImports.OpenProblem}，按维护结果携带的名字）的文字说明。
     * 本列表尚不认识的原因按其名字显示，而不是隐藏。
     */
    private static Text problemText(String problem) {
        String fallback = switch (problem) {
            case "WORLD_UNLOADED" -> "the source world is not loaded";
            case "TEMPLATE_MISSING" -> "no template is published yet; publish the map from the map editor first";
            case "TEMPLATE_IMPORTING" -> "the template is still being imported; try again when it is done";
            case "BROKEN" -> "the template or its configuration is damaged; repair it first";
            case "MISSING_SPAWN" -> "the published map has no valid spawn";
            case "INVALID_CONFIGURATION" -> "the published configuration is invalid";
            case "MISSING_PLAY_AREA" -> "the published map has no valid play area";
            default -> problem;
        };
        return Text.translatableWithFallback(KEY_PREFIX + "problem." + problem.toLowerCase(Locale.ROOT), fallback);
    }

    private static Text displayName(Identifier map) {
        MapRegistryEntry entry = MapControl.entryOf(map);
        return Text.literal(entry == null ? map.toString() : entry.displayName());
    }
}
