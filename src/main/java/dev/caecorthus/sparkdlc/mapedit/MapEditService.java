package dev.caecorthus.sparkdlc.mapedit;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditApplyC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditLobbyS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import org.jetbrains.annotations.Nullable;

/**
 * The server side of the map editor: who may edit, the sessions, and the round trip of the shared draft.
 * <p>
 * Permission is the administrator node ({@link SparkDlcPermissions#COMMAND_ADMIN}, op level 2), re-checked on every
 * packet — the command tree's {@code requires} only guards the chat entry, never the protocol. The storage layer
 * ({@code SlimeMapEdits}) deliberately knows nothing about permissions; every check lives here.
 * <p>
 * Sessions belong to the storage layer: one shared editing copy per map, every editor of the same map in the same
 * physical world. This service tracks only what the protocol needs on top — the configuration revision mirror and
 * the editor's return position — keyed by player. Changes are field-merged into the shared draft (never a blind
 * overwrite), the draft persists across exits and restarts, and only the explicit publish rewrites the template.
 * 地图编辑器的服务端：谁能编辑、会话以及共享草稿的往返。
 * <p>
 * 权限是管理员节点（{@link SparkDlcPermissions#COMMAND_ADMIN}，2 级 OP），每个数据包都重新校验——命令树的 {@code requires}
 * 只把守聊天入口，管不到协议。存储层（{@code SlimeMapEdits}）有意不了解权限；全部检查都在这里。
 * <p>
 * 会话属于存储层：每张地图一个共享编辑副本，同图的每名编辑者身处同一个物理世界。本服务只记录协议在此之上需要的东西——
 * 配置修订号镜像与编辑者的返回位置——按玩家 keyed。修改以字段级合并写入共享草稿（绝不盲目覆盖），草稿跨退出与重启持久化，
 * 只有显式发布会重写模板。
 */
public final class MapEditService {
    private static final String KEY_PREFIX = "commands.sparkdlc.mapedit.";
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
    private static final Map<UUID, Map<Identifier, MapEditConfig.OrientedPos>> CAMERAS = new LinkedHashMap<>();
    /** Editors still waiting for their first state push because the copy was not ready when they joined. / 因加入时副本未就绪、仍在等待首次状态推送的编辑者。 */
    private static final Map<UUID, Identifier> PENDING_FIRST_STATE = new LinkedHashMap<>();
    /** Editors whose explicit close is waiting on the durable draft write. / 显式关闭正在等待草稿落盘的编辑者。 */
    private static final Map<UUID, PendingClose> PENDING_CLOSE = new LinkedHashMap<>();
    /** A switch keeps tool eligibility while the old copy becomes durable and releases its heap. */
    private static final Map<UUID, PendingSwitch> PENDING_SWITCH = new LinkedHashMap<>();
    private static final class PendingSwitch {
        final EditorState previous;
        final Identifier target;
        boolean durable;
        PendingSwitch(EditorState previous, Identifier target) { this.previous = previous; this.target = target; }
    }

    public static boolean isSwitching(ServerPlayerEntity player) { return PENDING_SWITCH.containsKey(player.getUuid()); }
    /** Editors verified to stand inside their copy at least once; only those can become stale. / 至少一次确认站在副本内的编辑者；只有他们才可能残留。 */
    private static final java.util.Set<UUID> ENTERED = new java.util.HashSet<>();

    private MapEditService() {
    }

