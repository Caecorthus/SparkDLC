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
import java.util.Set;
import java.util.HashSet;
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
    public enum OpenProblem { WORLD_UNLOADED, TEMPLATE_MISSING, TEMPLATE_IMPORTING, BROKEN, MISSING_SPAWN, INVALID_CONFIGURATION, MISSING_PLAY_AREA, CONTENT_INCOMPATIBLE, REPAIR_PENDING }

    /** Catalog lifecycle of one imported map. */
    public enum CatalogState { ACTIVE, DRAFT, BROKEN, INCOMPATIBLE, CHECKING }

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
                             List<String> missing, @Nullable String failure, NbtCompound diagnostics) {
        public ImportInfo { missing = List.copyOf(missing); diagnostics = diagnostics.copy(); }
        @Override public NbtCompound diagnostics() { return diagnostics.copy(); }
    }

    private enum Kind { VANILLA, TEMPLATE, INBOX, SOURCE, ARCHIVE, BUNDLE }
    private static final MapImportInbox INBOX_FILES = new MapImportInbox();
    private static final Map<Identifier, java.util.concurrent.CompletableFuture<NbtCompound>> INBOX_REQUESTS = new LinkedHashMap<>();
    private static final java.util.Set<Identifier> COMMITTED_JOBS = new java.util.HashSet<>();
    private static final java.util.Set<Identifier> FORCE_CHECKS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private record RejectedFile(MapImportInbox.Stamp stamp,String reason) { }
    private static final Map<Path,RejectedFile> REJECTED_FILES = new java.util.concurrent.ConcurrentHashMap<>();

    private static final int SCAN_PERIOD_TICKS = 100;
    private static final long COPY_STABLE_NANOS = 250_000_000L;
    private static final Map<Path, FileObservation> TEMPLATE_OBSERVATIONS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<Path, DirectoryObservation> ANVIL_OBSERVATIONS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long ANVIL_STABLE_NANOS = 2_000_000_000L;
    private record DirectoryObservation(SlimeImportValidator.DirectoryStamp stamp, long unchangedSince) { }

    private record FileObservation(long size, java.nio.file.attribute.FileTime modified, Object fileKey,
                                   long unchangedSince) {
        boolean matches(java.nio.file.attribute.BasicFileAttributes attributes) {
            return size == attributes.size() && modified.equals(attributes.lastModifiedTime())
                    && java.util.Objects.equals(fileKey, attributes.fileKey());
        }
    }

    private static final class CopyChangingException extends IOException {
        CopyChangingException() { super("The archive is still being copied; scanning will retry automatically"); }
    }
    private static final Map<Identifier, CatalogEntry> CATALOG = new LinkedHashMap<>();
    // Keep the durable catalog and vote choices intact across a temporary offline replacement.
    private static final Set<Identifier> ABSENT = new HashSet<>();
    // A datapack may replace an import's registry entry on reload. Only our exact entry can be reused.
    // 数据包重载可能替换登记项。只允许复用导入器自己登记的原对象。
    private static final Map<Identifier, MapRegistryEntry> IMPORT_REGISTRATIONS = new LinkedHashMap<>();
    private static final LinkedBlockingQueue<Completion> COMPLETIONS = new LinkedBlockingQueue<>();
    private static final Deque<WorkItem> PENDING_EXECUTIONS = new ArrayDeque<>();
    private static final List<java.util.concurrent.CompletableFuture<MapImportScanStatus>> SCAN_REQUESTS = new ArrayList<>();
    private static final Map<Identifier, java.util.concurrent.CompletableFuture<NbtCompound>> ADAPTATIONS = new LinkedHashMap<>();
    private static final Map<Identifier, java.util.concurrent.CompletableFuture<NbtCompound>> REPAIR_COPIES = new LinkedHashMap<>();
    private static final Map<Identifier, java.util.concurrent.CompletableFuture<NbtCompound>> SOURCE_IMPORTS = new LinkedHashMap<>();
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
        final List<String> waiting = new ArrayList<>();
        final java.util.Set<Identifier> tracked = new java.util.HashSet<>();
        final java.util.Set<Identifier> newInputs = new java.util.HashSet<>();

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
            return new MapImportScanStatus(scanned, imported, queued, failed, failures, waiting);
        }
    }

    private SlimeMapImports() {
    }

    // =============================================================================================
    // Lifecycle (server thread)
    // =============================================================================================

    public static synchronized void start(MinecraftServer server, SlimeTemplateStore templateStore) {
        ImportCompatibilityCache.register();
        if (owner == server) {
            return;
        }
        owner = server;
        store = templateStore;
        ABSENT.clear();
        scanning = false;
        running = null;
        scanCountdown = 0;
        recheckRequested = false;
        recoveryDone = false;
        PENDING_EXECUTIONS.clear();
        TEMPLATE_OBSERVATIONS.clear();
        INBOX_FILES.clear();
        for (var request : INBOX_REQUESTS.values()) request.completeExceptionally(new IOException("Map imports stopped"));
        INBOX_REQUESTS.clear();COMMITTED_JOBS.clear();FORCE_CHECKS.clear();REJECTED_FILES.clear();
        ANVIL_OBSERVATIONS.clear();
        discardCompletions();
        SCAN_REQUESTS.clear();
        lastScan = null;
        batch = null;
        ADAPTATIONS.clear();
        REPAIR_COPIES.clear();
        for (var request : SOURCE_IMPORTS.values()) request.completeExceptionally(new IOException("Source import service stopped"));
        SOURCE_IMPORTS.clear();
        io = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "SparkDLC Slime imports");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        loadCatalog(server);
    }

    /** END_SERVER_TICK entry point: consumes worker results and drives the execution queue. */
    public static synchronized void tick(MinecraftServer server) {
        if (owner != server || io == null) {
            return;
        }
        drainCompletions(server);
        driveSourceImports(server);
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
        for (var request : ADAPTATIONS.values()) request.completeExceptionally(new IOException("Server stopped during map adaptation"));
        for (var request : REPAIR_COPIES.values()) request.completeExceptionally(new IOException("Server stopped during repair copy creation"));
        ADAPTATIONS.clear();
        REPAIR_COPIES.clear();
        for (var request : SOURCE_IMPORTS.values()) request.completeExceptionally(new IOException("Source import service stopped"));
        SOURCE_IMPORTS.clear();
        if (io != null) {
            io.shutdownNow();
        }
        io = null;
    }

    /** Wathe keeps the same registry across an old-rounds switch, but not across saves.
     * 切换旧版开局时 Wathe 沿用原注册表，真正停服后才丢弃登记身份。 */
    public static void clearRegistrations() {
        IMPORT_REGISTRATIONS.clear();
    }

    /** SERVER_STOPPED: forget the session. World keys are shared by every singleplayer save. */
    public static synchronized void clear(MinecraftServer server) {
        if (owner != server) {
            return;
        }
        owner = null;
        store = null;
        CATALOG.clear();
        ABSENT.clear();
        TEMPLATE_OBSERVATIONS.clear();
        INBOX_FILES.clear();
        for (var request : INBOX_REQUESTS.values()) request.completeExceptionally(new IOException("Map imports stopped"));
        INBOX_REQUESTS.clear();COMMITTED_JOBS.clear();FORCE_CHECKS.clear();REJECTED_FILES.clear();
        ANVIL_OBSERVATIONS.clear();
        discardCompletions();
        PENDING_EXECUTIONS.clear();
        SCAN_REQUESTS.clear();
        lastScan = null;
        batch = null;
        ADAPTATIONS.clear();
        REPAIR_COPIES.clear();
        for (var request : SOURCE_IMPORTS.values()) request.completeExceptionally(new IOException("Source import service stopped"));
        SOURCE_IMPORTS.clear();
        scanning = false;
        running = null;
        recheckRequested = false;
    }

    // =============================================================================================
    // Administration surface
    // =============================================================================================

    public static synchronized NbtList inboxEntries() {
        return INBOX_FILES.snapshot(id -> owner != null && owner.isOnThread() && canReimport(owner, id));
    }

    /** Only a missing published import can reuse its own inactive registration. / 只复用已移除模板的导入登记。 */
    private static boolean canReimport(MinecraftServer server, Identifier id) {
        if (!ABSENT.contains(id) || store == null || inPipeline(id)) return false;
        var entry = CATALOG.get(id);
        if (entry == null || !entry.templateInstalled || !ownsVacantId(server, id)) return false;
        try {
            return Files.notExists(store.existingTemplatePath(id.toString()), LinkOption.NOFOLLOW_LINKS);
        } catch (IOException unreadable) {
            return false;
        }
    }

    private static boolean ownsVacantId(MinecraftServer server, Identifier id) {
        if (worldOf(server, id) != null || !Files.notExists(formalDir(server, id), LinkOption.NOFOLLOW_LINKS)
                || SlimeMaps.templateCaptureInFlight(server, id) || SlimeMapEdits.hasOpenWorkspace(id)) return false;
        var status = SlimeMaps.status(server, RegistryKey.of(RegistryKeys.WORLD, id));
        if (status != null && status.phase() == SlimeMaps.Phase.ACTIVE) return false;
        var ours = IMPORT_REGISTRATIONS.get(id);
        for (var registration : MapRegistry.getInstance().getMaps().entrySet()) {
            if (id.equals(registration.getKey()) && registration.getValue() == ours) continue;
            if (id.equals(registration.getKey()) || id.equals(registration.getValue().dimensionId())) return false;
        }
        return true;
    }

    public static java.util.concurrent.CompletableFuture<NbtCompound> requestInboxImport(MinecraftServer server, String token, Identifier output) {
        if (!server.isOnThread()) throw new IllegalStateException("Inbox actions run on the server thread");
        try {
            if (owner != server || io == null || store == null) throw new IOException("Map imports are not running");
            var source=INBOX_FILES.require(token);
            if(source.map()==null)throw new IOException("The file has no readable embedded map ID");
            if(inPipeline(output))throw new IOException("This map already has an operation in progress");
            boolean reimport = output.equals(source.map()) && canReimport(server, output);
            var input = new ScanInput(source.kind().equals("bundle") ? Kind.BUNDLE : Kind.ARCHIVE,
                    output, source.path(), null, token, reimport);
            String refusal = rejectReason(server, input);
            if (refusal != null) throw new IOException(refusal);
            var future=new java.util.concurrent.CompletableFuture<NbtCompound>();INBOX_REQUESTS.put(output,future);
            INBOX_FILES.updateToken(token,"queued","Import queued");
            PENDING_EXECUTIONS.add(new WorkItem(input,true,false));return future;
        }catch(IOException|RuntimeException failure){return java.util.concurrent.CompletableFuture.failedFuture(failure);}
    }

    public static java.util.concurrent.CompletableFuture<NbtCompound> requestMapRecheck(MinecraftServer server, Identifier map) {
        if(!server.isOnThread())throw new IllegalStateException("Rechecks run on the server thread");
        if (owner != server || io == null || store == null)
            return java.util.concurrent.CompletableFuture.failedFuture(new IOException("Map imports are not running"));
        if(INBOX_REQUESTS.containsKey(map))return INBOX_REQUESTS.get(map);
        if(inPipeline(map))return java.util.concurrent.CompletableFuture.failedFuture(new IOException("The map is already being checked"));
        try {
            if (!store.exists(map.toString()))
                return java.util.concurrent.CompletableFuture.failedFuture(new IOException("No published map package exists"));
        } catch (IOException failure) {
            return java.util.concurrent.CompletableFuture.failedFuture(failure);
        }
        CatalogEntry existing=CATALOG.get(map);
        if(existing==null){existing=new CatalogEntry(map,CatalogState.CHECKING,true,null,null,null,List.of(),null);putCatalog(server,existing);}
        var future=new java.util.concurrent.CompletableFuture<NbtCompound>();INBOX_REQUESTS.put(map,future);FORCE_CHECKS.add(map);
        queueCompatibilityCheck(server,existing);return future;
    }

    public static synchronized boolean templateAbsent(Identifier map) {
        return ABSENT.contains(map);
    }

    /** A recheck temporarily suspends play without changing an administrator's voting preference. */
    static synchronized @Nullable String voteBlock(Identifier map) {
        if (ABSENT.contains(map)) return MapControl.FAILED_REASON;
        CatalogEntry entry = CATALOG.get(map);
        if (entry == null) return null;
        return switch (entry.state) {
            case CHECKING -> MapControl.PREPARING_REASON;
            case BROKEN, INCOMPATIBLE -> MapControl.FAILED_REASON;
            case DRAFT -> MapControl.INCOMPLETE_REASON;
            case ACTIVE -> !entry.missing.isEmpty() || hasPendingRepairs(entry) ? MapControl.INCOMPLETE_REASON : null;
        };
    }

    private static boolean hasPendingRepairs(CatalogEntry entry) {
        return entry.probeMetadata != null && entry.probeMetadata.contains("Repair", NbtElement.COMPOUND_TYPE)
                && entry.probeMetadata.getCompound("Repair").getInt("Pending") > 0;
    }

    /** Snapshot excluding previously installed templates removed on disk. */
    public static synchronized List<ImportInfo> status() {
        List<ImportInfo> out = new ArrayList<>();
        for (CatalogEntry entry : CATALOG.values()) {
            if (!ABSENT.contains(entry.map)) out.add(entry.info());
        }
        return out;
    }

    /** Cheap draft re-validation trigger: datapack reloads call this. */
    public static synchronized void requestRecheck() {
        REJECTED_FILES.clear();
        recheckRequested = true;
    }

    /** Publication already validated every repair position on the IO thread before installing this metadata. */
    public static synchronized void repairPublished(MinecraftServer server, Identifier map, NbtCompound metadata) {
        CatalogEntry entry = CATALOG.get(map);
        if (entry == null || !metadata.contains("Repair", NbtElement.COMPOUND_TYPE)) return;
        NbtCompound probe = entry.probeMetadata == null ? new NbtCompound() : entry.probeMetadata.copy();
        probe.put("Repair", metadata.getCompound("Repair").copy());
        NbtCompound diagnostics = probe.getCompound("ImportDiagnostics").copy();
        NbtCompound repair = diagnostics.getCompound("repair").copy();
        repair.putInt("remaining", 0);
        for (NbtElement group : repair.getList("groups", NbtElement.COMPOUND_TYPE)) {
            ((NbtCompound) group).putInt("remaining", 0);
            ((NbtCompound) group).putInt("firstIndex", -1);
        }
        diagnostics.put("repair", repair);
        diagnostics.putBoolean("checked", true);
        diagnostics.putBoolean("blocking", false);
        diagnostics.put("issues", new NbtList());
        probe.put("ImportDiagnostics", diagnostics);
        putCatalog(server, new CatalogEntry(map, CatalogState.ACTIVE, entry.templateInstalled,
                entry.encodedOptions, probe, entry.probeLevelData, entry.missing, null));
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

    /** Imports one server-known source directory while preserving the public lobby and existing templates. */
    public static synchronized java.util.concurrent.CompletableFuture<NbtCompound> requestSourceImport(
            MinecraftServer server, Identifier map, String confirmation) {
        if (!server.isOnThread() || owner != server || io == null || store == null)
            return java.util.concurrent.CompletableFuture.failedFuture(new IOException("Map import service is not ready"));
        if (!map.toString().equals(confirmation))
            return java.util.concurrent.CompletableFuture.failedFuture(new IOException("Confirm the exact source map ID"));
        if (map.equals(World.OVERWORLD.getValue()) || map.equals(World.NETHER.getValue()) || map.equals(World.END.getValue())
                || SourceMapRetirement.isInternalDimension(map) || NativeSlimeWorld.isRuntimeKey(RegistryKey.of(RegistryKeys.WORLD, map)))
            return java.util.concurrent.CompletableFuture.failedFuture(new IOException("The public lobby, base worlds and internal levels are protected"));
        var existing = SOURCE_IMPORTS.get(map);
        if (existing != null) return existing;
        try {
            if (dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.entryOf(map) != null || store.exists(map.toString()))
                throw new IOException("A registered map or template already owns " + map + "; its content was preserved");
            if (inPipeline(map) || SourceMapRetirement.captureForbidden(server, map)
                    || SourceMapRetirement.maintenanceActive(server, map)) throw new IOException("The source map is busy or retired");
            ServerWorld loaded = worldOf(server, map);
            if (loaded != null) throw new IOException("The source world is loaded; unload it before importing its saved directory");
            Path directory = formalDir(server, map).toAbsolutePath().normalize();
            Path dimensions = dimensionsRoot(server).toAbsolutePath().normalize();
            if (!directory.startsWith(dimensions) || directory.equals(dimensions) || !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("The source directory is missing or outside this save");
            for (Path parent = directory; parent != null && parent.startsWith(dimensions); parent = parent.getParent())
                if (Files.isSymbolicLink(parent)) throw new IOException("The source path contains a symbolic link");
            var future = new java.util.concurrent.CompletableFuture<NbtCompound>();
            SOURCE_IMPORTS.put(map, future);
            PENDING_EXECUTIONS.add(new WorkItem(new ScanInput(Kind.SOURCE, map, directory, null), false, false));
            return future;
        } catch (IOException | RuntimeException failure) { return java.util.concurrent.CompletableFuture.failedFuture(failure); }
    }

    /** A source import finishes only after its captured template has passed the same preflight as normal imports. */
    private static void driveSourceImports(MinecraftServer server) {
        for (var request : new ArrayList<>(SOURCE_IMPORTS.entrySet())) {
            Identifier map = request.getKey();
            CatalogEntry entry = CATALOG.get(map);
            if (entry == null) continue;
            var state = SlimeMaps.status(server, RegistryKey.of(RegistryKeys.WORLD, map));
            if (state != null && state.phase() == SlimeMaps.Phase.FAILED) {
                SOURCE_IMPORTS.remove(map);
                request.getValue().completeExceptionally(new IOException(state.failure() == null ? "Source template capture failed" : state.failure()));
                continue;
            }
            if (state == null || !state.hasTemplate()) continue;
            if (!entry.templateInstalled) {
                queueCompatibilityCheck(server, entry);
                continue;
            }
            if (inPipeline(map) || entry.state == CatalogState.CHECKING) continue;
            NbtCompound result = new NbtCompound();
            result.putString("importMap", map.toString());
            result.putString("importState", entry.state.name());
            result.put("diagnostics", entry.info().diagnostics());
            SOURCE_IMPORTS.remove(map);
            request.getValue().complete(result);
        }
    }

    /** Creates an independent Wathe-adapted map; the original archive and its live users stay untouched. */
    public static synchronized java.util.concurrent.CompletableFuture<NbtCompound> requestAdaptation(
            MinecraftServer server, Identifier sourceMap, String confirmation) {
        if (!server.isOnThread()) return java.util.concurrent.CompletableFuture.failedFuture(
                new IllegalStateException("Map adaptation must start on the server thread"));
        if (!sourceMap.toString().equals(confirmation)) return java.util.concurrent.CompletableFuture.failedFuture(
                new IOException("Confirm the exact source map ID before generating its adapted copy"));
        if (owner != server || io == null || store == null) return java.util.concurrent.CompletableFuture.failedFuture(
                new IOException("Map import service is not running"));
        var existing = ADAPTATIONS.get(sourceMap);
        if (existing != null) return existing;
        Identifier output = Identifier.of(sourceMap.getNamespace(), sourceMap.getPath() + "_wathe");
        if (MapRegistry.getInstance().getMap(output) != null) return java.util.concurrent.CompletableFuture.failedFuture(
                new IOException("The adapted map " + output + " already exists; its contents were preserved"));
        var future = new java.util.concurrent.CompletableFuture<NbtCompound>();
        ADAPTATIONS.put(sourceMap, future);
        SlimeTemplateStore templates = store;
        io.execute(() -> {
            try {
                NbtCompound result = writeAdaptation(server, templates, sourceMap, output);
                COMPLETIONS.add(new Completion.Adapted(sourceMap, future, result, null));
            } catch (Throwable failure) {
                COMPLETIONS.add(new Completion.Adapted(sourceMap, future, null, failure));
            }
        });
        return future;
    }

    public static synchronized java.util.concurrent.CompletableFuture<NbtCompound> requestRepairCopy(
            MinecraftServer server, Identifier sourceMap, String confirmation) {
        if (!server.isOnThread() || owner != server || io == null || store == null)
            return java.util.concurrent.CompletableFuture.failedFuture(new IOException("Map import service is not ready"));
        if (!sourceMap.toString().equals(confirmation))
            return java.util.concurrent.CompletableFuture.failedFuture(new IOException("Confirm the exact source map ID"));
        var existing = REPAIR_COPIES.get(sourceMap);
        if (existing != null) return existing;
        Identifier output = Identifier.of(sourceMap.getNamespace(), sourceMap.getPath() + "_repair");
        if (MapRegistry.getInstance().getMap(output) != null)
            return java.util.concurrent.CompletableFuture.failedFuture(new IOException("Repair map already exists: " + output));
        var future = new java.util.concurrent.CompletableFuture<NbtCompound>();
        REPAIR_COPIES.put(sourceMap, future);
        SlimeTemplateStore templates = store;
        io.execute(() -> {
            try {
                NbtCompound result = writeRepairCopy(server, templates, sourceMap, output);
                COMPLETIONS.add(new Completion.RepairCopied(sourceMap, future, result, null));
            } catch (Throwable failure) {
                COMPLETIONS.add(new Completion.RepairCopied(sourceMap, future, null, failure));
            }
        });
        return future;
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

    /**
     * Whether an import, check, adaptation or repair copy is queued, running or still owes its requester an answer.
     * The periodic inbox scan alone is no work in flight.
     * 是否有导入、检查、适配或修复副本在排队、执行中，或还欠请求者一个答复。仅有周期性的收件箱扫描不算进行中的工作。
     */
    static synchronized boolean busy() {
        return running != null || !PENDING_EXECUTIONS.isEmpty() || !INBOX_REQUESTS.isEmpty()
                || !SOURCE_IMPORTS.isEmpty() || !ADAPTATIONS.isEmpty() || !REPAIR_COPIES.isEmpty();
    }

    // =============================================================================================
    // mapControl validation (server thread, shared with MapControl)
    // =============================================================================================

    /** Refuse native loading while a template's unknown content could be replaced by defaults. */
    public static synchronized @Nullable String editingProblem(Identifier map) {
        if (ABSENT.contains(map) && inPipeline(map)) return "The published template is being restored";
        CatalogEntry entry = CATALOG.get(map);
        if (entry == null) return null;
        if (entry.state == CatalogState.CHECKING)
            return "Content compatibility is being checked; retry when the import report is ready";
        if (entry.state != CatalogState.INCOMPATIBLE) return null;
        return compatibilitySummary(entry.probeMetadata == null ? new NbtCompound()
                : entry.probeMetadata.getCompound("ImportDiagnostics"));
    }

    private static String compatibilitySummary(NbtCompound report) {
        NbtList issues = report.getList("issues", NbtElement.COMPOUND_TYPE);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < Math.min(issues.size(), 6); i++) {
            String id = issues.getCompound(i).getString("id");
            ids.add(id.length() <= 256 ? id : id.substring(0, 256) + "…");
        }
        return "Content compatibility requires repair: " + String.join(", ", ids)
                + ". Inspect the import report; repair IDs/dependencies in the original package, then recheck before editing";
    }

    /** Validate the published configuration explicitly when an administrator enables a map. */
    public static List<OpenProblem> validateOpen(MinecraftServer server, Identifier map) {
        MapRegistryEntry registryEntry = MapRegistry.getInstance().getMap(map);
        Identifier dimension = registryEntry == null ? map : registryEntry.dimensionId();
        if (ABSENT.contains(dimension)) return List.of(OpenProblem.TEMPLATE_MISSING);
        CatalogEntry entry = CATALOG.get(dimension);
        if (entry != null && (entry.state == CatalogState.INCOMPATIBLE || entry.state == CatalogState.CHECKING))
            return List.of(OpenProblem.CONTENT_INCOMPATIBLE);
        if (entry != null && entry.state == CatalogState.BROKEN) return List.of(OpenProblem.BROKEN);
        if (entry != null && entry.state == CatalogState.DRAFT) return List.of(OpenProblem.TEMPLATE_IMPORTING);
        if (entry != null && hasPendingRepairs(entry)) return List.of(OpenProblem.REPAIR_PENDING);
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
            return List.of(pending ? OpenProblem.TEMPLATE_IMPORTING : OpenProblem.TEMPLATE_MISSING);
        } catch (IOException | RuntimeException invalid) {
            return List.of(OpenProblem.BROKEN);
        }
    }

    private static @Nullable ServerWorld worldOf(MinecraftServer server, Identifier dimension) {
        return server.getWorld(RegistryKey.of(RegistryKeys.WORLD, dimension));
    }


    // =============================================================================================
    // Catalog persistence (server-thread writes; gzip + atomic rename)
    // =============================================================================================

    private record CatalogEntry(Identifier map, CatalogState state, boolean templateInstalled,
                                @Nullable NbtCompound encodedOptions, @Nullable NbtCompound probeMetadata,
                                @Nullable NbtCompound probeLevelData, List<String> missing, @Nullable String failure) {
        ImportInfo info() {
            return new ImportInfo(map, state, templateInstalled, missing, failure,
                    probeMetadata == null ? new NbtCompound() : probeMetadata.getCompound("ImportDiagnostics"));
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
                          @Nullable String scanFailure, List<String> waiting, Map<Identifier, Boolean> changes) implements Completion {
        }

        record JobDone(WorkItem item, @Nullable Prepared prepared, @Nullable String failure) implements Completion {
        }

        record CopyChanged(WorkItem item) implements Completion { }
        record Adapted(Identifier source, java.util.concurrent.CompletableFuture<NbtCompound> future,
                       @Nullable NbtCompound result, @Nullable Throwable failure) implements Completion { }
        record RepairCopied(Identifier source, java.util.concurrent.CompletableFuture<NbtCompound> future,
                            @Nullable NbtCompound result, @Nullable Throwable failure) implements Completion { }
    }

    /** One committed input discovered by the scan, or a catalog-derived execution (null paths). */
    private record ScanInput(Kind kind, Identifier map, @Nullable Path importing, @Nullable Path ready,
                             @Nullable String token, boolean reimport) {
        ScanInput(Kind kind, Identifier map, Path importing, Path ready, String token) {
            this(kind, map, importing, ready, token, false);
        }
        ScanInput(Kind kind, Identifier map, Path importing, Path ready) { this(kind, map, importing, ready, null); }
        boolean template() { return kind == Kind.TEMPLATE || kind == Kind.ARCHIVE || kind == Kind.BUNDLE; }
        boolean inboxArchive() { return kind == Kind.ARCHIVE || kind == Kind.BUNDLE; }
        boolean directTemplate() { return kind == Kind.TEMPLATE && importing != null && ready == null; }
        boolean directAnvil() { return kind == Kind.INBOX && importing != null && ready == null; }
    }

    /** What one execution needs the worker to do before the server thread can finish it. */
    private record WorkItem(ScanInput input, boolean installTemplate, boolean renameVanilla, NbtCompound previousDiagnostics, boolean forceCheck) {
        WorkItem(ScanInput input,boolean installTemplate,boolean renameVanilla){
            this(input,installTemplate,renameVanilla,SlimeMapImports.previousDiagnostics(input.map()),FORCE_CHECKS.remove(input.map()));
        }
        WorkItem { previousDiagnostics=previousDiagnostics.copy(); }
    }
    private static NbtCompound previousDiagnostics(Identifier map){var entry=CATALOG.get(map);return entry==null||entry.probeMetadata==null?new NbtCompound():entry.probeMetadata.getCompound("ImportDiagnostics").copy();}

    /** Heavy worker output: validated probe payloads plus installation/materialization effects. */
    private record Prepared(@Nullable NbtCompound levelData, @Nullable NbtCompound metadata, @Nullable Path staged) {
        Prepared(NbtCompound levelData, NbtCompound metadata) { this(levelData, metadata, null); }
    }

    // =============================================================================================
    // Worker pipeline: scan → server-thread decision → worker prepare → server-thread execute
    // =============================================================================================

    private static void startScan(MinecraftServer server) {
        scanning = true;
        ExecutorService worker = io;
        if (worker == null) { scanning = false; return; }
        Path dimensionsRoot = dimensionsRoot(server);
        Path templatesRoot = templatesRoot(server);
        Path legacyRoot = SlimeImportLayout.legacyTemplatesRoot(server.getSavePath(WorldSavePath.ROOT));
        Path inboxRoot = inboxRoot(server);
        SlimeTemplateStore targetStore = store;
        java.util.Set<Identifier> known = new java.util.HashSet<>(CATALOG.keySet());
        for (MapRegistryEntry entry : MapRegistry.getInstance().getAllMaps()) known.add(entry.dimensionId());
        // A live dimension's own published template is not a new inbox candidate.
        for (ServerWorld world : server.getWorlds()) known.add(world.getRegistryKey().getValue());
        Set<Identifier> absent = Set.copyOf(ABSENT);
        Set<Identifier> installed = new HashSet<>(absent);
        for (CatalogEntry entry : CATALOG.values()) if (entry.templateInstalled) installed.add(entry.map);
        for (var status : SlimeMaps.status(server)) if (status.hasTemplate()) installed.add(status.dimension());
        installed.removeIf(id -> inPipeline(id) || SlimeMaps.templateCaptureInFlight(server, id) || SlimeMapEdits.publishInFlight(id));
        worker.execute(() -> {
            List<ScanInput> inputs = new ArrayList<>();
            List<SlimeImportValidator.MalformedInput> malformed = new ArrayList<>();
            List<String> waiting = new ArrayList<>();
            String scanFailure = null;
            try {
                for (var candidate : SlimeImportValidator.scanVanillaInputs(dimensionsRoot, malformed))
                    inputs.add(new ScanInput(Kind.VANILLA, candidate.dimension(), candidate.importing(), candidate.ready()));
            } catch (Throwable failure) {
                SparkDLC.LOGGER.error("Slime import scan could not enumerate vanilla inputs", failure);
                scanFailure = mergeScanFailure(scanFailure, failure);
            }
            try {
                Files.createDirectories(inboxRoot);
                for (var candidate : SlimeImportValidator.scanInboxInputs(inboxRoot, malformed)) {
                    if (candidate.ready() == null) {
                        if (known.contains(candidate.dimension())) continue;
                        var stamp = SlimeImportValidator.directoryStamp(candidate.importing());
                        long now = System.nanoTime();
                        DirectoryObservation previous = ANVIL_OBSERVATIONS.get(candidate.importing());
                        if (previous == null || !previous.stamp().equals(stamp)) {
                            ANVIL_OBSERVATIONS.put(candidate.importing(), new DirectoryObservation(stamp, now));
                            waiting.add(candidate.dimension().toString());
                            continue;
                        }
                        if (now - previous.unchangedSince() < ANVIL_STABLE_NANOS
                                || SlimeImportValidator.anvilCopyIncomplete(candidate.importing())
                                || !SlimeImportValidator.hasAnvilTerrain(candidate.importing())) {
                            waiting.add(candidate.dimension().toString()); continue;
                        }
                    }
                    inputs.add(new ScanInput(Kind.INBOX, candidate.dimension(), candidate.importing(), candidate.ready()));
                }
            } catch (Throwable failure) {
                SparkDLC.LOGGER.error("Slime import scan could not enumerate inbox inputs", failure);
                scanFailure = mergeScanFailure(scanFailure, failure);
            }
            try {
                var templates = new ArrayList<>(SlimeImportValidator.scanTemplateInputs(templatesRoot, targetStore, malformed));
                // A pre-upgrade save may have no catalog yet, or still have a staged .ready import.
                // Resolve ordinary duplicates through the store so the current layout wins.
                if (Files.isDirectory(legacyRoot, LinkOption.NOFOLLOW_LINKS)) {
                    templates.addAll(SlimeImportValidator.scanTemplateInputs(legacyRoot, targetStore, malformed));
                }
                for (var candidate : templates) {
                    String rejected = unchangedRejection(candidate.importing());
                    if (rejected != null) {malformed.add(new SlimeImportValidator.MalformedInput(candidate.importing(), rejected));continue;}
                    if (candidate.ready() == null) {
                        if (known.contains(candidate.mapId())) continue;
                        try {
                            if (!candidate.importing().toAbsolutePath().normalize().equals(
                                    targetStore.existingTemplatePath(candidate.mapId().toString()).toAbsolutePath().normalize())) continue;
                        } catch (IOException failure) {
                            malformed.add(new SlimeImportValidator.MalformedInput(candidate.importing(), failure.getMessage()));
                            continue;
                        }
                        var attributes = Files.readAttributes(candidate.importing(), java.nio.file.attribute.BasicFileAttributes.class,
                                LinkOption.NOFOLLOW_LINKS);
                        long now = System.nanoTime();
                        FileObservation previous = TEMPLATE_OBSERVATIONS.get(candidate.importing());
                        if (previous == null || !previous.matches(attributes)) {
                            TEMPLATE_OBSERVATIONS.put(candidate.importing(), new FileObservation(attributes.size(),
                                    attributes.lastModifiedTime(), attributes.fileKey(), now));
                            waiting.add(candidate.mapId().toString());
                            continue;
                        }
                        if (now - previous.unchangedSince() < COPY_STABLE_NANOS
                            || SlimeImportValidator.templateCopyIncomplete(candidate.importing())) {
                            waiting.add(candidate.mapId().toString());
                            continue;
                        }
                    }
                    inputs.add(new ScanInput(Kind.TEMPLATE, candidate.mapId(), candidate.importing(), candidate.ready()));
                }
            } catch (Throwable failure) {
                SparkDLC.LOGGER.error("Slime import scan could not enumerate template inputs", failure);
                scanFailure = mergeScanFailure(scanFailure, failure);
            }
            try {
                if (targetStore != null) {
                    for (var candidate : INBOX_FILES.discover(inboxRoot, targetStore, known, waiting))
                        inputs.add(new ScanInput(Kind.ARCHIVE, candidate.map(), candidate.path(), null, candidate.token()));
                    for (var candidate : INBOX_FILES.discoverBundles(inboxRoot, targetStore, known, waiting))
                        inputs.add(new ScanInput(Kind.BUNDLE, candidate.map(), candidate.path(), null, candidate.token()));
                }
            } catch (Throwable failure) {
                scanFailure = mergeScanFailure(scanFailure, failure);
            }
            Map<Identifier, Boolean> changes = new LinkedHashMap<>();
            if (targetStore != null && scanFailure == null) {
                for (Identifier id : installed) {
                    try {
                        Path path = targetStore.existingTemplatePath(id.toString());
                        if (absent.contains(id)) {
                            if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && targetStore.exists(id.toString())
                                    && id.toString().equals(targetStore.templateIdentity(path))) changes.put(id, true);
                        } else if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) changes.put(id, false);
                    } catch (IOException | RuntimeException unreadable) {
                        // An incomplete replacement or unreadable file is not evidence of deletion.
                    }
                }
            }
            COMPLETIONS.add(new Completion.ScanResult(inputs, malformed, scanFailure, waiting, changes));
        });
    }

    private static NbtCompound writeRepairCopy(MinecraftServer server, SlimeTemplateStore templates,
            Identifier sourceMap, Identifier repairMap) throws IOException {
        Path root = templatesRoot(server).resolve("_repair-work");
        Files.createDirectories(root);
        Path scratch = Files.createTempDirectory(root, "repair-");
        try (var source = templates.open(sourceMap.toString())) {
            NbtCompound metadata = SlimeNbt.decode(source.read(SlimeSourceWorldIO.METADATA_ENTRY));
            if (!sourceMap.toString().equals(metadata.getString("MapId"))
                    || !isDataVersionCompatible(metadata.getInt("DataVersion")))
                throw new IOException("Source identity or Minecraft data version requires repair");
            if (source.has(SlimeMapRepair.LEDGER_ENTRY)) throw new IOException("Open the existing repair copy instead of nesting another one");
            SlimeSourceWorldIO.validateDataAssetPaths(source, metadata);
            SlimeTemplateStore temporary = new SlimeTemplateStore(scratch);
            SlimeMapRepair.create(source, temporary, repairMap.toString(), server.getRegistryManager());
            NbtCompound result = new NbtCompound();
            result.putString("repairMap", repairMap.toString());
            try (var candidate = temporary.open(repairMap.toString())) {
                result.put("repair", SlimeMapRepair.summarize(candidate, server.getRegistryManager()));
            }
            if (Thread.currentThread().isInterrupted()) throw new IOException("Server stopped before repair copy installation");
            templates.importExternal(temporary.templatePath(repairMap.toString()), repairMap.toString());
            return result;
        } finally {
            try (var paths = Files.walk(scratch)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            } catch (IOException cleanupFailure) {
                SparkDLC.LOGGER.warn("Could not reclaim this repair copy's scratch directory {}", scratch, cleanupFailure);
            }
        }
    }

    private static NbtCompound writeAdaptation(MinecraftServer server, SlimeTemplateStore templates,
            Identifier sourceMap, Identifier adaptedMap) throws IOException {
        Path scratchRoot = templatesRoot(server).resolve("_compat-work");
        Files.createDirectories(scratchRoot);
        Path scratch = Files.createTempDirectory(scratchRoot, "tmm-");
        try (var source = templates.open(sourceMap.toString())) {
            NbtCompound sourceMetadata = SlimeNbt.decode(source.read(SlimeSourceWorldIO.METADATA_ENTRY));
            if (!sourceMap.toString().equals(sourceMetadata.getString("MapId"))
                    || !isDataVersionCompatible(sourceMetadata.getInt("DataVersion")))
                throw new IOException("The source template identity or Minecraft data version requires repair before adaptation");
            SlimeSourceWorldIO.validateDataAssetPaths(source, sourceMetadata);
            SlimeTemplateStore temporary = new SlimeTemplateStore(scratch);
            var adaptation = SlimeLegacyCompatibility.adapt(source, temporary, server.getRegistryManager());
            SlimeTemplateStore.Archive adapted = adaptation.changed() ? temporary.open(sourceMap.toString()) : source;
            try {
                NbtCompound audit = adaptation.report().copy();
                audit.putString("sourceMap", sourceMap.toString());
                audit.putString("adaptedMap", adaptedMap.toString());
                try (var writer = templates.beginNew(adaptedMap.toString())) {
                    for (String entry : adapted.entries()) {
                        byte[] bytes = adapted.read(entry);
                        if (entry.equals(SlimeSourceWorldIO.METADATA_ENTRY)) {
                            NbtCompound metadata = SlimeNbt.decode(bytes);
                            metadata.putString("MapId", adaptedMap.toString());
                            metadata.put("LegacyCompatibility", audit.copy());
                            metadata.remove("ImportDiagnostics");
                            if (metadata.contains("MapDefinition", NbtElement.COMPOUND_TYPE)) {
                                NbtCompound definition = metadata.getCompound("MapDefinition");
                                definition.putString("MapId", adaptedMap.toString());
                                definition.putString("DimensionId", adaptedMap.toString());
                                definition.putString("DisplayName", definition.getString("DisplayName") + " [Wathe]");
                            }
                            bytes = SlimeNbt.encode(metadata);
                        }
                        writer.put(entry, bytes);
                    }
                    if (Thread.currentThread().isInterrupted()) throw new IOException("Server stopped before adaptation publication");
                    writer.publish();
                }
                NbtCompound result = new NbtCompound();
                result.putString("adaptedMap", adaptedMap.toString());
                result.put("adaptation", audit);
                return result;
            } finally {
                if (adapted != source) adapted.close();
            }
        } finally {
            // Only the unique directory created by this invocation is reclaimed; source and output stay in place.
            try (var paths = Files.walk(scratch)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            } catch (IOException cleanupFailure) {
                SparkDLC.LOGGER.warn("Could not reclaim this adaptation's scratch directory {}", scratch, cleanupFailure);
            }
        }
    }

    private static @Nullable String mergeScanFailure(@Nullable String existing, Throwable failure) {
        String line = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
        return existing == null ? line : existing + "; " + line;
    }

    private static Path dimensionsRoot(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve("dimensions");
    }

    private static Path templatesRoot(MinecraftServer server) {
        return SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT));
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
            } else if (completion instanceof Completion.RepairCopied copied) {
                if (REPAIR_COPIES.remove(copied.source(), copied.future())) {
                    if (copied.failure() != null) copied.future().completeExceptionally(copied.failure());
                    else {
                        copied.future().complete(copied.result());
                        requestScan(server);
                    }
                }
            } else if (completion instanceof Completion.Adapted adapted) {
                if (ADAPTATIONS.remove(adapted.source(), adapted.future())) {
                    if (adapted.failure() != null) adapted.future().completeExceptionally(adapted.failure());
                    else {
                        adapted.future().complete(adapted.result());
                        requestScan(server);
                    }
                }
            } else if (completion instanceof Completion.CopyChanged changed) {
                if (running == changed.item()) {
                    running = null;
                    ScanInput input = changed.item().input();
                    TEMPLATE_OBSERVATIONS.remove(input.importing());
                    ANVIL_OBSERVATIONS.remove(input.importing());
                    if (input.inboxArchive()) {
                        // Automatic scans retry the new file. A manual copy belongs to the old
                        // token and must finish now, even when its output ID differs from the input.
                        INBOX_FILES.forget(input.token());
                        var request = INBOX_REQUESTS.remove(input.map());
                        if (request != null) request.completeExceptionally(
                                new IOException("The source file changed; scan the inbox again"));
                    }
                    if (batch != null) batch.waiting.add(input.map().toString());
                    settleBatch(server);
                }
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
        boolean changed = false;
        for (var observation : scan.changes().entrySet()) {
            Identifier id = observation.getKey();
            if (inPipeline(id) || SlimeMaps.templateCaptureInFlight(server, id) || SlimeMapEdits.publishInFlight(id)) continue;
            if (!observation.getValue()) {
                if (ABSENT.add(id)) {
                    SlimeMaps.templateRemoved(id);
                    changed = true;
                }
            } else if (ABSENT.contains(id)) {
                CatalogEntry entry = CATALOG.get(id);
                if (entry != null) queueCompatibilityCheck(server, entry);
                else {
                    ABSENT.remove(id);
                    SlimeMaps.templatePublished(id);
                    changed = true;
                }
            }
        }
        if (changed) dev.caecorthus.sparkdlc.mapedit.MapEditService.broadcastMapList(server);
        if (!recoveryDone) {
            recoveryDone = true;
            recoverCatalogEntries(server);
            SlimeMaps.restoreSelection(server);
        }
        ScanBatch cycle = new ScanBatch();
        cycle.scanned = scan.inputs().size();
        cycle.waiting.addAll(scan.waiting());
        if (scan.scanFailure() != null) cycle.reject("scan enumeration", scan.scanFailure());
        for (var malformed : scan.malformed()) {
            rejectInput(malformed.path(), malformed.reason());
            cycle.reject(malformed.path().getFileName().toString(), malformed.reason());
        }
        boolean recheck = recheckRequested;
        recheckRequested = false;
        for (ScanInput input : scan.inputs()) {
            if (input.importing() == null || !Files.exists(input.importing(), LinkOption.NOFOLLOW_LINKS)
                    || (input.ready() != null && !Files.isRegularFile(input.ready(), LinkOption.NOFOLLOW_LINKS))
                    || inPipeline(input.map()) || (input.directTemplate() && CATALOG.containsKey(input.map()))) {
                cycle.scanned--;
                continue;
            }
            String rejection = rejectReason(server, input);
            if (rejection != null) {
                if (input.inboxArchive()) {
                    INBOX_FILES.updateToken(input.token(), rejection.contains("already") ? "conflict" : "failed", rejection);
                } else rejectInput(input.importing(), rejection);
                if (!rejection.contains("already")) cycle.reject(input.map().toString(), rejection);
            } else {
                PENDING_EXECUTIONS.add(new WorkItem(input, input.template() && !input.directTemplate(),
                        !input.template()));
                if (input.token() != null) INBOX_FILES.updateToken(input.token(), "queued", "Import queued");
                cycle.tracked.add(input.map());
                cycle.newInputs.add(input.map());
                cycle.queued++;
            }
        }
        if (recheck) retryDrafts(server);
        for (WorkItem pending : PENDING_EXECUTIONS) {
            CatalogEntry entry = CATALOG.get(pending.input().map());
            if (entry != null && entry.state == CatalogState.CHECKING) cycle.tracked.add(entry.map);
        }
        if (running != null) {
            CatalogEntry entry = CATALOG.get(running.input().map());
            if (entry != null && entry.state == CatalogState.CHECKING) cycle.tracked.add(entry.map);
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
        scanCountdown = tallies.waiting().isEmpty() ? SCAN_PERIOD_TICKS : 5;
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
        if (!input.reimport() && isForeignId(CATALOG.containsKey(input.map()), worldOf(server, input.map()) != null,
                MapRegistry.getInstance().getMap(input.map()) != null)) {
            return "a world or registered map with id " + input.map() + " already exists";
        }
        if (Files.exists(formalDir(server, input.map()), LinkOption.NOFOLLOW_LINKS)) {
            return "the formal dimension directory already exists";
        }
        if (input.template() && !input.directTemplate()) {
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
        if (worker == null || templateStore == null) { running = null; return; }
        worker.execute(() -> {
            Path scratch = null;
            try {
                ensureTemplateUnchanged(item.input());
                // A new owner may claim the deleted ID during conversion. Keep the output private until commit.
                // 转换期间可能有其他地图占用已删除的 ID，提交前只写入独立的临时目录。
                if (item.input().reimport()) {
                    scratch = Files.createTempDirectory(Files.createDirectories(templatesRoot(server)), "~reimport-");
                }
                var target = scratch == null ? templateStore : new SlimeTemplateStore(scratch);
                Prepared prepared = prepare(server, target, item);
                ensureTemplateUnchanged(item.input());
                if (scratch != null) {
                    Path staged = target.templatePath(item.input().map().toString());
                    prepared = new Prepared(prepared.levelData(), prepared.metadata(), staged);
                }
                synchronized (SlimeMapImports.class) {
                    if (owner != server || io != worker) return;
                    COMPLETIONS.add(new Completion.JobDone(item, prepared, null));
                    scratch = null; // The server thread now owns the staging directory.
                }
            } catch (CopyChangingException changing) {
                COMPLETIONS.add(new Completion.CopyChanged(item));
            } catch (Throwable failure) {
                try { ensureTemplateUnchanged(item.input()); }
                catch (IOException changing) {
                    COMPLETIONS.add(new Completion.CopyChanged(item));
                    return;
                }
                COMPLETIONS.add(new Completion.JobDone(item, null,
                        failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage()));
            } finally {
                if (scratch != null) cleanReimport(scratch);
            }
        });
    }

    private static void discardCompletions() {
        Completion completion;
        while ((completion = COMPLETIONS.poll()) != null) {
            if (completion instanceof Completion.JobDone done) discardStaged(done.prepared());
        }
    }

    private static void discardStaged(@Nullable Prepared prepared) {
        if (prepared != null && prepared.staged() != null) cleanReimport(prepared.staged().getParent());
    }

    private static void cleanReimport(Path scratch) {
        try { SlimeSourceWorldIO.deleteTree(scratch); }
        catch (IOException failure) { SparkDLC.LOGGER.warn("Could not remove reimport directory {}", scratch, failure); }
    }

    private static Prepared prepare(MinecraftServer server, SlimeTemplateStore templateStore, WorkItem item) throws IOException {
        ScanInput input = item.input();
        if (input.kind() == Kind.BUNDLE) return prepareBundle(server, templateStore, input);
        if (input.kind() == Kind.SOURCE || input.directAnvil()) return prepareSavedSource(server, templateStore, input);
        if (input.kind() == Kind.VANILLA || input.kind() == Kind.INBOX) {
            if (input.importing() != null && item.renameVanilla()) {
                SlimeImportValidator.requireWorldNotInUse(input.importing());
                SlimeImportValidator.refuseSymlinks(input.importing());
                SlimeImportValidator.checkRegionHeaders(input.importing());
                NbtCompound level = SlimeImportValidator.readLevelData(input.importing());
                if (input.kind() == Kind.INBOX && level != null) {
                    int version = SlimeImportValidator.extractDataVersion(level);
                    SlimeDataUpgrades.requireSupportedVersion(version, "carried level.dat");
                    if (!SlimeDataUpgrades.isCurrent(version)) return prepareSavedSource(server, templateStore, input);
                }
                return new Prepared(level, null);
            }
            return new Prepared(null, null);
        }
        return prepareTemplate(server, templateStore, item);
    }

    private static void ensureTemplateUnchanged(ScanInput input) throws IOException {
        if (input.directAnvil()) {
            DirectoryObservation observed = ANVIL_OBSERVATIONS.get(input.importing());
            if (observed == null || !observed.stamp().equals(SlimeImportValidator.directoryStamp(input.importing())))
                throw new CopyChangingException();
        }
        if (input.inboxArchive()) {
            INBOX_FILES.require(input.token());
            return;
        }
        if (!input.directTemplate()) return;
        FileObservation observed = TEMPLATE_OBSERVATIONS.get(input.importing());
        if (observed == null || !observed.matches(Files.readAttributes(input.importing(),
                java.nio.file.attribute.BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS)))
            throw new CopyChangingException();
    }

    /** Reuses the native capture writer, reading saved terrain and CCA data without opening the source world. */
    private static Prepared prepareSavedSource(MinecraftServer server, SlimeTemplateStore templates, ScanInput input) throws IOException {
        Path directory = input.importing();
        if (directory == null) throw new IOException("The source directory is missing");
        var stamp = SlimeImportValidator.directoryStamp(directory);
        SlimeImportValidator.requireWorldNotInUse(directory);
        SlimeImportValidator.checkRegionHeaders(directory);
        if (!SlimeImportValidator.hasAnvilTerrain(directory)) throw new IOException("This source directory has no saved terrain to import");
        NbtCompound sourceLevel = SlimeImportValidator.readLevelData(directory);
        NbtCompound level = sourceLevel;
        if (sourceLevel != null) {
            int version = SlimeImportValidator.extractDataVersion(sourceLevel);
            SlimeDataUpgrades.requireSupportedVersion(version, "source level.dat");
            level = SlimeDataUpgrades.session(input.map(), version).level(sourceLevel);
        }
        var resolution = SlimeSourceWorldIO.resolveInboxDimensionOptions(server.getRegistryManager(), input.map(), level);
        if (resolution.status() != SlimeSourceWorldIO.Status.RESOLVED || resolution.options() == null)
            throw new IOException(resolution.detail() == null ? "The source dimension type cannot be resolved" : resolution.detail());
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", input.map().toString());
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.putInt("TemplateSchema", 2);
        metadata.putBoolean("SavedSourceImport", true);
        Long seed = SlimeSourceWorldIO.extractWorldGenSeed(level);
        metadata.putLong("Seed", seed == null ? 0 : seed);
        metadata.put("Properties", sourceLevel == null ? new NbtCompound() : sourceLevel.copy());
        metadata.put("DimensionOptions", SlimeSourceWorldIO.encodeDimensionOptions(server.getRegistryManager(), resolution.options()));
        NbtCompound components = new NbtCompound();
        Path componentFile = directory.resolve("data/cardinal_world_components.dat");
        if (Files.exists(componentFile, LinkOption.NOFOLLOW_LINKS)) {
            NbtCompound root = net.minecraft.nbt.NbtIo.readCompressed(componentFile, net.minecraft.nbt.NbtSizeTracker.of(32 * 1024 * 1024L));
            components = root.getCompound("data").getCompound("cardinal_components");
        }
        metadata.put("MapVariables", components.getCompound(MapVariablesWorldComponent.KEY.getId().toString()).copy());
        metadata.put("MapEnhancements", components.getCompound(MapEnhancementsWorldComponent.KEY.getId().toString()).copy());
        metadata.put("GameSettings", components.getCompound(dev.doctor4t.wathe.cca.GameWorldComponent.KEY.getId().toString()).copy());
        metadata.put("TraitSettings", components.getCompound("sparkdlc:trait_world").copy());
        var configuration = dev.doctor4t.wathe.config.datapack.MapEnhancementsConfigurationManager.getInstance().getConfiguration(input.map());
        metadata.put("MapConfiguration", MapEnhancementsConfiguration.CODEC.encodeStart(
                server.getRegistryManager().getOps(net.minecraft.nbt.NbtOps.INSTANCE), configuration == null ? emptyEnhancements() : configuration).getOrThrow());
        dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings.adoptLegacy(metadata, metadata);
        var key = RegistryKey.of(RegistryKeys.WORLD, input.map());
        try (var capture = SlimeMapSnapshot.captureSavedDirectory(key, directory,
                ((SlimeServerAccessor) server).sparkdlc$getSession().getDirectoryName(), metadata,
                server.getSavePath(WorldSavePath.ROOT).resolve(SlimeMapSnapshot.SPOOL_DIRECTORY), stamp)) {
            capture.write(templates);
        }
        try (var archive = templates.open(input.map().toString())) {
            metadata = SlimeNbt.decode(archive.read(SlimeSourceWorldIO.METADATA_ENTRY));
            metadata.put("ImportDiagnostics", ImportCompatibilityCache.stamp(SlimeImportDiagnostics.inspect(archive, server.getRegistryManager()),archive.contentIdentity(),ImportCompatibilityCache.environment(server)));
        }
        return new Prepared(level, metadata);
    }

    private static NbtCompound inspectTemplate(MinecraftServer server,WorkItem item,SlimeTemplateStore.Archive archive)throws IOException {
        String environment=ImportCompatibilityCache.environment(server);
        String identity=archive.contentIdentity();
        if(!item.forceCheck()&&ImportCompatibilityCache.reusable(item.previousDiagnostics(),identity,environment))
            return item.previousDiagnostics().copy();
        return ImportCompatibilityCache.stamp(SlimeImportDiagnostics.inspect(archive,server.getRegistryManager()),identity,environment);
    }

    private static Prepared prepareBundle(MinecraftServer server,SlimeTemplateStore templates,ScanInput input)throws IOException {
        if(input.token()==null)throw new IOException("The bundle selection has no server file token");
        var source=INBOX_FILES.require(input.token());
        if(!source.kind().equals("bundle")||source.map()==null)throw new IOException("Select one map from the bundle catalogue");
        var report=MapBundleImports.convert(source.path(),source.map(),input.map(),templates,server.getRegistryManager(),
                server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-bundle-spool"),()->Thread.currentThread().isInterrupted()||owner!=server);
        ensureTemplateUnchanged(input);
        try(var archive=templates.open(input.map().toString())){
            var metadata=SlimeNbt.decode(archive.read(SlimeSourceWorldIO.METADATA_ENTRY));
            if(!input.map().toString().equals(metadata.getString("MapId")))throw new IOException("The converted map identity is inconsistent");
            SlimeSourceWorldIO.validateDataAssetPaths(archive,metadata);
            MapBundleAssets.validate(archive,metadata);
            metadata.put("BundleImport",report.copy());
            metadata.put("ImportDiagnostics",ImportCompatibilityCache.stamp(SlimeImportDiagnostics.inspect(archive,server.getRegistryManager()),archive.contentIdentity(),ImportCompatibilityCache.environment(server)));
            return new Prepared(null,metadata);
        }
    }

    private static Prepared prepareTemplate(MinecraftServer server, SlimeTemplateStore templateStore, WorkItem item) throws IOException {
        ScanInput input = item.input();
        String mapId = input.map().toString();
        NbtCompound metadata;
        boolean installed = false;
        try (SlimeTemplateStore.Archive source = input.importing() == null
                ? templateStore.open(mapId) : SlimeTemplateStore.openExternal(input.importing())) {
            if (input.inboxArchive()) {
                var file = INBOX_FILES.require(input.token());
                if (!file.digest().equals(source.contentIdentity())) throw new CopyChangingException();
            }
            boolean renamed = !mapId.equals(source.mapId());
            if (renamed && !input.inboxArchive()) throw new IOException("template identity mismatch: container is " + source.mapId()
                    + "; put the original package in map-imports");
            if (!source.has(SlimeSourceWorldIO.METADATA_ENTRY)) throw new IOException("template carries no metadata.nbt");
            NbtCompound original = SlimeNbt.decode(source.read(SlimeSourceWorldIO.METADATA_ENTRY));
            if (!source.mapId().equals(original.getString("MapId"))) throw new IOException("metadata MapId does not match its container");
            SlimeDataUpgrades.requireSupportedVersion(original.getInt("DataVersion"), "template " + source.mapId());
            SlimeSourceWorldIO.validateDataAssetPaths(source, original);
            // Inbox imports never consult a local workspace, even for a replacement with the same ID.
            boolean installedTemplate = input.importing() == null || input.directTemplate();
            MapBundleAssets.validate(source, original, installedTemplate ? templateStore : null);
            var probe = SlimeDataUpgrades.session(Identifier.of(source.mapId()), original.getInt("DataVersion"));
            // A package whose exact bytes already passed this pipeline under the same game data version and content
            // registries has nothing left to upgrade: its record-by-record probe would only decompress every entry
            // again. 精确字节已在相同游戏数据版本与内容注册表下通过本流程的包没有任何待升级内容：逐条探测只会把每个条目
            // 再解压一遍。
            boolean unchanged = !item.forceCheck() && ImportCompatibilityCache.reusable(item.previousDiagnostics(),
                    source.contentIdentity(), ImportCompatibilityCache.environment(server));
            for (String name : unchanged ? List.<String>of() : source.entries()) {
                if (!name.equals(SlimeSourceWorldIO.METADATA_ENTRY)) upgradeArchiveEntry(source, name, original, probe);
            }
            metadata = probe.metadata(original);
            boolean upgradeRequired = probe.changed();
            if (upgradeRequired && !item.installTemplate()) throw new IOException(
                    "This installed package needs a data-version upgrade. Keep the original and import a copy with a new map ID from the inbox");
            if ((upgradeRequired || renamed) && item.installTemplate()) {
                ensureTemplateUnchanged(input);
                var migration = SlimeDataUpgrades.session(Identifier.of(source.mapId()), original.getInt("DataVersion"));
                try (var writer = templateStore.beginNewCapture(mapId)) {
                    for (String name : source.entries()) {
                        if (!name.equals(SlimeSourceWorldIO.METADATA_ENTRY)) writer.put(name, upgradeArchiveEntry(source, name, original, migration));
                    }
                    metadata = migration.metadata(original);
                    if (migration.changed()) metadata.put("DataUpgrades", migration.report());
                    rewriteImportedIdentity(metadata, mapId, renamed);
                    writer.put(SlimeSourceWorldIO.METADATA_ENTRY, SlimeNbt.encode(metadata));
                    ensureTemplateUnchanged(input);
                    writer.publish();
                    installed = true;
                }
            } else rewriteImportedIdentity(metadata, mapId, renamed);
        }
        ensureTemplateUnchanged(input);
        if (input.importing() != null && item.installTemplate() && !installed) {
            try { templateStore.importExternal(input.importing(), mapId); }
            catch (FileAlreadyExistsException raced) { throw new IOException("a formal template for " + mapId + " already exists", raced); }
        }
        try (var archive = templateStore.open(mapId)) {
            NbtCompound diagnostics = inspectTemplate(server, item, archive);
            if (archive.has(SlimeMapRepair.LEDGER_ENTRY)) {
                NbtCompound repair = SlimeMapRepair.summarize(archive, server.getRegistryManager());
                NbtCompound tag = metadata.getCompound("Repair").copy();
                tag.putInt("Pending", repair.getInt("remaining"));
                metadata.put("Repair", tag);diagnostics.put("repair", repair);
            }
            if (metadata.contains("LegacyCompatibility", NbtElement.COMPOUND_TYPE)) diagnostics.put("adaptation", metadata.getCompound("LegacyCompatibility").copy());
            metadata.put("ImportDiagnostics", diagnostics);
        }
        return new Prepared(null, metadata);
    }

    private static byte[] upgradeArchiveEntry(SlimeTemplateStore.Archive archive, String name,
            NbtCompound metadata, SlimeDataUpgrades.Session migration) throws IOException {
        byte[] raw = archive.read(name);
        for (String channel : SlimeChunkIo.CHANNELS) {
            if (SlimeSourceWorldIO.parseEntryChunkPos(channel, name) != null) {
                NbtCompound before = SlimeNbt.decode(raw);
                NbtCompound after = migration.record(channel, before, "archive " + name);
                return after.equals(before) ? raw : SlimeNbt.encode(after);
            }
        }
        String relative = metadata.getCompound("AssetPaths").getString(name);
        if (relative.isEmpty() && name.startsWith("assets/data/")) relative = name.substring("assets/".length());
        return relative.isEmpty() ? raw : migration.asset(relative, raw);
    }

    private static void rewriteImportedIdentity(NbtCompound metadata, String mapId, boolean renamed) {
        if (!renamed) return;
        metadata.putString("MapId", mapId);
        if (metadata.contains("MapDefinition", NbtElement.COMPOUND_TYPE)) {
            var definition = metadata.getCompound("MapDefinition");
            definition.putString("MapId", mapId);definition.putString("DimensionId", mapId);
        }
    }



    // =============================================================================================
    // Server-thread execution of one prepared input
    // =============================================================================================

    private static void finishJob(MinecraftServer server, Completion.JobDone done) {
        var input = done.item().input();
        String failureState = "failed";
        String problem = done.failure();
        try {
            finishJobInner(server, done);
        } catch (IOException failure) {
            if (failure instanceof FileAlreadyExistsException) failureState = "conflict";
            problem = failure.getMessage();
            batchFailure(input.map(), problem);
            SparkDLC.LOGGER.warn("Could not install reimport of {}", input.map(), failure);
        } finally {
            discardStaged(done.prepared());
            var entry = CATALOG.get(input.map());
            boolean committed = COMMITTED_JOBS.remove(input.map());
            if (problem == null) problem = entry != null && entry.failure != null ? entry.failure : "Import did not commit";
            if (input.inboxArchive()) {
                String state = committed && entry != null ? entry.state == CatalogState.ACTIVE ? "imported" : "blocked" : failureState;
                String message = committed && entry != null ? entry.failure == null ? "Installed as " + input.map() + "; enable voting after verification" : entry.failure : problem;
                INBOX_FILES.updateToken(input.token(), state, message);
            }
            var request = INBOX_REQUESTS.remove(input.map());
            if (request != null) {
                if (committed && entry != null) {
                    var result = new NbtCompound();result.putString("importMap",input.map().toString());result.putString("importState",entry.state.name());
                    result.putString("message",entry.failure == null ? "Map package processed" : entry.failure);request.complete(result);
                } else request.completeExceptionally(new IOException(problem));
            }
            // Whatever the outcome was, the batch may now be complete: every terminal path above
            // took this item out of the pipeline, which is what the batch settles on.
            settleBatch(server);
        }
    }

    /** Tallies one terminal success for the live batch; untracked executions are ignored. */
    private static void batchSuccess(Identifier map) {
        COMMITTED_JOBS.add(map);
        ScanBatch cycle = batch;
        if (cycle != null && cycle.newInputs.contains(map)) {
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

    private static void finishJobInner(MinecraftServer server, Completion.JobDone done) throws IOException {
        WorkItem item = done.item();
        ScanInput input = item.input();
        if (done.failure() != null || done.prepared() == null) {
            cleanupScratch(server, input);
            failInput(server, input, done.failure());
            batchFailure(input.map(), done.failure());
            return;
        }
        Prepared prepared = done.prepared();
        boolean savedSource = prepared.metadata() != null && prepared.metadata().getBoolean("SavedSourceImport");
        Identifier map = input.map();
        RegistryKey<World> worldKey = RegistryKey.of(RegistryKeys.WORLD, map);

        if (savedSource && !input.template()
                && (worldOf(server, map) != null || MapControl.entryOf(map) != null)) {
            failInput(server, input, "A world or registered map claimed this source id during import; existing content was preserved");
            batchFailure(map, "The source id became occupied");
            return;
        }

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
        if (input.reimport()) {
            if (!canReimport(server, map)) throw new FileAlreadyExistsException("Map ID already occupied: " + map);
            ensureTemplateUnchanged(input);
            SlimeMapEdits.installReimport(store, map.toString(), prepared.staged());
        }
        DimensionOptions options = decision.options();
        if (options == null) {
            // Persisted draft: data is secured first, then the input copy is consumed, and a cheap
            // re-check waits for a reload — nothing is re-read or re-compressed in the meantime.
            boolean secured = true;
            if (!input.template() && !savedSource && item.renameVanilla() && input.importing() != null) {
                secured = renameVanillaInput(server, input);
            }
            if (!secured) {
                String reason = "could not formally rename the draft input; the data stays in place";
                failInput(server, input, reason);
                batchFailure(input.map(), reason);
                return;
            }
            persistDraft(server, input, prepared);
            if (input.reimport()) {
                MapControl.state(server).setDisabled(map, true);
                if (ABSENT.remove(map)) SlimeMaps.templatePublished(map);
            }
            COMMITTED_JOBS.add(input.map());
            cleanupScratch(server, input);
            consumeInput(input, prepared.metadata() != null && prepared.metadata().contains("DataUpgrades"));
            SparkDLC.LOGGER.warn("Slime import of {} is a persisted draft: dimension type/generator cannot be determined."
                    + " The data is secured, the map stays closed, and a datapack reload or restart re-checks it.", map);
            return;
        }

        Path importingDir = !input.template() && !savedSource ? input.importing() : null;
        Path target = formalDir(server, map);
        Path renamedFrom = null;
        // Template inputs never produce an Anvil tree at all — there is nothing to rename.
        if (input.template()) {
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
            CatalogEntry previous = CATALOG.get(map);
            boolean initialSavedSource = prepared.metadata() != null && prepared.metadata().getBoolean("SavedSourceImport")
                    && (previous == null || !previous.templateInstalled);
            RegistrationProfile profile = registrationProfile(server, prepared.metadata());
            NbtCompound variables = new NbtCompound();
            if (input.template() || savedSource) {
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
            // Wathe's codec drops SparkDLC task and environment settings. Validate the same
            // document that the editor will open, including the map author's extensions.
            config.put("MapConfiguration", prepared.metadata() != null
                    && prepared.metadata().contains("MapConfiguration", NbtElement.COMPOUND_TYPE)
                    ? prepared.metadata().getCompound("MapConfiguration")
                    : MapEnhancementsConfiguration.CODEC.encodeStart(
                            server.getRegistryManager().getOps(net.minecraft.nbt.NbtOps.INSTANCE), profile.enhancements()).getOrThrow());
            List<String> missing = dev.caecorthus.sparkdlc.mapedit.MapEditValidation.validate(config).stream()
                    .map(dev.caecorthus.sparkdlc.mapedit.MapEditValidation.Problem::key).distinct().toList();
            boolean broken = profile.failure() != null;
            NbtCompound diagnostics = prepared.metadata() == null ? new NbtCompound()
                    : prepared.metadata().getCompound("ImportDiagnostics");
            boolean incompatible = diagnostics.getBoolean("blocking");
            putCatalog(server, new CatalogEntry(map, incompatible ? CatalogState.INCOMPATIBLE
                    : broken ? CatalogState.BROKEN : CatalogState.ACTIVE,
                    input.template() || savedSource,
                    encoded, prepared.metadata() == null ? null : prepared.metadata().copy(),
                    prepared.levelData() == null ? null : prepared.levelData().copy(), missing,
                    incompatible ? compatibilitySummary(diagnostics) : broken ? profile.failure() : null));
            if (incompatible) {
                MapControl.state(server).setDisabled(map, true);
                SparkDLC.LOGGER.warn("Imported map {} requires content repair: {}", map, compatibilitySummary(diagnostics));
            } else if (broken) {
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
            if (initialSavedSource || input.inboxArchive() || input.kind() == Kind.SOURCE || input.directAnvil() || input.importing() != null && prepared.metadata() != null
                    && (prepared.metadata().contains("LegacyCompatibility", NbtElement.COMPOUND_TYPE)
                    || prepared.metadata().contains("Repair", NbtElement.COMPOUND_TYPE)))
                MapControl.state(server).setDisabled(map, true);
            if (incompatible && input.template() && !input.directTemplate()) {
                deleteQuietly(input.ready());
            } else {
                consumeInput(input, prepared.metadata() != null && prepared.metadata().contains("DataUpgrades"));
            }
            if (ABSENT.remove(map)) SlimeMaps.templatePublished(map);
            batchSuccess(map);
            dev.caecorthus.sparkdlc.mapedit.MapEditService.broadcastMapList(server);
            SparkDLC.LOGGER.info("Slime map {} imported and registered{}", map,
                    incompatible ? "; content compatibility failed, inspect the repair report before editing"
                            : broken ? "; it is broken and stays closed"
                            : !missing.isEmpty() ? "; it joins votes only after configuration and an explicit enable"
                                    : MapControl.isClosed(server, map) ? "; voting is disabled until explicitly enabled"
                                            : "; it participates in votes from the next vote");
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
        // A replacement carries its own dimension options. / 重新导入时使用新包的维度配置。
        CatalogEntry cataloged = input.reimport() ? null : CATALOG.get(input.map());
        if (cataloged != null && cataloged.encodedOptions != null) {
            SlimeSourceWorldIO.Resolution fromCatalog = SlimeSourceWorldIO.decodeDimensionOptions(
                    server.getRegistryManager(), cataloged.encodedOptions);
            if (fromCatalog.status() == SlimeSourceWorldIO.Status.RESOLVED) {
                return ResolutionDecision.proceed(fromCatalog.options());
            }
        }
        if (input.kind() == Kind.INBOX || input.kind() == Kind.SOURCE) {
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
        DimensionOptions registered = server.getRegistryManager().get(RegistryKeys.DIMENSION)
                .getOrEmpty(RegistryKey.of(RegistryKeys.DIMENSION, input.map())).orElse(null);
        if (registered == null && prepared.metadata() != null) prepared.metadata().putString("DimensionOptionsFailure",
                resolution.detail() == null ? "Missing dimension type or generator definition for " + input.map() : resolution.detail());
        return ResolutionDecision.proceed(registered);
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
        if (!input.template()) {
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
        if(input.kind()==Kind.BUNDLE){
            if(input.token()!=null)INBOX_FILES.updateToken(input.token(),"failed",reason);
            SparkDLC.LOGGER.warn("Bundle map {} failed: {}",input.map(),reason);return;
        }
        var sourceRequest = SOURCE_IMPORTS.remove(input.map());
        if (sourceRequest != null) sourceRequest.completeExceptionally(new IOException(reason == null ? "Source import failed" : reason));
        if (input.importing() != null && input.kind() != Kind.SOURCE) {
            rejectInput(input.importing(), reason);
        } else {
            markBroken(server, input.map(), reason);
        }
    }

    private static void persistDraft(MinecraftServer server, ScanInput input, Prepared prepared) {
        CatalogEntry existing = CATALOG.get(input.map());
        putCatalog(server, new CatalogEntry(input.map(), CatalogState.DRAFT,
                input.template() || (existing != null && existing.templateInstalled),
                null, prepared.metadata() == null ? null : prepared.metadata().copy(),
                prepared.levelData() == null ? null : prepared.levelData().copy(),
                List.of("dimension_options"), prepared.metadata() == null ? null : prepared.metadata().getString("DimensionOptionsFailure")));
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
    private static void consumeInput(ScanInput input, boolean preserveUpgradedOriginal) {
        if (input.importing() == null || input.kind() == Kind.SOURCE) {
            return;
        }
        REJECTED_FILES.remove(input.importing());
        deleteQuietly(input.ready());
        deleteQuietly(SlimeImportLayout.failedMarker(input.importing()));
        if (input.template() && !input.directTemplate() && !input.inboxArchive() && !preserveUpgradedOriginal) {
            deleteQuietly(input.importing());
        }
    }

    /** Package-visible for the regression tests: rejection must never destroy the original input. */
    private static String unchangedRejection(Path input) {
        var rejected=REJECTED_FILES.get(input);if(rejected==null||!Files.isRegularFile(SlimeImportLayout.failedMarker(input),LinkOption.NOFOLLOW_LINKS))return null;
        try{return rejected.stamp().equals(MapImportInbox.Stamp.of(input))?rejected.reason():null;}catch(IOException absent){return null;}
    }

    static void rejectInput(@Nullable Path input, @Nullable String reason) {
        if (input == null) {
            SparkDLC.LOGGER.warn("Slime import rejected: {}", reason);
            return;
        }
        String failure = reason == null ? "import rejected" : reason;
        if (failure.equals(unchangedRejection(input))) return;
        INBOX_FILES.failed(input, null, "archive", failure);
        deleteQuietly(SlimeImportLayout.readyMarker(input));
        try {
            Files.writeString(SlimeImportLayout.failedMarker(input),
                    (reason == null ? "import rejected" : reason) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException error) {
            SparkDLC.LOGGER.error("Could not write the failure note for {}", input, error);
        }
        try {
            if (REJECTED_FILES.size() >= 512) REJECTED_FILES.remove(REJECTED_FILES.keySet().iterator().next());
            REJECTED_FILES.put(input, new RejectedFile(MapImportInbox.Stamp.of(input), failure));
        } catch (IOException notAFile) { }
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

    private static void queueCompatibilityCheck(MinecraftServer server, CatalogEntry entry) {
        queueCompatibilityCheck(server, entry, false);
    }

    /**
     * Queues a compatibility check of an installed template. Normally the map goes to {@code CHECKING} until the
     * worker answers, which suspends voting, opening, editing and publishing (those gates read only the catalog
     * state). A {@code quiet} check (the restart recovery) keeps the map in its current state instead, but only when
     * its stored report can plausibly be reused: finished, made under the current diagnostic version and under
     * exactly today's environment fingerprint ({@link ImportCompatibilityCache#sameRules}). Such a package passes in
     * moments from its cached report, so suspending it would only be noise. A report from an older rule set (every
     * report on the first start after the rules changed), from before a mod was added or removed, or one that never
     * finished, says nothing about what the map contains now: that map waits in {@code CHECKING} for its rescan.
     *
     * <p>The third input, the content identity, cannot be checked here: it is a hash of the whole archive and only
     * the worker computes it. A template file replaced while the server was down is therefore still caught, but only
     * when the worker reaches it; until then the map keeps its old state, and the state is replaced then. The
     * fingerprint is asked on the server thread here, once (see {@link ImportCompatibilityCache#environment}).
     * <p>
     * 为已安装模板排入兼容检查。通常地图进入 {@code CHECKING}，直到后台线程给出结论，期间暂停投票、开放、编辑与发布（这些关卡
     * 只读目录状态）。{@code quiet} 检查（重启恢复）让地图保持当前状态，但仅限其已存报告确有可能复用时：报告已完成，且出自当前
     * 诊断版本与完全相同的当前环境指纹（{@link ImportCompatibilityCache#sameRules}）。这样的包凭缓存报告片刻即过，为它暂停只是
     * 噪音。出自旧规则集（规则变更后首次启动时的每一份报告）、出自某个模组增删之前、或从未完成的报告，无法说明地图现在的内容：
     * 这类地图在 {@code CHECKING} 中等待重扫。
     *
     * <p>第三项输入（内容标识）无法在此检查：它是整个包的哈希，只有后台线程才会计算。因此停服期间被替换的模板文件仍会被发现，
     * 但要等后台线程处理到它；在那之前地图保持旧状态，届时状态才被替换。此处在服务器线程上询问一次指纹（见
     * {@link ImportCompatibilityCache#environment}）。
     */
    private static void queueCompatibilityCheck(MinecraftServer server, CatalogEntry entry, boolean quiet) {
        if (inPipeline(entry.map)) return;
        NbtCompound metadata = entry.probeMetadata == null ? new NbtCompound() : entry.probeMetadata.copy();
        NbtCompound report = metadata.getCompound("ImportDiagnostics").copy();
        NbtCompound previous = report.copy();
        boolean forced = FORCE_CHECKS.remove(entry.map);
        boolean keepState = quiet && !forced
                && ImportCompatibilityCache.sameRules(previous, ImportCompatibilityCache.environment(server));
        if (!keepState) {
            report.putBoolean("checked", false);
            metadata.put("ImportDiagnostics", report);
            putCatalog(server, new CatalogEntry(entry.map, CatalogState.CHECKING, true, entry.encodedOptions,
                    metadata, entry.probeLevelData, entry.missing, entry.failure));
        }
        PENDING_EXECUTIONS.add(new WorkItem(new ScanInput(Kind.TEMPLATE, entry.map, null, null), false, false, previous, forced));
    }

    /**
     * Re-decodes the stored probes of every DRAFT entry. Resolution is a pure registry decode —
     * templates are never re-read or re-compressed — and only now-resolvable drafts go back into
     * the execution pipeline.
     */
    private static void retryDrafts(MinecraftServer server) {
        for (CatalogEntry entry : new ArrayList<>(CATALOG.values())) {
            if (ABSENT.contains(entry.map)) continue;
            if (entry.templateInstalled && !inPipeline(entry.map)) {
                queueCompatibilityCheck(server, entry);
                continue;
            }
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
            if (ABSENT.contains(entry.map)) continue;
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
                queueCompatibilityCheck(server, entry, true);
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
    private static boolean hasRuleBounds(NbtCompound metadata) {
        return dev.caecorthus.sparkdlc.mapedit.MapRules.get(metadata, dev.caecorthus.sparkdlc.mapedit.MapRules.Field.MIN_PLAYERS).isPresent()
                || dev.caecorthus.sparkdlc.mapedit.MapRules.get(metadata, dev.caecorthus.sparkdlc.mapedit.MapRules.Field.MAX_PLAYERS).isPresent()
                || dev.caecorthus.sparkdlc.mapedit.MapRules.capacity(metadata) > 0;
    }

    /**
     * Re-registers a published map with the vote name, description and player bounds of its new metadata, keeping the
     * environment the registry entry already holds. / 用新元数据中的投票名称、简介与人数范围重新登记已发布地图，保留注册条目已有的环境。
     */
    public static synchronized void refreshRegistration(MinecraftServer server, Identifier map, NbtCompound metadata) {
        // The durable probe follows the published rules and rooms, so a restart registers the same bounds and name.
        // 持久探针跟随已发布的规则与房间，重启后登记同样的人数范围与名称。
        CatalogEntry entry = CATALOG.get(map);
        if (entry != null) {
            NbtCompound probe = entry.probeMetadata == null ? new NbtCompound() : entry.probeMetadata.copy();
            NbtCompound probeConfiguration = dev.caecorthus.sparkdlc.mapedit.MapEditConfig.configuration(probe);
            probeConfiguration.remove(dev.caecorthus.sparkdlc.mapedit.MapRules.KEY);
            NbtCompound rules = metadata.getCompound("MapConfiguration").getCompound(dev.caecorthus.sparkdlc.mapedit.MapRules.KEY);
            if (!rules.isEmpty()) probeConfiguration.put(dev.caecorthus.sparkdlc.mapedit.MapRules.KEY, rules.copy());
            // The rooms are the fallback of the maximum (MapRules.capacity); a removed list is removed here too.
            // 房间是最多人数的回落来源（MapRules.capacity）；被删除的房间列表在这里同样删除。
            NbtElement rooms = metadata.getCompound("MapConfiguration").get(dev.caecorthus.sparkdlc.mapedit.MapEditConfig.KEY_ROOMS);
            if (rooms != null) probeConfiguration.put(dev.caecorthus.sparkdlc.mapedit.MapEditConfig.KEY_ROOMS, rooms.copy());
            else probeConfiguration.remove(dev.caecorthus.sparkdlc.mapedit.MapEditConfig.KEY_ROOMS);
            if (metadata.contains("MapVariables", NbtElement.COMPOUND_TYPE)) probe.put("MapVariables", metadata.getCompound("MapVariables").copy());
            if (!probe.equals(entry.probeMetadata)) {
                putCatalog(server, new CatalogEntry(map, entry.state, entry.templateInstalled,
                        entry.encodedOptions, probe, entry.probeLevelData, entry.missing, entry.failure));
            }
        }
        reregister(server, map, metadata);
    }

    /**
     * Re-registers every cataloged map from its probe: the lobby's minimum players changed, and maps that inherit it
     * must offer the new bounds in the next vote. / 从探针重新登记每张目录地图：大厅最少人数变了，继承它的地图下次投票需要新范围。
     */
    public static synchronized void refreshAllRegistrations(MinecraftServer server) {
        for (CatalogEntry entry : List.copyOf(CATALOG.values())) {
            if (entry.probeMetadata != null) reregister(server, entry.map, entry.probeMetadata);
        }
    }

    private static void reregister(MinecraftServer server, Identifier map, NbtCompound metadata) {
        var existing = MapRegistry.getInstance().getMap(map);
        if (existing == null) return;
        RegistrationProfile profile = registrationProfile(server, metadata);
        var updated = new MapRegistryEntry(map,
                profile.displayName() == null ? existing.displayName() : profile.displayName(),
                profile.description(), existing.enhancements(), profile.minPlayers(), profile.maxPlayers());
        MapRegistry.getInstance().register(map, updated);
        if (IMPORT_REGISTRATIONS.get(map) == existing) IMPORT_REGISTRATIONS.put(map, updated);
    }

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
            // The map's own rules (edited in the map editor) come first: its vote name, description and player
            // bounds, the bounds falling back to the definition, then to the lobby minimum and the room capacity.
            // 地图自身规则（在编辑器中编辑）优先：投票名称、简介与人数范围；人数依次回落到定义、大厅最少人数与房间容量。
            String ruleName = dev.caecorthus.sparkdlc.mapedit.MapRules.text(probeMetadata, dev.caecorthus.sparkdlc.mapedit.MapRules.DISPLAY_NAME);
            if (ruleName != null) displayName = ruleName;
            String ruleDescription = dev.caecorthus.sparkdlc.mapedit.MapRules.text(probeMetadata, dev.caecorthus.sparkdlc.mapedit.MapRules.DESCRIPTION);
            if (ruleDescription != null) description = ruleDescription.isEmpty() ? Optional.empty() : Optional.of(ruleDescription);
            if (bounds != null || hasRuleBounds(probeMetadata)) {
                bounds = dev.caecorthus.sparkdlc.mapedit.MapRules.voteBounds(probeMetadata,
                        dev.caecorthus.sparkdlc.round.mapreset.LobbyRules.root(), server.getMaxPlayerCount());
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
        var existing = MapRegistry.getInstance().getMap(map);
        if (existing == null || ABSENT.contains(map) && existing == IMPORT_REGISTRATIONS.get(map)) {
            var registration = new MapRegistryEntry(
                    map, profile.displayName() == null ? SlimeImportLayout.defaultDisplayName(map) : profile.displayName(),
                    profile.description(), profile.enhancements(), profile.minPlayers(), profile.maxPlayers());
            MapRegistry.getInstance().register(map, registration);
            IMPORT_REGISTRATIONS.put(map, registration);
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
