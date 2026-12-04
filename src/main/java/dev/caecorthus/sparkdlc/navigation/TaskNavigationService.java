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
import java.util.Arrays;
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
import net.fabricmc.fabric.api.networking.v1.S2CPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;

/**
 * Owner-only task navigation. Every world read and every work unit runs on the server thread. A route depends only on
 * the map, the player's own state and what the player can see: door locks and the player's keys, never whether a door
 * is open, jammed or blasted (see {@link NavigationDoorAccess}); world events outside the navigation area are ignored,
 * and a running search is never cancelled by an unrelated change: the finished route is checked once, against the
 * changes recorded while it was searched and against the player's door access, before it is published. A failure in
 * navigation stops that player's navigation and never escapes into the game event that triggered it.
 * 仅本人可见的任务导航。所有世界读取与工作单元都在服务端线程执行。路线只取决于地图、玩家自身的状态以及玩家看得见的东西：
 * 门锁与玩家自己的钥匙，从不取决于门此刻开着、被卡住还是被炸开（见 {@link NavigationDoorAccess}）；导航区域之外的世界事件
 * 一律忽略，进行中的搜索也绝不会因无关变化被取消：搜索完成的路线在发布前核对一次——对照搜索期间记录的变化以及玩家的门
 * 权限。导航内部的失败只会停止该玩家的导航，绝不会抛进触发它的游戏事件。
 */
