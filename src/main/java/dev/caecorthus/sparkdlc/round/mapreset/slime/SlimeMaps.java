package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.caecorthus.sparkdlc.mapedit.MapEnvironmentService;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings;
import dev.caecorthus.sparkdlc.mapedit.MapStructures;
import dev.caecorthus.sparkdlc.mixin.wathe.GameFunctionsAccessor;
import dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyMapResetRules;
import dev.caecorthus.sparkdlc.round.mapreset.OpeningPositions;
import dev.caecorthus.sparkdlc.round.mapreset.VoteParticipation;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.MapEffect;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import dev.doctor4t.wathe.config.datapack.RoomConfig.SpawnPoint;
import dev.doctor4t.wathe.game.GameFunctions;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/** Complete template migration and round-instance lifecycle behind the existing start/vote seams.
 * 原图负责大厅与制作，Slime 副本负责比赛；所有世界增删在 END_SERVER_TICK 完成。
 *
 * <p>A map that cannot host a round never holds the lobby: a failed, template-less or unconfigured map stays out of
 * the vote ({@link #voteBlock}), and when the selected map turns out to be one, a vote without it opens as soon as
 * another map can be chosen ({@link #reopenVote}). Players are told in plain words; the cause goes to the log and to
 * online administrators only.
 * 无法开局的地图绝不卡住大厅：失败、没有模板或未配置好的地图不进入投票（{@link #voteBlock}）；被选中的地图如果是这样，
 * 只要还有别的地图可选就立即重开一轮不含它的投票（{@link #reopenVote}）。玩家只看到直白的提示；原因只写入日志并发给在线管理员。
 */
public final class SlimeMaps {
    public enum Phase { QUEUED, IMPORTING, IDLE, PREPARING, READY, ACTIVE, FAILED }
    /**
     * {@code problems}: the editor's validation keys ({@code MapEditValidation}) that keep the map closed for voting
     * until it is configured; empty when none is known.
     * {@code problems}：让地图在配置好之前不进入投票的编辑器校验键（{@code MapEditValidation}）；没有已知问题时为空。
     */
    public record Status(Identifier dimension, Phase phase, boolean hasTemplate, @Nullable String failure,
                         List<String> problems) { }
    /** A round start that throws this many times in a row on one map takes the map out of the vote. / 同一张地图连续这么多次开局抛出异常后退出投票。 */
    private static final int START_STRIKES = 2;
    private static final int REOPEN_VOTE_PERIOD_TICKS = 20;
    /** Ticks between a join inside a legacy map dimension and the move to the lobby, as Wathe delays its own. / 在旧地图维度内进服到被移回大厅之间的 tick 数，与 Wathe 自己的延迟相仿。 */
    private static final int JOIN_ROUTE_DELAY_TICKS = 2;
    private static final Map<RegistryKey<World>, Slot> MAPS = new LinkedHashMap<>();
    /** Players who joined inside a legacy map dimension, by ticks left before they are moved. / 在旧地图维度内进服的玩家及其剩余等待 tick。 */
    private static final Map<UUID, Integer> JOIN_ROUTES = new HashMap<>();
    /** Run after {@link #routeJoin} emptied the inventory, for slots that live outside it. / {@link #routeJoin} 清空背包后调用，用于不在背包内的槽位。 */
    private static final List<Consumer<ServerPlayerEntity>> JOIN_WIPE_LISTENERS = new CopyOnWriteArrayList<>();
    private static @Nullable MinecraftServer owner;
    private static @Nullable SlimeTemplateStore store;
    private static @Nullable ExecutorService io;
    private static @Nullable SaveWork saving;
    private static @Nullable RegistryKey<World> selected;
    private static @Nullable Start waitingStart;
    private static boolean inStartCommand;
    private static boolean startingLobbyFade;
    private static @Nullable ServerWorld initializingArena;
    private static volatile boolean stopping;
    private static int completeTicks;
    /** The selected map cannot host a round: a vote without it opens as soon as one is possible. / 选中的地图无法开局：一旦可以就重开不含它的投票。 */
    private static boolean reselect;
    private static int reopenVoteCooldown;
    /** True only while the migration runs Wathe's own reset on a legacy source. / 仅在迁移对旧原图执行 Wathe 自己的重置期间为 true。 */
    private static boolean legacyResetRunning;

    private SlimeMaps() { }

