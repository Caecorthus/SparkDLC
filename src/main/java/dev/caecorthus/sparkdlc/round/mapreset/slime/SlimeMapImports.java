package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.WorldGenerationProgressListener;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.dimension.DimensionOptions;
import org.jetbrains.annotations.Nullable;

/**
 * Committed hot imports for Anvil directories, configuration-less inbox worlds and SparkMap
 * archives (see {@link SlimeImportLayout}). The worker scans and validates inputs; world and
 * registry changes run on the server thread. Anvil inputs use a temporary conversion world,
 * while template inputs register directly from their metadata without materializing source terrain.
 *
 * <p>Successful vanilla/inbox inputs move to their formal directory; template staging inputs are
 * removed after the archive and catalog are secured. Failures preserve the input and replace its
 * ready marker with a sibling {@code .failed} note. Inputs whose dimension options are unresolved
 * remain cataloged drafts and re-check after registry reload or restart. Configuration-less inbox
 * inputs use an empty generator for conversion and remain closed for voting until configured.
 * Recovery restores template-backed map identities, never placeholder source worlds.
 * 提交标记驱动的地图热导入：worker 扫描与校验，服务器线程负责世界及注册表变更。
 * 原版输入只在首次转换时创建临时世界，模板直接按元数据注册；失败保留输入并写 .failed。
 * 维度配置未解析的输入保留为编目草稿，重载或重启后重检；已模板化地图恢复身份而不重建原图世界。
 */
public final class SlimeMapImports {

    /** Validation problems reported by {@link #validateOpen}; the names end the translation keys. */
    public enum OpenProblem { WORLD_UNLOADED, TEMPLATE_MISSING, TEMPLATE_IMPORTING, BROKEN, MISSING_SPAWN, INVALID_CONFIGURATION, MISSING_PLAY_AREA }

    /** Catalog lifecycle of one imported map. */
    public enum CatalogState { ACTIVE, DRAFT, BROKEN }

    /**
     * Public status snapshot for administration and tests. State semantics for surfaces:
     * {@code ACTIVE} means the template-backed map is registered — it may still be
     * closed for missing configuration ({@code missing} lists the validation keys, empty for a
     * complete setup); {@code DRAFT} means the data is secured but no dimension type or generator
     * could be determined yet — the map waits for a datapack reload, stays closed and cannot be
     * edited; {@code BROKEN} means an explicit configuration failed to decode ({@code failure}
     * carries the reason) — the map stays closed until the input is repaired and re-imported.
     * An ACTIVE map with a non-empty {@code missing} is exactly the "imported but pending
     * configuration" state: editable, closed, never auto-enabled.
     * 面向管理与测试的公开状态快照。状态语义：ACTIVE 模板地图已注册——缺配置时仍保持关闭
     * （missing 列出校验键，配置完整为空）；DRAFT 数据已保全但维度类型/生成器尚未能确定——地图等待
     * 数据包重载，保持关闭且不可编辑；BROKEN 显式配置解码失败（failure 携带原因）——输入修复并重新导入前
     * 保持关闭。ACTIVE 且 missing 非空正是"已导入待配置"状态：可编辑、已关闭、绝不自动开放。
     */
    public record ImportInfo(Identifier map, CatalogState state, boolean templateInstalled,
                             List<String> missing, @Nullable String failure) {
    }

    private enum Kind { VANILLA, TEMPLATE, INBOX }

    private static final int SCAN_PERIOD_TICKS = 100;
    private static final Map<Identifier, CatalogEntry> CATALOG = new LinkedHashMap<>();
    private static final LinkedBlockingQueue<Completion> COMPLETIONS = new LinkedBlockingQueue<>();
    private static final Deque<WorkItem> PENDING_EXECUTIONS = new ArrayDeque<>();
    private static final List<java.util.concurrent.CompletableFuture<MapImportScanStatus>> SCAN_REQUESTS = new ArrayList<>();
    private static @Nullable MinecraftServer owner;
    private static @Nullable SlimeTemplateStore store;
    private static @Nullable ExecutorService io;
    private static boolean scanning;
    private static @Nullable WorkItem running;
    private static boolean recoveryDone;
    private static int scanCountdown;
    private static boolean recheckRequested;
    /** Tallies of the most recently settled scan batch; null until the first batch completes. */
    private static volatile @Nullable MapImportScanStatus lastScan;
    /**
     * The live scan batch: accumulates scan-time decisions and tracks every queued execution to
     * its terminal outcome. Null outside a scan cycle. Scan requests complete only when this
     * batch settles — never at scan consumption time — and {@link #scanning} stays true for the
     * whole batch so no periodic scan starts on top of unfinished work.
     */
    private static @Nullable ScanBatch batch;

    /** One scan cycle's accumulating tallies; server-thread confined like the rest of the pipeline. */
    /** Package-visible for the tally unit tests; server-thread confined in production. */
    static final class ScanBatch {
        int scanned;
        int imported;
        int queued;
        int failed;
        final List<String> failures = new ArrayList<>();
        final java.util.Set<Identifier> tracked = new java.util.HashSet<>();

        void reject(String subject, String reason) {
            failed++;
            failures.add(subject + ": " + reason);
        }

        boolean settles() {
            for (Identifier map : tracked) {
                if (inPipeline(map)) {
                    return false;
                }
            }
            return true;
        }

        MapImportScanStatus tallies() {
            return new MapImportScanStatus(scanned, imported, queued, failed, failures);
        }
    }

    private SlimeMapImports() {
    }

    // =============================================================================================
    // Lifecycle (server thread)
    // =============================================================================================

