package dev.caecorthus.sparkdlc.navigation;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.AbilityLocks;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowSessions;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperControlComponent;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.caecorthus.sparkdlc.viewpoint.RemoteViewpoint;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.TaskComplete;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;

/** Owner-only task navigation. Every world read and every work unit runs on the server thread. */
public final class TaskNavigationService {
    private static final long SEARCH_NANOS_PER_TICK = 2_000_000L;
    private static final int WORK_PER_TICK = 4096;
    private static final int MAX_LIVE_QUERIES = 8;
    private static final int MAX_BACKGROUND_QUERIES = 2;
    private static final int TARGET_CHECK_INTERVAL = 40;
    /** Keep a locally walkable join instead of rebuilding after a couple of off-centre steps. */
    private static final double DEVIATION_SQUARED = 16.0;
    private static final Set<AbilityLocks.Lock> MOVEMENT_LOCKS = AbilityLocks.of(
            AbilityLocks.Lock.ENGINEER_STUN, AbilityLocks.Lock.CONTROL_EXPERT_STUN,
            AbilityLocks.Lock.TAOTIE_DAZE, AbilityLocks.Lock.SWALLOWED, AbilityLocks.Lock.LAST_STAND_PENDING);
    private static final NavigationScheduler<Object> WORK = new NavigationScheduler<>(System::nanoTime);
    private static final Map<ServerWorld, NavigationWorld> WORLDS = new IdentityHashMap<>();
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, ToggleRequest> TOGGLES = new HashMap<>();
    private static final Map<ServerWorld, Map<BlockPos, DoorState>> DOOR_STATES = new IdentityHashMap<>();
    private static final Map<ServerWorld, Set<BlockPos>> DOOR_CHANGES = new IdentityHashMap<>();
    private static final Map<ServerWorld, Long> DOOR_REVISIONS = new IdentityHashMap<>();
    private static boolean registered;
    private static int liveQueries;
    private static int backgroundQueries;

    private TaskNavigationService() {}

    private record ToggleRequest(ServerPlayerEntity player, boolean enabled, long round, int request) {}
    private enum Stage { FIXED, SAME_TASK, ANY }
    private record Progress(double squaredDistance, Vec3d point, int segment, double arc) {}
    private record TargetIdentity(PlayerMoodComponent.Task task, BlockPos point) {}
    private record ProposedRoute(NavigationWorld.Goal goal, Object taskInstance, List<Vec3d> points,
                                 double[] cumulative, NavigationRouteAccess access, long geometry, int revision) {}

    private record DoorState(boolean open, boolean jammed, boolean blasted, String key) {
        boolean matches(dev.doctor4t.wathe.block_entity.DoorBlockEntity door) {
            return open == door.isOpen() && jammed == door.isJammed() && blasted == door.isBlasted()
                    && java.util.Objects.equals(key, door.getKeyName());
        }
    }

    private static final class Session {
        ServerPlayerEntity player;
        long lastResyncTick = Long.MIN_VALUE;
        final NavigationControl control = new NavigationControl();
        final Object[] taskInstances = new Object[PlayerMoodComponent.Task.values().length];
        ServerWorld world;
        NavigationWorld cache;
        NavigationWorld.Goal goal;
        Object goalTaskInstance;
        EnumSet<PlayerMoodComponent.Task> tasks = EnumSet.noneOf(PlayerMoodComponent.Task.class);
        long conditions;
        long geometryConditions;
        long queryConditions;
        long queryDoorRevision;
        long workToken;
        boolean probe;
        boolean backgroundSlot;
        boolean probeWanted;
        boolean accessDirty;
        long nextProbeTick;
        Vec3d lastProbe = Vec3d.ZERO;
        NavigationRouteAccess routeAccess;
        NavigationRouteAccess.Builder buildingAccess;
        double buildArc;
        ProposedRoute proposal;
        final NavigationTargetChoice<TargetIdentity> targetChoice = new NavigationTargetChoice<>();
        long request;
        int queryRevision;
        int waitingRevision = -1;
        Stage stage = Stage.ANY;
        NavigationWorld.Query query;
        NavigationSearch search;
        boolean slot;
        boolean scheduled;
        boolean refresh = true;
        Vec3d lastAttempt = Vec3d.ZERO;
        List<Long> cells;
        int buildEdge;
        ArrayList<Vec3d> building;
        List<Vec3d> route = List.of();
        double[] cumulative = new double[0];
        Box routeBounds;
        int windowStart;
        int sequence;
        NavigationStatus sentStatus;
        boolean sentEnabled;
        List<Vec3d> sentRoute;
        NavigationWorld.Goal sentGoal;
        int sentWindow = -1;
        long sentRound = Long.MIN_VALUE;
        int sentRequest;

