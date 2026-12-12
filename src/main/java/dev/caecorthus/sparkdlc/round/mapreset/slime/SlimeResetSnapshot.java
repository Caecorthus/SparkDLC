package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeResetChunkStorageAccessor;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeResetEntityManagerAccessor;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeResetEntityStorageAccessor;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeResetPoiStorageAccessor;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeResetStateManagerAccessor;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerWorldAccessor;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ServerEntityManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateManager;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.storage.ChunkDataAccess;
import net.minecraft.world.storage.ChunkPosKeyedStorage;
import net.minecraft.world.storage.EntityChunkDataAccess;
import net.minecraft.world.storage.NbtScannable;
import net.minecraft.world.storage.StorageIoWorker;
import org.jetbrains.annotations.Nullable;

/**
 * The reset pipeline's budgeted replacement for the monolithic {@code entityManager.flush() +
 * world.save()} stall: a server-thread state machine that persists exactly what the live editing
 * copy diverged in — dirty resident chunks through the native per-chunk save, entity chunks
 * through the native {@code trySave} (empty pass-through consumer, never an unload), POI sections
 * through the native {@code saveChunk}, and dirty persistent states through detached NBT payloads
 * encoded and written on the given IO executor. Nothing is ever joined on the server thread: the
 * native storage workers flush through {@code completeAll} futures and the answer of
 * {@link #step(long)} stays {@code false} until every write and the instance health check settled.
 * 重置管线对整体 {@code entityManager.flush() + world.save()} 停顿的受预算替代：一台服务端线程状态机，
 * 只持久化活动编辑副本真正分叉的内容——脏的已驻留区块走原生逐区块保存、实体区块走原生 {@code trySave}
 * （空的直传回调，绝不卸载实体）、POI 分段走原生 {@code saveChunk}、脏持久状态以分离的 NBT 负载在给定
 * IO 执行器上编码写入。服务端线程绝不 join：原生存储工作线程经 {@code completeAll} future 冲刷，
 * {@link #step(long)} 在全部写入与实例健康检查结算前一直返回 {@code false}。
 *
 * <p>Threading: the constructor and {@link #step(long)} run on the server thread and only capture
 * the small native references they need; live {@code ServerWorld}/{@code Entity}/
 * {@code PersistentState} objects never reach the IO executor — only owned, detached NBT payloads
 * do. The caller freezes the copy before the first {@code step}: no edit may mutate blocks,
 * entities, POI or saved data afterwards, which is what makes the per-unit saves a consistent
 * point-in-time snapshot. {@link #restoreDirty()} runs on the server thread before unfreezing on
 * the failure path and re-marks everything this snapshot consumed, so a later retry or the
 * ordinary shutdown save loses nothing.
 * 线程约束：构造与 {@link #step(long)} 在服务端线程运行，只捕获所需的小型原生引用；活的
 * {@code ServerWorld}/{@code Entity}/{@code PersistentState} 对象绝不进入 IO 执行器——只有自有的、
 * 已分离的 NBT 负载会。调用方在首次 {@code step} 前冻结副本：此后任何编辑不得再改动方块、实体、POI
 * 或保存数据，逐单元保存因此构成一致的时点快照。{@link #restoreDirty()} 在失败路径解冻前于服务端线程
 * 运行，把本快照已消费的一切重新置脏，后续重试或普通关服保存不会丢失任何内容。
 */
public final class SlimeResetSnapshot {
    private static final String PHASE_ENTITIES = "entities";
    private static final String PHASE_CHUNKS = "chunks";
    private static final String PHASE_POI = "poi";
    private static final String PHASE_STATES = "states";
    private static final String PHASE_BARRIER = "barrier";
    private static final String PHASE_DONE = "done";
    private static final String PHASE_FAILED = "failed";

    private final NativeSlimeWorld instance;
    private final ServerWorld world;
    private final Executor io;
    private final ServerEntityManager<Entity> entityManager;
    private final SlimeResetChunkStorageAccessor chunks;
    private final SlimeResetEntityManagerAccessor<Entity> entities;
    private final SlimeResetPoiStorageAccessor poi;
    private final SlimeResetStateManagerAccessor states;
    private final PointOfInterestStorage poiStorage;
    private final PersistentStateManager stateManager;
    private final net.minecraft.registry.RegistryWrapper.WrapperLookup registryLookup;
    private final SlimeWorldData.Storage savedData;

