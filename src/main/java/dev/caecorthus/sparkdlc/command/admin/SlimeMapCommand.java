package dev.caecorthus.sparkdlc.command.admin;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SourceMapRetirement;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/**
 * {@code /sparkdlc slimeMap (status|save|retry) [<map>]}: administrator control over the native
 * Slime map templates. The optional {@code map} argument is a Wathe map-registry id and resolves
 * to that entry's dimension; without it the command targets the source map of the world the
 * command runs in (a running Slime instance resolves back to its original map through
 * the logical key). Saving only publishes a new template for later rounds — an already
 * running round instance is never touched — and the asynchronous completion is always reported
 * back on the server thread. {@code save} is the first capture of a registered map's source terrain and nothing
 * else: it refuses the shared overworld, nether and end and any world that is no registered map (typed without a
 * map from the console or in the lobby, the command's own world is the overworld), and when no capture is queued
 * it says why — a template already exists, the source is retired, or the capture is already queued or running.
 * {@code /sparkdlc slimeMap (status|save|retry) [<map>]}：原生 Slime 地图模板的管理员控制。可选的 {@code map} 参数
 * 是 Wathe 地图注册表 id，解析到该条目的 dimension；省略时以命令所在世界的原图为目标（运行中的 Slime 副本
 * 经 the logical key 回溯到原图）。保存只为之后的对局发布新模板——已在运行的对局副本不受影响——
 * 异步完成的反馈始终回到服务器线程发送。{@code save} 只是已注册地图原图地形的首次捕获：它拒绝公共主世界、下界与末地，
 * 以及任何不是已注册地图的世界（在控制台或大厅中不带地图参数输入时，命令所在的世界就是主世界）；没有排入捕获时会说明原因——
 * 模板已存在、原图已退役，或捕获已在排队或进行中。
 */
public final class SlimeMapCommand {
    private static final String KEY_PREFIX = "commands.sparkdlc.slimemap.";

    private static final DynamicCommandExceptionType UNKNOWN_MAP = new DynamicCommandExceptionType(map ->
            Text.translatableWithFallback(KEY_PREFIX + "unknown", "Unknown map: %s", String.valueOf(map)));

    private static final DynamicCommandExceptionType SAVE_ALREADY_QUEUED = new DynamicCommandExceptionType(map ->
            Text.translatableWithFallback(KEY_PREFIX + "save.already_queued",
                    "The template capture of %s is already queued or running; watch /sparkdlc slimeMap status",
                    String.valueOf(map)));

    private static final DynamicCommandExceptionType SAVE_VANILLA_DIMENSION = new DynamicCommandExceptionType(world ->
            Text.translatableWithFallback(KEY_PREFIX + "save.vanilla_dimension",
                    "%s is a shared vanilla dimension, not a map; name the map: /sparkdlc slimeMap save <map>",
                    String.valueOf(world)));

    private static final DynamicCommandExceptionType SAVE_NOT_A_MAP = new DynamicCommandExceptionType(world ->
            Text.translatableWithFallback(KEY_PREFIX + "save.not_a_map",
                    "%s is not the dimension of a registered map; name the map: /sparkdlc slimeMap save <map>",
                    String.valueOf(world)));

    private static final DynamicCommandExceptionType SAVE_TEMPLATE_EXISTS = new DynamicCommandExceptionType(map ->
            Text.translatableWithFallback(KEY_PREFIX + "save.template_exists",
                    "%s already has a published template; change it in the map editor (/sparkdlc map edit) and"
                            + " publish from there", String.valueOf(map)));

    private static final DynamicCommandExceptionType SAVE_SOURCE_RETIRED = new DynamicCommandExceptionType(map ->
            Text.translatableWithFallback(KEY_PREFIX + "save.source_retired",
                    "The source terrain of %s is retired or being cleaned up, so it cannot be captured",
                    String.valueOf(map)));

    private static final com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType SAVE_REFUSED =
            new com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType((map, reason) ->
                    Text.translatableWithFallback(KEY_PREFIX + "save.refused",
                            "No template save was queued for %s: %s", String.valueOf(map), String.valueOf(reason)));

    private static final SuggestionProvider<ServerCommandSource> MAP_SUGGESTIONS = (context, builder) -> {
        Set<Identifier> maps = new TreeSet<>(MapRegistry.getInstance().getMapIds());
        for (SlimeMaps.Status status : SlimeMaps.status(context.getSource().getServer())) {
            maps.add(status.dimension());
        }
        return CommandSource.suggestIdentifiers(maps, builder);
    };

