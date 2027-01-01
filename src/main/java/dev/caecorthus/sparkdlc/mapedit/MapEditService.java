package dev.caecorthus.sparkdlc.mapedit;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.command.WatheGhostDividendCommand;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditApplyC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditLobbyS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditRoomDoorC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceActionC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket;
import dev.caecorthus.sparkdlc.round.mapcontrol.LegacyMapMode;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyBots;
import dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The server side of the map editor: who may edit, the sessions, and the round trip of the shared draft.
 * <p>
 * The editor permission ({@link SparkDlcPermissions#mapEdit}) is re-checked on every
 * packet — the command tree's {@code requires} only guards the chat entry, never the protocol. The storage layer
 * ({@code SlimeMapEdits}) deliberately knows nothing about permissions; every check lives here.
 * <p>
 * Sessions belong to the storage layer: one shared editing copy per map, every editor of the same map in the same
 * physical world. This service tracks only what the protocol needs on top — the configuration revision mirror and
 * the editor's return position — keyed by player. Changes are field-merged into the shared draft (never a blind
 * overwrite), the draft persists across exits and restarts, and only the explicit publish rewrites the template.
 * 地图编辑器的服务端：谁能编辑、会话以及共享草稿的往返。
 * <p>
 * 编辑权限（{@link SparkDlcPermissions#mapEdit}）逐包重新校验——命令树的 {@code requires}
 * 只把守聊天入口，管不到协议。存储层（{@code SlimeMapEdits}）有意不了解权限；全部检查都在这里。
 * <p>
 * 会话属于存储层：每张地图一个共享编辑副本，同图的每名编辑者身处同一个物理世界。本服务只记录协议在此之上需要的东西——
 * 配置修订号镜像与编辑者的返回位置——按玩家 keyed。修改以字段级合并写入共享草稿（绝不盲目覆盖），草稿跨退出与重启持久化，
 * 只有显式发布会重写模板。
 */
public final class MapEditService {
    private static final String KEY_PREFIX = "commands.sparkdlc.mapedit.";
    private static final String OLD_ROUNDS_NOTICE =
            "The map editor is unavailable while the old rounds are on; turn them off first: /sparkdlc slimeMap legacy off";
    /** CAS retries before a save is reported as failed; same-thread writes make even one retry rare. / CAS 重试上限；同线程写入使一次重试都很少见。 */
    private static final int MAX_CAS_RETRIES = 8;

    /** What the protocol tracks per editing player, beyond what the storage session already knows. / 协议按编辑玩家跟踪的内容，存储会话已知的部分之外。 */
    private record EditorState(Identifier mapId, long revision, net.minecraft.world.GameMode returnGameMode) {
        EditorState withRevision(long newRevision) {
            return new EditorState(mapId, newRevision, returnGameMode);
        }
    }

    /** One in-flight explicit exit: the save must be durable before the member leaves the copy. */
    private record PendingClose(Identifier mapId, long startedTick) { }

    private static final Map<UUID, EditorState> EDITORS = new LinkedHashMap<>();
    private static final Map<UUID, Map<Identifier, Long>> SAVE_ACKS = new LinkedHashMap<>();
    private record SaveStatus(long id, String state, @Nullable String error) { }
    private static final Map<UUID, Map<Identifier, SaveStatus>> SAVE_STATUS = new LinkedHashMap<>();
    private static final Map<UUID, Map<Identifier, MapEditConfig.OrientedPos>> CAMERAS = new LinkedHashMap<>();
    /** Editors still waiting for their first state push because the copy was not ready when they joined. / 因加入时副本未就绪、仍在等待首次状态推送的编辑者。 */
    private static final Map<UUID, Identifier> PENDING_FIRST_STATE = new LinkedHashMap<>();
    /** Editors whose explicit close is waiting on the durable draft write. / 显式关闭正在等待草稿落盘的编辑者。 */
    private static final Map<UUID, PendingClose> PENDING_CLOSE = new LinkedHashMap<>();
    /** A switch keeps tool eligibility while the old copy becomes durable and releases its heap. */
    private static final Map<UUID, PendingSwitch> PENDING_SWITCH = new LinkedHashMap<>();
    private static final class PendingSwitch {
        final EditorState previous;
        /** The map the switch lands on; a later request while it is pending replaces it. / 切换落到的地图；待切换期间的后续请求会替换它。 */
        Identifier target;
        boolean durable;
        PendingSwitch(EditorState previous, Identifier target) { this.previous = previous; this.target = target; }
    }

    public static boolean isSwitching(ServerPlayerEntity player) { return PENDING_SWITCH.containsKey(player.getUuid()); }
    public static boolean isClosing(ServerPlayerEntity player) { return PENDING_CLOSE.containsKey(player.getUuid()); }

    /**
     * Where an editor stood when this service moved them into an editing copy: the place the exit gives back.
     * Recorded only at that move, so a player the service never moved has no origin and is never teleported.
     * 本服务把编辑者送进编辑副本时他们所站的位置：退出时归还的地方。只在那次传送时记录，因此本服务从未移动过的玩家没有
     * 来处，也绝不会被传送。
     */
    private record Origin(RegistryKey<World> world, double x, double y, double z, float yaw, float pitch) { }

    private static final Map<UUID, Origin> ORIGINS = new LinkedHashMap<>();
    /** How often the editors' permission is re-read between packets. / 两个数据包之间重读编辑者权限的间隔。 */
    private static final int PERMISSION_SWEEP_TICKS = 20;
    /** Editors verified to stand inside their copy at least once; only those can become stale. / 至少一次确认站在副本内的编辑者；只有他们才可能残留。 */
    private static final java.util.Set<UUID> ENTERED = new java.util.HashSet<>();

    private MapEditService() {
    }

    public static void clearSessions() {
        EDITORS.clear();
        SAVE_ACKS.clear();
        SAVE_STATUS.clear();
        CAMERAS.clear();
        PENDING_FIRST_STATE.clear();
        PENDING_CLOSE.clear();
        PENDING_SWITCH.clear();
        ENTERED.clear();
        ORIGINS.clear();
        LobbyBots.reset();
        MapEditChangeLedger.clear();
    }

    /**
     * Server tick, registered next to the payloads: the editing copy loads asynchronously, so the state push at
     * open time can find no session yet. Editors waiting for their first state are retried here until the copy
     * reports ready — the client screen only leaves its placeholder once the push lands.
     * 服务端 tick，与数据包一同注册：编辑副本异步加载，打开时的状态推送可能找不到会话。等待首次状态的编辑者在这里重试，
     * 直到副本报告就绪——客户端界面只有在推送到达后才离开占位画面。
     *
     * <p>The same tick sweeps stale members: an editor who was confirmed inside the copy and now stands
     * anywhere else — an external teleport, an admin command — is removed from the session and hears the
     * terminal closed packet naming their map, so the client clears the session without waiting. Editors who
     * never arrived (async entry still pending) are exempt: being outside the copy is exactly their expected
     * state. The sweep never touches where the player stands now.
     * 同一 tick 清扫残留成员：曾确认身处副本、现在却站在别处的编辑者——外部传送、管理命令——被移出会话并
     * 收到指名其地图的终态关闭包，客户端据此清理会话而不再等待。从未到达的编辑者（异步入场仍在进行）豁免：
     * 站在副本外正是他们的预期状态。清扫绝不改动玩家当前所在位置。
     *
     * <p>Once a second the tick also re-reads every editor's permission: packets re-check it, but an editor who
     * lost edit access and sends nothing would otherwise stay in creative inside the shared copy,
     * their block changes still going into the shared draft ({@link #endRevokedSessions}).
     * 每秒一次，tick 还重读每名编辑者的权限：数据包会重新校验，但失去编辑权限又不发任何包的编辑者否则会留在共享副本里
     * 保持创造模式，其方块改动仍进入共享草稿（{@link #endRevokedSessions}）。
     */
    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 5 == 0 && LobbyBots.poll(server)) broadcastLobbyState(server);
        if (server.getTicks() % PERMISSION_SWEEP_TICKS == 0) endRevokedSessions(server);
        driveSwitches(server);
        for (Map.Entry<UUID, Identifier> entry : new ArrayList<>(PENDING_FIRST_STATE.entrySet())) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            EditorState state = EDITORS.get(entry.getKey());
            if (player == null || state == null || !state.mapId().equals(entry.getValue())) {
                PENDING_FIRST_STATE.remove(entry.getKey());
                continue;
            }
            // sendState decides readiness itself: it pushes when the configuration is readable and requeues
            // otherwise. / 就绪与否由 sendState 自己判断：配置可读时推送，否则重新排队。
            sendState(player, state);
        }
        sweepStaleMembers(server);
        if (server.getTicks() % 10 == 0) {
            for (var entry : new ArrayList<>(EDITORS.entrySet())) {
                var player = server.getPlayerManager().getPlayer(entry.getKey());
                if (player != null) sendWorkspace(player, entry.getValue().mapId());
            }
        }
    }

    private static void sweepStaleMembers(MinecraftServer server) {
        for (UUID playerId : new ArrayList<>(ENTERED)) {
            EditorState state = EDITORS.get(playerId);
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(playerId);
            if (state == null) {
                ENTERED.remove(playerId);
                continue;
            }
            if (player == null) continue; // a disconnect already ends the session on its own path
            if (PENDING_CLOSE.containsKey(playerId)) continue; // the exit flow owns this member now
            var session = SlimeMapEdits.current(player);
            if (session == null || session.world() == null) continue;
            if (player.getServerWorld() == session.world()) continue;
            ENTERED.remove(playerId);
            PENDING_FIRST_STATE.remove(playerId);
            releaseEditorMode(player, state);
            // Remove only when the mirrored state still belongs to this very session — a player who
            // already moved on to another map keeps their new state untouched.
            // 仅当镜像状态仍属于这个会话时才移除——已经转去另一张图的玩家保留其新状态。
            if (EDITORS.get(playerId) == state) {
                EDITORS.remove(playerId);
                rememberCamera(player, state);
            }
            SlimeMapEdits.close(player);
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "session_ended",
                    "Editing session of %s ended: you left the editing copy",
                    state.mapId().toString()).formatted(Formatting.YELLOW), true);
            ServerPlayNetworking.send(player, new dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket(
                    state.mapId(), true, null));
            broadcastMapList(server);
        }
    }

    /**
     * Ends the session of every editor who no longer passes {@link #mayEdit}: the membership is dropped at once
     * (the storage layer folds and persists the copy when the last member leaves, so nothing they did is lost
     * and nothing is saved as the shared draft on their behalf), their game mode is restored, they are taken out
     * of the copy, and the client hears the terminal closed packet.
     * 结束每名不再通过 {@link #mayEdit} 的编辑者的会话：成员资格立即撤销（最后一名成员离开时存储层会折叠并持久化副本，
     * 因此他们做过的事不会丢，也不会替他们存成共享草稿），恢复游戏模式，把人带出副本，客户端收到终态关闭包。
     */
    private static void endRevokedSessions(MinecraftServer server) {
        for (Map.Entry<UUID, EditorState> entry : new ArrayList<>(EDITORS.entrySet())) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null || mayEdit(player)) continue;
            EditorState state = entry.getValue();
            UUID playerId = entry.getKey();
            PENDING_SWITCH.remove(playerId);
            PENDING_FIRST_STATE.remove(playerId);
            PENDING_CLOSE.remove(playerId);
            ENTERED.remove(playerId);
            EDITORS.remove(playerId);
            SlimeMapEdits.close(player);
            returnToEntry(player, server, state);
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "permission_lost",
                    "Editing session of %s ended: you no longer have permission to edit maps",
                    state.mapId().toString()).formatted(Formatting.RED));
            ServerPlayNetworking.send(player, new dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket(
                    state.mapId(), true, null));
            broadcastMapList(server);
            broadcastState(server, state.mapId());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Permission and entry / 权限与入口
    // ---------------------------------------------------------------------------------------------

    public static boolean mayEdit(ServerPlayerEntity player) {
        return SparkDlcPermissions.mapEdit().test(player.getCommandSource());
    }

    /**
     * Whether the player is a living participant of a round: the game of the world they stand in is not inactive,
     * they hold a role and are not dead. Such a player may not open a session — it would move them out of the
     * round world into creative while Wathe still counts them alive. Spectators, the dead and lobby players pass.
     * 玩家是否是一局对局中存活的参与者：所在世界的对局不处于未开始状态、持有职业且未死亡。这样的玩家不得打开会话——那会把
     * 他们移出对局世界并切到创造模式，而 Wathe 仍把他们算作存活。旁观者、死者与大厅玩家可以打开。
     */
    public static boolean isLivingRoundParticipant(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE
                && game.hasAnyRole(player.getUuid()) && !game.isPlayerDead(player.getUuid());
    }

    /**
     * The {@code /sparkdlc map edit} entry: authorize the client to open the editor screen. Everything after this
     * point is protocol-driven and re-validated per packet.
     * {@code /sparkdlc map edit} 入口：授权客户端打开编辑界面。此后的一切都由协议驱动并逐包重新校验。
     */
    public static void openEditorScreen(ServerPlayerEntity player) {
        setEditorTools(player, OpenMapEditorS2CPacket.ON);
    }

    public static void setEditorTools(ServerPlayerEntity player, int action) {
        if (!mayEdit(player)) return;
        if (action != OpenMapEditorS2CPacket.OFF && refusedUnderOldRounds(player)) return;
        ServerPlayNetworking.send(player, new OpenMapEditorS2CPacket(action));
    }

    /**
     * Under the old rounds ({@link LegacyMapMode}) nothing drives the editing copies, so a session opened there
     * would load for ever: entering the editor is refused with one line that says how to get it back.
     * 旧版开局（{@link LegacyMapMode}）下没有任何东西推进编辑副本，在那里打开的会话会一直加载下去：因此拒绝进入编辑器，
     * 并用一句话说明如何恢复。
     */
    private static boolean refusedUnderOldRounds(ServerPlayerEntity player) {
        if (!LegacyMapMode.enabled(player.getServer())) return false;
        player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "old_rounds", OLD_ROUNDS_NOTICE)
                .formatted(Formatting.RED));
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Packet handlers / 数据包处理器
    // ---------------------------------------------------------------------------------------------

    /** Refresh: the lobby state, the map list, plus the state of the sender's open session when one exists. / 刷新：大厅状态、地图列表，以及发送者已打开会话的状态（如果存在）。 */
    public static void handleRefresh(ServerPlayerEntity player) {
        if (!mayEdit(player)) {
            return;
        }
        sendLobbyState(player);
        sendMapList(player);
        EditorState state = EDITORS.get(player.getUuid());
        if (state != null) {
            sendState(player, state);
        }
    }

    /**
     * The lobby state on its own: the shared overworld's {@code MapVariables} in its flat form. Sent on refresh and
     * after every lobby change, so the lobby tab works before any map session exists — a zero-map server configures
     * its public ready area here.
     * 独立的大厅状态：共享主世界的 {@code MapVariables} 扁平形态。刷新时与每次大厅变更后发送，因此大厅页签在任何地图会话
     * 存在之前就能工作——零地图的服务器就在这里配置它的公共准备区。
     */
    private static void sendLobbyState(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ServerPlayNetworking.send(player, new MapEditLobbyS2CPacket(lobbySnapshot(player)));
    }

    /** UI hint only. Shared lobby writes and maintenance packets still require admin access server-side.
     * 仅供界面展示；共享大厅写入与维护包仍在服务端校验管理员权限。 */
    public static final String LOBBY_READ_ONLY = "SparkLobbyReadOnly";

    private static NbtCompound lobbySnapshot(ServerPlayerEntity player) {
        NbtCompound snapshot = lobbySnapshot(player.getServer().getOverworld());
        if (!MapMaintenanceService.mayMaintain(player)) {
            snapshot.putBoolean(LOBBY_READ_ONLY, true);
        }
        return snapshot;
    }

    private static NbtCompound lobbySnapshot(ServerWorld lobby) {
        NbtCompound snapshot = MapSelectionSettings.lobbyDefaults(lobby, new NbtCompound());
        MapVariablesWorldComponent.KEY.get(lobby).writeToNbt(snapshot, lobby.getRegistryManager());
        // The round rules and the test-bot availability ride along: the lobby rules page reads both. / 对局规则与测试假人
        // 可用性随快照下发：大厅规则页读取二者。
        NbtCompound rules = dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.root()
                .getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(MapRules.KEY);
        if (!rules.isEmpty()) MapEditConfig.configuration(snapshot).put(MapRules.KEY, rules.copy());
        var auto = dev.doctor4t.wathe.cca.AutoStartComponent.KEY.get(lobby);
        snapshot.putInt(LOBBY_AUTO_START_TICKS, auto.startTime);
        var mode = dev.doctor4t.wathe.cca.GameWorldComponent.KEY.get(lobby).getGameMode();
        snapshot.putInt(LOBBY_MODE_PLAYERS, mode == null ? MapRules.DEFAULT_MIN_PLAYERS : mode.minPlayerCount);
        snapshot.putBoolean(LOBBY_CARPET, LobbyBots.available());
        snapshot.putBoolean(LOBBY_IGNORES_PLAYER_LIMITS, dev.doctor4t.wathe.WatheConfig.ignoreMapPlayerLimit);
        snapshot.putInt(LOBBY_BOTS, LobbyBots.online(lobby.getServer()).size());
        snapshot.put(LOBBY_DIVIDENDS, serverDividends(lobby));
        return snapshot;
    }

    /** The server's role dividends by rule key: what a map that sets none plays with. / 服务器的阵营除数（按规则键）：未设置的地图沿用它们。 */
    private static NbtCompound serverDividends(ServerWorld lobby) {
        NbtCompound dividends = new NbtCompound();
        GameWorldComponent game = GameWorldComponent.KEY.get(lobby);
        dividends.putInt(MapRules.Field.KILLER_DIVIDEND.key, game.getKillerDividend());
        dividends.putInt(MapRules.Field.VIGILANTE_DIVIDEND.key, game.getVigilanteDividend());
        dividends.putInt(MapRules.Field.NEUTRAL_DIVIDEND.key, game.getNeutralDividend());
        dividends.putInt(MapRules.Field.THIRD_FACTION_DIVIDEND.key,
                SparkFactionApi.thirdFactionDividend(lobby.getServer()));
        dividends.putInt(MapRules.Field.GHOST_DIVIDEND.key, WatheGhostDividendCommand.dividend(lobby.getServer()));
        return dividends;
    }

    /** Lobby snapshot keys beside the variables: Wathe's current countdown, the mode threshold, Carpet and its bots. */
    public static final String LOBBY_AUTO_START_TICKS = "SparkAutoStartTicks", LOBBY_MODE_PLAYERS = "SparkModePlayers",
            LOBBY_CARPET = "SparkCarpet", LOBBY_BOTS = "SparkBots";
    /** Lobby snapshot key: the server's role dividends ({@link #serverDividends}). / 大厅快照键：服务器的阵营除数。 */
    public static final String LOBBY_DIVIDENDS = "SparkRoleDividends";
    /**
     * Lobby snapshot key: Wathe's {@code ignoreMapPlayerLimit} switch (on by default). While it is on Wathe lists every
     * map for any player count and skips the vote's minimum, so the player bounds of the rules do nothing; the rules
     * pages say so. / 大厅快照键：Wathe 的 {@code ignoreMapPlayerLimit} 开关（默认开启）。开启时 Wathe 对任何人数都列出全部地图
     * 并跳过投票的最少人数，规则里的人数范围因此不起作用；规则页会说明这一点。
     */
    public static final String LOBBY_IGNORES_PLAYER_LIMITS = "SparkIgnoresPlayerLimits";
    /** Lobby apply keys of a test-bot request: "spawn" with a count, or "clear". / 测试假人请求的键。 */
    public static final String LOBBY_BOT_ACTION = "SparkBotAction", LOBBY_BOT_COUNT = "SparkBotCount";

    /** Every online editor hears a lobby change: the ready area is public configuration. / 每名在线编辑者都会收到大厅变更：准备区是公共配置。 */
    private static void broadcastLobbyState(MinecraftServer server) {
        NbtCompound lobbyVariables = lobbySnapshot(server.getOverworld());
        MapEditLobbyS2CPacket packet = new MapEditLobbyS2CPacket(lobbyVariables);
        lobbyVariables.putBoolean(LOBBY_READ_ONLY, true);
        MapEditLobbyS2CPacket readOnly = new MapEditLobbyS2CPacket(lobbyVariables);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (mayEdit(player)) {
                ServerPlayNetworking.send(player, MapMaintenanceService.mayMaintain(player) ? packet : readOnly);
            }
        }
    }

    /** Open or join the shared editing session of a map. / 打开或加入一张地图的共享编辑会话。 */
    public static void handleOpen(ServerPlayerEntity player, Identifier mapId) {
        if (!mayEdit(player)) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        if (refusedUnderOldRounds(player)) {
            ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(mapId, OLD_ROUNDS_NOTICE));
            return;
        }
        if (!isKnownMap(server, mapId)) {
            if (EDITORS.containsKey(player.getUuid())) handleClose(player);
            ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(mapId, "Unknown map: " + mapId));
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "unknown_map",
                    "Unknown map: %s", mapId.toString()).formatted(Formatting.RED));
            return;
        }
        String compatibilityProblem = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.editingProblem(mapId);
        if (compatibilityProblem != null) {
            ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(mapId, compatibilityProblem));
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "open_failed",
                    "Could not open the editing session of %s: %s", mapId.toString(), compatibilityProblem).formatted(Formatting.RED));
            return;
        }
        PendingSwitch switching = PENDING_SWITCH.get(player.getUuid());
        if (switching != null) {
            // The switch answers when it lands, and it lands on the map asked for last: the next copy is not
            // loading yet (that waits for the old one to be released), so a newer request simply replaces the
            // target. Dropping it instead left the client waiting for a state that never came, and the state of
            // the older target, which the client no longer expects, was ignored on arrival.
            // 切换落地时作答，并落在最后请求的那张图上：下一个副本尚未开始加载（要等旧副本释放），因此更新的请求直接替换目标。
            // 若把它丢弃，客户端会一直等一个永远不来的状态，而较早目标的状态到达时客户端已不再期待、会被忽略。
            switching.target = mapId;
            return;
        }
        EditorState existing = EDITORS.get(player.getUuid());
        if (existing == null && isLivingRoundParticipant(player)) {
            ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(mapId,
                    "You are alive in a running round; the map editor opens once you are out of the round."));
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "open_in_round",
                    "You are alive in a running round; the map editor opens once you are out of the round")
                    .formatted(Formatting.RED));
            return;
        }
        if (existing != null && existing.mapId().equals(mapId)) {
            // Reopening the same map unambiguously stays: a close-save started earlier this
            // session must not remove the member from under the fresh edit.
            // 重开同一张图明确意味着留下：本次会话早先启动的关闭保存绝不能在新编辑脚下移除成员。
            if (PENDING_CLOSE.remove(player.getUuid()) != null) {
                SlimeMapEdits.cancelCloseSave(player);
            }
            sendState(player, existing);
            return;
        }
        var returnMode = existing == null ? player.interactionManager.getGameMode() : existing.returnGameMode();
        if (existing != null) {
            if (PENDING_CLOSE.containsKey(player.getUuid())) {
                ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(mapId, "The current map is still closing; retry after the save finishes."));
                return;
            }
            beginSwitch(player, server, existing, mapId);
            return;
        }
        try {
            SlimeMapEdits.open(server, mapId, player);
        } catch (IOException | RuntimeException error) {
            String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
            ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(mapId, message));
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "open_failed",
                    "Could not open the editing session of %s: %s", mapId.toString(), message).formatted(Formatting.RED));
            return;
        }
        long revision;
        try {
            revision = SlimeMapEdits.configRevision(mapId);
        } catch (IllegalStateException error) {
            revision = 0;
        }
        EDITORS.put(player.getUuid(), new EditorState(mapId, revision, returnMode));
        sendState(player, EDITORS.get(player.getUuid()));
        broadcastMapList(server);
        broadcastState(server, mapId);
    }

    private static void beginSwitch(ServerPlayerEntity player, MinecraftServer server, EditorState previous, Identifier target) {
        rememberCamera(player, previous);
        PendingSwitch pending = new PendingSwitch(previous, target);
        PENDING_SWITCH.put(player.getUuid(), pending);
        PENDING_FIRST_STATE.remove(player.getUuid());
        PENDING_CLOSE.remove(player.getUuid());
        ENTERED.remove(player.getUuid());
        SlimeMapEdits.closeAfterSave(player).whenComplete((saved, error) -> server.execute(() -> {
            if (PENDING_SWITCH.get(player.getUuid()) != pending || !server.isRunning()) return;
            if (error != null || !Boolean.TRUE.equals(saved)) {
                PENDING_SWITCH.remove(player.getUuid());
                ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(pending.target,
                        "Could not preserve the previous map; its editing session is kept. Retry after saving."));
                sendState(player, previous);
                return;
            }
            // A brief transfer out of the copy (back to where the editor came from) lets vanilla drop the old
            // player's tickets before recycling. The pending-switch marker continues to exclude this editor
            // from votes throughout.
            // 短暂移出副本（回到编辑者的来处）让原版在回收前释放旧玩家的票据。待切换标记在此期间继续把这名编辑者排除在投票之外。
            returnToEntry(player, server, previous);
            pending.durable = true;
        }));
    }

    private static void driveSwitches(MinecraftServer server) {
        for (var entry : new ArrayList<>(PENDING_SWITCH.entrySet())) {
            PendingSwitch pending = entry.getValue();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null) { PENDING_SWITCH.remove(entry.getKey()); continue; }
            if (!pending.durable) continue;
            // The old copy is released only once nobody stands in it. Whoever is still there without a
            // membership is not editing and would hold this switch up for as long as they stay, so they are
            // moved to the lobby; an editor whose own exit is about to take them back is left to it.
            // 旧副本只有在无人站在其中时才会释放。仍在那里却没有成员资格的人并不在编辑，他们待多久这次切换就卡多久，
            // 因此把他们移到大厅；自己的退出流程即将把其送回的编辑者则交给那个流程。
            for (ServerPlayerEntity stray : SlimeMapEdits.strandedIn(pending.previous.mapId())) {
                if (ORIGINS.containsKey(stray.getUuid())) continue;
                ServerWorld lobby = server.getOverworld();
                var spawn = SlimeMaps.lobbySpawn(lobby);
                stray.teleport(lobby, spawn.pos.x, spawn.pos.y, spawn.pos.z, spawn.yaw, spawn.pitch);
            }
            if (!SlimeMapEdits.releaseUnused(pending.previous.mapId())) continue;
            PENDING_SWITCH.remove(entry.getKey());
            EDITORS.remove(entry.getKey());
            handleOpen(player, pending.target);
        }
    }

    /**
     * Save the editor's working copy into the shared draft. The merge is field-level and three-way: a field the
     * user changed since the base they started from keeps the user's value, and everything else follows the current
     * draft — so two collaborators editing different rows never erase each other, and the CAS retry below covers
     * the rare same-tick overlap on the same rows.
     * 把编辑者的工作副本保存进共享草稿。合并是字段级三路的：用户相对其起始基础改过的字段保留用户的值，其余跟随当前草稿——
     * 因此两名协作者编辑不同的行互不抹除，下面的 CAS 重试覆盖同一行上罕见的同 tick 重叠。
     */
    public static void handleApply(ServerPlayerEntity player, MapEditApplyC2SPacket payload) {
        MinecraftServer server = player.getServer();
        if (server == null || !mayEdit(player)) return;
        if (isSwitching(player)) {
            replySave(player, payload, "failed", Text.translatableWithFallback(KEY_PREFIX + "save_switching", "Wait for the map switch to complete"));
            return;
        }
        EditorState state = EDITORS.get(player.getUuid());
        Identifier mapId = payload.mapId();
        if (state == null || !state.mapId().equals(mapId)) {
            // No matching map session: the lobby half of the save is still valid on its own — a zero-map server
            // configures its public ready area this way. Without a lobby half the save is what it looks like.
            // 没有匹配的地图会话：保存的大厅一半仍然独立有效——零地图的服务器正是这样配置公共准备区的。没有大厅一半的保存
            // 就是它看起来的样子。
            if (payload.lobbyVariables() != null) {
                applyLobby(player, payload.lobbyVariables());
                if (mapId == null) return;
            }
            Text error = Text.translatableWithFallback(KEY_PREFIX + "no_session", "You are not editing this map");
            replySave(player, payload, "failed", error);
            if (payload.save()) player.sendMessage(error.copy().formatted(Formatting.RED));
            return;
        }
        if (payload.baseTag() == null || payload.config() == null
                || !MapSelectionSettings.valid(payload.baseTag()) || !MapSelectionSettings.valid(payload.config())) {
            replySave(player, payload, "failed", Text.translatableWithFallback(KEY_PREFIX + "save_failed",
                    "Could not save the shared draft; changes remain staged"));
            return;
        }
        if (SlimeMapEdits.publishInFlight(mapId) || SlimeMapEdits.resetInFlight(mapId)) {
            Text busy = Text.translatableWithFallback(KEY_PREFIX + "save_wait_operation",
                    "Wait for publishing or reset to finish before saving");
            replySave(player, payload, "failed", busy);
            if (payload.save()) player.sendMessage(busy.copy().formatted(Formatting.YELLOW));
            return;
        }
        boolean written = false;
        NbtCompound savedBefore = null;
        NbtCompound savedAfter = null;
        long revision = state.revision();
        for (int attempt = 0; attempt < MAX_CAS_RETRIES && !written; attempt++) {
            NbtCompound current;
            try {
                current = SlimeMapEdits.draftConfig(mapId);
                // The CAS expectation is re-read every attempt: same-tick collaborators make the mirror stale.
                // A not-ready session never reaches this far — draftConfig throws first — so a revision of 0
                // is the legitimate starting point of a fresh draft, never an error.
                // CAS 期望值每次尝试都重读：同 tick 的协作者会让镜像变旧。未就绪的会话根本走不到这里——draftConfig
                // 会先抛异常——因此修订号 0 是新草稿的合法起点，绝不是错误。
                revision = SlimeMapEdits.configRevision(mapId);
                NbtCompound merged = MapEditConfig.mergeFields(payload.baseTag(), current, payload.config());
                written = SlimeMapEdits.writeConfig(mapId, merged, revision);
                if (written) {
                    savedBefore = current.copy();
                    savedAfter = merged.copy();
                }
            } catch (IllegalStateException error) {
                Text message = Text.translatableWithFallback(KEY_PREFIX + "save_busy",
                        "The draft of %s cannot be written right now: %s", displayName(mapId), error.getMessage());
                replySave(player, payload, "failed", message);
                if (payload.save()) player.sendMessage(message.copy().formatted(Formatting.RED));
                EDITORS.put(player.getUuid(), state.withRevision(SlimeMapEdits.configRevision(mapId)));
                sendState(player, EDITORS.get(player.getUuid()));
                return;
            }
        }
        if (!written) {
            Text conflict = Text.translatableWithFallback(KEY_PREFIX + "save_conflict",
                    "The draft of %s changed while you saved; your latest state was re-sent, save again", mapId.toString());
            replySave(player, payload, "failed", conflict);
            if (payload.save()) player.sendMessage(conflict.copy().formatted(Formatting.RED));
            EDITORS.put(player.getUuid(), state.withRevision(SlimeMapEdits.configRevision(mapId)));
            sendState(player, EDITORS.get(player.getUuid()));
            return;
        }
        revision = revision + 1;
        EDITORS.put(player.getUuid(), state.withRevision(revision));
        if (savedBefore != null && savedAfter != null)
            MapEditChangeLedger.recordConfig(mapId, player.getUuid(), savedBefore, savedAfter);
        applyLobby(player, payload.lobbyVariables());
        if (!payload.save()) {
            broadcastState(server, mapId);
            return;
        }
        replySave(player, payload, "saving", null);
        SlimeMapEdits.save(mapId, player).whenComplete((saved, error) -> {
            if (!server.isRunning()) return;
            if (error != null || !Boolean.TRUE.equals(saved)) {
                Text message = Text.translatableWithFallback(KEY_PREFIX + "save_failed",
                        "Could not save the shared draft; changes remain staged");
                replySave(player, payload, "failed", message);
                player.sendMessage(message.copy().formatted(Formatting.RED));
            } else {
                SAVE_ACKS.computeIfAbsent(player.getUuid(), ignored -> new LinkedHashMap<>()).merge(mapId, 1L, Long::sum);
                replySave(player, payload, "saved", null);
                player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "saved",
                        "Shared draft of %s saved", displayName(mapId)).formatted(Formatting.YELLOW), true);
            }
            broadcastState(server, mapId);
        });
        broadcastState(server, mapId);
    }

    public static void handleNavigate(ServerPlayerEntity player,
                                      dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket request) {
        if (!mayEdit(player)) return;
        EditorState editor = EDITORS.get(player.getUuid());
        var session = SlimeMapEdits.current(player);
        if (editor == null || !editor.mapId().equals(request.mapId()) || session == null || !session.ready()
                || session.world() != player.getServerWorld() || PENDING_CLOSE.containsKey(player.getUuid())) return;
        if (request.revision() != SlimeMapEdits.configRevision(request.mapId())) {
            sendState(player, editor);
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "navigate_stale",
                    "The point configuration changed; select it again").formatted(Formatting.YELLOW), true);
            return;
        }
        NbtCompound config = SlimeMapEdits.draftConfig(request.mapId());
        MapEditConfig.OrientedPos point;
        if (request.kind() == 0) point = MapEditConfig.spawnPos(config);
        else if (request.kind() == 1) point = MapEditConfig.spectatorSpawnPos(config);
        else if (request.kind() == MapEditNavigateC2SPacket.STRUCTURE) {
            List<MapStructures.Slot> slots = MapStructures.slots(config);
            if (request.roomIndex() < 0 || request.roomIndex() >= slots.size()) return;
            MapStructures.Slot slot = slots.get(request.roomIndex());
            if (request.spawnIndex() >= slot.variants().size()) return;
            Box box = slot.bounds(request.spawnIndex() < 0 ? slot.target() : slot.variants().get(request.spawnIndex()).source());
            point = new MapEditConfig.OrientedPos(box.getCenter().x, box.getCenter().y + 1, box.minZ - 2, 0, 12);
        } else {
            var rooms = MapEditConfig.rooms(config);
            if (request.roomIndex() < 0 || request.roomIndex() >= rooms.size()) return;
            var points = rooms.get(request.roomIndex()).spawnPoints();
            if (request.spawnIndex() < 0 || request.spawnIndex() >= points.size()) return;
            var p = points.get(request.spawnIndex());
            point = new MapEditConfig.OrientedPos(p.x(), p.y(), p.z(), p.yaw(), p.pitch());
        }
        ServerWorld world = session.world();
        if (point == null || !Double.isFinite(point.x()) || !Double.isFinite(point.y()) || !Double.isFinite(point.z())
                || !Float.isFinite(point.yaw()) || !Float.isFinite(point.pitch()) || Math.abs(point.x()) > 29999984
                || Math.abs(point.z()) > 29999984 || point.y() < world.getBottomY() || point.y() >= world.getTopY()
                || !world.getWorldBorder().contains(net.minecraft.util.math.BlockPos.ofFloored(point.x(), point.y(), point.z()))) return;
        player.teleport(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        player.fallDistance = 0;
        player.getAbilities().flying = true;
        player.sendAbilitiesUpdate();
    }

    public static void handleRoomDoor(ServerPlayerEntity player, MapEditRoomDoorC2SPacket request) {
        if (!mayEdit(player) || isSwitching(player) || PENDING_CLOSE.containsKey(player.getUuid())) return;
        var editor = EDITORS.get(player.getUuid());
        var session = SlimeMapEdits.current(player);
        Identifier mapId = request.mapId();
        var world = player.getServerWorld();
        if (editor == null || !editor.mapId().equals(mapId) || session == null || !session.ready() || session.closed()
                || !session.mapId().equals(mapId) || session.world() != world
                || !world.getRegistryKey().getValue().equals(request.worldId())) return;
        if (request.revision() != SlimeMapEdits.configRevision(mapId)) {
            sendState(player, editor);
            player.sendMessage(Text.translatable("screen.sparkdlc.mapedit.room_door.stale"), true);
            return;
        }
        if (SlimeMapEdits.simulating(mapId) || SlimeMapEdits.publishInFlight(mapId) || SlimeMapEdits.resetInFlight(mapId)
                || SlimeMapEdits.workspace(mapId, player.getUuid()).getBoolean("saving")) {
            player.sendMessage(Text.translatable("screen.sparkdlc.mapedit.room_door.busy"), true);
            return;
        }
        // Bind only against saved rooms: the draft holds every editor's staged edits, and a staged rename that its
        // editor later discards would leave a door locked to a key no round issues.
        // 只按已保存的房间绑定：草稿里有所有编辑者暂存的修改，若暂存的改名之后被其编辑者撤销，门就会锁在一把不会发放的钥匙上。
        if (SlimeMapEdits.hasUnsavedChanges(mapId)) {
            player.sendMessage(Text.translatable("screen.sparkdlc.mapedit.room_door.save_first"), true);
            return;
        }
        var result = MapEditRoomDoors.change(player, SlimeMapEdits.draftConfig(mapId), request.roomIndex(), request.hit(), request.bind());
        String key = result.name().toLowerCase(java.util.Locale.ROOT);
        player.sendMessage(Text.translatable("screen.sparkdlc.mapedit.room_door." + key), true);
        if (result == MapEditRoomDoors.Result.BOUND || result == MapEditRoomDoors.Result.UNBOUND) {
            broadcastWorkspace(world.getServer(), mapId);
        }
    }
    public static void handleWorkspaceAction(ServerPlayerEntity player, Identifier mapId, int action) {
        if (!mayEdit(player) || isSwitching(player)) return;
        EditorState editor = EDITORS.get(player.getUuid());
        var session = SlimeMapEdits.current(player);
        if (editor == null || !editor.mapId().equals(mapId) || session == null || !session.ready()
                || session.world() != player.getServerWorld()) return;
        switch (action) {
            case MapEditWorkspaceActionC2SPacket.ROLL_STRUCTURES, MapEditWorkspaceActionC2SPacket.RESET_STRUCTURES -> {
                if (session.closed() || !session.mapId().equals(mapId) || isClosing(player) || !player.isCreative()) return;
                var result = SlimeMapEdits.previewStructures(mapId, player.getUuid(),
                        action == MapEditWorkspaceActionC2SPacket.RESET_STRUCTURES);
                if (result == null) {
                    player.sendMessage(Text.translatable(KEY_PREFIX + "structures_busy"), true);
                    return;
                }
                result.whenComplete((done, error) -> {
                    if (session.closed() || player.getServerWorld() != session.world()) return;
                    boolean success = error == null && Boolean.TRUE.equals(done);
                    player.sendMessage(Text.translatable(KEY_PREFIX + (success ? "structures_done" : "structures_failed")), true);
                    sendWorkspace(player, mapId);
                });
            }
            case dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceActionC2SPacket.STATS -> {
                var server = player.getServer();
                if (server == null) return;
                var scan = SlimeMapEdits.statistics(mapId);
                // Both start and terminal failure are observable; a rejected scan must not leave a spinner behind.
                // 起始状态与失败终态都要可见，扫描失败后不可遗留无限加载状态。
                if (!scan.isDone()) broadcastWorkspace(server, mapId);
                scan.whenComplete((stats, failure) -> server.execute(() -> {
                    if (server.isRunning()) broadcastWorkspace(server, mapId);
                }));
            }
            case dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceActionC2SPacket.RECOVER,
                 dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceActionC2SPacket.DELETE_RECOVERY -> {
                SlimeMapEdits.resolveRecoveryAsync(mapId,
                        action == dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceActionC2SPacket.RECOVER)
                        .whenComplete((ignored, failure) -> player.getServer().execute(() -> {
                            if (failure != null) player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "recovery_failed",
                                    "Could not resolve the recovery snapshot: %s", String.valueOf(failure.getMessage())).formatted(Formatting.RED));
                            broadcastState(player.getServer(), mapId);
                            broadcastWorkspace(player.getServer(), mapId);
                        }));
            }
            case dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceActionC2SPacket.RESET_PUBLISHED -> {
                var server = player.getServer();
                if (server == null || isSwitching(player) || PENDING_CLOSE.containsKey(player.getUuid())) return;
                var reset = SlimeMapEdits.resetPublishedAsync(mapId, player.getUuid());
                broadcastWorkspace(server, mapId);
                reset.whenComplete((ignored, failure) -> server.execute(() -> {
                    if (!server.isRunning()) return;
                    if (failure != null) player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "reset_failed",
                            "Could not restore the published version: %s", String.valueOf(failure.getMessage())).formatted(Formatting.RED));
                    broadcastState(server, mapId);
                    broadcastWorkspace(server, mapId);
                    broadcastMapList(server);
                }));
            }
            default -> { }
        }
    }

    private static void replySave(ServerPlayerEntity player, MapEditApplyC2SPacket request, String state, @Nullable Text error) {
        Identifier mapId = request.mapId();
        if (!request.save() || request.requestId() <= 0 || mapId == null) return;
        var byMap = SAVE_STATUS.computeIfAbsent(player.getUuid(), ignored -> new LinkedHashMap<>());
        SaveStatus previous = byMap.get(mapId);
        if (previous != null && request.requestId() < previous.id()) return;
        byMap.put(mapId, new SaveStatus(request.requestId(), state, error == null ? null : error.getString()));
        sendWorkspace(player, mapId, true);
    }

    private static void sendWorkspace(ServerPlayerEntity player, Identifier mapId) {
        sendWorkspace(player, mapId, false);
    }

    private static void sendWorkspace(ServerPlayerEntity player, Identifier mapId, boolean saveReply) {
        NbtCompound info;
        try {
            info = SlimeMapEdits.workspace(mapId, player.getUuid());
        } catch (IllegalStateException ignored) {
            if (!saveReply) return;
            info = new NbtCompound();
        }
        info.putLong("saveAck", SAVE_ACKS.getOrDefault(player.getUuid(), Map.of()).getOrDefault(mapId, 0L));
        SaveStatus status = SAVE_STATUS.getOrDefault(player.getUuid(), Map.of()).get(mapId);
        info.putLong("saveRequestId", status == null ? 0 : status.id());
        if (status != null) {
            info.putString("saveStatus", status.state());
            if (status.error() != null) info.putString("saveResultError", status.error());
        }
        ServerPlayNetworking.send(player, new dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceS2CPacket(mapId, info));
    }

    private static void broadcastWorkspace(MinecraftServer server, Identifier mapId) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            EditorState state = EDITORS.get(player.getUuid());
            if (state != null && state.mapId().equals(mapId)) sendWorkspace(player, mapId);
        }
    }

    /**
     * Discards this editor's recorded configuration and world changes, preserving later changes. The personal
     * undo list is consumed only after the reverted configuration was written: a refusal (a save, publication or
     * reset in flight, a lost CAS) leaves both the draft and the list as they were.
     * 丢弃该编辑者记录在案的配置与世界改动，保留之后的改动。个人撤销列表只在回退后的配置写入成功后才被消耗：被拒绝时
     * （保存、发布或重置在途，或 CAS 失败）草稿与列表都保持原样。
     */
    public static void handleDiscardMine(ServerPlayerEntity player, Identifier mapId) {
        if (!mayEdit(player) || isSwitching(player)) return;
        MinecraftServer server = player.getServer();
        EditorState state = EDITORS.get(player.getUuid());
        if (server == null || state == null || !state.mapId().equals(mapId)) return;
        var session = SlimeMapEdits.current(player);
        if (session == null || !session.ready() || session.world() != player.getServerWorld()) return;
        if (SlimeMapEdits.workspace(mapId, player.getUuid()).getBoolean("saving") || SlimeMapEdits.publishInFlight(mapId)
                || SlimeMapEdits.resetInFlight(mapId)) return;
        NbtCompound current;
        try {
            current = SlimeMapEdits.draftConfig(mapId);
        } catch (IllegalStateException error) {
            return;
        }
        MapEditChangeLedger.ConfigDiscard plan = MapEditChangeLedger.planDiscardMine(mapId, player.getUuid(), current);
        MapEditChangeLedger.DiscardResult result = plan.result();
        if (result.reverted() > 0) {
            boolean written = false;
            try {
                for (int attempt = 0; attempt < MAX_CAS_RETRIES && !written; attempt++) {
                    long revision = SlimeMapEdits.configRevision(mapId);
                    written = SlimeMapEdits.writeConfig(mapId, result.restored(), revision);
                }
            } catch (IllegalStateException error) {
                return; // frozen draft: nothing was reverted, the undo list is intact / 草稿冻结：什么都没回退，撤销列表完好
            }
            if (!written) return;
        }
        MapEditChangeLedger.commitDiscardMine(mapId, plan);
        var blockResult = MapEditChangeLedger.discardBlocks(mapId, player.getUuid(), player.getServerWorld());
        int reverted = result.reverted() + blockResult.reverted();
        int skipped = result.skipped() + blockResult.skipped();
        ServerPlayNetworking.send(player, new dev.caecorthus.sparkdlc.mapedit.net.MapEditDiscardResultS2CPacket(
                mapId, reverted, skipped));
        player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "discarded",
                "Discarded %s changes; %s skipped because they changed later",
                Integer.toString(reverted), Integer.toString(skipped)).formatted(Formatting.YELLOW), true);
        broadcastState(server, mapId);
    }

    /**
     * The shared lobby is the overworld's own configuration, and only the overworld's: the apply validates
     * administrator permission separately from the map draft, targets {@code server.getOverworld()} here and writes both halves —
     * the ready area and the oriented spawn — atomically through the single lobby file. The spawn keys are
     * optional: a tree without any of them is the legacy shape and keeps the existing spawn, while a partial
     * or broken group (non-finite axis, out-of-height y, pitch beyond ninety degrees) refuses the whole save —
     * a half-applied lobby is exactly what this validation exists against.
     * 共享大厅是主世界自己的配置，且只属于主世界：保存时独立校验管理员权限，这里以 {@code server.getOverworld()} 为目标，
     * 两半——准备区与带朝向出生点——经唯一的大厅文件原子写入。出生点键可选：完全不带任一出生点键是旧形态，保持既有
     * 出生点；残缺或损坏的组（非有限轴、超出高度的 y、超过九十度的俯仰角）拒绝整次保存——半应用的大厅正是这道校验
     * 要防的情况。
     */
    private static void applyLobby(ServerPlayerEntity player, @Nullable NbtCompound lobbyVariables) {
        if (lobbyVariables == null || !MapMaintenanceService.mayMaintain(player)) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        if (lobbyVariables.contains(LOBBY_BOT_ACTION, NbtElement.STRING_TYPE)) {
            // A test-bot request is an action, never configuration: it runs and the lobby state is re-sent. / 测试假人
            // 请求是动作而非配置：执行后重新下发大厅状态。
            String action = lobbyVariables.getString(LOBBY_BOT_ACTION);
            if (action.equals("spawn") || action.equals("clear")) {
                LobbyBots.request(server, player.getUuid(), action.equals("clear"), lobbyVariables.getInt(LOBBY_BOT_COUNT));
            }
            return;
        }
        if (!MapSelectionSettings.valid(lobbyVariables)) {
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "selection.invalid",
                    "The role or trait settings could not be applied").formatted(Formatting.RED));
            return;
        }
        boolean selectionOnly = lobbyVariables.getKeys().equals(java.util.Set.of(MapEditConfig.KEY_MAP_CONFIGURATION));
        Box readyArea = MapEditConfig.readLobbyReadyArea(lobbyVariables);
        if (!selectionOnly && !MapEditValidation.isValidLobbyReadyArea(readyArea)) {
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "lobby_invalid",
                    "The lobby ready area was not applied: its geometry is not usable").formatted(Formatting.RED));
            return;
        }
        ServerWorld overworld = server.getOverworld();
        MapEditConfig.OrientedPos spawn = null;
        if (MapEditConfig.hasAnyLobbySpawnKey(lobbyVariables)) {
            spawn = MapEditConfig.readLobbySpawnPos(lobbyVariables);
            boolean valid = spawn != null
                    && Double.isFinite(spawn.x()) && Double.isFinite(spawn.y()) && Double.isFinite(spawn.z())
                    && Float.isFinite(spawn.yaw()) && Float.isFinite(spawn.pitch())
                    && Math.abs(spawn.x()) <= 29_999_984 && Math.abs(spawn.z()) <= 29_999_984
                    && spawn.y() >= overworld.getBottomY() && spawn.y() < overworld.getTopY()
                    && Math.abs(spawn.pitch()) <= 90.0f;
            if (!valid) {
                player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "lobby_spawn_invalid",
                        "The lobby spawn was not applied: its coordinates or angles are not usable").formatted(Formatting.RED));
                return;
            }
        }
        // The coordinates are world-agnostic numbers — meaningful in the overworld, but legitimately typed or
        // saved from anywhere — so the server validates ranges alone. The pick capture itself is world-checked
        // client-side, where the world of the capture is actually known.
        // 坐标是与世界无关的数字——在主世界有意义，但从任何地方输入或保存都合法——因此服务端只校验范围。
        // 取点捕获本身在客户端做世界检查，那里才真正知道捕获所属的世界。
        try {
            SharedLobbyConfig.save(server, readyArea, spawn, lobbyVariables);
        } catch (IOException error) {
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "lobby_save_failed",
                    "Could not save the shared lobby configuration: %s", error.getMessage()).formatted(Formatting.RED));
            return;
        }
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(overworld);
        if (!selectionOnly) component.setReadyArea(readyArea);
        if (spawn != null) {
            component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(spawn.pos(), spawn.yaw(), spawn.pitch()));
        }
        if (!selectionOnly) component.sync();
        MapSelectionSettings.applyLobby(overworld, lobbyVariables);
        player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "lobby_saved",
                "Lobby settings saved").formatted(Formatting.YELLOW), true);
        broadcastLobbyState(server);
    }

    /** Explicit publish: the merged configuration is validated one final time; any problem refuses the publish. / 显式发布：合并后的配置最后再校验一次；存在任何问题都拒绝发布。 */
    public static void handlePublish(ServerPlayerEntity player, Identifier mapId) {
        if (!mayEdit(player) || isSwitching(player)) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        EditorState state = EDITORS.get(player.getUuid());
        if (state == null || !state.mapId().equals(mapId)) {
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "no_session",
                    "You are not editing this map").formatted(Formatting.RED));
            return;
        }
        if (SlimeMapEdits.hasUnsavedChanges(mapId)) {
            // Under world ticking every natural block change is a new unsaved edit, so "save first" can never be
            // satisfied for long; say what actually stands in the way.
            // 开启世界运行时，每次自然的方块变化都是新的未保存改动，“先保存”永远无法长久满足；直接说明真正的阻碍。
            player.sendMessage(SlimeMapEdits.simulating(mapId)
                    ? Text.translatableWithFallback(KEY_PREFIX + "publish_simulating",
                            "World ticking keeps changing the copy of %s, so its saved draft is never current. Switch world ticking off, save, then publish",
                            displayName(mapId)).formatted(Formatting.RED)
                    : Text.translatableWithFallback(KEY_PREFIX + "publish_requires_save",
                            "Save the shared draft before publishing it").formatted(Formatting.RED));
            return;
        }
        NbtCompound draft;
        try {
            draft = SlimeMapEdits.draftConfig(mapId);
        } catch (IllegalStateException error) {
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "no_session",
                    "You are not editing this map").formatted(Formatting.RED));
            return;
        }
        List<MapEditValidation.Problem> problems = MapEditValidation.validate(draft);
        if (!problems.isEmpty()) {
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "publish_invalid",
                    "Cannot publish %s: %s configuration problem(s) remain — the first is %s",
                    displayName(mapId), problems.size(), problemName(problems.get(0))).formatted(Formatting.RED));
            return;
        }
        player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "publish_queued",
                "Publishing the draft of %s in the background; running rounds are not affected",
                displayName(mapId)).formatted(Formatting.YELLOW));
        var publication = SlimeMapEdits.publish(mapId, player);
        broadcastState(server, mapId);
        publication.whenComplete((result, failure) -> server.execute(() -> {
            if (!server.isRunning()) {
                return;
            }
            if (failure == null) {
                try {
                    dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.publishedConfigurationChanged(
                            server, mapId, SlimeMapEdits.publishedConfig(mapId));
                } catch (IOException | RuntimeException error) {
                    dev.caecorthus.sparkdlc.SparkDLC.LOGGER.error("Could not refresh the import status after publishing {}", mapId, error);
                }
                broadcastMapList(server);
                broadcastMessage(server, mapId, Text.translatableWithFallback(KEY_PREFIX + "publish_success",
                                "Draft of %s published as revision %s; rounds started from now on use it",
                                displayName(mapId), result.revision()).formatted(Formatting.GREEN));
            } else {
                Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                        ? failure.getCause() : failure;
                String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
                broadcastMessage(server, mapId, Text.translatableWithFallback(KEY_PREFIX + "publish_failed",
                                "Could not publish %s: %s", displayName(mapId), message).formatted(Formatting.RED));
            }
            broadcastState(server, mapId);
        }));
    }

    /**
     * Explicit exit: leave the session once the draft is durable. The editor stays in the copy
     * while the save runs — the return to where they came from, the game-mode restore and the terminal
     * closed packet all happen after the write lands, in exactly that order. A failing save
     * answers with {@code success=false} and keeps both the membership and the copy: the client
     * leaves its wait and the editor can retry. A player whose session already ended (or never
     * existed) still gets a safe ride to the lobby and an ack with a null map id, so an explicit
     * "back to lobby" never strands anyone inside a copy.
     * 显式退出：草稿落盘后才离开会话。保存期间编辑者留在副本中——返回大厅、游戏模式恢复与终态关闭包
     * 全部在写入落盘后按此顺序发生。保存失败以 {@code success=false} 应答并保留成员与副本：客户端
     * 结束等待，编辑者可重试。会话已经结束（或从未存在）的玩家也会被安全送回大厅并收到 null 地图 id 的
     * 确认，显式"回大厅"绝不会把任何人困在副本里。
     */
    public static void handleClose(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        PENDING_SWITCH.remove(player.getUuid());
        EditorState state = EDITORS.get(player.getUuid());
        if (state == null) {
            // No session, yet the client asked to leave: answer with the terminal null-map ack so
            // the screen closes, and pull the player out of any editor copy they still occupy.
            // 没有会话但客户端请求离开：以 null 地图终态包应答让界面关闭，并把玩家撤出仍占据的任何编辑副本。
            var stray = SlimeMapEdits.current(player);
            ServerWorld strayWorld = stray == null ? null : stray.world();
            if (stray != null) {
                SlimeMapEdits.close(player);
            }
            if (strayWorld != null && player.getServerWorld() == strayWorld) {
                var spawn = SlimeMaps.lobbySpawn(server.getOverworld());
                player.teleport(server.getOverworld(), spawn.pos.x, spawn.pos.y, spawn.pos.z, spawn.yaw, spawn.pitch);
            }
            ServerPlayNetworking.send(player, new dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket(
                    null, true, null));
            return;
        }
        if (PENDING_CLOSE.containsKey(player.getUuid())) {
            return; // a repeated close while the save runs is not a new exit
        }
        rememberCamera(player, state);
        PENDING_CLOSE.put(player.getUuid(), new PendingClose(state.mapId(), server.getTicks()));
        broadcastState(server, state.mapId());
        SlimeMapEdits.closeAfterSave(player).whenComplete((saved, error) -> server.execute(() -> {
            if (!server.isRunning()) {
                return;
            }
            PendingClose pending = PENDING_CLOSE.get(player.getUuid());
            if (pending == null) {
                return; // disconnect or a map switch already owned this member
            }
            boolean durable = error == null && Boolean.TRUE.equals(saved);
            if (!durable) {
                // The storage layer kept both the membership and the copy; the editor may retry.
                // 存储层保留了成员与副本；编辑者可重试。
                PENDING_CLOSE.remove(player.getUuid());
                String message = error == null ? "the draft could not be persisted" : String.valueOf(error.getMessage());
                ServerPlayNetworking.send(player, new dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket(
                        pending.mapId(), false, "Could not save the editing draft; the session is kept — close again to retry"));
                player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "close_save_failed",
                        "Could not save the editing draft; nothing was lost — close again to retry").formatted(Formatting.RED));
                broadcastState(server, pending.mapId());
                return;
            }
            PENDING_CLOSE.remove(player.getUuid());
            PENDING_FIRST_STATE.remove(player.getUuid());
            ENTERED.remove(player.getUuid());
            EditorState current = EDITORS.get(player.getUuid());
            if (current != null && current.mapId().equals(pending.mapId())) {
                EDITORS.remove(player.getUuid());
            }
            // Teleport first, restore the game mode, ack last: the client must never clear its
            // session while the player is still inside the copy.
            // 先传送，再恢复游戏模式，最后确认：玩家还在副本内时客户端绝不能清理会话。
            returnToEntry(player, server, state);
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "closed",
                    "Editing session closed; the shared draft keeps every saved change").formatted(Formatting.YELLOW), true);
            ServerPlayNetworking.send(player, new dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket(
                    pending.mapId(), true, null));
            broadcastMapList(server);
        }));
    }

    /**
     * The shared simulation switch. Validated end to end: editor permission, a live session
     * of the sender, and the sender physically inside the editing copy — a request from anywhere
     * else is stale input and refused quietly. The change is shared, so every editor of the map is
     * re-sent the state.
     * 共享模拟开关。端到端校验：编辑权限、发送者的活跃会话、发送者实际身处编辑副本——来自任何其他
     * 位置的请求都是过期输入，静默拒绝。变更是共享的，因此该图每名编辑者都重新收到状态。
     */
    public static void handleSimulation(ServerPlayerEntity player, boolean simulating) {
        if (!mayEdit(player) || isSwitching(player)) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        EditorState state = EDITORS.get(player.getUuid());
        if (state == null) {
            return;
        }
        var session = SlimeMapEdits.current(player);
        if (session == null || session.world() == null || player.getServerWorld() != session.world()) {
            return;
        }
        try {
            SlimeMapEdits.setSimulating(state.mapId(), simulating);
        } catch (IllegalStateException error) {
            return;
        }
        player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + (simulating ? "simulation_on" : "simulation_off"),
                simulating ? "Full simulation enabled: the copy now runs the authored rules"
                        : "Edit mode restored: spawning, random ticks, daylight/weather and creature AI are held",
                displayName(state.mapId())).formatted(Formatting.YELLOW), true);
        broadcastState(server, state.mapId());
    }

    /**
     * After an external move or disconnect, undo only the editor's creative mode, not the move or a new mode.
     * 外部传送或断线后只撤销编辑器授予的创造模式，不撤销传送或外部切换的模式。
     */
    private static void releaseEditorMode(ServerPlayerEntity player, EditorState state) {
        if (ORIGINS.remove(player.getUuid()) != null && player.isCreative()) {
            player.changeGameMode(state.returnGameMode());
        }
    }

    /** A dropped connection ends the session quietly; the draft never depends on the exit being clean. / 掉线安静地结束会话；草稿从不依赖退出是否干净。 */
    public static void handleDisconnect(ServerPlayerEntity player) {
    SAVE_STATUS.remove(player.getUuid());
    SAVE_ACKS.remove(player.getUuid());
        PENDING_SWITCH.remove(player.getUuid());
        CAMERAS.remove(player.getUuid());
        PENDING_FIRST_STATE.remove(player.getUuid());
        ENTERED.remove(player.getUuid());
        PENDING_CLOSE.remove(player.getUuid());
        EditorState state = EDITORS.remove(player.getUuid());
        if (state != null) {
            releaseEditorMode(player, state);
            SlimeMapEdits.close(player);
            MinecraftServer server = player.getServer();
            if (server != null) {
                broadcastMapList(server);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // State distribution / 状态分发
    // ---------------------------------------------------------------------------------------------

    private static void sendState(ServerPlayerEntity player, EditorState state) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        if (isSwitching(player)) return;
        Identifier mapId = state.mapId();
        var session = SlimeMapEdits.current(player);
        if (session == null && PENDING_CLOSE.containsKey(player.getUuid())) return;
        if (session == null || session.failed()) {
            PENDING_FIRST_STATE.remove(player.getUuid());
            EDITORS.remove(player.getUuid());
            SlimeMapEdits.close(player);
            returnToEntry(player, server, state);
            ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(mapId,
                    session == null ? "Session closed" : String.valueOf(session.failure())));
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "open_failed",
                    "Could not open the editing session of %s: %s", mapId.toString(),
                    session == null ? "session closed" : session.failure()).formatted(Formatting.RED));
            return;
        }
        ServerWorld workWorld = session.world();
        if (!session.ready() || workWorld == null) {
            PENDING_FIRST_STATE.put(player.getUuid(), mapId);
            return;
        }
        NbtCompound draft;
        long revision;
        try {
            draft = SlimeMapEdits.draftConfig(mapId);
            revision = SlimeMapEdits.configRevision(mapId);
        } catch (IllegalStateException error) {
            // The copy loads asynchronously; the tick retries this editor until the first push lands.
            // 副本异步加载；tick 会为这名编辑者重试，直到首次推送落地。
            PENDING_FIRST_STATE.put(player.getUuid(), mapId);
            return;
        }
        if (player.getServerWorld() != workWorld && !SlimeMapEdits.isEditingCopy(player.getServerWorld())
                && isLivingRoundParticipant(player)) {
            // The copy loads over several ticks; a round that took this player in meanwhile keeps them.
            // 副本要加载若干 tick；期间把这名玩家收进去的对局留住他们。
            PENDING_FIRST_STATE.remove(player.getUuid());
            EDITORS.remove(player.getUuid());
            SlimeMapEdits.close(player);
            returnToEntry(player, server, state);
            ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(mapId,
                    "You are alive in a running round; the map editor opens once you are out of the round."));
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "open_in_round",
                    "You are alive in a running round; the map editor opens once you are out of the round")
                    .formatted(Formatting.RED));
            broadcastMapList(server);
            return;
        }
        if (player.getServerWorld() != workWorld) {
            var fallback = workWorld.getSpawnPos();
            var remembered = CAMERAS.getOrDefault(player.getUuid(), Map.of()).get(mapId);
            var entry = MapEditEntryPoint.select(draft, remembered, new MapEditConfig.OrientedPos(
                    fallback.getX() + 0.5, fallback.getY() + 1, fallback.getZ() + 0.5,
                    workWorld.getSpawnAngle(), 0), workWorld.getBottomY(), workWorld.getTopY());
            // The first move of a session decides the origin: being put back into a rebuilt copy (a reset, a
            // recovery) arrives from wherever the old copy's disposal left the editor, which is not a place
            // they chose. / 一次会话的首次移动决定来处：被送回重建后的副本（重置、恢复）时，出发点是旧副本释放时
            // 把编辑者留在的地方，并非他们自己选的位置。
            if (!SlimeMapEdits.isEditingCopy(player.getServerWorld())) {
                ORIGINS.putIfAbsent(player.getUuid(), new Origin(player.getServerWorld().getRegistryKey(),
                        player.getX(), player.getY(), player.getZ(), player.getYaw(), player.getPitch()));
            }
            player.changeGameMode(net.minecraft.world.GameMode.CREATIVE);
            player.getAbilities().flying = true;
            player.sendAbilitiesUpdate();
            player.teleport(workWorld, entry.x(), entry.y(), entry.z(), entry.yaw(), entry.pitch());
        }
        ENTERED.add(player.getUuid());
        PENDING_FIRST_STATE.remove(player.getUuid());
        NbtCompound baseline = baselineConfig(server, mapId);
        NbtCompound lobbyVariables = lobbySnapshot(player);
        ServerPlayNetworking.send(player, new MapEditStateS2CPacket(
                mapId, displayName(mapId).getString(), baseline, draft, revision, editorNames(server, mapId),
                lobbyVariables, SlimeMapEdits.publishInFlight(mapId), null,
                SlimeMapEdits.simulating(mapId), PENDING_CLOSE.containsKey(player.getUuid())));
        sendWorkspace(player, mapId);
    }

    private static void broadcastState(MinecraftServer server, Identifier mapId) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            EditorState state = EDITORS.get(player.getUuid());
            if (state != null && state.mapId().equals(mapId)) {
                sendState(player, state);
            }
        }
    }

    private static void broadcastMessage(MinecraftServer server, Identifier mapId, Text message) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            EditorState state = EDITORS.get(player.getUuid());
            if (state != null && state.mapId().equals(mapId)) {
                player.sendMessage(message);
            }
        }
    }

    private static void sendMapList(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ServerPlayNetworking.send(player, new MapEditMapListS2CPacket(mapList(server)));
    }

    /** The list goes to everyone allowed to open the editor. / 列表发给所有可打开编辑器的玩家。 */
    public static void broadcastMapList(MinecraftServer server) {
        MapEditMapListS2CPacket packet = new MapEditMapListS2CPacket(mapList(server));
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (mayEdit(player)) {
                ServerPlayNetworking.send(player, packet);
            }
        }
    }

    private static List<MapEditMapListS2CPacket.Entry> mapList(MinecraftServer server) {
        Map<Identifier, String> names = new LinkedHashMap<>();
        for (MapRegistryEntry entry : MapRegistry.getInstance().getAllMaps()) names.put(entry.dimensionId(), entry.displayName());
        for (SlimeMaps.Status status : SlimeMaps.status(server)) names.putIfAbsent(status.dimension(), status.dimension().toString());
        for (Identifier disabled : dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.state(server).disabledMaps())
            if (dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.entryOf(disabled) == null) names.putIfAbsent(disabled, disabled.toString());
        Map<Identifier, dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.ImportInfo> imported = new LinkedHashMap<>();
        for (var status : dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.status()) {
            imported.put(status.map(), status);
            names.putIfAbsent(status.map(), status.map().toString());
        }
        List<MapEditMapListS2CPacket.Entry> maps = new ArrayList<>();
        for (Map.Entry<Identifier, String> entry : names.entrySet()) {
            if (SlimeMapImports.templateAbsent(entry.getKey())) continue;
            NbtCompound info = SlimeMapEdits.catalogInfo(entry.getKey());
            info.putBoolean("sourceRetired", dev.caecorthus.sparkdlc.round.mapreset.slime.SourceMapRetirement.isRetired(server, entry.getKey()));
            info.putBoolean("voteClosed", dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.isClosed(server, entry.getKey()));
            info.putBoolean("voteRegistered", dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.entryOf(entry.getKey()) != null);
            var status = imported.get(entry.getKey());
            if (status != null) {
                info.putString("importState", status.state().name());
                net.minecraft.nbt.NbtList missing = new net.minecraft.nbt.NbtList();
                for (String key : status.missing()) missing.add(net.minecraft.nbt.NbtString.of(key));
                info.put("importMissing", missing);
                info.put("importDiagnostics", status.diagnostics());
                if (status.failure() != null) info.putString("importFailure", status.failure());
            }
            maps.add(new MapEditMapListS2CPacket.Entry(entry.getKey(), entry.getValue(), editorNames(server, entry.getKey()), info));
        }
        // The packet carries a bounded number of maps and says how many it left out; the maps somebody is
        // editing go first, so the ones a collaborator needs are never the ones left out.
        // 数据包携带的地图数量有上限，并说明省略了多少；有人正在编辑的地图排在最前，协作者需要的地图绝不会是被省略的那些。
        maps.sort(java.util.Comparator.comparing(entry -> entry.editors().isEmpty()));
        return maps;
    }

    private static List<String> editorNames(MinecraftServer server, Identifier mapId) {
        List<String> names = new ArrayList<>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            EditorState state = EDITORS.get(player.getUuid());
            if (state != null && state.mapId().equals(mapId)) {
                names.add(player.getName().getString());
            }
        }
        return names;
    }

    // ---------------------------------------------------------------------------------------------
    // Small helpers / 小辅助
    // ---------------------------------------------------------------------------------------------

    private static boolean isKnownMap(MinecraftServer server, Identifier mapId) {
        if (SlimeMapImports.templateAbsent(mapId)) return false;
        for (MapRegistryEntry entry : MapRegistry.getInstance().getAllMaps()) {
            if (entry.dimensionId().equals(mapId)) {
                return true;
            }
        }
        for (SlimeMaps.Status status : SlimeMaps.status(server)) {
            if (status.dimension().equals(mapId)) {
                return true;
            }
        }
        return false;
    }

    private static Text displayName(Identifier mapId) {
        for (MapRegistryEntry entry : MapRegistry.getInstance().getAllMaps()) {
            if (entry.dimensionId().equals(mapId)) {
                return Text.literal(entry.displayName());
            }
        }
        return Text.literal(mapId.toString());
    }

    private static Text problemName(MapEditValidation.Problem problem) {
        return Text.translatable("screen.sparkdlc.mapedit.problem." + problem.key());
    }

    /** The published baseline, fallbacks first to the draft itself and then to an empty tree. / 已发布基线，失败时先回退到草稿自身，再回退到空树。 */
    private static NbtCompound baselineConfig(MinecraftServer server, Identifier mapId) {
        try {
            return SlimeMapEdits.publishedConfig(mapId);
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.debug("No published baseline for {}: {}", mapId, error.toString());
            try {
                return SlimeMapEdits.draftConfig(mapId);
            } catch (RuntimeException nested) {
                return new NbtCompound();
            }
        }
    }

    private static void rememberCamera(ServerPlayerEntity player, EditorState state) {
            var session = SlimeMapEdits.current(player);
            if (session == null || session.world() != player.getServerWorld()) return;
            CAMERAS.computeIfAbsent(player.getUuid(), ignored -> new LinkedHashMap<>()).put(state.mapId(),
                    new MapEditConfig.OrientedPos(player.getX(), player.getY(), player.getZ(), player.getYaw(), player.getPitch()));
        }

    /**
     * Undoes what entering a session did to the player, and nothing else. A player this service never moved (the
     * copy failed to load, the session ended before the first state) keeps their position and game mode. A player
     * it did move gets the game mode they opened with; when they still stand in an editing copy they are taken
     * back to where they came from, or to the shared lobby spawn when that place is gone (its world was closed, it
     * was a round copy whose round is over, or the position no longer fits the world). Their spawn point is never
     * touched.
     * 只撤销进入会话对玩家做过的事。本服务从未移动过的玩家（副本加载失败、会话在首次状态之前结束）保持原位置与游戏模式。
     * 被移动过的玩家恢复打开时的游戏模式；若仍站在编辑副本内，则送回来处，来处已不存在时（所在世界已关闭、是对局已结束的
     * 对局副本、或位置不再适合该世界）送到共享大厅落点。玩家的重生点从不改动。
     */
    private static void returnToEntry(ServerPlayerEntity player, MinecraftServer server, EditorState state) {
        Origin origin = ORIGINS.remove(player.getUuid());
        boolean insideCopy = SlimeMapEdits.isEditingCopy(player.getServerWorld());
        if (origin == null && !insideCopy) {
            return;
        }
        if (player.interactionManager.getGameMode() != state.returnGameMode()) {
            player.changeGameMode(state.returnGameMode());
        }
        if (!insideCopy) {
            return; // already somewhere else: that place is theirs / 已在别处：那是他们自己的位置
        }
        ServerWorld back = origin == null ? null : originWorld(server, origin);
        if (back != null) {
            player.teleport(back, origin.x(), origin.y(), origin.z(), origin.yaw(), origin.pitch());
            return;
        }
        ServerWorld lobby = server.getOverworld();
        var spawn = SlimeMaps.lobbySpawn(lobby);
        player.teleport(lobby, spawn.pos.x, spawn.pos.y, spawn.pos.z, spawn.yaw, spawn.pitch);
    }

    /** The world of an origin when the place is still good to return to, else null. / 来处仍可返回时给出其世界，否则为 null。 */
    private static @Nullable ServerWorld originWorld(MinecraftServer server, Origin origin) {
        ServerWorld world = server.getWorld(origin.world());
        if (world == null || SlimeMapEdits.isEditingCopy(world)) {
            return null;
        }
        // A round copy is worth returning to only while its round runs: afterwards it is about to be recycled.
        // 对局副本只有在对局进行时才值得返回：之后它即将被回收。
        if (NativeSlimeWorld.isRuntime(world)
                && GameWorldComponent.KEY.get(world).getGameStatus() == GameWorldComponent.GameStatus.INACTIVE) {
            return null;
        }
        if (!Double.isFinite(origin.x()) || !Double.isFinite(origin.y()) || !Double.isFinite(origin.z())
                || origin.y() < world.getBottomY() || origin.y() >= world.getTopY() + 64
                || !world.getWorldBorder().contains(net.minecraft.util.math.BlockPos.ofFloored(origin.x(), origin.y(), origin.z()))) {
            return null;
        }
        return world;
    }
}