public final class TaskNavigationService {
    private static final long SEARCH_NANOS_PER_TICK = 2_000_000L;
    private static final int WORK_PER_TICK = 4096;
    private static final int MAX_LIVE_QUERIES = 8;
    private static final int MAX_BACKGROUND_QUERIES = 2;
    private static final int TARGET_CHECK_INTERVAL = 40;
    /** Keep a locally walkable join instead of rebuilding after a couple of off-centre steps. */
    private static final double DEVIATION_SQUARED = 16.0;
    /**
     * Block events this far outside the play area still reach the cache: body sweeps and interaction rays read a
     * little beyond it. / 播放区域外这一距离内的方块事件仍会送达缓存：身体扫掠与交互射线会读到区域外一点点。
     */
    private static final double AREA_MARGIN_XZ = 2.0;
    private static final double AREA_MARGIN_Y = 3.0;
    /**
     * Changes remembered for one running search; beyond this many the finished route is simply searched again.
     * 一次进行中的搜索最多记住的变化数；超过时搜索完成的路线直接重新搜索。
     */
    private static final int MAX_SEARCH_CHANGES = 64;
    /** Eight blocks: how far a player is taken to see live changes. / 八格：视为玩家能看见实时变化的距离。 */
    private static final double OBSERVE_RANGE_SQUARED = 8.0 * 8.0;
    private static final Set<AbilityLocks.Lock> MOVEMENT_LOCKS = AbilityLocks.of(
            AbilityLocks.Lock.ENGINEER_STUN, AbilityLocks.Lock.CONTROL_EXPERT_STUN,
            AbilityLocks.Lock.TAOTIE_DAZE, AbilityLocks.Lock.SWALLOWED, AbilityLocks.Lock.LAST_STAND_PENDING);
    private static final NavigationScheduler<Object> WORK = new NavigationScheduler<>(System::nanoTime);
    private static final Map<ServerWorld, NavigationWorld> WORLDS = new IdentityHashMap<>();
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, ToggleRequest> TOGGLES = new HashMap<>();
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
        /**
         * Block positions whose geometry or door lock changed while the current query ran; checked against the
         * finished route instead of cancelling the search. / 当前查询运行期间几何或门锁发生变化的方块位置；用来核对
         * 搜索完成的路线，而不是取消搜索。
         */
        final List<BlockPos> searchChanges = new ArrayList<>();
        boolean searchChangesOverflow;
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
            if (player instanceof ServerPlayerEntity serverPlayer) safely("player reset", () -> resetPlayer(serverPlayer));
        });
        TaskComplete.EVENT.register((player, task) -> {
            Session session = SESSIONS.get(player.getUuid());
            if (session == null) return;
            try {
                if (session.control.enabled() && session.goal != null && session.goal.task() == task) {
                    invalidate(session, false);
                }
            } catch (RuntimeException failure) {
                fail(session, "task completion", failure);
            }
        });
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) safely("round start", () -> resetWorld(serverWorld));
        });
        GameEvents.ON_WIN_DETERMINED.register((world, game, status, winner) -> {
            if (world instanceof ServerWorld serverWorld) safely("round end", () -> resetWorld(serverWorld));
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) safely("round finalize", () -> resetWorld(serverWorld));
        });
        ServerDisconnectCleanup.register((player, server) -> safely("disconnect", () -> {
            Session current = SESSIONS.get(player.getUuid());
            if (current != null && current.player == player) removePlayer(player.getUuid());
        }));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> safely("respawn", () -> {
            Session session = SESSIONS.get(oldPlayer.getUuid());
            if (session != null && session.player == oldPlayer) rebindPlayer(session, newPlayer);
        }));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> safely("join", () -> joined(handler.player)));
        // A client that announces the snapshot channel only after joining gets its first snapshot then, once,
        // instead of the server retrying every tick for clients that can never receive it.
        // 加入之后才声明快照通道的客户端在声明时补发一次首个快照，而不是服务端每 tick 为永远收不到的客户端重试。
        S2CPlayChannelEvents.REGISTER.register((handler, sender, server, channels) -> {
            if (!channels.contains(TaskNavigationPackets.Snapshot.ID.id())) return;
            ServerPlayerEntity player = handler.player;
            server.execute(() -> safely("channel registration", () -> {
                Session session = SESSIONS.get(player.getUuid());
                if (session != null && session.player == player && session.sentStatus == null) publish(session, true);
            }));
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                safely("world change", () -> resetPlayer(player)));
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> chunkChanged(world, chunk.getPos()));
        ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> chunkChanged(world, chunk.getPos()));
        ServerWorldEvents.UNLOAD.register((server, world) -> safely("world unload", () -> resetWorld(world)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            WORK.clear();
            TOGGLES.clear();
            SESSIONS.clear();
            WORLDS.clear();
            liveQueries = 0;
            backgroundQueries = 0;
        });
    }

    /**
     * Runs navigation work inside a game or lifecycle event: a failure is logged and never thrown into the event.
     * 在游戏或生命周期事件中运行导航工作：失败只记录日志，绝不抛进事件。
     */
    private static void safely(String stage, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException failure) {
            SparkDLC.LOGGER.error("Task navigation {} failed", stage, failure);
        }
    }

    /**
     * One player's navigation failed: log it once and stop that player's navigation, so the failure neither repeats
     * every tick nor reaches anyone else. / 一名玩家的导航失败：记录一次日志并停止该玩家的导航，使失败既不会每 tick 重复，
     * 也不会波及其他人。
     */
    private static void fail(Session session, String stage, RuntimeException failure) {
        SparkDLC.LOGGER.error("Task navigation {} failed for {}; navigation stopped for this player", stage,
                session.player.getUuid(), failure);
        try {
            stop(session);
        } catch (RuntimeException again) {
            session.control.reset();
        }
    }

    /**
     * The shared index of one world failed: drop it (the next request rebuilds it) and stop every player on it.
     * 某个世界的共享索引失败：丢弃它（下一次请求会重建）并停止该世界上的所有玩家。
     */
    private static void failWorld(ServerWorld world, NavigationWorld cache, String stage, RuntimeException failure) {
        SparkDLC.LOGGER.error("Task navigation {} failed; the navigation index of {} is dropped", stage,
                world.getRegistryKey().getValue(), failure);
        if (WORLDS.get(world) == cache) WORLDS.remove(world);
        WORK.cancel(cache);
        for (Session session : SESSIONS.values()) {
            if (session.world != world) continue;
            try {
                stop(session);
            } catch (RuntimeException again) {
                session.control.reset();
            }
        }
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
            try {
                applyToggle(session, request);
            } catch (RuntimeException failure) {
                fail(session, "toggle", failure);
            }
        }
    }

    private static void applyToggle(Session session, ToggleRequest request) {
        ServerPlayerEntity player = request.player();
        rebindPlayer(session, player);
        boolean enabled = request.enabled() && active(player.getServerWorld());
        boolean previous = session.control.enabled();
        if (!session.control.accept(request.round(), request.request(), enabled)) {
            if (request.round() != session.control.round()) resynchronize(session);
            return;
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

    private static void tick(MinecraftServer server) {
        applyToggles();
        Set<NavigationWorld> activeMaps = new HashSet<>();
        for (Session session : SESSIONS.values()) {
            if (!session.control.enabled()) continue;
            try {
                tickSession(server, session, activeMaps);
            } catch (RuntimeException failure) {
                fail(session, "update", failure);
            }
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

    private static void tickSession(MinecraftServer server, Session session, Set<NavigationWorld> activeMaps) {
        if (session.player.getServerWorld() != session.world || !active(session.world)) {
            stop(session);
            return;
        }
        if (session.control.available(canGuide(session.player))) {
            dropWork(session);
            session.refresh = true;
            publish(session);
        }
        if (session.control.status() == NavigationStatus.PAUSED) return;
        if (session.accessDirty || session.refresh && (session.cache == null || session.cache.ready())
                || Math.floorMod(server.getTicks() + session.player.getId(), 5) == 0) {
            refresh(session);
        }
        if (session.cache != null && !session.tasks.isEmpty()) activeMaps.add(session.cache);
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
            // The player's own keys, role or supplies changed: what they may open is re-checked at once.
            // 玩家自己的钥匙、身份或食饮变了：其能打开的门立即重新核对。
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
        if (session.query != null && changedTasks) {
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
                session.queryConditions = session.cache.contextKey(session.player);
                session.searchChanges.clear();
                session.searchChangesOverflow = false;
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
            // A change elsewhere in the map no longer cancels this search: the finished route is checked against the
            // changes recorded meanwhile (buildRoute). / 地图其他地方的变化不再取消这次搜索：搜索完成的路线会对照期间
            // 记录的变化进行核对（buildRoute）。
            if (session.building != null) return buildRoute(session);
            NavigationSearch.State state = session.search.advance(1);
            if (state == NavigationSearch.State.SEARCHING) return false;
            if (state == NavigationSearch.State.WAITING_FOR_TERRAIN) return waitForTerrain(session);
            if (state == NavigationSearch.State.UNREACHABLE) {
                int searched = session.queryRevision;
                releaseQuery(session);
                if (session.probe) return true;
                if (session.stage == Stage.FIXED) { session.stage = Stage.SAME_TASK; return false; }
                if (session.stage == Stage.SAME_TASK) { session.stage = Stage.ANY; return false; }
                session.control.publish(session.request, NavigationStatus.NO_ROUTE);
                // The answer holds for the world the search started in; any later change retries it.
                // 这个答案只对搜索开始时的世界成立；之后的任何变化都会重试。
                session.waitingRevision = searched;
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
        NavigationRouteAccess access = session.buildingAccess.build();
        // The one check of the finished route: nothing it crosses changed while it was searched, and the player may
        // still open every door on it. Otherwise search again instead of publishing a route that may not hold.
        // 对搜索完成路线的唯一一次核对：它经过的地方在搜索期间没有变化，且玩家仍能打开它上面的每一扇门。否则重新搜索，
        // 而不是发布一条可能已不成立的路线。
        if (changedOnRoute(session, route) || !access.permits(session.player, session.world, current.arc())) {
            if (background && !session.route.isEmpty()) {
                cancelPendingSearch(session);
                session.probeWanted = true;
            } else {
                invalidate(session, true);
            }
            return true;
        }
        ProposedRoute proposal = new ProposedRoute(goal, taskInstance(session.player, goal.task()), route, cumulative,
                access, session.cache.geometryContextKey(session.player), session.cache.revision());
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

    /**
     * Whether a block recorded while the query ran touches the body's sweep along the finished route.
     * 查询运行期间记录的某个方块是否触及身体沿已完成路线的扫掠范围。
     */
    private static boolean changedOnRoute(Session session, List<Vec3d> route) {
        if (session.searchChangesOverflow) return true;
        if (session.searchChanges.isEmpty() || route.isEmpty()) return false;
        double width = Math.max(0.3, session.player.getWidth() * 0.5) + 0.1;
        double height = Math.max(2.0, session.player.getHeight());
        for (BlockPos pos : session.searchChanges) {
            Box block = new Box(pos);
            for (int i = 0; i < route.size(); i++) {
                Vec3d a = route.get(i);
                Vec3d b = i + 1 < route.size() ? route.get(i + 1) : a;
                if (new Box(a, b).expand(width, height, width).intersects(block)) return true;
            }
        }
        return false;
    }

    /** Remembers a change for the running query, if any. / 若有进行中的查询，为它记下一处变化。 */
    private static void noteSearchChange(Session session, BlockPos pos) {
        if (session.query == null || session.searchChangesOverflow) return;
        if (session.searchChanges.size() >= MAX_SEARCH_CHANGES) {
            session.searchChangesOverflow = true;
            session.searchChanges.clear();
            return;
        }
        session.searchChanges.add(pos.toImmutable());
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
        // Wait for the next change after the world this search started in: terrain that arrived meanwhile retries
        // at once. / 等待搜索开始时那个世界之后的下一次变化：期间已到达的地形会立即重试。
        session.waitingRevision = session.query != null ? session.queryRevision : session.cache.revision();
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
                && !player.hasStatusEffect(StatusEffects.BLINDNESS)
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
        session.searchChanges.clear();
        session.searchChangesOverflow = false;
        Arrays.fill(session.taskInstances, null);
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

    /** Only the remaining route can be invalidated by a change behind a walking player. */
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

    /**
     * Whether a block position can matter to the navigation index: inside the play area grown by
     * {@link #AREA_MARGIN_XZ} / {@link #AREA_MARGIN_Y} (a bed foot just outside it, the row under the lowest cell).
     * 某个方块位置是否可能影响导航索引：位于按 AREA_MARGIN_XZ / AREA_MARGIN_Y 扩大的游玩区域之内（区域外紧邻的床尾、
     * 最低格子下面的一行）。
     */
    private static boolean affects(NavigationWorld cache, BlockPos pos) {
        Box area = cache.area();
        return pos.getX() + 1 > area.minX - AREA_MARGIN_XZ && pos.getX() < area.maxX + AREA_MARGIN_XZ
                && pos.getY() + 1 > area.minY - AREA_MARGIN_Y && pos.getY() < area.maxY + AREA_MARGIN_Y
                && pos.getZ() + 1 > area.minZ - AREA_MARGIN_XZ && pos.getZ() < area.maxZ + AREA_MARGIN_XZ;
    }

    /** Whether a chunk overlaps the grown play area of {@link #affects}. / 区块是否与 affects 的扩大游玩区域重叠。 */
    private static boolean affectsChunk(NavigationWorld cache, ChunkPos pos) {
        Box area = cache.area();
        return pos.getEndX() + 1 > area.minX - AREA_MARGIN_XZ && pos.getStartX() < area.maxX + AREA_MARGIN_XZ
                && pos.getEndZ() + 1 > area.minZ - AREA_MARGIN_XZ && pos.getStartZ() < area.maxZ + AREA_MARGIN_XZ;
    }

    /**
     * Whether the player can see what happens at {@code pos}: their eyes are within eight blocks of it. Live changes
     * farther away (someone lying down, a plate emptied, a door taken away) must not wake their navigation, or its
     * status would reveal them. / 玩家能否看见 pos 处发生的事：其眼睛距它八格以内。更远处的实时变化（有人躺下、盘子被
     * 拿空、门被拆走）不得唤醒其导航，否则导航状态会泄露这些变化。
     */
    private static boolean observes(Session session, BlockPos pos) {
        return session.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) <= OBSERVE_RANGE_SQUARED;
    }

    /**
     * Wathe seam: called from {@code ServerWorld#updateListeners} for every block change. Door swings, jams and blasts
     * change nothing (access reads the lock only); a door placed, taken away or turned into another kind re-checks the
     * routes over it; a collision change near the play area drops the touched geometry. Never throws.
     * Wathe 接缝：每次方块变化都由 {@code ServerWorld#updateListeners} 调用。门的开关、卡住与炸开不改变任何东西
     * （权限只读锁）；门被放置、拆走或换成另一种门时重新核对经过它的路线；游玩区域附近的碰撞变化丢弃受影响的几何。
     * 从不抛出异常。
     */
    public static void onBlockChanged(ServerWorld world, BlockPos pos, BlockState before, BlockState after) {
        if (!world.getServer().isOnThread()) {
            BlockPos saved = pos.toImmutable();
            world.getServer().execute(() -> onBlockChanged(world, saved, before, after));
            return;
        }
        NavigationWorld cache = WORLDS.get(world);
        if (cache == null || !affects(cache, pos)) return;
        try {
            blockChanged(world, cache, pos, before, after);
        } catch (RuntimeException failure) {
            failWorld(world, cache, "block update", failure);
        }
    }

    private static void blockChanged(ServerWorld world, NavigationWorld cache, BlockPos pos, BlockState before,
                                     BlockState after) {
        boolean beforeDoor = NavigationDoorAccess.isDoorBlock(before);
        boolean afterDoor = NavigationDoorAccess.isDoorBlock(after);
        if (beforeDoor || afterDoor) {
            if (before.getBlock() == after.getBlock()) {
                // The same door swung, was jammed or blasted: live state, never a map fact.
                // 同一扇门开关、被卡住或被炸开：实时状态，绝不是地图事实。
                return;
            }
            if ((beforeDoor || before.isAir()) && (afterDoor || after.isAir())) {
                // The grids treat door blocks as open space, so only the routes over this doorway re-check its lock.
                // 网格把门方块当作开放空间，因此只有经过这道门口的路线需要重新核对它的锁。
                doorLockChanged(world, pos);
                return;
            }
        }
        boolean geometry = before.getBlock() != after.getBlock() || before != after
                && !before.getCollisionShape(world, pos).getBoundingBoxes().equals(after.getCollisionShape(world, pos).getBoundingBoxes());
        if (!geometry) {
            contentsChanged(world, cache, pos);
            return;
        }
        cache.invalidate(pos);
        Box changed = new Box(pos);
        for (Session session : SESSIONS.values()) {
            if (session.world != world || !session.control.enabled()) continue;
            try {
                if (session.routeBounds != null && session.routeBounds.intersects(changed)) {
                    invalidate(session, true);
                } else {
                    noteSearchChange(session, pos);
                    session.refresh = session.route.isEmpty();
                    session.probeWanted = true;
                }
            } catch (RuntimeException failure) {
                fail(session, "block update", failure);
            }
        }
    }

    /**
     * A door appeared, vanished or changed kind at {@code pos}. Routes over it re-check its lock silently (a door the
     * tomahawk took keeps its lock, so they keep their answer); only a player who sees the spot looks for a new route.
     * pos 处的门出现、消失或换了种类。经过它的路线静默地重新核对它的锁（被战术斧拆掉的门保留原有的锁，所以答案不变）；
     * 只有看得见该处的玩家才会寻找新路线。
     */
    private static void doorLockChanged(ServerWorld world, BlockPos pos) {
        for (Session session : SESSIONS.values()) {
            if (session.world != world || !session.control.enabled()) continue;
            try {
                noteSearchChange(session, pos);
                if (session.routeAccess != null && session.routeAccess.containsDoor(world, pos)) {
                    session.accessDirty = true;
                }
                if (!observes(session, pos)) continue;
                session.probeWanted = true;
                if (session.route.isEmpty()) session.refresh = true;
            } catch (RuntimeException failure) {
                fail(session, "door update", failure);
            }
        }
    }

    /**
     * Wathe seam: called from {@code BlockEntity#markDirty} of beverage plates (and doors, which change nothing
     * here). Re-reads the public contents of a task point near the play area. Never throws.
     * Wathe 接缝：由饮料盘（以及门，门在这里不改变任何东西）的 {@code BlockEntity#markDirty} 调用。重新读取游玩区域附近
     * 任务点的公开内容。从不抛出异常。
     */
    public static void onPoiChanged(ServerWorld world, BlockPos pos) {
        if (!world.getServer().isOnThread()) {
            BlockPos saved = pos.toImmutable();
            world.getServer().execute(() -> onPoiChanged(world, saved));
            return;
        }
        NavigationWorld cache = WORLDS.get(world);
        if (cache == null || !affects(cache, pos)) return;
        try {
            contentsChanged(world, cache, pos);
        } catch (RuntimeException failure) {
            failWorld(world, cache, "task point update", failure);
        }
    }

    /**
     * The public contents of a task point may have changed. A running search is left alone: its goal is re-validated
     * when it finishes. Only a player who sees the point is woken to look again; the current goal is re-validated
     * for everyone, and that check itself only trusts what the player can see.
     * 任务点的公开内容可能变化。进行中的搜索不受打扰：它的目标在完成时会重新校验。只有看得见该点的玩家才会被唤醒重新
     * 寻找；当前目标对所有人重新校验，而这项校验本身只相信玩家看得见的东西。
     */
    private static void contentsChanged(ServerWorld world, NavigationWorld cache, BlockPos pos) {
        if (!cache.refreshContents(pos)) return;
        for (Session session : SESSIONS.values()) {
            if (session.world != world || !session.control.enabled()) continue;
            try {
                if (session.goal != null && session.goal.point().getSquaredDistance(pos) <= 4
                        && !cache.valid(session.player, session.goal)) {
                    invalidate(session, false);
                } else if (observes(session, pos)) {
                    session.refresh = session.route.isEmpty();
                    session.probeWanted = true;
                }
            } catch (RuntimeException failure) {
                fail(session, "task point update", failure);
            }
        }
    }

    /** A chunk of the play area loaded or unloaded; chunks elsewhere are ignored. Never throws. / 游玩区域的区块加载或卸载；其他区块一律忽略。从不抛出异常。 */
    private static void chunkChanged(ServerWorld world, ChunkPos pos) {
        NavigationWorld cache = WORLDS.get(world);
        if (cache == null || !affectsChunk(cache, pos)) return;
        try {
            cache.invalidateChunk(pos);
        } catch (RuntimeException failure) {
            failWorld(world, cache, "chunk update", failure);
            return;
        }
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
        if (cache != null) WORK.cancel(cache);
        for (Session session : SESSIONS.values()) if (session.world == world) stop(session);
    }
}