    // ---- entity channel: mirrors ServerEntityManager.save() without the blocking flush ----
    private final LongOpenHashSet entityInFlight = new LongOpenHashSet();
    private final LongOpenHashSet entityFinished = new LongOpenHashSet();
    private final LongArrayFIFOQueue entityQueue = new LongArrayFIFOQueue();
    private final LongArrayFIFOQueue entityRetry = new LongArrayFIFOQueue();
    private boolean entityScanDone;
    private boolean entitiesDrained;

    // ---- terrain channel: dirty resident full chunks through the native per-chunk save ----
    private final List<ChunkHolder> chunkScan = new ArrayList<>();
    private final ArrayDeque<ChunkHolder> chunkQueue = new ArrayDeque<>();
    private final Set<Long> chunkCounted = new HashSet<>();
    private final List<WorldChunk> savedChunks = new ArrayList<>();
    private boolean chunkScanDone;
    private boolean chunkRescanDone;
    private boolean chunksDone;

    // ---- POI channel: unsaved sections grouped per chunk through the native saveChunk ----
    private final ArrayDeque<Long> poiQueue = new ArrayDeque<>();
    private final LongOpenHashSet poiCountedChunks = new LongOpenHashSet();
    private final LongList poiSavedSections = new LongArrayList();
    private boolean poiRescanDone;
    private boolean poiDone;

    // ---- persistent-state channel: dirty states only, encoded and written off-thread ----
    private final ArrayDeque<Map.Entry<String, PersistentState>> stateQueue = new ArrayDeque<>();
    private final Set<String> stateCounted = new HashSet<>();
    private final List<Map.Entry<String, PersistentState>> savedStates = new ArrayList<>();
    private boolean stateScanDone;
    private boolean stateRescanDone;
    private boolean statesDone;

    private final List<CompletableFuture<?>> writeFutures = new ArrayList<>();
    private final CompletableFuture<Void> barrierResult = new CompletableFuture<>();
    private volatile @Nullable CompletableFuture<Void> barrierChain;
    private volatile @Nullable IOException failure;
    private volatile boolean done;
    private volatile long completed;
    private volatile long total;
    private int unitsThisStep;

    /**
     * Server thread: captures the small native references the stepping needs. Nothing is scanned,
     * serialized or written here — that is what {@link #step(long)} is for. {@code io} receives
     * only owned byte/NBT payloads (gzip encoding of detached persistent-state roots) and the
     * final instance health check; it is never handed a live Minecraft object.
     * 服务端线程：捕获分步所需的小型原生引用。这里不扫描、不序列化、不写入——那是 {@link #step(long)}
     * 的职责。{@code io} 只接收自有字节/NBT 负载（已分离持久状态根的 gzip 编码）与最终的实例健康检查；
     * 绝不把活的 Minecraft 对象交给它。
     */
    @SuppressWarnings("unchecked")
    public SlimeResetSnapshot(NativeSlimeWorld instance, Executor io) {
        this.instance = instance;
        this.io = io;
        this.world = instance.world();
        this.entityManager = ((SlimeServerWorldAccessor) world).sparkdlc$getEntityManager();
        this.chunks = (SlimeResetChunkStorageAccessor) world.getChunkManager().chunkLoadingManager;
        this.entities = (SlimeResetEntityManagerAccessor<Entity>) (Object) entityManager;
        this.poiStorage = world.getPointOfInterestStorage();
        this.poi = (SlimeResetPoiStorageAccessor) poiStorage;
        this.stateManager = world.getPersistentStateManager();
        this.states = (SlimeResetStateManagerAccessor) stateManager;
        this.registryLookup = world.getRegistryManager();
        this.savedData = instance.savedData();
    }

