package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Retires the on-disk terrain payload of a source dimension whose content already lives in the
 * published template — the only copy matches and editors ever use. The flow is deliberately
 * two-staged and never deletes anything while the server is ticking, and every deletion decision
 * is chained to mechanical evidence rather than documentation:
 *
 * <ol>
 *   <li>{@link #inspect} verifies the template (every entry hash-verified), computes which source
 *   files are covered by it — and then proves the template independently usable: on the server
 *   thread it creates a match copy and an editing copy straight from the template archive
 *   (never touching the source directory as an input), reads the configured spawn chunk through
 *   the template-backed storage and closes both copies cleanly. The evidence is recorded against
 *   the exact template revision.</li>
 *   <li>{@link #schedule} repeats the whole verification including the runtime probe, pins the
 *   probed template revision and persists a manifest of every deletion candidate (path, size,
 *   mtime, SHA-256). Online deletion never happens.</li>
 *   <li>At a safe point — {@link #executePendingPreBoot} before any world is created
 *   ({@code SERVER_STARTING} fires at the head of {@code setupServer}, before
 *   {@code createWorlds}) or {@link #executePendingPostShutdown} after every world was saved and
 *   closed ({@code SERVER_STOPPED} fires at the end of {@code shutdown}, after the world close
 *   loop) — the job re-verifies the template is byte-identical to the pinned revision,
 *   re-verifies coverage, re-checks the manifest against the current bytes and only then deletes.
 *   A template republished since scheduling, a drifted file or any verification failure keeps
 *   every original file and records the error.</li>
 * </ol>
 *
 * <p>Deletions are per-file and conservative: a region file with even one uncovered chunk record
 * is kept whole, unknown files are never touched, and the logical dimension directory itself plus
 * the retired marker survive. A retired source blocks template capture ({@link #captureForbidden})
 * so empty terrain can never overwrite the good template, and import recovery never
 * re-materializes it.
 * 源维度地形载荷的退役：内容已在已发布模板中——比赛与编辑唯一使用的副本。流程分两阶段、服务器走刻
 * 期间绝不删除，且每个删除决定都链到机械证据而非文字说明：inspect 除模板哈希核验与覆盖计算外，
 * 还在服务器线程用模板归档独立创建比赛副本与编辑副本（绝不以源目录为输入）、经模板支撑存储读取
 * 配置出生点区块并干净关闭，证据钉在精确模板 revision 上；schedule 重做全部核验并持久化删除候选的
 * manifest（路径/大小/mtime/SHA-256）；安全点执行时复核模板字节与 revision 未变、重验覆盖、对照
 * manifest 重核当前字节后才删除。任何模板重发布、文件漂移或核验失败都保留全部原文件并记录错误。
 */
public final class SourceMapRetirement {

    /** Ownership marker written into a retired source directory: the payload is gone on purpose. */
    public static final String RETIRED_MARKER = ".sparkdlc-source-retired";
    /** Module-private registry of retirement jobs: world/sparkdlc/source-retirements.dat. */
    public static final String REGISTRY_FILE = "sparkdlc/source-retirements.dat";
    private static final String REGISTRY_FORMAT = "sparkdlc-source-retirements";
    private static final int REGISTRY_VERSION = 2;
    private static final Pattern MCA_FILE = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private static final Pattern MCC_FILE = Pattern.compile("c\\.(-?\\d+)\\.(-?\\d+)\\.mcc");

    public enum JobState { PENDING, RETIRED, FAILED }

    /** One persisted deletion candidate: the schedule-time identity of the file's bytes. */
    public record ManifestEntry(String relativePath, long size, long mtimeMillis, String sha256) {
    }

    /** One persisted retirement job. */
    public record Job(Identifier map, JobState state, String revision, long scheduledAt,
                      int deletedFiles, long deletedBytes, @Nullable String failure,
                      List<ManifestEntry> manifest) {
        /** Convenience for callers that predate manifests: an empty manifest never validates. */
        Job(Identifier map, JobState state, String revision, long scheduledAt,
            int deletedFiles, long deletedBytes, @Nullable String failure) {
            this(map, state, revision, scheduledAt, deletedFiles, deletedBytes, failure, List.of());
        }
    }

    /** One file the verification proved redundant, with its size in bytes. */
    public record DeletableFile(Path path, long bytes) {
    }

    /** One file the verification deliberately keeps, with the reason. */
    public record KeptFile(Path path, String reason) {
    }

    /**
     * The outcome of verifying one source directory against its template. {@code deletable}
     * files are redundant coverage-wise: every chunk record and data asset they hold exists
     * inside the hash-verified template. {@code kept} files stay behind untouched.
     */
    public record Plan(List<DeletableFile> deletable, List<KeptFile> kept, List<Path> symlinks,
                       List<String> notes, int templateEntries, long templateBytes,
                       long deletableBytes) {
    }

    /**
     * The mechanical proof that the template alone boots the map: a match copy and an editing
     * copy were created from the template archive on the server thread, the configured spawn
     * chunk was read through the template-backed storage, and both copies closed cleanly —
     * the source directory was never an input. {@code detail} carries the failure when not ok.
     */
    public record ProbeResult(boolean ok, int chunksVerified, @Nullable String detail) {
    }

    /** The read-only inspection result behind the maintenance UI. */
    public record Inspection(Identifier map, boolean templateVerified, int templateEntries,
                             long templateBytes, int deletableFiles, long deletableBytes,
                             List<String> blocking, List<String> notes, boolean alreadyRetired,
                             @Nullable String failure, @Nullable String revision,
                             @Nullable ProbeResult probe) {
        /** The byte total the maintenance protocol reports: payload bytes that would be reclaimed. */
        public long bytes() {
            return deletableBytes;
        }

        public boolean blocked() {
            return !blocking.isEmpty() || failure != null;
        }
    }

    private static final Object REGISTRY_LOCK = new Object();
    private static final Map<Identifier, Job> JOBS = new LinkedHashMap<>();
    private static @Nullable MinecraftServer registryOwner;
    private static volatile @Nullable ExecutorService worker;

    private SourceMapRetirement() {
    }

    private static ExecutorService worker() {
        ExecutorService current = worker;
        if (current == null) {
            synchronized (SourceMapRetirement.class) {
                current = worker;
                if (current == null) {
                    // One daemon thread for every heavy verification: retirement work must never
                    // ride the server thread, and a daemon never holds the JVM hostage.
                    current = Executors.newSingleThreadExecutor(task -> {
                        Thread thread = new Thread(task, "SparkDLC source retirement");
                        thread.setDaemon(true);
                        thread.setPriority(Thread.MIN_PRIORITY);
                        return thread;
                    });
                    worker = current;
                }
            }
        }
        return current;
    }

    // =============================================================================================
    // Registry persistence (gzip + atomic rename, mirroring the import catalog)
    // =============================================================================================

    private static Path registryPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(REGISTRY_FILE);
    }

    /** Loads the job registry of this server's save once per server instance. */
    private static void ensureLoaded(MinecraftServer server) {
        synchronized (REGISTRY_LOCK) {
            if (registryOwner == server) {
                return;
            }
            registryOwner = server;
            JOBS.clear();
            Path file = registryPath(server);
            if (!Files.isRegularFile(file)) {
                return;
            }
            try {
                NbtCompound root = NbtIo.readCompressed(file, NbtSizeTracker.ofUnlimitedBytes());
                if (root == null || !REGISTRY_FORMAT.equals(root.getString("Format"))) {
                    SparkDLC.LOGGER.warn("Ignoring unrecognized source retirement registry {}", file);
                    return;
                }
                NbtList entries = root.getList("Entries", NbtElement.COMPOUND_TYPE);
                for (int i = 0; i < entries.size(); i++) {
                    NbtCompound tag = entries.getCompound(i);
                    Identifier id = Identifier.tryParse(tag.getString("Map"));
                    if (id == null) {
                        continue;
                    }
                    JobState state;
                    try {
                        state = JobState.valueOf(tag.getString("State"));
                    } catch (IllegalArgumentException unknown) {
                        state = JobState.FAILED;
                    }
                    List<ManifestEntry> manifest = new ArrayList<>();
                    for (NbtElement element : tag.getList("Manifest", NbtElement.COMPOUND_TYPE)) {
                        NbtCompound entry = (NbtCompound) element;
                        manifest.add(new ManifestEntry(entry.getString("Path"), entry.getLong("Size"),
                                entry.getLong("Mtime"), entry.getString("Sha256")));
                    }
                    JOBS.put(id, new Job(id, state, tag.getString("Revision"), tag.getLong("ScheduledAt"),
                            tag.getInt("DeletedFiles"), tag.getLong("DeletedBytes"),
                            tag.contains("Failure", NbtElement.STRING_TYPE) ? tag.getString("Failure") : null,
                            List.copyOf(manifest)));
                }
            } catch (IOException error) {
                SparkDLC.LOGGER.error("Could not read the source retirement registry {}; jobs stay inert", file, error);
            }
        }
    }

    private static void saveRegistry(MinecraftServer server) throws IOException {
        NbtCompound root = new NbtCompound();
        root.putString("Format", REGISTRY_FORMAT);
        root.putInt("Version", REGISTRY_VERSION);
        NbtList entries = new NbtList();
        synchronized (REGISTRY_LOCK) {
            for (Job job : JOBS.values()) {
                NbtCompound tag = new NbtCompound();
                tag.putString("Map", job.map.toString());
                tag.putString("State", job.state.name());
                tag.putString("Revision", job.revision);
                tag.putLong("ScheduledAt", job.scheduledAt);
                tag.putInt("DeletedFiles", job.deletedFiles);
                tag.putLong("DeletedBytes", job.deletedBytes);
                if (job.failure != null) {
                    tag.putString("Failure", job.failure);
                }
                NbtList manifest = new NbtList();
                for (ManifestEntry entry : job.manifest) {
                    NbtCompound item = new NbtCompound();
                    item.putString("Path", entry.relativePath);
                    item.putLong("Size", entry.size);
                    item.putLong("Mtime", entry.mtimeMillis);
                    item.putString("Sha256", entry.sha256);
                    manifest.add(item);
                }
                tag.put("Manifest", manifest);
                entries.add(tag);
            }
        }
        Path file = registryPath(server);
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        NbtIo.writeCompressed(root, temp);
        try {
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException notAtomic) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void putJob(MinecraftServer server, Job job) {
        synchronized (REGISTRY_LOCK) {
            JOBS.put(job.map, job);
        }
        try {
            saveRegistry(server);
        } catch (IOException error) {
            SparkDLC.LOGGER.error("Could not persist the source retirement registry; the job of {} is memory-only",
                    job.map, error);
        }
    }

    private static @Nullable Job job(MinecraftServer server, Identifier map) {
        ensureLoaded(server);
        synchronized (REGISTRY_LOCK) {
            return JOBS.get(map);
        }
    }

    /** Every known job, for status surfaces. */
    public static List<Job> jobs(MinecraftServer server) {
        ensureLoaded(server);
        synchronized (REGISTRY_LOCK) {
            return List.copyOf(JOBS.values());
        }
    }

    // =============================================================================================
    // Path resolution and guard queries (cheap; server thread safe)
    // =============================================================================================

    /** The canonical dimension directory vanilla computes for one key — pure path arithmetic. */
    private static Path worldDirOf(MinecraftServer server, Identifier map) {
        return ((SlimeServerAccessor) server).sparkdlc$getSession()
                .getWorldDirectory(RegistryKey.of(RegistryKeys.WORLD, map)).toAbsolutePath().normalize();
    }

    private static Path saveRoot(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize();
    }

    /**
     * Whether the source is retired: its durable marker exists or the registry says the job
     * completed. Cheap enough for the server thread; used by import recovery to never
     * re-materialize retired terrain.
     */
    public static boolean isRetired(MinecraftServer server, Identifier map) {
        Job job = job(server, map);
        if (job != null && job.state == JobState.RETIRED) {
            return true;
        }
        return Files.isRegularFile(worldDirOf(server, map).resolve(RETIRED_MARKER), LinkOption.NOFOLLOW_LINKS);
    }

    /**
     * Whether any retirement job exists for the source that has not cleanly completed. A
     * partially deleted payload is just as unfit for capture as a fully retired one — template
     * captures must refuse both.
     */
    public static boolean hasIncompleteRetirement(MinecraftServer server, Identifier map) {
        Job job = job(server, map);
        return job != null && job.state != JobState.RETIRED;
    }

    /**
     * The single capture guard the map lifecycle must consult: retired sources and sources with
     * a pending or failed retirement both forbid {@code SlimeMaps.registerMap}'s automatic first
     * capture and {@code SlimeMaps.save} — the payload on disk is intentionally incomplete or
     * absent, so capturing it would overwrite the good template with empty terrain.
     */
    public static boolean captureForbidden(MinecraftServer server, Identifier map) {
        return isRetired(server, map) || hasIncompleteRetirement(server, map);
    }

    // =============================================================================================
    // Blocking probes — captured on the server thread before any worker IO
    // =============================================================================================

    /** Live-runtime probes the server thread must capture for the worker. */
    private record RuntimeState(boolean editorCopyActive, boolean matchRuntimeActive,
                                boolean publishInFlight, boolean importing,
                                boolean playersInSource, boolean sourceLoaded) {
    }

    private static RuntimeState runtimeState(MinecraftServer server, Identifier map) {
        RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, map);
        NativeSlimeWorld instance = NativeSlimeWorld.forSource(key);
        ServerWorld sourceWorld = server.getWorld(key);
        return new RuntimeState(
                instance != null && instance.editor(),
                instance != null && !instance.editor(),
                SlimeMapEdits.publishInFlight(map),
                SlimeMapImports.isImporting(map),
                sourceWorld != null && !sourceWorld.getPlayers().isEmpty(),
                sourceWorld != null);
    }

    /** Narrow structural copy of {@link RuntimeState} plus the snapshot probe, for pure tests. */
    record RuntimeStateProbe(boolean editorCopyActive, boolean matchRuntimeActive,
                             boolean publishInFlight, boolean importing, boolean snapshotInFlight,
                             boolean playersInSource) {
    }

    /**
     * Pure blocking-reason evaluation, so every refusal is unit-testable. Returns the blocking
     * reasons of one inspection: vanilla dimensions, active runtimes, in-flight writes and
     * players inside the source — never content deltas, which are the administrator's informed
     * choice.
     */
    static List<String> blockingReasons(boolean vanillaDimension, boolean alreadyRetired,
                                        RuntimeStateProbe probe) {
        List<String> reasons = new ArrayList<>();
        if (vanillaDimension) {
            reasons.add("vanilla_dimension: the overworld, nether and end are shared infrastructure and never retire");
        }
        if (alreadyRetired) {
            reasons.add("already_retired: the source payload is already retired");
        }
        if (probe.editorCopyActive) {
            reasons.add("active_editor: an editing copy of this map is live");
        }
        if (probe.matchRuntimeActive) {
            reasons.add("active_match: a match runtime copy of this map exists");
        }
        if (probe.publishInFlight) {
            reasons.add("publish_in_flight: a template publication is in flight for this map");
        }
        if (probe.importing) {
            reasons.add("import_in_pipeline: this map is currently being imported");
        }
        if (probe.snapshotInFlight) {
            reasons.add("snapshot_in_flight: a template capture is reading the source right now");
        }
        if (probe.playersInSource) {
            reasons.add("players_in_source: players are inside the source dimension right now");
        }
        return reasons;
    }

    private static boolean isVanillaDimension(Identifier map) {
        return World.OVERWORLD.getValue().equals(map) || World.NETHER.getValue().equals(map)
                || World.END.getValue().equals(map);
    }

    private static String relativize(Path base, Path file) {
        try {
            return base.relativize(file).toString().replace('\\', '/');
        } catch (IllegalArgumentException unrelated) {
            return file.toString();
        }
    }

    /**
     * The directory-traversal guard: the resolved dimension directory must stay inside the save's
     * {@code dimensions/<namespace>} tree and must not escape through {@code ..} segments. The
     * save root itself is the overworld's directory — only the overworld id may resolve there;
     * a foreign id collapsing onto the root (for example {@code wathe:../..}) is an escape
     * attempt aimed at the shared world and is refused.
     */
    static @Nullable String checkPathContainment(Path saveRoot, Path worldDir, Identifier map) {
        Path normalizedRoot = saveRoot.toAbsolutePath().normalize();
        Path normalizedDir = worldDir.toAbsolutePath().normalize();
        if (normalizedDir.equals(normalizedRoot)) {
            return Identifier.of("minecraft", "overworld").equals(map) ? null
                    : "path_escape: the dimension path resolves onto the save root, which is the shared overworld";
        }
        Path dimensions = normalizedRoot.resolve("dimensions").resolve(map.getNamespace()).normalize();
        if (!normalizedDir.startsWith(dimensions)) {
            return "path_escape: the dimension directory " + normalizedDir
                    + " escapes the save's dimensions tree";
        }
        Path relative = dimensions.relativize(normalizedDir);
        for (Path segment : relative) {
            if (segment.toString().equals("..")) {
                return "path_escape: the dimension path contains a parent reference";
            }
        }
        if (!normalizedDir.equals(dimensions.resolve(map.getPath()).normalize())) {
            return "path_mismatch: the resolved directory does not match the dimension id";
        }
        return null;
    }

    // =============================================================================================
    // The runtime probe: mechanical proof the template alone boots the map (server thread)
    // =============================================================================================

    /**
     * Creates a match copy and an editing copy straight from freshly opened template archives,
     * verifies identity and readable configuration, reads the configured spawn chunk through the
     * template-backed storage and closes both copies — sequentially, so at most one instance is
     * live at a time. Must run on the server thread: world creation is a server-thread operation
     * by design. The source directory is never an input to anything here.
     *
     * <p>Both archives must still carry {@code expectedRevision}: a template republished between
     * the worker verification and this probe is evidence of a race with active map editing, and
     * the probe refuses rather than validating bytes the inspection never saw.
     */
    private static ProbeResult runtimeProbe(MinecraftServer server, Identifier map, ServerWorld sourceWorld,
                                            SlimeTemplateStore store, String expectedRevision) {
        int chunksVerified = 0;
        // Copy one: the match runtime.
        try {
            SlimeTemplateStore.Archive matchArchive = store.open(map.toString());
            NativeSlimeWorld match = null;
            try {
                if (!expectedRevision.equals(matchArchive.revision())) {
                    throw new IOException("the template was republished during verification ("
                            + expectedRevision + " verified, now " + matchArchive.revision()
                            + "); re-inspect and re-schedule");
                }
                match = NativeSlimeWorld.create(sourceWorld, matchArchive);
                chunksVerified += verifyProbeCopy(server, map, match, firstRegionEntry(matchArchive));
            } finally {
                closeProbeInstance(match);
                if (match == null) {
                    closeQuietly(matchArchive);
                }
            }
        } catch (Throwable failure) {
            return new ProbeResult(false, chunksVerified, "match copy: " + describe(failure));
        }
        // Copy two: the editing runtime.
        try {
            SlimeTemplateStore.Archive editorArchive = store.open(map.toString());
            NativeSlimeWorld editor = null;
            try {
                if (!expectedRevision.equals(editorArchive.revision())) {
                    throw new IOException("the template was republished during verification ("
                            + expectedRevision + " verified, now " + editorArchive.revision()
                            + "); re-inspect and re-schedule");
                }
                editor = NativeSlimeWorld.createEditor(sourceWorld, editorArchive);
                if (!editor.editor()) {
                    throw new IOException("the editing copy did not materialize as an editor runtime");
                }
                chunksVerified += verifyProbeCopy(server, map, editor, firstRegionEntry(editorArchive));
            } finally {
                closeProbeInstance(editor);
                if (editor == null) {
                    closeQuietly(editorArchive);
                }
            }
        } catch (Throwable failure) {
            return new ProbeResult(false, chunksVerified, "editor copy: " + describe(failure));
        }
        return new ProbeResult(true, chunksVerified, null);
    }

    private static String describe(Throwable failure) {
        return failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
    }

    private static void closeQuietly(SlimeTemplateStore.Archive archive) {
        try {
            archive.close();
        } catch (IOException error) {
            SparkDLC.LOGGER.warn("Could not close a probe template archive", error);
        }
    }

    private static void closeProbeInstance(@Nullable NativeSlimeWorld instance) throws IOException {
        if (instance != null) {
            instance.close();
        }
    }

    /** The first region chunk entry of one archive, or null for payload-less templates. */
    private static @Nullable String firstRegionEntry(SlimeTemplateStore.Archive archive) {
        for (String entryName : archive.entries()) {
            if (SlimeSourceWorldIO.parseEntryChunkPos("region", entryName) != null) {
                return entryName;
            }
        }
        return null;
    }

    /**
     * Verifies one probe copy: the runtime resolves to the probed source key, its wathe
     * configuration is readable, and — when the template carries chunk payload — the configured
     * spawn chunk actually reads through the template-backed storage. Reading through
     * {@link SlimeChunkIo#find} exercises exactly the copy-on-write mount a live round uses, so
     * the bytes returned can only come from the template archive, never from the source
     * directory. {@code firstEntry} comes from the same revision-checked archive the copy was
     * created from, so the probe never mixes evidence across revisions.
     */
    private static int verifyProbeCopy(MinecraftServer server, Identifier map, NativeSlimeWorld instance,
                                       @Nullable String firstEntry)
            throws IOException {
        RegistryKey<World> expectedKey = RegistryKey.of(RegistryKeys.WORLD, map);
        if (!NativeSlimeWorld.sourceKey(instance.world().getRegistryKey()).equals(expectedKey)) {
            throw new IOException("probe copy resolves to the wrong source key: "
                    + instance.world().getRegistryKey().getValue());
        }
        ServerWorld world = instance.world();
        var variables = MapVariablesWorldComponent.KEY.get(world);
        // Reading both wathe components is the configuration check: unreadable data throws here,
        // long before anything deletes the original terrain.
        MapEnhancementsWorldComponent.KEY.get(world).getRoomCount();
        // The spawn chunk: the absolute match spawn when configured, otherwise the first chunk
        // entry the template carries. A template with chunk payload but no readable spawn chunk
        // fails the probe — bytes that cannot be read cannot host a round.
        if (firstEntry == null) {
            return 0; // a payload-less template: creation itself is the whole verification
        }
        ChunkPos probe;
        var spawn = variables.getSpawnPos();
        if (spawn != null) {
            probe = new ChunkPos(BlockPos.ofFloored(spawn.pos.x, spawn.pos.y, spawn.pos.z));
        } else {
            probe = SlimeSourceWorldIO.parseEntryChunkPos("region", firstEntry);
        }
        SlimeChunkIo.ChunkStorage storage = SlimeChunkIo.find(instance.directory().resolve("region"));
        if (storage == null) {
            throw new IOException("probe copy has no template-backed region storage mounted");
        }
        NbtCompound chunk = storage.read(probe);
        if (chunk == null) {
            throw new IOException("the spawn chunk " + probe.x + "," + probe.z
                    + " does not read through the template-backed storage");
        }
        if (chunk.getInt("xPos") != probe.x || chunk.getInt("zPos") != probe.z) {
            throw new IOException("the template spawn chunk carries a different position");
        }
        // Exercise vanilla's actual block/biome/entity decode without generating neighbouring
        // chunks or adding tickets. The probe owns this world's POI and lighting storage.
        var decoded = net.minecraft.world.ChunkSerializer.deserialize(world,
                world.getChunkManager().getPointOfInterestStorage(),
                new net.minecraft.world.storage.StorageKey("sparkdlc-retirement-probe", world.getRegistryKey(), "region"),
                probe, chunk);
        if (!decoded.getStatus().isAtLeast(net.minecraft.world.chunk.ChunkStatus.FULL)) {
            throw new IOException("the template spawn chunk is not a complete playable chunk");
        }
        return 1;
    }

    /**
     * Runs the probe on the server thread from whatever thread calls this: the heavy verification
     * finished on the worker, then the creation chain executes inside {@code server.execute} —
     * exactly where production creates runtime copies. Before creating anything the live runtime
     * signals are re-captured: an editor copy, a match runtime, an in-flight import or publish or
     * players inside the source appearing between the worker scan and this probe refuse it —
     * unverifiable means refused. The future completes with the probe result; it never completes
     * exceptionally for probe-internal failures, which are evidence data (a failed probe blocks
     * the retirement, it does not crash the pipeline).
     */
    private static CompletableFuture<ProbeResult> probeOnServerThread(MinecraftServer server, Identifier map,
                                                                      SlimeTemplateStore store,
                                                                      String expectedRevision) {
        CompletableFuture<ProbeResult> result = new CompletableFuture<>();
        server.execute(() -> {
            try {
                RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, map);
                ServerWorld sourceWorld = server.getWorld(key);
                if (sourceWorld == null) {
                    result.complete(new ProbeResult(false, 0,
                            "the source dimension is not loaded; independent boot cannot be verified"));
                    return;
                }
                // Re-qualify against live runtime mutations: the worker captured its runtime
                // state before IO that may have taken seconds. The snapshot probe is not repeated
                // here — acquiring the storage lock could stall a tick behind a long capture;
                // any capture started during verification rewrites the region files, which the
                // manifest hash check refuses before deletion. The check runs strictly before the
                // copies are created, so the probe copies themselves never satisfy it.
                RuntimeState live = runtimeState(server, map);
                List<String> liveBlocking = blockingReasons(false, false, new RuntimeStateProbe(
                        live.editorCopyActive, live.matchRuntimeActive, live.publishInFlight,
                        live.importing, false, live.playersInSource));
                if (!liveBlocking.isEmpty()) {
                    result.complete(new ProbeResult(false, 0,
                            "the runtime went live during verification: " + String.join(", ", liveBlocking)));
                    return;
                }
                result.complete(runtimeProbe(server, map, sourceWorld, store, expectedRevision));
            } catch (Throwable failure) {
                result.complete(new ProbeResult(false, 0, describe(failure)));
            }
        });
        // The probe task only runs while the server ticks; a server stopping mid-verification
        // would otherwise leave this future pending forever and hang the pipeline. A timed-out
        // probe is evidence of unverifiability — it blocks the retirement like any probe failure.
        return result.completeOnTimeout(new ProbeResult(false, 0,
                "the probe never ran within 120 seconds (server stopping?); independent boot is unverified"),
                120, java.util.concurrent.TimeUnit.SECONDS);
    }

    // =============================================================================================
    // Verification and deletion planning (server-independent; unit-tested directly)
    // =============================================================================================

    /**
     * Verifies the whole template of {@code mapId} — every entry is read once, which forces the
     * archive's per-entry hash verification — and computes which files of {@code worldDir} are
     * redundant. Read-only, server-independent, safe on any worker thread.
     *
     * <p>Coverage rule: a region file is deletable only when every chunk record its location
     * header reserves exists as a template entry; oversized-chunk externals ({@code .mcc}) follow
     * their region file and their own entry; {@code data/**} files follow the metadata's
     * {@code AssetPaths} map. Everything else — unknown files, partial coverage, unreadable
     * content — is kept and reported. Symlinks inside the world directory are collected, never
     * followed.
     */
    public static Plan verifyAndPlan(Path worldDir, SlimeTemplateStore.Archive archive, String mapId)
            throws IOException {
        byte[] metadataBytes = archive.read(SlimeSourceWorldIO.METADATA_ENTRY);
        NbtCompound metadata = SlimeNbt.decode(metadataBytes);
        if (!mapId.equals(metadata.getString("MapId"))) {
            throw new IOException("template identity mismatch: the container claims "
                    + metadata.getString("MapId") + " but " + mapId + " was inspected");
        }

        // Full hash verification of every entry: read() decompresses and verifies per entry.
        int templateEntries = 0;
        long templateBytes = 0;
        for (String entryName : archive.entries()) {
            templateBytes += archive.read(entryName).length;
            templateEntries++;
        }

        // Asset coverage: AssetPaths maps entry -> relative data path; invert it.
        Map<String, String> dataCoverage = new LinkedHashMap<>();
        NbtCompound assetPaths = metadata.getCompound("AssetPaths");
        for (String entryName : assetPaths.getKeys()) {
            String relative = assetPaths.getString(entryName);
            if (archive.has(entryName)) {
                dataCoverage.put(relative, entryName);
            }
        }

        List<DeletableFile> deletable = new ArrayList<>();
        List<KeptFile> kept = new ArrayList<>();
        List<Path> symlinks = new ArrayList<>();
        List<String> notes = new ArrayList<>();

        if (!Files.exists(worldDir, LinkOption.NOFOLLOW_LINKS)) {
            notes.add("source_absent: the dimension directory does not exist; there is no payload to delete");
            return new Plan(deletable, kept, symlinks, notes, templateEntries, templateBytes, 0);
        }
        if (Files.isSymbolicLink(worldDir)) {
            symlinks.add(worldDir);
            return new Plan(deletable, kept, symlinks, notes, templateEntries, templateBytes, 0);
        }

        for (String channel : SlimeChunkIo.CHANNELS) {
            scanChannel(worldDir, channel, archive, deletable, kept, symlinks, notes);
        }
        scanDataAssets(worldDir, dataCoverage, deletable, kept, symlinks, notes);
        scanForeignTopLevel(worldDir, symlinks, notes);

        long deletableBytes = 0;
        for (DeletableFile file : deletable) {
            deletableBytes += file.bytes;
        }
        return new Plan(deletable, kept, symlinks, notes, templateEntries, templateBytes, deletableBytes);
    }

    private static void scanChannel(Path worldDir, String channel, SlimeTemplateStore.Archive archive,
                                    List<DeletableFile> deletable, List<KeptFile> kept, List<Path> symlinks,
                                    List<String> notes) throws IOException {
        Path channelDir = worldDir.resolve(channel);
        if (!Files.exists(channelDir, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        if (Files.isSymbolicLink(channelDir) || !Files.isDirectory(channelDir, LinkOption.NOFOLLOW_LINKS)) {
            symlinks.add(channelDir);
            return;
        }
        List<Path> files;
        try (Stream<Path> stream = Files.list(channelDir)) {
            files = stream.sorted().toList();
        }
        // Pass one classifies region files; oversized-chunk externals follow their region file,
        // which is only known after every region file of this channel is classified.
        Map<Path, Boolean> regionDeletable = new LinkedHashMap<>();
        List<Path> externals = new ArrayList<>();
        for (Path file : files) {
            if (Files.isSymbolicLink(file)) {
                symlinks.add(file);
                continue;
            }
            String name = file.getFileName().toString();
            if (MCA_FILE.matcher(name).matches()) {
                regionDeletable.put(file, classifyRegionFile(file, channel, archive, kept));
            } else if (MCC_FILE.matcher(name).matches()) {
                externals.add(file);
            } else {
                long bytes = Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) ? Files.size(file) : 0;
                kept.add(new KeptFile(file, "unknown file in " + channel + " is never touched"));
                notes.add("kept_unknown: " + channel + "/" + name + " (" + bytes + " bytes) is not a native record");
            }
        }
        for (Map.Entry<Path, Boolean> region : regionDeletable.entrySet()) {
            if (region.getValue()) {
                deletable.add(new DeletableFile(region.getKey(), Files.size(region.getKey())));
            }
        }
        for (Path external : externals) {
            long bytes = Files.size(external);
            java.util.regex.Matcher matcher = MCC_FILE.matcher(external.getFileName().toString());
            if (!matcher.matches()) {
                continue;
            }
            int chunkX = Integer.parseInt(matcher.group(1));
            int chunkZ = Integer.parseInt(matcher.group(2));
            Path regionFile = external.resolveSibling(
                    "r." + (chunkX >> 5) + "." + (chunkZ >> 5) + ".mca");
            String entryName = SlimeChunkIo.entry(channel, new ChunkPos(chunkX, chunkZ));
            if (Boolean.TRUE.equals(regionDeletable.get(regionFile)) && archive.has(entryName)) {
                deletable.add(new DeletableFile(external, bytes));
            } else {
                kept.add(new KeptFile(external, "oversized chunk external without full template coverage"));
                notes.add("kept_external: " + channel + "/" + external.getFileName()
                        + " stays because its region file or chunk entry is not fully covered");
            }
        }
    }

    /**
     * Whether every chunk record of one region file exists in the template. Zero-length files
     * hold no records at all and are trivially redundant; truncated or corrupt headers are
     * verification failures — the file is kept and the inspection reports the failure.
     */
    private static boolean classifyRegionFile(Path file, String channel, SlimeTemplateStore.Archive archive,
                                              List<KeptFile> kept) throws IOException {
        int[] regionCoords = SlimeMapSnapshot.parseRegionFileName(file.getFileName().toString());
        if (regionCoords == null) {
            kept.add(new KeptFile(file, "unparseable region file name"));
            return false;
        }
        boolean[] expected = SlimeMapSnapshot.readExpectedSlots(file);
        if (expected == null) {
            return true; // zero-length placeholder: no records exist at all
        }
        int regionX = regionCoords[0];
        int regionZ = regionCoords[1];
        int uncovered = 0;
        int covered = 0;
        for (int localX = 0; localX < 32; localX++) {
            for (int localZ = 0; localZ < 32; localZ++) {
                if (!expected[localX + localZ * 32]) {
                    continue;
                }
                ChunkPos pos = new ChunkPos(regionX * 32 + localX, regionZ * 32 + localZ);
                if (archive.has(SlimeChunkIo.entry(channel, pos))) {
                    covered++;
                } else {
                    uncovered++;
                }
            }
        }
        if (uncovered > 0) {
            kept.add(new KeptFile(file, uncovered + " chunk record(s) have no template entry"
                    + (covered > 0 ? " (" + covered + " covered)" : "")));
            return false;
        }
        return true;
    }

    private static void scanDataAssets(Path worldDir, Map<String, String> dataCoverage,
                                       List<DeletableFile> deletable, List<KeptFile> kept, List<Path> symlinks,
                                       List<String> notes) throws IOException {
        Path dataDir = worldDir.resolve("data");
        if (!Files.exists(dataDir, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        if (Files.isSymbolicLink(dataDir) || !Files.isDirectory(dataDir, LinkOption.NOFOLLOW_LINKS)) {
            symlinks.add(dataDir);
            return;
        }
        List<Path> files;
        try (Stream<Path> stream = Files.walk(dataDir)) {
            files = stream.sorted().toList();
        }
        for (Path file : files) {
            if (file.equals(dataDir)) {
                continue;
            }
            if (Files.isSymbolicLink(file)) {
                symlinks.add(file);
                continue;
            }
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                continue; // plain directories only organize the tree
            }
            String relative = "data/" + dataDir.relativize(file).toString().replace('\\', '/');
            String entry = dataCoverage.get(relative);
            if (entry != null) {
                deletable.add(new DeletableFile(file, Files.size(file)));
            } else {
                kept.add(new KeptFile(file, "data file without a template asset mapping"));
                notes.add("kept_data: " + relative + " has no AssetPaths entry in the template;"
                        + " it stays behind as a possible mod-local dependency");
            }
        }
    }

    private static void scanForeignTopLevel(Path worldDir, List<Path> symlinks, List<String> notes)
            throws IOException {
        List<Path> entries;
        try (Stream<Path> stream = Files.list(worldDir)) {
            entries = stream.sorted().toList();
        }
        for (Path entry : entries) {
            String name = entry.getFileName().toString();
            if (Files.isSymbolicLink(entry)) {
                symlinks.add(entry);
                continue;
            }
            if (SlimeChunkIo.CHANNELS.contains(name) || name.equals("data") || name.equals(RETIRED_MARKER)) {
                continue;
            }
            // Foreign top-level content (mod dimension folders, stray files) is never part of the
            // deletion set; it is reported so the administrator knows what stays behind.
            notes.add("kept_foreign: " + name + " is not native map payload and stays untouched");
        }
    }

    // =============================================================================================
    // Manifest: the schedule-time identity of every deletion candidate's bytes
    // =============================================================================================

    /** Hashes one file for the manifest. Package-visible for the regression tests. */
    static String sha256(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IOException("SHA-256 is unavailable", impossible);
        }
        try (InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /**
     * Builds the manifest of one deletion plan: path (relative to the world directory), size,
     * modification time and SHA-256 of every candidate. Execution always compares the content hash,
     * even when size and modification time are unchanged; the timestamp remains audit metadata.
     */
    static List<ManifestEntry> manifestOf(Path worldDir, Plan plan) throws IOException {
        List<ManifestEntry> manifest = new ArrayList<>();
        for (DeletableFile file : plan.deletable) {
            long mtime = Files.getLastModifiedTime(file.path, LinkOption.NOFOLLOW_LINKS).toMillis();
            manifest.add(new ManifestEntry(relativize(worldDir, file.path), file.bytes,
                    mtime, sha256(file.path)));
        }
        return manifest;
    }

    /**
     * Re-verifies the manifest against the current bytes on disk. Returns null when every entry
     * still matches in size and SHA-256, and a failure description otherwise. Timestamps can be
     * unchanged after a rapid rewrite; deletion therefore always checks the captured content hash.
     * Missing files are tolerated so crash-interrupted executions can resume safely.
     */
    static @Nullable String verifyManifest(Path worldDir, List<ManifestEntry> manifest) {
        if (manifest.isEmpty()) {
            return "the job carries no manifest; refusing to guess what was verified";
        }
        for (ManifestEntry entry : manifest) {
            Path file = worldDir.resolve(entry.relativePath).normalize();
            if (!file.startsWith(worldDir)) {
                return "manifest entry escapes the world directory: " + entry.relativePath;
            }
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                continue; // already deleted by an interrupted earlier pass: nothing left to lose
            }
            try {
                long size = Files.size(file);
                if (size == entry.size && sha256(file).equals(entry.sha256)) {
                    continue;
                }
                return "source file drifted since scheduling: " + entry.relativePath
                        + (size == entry.size ? " (SHA-256 mismatch; file size unchanged)"
                        : " (size " + entry.size + "→" + size + ")");
            } catch (IOException error) {
                return "manifest verification could not read " + entry.relativePath + ": " + error.getMessage();
            }
        }
        return null;
    }

    /**
     * Restricts one fresh execution-time plan to manifest-verified candidates: anything the
     * schedule-time verification never hashed stays behind, no matter how well it seems covered
     * now — unverified paths are refused by default, never assumed safe.
     */
    static Plan restrictToManifest(Path worldDir, Plan fresh, List<ManifestEntry> manifest) {
        Map<String, ManifestEntry> pinned = new LinkedHashMap<>();
        for (ManifestEntry entry : manifest) {
            pinned.put(entry.relativePath, entry);
        }
        List<DeletableFile> deletable = new ArrayList<>();
        for (DeletableFile file : fresh.deletable) {
            if (pinned.containsKey(relativize(worldDir, file.path))) {
                deletable.add(file);
            }
        }
        long bytes = 0;
        for (DeletableFile file : deletable) {
            bytes += file.bytes;
        }
        return new Plan(deletable, fresh.kept, fresh.symlinks, fresh.notes,
                fresh.templateEntries, fresh.templateBytes, bytes);
    }

    // =============================================================================================
    // Inspection and scheduling — the verification pipeline shared by both
    // =============================================================================================

    /** The worker-stage outcome before the server-thread probe runs. */
    private record WorkerVerdict(List<String> blocking, List<String> notes, @Nullable Plan plan,
                                 @Nullable String revision, boolean templateVerified,
                                 @Nullable String failure, boolean alreadyPending) {
    }

    /**
     * The shared verification pipeline: worker-heavy scan first, then the runtime probe back on
     * the server thread, then the final assembly on the worker again. {@code forSchedule} pins
     * the revision and persists the job plus its manifest instead of just reporting.
     */
    private static CompletableFuture<Inspection> verifyPipeline(MinecraftServer server, Identifier map,
                                                                boolean forSchedule) {
        RuntimeState runtime = runtimeState(server, map);
        boolean vanillaDimension = isVanillaDimension(map);
        boolean alreadyRetired = isRetired(server, map);
        Path worldDir = worldDirOf(server, map);
        Path root = saveRoot(server);
        CompletableFuture<Inspection> result = new CompletableFuture<>();
        worker().execute(() -> {
            WorkerVerdict verdict = workerVerify(server, map, worldDir, root, runtime,
                    vanillaDimension, alreadyRetired);
            if (verdict.plan == null || !verdict.blocking.isEmpty() || verdict.failure != null) {
                result.complete(assemble(server, map, verdict, null, forSchedule, worldDir));
                return;
            }
            // The mechanical proof: independent boot from the template, back on the server thread.
            SlimeTemplateStore store = new SlimeTemplateStore(root.resolve("sparkdlc/slime-templates"));
            probeOnServerThread(server, map, store, verdict.revision).whenComplete((probe, probeFailure) ->
                    worker().execute(() -> {
                        ProbeResult evidence = probe != null ? probe
                                : new ProbeResult(false, 0, probeFailure == null ? "probe crashed" : describe(probeFailure));
                        result.complete(assemble(server, map, verdict, evidence, forSchedule, worldDir));
                    }));
        });
        return result;
    }

    /** The worker half of the verification: snapshot probe, paths, template hashes, coverage. */
    private static WorkerVerdict workerVerify(MinecraftServer server, Identifier map, Path worldDir, Path root,
                                              RuntimeState runtime, boolean vanillaDimension, boolean alreadyRetired) {
        List<String> blocking = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        // The snapshot probe is interactive: a capture in flight makes coverage a moving target.
        // It runs here on the worker because acquiring the lock briefly is how we detect it, and
        // doing that on the server thread could stall a tick behind a 30-second capture.
        boolean snapshotInFlight;
        SlimeChunkIo.SnapshotLock probe = null;
        try {
            probe = SlimeChunkIo.lockSource(worldDir);
            snapshotInFlight = false;
        } catch (IOException locked) {
            snapshotInFlight = true;
        } finally {
            if (probe != null) {
                probe.close();
            }
        }
        blocking.addAll(blockingReasons(vanillaDimension, alreadyRetired, new RuntimeStateProbe(
                runtime.editorCopyActive, runtime.matchRuntimeActive, runtime.publishInFlight,
                runtime.importing, snapshotInFlight, runtime.playersInSource)));
        Job existing = job(server, map);
        boolean alreadyPending = existing != null && existing.state == JobState.PENDING;
        if (existing != null && existing.state != JobState.RETIRED) {
            notes.add("existing_job: a retirement job is already " + existing.state.name().toLowerCase(java.util.Locale.ROOT)
                    + " for this source" + (existing.failure != null ? " (" + existing.failure + ")" : ""));
        }
        String pathProblem = checkPathContainment(root, worldDir, map);
        if (pathProblem != null) {
            blocking.add(pathProblem);
        }
        if (!runtime.sourceLoaded) {
            // The runtime probe cannot prove independent boot without the source world: copies
            // are keyed off it. Unverifiable means refused, never assumed safe.
            blocking.add("source_unloaded: the source dimension is not loaded; independent boot cannot be verified");
        }
        SlimeTemplateStore store = new SlimeTemplateStore(root.resolve("sparkdlc/slime-templates"));
        try {
            if (!store.exists(map.toString())) {
                blocking.add("template_missing: no published template exists for " + map);
                return new WorkerVerdict(blocking, notes, null, null, false, null, alreadyPending);
            }
            String revision;
            Plan plan;
            try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
                revision = archive.revision();
                plan = verifyAndPlan(worldDir, archive, map.toString());
            }
            for (Path symlink : plan.symlinks) {
                blocking.add("symlink: refusing redirected world data at " + relativize(worldDir, symlink));
            }
            notes.addAll(plan.notes);
            return new WorkerVerdict(blocking, notes, plan, revision, true, null, alreadyPending);
        } catch (IOException error) {
            return new WorkerVerdict(blocking, notes, null, null, false,
                    error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(), alreadyPending);
        }
    }

    /** Assembles the inspection — and, for scheduling, pins the evidence into a persisted job. */
    private static Inspection assemble(MinecraftServer server, Identifier map, WorkerVerdict verdict,
                                       @Nullable ProbeResult probe, boolean forSchedule, Path worldDir) {
        List<String> blocking = new ArrayList<>(verdict.blocking);
        List<String> notes = new ArrayList<>(verdict.notes);
        if (probe != null) {
            if (probe.ok()) {
                notes.add("runtime_probe: template independently booted a match copy and an editing copy"
                        + (probe.chunksVerified() > 0 ? "; " + probe.chunksVerified() + " spawn chunk(s) read"
                        + " through template-backed storage" : " (payload-less template; creation-only)"));
            } else {
                blocking.add("runtime_probe_failed: the template cannot independently boot the map — " + probe.detail());
            }
        }
        int deletableFiles = verdict.plan == null ? 0 : verdict.plan.deletable.size();
        long deletableBytes = verdict.plan == null ? 0 : verdict.plan.deletableBytes;
        int templateEntries = verdict.plan == null ? 0 : verdict.plan.templateEntries;
        long templateBytes = verdict.plan == null ? 0 : verdict.plan.templateBytes;
        if (!forSchedule || !blocking.isEmpty() || verdict.failure != null || verdict.plan == null) {
            return new Inspection(map, verdict.templateVerified, templateEntries, templateBytes,
                    deletableFiles, deletableBytes, blocking, notes, isRetired(server, map),
                    verdict.failure, verdict.revision, probe);
        }
        if (verdict.alreadyPending) {
            notes.add("existing_job: a retirement is already scheduled for this source");
            return new Inspection(map, true, templateEntries, templateBytes, deletableFiles, deletableBytes,
                    List.of(), notes, isRetired(server, map), null, verdict.revision, probe);
        }
        // Everything verified: pin the probed revision and hash the deletion candidates into the
        // manifest. Hashing happens here on the worker; failures refuse the schedule outright.
        // First, the last qualification: the live template must still be exactly the revision the
        // worker verified and the probe booted — a republish during verification makes every
        // verdict stale, so the schedule fails closed. (Heavy file hashing is fine on the worker.)
        try {
            SlimeTemplateStore liveStore = new SlimeTemplateStore(
                    saveRoot(server).resolve("sparkdlc/slime-templates"));
            java.util.Optional<SlimeTemplateStore.Published> live = liveStore.published(map.toString());
            if (live.isEmpty() || !verdict.revision.equals(live.get().revision())) {
                return new Inspection(map, true, templateEntries, templateBytes, 0, 0,
                        List.of("template_republished: the template changed during verification ("
                                + verdict.revision + " verified, now "
                                + (live.map(SlimeTemplateStore.Published::revision).orElse("missing"))
                                + "); re-inspect and re-schedule"),
                        notes, isRetired(server, map), null, verdict.revision, probe);
            }
        } catch (IOException error) {
            return new Inspection(map, true, templateEntries, templateBytes, 0, 0,
                    List.of("template_unverifiable: the live template could not be re-read: " + error.getMessage()),
                    notes, isRetired(server, map), null, verdict.revision, probe);
        }
        try {
            List<ManifestEntry> manifest = manifestOf(worldDir, verdict.plan);
            putJob(server, new Job(map, JobState.PENDING, verdict.revision, System.currentTimeMillis(),
                    0, 0, null, List.copyOf(manifest)));
        } catch (IOException error) {
            return new Inspection(map, true, templateEntries, templateBytes, 0, 0,
                    List.of("manifest_failed: could not hash the deletion candidates: " + error.getMessage()),
                    notes, isRetired(server, map), null, verdict.revision, probe);
        }
        SparkDLC.LOGGER.info("Source retirement of {} scheduled at template revision {} ({} bytes reclaimable in"
                + " {} files, probe verified); it executes at the next shutdown or startup safe point",
                map, verdict.revision, deletableBytes, deletableFiles);
        return new Inspection(map, true, templateEntries, templateBytes, deletableFiles, deletableBytes,
                List.of(), notes, isRetired(server, map), null, verdict.revision, probe);
    }

    /**
     * Inspects one source for retirement, read-only. <b>Must be called on the server thread</b>:
     * the live-runtime probes are captured there consistently before the heavy verification moves
     * to the worker, and the runtime probe itself must return to the server thread for world
     * creation. The future completes with the inspection; IO failures land in
     * {@link Inspection#failure} rather than failing the future, so the UI can always render a
     * verdict. Fail-closed throughout: anything that cannot be verified blocks.
     */
    public static CompletableFuture<Inspection> inspect(MinecraftServer server, Identifier map) {
        if (!server.isOnThread()) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("retirement inspections must start on the server thread"));
        }
        return verifyPipeline(server, map, false);
    }

    /**
     * Schedules the retirement of one source after verifying it anew — including the runtime
     * probe. <b>Server thread only.</b> The confirmation must be the exact string form of the map
     * id — anything else fails the future without side effects. Only a clean verification with a
     * passed probe persists the job (pinned to the probed template revision, with the hashed
     * manifest); the deletion itself exclusively happens at the safe points, never online.
     */
    public static CompletableFuture<Inspection> schedule(MinecraftServer server, Identifier map,
                                                         @Nullable String confirmation) {
        if (!map.toString().equals(confirmation)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(
                    "retirement requires the exact map id as confirmation"));
        }
        if (!server.isOnThread()) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("retirement scheduling must start on the server thread"));
        }
        return verifyPipeline(server, map, true);
    }

    // =============================================================================================
    // Execution — safe points only, never while the server ticks
    // =============================================================================================

    /**
     * Executes every pending retirement before any world exists. Wire this to
     * {@code ServerLifecycleEvents.SERVER_STARTING}: the event fires at the head of
     * {@code setupServer}, before datapack dimensions are created, so no chunk storage of any
     * custom dimension is open yet. Vanilla dimensions never appear in jobs.
     */
    public static void executePendingPreBoot(MinecraftServer server) {
        executePending(server, "pre-boot");
    }

    /**
     * Executes every pending retirement after the server saved and closed all worlds. Wire this
     * to {@code ServerLifecycleEvents.SERVER_STOPPED}: at that point {@code shutdown()} has run
     * the world-close loop — every region-file handle of every dimension is closed. (The world
     * objects stay in the server's map afterwards, so handle presence is not a usable guard; the
     * lifecycle point itself is the guarantee.)
     */
    public static void executePendingPostShutdown(MinecraftServer server) {
        executePending(server, "post-shutdown");
    }

    private static void executePending(MinecraftServer server, String safePoint) {
        ensureLoaded(server);
        List<Job> pending;
        synchronized (REGISTRY_LOCK) {
            pending = JOBS.values().stream().filter(job -> job.state == JobState.PENDING).toList();
        }
        for (Job job : pending) {
            executeJob(server, job, safePoint);
        }
    }

    /**
     * One job at one safe point: the pinned revision must still be the template's revision, every
     * entry is hash-verified again (the template may have been republished or corrupted since
     * scheduling — both refuse), coverage is re-verified, the manifest is re-checked against the
     * current bytes, and only then are the manifest-verified files deleted one by one. Every step
     * is idempotent — files already deleted by a previous interrupted attempt simply do not
     * reappear, and coverage re-verification passes regardless. A verification or IO failure
     * marks the job FAILED, keeps every original file that could not be deleted and preserves
     * the error.
     */
    private static void executeJob(MinecraftServer server, Job job, String safePoint) {
        Identifier map = job.map;
        Path worldDir = worldDirOf(server, map);
        Path root = saveRoot(server);
        if (isVanillaDimension(map)) {
            failJob(server, job, "vanilla dimensions never retire");
            return;
        }
        String pathProblem = checkPathContainment(root, worldDir, map);
        if (pathProblem != null) {
            failJob(server, job, pathProblem);
            return;
        }
        Plan fresh;
        try {
            SlimeTemplateStore store = new SlimeTemplateStore(root.resolve("sparkdlc/slime-templates"));
            try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
                if (!job.revision.equals(archive.revision())) {
                    failJob(server, job, "the template changed since scheduling (" + job.revision
                            + " pinned, now " + archive.revision() + "); re-inspect and re-schedule");
                    return;
                }
                // verifyAndPlan reads every entry: the per-entry hashes of exactly the pinned
                // revision are re-verified before anything is deleted.
                fresh = verifyAndPlan(worldDir, archive, map.toString());
            }
        } catch (IOException error) {
            failJob(server, job, "verification failed at the " + safePoint + " safe point: " + error.getMessage());
            return;
        }
        if (!fresh.symlinks.isEmpty()) {
            failJob(server, job, "symbolic links appeared in the world directory: "
                    + relativize(worldDir, fresh.symlinks.get(0)));
            return;
        }
        String manifestProblem = verifyManifest(worldDir, job.manifest);
        if (manifestProblem != null) {
            failJob(server, job, manifestProblem);
            return;
        }
        Plan plan = restrictToManifest(worldDir, fresh, job.manifest);
        DeletionOutcome outcome = executePlannedDeletion(worldDir, plan, job);
        if (outcome.failure != null) {
            failJob(server, job, outcome.failure);
            return;
        }
        putJob(server, new Job(map, JobState.RETIRED, job.revision, job.scheduledAt,
                outcome.deletedFiles, outcome.deletedBytes, null, job.manifest));
        SparkDLC.LOGGER.info("Retired the source payload of {} at the {} safe point: {} files, {} bytes reclaimed;"
                + " the template remains the only terrain copy", map, safePoint, outcome.deletedFiles, outcome.deletedBytes);
    }

    private static void failJob(MinecraftServer server, Job job, String failure) {
        putJob(server, new Job(job.map, JobState.FAILED, job.revision, job.scheduledAt,
                job.deletedFiles, job.deletedBytes, failure, job.manifest));
        SparkDLC.LOGGER.error("Source retirement of {} failed: {}. The original files are preserved",
                job.map, failure);
    }

    /** The server-independent outcome of one deletion pass. */
    record DeletionOutcome(int deletedFiles, long deletedBytes, @Nullable String failure) {
    }

    /**
     * The server-independent deletion pass: deletes every verified file, writes the retired
     * marker last and never throws — failures land in the outcome with every original file that
     * could not be deleted preserved. Idempotent: files already deleted by an interrupted earlier
     * pass simply do not exist for {@code Files.deleteIfExists} to fail on.
     */
    static DeletionOutcome executePlannedDeletion(Path worldDir, Plan plan, Job job) {
        int deletedFiles = 0;
        long deletedBytes = 0;
        List<String> errors = new ArrayList<>();
        for (DeletableFile file : plan.deletable) {
            try {
                Files.deleteIfExists(file.path);
                deletedFiles++;
                deletedBytes += file.bytes;
            } catch (IOException error) {
                errors.add(file.path.getFileName() + ": " + error.getMessage());
            }
        }
        if (!errors.isEmpty()) {
            return new DeletionOutcome(deletedFiles, deletedBytes,
                    deletedFiles + " file(s) deleted but " + errors.size() + " could not be: " + errors.get(0)
                            + (errors.size() > 1 ? " (+" + (errors.size() - 1) + " more)" : ""));
        }
        try {
            writeRetiredMarker(worldDir, job);
        } catch (IOException error) {
            return new DeletionOutcome(deletedFiles, deletedBytes,
                    "payload deleted but the retired marker could not be written: " + error.getMessage());
        }
        return new DeletionOutcome(deletedFiles, deletedBytes, null);
    }

    private static void writeRetiredMarker(Path worldDir, Job job) throws IOException {
        Files.createDirectories(worldDir);
        Path marker = worldDir.resolve(RETIRED_MARKER);
        String content = job.map + "\n" + job.revision + "\n" + job.scheduledAt + "\n";
        Path temp = marker.resolveSibling(RETIRED_MARKER + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        try {
            Files.move(temp, marker, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException notAtomic) {
            Files.move(temp, marker, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // =============================================================================================
    // Test seams
    // =============================================================================================

    /** Clears the in-memory registry cache; tests use this to isolate saves. */
    static void resetForTests() {
        synchronized (REGISTRY_LOCK) {
            registryOwner = null;
            JOBS.clear();
        }
    }
}
