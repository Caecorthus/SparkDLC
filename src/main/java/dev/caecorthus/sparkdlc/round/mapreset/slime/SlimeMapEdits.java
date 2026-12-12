package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger;
import dev.caecorthus.sparkdlc.mapedit.MapEditStats;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.level.ServerWorldProperties;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side storage for collaborative map editing: one shared physical editing copy per map,
 * a persistent mutation draft, CAS-guarded configuration and manual atomic publication.
 * 同图所有编辑者进入同一个编辑副本；草稿以模板条目增量持久化，退出或停服后可恢复；
 * 只有显式 publish 才把合并结果原子发布为新模板，进行中的比赛副本不受影响。
 *
 * <p>Threading contract: {@link #open}/{@link #close}/{@link #writeConfig}/{@link #publish} run on
 * the server thread. Baseline/draft loading finishes on the IO executor and the shared copy appears
 * at the next {@link #onTick}; {@link Session#world()} is null until {@link Session#ready()}. All
 * flushing (entity manager, native world save) happens inside this class — callers never flush.
 *
 * <p>Draft persistence: {@code <storeRoot>/_drafts/<escaped>.sdraft}, gzip NBT, written to a temp
 * file and atomically moved. The draft pins the baseline revision it applies to; a draft whose
 * pinned revision differs from the live template (someone else published, or an import replaced
 * the template) is rejected loudly on load instead of silently overwriting or dropping edits.
 *
 * <p>Mutation model: the editing copy accumulates every native write in its copy-on-write layers.
 * Those layers are cumulative for the copy's whole lifetime, so re-folding them into the draft is
 * idempotent and crash-safe: any draft write is always preceded by a full fold. Publishing merges
 * baseline ∪ mutations into a fresh verified container and atomically replaces the live template;
 * the running copy keeps editing on top of its original baseline, which stays correct because the
 * publication only materialized state the overlay already showed.
 */
public final class SlimeMapEdits {
    private static final String DRAFT_FORMAT = "sparkdlc-slime-draft";
    private static final int DRAFT_VERSION = 1;
    private static final String DRAFTS_DIR = "_drafts";
    private static final String DRAFT_SUFFIX = ".sdraft";
    private static final String METADATA_ENTRY = "metadata.nbt";
    private static final String ASSET_PREFIX = "assets/";
    private static final String ASSET_DATA_PREFIX = "assets/data/";
    private static final String ASSET_ENCODED_PREFIX = "assets/enc/";
    /** Test override channel, same pattern as the project's other dev-run properties. Read per tick so tests may set it late. */
    private static int autosaveIntervalTicks() {
        return Integer.getInteger("sparkdlc.editorAutosaveTicks", 1200);
    }

    /** How long a fully saved, memberless copy stays warm for a quick rejoin; 30 seconds by default. */
    private static int idleCacheTicks() {
        return Integer.getInteger("sparkdlc.editorIdleTicks", 600);
    }

    /** Minimum spacing of draft-write attempts: a failing disk must never be flushed every tick. */
    private static int persistRetryTicks() {
        return Integer.getInteger("sparkdlc.editorPersistRetryTicks", 100);
    }

    private static @Nullable MinecraftServer owner;
    private static @Nullable SlimeTemplateStore store;
    private static @Nullable ExecutorService io;
    private static final Map<String, MapState> MAPS = new LinkedHashMap<>();
    private static final Map<UUID, Session> MEMBERSHIPS = new HashMap<>();
    private static long tickCount;

    /**
     * The physical editing copies that exist right now, replaced wholesale on the server thread whenever one is
     * created, swapped or disposed ({@link #refreshLiveCopies}). The block-write hooks read it for every block
     * change of every world, so the common answer "no editing copy exists" is one volatile read of an empty array.
     * 此刻存在的物理编辑副本，每当有副本被创建、替换或释放时在服务端线程上整体替换（{@link #refreshLiveCopies}）。方块写入
     * 钩子对每个世界的每次方块变化都读取它，因此最常见的答案“没有编辑副本”只是对一个空数组的一次 volatile 读取。
     */
    private record LiveCopy(ServerWorld world, MapState state) { }
    private static final LiveCopy[] NO_COPIES = new LiveCopy[0];
    private static volatile LiveCopy[] liveCopies = NO_COPIES;

    /** Whether the world is the physical editing copy of a map. Allocation-free; safe from any thread. / 该世界是否是某张地图的物理编辑副本。无分配，任何线程可调用。 */
    public static boolean isEditingCopy(@Nullable World world) {
        LiveCopy[] copies = liveCopies;
        for (LiveCopy copy : copies) {
            if (copy.world == world) return true;
        }
        return false;
    }

    /** Rebuilds the snapshot behind {@link #isEditingCopy}; called wherever a {@code MapState.world} changes. / 重建 {@link #isEditingCopy} 背后的快照；凡 {@code MapState.world} 变化之处都要调用。 */
    private static void refreshLiveCopies() {
        List<LiveCopy> copies = new ArrayList<>();
        for (MapState state : MAPS.values()) {
            if (state.world != null) copies.add(new LiveCopy(state.world.world(), state));
        }
        liveCopies = copies.isEmpty() ? NO_COPIES : copies.toArray(NO_COPIES);
    }

    public static void markWorldChanged(ServerWorld world) {
        MapState state = null;
        for (LiveCopy copy : liveCopies) {
            if (copy.world == world) { state = copy.state; break; }
        }
        if (state == null || state.world == null || state.world.world() != world) return;
        state.editGeneration++;
        state.dirty = true;
        // Keep the last completed snapshot visible; workspace marks it stale until an explicit refresh.
        // 保留最近完成的快照供查看；工作区标记过期，等待显式刷新，避免持续编辑导致自动重扫风暴。
    }

    private SlimeMapEdits() { }

    // =============================================================================================
    // Lifecycle wiring (SlimeMaps calls these; the store instance is shared with the round lifecycle)
    // =============================================================================================

    public static void start(MinecraftServer server, SlimeTemplateStore sharedStore) {
        if (owner == server) return;
        owner = server;
        store = sharedStore;
        io = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "SparkDLC Slime map edits");
            thread.setDaemon(true);
            return thread;
        });
    }

    /** SERVER_STOPPING, before vanilla flushes its worlds: fold every open copy into its draft. */
    public static void onStop(MinecraftServer server) {
        if (owner != server) return;
        // Ordering contract of the shutdown draft writes:
        //   1. drain every queued IO task (publications, loads, persists) without interrupting it;
        //   2. settle their outcomes on this thread — finishPublication moves the draft pin onto
        //      the freshly published revision, so the final document never carries a stale pin;
        //   3. flush/fold/capture the live copies and queue the final documents at the tail of the
        //      same FIFO executor, so an older frozen document can never land after the final one.
        drainIoQueue();
        for (MapState state : new ArrayList<>(MAPS.values())) {
            // A session whose baseline finished loading moments before shutdown must be settled
            // here — its draft would otherwise never be folded into the final documents.
            finishLoad(state, server);
            finishPublication(state);
            finishReset(state, server);
        }
        for (MapState state : new ArrayList<>(MAPS.values())) {
            try {
                if (state.world != null) {
                    flushWorld(state.world.world());
                    foldWorldMutations(state);
                    captureLiveState(state);
                }
            } catch (IOException | RuntimeException error) {
                SparkDLC.LOGGER.error("Could not fold the editing copy of {} into its draft during shutdown", state.mapId, error);
            }
        }
        persistFinalDrafts();
        for (MapState state : new ArrayList<>(MAPS.values())) {
            if (state.world == null) continue;
            ServerWorld overworld = server.getOverworld();
            for (ServerPlayerEntity player : new ArrayList<>(state.world.world().getPlayers())) {
                BlockPos spawn = overworld.getSpawnPos();
                player.teleport(overworld, spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
            }
            disposeWorld(state);
        }
        ExecutorService executor = io;
        if (executor != null) {
            // The queue was already drained by the final barrier, so a graceful shutdown is
            // enough: interrupting here could tear a draft write in flight.
            executor.shutdown();
        }
    }

    /** Waits until every IO task queued so far — publications, draft loads, persists — has finished. */
    private static void drainIoQueue() {
        ExecutorService executor = io;
        if (executor == null || executor.isShutdown()) return;
        try {
            executor.submit(() -> { }).get(120, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            SparkDLC.LOGGER.error("Interrupted while draining the editing IO queue; shutdown continues with in-memory state");
        } catch (java.util.concurrent.TimeoutException timeout) {
            SparkDLC.LOGGER.error("The editing IO queue did not drain within 120 seconds; shutdown continues with in-memory state");
        } catch (java.util.concurrent.ExecutionException impossible) {
            SparkDLC.LOGGER.error("The editing IO drain crashed", impossible);
        }
    }

    /**
     * Queues every session's final draft document at the tail of the FIFO IO executor and waits
     * for completion. Because the documents travel through the same queue as every other draft
     * write, ordering is structural rather than incidental: nothing older can land afterwards.
     * The fallback path is the degenerate case where the executor itself is gone — no further
     * queued writes can exist then, so writing directly cannot be overwritten either.
     */
    private static void persistFinalDrafts() {
        SlimeTemplateStore currentStore = store;
        ExecutorService executor = io;
        if (currentStore == null) return;
        List<Map.Entry<Path, NbtCompound>> documents = new ArrayList<>();
        for (MapState state : MAPS.values()) {
            if (state.baseRevision == null) continue;
            if (state.editGeneration <= state.savedGeneration || state.recoveryDocument != null) continue;
            NbtCompound recovery = document(state);
            recovery.put("Ledger", MapEditChangeLedger.snapshot(Identifier.of(state.mapId)));
            recovery.putLong("BaseSavedAt", state.savedAt);
            documents.add(Map.entry(recoveryPath(currentStore, state.mapId), recovery));
        }
        if (documents.isEmpty()) return;
        if (executor == null || executor.isShutdown() || executor.isTerminated()) {
            writeFinalDraftsNow(documents);
            return;
        }
        try {
            executor.submit(() -> writeFinalDraftsNow(documents)).get(120, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            SparkDLC.LOGGER.error("Interrupted while writing final editing drafts; writes may have completed partially");
        } catch (java.util.concurrent.TimeoutException timeout) {
            SparkDLC.LOGGER.error("Final editing draft writes did not finish within 120 seconds; the queue tail still owns them");
        } catch (java.util.concurrent.ExecutionException impossible) {
            SparkDLC.LOGGER.error("The final editing-draft writer crashed", impossible);
        }
    }

    private static void writeFinalDraftsNow(List<Map.Entry<Path, NbtCompound>> documents) {
        for (Map.Entry<Path, NbtCompound> document : documents) {
            try {
                writeDraft(document.getKey(), document.getValue());
            } catch (IOException error) {
                SparkDLC.LOGGER.error("Could not persist the final editing draft {}; keeping it in memory only", document.getKey(), error);
            }
        }
    }

    public static void clear(MinecraftServer server) {
        if (owner != server) return;
        MAPS.clear();
        MEMBERSHIPS.clear();
        liveCopies = NO_COPIES;
        owner = null;
        store = null;
        io = null;
        tickCount = 0;
    }

    // =============================================================================================
    // Sessions
    // =============================================================================================

    /** Opens the shared editing copy of the source map for one editor. Server thread only. */
    public static Session open(ServerWorld source, ServerPlayerEntity editor) throws IOException {
        return openInternal(source.getServer(), source.getRegistryKey(), editor);
    }

    /**
     * Logical-id entry point. Editing works from the published template plus the draft overlay
     * exclusively — the source dimension never participates, so it needs not be loaded or even
     * exist for an editing session to open.
     */
    public static Session open(MinecraftServer server, Identifier mapId, ServerPlayerEntity editor) throws IOException {
        return openInternal(server, RegistryKey.of(RegistryKeys.WORLD, mapId), editor);
    }

    private static Session openInternal(MinecraftServer server, RegistryKey<World> logicalKey, ServerPlayerEntity editor) throws IOException {
        requireServerThread(server);
        if (owner != server || store == null || io == null) {
            start(server, new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates")));
        }
        String mapId = logicalKey.getValue().toString();
        Session existing = MEMBERSHIPS.get(editor.getUuid());
        // No maintenance gate here on purpose: editing copies are built from the template and the
        // draft overlay alone — they never read or write the source terrain a retirement works
        // on. The retirement protects itself against the one overlap that matters, an in-flight
        // publication changing the pinned revision, through its own revision re-verification.
        if (existing != null) {
            if (existing.state.mapId.equals(mapId) && existing.state.phase != Phase.CLOSED) {
                // Rejoining the same map cancels any in-flight close-save of this very session:
                // the settling hook must not remove a member who is actively editing again.
                // 重新加入同一张图会取消该会话任何在途的关闭保存：收尾钩子绝不能移除正在编辑的成员。
                existing.closeSaveCancelled = true;
                existing.state.emptySince = -1;
                existing.state.closePending = false;
                return existing;
            }
            close(editor);
        }
        MapState state = MAPS.get(mapId);
        if (state != null && state.phase == Phase.FAILED && state.members.isEmpty()) {
            // A failed load with no remaining members is evicted so the next open retries cleanly.
            MAPS.remove(mapId);
            discardState(state);
            state = null;
        }
        if (state == null) {
            state = new MapState(mapId, logicalKey);
            MAPS.put(mapId, state);
            beginLoad(state);
        }
        if (state.phase == Phase.FAILED) {
            throw new IOException("The editing session of " + mapId + " failed to load: " + state.failure);
        }
        if (state.resetting != null) {
            // Joining mid-reset would edit a world the transaction is about to destroy; the join
            // waits for the outcome instead of silently losing work.
            // 重置中途加入会编辑一个事务即将摧毁的世界；加入等待结果，而不是静默丢失工作。
            throw new IOException("The editing session of " + mapId + " is resetting onto the published template; retry in a moment");
        }
        Session session = new Session(state, editor.getUuid());
        state.members.put(editor.getUuid(), session);
        // Rejoining before the copy is recycled cancels the pending teardown: the world survives.
        state.closePending = false;
        state.emptySince = -1;
        MEMBERSHIPS.put(editor.getUuid(), session);
        return session;
    }

    public static @Nullable Session current(ServerPlayerEntity editor) {
        return MEMBERSHIPS.get(editor.getUuid());
    }

    /**
     * Removes the editor's membership. The shared copy survives until the last member leaves.
     * This is the unconditional path — disconnects and teardowns; the interactive exit uses
     * {@link #closeAfterSave}, which delays the removal until the draft is durable. A force close
     * cancels any close-save of the session still in flight.
     */
    public static void close(ServerPlayerEntity editor) {
        Session session = MEMBERSHIPS.remove(editor.getUuid());
        if (session == null) return;
        MapState state = session.state;
        session.closeSaveCancelled = true;
        state.members.remove(editor.getUuid());
        session.closed = true;
        if (!state.members.isEmpty() || state.phase == Phase.CLOSED) return;
        MinecraftServer server = owner;
        if (server == null || !server.isOnThread()) return;
        // Last member left: fold everything into the draft now, persist it, and let the tick
        // recycle the physical copy once every player has been teleported out.
        if (state.world != null) {
            try {
                flushWorld(state.world.world());
                foldWorldMutations(state);
                captureLiveState(state);
            } catch (IOException | RuntimeException error) {
                SparkDLC.LOGGER.error("Could not fold the editing copy of {} into its draft", state.mapId, error);
            }
        }
        state.closePending = true;
        // While a publication is in flight the rebased write ordering is owned by the publish
        // pipeline; a close-time persist here could overwrite the rebased draft with a stale pin.
        if (state.baseline != null && state.publishing == null) persistDraftAsync(state);
    }

    /**
     * Closes only after any uncommitted work has a durable recovery copy. Explicit {@link #save}
     * owns the saved-draft boundary; this method preserves recoverable work without advancing it.
     * Failures keep the membership and live copy for retry; a rejoin cancels the pending exit.
     * 未提交工作写入独立恢复副本后再退出；正式草稿保存边界由 save 推进。失败保留会话供重试，重入取消退出。
     */
    public static CompletableFuture<Boolean> closeAfterSave(ServerPlayerEntity editor) {
        MinecraftServer server = owner;
        if (server == null) return CompletableFuture.completedFuture(false);
        requireServerThread(server);
        Session session = MEMBERSHIPS.get(editor.getUuid());
        if (session == null) return CompletableFuture.completedFuture(true);
        session.closeSaveCancelled = false;
        CompletableFuture<Boolean> settled = new CompletableFuture<>();
        CloseSaveWork work = new CloseSaveWork(editor.getUuid(), session, settled);
        session.state.pendingCloseSaves.add(work);
        driveCloseSave(server, session, work);
        return settled;
    }

    /**
     * One tick-step of a close-save. The ordering constraints are structural:
     *   * a publication in flight owns the draft's write ordering — the close-save waits for it
     *     rather than writing a stale-pinned document over the rebase;
     *   * the flush/fold/capture failure is a save failure, reported without touching anything;
     *   * only a durable write removes the member.
     * Cancellation (the editor rejoined) is re-checked at every step, and the work drops out of
     * the queue once it completes either way.
     */
    private static void driveCloseSave(MinecraftServer server, Session session, CloseSaveWork work) {
        if (work.settled.isDone()) return;
        MapState state = session.state;
        if (session.closeSaveCancelled || session.closed || MEMBERSHIPS.get(editorId(work)) != session) {
            work.settled.complete(false);
            state.pendingCloseSaves.remove(work);
            return;
        }
        if (state.publishing != null || state.resetting != null) {
            // FinishPublication/finishReset settle on a tick; re-drive then. The editor keeps waiting in
            // the copy — the alternative, overwriting the rebased draft with the pre-publish pin,
            // bricks every later reopen with a stale-pin refusal, and a reset owns the files outright.
            // 发布/重置在途：重基线写入的顺序归其管线所有，下一次 tick 再推进。编辑者在副本中继续等待——
            // 否则用发布前 pin 覆盖重基线草稿会让之后每次重开都因 pin 过期而拒绝加载，而重置完全独占文件。
            server.execute(() -> driveCloseSave(server, session, work));
            return;
        }
        boolean flushFailed = false;
        if (state.world != null) {
            try {
                flushWorld(state.world.world());
                foldWorldMutations(state);
                captureLiveState(state);
            } catch (IOException | RuntimeException error) {
                flushFailed = true;
                SparkDLC.LOGGER.error("Could not fold the editing copy of {} for a closing editor", state.mapId, error);
            }
        }
        if (flushFailed) {
            work.settled.complete(false);
            state.pendingCloseSaves.remove(work);
            return;
        }
        CompletableFuture<Boolean> write = persistDraftAsync(state);
        if (write == null) write = CompletableFuture.completedFuture(true);
        write.whenComplete((success, error) -> server.execute(() -> {
            boolean durable = error == null && Boolean.TRUE.equals(success);
            if (session.closeSaveCancelled || session.closed) {
                work.settled.complete(false);
            } else if (!durable) {
                // The membership and the copy stay; the editor is still editing in every respect.
                // 成员与副本保留；编辑者在任何意义上仍在编辑。
                work.settled.complete(false);
            } else if (MEMBERSHIPS.get(editorId(work)) != session) {
                work.settled.complete(false);
            } else {
                MEMBERSHIPS.remove(editorId(work));
                state.members.remove(editorId(work));
                session.closed = true;
                if (state.members.isEmpty() && state.phase != Phase.CLOSED) {
                    state.closePending = true;
                    state.emptySince = tickCount;
                }
                work.settled.complete(true);
            }
            state.pendingCloseSaves.remove(work);
        }));
    }

    private static UUID editorId(CloseSaveWork work) {
        return work.playerId;
    }

    private record CloseSaveWork(UUID playerId, Session session, CompletableFuture<Boolean> settled) { }

    /**
     * Cancels the close-save of the member's live session, if one is in flight. Called when the
     * editor unambiguously stays — rejoining the same map through the same-map fast path, which
     * never passes {@code openInternal}'s cancellation.
     */
    public static void cancelCloseSave(ServerPlayerEntity editor) {
        Session session = MEMBERSHIPS.get(editor.getUuid());
        if (session != null) session.closeSaveCancelled = true;
    }

    /** The shared copy's full-simulation switch; false for a map without an editing session. */
    public static boolean simulating(Identifier mapId) {
        MapState state = MAPS.get(mapId.toString());
        return state != null && state.simulating;
    }

    /**
     * Toggles the shared copy's ambient profile. Server thread only; mirrored onto the live world
     * when the copy exists, and remembered for one still loading. Returns the effective value.
     */
    public static boolean setSimulating(Identifier mapId, boolean value) {
        MinecraftServer server = owner;
        if (server != null) requireServerThread(server);
        MapState state = requireReadyOrLoading(mapId);
        state.simulating = value;
        if (state.world != null) state.world.setSimulating(value);
        return value;
    }

    /** Whether a publication is currently in flight for the map, for UI state mirroring. */
    public static boolean publishInFlight(Identifier mapId) {
        MapState state = MAPS.get(mapId.toString());
        return state != null && state.publishing != null;
    }


    private static MapState requireReadyOrLoading(Identifier mapId) {
        MapState state = MAPS.get(mapId.toString());
        if (state == null || state.phase == Phase.CLOSED || state.phase == Phase.FAILED) {
            throw new IllegalStateException("Map " + mapId + " has no active editing session");
        }
        return state;
    }

    // =============================================================================================
    // Configuration (CAS, whole-document; subtrees MapVariables and MapConfiguration)
    // =============================================================================================

    /** The merged editing configuration (baseline ∪ draft). Requires an active editing session. */
    public static NbtCompound draftConfig(Identifier mapId) {
        return requireReady(mapId).config.copy();
    }

    public static boolean hasUnsavedChanges(Identifier mapId) {
        MapState state = MAPS.get(mapId.toString());
        return state != null && state.editGeneration > state.savedGeneration;
    }

    /** The CAS revision of the editing configuration; 0 when the map has no editing session. */
    public static long configRevision(Identifier mapId) {
        MapState state = MAPS.get(mapId.toString());
        return state == null || state.phase != Phase.READY ? 0 : state.configRevision;
    }

    /** The active session's immutable baseline was decoded on its IO worker at load time. */
        public static NbtCompound publishedConfig(Identifier mapId) throws IOException {
            MapState active = MAPS.get(mapId.toString());
            if (active != null && active.phase == Phase.READY) return active.publishedConfig.copy();
            SlimeTemplateStore currentStore = store;
            if (currentStore == null) throw new IOException("Map editing is not running");
            try (SlimeTemplateStore.Archive archive = currentStore.open(mapId.toString())) {
                return configOf(SlimeNbt.decode(archive.read(METADATA_ENTRY)));
            }
        }

    /** Explicit shared commit. Only this path advances the saved draft and the personal undo boundary. */
    public static CompletableFuture<Boolean> save(Identifier mapId, ServerPlayerEntity actor) {
        requireServerThread(owner);
        MapState state = requireReady(mapId);
        if (state.saving != null && !state.saving.isDone())
            return state.saving.thenCompose(success -> Boolean.TRUE.equals(success)
                    ? save(mapId, actor) : CompletableFuture.completedFuture(false));
        if (state.publishing != null || state.resetting != null) return CompletableFuture.completedFuture(false);
        if (state.rollbackUnresolved) {
            // A save would overwrite the draft file the unfinished rollback still needs to
            // restore, and delete the recovery file the replay is supposed to bring back.
            // 保存会覆盖未完成回滚仍需恢复的草稿文件，并删除重放本应带回的恢复文件。
            state.saveError = "An unfinished reset rollback still owns the draft files of " + mapId
                    + "; resolve it (release the copy and reopen) before saving";
            return CompletableFuture.completedFuture(false);
        }
        state.saveError = null;
        try {
            flushWorld(state.world.world());
            foldWorldMutations(state);
            captureLiveState(state);
        } catch (IOException | RuntimeException failure) {
            state.saveError = String.valueOf(failure.getMessage());
            return CompletableFuture.failedFuture(failure);
        }
        long generation = state.editGeneration;
        long checkpoint = MapEditChangeLedger.checkpoint();
        NbtCompound document = document(state);
        long savedAt = Math.max(System.currentTimeMillis(), state.savedAt + 1);
        document.putLong("SavedAt", savedAt);
        document.putString("SavedBy", actor.getGameProfile().getName());
        state.saveError = null;
        state.saving = new CompletableFuture<>();
        CompletableFuture<Boolean> result = state.saving;
        Path file = draftPath(store, state.mapId);
        CompletableFuture.runAsync(() -> {
            try {
                writeDraft(file, document);
                try { Files.deleteIfExists(recoveryPath(store, state.mapId)); }
                catch (IOException cleanup) { SparkDLC.LOGGER.warn("Saved draft of {} retained an obsolete recovery file", mapId, cleanup); }
                owner.execute(() -> {
                    state.savedDocument = new NbtCompound();
                    state.savedDocument.putLong("SavedAt", savedAt);
                    state.savedDocument.putString("SavedBy", document.getString("SavedBy"));
                    state.savedGeneration = generation;
                    state.persistedGeneration = Math.max(state.persistedGeneration, generation);
                    state.savedAt = savedAt;
                    state.savedBy = document.getString("SavedBy");
                    state.recoveryDocument = null;
                    MapEditChangeLedger.committed(mapId, checkpoint);
                    result.complete(true);
                });
            } catch (IOException | RuntimeException failure) {
                owner.execute(() -> {
                    state.saveError = String.valueOf(failure.getMessage());
                    result.completeExceptionally(failure);
                });
            }
        }, io);
        return result;
    }

    private static NbtCompound document(MapState state) {
        return draftNbt(state.mapId, state.baseRevision, state.configRevision,
                state.config, state.propertiesOverride, deepCopyMutations(state.mutations));
    }

    public static NbtCompound catalogInfo(Identifier mapId) {
        NbtCompound info = new NbtCompound();
        MapState state = MAPS.get(mapId.toString());
        if (store != null) {
            info.putBoolean("hasDraft", Files.isRegularFile(draftPath(store, mapId.toString()))
                    || state != null && state.editGeneration > state.savedGeneration);
            info.putBoolean("recovery", Files.isRegularFile(recoveryPath(store, mapId.toString()))
                    || state != null && state.recoveryDocument != null);
        }
        if (state != null) { info.putLong("savedAt", state.savedAt); info.putString("savedBy", state.savedBy); }
        return info;
    }

    public static NbtCompound workspace(Identifier mapId, UUID editor) {
        MapState state = requireReady(mapId);
        NbtCompound info = new NbtCompound();
        var counts = MapEditChangeLedger.counts(mapId, editor);
        info.putInt("mine", counts.mine()); info.putInt("others", counts.others());
        info.putBoolean("unsaved", state.editGeneration > state.savedGeneration);
        // "Does the workspace carry anything beyond the pristine published template", judged by
        // content rather than file presence: any chunk/asset mutation, a configuration that diverged
        // from the published document, or an undecided recovery offer. An explicit save of unedited
        // content writes a baseline-equivalent draft — and must not masquerade as changes.
        // 按内容而非文件存在判断工作区是否携带超出纯净已发布模板的内容：任何区块/资产改动、偏离
        // 已发布文档的配置、或未决恢复。未编辑内容的显式保存写入与基线等价的草稿——绝不能伪装成改动。
        boolean configDiverged = !state.config.equals(state.publishedConfig);
        info.putBoolean("hasDraftChanges", !state.mutations.isEmpty() || configDiverged || state.recoveryDocument != null);
        info.putBoolean("saving", state.saving != null && !state.saving.isDone());
        info.putBoolean("recovery", state.recoveryDocument != null);
        info.putBoolean("resetting", state.resetting != null);
        info.putBoolean("rollbackUnresolved", state.rollbackUnresolved);
        if (state.resetError != null) info.putString("resetError", state.resetError);
        info.putLong("savedAt", state.savedAt); info.putString("savedBy", state.savedBy);
        if (state.stats != null) info.put("stats", state.stats.copy());
        info.putBoolean("statsStale", state.stats != null && state.statsGeneration != state.editGeneration);
        info.putBoolean("statsLoading", state.scanning != null && !state.scanning.isDone());
        if (state.statsError != null) info.putString("statsError", state.statsError);
        if (state.saveError != null) info.putString("saveError", state.saveError);
        return info;
    }

    public static CompletableFuture<NbtCompound> statistics(Identifier mapId) {
        MapState state = requireReady(mapId);
        if (state.scanning != null && !state.scanning.isDone()) return state.scanning;
        if (state.stats != null && state.statsGeneration == state.editGeneration)
            return CompletableFuture.completedFuture(state.stats.copy());
        try {
            flushWorld(state.world.world());
            foldWorldMutations(state);
        } catch (IOException | RuntimeException failure) {
            state.statsError = statisticsFailure(failure);
            return CompletableFuture.failedFuture(failure);
        }
        long generation = state.editGeneration;
        Map<String, Optional<byte[]>> mutations = deepCopyMutations(state.mutations);
        SlimeTemplateStore currentStore = store;
        MinecraftServer server = owner;
        NativeSlimeWorld scannedWorld = state.world;
        state.statsError = null;
        // Consumers observe completion only after the owner thread has installed the result or the error.
        // 只有所属线程落定结果或错误后，调用方才能观察到完成，避免先广播空结果而后写缓存。
        CompletableFuture<NbtCompound> settled = new CompletableFuture<>();
        state.scanning = settled;
        try {
            CompletableFuture.supplyAsync(() -> {
                try (var baseline = currentStore.open(state.mapId)) {
                    return MapEditStats.scan(new OverlayArchive(baseline, mutations, true), generation);
                } catch (IOException failure) {
                    throw new CompletionException(failure);
                }
            }, io).whenComplete((stats, failure) -> {
                try {
                    server.execute(() -> {
                        if (MAPS.get(mapId.toString()) != state || state.world != scannedWorld) {
                            settled.completeExceptionally(new IllegalStateException("Editing workspace changed during statistics scan"));
                            return;
                        }
                        if (failure == null) {
                            state.stats = stats;
                            state.statsGeneration = generation;
                            settled.complete(stats.copy());
                        } else {
                            state.statsError = statisticsFailure(failure);
                            settled.completeExceptionally(failure);
                        }
                    });
                } catch (RuntimeException unavailable) {
                    settled.completeExceptionally(unavailable);
                }
            });
        } catch (RuntimeException rejected) {
            state.statsError = statisticsFailure(rejected);
            settled.completeExceptionally(rejected);
        }
        return settled;
    }

    private static String statisticsFailure(Throwable failure) {
        while ((failure instanceof CompletionException || failure instanceof java.util.concurrent.ExecutionException)
                && failure.getCause() != null) failure = failure.getCause();
        String message = failure.getMessage();
        return message == null || message.isBlank() ? failure.getClass().getSimpleName() : message;
    }

    public static CompletableFuture<Void> resolveRecoveryAsync(Identifier mapId, boolean recover) {
        if (recover) {
            try { resolveRecovery(mapId, true); return CompletableFuture.completedFuture(null); }
            catch (IOException | RuntimeException failure) { return CompletableFuture.failedFuture(failure); }
        }
        MapState state = requireReady(mapId);
        if (state.recoveryDocument == null) return CompletableFuture.completedFuture(null);
        if (state.publishing != null || state.resetting != null || state.saving != null && !state.saving.isDone())
            return CompletableFuture.failedFuture(new IllegalStateException("Workspace save is busy"));
        CompletableFuture<Void> settled = new CompletableFuture<>();
        Path path = recoveryPath(store, state.mapId);
        CompletableFuture.runAsync(() -> {
            try { Files.deleteIfExists(path); }
            catch (IOException failure) { throw new CompletionException(failure); }
        }, io).whenComplete((ignored, failure) -> owner.execute(() -> {
            if (failure == null) { state.recoveryDocument = null; settled.complete(null); }
            else settled.completeExceptionally(failure);
        }));
        return settled;
    }

    /** Recovery is offered separately and never silently overlays the saved draft. */
    public static void resolveRecovery(Identifier mapId, boolean recover) throws IOException {
        MapState state = requireReady(mapId);
        if (state.recoveryDocument == null) return;
        if (state.editGeneration > state.savedGeneration || state.publishing != null || state.resetting != null
                || state.saving != null && !state.saving.isDone())
            throw new IllegalStateException("Save or discard current edits before restoring a recovery snapshot");
        if (!recover) {
            CompletableFuture.runAsync(() -> {
                try { Files.deleteIfExists(recoveryPath(store, state.mapId)); }
                catch (IOException failure) { throw new CompletionException(failure); }
            }, io).join();
            state.recoveryDocument = null;
            return;
        }
        DraftFile recovery = parseDraft(state.recoveryDocument, state.mapId);
        var previous = state.world;
        var oldMutations = state.mutations;
        var oldConfig = state.config;
        var oldProperties = state.propertiesOverride;
        long oldRevision = state.configRevision;
        var players = new ArrayList<>(previous.world().getPlayers());
        state.mutations = deepCopyMutations(recovery.mutations());
        state.config = recovery.config().copy(); state.propertiesOverride = recovery.properties();
        state.configRevision = Math.max(state.configRevision, recovery.configRevision()) + 1;
        try { createEditingWorld(state, owner); }
        catch (IOException | RuntimeException failure) {
            state.world = previous; state.mutations = oldMutations; state.config = oldConfig;
            state.propertiesOverride = oldProperties; state.configRevision = oldRevision;
            refreshLiveCopies();
            throw failure;
        }
        for (var player : players) player.teleport(state.world.world(), player.getX(), player.getY(), player.getZ(),
                player.getYaw(), player.getPitch());
        previous.close();
        MapEditChangeLedger.restore(mapId, state.recoveryDocument.getCompound("Ledger"));
        state.recoveryDocument = null;
        state.editGeneration++;
    }

    /**
     * Whole-document compare-and-set of the editing configuration. Only the {@code MapVariables}
     * and {@code MapConfiguration} subtrees are consumed; the write applies atomically to the draft
     * and to the live world component of the shared copy. Returns false without changing anything
     * when {@code expectedRevision} is stale — callers re-read {@link #draftConfig} and merge.
     *
     * @throws IllegalStateException when a publication is in flight: the draft document is frozen
     *         for rebase bookkeeping, so configuration writes must wait for the next tick
     */
    public static boolean writeConfig(Identifier mapId, NbtCompound config, long expectedRevision) {
        MinecraftServer server = owner;
        if (server != null) requireServerThread(server);
        MapState state = requireReady(mapId);
        if (state.publishing != null || state.resetting != null) {
            throw new IllegalStateException("A publication or reset is in flight for " + mapId + "; retry after it completes");
        }
        if (state.configRevision != expectedRevision) return false;
        NbtCompound next = state.config.copy();
        if (config.contains("MapVariables", NbtElement.COMPOUND_TYPE)) {
            next.put("MapVariables", config.getCompound("MapVariables").copy());
        }
        if (config.contains("MapConfiguration", NbtElement.COMPOUND_TYPE)) {
            next.put("MapConfiguration", config.getCompound("MapConfiguration").copy());
        }
        if (state.config.equals(next)) return true;
        state.config = next;
        state.configRevision++;
        state.dirty = true;
        state.editGeneration++;
        if (state.world != null) {
            ServerWorld world = state.world.world();
            MapVariablesWorldComponent.KEY.get(world).readFromNbt(next.getCompound("MapVariables"), world.getRegistryManager());
        }
        return true;
    }

    // =============================================================================================
    // Publication
    // =============================================================================================

    public record PublishResult(String revision, int entries, long configRevision) { }

    /**
     * Publishes the merged draft as the map's new template. Server thread only; the heavy merge,
     * container write, verification and atomic replace run on the IO executor, and the returned
     * future completes on a server tick. A failed publish never damages the live template, and the
     * draft keeps every edit. At most one publication per map may be in flight.
     */
    public static CompletableFuture<PublishResult> publish(Identifier mapId, ServerPlayerEntity actor) {
        MinecraftServer server = owner;
        if (server == null) return CompletableFuture.failedFuture(new IOException("Slime map editing is not running"));
        requireServerThread(server);
        MapState state;
        try {
            state = requireReady(mapId);
        } catch (RuntimeException error) {
            return CompletableFuture.failedFuture(error);
        }
        if (state.world == null) {
            return CompletableFuture.failedFuture(new IOException("The editing copy of " + mapId + " is not ready"));
        }
        if (state.publishing != null) {
            return CompletableFuture.failedFuture(new IOException("A publication is already in flight for " + mapId));
        }
        if (state.resetting != null) {
            return CompletableFuture.failedFuture(new IOException("A reset is in flight for " + mapId));
        }
        if (state.rollbackUnresolved) {
            // Publishing rebases the draft onto the new revision while the unfinished rollback
            // still needs the old files exactly where they were — the pin mismatch alone would
            // brick the replay.
            // 发布把草稿重基线到新修订号，而未完成回滚仍需旧文件精确位于原处——仅 pin 不匹配
            // 就会毁掉重放。
            return CompletableFuture.failedFuture(new IOException("An unfinished reset rollback still owns the draft files of "
                    + mapId + "; resolve it (release the copy and reopen) before publishing"));
        }
        CompletableFuture<PublishResult> result = new CompletableFuture<>();
        try {
            // One uninterrupted server-thread stretch: flush, freeze the mutation snapshot and
            // capture live metadata. Nothing can interleave, so the snapshot is consistent.
            flushWorld(state.world.world());
            foldWorldMutations(state);
            captureLiveState(state);
            Publishing work = new Publishing(result, snapshotForPublication(state));
            state.publishing = work;
            ExecutorService executor = io;
            if (executor == null) throw new IOException("Slime map editing is not running");
            CompletableFuture.runAsync(() -> writePublication(work), executor);
        } catch (IOException | RuntimeException error) {
            result.completeExceptionally(error);
            state.publishing = null;
        }
        return result;
    }

    /** Immutable consistent snapshot of everything one publication needs; built on the server thread. */
    private record PublicationSnapshot(String mapId, String baseRevision,
            Map<String, Optional<byte[]>> mutations, NbtCompound metadata, NbtCompound config,
            long configRevision, NbtCompound properties, SlimeTemplateStore.Archive baseline,
            long editGeneration, long journalCheckpoint) { }

    private static PublicationSnapshot snapshotForPublication(MapState state) throws IOException {
        SlimeTemplateStore.Archive baseline = state.baseline;
        if (baseline == null || state.baseRevision == null) throw new IOException("editing baseline is not loaded");
        // The metadata is rebuilt from the just-captured live state so properties, components and
        // the configuration travel together; AssetPaths is derived during the merge itself.
        NbtCompound metadata = SlimeNbt.decode(baseline.read(METADATA_ENTRY));
        metadata.put("Properties", state.propertiesOverride.copy());
        metadata.put("MapVariables", state.config.getCompound("MapVariables").copy());
        if (state.config.contains("MapConfiguration", NbtElement.COMPOUND_TYPE)) {
            metadata.put("MapConfiguration", state.config.getCompound("MapConfiguration").copy());
        }
        if (state.world != null) {
            ServerWorld live = state.world.world();
            NbtCompound enhancements = new NbtCompound();
            MapEnhancementsWorldComponent.KEY.get(live).writeToNbt(enhancements, live.getRegistryManager());
            metadata.put("MapEnhancements", enhancements);
            NbtCompound gameSettings = new NbtCompound();
            GameWorldComponent.KEY.get(live).writeToNbt(gameSettings, live.getRegistryManager());
            metadata.put("GameSettings", gameSettings);
        }
        return new PublicationSnapshot(state.mapId, state.baseRevision, deepCopyMutations(state.mutations),
                metadata, state.config.copy(), state.configRevision, state.propertiesOverride.copy(), baseline,
                state.editGeneration, MapEditChangeLedger.checkpoint());
    }

    /** IO thread: merge baseline ∪ mutations, stream the container, verify, atomically publish, rebase the draft. */
    private static void writePublication(Publishing work) {
        PublicationSnapshot snapshot = work.snapshot;
        SlimeTemplateStore currentStore = store;
        if (currentStore == null) {
            work.fail(new IOException("Slime map editing is not running"));
            return;
        }
        int written = 0;
        SlimeTemplateStore.Writer writer = null;
        SlimeTemplateStore.Published published = null;
        try {
            TreeSet<String> union = new TreeSet<>(snapshot.baseline.entries());
            for (var entry : snapshot.mutations().entrySet()) {
                if (entry.getValue().isPresent()) union.add(entry.getKey());
                else union.remove(entry.getKey());
            }
            union.add(METADATA_ENTRY);
            NbtCompound metadata = snapshot.metadata().copy();
            metadata.put("AssetPaths", assetPathsNbt(union));
            writer = currentStore.begin(snapshot.mapId());
            for (String entry : union) {
                byte[] bytes;
                if (entry.equals(METADATA_ENTRY)) {
                    bytes = SlimeNbt.encode(metadata);
                } else {
                    Optional<byte[]> mutated = snapshot.mutations().get(entry);
                    bytes = mutated != null ? mutated.get() : snapshot.baseline.read(entry);
                }
                if (bytes == null) continue;
                writer.put(entry, bytes);
                written++;
            }
            published = writer.publish();
        } catch (IOException | RuntimeException error) {
            work.fail(error);
            return;
        } finally {
            if (writer != null) {
                try { writer.close(); } catch (IOException ignored) { }
            }
        }
        // The template is live. Rebase the draft onto the new revision immediately — before the
        // caller ever hears success — carrying the just-published mutations: applying cumulative
        // mutations onto the new baseline is a content-correct no-op, so even a crash before the
        // in-memory rebase lands leaves a fully recoverable, correctly pinned draft.
        try {
            NbtCompound rebased = draftNbt(snapshot.mapId(), published.revision(), snapshot.configRevision(),
                    snapshot.config(), snapshot.properties(), snapshot.mutations());
            writeDraft(draftPath(currentStore, snapshot.mapId()), rebased);
        } catch (IOException error) {
            SparkDLC.LOGGER.error("Template {} published as {} but the draft rebase write failed; "
                    + "the in-memory rebase persist retries it", snapshot.mapId(), published.revision(), error);
        }
        work.succeed(new PublishResult(published.revision(), written, snapshot.configRevision()));
    }

    /** Server thread: hand publication outcomes back to callers and rebase in-memory state. */
    private static void finishPublication(MapState state) {
        Publishing work = state.publishing;
        if (work == null || !work.completed) return;
        state.publishing = null;
        if (work.error != null) {
            // The template never changed, so the old pin stays valid: persist the full draft now —
            // a close during the publication suppressed its own persist for write ordering.
            if (state.baseline != null) persistDraftAsync(state);
            work.callerFuture.completeExceptionally(work.error);
            return;
        }
        // Rebase in memory: the baseline must move to the new revision, otherwise a second
        // publication would merge the OLD baseline and roll back every published edit the world
        // layers happen not to carry. The world layers stay valid across the swap because the copy
        // always read the overlay, never the raw baseline; entries the layers do not cover are
        // identical in both revisions by construction.
        SlimeTemplateStore currentStore = store;
        SlimeTemplateStore.Archive replacement = null;
        if (currentStore != null) {
            Optional<SlimeTemplateStore.Archive> acquired = currentStore.acquireLoaded(state.mapId, work.result.revision());
            if (acquired.isPresent()) {
                replacement = acquired.get();
            } else {
                SparkDLC.LOGGER.warn("The published baseline of {} was already evicted; keeping the previous one pinned", state.mapId);
            }
        }
        if (replacement != null) {
            SlimeTemplateStore.Archive obsolete = state.baseline;
            if (state.worldOverlay != null) state.worldOverlay.rebase(replacement);
            state.baseline = replacement;
            if (obsolete != null) {
                try { obsolete.close(); }
                catch (IOException error) { SparkDLC.LOGGER.warn("Could not close the superseded editing baseline of {}", state.mapId, error); }
            }
        }
        state.baseRevision = work.result.revision();
        state.publishedConfig = work.snapshot.config().copy();
        state.savedGeneration = work.snapshot.editGeneration();
        state.persistedGeneration = Math.max(state.persistedGeneration, state.savedGeneration);
        state.savedDocument = new NbtCompound();
        MapEditChangeLedger.committed(Identifier.of(state.mapId), work.snapshot.journalCheckpoint());
        state.mutations.clear();
        state.dirty = state.editGeneration > state.savedGeneration;
        if (state.world != null) {
            try {
                foldWorldMutations(state);
                persistDraftAsync(state);
            } catch (RuntimeException error) {
                SparkDLC.LOGGER.warn("Could not persist the rebased draft of {}", state.mapId, error);
            }
        }
        Identifier publishedId = Identifier.tryParse(state.mapId);
        if (publishedId != null) {
            try {
                SlimeMaps.templatePublished(publishedId);
            } catch (RuntimeException error) {
                SparkDLC.LOGGER.warn("Baseline invalidation after publishing {} failed", state.mapId, error);
            }
        }
        work.callerFuture.complete(work.result);
    }

    private static final class Publishing {
        final PublicationSnapshot snapshot;
        final CompletableFuture<PublishResult> callerFuture;
        volatile boolean completed;
        volatile @Nullable PublishResult result;
        volatile @Nullable Throwable error;

        Publishing(CompletableFuture<PublishResult> callerFuture, PublicationSnapshot snapshot) {
            this.snapshot = snapshot;
            this.callerFuture = callerFuture;
        }

        void succeed(PublishResult value) {
            result = value;
            completed = true;
        }

        void fail(Throwable cause) {
            error = cause;
            completed = true;
        }
    }

    // =============================================================================================
    // Published reset: transactionally throw the draft away and rebuild on the live template
    // =============================================================================================

    /** Backup suffixes of the reset transaction; a crash mid-reset is salvaged from them at the next load. */
    static final String RESET_DRAFT_SUFFIX = ".sresetdraft";
    static final String RESET_RECOVERY_SUFFIX = ".sresetrecovery";
    /**
     * Written before the rollback runs and deleted only once every file reached its target: while
     * it exists, the reset did NOT happen no matter what the live draft says, and the load-time
     * salvage retries the restore instead of treating the commit record as fact.
     * 回滚运行前写入、且只有当所有文件到达目标后才删除：它存在期间无论活动草稿如何声称重置都
     * 未发生，加载时打捞重试恢复而不是把提交记录当作事实。
     */
    static final String ROLLBACK_MARKER_SUFFIX = ".srollback";

    static Path resetBackupPath(SlimeTemplateStore currentStore, String mapId, String suffix) {
        return draftPath(currentStore, mapId).resolveSibling(escapeFileName(mapId) + suffix);
    }

    /**
     * Transactionally resets the editing session of {@code mapId} onto the published template:
     * the saved draft and the recovery file are moved aside as backups first, then deleted, and
     * the shared copy is rebuilt from the freshly pinned published baseline. Any failure — an
     * unreadable template, a backup move that cannot complete, a world that will not rebuild —
     * restores both files byte-for-byte and keeps the pre-reset session untouched, so the caller
     * either loses every edit or loses nothing.
     * 把 {@code mapId} 的编辑会话事务式重置到已发布模板：保存草稿与恢复文件先移作备份再删除，
     * 共享副本用刚钉住的已发布基线重建。任何失败——模板不可读、备份移动无法完成、世界重建失败——
     * 都逐字节恢复两份文件并保持重置前会话原样，因此调用方要么失去全部编辑，要么什么也不失去。
     *
     * <p>Eligibility, all evaluated on the server thread: the session is READY, exactly one member
     * — {@code editor} — belongs to it, and no publication, recovery decision or earlier reset is
     * in flight; an unfinished recovery-draft write is awaited inside the transaction. Multi-editor
     * sessions are refused because the reset would silently destroy other people's work.
     * 资格（全部在服务端线程判定）：会话 READY，恰有一名成员——{@code editor}——在内，且无发布、
     * 恢复处理或在先重置在途；未完成的恢复草稿写入在事务内部等待。多人会话被拒绝，因为重置会
     * 悄悄毁掉他人的工作。
     *
     * <p>The future completes {@code null} on success on a server tick, after the editor has been
     * teleported into the rebuilt copy with position and rotation preserved; it completes
     * exceptionally with the failure otherwise. While the transaction runs, {@code resetting} is
     * true in {@link #workspace} and {@code resetError} carries the failure after one.
     * future 成功时在服务端 tick 上以 {@code null} 完成，此前编辑者已按原位置与朝向传送进重建副本；
     * 失败时以该失败异常完成。事务进行期间 {@link #workspace} 中 {@code resetting} 为 true，
     * 失败后 {@code resetError} 携带该失败。
     */
    /**
     * Gate refusal of a reset: the failure is written into the workspace mirror so the client
     * hears it on the next state push instead of timing out, and the future fails the same way.
     * 重置的资格拒绝：失败写入工作区镜像，客户端在下一次状态推送即得知而不必超时等待，future 以同样方式失败。
     */
    private static CompletableFuture<Void> failReset(MapState state, Throwable failure) {
        state.resetError = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
        return CompletableFuture.failedFuture(failure);
    }

    public static CompletableFuture<Void> resetPublishedAsync(Identifier mapId, UUID editor) {
        MinecraftServer server = owner;
        if (server == null || io == null || store == null) {
            return CompletableFuture.failedFuture(new IOException("Slime map editing is not running"));
        }
        requireServerThread(server);
        MapState state;
        try {
            state = requireReady(mapId);
        } catch (RuntimeException failure) {
            return CompletableFuture.failedFuture(failure);
        }
        state.resetError = null;
        if (state.world == null) {
            return failReset(state, new IOException("The editing copy of " + mapId + " is not ready"));
        }
        if (state.resetting != null) {
            return failReset(state, new IllegalStateException("A reset of " + mapId + " is already in flight"));
        }
        if (state.rollbackUnresolved) {
            // A new reset would overwrite the very backups the unfinished rollback needs to
            // replay: its files are transaction-owned until the restore lands.
            // 新的重置会覆盖未完成回滚需要重放的备份本身：恢复落盘之前其文件由事务所有。
            return failReset(state, new IllegalStateException("An unfinished reset rollback still owns the draft files of "
                    + mapId + "; resolve it (release the copy and reopen) before resetting again"));
        }
        if (state.publishing != null) {
            return failReset(state, new IllegalStateException("A publication is in flight for " + mapId));
        }
        if (state.saving != null && !state.saving.isDone()) {
            return failReset(state, new IllegalStateException("A workspace save is in flight for " + mapId));
        }
        if (state.members.size() != 1 || !state.members.containsKey(editor)) {
            return failReset(state, new IllegalStateException(
                    "Resetting to the published template requires a single-editor session; "
                            + state.members.size() + " editors share " + mapId));
        }
        if (state.persisting != null && !state.persisting.isDone()
                || state.pendingRecovery != null && !state.pendingRecovery.isDone()) {
            // A recovery write chained behind the in-flight one would enqueue *behind* the reset's
            // IO task and recreate the files the transaction moved aside. The reset re-offers itself
            // one tick later instead — by then the chain has settled and FIFO order protects it.
            // 链在在途写入之后的恢复写入会排在重置 IO 任务*之后*入队，重建事务已移走的文件。重置改为
            // 下一 tick 重新自我提供——届时链已结算，FIFO 顺序能保护它。
            CompletableFuture<Void> deferred = new CompletableFuture<>();
            server.execute(() -> resetPublishedAsync(mapId, editor).whenComplete((ignored, failure) -> {
                if (failure == null) deferred.complete(null);
                else deferred.completeExceptionally(failure);
            }));
            return deferred;
        }
        // Freeze the newest in-memory work before the files move: a rollback must restore the
        // pre-reset state exactly, including edits no autosave had reached yet.
        // 文件移动前冻结最新内存工作：回滚必须精确恢复重置前状态，包括自动保存尚未触及的编辑。
        try {
            flushWorld(state.world.world());
            foldWorldMutations(state);
            captureLiveState(state);
        } catch (IOException | RuntimeException failure) {
            return failReset(state, failure);
        }
        NbtCompound frozenUnsaved = null;
        if (state.editGeneration > state.savedGeneration) {
            frozenUnsaved = document(state);
            frozenUnsaved.put("Ledger", MapEditChangeLedger.snapshot(mapId));
            frozenUnsaved.putLong("BaseSavedAt", state.savedAt);
        }
        state.resetError = null;
        ResetWork work = new ResetWork(state, editor, frozenUnsaved);
        state.resetting = work;
        NbtCompound frozen = frozenUnsaved;
        CompletableFuture.runAsync(() -> runResetIo(work, frozen), io);
        return work.callerFuture;
    }

    /** Whether a reset transaction is currently in flight, for protocol and service mirrors. */
    public static boolean resetInFlight(Identifier mapId) {
        MapState state = MAPS.get(mapId.toString());
        return state != null && state.resetting != null;
    }

    /**
     * IO thread: pin and validate the published template, move the draft files aside, delete them.
     * Every outcome routes through {@link ResetWork#succeed}/{@link ResetWork#fail}; the server
     * thread settles world state in {@link #finishReset}.
     */
    private static void runResetIo(ResetWork work, @Nullable NbtCompound frozenUnsaved) {
        MapState state = work.state;
        SlimeTemplateStore currentStore = store;
        if (currentStore == null) {
            work.fail(new IOException("Slime map editing is not running"));
            return;
        }
        Path draft = draftPath(currentStore, state.mapId);
        Path recovery = recoveryPath(currentStore, state.mapId);
        Path draftBackup = resetBackupPath(currentStore, state.mapId, RESET_DRAFT_SUFFIX);
        Path recoveryBackup = resetBackupPath(currentStore, state.mapId, RESET_RECOVERY_SUFFIX);
        try {
            // A queued recovery write of this map is ahead of us in the same FIFO executor, so it
            // has already landed; nothing else may write the files while the reset owns them.
            // 此图排队的恢复写入在同一 FIFO 执行器中位于我们之前，因此已经落盘；重置独占文件期间
            // 没有其他写入。
            Optional<SlimeTemplateStore.Published> published = currentStore.published(state.mapId);
            if (published.isEmpty()) {
                throw new IOException("Map " + state.mapId + " has no published template to reset onto");
            }
            SlimeTemplateStore.Archive pinned = currentStore.open(state.mapId);
            work.pinned = pinned;
            // Validation beyond what open() already guarantees: the metadata must decode and carry
            // this map's identity. Chunk payloads stay lazily verified — the rebuild reads them.
            // open() 已保证之外的验证：元数据必须可解码且携带此图身份。区块负载保持惰性校验——重建时会读取。
            NbtCompound metadata = SlimeNbt.decode(pinned.read(METADATA_ENTRY));
            if (!state.mapId.equals(metadata.getString("MapId"))) {
                throw new IOException("The published template carries the identity of "
                        + metadata.getString("MapId") + ", not " + state.mapId);
            }
            // One source of truth for the revision: the pinned archive itself, cross-checked
            // against the published listing instead of trusting two independent reads.
            // 修订号的唯一事实来源是钉住的归档本身，与已发布清单复核，而非信任两次独立读取。
            work.pinnedRevision = pinned.revision();
            if (!published.get().revision().equals(work.pinnedRevision)) {
                throw new IOException("The published listing of " + state.mapId + " names revision "
                        + published.get().revision() + " but the pinned archive carries " + work.pinnedRevision);
            }
            work.publishedConfig = configOf(metadata);
            // The commit record revision crosses restarts: the pristine draft carries the same
            // config revision the in-memory state adopts, so a reopen after a crash never goes
            // backwards on the strictly increasing revision the client pairs with the reset.
            // 提交记录的修订号跨重启：纯净草稿携带与内存状态相同的配置修订号，因此崩溃后重开
            // 绝不会在客户端与重置配对的严格递增修订号上倒退。
            work.committedConfigRevision = state.configRevision + 1;
            if (frozenUnsaved != null) {
                // An undecided recovery offer occupies the recovery file, and overwriting it would
                // destroy the very thing a rollback must restore. The offer is embedded into the
                // frozen document before it travels, so the backup carries both the newest edits
                // and the older offer, and the rollback re-separates them.
                // 未决恢复要约占据恢复文件，覆盖它会毁掉回滚必须恢复的东西。要约在冻结文档启程前
                // 嵌入其中，因此备份同时携带最新编辑与更旧的要约，回滚再把它们分开。
                if (Files.isRegularFile(recovery)) {
                    try (InputStream input = Files.newInputStream(recovery)) {
                        frozenUnsaved.put("OfferedRecovery",
                                NbtIo.readCompressed(input, NbtSizeTracker.ofUnlimitedBytes()));
                    }
                }
                writeDraft(recovery, frozenUnsaved);
            }
            work.backupsMoved = true;
            moveAside(draft, draftBackup);
            moveAside(recovery, recoveryBackup);
            Files.deleteIfExists(draft);
            Files.deleteIfExists(recovery);
            // The commit point of the whole transaction: the pristine baseline draft pinned to the
            // published revision. Before this write a crash salves the pre-reset state back; after
            // it the reset is fact, and leftover backups are obsolete by draft presence.
            // 整个事务的提交点：钉在已发布修订号上的纯净基线草稿。此次写入之前的崩溃把重置前状态
            // 打捞回来；之后重置即成事实，遗留备份按草稿存在而作废。
            NbtCompound commitRecord = draftNbt(state.mapId, work.pinnedRevision,
                    work.committedConfigRevision, work.publishedConfig, null, Map.of());
            writeDraft(draft, commitRecord);
            work.commitWritten = true;
            work.succeed();
        } catch (IOException | RuntimeException failure) {
            // Only failures after the backup moves started own a file rollback: a validation or
            // freeze-write failure never touched the live files, and restoring there would delete
            // the perfectly good draft — the no-draft-backup branch reads its absence as a commit
            // record to remove.
            // 只有备份移动开始之后的失败才拥有文件回滚：验证或冻结写入失败从未触碰活动文件，
            // 此时回滚会删除完好的草稿——无草稿备份分支会把它的缺失读作待删除的提交记录。
            if (work.backupsMoved) {
                // An incomplete restore keeps its backups and marker for the next load; the
                // caller must hear the failure loudly rather than a rollback that did not happen.
                // 不完整的恢复为下次加载保留备份与标记；调用方必须大声听到失败，而非未发生的回滚。
                if (!restoreResetWithMarker(draftBackup, draft, recoveryBackup, recovery, work.commitWritten)) {
                    work.rollbackFailed = true;
                }
            }
            if (work.pinned != null) {
                try { work.pinned.close(); } catch (IOException close) { failure.addSuppressed(close); }
                work.pinned = null;
            }
            work.fail(failure);
        }
    }

    /** Renames {@code from} onto {@code to} atomically when it exists; the backup replaces any stale predecessor. */
    private static void moveAside(Path from, Path to) throws IOException {
        if (!Files.isRegularFile(from)) return;
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Byte-exact rollback of the file half of the transaction, on the IO thread. The live files go
     * first — a half-written commit record must never survive as a false commit marker — then the
     * backups move back. A recovery backup that carries an embedded offer is split: the newest
     * edits were memory-resident and the rollback keeps them there, so the recovery file must
     * become the original offer again. Anything that cannot return stays on disk and is logged —
     * the next load salvages it — rather than being silently dropped.
     * 事务文件一半的逐字节回滚，在 IO 线程。先处理活动文件——写了一半的提交记录绝不能作为虚假
     * 提交标记存活——然后备份移回。携带嵌入要约的恢复备份被拆分：最新编辑常驻内存而回滚将其
     * 保留在那里，因此恢复文件必须重新变成原始要约。无法归位的留在磁盘并记录日志——下次加载
     * 会打捞——绝不静默丢弃。
     */
    static void restoreResetBackups(Path draftBackup, Path draft, Path recoveryBackup, Path recovery) {
        restoreResetBackups(draftBackup, draft, recoveryBackup, recovery, true);
    }

    /**
     * IO thread: one durable rollback attempt. The marker lands before the restore and leaves only
     * after full success, so a crash anywhere inside still replays the rollback at the next load.
     * Returns {@code true} when every file reached its target; the marker is the source of truth
     * for the callers' retry/failure decisions.
     * IO 线程：一次持久的回滚尝试。标记在恢复前落盘、只有完全成功才消失，因此内部任何位置的
     * 崩溃仍会在下次加载重放回滚。只有当所有文件到达目标才返回 {@code true}；标记是调用方
     * 重试/失败判定的事实来源。
     */
    static boolean restoreResetWithMarker(Path draftBackup, Path draft, Path recoveryBackup, Path recovery, boolean commitWritten) {
        Path marker = rollbackMarkerPath(draft);
        try {
            Files.createDirectories(marker.getParent());
            // The payload byte records whether the commit was already written when the rollback
            // started: a replay must know exactly which live files are foreign leftovers.
            // 负载字节记录回滚开始时提交是否已写入：重放必须精确知道哪些活动文件是外来残留。
            writeSmallAtomically(marker, new byte[]{(byte) (commitWritten ? 2 : 1)});
        } catch (IOException | RuntimeException failure) {
            // Without the marker a failed restore is invisible to the next load: log loudly and
            // still try — a successful restore makes the missing marker irrelevant.
            // 没有标记，失败的恢复对下次加载不可见：大声记录并仍然尝试——成功的恢复使缺失的
            // 标记无关紧要。
            SparkDLC.LOGGER.error("Could not write the rollback marker {}; a failed restore would go unnoticed by the next load", marker, failure);
        }
        boolean restored = restoreResetBackups(draftBackup, draft, recoveryBackup, recovery, commitWritten);
        if (restored) {
            try {
                Files.deleteIfExists(marker);
            } catch (IOException | RuntimeException failure) {
                // A marker that outlives its restore replays a no-op rollback at the next load:
                // the backups are already consumed, so the replay cannot damage anything.
                // 比其恢复活得更久的标记会在下次加载重放一次无操作回滚：备份已被消耗，
                // 重放无法损坏任何东西。
                SparkDLC.LOGGER.warn("Could not delete the completed rollback marker {}; the next load replays a harmless no-op", marker, failure);
            }
        }
        return restored;
    }

    static Path rollbackMarkerPath(Path draft) {
        return draft.resolveSibling(draft.getFileName().toString().replace(DRAFT_SUFFIX, "") + ROLLBACK_MARKER_SUFFIX);
    }

    /**
     * @return true only when every file reached its rollback target. Any step that fails is logged
     * AND counted — callers must never treat a partially restored state as rolled back: the live
     * draft can still be the commit record while the backups sit beside it, a shape the load-time
     * salvage reads as committed unless the rollback marker says otherwise.
     */
    static boolean restoreResetBackups(Path draftBackup, Path draft, Path recoveryBackup, Path recovery, boolean commitWritten) {
        // Idempotency contract of the whole method: nothing a later step needs is ever consumed
        // before every target is restored. Backups are COPIED onto their live paths first and
        // deleted only in the final shared phase, so a failure anywhere — draft obstruction,
        // recovery obstruction, a crash mid-restore — leaves the replay with every byte it needs,
        // no matter which direction the partial restore travelled. And because a copy onto an
        // already-restored file is a byte-identical no-op, the replay of a finished restore is
        // harmless by construction.
        // 整个方法的幂等契约：后续步骤需要的任何东西绝不在所有目标恢复完成之前被消耗。备份先
        // 复制到其活动路径，只在最后的共享阶段删除，因此任何位置的失败——草稿阻挡、恢复阻挡、
        // 恢复中途崩溃——都为重放保留它需要的每一个字节，无论部分恢复走到了哪个方向。并且由于
        // 复制到已恢复文件上是字节相同的无操作，已完成恢复的重放按构造无害。
        boolean restored = true;
        boolean draftBackupRestored = false;
        boolean recoveryBackupRestored = false;
        try {
            if (!Files.isRegularFile(draftBackup) && commitWritten) {
                // No pre-reset draft means the only live draft can be the commit record of the
                // failed transaction: it must go, or the next load reads the reset as committed.
                // 没有重置前草稿意味着活动草稿只能是失败事务的提交记录：它必须消失，否则下次
                // 加载会把重置读作已提交。
                Files.deleteIfExists(draft);
            }
        } catch (IOException | RuntimeException failure) {
            restored = false;
            SparkDLC.LOGGER.error("Reset rollback could not remove the commit record {}; the rollback marker now owns the next load's decision", draft, failure);
        }
        try {
            if (Files.isRegularFile(draftBackup)) {
                copyOntoAtomically(draftBackup, draft);
                draftBackupRestored = true;
            }
        } catch (IOException | RuntimeException failure) {
            restored = false;
            SparkDLC.LOGGER.error("Reset rollback could not restore the saved draft backup {}; it stays on disk for the next load", draftBackup, failure);
        }
        try {
            if (Files.isRegularFile(recoveryBackup)) {
                NbtCompound backupDocument = null;
                try (InputStream input = Files.newInputStream(recoveryBackup)) {
                    backupDocument = NbtIo.readCompressed(input, NbtSizeTracker.ofUnlimitedBytes());
                } catch (IOException | RuntimeException unreadable) {
                    // An unreadable backup still goes back byte-for-byte: worse recovery content beats none.
                    backupDocument = null;
                }
                NbtCompound embedded = backupDocument != null && backupDocument.contains("OfferedRecovery", NbtElement.COMPOUND_TYPE)
                        ? backupDocument.getCompound("OfferedRecovery") : null;
                if (embedded != null) {
                    // The newest edits never left memory — the rollback restored them there — so the
                    // file must answer the older question again: the undecided recovery offer.
                    // 最新编辑从未离开内存——回滚已在那里恢复它们——因此文件必须再次回答更旧的问题：
                    // 未决的恢复要约。
                    writeDraft(recovery, embedded);
                } else {
                    copyOntoAtomically(recoveryBackup, recovery);
                }
                recoveryBackupRestored = true;
            } else if (commitWritten) {
                // Same commit-written guard as the draft: a live recovery file in a transaction
                // that never reached the commit write is pre-existing work, never a leftover.
                // 与草稿相同的提交已写入防护：从未到达提交写入的事务中，活动恢复文件是既存工作，
                // 绝非残留。
                Files.deleteIfExists(recovery);
            }
        } catch (IOException | RuntimeException failure) {
            restored = false;
            SparkDLC.LOGGER.error("Reset rollback could not restore the recovery backup {}; it stays on disk for the next load", recoveryBackup, failure);
        }
        if (!restored) return false;
        // Every target reached — only now may the backups leave. Before the first deletion the
        // rollback marker drops to the pre-commit payload: an interruption inside the cleanup then
        // replays copies and deletions that never touch the freshly restored live files, where the
        // committed payload would have deleted exactly those files as false leftovers.
        // 所有目标已恢复——只有现在备份才允许离开。首次删除之前回滚标记降为未提交负载：清理中断
        // 随后重放的复制与删除绝不触碰刚恢复的活动文件，而已提交负载会把恰好这些文件当作虚假
        // 残留删除。
        Path marker = rollbackMarkerPath(draft);
        if (Files.isRegularFile(marker)) {
            try {
                writeSmallAtomically(marker, new byte[]{1});
            } catch (IOException | RuntimeException failure) {
                // Without the downgrade the next replay reads the committed payload and deletes
                // the live files this restore just wrote: the cleanup must not start, so the whole
                // restore counts as incomplete and the next load retries it in full.
                // 没有降级，下次重放会读取已提交负载并删除本次恢复刚写入的活动文件：清理绝不可
                // 开始，因此整个恢复计为未完成，下次加载完整重试。
                SparkDLC.LOGGER.error("Reset rollback could not downgrade the marker {}; the backup cleanup is withheld for the next load", marker, failure);
                return false;
            }
        }
        if (draftBackupRestored) {
            try {
                Files.deleteIfExists(draftBackup);
            } catch (IOException | RuntimeException failure) {
                restored = false;
                SparkDLC.LOGGER.error("Reset rollback could not consume the draft backup {}; the next load replays the cleanup", draftBackup, failure);
            }
        }
        if (recoveryBackupRestored) {
            try {
                Files.deleteIfExists(recoveryBackup);
            } catch (IOException | RuntimeException failure) {
                restored = false;
                SparkDLC.LOGGER.error("Reset rollback could not consume the recovery backup {}; the next load replays the cleanup", recoveryBackup, failure);
            }
        }
        return restored;
    }

    /** Byte copy of {@code source} onto {@code target} through a staged sibling and one atomic move. */
    private static void copyOntoAtomically(Path source, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        Path temp = target.resolveSibling(target.getFileName() + "." + UUID.randomUUID().toString().replace("-", "") + ".tmp");
        try {
            Files.copy(source, temp);
            try (var channel = java.nio.channels.FileChannel.open(temp, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException error) {
            try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
            throw error;
        }
    }

    /** Small-file durable write through a staged sibling: the reader never sees a torn payload. */
    private static void writeSmallAtomically(Path file, byte[] content) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID().toString().replace("-", "") + ".tmp");
        try {
            Files.write(temp, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException error) {
            try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
            throw error;
        }
    }

    /**
     * Server thread, once per tick: settle finished reset transactions. Failure restores nothing in
     * memory because the transaction never touched it — files were rolled back on the IO thread and
     * the world, mutations and baseline never moved. Success rebuilds the copy on the pinned
     * published baseline; a rebuild failure rolls the whole session state back to the pre-reset
     * snapshot, because the file half already committed only content that the rollback rewrites.
     * 服务端线程每 tick 一次：结算完成的重置事务。失败无需恢复内存，因为事务从未触碰它——文件已在
     * IO 线程回滚，世界、改动与基线从未移动。成功时把副本重建在刚钉住的已发布基线上；重建失败把
     * 整个会话状态回滚到重置前快照，因为文件一半提交的内容正是回滚要重写的内容。
     */
    private static void finishReset(MapState state, MinecraftServer server) {
        ResetWork work = state.resetting;
        if (work == null || !work.completed) return;
        if (work.error != null) {
            // IO-stage failure: the file rollback already ran synchronously inside the same FIFO
            // task before the failure was recorded, so the future may settle immediately — nothing
            // in memory ever moved.
            // IO 阶段失败：文件回滚已在记录失败之前于同一 FIFO 任务内同步运行，因此 future 可以
            // 立即结算——内存中没有任何东西移动过。
            state.resetting = null;
            Throwable reported = work.error;
            if (work.rollbackFailed) {
                state.rollbackUnresolved = true;
                String base = work.error.getMessage() == null ? "reset failed" : work.error.getMessage();
                reported = new IOException(base
                        + " — and the rollback could not fully restore the draft files; the backups and the rollback marker stay on disk and the next load replays the restore", work.error);
            }
            state.resetError = reported.getMessage() == null ? reported.getClass().getSimpleName() : reported.getMessage();
            work.callerFuture.completeExceptionally(reported);
            return;
        }
        if (!work.swapAttempted) {
            work.swapAttempted = true;
            attemptResetWorldSwap(work, server);
            return;
        }
        if (work.filesFuture != null && !work.filesFuture.isDone()) return;
        // The files are settled either way — rollback restored or cleanup consumed the backups —
        // so the transaction answers now, never before its file half became durable.
        // 文件无论结果都已结算——回滚恢复或清理消耗了备份——因此事务此刻才作答，绝不早于其文件
        // 一半落盘。
        if (work.rebuildFailure != null) {
            state.resetting = null;
            Throwable reported = work.rebuildFailure;
            if (work.rollbackFailed) {
                state.rollbackUnresolved = true;
                reported = new IOException("The world rebuild of " + state.mapId + " failed AND the rollback could not fully restore the draft files; "
                        + "the backups and the rollback marker stay on disk and the next load replays the restore", work.rebuildFailure);
            }
            state.resetError = reported.getMessage() == null ? reported.getClass().getSimpleName() : reported.getMessage();
            work.callerFuture.completeExceptionally(reported);
            return;
        }
        state.resetError = null;
        state.resetting = null;
        state.dirty = false;
        SparkDLC.LOGGER.info("Editing session of {} reset onto the published template {}", state.mapId, state.baseRevision);
        work.callerFuture.complete(null);
    }

    /**
     * The one-time world half of the transaction, run inside {@link #finishReset}: swap the session
     * onto the pinned published baseline and rebuild the copy. Whatever the outcome, the file half
     * is then settled asynchronously — rollback restores the backups byte-for-byte, cleanup deletes
     * them — and only its completion finishes the transaction.
     * 事务唯一一次的世界一半，在 {@link #finishReset} 内运行：把会话切到钉住的已发布基线并重建副本。
     * 无论结果如何，文件一半随后异步结算——回滚逐字节恢复备份，清理删除备份——只有它完成才结束事务。
     */
    private static void attemptResetWorldSwap(ResetWork work, MinecraftServer server) {
        MapState state = work.state;
        // Rollback snapshot of everything the success path is about to move, taken in the same
        // uninterrupted server-thread stretch as the rebuild itself.
        // 成功路径即将移动的所有内容的回滚快照，与重建本身处于同一段不间断的服务端线程。
        NativeSlimeWorld previousWorld = state.world;
        OverlayArchive previousOverlay = state.worldOverlay;
        SlimeTemplateStore.Archive previousBaseline = state.baseline;
        String previousBaseRevision = state.baseRevision;
        Map<String, Optional<byte[]>> previousMutations = state.mutations;
        NbtCompound previousConfig = state.config;
        NbtCompound previousPublishedConfig = state.publishedConfig;
        NbtCompound previousProperties = state.propertiesOverride;
        NbtCompound previousSavedDocument = state.savedDocument;
        NbtCompound previousRecoveryDocument = state.recoveryDocument;
        long previousConfigRevision = state.configRevision;
        long previousSavedGeneration = state.savedGeneration;
        long previousEditGeneration = state.editGeneration;
        long previousSavedAt = state.savedAt;
        String previousSavedBy = state.savedBy;
        SlimeTemplateStore.Archive pinned = work.pinned;
        Throwable rebuildFailure = null;
        try {
            state.baseline = pinned;
            state.baseRevision = work.pinnedRevision;
            state.mutations = new LinkedHashMap<>();
            state.config = work.publishedConfig.copy();
            state.publishedConfig = work.publishedConfig.copy();
            state.propertiesOverride = null;
            state.configRevision = work.committedConfigRevision;
            state.savedDocument = null;
            state.recoveryDocument = null;
            state.savedGeneration = state.editGeneration;
            state.persistedGeneration = Math.max(state.persistedGeneration, state.editGeneration);
            state.savedAt = 0;
            state.savedBy = "";
            state.stats = null;
            state.statsError = null;
            state.saveError = null;
            createEditingWorld(state, server);
        } catch (IOException | RuntimeException failure) {
            rebuildFailure = failure;
            state.world = previousWorld;
            state.worldOverlay = previousOverlay;
            refreshLiveCopies();
            state.baseline = previousBaseline;
            state.baseRevision = previousBaseRevision;
            state.mutations = previousMutations;
            state.config = previousConfig;
            state.publishedConfig = previousPublishedConfig;
            state.propertiesOverride = previousProperties;
            state.configRevision = previousConfigRevision;
            state.savedDocument = previousSavedDocument;
            state.recoveryDocument = previousRecoveryDocument;
            state.savedGeneration = previousSavedGeneration;
            state.editGeneration = previousEditGeneration;
            state.savedAt = previousSavedAt;
            state.savedBy = previousSavedBy;
            if (pinned != null) {
                try { pinned.close(); } catch (IOException close) { failure.addSuppressed(close); }
            }
        }
        if (rebuildFailure == null) {
            // Success: the new copy exists. The editor rides over with position and rotation
            // preserved, then the old world goes away; the pinned baseline of the pre-reset
            // session is released because nothing references it any more.
            // 成功：新副本已存在。编辑者按原位置与朝向转移，然后旧世界消失；重置前会话钉住的
            // 基线因不再被引用而释放。
            NativeSlimeWorld rebuilt = state.world;
            if (rebuilt != null && previousWorld != null) {
                for (ServerPlayerEntity player : new ArrayList<>(previousWorld.world().getPlayers())) {
                    player.teleport(rebuilt.world(), player.getX(), player.getY(), player.getZ(),
                            player.getYaw(), player.getPitch());
                }
            }
            if (previousWorld != null) {
                try {
                    previousWorld.close();
                } catch (IOException | RuntimeException failure) {
                    SparkDLC.LOGGER.error("The pre-reset copy of {} did not close cleanly after the rebuild", state.mapId, failure);
                }
            }
            if (previousBaseline != null && previousBaseline != pinned) {
                try { previousBaseline.close(); }
                catch (IOException failure) { SparkDLC.LOGGER.warn("Could not close the pre-reset baseline of {}", state.mapId, failure); }
            }
            MapEditChangeLedger.clear(Identifier.of(state.mapId));
        }
        work.rebuildFailure = rebuildFailure;
        SlimeTemplateStore currentStore = store;
        ExecutorService executor = io;
        if (currentStore == null || executor == null) {
            work.filesFuture = CompletableFuture.completedFuture(null);
            return;
        }
        Path draft = draftPath(currentStore, state.mapId);
        Path recovery = recoveryPath(currentStore, state.mapId);
        Path draftBackup = resetBackupPath(currentStore, state.mapId, RESET_DRAFT_SUFFIX);
        Path recoveryBackup = resetBackupPath(currentStore, state.mapId, RESET_RECOVERY_SUFFIX);
        if (rebuildFailure != null) {
            work.filesFuture = CompletableFuture.runAsync(() -> {
                if (!restoreResetWithMarker(draftBackup, draft, recoveryBackup, recovery, true)) {
                    // The backups and the rollback marker stay on disk: the next load replays the
                    // restore. The caller must hear a failure, never a rollback that did not happen.
                    // 备份与回滚标记留在磁盘：下次加载重放恢复。调用方必须听到失败，绝不能把
                    // 未发生的回滚当作已回退。
                    work.rollbackFailed = true;
                }
            }, executor);
            return;
        }
        work.filesFuture = CompletableFuture.runAsync(() -> {
            try {
                Files.deleteIfExists(draftBackup);
                Files.deleteIfExists(recoveryBackup);
            } catch (IOException failure) {
                // The commit record is already durable, so a leftover backup is obsolete rather
                // than dangerous: the next load deletes it by draft presence.
                // 提交记录已落盘，因此遗留备份是作废而非危险：下次加载按草稿存在将其删除。
                SparkDLC.LOGGER.error("The reset backups of {} could not be deleted; the next load decides them by draft presence", state.mapId, failure);
            }
        }, executor);
    }

    private static final class ResetWork {
        final MapState state;
        final UUID editor;
        final @Nullable NbtCompound frozenUnsaved;
        final CompletableFuture<Void> callerFuture = new CompletableFuture<>();
        volatile boolean completed;
        volatile @Nullable Throwable error;
        volatile @Nullable SlimeTemplateStore.Archive pinned;
        volatile @Nullable String pinnedRevision;
        volatile @Nullable NbtCompound publishedConfig;
        volatile long committedConfigRevision;
        /** Set once the first backup move is attempted: only then does a failure own a file rollback. */
        volatile boolean backupsMoved;
        /** Set when the commit record is durable: only then may a rollback delete live draft files. */
        volatile boolean commitWritten;
        /** The file rollback reported incomplete; backups and the rollback marker survive for the next load. */
        volatile boolean rollbackFailed;
        /** The world swap runs exactly once, inside the first settling tick after the IO half. */
        volatile boolean swapAttempted;
        volatile @Nullable Throwable rebuildFailure;
        /** Rollback or cleanup of the transaction's files; the future answers only after it lands. */
        volatile @Nullable CompletableFuture<Void> filesFuture;

        ResetWork(MapState state, UUID editor, @Nullable NbtCompound frozenUnsaved) {
            this.state = state;
            this.editor = editor;
            this.frozenUnsaved = frozenUnsaved;
        }

        void succeed() {
            completed = true;
        }

        void fail(Throwable cause) {
            error = cause;
            completed = true;
        }
    }

    // =============================================================================================
    // Copy release for serialized map switching
    // =============================================================================================

    /**
     * The players standing inside the copy of a map that no longer has a single member: nobody there is editing
     * (an outside teleport, an administrator who followed someone in), yet their presence alone keeps
     * {@link #releaseUnused} answering {@code false}. The caller decides what to do with them. Empty while the map
     * has members, or no copy.
     * 站在已无任何成员的地图副本内的玩家：那里没有人在编辑（外部传送、跟着别人进来的管理员），但仅凭他们在场就会让
     * {@link #releaseUnused} 一直回答 {@code false}。如何处置由调用方决定。地图仍有成员或没有副本时为空。
     */
    public static List<ServerPlayerEntity> strandedIn(Identifier mapId) {
        MapState state = MAPS.get(mapId.toString());
        if (state == null || state.world == null || !state.members.isEmpty()) return List.of();
        return new ArrayList<>(state.world.world().getPlayers());
    }

    /**
     * Releases the shared copy of {@code mapId} when nothing needs it any more, for the serialized
     * map-switch flow: the caller has already run the close-save and evacuated the players, and
     * polls this until it answers {@code true} before the next map's load begins. Returns
     * {@code true} when
     *   * no session exists at all — nothing blocks the next load;
     *   * members remain — the copy is still the shared workspace of a collaborative session, and
     *     the caller may proceed because the next load does not wait on this one shrinking;
     * or when this very call disposes the copy. Returns {@code false} — keep polling — while
     * players physically stand inside, a load/publication/reset or draft write is in flight, or
     * the newest edits are not durable yet. A copy whose only unresolved state is an offered
     * recovery with no newer edits releases honestly: the recovery file stays on disk and the
     * next open offers it again.
     * 当不再需要 {@code mapId} 的共享副本时将其释放，供串行化切图流程使用：调用方已完成关闭保存并撤离
     * 玩家，轮询此方法直到应答 {@code true} 才开始下一张图的加载。以下情况返回 {@code true}：会话
     * 不存在——没有任何东西阻塞下一次加载；成员仍在——副本仍是协作会话的共享工作台，调用方可继续，
     * 因为下一次加载不等待此副本收缩；或本次调用完成了释放。以下情况返回 {@code false}——继续轮询：
     * 玩家仍身处副本内、加载/发布/重置或草稿写入在途、或最新编辑尚未持久化。仅存未决恢复且无更新
     * 编辑的副本诚实释放：恢复文件留在磁盘，下次打开会再次提供。
     */
    public static boolean releaseUnused(Identifier mapId) {
        MinecraftServer server = owner;
        if (server != null) requireServerThread(server);
        MapState state = MAPS.get(mapId.toString());
        if (state == null) return true;
        if (!state.members.isEmpty()) return true;
        if (state.world == null) {
            if (state.phase == Phase.LOADING) {
                // The load still owns this state: the shared copy does not exist yet, but the
                // baseline pin and the draft parse are in flight, and discarding them underneath
                // the loader would leak the pin or lose the load entirely. The load finishing
                // with no members closes its baseline and closes the session — release answers
                // true only then.
                // 加载仍拥有此状态：共享副本尚不存在，但基线钉与草稿解析在途，在加载器脚下丢弃
                // 它们会泄漏钉或丢失整个加载。无成员的加载完成时会关闭其基线并关闭会话——
                // 只有那时释放才回答 true。
                return false;
            }
            if (state.publishing == null && state.resetting == null) {
                MAPS.remove(state.mapId);
                discardState(state);
            }
            return true;
        }
        if (!state.world.world().getPlayers().isEmpty()) return false;
        if (state.publishing != null || state.resetting != null || state.phase == Phase.LOADING) return false;
        if (state.persisting != null && !state.persisting.isDone()) return false;
        if (state.saving != null && !state.saving.isDone()) return false;
        if (!durableForDisposal(state)) return false;
        disposeWorld(state);
        MAPS.remove(state.mapId);
        discardState(state);
        return true;
    }

    // =============================================================================================
    // Tick: finish loads, complete publications, recycle closed copies, autosave drafts
    // =============================================================================================

    public static void onTick(MinecraftServer server) {
        if (owner != server) return;
        tickCount++;
        for (MapState state : new ArrayList<>(MAPS.values())) {
            finishLoad(state, server);
            finishPublication(state);
            finishReset(state, server);
            evaluateIdle(state);
            if (state.members.isEmpty() && state.world == null && state.publishing == null
                    && state.resetting == null && state.phase != Phase.LOADING) {
                MAPS.remove(state.mapId);
                discardState(state);
            }
        }
        evictExcessIdleCopies(server);
        if (tickCount % autosaveIntervalTicks() == 0) {
            for (MapState state : MAPS.values()) {
                // Membership is the liveness signal, not player presence: editors may be routed
                // asynchronously and tests never join the copy, yet their edits must still persist.
                if (state.phase != Phase.READY || state.world == null || state.members.isEmpty()
                        || state.publishing != null || state.recoveryDocument != null
                        || state.resetting != null
                        || state.editGeneration <= state.savedGeneration
                        // A copy nobody stands in, already written since its last block change, has nothing new:
                        // the flush below is a full world save on the server thread, and a copy kept open while
                        // its editors play a match would pay it every minute for nothing. With somebody inside
                        // the autosave stays, because containers and entities change without a block write.
                        // 无人身处其中、且上次方块改动之后已写入过的副本没有任何新内容：下面的冲刷是在服务端线程上的一次完整
                        // 世界保存，编辑者去打对局而保留着的副本会每分钟白付一次。有人在内时自动保存照常，因为容器与实体的
                        // 变化不经过方块写入。
                        || state.editGeneration <= state.persistedGeneration
                                && state.world.world().getPlayers().isEmpty()
                        || state.persisting != null && !state.persisting.isDone()
                        || state.saving != null && !state.saving.isDone()) continue;
                try {
                    flushWorld(state.world.world());
                    foldWorldMutations(state);
                    captureLiveState(state);
                    persistDraftAsync(state);
                } catch (IOException | RuntimeException error) {
                    SparkDLC.LOGGER.warn("Autosave flush of the editing copy of {} failed", state.mapId, error);
                }
            }
        }
    }

    /**
     * Idle-cache evaluation of one memberless copy. A copy whose newest edits are durable counts
     * down {@code idleCacheTicks} and is then disposed; a copy whose last persist failed is never
     * disposable — it retries the save on a throttle instead, because dropping it would drop the
     * only remaining copy of those edits. Members present, publications in flight, or a copy that
     * is not ready yet all pause the evaluation entirely.
     * 单张无成员副本的空闲缓存评估。最新编辑已落盘的副本按 {@code idleCacheTicks} 倒计时然后释放；
     * 上次持久化失败的副本永远不可释放——按节流重试保存，因为丢弃它会丢弃这些编辑仅存的副本。
     * 有成员、发布在途或副本尚未就绪都会完全暂停评估。
     */
    private static void evaluateIdle(MapState state) {
        if (!state.members.isEmpty() || state.world == null || state.publishing != null
                || state.resetting != null || state.phase != Phase.READY) {
            state.emptySince = -1;
            return;
        }
        if (!state.world.world().getPlayers().isEmpty()) return;
        if (state.emptySince < 0) state.emptySince = tickCount;
        if (!durableForDisposal(state)) {
            // Let the current snapshot become durable before recapturing. Otherwise slow IO
            // makes every retry advance editGeneration while the saved generation keeps chasing it.
            // 先等当前快照落盘，再重试捕获；慢 IO 下逐次递增修订会让已保存修订永远追不上。
            if (state.recoveryDocument != null) {
                // New edits over an undecided recovery offer have nowhere durable to go; no retry
                // can help, so the copy stays warm until the user resolves the recovery.
                // 未决恢复之上的新编辑无处可持久化；重试无济于事，副本保持温暖直到用户处理恢复。
                return;
            }
            if (state.persisting != null && !state.persisting.isDone()) return;
            if (tickCount - state.lastPersistTryTick >= persistRetryTicks()) {
                try {
                    flushWorld(state.world.world());
                    foldWorldMutations(state);
                    captureLiveState(state);
                    persistDraftAsync(state);
                } catch (IOException | RuntimeException error) {
                    state.lastPersistTryTick = tickCount;
                    SparkDLC.LOGGER.error("Idle retry could not fold the editing copy of {}", state.mapId, error);
                }
            }
            return;
        }
        if (tickCount - state.emptySince >= idleCacheTicks()) {
            disposeWorld(state);
        }
    }

    /**
     * The warm cache holds at most one idle copy: extras beyond the most recently used one are
     * disposed immediately. Only copies whose newest edits are durable are disposable at all —
     * an unsaved copy keeps its memory regardless of the cap. Stray players (should never exist,
     * but teleports are not ours alone) are evacuated to the lobby before disposal.
     * 热缓存最多保留一个空闲副本：超出最近使用者之外的副本立即释放。只有最新编辑已落盘的副本才可释放
     * ——未落盘的副本无论超额与否都保留内存。误入的玩家（本不该存在，但传送不只属于我们）在释放前
     * 撤离到大厅。
     */
    private static void evictExcessIdleCopies(MinecraftServer server) {
        List<MapState> idle = new ArrayList<>();
        for (MapState state : MAPS.values()) {
            if (state.members.isEmpty() && state.world != null && state.emptySince >= 0
                    && state.publishing == null && state.phase == Phase.READY) {
                idle.add(state);
            }
        }
        if (idle.size() <= 1) return;
        // Youngest emptySince is the warmest copy — rejoins most recently targeted it.
        // emptySince 越大越是最近使用——重入最近瞄准的是它。
        idle.sort(java.util.Comparator.comparingLong(state -> state.emptySince));
        for (int i = 0; i < idle.size() - 1; i++) {
            MapState state = idle.get(i);
            if (!durableForDisposal(state)) continue;
            disposeWorldEvacuating(state, server);
        }
    }

    /** Disposal with evacuation: anyone still inside lands at the lobby spawn before the world goes away. */
    private static void disposeWorldEvacuating(MapState state, MinecraftServer server) {
        if (state.world != null) {
            ServerWorld overworld = server.getOverworld();
            for (ServerPlayerEntity player : new ArrayList<>(state.world.world().getPlayers())) {
                BlockPos spawn = overworld.getSpawnPos();
                player.teleport(overworld, spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
            }
        }
        disposeWorld(state);
    }

    // =============================================================================================
    // Load pipeline
    // =============================================================================================

    private static void beginLoad(MapState state) {
        ExecutorService executor = io;
        SlimeTemplateStore currentStore = store;
        if (executor == null || currentStore == null) {
            state.phase = Phase.FAILED;
            state.failure = "Slime map editing is not running";
            return;
        }
        state.loading = CompletableFuture.supplyAsync(() -> {
            try {
                return loadDraftState(currentStore, state.mapId);
            } catch (IOException | RuntimeException error) {
                throw new CompletionException(error);
            }
        }, executor);
    }

    /** IO thread: resolve the live revision, pin the baseline and fold any persisted draft onto it. */
    private static LoadedDraft loadDraftState(SlimeTemplateStore currentStore, String mapId) throws IOException {
        Optional<SlimeTemplateStore.Published> published = currentStore.published(mapId);
        if (published.isEmpty()) {
            throw new IOException("Map " + mapId + " has no published template to edit");
        }
        String revision = published.get().revision();
        SlimeTemplateStore.Archive baseline = currentStore.open(mapId);
        try {
            salvageResetBackups(currentStore, mapId);
            DraftFile draft = readDraft(draftPath(currentStore, mapId), mapId);
            Map<String, Optional<byte[]>> mutations = new LinkedHashMap<>();
            NbtCompound config = null;
            NbtCompound properties = null;
            long configRevision = 0;
            if (draft != null) {
                if (!draft.baseRevision().equals(revision)) {
                    throw new IOException("The editing draft of " + mapId + " is pinned to revision "
                            + draft.baseRevision() + " but the live template is " + revision
                            + "; refusing to apply a stale draft (publish or discard it first)");
                }
                mutations.putAll(draft.mutations());
                config = draft.config();
                properties = draft.properties();
                configRevision = draft.configRevision();
            }
            NbtCompound baseMetadata = SlimeNbt.decode(baseline.read(METADATA_ENTRY));
            NbtCompound publishedConfig = configOf(baseMetadata);
            if (config == null) config = publishedConfig.copy();
            // Only the saved metadata is needed at runtime; never inflate the 100+ MiB draft a second time.
            NbtCompound savedDocument = new NbtCompound();
            if (draft != null) {
                savedDocument.putLong("SavedAt", draft.savedAt());
                savedDocument.putString("SavedBy", draft.savedBy());
            }
            NbtCompound recovery = null;
            if (Files.isRegularFile(recoveryPath(currentStore, mapId))) {
                try (InputStream input = Files.newInputStream(recoveryPath(currentStore, mapId))) {
                    NbtCompound disk = NbtIo.readCompressed(input, NbtSizeTracker.ofUnlimitedBytes());
                    if (revision.equals(disk.getString("BaseRevision"))
                            && disk.getLong("BaseSavedAt") == savedDocument.getLong("SavedAt")) {
                        parseDraft(disk, mapId); recovery = disk;
                    }
                }
            }
            return new LoadedDraft(baseline, revision, mutations, config, publishedConfig, properties, configRevision,
                    savedDocument, recovery);
        } catch (IOException | RuntimeException error) {
            try { baseline.close(); } catch (IOException close) { error.addSuppressed(close); }
            throw error;
        }
    }

    /** Server thread: once the draft is loaded, build the overlay and create the shared copy. */
    private static void finishLoad(MapState state, MinecraftServer server) {
        if (state.phase != Phase.LOADING || state.loading == null || !state.loading.isDone()) return;
        CompletableFuture<LoadedDraft> future = state.loading;
        state.loading = null;
        LoadedDraft loaded = null;
        try {
            loaded = future.join();
        } catch (RuntimeException error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            state.phase = Phase.FAILED;
            state.failure = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
            SparkDLC.LOGGER.error("Could not load the editing draft of {}", state.mapId, cause);
            return;
        }
        if (state.members.isEmpty()) {
            // Everyone left while the baseline was still loading; never create the copy at all.
            try { loaded.baseline().close(); } catch (IOException error) {
                SparkDLC.LOGGER.warn("Could not close an obsolete editing baseline of {}", state.mapId, error);
            }
            state.phase = Phase.CLOSED;
            return;
        }
        state.baseline = loaded.baseline();
        state.baseRevision = loaded.baseRevision();
        state.mutations = new LinkedHashMap<>(loaded.mutations());
        state.config = loaded.config();
        state.publishedConfig = loaded.publishedConfig();
        state.propertiesOverride = loaded.properties();
        state.configRevision = loaded.configRevision();
        state.savedDocument = loaded.savedDocument();
        state.recoveryDocument = loaded.recoveryDocument();
        state.savedAt = state.savedDocument.getLong("SavedAt");
        state.savedBy = state.savedDocument.getString("SavedBy");
        state.savedGeneration = state.editGeneration;
        state.dirty = false;
        try {
            createEditingWorld(state, server);
            state.phase = Phase.READY;
            SparkDLC.LOGGER.info("Editing copy of {} ready on baseline {}", state.mapId, state.baseRevision);
        } catch (IOException | RuntimeException error) {
            state.phase = Phase.FAILED;
            state.failure = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
            SparkDLC.LOGGER.error("Could not create the editing copy of {}", state.mapId, error);
        }
    }

    /** Server thread: build the metadata overlay and create the shared physical editing copy. */
    private static void createEditingWorld(MapState state, MinecraftServer server) throws IOException {
        SlimeTemplateStore.Archive baseline = state.baseline;
        if (baseline == null) throw new IOException("editing baseline is not loaded");
        for (String entry : state.mutations.keySet()) {
            if (entry.equals(METADATA_ENTRY)) {
                throw new IOException("draft mutations must never carry metadata");
            }
        }
        NbtCompound metadata = SlimeNbt.decode(baseline.read(METADATA_ENTRY));
        if (state.propertiesOverride != null) metadata.put("Properties", state.propertiesOverride.copy());
        metadata.put("MapVariables", state.config.getCompound("MapVariables").copy());
        if (state.config.contains("MapConfiguration", NbtElement.COMPOUND_TYPE)) {
            metadata.put("MapConfiguration", state.config.getCompound("MapConfiguration").copy());
        }
        Map<String, Optional<byte[]>> overlay = new LinkedHashMap<>(state.mutations);
        TreeSet<String> union = new TreeSet<>(baseline.entries());
        for (var entry : overlay.entrySet()) {
            if (entry.getValue().isPresent()) union.add(entry.getKey());
            else union.remove(entry.getKey());
        }
        metadata.put("AssetPaths", assetPathsNbt(union));
        overlay.put(METADATA_ENTRY, Optional.of(SlimeNbt.encode(metadata)));
        OverlayArchive overlaid = new OverlayArchive(baseline, overlay, true);
        // Template plus draft are the whole input: the copy builds and rebuilds without the
        // source dimension ever existing.
        state.world = NativeSlimeWorld.createEditor(server, state.sourceKey, overlaid);
        state.worldOverlay = overlaid;
        refreshLiveCopies();
        // The copy starts in the shared simulation profile the session already agreed on — a
        // world rebuilt behind a running session must not silently drop editors back to edit mode.
        // 副本以会话已约定的共享模拟形态启动——在会话运行中重建的世界不能悄悄把编辑者退回编辑模式。
        state.world.setSimulating(state.simulating);
    }

    // =============================================================================================
    // Capture helpers (server thread)
    // =============================================================================================

    /** Mirrors the round-capture flush order: entities first, then the native world save. */
    private static void flushWorld(ServerWorld world) throws IOException {
        SlimeMapSnapshot.flushWorld(world);
        NativeSlimeWorld instance = NativeSlimeWorld.find(world);
        if (instance != null) instance.checkHealthy();
    }

    /** Folds the shared copy's cumulative copy-on-write layers into the draft mutation map. */
    private static void foldWorldMutations(MapState state) {
        NativeSlimeWorld world = state.world;
        if (world == null) return;
        world.foldMutationsInto(state.mutations);
        for (var data : world.savedData().sharedMutations().entrySet()) {
            state.mutations.put(assetEntryFor("data/" + data.getKey()), Optional.of(data.getValue()));
        }
        state.mutations.remove(METADATA_ENTRY);
    }

    /** Captures live properties and component-backed configuration so crashes lose neither. */
    private static void captureLiveState(MapState state) {
        NativeSlimeWorld world = state.world;
        if (world == null) return;
        ServerWorld live = world.world();
        NbtCompound properties = captureProperties(live.getServer(), live, world);
        NbtCompound config = state.config.copy();
        NbtCompound mapVariables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(live).writeToNbt(mapVariables, live.getRegistryManager());
        stripRetiredKeys(mapVariables);
        config.put("MapVariables", mapVariables);
        state.config = config;
        state.propertiesOverride = properties;
    }

    /** Mirrors the redesign's retirement list: a publish must never resurrect these keys. */
    static void stripRetiredKeys(NbtCompound variables) {
        for (String key : new String[]{"readyArea", "playAreaOffset", "resetTemplateArea", "resetPasteOffset"}) {
            for (String suffix : new String[]{"MinX", "MinY", "MinZ", "MaxX", "MaxY", "MaxZ", "X", "Y", "Z", "Yaw", "Pitch"}) {
                variables.remove(key + suffix);
            }
        }
    }

    /**
     * Same shape as the round-capture properties: the full native level-data clone overlaid live —
     * except the game rules, which are the ones the map author published. The edit-mode override
     * (and the full-simulation restore) mutates the live world's rules in memory; a template built
     * from those bytes would ship the suppression profile as the map's own rules, so capture always
     * substitutes the authored set.
     * 与比赛捕获同形态：完整的原生 level-data 克隆叠加现场值——唯独游戏规则取地图作者发布的版本。
     * 编辑模式覆盖（以及完整模拟的恢复）只改活动世界内存中的规则；用这些字节构建模板会把抑制形态当作
     * 地图自身规则发布，因此捕获一律替换为作者规则集。
     */
    private static NbtCompound captureProperties(MinecraftServer server, ServerWorld world, NativeSlimeWorld instance) {
        NbtCompound properties = server.getSaveProperties().cloneWorldNbt(world.getRegistryManager(), null);
        ServerWorldProperties worldProperties = (ServerWorldProperties) world.getLevelProperties();
        properties.putLong("Time", worldProperties.getTime());
        properties.putLong("DayTime", worldProperties.getTimeOfDay());
        properties.putBoolean("raining", worldProperties.isRaining());
        properties.putBoolean("thundering", worldProperties.isThundering());
        properties.putInt("rainTime", worldProperties.getRainTime());
        properties.putInt("thunderTime", worldProperties.getThunderTime());
        properties.putInt("clearWeatherTime", worldProperties.getClearWeatherTime());
        properties.putInt("SpawnX", worldProperties.getSpawnPos().getX());
        properties.putInt("SpawnY", worldProperties.getSpawnPos().getY());
        properties.putInt("SpawnZ", worldProperties.getSpawnPos().getZ());
        properties.putFloat("SpawnAngle", worldProperties.getSpawnAngle());
        properties.put("GameRules", instance.editor() ? instance.authoredGameRules() : world.getGameRules().toNbt());
        world.getWorldBorder().write().writeNbt(properties);
        return properties;
    }

    // =============================================================================================
    // Disposal
    // =============================================================================================

    private static void disposeWorld(MapState state) {
        NativeSlimeWorld world = state.world;
        if (world == null) return;
        try {
            world.close();
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.error("Could not dispose the editing copy of {}", state.mapId, error);
        }
        state.world = null;
        state.worldOverlay = null;
        refreshLiveCopies();
        MapEditChangeLedger.clear(Identifier.of(state.mapId));
        // A copy that physically went away answers every pending close-save negatively: the waiter
        // must never hang on a future whose subject no longer exists. Disposal itself only happens
        // once the writes are durable, so this path means the save target no longer applies.
        for (CloseSaveWork work : new ArrayList<>(state.pendingCloseSaves)) {
            work.settled.complete(false);
        }
        state.pendingCloseSaves.clear();
    }

    private static void discardState(MapState state) {
        state.phase = Phase.CLOSED;
        SlimeTemplateStore.Archive baseline = state.baseline;
        state.baseline = null;
        if (baseline != null) {
            try { baseline.close(); }
            catch (IOException error) { SparkDLC.LOGGER.warn("Could not close the editing baseline of {}", state.mapId, error); }
        }
        state.mutations.clear();
    }

    // =============================================================================================
    // Small shared helpers
    // =============================================================================================

    private static MapState requireReady(Identifier mapId) {
        MapState state = MAPS.get(mapId.toString());
        if (state == null || state.phase != Phase.READY) {
            throw new IllegalStateException("Map " + mapId + " has no active editing session");
        }
        return state;
    }

    private static void requireServerThread(MinecraftServer server) {
        if (!server.isOnThread()) throw new IllegalStateException("Slime map editing calls must run on the server thread");
    }

    /** Effective configuration document of one metadata compound: the two editable subtrees plus definition. */
    static NbtCompound configOf(NbtCompound metadata) {
        NbtCompound config = new NbtCompound();
        NbtCompound variables = metadata.getCompound("MapVariables").copy();
        stripRetiredKeys(variables);
        config.put("MapVariables", variables);
        config.put("MapConfiguration", metadata.getCompound("MapConfiguration").copy());
        if (metadata.contains("MapDefinition", NbtElement.COMPOUND_TYPE)) {
            config.put("MapDefinition", metadata.getCompound("MapDefinition").copy());
        }
        return config;
    }

    /** Same deterministic naming as the round snapshot: direct path when legal, base64url otherwise. */
    static String assetEntryFor(String relative) {
        String direct = ASSET_PREFIX + relative;
        try {
            SlimeTemplateStore.validateEntryName(direct);
            return direct;
        } catch (IllegalArgumentException rejected) {
            return ASSET_ENCODED_PREFIX + Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(relative.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    /** Rebuilds the metadata AssetPaths map purely from the merged entry set. */
    static NbtCompound assetPathsNbt(Set<String> entries) throws IOException {
        NbtCompound nbt = new NbtCompound();
        for (String entry : entries) {
            String relative = null;
            if (entry.startsWith(ASSET_DATA_PREFIX)) {
                relative = entry.substring(ASSET_PREFIX.length());
            } else if (entry.startsWith(ASSET_ENCODED_PREFIX)) {
                byte[] decoded;
                try {
                    decoded = Base64.getUrlDecoder().decode(entry.substring(ASSET_ENCODED_PREFIX.length()));
                } catch (IllegalArgumentException malformed) {
                    throw new IOException("malformed encoded asset entry in template: " + entry, malformed);
                }
                relative = new String(decoded, java.nio.charset.StandardCharsets.UTF_8);
            }
            if (relative == null) continue;
            if (!relative.startsWith("data/")) throw new IOException("asset entry does not map to world data: " + entry);
            nbt.putString(entry, relative);
        }
        return nbt;
    }

    private enum Phase { LOADING, READY, FAILED, CLOSED }

    /** One editor's handle onto the shared copy of one map. */
    public static final class Session {
        private final MapState state;
        private final UUID playerId;
        private boolean closed;
        /** Cancelled by a rejoin/reopen or a force close: an in-flight close-after-save must not then remove the member. */
        volatile boolean closeSaveCancelled;

        private Session(MapState state, UUID playerId) {
            this.state = state;
            this.playerId = playerId;
        }

        public Identifier mapId() {
            Identifier parsed = Identifier.tryParse(state.mapId);
            if (parsed == null) throw new IllegalStateException("map id is not a valid identifier: " + state.mapId);
            return parsed;
        }
        /** Null until the baseline and draft finish loading and the shared copy exists. */
        public @Nullable ServerWorld world() { return state.world == null ? null : state.world.world(); }
        public boolean ready() { return state.phase == Phase.READY && state.world != null; }
        public boolean failed() { return state.phase == Phase.FAILED; }
        public @Nullable String failure() { return state.failure; }
        public @Nullable String baseRevision() { return state.baseRevision; }
        public boolean closed() { return closed; }
    }

    private static final class MapState {
        final String mapId;
        final RegistryKey<World> sourceKey;
        final Map<UUID, Session> members = new LinkedHashMap<>();
        Phase phase = Phase.LOADING;
        @Nullable String failure;
        @Nullable CompletableFuture<LoadedDraft> loading;
        @Nullable SlimeTemplateStore.Archive baseline;
        @Nullable String baseRevision;
        Map<String, Optional<byte[]>> mutations = new LinkedHashMap<>();
        @Nullable NbtCompound savedDocument;
        @Nullable NbtCompound recoveryDocument;
        long savedGeneration;
        long savedAt;
        String savedBy = "";
        @Nullable CompletableFuture<Boolean> saving;
        @Nullable CompletableFuture<NbtCompound> scanning;
        @Nullable String statsError;
        @Nullable String saveError;
        long statsGeneration = -1;
        NbtCompound config = new NbtCompound();
        NbtCompound publishedConfig = new NbtCompound();
        long configRevision;
        @Nullable NbtCompound propertiesOverride;
        @Nullable NativeSlimeWorld world;
        @Nullable OverlayArchive worldOverlay;
        boolean closePending;
        boolean dirty;
        @Nullable NbtCompound stats;
        @Nullable Publishing publishing;
        /** In-flight published-reset transaction; the workspace mirrors it as {@code resetting}. */
        volatile @Nullable ResetWork resetting;
        /** Failure message of the newest reset attempt; cleared when the next one starts or succeeds. */
        volatile @Nullable String resetError;
        /**
         * A rollback of the newest failed reset could not fully restore the draft files: backups
         * and the rollback marker still own data on disk, so every write that would move the file
         * baseline forward — save, publish, another reset — is refused until a cold reload replays
         * the restore. Memory stays readable and editable; only durability-moving writes stop.
         * 最近一次失败重置的回滚未能完整恢复草稿文件：备份与回滚标记仍拥有磁盘上的数据，因此每个
         * 会把文件基线向前推进的写入——保存、发布、再次重置——都被拒绝，直到冷加载重放恢复。
         * 内存保持可读可编辑；只有推进持久化的写入停止。
         */
        volatile boolean rollbackUnresolved;
        /** Shared full-simulation switch of the copy; mirrored onto the live world. */
        volatile boolean simulating;
        /** Server-thread mutation counter; written wherever draft state changes. */
        volatile long editGeneration;
        /** IO-thread-completed generation of the newest durable draft; read on the server thread. */
        volatile long persistedGeneration;
        /** Tick of the newest persist attempt; failure retries are throttled against it. */
        volatile long lastPersistTryTick = -1;
        /** Latest FIFO draft write; idle retries wait for it instead of advancing the snapshot again. */
        @Nullable CompletableFuture<Boolean> persisting;
        @Nullable CompletableFuture<Boolean> pendingRecovery;
        /** First tick the copy ran without any member; -1 while somebody is in the session. */
        volatile long emptySince = -1;
        /** Close-saves still waiting on a publication or their draft write, re-driven per tick step. */
        final List<CloseSaveWork> pendingCloseSaves = new ArrayList<>();

        MapState(String mapId, RegistryKey<World> sourceKey) {
            this.mapId = mapId;
            this.sourceKey = sourceKey;
        }
    }

    private record LoadedDraft(SlimeTemplateStore.Archive baseline, String baseRevision,
            Map<String, Optional<byte[]>> mutations, NbtCompound config, NbtCompound publishedConfig,
            @Nullable NbtCompound properties, long configRevision, NbtCompound savedDocument,
            @Nullable NbtCompound recoveryDocument) { }



    // =============================================================================================
    // Draft file IO
    // =============================================================================================

    record DraftFile(String baseRevision, long configRevision, @Nullable NbtCompound config,
            @Nullable NbtCompound properties, Map<String, Optional<byte[]>> mutations, long savedAt, String savedBy) { }

    /** Drafts live beside the map's own template directory; nested map-id layouts stay correct. */
    static Path draftPath(SlimeTemplateStore currentStore, String mapId) {
        Path template = currentStore.templatePath(mapId);
        return template.getParent().resolve(DRAFTS_DIR).resolve(escapeFileName(mapId) + DRAFT_SUFFIX);
    }

    /** Injective deterministic escaping, same alphabet rules as the store itself: collisions are impossible. */
    static String escapeFileName(String mapId) {
        StringBuilder out = new StringBuilder(mapId.length() + 8);
        for (int i = 0; i < mapId.length(); i++) {
            char c = mapId.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                out.append(c);
            } else {
                out.append('=');
                out.append(Character.forDigit((c >> 4) & 0xF, 16));
                out.append(Character.forDigit(c & 0xF, 16));
            }
        }
        return out.toString();
    }

    static Path recoveryPath(SlimeTemplateStore currentStore, String mapId) {
        return draftPath(currentStore, mapId).resolveSibling(escapeFileName(mapId) + ".srecovery");
    }

    /**
     * IO thread, before the draft read of a fresh load: decides leftover reset backups. A backup
     * only exists when the reset never completed — success deletes them on the tail of the same
     * FIFO executor — so its content is the pre-reset state and it moves back into place whenever
     * the live file is missing. Live files present (a rollback already restored them, or a post-
     * reset save exists) make the backups obsolete and they are deleted instead.
     * IO 线程，在新加载读取草稿之前：裁决遗留的重置备份。备份存在只可能因为重置从未完成——成功
     * 会在同一 FIFO 执行器尾部删除它们——因此其内容就是重置前状态，只要活动文件缺失就移回原位。
     * 活动文件存在（回滚已恢复它们，或重置后又有保存）则备份作废并被删除。
     */
    static void salvageResetBackups(SlimeTemplateStore currentStore, String mapId) throws IOException {
        Path draft = draftPath(currentStore, mapId);
        Path recovery = recoveryPath(currentStore, mapId);
        Path draftBackup = resetBackupPath(currentStore, mapId, RESET_DRAFT_SUFFIX);
        Path recoveryBackup = resetBackupPath(currentStore, mapId, RESET_RECOVERY_SUFFIX);
        // The rollback marker outranks everything: while it exists, the reset did not happen even
        // when a commit record sits on disk (the rollback died halfway), so the restore replays.
        // 回滚标记高于一切：它存在期间重置未曾发生，即使提交记录在磁盘上（回滚半途而死），
        // 因此恢复重放。
        Path marker = rollbackMarkerPath(draft);
        if (Files.isRegularFile(marker)) {
            boolean commitWritten = true;
            try {
                byte[] payload = Files.readAllBytes(marker);
                commitWritten = payload.length > 0 && payload[0] == 2;
            } catch (IOException | RuntimeException unreadable) {
                // An unreadable marker assumes the worst — the commit may be there — which is the
                // conservative direction: pre-commit live files then survive the replay.
                // 不可读的标记按最坏情况假设——提交可能已在——这是保守方向：提交前的活动文件
                // 因而在重放中存活。
                commitWritten = true;
            }
            SparkDLC.LOGGER.warn("Replaying the interrupted rollback of {} before the draft load", mapId);
            if (!restoreResetWithMarker(draftBackup, draft, recoveryBackup, recovery, commitWritten)) {
                // Loading anyway would read a half-restored draft as the truth — and worse, hand
                // the still-owned files to a live session whose first save would overwrite the
                // very backup the next replay needs. The load refuses loudly instead; the operator
                // clears the obstruction and the next open replays again.
                // 照载不误会把半恢复的草稿当作事实读取——更糟的是把仍被事务拥有的文件交给活会话，
                // 其首次保存就会覆盖下次重放所需的备份。加载改为大声拒绝；操作者清除障碍后下一次
                // 打开会再次重放。
                throw new IOException("The interrupted rollback of " + mapId
                        + " could not be fully replayed; the backups and the rollback marker stay on disk — "
                        + "clear the obstruction and reopen the map");
            }
            return;
        }
        // The commit record of a completed reset IS a live draft file (the transaction writes the
        // pristine baseline draft before the world ever rebuilds), so its presence decides every
        // backup obsolete — including the recovery backup, whose deletion was intentional. Only a
        // missing live draft means the transaction never committed, and the backups move back.
        // 已完成重置的提交记录就是活动的草稿文件（事务在世界重建之前就写入纯净基线草稿），因此它
        // 存在即判定所有备份作废——包括其删除属有意为之的恢复备份。只有活动草稿缺失才意味着事务
        // 从未提交，备份移回原位。
        if (Files.isRegularFile(draft)) {
            deleteObsoleteBackup(draftBackup);
            deleteObsoleteBackup(recoveryBackup);
            return;
        }
        salvageOne(draftBackup, draft);
        salvageOne(recoveryBackup, recovery);
    }

    private static void deleteObsoleteBackup(Path backup) {
        if (!Files.isRegularFile(backup)) return;
        try {
            Files.deleteIfExists(backup);
        } catch (IOException | RuntimeException failure) {
            SparkDLC.LOGGER.error("Could not delete the obsolete reset backup {}; leaving it in place", backup, failure);
        }
    }

    private static void salvageOne(Path backup, Path live) throws IOException {
        if (!Files.isRegularFile(backup)) return;
        try {
            if (!Files.isRegularFile(live)) {
                // Copy-then-consume, same idempotency as the rollback restore: a failure must not
                // strand the only copy of the pre-reset work.
                // 复制后消耗，与回滚恢复同一幂等性：失败绝不能使重置前工作唯一的副本搁浅。
                copyOntoAtomically(backup, live);
                Files.deleteIfExists(backup);
                SparkDLC.LOGGER.warn("Salvaged the interrupted reset backup {} into place", backup.getFileName());
            } else {
                Files.deleteIfExists(backup);
            }
        } catch (IOException | RuntimeException failure) {
            // A salvage that cannot land leaves the live file half-decided; the load must refuse
            // rather than read past it.
            // 无法落位的打捞让活动文件处于半决定状态；加载必须拒绝而非读过去。
            throw new IOException("Could not salvage the reset backup " + backup + "; leaving it in place rather than dropping work", failure);
        }
    }

    /** Reads and strictly validates one draft file; null when no draft exists. IO thread only. */
    static @Nullable DraftFile readDraft(Path file, String mapId) throws IOException {
        if (!Files.isRegularFile(file)) return null;
        NbtCompound root;
        try (InputStream input = Files.newInputStream(file)) {
            root = NbtIo.readCompressed(input, NbtSizeTracker.ofUnlimitedBytes());
        } catch (IOException | RuntimeException error) {
            throw new IOException("The editing draft of " + mapId + " is corrupt; refusing to discard it silently", error);
        }
        return parseDraft(root, mapId);
    }

    private static DraftFile parseDraft(NbtCompound root, String mapId) throws IOException {
        if (!DRAFT_FORMAT.equals(root.getString("Format")) || root.getInt("Version") != DRAFT_VERSION) {
            throw new IOException("The editing draft of " + mapId + " has an unknown format; refusing to discard it silently");
        }
        if (!mapId.equals(root.getString("MapId"))) {
            throw new IOException("The editing draft belongs to " + root.getString("MapId") + ", not " + mapId);
        }
        String baseRevision = root.getString("BaseRevision");
        if (baseRevision.isEmpty()) throw new IOException("The editing draft of " + mapId + " has no baseline revision");
        long configRevision = root.getLong("ConfigRevision");
        NbtCompound config = root.contains("Config", NbtElement.COMPOUND_TYPE) ? root.getCompound("Config").copy() : null;
        NbtCompound properties = root.contains("Properties", NbtElement.COMPOUND_TYPE) ? root.getCompound("Properties").copy() : null;
        Map<String, Optional<byte[]>> mutations = new LinkedHashMap<>();
        NbtCompound entries = root.getCompound("Mutations");
        for (String entry : entries.getKeys()) {
            SlimeTemplateStore.validateEntryName(entry);
            mutations.put(entry, Optional.of(entries.getByteArray(entry)));
        }
        NbtList deleted = root.getList("Deleted", NbtElement.STRING_TYPE);
        for (int i = 0; i < deleted.size(); i++) {
            String entry = deleted.getString(i);
            SlimeTemplateStore.validateEntryName(entry);
            if (mutations.containsKey(entry)) throw new IOException("draft entry is both present and deleted: " + entry);
            mutations.put(entry, Optional.empty());
        }
        return new DraftFile(baseRevision, configRevision, config, properties, mutations,
                root.getLong("SavedAt"), root.getString("SavedBy"));
    }

    /** Serializes the draft into one compressed NBT document. Pure; shared by writer and tests. */
    static NbtCompound draftNbt(String mapId, String baseRevision, long configRevision,
            @Nullable NbtCompound config, @Nullable NbtCompound properties,
            Map<String, Optional<byte[]>> mutations) {
        NbtCompound root = new NbtCompound();
        root.putString("Format", DRAFT_FORMAT);
        root.putInt("Version", DRAFT_VERSION);
        root.putString("MapId", mapId);
        root.putString("BaseRevision", baseRevision);
        root.putLong("ConfigRevision", configRevision);
        if (config != null) root.put("Config", config.copy());
        if (properties != null) root.put("Properties", properties.copy());
        NbtCompound entries = new NbtCompound();
        NbtList deleted = new NbtList();
        List<String> names = new ArrayList<>(mutations.keySet());
        names.sort(null);
        for (String entry : names) {
            if (entry.equals(METADATA_ENTRY)) continue; // metadata is derived, never drafted
            Optional<byte[]> value = mutations.get(entry);
            if (value.isPresent()) entries.putByteArray(entry, value.get());
            else deleted.add(NbtString.of(entry));
        }
        root.put("Mutations", entries);
        root.put("Deleted", deleted);
        return root;
    }

    private static final Object DRAFT_WRITE_LOCK = new Object();

    /**
     * Atomic write of one draft document: unique temp file, fsync, atomic replace. Draft writes
     * happen on the IO executor, the publication pipeline and the shutdown path alike, so every
     * write serializes on one lock — the alternative, same-name temp files, can interleave two
     * concurrent writes into one mangled temp.
     */
    static void writeDraft(Path file, NbtCompound root) throws IOException {
        synchronized (DRAFT_WRITE_LOCK) {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID().toString().replace("-", "") + ".tmp");
            try {
                try (OutputStream output = Files.newOutputStream(temp,
                        StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                    NbtIo.writeCompressed(root, output);
                }
                try (var channel = java.nio.channels.FileChannel.open(temp, StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (java.nio.file.AtomicMoveNotSupportedException notAtomic) {
                try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
                throw new java.nio.file.AtomicMoveNotSupportedException(temp.toString(), file.toString(),
                        "filesystem cannot persist editing drafts atomically; refusing to risk a torn draft");
            } catch (IOException | RuntimeException error) {
                try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
                throw error;
            }
        }
    }

    /**
     * Queues one draft write at the tail of the FIFO IO executor and returns its outcome future:
     * {@code true} once the bytes are durable, {@code false} when the write failed. The executor
     * is single-threaded, so writes of one map can never interleave or reorder; a fresher document
     * queued later always lands after — never before — an older one. {@code null} means nothing
     * was queued (no baseline yet or editing not running); the caller treats it as vacuous success.
     */
    /**
     * Whether the in-memory work of one memberless copy is durable enough that disposing the copy
     * loses nothing. Three honest cases:
     *   * everything edited so far sits in the saved draft ({@code editGeneration <= savedGeneration})
     *     — durable regardless of what the recovery file holds, and an unresolved recovery offer
     *     with no newer edits disposes safely while its file stays on disk for the next open;
     *   * newer edits exist while a recovery offer is still undecided — never disposable: writing
     *     over the recovery file would erase the decision boundary, so the edits live only here;
     *   * otherwise the recovery write must have covered the newest edit generation.
     * 无成员副本的内存工作是否已持久化到可以安全释放。三种诚实情况：全部编辑已在保存草稿中——无论恢复
     * 文件如何都可释放，未决恢复且无更新编辑时释放安全、文件留在磁盘供下次打开；恢复未决且已有更新
     * 编辑——永远不可释放：覆盖恢复文件会抹掉决策边界，编辑仅存于此；否则恢复写入必须已覆盖最新编辑代际。
     */
    private static boolean durableForDisposal(MapState state) {
        if (state.editGeneration <= state.savedGeneration) return true;
        if (state.recoveryDocument != null) return false;
        return state.persistedGeneration >= state.editGeneration;
    }

    private static @Nullable CompletableFuture<Boolean> persistDraftAsync(MapState state) {
        ExecutorService executor = io;
        SlimeTemplateStore currentStore = store;
        if (executor == null || currentStore == null || state.baseRevision == null) return null;
        if (state.editGeneration <= state.savedGeneration) {
            // Nothing newer than the saved draft exists, so the work is durable by definition —
            // and the generation bookkeeping must say so, or the idle evaluator keeps recapturing
            // a copy that can never "catch up" and pins the world in memory forever.
            // 没有比保存草稿更新的内容，工作按定义已持久化——代际簿记必须如实反映，否则空闲评估会
            // 反复重捕获一个永远"追不上"的副本，把世界永远钉在内存里。
            state.persistedGeneration = Math.max(state.persistedGeneration, state.editGeneration);
            return CompletableFuture.completedFuture(true);
        }
        if (state.recoveryDocument != null) {
            // New edits on top of an undecided recovery offer cannot be persisted anywhere without
            // destroying the decision boundary. Honest failure: callers keep the membership/copy,
            // and the user resolves the recovery first.
            // 未决恢复之上的新编辑无法在不破坏决策边界的情况下持久化。诚实失败：调用方保留成员/副本，
            // 用户先处理恢复。
            return CompletableFuture.completedFuture(false);
        }
        if (state.resetting != null) return CompletableFuture.completedFuture(false);
        if (state.saving != null && !state.saving.isDone()) return state.saving;
        if (state.persisting != null && !state.persisting.isDone()) {
            if (state.pendingRecovery != null && !state.pendingRecovery.isDone()) return state.pendingRecovery;
            CompletableFuture<Boolean> pending = new CompletableFuture<>();
            state.pendingRecovery = pending;
            MinecraftServer server = owner;
            state.persisting.whenComplete((success, failure) -> server.execute(() -> {
                state.pendingRecovery = null;
                try {
                    if (state.world != null) {
                        flushWorld(state.world.world()); foldWorldMutations(state); captureLiveState(state);
                    }
                    CompletableFuture<Boolean> next = persistDraftAsync(state);
                    if (next == null) pending.complete(false);
                    else next.whenComplete((saved, error) -> {
                        if (error == null) pending.complete(saved); else pending.completeExceptionally(error);
                    });
                } catch (IOException | RuntimeException error) { pending.completeExceptionally(error); }
            }));
            return pending;
        }
        // Freeze map topology only; immutable encoded payloads are shared with COW storage.
        long generation = state.editGeneration;
        NbtCompound root = document(state);
        root.put("Ledger", MapEditChangeLedger.snapshot(Identifier.of(state.mapId)));
        root.putLong("BaseSavedAt", state.savedAt);
        Path file = recoveryPath(currentStore, state.mapId);
        state.lastPersistTryTick = tickCount;
        CompletableFuture<Boolean> outcome = new CompletableFuture<>();
        state.persisting = outcome;
        CompletableFuture.runAsync(() -> {
            try {
                    writeDraft(file, root);
                    state.persistedGeneration = Math.max(state.persistedGeneration, generation);
                outcome.complete(true);
            } catch (IOException error) {
                SparkDLC.LOGGER.error("Could not persist the editing draft of {}", state.mapId, error);
                outcome.complete(false);
            }
        }, executor);
        return outcome;
    }

    private static Map<String, Optional<byte[]>> deepCopyMutations(Map<String, Optional<byte[]>> source) {
        Map<String, Optional<byte[]>> copy = new LinkedHashMap<>();
        // Payload arrays are privately owned immutable encodings: COW writes replace them wholesale.
        // Detach topology only, so autosave/save/stats/publication can coexist without N full-map clones.
        copy.putAll(source);
        return copy;
    }

    // =============================================================================================
    // Overlay archive: baseline entries overlaid with draft mutations
    // =============================================================================================

    /**
     * Read-only view of baseline ∪ mutations. Closing is a deliberate no-op: the baseline pin is
     * owned by the editing session, which releases it exactly once when the session is discarded.
     */
    static final class OverlayArchive implements SlimeTemplateStore.Archive {
        private volatile SlimeTemplateStore.Archive baseline;
        private final Map<String, Optional<byte[]>> overlay;
        private final Set<String> entries;

        OverlayArchive(SlimeTemplateStore.Archive baseline, Map<String, Optional<byte[]>> overlay) {
            this(baseline, overlay, false);
        }

        private OverlayArchive(SlimeTemplateStore.Archive baseline, Map<String, Optional<byte[]>> overlay, boolean owned) {
            this.baseline = baseline;
            this.overlay = new LinkedHashMap<>();
            for (var entry : overlay.entrySet()) {
                this.overlay.put(entry.getKey(), owned ? entry.getValue() : entry.getValue().map(byte[]::clone));
            }
            TreeSet<String> union = new TreeSet<>(baseline.entries());
            for (var entry : overlay.entrySet()) {
                if (entry.getValue().isPresent()) union.add(entry.getKey());
                else union.remove(entry.getKey());
            }
            this.entries = Collections.unmodifiableSet(union);
        }

        // Drain in-flight baseline reads before the session releases the previous archive.
        // 发布后，等正在读取旧基线的 IO 线程退出，再由会话关闭旧归档。写时复制层继续覆盖已改动的记录。
        private synchronized void rebase(SlimeTemplateStore.Archive replacement) {
            baseline = replacement;
        }

        @Override public String revision() { return baseline.revision(); }
        @Override public String mapId() { return baseline.mapId(); }
        @Override public Set<String> entries() { return entries; }

        @Override
        public byte[] read(String entry) throws IOException {
            Optional<byte[]> mutated = overlay.get(entry);
            if (mutated != null) {
                if (mutated.isEmpty()) throw new NoSuchFileException(entry);
                return mutated.get().clone();
            }
            if (!entries.contains(entry)) throw new NoSuchFileException(entry);
            synchronized (this) {
                return baseline.read(entry);
            }
        }

        @Override public void close() { }
    }
}