    /**
     * Server thread: advances the snapshot within {@code budgetNanos} of its own work, then
     * returns. Returns {@code true} only when every channel drained, every native storage worker
     * flushed and the instance health check passed — never by joining an unfinished future. One
     * unit of work (one chunk, one entity position, one POI chunk, one state) is indivisible and
     * may exceed the budget on its own; the budget governs how many units one step performs.
     * Scan passes over the holder list are bounded, one-shot events outside the unit budget.
     * 服务端线程：在 {@code budgetNanos} 的自有工作预算内推进快照然后返回。仅当每个通道排空、每个原生
     * 存储工作线程冲刷完毕且实例健康检查通过时才返回 {@code true}——绝不靠 join 未完成的 future。
     * 一个工作单元（一个区块、一个实体位置、一个 POI 区块、一个状态）不可拆分，自身可能超过预算；
     * 预算约束的是一次 step 处理多少个单元。对持有者列表的扫描是有界的单次事件，不占单元预算。
     *
     * @throws IOException when any native save fails, the storage layout is unexpected, or the
     *         write/health barrier settles exceptionally — the snapshot fails closed and
     *         {@link #restoreDirty()} must run before the copy unfreezes.
     */
    public boolean step(long budgetNanos) throws IOException {
        if (done) return true;
        IOException failed = failure;
        if (failed != null) throw failed;
        long deadline = System.nanoTime() + budgetNanos;
        unitsThisStep = 0;
        try {
            // Frozen worlds still tick their entity manager through the freeze mixin; ticking here
            // as well keeps entity reads settling even when the caller drives steps faster than
            // world ticks, exactly as the blocking flush drained the same queue.
            entityManager.tick();
            seedEntitiesOnce();
            processEntities(deadline);
            processChunks(deadline);
            processPoi(deadline);
            processStates(deadline);
            if (entitiesDrained && chunksDone && poiDone && statesDone) buildBarrierOnce();
            return checkBarrier();
        } catch (IOException error) {
            failure = error;
            barrierResult.completeExceptionally(error);
            throw error;
        } catch (RuntimeException error) {
            IOException wrapped = new IOException("Slime reset snapshot failed on the server thread", error);
            failure = wrapped;
            barrierResult.completeExceptionally(wrapped);
            throw wrapped;
        }
    }

    /** Units of work completed so far — chunks, entity positions, POI chunks and states resolved. */
    public long completed() { return completed; }

    /**
     * Units of work discovered so far. The total grows while channels keep discovering stragglers
     * (entity reads settling, late-loaded dirty chunks, POI sections appearing with chunk loads);
     * it is stable once {@link #step} enters the barrier phase.
     */
    public long total() { return total; }

    /** The earliest unfinished channel, or {@code barrier}/{@code done}/{@code failed}. */
    public String phase() {
        if (failure != null) return PHASE_FAILED;
        if (done) return PHASE_DONE;
        if (!entitiesDrained) return PHASE_ENTITIES;
        if (!chunksDone) return PHASE_CHUNKS;
        if (!poiDone) return PHASE_POI;
        if (!statesDone) return PHASE_STATES;
        return PHASE_BARRIER;
    }

    /**
     * Settles when every write this snapshot started and the instance health check finished —
     * exceptionally when anything failed. Never null; it simply stays incomplete until the
     * barrier phase exists. Callers must never join it on the server thread.
     */
    public CompletableFuture<Void> barrier() { return barrierResult; }

    /**
     * Server thread, failure path before unfreezing: re-marks every chunk and persistent state
     * whose dirty flag a save consumed and re-adds every POI section {@code saveChunk} removed,
     * so the live world keeps its unsaved-work bookkeeping and a retry — or the ordinary shutdown
     * save — persists what this snapshot could not. Idempotent: re-marking what is already dirty
     * changes nothing, and entity chunks carry no dirty flag at all (a retried {@code trySave}
     * rewrites them wholesale). / 服务端线程，解冻前的失败路径：把保存已消费脏标记的每个区块与持久状态
     * 重新置脏，并把 {@code saveChunk} 移除的每个 POI 分段重新加回，活动世界因此保留其未保存工作簿记，
     * 重试——或普通关服保存——仍能持久化本快照未能完成的内容。幂等：给已经脏的对象再次置脏没有影响；
     * 实体区块本来就没有脏标记（重试的 {@code trySave} 会整体重写它们）。
     */
    public void restoreDirty() {
        for (WorldChunk chunk : savedChunks) chunk.setNeedsSaving(true);
        for (Map.Entry<String, PersistentState> entry : savedStates) {
            PersistentState state = entry.getValue();
            if (state != null) state.setDirty(true);
        }
        LongLinkedOpenHashSet unsaved = poi.sparkdlc$resetUnsavedSections();
        for (long section : poiSavedSections) {
            if (!unsaved.contains(section)) unsaved.add(section);
        }
    }

