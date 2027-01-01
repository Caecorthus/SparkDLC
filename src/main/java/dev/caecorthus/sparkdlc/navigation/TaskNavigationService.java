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
import dev.doctor4t.wathe.cca.WorldBlackoutComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.EnumMap;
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
    /** Moving players refresh choices at most four times a second. / 移动时每秒至多刷新四次任务候选。 */
    private static final int MOVING_TARGET_CHECK_INTERVAL = 5;
    /** Keep a locally walkable join instead of rebuilding after a couple of off-centre steps. */
    private static final double DEVIATION_SQUARED = 16.0;
    /**
     * Changes remembered for one running search; beyond this many the finished route is simply searched again.
     * 一次进行中的搜索最多记住的变化数；超过时搜索完成的路线直接重新搜索。
     */
    private static final int MAX_SEARCH_CHANGES = 64;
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
    private record Progress(double squaredDistance, double horizontalSquaredDistance, Vec3d point, int segment,
                            double arc) {}
    private record TargetIdentity(PlayerMoodComponent.Task task, BlockPos point) {}
    private record ProposedRoute(NavigationWorld.Goal goal, Object taskInstance, List<Vec3d> points,
                                 double[] cumulative, NavigationRouteAccess access, long geometry, int revision) {}
    private record TaskTarget(NavigationWorld.Goal goal, Object taskInstance, float distance) {}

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
        final Set<BlockPos> searchChanges = new HashSet<>();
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
        final Map<PlayerMoodComponent.Task, TaskTarget> targets = new EnumMap<>(PlayerMoodComponent.Task.class);
        TargetsJob targetsJob;
        long nextTargetsTick;
        long nextMovingTargetsTick;
        Vec3d lastTargetsOrigin = Vec3d.ZERO;
        int targetsRevision = -1;
        long targetsConditions;
        List<TaskNavigationPackets.Target> sentTargets = List.of();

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
                if (session.control.enabled()) {
                    session.targets.remove(task);
                    session.refresh = true;
                    session.nextTargetsTick = 0;
                    if (session.targetsJob != null) session.targetsJob.cancel();
                    if (session.goal != null && session.goal.task() == task) invalidate(session, false);
                    else publish(session);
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
        ServerDisconnectCleanup.register((player, server) -> left(player));
        // Carpet can remove a player without a network disconnect. Respawns use AFTER_RESPAWN, not LEAVE.
        // Carpet 移除假人不一定触发网络断线；重生走 AFTER_RESPAWN，不走 LEAVE。
        ServerPlayerEvents.LEAVE.register(TaskNavigationService::left);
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
        ServerWorldEvents.UNLOAD.register((server, world) -> safely("world unload", () -> unloadWorld(world)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            WORK.clear();
            TOGGLES.clear();
            SESSIONS.clear();
            WORLDS.clear();
            liveQueries = 0;
            backgroundQueries = 0;
        });
        // Scene-task glow guidance rides the same validated switch this service owns; it registers its own tick and
        // cleanup beside the trail's, never inside it. / 场景任务 glow 引导跟随本服务持有的同一个经校验的开关；
        // 它在寻路之外注册自己的 tick 与清理。
        dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskGuidance.register();
    }

    /**
     * Whether this player's navigation is actively on according to the validated control state — the answer the
     * server itself computed from the client's numbered toggle, never the raw key press or an unverified packet.
     * Paused guidance (the player is dead, blinded, remote-controlled…) counts as off: an outline a player must not
     * see right now must not be told to them either. Read-only; the routing state machine is untouched by callers.
     * 该玩家的导航按经校验的控制状态是否正在生效——服务端自己从客户端编号开关算出的答案，绝非原始按键或未验证的
     * 数据包。暂停的引导（玩家死亡、失明、被远程控制……）按关闭计：玩家此刻不该看到的剪影，也不该被告知其存在。
     * 只读；寻路状态机不受调用者影响。
     */
    public static boolean isEnabled(ServerPlayerEntity player) {
        Session session = SESSIONS.get(player.getUuid());
        return session != null && session.player == player && session.control.enabled()
                && session.control.status() != NavigationStatus.PAUSED;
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

    private static void left(ServerPlayerEntity player) {
        safely("disconnect", () -> {
            Session current = SESSIONS.get(player.getUuid());
            if (current != null && current.player == player) removePlayer(player.getUuid());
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
        return session.goal != null && session.goal.task() != PlayerMoodComponent.Task.OUTSIDE
                && session.proposal == null && !session.scheduled && session.query == null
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
        // The player may stand beside the retained route, even beyond its last point. Include the walk back to
        // the projection; otherwise an old route projected onto its end looks like zero metres and can never lose.
        // 玩家可能站在保留路线的旁边，甚至越过其终点。把走回投影点的距离算进去；否则投影到终点的旧路线看起来只剩零米，
        // 永远不会被替换。
        double oldDistance = Math.sqrt(oldProgress.squaredDistance())
                + Math.max(0, session.cumulative[session.cumulative.length - 1] - oldProgress.arc());
        double newDistance = Math.sqrt(candidateProgress.squaredDistance())
                + Math.max(0, proposal.cumulative()[proposal.cumulative().length - 1] - candidateProgress.arc());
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
        // A confirmed marker belongs to its task and survives a rebuild of the particle route.
        // 已确认标记属于任务本身，粒子路线重建期间继续保留。
        session.targets.put(proposal.goal().task(), new TaskTarget(proposal.goal(), proposal.taskInstance(),
                (float) proposal.cumulative()[proposal.cumulative().length - 1]));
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
            session.targets.clear();
            invalidate(session, false);
            session.cache = cache;
        }
        boolean changedTasks = !tasks.equals(session.tasks);
        session.tasks = tasks;
        if (changedTasks) {
            session.probeWanted = true;
            session.nextProbeTick = 0;
        }
        if (session.goal != null && (!tasks.contains(session.goal.task())
                || session.goalTaskInstance != taskInstance(player, session.goal.task()))) {
            invalidate(session, false);
        }
        long geometry = cache.geometryContextKey(player);
        long conditions = cache.contextKey(player);
        if (session.geometryConditions != 0 && geometry != session.geometryConditions) {
            invalidate(session, true);
        } else if (conditions != session.conditions) {
            // The player's own keys or role changed: what they may open is re-checked at once.
            // 玩家自己的钥匙或身份变化时，立即重新核对可开的门。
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
        refreshTargets(session, changedTasks, conditions);
        if (!session.route.isEmpty()) {
            Progress current = progress(player.getPos(), session.route);
            // Keep the route snapshot through a jump when the player's horizontal position still tracks it; the
            // grounded check below will decide whether to reconnect or search from the landing. / 跳跃时若玩家水平位置仍贴近路线，
            // 暂时保留路线快照；落地后再判定能否连回路线，或从落点重新寻路。
            boolean airborne = !player.isOnGround() && !player.isClimbing();
            boolean nearRoute = current.squaredDistance() <= DEVIATION_SQUARED
                    || airborne && current.horizontalSquaredDistance() <= DEVIATION_SQUARED;
            boolean connected = nearRoute && (airborne || cache.connects(player, current.point()));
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
            // Queue before prepare(): on a busy map the index may only be ready inside the scheduler.
            // 先排队再等索引：地图每刻都有更新时，只有调度器内的 prepare 完成后索引才就绪。
            enqueue(session);
        }
        session.refresh = false;
    }

    /**
     * Keeps one reachable marker per unfinished task without competing with the primary route's work budget: stale
     * markers are dropped, and a background {@link TargetsJob} re-proves the others when the tasks, the player's
     * access or the map changed, when the player moved a block (at most every {@link #MOVING_TARGET_CHECK_INTERVAL}
     * ticks) and otherwise every {@link #TARGET_CHECK_INTERVAL} ticks. {@code conditions} is this refresh's
     * {@code contextKey}. / 为每个未完成任务保留一个可达标记，且不与主路线争用工作预算：丢弃过期标记；任务、玩家通行条件或
     * 地图变化时，玩家移动一格时（至多每 MOVING_TARGET_CHECK_INTERVAL 个 tick 一次），以及此外每 TARGET_CHECK_INTERVAL
     * 个 tick，由后台 TargetsJob 重新验证其余标记。conditions 是本次刷新的 contextKey。
     */
    private static void refreshTargets(Session session, boolean changedTasks, long conditions) {
        boolean changed = session.targets.entrySet().removeIf(entry -> !session.tasks.contains(entry.getKey())
                || entry.getValue().taskInstance() != taskInstance(session.player, entry.getKey())
                || !session.cache.valid(session.player, entry.getValue().goal()));
        // Access changes trigger a new reachability proof while the existing task markers stay visible.
        // 通行条件变化时重新验证可达性，期间继续显示已确认的任务标记。
        if (session.targetsConditions != conditions) changed = true;
        if (changedTasks || session.targetsConditions != conditions) {
            if (session.targetsJob != null) session.targetsJob.cancel();
            session.nextTargetsTick = 0;
        }
        long tick = session.world.getServer().getTicks();
        boolean moved = tick >= session.nextMovingTargetsTick
                && session.player.squaredDistanceTo(session.lastTargetsOrigin) >= 1.0;
        boolean geometryChanged = session.targetsRevision != session.cache.revision();
        if (session.targetsJob == null
                && (changed || geometryChanged || moved || tick >= session.nextTargetsTick)) {
            session.targetsConditions = conditions;
            session.targetsRevision = session.cache.revision();
            session.lastTargetsOrigin = session.player.getPos();
            session.nextTargetsTick = tick + TARGET_CHECK_INTERVAL;
            session.nextMovingTargetsTick = tick + MOVING_TARGET_CHECK_INTERVAL;
            TargetsJob job = new TargetsJob(session);
            session.targetsJob = job;
            WORK.submit(job, job::advance, true);
        }
    }

    /**
     * One background job per session that searches the nearest point of each unfinished task in turn, skipping the
     * task the trail already follows. It is its own owner in the scheduler, and its queries take the same slots as
     * every other query (eight live, two background). A finished search of a meaningfully nearer task hands its
     * query, search and slot to the session as a route candidate ({@link #offerRoute}).
     * 每个会话一个后台任务，依次搜索各未完成任务的最近任务点，跳过粒子路线已在跟随的任务。它在调度器中是独立的所有者，
     * 其查询与其他查询占用同样的名额（八个活动、两个后台）。搜索完成且该任务明显更近时，把查询、搜索与名额转交给会话
     * 作为候选路线（见 offerRoute）。
     */
    private static final class TargetsJob {
        final Session session;
        final NavigationWorld cache;
        final long generation;
        final EnumSet<PlayerMoodComponent.Task> pending;
        NavigationWorld.Query query;
        NavigationSearch search;
        PlayerMoodComponent.Task task;
        Object instance;
        long conditions;
        int revision;
        boolean slot;

        TargetsJob(Session session) {
            this.session = session;
            cache = session.cache;
            generation = session.control.generation();
            pending = session.tasks.clone();
        }

        boolean advance() {
            // tickSession pauses the session and drops this job the tick guidance becomes unavailable, so the cheap
            // status test is enough here; this runs once per search node. / 引导不可用的当刻 tickSession 就会暂停会话并
            // 丢弃本任务，因此这里只需廉价的状态判断；此处每个搜索节点运行一次。
            if (session.targetsJob != this || !session.control.enabled()
                    || session.control.status() == NavigationStatus.PAUSED || !active(session.world)
                    || session.control.generation() != generation || session.cache != cache || WORLDS.get(session.world) != cache) {
                cancel();
                return true;
            }
            try {
                if (query == null) {
                    while (!pending.isEmpty() && session.goal != null && !session.route.isEmpty()
                            && pending.iterator().next() == session.goal.task()) pending.remove(session.goal.task());
                    if (pending.isEmpty()) {
                        cancel();
                        return true;
                    }
                    if (!cache.ready() || liveQueries >= MAX_LIVE_QUERIES || backgroundQueries >= MAX_BACKGROUND_QUERIES) return false;
                    task = pending.iterator().next();
                    pending.remove(task);
                    if (!session.tasks.contains(task)) return false;
                    TaskTarget existingTarget = session.targets.get(task);
                    NavigationWorld.Goal preferred = task == PlayerMoodComponent.Task.OUTSIDE && existingTarget != null
                            ? existingTarget.goal() : null;
                    query = cache.query(session.player, EnumSet.of(task), preferred);
                    instance = taskInstance(session.player, task);
                    conditions = cache.contextKey(session.player);
                    revision = cache.revision();
                    slot = true;
                    liveQueries++;
                    backgroundQueries++;
                    if (query.start() == Long.MIN_VALUE) {
                        release();
                        return false;
                    }
                    search = new NavigationSearch(query, query.start());
                }
                NavigationSearch.State state = search.advance(1);
                if (state == NavigationSearch.State.SEARCHING) return false;
                if (revision == cache.revision() && conditions == cache.contextKey(session.player)
                        && instance == taskInstance(session.player, task) && NavigationWorld.tasks(session.player).contains(task)) {
                    NavigationWorld.Goal goal = query.goal();
                    if (state == NavigationSearch.State.FOUND && goal != null && cache.valid(session.player, goal)) {
                        Vec3d start = query.position(search.path().getFirst());
                        if (start != null) {
                            session.targets.put(task, new TaskTarget(goal, instance, (float) search.distance()));
                            offerRoute(goal, start);
                        }
                    } else if (state == NavigationSearch.State.UNREACHABLE) {
                        session.targets.remove(task);
                    }
                    publish(session);
                }
                release();
                return false;
            } catch (RuntimeException failure) {
                // Logged once and stopped like every other failure of this player's navigation; a mere cancel would
                // start the same failing job again within a few ticks. / 与该玩家导航的其他失败一样只记录一次并停止；
                // 仅取消的话，同一个失败的任务几个 tick 后又会重新开始。
                cancel();
                fail(session, "secondary target query", failure);
                return true;
            }
        }

        /**
         * Reuse the completed query and its slot instead of searching for the nearer task a second time. Only a
         * saving the hysteresis could accept ({@link NavigationTargetChoice#meaningful}) takes over the session's
         * background work; anything less would build a route each cycle just to have it refused.
         * 复用已完成的查询和查询名额，直接构建更近任务的候选轨迹。只有滞后判定可能接受的节省才会接管会话的后台工作；
         * 更小的节省只会每轮白建一条随即被拒绝的路线。
         */
        private void offerRoute(NavigationWorld.Goal goal, Vec3d start) {
            if (session.goal == null || task == session.goal.task() || session.route.isEmpty()
                    || session.scheduled && !session.probe) return;
            Progress current = progress(session.player.getPos(), session.route);
            double remaining = Math.sqrt(current.squaredDistance()) + Math.max(0,
                    session.cumulative[session.cumulative.length - 1] - current.arc());
            if (!NavigationTargetChoice.meaningful(remaining, search.distance())) return;
            if (session.proposal != null) {
                ProposedRoute pendingRoute = session.proposal;
                if (pendingRoute.goal().task() == task && pendingRoute.goal().point().equals(goal.point())) return;
                Progress pendingProgress = progress(session.player.getPos(), pendingRoute.points());
                double pendingDistance = Math.sqrt(pendingProgress.squaredDistance()) + Math.max(0,
                        pendingRoute.cumulative()[pendingRoute.cumulative().length - 1] - pendingProgress.arc());
                if (search.distance() >= pendingDistance) return;
                session.proposal = null;
                session.targetChoice.clear();
            }
            if (session.query != null && session.query.goal() != null
                    && session.query.goal().task() == task && session.query.goal().point().equals(goal.point())) return;

            cancelPendingSearch(session);
            session.probe = true;
            session.probeWanted = false;
            session.request = session.control.generation();
            session.stage = Stage.ANY;
            session.query = query;
            session.search = search;
            session.queryRevision = revision;
            session.queryConditions = conditions;
            session.taskInstances[goal.task().ordinal()] = instance;
            beginRoute(session, start);
            // Transfer the live/background query slot; release() below no longer owns it.
            // 转交已有的活动/后台查询名额，下面的 release() 继续处理其余任务。
            session.slot = slot;
            session.backgroundSlot = slot;
            slot = false;
            query = null;
            search = null;
            schedule(session);
        }

        void release() {
            if (slot) {
                liveQueries--;
                backgroundQueries--;
                slot = false;
            }
            query = null;
            search = null;
        }

        void cancel() {
            WORK.cancel(this);
            release();
            if (session.targetsJob == this) session.targetsJob = null;
        }
    }

    /**
     * The markers of this snapshot: the trail's own goal for its task, the confirmed secondary target for every
     * other unfinished task; none while off or paused. / 本次快照的标记：粒子路线所属任务取其自身目标，其余未完成任务取
     * 已确认的次要目标；关闭或暂停时为空。
     */
    private static List<TaskNavigationPackets.Target> snapshotTargets(Session session) {
        if (!session.control.enabled() || session.control.status() == NavigationStatus.PAUSED) return List.of();
        List<TaskNavigationPackets.Target> targets = new ArrayList<>(TaskNavigationPackets.MAX_TARGETS);
        for (PlayerMoodComponent.Task task : session.tasks) {
            if (session.goal != null && !session.route.isEmpty() && session.goal.task() == task) {
                float distance = session.cumulative.length == 0 ? 0 : (float) session.cumulative[session.cumulative.length - 1];
                targets.add(new TaskNavigationPackets.Target(task.ordinal(), session.goal.point(), wholeMetres(distance)));
            } else {
                TaskTarget target = session.targets.get(task);
                if (target != null) {
                    targets.add(new TaskNavigationPackets.Target(task.ordinal(), target.goal().point(),
                            wholeMetres(target.distance())));
                }
            }
        }
        return List.copyOf(targets);
    }

    /**
     * Target distances travel in whole metres: the compass shows nothing finer, and a sub-metre change of a
     * re-proved marker must not publish a snapshot. / 目标距离以整米下发：方位条不显示更细的数值，重新验证的标记若只有
     * 不足一米的变化，不应触发一次快照。
     */
    private static float wholeMetres(float distance) {
        return (float) Math.ceil(distance);
    }

    private static void enqueue(Session session) {
        enqueue(session, false);
    }

    private static void enqueue(Session session, boolean background) {
        cancelPendingSearch(session);
        session.probe = background;
        if (!background) {
            session.control.invalidate();
            if (session.targetsJob != null) session.targetsJob.cancel();
            session.nextTargetsTick = 0;
        }
        session.request = session.control.generation();
        session.stage = background || session.goal == null ? Stage.ANY : Stage.FIXED;
        session.lastAttempt = session.player.getPos();
        if (background) {
            session.probeWanted = false;
            session.lastProbe = session.player.getPos();
            session.nextProbeTick = session.world.getServer().getTicks() + TARGET_CHECK_INTERVAL;
        }
        session.waitingRevision = session.cache.revision();
        if (!background) publish(session);
        schedule(session);
    }

    private static void schedule(Session session) {
        session.scheduled = true;
        long token = ++session.workToken;
        WORK.submit(session.player.getUuid(), () -> {
            if (session.workToken != token) return true;
            boolean done = advance(session);
            if (done && session.workToken == token) session.scheduled = false;
            return done;
        }, session.probe);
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
                NavigationWorld.Goal preferred = session.stage == Stage.FIXED ? session.goal : null;
                session.query = session.cache.query(session.player, tasks, preferred);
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
            Vec3d start = session.query.position(session.search.path().getFirst());
            if (start == null) {
                return waitForTerrain(session);
            }
            beginRoute(session, start);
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

    private static void beginRoute(Session session, Vec3d start) {
        session.cells = session.search.path();
        session.buildEdge = 0;
        session.buildArc = 0;
        session.buildingAccess = new NavigationRouteAccess.Builder();
        session.building = new ArrayList<>();
        appendPoint(session.building, start);
    }

    private static boolean buildRoute(Session session) {
        if (session.buildEdge + 1 < session.cells.size()) {
            long from = session.cells.get(session.buildEdge);
            long to = session.cells.get(session.buildEdge + 1);
            List<Vec3d> samples = session.query.segment(from, to);
            if (samples.isEmpty()) {
                return waitForTerrain(session);
            }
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
        session.searchChanges.add(pos.toImmutable());
        if (session.searchChanges.size() > MAX_SEARCH_CHANGES) {
            session.searchChangesOverflow = true;
            session.searchChanges.clear();
        }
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
        return active(player.getServerWorld()) && !WorldBlackoutComponent.KEY.get(player.getWorld()).isBlackoutActive()
                && GameFunctions.isPlayerPlayingAndAlive(player)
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
        dropWork(session, false);
        session.targets.entrySet().removeIf(entry -> !session.tasks.contains(entry.getKey())
                || entry.getValue().taskInstance() != taskInstance(session.player, entry.getKey())
                || !session.cache.valid(session.player, entry.getValue().goal()));
        if (!keepGoal) { session.goal = null; session.goalTaskInstance = null; }
        session.control.invalidate();
        session.refresh = true;
        publish(session);
    }

    private static void dropWork(Session session) {
        dropWork(session, true);
    }

    private static void dropWork(Session session, boolean clearTargets) {
        cancelPendingSearch(session);
        if (session.targetsJob != null) session.targetsJob.cancel();
        if (clearTargets) session.targets.clear();
        session.nextTargetsTick = 0;
        session.targetsRevision = -1;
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
        List<TaskNavigationPackets.Target> targets = snapshotTargets(session);
        // Whether the last snapshot sent already carried this route window, for this goal and request epoch.
        // 上一份已发送的快照是否已携带这一路线窗口（同一目标、同一请求纪元）。
        boolean routeSent = session.sentStatus != null && session.sentEnabled == session.control.enabled()
                && session.sentRoute == session.route && session.sentGoal == session.goal && session.sentWindow == session.windowStart
                && session.sentRound == session.control.round() && session.sentRequest == session.control.requestId();
        if (!force && routeSent && session.sentStatus == status && session.sentTargets.equals(targets)) return;
        if (!ServerPlayNetworking.canSend(session.player, TaskNavigationPackets.Snapshot.ID)) return;
        // Markers are re-proved several times a second while the player walks; only they (or the status) changed,
        // so the path the client already holds is not sent again. A forced snapshot always carries it.
        // 玩家行走时标记每秒重新验证数次；此时只有标记（或状态）变化，客户端已持有的路线不再重发。强制快照总是携带路线。
        boolean pathKept = !force && routeSent && !session.route.isEmpty();
        session.sentStatus = status;
        session.sentEnabled = session.control.enabled();
        session.sentRoute = session.route;
        session.sentGoal = session.goal;
        session.sentWindow = session.windowStart;
        session.sentRound = session.control.round();
        session.sentRequest = session.control.requestId();
        session.sentTargets = targets;
        int from = Math.min(session.windowStart, session.route.size());
        int to = Math.min(session.route.size(), from + TaskNavigationPackets.MAX_PATH_POINTS);
        List<Vec3d> path = pathKept ? List.of() : session.route.subList(from, to);
        float distance = session.cumulative.length == 0 ? 0
                : (float) (session.cumulative[session.cumulative.length - 1] - session.cumulative[from]);
        ServerPlayNetworking.send(session.player, new TaskNavigationPackets.Snapshot(
                session.world.getRegistryKey().getValue(), session.control.round(), session.control.requestId(),
                ++session.sequence, session.control.enabled(), status,
                session.goal == null ? -1 : session.goal.task().ordinal(), session.goal == null ? BlockPos.ORIGIN : session.goal.point(),
                distance, path, pathKept, targets));
    }

    private static Progress progress(Vec3d position, List<Vec3d> path) {
        if (path.isEmpty()) return new Progress(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, position, 0, 0);
        if (path.size() == 1) {
            Vec3d only = path.getFirst();
            double dx = position.x - only.x, dz = position.z - only.z;
            return new Progress(position.squaredDistanceTo(only), dx * dx + dz * dz, only, 0, 0);
        }
        double nearest = Double.POSITIVE_INFINITY;
        double nearestHorizontal = Double.POSITIVE_INFINITY;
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
            double horizontalLength = dx * dx + dz * dz;
            double horizontalT = horizontalLength == 0 ? 0 : Math.clamp(
                    ((position.x - a.x) * dx + (position.z - a.z) * dz) / horizontalLength, 0.0, 1.0);
            double horizontalX = a.x + horizontalT * dx, horizontalZ = a.z + horizontalT * dz;
            double horizontalDx = position.x - horizontalX, horizontalDz = position.z - horizontalZ;
            nearestHorizontal = Math.min(nearestHorizontal, horizontalDx * horizontalDx + horizontalDz * horizontalDz);
            traversed += length;
        }
        return new Progress(nearest, nearestHorizontal, new Vec3d(px, py, pz), segment, arc);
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
     * Whether a block change can matter to the world's navigation index; the index owns the area and its margins
     * ({@link NavigationWorld#affects}). / 方块变化是否可能影响该世界的导航索引；区域及其外延由索引自己决定
     * （NavigationWorld#affects）。
     */
    private static boolean affects(NavigationWorld cache, BlockPos pos) {
        return cache.affects(pos);
    }

    /** Whether a chunk event can matter to the index ({@link NavigationWorld#affectsChunk}). / 区块事件是否可能影响索引。 */
    private static boolean affectsChunk(NavigationWorld cache, ChunkPos pos) {
        return cache.affectsChunk(pos);
    }

    /**
     * Whether the player can see what happens at {@code pos} ({@link NavigationWorld#observes}, the same radius the
     * index uses for live bed and plate state). Live changes farther away (someone lying down, a plate emptied, a door
     * taken away) must not wake their navigation, or its status would reveal them. / 玩家能否看见 pos 处发生的事
     * （NavigationWorld#observes，与索引判断床和餐盘实时状态用的同一半径）。更远处的实时变化（有人躺下、盘子被拿空、
     * 门被拆走）不得唤醒其导航，否则导航状态会泄露这些变化。
     */
    private static boolean observes(Session session, BlockPos pos) {
        return NavigationWorld.observes(session.player, pos);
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
                    // Only skip this one revision. A missed chunk event or an earlier affected step stays stale.
                    // 只跳过本次无关变化，不能覆盖之前的区块变动或路径失效。
                    TargetsJob job = session.targetsJob;
                    if (job != null && job.query != null && job.revision + 1 == cache.revision()
                            && !job.query.exploredNear(pos)) {
                        job.revision = cache.revision();
                    }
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

    private static void unloadWorld(ServerWorld world) {
        forgetCache(world);
        for (Session session : List.copyOf(SESSIONS.values())) {
            if (session.world != world) continue;
            ServerPlayerEntity player = session.player;
            if (player.getServerWorld() != world && world.getServer().getPlayerManager().getPlayer(player.getUuid()) == player) {
                resetPlayer(player);
            } else {
                removePlayer(player.getUuid());
            }
        }
    }

    private static void forgetCache(ServerWorld world) {
        NavigationWorld cache = WORLDS.remove(world);
        if (cache != null) WORK.cancel(cache);
    }

    private static void resetWorld(ServerWorld world) {
        forgetCache(world);
        for (Session session : SESSIONS.values()) if (session.world == world) stop(session);
    }
}
