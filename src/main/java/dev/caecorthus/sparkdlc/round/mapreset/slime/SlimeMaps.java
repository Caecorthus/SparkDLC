package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.caecorthus.sparkdlc.mixin.wathe.GameFunctionsAccessor;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyMapResetRules;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.MapEffect;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.game.GameFunctions;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/** Complete template migration and round-instance lifecycle behind the existing start/vote seams.
 * 原图负责大厅与制作，Slime 副本负责比赛；所有世界增删在 END_SERVER_TICK 完成。
 */
public final class SlimeMaps {
    public enum Phase { QUEUED, IMPORTING, IDLE, PREPARING, READY, ACTIVE, FAILED }
    public record Status(Identifier dimension, Phase phase, boolean hasTemplate, @Nullable String failure) { }
    private static final Map<RegistryKey<World>, Slot> MAPS = new LinkedHashMap<>();
    private static @Nullable MinecraftServer owner;
    private static @Nullable SlimeTemplateStore store;
    private static @Nullable ExecutorService io;
    private static @Nullable SaveWork saving;
    private static @Nullable RegistryKey<World> selected;
    private static @Nullable Start waitingStart;
    private static boolean dispatching;
    private static volatile boolean stopping;
    private static int completeTicks;

    private SlimeMaps() { }