    private boolean budgetExceeded(long deadline) {
        return unitsThisStep > 0 && System.nanoTime() >= deadline;
    }

    // =============================================================================================
    // Entities — ServerEntityManager.save() spread over ticks instead of flush()'s blocking loop
    // =============================================================================================

    /**
     * Beyond {@code getLoadedChunks()} (cache positions plus LOADED chunks — which already covers
     * every entity instantiated in the world, including ones whose chunk status is still FRESH or
     * PENDING, because tracking sections appear in the cache the moment an entity is added), the
     * initial seeding offers every chunk-holder position once. Positions the manager does not
     * track resolve trivially on their first {@code trySave} — matching the native empty-list/no-op
     * semantics — while positions still reading schedule that read and retry, so freshly added
     * entities can never be missed regardless of their chunk's managed status.
     */
    private void seedEntitiesOnce() {
        if (entityScanDone) return;
        entityScanDone = true;
        for (ChunkHolder holder : chunks.sparkdlc$resetChunks()) {
            long position = holder.getPos().toLong();
            if (entityFinished.contains(position) || entityInFlight.contains(position)) continue;
            entityInFlight.add(position);
            entityQueue.enqueue(position);
            total++;
        }
    }

    private void scanEntities() {
        LongSet loaded = entities.sparkdlc$resetLoadedChunks();
        for (long position : loaded) {
            if (entityFinished.contains(position) || entityInFlight.contains(position)) continue;
            entityInFlight.add(position);
            entityQueue.enqueue(position);
            total++;
        }
    }

    private void processEntities(long deadline) throws IOException {
        if (entitiesDrained) return;
        while (!entityRetry.isEmpty()) entityQueue.enqueue(entityRetry.dequeueLong());
        scanEntities();
        while (!entityQueue.isEmpty()) {
            if (budgetExceeded(deadline)) return;
            long position = entityQueue.dequeueLong();
            unitsThisStep++;
            boolean saved;
            try {
                // The empty pass-through consumer mirrors ServerEntityManager.save(): entities are
                // written with their passengers through the native ChunkDataAccess and never unloaded.
                saved = entities.sparkdlc$resetSaveEntities(position, entity -> { });
            } catch (Throwable error) {
                throw new IOException("Native entity save failed for chunk " + new ChunkPos(position), error);
            }
            if (saved) {
                entityInFlight.remove(position);
                entityFinished.add(position);
                completed++;
            } else {
                // PENDING read in flight, or FRESH scheduling one: retry next step instead of
                // busy-looping inside this one — the entityManager tick settles the read meanwhile.
                entityRetry.enqueue(position);
            }
        }
        if (entityRetry.isEmpty()) {
            // Queue empty after a scan that discovered nothing new: no managed position is left
            // unwritten and no unloaded read can still materialize entities this snapshot missed.
            entitiesDrained = true;
        }
    }

    // =============================================================================================
    // Terrain — dirty resident full chunks through the native per-chunk save, throttle skipped
    // =============================================================================================

    private void processChunks(long deadline) throws IOException {
        if (chunksDone) return;
        if (!chunkScanDone) {
            chunkScanDone = true;
            for (ChunkHolder holder : chunks.sparkdlc$resetChunks()) chunkScan.add(holder);
        }
        while (!chunkScan.isEmpty()) {
            ChunkHolder holder = chunkScan.remove(chunkScan.size() - 1);
            considerChunk(holder);
            if (!chunkScan.isEmpty() && budgetExceeded(deadline)) return;
        }
        while (!chunkQueue.isEmpty()) {
            if (budgetExceeded(deadline)) return;
            ChunkHolder holder = chunkQueue.poll();
            unitsThisStep++;
            saveChunk(holder);
        }
        if (chunkRescanDone) {
            chunksDone = true;
            return;
        }
        chunkRescanDone = true;
        // One final scan catches dirty full chunks that finished loading while earlier steps ran.
        // After it, freeze semantics guarantee nothing new can become dirty.
        boolean discovered = false;
        for (ChunkHolder holder : chunks.sparkdlc$resetChunks()) {
            long position = holder.getPos().toLong();
            if (chunkCounted.contains(position)) continue;
            if (considerChunk(holder)) discovered = true;
        }
        if (!discovered) chunksDone = true;
    }