    public static void clearSessions() {
        EDITORS.clear();
        SAVE_ACKS.clear();
        CAMERAS.clear();
        PENDING_FIRST_STATE.clear();
        PENDING_CLOSE.clear();
        PENDING_SWITCH.clear();
        ENTERED.clear();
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
     */
    public static void tick(MinecraftServer server) {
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

    // ---------------------------------------------------------------------------------------------
    // Permission and entry / 权限与入口
    // ---------------------------------------------------------------------------------------------

    /** The one permission check of the editor: the admin node, then its legacy names, then op level 2. / 编辑器唯一的权限检查：管理员节点，其次是旧名字，回落到 2 级 OP。 */
    public static boolean mayEdit(ServerPlayerEntity player) {
        return SparkDlcPermissions.admin().test(player.getCommandSource());
    }

    /**
     * The {@code /sparkdlc map edit} entry: authorize the client to open the editor screen. Everything after this
     * point is protocol-driven and re-validated per packet.
     * {@code /sparkdlc map edit} 入口：授权客户端打开编辑界面。此后的一切都由协议驱动并逐包重新校验。
     */
    public static void openEditorScreen(ServerPlayerEntity player) {
        if (!mayEdit(player)) {
            return;
        }
        ServerPlayNetworking.send(player, new OpenMapEditorS2CPacket());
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
        NbtCompound lobbyVariables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(server.getOverworld()).writeToNbt(lobbyVariables,
                server.getOverworld().getRegistryManager());
        ServerPlayNetworking.send(player, new MapEditLobbyS2CPacket(lobbyVariables));
    }

    /** Every online administrator hears a lobby change: the ready area is public configuration. / 每名在线管理员都会收到大厅变更：准备区是公共配置。 */
    private static void broadcastLobbyState(MinecraftServer server) {
        NbtCompound lobbyVariables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(server.getOverworld()).writeToNbt(lobbyVariables,
                server.getOverworld().getRegistryManager());
        MapEditLobbyS2CPacket packet = new MapEditLobbyS2CPacket(lobbyVariables);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (mayEdit(player)) {
                ServerPlayNetworking.send(player, packet);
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
        if (!isKnownMap(server, mapId)) {
            if (EDITORS.containsKey(player.getUuid())) handleClose(player);
            ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(mapId, "Unknown map: " + mapId));
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "unknown_map",
                    "Unknown map: %s", mapId.toString()).formatted(Formatting.RED));
            return;
        }
        if (PENDING_SWITCH.containsKey(player.getUuid())) return;
        EditorState existing = EDITORS.get(player.getUuid());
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
            if (existing != null) returnToEntry(player, server, existing);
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
                ServerPlayNetworking.send(player, MapEditStateS2CPacket.failed(target,
                        "Could not preserve the previous map; its editing session is kept. Retry after saving."));
                sendState(player, previous);
                return;
            }
            // A brief lobby transfer lets vanilla drop the old player's tickets before recycling.
            // The pending-switch marker continues to exclude this editor from votes throughout.
            returnToEntry(player, server, previous);
            pending.durable = true;
        }));
    }

    private static void driveSwitches(MinecraftServer server) {
        for (var entry : new ArrayList<>(PENDING_SWITCH.entrySet())) {
            PendingSwitch pending = entry.getValue();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null) { PENDING_SWITCH.remove(entry.getKey()); continue; }
            if (!pending.durable || !SlimeMapEdits.releaseUnused(pending.previous.mapId())) continue;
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
        if (!mayEdit(player) || isSwitching(player)) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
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
                return;
            }
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "no_session",
                    "You are not editing this map").formatted(Formatting.RED));
            return;
        }
        if (payload.baseTag() == null || payload.config() == null) {
            // A lobby-only save never carries a map id, so reaching the session branch without the session
            // fields means a hand-crafted packet; nothing valid can come of it.
            // 纯大厅保存从不携带地图 id，因此带着空会话字段走到会话分支意味着手工构造的包；不会产生任何有效结果。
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
                // A frozen draft (publication in flight) or a lost session both answer the same way: try later.
                // 冻结的草稿（发布进行中）或丢失的会话以同样方式应答：稍后重试。
                player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "save_busy",
                        "The draft of %s cannot be written right now: %s",
                        displayName(mapId), error.getMessage()).formatted(Formatting.RED));
                EDITORS.put(player.getUuid(), state.withRevision(SlimeMapEdits.configRevision(mapId)));
                sendState(player, EDITORS.get(player.getUuid()));
                return;
            }
        }
        if (!written) {
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "save_conflict",
                    "The draft of %s changed while you saved; your latest state was re-sent, save again",
                    mapId.toString()).formatted(Formatting.RED));
            EDITORS.put(player.getUuid(), state.withRevision(SlimeMapEdits.configRevision(mapId)));
            sendState(player, EDITORS.get(player.getUuid()));
            return;
        }
        revision = revision + 1;
        EDITORS.put(player.getUuid(), state.withRevision(revision));
        if (savedBefore != null && savedAfter != null)
            MapEditChangeLedger.recordConfig(mapId, player.getUuid(), savedBefore, savedAfter);
        broadcastState(server, mapId);
        if (!payload.save()) {
            applyLobby(player, payload.lobbyVariables());
            return;
        }
        applyLobby(player, payload.lobbyVariables());
        SlimeMapEdits.save(mapId, player).whenComplete((saved, error) -> {
            if (!server.isRunning()) return;
            if (error != null || !Boolean.TRUE.equals(saved)) {
                player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "save_failed",
                        "Could not save the shared draft; changes remain staged").formatted(Formatting.RED));
            } else {
                SAVE_ACKS.computeIfAbsent(player.getUuid(), ignored -> new LinkedHashMap<>()).merge(mapId, 1L, Long::sum);
                player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "saved",
                        "Shared draft of %s saved", displayName(mapId)).formatted(Formatting.YELLOW), true);
            }
            broadcastState(server, mapId);
            broadcastWorkspace(server, mapId);
        });
        broadcastWorkspace(server, mapId);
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
        else {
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

    public static void handleWorkspaceAction(ServerPlayerEntity player, Identifier mapId, int action) {
        if (!mayEdit(player) || isSwitching(player)) return;
        EditorState editor = EDITORS.get(player.getUuid());
        var session = SlimeMapEdits.current(player);
        if (editor == null || !editor.mapId().equals(mapId) || session == null || !session.ready()
                || session.world() != player.getServerWorld()) return;
        switch (action) {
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

    private static void sendWorkspace(ServerPlayerEntity player, Identifier mapId) {
        try {
            NbtCompound info = SlimeMapEdits.workspace(mapId, player.getUuid());
            info.putLong("saveAck", SAVE_ACKS.getOrDefault(player.getUuid(), Map.of()).getOrDefault(mapId, 0L));
            ServerPlayNetworking.send(player, new dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceS2CPacket(mapId, info));
        } catch (IllegalStateException ignored) { }
    }

    private static void broadcastWorkspace(MinecraftServer server, Identifier mapId) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            EditorState state = EDITORS.get(player.getUuid());
            if (state != null && state.mapId().equals(mapId)) sendWorkspace(player, mapId);
        }
    }

    /** Discards this editor's recorded configuration and world saves, preserving later changes. */
    public static void handleDiscardMine(ServerPlayerEntity player, Identifier mapId) {
        if (!mayEdit(player) || isSwitching(player)) return;
        MinecraftServer server = player.getServer();
        EditorState state = EDITORS.get(player.getUuid());
        if (server == null || state == null || !state.mapId().equals(mapId)) return;
        var session = SlimeMapEdits.current(player);
        if (session == null || !session.ready() || session.world() != player.getServerWorld()) return;
        if (SlimeMapEdits.workspace(mapId, player.getUuid()).getBoolean("saving") || SlimeMapEdits.publishInFlight(mapId)) return;
        NbtCompound current;
        try {
            current = SlimeMapEdits.draftConfig(mapId);
        } catch (IllegalStateException error) {
            return;
        }
        MapEditChangeLedger.DiscardResult result = MapEditChangeLedger.discardMine(
                mapId, player.getUuid(), current);
        if (result.reverted() > 0) {
            boolean written = false;
            for (int attempt = 0; attempt < MAX_CAS_RETRIES && !written; attempt++) {
                long revision = SlimeMapEdits.configRevision(mapId);
                written = SlimeMapEdits.writeConfig(mapId, result.restored(), revision);
            }
            if (!written) return;
        }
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

    /** The public ready area is the shared overworld's own component; only that one box is copied out of the packet. / 公共准备区属于共享主世界自己的组件。 */
    private static void applyLobby(ServerPlayerEntity player, @Nullable NbtCompound lobbyVariables) {
        if (lobbyVariables == null) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        Box readyArea = MapEditConfig.readLobbyReadyArea(lobbyVariables);
        if (!MapEditValidation.isValidLobbyReadyArea(readyArea)) {
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "lobby_invalid",
                    "The lobby ready area was not applied: its geometry is not usable").formatted(Formatting.RED));
            return;
        }
        // The coordinates are world-agnostic numbers — meaningful in the overworld, but legitimately typed or
        // saved from anywhere — so the server validates geometry alone. The pick capture itself is world-checked
        // client-side, where the world of the corners is actually known.
        // 坐标是与世界无关的数字——在主世界有意义，但从任何地方输入或保存都合法——因此服务端只校验几何。
        // 取点捕获本身在客户端做世界检查，那里才真正知道角点所属的世界。
        ServerWorld overworld = server.getOverworld();
        try {
            dev.caecorthus.sparkdlc.round.mapreset.SharedLobbyConfig.save(server, readyArea);
        } catch (IOException error) {
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "lobby_save_failed",
                    "Could not save the shared lobby configuration: %s", error.getMessage()).formatted(Formatting.RED));
            return;
        }
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(overworld);
        component.setReadyArea(readyArea);
        component.sync();
        player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "lobby_saved",
                "Public ready area saved").formatted(Formatting.YELLOW), true);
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
            player.sendMessage(Text.translatableWithFallback(KEY_PREFIX + "publish_requires_save",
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
        SlimeMapEdits.publish(mapId, player).whenComplete((result, failure) -> server.execute(() -> {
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
     * while the save runs — the return to the lobby, the game-mode restore and the terminal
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
     * The shared simulation switch. Validated end to end: administrator permission, a live session
     * of the sender, and the sender physically inside the editing copy — a request from anywhere
     * else is stale input and refused quietly. The change is shared, so every editor of the map is
     * re-sent the state.
     * 共享模拟开关。端到端校验：管理员权限、发送者的活跃会话、发送者实际身处编辑副本——来自任何其他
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

    /** A dropped connection ends the session quietly; the draft never depends on the exit being clean. / 掉线安静地结束会话；草稿从不依赖退出是否干净。 */
    public static void handleDisconnect(ServerPlayerEntity player) {
        PENDING_SWITCH.remove(player.getUuid());
        CAMERAS.remove(player.getUuid());
        PENDING_FIRST_STATE.remove(player.getUuid());
        ENTERED.remove(player.getUuid());
        PENDING_CLOSE.remove(player.getUuid());
        if (EDITORS.remove(player.getUuid()) != null) {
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
        if (player.getServerWorld() != workWorld) {
            var fallback = workWorld.getSpawnPos();
            var remembered = CAMERAS.getOrDefault(player.getUuid(), Map.of()).get(mapId);
            var entry = MapEditEntryPoint.select(draft, remembered, new MapEditConfig.OrientedPos(
                    fallback.getX() + 0.5, fallback.getY() + 1, fallback.getZ() + 0.5,
                    workWorld.getSpawnAngle(), 0), workWorld.getBottomY(), workWorld.getTopY());
            player.changeGameMode(net.minecraft.world.GameMode.CREATIVE);
            player.getAbilities().flying = true;
            player.sendAbilitiesUpdate();
            player.teleport(workWorld, entry.x(), entry.y(), entry.z(), entry.yaw(), entry.pitch());
        }
        ENTERED.add(player.getUuid());
        PENDING_FIRST_STATE.remove(player.getUuid());
        NbtCompound baseline = baselineConfig(server, mapId);
        NbtCompound lobbyVariables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(server.getOverworld()).writeToNbt(lobbyVariables,
                server.getOverworld().getRegistryManager());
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

    /** The list goes to every online administrator: they are the only players who can hold the screen. / 列表发给每名在线管理员：只有他们可能打开界面。 */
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
        for (var status : dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.status()) imported.put(status.map(), status);
        List<MapEditMapListS2CPacket.Entry> maps = new ArrayList<>();
        for (Map.Entry<Identifier, String> entry : names.entrySet()) {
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
            }
            maps.add(new MapEditMapListS2CPacket.Entry(entry.getKey(), entry.getValue(), editorNames(server, entry.getKey()), info));
        }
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
     * Leaving the session means the public lobby: the editor lands on the shared overworld's lobby spawn (the same
     * {@code spawnPos} a finished round returns to) and their game mode is restored to what they entered with —
     * editing may run creative while the lobby presence was survival. When the player never left the world they
     * opened the session from, no teleport happens at all.
     * 离开会话意味着回到公共大厅：编辑者落在共享主世界的大厅落点（与对局结束返回的同一个 {@code spawnPos}），游戏模式恢复为
     * 进入时的模式——编辑可以是创造，而大厅里的状态可能是生存。玩家从未离开打开会话时所在的世界时，完全不发生传送。
     */
    private static void returnToEntry(ServerPlayerEntity player, MinecraftServer server, EditorState state) {
        ServerWorld lobby = server.getOverworld();
        if (player.interactionManager.getGameMode() != state.returnGameMode()) {
            player.changeGameMode(state.returnGameMode());
        }
        var spawn = SlimeMaps.lobbySpawn(lobby);
        player.teleport(lobby, spawn.pos.x, spawn.pos.y, spawn.pos.z, spawn.yaw, spawn.pitch);
        player.setSpawnPoint(lobby.getRegistryKey(), net.minecraft.util.math.BlockPos.ofFloored(spawn.pos), spawn.yaw, true, false);
    }
}