    public static void start(MinecraftServer server) {
        if (LegacyMapMode.enabled(server)) return;
        if (owner == server) return;
        owner = server;
        stopping = false;
        SlimeTemplateStore targetStore = SlimeTemplateStore.shared(SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        store = targetStore;
        io = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "SparkDLC Slime templates");
            thread.setDaemon(true);
            return thread;
        });
        dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig.load(server);
        MapControl.playabilityGate(SlimeMaps::voteBlock);
        discover(server);
        SlimeMapImports.start(server, targetStore);
        SlimeMapEdits.start(server, targetStore);
    }

    /**
     * Starts the pipeline and takes up the map the last vote chose, so the lobby does not wait for a new vote: at
     * SERVER_STARTED, and when the old rounds are switched off on a running server.
     * 启动流程并接续上一次投票选中的地图，使大厅不必等新一轮投票：用于 SERVER_STARTED，以及在运行中的服务器上关闭旧版开局时。
     */
    public static void resume(MinecraftServer server) {
        start(server);
        restoreSelection(server);
    }

    /**
     * Imported maps register after SERVER_STARTED. A vote that finished meanwhile takes precedence.
     * 导入地图在 SERVER_STARTED 之后才注册；期间已结束的投票优先。
     */
    static void restoreSelection(MinecraftServer server) {
        if (selected != null) {
            return;
        }
        Identifier chosen = MapVotingComponent.KEY.get(server.getScoreboard()).getLastSelectedDimension();
        if (chosen != null) selected(server, chosen);
    }

    private static void discover(MinecraftServer server) {
        for (var map : MapRegistry.getInstance().getAllMaps()) {
            registerMapKey(server, RegistryKey.of(RegistryKeys.WORLD, map.dimensionId()));
        }
    }

    /** Register one configured source map by identity; the live world object is never required. */
    public static void registerMapKey(MinecraftServer server, RegistryKey<World> key) {
        if (owner != server) start(server);
        if (MAPS.containsKey(key)) return;
        Slot slot = new Slot(key);
        MAPS.put(key, slot);
        try {
            slot.hasTemplate = store.exists(key.getValue().toString());
            if (!slot.hasTemplate && SourceMapRetirement.captureForbidden(server, key.getValue())) {
                fail(slot, new IOException("The source terrain is retired; restore its published template before using this map"));
                return;
            }
            slot.phase = slot.hasTemplate ? Phase.IDLE : Phase.QUEUED;
            slot.saveRequested = !slot.hasTemplate;
        } catch (IOException error) {
            fail(slot, error);
        }
    }

    /** Register one configured source map; it is imported exactly once when no published template exists. */
    public static void registerMap(ServerWorld source) {
        if (NativeSlimeWorld.isRuntime(source)) return;
        registerMapKey(source.getServer(), source.getRegistryKey());
    }

    /** The lobby, native copies and registered map dimensions, including old rounds.
     * 大厅、原生副本与已登记地图的实际维度，含旧版开局。 */
    public static boolean isPeacefulMap(World world) {
        RegistryKey<World> key = world.getRegistryKey();
        if (key == World.OVERWORLD || NativeSlimeWorld.isRuntimeKey(key)) {
            return true;
        }
        for (MapRegistryEntry entry : MapRegistry.getInstance().getMaps().values()) {
            if (entry.dimensionId().equals(key.getValue())) {
                return true;
            }
        }
        return false;
    }

    public static boolean isManaged(World world) {
        return !LegacyMapMode.enabled(world) && isManagedWorldKey(world.getRegistryKey());
    }

    public static boolean isManagedWorldKey(RegistryKey<World> key) {
        return MAPS.containsKey(NativeSlimeWorld.sourceKey(key));
    }

    /**
     * The logical source key of any world — runtime copies decode to their map, plain worlds to
     * themselves. Pure identity arithmetic: the answer never depends on whether the source
     * dimension is loaded or exists at all.
     */
    public static RegistryKey<World> logicalKey(World world) {
        return NativeSlimeWorld.sourceKey(world);
    }

    public static void selected(MinecraftServer server, Identifier dimension) {
        if (LegacyMapMode.enabled(server)) return;
        if (owner != server) start(server);
        discover(server);
        RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, dimension);
        Slot slot = MAPS.get(key);
        if (slot == null) return;
        if (selected != null && !selected.equals(key)) {
            Slot previous = MAPS.get(selected);
            if (previous != null && (previous.runtime == null || previous.runtime.frozen())) previous.prepareRequested = false;
        }
        selected = key;
        slot.prepareRequested = usable(slot);
        if (waitingStart != null && !waitingStart.source().equals(key)) cancelPendingStart();
        // A vote can still end on a map that broke while it ran; it must not hold the lobby either.
        // 投票仍可能选中一张在投票期间坏掉的地图；它同样不能卡住大厅。
        reselect = !usable(slot);
        reopenVoteCooldown = 0;
    }

    /** Registry maps added since start-up become known before a vote lists them. / 启动后新增的注册表地图在投票列出之前先登记。 */
    public static void beforeVote(MinecraftServer server) {
        if (LegacyMapMode.enabled(server)) return;
        if (owner == server) discover(server);
    }

    /**
     * Why a map cannot be voted for right now, as the reason Wathe syncs for an unavailable map; null when it can
     * (also for a map this pipeline does not know). Installed as {@link MapControl#playabilityGate}.
     * 地图此刻不能被投票的原因，即 Wathe 为不可用地图同步的原因；可以投票时为 null（本流程不认识的地图也是）。
     * 作为 {@link MapControl#playabilityGate} 安装。
     */
    public static @Nullable String voteBlock(MinecraftServer server, Identifier dimension) {
        if (owner != server) return null;
        String importBlock = SlimeMapImports.voteBlock(dimension);
        if (importBlock != null) return importBlock;
        Slot slot = MAPS.get(RegistryKey.of(RegistryKeys.WORLD, dimension));
        if (slot == null) return null;
        if (!slot.problems.isEmpty()) return MapControl.INCOMPLETE_REASON;
        if (slot.phase == Phase.FAILED) return MapControl.FAILED_REASON;
        return slot.hasTemplate ? null : MapControl.PREPARING_REASON;
    }

    /** A map that can be prepared and started: not failed and not waiting for configuration. / 可以准备并开局的地图：没有失败，也不在等待配置。 */
    private static boolean usable(Slot slot) {
        return slot.phase != Phase.FAILED && slot.problems.isEmpty() && SlimeMapImports.voteBlock(slot.key.getValue()) == null;
    }

    public static List<Status> status(MinecraftServer server) {
        if (owner != server) start(server);
        return MAPS.values().stream().map(SlimeMaps::statusOf).toList();
    }

    public static @Nullable Status status(MinecraftServer server, RegistryKey<World> logicalKey) {
        if (owner != server) start(server);
        Slot slot = MAPS.get(logicalKey);
        return slot == null ? null : statusOf(slot);
    }

    private static Status statusOf(Slot slot) {
        return new Status(slot.key.getValue(), slot.phase, slot.hasTemplate, slot.failure, slot.problems);
    }

    /** Legacy convenience: the runtime-or-plain world's logical status. */
    public static @Nullable Status status(ServerWorld world) {
        return status(world.getServer(), logicalKey(world));
    }

    /**
     * Explicit administrator save of the source terrain into a template. This is the legacy
     * first-capture path: it exists for maps that have not been migrated yet and refuses to
     * overwrite a published template — once a template exists, the editor's publish flow is the
     * only honest way to change it, because it works from the live editing copy instead of the
     * retired or absent source terrain.
     */
    public static CompletableFuture<SlimeTemplateStore.Published> save(MinecraftServer server, RegistryKey<World> logicalKey) {
        if (LegacyMapMode.enabled(server)) {
            return CompletableFuture.failedFuture(new IOException("The old rounds are switched on; turn them off with /sparkdlc slimeMap legacy off first"));
        }
        registerMapKey(server, logicalKey);
        Slot slot = MAPS.get(logicalKey);
        if (slot.hasTemplate) {
            return CompletableFuture.failedFuture(new IOException(
                    "A published template already exists for this map; use the map editor's publish instead of re-capturing the source"));
        }
        if (SourceMapRetirement.captureForbidden(server, logicalKey.getValue())) {
            return CompletableFuture.failedFuture(new IOException("The source terrain is retired; use the template editor to publish changes"));
        }
        if (slot.saveRequested || slot.saveResult != null || saving != null && saving.slot() == slot) {
            return CompletableFuture.failedFuture(new IOException("A template save is already queued for this map"));
        }
        slot.saveRequested = true;
        slot.saveResult = new CompletableFuture<>();
        slot.failure = null;
        if (slot.runtime == null || slot.runtime.frozen()) slot.phase = Phase.QUEUED;
        return slot.saveResult;
    }

    /** Legacy convenience for callers still holding a world object; resolves to the logical key. */
    public static CompletableFuture<SlimeTemplateStore.Published> save(ServerWorld world) {
        return save(world.getServer(), logicalKey(world));
    }

    public static void retry(MinecraftServer server, RegistryKey<World> logicalKey) {
        if (LegacyMapMode.enabled(server)) return;
        registerMapKey(server, logicalKey);
        Slot slot = MAPS.get(logicalKey);
        if (slot.phase != Phase.FAILED) return;
        slot.failure = null;
        slot.startStrikes = 0;
        try {
            slot.hasTemplate = store.exists(logicalKey.getValue().toString());
            slot.saveRequested = !slot.hasTemplate;
            slot.phase = slot.hasTemplate ? Phase.IDLE : Phase.QUEUED;
            slot.prepareRequested = usable(slot);
        } catch (IOException error) {
            fail(slot, error);
        }
    }

    /** Legacy convenience for callers still holding a world object; resolves to the logical key. */
    public static void retry(ServerWorld world) {
        retry(world.getServer(), logicalKey(world));
    }

    /** Only the accepted request keeps the command's mode while a map loads. A refused command pins nothing.
     * 只有已受理的请求在加载地图期间保留命令指定的模式；被拒绝的命令不影响后续开局。
     */
    public static int runStartCommand(ServerCommandSource source, IntSupplier execute) {
        ServerWorld world = source.getWorld();
        if (LegacyMapMode.enabled(world) || world != source.getServer().getOverworld()) {
            return execute.getAsInt();
        }
        if (waitingStart != null || GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.STARTING) {
            source.sendError(Text.translatable("message.sparkdlc.slime_map.round_starting"));
            return 0;
        }
        boolean previous = inStartCommand;
        inStartCommand = true;
        try {
            return execute.getAsInt();
        } finally {
            inStartCommand = previous;
        }
    }

    /** Runs the round countdown and fade only in the shared overworld lobby. */
    public static boolean interceptStart(ServerWorld world, GameMode mode, MapEffect effect, int time) {
        if (LegacyMapMode.enabled(world)) return false;
        if (stopping) return true;
        if (startingLobbyFade && world == world.getServer().getOverworld()) {
            startingLobbyFade = false;
            return false;
        }
        if (world != world.getServer().getOverworld()) {
            announce(world, "message.sparkdlc.slime_map.start_in_lobby", "Start the next round from the shared lobby.");
            return true;
        }
        if (hasRunningArena()) {
            announce(world, "message.sparkdlc.slime_map.round_running", "A round is already running.");
            return true;
        }
        Slot slot = selected == null ? null : MAPS.get(selected);
        if (slot == null) {
            announce(world, "message.sparkdlc.slime_map.no_selection", "Select a map before starting the round.");
            return true;
        }
        var game = GameWorldComponent.KEY.get(world);
        if (waitingStart != null || game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE) return true;
        if (!hasReadyArea(world)) {
            announce(world, "message.sparkdlc.slime_map.no_ready_area", "Set the shared lobby ready area before starting.");
            return true;
        }
        // Wathe refuses a start during a vote itself, before it touches anything. A start without enough ready
        // players is refused HERE, with Wathe's own notice: Wathe would count everyone standing in the ready area,
        // players in tool mode included, could accept what this count refuses, and would then run the round in
        // the lobby itself.
        // 投票期间的开局由 Wathe 自己拒绝，且不会改动任何状态。准备人数不足的开局在这里拒绝，并用 Wathe 自己的提示：
        // Wathe 会把站在准备区里的所有人（包括工具模式玩家）都算上，可能接受这里拒绝的开局，然后直接在大厅里开局。
        if (MapVotingComponent.KEY.get(world.getScoreboard()).isVotingActive()) return false;
        if (GameFunctions.getReadyPlayerCount(world) < mode.minPlayerCount) {
            Text notice = Text.translatable("game.start_error.not_enough_players", mode.minPlayerCount);
            for (ServerPlayerEntity player : world.getPlayers()) player.sendMessage(notice, true);
            return true;
        }
        if (!usable(slot)) {
            announce(world, "message.sparkdlc.slime_map.failed", "This map could not be loaded. Please wait for another map.");
            reselect = true;
            return true;
        }
        slot.prepareRequested = true;
        waitingStart = new Start(selected, mode, effect, time, inStartCommand, null);
        if (slot.phase == Phase.READY && slot.runtime != null) beginFade(slot);
        else announce(world, "message.sparkdlc.slime_map.preparing", "Preparing the Slime map. The round will start when it is ready.");
        return true;
    }

    /**
     * Whether the auto-start countdown of {@code world} stays parked at its start value: outside the lobby, without
     * a map that can host a round, while a round runs, or without a ready area. Never a dead end for a map that
     * cannot host a round: {@link #reopenVote} replaces it. The lobby's answer is synced so clients park their
     * locally ticked copy too ({@code LobbyMapResetComponent#isAutoStartHeld}).
     * {@code world} 的自动开局倒计时是否停在起始值：不在大厅、没有可开局的地图、对局进行中，或没有准备区。
     * 对无法开局的地图这不是死路：{@link #reopenVote} 会换掉它。大厅的结果会同步，客户端本地 tick 的副本也随之停住
     * （{@code LobbyMapResetComponent#isAutoStartHeld}）。
     */
    public static boolean blocksAutoStart(ServerWorld world) {
        if (LegacyMapMode.enabled(world)) return false;
        Slot slot = selected == null ? null : MAPS.get(selected);
        return world != world.getServer().getOverworld() || slot == null || !usable(slot)
                || hasRunningArena() || !hasReadyArea(world);
    }

    private static boolean hasReadyArea(ServerWorld lobby) {
        var area = MapVariablesWorldComponent.KEY.get(lobby).getReadyArea();
        return area != null && area.getLengthX() > 0 && area.getLengthY() > 0 && area.getLengthZ() > 0;
    }

    private static boolean hasRunningArena() {
        return activeArena() != null;
    }

    private static @Nullable ServerWorld activeArena() {
        for (Slot slot : MAPS.values()) {
            if (slot.runtime == null || slot.runtime.frozen()) continue;
            ServerWorld arena = slot.runtime.world();
            if (GameWorldComponent.KEY.get(arena).getGameStatus() != GameWorldComponent.GameStatus.INACTIVE) return arena;
        }
        return null;
    }

    /** Run Wathe's original start in the shared lobby so its opaque frame precedes teleportation. */
    private static void beginFade(Slot slot) {
        if (hasRunningArena()) { cancelPendingStart(); return; }
        Start start = waitingStart;
        if (start == null || !start.source().equals(slot.key) || slot.runtime == null) return;
        ServerWorld lobby = owner.getOverworld();
        GameWorldComponent game = GameWorldComponent.KEY.get(lobby);
        if (game.getGameStatus() == GameWorldComponent.GameStatus.STARTING) return;
        if (game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE || !hasReadyArea(lobby)) {
            cancelPendingStart();
            return;
        }
        startingLobbyFade = true;
        try {
            GameFunctions.startGame(lobby, start.mode(), start.effect(), start.time());
            if (game.getGameStatus() != GameWorldComponent.GameStatus.STARTING) cancelPendingStart();
        } finally {
            startingLobbyFade = false;
        }
    }

    /**
     * Wathe reaches initializeGame at full opacity. The arena uses the roster captured here.
     *
     * <p>Wathe's own {@code initializeGame} runs in one place only: the match copy this pipeline is dispatching, with
     * its locked roster. Everywhere else it is refused and a stray STARTING status is put back to INACTIVE — the
     * shared lobby without a pending start (Wathe would deal roles there and kick everyone outside the ready area
     * who lacks {@code wathe.spectate}), a legacy map dimension whose status an older version saved, an editing copy.
     * Wathe 自己的 {@code initializeGame} 只在一处运行：本流程正在分发、名单已锁定的比赛副本。其余任何地方都拒绝，并把游离的
     * STARTING 状态改回 INACTIVE——没有待开局的共享大厅（Wathe 会在那里发身份，并踢掉准备区外没有 {@code wathe.spectate}
     * 的所有人）、旧版本存下状态的旧地图维度、编辑副本。
     *
     * <p>Boarding and selection hold the lobby at full fade, with the destination frozen and empty. The locked
     * roster moves only for the real start. If initialization itself leaves the copy STARTING, retries still go
     * through {@link #initializeArena}; a running copy gets no second start.
     * 登车与选角期间大厅保持全黑，目标副本冻结且无人。正式开局时才传送锁定名单。若初始化后副本仍处于 STARTING，
     * 后续尝试仍经 {@link #initializeArena}；进行中的对局不会被再次开局。
     */
    public static boolean interceptInitialize(ServerWorld world) {
        if (LegacyMapMode.enabled(world)) return false;
        if (NativeSlimeWorld.isRuntime(world)) {
            if (initializingArena != world) {
                Slot heldSlot = MAPS.get(NativeSlimeWorld.sourceKey(world));
                if (lockedStartPlayers(world) == null) refuseStart(world);
                else if (GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.STARTING) {
                    initializeArena(heldSlot, world);
                }
                return true;
            }
            initializingArena = null; // Only the dispatcher's first call may reach native initialization.
            Slot slot = MAPS.get(NativeSlimeWorld.sourceKey(world));
            List<ServerPlayerEntity> roster = lockedStartPlayers(world);
            if (slot == null || roster == null) return true;
            if (roster.size() < GameWorldComponent.KEY.get(world).getGameMode().minPlayerCount) {
                abortArenaStart(slot, world, false);
                return true;
            }
            return false;
        }
        if (world != world.getServer().getOverworld() || waitingStart == null) {
            refuseStart(world);
            return true;
        }
        Slot slot = MAPS.get(waitingStart.source());
        if (slot == null || !usable(slot) || MapVotingComponent.KEY.get(world.getScoreboard()).isVotingActive()
                || slot.phase != Phase.READY || slot.runtime == null) {
            // The copy went away during the fade (nobody left to play, a publish, a failure): the lobby must not
            // wait in black for it.
            // 副本在淡出期间消失了（没有人可玩、重新发布、失败）：大厅不能在黑屏里干等。
            cancelPendingStart();
            return true;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() == GameWorldComponent.GameStatus.STARTING && game.getFade() >= 60) {
            if (waitingStart.boarding() == null) {
                List<ServerPlayerEntity> roster = GameFunctionsAccessor.sparkdlc$getReadyPlayerList(world);
                if (roster.size() < waitingStart.mode().minPlayerCount) {
                    cancelPendingStart();
                    return true;
                }
                prepareStart(slot, world, roster);
            }
            if (waitingStart != null && waitingStart.boarding() != null) {
                dispatch(slot, world, waitingStart.boarding());
            }
        }
        return true;
    }

    private static void refuseStart(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.STARTING) return;
        game.setFade(0);
        game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        dev.doctor4t.wathe.cca.AutoStartComponent.KEY.get(world).reset();
        SparkDLC.LOGGER.warn("Refused a round start in {}: rounds run only in match copies started from the shared lobby",
                world.getRegistryKey().getValue());
    }

    public static @Nullable List<ServerPlayerEntity> lockedStartPlayers(ServerWorld arena) {
        if (LegacyMapMode.enabled(arena)) return null;
        Slot slot = MAPS.get(NativeSlimeWorld.sourceKey(arena));
        if (slot == null || slot.runtime == null || slot.runtime.world() != arena || slot.startPlayers == null) return null;
        return new ArrayList<>(arena.getPlayers(player -> slot.startPlayers.contains(player.getUuid())));
    }

    private static void cancelPendingStart() {
        boolean wasWaiting = waitingStart != null;
        waitingStart = null;
        if (!wasWaiting || owner == null) return;
        ServerWorld lobby = owner.getOverworld();
        GameWorldComponent game = GameWorldComponent.KEY.get(lobby);
        if (game.getGameStatus() == GameWorldComponent.GameStatus.STARTING) {
            game.setFade(0);
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        }
        dev.doctor4t.wathe.cca.AutoStartComponent.KEY.get(lobby).reset();
    }

    /** A stop before transfer cancels the opening; Wathe must not finalize a round in the lobby.
     * 传送前的停止只取消开场，不让 Wathe 在大厅结算一场尚未开始的对局。
     */
    public static boolean cancelBoarding(ServerWorld world) {
        if (waitingStart == null || waitingStart.boarding() == null || world != world.getServer().getOverworld()) {
            return false;
        }
        cancelPendingStart();
        return true;
    }

    public static boolean boardingInLobby(ServerPlayerEntity player) {
        return waitingStart != null && waitingStart.boarding() != null && waitingStart.boarding().players().contains(player);
    }

    private static void prepareStart(Slot slot, ServerWorld lobby, List<ServerPlayerEntity> roster) {
        if (stopping || hasRunningArena()) {
            cancelPendingStart();
            return;
        }
        Start start = waitingStart;
        if (start == null || !start.source().equals(slot.key) || slot.runtime == null) return;
        ServerWorld arena = slot.runtime.world();
        GameWorldComponent lobbyGame = GameWorldComponent.KEY.get(lobby);
        GameWorldComponent arenaGame = GameWorldComponent.KEY.get(arena);
        try {
            List<SpawnPoint> entries = OpeningPositions.arenaEntries(arena, roster.size());
            if (entries == null) {
                needsConfiguration(slot, List.of("missing_spawn"));
                return;
            }
            if (entries.size() < roster.size() || !OpeningPositions.separateWaiting(lobby, roster)) {
                cancelPendingStart();
                tellLobby(lobby.getServer(), "message.sparkdlc.slime_map.not_enough_space",
                        "There isn't enough space for everyone to stand apart. The round has not started.");
                return;
            }
            NbtCompound settings = new NbtCompound();
            lobbyGame.writeToNbt(settings, lobby.getRegistryManager());
            NbtCompound mapConfig = slot.runtime.configDocument();
            MapSelectionSettings.applyToComponent(mapConfig, MapSelectionSettings.Kind.ROLE, settings);
            arenaGame.readFromNbt(settings, arena.getRegistryManager());
            applyRoleDividends(arenaGame, mapConfig);
            MapSelectionSettings.initializeTraits(lobby, arena, mapConfig);
            // A command pins only the mode. Map and lobby rules still decide round length.
            // 手动命令只锁定模式，对局时长仍按地图和大厅规则决定。
            NbtCompound lobbyRules = dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.root();
            GameMode mode = start.manual() ? start.mode()
                    : roundMode(start.mode(), mapConfig, lobbyRules, slot.key.getValue(), roster.size());
            arenaGame.setGameMode(mode);
            arenaGame.setMapEffect(start.effect());
            GameTimeComponent.KEY.get(arena).setResetTime(roundTicks(start.time(), start.mode(), mode, mapConfig, lobbyRules));
            arenaGame.setFade(0);
            arenaGame.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            for (ServerPlayerEntity player : roster) JOIN_ROUTES.remove(player.getUuid());
            Boarding boarding = new Boarding(slot.runtime, entries, new ArrayList<>(roster),
                    MapRules.timeOfDay(mapConfig, lobbyRules), MapRules.timeFlow(mapConfig, lobbyRules),
                    MapRules.fallDamageDisabled(mapConfig, lobbyRules));
            waitingStart = new Start(start.source(), mode, start.effect(), start.time(), start.manual(), boarding);
        } catch (RuntimeException error) {
            cancelPendingStart();
            abortArenaStart(slot, arena, false);
            startFailed(slot, error);
        }
    }

    /** The frozen map stays empty during the preview. Disconnects can only shrink the roster.
     * 预抽期间冻结副本保持无人。断线只会缩短名单，预留的落点仍然够用。
     */
    private static void dispatch(Slot slot, ServerWorld lobby, Boarding boarding) {
        if (slot.runtime != boarding.destination() || stopping || hasRunningArena()) {
            cancelPendingStart();
            return;
        }
        ServerWorld arena = boarding.destination().world();
        GameWorldComponent arenaGame = GameWorldComponent.KEY.get(arena);
        List<ServerPlayerEntity> roster = boarding.players();
        roster.removeIf(player -> player.isRemoved() || player.getServerWorld() != lobby
                || player.isSpectator() || player.isCreative() || VoteParticipation.isToolUser(player));
        if (roster.size() < arenaGame.getGameMode().minPlayerCount) {
            cancelPendingStart();
            return;
        }
        try {
            try (var ignored = SlimeWorldContext.enter(arena)) {
                if (SlimeRuntimeAccess.holdsStart(arena, roster)) return;
            }
            GameWorldComponent lobbyGame = GameWorldComponent.KEY.get(lobby);
            arenaGame.setFade(lobbyGame.getFade());
            arenaGame.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            slot.startPlayers = roster.stream().map(ServerPlayerEntity::getUuid).collect(java.util.stream.Collectors.toUnmodifiableSet());
            for (int i = 0; i < roster.size(); i++) {
                SpawnPoint point = boarding.entries().get(i);
                roster.get(i).teleport(arena, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
            }
            waitingStart = null;
            lobbyGame.setFade(0);
            lobbyGame.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            slot.runtime.activate();
            slot.runtime.startRoundRules(boarding.timeOfDay(), boarding.timeFlow(), boarding.fallDamageDisabled());
            // The world-change snapshot went out while the arena was still frozen, before the rule applied.
            // 换世界的快照发出时副本仍冻结，本局规则尚未生效。
            if (boarding.fallDamageDisabled()) {
                MapEnvironmentService.nextRevision(arena.getRegistryKey().getValue());
                MapEnvironmentService.broadcastSnapshot(arena);
            }
            dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.recordRound(slot.key.getValue());
            initializeArena(slot, arena);
        } catch (RuntimeException error) {
            cancelPendingStart();
            abortArenaStart(slot, arena, true);
            startFailed(slot, error);
        }
    }

    /**
     * The game mode a round starts with: the map's or the lobby's rule when it names a registered mode that
     * {@code players} are enough for, otherwise the mode the lobby started with — the start was admitted against that
     * mode's player count, not the rule's. / 一局开局用的游戏模式：地图或大厅规则指定了已注册、且 {@code players} 人足够的模式时
     * 用它，否则用大厅开局时的模式——开局是按后者的人数门槛放行的，而不是规则指定模式的。
     */
    public static GameMode roundMode(GameMode started, NbtCompound mapConfig, NbtCompound lobbyRules,
                                     net.minecraft.util.Identifier map, int players) {
        String id = dev.caecorthus.sparkdlc.mapedit.MapRules.gameMode(mapConfig, lobbyRules);
        if (id.isEmpty()) return started;
        var parsed = net.minecraft.util.Identifier.tryParse(id);
        GameMode chosen = parsed == null ? null : dev.doctor4t.wathe.api.WatheGameModes.GAME_MODES.get(parsed);
        if (chosen == null) {
            SparkDLC.LOGGER.warn("Map {} asks for game mode {}, which is not registered; starting {}", map, id, started.identifier);
            return started;
        }
        if (players < chosen.minPlayerCount) {
            SparkDLC.LOGGER.warn("Map {} asks for game mode {}, which needs {} players and has {}; starting {}",
                    map, id, chosen.minPlayerCount, players, started.identifier);
            return started;
        }
        return chosen;
    }

    /**
     * Writes the map's killer, vigilante and neutral dividends over the lobby's in the match copy. The two that
     * SparkDLC draws itself are read at the draw ({@code RunningMapDividends}). / 把地图的杀手、义警与中立除数写入比赛副本，覆盖大厅的。
     * SparkDLC 自行抽取的两项在抽取时读取（{@code RunningMapDividends}）。
     */
    public static void applyRoleDividends(GameWorldComponent arenaGame, NbtCompound mapConfig) {
        MapRules.get(mapConfig, MapRules.Field.KILLER_DIVIDEND).ifPresent(arenaGame::setKillerDividend);
        MapRules.get(mapConfig, MapRules.Field.VIGILANTE_DIVIDEND).ifPresent(arenaGame::setVigilanteDividend);
        MapRules.get(mapConfig, MapRules.Field.NEUTRAL_DIVIDEND).ifPresent(arenaGame::setNeutralDividend);
    }

    /**
     * The round length in ticks: the rules' minutes when set; otherwise the length the lobby started with, or the
     * chosen mode's own length when the rules changed the mode. / 对局时长（tick）：规则设置了分钟数时用它；否则用大厅开局时的
     * 时长，规则改了模式时用所选模式自身的时长。
     */
    public static int roundTicks(int started, GameMode startedMode, GameMode mode, NbtCompound mapConfig, NbtCompound lobbyRules) {
        int minutes = dev.caecorthus.sparkdlc.mapedit.MapRules.roundMinutes(mapConfig, lobbyRules);
        if (minutes > 0) return minutes * 60 * 20;
        return mode == startedMode ? started : mode.defaultStartTime * 60 * 20;
    }

    /**
     * One start attempt in a match copy whose roster is locked: the only way into Wathe's {@code initializeGame}.
     * The first is made by {@link #dispatch} after boarding. If it leaves the copy STARTING, the roster stays
     * locked and Wathe's next attempts, one per tick of the copy, come back here through {@link #interceptInitialize}.
     * The roster is released as soon as the copy is ACTIVE or the start is dropped, so a round that runs can never
     * be initialised again.
     * 在名单已锁定的比赛副本里做一次开局尝试：这是进入 Wathe {@code initializeGame} 的唯一入口。第一次由 {@link #dispatch}
     * 在登车结束时发起。若尝试之后副本仍是 STARTING，名单保持锁定，Wathe 随后的尝试（副本每刻一次）经
     * {@link #interceptInitialize} 回到这里。副本一旦变为 ACTIVE 或开局被放弃，名单立即释放，因此进行中的对局不可能被再次初始化。
     */
    private static void initializeArena(Slot slot, ServerWorld arena) {
        GameWorldComponent arenaGame = GameWorldComponent.KEY.get(arena);
        boolean held = false;
        try {
            try (var ignored = SlimeWorldContext.enter(arena)) {
                initializingArena = arena;
                GameFunctions.initializeGame(arena);
            }
            if (arenaGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE) {
                abortArenaStart(slot, arena, false);
                return;
            }
            slot.phase = Phase.ACTIVE;
            // Move observers only after Wathe has dealt roles to the locked roster.
            if (arenaGame.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
                for (ServerWorld world : arena.getServer().getWorlds()) {
                    if (world == arena) continue;
                    for (ServerPlayerEntity player : VoteParticipation.filterParticipants(world.getPlayers())) {
                        if (JOIN_ROUTES.remove(player.getUuid()) != null) routeJoin(player);
                        else spectate(player, arena);
                    }
                }
            }
            held = arenaGame.getGameStatus() == GameWorldComponent.GameStatus.STARTING;
            slot.prepareRequested = false;
            slot.startStrikes = 0;
            completeTicks = 0;
        } catch (RuntimeException error) {
            abortArenaStart(slot, arena, true);
            startFailed(slot, error);
        } finally {
            initializingArena = null;
            if (!held) slot.startPlayers = null;
        }
    }

    /**
     * Takes everyone back to the lobby and releases the copy. {@code halfStarted}: Wathe's initialize threw part-way,
     * so roles, round items and per-player round state may already be dealt; they are taken back first.
     * 把所有人带回大厅并释放副本。{@code halfStarted}：Wathe 的初始化中途抛出异常，身份、对局物品与玩家的对局状态可能已经发出，
     * 先收回它们。
     */
    private static void abortArenaStart(Slot slot, ServerWorld arena, boolean halfStarted) {
        slot.startPlayers = null;
        var game = GameWorldComponent.KEY.get(arena);
        game.setFade(0);
        game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        if (halfStarted) game.clearRoleMap();
        for (ServerPlayerEntity player : new ArrayList<>(arena.getPlayers())) {
            if (halfStarted) {
                try {
                    GameFunctions.resetPlayer(player);
                } catch (RuntimeException error) {
                    player.getInventory().clear();
                    SparkDLC.LOGGER.warn("Could not fully reset {} after a failed round start", player.getGameProfile().getName(), error);
                }
            }
            moveToLobby(player, arena.getServer().getOverworld());
        }
        slot.runtime.freeze();
        slot.finalized = true;
    }

    /**
     * A round start threw. The first time the map stays selected and is prepared again: the cause may be a one-off
     * or have nothing to do with the map. The {@value #START_STRIKES}nd time in a row the map leaves the vote.
     * 开局时抛出异常。第一次地图保持选中并重新准备：原因可能是偶发的，也可能与地图无关。连续第 {@value #START_STRIKES} 次时
     * 地图退出投票。
     */
    private static void startFailed(Slot slot, RuntimeException error) {
        slot.startStrikes++;
        if (slot.startStrikes >= START_STRIKES) {
            fail(slot, error);
            return;
        }
        SparkDLC.LOGGER.error("The round could not start on {}; the map is prepared again", id(slot.key), error);
        MinecraftServer server = owner;
        if (server == null) return;
        notifyOperators(server, Text.translatableWithFallback("message.sparkdlc.slime_map.start_failed_operator",
                "[SparkDLC] The round could not start on %s: %s. It will be tried once more; details are in the server log.",
                id(slot.key), describe(error)));
        tellLobby(server, "message.sparkdlc.slime_map.start_failed", "The round could not start. Everyone is back in the lobby.");
    }

    public static ServerWorld roundCommandWorld(ServerWorld world) {
        if (LegacyMapMode.enabled(world)) return world;
        if (world == world.getServer().getOverworld()) {
            ServerWorld arena = activeArena();
            if (arena != null) return arena;
        }
        return world;
    }

    public static ServerWorld joinDestination(MinecraftServer server) {
        ServerWorld arena = activeArena();
        if (stopping || arena == null || GameWorldComponent.KEY.get(arena).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return server.getOverworld();
        }
        return arena;
    }

    /** Defer world removal until every native finalize listener and world tick has finished. */
    public static void finalized(World world) {
        if (LegacyMapMode.enabled(world)) return;
        NativeSlimeWorld instance = NativeSlimeWorld.find(world);
        if (instance == null) return;
        Slot slot = MAPS.get(NativeSlimeWorld.sourceKey(world));
        if (slot != null && slot.runtime == instance) slot.finalized = true;
    }

    public static boolean isPreparing() {
        Slot slot = selected == null ? null : MAPS.get(selected);
        return slot != null && slot.prepareRequested && slot.phase != Phase.READY && slot.phase != Phase.ACTIVE;
    }

    /** END_SERVER_TICK only: this is the sole place that creates/disposes native runtime worlds. */
    public static void tick(MinecraftServer server) {
        if (LegacyMapMode.enabled(server)) {
            if (owner == server) retire(server);
            return;
        }
        if (owner != server || stopping) return;
        SlimeMapImports.tick(server);
        if (waitingStart != null) {
            Slot pending = MAPS.get(waitingStart.source());
            if (pending == null || !usable(pending)) {
                cancelPendingStart();
                reselect = true;
            } else if (MapVotingComponent.KEY.get(server.getScoreboard()).isVotingActive()) cancelPendingStart();
        }
        routeJoins(server);
        finishSave();
        // An unused prepared copy costs a whole resident world. While nobody but editors is online the
        // preheat demand is parked, not spent: the selected map keeps its logical id and its prepare request,
        // any not-yet-used frozen copy or in-flight load is released, and preparation simply resumes when a
        // participant is back. Running arenas are never touched here — a frozen runtime has no game.
        // This release runs BEFORE the editing tick: an editor-only server must free the frozen/in-flight
        // match copies before the editing autosnapshot collects its recovery document, so the two peaks never
        // stack on the same tick the way they did in the production OOM.
        // 未使用的预热副本常驻一整个世界。在线者只有编辑者时，预热需求被搁置而不被消费：选中图保留其逻辑 ID
        // 与预热请求，任何尚未使用的冻结副本或在途加载被释放，参与者一回来准备就自行恢复。
        // 进行中的比赛世界在这里绝不会被触碰——冻结的运行副本上没有比赛。
        // 该释放先于编辑走刻运行：只有编辑者的服务器必须先释放冻结/在途的比赛副本，再让编辑自动快照收集恢复文档，
        // 使两个峰值绝不像生产 OOM 那样叠加在同一刻。
        boolean participants = VoteParticipation.hasParticipants(server);
        for (Slot slot : MAPS.values()) {
            if (slot.finalized) {
                slot.finalized = false;
                slot.startPlayers = null;
                if (slot.runtime != null) {
                    for (ServerPlayerEntity player : new ArrayList<>(slot.runtime.world().getPlayers())) moveToLobby(player, server.getOverworld());
                    dispose(slot);
                }
                slot.phase = slot.failure == null ? Phase.IDLE : Phase.FAILED;
                if (!MapVotingComponent.KEY.get(server.getScoreboard()).isVotingActive()) slot.prepareRequested = usable(slot);
            }
            clearConvertedSource(server, slot);
            if (!slot.prepareRequested || !participants) {
                discardLoading(slot);
                if (slot.runtime == null && slot.phase == Phase.PREPARING) slot.phase = Phase.IDLE;
                if (slot.runtime != null && slot.runtime.frozen()) {
                    for (ServerPlayerEntity player : new ArrayList<>(slot.runtime.world().getPlayers())) moveToLobby(player, server.getOverworld());
                    dispose(slot);
                    if (slot.runtime == null && slot.failure == null) slot.phase = Phase.IDLE;
                }
            }
            if (slot.phase == Phase.FAILED && slot.runtime != null && slot.runtime.world().getPlayers().isEmpty()) dispose(slot);
            if (slot.loading != null && slot.loading.isDone()) finishPrepare(server, slot);
            if (slot.assembly != null && slot.phase == Phase.PREPARING) advanceAssembly(slot);
        }
        Slot chosen = selected == null ? null : MAPS.get(selected);
        // No retirement-maintenance gate here: preparation reads template memory exclusively, so
        // a copy materializing mid-retirement is exactly as safe as one created at any other time.
        if (chosen != null && chosen.prepareRequested && chosen.hasTemplate && !chosen.saveRequested && usable(chosen)
                && chosen.phase == Phase.IDLE && chosen.loading == null && participants) beginPrepare(chosen);
        if (saving == null) {
            Slot next = chosen != null && chosen.saveRequested ? chosen
                    : MAPS.values().stream().filter(slot -> slot.saveRequested).findFirst().orElse(null);
            if (next != null) beginSave(server, next);
        }
        SlimeMapEdits.onTick(server);
        if (chosen != null && chosen.phase == Phase.READY && waitingStart != null) beginFade(chosen);
        reopenVote(server);
        updateProgress(server, chosen);
    }

    /**
     * The way out of a selected map that cannot host a round. The map stays the nominal selection only while nothing
     * else can be chosen (so an administrator's retry or publish resumes on its own); as soon as the lobby is idle,
     * somebody is there to vote and another map is votable, Wathe's vote opens without it — or picks the only other
     * map directly. Checked once a second.
     * 选中的地图无法开局时的出路。只有在没有别的地图可选时它才名义上保持选中（这样管理员的重试或发布会自行接续）；
     * 一旦大厅空闲、有人可以投票且有别的地图可投，就开启不含它的 Wathe 投票——只有一张别的地图时直接选中它。每秒检查一次。
     */
    private static void reopenVote(MinecraftServer server) {
        if (!reselect) return;
        Slot chosen = selected == null ? null : MAPS.get(selected);
        if (chosen != null && usable(chosen)) {
            reselect = false;
            return;
        }
        if (reopenVoteCooldown-- > 0) return;
        reopenVoteCooldown = REOPEN_VOTE_PERIOD_TICKS;
        MapVotingComponent voting = MapVotingComponent.KEY.get(server.getScoreboard());
        if (voting.isVotingActive() || waitingStart != null || hasRunningArena()
                || GameWorldComponent.KEY.get(server.getOverworld()).getGameStatus() != GameWorldComponent.GameStatus.INACTIVE
                || !VoteParticipation.hasParticipants(server) || !anotherMapVotable(server)) return;
        RegistryKey<World> replaced = selected;
        voting.startVoting();
        // With one other map Wathe selects it directly instead of opening a vote.
        // 只有一张别的地图时，Wathe 直接选中它而不开启投票。
        if (voting.isVotingActive()) {
            SparkDLC.LOGGER.info("The selected map {} cannot host a round; a map vote without it was opened",
                    replaced == null ? "(none)" : id(replaced));
        } else if (replaced != selected) {
            SparkDLC.LOGGER.info("The selected map {} cannot host a round; {} is the only other map and was selected",
                    replaced == null ? "(none)" : id(replaced), selected == null ? "(none)" : id(selected));
        }
    }

    /** Mirrors what Wathe's {@code startVoting} and the vote filters will leave available. / 与 Wathe 的 {@code startVoting} 及各投票过滤器最终保留的可选地图一致。 */
    private static boolean anotherMapVotable(MinecraftServer server) {
        discover(server);
        int players = VoteParticipation.participantsOnline(server);
        for (MapRegistryEntry entry : MapRegistry.getInstance().getAllMaps()) {
            if (entry.isEligible(players) && !MapControl.isClosed(server, entry.dimensionId())
                    && voteBlock(server, entry.dimensionId()) == null) return true;
        }
        return false;
    }

    /** Wait for the connection to finish before selecting the current lobby or arena. */
    public static void joined(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null || LegacyMapMode.enabled(server)) return;
        if (!server.isOnThread()) {
            server.execute(() -> joined(player));
            return;
        }
        if (owner != server || stopping) return;
        JOIN_ROUTES.putIfAbsent(player.getUuid(), JOIN_ROUTE_DELAY_TICKS);
    }

    private static void routeJoins(MinecraftServer server) {
        if (JOIN_ROUTES.isEmpty()) return;
        Iterator<Map.Entry<UUID, Integer>> entries = JOIN_ROUTES.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<UUID, Integer> entry = entries.next();
            if (entry.getValue() > 0) {
                entry.setValue(entry.getValue() - 1);
                continue;
            }
            entries.remove();
            ServerPlayerEntity player = VoteParticipation.resolveOnline(server, entry.getKey());
            if (player != null && !VoteParticipation.isToolUser(player)) routeJoin(player);
        }
    }

    /**
     * The vanilla foundation worlds are shared infrastructure, never conversion scratch: the overworld hosts the
     * lobby, and the nether/end keep their portals, raids and the dragon fight alive.
     * 原版基础世界是共享设施，绝不是转换用的临时世界：主世界承载大厅，下界与末地维持着传送门、袭击与末影龙战斗。
     */
    private static boolean isFoundation(RegistryKey<World> key) {
        return World.OVERWORLD.equals(key) || World.NETHER.equals(key) || World.END.equals(key);
    }

    /**
     * A converted source dimension has no purpose left: the template carries the map and nothing can start there.
     * Anyone still inside (or who gets in while it is loaded) is moved to the shared lobby, then the dimension is
     * unloaded once. Its files on disk are never touched here.
     * 已转换的源维度不再有用途：地图在模板里，那里也开不了局。仍在其中（或在它加载期间进入）的人被移到共享大厅，
     * 然后卸载该维度一次。这里绝不触碰它在磁盘上的文件。
     */
    private static void clearConvertedSource(MinecraftServer server, Slot slot) {
        if (!slot.hasTemplate || isFoundation(slot.key) || saving != null && saving.slot() == slot) return;
        ServerWorld source = server.getWorld(slot.key);
        if (source == null) {
            slot.unloadSource = false;
            return;
        }
        for (ServerPlayerEntity player : new ArrayList<>(source.getPlayers())) moveToLobby(player, server.getOverworld());
        if (slot.unloadSource) {
            slot.unloadSource = false;
            unloadConvertedSourceWorld(slot);
        }
    }

    private static void beginSave(MinecraftServer server, Slot slot) {
        if (SourceMapRetirement.maintenanceActive(server, slot.key.getValue())) {
            // The capture reads the very files the retirement is verifying and deleting; the
            // request stays queued and simply runs once the maintenance lock releases.
            return;
        }
        SlimeMapSnapshot.Capture taken = null;
        try {
            // The first capture is the one remaining flow that genuinely needs the live source
            // world: it reads the Anvil terrain. Everything else in this pipeline works from the
            // template alone. A template-less map whose source dimension is not loaded cannot be
            // captured here — the honest failure tells the administrator to import or load it.
            ServerWorld sourceWorld = server.getWorld(slot.key);
            if (sourceWorld == null) {
                String mapId = id(slot.key);
                throw new IOException("No published template found for " + mapId
                        + " (expected " + store.templatePath(mapId) + "; legacy path " + store.legacyTemplatePath(mapId) + ")"
                        + " and its source dimension is not loaded. Restore the template or place it in "
                        + SlimeMapImports.inboxRoot(server) + " for import.");
            }
            // Wathe stops every world at boot: a legacy world still fading out the round it was saved with is
            // captured once that round is finalized (bodies and dropped items gone).
            // Wathe 在启动时停止每个世界：仍在淡出其存档时那一局的旧世界，等该局收尾（尸体与掉落物清除）后再捕获。
            if (GameWorldComponent.KEY.get(sourceWorld).getGameStatus() != GameWorldComponent.GameStatus.INACTIVE) return;
            if (!isFoundation(slot.key)) {
                // Nobody belongs in a legacy map dimension any more, and a player must not end up in the template.
                // 旧地图维度里不该再有人，玩家也不能被捕获进模板。
                for (ServerPlayerEntity player : new ArrayList<>(sourceWorld.getPlayers())) moveToLobby(player, server.getOverworld());
            }
            if (!slot.sourceClean) {
                // The capture waits for Wathe's reset paste, so the template is the clean map and not the state
                // the last round left behind.
                // 捕获等待 Wathe 的重置粘贴完成，这样模板是干净的地图，而不是上一局留下的状态。
                if (slot.sourceReset == null) slot.sourceReset = LegacyMapMigration.SourceReset.begin(sourceWorld);
                if (slot.sourceReset != null && !slot.sourceReset.advance()) return;
                slot.sourceReset = null;
                slot.sourceClean = true;
            }
            // A legacy map without rooms gets its absolute match spawn here. The standing check reads chunks, so
            // it runs before the capture locks the region files.
            // 没有房间的旧地图在这里得到绝对比赛出生点。站立检查要读区块，所以在捕获锁住区域文件之前进行。
            NbtCompound legacy = LegacyMapMigration.probe(sourceWorld);
            boolean derived = LegacyMapMigration.migrate(legacy, point -> LegacyMapMigration.standable(sourceWorld, point));
            SlimeMapSnapshot.Capture capture = SlimeMapSnapshot.capture(sourceWorld);
            // From here the capture holds the source world's snapshot lock: any failure below closes it in the catch.
            // 从这里起捕获持有源世界的快照锁：下方任何失败都会在 catch 中把它关闭。
            taken = capture;
            if (derived) {
                LegacyMapMigration.adoptSpawn(capture.metadata(), legacy);
                SparkDLC.LOGGER.info("Legacy map {} has no rooms: its match spawn was derived from its ready area and play-area offset",
                        id(slot.key));
            }
            slot.capturedProblems = LegacyMapMigration.problems(capture.metadata());
            slot.saveRequested = false;
            if (slot.runtime == null || slot.runtime.frozen()) slot.phase = Phase.IMPORTING;
            SlimeTemplateStore targetStore = store;
            CompletableFuture<SlimeTemplateStore.Published> result = CompletableFuture.supplyAsync(() -> {
                try { return capture.write(targetStore); }
                catch (IOException error) { throw new CompletionException(error); }
                finally { capture.close(); }
            }, io);
            saving = new SaveWork(slot, capture, result);
        } catch (IOException | RuntimeException | LinkageError error) {
            // LinkageError for the same reason as in finishPrepare. / LinkageError 的原因与 finishPrepare 相同。
            // A capture that was taken but never handed to the IO thread (the executor refused it, or the legacy
            // migration threw) still holds the source world's snapshot lock; close() is idempotent.
            // 已取得但没能交给 IO 线程的捕获（执行器拒收，或旧地图迁移抛出异常）仍持有源世界的快照锁；close() 可重复调用。
            if (taken != null) taken.close();
            slot.saveRequested = false;
            if (slot.sourceReset != null) slot.sourceReset.release();
            slot.sourceReset = null;
            if (slot.saveResult != null) slot.saveResult.completeExceptionally(error);
            slot.saveResult = null;
            fail(slot, error);
        }
    }

    /** Wathe's own reset paste on a legacy source; {@code tryResetTrain} is a no-op for managed worlds otherwise. */
    static boolean runLegacyReset(ServerWorld source) {
        legacyResetRunning = true;
        try {
            return GameFunctions.tryResetTrain(source);
        } finally {
            legacyResetRunning = false;
        }
    }

    /** True while {@link #runLegacyReset} runs: the one time Wathe's block copy is let through. / {@link #runLegacyReset} 运行期间为 true：唯一放行 Wathe 方块复制的时刻。 */
    public static boolean pastesLegacyReset() {
        return legacyResetRunning;
    }

    private static void finishSave() {
        if (saving == null || !saving.result().isDone()) return;
        SaveWork job = saving;
        saving = null;
        Slot slot = job.slot();
        try {
            var published = job.result().join();
            slot.hasTemplate = true;
            slot.failure = null;
            slot.startStrikes = 0;
            List<String> problems = slot.capturedProblems == null ? List.of() : slot.capturedProblems;
            slot.problems = List.of();
            if (slot.runtime == null || slot.runtime.frozen()) {
                discardLoading(slot);
                dispose(slot);
                if (slot.runtime == null) slot.phase = Phase.IDLE;
            }
            if (slot.saveResult != null) slot.saveResult.complete(published);
            SparkDLC.LOGGER.info("Slime map template published for {} as {}", id(slot.key), published.revision());
            // The tick moves anyone still inside to the lobby and unloads the converted source dimension.
            // tick 会把仍在其中的人移到大厅，并卸载已转换的源维度。
            slot.unloadSource = true;
            if (!problems.isEmpty()) needsConfiguration(slot, problems);
            else if (slot.key.equals(selected)) slot.prepareRequested = true;
        } catch (RuntimeException error) {
            if (slot.saveResult != null) slot.saveResult.completeExceptionally(unwrap(error));
            fail(slot, error);
        } finally {
            job.capture().close();
            slot.capturedProblems = null;
            slot.saveResult = null;
        }
    }

    /**
     * After the first capture publishes, the conversion source world has no remaining purpose:
     * the template carries the whole map. It is saved, closed and removed once
     * {@link #clearConvertedSource} has moved everyone inside to the shared lobby (editing happens
     * in template copies, so nobody works in a source dimension any more). Its files on disk are
     * never touched here.
     */
    private static void unloadConvertedSourceWorld(Slot slot) {
        MinecraftServer server = owner;
        if (server == null) return;
        // Unloading a foundation world here would tear down live gameplay for nothing — a captured
        // overworld template must not cost the overworld itself.
        if (isFoundation(slot.key)) return;
        ServerWorld sourceWorld = server.getWorld(slot.key);
        if (sourceWorld == null || !sourceWorld.getPlayers().isEmpty()) return;
        try {
            sourceWorld.save(null, true, false);
            try (var ignored = SlimeWorldContext.enter(sourceWorld)) {
                net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents.UNLOAD.invoker()
                        .onWorldUnload(server, sourceWorld);
            }
            ((dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor) server)
                    .sparkdlc$getWorlds().remove(slot.key, sourceWorld);
            try (var ignored = SlimeWorldContext.enter(sourceWorld)) {
                sourceWorld.close();
            }
            SparkDLC.LOGGER.info("Unloaded the converted source dimension of {}; the template now carries the map"
                    + " and the original files stay untouched for the administrator's cleanup decision", id(slot.key));
        } catch (Throwable failure) {
            SparkDLC.LOGGER.warn("Could not unload the converted source dimension of {}; it stays loaded harmlessly",
                    id(slot.key), failure);
        }
    }

    static void templateRemoved(Identifier id) {
        Slot slot = MAPS.get(RegistryKey.of(RegistryKeys.WORLD, id));
        if (slot == null) return;
        slot.hasTemplate = false;
        slot.prepareRequested = false;
        if (waitingStart != null && waitingStart.source().equals(slot.key)) cancelPendingStart();
        if (slot.key.equals(selected)) reselect = true;
        if (slot.runtime != null && !slot.runtime.frozen()) return;
        discardLoading(slot);
        dispose(slot);
        slot.phase = Phase.FAILED;
        slot.failure = "Published template removed: " + id;
    }

    /** Refresh the next arena after an editor publishes while any running arena keeps its lease. */
    public static void templatePublished(Identifier mapId) {
        Slot slot = MAPS.get(RegistryKey.of(RegistryKeys.WORLD, mapId));
        if (slot == null) return;
        slot.hasTemplate = true;
        slot.failure = null;
        slot.startStrikes = 0;
        // The editor refuses to publish while its validation finds a problem, so a published map is configured.
        // It stays closed for voting until an administrator enables it in the editor.
        // 编辑器在校验发现问题时拒绝发布，因此已发布的地图即已配置好。它在管理员于编辑器中开启之前仍不进入投票。
        slot.problems = List.of();
        if (slot.runtime != null && !slot.runtime.frozen()) return;
        discardLoading(slot);
        dispose(slot);
        if (slot.runtime == null) {
            slot.phase = Phase.IDLE;
            slot.prepareRequested = slot.key.equals(selected);
        }
    }

    /**
     * Whether a template capture of one map is queued or in flight inside this pipeline:
     * {@code saveRequested}, a queued initial capture or the in-flight save. Captures are the
     * only phase of this pipeline that reads the source terrain, so they are also the only one
     * the online retirement must refuse; match preparation reads template memory exclusively
     * and coexistence with a retirement is safe. Server thread only.
     */
    public static boolean templateCaptureInFlight(MinecraftServer server, Identifier map) {
        if (owner != server) return false;
        Slot slot = MAPS.get(RegistryKey.of(RegistryKeys.WORLD, map));
        return slot != null && (slot.saveRequested || saving != null && saving.slot() == slot
                || slot.phase == Phase.IMPORTING);
    }

    private static void beginPrepare(Slot slot) {
        slot.prepareStartedNanos = System.nanoTime();
        slot.loadDurationMillis = -1;
        slot.phase = Phase.PREPARING;
        SlimeTemplateStore targetStore = store;
        var future = CompletableFuture.supplyAsync(() -> {
            try { return targetStore.open(id(slot.key)); }
            catch (IOException error) { throw new CompletionException(error); }
        }, io);
        slot.loading = future;
    }

    private static void finishPrepare(MinecraftServer server, Slot slot) {
        if (slot.saveRequested || saving != null && saving.slot() == slot) return;
        CompletableFuture<SlimeTemplateStore.Archive> future = slot.loading;
        slot.loading = null;
        SlimeTemplateStore.Archive archive = null;
        try {
            archive = future.join();
            slot.runtime = NativeSlimeWorld.create(server, slot.key, archive);
            // The same validation the editor publishes under, on what the copy really uses. A template captured
            // before this check existed is found out here, when it is selected, and not at round start.
            // 与编辑器发布时相同的校验，对象是副本实际使用的配置。早于这项检查捕获的模板在被选中时就在这里查出，而不是等到开局。
            NbtCompound metadata = LegacyMapMigration.migrated(slot.runtime.metadata());
            List<String> problems = LegacyMapMigration.problems(metadata);
            if (!problems.isEmpty()) {
                dispose(slot);
                if (slot.runtime == null) slot.phase = Phase.IDLE;
                needsConfiguration(slot, problems);
                return;
            }
            if (MapStructures.configured(metadata)) {
                slot.assembly = new MapStructureAssembly(slot.runtime, false);
            } else {
                markPrepared(slot);
            }
        } catch (IOException | RuntimeException | LinkageError error) {
            // LinkageError: the zstd native library of a third-party jar that cannot load on this machine surfaces
            // on the first frame read, on this thread. It must fail the map, not the server tick.
            // LinkageError：第三方 jar 的 zstd 本地库在这台机器上加载不了时，会在读取第一帧时于本线程抛出。
            // 它必须让这张地图失败，而不是让服务器 tick 崩溃。
            // Once the copy exists it owns the archive. / 副本一旦建成，档案即归它所有。
            if (slot.runtime != null) dispose(slot);
            else if (archive != null) closeArchive(archive);
            fail(slot, error);
        }
    }

    private static void advanceAssembly(Slot slot) {
        try {
            if (!slot.assembly.advance()) return;
            slot.assembly.close();
            slot.assembly = null;
            markPrepared(slot);
        } catch (RuntimeException | LinkageError error) {
            dispose(slot);
            fail(slot, error);
        }
    }

    private static void markPrepared(Slot slot) {
        slot.loadDurationMillis = Math.max(0, (System.nanoTime() - slot.prepareStartedNanos) / 1_000_000);
        slot.phase = Phase.READY;
        completeTicks = LobbyMapResetRules.COMPLETE_DISPLAY_TICKS;
        SparkDLC.LOGGER.info("Slime map instance prepared for {}", id(slot.key));
    }

    private static void discardLoading(Slot slot) {
        var pending = slot.loading;
        slot.loading = null;
        if (pending != null) pending.whenComplete((archive, failure) -> {
            if (archive != null) closeArchive(archive);
        });
    }

    private static void dispose(Slot slot) {
        if (slot.assembly != null) {
            slot.assembly.close();
            slot.assembly = null;
        }
        if (slot.runtime == null) return;
        try {
            slot.runtime.close();
            slot.runtime = null;
        } catch (IOException error) {
            fail(slot, error);
        }
    }

    private static void closeArchive(SlimeTemplateStore.Archive archive) {
        try { archive.close(); }
        catch (IOException error) { SparkDLC.LOGGER.warn("Could not close an obsolete Slime archive", error); }
    }

    private static void updateProgress(MinecraftServer server, @Nullable Slot slot) {
        int value = LobbyMapResetRules.INACTIVE;
        if (slot != null && slot.prepareRequested) {
            value = switch (slot.phase) {
                case QUEUED, IMPORTING -> 0;
                case PREPARING -> 75;
                case READY -> completeTicks-- > 0 ? LobbyMapResetRules.COMPLETE : LobbyMapResetRules.INACTIVE;
                // FAILED loads nothing: showing "loading 0%" for it would promise a round that cannot come.
                // FAILED 什么都没在加载：为它显示“加载 0%”等于许诺一局来不了的对局。
                default -> LobbyMapResetRules.INACTIVE;
            };
        }
        LobbyMapResetComponent progress = LobbyMapResetComponent.KEY.get(server.getScoreboard());
        progress.setProgress(value, slot == null ? -1 : slot.loadDurationMillis);
        progress.setAutoStartHeld(blocksAutoStart(server.getOverworld()));
    }

    /**
     * The map cannot be captured, prepared or started. The cause goes to the log and to online administrators; the
     * lobby is told, in plain words, only when this is the map it was waiting for, and {@link #reopenVote} then
     * replaces it. A failure of any other map concerns no player.
     * 地图无法捕获、准备或开局。原因写入日志并发给在线管理员；只有当它正是大厅在等的那张地图时才用直白的话告诉大厅，
     * 随后由 {@link #reopenVote} 换掉它。其他地图的失败与玩家无关。
     */
    private static void fail(Slot slot, Throwable error) {
        boolean running = slot.runtime != null && !slot.runtime.frozen()
                && GameWorldComponent.KEY.get(slot.runtime.world()).getGameStatus() != GameWorldComponent.GameStatus.INACTIVE;
        slot.phase = running ? Phase.ACTIVE : Phase.FAILED;
        if (!running) discardLoading(slot);
        slot.failure = describe(error);
        SparkDLC.LOGGER.error("Slime map preparation failed for {}; the original map and previous template are retained", id(slot.key), error);
        if (waitingStart != null && waitingStart.source().equals(slot.key)) cancelPendingStart();
        MinecraftServer server = owner;
        if (server == null) return;
        notifyOperators(server, Text.translatableWithFallback("message.sparkdlc.slime_map.failed_operator",
                "[SparkDLC] Map %s failed: %s. It is out of the map vote until /sparkdlc slimeMap retry succeeds or it is published again.",
                id(slot.key), slot.failure));
        if (!running && slot.key.equals(selected)) releaseSelection(server, slot);
    }

    /**
     * The map's configuration cannot host a round (the editor's validation keys in {@code problems}): it is closed
     * for voting like an imported map that still waits for configuration, and stays closed until an administrator
     * fixes it in the map editor, publishes and enables it there.
     * 地图的配置无法开局（{@code problems} 为编辑器的校验键）：像仍待配置的导入地图一样关闭投票，直到管理员在地图编辑器中
     * 修好、发布并在那里重新开启。
     */
    private static void needsConfiguration(Slot slot, List<String> problems) {
        slot.problems = List.copyOf(problems);
        slot.prepareRequested = false;
        if (waitingStart != null && waitingStart.source().equals(slot.key)) cancelPendingStart();
        SparkDLC.LOGGER.warn("Map {} needs configuration ({}); it is closed for voting until it is fixed and published in the map editor",
                id(slot.key), String.join(", ", problems));
        MinecraftServer server = owner;
        if (server == null) return;
        MapControl.close(server, slot.key.getValue());
        MutableText reasons = Text.empty();
        for (int index = 0; index < problems.size(); index++) {
            if (index > 0) reasons.append(", ");
            reasons.append(Text.translatableWithFallback("screen.sparkdlc.mapedit.problem." + problems.get(index), problems.get(index)));
        }
        notifyOperators(server, Text.translatableWithFallback("message.sparkdlc.slime_map.needs_configuration_operator",
                "[SparkDLC] Map %s needs configuration: %s. It is closed for voting until it is fixed, published and enabled in the map editor.",
                id(slot.key), reasons));
        if (slot.key.equals(selected)) releaseSelection(server, slot);
    }

    private static void releaseSelection(MinecraftServer server, Slot slot) {
        slot.prepareRequested = false;
        reselect = true;
        reopenVoteCooldown = 0;
        tellLobby(server, "message.sparkdlc.slime_map.failed", "This map could not be loaded. Please wait for another map.");
    }

    private static Throwable unwrap(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
        return cause;
    }

    private static String describe(Throwable error) {
        Throwable cause = unwrap(error);
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    private static void announce(ServerWorld world, String key, String fallback) {
        Text text = Text.translatableWithFallback(key, fallback).formatted(Formatting.YELLOW);
        for (var player : world.getPlayers()) player.sendMessage(text, true);
    }

    /** Chat, not the action bar: a notice that the map changed must not vanish after three seconds. / 用聊天栏而不是动作栏：换图的提示不能三秒后就消失。 */
    private static void tellLobby(MinecraftServer server, String key, String fallback) {
        Text text = Text.translatableWithFallback(key, fallback).formatted(Formatting.YELLOW);
        for (var player : server.getOverworld().getPlayers()) player.sendMessage(text, false);
    }

    /** Details are for the people who can act on them: holders of the administrator node, and the log. / 细节只给能处理的人：拥有管理节点的玩家，以及日志。 */
    private static void notifyOperators(MinecraftServer server, Text text) {
        Text styled = text.copy().formatted(Formatting.RED);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (SparkDlcPermissions.admin().test(player.getCommandSource())) player.sendMessage(styled, false);
        }
    }

    /** The shared lobby falls back to the vanilla world spawn until an administrator sets a position. */
    public static MapVariablesWorldComponent.PosWithOrientation lobbySpawn(ServerWorld lobby) {
        var spawn = MapVariablesWorldComponent.KEY.get(lobby).getSpawnPos();
        if (spawn != null && Double.isFinite(spawn.pos.x) && Double.isFinite(spawn.pos.y)
                && Double.isFinite(spawn.pos.z) && (spawn.pos.x != 0 || spawn.pos.y != 0 || spawn.pos.z != 0)) {
            return spawn;
        }
        var position = lobby.getSpawnPos();
        return new MapVariablesWorldComponent.PosWithOrientation(
                new net.minecraft.util.math.Vec3d(position.getX() + 0.5, position.getY() + 1, position.getZ() + 0.5),
                lobby.getSpawnAngle(), 0);
    }

    public static void moveToLobby(ServerPlayerEntity player, ServerWorld lobby) {
        var spawn = lobbySpawn(lobby);
        if (player.isSpectator()) player.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
        player.teleport(lobby, spawn.pos.x, spawn.pos.y, spawn.pos.z, spawn.yaw, spawn.pitch);
        player.setSpawnPoint(lobby.getRegistryKey(), net.minecraft.util.math.BlockPos.ofFloored(spawn.pos), spawn.yaw, true, false);
    }

    /** Join/rejoin never puts an unassigned player back into the running roster. */
    public static void routeJoin(ServerPlayerEntity player) {
        ServerWorld destination = joinDestination(player.getServer());
        if (destination == player.getServer().getOverworld()) {
            moveToLobby(player, destination);
        } else {
            spectate(player, destination);
        }
        dev.doctor4t.wathe.compat.TrainVoicePlugin.resetPlayer(player.getUuid());
        player.getInventory().clear();
        // This replaces Wathe's own join-time wipe, so whatever followed that wipe follows this one.
        // 这里取代了 Wathe 自己的进服清空，因此原本跟在那次清空之后的处理改为跟在这里之后。
        for (Consumer<ServerPlayerEntity> listener : JOIN_WIPE_LISTENERS) listener.accept(player);
    }

    private static void spectate(ServerPlayerEntity player, ServerWorld arena) {
        ServerWorld lobby = arena.getServer().getOverworld();
        var spawn = MapVariablesWorldComponent.KEY.get(arena).getSpectatorSpawnPos();
        if (spawn == null || !Double.isFinite(spawn.pos.x) || !Double.isFinite(spawn.pos.y)
                || !Double.isFinite(spawn.pos.z) || !Float.isFinite(spawn.yaw) || !Float.isFinite(spawn.pitch)) {
            moveToLobby(player, lobby);
            return;
        }
        player.stopRiding();
        player.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
        player.teleport(arena, spawn.pos.x, spawn.pos.y, spawn.pos.z, spawn.yaw, spawn.pitch);
        var durable = lobbySpawn(lobby);
        player.setSpawnPoint(lobby.getRegistryKey(), net.minecraft.util.math.BlockPos.ofFloored(durable.pos), durable.yaw, true, false);
    }

    /**
     * Registers what must be emptied together with the inventory when a joining player is routed (contract:
     * {@code SlimeRuntimeAccess.onJoinInventoryWipe}). Wathe's join-time {@code PlayerInventory.clear()} never runs
     * any more, so a mixin behind that call would never fire.
     * 登记进服路由时需要与背包一起清空的内容（契约：{@code SlimeRuntimeAccess.onJoinInventoryWipe}）。Wathe 进服时的
     * {@code PlayerInventory.clear()} 已不再执行，挂在那次调用之后的 mixin 永远不会触发。
     */
    public static void onJoinInventoryWipe(Consumer<ServerPlayerEntity> listener) {
        JOIN_WIPE_LISTENERS.add(listener);
    }

    /** SERVER_STOPPING: release snapshots before vanilla flushes worlds, and give saved players a durable lobby. */
    public static void stop(MinecraftServer server) {
        if (owner != server) return;
        stopping = true;
        // A round still running ends the way /wathe stop ends it, before its world goes away: Wathe's stop event,
        // the match record and every finalize listener run, and players are reset. No vote follows it
        // (MapVotingComponentMapResetMixin): the next boot opens in the lobby with the same map selected.
        // 仍在进行的对局在其世界消失之前按 /wathe stop 的方式结束：Wathe 的停止事件、对局记录与全部收尾监听器都会执行，玩家被重置。
        // 之后不接投票（MapVotingComponentMapResetMixin）：下次启动回到大厅，仍选中同一张地图。
        for (Slot slot : MAPS.values()) {
            if (slot.runtime != null && !slot.runtime.frozen()) finalizeBeforeStop(slot.runtime.world());
        }
        SlimeMapImports.stop(server);
        SlimeMapEdits.onStop(server);
        cancelPendingStart();
        if (saving != null) saving.capture().close();
        SlimeChunkIo.releaseSnapshots();
        JOIN_ROUTES.clear();
        for (Slot slot : MAPS.values()) {
            discardLoading(slot);
            if (slot.sourceReset != null) slot.sourceReset.release();
            slot.sourceReset = null;
            if (slot.runtime != null) {
                for (var player : new ArrayList<>(slot.runtime.world().getPlayers())) moveToLobby(player, server.getOverworld());
                dispose(slot);
            }
            if (slot.saveResult != null) slot.saveResult.completeExceptionally(new IOException("Server is stopping"));
        }
        if (io != null) io.shutdownNow();
        waitingStart = null;
    }

    /**
     * Whether taking the pipeline down right now ({@link #retire}) would cost somebody work: a player in tool mode
     * (an editing membership, or between two maps), a publication or reset of an editing copy, a template capture
     * being written, or an import in flight. {@code LegacyMapMode} refuses to switch the old rounds on while this
     * holds. A memberless editing copy is no reason: the teardown folds and persists it.
     * 此刻拆掉流程（{@link #retire}）是否会让人丢失工作：处于工具模式的玩家（持有编辑成员资格，或正在两张地图之间切换）、
     * 编辑副本的发布或重置、正在写入的模板捕获，或进行中的导入。成立期间 {@code LegacyMapMode} 拒绝开启旧版开局。
     * 没有成员的编辑副本不算：拆除时会折叠并持久化它。
     */
    public static boolean busy(MinecraftServer server) {
        if (owner != server) return false;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (VoteParticipation.isToolUser(player)) return true;
        }
        return saving != null || SlimeMapEdits.operationInFlight() || SlimeMapImports.busy();
    }

    /**
     * The old rounds were switched on while this pipeline ran: what SERVER_STOPPING and SERVER_STOPPED do, on a
     * server that keeps running. Prepared match copies and idle editing copies are disposed, the executors shut
     * down and the state forgotten, so a later {@link #resume} starts from nothing; the overworld then gets back
     * the ready area this pipeline keeps in its lobby file. Called from {@link #tick} only, because a world may be
     * removed at the end of a tick and nowhere else. Nothing is in flight here ({@link #busy} refused the switch
     * otherwise), so the editing service's IO drain returns at once.
     * 旧版开局在本流程运行期间被打开：在继续运行的服务器上做 SERVER_STOPPING 与 SERVER_STOPPED 所做的事。已准备的比赛副本与
     * 空闲的编辑副本被释放，执行器关闭，状态清空，之后的 {@link #resume} 从零开始；随后把本流程存在大厅文件里的准备区还给主世界。
     * 只由 {@link #tick} 调用，因为世界只能在 tick 末尾移除。此时没有进行中的工作（否则 {@link #busy} 已拒绝切换），
     * 因此编辑服务的 IO 排空会立即返回。
     */
    private static void retire(MinecraftServer server) {
        stop(server);
        clear(server);
        // The lobby rules are this pipeline's: the old rounds run Wathe's vote and countdown on Wathe's own numbers.
        // SharedLobbyConfig.load reads them again from the lobby file when the pipeline starts.
        // 大厅规则属于本流程：旧版开局的投票与倒计时用 Wathe 自己的数值。流程再次启动时 SharedLobbyConfig.load 会从大厅文件重新读取。
        dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.clear();
        dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.apply(server);
        dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig.restoreOverworldLobby(server);
    }

    /** True from SERVER_STOPPING on: nothing new starts. / 从 SERVER_STOPPING 起为 true：不再开始任何新流程。 */
    public static boolean isStopping(MinecraftServer server) {
        return owner == server && stopping;
    }

    private static void finalizeBeforeStop(ServerWorld arena) {
        if (GameWorldComponent.KEY.get(arena).getGameStatus() == GameWorldComponent.GameStatus.INACTIVE) return;
        try (var ignored = SlimeWorldContext.enter(arena)) {
            GameFunctions.finalizeGame(arena);
        } catch (Throwable error) {
            SparkDLC.LOGGER.error("Could not finalize the round running in {} before the server stops",
                    arena.getRegistryKey().getValue(), error);
        }
    }

    public static void clear(MinecraftServer server) {
        if (owner != server) return;
        SlimeMapImports.clear(server);
        SlimeMapEdits.clear(server);
        dev.caecorthus.sparkdlc.mapedit.MapEditService.clearSessions();
        MAPS.clear();
        owner = null;
        store = null;
        io = null;
        saving = null;
        selected = null;
        waitingStart = null;
        startingLobbyFade = false;
        initializingArena = null;
        completeTicks = 0;
        reselect = false;
        reopenVoteCooldown = 0;
        legacyResetRunning = false;
        JOIN_ROUTES.clear();
    }

    private static String id(RegistryKey<World> key) { return key.getValue().toString(); }
    private record Start(RegistryKey<World> source, GameMode mode, MapEffect effect, int time, boolean manual,
                         @Nullable Boarding boarding) { }
    /** Keep the original connections, not just UUIDs: a reconnect during the opening is an observer.
     * 保留原连接对应的玩家实体，而不只记 UUID：开场期间重连的玩家应当观战。
     */
    private record Boarding(NativeSlimeWorld destination, List<SpawnPoint> entries, List<ServerPlayerEntity> players,
                            int timeOfDay, int timeFlow, boolean fallDamageDisabled) { }
    private record SaveWork(Slot slot, SlimeMapSnapshot.Capture capture, CompletableFuture<SlimeTemplateStore.Published> result) { }
    private static final class Slot {
        /** The logical identity of the map — never a world object: slots outlive source dimensions. */
        final RegistryKey<World> key;
        Phase phase = Phase.QUEUED;
        boolean hasTemplate;
        boolean saveRequested;
        boolean prepareRequested;
        boolean finalized;
        long prepareStartedNanos;
        long loadDurationMillis = -1;
        @Nullable String failure;
        /** Validation keys that keep the map closed for voting; empty when none is known. / 让地图不进入投票的校验键；没有已知问题时为空。 */
        List<String> problems = List.of();
        /** Validation result of the capture in flight, adopted when it publishes. / 进行中的捕获的校验结果，发布成功时采用。 */
        @Nullable List<String> capturedProblems;
        /** Consecutive round starts that threw on this map. / 这张地图上连续抛出异常的开局次数。 */
        int startStrikes;
        /** Wathe's reset of the legacy source before its first capture, while it waits for chunks. / 旧原图首次捕获前的 Wathe 重置，等待区块期间存在。 */
        @Nullable LegacyMapMigration.SourceReset sourceReset;
        boolean sourceClean;
        /** The converted source dimension is still to be unloaded. / 已转换的源维度尚待卸载。 */
        boolean unloadSource;
        @Nullable MapStructureAssembly assembly;
        @Nullable NativeSlimeWorld runtime;
        @Nullable Set<UUID> startPlayers;
        volatile @Nullable CompletableFuture<SlimeTemplateStore.Archive> loading;
        @Nullable CompletableFuture<SlimeTemplateStore.Published> saveResult;
        Slot(RegistryKey<World> key) { this.key = key; }
    }
}