    private boolean considerChunk(ChunkHolder holder) {
        long position = holder.getPos().toLong();
        if (chunkCounted.contains(position)) return false;
        if (!(holder.getLatest() instanceof WorldChunk chunk) || !chunk.needsSaving()) return false;
        chunkCounted.add(position);
        chunkQueue.add(holder);
        total++;
        return true;
    }

    private void saveChunk(ChunkHolder holder) throws IOException {
        if (!(holder.getLatest() instanceof WorldChunk chunk) || !chunk.needsSaving()) {
            // Nothing to write any more (already persisted by an earlier unit of this snapshot);
            // dirty proto chunks are deliberately not written — their content either belongs to
            // unfinished generation or reappears as a full chunk in the final scan.
            completed++;
            return;
        }
        if (!holder.isAccessible() || !holder.isSavable()) {
            // The same pre-check the native save(ChunkHolder) applies: a chunk the native pipeline
            // itself would refuse to write is resolved, not a failure.
            completed++;
            return;
        }
        // The record happens before the save: the native save consumes the dirty flag even on its
        // internal failure paths, and restoreDirty() must be able to hand it back.
        savedChunks.add(chunk);
        boolean saved;
        try {
            saved = chunks.sparkdlc$resetSave(chunk);
        } catch (Throwable error) {
            throw new IOException("Native chunk save failed for " + chunk.getPos(), error);
        }
        if (!saved) {
            // For a full (LEVELCHUNK) chunk the native save only returns false when serialization
            // or the write submission itself failed — the proto-chunk exclusions cannot apply.
            throw new IOException("Native chunk save refused dirty chunk " + chunk.getPos());
        }
        completed++;
    }

    // =============================================================================================
    // POI — unsaved sections grouped per chunk, written by the native saveChunk
    // =============================================================================================

    private void processPoi(long deadline) {
        if (poiDone) return;
        scanPoi();
        while (!poiQueue.isEmpty()) {
            if (budgetExceeded(deadline)) return;
            long position = poiQueue.poll();
            unitsThisStep++;
            ChunkPos chunkPos = new ChunkPos(position);
            // Record the chunk's sections before the native save consumes them; restoreDirty()
            // re-adds exactly these on the failure path.
            LongLinkedOpenHashSet unsaved = poi.sparkdlc$resetUnsavedSections();
            int bottom = world.getBottomSectionCoord();
            int top = world.getTopSectionCoord();
            for (int sectionY = bottom; sectionY < top; sectionY++) {
                long section = ChunkSectionPos.asLong(chunkPos.x, sectionY, chunkPos.z);
                if (unsaved.contains(section)) poiSavedSections.add(section);
            }
            try {
                poiStorage.saveChunk(chunkPos);
            } catch (Throwable error) {
                failure = new IOException("Native POI save failed for " + chunkPos, error);
                barrierResult.completeExceptionally(failure);
                throw new RuntimeException(failure);
            }
            completed++;
        }
        if (poiRescanDone) {
            poiDone = true;
            return;
        }
        poiRescanDone = true;
        scanPoi();
        if (poiQueue.isEmpty()) poiDone = true;
    }

    private void scanPoi() {
        // Sections belonging to one chunk collapse into a single native saveChunk unit; the copy
        // guards the iteration against the same-thread removal saveChunk performs.
        LongLinkedOpenHashSet unsaved = new LongLinkedOpenHashSet(poi.sparkdlc$resetUnsavedSections());
        for (long section : unsaved) {
            ChunkSectionPos pos = ChunkSectionPos.from(section);
            long chunk = ChunkPos.toLong(pos.getSectionX(), pos.getSectionZ());
            if (poiCountedChunks.contains(chunk)) continue;
            poiCountedChunks.add(chunk);
            poiQueue.add(chunk);
            total++;
        }
    }

    // =============================================================================================
    // Persistent states — dirty states only, detached on the server thread, encoded on IO
    // =============================================================================================

    private void processStates(long deadline) throws IOException {
        if (statesDone) return;
        if (!stateScanDone) {
            stateScanDone = true;
            scanStates();
        }
        while (!stateQueue.isEmpty()) {
            if (budgetExceeded(deadline)) return;
            Map.Entry<String, PersistentState> entry = stateQueue.poll();
            unitsThisStep++;
            captureState(entry);
        }
        if (stateRescanDone) {
            statesDone = true;
            return;
        }
        stateRescanDone = true;
        scanStates();
        if (stateQueue.isEmpty()) statesDone = true;
    }