    private SlimeMapCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("slimeMap")
                .requires(SparkDlcPermissions.admin())
                .executes(context -> showStatus(context.getSource()))
                .then(CommandManager.literal("status")
                        .executes(context -> showStatus(context.getSource()))
                        .then(CommandManager.argument("map", IdentifierArgumentType.identifier())
                                .suggests(MAP_SUGGESTIONS)
                                .executes(context -> showStatus(context.getSource(),
                                        resolveKey(context.getSource(),
                                                IdentifierArgumentType.getIdentifier(context, "map"))))))
                .then(CommandManager.literal("save")
                        .executes(context -> save(context.getSource(), ownKey(context.getSource())))
                        .then(CommandManager.argument("map", IdentifierArgumentType.identifier())
                                .suggests(MAP_SUGGESTIONS)
                                .executes(context -> save(context.getSource(),
                                        resolveKey(context.getSource(),
                                                IdentifierArgumentType.getIdentifier(context, "map"))))))
                .then(CommandManager.literal("retry")
                        .executes(context -> retry(context.getSource(), ownKey(context.getSource())))
                        .then(CommandManager.argument("map", IdentifierArgumentType.identifier())
                                .suggests(MAP_SUGGESTIONS)
                                .executes(context -> retry(context.getSource(),
                                        resolveKey(context.getSource(),
                                                IdentifierArgumentType.getIdentifier(context, "map"))))))
                .then(CommandManager.literal("scan")
                        .executes(context -> scan(context.getSource())))
                .then(CommandManager.literal("legacy")
                        .executes(context -> reportLegacy(context.getSource()))
                        .then(CommandManager.literal("on")
                                .executes(context -> setLegacy(context.getSource(), true)))
                        .then(CommandManager.literal("off")
                                .executes(context -> setLegacy(context.getSource(), false)))).build());
    }

    // ---------------------------------------------------------------------------------------------
    // legacy (old rounds) switch
    // ---------------------------------------------------------------------------------------------

    private static int reportLegacy(ServerCommandSource source) {
        boolean legacy = LegacyMapMode.enabled(source.getServer());
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "legacy.status",
                "Old rounds (shared lobby and Slime arenas bypassed) are %s. Use /sparkdlc slimeMap legacy on|off",
                legacy ? "ON" : "OFF"), false);
        return legacy ? 1 : 0;
    }

    private static int setLegacy(ServerCommandSource source, boolean legacy) {
        if (!LegacyMapMode.set(source.getServer(), legacy)) {
            source.sendError(Text.translatableWithFallback(
                    KEY_PREFIX + "legacy.busy",
                    "A round, map vote, map reset, map-editing session or map import is in progress;"
                            + " finish it before switching the old rounds"));
            return 0;
        }
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + (legacy ? "legacy.on" : "legacy.off"),
                legacy ? "Old rounds are ON: the shared lobby and Slime arenas are bypassed and rounds start in this world"
                        + " again; Wathe's own map vote still runs"
                        : "Old rounds are OFF: the shared lobby and Slime map flow are active again"), true);
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------------------------------------
    // Target resolution
    // ---------------------------------------------------------------------------------------------

    /** The logical key of the command's own world; a Slime runtime world resolves to its map. */
    private static RegistryKey<World> ownKey(ServerCommandSource source) {
        return SlimeMaps.logicalKey(source.getWorld());
    }

    /** A registry map id resolves to its entry's dimension key — loaded or not, existence is irrelevant. */
    private static RegistryKey<World> resolveKey(ServerCommandSource source, Identifier map) throws CommandSyntaxException {
        MapRegistryEntry entry = MapRegistry.getInstance().getMap(map);
        if (entry == null) {
            throw UNKNOWN_MAP.create(map);
        }
        return RegistryKey.of(RegistryKeys.WORLD, entry.dimensionId());
    }

    private static Text displayName(Identifier dimension) {
        for (MapRegistryEntry entry : MapRegistry.getInstance().getAllMaps()) {
            if (entry.dimensionId().equals(dimension)) {
                return Text.literal(entry.displayName());
            }
        }
        return Text.literal(dimension.toString());
    }

    /** Whether a map of Wathe's registry uses {@code dimension}. / Wathe 注册表中是否有地图使用 {@code dimension}。 */
    private static boolean isRegisteredMap(Identifier dimension) {
        for (MapRegistryEntry entry : MapRegistry.getInstance().getAllMaps()) {
            if (entry.dimensionId().equals(dimension)) {
                return true;
            }
        }
        return false;
    }

    /** The message of an already failed future. / 已失败 future 的失败信息。 */
    private static String failureOf(CompletableFuture<?> failed) {
        Throwable failure;
        try {
            failed.getNow(null);
            return "";
        } catch (CompletionException | java.util.concurrent.CancellationException wrapped) {
            failure = wrapped.getCause() == null ? wrapped : wrapped.getCause();
        }
        return failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
    }

    // ---------------------------------------------------------------------------------------------
    // status
    // ---------------------------------------------------------------------------------------------

    private static int showStatus(ServerCommandSource source) {
        if (LegacyMapMode.enabled(source.getServer())) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.legacy", "Old rounds are ON: the Slime map flow is switched off"), false);
        }
        var statuses = SlimeMaps.status(source.getServer());
        if (statuses.isEmpty()) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.empty", "No Slime map is registered"), false);
            return 0;
        }
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "status.header", "Slime map templates (%s):", statuses.size()), false);
        for (SlimeMaps.Status status : statuses) {
            sendStatusLine(source, status);
        }
        return statuses.size();
    }

    private static int showStatus(ServerCommandSource source, RegistryKey<World> key) {
        SlimeMaps.Status status = SlimeMaps.status(source.getServer(), key);
        if (status == null) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.unmanaged", "%s is not managed as a Slime map",
                    key.getValue().toString()), false);
            return 0;
        }
        sendStatusLine(source, status);
        return Command.SINGLE_SUCCESS;
    }

    private static void sendStatusLine(ServerCommandSource source, SlimeMaps.Status status) {
        Text name = displayName(status.dimension());
        String template = status.hasTemplate() ? "yes" : "no";
        if (status.failure() != null) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.line.failure",
                    "  %s (%s): %s, template %s — failure: %s",
                    name, status.dimension().toString(), phaseName(status.phase()), template,
                    status.failure()), false);
        } else {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.line",
                    "  %s (%s): %s, template %s",
                    name, status.dimension().toString(), phaseName(status.phase()), template), false);
        }
        if (!status.problems().isEmpty()) {
            // Why the map lifecycle keeps this map out of the vote: the editor's own validation keys.
            // 地图生命周期让这张地图不进入投票的原因：编辑器自己的校验键。
            net.minecraft.text.MutableText reasons = Text.empty();
            for (int index = 0; index < status.problems().size(); index++) {
                if (index > 0) reasons.append(", ");
                String problem = status.problems().get(index);
                reasons.append(Text.translatableWithFallback("screen.sparkdlc.mapedit.problem." + problem, problem));
            }
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.line.needs_configuration",
                    "    closed for voting until it is fixed in the map editor: %s", reasons), false);
        }
    }

    private static Text phaseName(SlimeMaps.Phase phase) {
        return Text.translatableWithFallback(KEY_PREFIX + "phase." + phase.name().toLowerCase(java.util.Locale.ROOT),
                phase.name());
    }

    // ---------------------------------------------------------------------------------------------
    // save
    // ---------------------------------------------------------------------------------------------

    private static int save(ServerCommandSource source, RegistryKey<World> key) throws CommandSyntaxException {
        MinecraftServer server = source.getServer();
        Identifier dimension = key.getValue();
        // Only the dimension of a registered map is ever captured. SlimeMaps.save registers whatever key it is
        // handed and queues its first capture, so the shared dimensions and stray worlds are stopped here.
        // 只捕获已注册地图的维度。SlimeMaps.save 会登记交给它的任何键并排入首次捕获，因此公共维度与无关世界在这里拦下。
        if (key.equals(World.OVERWORLD) || key.equals(World.NETHER) || key.equals(World.END)) {
            throw SAVE_VANILLA_DIMENSION.create(dimension);
        }
        if (!isRegisteredMap(dimension)) {
            throw SAVE_NOT_A_MAP.create(dimension);
        }
        Text name = displayName(dimension);
        // Why no capture can be queued, asked before the call so the answer is the real reason.
        // 为什么无法排入捕获：在调用之前询问，这样给出的才是真实原因。
        SlimeMaps.Status before = SlimeMaps.status(server, key);
        if (before != null && before.hasTemplate()) {
            throw SAVE_TEMPLATE_EXISTS.create(name.getString());
        }
        if (SourceMapRetirement.captureForbidden(server, dimension)) {
            throw SAVE_SOURCE_RETIRED.create(name.getString());
        }
        if (SlimeMaps.templateCaptureInFlight(server, dimension)) {
            throw SAVE_ALREADY_QUEUED.create(name.getString());
        }
        CompletableFuture<SlimeTemplateStore.Published> future = SlimeMaps.save(server, key);
        if (future.isCompletedExceptionally()) {
            // A map this server had not managed yet: registering it queued its first capture by itself, which is
            // what was asked for. The capture reports through the status command, as every automatic one does.
            // 本服务器此前尚未管理的地图：登记它时已自动排入首次捕获，这正是所请求的。与所有自动捕获一样，结果通过 status 命令查看。
            if (before == null && SlimeMaps.templateCaptureInFlight(server, dimension)) {
                source.sendFeedback(() -> Text.translatableWithFallback(
                        KEY_PREFIX + "save.first_capture",
                        "The first template capture of %s is queued; watch /sparkdlc slimeMap status for the result",
                        name), true);
                return Command.SINGLE_SUCCESS;
            }
            throw SAVE_REFUSED.create(name.getString(), failureOf(future));
        }
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "save.queued",
                "Saving the Slime template of %s in the background; running rounds are not affected",
                name), true);
        future.whenComplete((published, failure) -> source.getServer().execute(() -> {
            if (!source.getServer().isRunning()) {
                return;
            }
            if (failure == null) {
                source.sendFeedback(() -> Text.translatableWithFallback(
                        KEY_PREFIX + "save.success",
                        "Slime template of %s published as revision %s; it applies to rounds started from now on",
                        name, published.revision()), true);
            } else {
                String message = failure.getMessage() == null
                        ? failure.getClass().getSimpleName() : failure.getMessage();
                source.sendError(Text.translatableWithFallback(
                        KEY_PREFIX + "save.failure",
                        "Slime template of %s could not be saved: %s",
                        name, message));
            }
        }));
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------------------------------------
    // retry
    // ---------------------------------------------------------------------------------------------

    private static int retry(ServerCommandSource source, RegistryKey<World> key) {
        Identifier dimension = key.getValue();
        Text name = displayName(dimension);
        SlimeMaps.Status before = SlimeMaps.status(source.getServer(), key);
        if (before == null) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "status.unmanaged", "%s is not managed as a Slime map",
                    dimension.toString()), false);
            return 0;
        }
        if (before.phase() != SlimeMaps.Phase.FAILED) {
            source.sendFeedback(() -> Text.translatableWithFallback(
                    KEY_PREFIX + "retry.not_failed",
                    "%s is not in a failed state (%s); retry is only needed after a failure",
                    name, phaseName(before.phase())), false);
            return 0;
        }
        SlimeMaps.retry(source.getServer(), key);
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "retry.done",
                "Retrying the Slime template preparation of %s; watch /sparkdlc slimeMap status for the result",
                name), true);
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------------------------------------
    // scan
    // ---------------------------------------------------------------------------------------------

    /**
     * Triggers one out-of-cycle import scan. The scan is idempotent by design — inputs without
     * their ready marker are invisible and already-known ids are safe no-ops — so this command is
     * always safe to run; its tallies report back on the server thread once the batch of imports
     * it queued reaches its terminal outcome.
     */
    private static int scan(ServerCommandSource source) {
        source.sendFeedback(() -> Text.translatableWithFallback(
                KEY_PREFIX + "scan.requested",
                "Scanning for committed Slime import inputs; the tallies report back when the scan batch completes"), true);
        dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.requestScan(source.getServer())
                .whenComplete((tallies, failure) -> source.getServer().execute(() -> {
                    if (!source.getServer().isRunning()) {
                        return;
                    }
                    if (failure != null) {
                        String message = failure.getMessage() == null
                                ? failure.getClass().getSimpleName() : failure.getMessage();
                        source.sendError(Text.translatableWithFallback(
                                KEY_PREFIX + "scan.failure",
                                "The Slime import scan failed: %s", message));
                        return;
                    }
                    source.sendFeedback(() -> Text.translatableWithFallback(
                            KEY_PREFIX + "scan.done",
                            "Import scan batch complete: %s committed input(s) — %s newly queued, %s imported, %s failed",
                            String.valueOf(tallies.scanned()), String.valueOf(tallies.queued()),
                            String.valueOf(tallies.imported()), String.valueOf(tallies.failed())), true);
                    for (String line : tallies.failures()) {
                        source.sendFeedback(() -> Text.translatableWithFallback(
                                KEY_PREFIX + "scan.failure.line",
                                "  failed: %s", line), true);
                    }
                }));
        return Command.SINGLE_SUCCESS;
    }
}