    public static void start(MinecraftServer server) {
        if (owner == server) return;
        owner = server;
        stopping = false;
        SlimeTemplateStore targetStore = SlimeTemplateStore.shared(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
        store = targetStore;
        io = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "SparkDLC Slime templates");
            thread.setDaemon(true);
            return thread;
        });
        dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig.load(server);
        discover(server);
        SlimeMapImports.start(server, targetStore);
        SlimeMapEdits.start(server, targetStore);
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

    public static boolean isManaged(World world) {
        return isManagedWorldKey(world.getRegistryKey());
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
        slot.prepareRequested = true;
        if (waitingStart != null && !waitingStart.source().equals(key)) cancelPendingStart();
    }

    public static List<Status> status(MinecraftServer server) {
        if (owner != server) start(server);
        return MAPS.values().stream().map(slot -> new Status(slot.key.getValue(), slot.phase,
                slot.hasTemplate, slot.failure)).toList();
    }

    public static @Nullable Status status(MinecraftServer server, RegistryKey<World> logicalKey) {
        if (owner != server) start(server);
        Slot slot = MAPS.get(logicalKey);
        return slot == null ? null : new Status(slot.key.getValue(), slot.phase, slot.hasTemplate, slot.failure);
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
        registerMapKey(server, logicalKey);
        Slot slot = MAPS.get(logicalKey);
        if (slot.phase != Phase.FAILED) return;
        slot.failure = null;
        try {
            slot.hasTemplate = store.exists(logicalKey.getValue().toString());
            slot.saveRequested = !slot.hasTemplate;
            slot.phase = slot.hasTemplate ? Phase.IDLE : Phase.QUEUED;
            slot.prepareRequested = true;
        } catch (IOException error) {
            fail(slot, error);
        }
    }

    /** Legacy convenience for callers still holding a world object; resolves to the logical key. */
    public static void retry(ServerWorld world) {
        retry(world.getServer(), logicalKey(world));
    }

    /** Runs the round countdown and fade only in the shared overworld lobby. */
    public static boolean interceptStart(ServerWorld world, GameMode mode, MapEffect effect, int time) {
        if (dispatching) return false;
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
        if (MapVotingComponent.KEY.get(world.getScoreboard()).isVotingActive()
                || GameFunctions.getReadyPlayerCount(world) < mode.minPlayerCount) return false;
        if (slot.phase == Phase.FAILED) {
            announce(world, "message.sparkdlc.slime_map.failed", "The map template could not be prepared. Ask an administrator to retry or select another map.");
            return true;
        }
        slot.prepareRequested = true;
        waitingStart = new Start(selected, mode, effect, time);
        if (slot.phase == Phase.READY && slot.runtime != null) beginFade(slot);
        else announce(world, "message.sparkdlc.slime_map.preparing", "Preparing the Slime map. The round will start when it is ready.");
        return true;
    }

    public static boolean blocksAutoStart(ServerWorld world) {
        Slot slot = selected == null ? null : MAPS.get(selected);
        return world != world.getServer().getOverworld() || slot == null || slot.phase == Phase.FAILED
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
        Start start = waitingStart;
        if (start == null || !start.source().equals(slot.key) || slot.runtime == null) return;
        ServerWorld lobby = owner.getOverworld();
        GameWorldComponent game = GameWorldComponent.KEY.get(lobby);
        if (game.getGameStatus() == GameWorldComponent.GameStatus.STARTING) return;
        if (game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE || !hasReadyArea(lobby)) {
            cancelPendingStart();
            return;
        }
        dispatching = true;
        try {
            GameFunctions.startGame(lobby, start.mode(), start.effect(), start.time());
            if (game.getGameStatus() != GameWorldComponent.GameStatus.STARTING) cancelPendingStart();
        } finally {
            dispatching = false;
        }
    }

    /** Wathe reaches initializeGame at full opacity. The arena uses the roster captured here. */
    public static boolean interceptInitialize(ServerWorld world) {
        if (NativeSlimeWorld.isRuntime(world)) {
            Slot slot = MAPS.get(NativeSlimeWorld.sourceKey(world));
            List<ServerPlayerEntity> roster = lockedStartPlayers(world);
            if (roster != null && roster.size() < GameWorldComponent.KEY.get(world).getGameMode().minPlayerCount) {
                abortArenaStart(slot, world);
                return true;
            }
            return false;
        }
        if (world != world.getServer().getOverworld() || waitingStart == null) return false;
        Slot slot = MAPS.get(waitingStart.source());
        if (slot == null || MapVotingComponent.KEY.get(world.getScoreboard()).isVotingActive()) {
            cancelPendingStart();
            return true;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (slot.phase == Phase.READY && slot.runtime != null
                && game.getGameStatus() == GameWorldComponent.GameStatus.STARTING && game.getFade() >= 60) {
            List<ServerPlayerEntity> roster = GameFunctionsAccessor.sparkdlc$getReadyPlayerList(world);
            if (roster.size() < waitingStart.mode().minPlayerCount) cancelPendingStart();
            else dispatch(slot, world, roster);
        }
        return true;
    }

    public static @Nullable List<ServerPlayerEntity> lockedStartPlayers(ServerWorld arena) {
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

    private static void dispatch(Slot slot, ServerWorld lobby, List<ServerPlayerEntity> roster) {
        Start start = waitingStart;
        if (start == null || !start.source().equals(slot.key) || slot.runtime == null) return;
        ServerWorld arena = slot.runtime.world();
        GameWorldComponent lobbyGame = GameWorldComponent.KEY.get(lobby);
        GameWorldComponent arenaGame = GameWorldComponent.KEY.get(arena);
        dispatching = true;
        try {
            var anchor = arenaStartAnchor(arena);
            NbtCompound settings = new NbtCompound();
            lobbyGame.writeToNbt(settings, lobby.getRegistryManager());
            arenaGame.readFromNbt(settings, arena.getRegistryManager());
            arenaGame.setGameMode(start.mode());
            arenaGame.setMapEffect(start.effect());
            GameTimeComponent.KEY.get(arena).setResetTime(start.time());
            arenaGame.setFade(lobbyGame.getFade());
            arenaGame.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            slot.startPlayers = roster.stream().map(ServerPlayerEntity::getUuid).collect(java.util.stream.Collectors.toUnmodifiableSet());
            for (ServerPlayerEntity player : roster) {
                player.teleport(arena, anchor.x(), anchor.y(), anchor.z(), anchor.yaw(), anchor.pitch());
            }
            waitingStart = null;
            lobbyGame.setFade(0);
            lobbyGame.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            slot.runtime.activate();
            try (var ignored = SlimeWorldContext.enter(arena)) {
                GameFunctions.initializeGame(arena);
            }
            if (arenaGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE) {
                abortArenaStart(slot, arena);
                return;
            }
            slot.phase = Phase.ACTIVE;
            slot.prepareRequested = false;
            completeTicks = 0;
        } catch (RuntimeException error) {
            abortArenaStart(slot, arena);
            fail(slot, error);
        } finally {
            if (lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.STARTING) cancelPendingStart();
            dispatching = false;
        }
    }

    private static void abortArenaStart(Slot slot, ServerWorld arena) {
        slot.startPlayers = null;
        var game = GameWorldComponent.KEY.get(arena);
        game.setFade(0);
        game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        for (ServerPlayerEntity player : new ArrayList<>(arena.getPlayers())) moveToLobby(player, arena.getServer().getOverworld());
        slot.runtime.freeze();
        slot.finalized = true;
    }

    private static EntryPoint arenaStartAnchor(ServerWorld arena) {
        var enhancements = dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent.KEY.get(arena);
        for (int room = 1; room <= enhancements.getRoomCount(); room++) {
            var point = enhancements.getSpawnPointForPlayer(room, 0).orElse(null);
            if (point != null) return new EntryPoint(point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        }
        var variables = MapVariablesWorldComponent.KEY.get(arena);
        var spawn = variables.getSpawnPos();
        if (spawn == null || !variables.getPlayArea().contains(spawn.pos)) {
            throw new IllegalStateException("Set an absolute match spawn inside the play area for a map without rooms");
        }
        return new EntryPoint(spawn.pos.x, spawn.pos.y, spawn.pos.z, spawn.yaw, spawn.pitch);
    }

    private record EntryPoint(double x, double y, double z, float yaw, float pitch) { }

    public static ServerWorld roundCommandWorld(ServerWorld world) {
        if (world == world.getServer().getOverworld()) {
            ServerWorld arena = activeArena();
            if (arena != null) return arena;
        }
        return world;
    }

    public static ServerWorld joinDestination(MinecraftServer server) {
        ServerWorld arena = activeArena();
        if (arena == null || GameWorldComponent.KEY.get(arena).getGameStatus() == GameWorldComponent.GameStatus.STARTING) {
            return server.getOverworld();
        }
        return arena;
    }

    /** Defer world removal until every native finalize listener and world tick has finished. */
    public static void finalized(World world) {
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
        if (owner != server || stopping) return;
        SlimeMapImports.tick(server);
        if (waitingStart != null && MapVotingComponent.KEY.get(server.getScoreboard()).isVotingActive()) cancelPendingStart();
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
        boolean participants = dev.caecorthus.sparkdlc.round.mapreset.VoteParticipation.hasParticipants(server);
        for (Slot slot : MAPS.values()) {
            if (slot.finalized) {
                slot.finalized = false;
                if (slot.runtime != null) {
                    for (ServerPlayerEntity player : new ArrayList<>(slot.runtime.world().getPlayers())) moveToLobby(player, server.getOverworld());
                    dispose(slot);
                }
                slot.phase = slot.failure == null ? Phase.IDLE : Phase.FAILED;
                if (!MapVotingComponent.KEY.get(server.getScoreboard()).isVotingActive()) slot.prepareRequested = true;
            }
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
        }
        Slot chosen = selected == null ? null : MAPS.get(selected);
        // No retirement-maintenance gate here: preparation reads template memory exclusively, so
        // a copy materializing mid-retirement is exactly as safe as one created at any other time.
        if (chosen != null && chosen.prepareRequested && chosen.hasTemplate && !chosen.saveRequested
                && chosen.phase == Phase.IDLE && chosen.loading == null && participants) beginPrepare(chosen);
        if (saving == null) {
            Slot next = chosen != null && chosen.saveRequested ? chosen
                    : MAPS.values().stream().filter(slot -> slot.saveRequested).findFirst().orElse(null);
            if (next != null) beginSave(server, next);
        }
        SlimeMapEdits.onTick(server);
        if (chosen != null && chosen.phase == Phase.READY && waitingStart != null) beginFade(chosen);
        updateProgress(server, chosen);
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
                throw new IOException("the source dimension of " + slot.key.getValue()
                        + " is not loaded; the first capture requires its terrain online");
            }
            SlimeMapSnapshot.Capture capture = SlimeMapSnapshot.capture(sourceWorld);
            taken = capture;
            slot.saveRequested = false;
            if (slot.runtime == null || slot.runtime.frozen()) slot.phase = Phase.IMPORTING;
            SlimeTemplateStore targetStore = store;
            CompletableFuture<SlimeTemplateStore.Published> result = CompletableFuture.supplyAsync(() -> {
                try { return capture.write(targetStore); }
                catch (IOException error) { throw new CompletionException(error); }
                finally { capture.close(); }
            }, io);
            saving = new SaveWork(slot, capture, result);
        } catch (IOException | RuntimeException error) {
            // A capture that was taken but never handed to the IO thread (the executor refused it)
            // still holds the source world's snapshot lock. / 已取得但没能交给 IO 线程的捕获（执行器拒收）仍持有源世界的快照锁。
            if (taken != null) taken.close();
            slot.saveRequested = false;
            if (slot.saveResult != null) slot.saveResult.completeExceptionally(error);
            slot.saveResult = null;
            fail(slot, error);
        }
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
            if (slot.runtime == null || slot.runtime.frozen()) {
                discardLoading(slot);
                dispose(slot);
                if (slot.runtime == null) slot.phase = Phase.IDLE;
            }
            if (slot.saveResult != null) slot.saveResult.complete(published);
            SparkDLC.LOGGER.info("Slime map template published for {} as {}", id(slot.key), published.revision());
            unloadConvertedSourceWorld(slot);
        } catch (RuntimeException error) {
            if (slot.saveResult != null) slot.saveResult.completeExceptionally(error);
            fail(slot, error);
        } finally {
            job.capture().close();
            slot.saveResult = null;
        }
    }

    /**
     * After the first capture publishes, the conversion source world has no remaining purpose:
     * the template carries the whole map. It is saved, closed and removed — but only while
     * nobody stands inside it; evicting an administrator mid-setup to save memory would trade
     * their work for housekeeping. A world with players simply stays loaded until the retirement
     * pipeline or a restart settles it. Its files on disk are never touched here.
     */
    private static void unloadConvertedSourceWorld(Slot slot) {
        MinecraftServer server = owner;
        if (server == null) return;
        // The vanilla foundation worlds are shared infrastructure, never conversion scratch:
        // the overworld hosts the lobby, and the nether/end keep their portals, raids and the
        // dragon fight alive. Unloading any of them here would tear down live gameplay for
        // nothing — a captured overworld template must not cost the overworld itself.
        if (World.OVERWORLD.equals(slot.key) || World.NETHER.equals(slot.key) || World.END.equals(slot.key)) return;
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

    /** Refresh the next arena after an editor publishes while any running arena keeps its lease. */
    public static void templatePublished(Identifier mapId) {
        Slot slot = MAPS.get(RegistryKey.of(RegistryKeys.WORLD, mapId));
        if (slot == null) return;
        slot.hasTemplate = true;
        slot.failure = null;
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
            slot.loadDurationMillis = Math.max(0, (System.nanoTime() - slot.prepareStartedNanos) / 1_000_000);
            slot.phase = Phase.READY;
            completeTicks = LobbyMapResetRules.COMPLETE_DISPLAY_TICKS;
            SparkDLC.LOGGER.info("Slime map instance prepared for {}", id(slot.key));
        } catch (IOException | RuntimeException error) {
            if (archive != null) closeArchive(archive);
            fail(slot, error);
        }
    }

    private static void discardLoading(Slot slot) {
        var pending = slot.loading;
        slot.loading = null;
        if (pending != null) pending.whenComplete((archive, failure) -> {
            if (archive != null) closeArchive(archive);
        });
    }

    private static void dispose(Slot slot) {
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
                case QUEUED, IMPORTING, FAILED -> 0;
                case PREPARING -> 75;
                case READY -> completeTicks-- > 0 ? LobbyMapResetRules.COMPLETE : LobbyMapResetRules.INACTIVE;
                default -> LobbyMapResetRules.INACTIVE;
            };
        }
        LobbyMapResetComponent.KEY.get(server.getScoreboard()).setProgress(value, slot == null ? -1 : slot.loadDurationMillis);
    }

    private static void fail(Slot slot, Throwable error) {
        boolean running = slot.runtime != null && !slot.runtime.frozen()
                && GameWorldComponent.KEY.get(slot.runtime.world()).getGameStatus() != GameWorldComponent.GameStatus.INACTIVE;
        slot.phase = running ? Phase.ACTIVE : Phase.FAILED;
        if (!running) discardLoading(slot);
        slot.failure = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        SparkDLC.LOGGER.error("Slime map preparation failed for {}; the original map and previous template are retained", id(slot.key), error);
        // The failure must reach players wherever they are: the logical source world may not
        // even exist, so the broadcast goes to every online player instead of one world's list.
        MinecraftServer server = owner;
        if (server != null) announceAll(server, "message.sparkdlc.slime_map.failed", "The map template could not be prepared. Ask an administrator to retry or select another map.");
        if (waitingStart != null && waitingStart.source().equals(slot.key)) cancelPendingStart();
    }

    private static void announce(ServerWorld world, String key, String fallback) {
        Text text = Text.translatableWithFallback(key, fallback).formatted(Formatting.YELLOW);
        for (var player : world.getPlayers()) player.sendMessage(text, true);
    }

    private static void announceAll(MinecraftServer server, String key, String fallback) {
        Text text = Text.translatableWithFallback(key, fallback).formatted(Formatting.YELLOW);
        for (var player : server.getPlayerManager().getPlayerList()) player.sendMessage(text, true);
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
            player.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
            var spawn = MapVariablesWorldComponent.KEY.get(destination).getSpectatorSpawnPos();
            player.teleport(destination, spawn.pos.x, spawn.pos.y, spawn.pos.z, spawn.yaw, spawn.pitch);
            var lobby = player.getServer().getOverworld();
            var durable = lobbySpawn(lobby);
            player.setSpawnPoint(lobby.getRegistryKey(), net.minecraft.util.math.BlockPos.ofFloored(durable.pos), durable.yaw, true, false);
        }
        dev.doctor4t.wathe.compat.TrainVoicePlugin.resetPlayer(player.getUuid());
        player.getInventory().clear();
    }

    /** SERVER_STOPPING: release snapshots before vanilla flushes worlds, and give saved players a durable lobby. */
    public static void stop(MinecraftServer server) {
        if (owner != server) return;
        SlimeMapImports.stop(server);
        SlimeMapEdits.onStop(server);
        cancelPendingStart();
        stopping = true;
        if (saving != null) saving.capture().close();
        SlimeChunkIo.releaseSnapshots();
        for (Slot slot : MAPS.values()) {
            discardLoading(slot);
            if (slot.runtime != null) {
                for (var player : new ArrayList<>(slot.runtime.world().getPlayers())) moveToLobby(player, server.getOverworld());
                dispose(slot);
            }
            if (slot.saveResult != null) slot.saveResult.completeExceptionally(new IOException("Server is stopping"));
        }
        if (io != null) io.shutdownNow();
        waitingStart = null;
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
        dispatching = false;
        completeTicks = 0;
    }

    private static String id(RegistryKey<World> key) { return key.getValue().toString(); }
    private record Start(RegistryKey<World> source, GameMode mode, MapEffect effect, int time) { }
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
        @Nullable NativeSlimeWorld runtime;
        @Nullable Set<UUID> startPlayers;
        volatile @Nullable CompletableFuture<SlimeTemplateStore.Archive> loading;
        @Nullable CompletableFuture<SlimeTemplateStore.Published> saveResult;
        Slot(RegistryKey<World> key) { this.key = key; }
    }
}