    private void scanStates() {
        for (Map.Entry<String, PersistentState> entry : states.sparkdlc$resetStates().entrySet()) {
            PersistentState state = entry.getValue();
            if (state == null || !state.isDirty() || stateCounted.contains(entry.getKey())) continue;
            stateCounted.add(entry.getKey());
            stateQueue.add(entry);
            total++;
        }
    }

    private void captureState(Map.Entry<String, PersistentState> entry) throws IOException {
        PersistentState state = entry.getValue();
        try {
            // writeNbt fills the passed compound per the vanilla contract; the defensive copy keeps
            // the payload owned even if a modded state returns shared structure. The detached root
            // — and nothing else — crosses to the IO executor.
            NbtCompound data = state.writeNbt(new NbtCompound(), registryLookup);
            NbtCompound root = new NbtCompound();
            root.put("data", data.copy());
            NbtHelper.putDataVersion(root);
            // Consumed exactly where the vanilla save consumes it; restoreDirty() hands it back.
            state.setDirty(false);
            savedStates.add(entry);
            CompletableFuture<Void> write = new CompletableFuture<>();
            writeFutures.add(write);
            try {
                io.execute(() -> writeStatePayload(entry.getKey(), root, write));
            } catch (RuntimeException rejected) {
                write.completeExceptionally(rejected);
                throw new IOException("The IO executor rejected a persistent-state write", rejected);
            }
            completed++;
        } catch (IOException error) {
            throw error;
        } catch (Throwable error) {
            throw new IOException("Detaching persistent state '" + entry.getKey() + "' failed", error);
        }
    }

    private void writeStatePayload(String id, NbtCompound root, CompletableFuture<Void> write) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            NbtIo.writeCompressed(root, output);
            savedData.write(id + ".dat", output.toByteArray());
            write.complete(null);
        } catch (Throwable error) {
            savedData.recordFailure(error);
            write.completeExceptionally(error);
        }
    }

    // =============================================================================================
    // Barrier — completeAll futures never joined on the server thread, health check on IO
    // =============================================================================================

    private void buildBarrierOnce() throws IOException {
        if (barrierChain != null) return;
        List<CompletableFuture<?>> parts = new ArrayList<>(writeFutures);
        NbtScannable worker = world.getChunkManager().chunkLoadingManager.getWorker();
        if (!(worker instanceof StorageIoWorker storageWorker)) {
            throw new IOException("Unexpected chunk storage worker; the durability barrier cannot be proven");
        }
        parts.add(storageWorker.completeAll(true));
        ChunkDataAccess<Entity> dataAccess = entities.sparkdlc$resetEntityData();
        if (!(dataAccess instanceof EntityChunkDataAccess entityAccess)) {
            throw new IOException("Unexpected entity storage; the durability barrier cannot be proven");
        }
        ChunkPosKeyedStorage entityStorage =
                ((SlimeResetEntityStorageAccessor) entityAccess).sparkdlc$resetStorage();
        parts.add(entityStorage.completeAll(false));
        parts.add(poi.sparkdlc$resetStorage().completeAll(false));
        CompletableFuture<Void> chain = CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new))
                .thenRunAsync(() -> {
                    try {
                        instance.checkHealthy();
                    } catch (Throwable error) {
                        throw new CompletionException(error);
                    }
                }, io);
        chain.whenComplete((value, error) -> {
            if (error == null) barrierResult.complete(null);
            else barrierResult.completeExceptionally(error);
        });
        barrierChain = chain;
    }

    private boolean checkBarrier() throws IOException {
        CompletableFuture<Void> chain = barrierChain;
        if (chain == null) return false;
        if (!chain.isDone()) return false;
        if (chain.isCompletedExceptionally()) {
            Throwable cause;
            try {
                chain.join();
                cause = null;
            } catch (CompletionException error) {
                cause = error.getCause() == null ? error : error.getCause();
            }
            IOException error = cause instanceof IOException io ? io
                    : new IOException("The Slime reset snapshot write barrier failed", cause);
            failure = error;
            throw error;
        }
        done = true;
        return true;
    }
}