        Session(ServerPlayerEntity player) {
            this.player = player;
            this.world = player.getServerWorld();
        }
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(TaskNavigationService::tick);
        ResetPlayer.EVENT.register(player -> {
            if (player instanceof ServerPlayerEntity serverPlayer) resetPlayer(serverPlayer);
        });
        TaskComplete.EVENT.register((player, task) -> {
            Session session = SESSIONS.get(player.getUuid());
            if (session != null && session.control.enabled() && session.goal != null && session.goal.task() == task) {
                invalidate(session, false);
            }
        });
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) resetWorld(serverWorld);
        });
        GameEvents.ON_WIN_DETERMINED.register((world, game, status, winner) -> {
            if (world instanceof ServerWorld serverWorld) resetWorld(serverWorld);
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) resetWorld(serverWorld);
        });
        ServerDisconnectCleanup.register((player, server) -> {
            Session current = SESSIONS.get(player.getUuid());
            if (current != null && current.player == player) removePlayer(player.getUuid());
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            Session session = SESSIONS.get(oldPlayer.getUuid());
            if (session != null && session.player == oldPlayer) rebindPlayer(session, newPlayer);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> joined(handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> resetPlayer(player));
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> chunkChanged(world, chunk.getPos()));
        ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> chunkChanged(world, chunk.getPos()));
        ServerWorldEvents.UNLOAD.register((server, world) -> resetWorld(world));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            WORK.clear();
            TOGGLES.clear();
            SESSIONS.clear();
            WORLDS.clear();
            DOOR_STATES.clear();
            DOOR_CHANGES.clear();
            DOOR_REVISIONS.clear();
            liveQueries = 0;
            backgroundQueries = 0;
        });
    }

    private static void joined(ServerPlayerEntity player) {
        removePlayer(player.getUuid());
        Session session = new Session(player);
        SESSIONS.put(player.getUuid(), session);
        publish(session, true);
    }

    /** Rebinds an entity, not a connection: its authoritative epoch never returns to one. */
    private static void rebindPlayer(Session session, ServerPlayerEntity player) {
        if (session.player == player) return;
        dropWork(session);
        session.player = player;
        session.world = player.getServerWorld();
        session.goal = null;
        session.goalTaskInstance = null;
        session.tasks.clear();
        session.cache = null;
        session.conditions = 0;
        session.geometryConditions = 0;
        session.waitingRevision = -1;
        session.control.rebind();
        session.control.available(canGuide(player));
        session.refresh = session.control.enabled();
        session.lastResyncTick = Long.MIN_VALUE;
        publish(session, true);
    }

    private static void resynchronize(Session session) {
        long tick = session.world.getServer().getTicks();
        if (session.lastResyncTick != Long.MIN_VALUE && tick - session.lastResyncTick < 20) return;
        session.lastResyncTick = tick;
        publish(session, true);
    }

    public static void setEnabled(ServerPlayerEntity player, TaskNavigationPackets.Toggle toggle) {
        if (player.getServerWorld().getServer().getPlayerManager().getPlayer(player.getUuid()) != player
                || !ServerPlayNetworking.canSend(player, TaskNavigationPackets.Snapshot.ID)) return;
        TOGGLES.put(player.getUuid(), new ToggleRequest(player, toggle.enabled(), toggle.round(), toggle.request()));
    }

    private static void applyToggles() {
        if (TOGGLES.isEmpty()) return;
        List<ToggleRequest> requests = List.copyOf(TOGGLES.values());
        TOGGLES.clear();
        for (ToggleRequest request : requests) {
            ServerPlayerEntity player = request.player();
            if (player.getServerWorld().getServer().getPlayerManager().getPlayer(player.getUuid()) != player) continue;
            Session session = SESSIONS.computeIfAbsent(player.getUuid(), uuid -> new Session(player));
            rebindPlayer(session, player);
            boolean enabled = request.enabled() && active(player.getServerWorld());
            boolean previous = session.control.enabled();
            if (!session.control.accept(request.round(), request.request(), enabled)) {
                if (request.round() != session.control.round()) resynchronize(session);
                continue;
            }
            if (previous != enabled || enabled) {
                dropWork(session);
                session.goal = null;
                session.goalTaskInstance = null;
                session.tasks.clear();
                session.world = player.getServerWorld();
                session.refresh = enabled;
                session.control.available(canGuide(player));
            }
            publish(session, true);
        }
    }

    private static void tick(MinecraftServer server) {
        applyToggles();
        flushDoorChanges();
        Set<NavigationWorld> activeMaps = new HashSet<>();
        for (Session session : SESSIONS.values()) {
            if (session.sentStatus == null) publish(session);
            if (!session.control.enabled()) continue;
            if (session.player.getServerWorld() != session.world || !active(session.world)) {
                stop(session);
                continue;
            }
            if (session.control.available(canGuide(session.player))) {
                dropWork(session);
                session.refresh = true;
                publish(session);
            }
            if (session.control.status() == NavigationStatus.PAUSED) continue;
            if (session.accessDirty || session.refresh && (session.cache == null || session.cache.ready())
                    || Math.floorMod(server.getTicks() + session.player.getId(), 5) == 0) {
                refresh(session);
            }
            if (session.cache != null && !session.tasks.isEmpty()) activeMaps.add(session.cache);
        }
        for (NavigationWorld cache : WORLDS.values()) {
            if (activeMaps.contains(cache) && !cache.ready()) {
                WORK.submit(cache, () -> {
                    try {
                        return cache.prepare();
                    } catch (RuntimeException failure) {
                        SparkDLC.LOGGER.error("Task navigation map preparation failed", failure);
                        for (Session session : SESSIONS.values()) if (session.cache == cache) stop(session);
                        return true;
                    }
                });
            } else if (!activeMaps.contains(cache)) {
                WORK.cancel(cache);
            }
        }
        WORK.run(WORK_PER_TICK, System.nanoTime() + SEARCH_NANOS_PER_TICK);
    }

    private static long doorRevision(ServerWorld world) {
        return DOOR_REVISIONS.getOrDefault(world, 0L);
    }

    private static void markDoorChanged(ServerWorld world, BlockPos pos) {
        DOOR_CHANGES.computeIfAbsent(world, ignored -> new HashSet<>()).add(pos.toImmutable());
    }

    /** Coalesces the final state of a door within the tick before validating any follower. */
    private static void flushDoorChanges() {
        for (var change : DOOR_CHANGES.entrySet()) {
            ServerWorld world = change.getKey();
            DOOR_REVISIONS.put(world, doorRevision(world) + 1);
            for (Session session : SESSIONS.values()) {
                if (session.world != world || !session.control.enabled()) continue;
                session.probeWanted = true;
                if (session.routeAccess != null) {
                    for (BlockPos pos : change.getValue()) {
                        if (session.routeAccess.containsDoor(world, pos)) {
                            session.accessDirty = true;
                            break;
                        }
                    }
                }
                if (session.route.isEmpty()) session.refresh = true;
            }
        }
        DOOR_CHANGES.clear();
    }

    private static void cancelPendingSearch(Session session) {
        WORK.cancel(session.player.getUuid());
        session.workToken++;
        session.scheduled = false;
        releaseQuery(session);
    }

    private static boolean canProbe(Session session) {
        long tick = session.world.getServer().getTicks();
        return session.goal != null && session.proposal == null && !session.scheduled && session.query == null
                && tick >= session.nextProbeTick
                && (session.probeWanted || session.player.squaredDistanceTo(session.lastProbe) >= 9.0);
    }

    /** A prepared alternate route waits for stable savings without hiding the current route. */
    private static boolean tryProposal(Session session, Progress oldProgress) {
        ProposedRoute proposal = session.proposal;
        if (proposal == null) return false;
        ServerPlayerEntity player = session.player;
        if (proposal.revision() != session.cache.revision()
                || proposal.geometry() != session.cache.geometryContextKey(player)
                || !session.tasks.contains(proposal.goal().task())
                || taskInstance(player, proposal.goal().task()) != proposal.taskInstance()
                || !session.world.isChunkLoaded(proposal.goal().point())
                || !session.cache.valid(player, proposal.goal())) {
            session.proposal = null;
            session.targetChoice.clear();
            return false;
        }
        Progress candidateProgress = progress(player.getPos(), proposal.points());
    if (!proposal.access().permits(player, session.world, candidateProgress.arc())) {
        session.proposal = null;
        session.targetChoice.clear();
        session.probeWanted = true;
        return false;
    }
    if (candidateProgress.squaredDistance() > DEVIATION_SQUARED
            || !session.cache.connects(player, candidateProgress.point())) {
            session.proposal = null;
            session.probeWanted = true;
            session.nextProbeTick = Math.min(session.nextProbeTick, session.world.getServer().getTicks() + 5L);
            return false;
        }
        double oldDistance = Math.max(0, session.cumulative[session.cumulative.length - 1] - oldProgress.arc());
        double newDistance = Math.max(0, proposal.cumulative()[proposal.cumulative().length - 1] - candidateProgress.arc());
    boolean ready = session.targetChoice.observe(new TargetIdentity(proposal.goal().task(), proposal.goal().point()),
            oldDistance, newDistance, session.world.getServer().getTicks());
        if (!session.targetChoice.pending()) session.proposal = null;
        if (!ready) return false;
        commitRoute(session, proposal, candidateProgress);
        return true;
    }

    private static void commitRoute(Session session, ProposedRoute proposal, Progress current) {
        session.goal = proposal.goal();
        session.goalTaskInstance = proposal.taskInstance();
        session.route = proposal.points();
        session.cumulative = proposal.cumulative();
        session.routeAccess = proposal.access();
        session.geometryConditions = proposal.geometry();
        session.conditions = session.cache.contextKey(session.player);
        session.accessDirty = false;
        session.windowStart = 0;
        session.routeBounds = remainingBounds(session, current);
        session.proposal = null;
        session.targetChoice.clear();
        session.probeWanted = false;
        session.lastProbe = session.player.getPos();
        session.nextProbeTick = session.world.getServer().getTicks() + TARGET_CHECK_INTERVAL;
        session.control.publish(session.control.generation(), session.cache.arrived(session.player, session.goal)
                ? NavigationStatus.ARRIVED : NavigationStatus.FOLLOWING);
        publish(session);
    }

    private static void refresh(Session session) {
        ServerPlayerEntity player = session.player;
        EnumSet<PlayerMoodComponent.Task> tasks = NavigationWorld.tasks(player);
        if (tasks.isEmpty()) {
            if (session.control.status() != NavigationStatus.IDLE || !session.route.isEmpty() || session.scheduled) {
                dropWork(session);
                session.goal = null;
                session.goalTaskInstance = null;
                session.tasks = tasks;
                session.control.publish(session.control.generation(), NavigationStatus.IDLE);
                publish(session);
            }
            session.refresh = false;
            return;
        }
        Box area = MapVariablesWorldComponent.KEY.get(session.world).getPlayArea();
        if (area == null) {
            session.control.publish(session.control.generation(), NavigationStatus.NO_ROUTE);
            publish(session);
            session.refresh = false;
            return;
        }
        NavigationWorld cache = WORLDS.get(session.world);
        if (cache == null || !area.equals(cache.area())) {
            if (cache != null) WORK.cancel(cache);
            cache = new NavigationWorld(session.world, area);
            WORLDS.put(session.world, cache);
        }
        if (session.cache != cache) {
            invalidate(session, false);
            session.cache = cache;
        }
        boolean changedTasks = !tasks.equals(session.tasks);
        session.tasks = tasks;
        if (session.goal != null && (!tasks.contains(session.goal.task())
                || session.goalTaskInstance != taskInstance(player, session.goal.task()))) {
            invalidate(session, false);
        }
        long geometry = cache.geometryContextKey(player);
        long conditions = cache.contextKey(player);
        if (session.geometryConditions != 0 && geometry != session.geometryConditions) {
            invalidate(session, true);
        } else if (conditions != session.conditions) {
            cancelPendingSearch(session);
            session.accessDirty = true;
            session.probeWanted = true;
            session.refresh = true;
        }
        session.geometryConditions = geometry;
        session.conditions = conditions;
    if (session.goal != null && session.world.isChunkLoaded(session.goal.point()) && !cache.valid(player, session.goal)) {
        invalidate(session, false);
    }
        if (session.query != null && (session.queryRevision != cache.revision()
                || session.queryDoorRevision != doorRevision(session.world) || changedTasks)) {
            cancelPendingSearch(session);
            session.refresh = true;
        }
        if (!session.route.isEmpty()) {
            Progress current = progress(player.getPos(), session.route);
            boolean connected = current.squaredDistance() <= DEVIATION_SQUARED
                    && (!(player.isOnGround() || player.isClimbing()) || cache.connects(player, current.point()));
            boolean permitted = !session.accessDirty || session.routeAccess == null
                    || session.routeAccess.permits(player, session.world, current.arc());
            if (!connected || !permitted) {
                invalidate(session, true);
            } else {
                session.accessDirty = false;
                session.routeBounds = remainingBounds(session, current);
                session.control.publish(session.control.generation(), cache.arrived(player, session.goal)
                        ? NavigationStatus.ARRIVED : NavigationStatus.FOLLOWING);
                if (current.segment() - session.windowStart > TaskNavigationPackets.MAX_PATH_POINTS / 2) {
                    session.windowStart = Math.max(0, current.segment() - 1);
                }
                if (tryProposal(session, current)) {
                    session.refresh = false;
                    return;
                }
                publish(session);
                if (canProbe(session)) enqueue(session, true);
                session.refresh = false;
                return;
            }
        }
        boolean moved = player.squaredDistanceTo(session.lastAttempt)
                >= (session.control.status() == NavigationStatus.NO_ROUTE ? 64.0 : 4.0);
        if (!session.scheduled && session.query == null
                && (session.refresh || changedTasks || moved || session.waitingRevision != cache.revision())) {
            session.waitingRevision = cache.revision();
            if (!cache.ready()) {
                session.refresh = true;
                session.control.publish(session.control.generation(), NavigationStatus.SEARCHING);
                publish(session);
                return;
            }
            enqueue(session);
        }
        session.refresh = false;
    }

    private static void enqueue(Session session) {
        enqueue(session, false);
    }

    private static void enqueue(Session session, boolean background) {
        cancelPendingSearch(session);
        session.probe = background;
        if (!background) session.control.invalidate();
        session.request = session.control.generation();
    session.stage = background ? Stage.SAME_TASK : session.goal == null ? Stage.ANY : Stage.FIXED;
    session.lastAttempt = session.player.getPos();
        if (background) {
            session.probeWanted = false;
            session.lastProbe = session.player.getPos();
            session.nextProbeTick = session.world.getServer().getTicks() + TARGET_CHECK_INTERVAL;
        }
        session.waitingRevision = session.cache.revision();
        session.scheduled = true;
        long token = ++session.workToken;
        if (!background) publish(session);
        WORK.submit(session.player.getUuid(), () -> {
            if (session.workToken != token) return true;
            boolean done = advance(session);
            if (done && session.workToken == token) session.scheduled = false;
            return done;
        }, background);
    }

    private static boolean advance(Session session) {
        if (!session.control.enabled() || session.control.generation() != session.request
                || session.control.status() == NavigationStatus.PAUSED || !active(session.world)) {
            releaseQuery(session);
            return true;
        }
        try {
            if (WORLDS.get(session.world) != session.cache
                    || !session.cache.area().equals(MapVariablesWorldComponent.KEY.get(session.world).getPlayArea())) {
                invalidate(session, false);
                return true;
            }
            if (!session.cache.ready()) return false;
            if (session.query == null) {
                if (liveQueries >= MAX_LIVE_QUERIES || session.probe && backgroundQueries >= MAX_BACKGROUND_QUERIES) return false;
                EnumSet<PlayerMoodComponent.Task> tasks = session.stage == Stage.ANY || session.goal == null
                        ? session.tasks.clone() : EnumSet.of(session.goal.task());
                session.query = session.cache.query(session.player, tasks, session.stage == Stage.FIXED ? session.goal : null);
                session.queryRevision = session.cache.revision();
                session.queryDoorRevision = doorRevision(session.world);
                session.queryConditions = session.cache.contextKey(session.player);
                session.slot = true;
                session.backgroundSlot = session.probe;
                liveQueries++;
                if (session.backgroundSlot) backgroundQueries++;
                if (session.query.start() == Long.MIN_VALUE) return waitForTerrain(session);
                for (PlayerMoodComponent.Task task : PlayerMoodComponent.Task.values()) {
                    session.taskInstances[task.ordinal()] = taskInstance(session.player, task);
                }
                session.search = new NavigationSearch(session.query, session.query.start());
            }
        if (session.queryRevision != session.cache.revision()
                || session.queryDoorRevision != doorRevision(session.world)) {
                cancelPendingSearch(session);
                session.refresh = true;
                return true;
            }
            if (session.building != null) return buildRoute(session);
            NavigationSearch.State state = session.search.advance(1);
            if (state == NavigationSearch.State.SEARCHING) return false;
            if (state == NavigationSearch.State.WAITING_FOR_TERRAIN) return waitForTerrain(session);
            if (state == NavigationSearch.State.UNREACHABLE) {
                releaseQuery(session);
                if (session.probe) return true;
                if (session.stage == Stage.FIXED) { session.stage = Stage.SAME_TASK; return false; }
                if (session.stage == Stage.SAME_TASK) { session.stage = Stage.ANY; return false; }
                session.control.publish(session.request, NavigationStatus.NO_ROUTE);
                session.waitingRevision = session.cache.revision();
                publish(session);
                return true;
            }
            session.cells = session.search.path();
            session.buildEdge = 0;
            session.buildArc = 0;
            session.buildingAccess = new NavigationRouteAccess.Builder();
            session.building = new ArrayList<>();
            appendPoint(session.building, session.query.position(session.cells.getFirst()));
            return false;
        } catch (RuntimeException failure) {
            SparkDLC.LOGGER.error("Task navigation request failed for {}", session.player.getUuid(), failure);
            if (session.probe && !session.route.isEmpty()) {
                cancelPendingSearch(session);
            } else {
                stop(session);
            }
            return true;
        }
    }

    private static boolean buildRoute(Session session) {
        if (session.buildEdge + 1 < session.cells.size()) {
            long from = session.cells.get(session.buildEdge);
            long to = session.cells.get(session.buildEdge + 1);
            List<Vec3d> samples = session.query.segment(from, to);
            if (samples.isEmpty()) throw new IllegalStateException("Navigation edge lost traversability");
            double fromArc = session.buildArc;
            for (Vec3d point : samples) {
                session.buildArc += session.building.getLast().distanceTo(point);
                appendPoint(session.building, point);
            }
            session.buildingAccess.include(session.query.doorways(from, to), session.query.doorLeafPositions(from, to),
                fromArc, session.buildArc);
            session.buildEdge++;
            return false;
        }
        NavigationWorld.Goal goal = session.query.goal();
        if (goal == null || !NavigationWorld.tasks(session.player).contains(goal.task())
                || session.taskInstances[goal.task().ordinal()] != taskInstance(session.player, goal.task())
                || session.queryConditions != session.cache.contextKey(session.player) || !session.cache.valid(session.player, goal)) {
            if (session.probe && !session.route.isEmpty()) cancelPendingSearch(session); else invalidate(session, false);
            return true;
        }
        List<Vec3d> route = List.copyOf(session.building);
        double[] cumulative = new double[route.size()];
        for (int i = 1; i < route.size(); i++) cumulative[i] = cumulative[i - 1] + route.get(i - 1).distanceTo(route.get(i));
        Progress current = progress(session.player.getPos(), route);
        if (current.squaredDistance() > DEVIATION_SQUARED
                || (session.player.isOnGround() || session.player.isClimbing())
                && !session.cache.connects(session.player, current.point())) {
            if (session.probe && !session.route.isEmpty()) {
                cancelPendingSearch(session);
                session.probeWanted = true;
            } else {
                invalidate(session, true);
            }
            return true;
        }
        boolean background = session.probe;
        ProposedRoute proposal = new ProposedRoute(goal, taskInstance(session.player, goal.task()), route, cumulative,
                session.buildingAccess.build(), session.cache.geometryContextKey(session.player), session.cache.revision());
        releaseQuery(session);
    if (background) {
        session.proposal = proposal;
        tryProposal(session, progress(session.player.getPos(), session.route));
    } else {
        boolean rebasedPinnedTarget = session.stage == Stage.FIXED;
        commitRoute(session, proposal, current);
        // Rebasing to the old point must not consume the movement-triggered nearer-point check.
        if (rebasedPinnedTarget) session.probeWanted = true;
    }
    return true;
}

    private static void appendPoint(ArrayList<Vec3d> points, Vec3d point) {
        if (!points.isEmpty() && points.getLast().squaredDistanceTo(point) < 1.0e-8) return;
        if (points.size() >= 2) {
            Vec3d a = points.get(points.size() - 2);
            Vec3d b = points.getLast();
            Vec3d before = b.subtract(a);
            Vec3d after = point.subtract(b);
            if (before.dotProduct(after) >= 0 && before.crossProduct(after).lengthSquared() < 1.0e-10) {
                points.set(points.size() - 1, point);
                return;
            }
        }
        points.add(point);
    }

    private static boolean waitForTerrain(Session session) {
        session.waitingRevision = session.cache.revision();
        boolean background = session.probe;
        releaseQuery(session);
        if (!background) {
            session.control.publish(session.request, NavigationStatus.SEARCHING);
            publish(session);
        }
        return true;
    }

    private static Object taskInstance(ServerPlayerEntity player, PlayerMoodComponent.Task task) {
        return PlayerMoodComponent.KEY.get(player).tasks.get(task);
    }

    private static boolean active(ServerWorld world) {
        return GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE;
    }

    private static boolean canGuide(ServerPlayerEntity player) {
        return active(player.getServerWorld()) && GameFunctions.isPlayerPlayingAndAlive(player)
                && !player.isSpectator() && !player.isCreative() && !player.isSleeping() && !player.hasVehicle()
                && player.getCameraEntity() == player && RemoteViewpoint.anchorOf(player) == null
                && !BlindRules.isBlind(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))
                && !player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS)
                && !SparkRoleApi.isWraithActive(player) && !AbilityLocks.isLocked(player, MOVEMENT_LOCKS)
                && !SeekerRemoteSessionService.isLocked(player) && !BlackRavenCrowSessions.isActive(player)
                && !KidnapperControlComponent.KEY.get(player).isControlled()
                && !HunterPlayerComponent.KEY.get(player).isRooted();
    }

    private static void invalidate(Session session, boolean keepGoal) {
        dropWork(session);
        if (!keepGoal) { session.goal = null; session.goalTaskInstance = null; }
        session.control.invalidate();
        session.refresh = true;
        publish(session);
    }

    private static void dropWork(Session session) {
        cancelPendingSearch(session);
        session.route = List.of();
        session.cumulative = new double[0];
        session.routeAccess = null;
        session.routeBounds = null;
        session.windowStart = 0;
        session.proposal = null;
        session.targetChoice.clear();
        session.probe = false;
        session.probeWanted = false;
        session.accessDirty = false;
    }

    private static void releaseQuery(Session session) {
        if (session.slot) {
            liveQueries--;
            if (session.backgroundSlot) backgroundQueries--;
            session.slot = false;
            session.backgroundSlot = false;
        }
        session.query = null;
        session.search = null;
        session.cells = null;
        session.building = null;
        session.buildingAccess = null;
        session.buildArc = 0;
        java.util.Arrays.fill(session.taskInstances, null);
    }

    private static void publish(Session session) {
        publish(session, false);
    }

    private static void publish(Session session, boolean force) {
        NavigationStatus status = session.control.status();
        if (!force && session.sentStatus == status && session.sentEnabled == session.control.enabled()
                && session.sentRoute == session.route && session.sentGoal == session.goal && session.sentWindow == session.windowStart
                && session.sentRound == session.control.round() && session.sentRequest == session.control.requestId()) return;
        if (!ServerPlayNetworking.canSend(session.player, TaskNavigationPackets.Snapshot.ID)) return;
        session.sentStatus = status;
        session.sentEnabled = session.control.enabled();
        session.sentRoute = session.route;
        session.sentGoal = session.goal;
        session.sentWindow = session.windowStart;
        session.sentRound = session.control.round();
        session.sentRequest = session.control.requestId();
        int from = Math.min(session.windowStart, session.route.size());
        int to = Math.min(session.route.size(), from + TaskNavigationPackets.MAX_PATH_POINTS);
        List<Vec3d> path = session.route.subList(from, to);
        float distance = session.cumulative.length == 0 ? 0
                : (float) (session.cumulative[session.cumulative.length - 1] - session.cumulative[from]);
        ServerPlayNetworking.send(session.player, new TaskNavigationPackets.Snapshot(
                session.world.getRegistryKey().getValue(), session.control.round(), session.control.requestId(),
                ++session.sequence, session.control.enabled(), status,
                session.goal == null ? -1 : session.goal.task().ordinal(), session.goal == null ? BlockPos.ORIGIN : session.goal.point(),
                distance, path));
    }

    private static Progress progress(Vec3d position, List<Vec3d> path) {
        if (path.isEmpty()) return new Progress(Double.POSITIVE_INFINITY, position, 0, 0);
        if (path.size() == 1) return new Progress(position.squaredDistanceTo(path.getFirst()), path.getFirst(), 0, 0);
        double nearest = Double.POSITIVE_INFINITY;
        double px = path.getFirst().x, py = path.getFirst().y, pz = path.getFirst().z;
        int segment = 0;
        double traversed = 0, arc = 0;
        for (int i = 0; i + 1 < path.size(); i++) {
            Vec3d a = path.get(i);
            Vec3d b = path.get(i + 1);
            double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
            double squaredLength = dx * dx + dy * dy + dz * dz;
            double length = Math.sqrt(squaredLength);
            double t = squaredLength == 0 ? 0 : Math.clamp(((position.x - a.x) * dx + (position.y - a.y) * dy
                    + (position.z - a.z) * dz) / squaredLength, 0.0, 1.0);
            double x = a.x + t * dx, y = a.y + t * dy, z = a.z + t * dz;
            double ex = position.x - x, ey = position.y - y, ez = position.z - z;
            double squared = ex * ex + ey * ey + ez * ez;
            if (squared < nearest) {
                nearest = squared;
                px = x; py = y; pz = z;
                segment = i;
                arc = traversed + length * t;
            }
            traversed += length;
        }
        return new Progress(nearest, new Vec3d(px, py, pz), segment, arc);
    }

    /** Only the remaining route can be invalidated by a door closing behind a walking player. */
    private static Box remainingBounds(Session session, Progress progress) {
        Vec3d actual = session.player.getPos();
        Vec3d start = progress.point();
        double minX = Math.min(actual.x, start.x), minY = Math.min(actual.y, start.y), minZ = Math.min(actual.z, start.z);
        double maxX = Math.max(actual.x, start.x), maxY = Math.max(actual.y, start.y), maxZ = Math.max(actual.z, start.z);
        for (int i = progress.segment() + 1; i < session.route.size(); i++) {
            Vec3d point = session.route.get(i);
            minX = Math.min(minX, point.x); minY = Math.min(minY, point.y); minZ = Math.min(minZ, point.z);
            maxX = Math.max(maxX, point.x); maxY = Math.max(maxY, point.y); maxZ = Math.max(maxZ, point.z);
        }
        double width = Math.max(0.3, session.player.getWidth() * 0.5) + 0.1;
        return new Box(minX, minY, minZ, maxX, maxY, maxZ).expand(width, Math.max(2.0, session.player.getHeight()), width);
    }

    public static void onBlockChanged(ServerWorld world, BlockPos pos, BlockState before, BlockState after) {
        if (!world.getServer().isOnThread()) {
            BlockPos saved = pos.toImmutable();
            world.getServer().execute(() -> onBlockChanged(world, saved, before, after));
            return;
        }
        NavigationWorld cache = WORLDS.get(world);
        if (cache == null) return;
        boolean beforeDoor = NavigationDoorAccess.isDoorBlock(before);
        boolean afterDoor = NavigationDoorAccess.isDoorBlock(after);
        if (beforeDoor || afterDoor) {
            markDoorChanged(world, pos);
            if ((beforeDoor || before.isAir()) && (afterDoor || after.isAir())) {
                if (before.getBlock() != after.getBlock()) {
                    Map<BlockPos, DoorState> states = DOOR_STATES.get(world);
                    if (states != null) states.remove(pos);
                }
                return;
            }
        }
        boolean geometry = before.getBlock() != after.getBlock() || before != after
                && !before.getCollisionShape(world, pos).getBoundingBoxes().equals(after.getCollisionShape(world, pos).getBoundingBoxes());
        if (!geometry) {
            onPoiChanged(world, pos);
            return;
        }
        cache.invalidate(pos);
        Box changed = new Box(pos);
        for (Session session : SESSIONS.values()) {
            if (session.world != world || !session.control.enabled()) continue;
            if (session.routeBounds != null && session.routeBounds.intersects(changed)) {
                invalidate(session, true);
            } else {
                if (session.query != null) cancelPendingSearch(session);
                session.refresh = session.route.isEmpty();
                session.probeWanted = true;
            }
        }
    }

    public static void onPoiChanged(ServerWorld world, BlockPos pos) {
        if (!world.getServer().isOnThread()) {
            BlockPos saved = pos.toImmutable();
            world.getServer().execute(() -> onPoiChanged(world, saved));
            return;
        }
        NavigationWorld cache = WORLDS.get(world);
        if (cache == null) return;
        if (world.isChunkLoaded(pos) && world.getBlockEntity(pos) instanceof dev.doctor4t.wathe.block_entity.DoorBlockEntity entity) {
            Map<BlockPos, DoorState> states = DOOR_STATES.computeIfAbsent(world, key -> new HashMap<>());
            DoorState previous = states.get(pos);
            if (previous != null && previous.matches(entity)) return;
            states.put(pos.toImmutable(), new DoorState(entity.isOpen(), entity.isJammed(), entity.isBlasted(), entity.getKeyName()));
            markDoorChanged(world, pos);
            return;
        }
        if (!cache.refreshContents(pos)) return;
        for (Session session : SESSIONS.values()) {
            if (session.world != world || !session.control.enabled()) continue;
        if (session.goal != null && session.goal.point().getSquaredDistance(pos) <= 4
                && !cache.valid(session.player, session.goal)) {
            invalidate(session, false);
        } else {
                if (session.query != null) cancelPendingSearch(session);
                session.refresh = session.route.isEmpty();
                session.probeWanted = true;
            }
        }
    }

    private static void chunkChanged(ServerWorld world, ChunkPos pos) {
        NavigationWorld cache = WORLDS.get(world);
        if (cache != null) cache.invalidateChunk(pos);
        for (Session session : SESSIONS.values()) {
            if (session.world == world && session.control.enabled()) {
            session.probeWanted = true;
            if (session.routeAccess != null) session.accessDirty = true;
        }
        }
    }

    private static void resetPlayer(ServerPlayerEntity player) {
        ToggleRequest pending = TOGGLES.get(player.getUuid());
        if (pending != null && pending.player() == player) TOGGLES.remove(player.getUuid());
        Session session = SESSIONS.get(player.getUuid());
        if (session != null) {
            rebindPlayer(session, player);
            session.world = player.getServerWorld();
            stop(session);
        }
    }

    private static void stop(Session session) {
        dropWork(session);
        session.goal = null;
        session.goalTaskInstance = null;
        session.tasks.clear();
        session.cache = null;
        session.conditions = 0;
        session.geometryConditions = 0;
        session.waitingRevision = -1;
        session.control.reset();
        session.refresh = false;
        publish(session);
    }

    private static void removePlayer(UUID player) {
        TOGGLES.remove(player);
        Session session = SESSIONS.remove(player);
        if (session != null) dropWork(session);
    }

    private static void resetWorld(ServerWorld world) {
        NavigationWorld cache = WORLDS.remove(world);
        DOOR_STATES.remove(world);
        DOOR_CHANGES.remove(world);
        DOOR_REVISIONS.remove(world);
        if (cache != null) WORK.cancel(cache);
        for (Session session : SESSIONS.values()) if (session.world == world) stop(session);
    }
}
