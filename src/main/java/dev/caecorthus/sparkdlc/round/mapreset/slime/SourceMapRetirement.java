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
import java.util.Set;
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
 * <p>{@link #retireNow} performs the same verification and executes the deletion online instead:
 * the source world is saved and closed first, the final manifest is hashed over the stable
 * post-close disk state and durably persisted before the first byte disappears, and the retired
 * dimension then simply does not exist — it is never recreated, because matches and editors boot
 * template copies on demand. The safe-point path stays as the crash-recovery and
 * explicit-schedule mechanism; both share every verification.
 *
 * <p>Deletions are per-file and conservative: a region file with even one uncovered chunk record
 * is kept whole, unknown files are never touched, emptied payload directories are reclaimed
 * bottom-up. Once the RETIRED record is durably persisted — the tombstone that carries the truth
 * — the controlled settlement removes what this implementation generated (the retired and
 * materialized markers, any post-deletion vanilla scaffolding of the pre-redesign recreation)
 * and finally the dimension root itself when nothing remains; unowned and pre-deletion files
 * always stay behind. A retired source blocks template capture ({@link #captureForbidden}) so
 * empty terrain can never overwrite the good template, and import recovery never re-materializes it.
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

    /**
     * The read-only inspection result behind the maintenance UI. {@code source} says whether the
     * files that would be deleted are still what the template was captured from; it is null when
     * the verification never got as far as comparing them.
     * 维护界面背后的只读检查结果。{@code source} 说明将被删除的文件是否仍是模板取材时的样子；核验没走到比较这一步时为 null。
     */
    public record Inspection(Identifier map, boolean templateVerified, int templateEntries,
                             long templateBytes, int deletableFiles, long deletableBytes,
                             List<String> blocking, List<String> notes, boolean alreadyRetired,
                             @Nullable String failure, @Nullable String revision,
                             @Nullable ProbeResult probe, @Nullable SlimeSourceManifest.Check source) {
        Inspection(Identifier map, boolean templateVerified, int templateEntries,
                   long templateBytes, int deletableFiles, long deletableBytes,
                   List<String> blocking, List<String> notes, boolean alreadyRetired,
                   @Nullable String failure, @Nullable String revision, @Nullable ProbeResult probe) {
            this(map, templateVerified, templateEntries, templateBytes, deletableFiles, deletableBytes,
                    blocking, notes, alreadyRetired, failure, revision, probe, null);
        }

        Inspection withSource(@Nullable SlimeSourceManifest.Check check) {
            return new Inspection(map, templateVerified, templateEntries, templateBytes, deletableFiles,
                    deletableBytes, blocking, notes, alreadyRetired, failure, revision, probe, check);
        }

        /**
         * What {@link #retireNow} and {@link #schedule} must be given to delete this source: see
         * {@link SourceMapRetirement#requiredConfirmation}.
         */
        public String requiredConfirmation() {
            return SourceMapRetirement.requiredConfirmation(map, source);
        }

        /** The byte total the maintenance protocol reports: payload bytes that would be reclaimed. */
        public long bytes() {
            return deletableBytes;
        }

        public boolean blocked() {
            return !blocking.isEmpty() || failure != null;
        }
    }

    /**
     * One row of the source-directory inventory: the honest disk state of one dimension id —
     * real measured bytes and file counts, whether the payload is retired, whether a published
     * template exists and whether the dimension is currently loaded as a world. {@code problem}
     * carries exceptional conditions only (unreadable directories, symlink intrusion): ordinary
     * states like a missing template or an absent directory are data, not problems. Entries for
     * ids that exist only in the registry or the job list simply report zero bytes.
     */
    public record SourceInfo(Identifier map, long bytes, int files, boolean retired,
                             boolean hasTemplate, boolean loaded, @Nullable String problem, boolean hasTerrain) {
        public SourceInfo(Identifier map, long bytes, int files, boolean retired,
                          boolean hasTemplate, boolean loaded, @Nullable String problem) {
            this(map, bytes, files, retired, hasTemplate, loaded, problem, false);
        }
    }

    /** Supplementaries' internal simulation levels are never user maps or retirement candidates. */
    public static boolean isInternalDimension(Identifier map) {
        return map.equals(Identifier.of("minecraft", "server_faucet_test_level"))
                || map.equals(Identifier.of("minecraft", "server_projectile_test_level"));
    }

    private static final Object REGISTRY_LOCK = new Object();
    private static final Map<Identifier, Job> JOBS = new LinkedHashMap<>();
    /**
     * In-memory per-map maintenance lock of the online retirement pipeline: the server instance
     * owning each active retirement. Editing sessions, match preparation, captures and same-map
     * import executions must refuse or defer while an entry exists. Memory-only on purpose — a
     * crash mid-retirement resumes through the durable job registry, not through this lock, and
     * an entry tagged with a different server instance is stale and never applies.
     */
    private static final Map<Identifier, MinecraftServer> MAINTENANCE = new LinkedHashMap<>();
    private static @Nullable MinecraftServer registryOwner;
    /**
     * True while a job list that could not be read sits beside the registry: which sources are
     * half deleted is then unknown, so nothing may be captured over an existing template until
     * the administrator has dealt with the file.
     * 注册表旁边放着一份读不出来的任务列表时为 true：此时不知道哪些源世界删了一半，
     * 所以在管理员处理该文件之前，不得对已有模板的地图重新捕获。
     */
    private static boolean jobsUnknown;
    /** An unreadable registry that could not even be renamed aside: saving must not replace it. */
    private static @Nullable Path registryBlocked;
    /** File name prefix of a job list that was set aside because it could not be read. */
    static final String UNREADABLE_SUFFIX = ".unreadable-";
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

    /**
     * Loads the job registry of this server's save once per server instance. A registry that
     * cannot be read is never dropped and never overwritten: it is renamed aside
     * ({@code source-retirements.dat.unreadable-<time>}) and reported loudly, because it may be
     * the only record that a source is half deleted. While such a file exists, captures over an
     * existing template stay refused ({@link #captureForbidden}).
     * 每个服务器实例加载一次本存档的任务注册表。读不出来的注册表既不丢弃也不覆盖：改名放到一旁
     * （{@code source-retirements.dat.unreadable-<时间>}）并醒目报错，因为它可能是"某个源世界删了一半"的唯一记录。
     * 只要这样的文件还在，对已有模板的地图的捕获就一直被拒绝（{@link #captureForbidden}）。
     */
    private static void ensureLoaded(MinecraftServer server) {
        synchronized (REGISTRY_LOCK) {
            if (registryOwner == server) {
                return;
            }
            registryOwner = server;
            JOBS.clear();
            jobsUnknown = false;
            registryBlocked = null;
            Path file = registryPath(server);
            if (Files.isRegularFile(file)) {
                String problem = null;
                Throwable cause = null;
                try {
                    NbtCompound root = NbtIo.readCompressed(file, NbtSizeTracker.ofUnlimitedBytes());
                    if (root == null || !REGISTRY_FORMAT.equals(root.getString("Format"))) {
                        problem = "it is not a source retirement registry";
                    } else {
                        for (Job loaded : decodeRegistryNbt(root)) {
                            JOBS.put(loaded.map, loaded);
                        }
                    }
                } catch (IOException | RuntimeException error) {
                    JOBS.clear();
                    problem = "it could not be read (" + describe(error) + ")";
                    cause = error;
                }
                if (problem != null) {
                    setAsideUnreadableRegistry(file, problem, cause);
                }
            }
            List<Path> unreadable = unreadableRegistries(file);
            if (!unreadable.isEmpty()) {
                jobsUnknown = true;
                SparkDLC.LOGGER.error("SOURCE RETIREMENT JOBS ARE UNKNOWN: {} unreadable job list(s) sit in {} ({})."
                        + " A source world that was being deleted may be half gone, so re-capturing a map that"
                        + " already has a template is refused until this is settled. Restore a readable copy as"
                        + " {} or, once you have checked the source worlds, delete the unreadable file(s); then restart.",
                        unreadable.size(), file.getParent(), unreadable.get(0).getFileName(), file.getFileName());
            }
        }
    }

    /** Renames an unreadable registry to a name nothing ever writes to; never replaces an existing file. */
    private static void setAsideUnreadableRegistry(Path file, String problem, @Nullable Throwable cause) {
        long stamp = System.currentTimeMillis();
        for (int attempt = 0; attempt < 100; attempt++) {
            Path aside = file.resolveSibling(file.getFileName() + UNREADABLE_SUFFIX + stamp
                    + (attempt == 0 ? "" : "-" + attempt));
            try {
                Files.move(file, aside); // no REPLACE_EXISTING: an earlier unreadable copy is evidence too
                SlimeTemplateStore.forceDirectory(file.getParent());
                SparkDLC.LOGGER.error("The source retirement registry {} was kept aside as {} because {}",
                        file, aside.getFileName(), problem, cause);
                return;
            } catch (java.nio.file.FileAlreadyExistsException taken) {
                // try the next name / 换下一个名字
            } catch (IOException moveFailure) {
                // The file stays where it is. saveRegistry refuses to write over it (see there),
                // so it is still never lost. / 文件留在原处；saveRegistry 不会覆盖它，所以依然不会丢。
                jobsUnknown = true;
                registryBlocked = file;
                SparkDLC.LOGGER.error("The source retirement registry {} is unreadable ({}) and could not be"
                        + " renamed aside; no retirement job can be recorded until it is moved away by hand",
                        file, problem, moveFailure);
                return;
            }
        }
    }

    private static List<Path> unreadableRegistries(Path file) {
        Path directory = file.getParent();
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        String prefix = file.getFileName() + UNREADABLE_SUFFIX;
        try (Stream<Path> stream = Files.list(directory)) {
            return stream.filter(path -> path.getFileName().toString().startsWith(prefix)).sorted().toList();
        } catch (IOException error) {
            return List.of();
        }
    }

    /**
     * Serializes the given jobs into the registry document. Pure and server-independent so the
     * persistence contract — every job with its state, failure and manifest actually inside the
     * written document — is unit-testable without a server.
     */
    static NbtCompound encodeRegistryNbt(List<Job> jobs) {
        NbtCompound root = new NbtCompound();
        root.putString("Format", REGISTRY_FORMAT);
        root.putInt("Version", REGISTRY_VERSION);
        NbtList entries = new NbtList();
        for (Job job : jobs) {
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
        root.put("Entries", entries);
        return root;
    }

    /** Decodes one registry document back into jobs; the inverse of {@link #encodeRegistryNbt}. */
    static List<Job> decodeRegistryNbt(NbtCompound root) {
        List<Job> jobs = new ArrayList<>();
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
            jobs.add(new Job(id, state, tag.getString("Revision"), tag.getLong("ScheduledAt"),
                    tag.getInt("DeletedFiles"), tag.getLong("DeletedBytes"),
                    tag.contains("Failure", NbtElement.STRING_TYPE) ? tag.getString("Failure") : null,
                    List.copyOf(manifest)));
        }
        return jobs;
    }

    private static void saveRegistry(MinecraftServer server) throws IOException {
        NbtCompound root;
        synchronized (REGISTRY_LOCK) {
            root = encodeRegistryNbt(List.copyOf(JOBS.values()));
        }
        Path file = registryPath(server);
        synchronized (REGISTRY_LOCK) {
            if (file.equals(registryBlocked)) {
                throw new IOException("the existing registry " + file + " is unreadable and could not be set"
                        + " aside; move it away by hand before retiring anything");
            }
        }
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        NbtIo.writeCompressed(root, temp);
        // The job list is what a crash-interrupted deletion resumes from, so it has to be on the
        // disk, not in the page cache, before the first source file is deleted: the file is
        // fsynced before the rename and the directory after it.
        // 崩溃中断的删除要靠这份任务列表恢复，所以在删除第一个源文件之前它必须真正落盘而不是停在页缓存：
        // 重命名之前对文件 fsync，之后对目录 fsync。
        forceFile(temp);
        try {
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException notAtomic) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
        SlimeTemplateStore.forceDirectory(file.getParent());
    }

    private static void forceFile(Path file) throws IOException {
        try (java.nio.channels.FileChannel channel = java.nio.channels.FileChannel.open(file, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }

    /**
     * Persists one job durably before returning. A persistence failure propagates to the caller
     * — scheduling must never report a job queued when a crash would silently lose it, and the
     * online pipeline must never start deleting on behalf of a job whose recovery record does
     * not exist. The memory update and the file write serialize inside one lock: two concurrent
     * jobs must never interleave into a final document that lost one of them.
     */
    private static void putJob(MinecraftServer server, Job job) throws IOException {
        synchronized (REGISTRY_LOCK) {
            JOBS.put(job.map, job);
            saveRegistry(server);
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
     * The template store of one save: the same object the round flow, the editor and the imports
     * use. Every verification here used to build a store of its own, each parsing the container
     * again and holding its own resident copy outside the shared memory budget.
     * 某个存档的模板仓库：与对局流程、编辑器和导入共用同一个对象。这里的每次核验原先都各建一个仓库，
     * 各自重新解析容器，并在共享内存预算之外各持一份常驻副本。
     */
    private static SlimeTemplateStore templates(Path saveRoot) {
        return SlimeTemplateStore.shared(SlimeImportLayout.templatesRoot(saveRoot));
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
     * absent, so capturing it would overwrite the good template with empty terrain. An active
     * online retirement forbids capture just as hard: the world is about to be or already closed.
     */
    public static boolean captureForbidden(MinecraftServer server, Identifier map) {
        return isRetired(server, map) || hasIncompleteRetirement(server, map) || maintenanceActive(server, map)
                || jobsUnknownFor(server, map);
    }

    /**
     * Whether the job list of this save is unreadable and {@code map} already has a template: the
     * source may be half deleted without any record left, and a capture would replace the good
     * template with what remains of it. A map without a template has nothing to lose and is
     * still captured.
     * 本存档的任务列表读不出来、且 {@code map} 已有模板：源世界可能删了一半而没有留下任何记录，
     * 此时捕获会用残余内容替换掉完好的模板。没有模板的地图无可损失，仍可捕获。
     */
    private static boolean jobsUnknownFor(MinecraftServer server, Identifier map) {
        ensureLoaded(server);
        synchronized (REGISTRY_LOCK) {
            if (!jobsUnknown) {
                return false;
            }
        }
        try {
            return templates(saveRoot(server)).exists(map.toString());
        } catch (IOException | RuntimeException unknown) {
            return true;
        }
    }

    /**
     * Whether an online retirement currently holds the maintenance lock of one map on this
     * server. Server thread; consulted by the editing open path, match preparation, the capture
     * pipeline and the import execution queue.
     */
    public static boolean maintenanceActive(MinecraftServer server, Identifier map) {
        synchronized (REGISTRY_LOCK) {
            return MAINTENANCE.get(map) == server;
        }
    }

    // =============================================================================================
    // Blocking probes — captured on the server thread before any worker IO
    // =============================================================================================

    /**
     * Live-runtime probes the server thread must capture for the worker. Template copies —
     * matches and editors alike — are deliberately absent: they read template memory plus their
     * own copy-on-write layers exclusively, provably never touch the source terrain, and keep
     * running through and beyond the retirement. What still blocks is exactly what reads or
     * writes the source itself: players physically inside it, captures scanning it, imports
     * writing it, and publications whose revision stability the verification pins.
     */
    private record RuntimeState(boolean publishInFlight, boolean importing,
                                boolean playersInSource, boolean templateCaptureInFlight) {
    }

    private static RuntimeState runtimeState(MinecraftServer server, Identifier map) {
        RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, map);
        ServerWorld sourceWorld = server.getWorld(key);
        return new RuntimeState(
                SlimeMapEdits.publishInFlight(map),
                SlimeMapImports.isImporting(map),
                sourceWorld != null && !sourceWorld.getPlayers().isEmpty(),
                SlimeMaps.templateCaptureInFlight(server, map));
    }

    /** Narrow structural copy of {@link RuntimeState} plus the snapshot probe, for pure tests. */
    record RuntimeStateProbe(boolean publishInFlight, boolean importing, boolean snapshotInFlight,
                             boolean playersInSource, boolean templateCaptureInFlight) {
        /** Convenience for tests written against the original four live-runtime signals. */
        RuntimeStateProbe(boolean publishInFlight, boolean importing, boolean snapshotInFlight,
                          boolean playersInSource) {
            this(publishInFlight, importing, snapshotInFlight, playersInSource, false);
        }
    }

    /**
     * Pure blocking-reason evaluation, so every refusal is unit-testable. Returns the blocking
     * reasons of one inspection: vanilla dimensions, in-flight writes into the source or the
     * template, captures reading the source and players physically inside it — never content
     * deltas, which are the administrator's informed choice, and never template copies, which
     * provably ignore the source terrain.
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
        if (probe.templateCaptureInFlight) {
            reasons.add("template_capture_in_flight: a template capture of this map is queued or in flight");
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
    private static ProbeResult runtimeProbe(MinecraftServer server, Identifier map,
                                            SlimeTemplateStore store, String expectedRevision) {
        RegistryKey<World> logicalKey = RegistryKey.of(RegistryKeys.WORLD, map);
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
                match = NativeSlimeWorld.create(server, logicalKey, matchArchive);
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
                editor = NativeSlimeWorld.createEditor(server, logicalKey, editorArchive);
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
                // Re-qualify against live runtime mutations: the worker captured its runtime
                // state before IO that may have taken seconds. The snapshot probe is not repeated
                // here — acquiring the storage lock could stall a tick behind a long capture;
                // any capture started during verification rewrites the region files, which the
                // manifest hash check refuses before deletion. The check runs strictly before the
                // copies are created, so the probe copies themselves never satisfy it. Neither
                // the probe nor anything it creates needs the source world: copies bind pure
                // logical keys, so an unloaded or absent source dimension proves nothing against
                // independent boot.
                RuntimeState live = runtimeState(server, map);
                List<String> liveBlocking = blockingReasons(false, false, new RuntimeStateProbe(
                        live.publishInFlight, live.importing, false, live.playersInSource, live.templateCaptureInFlight));
                if (!liveBlocking.isEmpty()) {
                    result.complete(new ProbeResult(false, 0,
                            "the runtime went live during verification: " + String.join(", ", liveBlocking)));
                    return;
                }
                result.complete(runtimeProbe(server, map, store, expectedRevision));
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
     *
     * <p>A terrain record the template lacks does not keep the file when it is a chunk whose
     * generation never finished ({@link SlimeSourceManifest#unfinished}): there is nothing in it a
     * template would have to carry, and a server writes such records around every area it loads,
     * also after a capture has read the files. One that cannot be read keeps the file.
     * 模板里没有的地形记录，如果是生成从未完成的区块（{@link SlimeSourceManifest#unfinished}），就不会让文件被保留：
     * 里面没有模板需要携带的东西，而服务器会在它加载的每片区域周围写出这样的记录，捕获读完文件之后也一样。读不出来的记录
     * 则让文件保留。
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
                } else if (!unfinishedTerrain(file, channel, localX + localZ * 32)) {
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

    private static boolean unfinishedTerrain(Path regionFile, String channel, int slot) {
        if (!channel.equals("region")) {
            return false;
        }
        try {
            return SlimeSourceManifest.unfinishedRecord(regionFile, slot);
        } catch (IOException | RuntimeException unreadable) {
            return false;
        }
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
    // Source drift: is the source still what the template was captured from?
    // =============================================================================================

    /**
     * The confirmation that deletes one source. A source whose files are what the template was
     * captured from is confirmed with the plain map id. One that changed afterwards, or whose
     * template has no record to compare with, needs a differently worded confirmation that names
     * the number of files concerned — {@code "<map id> changed=<n>"} or
     * {@code "<map id> unverified=<n>"} — so the plain id can never delete work that exists only
     * in the source, and the number shows the administrator read what is about to be lost.
     * 删除某个源世界所需的确认语。文件仍是模板取材时样子的源世界，用纯地图 id 确认。捕获之后改动过的、
     * 或其模板没有可比对记录的，需要措辞不同且写明文件数的确认语——{@code "<地图 id> changed=<n>"} 或
     * {@code "<地图 id> unverified=<n>"}——这样纯 id 永远删不掉只存在于源世界里的成果，
     * 而这个数字表明管理员看过将要失去什么。
     */
    public static String requiredConfirmation(Identifier map, @Nullable SlimeSourceManifest.Check source) {
        if (source == null || source.files() == 0) {
            return map.toString();
        }
        return switch (source.state()) {
            case VERIFIED -> map.toString();
            case CHANGED -> map + " changed=" + source.files();
            case UNVERIFIABLE -> map + " unverified=" + source.files();
        };
    }

    private static final Pattern ACKNOWLEDGEMENT = Pattern.compile(" (changed|unverified)=\\d{1,9}");

    /** Whether {@code confirmation} is the map id or one of its acknowledging forms: the cheap check before any IO. */
    private static boolean namesMap(Identifier map, @Nullable String confirmation) {
        String id = map.toString();
        if (confirmation == null || !confirmation.startsWith(id)) {
            return false;
        }
        String rest = confirmation.substring(id.length());
        return rest.isEmpty() || ACKNOWLEDGEMENT.matcher(rest).matches();
    }

    /** Compares the deletion candidates of {@code plan} with the capture manifest inside {@code archive}. */
    static SlimeSourceManifest.Check sourceCheck(Path worldDir, SlimeTemplateStore.Archive archive, Plan plan) {
        SlimeSourceManifest manifest;
        try {
            manifest = SlimeSourceManifest.read(archive);
        } catch (IOException | RuntimeException unreadable) {
            manifest = null; // a manifest that cannot be read proves nothing / 读不出的清单什么也证明不了
        }
        List<Path> files = new ArrayList<>(plan.deletable.size());
        for (DeletableFile file : plan.deletable) {
            files.add(file.path);
        }
        return SlimeSourceManifest.check(manifest, worldDir, files);
    }

    /** The inspection note that surfaces the comparison, or null when there was nothing to compare. */
    private static @Nullable String sourceNote(@Nullable SlimeSourceManifest.Check source) {
        if (source == null) {
            return null;
        }
        return switch (source.state()) {
            case VERIFIED -> "source_verified: every file that would be deleted is what the template was captured from";
            case CHANGED -> "source_changed: " + source.files() + " file(s) changed after the template was captured"
                    + " and hold content the template does not have"
                    + (source.examples().isEmpty() ? "" : " (" + String.join(", ", source.examples())
                    + (source.files() > source.examples().size() ? ", …" : "") + ")");
            case UNVERIFIABLE -> "source_unverifiable: the template has no record of its source files, so "
                    + source.files() + " file(s) cannot be compared with it";
        };
    }

    /**
     * The refusal for a confirmation that does not acknowledge what the comparison found, or
     * null when {@code confirmation} is exactly the required one.
     * 确认语没有认可比较结果时的拒绝理由；{@code confirmation} 正是所需确认语时返回 null。
     */
    private static @Nullable String sourceRefusal(Identifier map, @Nullable SlimeSourceManifest.Check source,
                                                  @Nullable String confirmation) {
        String required = requiredConfirmation(map, source);
        if (required.equals(confirmation)) {
            return null;
        }
        if (source == null || source.files() == 0 || source.state() == SlimeSourceManifest.State.VERIFIED) {
            return "source_confirmation_mismatch: the source files match the template; confirm with the plain map id \""
                    + required + "\"";
        }
        String note = sourceNote(source);
        return note + "; nothing was deleted. To delete them anyway confirm with \"" + required + "\"";
    }

    // =============================================================================================
    // Inspection and scheduling — the verification pipeline shared by both
    // =============================================================================================

    /** The worker-stage outcome before the server-thread probe runs. */
    private record WorkerVerdict(List<String> blocking, List<String> notes, @Nullable Plan plan,
                                 @Nullable String revision, boolean templateVerified,
                                 @Nullable String failure, boolean alreadyPending,
                                 @Nullable SlimeSourceManifest.Check source) {
    }

    /**
     * The shared verification pipeline: worker-heavy scan first, then the runtime probe back on
     * the server thread, then the final assembly on the worker again. {@code forSchedule} pins
     * the revision and persists the job plus its manifest instead of just reporting.
     */
    private static CompletableFuture<Inspection> verifyPipeline(MinecraftServer server, Identifier map,
                                                                boolean forSchedule, @Nullable String confirmation) {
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
                result.complete(assemble(server, map, verdict, null, forSchedule, worldDir, confirmation));
                return;
            }
            // The mechanical proof: independent boot from the template, back on the server thread.
            SlimeTemplateStore store = templates(root);
            probeOnServerThread(server, map, store, verdict.revision).whenComplete((probe, probeFailure) ->
                    worker().execute(() -> {
                        ProbeResult evidence = probe != null ? probe
                                : new ProbeResult(false, 0, probeFailure == null ? "probe crashed" : describe(probeFailure));
                        result.complete(assemble(server, map, verdict, evidence, forSchedule, worldDir, confirmation));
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
                runtime.publishInFlight, runtime.importing, snapshotInFlight,
                runtime.playersInSource, runtime.templateCaptureInFlight)));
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
        // An unloaded or absent source dimension proves nothing against the retirement: template
        // copies bind pure logical keys, the deletion works on disk paths, and the mechanical
        // probe boots straight from the archive. Coverage of a missing directory trivially
        // reports no payload, which the notes record honestly.
        SlimeTemplateStore store = templates(root);
        try {
            if (!store.exists(map.toString())) {
                blocking.add("template_missing: no published template exists for " + map);
                return new WorkerVerdict(blocking, notes, null, null, false, null, alreadyPending, null);
            }
            String revision;
            Plan plan;
            SlimeSourceManifest.Check source;
            try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
                revision = archive.revision();
                plan = verifyAndPlan(worldDir, archive, map.toString());
                // Coverage says the template has a copy of every chunk; this says whether the
                // source was left alone since that copy was taken.
                // 覆盖只说明模板里有每个区块的副本；这一步说明取得副本之后源世界有没有被动过。
                source = sourceCheck(worldDir, archive, plan);
            }
            for (Path symlink : plan.symlinks) {
                blocking.add("symlink: refusing redirected world data at " + relativize(worldDir, symlink));
            }
            notes.addAll(plan.notes);
            return new WorkerVerdict(blocking, notes, plan, revision, true, null, alreadyPending, source);
        } catch (IOException error) {
            return new WorkerVerdict(blocking, notes, null, null, false,
                    error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(), alreadyPending,
                    null);
        }
    }

    /** Assembles the inspection — and, for scheduling, pins the evidence into a persisted job. */
    private static Inspection assemble(MinecraftServer server, Identifier map, WorkerVerdict verdict,
                                       @Nullable ProbeResult probe, boolean forSchedule, Path worldDir,
                                       @Nullable String confirmation) {
        return assembleVerdict(server, map, verdict, probe, forSchedule, worldDir, confirmation)
                .withSource(verdict.source);
    }

    private static Inspection assembleVerdict(MinecraftServer server, Identifier map, WorkerVerdict verdict,
                                              @Nullable ProbeResult probe, boolean forSchedule, Path worldDir,
                                              @Nullable String confirmation) {
        List<String> blocking = new ArrayList<>(verdict.blocking);
        List<String> notes = new ArrayList<>(verdict.notes);
        // An inspection reports the comparison; a schedule additionally refuses unless the
        // confirmation acknowledges it. Already-pending jobs were acknowledged when they were queued.
        // 检查只报告比较结果；排期则还要求确认语认可它，否则拒绝。已在排队的任务在入队时已确认过。
        String sourceRefusal = forSchedule && !verdict.alreadyPending && verdict.plan != null
                ? sourceRefusal(map, verdict.source, confirmation) : null;
        if (sourceRefusal != null) {
            blocking.add(sourceRefusal);
        } else {
            String sourceNote = verdict.plan == null || verdict.plan.deletable.isEmpty()
                    ? null : sourceNote(verdict.source);
            if (sourceNote != null) {
                notes.add(sourceNote);
            }
        }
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
            SlimeTemplateStore liveStore = templates(saveRoot(server));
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
            // Either the candidates could not be hashed or the job could not be persisted — the
            // schedule is refused outright. A queued job that a crash would silently lose is not
            // a queue: callers must see the failure instead of a confident acceptance.
            return new Inspection(map, true, templateEntries, templateBytes, 0, 0,
                    List.of("persistence_failed: the retirement job could not be durably recorded: " + error.getMessage()),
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
        return verifyPipeline(server, map, false, null);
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
        if (!namesMap(map, confirmation)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(
                    "retirement requires the exact map id as confirmation"));
        }
        if (!server.isOnThread()) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("retirement scheduling must start on the server thread"));
        }
        return verifyPipeline(server, map, true, confirmation);
    }

    // =============================================================================================
    // Source-directory catalog — the honest disk inventory behind the maintenance UI
    // =============================================================================================

    /** Markers of a dimension directory: any one of them identifies the directory as one. */
    private static boolean looksLikeDimensionDirectory(Path dir) {
        for (String channel : SlimeChunkIo.CHANNELS) {
            if (Files.exists(dir.resolve(channel), LinkOption.NOFOLLOW_LINKS)) {
                return true;
            }
        }
        return Files.exists(dir.resolve("data"), LinkOption.NOFOLLOW_LINKS)
                || Files.exists(dir.resolve(RETIRED_MARKER), LinkOption.NOFOLLOW_LINKS)
                || Files.exists(dir.resolve("level.dat"), LinkOption.NOFOLLOW_LINKS);
    }

    private record DiskEntry(Path dir, long bytes, int files, @Nullable String problem) {
    }

    /**
     * Pass one of the disk scan: collects every dimension directory of one subtree into
     * {@code found} keyed by its reconstructed id string. Identification is purely structural —
     * the payload markers — and never follows symlinks; depth-capped so a hostile tree cannot
     * spin the worker. Unreadable directories are recorded in {@code unreadable} for pass two.
     */
    private static void collectDimensionDirs(Path dir, int depth, String namespace, String idPath,
                                             Path privateRoot, Map<String, Path> found, Map<String, String> unreadable) {
        if (depth > 12) {
            return;
        }
        boolean dimensionDir = !idPath.isEmpty() && looksLikeDimensionDirectory(dir) && !dir.startsWith(privateRoot);
        if (dimensionDir) {
            found.putIfAbsent(namespace + ":" + idPath, dir);
        }
        List<Path> children;
        try (Stream<Path> stream = Files.list(dir)) {
            children = stream.filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
                    && !Files.isSymbolicLink(path)).sorted().toList();
        } catch (IOException error) {
            if (dimensionDir) {
                unreadable.put(namespace + ":" + idPath, "unreadable: " + error.getMessage());
            }
            return;
        }
        for (Path child : children) {
            String childPath = idPath.isEmpty() ? child.getFileName().toString()
                    : idPath + "/" + child.getFileName();
            collectDimensionDirs(child, depth + 1, namespace, childPath, privateRoot, found, unreadable);
        }
    }

    /**
     * Pass two: measures one dimension directory's own bytes — every regular file inside it
     * except the trees of nested dimension directories, which carry entries of their own. Never
     * follows symlinks. Returns [bytes, files]; unreadable sizes are undercounted, never invented.
     */
    private static long[] measureDimensionDir(Path dir, List<Path> nestedDimensionRoots) {
        long bytes = 0;
        long files = 0;
        try (Stream<Path> stream = Files.walk(dir)) {
            for (Path path : (Iterable<Path>) stream::iterator) {
                if (Files.isSymbolicLink(path) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                boolean nested = false;
                for (Path nestedRoot : nestedDimensionRoots) {
                    if (!nestedRoot.equals(dir) && nestedRoot.startsWith(dir) && path.startsWith(nestedRoot)) {
                        nested = true;
                        break;
                    }
                }
                if (nested) {
                    continue;
                }
                try {
                    bytes += Files.size(path);
                    files++;
                } catch (IOException ignored) {
                    // An unreadable size is undercounted, never invented.
                }
            }
        } catch (IOException ignored) {
            // Partial measurement is honest measurement: the walk reports what it saw.
        }
        return new long[]{bytes, files};
    }

    /**
     * The inventory of every source-dimension directory of this save, merged with the registered
     * map identities and the retirement jobs: registered-but-absent directories show as zero-byte
     * rows so a missing template or a missing payload stays diagnosable, and unregistered
     * leftovers show as plain disk rows the UI can group as unattributed. <b>Server thread
     * only</b> — the registry and world snapshots must be captured consistently; the measurement
     * itself runs on the retirement worker. Read-only throughout: nothing registers, creates or
     * deletes anything, symlinks are never followed, and the private slime-runtime instance tree
     * is excluded — runtime copies are template memory, never source payload.
     */
    public static CompletableFuture<List<SourceInfo>> catalog(MinecraftServer server) {
        if (!server.isOnThread()) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("the source catalog must start on the server thread"));
        }
        // Server-thread snapshot: registered dimension identities, loaded worlds, job ids.
        java.util.Set<Identifier> ids = new java.util.TreeSet<>();
        java.util.Set<Identifier> loaded = new java.util.HashSet<>();
        for (ServerWorld world : server.getWorlds()) {
            loaded.add(world.getRegistryKey().getValue());
        }
        for (var entry : dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getAllMaps()) {
            ids.add(entry.dimensionId());
        }
        for (Job job : jobs(server)) {
            ids.add(job.map);
        }
        Path root = saveRoot(server);
        Path dimensionsRoot = root.resolve("dimensions");
        Path privateRoot = NativeSlimeWorld.privateRoot(server);
        SlimeTemplateStore store = templates(root);
        CompletableFuture<List<SourceInfo>> result = new CompletableFuture<>();
        worker().execute(() -> {
            try {
                Map<String, DiskEntry> disk = new java.util.TreeMap<>();
                if (Files.isDirectory(dimensionsRoot, LinkOption.NOFOLLOW_LINKS)) {
                    Map<String, Path> found = new java.util.TreeMap<>();
                    Map<String, String> unreadable = new java.util.TreeMap<>();
                    List<Path> namespaces;
                    try (Stream<Path> stream = Files.list(dimensionsRoot)) {
                        namespaces = stream.filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
                                && !Files.isSymbolicLink(path)).sorted().toList();
                    }
                    for (Path namespaceDir : namespaces) {
                        String namespace = namespaceDir.getFileName().toString();
                        List<Path> firstLevel;
                        try (Stream<Path> stream = Files.list(namespaceDir)) {
                            firstLevel = stream.filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
                                    && !Files.isSymbolicLink(path)).sorted().toList();
                        }
                        for (Path first : firstLevel) {
                            collectDimensionDirs(first, 1, namespace, first.getFileName().toString(),
                                    privateRoot, found, unreadable);
                        }
                    }
                    List<Path> allDirs = List.copyOf(found.values());
                    for (Map.Entry<String, Path> entry : found.entrySet()) {
                        long[] measured = measureDimensionDir(entry.getValue(), allDirs);
                        disk.put(entry.getKey(), new DiskEntry(entry.getValue(), measured[0], (int) measured[1],
                                unreadable.get(entry.getKey())));
                    }
                }
                for (String diskId : disk.keySet()) {
                    Identifier parsed = Identifier.tryParse(diskId);
                    if (parsed != null) {
                        ids.add(parsed);
                    }
                }
                List<SourceInfo> rows = new ArrayList<>();
                for (Identifier id : ids) {
                    if (isVanillaDimension(id) || isInternalDimension(id)) {
                        continue;
                    }
                    DiskEntry diskEntry = disk.get(id.toString());
                    boolean retired = isRetired(server, id);
                    boolean hasTemplate;
                    try {
                        hasTemplate = store.exists(id.toString());
                    } catch (IOException error) {
                        hasTemplate = false;
                    }
                    String problem = diskEntry == null ? null : diskEntry.problem;
                    boolean terrain = false;
                    if (diskEntry != null) try { terrain = SlimeImportValidator.hasAnvilTerrain(diskEntry.dir); }
                    catch (IOException unreadable) { problem = "Could not inspect saved terrain: " + unreadable.getMessage(); }
                    rows.add(new SourceInfo(id,
                            diskEntry == null ? 0 : diskEntry.bytes,
                            diskEntry == null ? 0 : diskEntry.files,
                            retired, hasTemplate, loaded.contains(id), problem, terrain));
                }
                result.complete(List.copyOf(rows));
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result;
    }

    // =============================================================================================
    // Online immediate retirement — same verification, then live execution instead of scheduling
    // =============================================================================================

    /**
     * Whether vanilla's startup world creation must skip this dimension entirely. A dimension is
     * skipped in exactly two cases: its payload is retired — durable job or marker, both readable
     * before any world exists — or a published slime template already carries the whole map, in
     * which case the source world is legacy by design: matches and editors boot template copies
     * on demand, and leaving the original dimension loaded would only pay its memory and IO for
     * nothing. Vanilla dimensions never skip. A template-less, unretired dimension still boots —
     * it may be awaiting its first capture or be unrelated to the map workflow entirely.
     * Invoked from the startup world-creation mixin on the entry-set seam, before any world
     * object of the dimension exists; read-only and cheap enough for startup.
     */
    public static boolean skipSourceWorldCreation(MinecraftServer server, Identifier map) {
        if (isVanillaDimension(map)) {
            return false;
        }
        if (isRetired(server, map)) {
            return true;
        }
        try {
            return templates(saveRoot(server)).exists(map.toString());
        } catch (IOException error) {
            // An unreadable store must never silently keep a legacy world alive, nor kill it:
            // abstain — the dimension boots as it always did and the next startup re-evaluates.
            return false;
        }
    }

    /**
     * Retires one source payload immediately, while the server keeps running. <b>Server thread
     * only.</b> The confirmation must be the exact string form of the map id. The flow reuses the
     * full verification pipeline of {@link #inspect} — template hashes, coverage, the live-runtime
     * checks and the independent-boot probe — and then executes in ordered stages:
     *
     * <ol>
     *   <li>Back on the server thread the live-runtime checks repeat; a player inside the source,
     *   a publish, an import or a capture that appeared during verification refuses the execution
     *   unchanged. Match and editing copies never refuse anything: they read template memory
     *   exclusively and provably survive the deletion. Only then does the per-map maintenance
     *   lock engage, which closes the last race for the operations that still touch the source —
     *   captures and same-map import executions defer while it is held.</li>
     *   <li>The source world is saved ({@code flush=true}) and closed, removing every open region
     *   file handle. A failure here keeps the world exactly as it was and aborts.</li>
     *   <li>On the worker, the stable post-close disk state is verified once more — the live
     *   template revision must still equal the probed one — and the final manifest is hashed and
     *   durably persisted as a PENDING job before the first file is deleted. A crash anywhere in
     *   the deletion therefore resumes at the next safe point with the complete evidence.</li>
     *   <li>Verified files delete one by one, empty payload directories are reclaimed and the
     *   retired marker lands last. Unknown files, uncovered chunks and foreign content stay.</li>
     *   <li>The source dimension simply stops existing: nothing is recreated, by design. Matches
     *   and editors keep reading the published template throughout — object identity included —
     *   and any future copy boots from the template alone.</li>
     * </ol>
     *
     * The future completes once the deletion and the bookkeeping settle. {@code alreadyRetired=true}
     * with no blocking and no failure means the payload is durably retired. For a fresh execution
     * the counts are the true reclamation of this run; an idempotent retry of an already-retired
     * source always reports zero — the original reclamation belongs to the run that performed it,
     * and echoing those bytes here would double-count them in the maintenance summary. Pre-deletion
     * failures leave the payload untouched; partial deletion records the true counts, keeps capture
     * forbidden and stays retryable — either through another {@code retireNow} call or, failing
     * everything, the safe points.
     */
    public static CompletableFuture<Inspection> retireNow(MinecraftServer server, Identifier map,
                                                          @Nullable String confirmation) {
        if (!namesMap(map, confirmation)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(
                    "retirement requires the exact map id as confirmation"));
        }
        if (!server.isOnThread()) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("retirement must start on the server thread"));
        }
        if (maintenanceActive(server, map)) {
            return CompletableFuture.failedFuture(new IllegalStateException(
                    "a retirement of " + map + " is already in flight"));
        }
        // Already retired: idempotent success without touching anything — a retry after a
        // disconnect or a timeout must settle, not loop. The counts are honestly zero for this
        // run: the original reclamation belongs to the job that performed it, and re-reporting
        // those bytes as freshly reclaimed would double-count them in the maintenance summary.
        // The map needs nothing else: matches and editors live on the template, and the logical
        // source world is never recreated by design.
        if (isRetired(server, map)) {
            Job done = job(server, map);
            String revision = done == null ? null : done.revision;
            // Settle whatever placeholder residue remains — the pre-redesign generation left a
            // recreated world behind, and even the clean path keeps the crash-protection marker
            // until this moment. Zero counts stay honest: settling is housekeeping, never a
            // reclamation of this request. It is a no-op unless the durable job record and the
            // pinned template both verify.
            if (revision != null) {
                try {
                    settleRetiredPlaceholder(server, map, worldDirOf(server, map), revision);
                } catch (Throwable settleFailure) {
                    SparkDLC.LOGGER.warn("The placeholder settlement of {} failed; the boot safe points retry it",
                            map, settleFailure);
                }
            }
            return CompletableFuture.completedFuture(new Inspection(map, true, 0, 0, 0, 0,
                    List.of(), List.of("already_retired: the source payload was retired earlier;"
                    + " nothing was deleted by this request"), true, null, revision, null));
        }
        CompletableFuture<Inspection> result = new CompletableFuture<>();
        verifyPipeline(server, map, false, null).whenComplete((inspection, failure) -> {
            if (failure != null) {
                result.completeExceptionally(failure);
                return;
            }
            if (inspection == null) {
                result.completeExceptionally(new IllegalStateException("the retirement verification produced no verdict"));
                return;
            }
            if (!inspection.blocking().isEmpty() || inspection.failure() != null || !inspection.templateVerified()
                    || inspection.revision() == null) {
                // Verification refused or failed: nothing executes, nothing is locked.
                result.complete(inspection);
                return;
            }
            // The plain map id deletes only a source that is still what the template was captured
            // from. Anything else is refused here, before the source world is touched, with the
            // confirmation that would acknowledge it.
            // 纯地图 id 只能删除仍与模板取材时一致的源世界。其余情况在这里、在碰源世界之前就被拒绝，
            // 并给出能够认可它的确认语。
            String sourceRefusal = sourceRefusal(map, inspection.source(), confirmation);
            if (sourceRefusal != null) {
                List<String> notes = new ArrayList<>(inspection.notes());
                notes.removeIf(note -> note.startsWith("source_changed:") || note.startsWith("source_unverifiable:"));
                result.complete(reworded(inspection, List.of(sourceRefusal), notes,
                        inspection.deletableFiles(), inspection.deletableBytes(), false, null));
                return;
            }
            executeOnlineRetirement(server, map, inspection, confirmation, result);
        });
        return result;
    }

    /** Copies one inspection with fresh blocking/failure/notes content and counts. */
    private static Inspection reworded(Inspection base, List<String> blocking, List<String> notes,
                                       int deletableFiles, long deletableBytes, boolean alreadyRetired,
                                       @Nullable String failure) {
        return new Inspection(base.map(), base.templateVerified(), base.templateEntries(), base.templateBytes(),
                deletableFiles, deletableBytes, blocking, notes, alreadyRetired, failure, base.revision(), base.probe(),
                base.source());
    }

    /**
     * Stage one of the execution: the server-thread re-qualification, the maintenance lock and
     * the save/close of the source world. Everything from here on carries the lock — every exit
     * path must pass through {@link #finishOnlineRetirement} or release it explicitly.
     */
    private static void executeOnlineRetirement(MinecraftServer server, Identifier map,
                                                Inspection preflight, @Nullable String confirmation,
                                                CompletableFuture<Inspection> result) {
        server.execute(() -> {
            Path worldDir = worldDirOf(server, map);
            Path root = saveRoot(server);
            RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, map);
            // The strict re-check: anything that went live during verification refuses the
            // execution exactly as it would have refused the inspection itself. The source world
            // being absent is not a refusal — it is one less thing to close.
            ServerWorld sourceWorld = server.getWorld(key);
            List<String> blocking = new ArrayList<>();
            RuntimeState live = runtimeState(server, map);
            blocking.addAll(blockingReasons(false, isRetired(server, map), new RuntimeStateProbe(
                    live.publishInFlight, live.importing, false, live.playersInSource, live.templateCaptureInFlight)));
            boolean snapshotInFlight;
            SlimeChunkIo.SnapshotLock snapshotProbe = null;
            try {
                snapshotProbe = SlimeChunkIo.lockSource(worldDir);
                snapshotInFlight = false;
            } catch (IOException locked) {
                snapshotInFlight = true;
            } finally {
                if (snapshotProbe != null) {
                    snapshotProbe.close();
                }
            }
            if (snapshotInFlight) {
                blocking.add("snapshot_in_flight: a template capture is reading the source right now");
            }
            String pathProblem = checkPathContainment(root, worldDir, map);
            if (pathProblem != null) {
                blocking.add(pathProblem);
            }
            if (!blocking.isEmpty()) {
                result.complete(reworded(preflight, blocking, preflight.notes(),
                        0, 0, false, null));
                return;
            }
            // Atomic check-and-take: a second retireNow on this server refuses instead of
            // overwriting the in-flight lock and running a duplicate execution. An entry tagged
            // with a different (stopped) server is stale — deletion itself is idempotent and
            // manifest-verified, so replacing it cannot lose data.
            boolean locked;
            synchronized (REGISTRY_LOCK) {
                MinecraftServer holder = MAINTENANCE.get(map);
                if (holder == server) {
                    locked = false;
                } else {
                    if (holder != null) {
                        SparkDLC.LOGGER.warn("Replacing the stale retirement maintenance lock of {} left by a previous server", map);
                    }
                    MAINTENANCE.put(map, server);
                    locked = true;
                }
            }
            if (!locked) {
                result.complete(reworded(preflight,
                        List.of("retirement_in_flight: another retirement of this source is already executing"),
                        preflight.notes(), 0, 0, false, null));
                return;
            }
            // Inside the lock: save and close the source world when one is loaded, so every
            // region file handle is gone before hashing. Nothing is ever recreated — the
            // dimension simply stops existing as a world object. Matches and editors are
            // template copies keyed by identity alone; they keep ticking untouched throughout.
            try {
                if (sourceWorld != null) {
                    CloseOutcome close = saveAndCloseSourceWorld(server, key, sourceWorld);
                    if (close.failure != null) {
                        // Nothing was deleted yet. A save-stage failure left the live world
                        // untouched — it simply keeps running. A close-stage failure leaves the
                        // object indeterminate but offline: it is already out of the world map,
                        // its handles are closed or broken, and recreating it is exactly what
                        // this design abolished — the failure is reported honestly and the
                        // dimension stays absent until the administrator reloads it.
                        List<String> notes = new ArrayList<>(preflight.notes());
                        notes.add(close.worldRemoved
                                ? "world_closed_dirty: the close reported errors before any deletion;"
                                + " the dimension stays unloaded and the payload on disk is untouched"
                                : "world_kept: the final save failed before the close began;"
                                + " the live source world is untouched and keeps running");
                        synchronized (REGISTRY_LOCK) {
                            MAINTENANCE.remove(map, server);
                        }
                        result.complete(reworded(preflight, List.of(), notes, 0, 0, false,
                                "source world could not be saved and closed: " + close.failure));
                        return;
                    }
                }
                worker().execute(() -> {
                    try {
                        deleteAndPersistOnline(server, map, preflight, worldDir, confirmation, result);
                    } catch (Throwable workerFailure) {
                        // The deletion stage is written to capture every IOException, but a
                        // runtime failure must never strand the lock or the future: funnel into
                        // the same terminal stage with an honest failure. Whether any byte was
                        // deleted is unknown here; the persisted job already forbids capture.
                        SparkDLC.LOGGER.error("Online retirement of {} crashed inside the deletion pipeline",
                                map, workerFailure);
                        finishOnlineRetirement(server, map, preflight, null, null,
                                "retirement pipeline crashed: " + describe(workerFailure), result);
                    }
                });
            } catch (Throwable stageFailure) {
                List<String> notes = new ArrayList<>(preflight.notes());
                notes.add("world_not_closed: the retirement aborted exceptionally before deletion;"
                        + " nothing was deleted and the payload on disk is untouched");
                synchronized (REGISTRY_LOCK) {
                    MAINTENANCE.remove(map, server);
                }
                SparkDLC.LOGGER.error("Online retirement of {} aborted exceptionally before the deletion pipeline started",
                        map, stageFailure);
                result.complete(reworded(preflight, List.of(), notes, 0, 0, false,
                        "retirement execution aborted: " + describe(stageFailure)));
            }
        });
    }

    /** How far the save-and-close of a source world got: failure text plus whether the world left the server map. */
    private record CloseOutcome(@Nullable String failure, boolean worldRemoved) {
    }

    /**
     * Saves (flush) and closes one loaded source world, firing the unload event and removing it
     * from the server's world map — the same teardown {@link NativeSlimeWorld#close} performs,
     * minus the runtime-instance bookkeeping a plain source world never had. A save failure
     * returns with {@code worldRemoved=false} before anything closed; a close-stage failure
     * means the object is indeterminate but out of the world map — the dimension stays absent,
     * because nothing in this design ever recreates it. Server thread only.
     */
    private static CloseOutcome saveAndCloseSourceWorld(MinecraftServer server, RegistryKey<World> key,
                                                        ServerWorld sourceWorld) {
        try {
            sourceWorld.save(null, true, false);
        } catch (Throwable failure) {
            return new CloseOutcome("the final save failed: " + describe(failure), false);
        }
        Throwable closeFailure = null;
        try (var ignored = SlimeWorldContext.enter(sourceWorld)) {
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents.UNLOAD.invoker().onWorldUnload(server, sourceWorld);
        } catch (Throwable listenerFailure) {
            closeFailure = listenerFailure;
        }
        ((SlimeServerAccessor) server).sparkdlc$getWorlds().remove(key, sourceWorld);
        try (var ignored = SlimeWorldContext.enter(sourceWorld)) {
            sourceWorld.close();
        } catch (Throwable failure) {
            if (closeFailure == null) {
                closeFailure = failure;
            } else {
                closeFailure.addSuppressed(failure);
            }
        }
        return new CloseOutcome(closeFailure == null ? null : "the world close reported: " + describe(closeFailure), true);
    }

    /**
     * The worker half of the online execution: re-verify revision, coverage, symlinks and paths
     * over the stable post-close disk state, hash the final manifest, persist the PENDING job
     * durably and only then delete. Every outcome — success, refusal, failure — funnels into
     * {@link #finishOnlineRetirement} back on the server thread.
     */
    private static void deleteAndPersistOnline(MinecraftServer server, Identifier map, Inspection verified,
                                               Path worldDir, @Nullable String confirmation,
                                               CompletableFuture<Inspection> result) {
        String failure = null;
        Plan plan = null;
        Inspection preflight = verified;
        String revision = preflight.revision();
        try {
            SlimeTemplateStore store = templates(saveRoot(server));
            try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
                if (!revision.equals(archive.revision())) {
                    failure = "template_republished: the template changed during retirement ("
                            + revision + " verified, now " + archive.revision() + "); re-inspect and retry";
                } else {
                    plan = verifyAndPlan(worldDir, archive, map.toString());
                    // The final save of the source world may have written what the inspection
                    // never saw (an unsaved build, for one). The comparison is repeated on the
                    // files that are about to go, and the confirmation has to acknowledge this
                    // result, not the earlier one.
                    // 源世界的最后一次保存可能写出了检查时没见过的内容（比如尚未保存的建筑）。
                    // 这里对即将删除的文件重新比较，确认语必须认可这次的结果，而不是之前的。
                    SlimeSourceManifest.Check source = sourceCheck(worldDir, archive, plan);
                    preflight = verified.withSource(source);
                    String sourceRefusal = sourceRefusal(map, source, confirmation);
                    if (sourceRefusal != null) {
                        failure = sourceRefusal;
                        plan = null;
                    }
                }
            }
        } catch (IOException error) {
            failure = "post-close verification failed: " + (error.getMessage() == null
                    ? error.getClass().getSimpleName() : error.getMessage());
        }
        Job pending = null;
        if (failure == null && plan != null) {
            if (!plan.symlinks.isEmpty()) {
                failure = "symlink: refusing redirected world data at " + relativize(worldDir, plan.symlinks.get(0));
            } else {
                String pathProblem = checkPathContainment(saveRoot(server), worldDir, map);
                if (pathProblem != null) {
                    failure = pathProblem;
                }
            }
            if (failure == null) {
                try {
                    List<ManifestEntry> manifest = manifestOf(worldDir, plan);
                    // Durably pinned BEFORE the first byte disappears: a crash mid-deletion
                    // resumes at the next safe point with this exact evidence. A persistence
                    // failure aborts the execution before anything is deleted.
                    pending = new Job(map, JobState.PENDING, revision, System.currentTimeMillis(),
                            0, 0, null, List.copyOf(manifest));
                    putJob(server, pending);
                    // The same content-drift protection the safe points carry: hashing the
                    // candidates and deleting them are two separate passes, and a rewrite in
                    // between — same size or not — refuses the execution outright.
                    String drift = verifyManifest(worldDir, manifest);
                    if (drift != null) {
                        failure = "content drift detected after the final manifest: " + drift;
                    }
                } catch (IOException error) {
                    failure = "persistence_failed: the retirement job could not be durably recorded: " + error.getMessage();
                    pending = null;
                }
            }
        }
        DeletionOutcome outcome = null;
        if (failure == null && plan != null && pending != null) {
            outcome = executePlannedDeletion(worldDir, plan, pending);
            if (outcome.failure == null) {
                try {
                    putJob(server, new Job(map, JobState.RETIRED, revision, pending.scheduledAt,
                            outcome.deletedFiles, outcome.deletedBytes, null, pending.manifest));
                    // The tombstone is durable now: the crash-protection marker and any
                    // placeholder residue are implementation state with no remaining purpose.
                    settleRetiredPlaceholder(server, map, worldDir, revision);
                } catch (IOException persistError) {
                    // The deletion is real and the durable marker exists: isRetired reads true
                    // through the file even if this row never landed. Report honestly — the next
                    // boot re-executes the persisted PENDING job idempotently and rewrites it.
                    failure = "persistence_failed: the payload is retired but the completion record would not persist: "
                            + persistError.getMessage();
                }
            } else {
                try {
                    putJob(server, new Job(map, JobState.FAILED, revision, pending.scheduledAt,
                            outcome.deletedFiles, outcome.deletedBytes, outcome.failure, pending.manifest));
                } catch (IOException persistError) {
                    SparkDLC.LOGGER.error("The partial retirement of {} failed to persist its failure record",
                            map, persistError);
                }
            }
        }
        finishOnlineRetirement(server, map, preflight, plan, outcome, failure, result);
    }

    /**
     * The terminal stage, back on the server thread: the maintenance lock releases and the
     * future completes with honest counts. Nothing is recreated — the logical source world is
     * gone by design and stays gone across restarts. Matches and editors never noticed: their
     * copies are template-keyed worlds of their own. This is the only path that ever completes
     * an execution after the lock was taken.
     */
    private static void finishOnlineRetirement(MinecraftServer server, Identifier map, Inspection preflight,
                                               @Nullable Plan plan,
                                               @Nullable DeletionOutcome outcome, @Nullable String failure,
                                               CompletableFuture<Inspection> result) {
        server.execute(() -> {
            try {
                boolean stopping = server.isStopping() || server.isStopped();
                List<String> notes = new ArrayList<>(preflight.notes());
                if (stopping) {
                    notes.add("server_stopping: the shutdown raced the retirement's completion;"
                            + " the persisted job and the safe points settle the payload state");
                }
                int deletedFiles = outcome == null ? 0 : outcome.deletedFiles;
                long deletedBytes = outcome == null ? 0 : outcome.deletedBytes;
                String finalFailure = failure;
                List<String> blocking = List.of();
                boolean retiredNow = false;
                if (failure == null && outcome != null && outcome.failure == null) {
                    // Success: the payload is durably retired. Counts are the true reclamation.
                    if (outcome.reclaimedDirs > 0) {
                        notes.add("reclaimed_dirs: " + outcome.reclaimedDirs + " emptied payload "
                                + "directories removed; kept content stays in place");
                    }
                    if (plan != null && !plan.kept.isEmpty()) {
                        notes.add("kept_files: " + plan.kept.size() + " file(s) deliberately stay behind"
                                + " (uncovered or unmapped content); see the inspection notes");
                    }
                    notes.add("retired_online: payload deleted with the source world saved, closed and retired;"
                            + " the logical dimension stays unloaded — matches and editors run on the template");
                    retiredNow = true;
                } else if (outcome != null && outcome.failure != null) {
                    // Partial deletion: true counts, capture stays forbidden (the FAILED job),
                    // every undeleted original file survives. Retryable.
                    finalFailure = "partial deletion: " + outcome.failure
                            + " — the remaining payload is preserved, capture stays forbidden and the retirement can be retried";
                    retiredNow = false;
                } else if (failure != null && outcome == null) {
                    // Pre-deletion abort — or a pipeline crash whose deletion progress is unknown.
                    // The persisted job already forbids capture either way; the safe points settle
                    // the payload, and nothing about the dimension's absence needs recovery.
                    notes.add(failure.startsWith("retirement pipeline crashed")
                            ? "retirement_crashed: the pipeline faulted; the persisted job keeps capture"
                            + " forbidden and the safe points settle the payload"
                            : "retirement_aborted: the execution aborted before any deletion;"
                            + " every original file is preserved");
                    retiredNow = false;
                } else if (failure != null) {
                    // Deletion succeeded but the completion record would not persist; the durable
                    // marker still carries the truth, so the source reads as retired.
                    retiredNow = outcome != null && outcome.failure == null;
                }
                result.complete(reworded(preflight, blocking, notes, deletedFiles, deletedBytes, retiredNow, finalFailure));
            } finally {
                synchronized (REGISTRY_LOCK) {
                    MAINTENANCE.remove(map, server);
                }
            }
        });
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
        List<Job> retired;
        synchronized (REGISTRY_LOCK) {
            pending = JOBS.values().stream().filter(job -> job.state == JobState.PENDING).toList();
            retired = JOBS.values().stream().filter(job -> job.state == JobState.RETIRED).toList();
        }
        for (Job job : pending) {
            // An online retirement of this source already owns its execution: the maintenance
            // lock means its worker may be deleting right now. The safe point must never race it
            // — the job is durably persisted either way, so skipping it here only means the next
            // safe point settles whatever the online pass leaves behind.
            if (maintenanceActive(server, job.map)) {
                SparkDLC.LOGGER.info("Skipping the pending retirement of {} at the {} safe point:"
                        + " an online execution already owns it", job.map, safePoint);
                continue;
            }
            executeJob(server, job, safePoint);
        }
        // Already-retired jobs — including the pre-redesign generation whose placeholder was an
        // actual recreated world — get their residue settled at every safe point too: the
        // durability premise is their own persisted row, and the pass is a no-op wherever the
        // template or the evidence is missing, so the unowned legacy directories are never touched.
        for (Job job : retired) {
            if (maintenanceActive(server, job.map)) {
                continue;
            }
            try {
                settleRetiredPlaceholder(server, job.map, worldDirOf(server, job.map), job.revision);
            } catch (Throwable failure) {
                SparkDLC.LOGGER.warn("The placeholder settlement of {} failed at the {} safe point; it retries",
                        job.map, safePoint, failure);
            }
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
            SlimeTemplateStore store = templates(root);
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
        try {
            putJob(server, new Job(map, JobState.RETIRED, job.revision, job.scheduledAt,
                    outcome.deletedFiles, outcome.deletedBytes, null, job.manifest));
            // The tombstone is durable now: settle the placeholder residue the deletion
            // (or a pre-redesign recreation) left behind.
            settleRetiredPlaceholder(server, map, worldDir, job.revision);
        } catch (IOException error) {
            // The payload is gone and the durable marker file is written, so isRetired still
            // reports the truth; the persisted registry row retries on the next boot.
            SparkDLC.LOGGER.error("Retired the source payload of {} but could not persist the retired record;"
                    + " the durable marker carries the truth and the job retries at boot", map, error);
        }
        SparkDLC.LOGGER.info("Retired the source payload of {} at the {} safe point: {} files, {} bytes reclaimed;"
                + " the template remains the only terrain copy", map, safePoint, outcome.deletedFiles, outcome.deletedBytes);
    }

    private static void failJob(MinecraftServer server, Job job, String failure) {
        try {
            putJob(server, new Job(job.map, JobState.FAILED, job.revision, job.scheduledAt,
                    job.deletedFiles, job.deletedBytes, failure, job.manifest));
        } catch (IOException error) {
            SparkDLC.LOGGER.error("Source retirement of {} failed ({}) and even the failure record would not persist;"
                    + " the in-memory failure state still protects the source for this session",
                    job.map, failure, error);
        }
        SparkDLC.LOGGER.error("Source retirement of {} failed: {}. The original files are preserved",
                job.map, failure);
    }

    /** The server-independent outcome of one deletion pass. */
    record DeletionOutcome(int deletedFiles, long deletedBytes, int reclaimedDirs, @Nullable String failure) {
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
                // Only a file that actually disappeared counts: an already-deleted candidate of
                // an interrupted earlier pass is a no-op, not a reclamation.
                if (Files.deleteIfExists(file.path)) {
                    deletedFiles++;
                    deletedBytes += file.bytes;
                }
            } catch (IOException error) {
                errors.add(file.path.getFileName() + ": " + error.getMessage());
            }
        }
        if (!errors.isEmpty()) {
            return new DeletionOutcome(deletedFiles, deletedBytes, 0,
                    deletedFiles + " file(s) deleted but " + errors.size() + " could not be: " + errors.get(0)
                            + (errors.size() > 1 ? " (+" + (errors.size() - 1) + " more)" : ""));
        }
        int reclaimedDirs = reclaimEmptyPayloadDirectories(worldDir);
        try {
            writeRetiredMarker(worldDir, job);
        } catch (IOException error) {
            return new DeletionOutcome(deletedFiles, deletedBytes, reclaimedDirs,
                    "payload deleted but the retired marker could not be written: " + error.getMessage());
        }
        return new DeletionOutcome(deletedFiles, deletedBytes, reclaimedDirs, null);
    }

    /**
     * Removes the now-empty native payload directories ({@code region}, {@code entities},
     * {@code poi} and {@code data} bottom-up). Only directories with nothing left inside go
     * away: any kept file — unknown content, uncovered chunks, foreign data — keeps its whole
     * parent chain, and the dimension directory itself always survives for the marker and the
     * empty logical world. A reclaim failure is housekeeping noise, never a retirement failure.
     */
    static int reclaimEmptyPayloadDirectories(Path worldDir) {
        int reclaimed = 0;
        List<Path> candidates = new ArrayList<>();
        for (String channel : SlimeChunkIo.CHANNELS) {
            candidates.add(worldDir.resolve(channel));
        }
        Path dataDir = worldDir.resolve("data");
        if (Files.isDirectory(dataDir, LinkOption.NOFOLLOW_LINKS)) {
            List<Path> dataTree;
            try (Stream<Path> stream = Files.walk(dataDir)) {
                dataTree = stream.filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
                        && !Files.isSymbolicLink(path))
                        .sorted(java.util.Comparator.comparingInt(Path::getNameCount).reversed()).toList();
            } catch (IOException error) {
                SparkDLC.LOGGER.warn("Could not enumerate {} for empty-directory reclamation", dataDir, error);
                dataTree = List.of();
            }
            candidates.addAll(0, dataTree); // deepest first, ahead of the channel roots
        }
        for (Path directory : candidates) {
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(directory)) {
                continue;
            }
            try {
                Files.delete(directory);
                reclaimed++;
            } catch (java.nio.file.DirectoryNotEmptyException stillUsed) {
                // Kept content lives here — exactly what must survive.
            } catch (IOException error) {
                SparkDLC.LOGGER.warn("Could not reclaim the empty payload directory {}", directory, error);
            }
        }
        return reclaimed;
    }

    private static void writeRetiredMarker(Path worldDir, Job job) throws IOException {
        Files.createDirectories(worldDir);
        Path marker = worldDir.resolve(RETIRED_MARKER);
        String content = job.map + "\n" + job.revision + "\n" + job.scheduledAt + "\n";
        Path temp = marker.resolveSibling(RETIRED_MARKER + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        // The marker is what tells the next boot the payload is gone on purpose: as durable as
        // the deletion it follows. / 标记告诉下次启动"载荷是有意删除的"：要和它之前的删除一样持久。
        forceFile(temp);
        try {
            Files.move(temp, marker, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException notAtomic) {
            Files.move(temp, marker, StandardCopyOption.REPLACE_EXISTING);
        }
        SlimeTemplateStore.forceDirectory(worldDir);
    }

    /** The outcome of one placeholder settlement pass, for honest reporting. */
    record SettleOutcome(int removedFiles, int removedDirs, int keptUnknown) {
    }

    /**
     * Files this implementation provably generated inside a retired dimension directory. The two
     * markers are ours by name alone. The rest is vanilla scaffolding: only files written
     * <b>after</b> the retired marker (strictly, not before it) can be placeholder noise —
     * before the redesign an empty world was recreated on top of the fresh deletion and its
     * first save stamped these files over the post-deletion state. Anything older is original
     * pre-retirement content the coverage scan deliberately kept, and anything outside this set
     * is unowned data: both stay behind untouched and are counted as kept.
     */
    private static final Set<String> PLACEHOLDER_SCAFFOLDING = Set.of(
            "data/raids.dat", "data/cardinal_world_components.dat");

    /**
     * Controlled settlement of one retired source's placeholder residue. Runs only when every
     * reliability premise holds: the durable RETIRED job record exists (the tombstone — the
     * marker file may go only because the registry now carries the truth), and the published
     * template still opens at the pinned revision. Then it deletes exactly what this
     * implementation generated — the retired and materialized markers unconditionally,
     * vanilla scaffolding written after the deletion finished — reclaims empty directories
     * bottom-up and finally the dimension root itself when nothing is left. Unknown, uncovered
     * or pre-deletion files are preserved and counted. Anything less reliable than these
     * premises — a missing template, an unreadable registry — makes the whole pass a no-op:
     * the placeholder is the last evidence of the source and must never vanish silently.
     */
    static SettleOutcome settleRetiredPlaceholder(MinecraftServer server, Identifier map, Path worldDir,
                                                  String revision) {
        // The online worker owns a source already closed on the server thread. Other entry
        // points run on that thread and still check for a loaded world before housekeeping.
        boolean onlineOwner = maintenanceActive(server, map);
        if (isVanillaDimension(map) || checkPathContainment(saveRoot(server), worldDir, map) != null
                || !onlineOwner && server.getWorld(RegistryKey.of(RegistryKeys.WORLD, map)) != null
                && !server.isStopping() && !server.isStopped()) return new SettleOutcome(0, 0, 0);
        try {
            Path root = saveRoot(server).toAbsolutePath().normalize();
            for (Path path = worldDir.toAbsolutePath().normalize(); path.startsWith(root); path = path.getParent()) {
                if (Files.isSymbolicLink(path)) return new SettleOutcome(0, 0, 0);
                if (path.equals(root)) break;
            }
            if (Files.exists(worldDir, LinkOption.NOFOLLOW_LINKS)
                    && !worldDir.toRealPath().startsWith(root.toRealPath().resolve("dimensions").resolve(map.getNamespace())))
                return new SettleOutcome(0, 0, 0);
            NbtCompound disk = NbtIo.readCompressed(registryPath(server), NbtSizeTracker.ofUnlimitedBytes());
            if (disk == null || decodeRegistryNbt(disk).stream().noneMatch(saved -> saved.map.equals(map)
                    && saved.state == JobState.RETIRED && saved.revision.equals(revision)))
                return new SettleOutcome(0, 0, 0);
        } catch (IOException invalidEvidence) { return new SettleOutcome(0, 0, 0); }
        Path marker = worldDir.resolve(RETIRED_MARKER);
        if (!Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)) {
            return new SettleOutcome(0, 0, 0);
        }
        if (!templateMatchesRevision(server, map, revision)) {
            return new SettleOutcome(0, 0, 0);
        }
        long markerMillis;
        try {
            markerMillis = Files.getLastModifiedTime(marker, LinkOption.NOFOLLOW_LINKS).toMillis();
        } catch (IOException error) {
            return new SettleOutcome(0, 0, 0);
        }
        List<Path> files;
        try (Stream<Path> stream = Files.walk(worldDir)) {
            files = stream.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    && !Files.isSymbolicLink(path)).toList();
        } catch (IOException error) {
            SparkDLC.LOGGER.warn("Could not scan the retired placeholder of {} for settlement", map, error);
            return new SettleOutcome(0, 0, 0);
        }
        int removedFiles = 0;
        int keptUnknown = 0;
        // Deepest files first is irrelevant for deletion order but the marker must go last among
        // the removals: while it exists, a crash mid-settlement still reads as retired through it.
        List<Path> ordered = new ArrayList<>(files);
        ordered.remove(marker);
        ordered.add(marker);
        for (Path file : ordered) {
            String relative = relativize(worldDir, file);
            boolean implementationOwned = file.equals(marker)
                    || relative.equals(SlimeImportLayout.MATERIALIZED_MARKER);
            if (!implementationOwned && PLACEHOLDER_SCAFFOLDING.contains(relative)) {
                try {
                    implementationOwned = Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toMillis() >= markerMillis;
                } catch (IOException error) {
                    implementationOwned = false;
                }
            }
            if (!implementationOwned) {
                keptUnknown++;
                continue;
            }
            try {
                if (Files.deleteIfExists(file)) {
                    removedFiles++;
                }
            } catch (IOException error) {
                keptUnknown++;
                SparkDLC.LOGGER.warn("Could not remove the placeholder file {} of {}", relativize(worldDir, file), map, error);
            }
        }
        int removedDirs = reclaimEmptyPayloadDirectories(worldDir);
        // The dimension root itself goes when nothing — known or unknown — remains inside it.
        // Any kept file holds the whole chain in place, so this can never eat unowned data.
        try {
            if (Files.deleteIfExists(worldDir)) {
                removedDirs++;
            }
        } catch (java.nio.file.DirectoryNotEmptyException stillUsed) {
            // Kept content lives here — exactly what must survive.
        } catch (IOException error) {
            SparkDLC.LOGGER.warn("Could not remove the emptied dimension directory of {}", map, error);
        }
        if (removedFiles > 0 || removedDirs > 0) {
            SparkDLC.LOGGER.info("Settled the retired placeholder of {}: {} implementation file(s) and {} empty"
                    + " directorie(s) removed, {} unowned file(s) preserved", map, removedFiles, removedDirs, keptUnknown);
        }
        return new SettleOutcome(removedFiles, removedDirs, keptUnknown);
    }

    /** Cheap reliability gate for settlement: the live template still opens at the pinned revision. */
    private static boolean templateMatchesRevision(MinecraftServer server, Identifier map, String revision) {
        try {
            SlimeTemplateStore store = templates(saveRoot(server));
            if (!store.exists(map.toString())) {
                return false;
            }
            try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
                return revision.equals(archive.revision());
            }
        } catch (IOException error) {
            return false;
        }
    }

    // =============================================================================================
    // Test seams
    // =============================================================================================

    /**
     * Clears the in-memory registry cache; the regression tests use this to force a reload from
     * the on-disk document exactly as a restart would. Never a production path — the cache
     * invalidates by server instance already.
     */
    public static void resetForTests() {
        synchronized (REGISTRY_LOCK) {
            registryOwner = null;
            JOBS.clear();
            jobsUnknown = false;
            registryBlocked = null;
        }
    }
}
