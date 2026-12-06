package dev.caecorthus.sparkdlc.command.admin;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.component.MapControlComponent;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Set;
import java.util.TreeSet;

/**
 * {@code /sparkdlc:mapControl [<map> (on|off)]}: lists the maps of Wathe's map registry with their state, or opens or
 * closes one map for the map vote (see {@link MapControl}). The state is saved with the world. Closing needs a map the
 * registry knows; opening also takes a closed map the registry no longer lists, so a stale entry can be cleared.
 * Feedback uses translation keys with English fallbacks so dedicated-server consoles stay readable.
 * {@code /sparkdlc:mapControl [<map> (on|off)]}：列出 Wathe 地图注册表中的地图及其状态，或为地图投票开启/关闭某张地图
 * （见 {@link MapControl}）。状态随存档保存。关闭时地图必须在注册表中；开启时也接受注册表已不再列出的已关闭地图，以便清除残留项。
 * 反馈使用带英文回退的翻译键，保证专用服务器控制台可读。
 */
public final class MapControlCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.mapcontrol.";

    private static final DynamicCommandExceptionType UNKNOWN_MAP = new DynamicCommandExceptionType(map ->
            Text.translatableWithFallback(KEY_PREFIX + "unknown", "Unknown map: %s", String.valueOf(map)));

    private static final SuggestionProvider<ServerCommandSource> MAP_SUGGESTIONS = (context, builder) -> {
        Set<Identifier> maps = new TreeSet<>(MapRegistry.getInstance().getMapIds());
        maps.addAll(MapControl.state(context.getSource().getServer()).disabledMaps());
        return CommandSource.suggestIdentifiers(maps, builder);
    };

    private MapControlCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("sparkdlc:mapControl")
                .requires(SparkDlcPermissions.admin())
                .executes(context -> showStatus(context.getSource()))
                .then(CommandManager.argument("map", IdentifierArgumentType.identifier())
                        .suggests(MAP_SUGGESTIONS)
                        .then(CommandManager.literal("on")
                                .executes(context -> update(context.getSource(),
                                        IdentifierArgumentType.getIdentifier(context, "map"), false)))
                        .then(CommandManager.literal("off")
                                .executes(context -> update(context.getSource(),
                                        IdentifierArgumentType.getIdentifier(context, "map"), true)))));
    }

    private static int showStatus(ServerCommandSource source) {
        MapControlComponent state = MapControl.state(source.getServer());
        Set<Identifier> maps = new TreeSet<>(MapRegistry.getInstance().getMapIds());
        maps.addAll(state.disabledMaps());
        if (maps.isEmpty()) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.empty", "No maps are registered"), false);
            return 0;
        }
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "status.header", "Maps (%s closed):", state.disabledMaps().size()), false);
        for (Identifier map : maps) {
            Text name = displayName(map);
            boolean closed = state.isDisabled(map);
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + (closed ? "status.closed" : "status.open"),
                    closed ? "  %s (%s): off" : "  %s (%s): on",
                    name, map.toString()), false);
        }
        return maps.size();
    }

    private static int update(ServerCommandSource source, Identifier map, boolean close) throws CommandSyntaxException {
        MapControlComponent state = MapControl.state(source.getServer());
        if (close && MapRegistry.getInstance().getMap(map) == null) {
            throw UNKNOWN_MAP.create(map);
        }
        if (!close && !state.isDisabled(map) && MapRegistry.getInstance().getMap(map) == null) {
            throw UNKNOWN_MAP.create(map);
        }
        Text name = displayName(map);
        if (!state.setDisabled(map, close)) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + (close ? "already_closed" : "already_open"),
                    close ? "%s is already off" : "%s is already on",
                    name), false);
            return 0;
        }
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + (close ? "closed" : "opened"),
                close ? "%s turned off: it is left out of map votes from the next vote"
                        : "%s turned on: it takes part in map votes from the next vote",
                name), true);
        return Command.SINGLE_SUCCESS;
    }

    private static Text displayName(Identifier map) {
        MapRegistryEntry entry = MapRegistry.getInstance().getMap(map);
        return Text.literal(entry == null ? map.toString() : entry.displayName());
    }
}
