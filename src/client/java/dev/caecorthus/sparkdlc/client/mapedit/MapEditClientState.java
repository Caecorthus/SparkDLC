package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditSelection;
import dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditApplyC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditCloseC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditClosedS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditDiscardMineC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditDiscardResultS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditLobbyS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMaintenanceS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditMapListS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditNavigateC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditOpenC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditPublishC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditRefreshC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditSimulationC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditStateS2CPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceActionC2SPacket;
import dev.caecorthus.sparkdlc.mapedit.net.MapEditWorkspaceS2CPacket;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Client-thread working copies, independently collapsed tools/preview, acknowledged session transitions and the
 * workspace facts the server pushes. Two flows deserve the care they get here:
 * <ul>
 * <li>Working-copy staging: every local edit is re-sent to the shared draft (save=false) on a short throttle, so
 * collaborators watch the configuration live. The local {@code dirty} flag is only dropped when the server's own
 * state push echoes the edit back — clearing it early would let a failed write erase user input. The copy that was
 * sent is remembered ({@code stagedSent}) until its echo is merged, so a change undone while its write was still
 * on the way is recognised as a new local change instead of being put back by the echo
 * ({@link MapEditConfig#mergeEcho}).</li>
 * <li>Saves (save=true) are acknowledged through the workspace facts: a continuation queued for after the save
 * (switching maps, publishing, leaving) runs only once the server reports the save finished. A timeout surfaces
 * the failure instead of deadlocking the session.</li>
 * </ul>
 * 客户端线程的工作副本、独立收起的工具/预览、经确认的会话切换，以及服务端推送的工作区事实。两条流程需要这里的细致处理：
 * 工作副本暂存——本地每次修改经短节流重发进共享草稿（save=false），协作者可实时看到配置；本地 dirty 只在服务端自己的
 * 状态推送回显该修改后放下——提前清除会让一次失败的写入抹掉用户输入。已发送的那份副本（{@code stagedSent}）记到它的回显合并
 * 为止，因此在写入仍在途时撤销的修改会被认作新的本地修改，而不是被回显放回来（{@link MapEditConfig#mergeEcho}）。
 * 保存（save=true）经工作区事实确认：排在保存之后的
 * 续操作（切图、发布、离开）只在服务端报告保存完成后执行；超时把失败摆出来而不是让会话死锁。
 */
public final class MapEditClientState {
    private static final long WORKING_THROTTLE_NANOS = 350_000_000L;
    /** How long a sent working copy may still be answered by an echo. / 已发送的工作副本还可能收到回显的时长。 */
    private static final long STAGED_ECHO_NANOS = 5_000_000_000L;
    private static final long SAVE_TIMEOUT_NANOS = 20_000_000_000L;
    private static final long DISCARD_TIMEOUT_NANOS = 20_000_000_000L;
    private static final long RESET_TIMEOUT_NANOS = 20_000_000_000L;
    private static final long STATS_TIMEOUT_NANOS = 120_000_000_000L;
    private static final int MAX_RECENT = 8;

    private static List<MapEditMapListS2CPacket.Entry> maps = List.of();
    /** Maps the server left out of the list packet because it was full. / 列表包装满后服务端省略的地图数。 */
    private static int mapsOmitted;
    /** Whether the previous tick saw the player in a world whose round is running. / 上一 tick 玩家是否身处对局进行中的世界。 */
    private static boolean roundSeen;
    /** Whether the editor was asked for during the running round and no map was opened since. / 是否在进行中的对局期间请求过编辑器、且此后尚未打开地图。 */
    private static boolean roundGrant;
    private static List<Identifier> recentlyOpened = List.of();
    private static @Nullable Identifier voteControlPending;
    private static long voteControlAt;
    private static @Nullable String voteControlError;
    private static @Nullable Identifier sessionMap, requestedMap, closingMap;
    private static @Nullable RegistryKey<World> openingFromWorld, sessionWorld, pickWorld;
    private static @Nullable String sessionDisplayName, openError;
    private static @Nullable NbtCompound baseline, serverDraft, workingBase, working, lobbyDraft, lobbyBase;
    /**
     * What the writes sent so far will make the shared draft hold, as far as their echoes have not been seen yet,
     * or null. Every write adds the fields it changed ({@link MapEditConfig#accumulateSent}); fields the user has
     * not touched since follow each merged state push ({@link MapEditConfig#advanceSent}); it stops counting a few
     * seconds after the last write, when no echo can still be on the way.
     * 迄今发出的写入将使共享草稿持有的内容（其回显尚未见到的部分），没有则为 null。每次写入加入它改过的字段
     * （{@link MapEditConfig#accumulateSent}）；用户此后没动过的字段随每次合并的状态推送更新
     * （{@link MapEditConfig#advanceSent}）；最后一次写入几秒后不再可能有回显在途，它便不再计入。
     */
    private static @Nullable NbtCompound stagedSent;
    private static List<String> editors = List.of();
    private static long revision, geometryVersion, requestedAt, closingAt, simulationAt;
    private static boolean dirty, lobbyDirty, publishing, reopenAfterTransfer;
    private static int lastDiscarded, lastDiscardSkipped;
    private static boolean discardPending;
    private static long discardAt, lastWorkingSent;
    private static boolean toolsActive, drawerWanted, previewEnabled, closing, simulating, simulationPending, closeUnconfirmed;
    private static MapEditSelection selection = MapEditSelection.EMPTY;
    private static @Nullable MapEditPickTarget armedPick, previewFocus;

    // Workspace facts, kept as the immutable compound the packet carries. / 工作区事实，按数据包携带的不可变 compound 保存。
    private static @Nullable NbtCompound workspace;
    // A local request latch covers the network roundtrip as well as the server's loading flag.
    // 本地请求锁覆盖网络往返与服务端加载状态，阻止重复点击，并为缺失终态提供有界超时。
    private static boolean statsPending;
    private static long statsAt;
    private static @Nullable String statsLocalError;
    private static boolean savePending, saveSawSaving;
    private static long saveAt, saveArmEpochMs, saveBaselineSavedAt = -1, saveBaselineAck = -1;
    private static @Nullable String saveBaselineError;
    private static @Nullable Runnable saveContinuation;

    // Reset watch: the reset to the published content is confirmed only when the server stops reporting
    // {@code resetting} AND the state revision has advanced past the value at the moment the request was armed.
    // Until both hold the local inputs stay untouched — clearing them early would erase unsaved work on a
    // refused reset. The server reports a refusal through {@code resetError}, compared against its value at
    // arm time so a stale error can never fail a newer attempt. / 重置监视：重置为已发布内容只有在服务端不再报告
    // resetting 且状态修订号越过发起时的值之后才确认。两个条件未齐前本地输入原样保留——提前清除会让一次被拒绝的重置抹掉
    // 未保存工作。服务端经 resetError 报告拒绝，与发起时的值比较，旧错误绝不会误伤更新的尝试。
    private static boolean resetPending, resetSawResetting, resetSawRevision;
    private static long resetAt, resetBaselineRevision = -1;
    private static @Nullable String resetBaselineError;

    // Maintenance targets and disk inventory are independent of the editing session. Inspecting or retiring
    // source files never opens an editing copy; existing template copies keep their own lifecycle.
    // 维护目标及目录清单独立于编辑会话；检查或清理原图无需打开编辑副本，已有模板副本保持自己的生命周期。
    private static @Nullable MapEditMaintenanceS2CPacket maintenance;
    private static @Nullable Identifier maintenanceTarget, maintenancePending, retirementSent;
    private static @Nullable String retirementAcknowledgement;
    private static long maintenanceSequence, maintenanceRequestId, maintenanceAt;
    private static final long MAINTENANCE_TIMEOUT_NANOS = 120_000_000_000L;
    private static final java.util.LinkedHashSet<Identifier> retirementSelection = new java.util.LinkedHashSet<>();
    private static final MaintenanceBatch retirementBatch = new MaintenanceBatch();
    private static List<MapEditMapListS2CPacket.Entry> maintenanceSources = List.of();
    private static boolean maintenanceCatalogKnown, maintenanceCatalogPending;
    private static long maintenanceCatalogRequestId, maintenanceCatalogAt;
    private static @Nullable String maintenanceCatalogError;

    /** Frozen targets and correlated results, independent of which map the panel currently displays. */
    public static final class MaintenanceBatch {
        public static final int MAX_TARGETS = 64;
        private List<Identifier> targets = List.of();
        private final java.util.Map<Identifier, NbtCompound> results = new java.util.LinkedHashMap<>();
        private long requestId, startedAt;
        private int completed;

        public boolean start(List<Identifier> selected, long id, long now) {
            if (running() || selected.isEmpty() || selected.size() > MAX_TARGETS) return false;
            targets = List.copyOf(new java.util.LinkedHashSet<>(selected));
            results.clear(); completed = 0; requestId = id; startedAt = now;
            return true;
        }

        public boolean running() { return completed < targets.size(); }
        public List<Identifier> targets() { return targets; }
        public int completed() { return completed; }
        public long requestId() { return requestId; }
        public @Nullable Identifier pending() { return running() ? targets.get(completed) : null; }
        public @Nullable NbtCompound result(Identifier map) {
            NbtCompound result = results.get(map);
            return result == null ? null : result.copy();
        }
        public List<Identifier> failedTargets() {
            return targets.stream().filter(map -> {
                NbtCompound info = results.get(map);
                return info != null && ("failed".equals(info.getString("state")) || "blocked".equals(info.getString("state")));
            }).toList();
        }
        public boolean accept(Identifier map, long id, NbtCompound info, long now) {
            if (id != requestId) return false;
            int index = targets.indexOf(map);
            if (index < 0 || index > completed) return false;
            NbtCompound previous = results.get(map);
            if (index < completed && (previous == null || !previous.getBoolean("unconfirmed"))) return false;
            String state = info.getString("state");
            boolean terminal = "done".equals(state) || "blocked".equals(state) || "failed".equals(state);
            if (index < completed && !terminal) return false;
            results.put(map, info.copy());
            if (index == completed && terminal) { completed++; startedAt = now; }
            return true;
        }
        public boolean timeout(long now, String message) {
            if (!running() || now - startedAt <= MAINTENANCE_TIMEOUT_NANOS) return false;
            NbtCompound info = new NbtCompound();
            info.putString("state", "failed"); info.putString("message", message);
            info.putBoolean("unconfirmed", true);
            results.put(pending(), info); completed++; startedAt = now;
            return true;
        }
        public void clear() { targets = List.of(); results.clear(); completed = 0; requestId = startedAt = 0; }
    }

    private MapEditClientState() { }
    private static @Nullable MapEditScreen currentScreen() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.currentScreen instanceof MapEditScreen screen ? screen : null;
    }

    private static boolean canSend() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.getNetworkHandler() != null;
    }

    public static void acceptMapList(MapEditMapListS2CPacket packet) {
        maps = packet.maps();
        mapsOmitted = packet.omitted();
        retirementSelection.removeIf(id -> !sourceSelectable(id));
        var screen = currentScreen();
        if (screen != null) screen.onMapsUpdated();
    }

    public static void acceptState(MapEditStateS2CPacket packet) {
        if (!packet.mapId().equals(sessionMap) && !packet.mapId().equals(requestedMap)) return;
        if (packet.error() != null) {
            MinecraftClient client = MinecraftClient.getInstance();
            boolean stillEditing = sessionMap != null && sessionWorld != null && client != null && client.world != null
                    && sessionWorld.equals(client.world.getRegistryKey());
            requestedMap = null; reopenAfterTransfer = false;
            disarmPick();
            if (!stillEditing) clearSession();
            showError(packet.error());
            return;
        }
        boolean same = packet.mapId().equals(sessionMap);
        boolean requested = packet.mapId().equals(requestedMap);
        if (same && !requested && packet.revision() < revision) return;
        if (!same && requested) { reopenAfterTransfer = true; disarmPick(); sessionWorld = null; }
        if (requested) requestedMap = null;
        NbtCompound previous = working;
        baseline = packet.baseline().copy();
        if (same && (dirty || stagedSent != null) && workingBase != null && working != null) {
            // Rebase on what the server holds, against the copy actually sent: a change undone after its staged
            // write went out (by hand, or by discarding local changes, which leaves nothing dirty) differs from
            // that copy and stays the user's, so the echo cannot put it back.
            // 以实际发送的副本为准，在服务端现状上变基：暂存写入发出后被撤销的修改（手动撤销，或丢弃本地修改——后者不留脏标记）
            // 与那份副本不同，仍属用户，回显无法把它放回来。
            NbtCompound merged = MapEditConfig.mergeEcho(workingBase, stagedSent, packet.draft(), working);
            if (stagedSent != null) stagedSent = MapEditConfig.advanceSent(stagedSent, working, merged);
            working = merged;
            dirty = !working.equals(packet.draft());
        } else {
            working = packet.draft().copy();
            dirty = false;
            stagedSent = null;
        }
        workingBase = packet.draft().copy();
        serverDraft = packet.draft().copy();
        if (!Objects.equals(previous, working)) geometryVersion++;
        boolean newSession = !Objects.equals(sessionMap, packet.mapId());
        if (newSession) {
            roundGrant = false;
            workspace = null;
            statsPending = false; statsAt = 0; statsLocalError = null;
        }
        revision = packet.revision();
        if (resetBaselineRevision >= 0 && packet.revision() > resetBaselineRevision) resetSawRevision = true;
        sessionMap = packet.mapId(); sessionDisplayName = packet.displayName(); editors = packet.editors();
        publishing = packet.publishing(); simulating = packet.simulating(); simulationPending = false;
        if (newSession) rememberRecent(packet.mapId());
        if (packet.closing() && !closing) { closing = true; closingAt = System.nanoTime(); closingMap = packet.mapId(); }
        if (packet.lobbyVariables() != null) applyLobbyVariables(packet.lobbyVariables());
        adoptRecoveredWorld(MinecraftClient.getInstance());
        checkSaveAcknowledged();
        checkResetFinished();
        var screen = currentScreen();
        if (screen != null) screen.onStateUpdated();
    }

    private static void rememberRecent(Identifier mapId) {
        List<Identifier> recent = new ArrayList<>();
        recent.add(mapId);
        for (Identifier id : recentlyOpened) {
            if (!id.equals(mapId) && recent.size() < MAX_RECENT) recent.add(id);
        }
        recentlyOpened = List.copyOf(recent);
    }

    public static void acceptWorkspace(MapEditWorkspaceS2CPacket packet) {
        // Only the matching map's facts land; anything else belongs to a session this client already left.
        // 只接受匹配地图的事实；其余属于客户端已经离开的会话。
        if (sessionMap == null || !sessionMap.equals(packet.mapId())) return;
        workspace = packet.info();
        if (workspace.getBoolean("statsLoading")) {
            if (!statsPending && statsLocalError == null) { statsPending = true; statsAt = System.nanoTime(); }
        } else {
            statsPending = false;
            statsAt = 0;
            statsLocalError = null;
        }
        checkSaveAcknowledged();
        checkResetFinished();
        var screen = currentScreen();
        if (screen != null) screen.onWorkspaceUpdated();
    }

    /**
     * A pending reset of the unpublished content is confirmed by exactly one pair of signals: the workspace's
     * {@code resetting} flag down after the server acted, and the state revision advanced past the value the
     * request was armed at. Only then do the local inputs roll over to the reset draft — a refused or reverted
     * reset must never erase what the user typed while it was in flight. A fresh {@code resetError} (compared
     * against the value at arm time, so the refusal of an older attempt cannot fail this one) drops the pending
     * state with the error surfaced. The timeout in {@link #checkPickWorld} covers a broadcast that never comes.
     * 待确认的重置由唯一一对信号确认：工作区的 {@code resetting} 在服务端行动后落下，且状态修订号越过发起时的值。只有此时
     * 本地输入才随重置后的草稿滚动更新——被拒绝或被回退的重置绝不能抹掉进行期间用户输入的内容。新出现的 {@code resetError}
     * （与发起时的值比较，旧一次尝试的拒绝不会误伤本次）结束待确认状态并摆出错误。{@link #checkPickWorld} 的超时覆盖
     * 广播根本不到达的情况。
     */
    private static void checkResetFinished() {
        if (!resetPending || workspace == null) return;
        boolean resetting = workspace.getBoolean("resetting");
        if (resetting) {
            resetSawResetting = true;
            return;
        }
        String error = workspace.contains("resetError", NbtElement.STRING_TYPE) ? workspace.getString("resetError") : "";
        boolean newError = !error.isEmpty() && !error.equals(resetBaselineError);
        if (newError) {
            resetPending = false;
            resetSawResetting = resetSawRevision = false;
            showError(error);
            return;
        }
        if (!resetSawRevision) return;
        resetPending = false;
        resetSawResetting = resetSawRevision = false;
        // The server confirmed the reset: the working copy adopts the reset draft wholesale. Inputs typed during
        // the wait described the pre-reset world; replaying them would silently corrupt the published template
        // the user just asked to return to. / 服务端已确认重置：工作副本整体采纳重置后的草稿。等待期间输入的内容描述的是
        // 重置前的世界；重放它们会悄悄破坏用户刚刚要求回到的已发布模板。
        if (serverDraft != null) {
            working = serverDraft.copy();
            workingBase = serverDraft.copy();
        }
        stagedSent = null;
        dirty = false;
        geometryVersion++;
        var screen = currentScreen();
        if (screen != null) screen.onResetFinished();
        else MapEditScreen.clearCachedScreen();
    }

    /**
     * A pending save is acknowledged by exactly one signal: the workspace's per-player {@code saveAck} counter
     * advancing past the value it had when the save was armed, with {@code saving} down. The server increments
     * it only when this player's explicit save completes, so another editor's save — or this client's own
     * staged working copies — can never release the queued continuation by accident. The server's own failure
     * report ({@code saveError}, compared against its value at arm time) and the end of a save that produced
     * no acknowledgement both drop the continuation instead: the map switch, publish or exit must not happen
     * without durable storage. The timeout covers the broadcast never arriving at all.
     * 待确认的保存只有一个确认信号：工作区按玩家的 {@code saveAck} 计数越过发起时的值且 {@code saving} 落下。服务端只在
     * 本玩家的显式保存完成时递增它，因此其他编辑者的保存——或本客户端自己的暂存工作副本——绝不会误释放排队的续操作。
     * 服务端自己的失败报告（{@code saveError}，与发起时的值比较）以及没有产生确认的保存结束都丢弃续操作：未经落盘的
     * 切图、发布或退出不得发生。超时覆盖广播根本没到达的情况。
     */
    private static void checkSaveAcknowledged() {
        if (!savePending || workspace == null) return;
        boolean saving = workspace.getBoolean("saving");
        if (saving) {
            saveSawSaving = true;
            return;
        }
        // The server's own failure report arrives reliably with the end-of-save broadcast; it decides before
        // any inference. / 服务端自己的失败报告随保存结束广播可靠到达；它先于任何推断作决定。
        String error = workspace.contains("saveError", NbtElement.STRING_TYPE) ? workspace.getString("saveError") : "";
        boolean newError = !error.isEmpty() && !error.equals(saveBaselineError);
        boolean advanced = workspace.getLong("saveAck") > saveBaselineAck && saveBaselineAck >= 0;
        if (!advanced) {
            if (newError || saveSawSaving) failSave();
            return;
        }
        savePending = false;
        Runnable continuation = saveContinuation;
        saveContinuation = null;
        if (continuation != null) continuation.run();
    }

    private static void failSave() {
        savePending = false;
        saveSawSaving = false;
        saveContinuation = null;
        showError(Text.translatable("screen.sparkdlc.mapedit.drawer.save_failed").getString());
    }

    public static void acceptLobby(MapEditLobbyS2CPacket packet) {
        applyLobbyVariables(packet.lobbyVariables());
        var screen = currentScreen();
        if (screen != null) screen.onStateUpdated();
    }

    private static void applyLobbyVariables(NbtCompound variables) {
        if (!lobbyDirty) {
            if (!variables.equals(lobbyDraft)) geometryVersion++;
            lobbyDraft = variables.copy();
        }
        lobbyBase = variables.copy();
    }

    public static void acceptDiscardResult(MapEditDiscardResultS2CPacket packet) {
        if (sessionMap == null || !sessionMap.equals(packet.mapId())) return;
        discardPending = false;
        lastDiscarded = packet.reverted();
        lastDiscardSkipped = packet.skipped();
        // The server acknowledged the discard: local inputs roll back now, together with the ledger entries it
        // reverted. The reverted draft itself arrives with the state push that follows the result.
        // 服务端已确认丢弃：本地输入此刻回滚，连同它撤销的账本条目。被撤销的草稿本体随结果之后的状态推送到达。
        if (serverDraft != null) {
            working = serverDraft.copy();
            workingBase = serverDraft.copy();
        }
        stagedSent = null;
        if (lobbyBase != null) lobbyDraft = lobbyBase.copy();
        dirty = lobbyDirty = false;
        disarmPick();
        geometryVersion++;
        var screen = currentScreen();
        if (screen != null) screen.onStateUpdated();
    }

    public static void requestDiscardMine() {
        if (sessionMap == null || busy() || discardPending || !canSend()) return;
        discardPending = true;
        discardAt = System.nanoTime();
        ClientPlayNetworking.send(new MapEditDiscardMineC2SPacket(sessionMap));
    }

    public static void acceptClosed(MapEditClosedS2CPacket packet) {
        if (packet.mapId() != null && !packet.mapId().equals(sessionMap) && !packet.mapId().equals(requestedMap)
                && !packet.mapId().equals(closingMap)) return;
        closing = false; closingMap = null;
        if (!packet.success()) {
            showError(packet.message() == null ? Text.translatable("screen.sparkdlc.mapedit.drawer.close_failed").getString() : packet.message());
            return;
        }
        clearSession();
        MapEditScreen lobbyTools = MapEditScreen.reopenLobbyAfterClose();
        drawerWanted = lobbyTools != null;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && lobbyTools != null) client.setScreen(lobbyTools);
        else if (!drawerWanted) {
            if (client != null && client.currentScreen instanceof MapEditScreen) client.setScreen(null);
            MapEditScreen.clearCachedScreen();
        }
        if (client != null && client.getNetworkHandler() != null) sendRefresh();
    }

    /** Release world/session resources while retaining authorized lobby tools and the preview preference. */
    private static void clearSession() {
        sessionMap = requestedMap = closingMap = null;
        sessionWorld = openingFromWorld = null;
        sessionDisplayName = null;
        baseline = serverDraft = workingBase = working = stagedSent = null;
        revision = 0; editors = List.of();
        dirty = publishing = closing = simulating = simulationPending = reopenAfterTransfer = closeUnconfirmed = false;
        discardPending = false;
        workspace = null;
        statsPending = false; statsAt = 0; statsLocalError = null;
        savePending = false; saveSawSaving = false; saveContinuation = null; saveBaselineSavedAt = -1;
        saveArmEpochMs = 0; saveBaselineError = null; saveBaselineAck = -1;
        resetPending = false; resetSawResetting = resetSawRevision = false;
        resetBaselineRevision = -1; resetBaselineError = null;
        maintenance = null;
        previewFocus = null;
        disarmPick(); geometryVersion++;
    }

    public static void reset() {
        clearSession(); maps = List.of(); mapsOmitted = 0; lobbyDraft = lobbyBase = null;
        lobbyDirty = toolsActive = drawerWanted = previewEnabled = roundSeen = roundGrant = false;
        openError = null;
        recentlyOpened = List.of();
        maintenanceTarget = maintenancePending = retirementSent = null;
        retirementAcknowledgement = null;
        maintenanceRequestId = maintenanceAt = 0;
        retirementSelection.clear(); retirementBatch.clear();
        maintenanceSources = List.of(); maintenanceCatalogKnown = maintenanceCatalogPending = false;
        maintenanceCatalogRequestId = maintenanceCatalogAt = 0; maintenanceCatalogError = null;
        voteControlPending = null; voteControlError = null; voteControlAt = 0;
    }

    public static void authorizeEditor() { toolsActive = true; drawerWanted = true; roundGrant = true; }
    public static boolean toolsActive() { return toolsActive; }
    public static boolean drawerWanted() { return drawerWanted; }
    public static void setDrawerWanted(boolean wanted) { drawerWanted = wanted; }
    public static boolean previewEnabled() { return previewEnabled; }
    public static void setVisualizing(boolean enabled) { previewEnabled = enabled; if (enabled) toolsActive = true; }
    public static void togglePreview() { setVisualizing(!previewEnabled); }
    public static boolean visualizing() { return toolsActive && (previewEnabled || armedPick != null); }
    public static long geometryVersion() { return geometryVersion; }
    public static @Nullable MapEditPickTarget previewFocus() { return previewFocus; }
    public static void setPreviewFocus(@Nullable MapEditPickTarget target) { previewFocus = target; }
    public static List<MapEditMapListS2CPacket.Entry> maps() { return maps; }
    public static int mapsOmitted() { return mapsOmitted; }

    /**
     * Keeps the editor tools out of a round. While the player's world runs a round, the toolbar, the drawer key,
     * the previews and an armed pick are there only for an editing session (open, opening or closing) or for a
     * {@code /sparkdlc map edit} typed during this round that has not opened a map yet — which is how a spectator
     * gets into the editor. Otherwise they are put away until the next {@code /sparkdlc map edit}. Without this
     * the authorization lasted until disconnect and the toolbar drew over every round.
     * 让编辑工具远离对局。玩家所在世界正在进行对局时，工具条、抽屉键、预览与已装填的拾取只为编辑会话（已打开、正在打开或
     * 正在关闭）存在，或为本局期间输入、尚未打开地图的 {@code /sparkdlc map edit} 存在——旁观者正是这样进入编辑器的。
     * 其余情况一律收起，直到下一次 {@code /sparkdlc map edit}。否则授权会一直保持到断线，工具条会盖在每一局上。
     */
    public static void checkRound(MinecraftClient client) {
        boolean round = client.world != null
                && dev.doctor4t.wathe.cca.GameWorldComponent.KEY.get(client.world).isRunning();
        if (!round) {
            roundSeen = roundGrant = false;
            return;
        }
        if (!roundSeen) {
            roundSeen = true;
            roundGrant = false; // a grant from before this round does not carry into it / 本局之前的授权不带入本局
        }
        if (!toolsActive || roundGrant || hasSession() || opening() || closing) return;
        toolsActive = drawerWanted = previewEnabled = false;
        disarmPick();
        if (client.currentScreen instanceof MapEditScreen) client.setScreen(null);
    }
    public static List<Identifier> recentlyOpened() { return recentlyOpened; }
    public static boolean hasSession() { return sessionMap != null && working != null; }
    public static @Nullable Identifier sessionMap() { return sessionMap; }
    public static @Nullable String sessionDisplayName() { return sessionDisplayName; }
    public static @Nullable NbtCompound baseline() { return baseline; }
    public static @Nullable NbtCompound working() { return working; }
    public static @Nullable NbtCompound lobby() { return lobbyDraft; }
    public static long revision() { return revision; }
    public static List<String> editors() { return editors; }
    public static boolean publishing() { return publishing; }
    public static boolean dirty() { return dirty; }
    public static boolean lobbyDirty() { return lobbyDirty; }
    public static int lastDiscarded() { return lastDiscarded; }
    public static int lastDiscardSkipped() { return lastDiscardSkipped; }
    public static boolean discardPending() { return discardPending; }
    public static boolean opening() { return requestedMap != null || reopenAfterTransfer; }
    public static boolean closing() { return closing; }
    public static boolean closeUnconfirmed() { return closeUnconfirmed; }
    public static boolean closeRetryAllowed() { return !closing || closeUnconfirmed; }
    public static boolean simulating() { return simulating; }
    public static boolean simulationPending() { return simulationPending; }
    public static boolean busy() { return opening() || closing; }
    public static boolean inSessionWorld(RegistryKey<World> world) { return sessionWorld != null && sessionWorld.equals(world); }
    public static MapEditSelection selection() { return selection; }
    public static @Nullable MapEditPickTarget armedPick() { return armedPick; }

    // ------------------------------------------------------------- workspace facts

    public static boolean workspaceKnown() { return workspace != null; }
    public static int workspaceMine() { return workspace == null ? 0 : workspace.getInt("mine"); }
    public static int workspaceOthers() { return workspace == null ? 0 : workspace.getInt("others"); }
    public static boolean workspaceUnsaved() { return workspace != null && workspace.getBoolean("unsaved"); }
    public static boolean workspaceSaving() { return workspace != null && workspace.getBoolean("saving"); }
    public static boolean workspaceRecovery() { return workspace != null && workspace.getBoolean("recovery"); }
    public static boolean workspaceResetting() { return workspace != null && workspace.getBoolean("resetting"); }

    /**
     * Whether the workspace carries unpublished draft content. The server's {@code hasDraftChanges} key is the
     * authority; before the facts arrive (or from a server that does not send them yet) the comparison of the
     * shared draft against the published baseline answers the same question from data the client already trusts.
     * 工作区是否带有未发布的草稿内容。服务端的 {@code hasDraftChanges} 键是权威；事实尚未到达（或服务端尚未发送该键）时，
     * 共享草稿与已发布基线的比较用客户端已经信任的数据回答同一个问题。
     */
    public static boolean workspaceHasDraftChanges() {
        if (workspace != null && workspace.contains("hasDraftChanges", NbtElement.BYTE_TYPE)) {
            return workspace.getBoolean("hasDraftChanges");
        }
        return serverDraft != null && baseline != null && !serverDraft.equals(baseline);
    }

    /**
     * Whether a map-list entry carries unpublished draft content, preferring the new {@code hasDraftChanges} key
     * over the legacy {@code hasDraft} flag. A recovery copy is separate state and stays visible on its own
     * marker — it is resumable work, not draft differences. / 地图列表条目是否带未发布草稿内容，优先新键。
     */
    public static boolean entryHasDraftChanges(net.minecraft.nbt.NbtCompound info) {
        if (info.contains("hasDraftChanges", NbtElement.BYTE_TYPE)) return info.getBoolean("hasDraftChanges");
        return info.getBoolean("hasDraft");
    }
    public static long workspaceSavedAt() { return workspace == null ? 0 : workspace.getLong("savedAt"); }
    public static String workspaceSavedBy() { return workspace == null ? "" : workspace.getString("savedBy"); }
    public static boolean workspaceStatsLoading() {
        return statsLocalError == null && (statsPending || workspace != null && workspace.getBoolean("statsLoading"));
    }
    public static boolean workspaceStatsStale() { return workspace != null && workspace.getBoolean("statsStale"); }
    public static @Nullable String workspaceStatsError() {
        if (statsLocalError != null) return statsLocalError;
        if (workspace == null || !workspace.contains("statsError", NbtElement.STRING_TYPE)) return null;
        String error = workspace.getString("statsError");
        return error.isEmpty() ? null : error;
    }

    /** The immutable statistics compound the server scanned, or null while none exists. / 服务端扫描的不可变统计 compound。 */
    public static @Nullable NbtCompound workspaceStats() {
        return workspace != null && workspace.contains("stats", NbtElement.COMPOUND_TYPE)
                ? workspace.getCompound("stats") : null;
    }

    public static boolean savePending() { return savePending; }
    public static boolean resetPending() { return resetPending; }

    /** Queue the action that may only run once the in-flight or imminent save is acknowledged. / 登记保存确认后才能执行的续操作。 */
    public static void setSaveContinuation(@Nullable Runnable continuation) { saveContinuation = continuation; }

    public static void sendWorkspaceAction(int action) {
        if (sessionMap == null || !canSend()) return;
        if (action == MapEditWorkspaceActionC2SPacket.STATS) {
            if (workspaceStatsLoading()) return;
            statsPending = true;
            statsAt = System.nanoTime();
            statsLocalError = null;
        }
        ClientPlayNetworking.send(new MapEditWorkspaceActionC2SPacket(sessionMap, action));
        if (action == MapEditWorkspaceActionC2SPacket.STATS) {
            var screen = currentScreen();
            if (screen != null) screen.onWorkspaceUpdated();
        }
    }

    /**
     * Arm the reset watch and ask the server to reset the session map's unpublished content to the published
     * template. Inputs are deliberately left in place: only {@link #checkResetFinished} may retire them, once
     * the server's own facts prove the reset happened. / 装配重置监视并请求服务端把会话地图的未发布内容重置为已发布模板。
     * 输入被刻意留在原地：只有 {@link #checkResetFinished} 能在服务端自身的事实证明重置发生后让它们退场。
     */
    public static void sendResetPublished() {
        if (sessionMap == null || resetPending || !canSend()) return;
        resetPending = true;
        resetSawResetting = resetSawRevision = false;
        resetBaselineRevision = revision;
        resetBaselineError = workspace != null && workspace.contains("resetError", NbtElement.STRING_TYPE)
                ? workspace.getString("resetError") : "";
        resetAt = System.nanoTime();
        ClientPlayNetworking.send(new MapEditWorkspaceActionC2SPacket(sessionMap, MapEditWorkspaceActionC2SPacket.RESET_PUBLISHED));
    }

    // ------------------------------------------------------------- navigation teleports

    /** Navigate kinds of the fixed wire contract: plain spawn 0, spectator 1, room spawn 2. / 固定线路契约的传送类别。 */
    public static final int NAVIGATE_SPAWN = 0, NAVIGATE_SPECTATOR = 1, NAVIGATE_ROOM = 2;

    /**
     * The navigate kind for a position target, or -1 when the target names no teleport destination (areas are
     * volumes, not poses). Pure so the contract is unit-tested without a connection. / 位置目标的传送类别；区域无落点返回 -1。
     */
    public static int navigateKindFor(MapEditPickTarget target) {
        if (target instanceof MapEditPickTarget.Pos pos) {
            return MapEditConfig.Field.SPECTATOR_SPAWN_POS.variablesKey().equals(pos.variablesKey())
                    ? NAVIGATE_SPECTATOR : NAVIGATE_SPAWN;
        }
        if (target instanceof MapEditPickTarget.RoomSpawn) return NAVIGATE_ROOM;
        return -1;
    }

    /**
     * Ask the server to teleport the player to the authoritative position of the target. The packet carries no
     * coordinates: the server resolves them from the authoritative configuration, so a teleport can never smuggle
     * client-chosen positions. Stale-index room spawns are dropped silently — the revision the server checks
     * against is the one this client last saw. / 请求服务端把玩家传送到目标的权威位置。数据包不携带坐标：服务端从权威配置
     * 解析，传送因此绝不可能夹带客户端自选的位置。下标过期的房间落点静默丢弃——服务端校验的修订号是本客户端最后见到的那个。
     */
    public static void sendNavigate(MapEditPickTarget target) {
        if (sessionMap == null || !canSend()) return;
        int kind = navigateKindFor(target);
        int roomIndex = -1, spawnIndex = -1;
        if (target instanceof MapEditPickTarget.RoomSpawn spawn) {
            roomIndex = spawn.roomIndex();
            spawnIndex = spawn.spawnIndex();
        }
        if (kind < 0 || kind == NAVIGATE_ROOM && (roomIndex < 0 || spawnIndex < 0)) return;
        ClientPlayNetworking.send(new MapEditNavigateC2SPacket(sessionMap, revision, kind, roomIndex, spawnIndex));
    }

    // ------------------------------------------------------------- maintenance (scan / inspect / retirement)

    /** Maintenance actions of the fixed wire contract. / 固定线路契约的维护动作。 */
    public static final int MAINTENANCE_SCAN = 0, MAINTENANCE_INSPECT_SOURCE = 1, MAINTENANCE_RETIRE = 2;

    /**
     * The map a maintenance request names: the explicitly selected target while one is set, the session map
     * while a session is open, the shared overworld otherwise. Explicit targets stay fixed when the editing
     * session changes. / 维护请求点名的地图：显式目标优先，其次会话地图，最后公共主世界；显式目标不随编辑会话切换。
     */
    public static Identifier maintenanceMap() {
        if (maintenanceTarget != null) return maintenanceTarget;
        return sessionMap == null ? Identifier.of("minecraft", "overworld") : sessionMap;
    }

    /** The explicit maintenance target the overlay selected, or null while the target follows the session. / 覆盖层显式选中的维护目标。 */
    public static @Nullable Identifier maintenanceTarget() { return maintenanceTarget; }

    /**
     * Aims maintenance without opening an editing session. Batch results are retained per map;
     * a single inspection of another target never dresses up as this one's.
     * 维护目标独立于编辑会话；批次结果按图保留，单图检查的旧回复不会串到其他目标。
     */
    public static void selectMaintenanceTarget(@Nullable Identifier target) {
        if (java.util.Objects.equals(target, maintenanceTarget)
                || target == null && maintenanceTarget == null) return;
        maintenanceTarget = target;
        NbtCompound result = retirementBatch.result(maintenanceMap());
        maintenance = result == null ? null : new MapEditMaintenanceS2CPacket(maintenanceMap(), result);
    }

    public static List<MapEditMapListS2CPacket.Entry> maintenanceSources() {
        return maintenanceCatalogKnown ? maintenanceSources : maps;
    }
    public static @Nullable MapEditMapListS2CPacket.Entry maintenanceSource(Identifier id) {
        for (var entry : maintenanceSources()) if (entry.mapId().equals(id)) return entry;
        return null;
    }
    public static boolean sourceRetired(Identifier id) {
        var entry = maintenanceSource(id);
        if (entry != null && entry.info().getBoolean("sourceRetired")) return true;
        var registered = mapEntry(id);
        if (registered != null && registered.info().getBoolean("sourceRetired")) return true;
        var result = retirementBatch.result(id);
        return result != null && "done".equals(result.getString("state")) && result.getBoolean("sourceRetired");
    }
    public static boolean sourceUnmapped(Identifier id) {
        var entry = maintenanceSource(id);
        return maintenanceCatalogKnown && entry != null && !entry.info().getBoolean("sourceRegistered")
                && !entry.info().getBoolean("sourceTemplate") && !sourceRetired(id);
    }
    public static boolean sourceSelectable(Identifier id) {
        if (maintenanceCatalogKnown && maintenanceSource(id) == null) return false;
        return !id.equals(World.OVERWORLD.getValue()) && !id.equals(World.NETHER.getValue())
                && !id.equals(World.END.getValue()) && !sourceRetired(id) && !sourceUnmapped(id);
    }
    public static boolean maintenanceCatalogKnown() { return maintenanceCatalogKnown; }
    public static boolean maintenanceCatalogPending() { return maintenanceCatalogPending; }
    public static @Nullable String maintenanceCatalogError() { return maintenanceCatalogError; }
    public static void requestMaintenanceCatalog() {
        if (!canSend() || maintenanceCatalogPending || retirementBatch.running()) return;
        maintenanceCatalogPending = true; maintenanceCatalogAt = System.nanoTime();
        maintenanceCatalogRequestId = ++maintenanceSequence; maintenanceCatalogError = null;
        ClientPlayNetworking.send(new MapEditMaintenanceC2SPacket(maintenanceMap(),
                MapEditMaintenanceC2SPacket.SOURCE_CATALOG, "", maintenanceCatalogRequestId));
    }
    private static void acceptMaintenanceCatalog(MapEditMaintenanceS2CPacket packet) {
        if (packet.info().getLong("requestId") != maintenanceCatalogRequestId) return;
        maintenanceCatalogPending = false;
        if (!"done".equals(packet.info().getString("state"))) {
            maintenanceCatalogError = packet.info().getString("message");
        } else {
            var entries = packet.info().getList("sources", NbtElement.COMPOUND_TYPE);
            List<MapEditMapListS2CPacket.Entry> next = new ArrayList<>();
            for (int i = 0; i < entries.size(); i++) {
                NbtCompound info = entries.getCompound(i);
                Identifier id = Identifier.tryParse(info.getString("mapId"));
                if (id != null) next.add(new MapEditMapListS2CPacket.Entry(id, info.getString("name"), List.of(), info.copy()));
            }
            maintenanceSources = List.copyOf(next); maintenanceCatalogKnown = true; maintenanceCatalogError = null;
            retirementSelection.removeIf(id -> !sourceSelectable(id));
        }
        var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
    }
    public static MaintenanceBatch retirementBatch() { return retirementBatch; }
    public static List<Identifier> retirementSelection() { return List.copyOf(retirementSelection); }
    public static void toggleRetirementSelection(Identifier map) {
        if (maintenanceBusy() || !sourceSelectable(map)) return;
        if (!retirementSelection.remove(map) && retirementSelection.size() < MaintenanceBatch.MAX_TARGETS)
            retirementSelection.add(map);
    }
    public static void selectAllRetirementTargets(boolean selected) {
        if (maintenanceBusy()) return;
        retirementSelection.clear();
        if (selected) for (var entry : maintenanceSources()) {
            if (sourceSelectable(entry.mapId()) && retirementSelection.size() < MaintenanceBatch.MAX_TARGETS)
                retirementSelection.add(entry.mapId());
        }
    }
    public static boolean startRetirementBatch(List<Identifier> targets) {
        return startRetirementBatch(targets, null);
    }
    /**
     * {@code acknowledgement} replaces the plain map id as the confirmation of a single target whose source
     * changed after its template was captured (the server names it in "sourceConfirmation").
     * {@code acknowledgement} 取代纯地图 id，作为单个目标的确认语：该目标的源世界在模板捕获后有改动（服务端在 "sourceConfirmation" 中给出）。
     */
    public static boolean startRetirementBatch(List<Identifier> targets, @Nullable String acknowledgement) {
        List<Identifier> eligible = targets.stream().filter(MapEditClientState::sourceSelectable).distinct().toList();
        if (acknowledgement != null && eligible.size() != 1) return false;
        if (!canSend() || maintenanceBusy() || !retirementBatch.start(eligible, ++maintenanceSequence, System.nanoTime())) return false;
        retirementAcknowledgement = acknowledgement;
        retirementSent = null;
        maintenanceRequestId = retirementBatch.requestId();
        sendNextRetirement();
        var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
        return true;
    }
    private static void sendNextRetirement() {
        Identifier next = retirementBatch.pending();
        if (next == null || next.equals(retirementSent) || !canSend()) return;
        retirementSent = next;
        String confirmation = retirementAcknowledgement != null ? retirementAcknowledgement : next.toString();
        ClientPlayNetworking.send(new MapEditMaintenanceC2SPacket(next, MAINTENANCE_RETIRE, confirmation, retirementBatch.requestId()));
    }

    public static boolean voteControlPending() { return voteControlPending != null; }
    public static @Nullable String voteControlError() { return voteControlError; }
    public static @Nullable MapEditMapListS2CPacket.Entry mapEntry(Identifier id) {
        for (var entry : maps) if (entry.mapId().equals(id)) return entry;
        return null;
    }
    public static void sendVoteAvailability(Identifier map, boolean enabled) {
        if (!canSend() || voteControlPending != null) return;
        voteControlPending = map; voteControlAt = System.nanoTime(); voteControlError = null;
        ClientPlayNetworking.send(new MapEditMaintenanceC2SPacket(map,
                enabled ? MapEditMaintenanceC2SPacket.ENABLE_VOTING : MapEditMaintenanceC2SPacket.DISABLE_VOTING, ""));
    }

    public static void sendMaintenance(int action, String confirmation) {
        if (!canSend() || maintenanceBusy()) return;
        maintenancePending = maintenanceMap();
        maintenanceRequestId = ++maintenanceSequence; maintenanceAt = System.nanoTime();
        NbtCompound info = new NbtCompound(); info.putString("state", "scanning");
        maintenance = new MapEditMaintenanceS2CPacket(maintenancePending, info);
        ClientPlayNetworking.send(new MapEditMaintenanceC2SPacket(maintenancePending, action, confirmation, maintenanceRequestId));
        var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
    }

    /**
     * Correlates replies by request id and map. Batch replies survive focus changes; obsolete
     * attempts cannot advance a newer batch or clear its request latch.
     * 按请求编号和地图关联回包；批量结果跨目标保留，旧尝试不会推进新批次或清除其请求锁。
     */
    public static void acceptMaintenance(MapEditMaintenanceS2CPacket packet) {
        if ("catalog".equals(packet.info().getString("operation"))) { acceptMaintenanceCatalog(packet); return; }
        if (packet.info().getString("operation").equals("voteControl")) {
            if (!packet.mapId().equals(voteControlPending)) return;
            voteControlPending = null;
            var reasons = packet.info().getList("reasons", NbtElement.STRING_TYPE);
            voteControlError = null;
            for (var reason : reasons) {
                String key = reason.asString().toLowerCase(java.util.Locale.ROOT);
                String text = Text.translatable("screen.sparkdlc.mapedit.control.problem." + key).getString();
                voteControlError = voteControlError == null ? text : voteControlError + "; " + text;
            }
            var screen = currentScreen();
            if (screen != null) screen.onOpenFailed(voteControlError);
            return;
        }
        if ("retire".equals(packet.info().getString("operation"))) {
            if (!retirementBatch.accept(packet.mapId(), packet.info().getLong("requestId"), packet.info(), System.nanoTime())) return;
            if (packet.mapId().equals(maintenanceMap())) maintenance = packet;
            if (sourceRetired(packet.mapId())) retirementSelection.remove(packet.mapId());
            sendNextRetirement();
            if (!retirementBatch.running()) requestMaintenanceCatalog();
        } else {
            long id = packet.info().getLong("requestId");
            if (id != maintenanceRequestId || maintenancePending != null && !packet.mapId().equals(maintenancePending)) return;
            if (id == 0 && !packet.mapId().equals(maintenanceMap())) return;
            String state = packet.info().getString("state");
            if (!"scanning".equals(state) && !"queued".equals(state)) maintenancePending = null;
            if (packet.mapId().equals(maintenanceMap())) maintenance = packet;
        }
        var screen = currentScreen();
        if (screen != null) screen.onMaintenanceUpdated();
    }

    /** The newest maintenance facts the server pushed, or null before the first answer. / 最新维护事实。 */
    public static @Nullable MapEditMaintenanceS2CPacket maintenance() { return maintenance; }

    public static @Nullable NbtCompound maintenanceInfo() {
        return maintenance == null ? null : maintenance.info();
    }

    /** The maintenance state string exactly as the server reported it, or null when nothing has been reported. / 服务端原样报告的维护状态。 */
    public static @Nullable String maintenanceState() {
        NbtCompound info = maintenanceInfo();
        if (info == null || !info.contains("state", NbtElement.STRING_TYPE)) return null;
        String state = info.getString("state");
        return state.isEmpty() ? null : state;
    }

    public static boolean maintenanceBusy() {
        String state = maintenanceState();
        return maintenanceCatalogPending || retirementBatch.running() || maintenancePending != null || "scanning".equals(state) || "queued".equals(state);
    }

    public static void markDirty() { dirty = true; geometryVersion++; }
    public static void markLobbyDirty() { lobbyDirty = true; geometryVersion++; }
    public static void discardLocalChanges() {
        // A staged write of what is discarded here may still be on the way: stagedSent is kept, so when its echo
        // arrives the discarded fields differ from it, count as local changes and are written back out of the draft.
        // 此处丢弃内容的暂存写入可能仍在途：保留 stagedSent，回显到达时被丢弃的字段与它不同、算作本地修改，随即从草稿中撤回。
        if (serverDraft != null) { working = serverDraft.copy(); workingBase = serverDraft.copy(); }
        if (lobbyBase != null) lobbyDraft = lobbyBase.copy();
        dirty = lobbyDirty = false;
        disarmPick(); geometryVersion++;
    }

    public static void setSelectionCorner(boolean first, BlockPos pos) { selection = first ? selection.withPos1(pos) : selection.withPos2(pos); }
    public static void clearSelection() { selection = MapEditSelection.EMPTY; }
    public static void armPick(MapEditPickTarget target) {
        clearSelection(); armedPick = target; previewFocus = target; toolsActive = true;
        MinecraftClient client = MinecraftClient.getInstance();
        pickWorld = client == null || client.world == null ? null : client.world.getRegistryKey();
    }
    public static void disarmPick() { armedPick = null; pickWorld = null; clearSelection(); }

    public static void applyAreaCapture(Box box) {
        var target = armedPick; disarmPick();
        if (!(target instanceof MapEditPickTarget.Area area)) return;
        writeAreaCapture(area, box);
    }

    /** Write an area capture into its target tree and flag the owning half dirty. / 把区域捕获写进目标树并标记对应一半为脏。 */
    private static void writeAreaCapture(MapEditPickTarget.Area area, Box box) {
        if (area.scope() == MapEditPickTarget.Scope.LOBBY) {
            if (lobbyDraft != null) { MapEditConfig.writeLobbyReadyArea(lobbyDraft, box); markLobbyDirty(); }
        } else if (working != null) { MapEditConfig.writeBox(working, area.variablesKey(), box); markDirty(); }
    }

    public static void applyStandCapture(Vec3d pos, float yaw, float pitch) {
        var target = armedPick; disarmPick();
        if (target != null) writeStandCapture(target, pos, yaw, pitch);
    }

    /**
     * Write a stand-still pose into any position target — shared by the finish-key capture and the inspector's
     * "adopt my current position", which is the same capture without the arming round-trip. Adding a spawn
     * ({@code spawnIndex} of {@link MapEditPickTarget.RoomSpawn#ADD_SPAWN}) appends; the capacity follows the
     * list only when it used to track it exactly. Returns true when anything was written.
     * 把站定姿态写进任意位置目标——完成键捕获与检查器的“采用我当前位置”共用；后者是免预备往返的同一次捕获。落点追加
     * （{@code spawnIndex} 为 {@link MapEditPickTarget.RoomSpawn#ADD_SPAWN}）；容量仅在原本精确跟随列表时继续跟随。
     */
    public static boolean writeStandCapture(MapEditPickTarget target, Vec3d pos, float yaw, float pitch) {
        if (target instanceof MapEditPickTarget.Pos field && working != null) {
            MapEditConfig.writeOrientedPos(working, field.variablesKey(), MapEditConfig.orientedFrom(pos, yaw, pitch));
            markDirty();
            return true;
        }
        if (target instanceof MapEditPickTarget.RoomSpawn spawn && working != null) {
            var rooms = new ArrayList<>(MapEditConfig.rooms(working));
            if (spawn.roomIndex() < 0 || spawn.roomIndex() >= rooms.size()) return false;
            var room = rooms.get(spawn.roomIndex());
            var points = new ArrayList<>(room.spawnPoints());
            MapEditSpawnPoint point = MapEditConfig.spawnFrom(pos, yaw, pitch);
            if (spawn.spawnIndex() == MapEditPickTarget.RoomSpawn.ADD_SPAWN) points.add(point);
            else if (spawn.spawnIndex() >= 0 && spawn.spawnIndex() < points.size()) points.set(spawn.spawnIndex(), point);
            else return false;
            int capacity = room.maxPlayers() == room.spawnPoints().size() ? points.size() : room.maxPlayers();
            rooms.set(spawn.roomIndex(), new MapEditConfig.Room(points, capacity, room.name()));
            MapEditConfig.writeRooms(working, rooms); markDirty();
            return true;
        }
        return false;
    }

    /**
     * Capture the player's current pose into the target immediately, without arming a pick or closing the screen.
     * Returns false for area targets (they need two corners, a pose is meaningless) and when nothing was written.
     * 立即把玩家当前姿态捕获进目标，不预备取点、不关闭界面。区域目标返回 false（它们需要两个角，姿态没有意义）。
     */
    public static boolean capturePoseNow(MapEditPickTarget target, MinecraftClient client) {
        if (target == null || target.areaPick() || client == null || client.player == null) return false;
        return writeStandCapture(target, client.player.getPos(), client.player.getYaw(), client.player.getPitch());
    }

    public static void showError(String error) {
        openError = error;
        var screen = currentScreen();
        if (screen != null) screen.onOpenFailed(takeOpenError());
    }
    public static @Nullable String takeOpenError() { String error = openError; openError = null; return error; }

    public static void checkPickWorld(MinecraftClient client) {
        if (armedPick != null && pickWorld != null && (client == null || client.world == null || !pickWorld.equals(client.world.getRegistryKey()))) disarmPick();
        long now = System.nanoTime();
        if (maintenanceCatalogPending && now - maintenanceCatalogAt > MAINTENANCE_TIMEOUT_NANOS) {
            maintenanceCatalogPending = false;
            maintenanceCatalogError = Text.translatable("screen.sparkdlc.mapedit.maintenance.timeout").getString();
            var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
        }
        if (maintenancePending != null && now - maintenanceAt > MAINTENANCE_TIMEOUT_NANOS) {
            NbtCompound info = new NbtCompound(); info.putString("state", "failed");
            info.putString("message", Text.translatable("screen.sparkdlc.mapedit.maintenance.timeout").getString());
            maintenance = new MapEditMaintenanceS2CPacket(maintenancePending, info); maintenancePending = null;
            var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
        }
        if (retirementBatch.running() && retirementBatch.timeout(now, Text.translatable("screen.sparkdlc.mapedit.maintenance.timeout").getString())) {
            NbtCompound info = retirementBatch.result(maintenanceMap());
            if (info != null) maintenance = new MapEditMaintenanceS2CPacket(maintenanceMap(), info);
            sendNextRetirement();
            var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
        }
        if (statsPending && now - statsAt > STATS_TIMEOUT_NANOS) {
            statsPending = false;
            statsLocalError = Text.translatable("screen.sparkdlc.mapedit.stats.timeout").getString();
            var screen = currentScreen(); if (screen != null) screen.onWorkspaceUpdated();
        }
        if (voteControlPending != null && now - voteControlAt > 10_000_000_000L) {
            voteControlPending = null;
            voteControlError = Text.translatable("screen.sparkdlc.mapedit.control.timeout").getString();
            sendRefresh();
            var screen = currentScreen(); if (screen != null) screen.onMapsUpdated();
        }
        if (opening() && now - requestedAt > 30_000_000_000L) {
            sendClose(); requestedMap = null; reopenAfterTransfer = false;
            showError(Text.translatable("screen.sparkdlc.mapedit.workbench.open_timeout").getString());
        }
        if (closing && !closeUnconfirmed && now - closingAt > 30_000_000_000L) {
            closeUnconfirmed = true;
            showError(Text.translatable("screen.sparkdlc.mapedit.drawer.close_timeout").getString());
        }
        if (simulationPending && now - simulationAt > 5_000_000_000L) {
            simulationPending = false; sendRefresh();
        }
        if (savePending && now - saveAt > SAVE_TIMEOUT_NANOS) {
            savePending = false;
            saveSawSaving = false;
            saveContinuation = null;
            showError(Text.translatable("screen.sparkdlc.mapedit.drawer.save_timeout").getString());
        }
        if (discardPending && now - discardAt > DISCARD_TIMEOUT_NANOS) {
            discardPending = false;
        }
        if (resetPending && now - resetAt > RESET_TIMEOUT_NANOS) {
            resetPending = false;
            resetSawResetting = resetSawRevision = false;
            showError(Text.translatable("screen.sparkdlc.mapedit.reset.timeout").getString());
        }
        if (stagedSent != null && !dirty && now - lastWorkingSent > STAGED_ECHO_NANOS) stagedSent = null;
        adoptRecoveredWorld(client);
        flushStagedWorking(client, now);
    }

    /**
     * Restoring a recovery copy rebuilds the physical editing world under a fresh key while the logical map id
     * stays the same, and the server's state push carries configuration — not the dimension. The client adopts
     * the world it actually stands in, but only on a strict match: the physical key must decode through
     * {@link NativeSlimeWorld#sourceKey} to the session's logical map. A teleport into any other runtime copy
     * never masquerades as the editing session. Checked both when state lands and every tick, because the
     * transfer may complete before or after the push.
     * 恢复副本的还原在相同逻辑地图下用新的物理键重建编辑世界，而服务端的状态推送携带配置——不带维度。客户端采纳它实际
     * 所处的世界，但只在严格匹配时：物理键必须经 {@link NativeSlimeWorld#sourceKey} 解码为会话的逻辑地图。传送进任何
     * 其他运行副本都不能伪装成编辑会话。状态到达时与每 tick 各检查一次，因为传送可能在推送之前或之后完成。
     */
    private static void adoptRecoveredWorld(@Nullable MinecraftClient client) {
        if (client == null || client.world == null || sessionMap == null) return;
        RegistryKey<World> world = client.world.getRegistryKey();
        if (world.equals(sessionWorld)) return;
        if (dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.isRuntime(client.world)
                && dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.sourceKey(world).getValue().equals(sessionMap)) {
            if (sessionWorld != null && drawerWanted) {
                // A same-map reset/recovery replaces the physical world. Vanilla closes its
                // screen during respawn, so keep the editor's existing reopen intent alive.
                openingFromWorld = sessionWorld;
                requestedAt = System.nanoTime();
                reopenAfterTransfer = true;
            }
            sessionWorld = world;
        }
    }

    /**
     * Re-send the staged working copy (save=false) a beat after the last local edit, so collaborators watch the
     * configuration live without a packet per keystroke. Guarded for unit tests: with no client or no connection
     * the staging simply waits.
     * 在最后一次本地修改后稍隔片刻重发暂存的工作副本（save=false），协作者得以实时看到配置而按键不至于每次一个包。
     * 为单元测试做了防护：没有客户端或没有连接时暂存只是等待。
     */
    private static void flushStagedWorking(@Nullable MinecraftClient client, long now) {
        if (!dirty || sessionMap == null || working == null || serverDraft == null || busy() || publishing) return;
        if (client == null || client.getNetworkHandler() == null) return;
        if (now - lastWorkingSent < WORKING_THROTTLE_NANOS) return;
        lastWorkingSent = now;
        stagedSent = MapEditConfig.accumulateSent(stagedSent, serverDraft, working);
        ClientPlayNetworking.send(MapEditApplyC2SPacket.working(sessionMap, serverDraft.copy(), working.copy()));
    }

    public static void resumeAfterTransfer(MinecraftClient client) {
        if (client.world == null || client.player == null) return;
        if (openError != null && drawerWanted && client.currentScreen == null) { client.setScreen(MapEditScreen.reopen()); return; }
        if (!reopenAfterTransfer || sessionMap == null) return;
        if (openingFromWorld != null && openingFromWorld.equals(client.world.getRegistryKey())) return;
        sessionWorld = client.world.getRegistryKey();
        if (!drawerWanted || client.currentScreen instanceof MapEditScreen) reopenAfterTransfer = false;
        else if (client.currentScreen == null) { reopenAfterTransfer = false; client.setScreen(MapEditScreen.reopen()); }
    }

    public static void sendRefresh() { if (canSend()) ClientPlayNetworking.send(new MapEditRefreshC2SPacket()); }
    public static void sendOpen(Identifier mapId) {
        if (busy()) return;
        disarmPick();
        MinecraftClient client = MinecraftClient.getInstance();
        openingFromWorld = client == null || client.world == null ? null : client.world.getRegistryKey();
        requestedMap = mapId; requestedAt = System.nanoTime(); drawerWanted = true;
        if (canSend()) ClientPlayNetworking.send(new MapEditOpenC2SPacket(mapId));
    }
    public static void sendSave() {
        disarmPick();
        if (sessionMap != null && working != null && serverDraft != null) {
            if (!canSend()) return;
            stagedSent = MapEditConfig.accumulateSent(stagedSent, serverDraft, working);
            lastWorkingSent = System.nanoTime();
            ClientPlayNetworking.send(new MapEditApplyC2SPacket(sessionMap, serverDraft.copy(), working.copy(),
                    lobbyDirty && lobbyDraft != null ? lobbyDraft.copy() : null));
            // The lobby half has no merge machinery and no echo of its own worth waiting for; treat it as applied
            // once written into the packet. The map half keeps its dirty flag until the server's echo confirms it.
            // 大厅部分没有合并机制，也没有值得等待的自身回显；写入数据包即视为已应用。地图部分的脏标记保留到服务端回显确认。
            lobbyDirty = false;
            savePending = true;
            saveSawSaving = false;
            saveBaselineSavedAt = workspace != null ? workspace.getLong("savedAt") : -1;
            saveBaselineAck = workspace != null ? workspace.getLong("saveAck") : 0;
            saveBaselineError = workspace != null && workspace.contains("saveError", NbtElement.STRING_TYPE)
                    ? workspace.getString("saveError") : "";
            saveArmEpochMs = System.currentTimeMillis();
            saveAt = System.nanoTime();
        } else sendLobbySave();
    }
    public static void sendLobbySave() {
        if (lobbyDirty && lobbyDraft != null && canSend()) {
            ClientPlayNetworking.send(MapEditApplyC2SPacket.lobbyOnly(lobbyDraft.copy())); lobbyDirty = false;
        }
    }
    public static void sendPublish() {
        if (sessionMap != null && !busy() && canSend()) ClientPlayNetworking.send(new MapEditPublishC2SPacket(sessionMap));
    }
    public static void sendSimulation(boolean enabled) {
        if (!hasSession() || busy() || publishing || simulationPending || !canSend()) return;
        simulationPending = true; simulationAt = System.nanoTime();
        ClientPlayNetworking.send(new MapEditSimulationC2SPacket(enabled));
    }
    public static void sendClose() {
        if (!closeRetryAllowed()) return;
        if (!closing) closingMap = requestedMap == null ? sessionMap : requestedMap;
        closing = true; closeUnconfirmed = false; closingAt = System.nanoTime();
        disarmPick();
        if (canSend()) ClientPlayNetworking.send(new MapEditCloseC2SPacket());
        var screen = currentScreen();
        if (screen != null) screen.onStateUpdated();
    }
}
