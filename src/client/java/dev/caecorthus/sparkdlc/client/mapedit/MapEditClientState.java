package dev.caecorthus.sparkdlc.client.mapedit;

import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditSelection;
import dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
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
import dev.doctor4t.wathe.api.GameMode;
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
    private static boolean snapPosition, snapDirection;
    private static int lastDiscarded, lastDiscardSkipped;
    private static boolean discardPending;
    private static long discardAt, lastWorkingSent;
    private static boolean toolsActive, drawerWanted, previewEnabled, closing, simulating, simulationPending, closeUnconfirmed;
    private static boolean toolsOffPending;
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
    private static long saveAt, saveBaselineAck = -1, saveSequence, saveRequestId;
    private static @Nullable String saveBaselineError, saveResultError;
    private static @Nullable Runnable saveContinuation;

    // Reset watch: the reset to the published content is confirmed only when the server stops reporting
    // {@code resetting} AND the state revision has advanced past the value at the moment the request was armed.
    // Until both hold the local inputs stay untouched — clearing them early would erase unsaved work on a
    // refused reset. The server reports a refusal through {@code resetError}, compared against its value at
    // arm time so a stale error can never fail a newer attempt.
    //
    // Servers carrying the frozen progress contract name every reset operation with a unique {@code resetId}.
    // On them the watch correlates by that identity instead of by the clock: progress, display and the
    // terminal verdict are adopted only from pushes of the operation this client adopted (the first id
    // different from the one the workspace carried at arm time), replies naming any other id are pollution
    // and cannot advance, confirm or fail this request, and no fixed timeout may ever release the latch —
    // the progress-aware stall marker in {@link #resetStalled} reports a stuck or silent operation while
    // the inputs stay locked. A server that never sends the identity keys keeps the legacy revision-pair
    // semantics, fixed timeout included. / 重置监视：重置为已发布内容只有在服务端不再报告 resetting 且状态修订号
    // 越过发起时的值之后才确认。两个条件未齐前本地输入原样保留——提前清除会让一次被拒绝的重置抹掉未保存工作。
    // 服务端经 resetError 报告拒绝，与发起时的值比较，旧错误绝不会误伤更新的尝试。携带冻结进度契约的服务端为每次
    // 重置操作赋予唯一 resetId。对此类服务端，监视按身份而非时钟关联：进展、展示与终局结论只采纳本客户端认领的
    // 操作（第一个异于发起时工作区所携 id）的推送；点名其他任何 id 的回包都是污染，不能推进、确认或失败本次请求，
    // 也没有任何固定超时能释放锁——{@link #resetStalled} 中感知进展的停滞标记报告卡住或静默的操作，输入保持锁定。
    // 从不发送身份键的服务端保留旧的修订对语义，包括固定超时。
    private static boolean resetPending, resetSawResetting, resetSawRevision;
    private static long resetAt, resetBaselineRevision = -1;
    private static @Nullable String resetBaselineError;
    /** The operation id and in-flight flag the workspace carried at arm time; a fresh operation is the first id different from this. / 发起时工作区携带的操作 id 与在途标志；新操作是第一个与此不同的 id。 */
    private static @Nullable String resetBaselineId;
    private static boolean resetBaselineResetting;
    /** Whether the baseline operation was seen actively resetting after arming — its terminal failure is its own, never this request's refusal. / 装配后是否见过基线操作仍在途——其终局失败属于它自己，绝非本请求的拒绝。 */
    private static boolean resetLiveSeen;
    /** Whether the in-flight baseline operation's terminal transition was observed, and the error it carried then.
     * An error appearing after that ending — one different from the ending's own — is a fresh refusal of this
     * request, never more of the finished operation's story. / 在途基线操作的终局转换是否已被观察及当时携带的错误。
     * 终局之后出现的、与其自身不同的错误是本请求的新拒绝，绝非那个已结束操作的后续。 */
    private static boolean resetBaselineTerminalSeen;
    private static @Nullable String resetBaselineTerminalError;
    /** The operation id this watch adopted, or null while the server has not shown a fresh one yet. / 本监视认领的操作 id；服务端尚未展示新操作时为空。 */
    private static @Nullable String resetActiveId;
    /** Latched proof of the adopted operation's terminal {@code complete}: the workspace compound only ever holds
     * the newest push, so a late pollution broadcast must never overwrite the verdict once observed. /
     * 已认领操作终局 {@code complete} 的锁存证据：工作区 compound 永远只装最新推送，迟到的污染广播绝不能覆盖已观察到的裁决。 */
    private static boolean resetTerminalComplete;
    /** Whether this session ever carried the identity keys; once capable the legacy clock never decides again. / 本会话是否出现过身份键；一旦出现，旧时钟不再作决定。 */
    private static boolean resetIdCapable;
    // Validated display/progress facts of the adopted operation only. / 仅已认领操作的、经过校验的展示与进度事实。
    private static @Nullable String resetPhase;
    private static long resetDone, resetTotal, resetElapsedMs;
    private static long resetProgressSeq = -1;
    /** Real progress (phase change or advancing sequence) and any-server-message timestamps, both nanoTime. / 真实进展（阶段变化或序号前进）与任意服务端消息时间戳，均为 nanoTime。 */
    private static long resetProgressAt, resetLastMessageAt;
    /** No real progress for this long marks the operation stalled. / 真实进展停滞超过该时长标记操作停滞。 */
    private static final long RESET_STALL_PROGRESS_NANOS = 60_000_000_000L;
    /** No server message at all for this long marks the operation stalled. / 完全无服务端消息超过该时长标记操作停滞。 */
    private static final long RESET_STALL_MESSAGE_NANOS = 20_000_000_000L;
    /** Terminal phases of the frozen contract. / 冻结契约的终局阶段。 */
    private static final java.util.Set<String> RESET_TERMINAL_PHASES = java.util.Set.of("complete", "failed", "rollback");
    /** Every phase the contract names; unknown values fall back to the generic label instead of leaking raw. / 契约点名的全部阶段；未知值回退到通用标签而不裸显。 */
    private static final java.util.Set<String> RESET_KNOWN_PHASES = java.util.Set.of(
            "wait_persistence", "capture_snapshot", "prepare_template", "create_world", "preload_chunks",
            "commit_files", "switch", "retire_world", "cleanup", "complete", "failed", "rollback");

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

    // Legacy-source imports: one request at a time, correlated by map id, operation name and request id —
    // a reply of another directory, of an older request or without the importSource operation is pollution
    // and can never advance, confirm or fail the current import. The terminal "done" is only the server's
    // pipeline verdict: the import is openable once the produced map lands in the authoritative map list,
    // never before. Import replies are retained per directory, so switching the maintenance target away
    // and back restores the progress instead of blanking it. Scan/inspect replies are retained per map
    // the same way — a focus switch must not erase a global scan the user asked for.
    // 旧目录导入：一次一个请求，按地图 id、操作名与请求号三重关联——其他目录、旧请求或未点名 importSource
    // 操作的回复都是污染，绝不能推进、确认或失败当前导入。终局 done 只是服务端流水线裁决：导入产物落入
    // 权威地图列表才可打开，此前绝不可。导入回复按目录保留，切走再切回维护目标恢复进度而不空白；
    // 扫描/检查回复同样按图保留——焦点切换不得抹掉用户请求过的全局扫描。
    private static @Nullable Identifier importSourceMap, importSourceImportMap;
    private static long importSourceRequestId, importSourceAt;
    private static boolean importSourceInFlight, importSourceSettled;
    private static @Nullable String importSourceState, importSourceFailure;
    private static final java.util.Map<Identifier, MapEditMaintenanceS2CPacket> importSourceResults = new java.util.LinkedHashMap<>();
    private static final java.util.Map<Identifier, MapEditMaintenanceS2CPacket> scanResults = new java.util.LinkedHashMap<>();
    // The scan is global — the echoed map id is only the request's own echo key, so the imports page reads
    // the newest scan answer wherever it was echoed. / 扫描是全局的——回显的地图 id 只是请求自己的回声键，
    // 因此导入页读取最新的扫描答复而不问它回显在哪里。
    private static @Nullable MapEditMaintenanceS2CPacket latestScanResult;

    // The import inbox: the server's own file-token catalogue, snapshotted off every maintenance reply —
    // scan answers carry it, and so do the import replies themselves, so the list refreshes with whatever
    // traffic touched the inbox last. One request at a time, correlated by its request id; the entry rows
    // themselves reflect the server-side states ("queued", "failed", "ready", "conflict"), the latch only
    // keeps the user from double-firing while the first answer is still on the wire. / 导入收件箱：
    // 服务端自己的文件令牌目录，从每条维护回复快照——扫描答复携带它，导入回复本身也携带它，
    // 因此列表随最近触及收件箱的流量刷新。一次一个请求，按请求号关联；条目行自身反映服务端状态
    // （queued/failed/ready/conflict），请求锁只在首个答复仍在路上时阻止重复点击。
    private static List<NbtCompound> inboxEntries = List.of();
    private static @Nullable String inboxPendingToken;
    private static long inboxRequestId, inboxAt;
    private static @Nullable String inboxNotice, inboxNoticeState;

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
        if (resetPending) resetLastMessageAt = System.nanoTime();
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
            savePending = false; saveContinuation = null; saveResultError = null; saveRequestId = 0;
            // A pending reset belonged to the map this session replaces; its watch and display never carry over. /
            // 待确认的重置属于被替换的那张地图；其监视与展示绝不带入新会话。
            resetPending = false; resetSawResetting = resetSawRevision = false;
            resetBaselineRevision = -1; resetBaselineError = null;
            clearResetOperation();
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
        boolean changed = !Objects.equals(workspace, packet.info());
        workspace = packet.info();
        if (resetPending) resetLastMessageAt = System.nanoTime();
        if (!changed) {
            checkSaveAcknowledged();
            return;
        }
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
        if (resetTerminalComplete) {
            // The latched verdict outranks every later push's shape: only the revision half is still owed. /
            // 锁存的裁决高于后续任何推送的形状：只差修订号一半。
            if (resetSawRevision) confirmReset();
            return;
        }
        boolean hasIdentityKeys = workspace.contains("resetId", NbtElement.STRING_TYPE)
                || workspace.contains("resetPhase", NbtElement.STRING_TYPE);
        if (hasIdentityKeys) {
            checkResetFinishedByIdentity();
            return;
        }
        // Once an identity-capable server was observed, a keys-less push carries no reset facts at all —
        // routing it through the legacy pair would let a shape fluctuation fake or break the verdict. /
        // 一旦观察到具备身份能力的服务端，无键推送不携带任何重置事实——把它路由进旧修订对会让形状抖动伪造或破坏裁决。
        if (resetIdCapable) return;
        checkResetFinishedLegacy();
    }

    /**
     * The revision-pair evaluation for servers that never name their reset operations. Unchanged legacy
     * semantics: {@code resetting} down plus the revision advanced confirms, a fresh {@code resetError}
     * fails, anything else keeps waiting for the fixed timeout. / 从不点名重置操作的服务端走修订对评估。
     * 旧语义原样保留：{@code resetting} 落下加修订号前进即确认，新 {@code resetError} 失败，其余等待固定超时。
     */
    private static void checkResetFinishedLegacy() {
        boolean resetting = workspace.getBoolean("resetting");
        if (resetting) {
            resetSawResetting = true;
            return;
        }
        String error = workspace.contains("resetError", NbtElement.STRING_TYPE) ? workspace.getString("resetError") : "";
        boolean newError = !error.isEmpty() && !error.equals(resetBaselineError);
        if (newError) {
            failReset(error);
            return;
        }
        if (!resetSawRevision) return;
        confirmReset();
    }

    /**
     * The operation-identity evaluation of the frozen progress contract. Three independent rules:
     * <ul>
     * <li><b>Adoption.</b> The first resetting or terminal push naming an id different from the one the
     * workspace carried at arm time is the operation this request started; pushes naming any other id are
     * pollution — they never advance the display, never confirm and never fail this request.</li>
     * <li><b>Terminal verdict.</b> The adopted operation's terminal push decides: {@code complete} confirms
     * once the revision also advanced, {@code failed}/{@code rollback} fail with the carried error. A terminal
     * {@code complete} without the revision advance yet keeps waiting — the rollover of the local inputs
     * happens only when both halves of the proof landed.</li>
     * <li><b>Refusal before adoption.</b> A fresh error arriving while no fresh operation exists yet is this
     * request's refusal — unless it accompanies the terminal transition of the operation that was already in
     * flight when the request was armed, which is that operation's own business. Errors observed after
     * adoption are ignored unless the adopted operation's own terminal push carries one.</li>
     * </ul>
     * 冻结进度契约的操作身份评估，三条独立规则：认领——第一个异于发起时所携 id 的在途或终局推送即本请求启动的操作，
     * 点名其他 id 的推送都是污染，绝不推进展示、确认或失败本请求；终局裁决——认领操作的终局推送决定结果，
     * {@code complete} 在修订号也前进后确认，{@code failed}/{@code rollback} 按携带错误失败，修订号未到的
     * 终局 {@code complete} 继续等待，两个证据齐备才滚动本地输入；认领前的拒绝——尚无新操作时到达的新错误即
     * 本请求的拒绝，除非它伴随的是发起时已在途操作自己的终局转换。认领后观察到的错误一律忽略，除非认领操作
     * 自己的终局推送带来。
     */
    private static void checkResetFinishedByIdentity() {
        resetIdCapable = true;
        String id = workspace.contains("resetId", NbtElement.STRING_TYPE) ? workspace.getString("resetId") : "";
        String phase = workspace.contains("resetPhase", NbtElement.STRING_TYPE) ? workspace.getString("resetPhase") : "";
        boolean resetting = workspace.getBoolean("resetting");
        String error = workspace.contains("resetError", NbtElement.STRING_TYPE) ? workspace.getString("resetError") : "";
        boolean freshError = !error.isEmpty() && !error.equals(resetBaselineError);
        boolean terminalPhase = RESET_TERMINAL_PHASES.contains(phase);
        boolean matchesActive = resetActiveId != null && !resetActiveId.isEmpty() && resetActiveId.equals(id);

        if (resetActiveId == null) {
            // Pre-adoption: a terminal transition of the in-flight baseline operation is its own story.
            // 认领前：在途基线操作的终局转换属于它自己。
            if (resetting && !id.isEmpty() && !id.equals(resetBaselineId) || terminalPhase && !id.isEmpty() && !id.equals(resetBaselineId)) {
                adoptResetOperation(id);
            } else if (resetting && !id.isEmpty() && id.equals(resetBaselineId)) {
                resetSawResetting = true;
                resetLiveSeen = true;
                return;
            } else {
                boolean baselineEnding = terminalPhase && !id.isEmpty() && id.equals(resetBaselineId) && resetLiveSeen;
                if (baselineEnding && !resetBaselineTerminalSeen) {
                    resetBaselineTerminalSeen = true;
                    resetBaselineTerminalError = error;
                }
                // A fresh error is this request's refusal, except when it is exactly the error the in-flight
                // baseline operation ended with — that one belongs to the older operation alone. /
                // 新错误即本请求的拒绝，除非它恰好是在途基线操作终结时携带的那个——那个只属于旧操作自己。
                boolean endingsOwnError = baselineEnding && resetBaselineTerminalSeen
                        && java.util.Objects.equals(error, resetBaselineTerminalError);
                if (freshError && !endingsOwnError) {
                    failReset(error);
                    return;
                }
                if (resetting) resetSawResetting = true;
                return;
            }
        } else if (!matchesActive) {
            // Pollution: another operation's push — an older one's late broadcast or a foreign attempt —
            // carries no information about the adopted one. / 污染：其他操作的推送——旧操作的迟到广播或外来尝试——
            // 对已认领操作不携带任何信息。
            if (resetting) resetSawResetting = true;
            return;
        }

        // The push names the adopted operation: it is the display's single source of truth. /
        // 推送点名已认领操作：它是展示的唯一事实来源。
        if (resetting) {
            resetSawResetting = true;
            adoptResetProgress(phase);
            return;
        }
        if (!terminalPhase) {
            // A non-terminal quiet push of the adopted operation carries no verdict; the terminal one follows. /
            // 已认领操作的非终局静默推送不带裁决；终局推送随后到达。
            return;
        }
        if ("failed".equals(phase) || "rollback".equals(phase)) {
            failReset(error.isEmpty()
                    ? Text.translatable("screen.sparkdlc.mapedit.reset.phase.failed").getString() : error);
            return;
        }
        // Terminal complete of the adopted operation: the verdict latches here, evaluated exactly once at
        // arrival, so broadcast order against the revision push cannot matter anymore. A stale error string
        // still riding the workspace is meaningless next to a success — the error channel belongs to
        // refusals and to failed/rollback terminals only. / 已认领操作的终局完成：裁决在到达时评估一次并锁存，
        // 与修订推送的先后次序不再重要。成功旁边的残留错误串没有意义——错误通道只属于拒绝与 failed/rollback 终局。
        resetTerminalComplete = true;
        if (!resetSawRevision) return;
        confirmReset();
    }

    /** Adopt the operation this request started and seed its display facts from the current push. / 认领本请求启动的操作，并用当前推送播种展示事实。 */
    private static void adoptResetOperation(String id) {
        resetActiveId = id;
        resetPhase = null;
        resetDone = resetTotal = resetElapsedMs = 0;
        resetProgressSeq = -1;
        adoptResetProgress(workspace.contains("resetPhase", NbtElement.STRING_TYPE) ? workspace.getString("resetPhase") : "");
    }

    /** Take validated progress and display facts from a push of the adopted operation. / 采纳认领操作推送中经过校验的进度与展示事实。 */
    private static void adoptResetProgress(String phase) {
        boolean progressed = !java.util.Objects.equals(phase, resetPhase);
        long seq = workspace.getLong("resetProgress");
        if (seq != resetProgressSeq) {
            resetProgressSeq = seq;
            progressed = true;
        }
        resetPhase = phase;
        resetDone = workspace.getLong("resetDone");
        resetTotal = workspace.getLong("resetTotal");
        resetElapsedMs = workspace.getLong("resetElapsedMs");
        if (progressed) resetProgressAt = System.nanoTime();
    }

    private static void failReset(String error) {
        resetPending = false;
        resetSawResetting = resetSawRevision = false;
        clearResetOperation();
        showError(error);
    }

    private static void confirmReset() {
        resetPending = false;
        resetSawResetting = resetSawRevision = false;
        clearResetOperation();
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

    /** Drop the adopted operation's identity and display facts; the latch itself is cleared by the caller. / 丢弃已认领操作的身份与展示事实；锁本身由调用方清除。 */
    private static void clearResetOperation() {
        resetActiveId = null;
        resetTerminalComplete = false;
        resetPhase = null;
        resetDone = resetTotal = resetElapsedMs = 0;
        resetProgressSeq = -1;
        resetProgressAt = resetLastMessageAt = 0;
        resetBaselineId = null;
        resetBaselineResetting = resetLiveSeen = resetIdCapable = false;
        resetBaselineTerminalSeen = false;
        resetBaselineTerminalError = null;
    }

    /**
     * Only the matching save request can release a queued publish, map switch or exit. Older
     * servers fall back to the per-player save counter after the shared saving flag clears.
     * 只有匹配请求的落盘确认才允许继续发布、切图或退出。旧服务端仍使用每位玩家的保存计数。
     */
    private static void checkSaveAcknowledged() {
        if (!savePending || workspace == null) return;
        if (saveRequestId > 0) {
            if (workspace.getLong("saveRequestId") != saveRequestId) return;
            switch (workspace.getString("saveStatus")) {
                case "saving" -> saveAt = System.nanoTime();
                case "saved" -> finishSave();
                case "failed" -> failSave(workspace.getString("saveResultError"));
                default -> { }
            }
            return;
        }
        if (workspace.getBoolean("saving")) {
            saveSawSaving = true;
            saveAt = System.nanoTime();
            return;
        }
        String error = workspace.getString("saveError");
        if (workspace.getLong("saveAck") > saveBaselineAck) finishSave();
        else if (saveSawSaving || !error.isEmpty() && !error.equals(saveBaselineError)) failSave(error);
    }

    private static void finishSave() {
        savePending = false;
        saveResultError = null;
        Runnable continuation = saveContinuation;
        saveContinuation = null;
        if (continuation != null) continuation.run();
    }

    private static void failSave(String error) {
        savePending = false;
        toolsOffPending = false;
        saveSawSaving = false;
        saveContinuation = null;
        saveResultError = error.isEmpty() ? Text.translatable("screen.sparkdlc.mapedit.drawer.save_failed").getString() : error;
        var screen = currentScreen();
        if (screen != null) screen.onWorkspaceUpdated();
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
        } else if (lobbyDraft != null) {
            // Online players are live state, independent of edits waiting to be saved.
            String bots = dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_BOTS;
            lobbyDraft.putInt(bots, variables.getInt(bots));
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
            toolsOffPending = false;
            showError(packet.message() == null ? Text.translatable("screen.sparkdlc.mapedit.drawer.close_failed").getString() : packet.message());
            return;
        }
        boolean turnOff = toolsOffPending;
        clearSession();
        if (turnOff) {
            finishToolsOff();
            return;
        }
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
        dirty = publishing = closing = simulating = simulationPending = reopenAfterTransfer = closeUnconfirmed = toolsOffPending = false;
        discardPending = false;
        workspace = null;
        statsPending = false; statsAt = 0; statsLocalError = null;
        savePending = false; saveSawSaving = false; saveContinuation = null; saveRequestId = 0;
        saveBaselineError = null; saveResultError = null; saveBaselineAck = -1;
        resetPending = false; resetSawResetting = resetSawRevision = false;
        resetBaselineRevision = -1; resetBaselineError = null;
        clearResetOperation();
        maintenance = null;
        // The repair session dies with the editing session: no busy latch, report or highlight may
        // outlive the copy they describe. / 修复状态随编辑会话消亡：忙碌锁、报告与高亮不得越过其描述的对象。
        MapEditRepairClient.clear();
        previewFocus = null;
        MapEnvironmentClient.clearPreview();
        disarmPick(); geometryVersion++;
    }

    public static void reset() {
        clearSession(); maps = List.of(); mapsOmitted = 0; lobbyDraft = lobbyBase = null;
        lobbyDirty = toolsActive = drawerWanted = previewEnabled = roundSeen = roundGrant = toolsOffPending = false;
        snapPosition = snapDirection = false;
        openError = null;
        recentlyOpened = List.of();
        maintenanceTarget = maintenancePending = retirementSent = null;
        retirementAcknowledgement = null;
        maintenanceRequestId = maintenanceAt = 0;
        retirementSelection.clear(); retirementBatch.clear();
        maintenanceSources = List.of(); maintenanceCatalogKnown = maintenanceCatalogPending = false;
        maintenanceCatalogRequestId = maintenanceCatalogAt = 0; maintenanceCatalogError = null;
        importSourceMap = importSourceImportMap = null;
        importSourceRequestId = importSourceAt = 0;
        importSourceInFlight = importSourceSettled = false;
        importSourceState = importSourceFailure = null;
        importSourceResults.clear();
        scanResults.clear();
        latestScanResult = null;
        inboxEntries = List.of();
        inboxPendingToken = null;
        inboxRequestId = inboxAt = 0;
        inboxNotice = inboxNoticeState = null;
        voteControlPending = null; voteControlError = null; voteControlAt = 0;
    }

    public static void authorizeEditor() { toolsActive = true; drawerWanted = true; roundGrant = true; }
    public static void acceptToolCommand(dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket packet) {
        requestTools(packet.action() == dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket.ON
                || packet.action() == dev.caecorthus.sparkdlc.mapedit.net.OpenMapEditorS2CPacket.TOGGLE && !toolsActive);
    }
    /** Complete shutdown is acknowledged independently from folding the drawer or leaving a map. */
    public static void requestTools(boolean enabled) {
        if (enabled) {
            if (!toolsOffPending) authorizeEditor();
            return;
        }
        if (toolsOffPending) {
            if (closeUnconfirmed) sendClose();
            return;
        }
        if (!MapEditScreen.prepareToolsOff()) {
            showError(Text.translatable("screen.sparkdlc.mapedit.tools.invalid_inputs").getString());
            return;
        }
        if (hasSession() && !savePending && !canSave()) return;
        toolsOffPending = true;
        disarmPick();
        if (hasSession()) {
            if (!savePending) sendSave();
            setSaveContinuation(MapEditClientState::sendClose);
        } else if (opening() || closing) {
            sendClose();
        } else {
            sendLobbySave();
            finishToolsOff();
        }
    }

    public static boolean toolsOffPending() { return toolsOffPending; }

    private static void finishToolsOff() {
        toolsActive = drawerWanted = previewEnabled = toolsOffPending = roundGrant = false;
        MapEnvironmentClient.clearPreview();
        previewFocus = null;
        disarmPick();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.currentScreen instanceof MapEditScreen) client.setScreen(null);
        MapEditScreen.clearView();
        MapEditWorldRenderer.clearCache();
    }

    /** Folding keeps the local draft visible, but it must not follow a world transfer.
     * 收起抽屉后仍预览本地草稿，切换世界时不能把它带到别处。 */
    public static GameMode hudMode(RegistryKey<World> world, GameMode original) {
        if (!toolsActive || (hasSession() ? !inSessionWorld(world) : world != World.OVERWORLD)) {
            return original;
        }
        return MapRules.editorMode(working, lobbyDraft, original);
    }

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
    public static boolean mayMaintain() {
        return lobbyBase != null && !lobbyBase.getBoolean(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_READ_ONLY);
    }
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
    public static @Nullable String saveResultError() { return saveResultError; }
    public static boolean canSave() {
        return !busy() && !savePending && !workspaceSaving() && !publishing && !resetPending && !workspaceResetting();
    }
    public static boolean resetPending() { return resetPending; }

    /**
     * The operation id the pending reset adopted, or null before the server showed a fresh one (and after
     * the watch retired). Read-only audit hook. / 待确认重置认领的操作 id；服务端展示新操作之前（以及监视退场后）为空。
     */
    public static @Nullable String resetOperationId() { return resetActiveId; }

    /** The adopted operation's current phase exactly as the server named it, or null. / 认领操作当前阶段，按服务端原样；无则为空。 */
    public static @Nullable String resetPhase() { return resetPhase; }

    /** Processed and total work items of the adopted operation's current phase; zero while unknown. / 认领操作当前阶段的已处理量与总量；未知时为 0。 */
    public static long resetDone() { return resetDone; }
    public static long resetTotal() { return resetTotal; }

    /**
     * Whether the pending reset looks stuck rather than finished: no real progress for
     * {@code RESET_STALL_PROGRESS_NANOS} or no server message at all for {@code RESET_STALL_MESSAGE_NANOS}.
     * A stall is a display fact only — it never releases the latch, never fails the operation and clears
     * itself the moment progress or messages resume. / 待确认重置是否看似卡住而非结束：真实进展停滞或完全无服务端消息
     * 超过各自阈值。停滞只是展示事实——绝不释放锁、绝不失败操作，进展或消息恢复时自行消除。
     */
    public static boolean resetStalled() {
        if (!resetPending) return false;
        long now = System.nanoTime();
        return resetProgressAt > 0 && now - resetProgressAt > RESET_STALL_PROGRESS_NANOS
                || resetLastMessageAt > 0 && now - resetLastMessageAt > RESET_STALL_MESSAGE_NANOS;
    }

    /**
     * The one-line reset status the chrome displays: the current phase in user language, the real
     * processed/total counters only while the server reports a total, the elapsed seconds, and the stall
     * or failure suffix. Built on demand from validated scalars — no cached component tree, nothing copied
     * per frame. While the operation has not been adopted yet (or on a server without the identity keys)
     * this is the legacy "resetting" label. / 界面展示的单行重置状态：用户语言的当前阶段、服务端报告总量时才有的
     * 真实已处理/总量计数、已耗时秒数，以及停滞或失败后缀。按调用从校验过的标量临时构建——无缓存组件树、无逐帧复制。
     * 操作尚未认领（或服务端不带身份键）时退化为旧的“正在重置”标签。
     */
    public static Text resetStatusText() {
        String phase = resetPhase;
        long done = resetDone, total = resetTotal, elapsed = resetElapsedMs;
        if (resetActiveId == null && workspace != null) {
            // No adopted operation of our own: the workspace facts display as the server broadcasts them —
            // a reset another editor started, or the in-flight operation this request still waits behind.
            // 没有自己认领的操作：工作区事实按服务端广播原样展示——其他编辑者发起的重置，或本请求仍在排队的在途操作。
            String pushed = workspace.contains("resetPhase", NbtElement.STRING_TYPE) ? workspace.getString("resetPhase") : "";
            if (!pushed.isEmpty()) {
                phase = pushed;
                done = workspace.getLong("resetDone");
                total = workspace.getLong("resetTotal");
                elapsed = workspace.getLong("resetElapsedMs");
            }
        }
        Text label;
        if (phase != null && !phase.isEmpty()) {
            Text phaseText = Text.translatable("screen.sparkdlc.mapedit.reset.phase."
                    + (RESET_KNOWN_PHASES.contains(phase) ? phase : "unknown"));
            long seconds = elapsed > 0 ? elapsed / 1000 : 0;
            label = total > 0
                    ? Text.translatable("screen.sparkdlc.mapedit.reset.status_progress", phaseText, done, total, seconds)
                    : Text.translatable("screen.sparkdlc.mapedit.reset.status", phaseText, seconds);
        } else {
            label = Text.translatable("screen.sparkdlc.mapedit.reset.pending");
        }
        if (resetStalled()) return Text.translatable("screen.sparkdlc.mapedit.reset.stalled_suffix", label);
        return label;
    }

    /** Queue the action that may only run once the in-flight or imminent save is acknowledged. / 登记保存确认后才能执行的续操作。 */
    public static void setSaveContinuation(@Nullable Runnable continuation) {
        if (savePending) saveContinuation = continuation;
    }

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
        // The identity the workspace carries right now is the baseline: the first operation naming a
        // different id is the one this request starts. An already in-flight operation is remembered so
        // its own terminal failure can never dress up as this request's refusal. /
        // 工作区当前携带的身份即基线：第一个点名不同 id 的操作才是本请求启动的。已在途的操作被记住，
        // 它自己的终局失败绝不能装扮成本请求的拒绝。
        resetBaselineId = workspace != null && workspace.contains("resetId", NbtElement.STRING_TYPE)
                ? workspace.getString("resetId") : "";
        resetBaselineResetting = workspace != null && workspace.getBoolean("resetting");
        resetLiveSeen = resetBaselineResetting;
        resetBaselineTerminalSeen = false;
        resetBaselineTerminalError = null;
        resetActiveId = null;
        resetTerminalComplete = false;
        resetIdCapable = false;
        resetPhase = null;
        resetDone = resetTotal = resetElapsedMs = 0;
        resetProgressSeq = -1;
        resetProgressAt = resetLastMessageAt = resetAt = System.nanoTime();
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
            // The lobby spawn has no session-scoped teleport: the server resolves navigations against
            // editing-copy configuration alone. / 大厅出生点没有会话内传送：服务端只按编辑副本配置解析传送。
            if (pos.scope() == MapEditPickTarget.Scope.LOBBY) return -1;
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

    /** The server resolves both indices; variant -1 visits the slot itself instead of a template.
     * 服务端按下标查坐标；模板下标为 -1 时前往目标位置。 */
    static void sendStructureNavigate(int slot, int variant) {
        if (sessionMap == null || busy() || !canSend()) {
            return;
        }
        disarmPick();
        ClientPlayNetworking.send(new MapEditNavigateC2SPacket(sessionMap, revision,
                MapEditNavigateC2SPacket.STRUCTURE, slot, variant));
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
        maintenance = retainedMaintenance(maintenanceMap());
    }

    /**
     * The newest accepted result retained for one map: retirement batch verdicts first — they are the
     * destructive flow's own record — then import progress, then scan and inspection answers.
     * 为一张图保留的最新已接受结果：退役批次裁决优先——它是破坏性流程自己的记录——其次是导入进度，
     * 然后是扫描与检查答复。
     */
    private static @Nullable MapEditMaintenanceS2CPacket retainedMaintenance(Identifier map) {
        NbtCompound batchResult = retirementBatch.result(map);
        if (batchResult != null) return new MapEditMaintenanceS2CPacket(map, batchResult);
        var importResult = importSourceResults.get(map);
        if (importResult != null) return importResult;
        return scanResults.get(map);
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
                && !entry.info().getBoolean("sourceTemplate") && !sourceRetired(id) && !sourceInternal(id);
    }
    public static boolean sourceSelectable(Identifier id) {
        if (maintenanceCatalogKnown && maintenanceSource(id) == null) return false;
        return !id.equals(World.OVERWORLD.getValue()) && !id.equals(World.NETHER.getValue())
                && !id.equals(World.END.getValue()) && !sourceRetired(id) && !sourceUnmapped(id) && !sourceInternal(id);
    }

    /**
     * Mod-internal simulation worlds the catalog marks. They are never import candidates, never part of the
     * unmapped legacy group and never deletion targets, whatever the other flags say — removing one would
     * break the mod that keeps the world alive. / 目录标记的模组内部模拟世界：无论其他标记如何，绝不作为
     * 导入候选、绝不进入未归属组、绝不成为删除目标——删掉它会破坏维持该世界的模组。
     */
    public static boolean sourceInternal(Identifier id) {
        var entry = maintenanceSource(id);
        return entry != null && entry.info().getBoolean("sourceInternal");
    }

    /**
     * Whether the directory still carries real world data. Newer servers answer directly with
     * {@code sourceHasTerrain}; without the key the presence of measured files in a non-template directory
     * is the honest inference — an empty directory offers nothing either way.
     * 目录是否仍带有真实地形。新服务端直接以 {@code sourceHasTerrain} 作答；缺该键时，非模板目录存在实测文件
     * 是诚实的推断——空目录两种情况都没有可导入内容。
     */
    public static boolean sourceHasTerrain(Identifier id) {
        var entry = maintenanceSource(id);
        if (entry == null) return false;
        if (entry.info().contains("sourceHasTerrain", NbtElement.BYTE_TYPE)) return entry.info().getBoolean("sourceHasTerrain");
        return entry.info().getInt("sourceFiles") > 0 && !entry.info().getBoolean("sourceTemplate");
    }

    /**
     * Whether the directory may be imported through the legacy-source import action. The server's own
     * {@code sourceImportable} verdict wins when present; the fallback requires real terrain in an
     * unmapped, untemplated, unretired directory. Internal worlds never qualify.
     * 该目录是否可经旧目录导入动作导入。服务端自己的 {@code sourceImportable} 裁决存在时为准；
     * 回退要求未归属、未模板化、未清理的目录里有真实地形。内部世界绝不合格。
     */
    public static boolean sourceImportable(Identifier id) {
        if (sourceInternal(id)) return false;
        var entry = maintenanceSource(id);
        if (entry == null) return false;
        if (entry.info().contains("sourceImportable", NbtElement.BYTE_TYPE)) return entry.info().getBoolean("sourceImportable");
        return sourceHasTerrain(id) && !entry.info().getBoolean("sourceRegistered")
                && !entry.info().getBoolean("sourceTemplate") && !sourceRetired(id);
    }
    public static boolean maintenanceCatalogKnown() { return maintenanceCatalogKnown; }
    public static boolean maintenanceCatalogPending() { return maintenanceCatalogPending; }
    public static @Nullable String maintenanceCatalogError() { return maintenanceCatalogError; }
    public static void refreshMaintenanceCatalogOnOpen() {
        if (!maintenanceCatalogKnown || System.nanoTime() - maintenanceCatalogAt > 30_000_000_000L) {
            requestMaintenanceCatalog();
        }
    }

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

    // ------------------------------------------------------------- import inbox

    /**
     * The newest server-issued inbox entries, each an immutable copy of the server's own row:
     * {@code token}/{@code fileName}/{@code kind}/{@code map}/{@code name}/{@code state}/
     * {@code message}/{@code bytes}, bundle rows additionally carrying their {@code bundle} detail.
     * 最新的服务端签发收件箱条目，每条是服务端行的不可变副本。
     */
    public static List<NbtCompound> inboxEntries() { return inboxEntries; }

    private static void acceptInboxEntries(NbtCompound info) {
        if (!info.contains("inboxEntries", NbtElement.LIST_TYPE)) return;
        var list = info.getList("inboxEntries", NbtElement.COMPOUND_TYPE);
        List<NbtCompound> next = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) next.add(list.getCompound(i).copy());
        inboxEntries = List.copyOf(next);
    }

    /** Whether one inbox import or retry request is still waiting for its terminal reply. / 一个收件箱导入或重试请求是否仍在等待终局回复。 */
    public static boolean inboxBusy() { return inboxPendingToken != null; }

    /** The token of the in-flight inbox request, or null — rows keyed by it render as busy. / 在途收件箱请求的令牌；按它锁住的行渲染为忙碌。 */
    public static @Nullable String inboxPendingToken() { return inboxPendingToken; }

    /** The newest terminal verdict of an inbox operation with its state, or null before the first one. / 收件箱操作最新终局裁决及其状态。 */
    public static @Nullable String inboxNotice() { return inboxNotice; }
    public static @Nullable String inboxNoticeState() { return inboxNoticeState; }

    /**
     * The one action an inbox row ever needs: IMPORT for a ready entry, RETRY for a failed one — the
     * server decides nothing else. {@code newId} is the user's explicit replacement identity for a
     * conflicting entry; null or empty means the package's own embedded id. The client never constructs
     * filesystem paths: the server-issued token is the only handle a request is allowed to name.
     * 收件箱行需要的唯一动作：ready 条目 IMPORT，失败条目 RETRY——服务端不决定任何其他事。{@code newId}
     * 是用户为冲突条目显式给出的替代身份；null 或空表示包内嵌的原身份。客户端绝不构造文件系统路径：
     * 服务端签发的令牌是请求唯一允许点名的句柄。
     */
    public static void sendInboxImport(NbtCompound entry, boolean retry, @Nullable Identifier newId) {
        if (!canSend() || inboxBusy()) return;
        String token = entry.getString("token");
        if (token.isEmpty()) return;
        Identifier output = newId != null ? newId : Identifier.tryParse(entry.getString("map"));
        if (output == null) return;
        inboxPendingToken = token;
        inboxRequestId = ++maintenanceSequence; inboxAt = System.nanoTime();
        inboxNotice = null; inboxNoticeState = null;
        ClientPlayNetworking.send(new dev.caecorthus.sparkdlc.mapedit.net.MapImportRequestC2SPacket(output, token,
                retry ? dev.caecorthus.sparkdlc.mapedit.net.MapImportRequestC2SPacket.RETRY
                        : dev.caecorthus.sparkdlc.mapedit.net.MapImportRequestC2SPacket.IMPORT, inboxRequestId));
        var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
    }

    // ------------------------------------------------------------- legacy-source imports

    /**
     * Requests the import of one legacy source directory. The packet names the exact directory id as both
     * target and confirmation — the frozen contract the server validates before touching any data — and the
     * maintenance target pins itself on that directory like the repair entries do. Refuses while any other
     * maintenance work is in flight, without a connection, or for a directory that offers no import.
     * 请求导入一个旧源目录。数据包以精确目录 id 同时作为目标与确认语——服务端接触任何数据前校验的冻结契约——
     * 维护目标与修复入口一致锁定在该目录。其他维护工作在途、无连接或目录不提供导入时拒绝。
     */
    public static void sendImportSource(Identifier map) {
        if (!canSend() || maintenanceBusy() || !sourceImportable(map)) return;
        selectMaintenanceTarget(map);
        importSourceMap = map;
        importSourceImportMap = map;
        importSourceRequestId = ++maintenanceSequence;
        importSourceAt = System.nanoTime();
        importSourceInFlight = true;
        importSourceSettled = false;
        importSourceState = "scanning";
        importSourceFailure = null;
        ClientPlayNetworking.send(new MapEditMaintenanceC2SPacket(map,
                MapEditMaintenanceC2SPacket.IMPORT_SOURCE, map.toString(), importSourceRequestId));
        var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
    }

    /** The legacy directory the import request names, or null outside a request. / 导入请求点名的旧目录。 */
    public static @Nullable Identifier importSourceMap() { return importSourceMap; }

    /**
     * The map the import produced — the reply's own {@code importMap} once the server names it, the
     * requested directory id before — or null before any request. / 导入产出的地图：服务端点名后以回复
     * 自己的 {@code importMap} 为准，之前为请求的目录 id；从未请求则为 null。
     */
    public static @Nullable Identifier importedMap() { return importSourceImportMap; }

    /** Whether an import request is still waiting for its terminal reply. / 导入请求是否仍在等待终局回复。 */
    public static boolean importSourceInFlight() { return importSourceInFlight; }

    /** The newest import state string exactly as the server reported it, or null before any request. / 服务端原样报告的最新导入状态。 */
    public static @Nullable String importSourceState() { return importSourceState; }

    /** The failure or blocking verdict of the finished import, or null while it runs or after a success. / 已结束导入的失败或受阻裁决。 */
    public static @Nullable String importSourceFailure() { return importSourceFailure; }

    /**
     * Whether the import completed AND the produced map actually landed in the authoritative map list.
     * The bare "done" verdict never opens the map: only the real registration does.
     * 导入是否完成且产出地图真实落入权威地图列表。仅有 done 裁决绝不可打开地图：真实登记才算数。
     */
    public static boolean importSourceRegistered() {
        return "done".equals(importSourceState) && importSourceImportMap != null && mapEntry(importSourceImportMap) != null;
    }

    /** The newest scan or inspection result retained for one map, or null. / 为一张图保留的最新扫描或检查结果。 */
    public static @Nullable MapEditMaintenanceS2CPacket scanResult(Identifier map) { return scanResults.get(map); }

    /** The newest scan-tally answer wherever it was echoed — scans are global. / 最新的扫描计数答复，不问回显位置。 */
    public static @Nullable MapEditMaintenanceS2CPacket latestScanResult() { return latestScanResult; }

    /** The newest import result retained for one legacy directory, or null. / 为一个旧目录保留的最新导入结果。 */
    public static @Nullable MapEditMaintenanceS2CPacket importSourceResult(Identifier map) { return importSourceResults.get(map); }

    /**
     * Correlates replies by request id and map. Batch replies survive focus changes; obsolete
     * attempts cannot advance a newer batch or clear its request latch.
     * 按请求编号和地图关联回包；批量结果跨目标保留，旧尝试不会推进新批次或清除其请求锁。
     */
    public static void acceptMaintenance(MapEditMaintenanceS2CPacket packet) {
        acceptInboxEntries(packet.info());
        if ("catalog".equals(packet.info().getString("operation"))) { acceptMaintenanceCatalog(packet); return; }
        // Inbox import/retry replies answer only the inbox latch and surface their verdict as the inbox
        // notice; ordinary maintenance correlation never sees them. A recheck reply of a map that no
        // client flow started is observed for its entries and otherwise ignored. / 收件箱导入/重试
        // 回复只应答收件箱请求锁并把裁决显示为收件箱通知；普通维护关联看不到它们。客户端流程
        // 未发起的 recheck 回复只借它刷新条目列表，其余忽略。
        String operation = packet.info().getString("operation");
        if ("inboxImport".equals(operation) || "inboxRetry".equals(operation)) {
            long id = packet.info().getLong("requestId");
            if (id == inboxRequestId && inboxPendingToken != null) {
                String state = packet.info().getString("state");
                if (!"queued".equals(state) && !"scanning".equals(state)) {
                    inboxPendingToken = null;
                    inboxNoticeState = state;
                    inboxNotice = packet.info().getString("message");
                }
            }
            var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
            return;
        }
        if ("recheck".equals(operation)) {
            var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
            return;
        }
        // Repair replies answer only the repair helper's own request latch: they never touch the
        // maintenance latch, the retirement batch or the displayed maintenance state. The
        // repairCopy creation answer is ordinary maintenance and keeps flowing below. /
        // repair 回复只应答修复助手自己的请求锁：绝不触碰维护锁、退役批次或当前维护状态；
        // repairCopy 创建回复属于普通维护，继续走下方原路径。
        if ("repair".equals(packet.info().getString("operation"))) {
            MapEditRepairClient.accept(packet);
            var screen = currentScreen();
            if (screen != null) screen.onMaintenanceUpdated();
            return;
        }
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
        } else if ("importSource".equals(packet.info().getString("operation"))) {
            if (!acceptImportSource(packet)) return;
        } else {
            long id = packet.info().getLong("requestId");
            if (id != maintenanceRequestId || maintenancePending != null && !packet.mapId().equals(maintenancePending)) return;
            if (id == 0 && !packet.mapId().equals(maintenanceMap())) return;
            String state = packet.info().getString("state");
            if (!"scanning".equals(state) && !"queued".equals(state)) maintenancePending = null;
            scanResults.put(packet.mapId(), packet);
            if (packet.info().contains("scan", NbtElement.COMPOUND_TYPE)) latestScanResult = packet;
            if (packet.mapId().equals(maintenanceMap())) maintenance = packet;
        }
        var screen = currentScreen();
        if (screen != null) screen.onMaintenanceUpdated();
    }

    /**
     * Adopts one importSource reply. Correlation is strict: the map id of the in-flight request, the
     * matching request id and the operation name all have to line up — a terminal reply of another
     * directory, a stale answer of an older request and ordinary scan traffic are pollution and change
     * nothing. Non-terminal progress counts only while the request is in flight; terminal verdicts are
     * accepted once, so a late confirmed outcome can still correct a timeout pessimism while duplicate
     * or regressive noise after a natural terminal state is ignored. Replies are retained per directory
     * so returning to it restores the progress.
     * 采纳一条 importSource 回复。关联严格：在途请求的地图 id、匹配的请求号与操作名必须全部对齐——
     * 其他目录的终局回复、旧请求的迟到答复与普通扫描流量都是污染，不作任何改变。非终局进展只在
     * 请求在途时计入；终局裁决只接受一次，因此迟到的确定结果仍能纠正超时的悲观结论，而自然终局
     * 之后的重复或倒退噪音被忽略。回复按目录保留，回到该目录时进度恢复。
     */
    private static boolean acceptImportSource(MapEditMaintenanceS2CPacket packet) {
        long id = packet.info().getLong("requestId");
        if (!packet.mapId().equals(importSourceMap) || id != importSourceRequestId) return false;
        String state = packet.info().getString("state");
        boolean terminal = "done".equals(state) || "blocked".equals(state) || "failed".equals(state);
        if (importSourceSettled) return false;
        if (!terminal && !importSourceInFlight) return false;
        importSourceState = state;
        if (packet.info().contains("importMap", NbtElement.STRING_TYPE)) {
            Identifier produced = Identifier.tryParse(packet.info().getString("importMap"));
            if (produced != null) importSourceImportMap = produced;
        }
        if (terminal) {
            importSourceInFlight = false;
            importSourceSettled = true;
            importSourceFailure = "done".equals(state) ? null
                    : packet.info().getString("message").isEmpty() ? state : packet.info().getString("message");
        } else {
            importSourceFailure = null;
        }
        importSourceResults.put(packet.mapId(), packet);
        if (packet.mapId().equals(maintenanceMap())) maintenance = packet;
        if (terminal) requestMaintenanceCatalog();
        return true;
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
        return maintenanceCatalogPending || retirementBatch.running() || maintenancePending != null || importSourceInFlight
                || "scanning".equals(state) || "queued".equals(state);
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
        if (target instanceof MapEditPickTarget.ScenerySource source && working != null) {
            var clip = dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.read(working).clips().stream()
                    .filter(candidate -> candidate.id().equals(source.clipId())).findFirst().orElse(null);
            if (clip != null) {
                dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.updateClip(working,
                        new dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.Clip(clip.id(), clip.name(), box));
                markDirty();
            }
        } else if (target instanceof MapEditPickTarget.Area area) writeAreaCapture(area, box);
    }

    /** Write an area capture into its target tree and flag the owning half dirty. / 把区域捕获写进目标树并标记对应一半为脏。 */
    private static void writeAreaCapture(MapEditPickTarget.Area area, Box box) {
        if (area.scope() == MapEditPickTarget.Scope.LOBBY) {
            if (lobbyDraft != null) { MapEditConfig.writeLobbyReadyArea(lobbyDraft, box); markLobbyDirty(); }
        } else if (working != null) { MapEditConfig.writeBox(working, area.variablesKey(), box); markDirty(); }
    }

    public static boolean snapPosition() { return snapPosition; }
    public static boolean snapDirection() { return snapDirection; }
    public static boolean hasPoseSnapping() { return snapPosition || snapDirection; }
    public static void toggleSnapPosition() { snapPosition = !snapPosition; }
    public static void toggleSnapDirection() { snapDirection = !snapDirection; }

    private static Vec3d nearestBlockPoint(Vec3d position) {
        double baseX = Math.floor(position.x), baseZ = Math.floor(position.z);
        double dx = position.x - baseX, dz = position.z - baseZ;
        // The nearest corner is the nearest endpoint on each axis. Prefer the center on ties.
        double cornerX = dx < 0.5 ? 0 : 1, cornerZ = dz < 0.5 ? 0 : 1;
        double cx = dx - 0.5, cz = dz - 0.5;
        double kx = dx - cornerX, kz = dz - cornerZ;
        if (cx * cx + cz * cz <= kx * kx + kz * kz) return new Vec3d(baseX + 0.5, position.y, baseZ + 0.5);
        return new Vec3d(baseX + cornerX, position.y, baseZ + cornerZ);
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
        if (target.areaPick()) return false;
        if (snapPosition) pos = nearestBlockPoint(pos);
        if (snapDirection) {
            float wrapped = net.minecraft.util.math.MathHelper.wrapDegrees(yaw);
            yaw = net.minecraft.util.math.MathHelper.wrapDegrees(90f * Math.round(wrapped / 90f));
            pitch = 0;
        }
        if (target instanceof MapEditPickTarget.SceneryCenter && working != null) {
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.setCenter(working, MapEditConfig.orientedFrom(pos, yaw, 0));
            markDirty();
            return true;
        }
        if (target instanceof MapEditPickTarget.Pos field) {
            if (field.scope() == MapEditPickTarget.Scope.LOBBY) {
                if (lobbyDraft == null) return false;
                MapEditConfig.writeLobbySpawnPos(lobbyDraft, MapEditConfig.orientedFrom(pos, yaw, pitch));
                markLobbyDirty();
                return true;
            }
            if (working != null) {
                MapEditConfig.writeOrientedPos(working, field.variablesKey(), MapEditConfig.orientedFrom(pos, yaw, pitch));
                markDirty();
                return true;
            }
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
        // The import watch shares the bounded maintenance timeout: the fabricated failure stays
        // correctable — a late confirmed terminal reply overrides it through the same correlation. /
        // 导入监视共用有界维护超时：虚构的失败保持可纠正——迟到的确定终局回复经同一关联覆盖它。
        if (importSourceInFlight && now - importSourceAt > MAINTENANCE_TIMEOUT_NANOS) {
            importSourceInFlight = false;
            importSourceState = "failed";
            importSourceFailure = Text.translatable("screen.sparkdlc.mapedit.maintenance.timeout").getString();
            NbtCompound info = new NbtCompound();
            info.putString("operation", "importSource");
            info.putString("state", "failed");
            info.putString("message", importSourceFailure);
            info.putLong("requestId", importSourceRequestId);
            if (importSourceImportMap != null) info.putString("importMap", importSourceImportMap.toString());
            if (importSourceMap != null) {
                var timeoutPacket = new MapEditMaintenanceS2CPacket(importSourceMap, info);
                importSourceResults.put(importSourceMap, timeoutPacket);
                if (importSourceMap.equals(maintenanceMap())) maintenance = timeoutPacket;
            }
            var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
        }
        if (statsPending && now - statsAt > STATS_TIMEOUT_NANOS) {
            statsPending = false;
            statsLocalError = Text.translatable("screen.sparkdlc.mapedit.stats.timeout").getString();
            var screen = currentScreen(); if (screen != null) screen.onWorkspaceUpdated();
        }
        if (inboxPendingToken != null && now - inboxAt > MAINTENANCE_TIMEOUT_NANOS) {
            inboxPendingToken = null;
            inboxNoticeState = "failed";
            inboxNotice = Text.translatable("screen.sparkdlc.mapedit.maintenance.timeout").getString();
            var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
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
            failSave(Text.translatable("screen.sparkdlc.mapedit.drawer.save_timeout").getString());
        }
        if (discardPending && now - discardAt > DISCARD_TIMEOUT_NANOS) {
            discardPending = false;
        }
        // The fixed timeout exists only for servers that never named their operations: once the identity
        // keys appeared, a silent or stuck operation is reported by the stall marker while the latch —
        // and the inputs — stay locked, and reconnecting or refreshing is what moves it. /
        // 固定超时只为从不点名操作的服务端存在：身份键一旦出现，静默或卡住的操作由停滞标记报告，
        // 锁与输入保持原状，重连或刷新才是推进手段。
        if (resetPending && !resetIdCapable && now - resetAt > RESET_TIMEOUT_NANOS) {
            resetPending = false;
            resetSawResetting = resetSawRevision = false;
            resetBaselineRevision = -1; resetBaselineError = null;
            clearResetOperation();
            showError(Text.translatable("screen.sparkdlc.mapedit.reset.timeout").getString());
        }
        if (MapEditRepairClient.tick(now)) {
            var screen = currentScreen(); if (screen != null) screen.onMaintenanceUpdated();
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
        // While a reset is pending or running the inputs stay editable but their edits never go on the wire:
        // writes describing the pre-reset world would race the transaction the server is performing, and the
        // confirmed reset retires them wholesale anyway. A refused or failed reset leaves the dirty flag in
        // place and the next flush carries the input again. / 重置待确认或进行中时输入保持可编辑，但其修改绝不上线：
        // 描述重置前世界的写入会与服务端正在执行的事务竞争，且确认的重置会让它们整体退场。被拒绝或失败的重置
        // 保留脏标记，下一次 flush 会重新携带这些输入。
        if (resetPending || workspaceResetting()) return;
        if (!dirty || sessionMap == null || working == null || serverDraft == null || busy() || publishing || savePending) return;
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

    public static void sendSceneryNavigate(int action, String clipId) {
        if (sessionMap == null || busy() || !canSend()) return;
        disarmPick();
        ClientPlayNetworking.send(new dev.caecorthus.sparkdlc.mapedit.net.MapSceneryNavigateC2SPacket(sessionMap, revision, action, clipId));
    }
    public static void sendOpen(Identifier mapId) {
        if (busy()) return;
        disarmPick();
        MinecraftClient client = MinecraftClient.getInstance();
        openingFromWorld = client == null || client.world == null ? null : client.world.getRegistryKey();
        requestedMap = mapId; requestedAt = System.nanoTime(); drawerWanted = true;
        if (canSend()) ClientPlayNetworking.send(new MapEditOpenC2SPacket(mapId));
    }
    public static void sendSave() {
        if (!canSave()) return;
        disarmPick();
        if (sessionMap != null && working != null && serverDraft != null) {
            if (!canSend()) return;
            saveRequestId = workspace != null && workspace.contains("saveRequestId") ? ++saveSequence : 0;
            saveBaselineAck = workspace != null ? workspace.getLong("saveAck") : 0;
            saveBaselineError = workspace != null ? workspace.getString("saveError") : "";
            savePending = true;
            saveSawSaving = false;
            saveResultError = null;
            saveAt = System.nanoTime();
            stagedSent = MapEditConfig.accumulateSent(stagedSent, serverDraft, working);
            lastWorkingSent = saveAt;
            ClientPlayNetworking.send(new MapEditApplyC2SPacket(sessionMap, serverDraft, working,
                    lobbyDirty ? lobbyPatchPayload() : null, true, saveRequestId));
            lobbyDirty = false;
        } else sendLobbySave();
    }
    /** Asks the server to spawn {@code count} test bots or ("clear") remove them. / 请求服务器召唤或清除测试假人。 */
    public static void sendBotAction(String action, int count) {
        if (!canSend()) return;
        NbtCompound request = new NbtCompound();
        request.putString(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_BOT_ACTION, action);
        request.putInt(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_BOT_COUNT, count);
        ClientPlayNetworking.send(MapEditApplyC2SPacket.lobbyOnly(request));
    }

    public static void sendLobbySave() {
        if (lobbyDirty && lobbyDraft != null && canSend()) {
            ClientPlayNetworking.send(MapEditApplyC2SPacket.lobbyOnly(lobbyPatchPayload())); lobbyDirty = false;
        }
    }

    /**
     * The lobby half of an apply: the complete geometry of the working draft, but of the role and trait
     * overrides only the entries this client actually changed against the last server echo. The full
     * {@code MapConfiguration} subtree is stripped first and the diff merged back in, so a collaborator
     * switching another role in the same window is never rolled back by our save — exactly the discipline
     * the working copy keeps through the field merge. / 一次应用的大厅一半：工作草稿的完整几何，
     * 但身份/词条覆盖只带本客户端相对最近服务端回显真实改过的条目。先剥除整个 {@code MapConfiguration}
     * 子树再把差异合并回去，因此协作者在同一窗口切换别的身份绝不会被本次保存回滚——与工作副本经字段
     * 合并保持的纪律完全一致。
     */
    private static @Nullable NbtCompound lobbyPatchPayload() {
        // The dirty flag implies the draft exists on every write path; the guard keeps a future
        // desynchronization a skipped lobby half instead of a crash. / 脏标记在每条写入路径上都意味着
        // 草稿存在；此守卫让未来可能的失同步表现为跳过的大厅一半，而不是崩溃。
        if (lobbyDraft == null) return null;
        NbtCompound payload = lobbyDraft.copy();
        payload.remove(MapEditConfig.KEY_MAP_CONFIGURATION);
        if (lobbyBase != null) {
            NbtCompound patch = dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings.lobbyPatch(lobbyBase, lobbyDraft);
            // The round rules ride the same diff discipline: only the leaves this client changed. / 对局规则沿用同一差异纪律：
            // 只带本客户端改过的叶子。
            dev.caecorthus.sparkdlc.mapedit.MapRules.addLobbyPatch(patch, lobbyBase, lobbyDraft);
            NbtCompound geometry = lobbyBase.copy();
            geometry.remove(MapEditConfig.KEY_MAP_CONFIGURATION);
            // Shown only, never saved: a change made by command is no edit of ours. / 仅供显示、从不保存：指令改动不是我们的编辑。
            geometry.remove(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_DIVIDENDS);
            payload.remove(dev.caecorthus.sparkdlc.mapedit.MapEditService.LOBBY_DIVIDENDS);
            if (!patch.isEmpty() && geometry.equals(payload)) return patch;
            for (String key : patch.getKeys()) payload.put(key, patch.get(key).copy());
        } else if (lobbyDraft.contains(MapEditConfig.KEY_MAP_CONFIGURATION, NbtElement.COMPOUND_TYPE)) {
            // Without any echoed baseline everything the user chose is by definition their own change:
            // the whole subtree goes out once. The state packet always arrives before the lobby is
            // editable, so this path only covers the narrowest refresh race. / 没有任何回显基线时，
            // 用户的选择按定义全是自己的改动：整棵子树一次性发出。状态包永远先于大厅可编辑到达，
            // 因此此路径只覆盖最窄的刷新竞争。
            payload.put(MapEditConfig.KEY_MAP_CONFIGURATION, lobbyDraft.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).copy());
        }
        return payload;
    }
    public static void sendPublish() {
        if (sessionMap != null && canSave() && canSend()) ClientPlayNetworking.send(new MapEditPublishC2SPacket(sessionMap));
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