    public static synchronized void start(MinecraftServer server, SlimeTemplateStore templateStore) {
        if (owner == server) {
            return;
        }
        owner = server;
        store = templateStore;
        scanning = false;
        running = null;
        scanCountdown = 0;
        recheckRequested = false;
        recoveryDone = false;
        PENDING_EXECUTIONS.clear();
        COMPLETIONS.clear();
        SCAN_REQUESTS.clear();
        lastScan = null;
        batch = null;
        io = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "SparkDLC Slime imports");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        MapControl.unavailableOverride(SlimeMapImports::incompleteOverride);
        loadCatalog(server);
    }

    /** END_SERVER_TICK entry point: consumes worker results and drives the execution queue. */
    public static synchronized void tick(MinecraftServer server) {
        if (owner != server || io == null) {
            return;
        }
        drainCompletions(server);
        if (scanCountdown-- <= 0 && !scanning) {
            scanCountdown = SCAN_PERIOD_TICKS;
            startScan(server);
        }
    }

    /** SERVER_STOPPING: stop the worker; worlds persist natively and the catalog is durable. */
    public static synchronized void stop(MinecraftServer server) {
        if (owner != server) {
            return;
        }
        for (java.util.concurrent.CompletableFuture<MapImportScanStatus> request : SCAN_REQUESTS) {
            request.completeExceptionally(new IOException("Server is stopping before the scan completed"));
        }
        SCAN_REQUESTS.clear();
        if (io != null) {
            io.shutdownNow();
        }
        io = null;
    }

    /** SERVER_STOPPED: forget the session. World keys are shared by every singleplayer save. */
    public static synchronized void clear(MinecraftServer server) {
        if (owner != server) {
            return;
        }
        owner = null;
        store = null;
        CATALOG.clear();
        COMPLETIONS.clear();
        PENDING_EXECUTIONS.clear();
        SCAN_REQUESTS.clear();
        lastScan = null;
        batch = null;
        scanning = false;
        running = null;
        recheckRequested = false;
    }

    // =============================================================================================
    // Administration surface
    // =============================================================================================

    /** Snapshot of every cataloged import. */
    public static synchronized List<ImportInfo> status() {
        List<ImportInfo> out = new ArrayList<>();
        for (CatalogEntry entry : CATALOG.values()) {
            out.add(entry.info());
        }
        return out;
    }

    /** Cheap draft re-validation trigger: datapack reloads and vote-enable attempts call this. */
    public static synchronized void requestRecheck() {
        recheckRequested = true;
    }

    /**
     * Refreshes one cataloged import's configuration gaps after the editor published a new
     * configuration: the missing list is recomputed from the authoritative published config, so
     * a completed setup stops carrying its import-time gaps. This never opens anything by
     * itself — a closed map stays closed until the administrator enables it explicitly, and
     * validation runs again at that point.
     *
     * <p>A BROKEN entry whose failure was the undecodable carried {@code MapConfiguration} heals
     * back to ACTIVE here: the editor just published a config the server itself validated, which
     * supersedes the broken probe. Entries broken for any other reason (catalog dimension
     * options, restoration failures) stay broken — publishing a config cannot repair those.
     * Server thread only.
     * 编辑器发布新配置后刷新一条编目导入的配置缺口：missing 按权威已发布配置重算，
     * 完成的设置不再背负导入时的缺口。此操作绝不自行开放——关闭的地图保持关闭，直到管理员显式启用，
     * 启用时还会再次校验。因随附 MapConfiguration 无法解码而 BROKEN 的条目在这里愈合回 ACTIVE：
     * 编辑器刚发布了服务端自身校验过的配置，取代了损坏探针。其他原因（编目维度选项、恢复失败）
     * 损坏的条目保持损坏——发布配置无法修复那些。仅限服务器线程。
     */
    public static synchronized void publishedConfigurationChanged(MinecraftServer server, Identifier map, NbtCompound publishedConfig) {
        if (!server.isOnThread()) {
            throw new IllegalStateException("import catalog updates must run on the server thread");
        }
        CatalogEntry entry = CATALOG.get(map);
        if (entry == null) {
            return;
        }
        List<String> missing = dev.caecorthus.sparkdlc.mapedit.MapEditValidation.validate(publishedConfig).stream()
                .map(dev.caecorthus.sparkdlc.mapedit.MapEditValidation.Problem::key).distinct().toList();
        CatalogState state = entry.state;
        String failure = entry.failure;
        if (state == CatalogState.BROKEN && failure != null && failure.contains("MapConfiguration")) {
            state = CatalogState.ACTIVE;
            failure = null;
            SparkDLC.LOGGER.info("Imported Slime map {} healed through a published configuration; it stays closed"
                    + " until an administrator enables it in the editor's voting settings", map);
        }
        if (missing.equals(entry.missing) && state == entry.state) {
            return;
        }
        putCatalog(server, new CatalogEntry(map, state, entry.templateInstalled, entry.encodedOptions,
                entry.probeMetadata, entry.probeLevelData, missing, failure));
        if (!missing.isEmpty()) {
            SparkDLC.LOGGER.info("Imported Slime map {} still misses configuration {} after publishing;"
                    + " it stays closed", map, missing);
        }
    }

    // =============================================================================================
    // Explicit import scanning (administration surface; server thread)
    // =============================================================================================

    /** One observation of the import scanner, for administration surfaces and the maintenance UI. */
    public record ScanSnapshot(boolean scanning, @Nullable MapImportScanStatus last) {
    }

    /**
     * Triggers an out-of-cycle scan for committed inputs and returns a future completed with its
     * tallies once the scan's batch reaches its terminal outcome: the scan itself is consumed on
     * the server thread, and then every input it newly queued finishes — imported and registered,
     * failed with a recorded reason, or deferred as a draft. Requests that arrive while a scan or
     * its batch is in flight attach to it — the pipeline is idempotent by design: inputs without
     * their {@code .ready} marker are invisible, inputs of an already cataloged id are safe
     * no-ops (counted nowhere), and nothing is ever imported twice. Server thread only.
     * 周期外主动触发一次导入扫描；返回的 future 在扫描批次到达终局时完成：扫描在服务器线程消费后，
     * 其新入队的每个输入还要走完——导入并注册、记录原因的失败、或递延为草稿。扫描或批次进行中到达的
     * 请求挂接到同一批次——流水线设计上幂等：无 {@code .ready} 标记的输入不可见，已编目 id 的输入
     * 是安全空操作（不计入任何计数），任何内容都不会重复导入。仅限服务器线程。
     */
    public static synchronized java.util.concurrent.CompletableFuture<MapImportScanStatus> requestScan(MinecraftServer server) {
        java.util.concurrent.CompletableFuture<MapImportScanStatus> future = new java.util.concurrent.CompletableFuture<>();
        if (owner != server || io == null) {
            future.completeExceptionally(new IOException("Slime import scanning is not running on this server"));
            return future;
        }
        if (!server.isOnThread()) {
            future.completeExceptionally(new IllegalStateException("import scans must be requested on the server thread"));
            return future;
        }
        SCAN_REQUESTS.add(future);
        if (!scanning) {
            // Bypass the periodic countdown; the completion resets it so the periodic cadence
            // continues undisturbed afterwards.
            startScan(server);
        }
        return future;
    }

    /** Current scanner observation: whether a scan is in flight plus the newest consumed tallies. */
    public static synchronized ScanSnapshot scanStatus(MinecraftServer server) {
        if (owner != server) {
            return new ScanSnapshot(false, null);
        }
        return new ScanSnapshot(scanning, lastScan);
    }

    /** Whether one map id currently sits in the import execution pipeline. Package-visible for retirement blocking. */
    static synchronized boolean isImporting(Identifier map) {
        return inPipeline(map);
    }

    // =============================================================================================
    // mapControl validation (server thread, shared with MapControl)
    // =============================================================================================

    /** Validate the published configuration explicitly when an administrator enables a map. */
    public static List<OpenProblem> validateOpen(MinecraftServer server, Identifier map) {
        MapRegistryEntry registryEntry = MapRegistry.getInstance().getMap(map);
        Identifier dimension = registryEntry == null ? map : registryEntry.dimensionId();
        CatalogEntry entry = CATALOG.get(dimension);
        if (entry != null && entry.state == CatalogState.BROKEN) return List.of(OpenProblem.BROKEN);
        try {
            NbtCompound config = SlimeMapEdits.publishedConfig(dimension);
            List<OpenProblem> problems = new ArrayList<>();
            for (var problem : dev.caecorthus.sparkdlc.mapedit.MapEditValidation.validate(config)) {
                OpenProblem reason = switch (problem.key()) {
                    case "missing_spawn" -> OpenProblem.MISSING_SPAWN;
                    case "missing_play_area" -> OpenProblem.MISSING_PLAY_AREA;
                    default -> OpenProblem.INVALID_CONFIGURATION;
                };
                if (!problems.contains(reason)) problems.add(reason);
            }
            return problems;
        } catch (java.nio.file.NoSuchFileException missing) {
            boolean pending = SlimeMaps.status(server).stream().anyMatch(status -> status.dimension().equals(dimension)
                    && (status.phase() == SlimeMaps.Phase.QUEUED || status.phase() == SlimeMaps.Phase.IMPORTING));
            return List.of(pending || entry != null && entry.state == CatalogState.DRAFT
                    ? OpenProblem.TEMPLATE_IMPORTING : OpenProblem.TEMPLATE_MISSING);
        } catch (IOException | RuntimeException invalid) {
            return List.of(OpenProblem.BROKEN);
        }
    }

    private static @Nullable ServerWorld worldOf(MinecraftServer server, Identifier dimension) {
        return server.getWorld(RegistryKey.of(RegistryKeys.WORLD, dimension));
    }


    private static @Nullable String incompleteOverride(MinecraftServer server, Identifier map) {
        MapRegistryEntry registered = MapRegistry.getInstance().getMap(map);
        CatalogEntry entry = CATALOG.get(registered == null ? map : registered.dimensionId());
        return entry != null && (entry.state != CatalogState.ACTIVE || !entry.missing.isEmpty())
                ? MapControl.INCOMPLETE_REASON : null;
    }

    // =============================================================================================
    // Catalog persistence (server-thread writes; gzip + atomic rename)
    // =============================================================================================

    private record CatalogEntry(Identifier map, CatalogState state, boolean templateInstalled,
                                @Nullable NbtCompound encodedOptions, @Nullable NbtCompound probeMetadata,
                                @Nullable NbtCompound probeLevelData, List<String> missing, @Nullable String failure) {
        ImportInfo info() {
            return new ImportInfo(map, state, templateInstalled, List.copyOf(missing), failure);
        }
    }

    private static Path catalogPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(SlimeImportLayout.CATALOG_FILE);
    }

    private static void loadCatalog(MinecraftServer server) {
        CATALOG.clear();
        Path file = catalogPath(server);
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            NbtCompound root = NbtIo.readCompressed(file, NbtSizeTracker.ofUnlimitedBytes());
            if (root == null || !SlimeSourceWorldIO.CATALOG_FORMAT.equals(root.getString("Format"))) {
                SparkDLC.LOGGER.warn("Ignoring unrecognized Slime import catalog {}", file);
                return;
            }
            NbtList entries = root.getList("Entries", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < entries.size(); i++) {
                NbtCompound tag = entries.getCompound(i);
                Identifier id = Identifier.tryParse(tag.getString("Map"));
                if (id == null) {
                    continue;
                }
                CatalogState state;
                try {
                    state = CatalogState.valueOf(tag.getString("State"));
                } catch (IllegalArgumentException unknown) {
                    state = CatalogState.BROKEN;
                }
                List<String> missing = new ArrayList<>();
                for (NbtElement element : tag.getList("Missing", NbtElement.STRING_TYPE)) {
                    missing.add(element.asString());
                }
                CATALOG.put(id, new CatalogEntry(id, state, tag.getBoolean("TemplateInstalled"),
                        tag.contains("Options", NbtElement.COMPOUND_TYPE) ? tag.getCompound("Options") : null,
                        tag.contains("ProbeMetadata", NbtElement.COMPOUND_TYPE) ? tag.getCompound("ProbeMetadata") : null,
                        tag.contains("ProbeLevelData", NbtElement.COMPOUND_TYPE) ? tag.getCompound("ProbeLevelData") : null,
                        missing, tag.contains("Failure", NbtElement.STRING_TYPE) ? tag.getString("Failure") : null));
            }
        } catch (IOException error) {
            SparkDLC.LOGGER.error("Could not read the Slime import catalog {}; imported source worlds may need re-import", file, error);
        }
    }

    private static void saveCatalog(MinecraftServer server) throws IOException {
        NbtCompound root = new NbtCompound();
        root.putString("Format", SlimeSourceWorldIO.CATALOG_FORMAT);
        root.putInt("Version", SlimeSourceWorldIO.CATALOG_VERSION);
        NbtList entries = new NbtList();
        for (CatalogEntry entry : CATALOG.values()) {
            NbtCompound tag = new NbtCompound();
            tag.putString("Map", entry.map.toString());
            tag.putString("State", entry.state.name());
            tag.putBoolean("TemplateInstalled", entry.templateInstalled);
            if (entry.encodedOptions != null) {
                tag.put("Options", entry.encodedOptions.copy());
            }
            if (entry.probeMetadata != null) {
                tag.put("ProbeMetadata", entry.probeMetadata.copy());
            }
            if (entry.probeLevelData != null) {
                tag.put("ProbeLevelData", entry.probeLevelData.copy());
            }
            NbtList missing = new NbtList();
            for (String item : entry.missing) {
                missing.add(NbtString.of(item));
            }
            tag.put("Missing", missing);
            if (entry.failure != null) {
                tag.putString("Failure", entry.failure);
            }
            entries.add(tag);
        }
        root.put("Entries", entries);
        Path file = catalogPath(server);
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        NbtIo.writeCompressed(root, temp);
        try {
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException notAtomic) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void putCatalog(MinecraftServer server, CatalogEntry entry) {
        CATALOG.put(entry.map, entry);
        try {
            saveCatalog(server);
        } catch (IOException error) {
            SparkDLC.LOGGER.error("Could not persist the Slime import catalog; restart recovery of {} is at risk", entry.map, error);
        }
    }

    // =============================================================================================
    // Pipeline data types
    // =============================================================================================

    private sealed interface Completion {
        record ScanResult(List<ScanInput> inputs, List<SlimeImportValidator.MalformedInput> malformed,
                          @Nullable String scanFailure) implements Completion {
        }

        record JobDone(WorkItem item, @Nullable Prepared prepared, @Nullable String failure) implements Completion {
        }
    }

    /** One committed input discovered by the scan, or a catalog-derived execution (null paths). */
    private record ScanInput(Kind kind, Identifier map, @Nullable Path importing, @Nullable Path ready) {
    }

    /** What one execution needs the worker to do before the server thread can finish it. */
    private record WorkItem(ScanInput input, boolean installTemplate, boolean renameVanilla) {
    }

    /** Heavy worker output: validated probe payloads plus installation/materialization effects. */
    private record Prepared(@Nullable NbtCompound levelData, @Nullable NbtCompound metadata) {
    }

    // =============================================================================================
    // Worker pipeline: scan → server-thread decision → worker prepare → server-thread execute
    // =============================================================================================

    private static void startScan(MinecraftServer server) {
        scanning = true;
        ExecutorService worker = io;
        if (worker == null) {
            scanning = false;
            return;
        }
        Path dimensionsRoot = dimensionsRoot(server);
        Path templatesRoot = templatesRoot(server);
        Path inboxRoot = inboxRoot(server);
        worker.execute(() -> {
            List<ScanInput> inputs = new ArrayList<>();
            List<SlimeImportValidator.MalformedInput> malformed = new ArrayList<>();
            String scanFailure = null;
            // Every source enumerates in isolation: a failure of one (an unreadable dimensions
            // tree, an inbox directory that cannot even be created) never blinds the others —
            // it surfaces as the batch's scan failure line instead.
            try {
                for (SlimeImportValidator.VanillaCandidate candidate : SlimeImportValidator.scanVanillaInputs(dimensionsRoot, malformed)) {
                    inputs.add(new ScanInput(Kind.VANILLA, candidate.dimension(), candidate.importing(), candidate.ready()));
                }
            } catch (Throwable failure) {
                SparkDLC.LOGGER.error("Slime import scan could not enumerate vanilla inputs", failure);
                scanFailure = mergeScanFailure(scanFailure, failure);
            }
            try {
                // The inbox directory is created here, on first scan of a running server: the
                // administration surfaces point at the save-relative path, and the directory
                // simply exists by the time an administrator goes looking for it.
                Files.createDirectories(inboxRoot);
                for (SlimeImportValidator.VanillaCandidate candidate : SlimeImportValidator.scanInboxInputs(inboxRoot, malformed)) {
                    inputs.add(new ScanInput(Kind.INBOX, candidate.dimension(), candidate.importing(), candidate.ready()));
                }
            } catch (Throwable failure) {
                SparkDLC.LOGGER.error("Slime import scan could not enumerate inbox inputs", failure);
                scanFailure = mergeScanFailure(scanFailure, failure);
            }
            try {
                for (SlimeImportValidator.TemplateCandidate candidate : SlimeImportValidator.scanTemplateInputs(templatesRoot, malformed)) {
                    inputs.add(new ScanInput(Kind.TEMPLATE, candidate.mapId(), candidate.importing(), candidate.ready()));
                }
            } catch (Throwable failure) {
                SparkDLC.LOGGER.error("Slime import scan could not enumerate template inputs", failure);
                scanFailure = mergeScanFailure(scanFailure, failure);
            }
            COMPLETIONS.add(new Completion.ScanResult(inputs, malformed, scanFailure));
        });
    }

    private static @Nullable String mergeScanFailure(@Nullable String existing, Throwable failure) {
        String line = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
        return existing == null ? line : existing + "; " + line;
    }

    private static Path dimensionsRoot(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve("dimensions");
    }

    private static Path templatesRoot(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates");
    }

    /**
     * The configuration-less inbox of the running save, exposed for administration surfaces that
     * tell administrators where plain world copies belong (see {@link SlimeImportLayout#INBOX_DIRECTORY}).
     * 运行中存档的无配置收件箱，向管理界面公开，用于告知管理员普通世界副本应投放的位置
     * （见 {@link SlimeImportLayout#INBOX_DIRECTORY}）。
     */
    public static Path inboxRoot(MinecraftServer server) {
        return SlimeImportLayout.inboxRoot(server.getSavePath(WorldSavePath.ROOT));
    }

    /** The materialization scratch directory of a template import: the vanilla input location. */
    private static Path scratchPath(MinecraftServer server, Identifier map) {
        return dimensionsRoot(server).resolve(map.getNamespace())
                .resolve(map.getPath() + SlimeImportLayout.IMPORTING_DIR_SUFFIX);
    }

    private static void drainCompletions(MinecraftServer server) {
        Completion completion;
        while ((completion = COMPLETIONS.poll()) != null) {
            if (completion instanceof Completion.ScanResult scan) {
                // scanning stays true until the batch settles: scan consumption only starts the
                // queued executions, it is not the end of the scan cycle.
                consumeScan(server, scan);
            } else if (completion instanceof Completion.JobDone done) {
                WorkItem finished = running;
                running = null;
                if (finished != null && finished == done.item()) {
                    finishJob(server, done);
                }
            }
        }
        if (running == null && !PENDING_EXECUTIONS.isEmpty()) {
            // Executions of a map under active retirement maintenance defer in place: the
            // materialization and rename phases write into the very dimension directory the
            // retirement is verifying and deleting. Other maps' work proceeds unaffected, and
            // the deferred items resume automatically once the lock releases.
            WorkItem next = null;
            for (WorkItem candidate : PENDING_EXECUTIONS) {
                if (!SourceMapRetirement.maintenanceActive(server, candidate.input().map())) {
                    next = candidate;
                    break;
                }
            }
            if (next != null) {
                PENDING_EXECUTIONS.remove(next);
                startJob(server, next);
            }
        }
    }

    private static void consumeScan(MinecraftServer server, Completion.ScanResult scan) {
        if (!recoveryDone) {
            recoveryDone = true;
            recoverCatalogEntries(server);
        }
        ScanBatch cycle = new ScanBatch();
        cycle.scanned = scan.inputs().size();
        if (scan.scanFailure() != null) {
            // The enumeration itself broke: no input directory is touched — rejectInput would
            // write .failed notes onto the scan roots — but the failure is surfaced honestly.
            cycle.reject("scan enumeration", scan.scanFailure());
        }
        for (SlimeImportValidator.MalformedInput malformed : scan.malformed()) {
            rejectInput(malformed.path(), malformed.reason());
            cycle.reject(malformed.path().getFileName().toString(), malformed.reason());
        }
        boolean recheck = recheckRequested;
        recheckRequested = false;
        for (ScanInput input : scan.inputs()) {
            // The worker may finish a scan after another queued item already consumed this input.
            // Ignore stale paths before checking the now-registered id, or a successful import can
            // acquire a spurious .failed marker from its own earlier scan snapshot.
            if (input.importing() == null || input.ready() == null
                    || !Files.exists(input.importing(), LinkOption.NOFOLLOW_LINKS)
                    || !Files.isRegularFile(input.ready(), LinkOption.NOFOLLOW_LINKS)
                    || inPipeline(input.map())) {
                cycle.scanned--;
                continue;
            }
            String rejection = rejectReason(server, input);
            if (rejection != null) {
                rejectInput(input.importing(), rejection);
                // Inputs refused because the same id already exists are deliberate no-ops of the
                // idempotent pipeline: safe skips, counted nowhere — never successes, never failures.
                if (!rejection.contains("already")) {
                    cycle.reject(input.map().toString(), rejection);
                }
            } else {
                PENDING_EXECUTIONS.add(new WorkItem(input,
                        input.kind() == Kind.TEMPLATE, input.kind() != Kind.TEMPLATE));
                cycle.tracked.add(input.map());
                cycle.queued++;
            }
        }
        if (recheck) {
            retryDrafts(server);
        }
        batch = cycle;
        settleBatch(server);
    }

    /**
     * Completes the live batch once every queued execution reached its terminal outcome: the
     * tallies become the newest observation, scan requests complete, the scanner idles again and
     * the periodic cadence restarts from here. With nothing queued the batch settles immediately
     * at scan consumption — zero-import scans never dangle. Executions that did not originate in
     * this scan (recovery, draft retries) are never tracked here.
     */
    private static void settleBatch(MinecraftServer server) {
        ScanBatch cycle = batch;
        if (cycle == null || !cycle.settles()) {
            return;
        }
        batch = null;
        MapImportScanStatus tallies = cycle.tallies();
        lastScan = tallies;
        scanning = false;
        scanCountdown = SCAN_PERIOD_TICKS;
        for (java.util.concurrent.CompletableFuture<MapImportScanStatus> request : SCAN_REQUESTS) {
            request.complete(tallies);
        }
        SCAN_REQUESTS.clear();
    }

    // ---------------------------------------------------------------------------------------------
    // Server-thread decisions (cheap, registry-dependent; pure cores unit-tested)
    // ---------------------------------------------------------------------------------------------

    /**
     * Same-id refusal predicates: a cataloged import, a live world or a registered map of this id
     * makes every foreign input for the same id inadmissible. Pure for tests.
     */
    static boolean isForeignId(boolean cataloged, boolean worldLoaded, boolean mapRegistered) {
        return cataloged || worldLoaded || mapRegistered;
    }

    /** Data-version compatibility check, pure for tests. */
    static boolean isDataVersionCompatible(int templateVersion) {
        return templateVersion == SharedConstants.getGameVersion().getSaveVersion().getId();
    }

    private static @Nullable String rejectReason(MinecraftServer server, ScanInput input) {
        if (isForeignId(CATALOG.containsKey(input.map()), worldOf(server, input.map()) != null,
                MapRegistry.getInstance().getMap(input.map()) != null)) {
            return "a world or registered map with id " + input.map() + " already exists";
        }
        if (Files.exists(formalDir(server, input.map()), LinkOption.NOFOLLOW_LINKS)) {
            return "the formal dimension directory already exists";
        }
        if (input.kind() == Kind.TEMPLATE) {
            try {
                if (store != null && store.exists(input.map().toString())) {
                    return "a formal template for " + input.map() + " already exists";
                }
            } catch (IOException corrupt) {
                return "the existing template for " + input.map() + " is unreadable: " + corrupt.getMessage();
            }
        }
        return null;
    }

    private static Path formalDir(MinecraftServer server, Identifier map) {
        return ((SlimeServerAccessor) server).sparkdlc$getSession()
                .getWorldDirectory(RegistryKey.of(RegistryKeys.WORLD, map)).toAbsolutePath().normalize();
    }

    private static boolean inPipeline(Identifier map) {
        if (running != null && running.input().map().equals(map)) {
            return true;
        }
        for (WorkItem item : PENDING_EXECUTIONS) {
            if (item.input().map().equals(map)) {
                return true;
            }
        }
        return false;
    }

    // =============================================================================================
    // Worker preparation jobs
    // =============================================================================================

    private static void startJob(MinecraftServer server, WorkItem item) {
        running = item;
        ExecutorService worker = io;
        SlimeTemplateStore templateStore = store;
        if (worker == null || templateStore == null) {
            running = null;
            return;
        }
        worker.execute(() -> {
            try {
                Prepared prepared = prepare(server, templateStore, item);
                COMPLETIONS.add(new Completion.JobDone(item, prepared, null));
            } catch (Throwable failure) {
                COMPLETIONS.add(new Completion.JobDone(item, null,
                        failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage()));
            }
        });
    }

    /**
     * Heavy off-thread preparation: symlink refusal, Anvil header validation, level.dat reading
     * (vanilla), template installation, data-version verification and materialization into the
     * scratch directory (templates). Inputs stay in place until the server thread consumes them.
     */
    private static Prepared prepare(MinecraftServer server, SlimeTemplateStore templateStore, WorkItem item)
            throws IOException {
        ScanInput input = item.input();
        if (input.kind() == Kind.VANILLA || input.kind() == Kind.INBOX) {
            if (input.importing() != null && item.renameVanilla()) {
                SlimeImportValidator.refuseSymlinks(input.importing());
                SlimeImportValidator.checkRegionHeaders(input.importing());
                NbtCompound levelData = SlimeImportValidator.readLevelData(input.importing());
                if (input.kind() == Kind.INBOX && levelData != null) {
                    // The inbox never runs a data fixer: a world written by another Minecraft
                    // version would either lose content or corrupt on write. A missing version
                    // tag means a hand-assembled file — both are explicit damage, so the input is
                    // rejected with its original preserved, never silently coerced.
                    // 收件箱绝不运行数据修复器：其他 Minecraft 版本写入的世界要么丢失内容要么写入损坏。
                    // 版本标记缺失意味着手工拼装的文件——两者都是显式损坏，输入被拒绝并保留原件，绝不静默迁就。
                    int carried = SlimeImportValidator.extractDataVersion(levelData);
                    if (!isDataVersionCompatible(carried)) {
                        throw new IOException("carried level.dat belongs to a different Minecraft data version ("
                                + carried + ")");
                    }
                }
                return new Prepared(levelData, null);
            }
            // Vanilla draft retry: the data already sits in the formal directory; probes are cataloged.
            return new Prepared(null, null);
        }
        return prepareTemplate(server, templateStore, item);
    }

    private static Prepared prepareTemplate(MinecraftServer server, SlimeTemplateStore templateStore, WorkItem item)
            throws IOException {
        ScanInput input = item.input();
        String mapId = input.map().toString();
        NbtCompound metadata;
        if (input.importing() != null) {
            try (SlimeTemplateStore.Archive external = SlimeTemplateStore.openExternal(input.importing())) {
                if (!mapId.equals(external.mapId())) {
                    throw new IOException("template identity mismatch: the container claims " + external.mapId()
                            + " but the input file is named for " + mapId);
                }
                if (!external.has(SlimeSourceWorldIO.METADATA_ENTRY)) {
                    throw new IOException("template carries no metadata.nbt");
                }
                metadata = SlimeNbt.decode(external.read(SlimeSourceWorldIO.METADATA_ENTRY));
                // Hostility is a preparation failure, never an installation: an asset path
                // escaping data/ must fail the input honestly with its original preserved,
                // before the formal template id is ever reserved. Materialization no longer
                // exists to catch this, so the validation lives here now.
                SlimeSourceWorldIO.validateDataAssetPaths(external, metadata);
            }
            if (!isDataVersionCompatible(metadata.getInt("DataVersion"))) {
                throw new IOException("template belongs to a different Minecraft data version ("
                        + metadata.getInt("DataVersion") + ")");
            }
        } else {
            // Catalog-driven retry/repair: probes come from the store template, installation is done.
            try (SlimeTemplateStore.Archive formal = templateStore.open(mapId)) {
                metadata = SlimeNbt.decode(formal.read(SlimeSourceWorldIO.METADATA_ENTRY));
            }
        }
        // A template input is never materialized into a source dimension anymore: the verified
        // archive is the map's whole content, matches and editors boot copies from it directly,
        // and writing it back out as an Anvil world would only recreate the legacy payload the
        // migration is retiring. Registration and the catalog entry still carry the proven
        // metadata probes, so the identity chain stays exactly as strong as before.
        // 模板输入不再物化为源维度：已验证的归档就是地图全部内容，比赛与编辑直接从中开副本；
        // 把它重新落成 Anvil 世界只会再造迁移正在退役的遗留载荷。注册与编目仍携带同样的
        // 元数据探针，身份链强度不变。
        // Reject malformed payloads before reserving the formal id, so a corrected input can retry.
        // 先验证载荷，再占用正式模板ID；损坏输入修正后仍可重试。
        if (input.importing() != null && item.installTemplate()) {
            try {
                templateStore.importExternal(input.importing(), mapId);
            } catch (FileAlreadyExistsException raced) {
                throw new IOException("a formal template for " + mapId + " already exists", raced);
            }
        }
        return new Prepared(null, metadata.copy());
    }



    // =============================================================================================
    // Server-thread execution of one prepared input
    // =============================================================================================

    private static void finishJob(MinecraftServer server, Completion.JobDone done) {
        try {
            finishJobInner(server, done);
        } finally {
            // Whatever the outcome was, the batch may now be complete: every terminal path above
            // took this item out of the pipeline, which is what the batch settles on.
            settleBatch(server);
        }
    }

    /** Tallies one terminal success for the live batch; untracked executions are ignored. */
    private static void batchSuccess(Identifier map) {
        ScanBatch cycle = batch;
        if (cycle != null && cycle.tracked.contains(map)) {
            cycle.imported++;
        }
    }

    /** Tallies one terminal failure with its reason for the live batch; untracked executions are ignored. */
    private static void batchFailure(Identifier map, @Nullable String reason) {
        ScanBatch cycle = batch;
        if (cycle != null && cycle.tracked.contains(map)) {
            cycle.reject(map.toString(), reason == null ? "unknown failure" : reason);
        }
    }

    private static void finishJobInner(MinecraftServer server, Completion.JobDone done) {
        WorkItem item = done.item();
        ScanInput input = item.input();
        if (done.failure() != null || done.prepared() == null) {
            cleanupScratch(server, input);
            failInput(server, input, done.failure());
            batchFailure(input.map(), done.failure());
            return;
        }
        Prepared prepared = done.prepared();
        Identifier map = input.map();
        RegistryKey<World> worldKey = RegistryKey.of(RegistryKeys.WORLD, map);

        // Re-check the same-id refusal at commit time: state may have changed since the scan.
        if (!CATALOG.containsKey(map) && isForeignId(false, worldOf(server, map) != null,
                MapRegistry.getInstance().getMap(map) != null)) {
            cleanupScratch(server, input);
            String raced = "a world or registered map with id " + map + " already exists";
            failInput(server, input, raced);
            batchFailure(input.map(), raced);
            return;
        }

        ResolutionDecision decision = resolveFor(server, input, prepared);
        if (decision.rejection() != null) {
            cleanupScratch(server, input);
            failInput(server, input, decision.rejection());
            batchFailure(input.map(), decision.rejection());
            return;
        }
        DimensionOptions options = decision.options();
        if (options == null) {
            // Persisted draft: data is secured first, then the input copy is consumed, and a cheap
            // re-check waits for a reload — nothing is re-read or re-compressed in the meantime.
            boolean secured = true;
            if (input.kind() != Kind.TEMPLATE && item.renameVanilla() && input.importing() != null) {
                secured = renameVanillaInput(server, input);
            }
            if (!secured) {
                String reason = "could not formally rename the draft input; the data stays in place";
                failInput(server, input, reason);
                batchFailure(input.map(), reason);
                return;
            }
            persistDraft(server, input, prepared);
            cleanupScratch(server, input);
            consumeInput(input);
            SparkDLC.LOGGER.warn("Slime import of {} is a persisted draft: dimension type/generator cannot be determined."
                    + " The data is secured, the map stays closed, and a datapack reload or restart re-checks it.", map);
            return;
        }

        Path importingDir = input.kind() != Kind.TEMPLATE ? input.importing() : null;
        Path target = formalDir(server, map);
        Path renamedFrom = null;
        // Template inputs never produce an Anvil tree at all — there is nothing to rename.
        if (input.kind() == Kind.TEMPLATE) {
            importingDir = null;
        }
        if (importingDir != null && !importingDir.equals(target)) {
            try {
                // Inbox inputs arrive from a different tree than the dimensions root: their
                // namespace directory may not exist there yet. Vanilla/template inputs already
                // carry their parent — creating it is a no-op for them.
                Files.createDirectories(target.getParent());
                Files.move(importingDir, target, StandardCopyOption.ATOMIC_MOVE);
                renamedFrom = importingDir;
            } catch (AtomicMoveNotSupportedException notAtomic) {
                try {
                    Files.move(importingDir, target);
                    renamedFrom = importingDir;
                } catch (IOException moveFailure) {
                    String reason = "could not formally rename the input: " + moveFailure.getMessage();
                    failInput(server, input, reason);
                    batchFailure(input.map(), reason);
                    return;
                }
            } catch (IOException moveFailure) {
                String reason = "could not formally rename the input: " + moveFailure.getMessage();
                failInput(server, input, reason);
                batchFailure(input.map(), reason);
                return;
            }
        }

        try {
            RegistrationProfile profile = registrationProfile(server, prepared.metadata());
            NbtCompound variables = new NbtCompound();
            if (input.kind() == Kind.TEMPLATE) {
                // Registration by pure identity: the template is the map, and no source world is
                // ever created for it — not at import, not at recovery, not at boot. The carried
                // metadata is the authoritative source of the validation variables here.
                registerImportedMapKey(server, map, profile);
                if (prepared.metadata() != null) {
                    variables = prepared.metadata().getCompound("MapVariables").copy();
                }
            } else {
                // Vanilla and inbox inputs are terrain conversions: the source world must exist
                // for the first capture. After the capture verifies, the retirement pipeline
                // owns its cleanup; the original files stay until the administrator confirms.
                ServerWorld world = createSourceWorld(server, worldKey, options, prepared.metadata(), prepared.levelData());
                registerImportedMap(server, world, profile);
                MapVariablesWorldComponent.KEY.get(world).writeToNbt(variables, world.getRegistryManager());
            }

            NbtCompound encoded = SlimeSourceWorldIO.encodeDimensionOptions(server.getRegistryManager(), options);
            NbtCompound config = new NbtCompound();
            config.put("MapVariables", variables);
            config.put("MapConfiguration", MapEnhancementsConfiguration.CODEC.encodeStart(
                    server.getRegistryManager().getOps(net.minecraft.nbt.NbtOps.INSTANCE), profile.enhancements()).getOrThrow());
            List<String> missing = dev.caecorthus.sparkdlc.mapedit.MapEditValidation.validate(config).stream()
                    .map(dev.caecorthus.sparkdlc.mapedit.MapEditValidation.Problem::key).distinct().toList();
            boolean broken = profile.failure() != null;
            putCatalog(server, new CatalogEntry(map, broken ? CatalogState.BROKEN : CatalogState.ACTIVE,
                    input.kind() == Kind.TEMPLATE,
                    encoded, prepared.metadata() == null ? null : prepared.metadata().copy(),
                    prepared.levelData() == null ? null : prepared.levelData().copy(), missing,
                    broken ? profile.failure() : null));
            if (broken) {
                // A corrupt carried configuration must never silently enable the map with wrong
                // behavior: the world and template are preserved, the entry is marked broken and
                // the map stays closed until the input is repaired and re-imported. The empty
                // enhancement fallback only backs an inert registration — closed maps never vote.
                MapControl.state(server).setDisabled(map, true);
                SparkDLC.LOGGER.error("Slime import of {} is broken: {}. The world and template are preserved,"
                        + " the map stays closed and cannot be enabled until the input is repaired"
                        + " and re-imported.", map, profile.failure());
            } else if (!missing.isEmpty()) {
                // Missing configuration: the environment template is secured, the map is closed
                // by default and the gaps are listed. Automatic scans never re-open a map; the
                // administrator completes the setup, saves it, and enables it in the editor's voting settings.
                MapControl.state(server).setDisabled(map, true);
                SparkDLC.LOGGER.warn("Imported map {} misses configuration {}; it stays closed until an administrator"
                        + " completes the setup and enables it in the editor's voting settings", map, missing);
            }
            if (!profile.inheritedDefinition()) {
                // The input carries no usable MapDefinition (older templates, foreign exports):
                // the vote bounds are the conservative defaults of the source game mode's minimum
                // and the server's player cap, never an unconstrained vote.
                SparkDLC.LOGGER.info("Imported map {} carries no usable MapDefinition; its vote bounds are the"
                        + " conservative defaults ({}-{} players) until an administrator saves it with proper setup",
                        map, profile.minPlayers(), profile.maxPlayers());
            }
            consumeInput(input);
            batchSuccess(map);
            SparkDLC.LOGGER.info("Slime map {} imported and registered{}", map,
                    broken ? "; it is broken and stays closed"
                            : missing.isEmpty() ? "; it participates in votes from the next vote"
                                    : "; it joins votes only after configuration and an explicit enable");
        } catch (Throwable failure) {
            rollbackRename(target, renamedFrom);
            IOException error = failure instanceof IOException ? (IOException) failure
                    : new IOException("could not create the imported source world", failure);
            failInput(server, input, error.getMessage());
            batchFailure(input.map(), error.getMessage());
        }
    }

    /**
     * The resolution outcome of one execution: the dimension options to proceed with (null means
     * the deferred-draft path, exactly as before), or a terminal rejection. Only inbox inputs can
     * be rejected here: their explicit-but-broken {@code WorldGenSettings} must never be papered
     * over by a fallback the way the other forms tolerate decode failures.
     * 一次执行的解析结局：继续使用的维度选项（null 走既有的递延草稿路径），或终局拒绝。
     * 只有收件箱输入会在这里被拒绝：其显式但损坏的 WorldGenSettings 绝不像其他形式容忍解码失败那样被回退掩盖。
     */
    private record ResolutionDecision(@Nullable DimensionOptions options, @Nullable String rejection) {
        static ResolutionDecision proceed(@Nullable DimensionOptions options) {
            return new ResolutionDecision(options, null);
        }

        static ResolutionDecision reject(String reason) {
            return new ResolutionDecision(null, reason);
        }
    }

    /**
     * Resolves dimension options for one execution: catalog-encoded options first for repairs
     * (already proven once), then the input-kind-specific probe resolution. Vanilla/template
     * inputs keep the established chain (template metadata probe or a carried level.dat, then the
     * server's dynamic registry, then a persisted draft); configuration-less inbox inputs follow
     * {@link SlimeSourceWorldIO#resolveInboxDimensionOptions}: exact and overworld entries of the
     * carried level.dat, the live registry, and finally the safe empty overworld placeholder.
     */
    private static ResolutionDecision resolveFor(MinecraftServer server, ScanInput input, Prepared prepared) {
        CatalogEntry cataloged = CATALOG.get(input.map());
        if (cataloged != null && cataloged.encodedOptions != null) {
            SlimeSourceWorldIO.Resolution fromCatalog = SlimeSourceWorldIO.decodeDimensionOptions(
                    server.getRegistryManager(), cataloged.encodedOptions);
            if (fromCatalog.status() == SlimeSourceWorldIO.Status.RESOLVED) {
                return ResolutionDecision.proceed(fromCatalog.options());
            }
        }
        if (input.kind() == Kind.INBOX) {
            SlimeSourceWorldIO.Resolution resolution = SlimeSourceWorldIO.resolveInboxDimensionOptions(
                    server.getRegistryManager(), input.map(),
                    prepared.levelData() != null ? prepared.levelData() : cataloged == null ? null : cataloged.probeLevelData);
            if (resolution.status() == SlimeSourceWorldIO.Status.BROKEN) {
                return ResolutionDecision.reject(resolution.detail());
            }
            DimensionOptions options = resolution.options();
            if (options != null) {
                // Inbox imports exist to make authored terrain editable, never to continue
                // worldgen: whatever generator the resolution carried — a foreign noise config
                // whose seed semantics vanilla cannot even observe per-dimension, or the safe
                // placeholder — the source world runs the empty flat generator over the honored
                // dimension type. Existing chunks are byte-preserved; missing chunks stay blank;
                // restarts decode the exact same catalog entry. Matches and editors live on the
                // captured template either way, so nothing of the map depends on regeneration.
                // 收件箱导入的存在意义是让既有地形可编辑，绝非继续世界生成：无论解析携带什么生成器——
                // 原版甚至无法按维度观察其种子语义的外来噪声配置，或安全占位——源世界都在沿用维度类型上
                // 运行空平坦生成器。既有区块逐字节保留；缺失区块保持空白；重启解码完全相同的编目条目。
                // 比赛与编辑本就活在捕获的模板上，地图的任何部分都不依赖重新生成。
                net.minecraft.world.gen.chunk.FlatChunkGenerator empty = SlimeSourceWorldIO
                        .emptyFlatGenerator(server.getRegistryManager());
                if (empty != null && !(options.chunkGenerator() instanceof net.minecraft.world.gen.chunk.FlatChunkGenerator)) {
                    options = new DimensionOptions(options.dimensionTypeEntry(), empty);
                }
            }
            return ResolutionDecision.proceed(options);
        }
        SlimeSourceWorldIO.Resolution resolution = SlimeSourceWorldIO.resolveDimensionOptions(
                server.getRegistryManager(), input.map(),
                prepared.metadata() != null ? prepared.metadata() : cataloged == null ? null : cataloged.probeMetadata,
                prepared.levelData() != null ? prepared.levelData() : cataloged == null ? null : cataloged.probeLevelData);
        if (resolution.status() == SlimeSourceWorldIO.Status.RESOLVED) {
            return ResolutionDecision.proceed(resolution.options());
        }
        if (resolution.status() == SlimeSourceWorldIO.Status.BROKEN) {
            SparkDLC.LOGGER.warn("Dimension options of {} are present but do not decode: {}", input.map(), resolution.detail());
        }
        return ResolutionDecision.proceed(server.getRegistryManager().get(RegistryKeys.DIMENSION)
                .getOrEmpty(RegistryKey.of(RegistryKeys.DIMENSION, input.map())).orElse(null));
    }

    private static boolean renameVanillaInput(MinecraftServer server, ScanInput input) {
        Path target = formalDir(server, input.map());
        try {
            // Same as the main rename path: inbox inputs may need their namespace directory first.
            Files.createDirectories(target.getParent());
            Files.move(input.importing(), target, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException moveFailure) {
            try {
                Files.move(input.importing(), target);
                return true;
            } catch (IOException secondFailure) {
                SparkDLC.LOGGER.error("Could not formally rename the draft input {}; its data stays in place",
                        input.importing(), secondFailure);
                return false;
            }
        }
    }

    private static void cleanupScratch(MinecraftServer server, ScanInput input) {
        if (input.kind() != Kind.TEMPLATE) {
            return;
        }
        Path root = dimensionsRoot(server).toAbsolutePath().normalize();
        Path scratch = scratchPath(server, input.map()).toAbsolutePath().normalize();
        if (!Files.exists(scratch, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        String refusal = scratchRefusal(root, scratch, input.map());
        if (refusal != null) {
            SparkDLC.LOGGER.debug("Leaving {} in place after the template import of {}: {}", scratch, input.map(), refusal);
            return;
        }
        try {
            SlimeSourceWorldIO.deleteTree(scratch);
        } catch (IOException error) {
            SparkDLC.LOGGER.warn("Could not remove the partial materialization {}", scratch, error);
        }
    }

    /**
     * Why {@code scratch} must not be deleted, or null when it provably is a partial
     * materialization of {@code map}. The path is the vanilla input location of the same id
     * ({@code dimensions/<ns>/<leaf>.importing}), so a folder found there is far more likely an
     * administrator's world copy still being uploaded than anything this code wrote: template
     * imports no longer materialize at all. Only a real directory inside the dimensions folder,
     * reached through no symbolic link and carrying the materialization marker of this very map,
     * is deleted.
     * 不得删除 {@code scratch} 的原因；确凿是 {@code map} 的不完整物化目录时返回 null。这个路径同时是同 id 的原版输入位置
     * （{@code dimensions/<ns>/<leaf>.importing}），所以在这里发现的目录更可能是管理员仍在上传的世界副本，而不是本代码写的：
     * 模板导入已不再物化。只有位于 dimensions 目录之内、路径上没有符号链接、并带有本地图物化标记的真实目录才会被删除。
     */
    static @Nullable String scratchRefusal(Path dimensionsRoot, Path scratch, Identifier map) {
        if (!scratch.startsWith(dimensionsRoot) || scratch.equals(dimensionsRoot)) {
            return "the path leaves the dimensions folder";
        }
        for (Path cursor = scratch; cursor != null && !cursor.equals(dimensionsRoot); cursor = cursor.getParent()) {
            if (Files.isSymbolicLink(cursor)) {
                return "the path goes through a symbolic link";
            }
        }
        if (!Files.isDirectory(scratch, LinkOption.NOFOLLOW_LINKS)) {
            return "it is not a directory";
        }
        Path marker = scratch.resolve(SlimeImportLayout.MATERIALIZED_MARKER);
        try {
            if (!Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)
                    || !map.toString().equals(Files.readString(marker, java.nio.charset.StandardCharsets.UTF_8).trim())) {
                return "it does not carry this map's materialization marker";
            }
        } catch (IOException | RuntimeException unreadable) {
            return "its materialization marker cannot be read";
        }
        return null;
    }

    private static void failInput(MinecraftServer server, ScanInput input, @Nullable String reason) {
        if (input.importing() != null) {
            rejectInput(input.importing(), reason);
        } else {
            markBroken(server, input.map(), reason);
        }
    }

    private static void persistDraft(MinecraftServer server, ScanInput input, Prepared prepared) {
        CatalogEntry existing = CATALOG.get(input.map());
        putCatalog(server, new CatalogEntry(input.map(), CatalogState.DRAFT,
                input.kind() == Kind.TEMPLATE || (existing != null && existing.templateInstalled),
                null, prepared.metadata() == null ? null : prepared.metadata().copy(),
                prepared.levelData() == null ? null : prepared.levelData().copy(),
                List.of("dimension_options"), null));
    }

    private static void markBroken(MinecraftServer server, Identifier map, @Nullable String failure) {
        CatalogEntry existing = CATALOG.get(map);
        if (existing == null) {
            return;
        }
        putCatalog(server, new CatalogEntry(map, CatalogState.BROKEN, existing.templateInstalled,
                existing.encodedOptions, existing.probeMetadata, existing.probeLevelData, existing.missing, failure));
    }

    /** Consumes a successful input: template files are deleted, the ready marker always is. */
    private static void consumeInput(ScanInput input) {
        if (input.importing() == null) {
            return;
        }
        deleteQuietly(input.ready());
        deleteQuietly(SlimeImportLayout.failedMarker(input.importing()));
        if (input.kind() == Kind.TEMPLATE) {
            deleteQuietly(input.importing());
        }
    }

    /** Package-visible for the regression tests: rejection must never destroy the original input. */
    static void rejectInput(@Nullable Path input, @Nullable String reason) {
        if (input == null) {
            SparkDLC.LOGGER.warn("Slime import rejected: {}", reason);
            return;
        }
        deleteQuietly(SlimeImportLayout.readyMarker(input));
        try {
            Files.writeString(SlimeImportLayout.failedMarker(input),
                    (reason == null ? "import rejected" : reason) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException error) {
            SparkDLC.LOGGER.error("Could not write the failure note for {}", input, error);
        }
        SparkDLC.LOGGER.warn("Slime import of {} rejected: {}", input, reason);
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException error) {
            SparkDLC.LOGGER.warn("Could not delete {}", path, error);
        }
    }

    private static void rollbackRename(Path target, @Nullable Path renamedFrom) {
        if (renamedFrom == null || !Files.exists(target)) {
            return;
        }
        try {
            Files.move(target, renamedFrom, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException rollbackFailure) {
            SparkDLC.LOGGER.error("Could not roll back {} to {}; the directory is inert and must be moved manually",
                    target, renamedFrom, rollbackFailure);
        }
    }

    // =============================================================================================
    // Draft retry and restart recovery (cheap re-checks only)
    // =============================================================================================

    /**
     * Re-decodes the stored probes of every DRAFT entry. Resolution is a pure registry decode —
     * templates are never re-read or re-compressed — and only now-resolvable drafts go back into
     * the execution pipeline.
     */
    private static void retryDrafts(MinecraftServer server) {
        for (CatalogEntry entry : new ArrayList<>(CATALOG.values())) {
            if (entry.state != CatalogState.DRAFT || inPipeline(entry.map)) {
                continue;
            }
            SlimeSourceWorldIO.Resolution resolution = SlimeSourceWorldIO.resolveDimensionOptions(
                    server.getRegistryManager(), entry.map, entry.probeMetadata, entry.probeLevelData);
            boolean resolvable = resolution.status() == SlimeSourceWorldIO.Status.RESOLVED
                    || server.getRegistryManager().get(RegistryKeys.DIMENSION)
                    .getOrEmpty(RegistryKey.of(RegistryKeys.DIMENSION, entry.map)).isPresent();
            if (!resolvable) {
                continue;
            }
            if (!entry.templateInstalled) {
                // Vanilla drafts keep their data in the already formal directory; nothing to prepare.
                PENDING_EXECUTIONS.add(new WorkItem(new ScanInput(Kind.VANILLA, entry.map, null, null),
                        false, false));
            } else {
                PENDING_EXECUTIONS.add(new WorkItem(new ScanInput(Kind.TEMPLATE, entry.map, null, null),
                        false, false));
            }
        }
    }

    /**
     * Recovers cataloged imports after a restart; runs once before processing inputs. BROKEN
     * entries are attempted too: a decode failure caused by content that was missing at import
     * time (a modded map effect absent in an older session) heals itself once the content exists
     * again, and a healed entry returns to ACTIVE. A broken map still heals only into a closed
     * map — opening always remains the administrator's explicit act.
     */
    private static void recoverCatalogEntries(MinecraftServer server) {
        for (CatalogEntry entry : new ArrayList<>(CATALOG.values())) {
            if (entry.state == CatalogState.DRAFT) {
                // Restart re-check, exactly what the class contract promises alongside the
                // datapack reload: the probes are durable, the re-check is a pure registry
                // decode over the freshly rebuilt registries, and consumeScan settles it on
                // the tail of this very scan — nothing is re-read or re-compressed. Without
                // this a draft was only ever re-checked when an administrator happened to
                // toggle a vote, so a datapack added across a restart never healed the maps
                // waiting on it. 重启重检，与数据包重载并列，正是类契约承诺：探针是持久的，
                // 重检是对刚重建注册表的纯解码，由本次扫描尾段完成——不重读也不重新压缩。
                // 没有这一步，草稿只在管理员碰巧切换投票时才会重检，跨重启补上的数据包
                // 永远不会治愈等待它的地图。
                recheckRequested = true;
                continue;
            }
            RegistrationProfile profile = registrationProfile(server, entry.probeMetadata);
            RegistryKey<World> worldKey = RegistryKey.of(RegistryKeys.WORLD, entry.map);
            ServerWorld existing = server.getWorld(worldKey);
            boolean retired = SourceMapRetirement.isRetired(server, entry.map);
            boolean templated = entry.templateInstalled || retired;
            if (!templated) {
                try {
                    templated = store != null && store.exists(entry.map.toString());
                } catch (IOException unknown) {
                    templated = false;
                }
            }
            if (templated) {
                // The template carries the whole map: registration, matches and editors need
                // nothing else. The source world is legacy by design — it is never recreated,
                // whether the payload was retired, never materialized, or is still on disk.
                // An existing world object is left exactly as it is: vanishing terrain under a
                // running server is the retirement pipeline's job, never recovery's.
                if (MapRegistry.getInstance().getMap(entry.map) == null) {
                    registerImportedMapKey(server, entry.map, profile);
                }
                if (!entry.missing.isEmpty()) {
                    MapControl.state(server).setDisabled(entry.map, true);
                }
                recovered(server, entry, profile);
                continue;
            }
            if (existing != null) {
                if (MapRegistry.getInstance().getMap(entry.map) == null) {
                    registerImportedMap(server, existing, profile);
                }
                recovered(server, entry, profile);
                continue;
            }
            Path dir = formalDir(server, entry.map);
            if (!Files.isDirectory(dir)) {
                if (entry.templateInstalled && !inPipeline(entry.map)) {
                    PENDING_EXECUTIONS.add(new WorkItem(new ScanInput(Kind.TEMPLATE, entry.map, null, null),
                            false, false));
                }
                continue;
            }
            if (entry.encodedOptions == null) {
                continue;
            }
            SlimeSourceWorldIO.Resolution resolution = SlimeSourceWorldIO.decodeDimensionOptions(
                    server.getRegistryManager(), entry.encodedOptions);
            if (resolution.status() != SlimeSourceWorldIO.Status.RESOLVED) {
                putCatalog(server, new CatalogEntry(entry.map, CatalogState.BROKEN, entry.templateInstalled,
                        entry.encodedOptions, entry.probeMetadata, entry.probeLevelData, entry.missing, resolution.detail()));
                continue;
            }
            try {
                // Only a template-less import ever needs its conversion source world back: its
                // first capture has not happened yet. Once the template exists this branch is
                // unreachable — the templated fast path above owns registration by pure identity.
                ServerWorld world = createSourceWorld(server, worldKey, resolution.options(), entry.probeMetadata, entry.probeLevelData);
                registerImportedMap(server, world, profile);
                if (!entry.missing.isEmpty()) {
                    MapControl.state(server).setDisabled(entry.map, true);
                }
                recovered(server, entry, profile);
                SparkDLC.LOGGER.info("Restored imported Slime map {} from the catalog", entry.map);
            } catch (Throwable failure) {
                putCatalog(server, new CatalogEntry(entry.map, CatalogState.BROKEN, entry.templateInstalled,
                        entry.encodedOptions, entry.probeMetadata, entry.probeLevelData, entry.missing,
                        failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage()));
                SparkDLC.LOGGER.error("Could not restore imported Slime map {}", entry.map, failure);
            }
        }
    }

    /**
     * Rewrites one recovered entry from what the current session can actually decode: an entry
     * whose carried configuration fails to decode is (or stays) BROKEN and closed; everything
     * else is ACTIVE. A healed broken map never re-opens by itself — opening is always the
     * administrator's explicit act in the editor's voting settings.
     */
    private static void recovered(MinecraftServer server, CatalogEntry entry, RegistrationProfile profile) {
        if (profile.failure() != null) {
            putCatalog(server, new CatalogEntry(entry.map, CatalogState.BROKEN, entry.templateInstalled,
                    entry.encodedOptions, entry.probeMetadata, entry.probeLevelData, entry.missing, profile.failure()));
            MapControl.state(server).setDisabled(entry.map, true);
            SparkDLC.LOGGER.warn("Imported Slime map {} is broken: {}. It stays closed until the input"
                    + " is repaired and re-imported.", entry.map, profile.failure());
            return;
        }
        if (entry.state == CatalogState.BROKEN) {
            putCatalog(server, new CatalogEntry(entry.map, CatalogState.ACTIVE, entry.templateInstalled,
                    entry.encodedOptions, entry.probeMetadata, entry.probeLevelData, entry.missing, null));
            MapControl.state(server).setDisabled(entry.map, true);
            SparkDLC.LOGGER.info("Imported Slime map {} healed on restore; it stays closed"
                    + " until an administrator enables it in the editor's voting settings", entry.map);
        } else if (entry.state != CatalogState.ACTIVE) {
            putCatalog(server, new CatalogEntry(entry.map, CatalogState.ACTIVE, entry.templateInstalled,
                    entry.encodedOptions, entry.probeMetadata, entry.probeLevelData, entry.missing, null));
        }
    }

    // =============================================================================================
    // World creation and registration (server thread, mirrors NativeSlimeWorld's construction)
    // =============================================================================================



    /** Dimension options retained by the import catalog for archives lacking their own encoding. */
    static synchronized @Nullable NbtCompound catalogDimensionOptions(Identifier map) {
        CatalogEntry entry = CATALOG.get(map);
        return entry == null ? null : entry.encodedOptions;
    }

    /**
     * Recreates one logical source world in place. Public for the regression tests, which stage
     * legacy loaded-source scenarios with it; production callers are the vanilla/inbox conversion
     * path only — templated maps never gain a source world.
     */
    public static ServerWorld createSourceWorld(MinecraftServer server, RegistryKey<World> worldKey,
            DimensionOptions options, @Nullable NbtCompound probeMetadata, @Nullable NbtCompound probeLevelData) {
        if (!server.isOnThread()) {
            throw new IllegalStateException("imported source worlds must be created on the server thread");
        }
        SlimeServerAccessor access = (SlimeServerAccessor) server;
        // Seed priority: the template metadata probe first, then the seed the input world's own
        // level.dat was written with, and only then the server's own. The constructor seed only
        // feeds biome access — ServerWorld.getSeed() reports the session's generator options seed
        // for every world regardless, so no per-dimension seed ever becomes observable worldgen
        // behavior anywhere. Nothing depends on this value: inbox source worlds run the empty
        // flat generator (imported terrain is edited, never regenerated) and matches/editors
        // live on the captured template. The carried seed is passed through purely for biome
        // access bookkeeping and survives durably in the moved level.dat and the catalog probe —
        // it is never a worldgen promise.
        long seed = server.getSaveProperties().getGeneratorOptions().getSeed();
        Long carriedSeed = SlimeSourceWorldIO.extractWorldGenSeed(probeLevelData);
        if (carriedSeed != null) {
            seed = carriedSeed;
        }
        if (probeMetadata != null && probeMetadata.contains("Seed", NbtElement.LONG_TYPE)) {
            seed = probeMetadata.getLong("Seed");
        }
        ServerWorld created = new ServerWorld(server, access.sparkdlc$getWorkerExecutor(), access.sparkdlc$getSession(),
                (net.minecraft.world.level.ServerWorldProperties) server.getSaveProperties(), worldKey, options,
                new QuietProgress(), false, seed, List.of(), true, null);
        if (probeMetadata != null) {
            MapVariablesWorldComponent.KEY.get(created).readFromNbt(
                    probeMetadata.getCompound("MapVariables"), created.getRegistryManager());
            MapEnhancementsWorldComponent.KEY.get(created).readFromNbt(
                    probeMetadata.getCompound("MapEnhancements"), created.getRegistryManager());
        }
        access.sparkdlc$getWorlds().put(worldKey, created);
        try {
            ServerWorldEvents.LOAD.invoker().onWorldLoad(server, created);
        } catch (RuntimeException listenerFailure) {
            access.sparkdlc$getWorlds().remove(worldKey, created);
            try {
                created.close();
            } catch (IOException closeFailure) {
                listenerFailure.addSuppressed(closeFailure);
            }
            throw listenerFailure;
        }
        return created;
    }

    /**
     * Everything the map-registry entry of an import inherits from the template metadata.
     * {@code failure} is set when a {@code MapConfiguration} exists but does not decode: the
     * import then falls back to no enhancements for the inert registration while the catalog
     * entry is marked broken and the map stays closed — a closed map never enters a vote, so the
     * empty fallback can never silently enable wrong behavior.
     * 导入的注册条目从模板元数据继承的全部内容。{@code failure} 在存在 {@code MapConfiguration} 但解码失败时
     * 设置：导入退化为无增益的惰性注册，同时目录项标记损坏、地图保持关闭——被关闭的地图不进投票，
     * 空回退永远不会静默启用错误行为。
     */
    record RegistrationProfile(String displayName, Optional<String> description,
            MapEnhancementsConfiguration enhancements, int minPlayers, int maxPlayers,
            boolean inheritedDefinition, @Nullable String failure) {
    }

    private static MapEnhancementsConfiguration emptyEnhancements() {
        return new MapEnhancementsConfiguration(List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty());
    }

    /**
     * Vote player bounds of one {@code MapDefinition} compound: both values when they are present
     * and consistent, otherwise null. An inconsistent pair falls back to the conservative defaults
     * as a whole rather than clamping one side — half-inherited bounds silently reshape the vote.
     * Pure for tests.
     */
    static @Nullable int[] definitionBounds(@Nullable NbtCompound definition) {
        if (definition == null
                || !definition.contains("MinPlayers", NbtElement.INT_TYPE)
                || !definition.contains("MaxPlayers", NbtElement.INT_TYPE)) {
            return null;
        }
        int min = definition.getInt("MinPlayers");
        int max = definition.getInt("MaxPlayers");
        return min >= 1 && max >= min ? new int[]{min, max} : null;
    }

    /**
     * Builds the registration profile from the template metadata probe. {@code MapDefinition}
     * (written by the snapshot) is inherited completely when present and consistent; inputs
     * without one fall back to the conservative bounds of the source game mode's minimum player
     * count and the server's own player cap — never an unconstrained vote. {@code failure} is set
     * only when a carried {@code MapConfiguration} exists but does not decode: the import then
     * falls back to no enhancements for the inert registration while the catalog entry is marked
     * broken and the map stays closed — a closed map never enters a vote, so the empty fallback
     * can never silently enable wrong behavior.
     */
    static RegistrationProfile registrationProfile(MinecraftServer server, @Nullable NbtCompound probeMetadata) {
        String displayName = null;
        Optional<String> description = Optional.empty();
        int[] bounds = null;
        String failure = null;
        MapEnhancementsConfiguration enhancements = emptyEnhancements();
        if (probeMetadata != null) {
            if (probeMetadata.contains("MapDefinition", NbtElement.COMPOUND_TYPE)) {
                NbtCompound definition = probeMetadata.getCompound("MapDefinition");
                if (definition.contains("DisplayName", NbtElement.STRING_TYPE)
                        && !definition.getString("DisplayName").isEmpty()) {
                    displayName = definition.getString("DisplayName");
                }
                if (definition.contains("Description", NbtElement.STRING_TYPE)
                        && !definition.getString("Description").isEmpty()) {
                    description = Optional.of(definition.getString("Description"));
                }
                bounds = definitionBounds(definition);
            }
            if (probeMetadata.contains("MapConfiguration", NbtElement.COMPOUND_TYPE)) {
                try {
                    enhancements = MapEnhancementsConfiguration.CODEC.parse(
                            server.getRegistryManager().getOps(net.minecraft.nbt.NbtOps.INSTANCE),
                            probeMetadata.getCompound("MapConfiguration")).getOrThrow();
                } catch (RuntimeException decodeFailure) {
                    failure = "the carried MapConfiguration does not decode: " + decodeFailure.getMessage();
                }
            }
        }
        if (bounds == null) {
            // No usable definition: the conservative bounds are the source game mode's minimum
            // (a map must not become votable below the player count its rounds were authored for)
            // and the server's own player cap (a round can never seat more players than the server).
            return new RegistrationProfile(displayName, description, enhancements,
                    WatheGameModes.MURDER.minPlayerCount, server.getMaxPlayerCount(), false, failure);
        }
        return new RegistrationProfile(displayName, description, enhancements, bounds[0], bounds[1], true, failure);
    }

    /**
     * Registers the imported dimension in Wathe's map registry and hands the world to the Slime
     * migration pipeline. The registry is runtime state: entries are re-applied after every
     * restart or reload from the durable catalog, and an existing datapack entry for the same id
     * is never replaced.
     */
    private static void registerImportedMap(MinecraftServer server, ServerWorld world, RegistrationProfile profile) {
        registerImportedMapKey(server, world.getRegistryKey().getValue(), profile);
    }

    /**
     * Registration by pure identity: the map registry entry and the slime slot need the logical
     * id, never the source world object — templated maps are registered without materializing
     * any source dimension.
     */
    private static void registerImportedMapKey(MinecraftServer server, Identifier map, RegistrationProfile profile) {
        if (MapRegistry.getInstance().getMap(map) == null) {
            MapRegistry.getInstance().register(map, new MapRegistryEntry(
                    map, profile.displayName() == null ? SlimeImportLayout.defaultDisplayName(map) : profile.displayName(),
                    profile.description(), profile.enhancements(), profile.minPlayers(), profile.maxPlayers()));
        }
        SlimeMaps.registerMapKey(server, RegistryKey.of(RegistryKeys.WORLD, map));
    }

    private static final class QuietProgress implements WorldGenerationProgressListener {
        @Override public void start(ChunkPos position) {
        }

        @Override public void setChunkStatus(ChunkPos position, net.minecraft.world.chunk.ChunkStatus status) {
        }

        @Override public void start() {
        }

        @Override public void stop() {
        }
    }
}
