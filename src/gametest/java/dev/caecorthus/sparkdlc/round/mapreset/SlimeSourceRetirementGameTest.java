package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor;
import dev.caecorthus.sparkdlc.round.mapreset.slime.MapImportScanStatus;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceManifest;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SourceMapRetirement;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureSet;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.dimension.DimensionTypes;
import net.minecraft.world.gen.chunk.FlatChunkGenerator;
import net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig;
import net.minecraft.world.storage.StorageKey;

/**
 * End-to-end source-retirement regression on the real server. Every fixture hot-imports its own
 * unique map first: template input → registration by pure identity (no source world is ever
 * materialized anymore) — then materializes a legacy payload onto the dimension directory on
 * disk, exactly the layout pre-migration servers carry. The retirement verification, probe,
 * scheduling and deletion work on that disk state; the new lifecycle contract under test is
 * that the source world never exists, never gets recreated, and template copies survive the
 * whole flow untouched.
 * 真实服务器端到端退役回归。每个 fixture 先热导入自己唯一的地图：模板输入→纯身份注册（源世界不再
 * 被物化）——然后把遗留载荷物化到维度目录磁盘上，正是迁移前服务器的布局。退役核验、探针、排定与
 * 删除都在该磁盘状态上工作；被测的新生命周期契约是源世界从不存在、从不被重建，且模板副本全程
 * 不受影响地存活。
 */
public final class SlimeSourceRetirementGameTest implements FabricGameTest {

    private static final String RUN = Long.toUnsignedString(System.nanoTime(), 36);
    // GameTest advances ticks without the dedicated server's 50 ms pacing. Allow the
    // sequential import, template probes and restart IO to finish within one bounded test.
    private static final int PUMP_LIMIT = 8000;

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-disk-catalog")
    public void diskCatalogMeasuresUnregisteredNestedSourcesWithoutPublishing(TestContext context) {
        context.runAtTick(2, () -> {
            try {
                MinecraftServer server = context.getWorld().getServer();
                Identifier parent = Identifier.of("wathe", "unmapped_" + RUN);
                Identifier nested = Identifier.of("wathe", parent.getPath() + "/nested");
                Path parentDir = worldDir(server, parent);
                Path nestedDir = worldDir(server, nested);
                Files.createDirectories(parentDir.resolve("data"));
                Files.createDirectories(nestedDir.resolve("data"));
                Files.write(parentDir.resolve("data/unknown.bin"), new byte[]{1, 2, 3});
                Files.write(nestedDir.resolve("data/unknown.bin"), new byte[]{4, 5, 6, 7, 8});
                awaitDiskCatalog(context, SourceMapRetirement.catalog(server), 0, rows -> {
                    var parentRow = rows.stream().filter(row -> row.map().equals(parent)).findFirst().orElseThrow();
                    var nestedRow = rows.stream().filter(row -> row.map().equals(nested)).findFirst().orElseThrow();
                    context.assertTrue(parentRow.bytes() == 3 && parentRow.files() == 1,
                            "the parent source counts only its own bytes, never the nested map twice");
                    context.assertTrue(nestedRow.bytes() == 5 && nestedRow.files() == 1,
                            "the nested logical id has its own exact byte and file measurement");
                    context.assertTrue(!parentRow.hasTemplate() && !parentRow.retired() && !parentRow.loaded()
                                    && !nestedRow.hasTemplate() && !nestedRow.retired() && !nestedRow.loaded(),
                            "unmapped disk sources remain unconverted and unloaded");
                    context.assertTrue(dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getMap(parent) == null
                                    && dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getMap(nested) == null,
                            "disk discovery never registers extra gameplay maps");
                    context.assertTrue(Files.isRegularFile(parentDir.resolve("data/unknown.bin"))
                                    && Files.isRegularFile(nestedDir.resolve("data/unknown.bin")),
                            "the inventory preserves every original file");
                    context.complete();
                });
            } catch (Throwable failure) { crash(context, failure); }
        });
    }

    private static void awaitDiskCatalog(TestContext context,
            CompletableFuture<java.util.List<SourceMapRetirement.SourceInfo>> future, int waited,
            java.util.function.Consumer<java.util.List<SourceMapRetirement.SourceInfo>> then) {
        context.assertTrue(waited < PUMP_LIMIT - 20, "the directory inventory never completed");
        if (future.isDone()) {
            try { then.accept(future.join()); } catch (Throwable failure) { crash(context, failure); }
            return;
        }
        java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
        context.waitAndRun(1, () -> awaitDiskCatalog(context, future, waited + 1, then));
    }
    private static NbtCompound chunkTag(int x, int z) {
        NbtCompound tag = new NbtCompound();
        tag.putInt("xPos", x);
        tag.putInt("zPos", z);
        tag.putString("Status", "minecraft:full");
        net.minecraft.nbt.NbtHelper.putDataVersion(tag, SharedConstants.getGameVersion().getSaveVersion().getId());
        return tag;
    }

    private static void crash(TestContext context, Throwable failure) {
        throw new GameTestException("retirement regression crashed: " + failure);
    }

    /**
     * Builds one template into the staging store: flat dimension options, a configured absolute
     * spawn inside chunk (0,0), region/entities/poi entries for chunks (0,0) and (1,1), and one
     * data asset. {@code skipSpawnChunk} drops the (0,0) region entry so the spawn chunk cannot
     * read — the mechanical probe-failure trigger.
     */
    private static void writeTemplate(MinecraftServer server, SlimeTemplateStore store, String mapId,
                                      boolean skipSpawnChunk) throws Exception {
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.putLong("Seed", server.getSaveProperties().getGeneratorOptions().getSeed());
        var biome = server.getRegistryManager().get(RegistryKeys.BIOME).getEntry(BiomeKeys.PLAINS).orElseThrow();
        var flat = new FlatChunkGeneratorConfig(Optional.of(RegistryEntryList.<StructureSet>of()), biome, java.util.List.of());
        flat.getLayers().clear();
        flat.updateLayerBlocks();
        var type = server.getRegistryManager().get(RegistryKeys.DIMENSION_TYPE).getEntry(DimensionTypes.OVERWORLD).orElseThrow();
        metadata.put("DimensionOptions", DimensionOptions.CODEC.encodeStart(
                server.getRegistryManager().getOps(NbtOps.INSTANCE),
                new DimensionOptions(type, new FlatChunkGenerator(flat))).getOrThrow());
        metadata.put("Properties", new NbtCompound());
        NbtCompound variables = new NbtCompound();
        variables.putDouble("spawnPosX", 8.5);
        variables.putDouble("spawnPosY", 4.0);
        variables.putDouble("spawnPosZ", 8.5);
        variables.putDouble("spectatorSpawnPosX", 8.5);
        variables.putDouble("spectatorSpawnPosY", 8.0);
        variables.putDouble("spectatorSpawnPosZ", 8.5);
        for (String axis : java.util.List.of("X", "Y", "Z")) {
            variables.putDouble("playAreaMin" + axis, 0);
            variables.putDouble("playAreaMax" + axis, 32);
        }
        metadata.put("MapVariables", variables);
        NbtCompound assetPaths = new NbtCompound();
        assetPaths.putString("assets/data/idcounts.dat", "data/idcounts.dat");
        metadata.put("AssetPaths", assetPaths);
        try (SlimeTemplateStore.Writer writer = store.beginNew(mapId)) {
            for (int x = 0; x <= 1; x++) {
                if (skipSpawnChunk && x == 0) {
                    continue;
                }
                for (String channel : SlimeChunkIo.CHANNELS) {
                    writer.put(channel + "/" + x + "." + x + ".nbt", SlimeNbt.encode(chunkTag(x, x)));
                }
            }
            if (skipSpawnChunk) {
                // The spawn-less variant still carries poi/entities for (0,0) so the region
                // channel stays provably incomplete rather than empty.
                writer.put("entities/0.0.nbt", SlimeNbt.encode(chunkTag(0, 0)));
            }
            writer.put("assets/data/idcounts.dat", new byte[]{5, 6, 7});
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.publish();
        }
    }

    /** Drops one template input at its importing location with the commit marker. */
    private static void stageImport(MinecraftServer server, SlimeTemplateStore stagingStore, String leaf)
            throws Exception {
        Path worldRoot = server.getSavePath(WorldSavePath.ROOT);
        Path importing = worldRoot.resolve("sparkdlc/slime-templates").resolve("wathe")
                .resolve(leaf + SlimeImportLayout.TEMPLATE_IMPORTING_SUFFIX);
        Files.createDirectories(importing.getParent());
        Files.copy(stagingStore.templatePath("wathe:" + leaf), importing);
        Files.writeString(SlimeImportLayout.readyMarker(importing), "");
    }

    /** Waits for one hot import to register: template inputs never materialize a world anymore. */
    private static void awaitImport(TestContext context, MinecraftServer server, Identifier map, int waited,
                                    Runnable then) {
        context.assertTrue(waited <= PUMP_LIMIT - 20, "the hot import never finished for " + map);
        SlimeMapImports.tick(server);
        if (dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getMap(map) != null) {
            then.run();
            return;
        }
        // GameTest ticks are unpaced: without yielding, thousands of back-to-back server-thread
        // ticks starve the import/retirement IO workers of real CPU time and the tick budget
        // expires long before the wall-clock work could ever finish.
        java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
        context.waitAndRun(1, () -> awaitImport(context, server, map, waited + 1, then));
    }

    /**
     * Materializes the imported template onto the dimension directory as a legacy Anvil payload —
     * the on-disk layout pre-migration servers carry. The retirement verification needs real
     * region files to classify; the world itself is never loaded for this.
     */
    private static void materializeLegacyPayload(MinecraftServer server, Identifier map) throws Exception {
        SlimeTemplateStore store = new SlimeTemplateStore(
                server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
        Path dir = worldDir(server, map);
        try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
            NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
            String levelName = ((SlimeServerAccessor) server).sparkdlc$getSession().getDirectoryName();
            dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceWorldIO.materializeTemplate(
                    archive, metadata, levelName, RegistryKey.of(RegistryKeys.WORLD, map), dir, map.toString());
        }
    }

    /**
     * Records the payload on disk as what the template was captured from, the way a real capture
     * does it: one row per source file (size, SHA-256, content digest) in the template's
     * {@code source-manifest.nbt}. A template input carries no such record by itself, and a source
     * nobody can compare is deleted only under its own confirmation phrase; the fixtures that
     * retire with the plain map id are the ones whose source is provably what was captured.
     * 把磁盘上的载荷登记为模板取材时的状态，做法与真实捕获相同：模板的 {@code source-manifest.nbt} 里每个源文件一行
     * （大小、SHA-256、内容摘要）。模板输入自身不带这份记录，而无从比对的源只能凭专用确认语删除；
     * 用纯地图 id 退役的那些 fixture，其源必须可证明就是被捕获的内容。
     */
    private static void recordCapturedSource(MinecraftServer server, Identifier map) throws Exception {
        Path dir = worldDir(server, map);
        SlimeSourceManifest.Builder manifest = new SlimeSourceManifest.Builder();
        java.util.List<Path> files;
        try (var walk = Files.walk(dir)) {
            files = walk.filter(path -> Files.isRegularFile(path)).sorted().toList();
        }
        for (Path file : files) {
            String relative = dir.relativize(file).toString().replace(java.io.File.separatorChar, '/');
            byte[] bytes = Files.readAllBytes(file);
            if (relative.startsWith("data/")) {
                SlimeSourceManifest.addDataFile(manifest, relative, bytes);
            } else {
                manifest.file(relative, bytes.length,
                        java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)),
                        relative.endsWith(".mca") ? SlimeSourceManifest.regionContent(file) : null);
            }
        }
        SlimeTemplateStore store = SlimeTemplateStore.shared(
                server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
        java.util.Map<String, byte[]> entries = new java.util.LinkedHashMap<>();
        try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
            for (String entry : archive.entries()) {
                entries.put(entry, archive.read(entry));
            }
        }
        entries.put(SlimeSourceManifest.ENTRY, manifest.encode(map.toString()));
        try (SlimeTemplateStore.Writer writer = store.begin(map.toString())) {
            for (var entry : entries.entrySet()) {
                writer.put(entry.getKey(), entry.getValue());
            }
            writer.publish();
        }
    }

    /** Rewrites one chunk record of the source payload through the native Anvil writer. */
    private static void writeSourceChunk(Identifier map, Path dir, ChunkPos position, NbtCompound tag) throws Exception {
        try (var storage = SlimeRegionStorageInvoker.sparkdlc$open(
                new StorageKey("gametest", RegistryKey.of(RegistryKeys.WORLD, map), "region"),
                dir.resolve("region"), false)) {
            ((SlimeRegionStorageInvoker) (Object) storage).sparkdlc$write(position, tag);
        }
    }

    /** Hot-imports one unique map end to end, then hands off to the test body. */
    private static void withImportedMap(TestContext context, String leaf, boolean skipSpawnChunk,
                                        java.util.function.BiConsumer<MinecraftServer, Identifier> body) {
        withImportedMap(context, leaf, skipSpawnChunk, true, body);
    }

    /** {@code recordSource} false leaves the template without a source record, as old templates are. */
    private static void withImportedMap(TestContext context, String leaf, boolean skipSpawnChunk, boolean recordSource,
                                        java.util.function.BiConsumer<MinecraftServer, Identifier> body) {
        MinecraftServer server = context.getWorld().getServer();
        Identifier map = Identifier.of("wathe", leaf);
        try {
            Path staging = Files.createTempDirectory("sparkdlc-retire-staging-");
            SlimeTemplateStore stagingStore = new SlimeTemplateStore(staging);
            writeTemplate(server, stagingStore, "wathe:" + leaf, skipSpawnChunk);
            stageImport(server, stagingStore, leaf);
        } catch (Throwable failure) {
            crash(context, failure);
            return;
        }
        context.runAtTick(context.getTick() + 2, () -> awaitImport(context, server, map, 0, () -> {
            // Registration must be world-less by design; then the fixture lays down the legacy
            // payload the retirement is supposed to clean up.
            context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD, map)) == null,
                    "a template import never materializes a source world anymore");
            try {
                if (!skipSpawnChunk) {
                    materializeLegacyPayload(server, map);
                } else {
                    // The probe-failure fixture still needs a payload directory to retire, but
                    // the same incomplete coverage the template carries.
                    materializeLegacyPayload(server, map);
                }
                if (recordSource) {
                    recordCapturedSource(server, map);
                }
            } catch (Throwable failure) {
                crash(context, failure);
                return;
            }
            body.accept(server, map);
        }));
    }

    private static void awaitInspection(TestContext context, CompletableFuture<SourceMapRetirement.Inspection> future,
                                        int waited, java.util.function.Consumer<SourceMapRetirement.Inspection> then) {
        context.assertTrue(waited <= PUMP_LIMIT - 20, "the retirement worker never answered");
        if (future.isDone()) {
            try {
                then.accept(future.join());
            } catch (Throwable failure) {
                crash(context, failure);
            }
            return;
        }
        // Same starvation guard as awaitImport: the verification worker and the server's own
        // execution queue need real time slices, not thousands of unpaced spin ticks.
        java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
        context.waitAndRun(1, () -> awaitInspection(context, future, waited + 1, then));
    }

    private static Path worldDir(MinecraftServer server, Identifier map) {
        return ((SlimeServerAccessor) server).sparkdlc$getSession()
                .getWorldDirectory(RegistryKey.of(RegistryKeys.WORLD, map)).toAbsolutePath().normalize();
    }

    // ---------------------------------------------------------------------------------------------
    // Explicit import scan: tallies, idempotency, readiness discipline
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-scan")
    public void explicitScanReportsTalliesAndNeverDuplicates(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        Path worldRoot = server.getSavePath(WorldSavePath.ROOT);
        context.runAtTick(2, () -> {
            try {
                Path unready = worldRoot.resolve("dimensions").resolve("wathe")
                        .resolve("scanunready_" + RUN + ".importing");
                Files.createDirectories(unready.resolve("region"));
                awaitScan(context, server, SlimeMapImports.requestScan(server), 0, tallies -> {
                    try {
                        context.assertTrue(tallies.queued() == 0 && tallies.failed() == 0,
                                "an unready input is invisible: nothing queued, nothing failed, got "
                                        + tallies.queued() + "/" + tallies.failed());
                        context.assertTrue(Files.isDirectory(unready.resolve("region"))
                                        && !Files.exists(SlimeImportLayout.failedMarker(unready)),
                                "an invisible input is never rejected either: no .failed note appears");
                        awaitScan(context, server, SlimeMapImports.requestScan(server), 0, again -> {
                            context.assertTrue(again != null, "repeated explicit scans complete instead of hanging");
                            context.complete();
                        });
                    } catch (Throwable failure) {
                        crash(context, failure);
                    }
                });
            } catch (Throwable failure) {
                crash(context, failure);
            }
        });
    }

    private static void awaitScan(TestContext context, MinecraftServer server,
                                  CompletableFuture<MapImportScanStatus> future, int waited,
                                  java.util.function.Consumer<MapImportScanStatus> then) {
        context.assertTrue(waited <= PUMP_LIMIT - 20, "the explicit scan never completed");
        if (future.isDone()) {
            try {
                then.accept(future.join());
            } catch (Throwable failure) {
                crash(context, failure);
            }
            return;
        }
        SlimeMapImports.tick(server);
        context.waitAndRun(1, () -> awaitScan(context, server, future, waited + 1, then));
    }

    /**
     * Waits until no scan or batch is in flight, so a staged input cannot slip into a scan that
     * was enumerated before the input existed — the request then provably sees it.
     */
    private static void awaitScannerIdle(TestContext context, MinecraftServer server, int waited, Runnable then) {
        context.assertTrue(waited <= 400, "the import scanner never idled");
        if (!SlimeMapImports.scanStatus(server).scanning()) {
            then.run();
            return;
        }
        SlimeMapImports.tick(server);
        context.waitAndRun(1, () -> awaitScannerIdle(context, server, waited + 1, then));
    }

    // ---------------------------------------------------------------------------------------------
    // Batch terminal semantics: real imported/failed counts with failure reasons
    // ---------------------------------------------------------------------------------------------

    /**
     * Publishes a structurally valid template that carries no metadata entry: it passes the scan,
     * enters the pipeline and fails terminally inside preparation — exactly the failure shape the
     * batch tallies must surface with its reason.
     */
    private static void writeMetadataLessTemplate(SlimeTemplateStore store, String mapId) throws Exception {
        try (SlimeTemplateStore.Writer writer = store.beginNew(mapId)) {
            writer.put("region/0.0.nbt", SlimeNbt.encode(chunkTag(0, 0)));
            writer.publish();
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-batch")
    public void scanBatchTracksTerminalOutcomes(TestContext context) {
        context.runAtTick(2, () -> {
            MinecraftServer server = context.getWorld().getServer();
            String good = "scangood_" + RUN;
            String bad = "scanbad_" + RUN;
            try {
                SlimeTemplateStore stagingStore = new SlimeTemplateStore(
                        Files.createTempDirectory("sparkdlc-batch-staging-"));
                writeTemplate(server, stagingStore, "wathe:" + good, false);
                writeMetadataLessTemplate(stagingStore, "wathe:" + bad);
                stageImport(server, stagingStore, good);
                stageImport(server, stagingStore, bad);
            } catch (Throwable failure) {
                crash(context, failure);
                return;
            }
            awaitScannerIdle(context, server, 0, () ->
                    awaitScan(context, server, SlimeMapImports.requestScan(server), 0, tallies -> {
                        try {
                            context.assertTrue(tallies.queued() == 2,
                                    "both committed inputs enter the pipeline, got " + tallies.queued());
                            context.assertTrue(tallies.imported() == 1,
                                    "exactly the sound input completes the pipeline, got " + tallies.imported());
                            context.assertTrue(tallies.failed() == 1,
                                    "exactly the metadata-less input fails terminally, got " + tallies.failed());
                            context.assertTrue(tallies.failures().stream()
                                                    .anyMatch(line -> line.contains("wathe:" + bad)
                                                            && line.contains("metadata")),
                                    "the failure line names the input and its reason: " + tallies.failures());
                            context.assertTrue(dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance()
                                            .getMap(Identifier.of("wathe", good)) != null,
                                    "the successful import is actually registered");
                            context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD,
                                            Identifier.of("wathe", good))) == null,
                                    "a template import never materializes a source world");
                            context.assertTrue(!SlimeMapImports.scanStatus(server).scanning(),
                                    "the scanner idles once the batch is settled");
                            secondScanPhase(context, server, good);
                        } catch (Throwable failure) {
                            crash(context, failure);
                        }
                    }));
        });
    }

    /** A duplicate input of an already-imported id is a safe no-op: queued, imported and failed all zero. */
    private static void secondScanPhase(TestContext context, MinecraftServer server, String good) {
        try {
            SlimeTemplateStore stagingStore = new SlimeTemplateStore(
                    Files.createTempDirectory("sparkdlc-batch-duplicate-"));
            writeTemplate(server, stagingStore, "wathe:" + good, false);
            stageImport(server, stagingStore, good);
        } catch (Throwable failure) {
            crash(context, failure);
            return;
        }
        awaitScannerIdle(context, server, 0, () ->
                awaitScan(context, server, SlimeMapImports.requestScan(server), 0, tallies -> {
                    context.assertTrue(tallies.queued() == 0,
                            "a duplicate input never re-enters the pipeline, got " + tallies.queued());
                    context.assertTrue(tallies.imported() == 0,
                            "a duplicate input is no success, got " + tallies.imported());
                    context.assertTrue(tallies.failed() == 0,
                            "a duplicate input is no failure either — safe no-op, got " + tallies.failed());
                    context.assertTrue(tallies.failures().isEmpty(),
                            "no failure lines for deliberate no-ops: " + tallies.failures());
                    context.complete();
                }));
    }

    // ---------------------------------------------------------------------------------------------
    // Full lifecycle: probe-verified retirement on a real hot-imported source
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-lifecycle")
    public void retirementLifecycleReclaimsOnlyCoveredPayload(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "retire_" + RUN, false, (server, map) -> {
            try {
                Path dir = worldDir(server, map);
                Files.write(dir.resolve("data").resolve("unmapped.dat"), new byte[]{2, 2});
                byte[] baseline;
                SlimeTemplateStore store = new SlimeTemplateStore(
                        server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
                try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
                    baseline = archive.read("region/0.0.nbt");
                }
                awaitInspection(context, SourceMapRetirement.inspect(server, map), 0, inspection -> {
                    try {
                        context.assertTrue(inspection.templateVerified(),
                                "the template verifies: " + inspection.failure());
                        context.assertTrue(inspection.blocking().isEmpty(),
                                "a quiet imported map has no blocking reasons: " + inspection.blocking());
                        context.assertTrue(inspection.probe() != null && inspection.probe().ok(),
                                "the runtime probe passes on a real imported map: "
                                        + (inspection.probe() == null ? "no probe" : inspection.probe().detail()));
                        context.assertTrue(inspection.probe().chunksVerified() > 0,
                                "the spawn chunk actually read through template-backed storage");
                        context.assertTrue(inspection.revision() != null && !inspection.revision().isEmpty(),
                                "the evidence is pinned to a template revision");
                        context.assertTrue(inspection.deletableFiles() >= 2,
                                "region file and data asset are reclaimable, got " + inspection.deletableFiles());
                        context.assertTrue(inspection.notes().stream().anyMatch(n -> n.contains("unmapped.dat")),
                                "the unmapped data file is reported, got " + inspection.notes());
                        schedulePhase(context, server, map, dir, baseline);
                    } catch (Throwable failure) {
                        crash(context, failure);
                    }
                });
            } catch (Throwable failure) {
                crash(context, failure);
            }
        }));
    }

    private static void schedulePhase(TestContext context, MinecraftServer server, Identifier map,
                                      Path dir, byte[] baseline) {
        CompletableFuture<SourceMapRetirement.Inspection> wrong =
                SourceMapRetirement.schedule(server, map, "not-the-map-id");
        context.assertTrue(wrong.isCompletedExceptionally(),
                "a wrong confirmation refuses before any work starts");
        context.assertTrue(SourceMapRetirement.jobs(server).stream().noneMatch(job -> job.map().equals(map)),
                "a refused confirmation persists no job");

        awaitInspection(context, SourceMapRetirement.schedule(server, map, map.toString()), 0, inspection -> {
            try {
                context.assertTrue(inspection.failure() == null && inspection.blocking().isEmpty(),
                        "scheduling verifies clean: " + inspection.failure() + " " + inspection.blocking());
                SourceMapRetirement.Job job = SourceMapRetirement.jobs(server).stream()
                        .filter(candidate -> candidate.map().equals(map)).findFirst().orElse(null);
                context.assertTrue(job != null && job.state() == SourceMapRetirement.JobState.PENDING,
                        "the confirmed job persists as pending");
                context.assertTrue(job != null && job.revision().equals(inspection.revision()),
                        "the job pins the probed template revision");
                context.assertTrue(job != null && !job.manifest().isEmpty(),
                        "the job carries the hashed deletion manifest");
                context.assertTrue(Files.exists(dir.resolve("region").resolve("r.0.0.mca")),
                        "scheduling never deletes online: the payload is still intact");

                // The safe point: revision re-verified, coverage re-verified, manifest re-checked.
                SourceMapRetirement.executePendingPostShutdown(server);
                context.assertFalse(Files.exists(dir.resolve("region").resolve("r.0.0.mca")),
                        "the covered region file is reclaimed at the safe point");
                context.assertFalse(Files.exists(dir.resolve("data").resolve("idcounts.dat")),
                        "the mapped data asset is reclaimed");
                context.assertTrue(Files.exists(dir.resolve("data").resolve("unmapped.dat")),
                        "unmapped mod data is preserved");
                // The controlled settlement: the crash-protection marker retires with the durable
                // tombstone, implementation residue goes away, and only the unowned data file holds
                // the directory chain in place. isRetired reading true afterwards is precisely the
                // proof that the registry record — not the marker file — is the tombstone now.
                context.assertFalse(Files.exists(dir.resolve(SourceMapRetirement.RETIRED_MARKER)),
                        "the retired marker settles once the durable job record carries the truth");
                context.assertTrue(Files.isDirectory(dir),
                        "the dimension directory survives only because unowned data still lives inside");
                context.assertTrue(SourceMapRetirement.isRetired(server, map), "the source reads as retired");
                context.assertTrue(SourceMapRetirement.captureForbidden(server, map),
                        "capturing the retired source is forbidden");

                // Idempotency: repeating the safe point over the retired source changes nothing.
                SourceMapRetirement.executePendingPostShutdown(server);
                context.assertTrue(SourceMapRetirement.jobs(server).stream()
                                .noneMatch(candidate -> candidate.map().equals(map)
                                        && candidate.state() == SourceMapRetirement.JobState.FAILED),
                        "repeated execution never degrades into failure");

                // The template never depended on the source files.
                SlimeTemplateStore store = new SlimeTemplateStore(
                        server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
                try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
                    byte[] after = archive.read("region/0.0.nbt");
                    context.assertTrue(java.util.Arrays.equals(baseline, after),
                            "the template reads back byte-identical with the source payload gone");
                }
                restartSimulationPhase(context, server, map, dir);
            } catch (Throwable failure) {
                crash(context, failure);
            }
        });
    }

    /**
     * Simulates the import module's restart after retirement: the catalog reloads and recovery
     * must restore the registration by pure identity — never recreate a source world, never
     * re-materialize the payload. Matches and editors boot template copies on demand.
     */
    private static void restartSimulationPhase(TestContext context, MinecraftServer server, Identifier map, Path dir) {
        try {
            SlimeMapImports.clear(server);
            SlimeMapImports.start(server, new SlimeTemplateStore(
                    server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates")));
        } catch (Throwable failure) {
            crash(context, failure);
            return;
        }
        // Recovery runs inside the import tick; give it the same starvation-guarded pump as an import.
        awaitRecovery(context, server, map, 0, () -> {
            try {
                context.assertTrue(!Files.exists(dir.resolve("region").resolve("r.0.0.mca")),
                        "recovery never re-materializes the retired payload");
                context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD, map)) == null,
                        "recovery never recreates the source world of a templated or retired map");
                context.assertTrue(dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getMap(map) != null,
                        "the retired import still re-registers into the map registry by identity");
                context.assertTrue(SourceMapRetirement.isRetired(server, map),
                        "the source still reads as retired after recovery");
                // And the registration is not decorative: a fresh copy boots with no source world.
                SlimeTemplateStore store = new SlimeTemplateStore(
                        server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
                try {
                    SlimeTemplateStore.Archive archive = store.open(map.toString());
                    dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld copy = null;
                    try {
                        copy = dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.create(
                                server, RegistryKey.of(RegistryKeys.WORLD, map), archive);
                        context.assertTrue(copy.world() != null,
                                "a match copy boots for the re-registered map with no source world in existence");
                    } finally {
                        if (copy != null) copy.close();
                        else archive.close();
                    }
                } catch (Throwable failure) {
                    crash(context, failure);
                    return;
                }
                context.complete();
            } catch (Throwable failure) {
                crash(context, failure);
            }
        });
    }

    /**
     * Pumps the import pipeline through a fixed number of ticks: the registration was never
     * removed, so existence cannot witness recovery — the point is giving recovery its window
     * and then proving it created nothing.
     */
    private static void awaitRecovery(TestContext context, MinecraftServer server, Identifier map, int waited,
                                      Runnable then) {
        if (waited >= 12) {
            then.run();
            return;
        }
        SlimeMapImports.tick(server);
        java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
        context.waitAndRun(1, () -> awaitRecovery(context, server, map, waited + 1, then));
    }

    // ---------------------------------------------------------------------------------------------
    // Mechanical probe failure: a template whose spawn chunk does not read never schedules
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-probe")
    public void probeFailureBlocksRetirement(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "probebad_" + RUN, true, (server, map) -> {
            awaitInspection(context, SourceMapRetirement.inspect(server, map), 0, inspection -> {
                try {
                    context.assertTrue(inspection.templateVerified(),
                            "the template itself verifies (it is complete, just spawn-less): " + inspection.failure());
                    context.assertTrue(inspection.probe() != null && !inspection.probe().ok(),
                            "the probe must fail when the spawn chunk does not read");
                    context.assertTrue(inspection.blocking().stream().anyMatch(r -> r.startsWith("runtime_probe_failed:")),
                            "the probe failure becomes a blocking reason: " + inspection.blocking());
                    awaitInspection(context, SourceMapRetirement.schedule(server, map, map.toString()), 0, scheduled -> {
                        context.assertTrue(scheduled.blocking().stream().anyMatch(r -> r.startsWith("runtime_probe_failed:")),
                                "scheduling re-runs the probe and blocks again");
                        context.assertTrue(SourceMapRetirement.jobs(server).stream().noneMatch(job -> job.map().equals(map)),
                                "a probe-failed retirement never persists a job");
                        context.complete();
                    });
                } catch (Throwable failure) {
                    crash(context, failure);
                }
            });
        }));
    }

    // ---------------------------------------------------------------------------------------------
    // Manifest drift: files changed after scheduling refuse execution and survive
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-drift")
    public void manifestDriftFailsJobAndPreservesFiles(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "drift_" + RUN, false, (server, map) -> {
            awaitInspection(context, SourceMapRetirement.schedule(server, map, map.toString()), 0, inspection -> {
                try {
                    context.assertTrue(inspection.blocking().isEmpty() && inspection.failure() == null,
                            "scheduling verifies clean before the drift: " + inspection.blocking());
                    context.assertTrue(SourceMapRetirement.jobs(server).stream()
                                    .anyMatch(job -> job.map().equals(map) && job.state() == SourceMapRetirement.JobState.PENDING),
                            "the job persists before the drift");
                    Path dir = worldDir(server, map);
                    Path regionFile = dir.resolve("region").resolve("r.0.0.mca");
                    // A rewrite can preserve both metadata fields; deletion must compare actual bytes.
                    var previousTime = Files.getLastModifiedTime(regionFile);
                    byte[] changed = Files.readAllBytes(regionFile);
                    changed[changed.length - 1] ^= 0x5A;
                    Files.write(regionFile, changed);
                    Files.setLastModifiedTime(regionFile, previousTime);
                    SourceMapRetirement.executePendingPostShutdown(server);
                    context.assertTrue(Files.exists(regionFile),
                            "drifted files are preserved: execution refuses the deletion");
                    context.assertTrue(Files.exists(dir.resolve("data").resolve("idcounts.dat")),
                            "even drift-free files survive a failed job: nothing deletes partially");
                    SourceMapRetirement.Job job = SourceMapRetirement.jobs(server).stream()
                            .filter(candidate -> candidate.map().equals(map)).findFirst().orElse(null);
                    context.assertTrue(job != null && job.state() == SourceMapRetirement.JobState.FAILED,
                            "the job is marked failed");
                    context.assertTrue(job != null && job.failure() != null && job.failure().contains("drifted"),
                            "the failure names the drift: " + (job == null ? null : job.failure()));
                    context.assertTrue(!Files.exists(dir.resolve(SourceMapRetirement.RETIRED_MARKER)),
                            "a failed job never writes the retired marker");
                    context.assertTrue(!SourceMapRetirement.isRetired(server, map),
                            "a failed retirement does not read as retired");
                    context.assertTrue(SourceMapRetirement.captureForbidden(server, map),
                            "a partially verified source still forbids capture");
                    context.complete();
                } catch (Throwable failure) {
                    crash(context, failure);
                }
            });
        }));
    }

    // ---------------------------------------------------------------------------------------------
    // Registry durability: the on-disk document carries every job, independent across entries
    // ---------------------------------------------------------------------------------------------

    /**
     * Two independently scheduled jobs must both land inside the gzip document on disk — map,
     * state, revision and every manifest entry — and survive an in-memory cache wipe exactly as a
     * restart would. This is the regression of the Entries serialization: reading the actual
     * bytes the mod wrote, not the in-memory registry.
     * 两个独立排定的任务都必须真实落入磁盘压缩文档——地图、状态、revision 与全部 manifest 条目——
     * 并像重启一样经受住内存缓存清空。这是 Entries 序列化的回归：读取模组真实写出的字节，而非内存注册表。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-durability")
    public void scheduledJobsPersistDurablyAndIndependently(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "duralpha_" + RUN, false, (server, mapA) -> {
            withImportedMap(context, "durbeta_" + RUN, false, (serverB, mapB) -> {
                awaitInspection(context, SourceMapRetirement.schedule(server, mapA, mapA.toString()), 0, inspectionA -> {
                    awaitInspection(context, SourceMapRetirement.schedule(server, mapB, mapB.toString()), 0, inspectionB -> {
                        try {
                            context.assertTrue(inspectionA.blocking().isEmpty() && inspectionA.failure() == null,
                                    "first scheduling verifies clean: " + inspectionA.blocking() + " " + inspectionA.failure());
                            context.assertTrue(inspectionB.blocking().isEmpty() && inspectionB.failure() == null,
                                    "second scheduling verifies clean: " + inspectionB.blocking() + " " + inspectionB.failure());
                            Path registryFile = server.getSavePath(WorldSavePath.ROOT)
                                    .resolve(SourceMapRetirement.REGISTRY_FILE);
                            context.assertTrue(Files.isRegularFile(registryFile),
                                    "the registry document exists on disk");
                            NbtCompound document = net.minecraft.nbt.NbtIo.readCompressed(registryFile,
                                    net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
                            context.assertTrue(document != null, "the registry document is valid compressed NBT");
                            net.minecraft.nbt.NbtList entries = document.getList("Entries",
                                    net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
                            context.assertTrue(entries.size() >= 2,
                                    "the on-disk document carries at least the two fresh entries, got " + entries.size());
                            assertDiskEntry(context, document, mapA, inspectionA.revision());
                            assertDiskEntry(context, document, mapB, inspectionB.revision());
                            // Wipe the in-memory cache: the next read must come from the bytes alone.
                            SourceMapRetirement.resetForTests();
                            java.util.List<SourceMapRetirement.Job> reloaded = SourceMapRetirement.jobs(server);
                            SourceMapRetirement.Job first = reloaded.stream()
                                    .filter(job -> job.map().equals(mapA)).findFirst().orElse(null);
                            SourceMapRetirement.Job second = reloaded.stream()
                                    .filter(job -> job.map().equals(mapB)).findFirst().orElse(null);
                            context.assertTrue(first != null && first.state() == SourceMapRetirement.JobState.PENDING,
                                    "the first job reloads from disk as pending");
                            context.assertTrue(second != null && second.state() == SourceMapRetirement.JobState.PENDING,
                                    "the second job reloads from disk as pending — entries are independent");
                            context.assertTrue(first != null && first.revision().equals(inspectionA.revision()),
                                    "the first reloaded job pins its own revision");
                            context.assertTrue(second != null && second.revision().equals(inspectionB.revision()),
                                    "the second reloaded job pins its own revision");
                            context.assertTrue(first != null && !first.manifest().isEmpty()
                                            && first.manifest().stream().allMatch(entry -> entry.sha256().length() == 64),
                                    "the first manifest survives the reload with real SHA-256 hashes");
                            context.assertTrue(second != null && !second.manifest().isEmpty()
                                            && second.manifest().stream().allMatch(entry -> entry.sha256().length() == 64),
                                    "the second manifest survives the reload with real SHA-256 hashes");
                            context.complete();
                        } catch (Throwable failure) {
                            crash(context, failure);
                        }
                    });
                });
            });
        }));
    }

    /** Asserts one job's row in the decoded registry document: identity, state, revision, manifest. */
    private static void assertDiskEntry(TestContext context, NbtCompound document, Identifier map, String revision) {
        net.minecraft.nbt.NbtList entries = document.getList("Entries", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
        NbtCompound row = null;
        for (int i = 0; i < entries.size(); i++) {
            NbtCompound candidate = entries.getCompound(i);
            if (map.toString().equals(candidate.getString("Map"))) {
                row = candidate;
                break;
            }
        }
        context.assertTrue(row != null, "the on-disk document carries an entry for " + map);
        if (row == null) {
            return;
        }
        context.assertTrue("PENDING".equals(row.getString("State")),
                "the disk entry of " + map + " is pending, got " + row.getString("State"));
        context.assertTrue(revision.equals(row.getString("Revision")),
                "the disk entry of " + map + " pins the probed revision");
        context.assertTrue(!row.getList("Manifest", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).isEmpty(),
                "the disk entry of " + map + " carries the hashed deletion manifest");
    }

    // ---------------------------------------------------------------------------------------------
    // Online immediate retirement: no restart needed, logical world restored in place
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-online")
    public void retireNowReclaimsOnlineAndTheDimensionStaysGone(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "online_" + RUN, false, (server, map) -> {
            try {
                Path dir = worldDir(server, map);
                Files.write(dir.resolve("data").resolve("unmapped.dat"), new byte[]{2, 2});
                Files.write(dir.resolve("level.dat"), new byte[]{9, 8, 7});
                Files.setLastModifiedTime(dir.resolve("level.dat"),
                        java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() + 60_000));
                SlimeTemplateStore store = new SlimeTemplateStore(
                        server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
                byte[] baseline;
                try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
                    baseline = archive.read("region/0.0.nbt");
                }
                // Stage the legacy situation: a live source world object and a live match copy
                // that predates the retirement. The new contract under test: the world closes
                // and never comes back, while the copy — object identity included — survives.
                RegistryKey<World> worldKey = RegistryKey.of(RegistryKeys.WORLD, map);
                DimensionOptions options = new DimensionOptions(
                        server.getRegistryManager().get(RegistryKeys.DIMENSION_TYPE)
                                .getEntry(DimensionTypes.OVERWORLD).orElseThrow(),
                        new FlatChunkGenerator(new FlatChunkGeneratorConfig(
                                Optional.of(RegistryEntryList.of()),
                                server.getRegistryManager().get(RegistryKeys.BIOME).getEntry(BiomeKeys.PLAINS).orElseThrow(),
                                java.util.List.of())));
                ServerWorld legacy = SlimeMapImports.createSourceWorld(server, worldKey, options, null, null);
                context.assertTrue(server.getWorld(worldKey) == legacy, "the legacy source world is loaded");
                SlimeTemplateStore.Archive preArchive = store.open(map.toString());
                dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld survivingCopy =
                        dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.create(server, worldKey, preArchive);
                CompletableFuture<SourceMapRetirement.Inspection> wrong =
                        SourceMapRetirement.retireNow(server, map, "wrong-confirmation");
                context.assertTrue(wrong.isCompletedExceptionally(),
                        "a wrong confirmation refuses before any work starts");
                context.assertTrue(server.getWorld(worldKey) == legacy,
                        "a refused confirmation never touches the live world");
                awaitInspection(context, SourceMapRetirement.retireNow(server, map, map.toString()), 0, inspection -> {
                    try {
                        context.assertTrue(inspection.failure() == null,
                                "the online retirement reports no failure: " + inspection.failure());
                        context.assertTrue(inspection.blocking().isEmpty(),
                                "a live template copy must not block the retirement: " + inspection.blocking());
                        context.assertTrue(inspection.alreadyRetired(),
                                "the completed online retirement reports retired=true");
                        context.assertTrue(inspection.deletableFiles() >= 2,
                                "the true reclaimed count is at least the region file and the data asset, got "
                                        + inspection.deletableFiles());
                        context.assertTrue(inspection.deletableBytes() > 0,
                                "the true reclaimed bytes are reported");
                        // The payload is gone online — no restart happened anywhere in this test.
                        context.assertFalse(Files.exists(dir.resolve("region").resolve("r.0.0.mca")),
                                "the covered region file is deleted online");
                        context.assertFalse(Files.exists(dir.resolve("data").resolve("idcounts.dat")),
                                "the mapped data asset is deleted online");
                        context.assertTrue(Files.exists(dir.resolve("data").resolve("unmapped.dat")),
                                "unmapped mod data is preserved");
                        context.assertTrue(Files.isRegularFile(dir.resolve("level.dat"))
                                        && java.util.Arrays.equals(Files.readAllBytes(dir.resolve("level.dat")), new byte[]{9, 8, 7}),
                                "a recently written foreign level.dat is not implementation-owned scaffolding");
                        // The controlled settlement ran inline: the marker is gone because the
                        // durable job record is the tombstone now, and only the unowned data file
                        // still holds the directory chain in place.
                        context.assertFalse(Files.exists(dir.resolve(SourceMapRetirement.RETIRED_MARKER)),
                                "the retired marker settles once the durable job record carries the truth");
                        context.assertTrue(Files.isDirectory(dir),
                                "the dimension directory survives only because unowned data still lives inside");
                        SourceMapRetirement.Job job = SourceMapRetirement.jobs(server).stream()
                                .filter(candidate -> candidate.map().equals(map)).findFirst().orElse(null);
                        context.assertTrue(job != null && job.state() == SourceMapRetirement.JobState.RETIRED,
                                "the job completes as retired");
                        context.assertTrue(job != null && job.deletedFiles() == inspection.deletableFiles()
                                        && job.deletedBytes() == inspection.deletableBytes(),
                                "the persisted job carries exactly the reported true counts");
                        context.assertTrue(SourceMapRetirement.isRetired(server, map), "the source reads as retired");
                        context.assertTrue(SourceMapRetirement.captureForbidden(server, map),
                                "capturing the retired source is forbidden");
                        context.assertTrue(!SourceMapRetirement.maintenanceActive(server, map),
                                "the maintenance lock released after completion");
                        // The defining new-semantics assertions: the dimension is gone and stays
                        // gone, and the pre-existing copy is the same live object, still reading.
                        context.assertTrue(server.getWorld(worldKey) == null,
                                "the retired dimension is never recreated — the world object is gone");
                        context.assertTrue(survivingCopy.world().getServer() == server
                                        && dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld
                                        .find(survivingCopy.world()) == survivingCopy,
                                "the pre-existing match copy survives the retirement as the same object");
                        SlimeChunkIo.ChunkStorage surviving = SlimeChunkIo.find(survivingCopy.directory().resolve("region"));
                        context.assertTrue(surviving != null && surviving.read(new ChunkPos(0, 0)) != null,
                                "the surviving copy still reads its chunks through the template after deletion");
                        // The startup hook: a retired or templated id never boots a source world
                        // again; template-less and vanilla ids are untouched.
                        context.assertTrue(SourceMapRetirement.skipSourceWorldCreation(server, map),
                                "a retired templated map never boots a source world at startup");
                        context.assertTrue(!SourceMapRetirement.skipSourceWorldCreation(server,
                                        Identifier.of("wathe", "never-templated-" + RUN)),
                                "a template-less id is never skipped by the startup hook");
                        context.assertTrue(!SourceMapRetirement.skipSourceWorldCreation(server, World.OVERWORLD.getValue()),
                                "the vanilla overworld is never skipped");
                        // The template never depended on the source files.
                        SlimeTemplateStore verification = new SlimeTemplateStore(
                                server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
                        try (SlimeTemplateStore.Archive archive = verification.open(map.toString())) {
                            context.assertTrue(java.util.Arrays.equals(baseline, archive.read("region/0.0.nbt")),
                                    "the template reads back byte-identical with the source payload gone");
                        }
                        survivingCopy.close();
                        onlineCopyPhase(context, server, map, worldKey, dir);
                    } catch (Throwable failure) {
                        try {
                            survivingCopy.close();
                        } catch (Throwable closeFailure) {
                            failure.addSuppressed(closeFailure);
                        }
                        crash(context, failure);
                    }
                });
            } catch (Throwable failure) {
                crash(context, failure);
            }
        }));
    }

    /**
     * After the online retirement: a template copy must still create and read with no source
     * world existing at all, and an idempotent retry must settle with honest zero counts — the
     * original reclamation belongs to the first run and must never double-count.
     */
    private static void onlineCopyPhase(TestContext context, MinecraftServer server, Identifier map,
                                        RegistryKey<World> worldKey, Path dir) {
        SlimeTemplateStore store = new SlimeTemplateStore(
                server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
        try {
            SlimeTemplateStore.Archive archive = store.open(map.toString());
            dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld copy = null;
            try {
                copy = dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.create(server, worldKey, archive);
                SlimeChunkIo.ChunkStorage storage = SlimeChunkIo.find(copy.directory().resolve("region"));
                context.assertTrue(storage != null && storage.read(new ChunkPos(0, 0)) != null,
                        "a match copy of the retired map reads its spawn chunk through the template"
                                + " with no source world existing");
                context.assertTrue(copy.sourceKey().equals(worldKey),
                        "the copy's logical identity is the retired key itself");
            } finally {
                if (copy != null) {
                    copy.close();
                } else {
                    archive.close();
                }
            }
        } catch (Throwable failure) {
            crash(context, failure);
            return;
        }
        awaitInspection(context, SourceMapRetirement.retireNow(server, map, map.toString()), 0, retry -> {
            try {
                context.assertTrue(retry.alreadyRetired() && retry.failure() == null && retry.blocking().isEmpty(),
                        "an idempotent retry settles as a retired success: " + retry.failure() + " " + retry.blocking());
                context.assertTrue(retry.notes().stream().anyMatch(note -> note.startsWith("already_retired:")),
                        "the retry reports itself as the no-op it is: " + retry.notes());
                context.assertTrue(retry.deletableFiles() == 0 && retry.deletableBytes() == 0,
                        "the retry honestly reports zero newly reclaimed files and bytes, got "
                                + retry.deletableFiles() + "/" + retry.deletableBytes());
                context.assertTrue(server.getWorld(worldKey) == null,
                        "the idempotent retry never recreates the dimension either");
                context.assertTrue(Files.exists(dir.resolve("data").resolve("unmapped.dat")),
                        "the kept content survives the retry untouched");
                context.complete();
            } catch (Throwable failure) {
                crash(context, failure);
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Occupancy inverted: template copies never block — real source-terrain readers still do
    // ---------------------------------------------------------------------------------------------

    /**
     * The user's core complaint, locked as a regression: a live match copy and a live editing
     * copy of the map must not block the cleanup of the source payload, because neither of them
     * ever reads or writes it. Both copies survive as the same objects with their storage
     * intact. What still blocks — captures reading the source and publications moving the
     * revision — is exercised by the pure blocking-reason unit tests.
     */
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-occupied")
    public void retireNowRunsWhileTemplateCopiesAreLive(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "occupied_" + RUN, false, (server, map) -> {
            SlimeTemplateStore store = new SlimeTemplateStore(
                    server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
            RegistryKey<World> worldKey = RegistryKey.of(RegistryKeys.WORLD, map);
            try {
                SlimeTemplateStore.Archive matchArchive = store.open(map.toString());
                dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld matchCopy =
                        dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.create(server, worldKey, matchArchive);
                SlimeTemplateStore.Archive editorArchive = store.open(map.toString());
                dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld editorCopy =
                        dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.createEditor(server, worldKey, editorArchive);
                awaitInspection(context, SourceMapRetirement.retireNow(server, map, map.toString()), 0, inspection -> {
                    try {
                        context.assertTrue(inspection.blocking().isEmpty() && inspection.failure() == null,
                                "live template copies never block the retirement: "
                                        + inspection.blocking() + " " + inspection.failure());
                        context.assertTrue(inspection.alreadyRetired(),
                                "the retirement completes with the copies live");
                        Path dir = worldDir(server, map);
                        context.assertTrue(SourceMapRetirement.isRetired(server, map),
                                "the payload was actually retired, not just unblocked");
                        // This fixture materialized only covered payload: the controlled
                        // settlement leaves nothing behind — no marker, no residue, no directory.
                        context.assertFalse(Files.exists(dir),
                                "a fully-covered retirement settles to the dimension directory not existing at all");
                        // Both copies survive as the same objects with working storage.
                        context.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld
                                        .find(matchCopy.world()) == matchCopy,
                                "the match copy survives as the same object");
                        context.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld
                                        .find(editorCopy.world()) == editorCopy,
                                "the editing copy survives as the same object");
                        context.assertTrue(server.getWorld(matchCopy.world().getRegistryKey()) == matchCopy.world(),
                                "the match copy's world is still registered and ticking");
                        SlimeChunkIo.ChunkStorage matchStorage = SlimeChunkIo.find(matchCopy.directory().resolve("region"));
                        context.assertTrue(matchStorage != null && matchStorage.read(new ChunkPos(0, 0)) != null,
                                "the match copy reads chunks after the source payload is gone");
                        SlimeChunkIo.ChunkStorage editorStorage = SlimeChunkIo.find(editorCopy.directory().resolve("region"));
                        context.assertTrue(editorStorage != null && editorStorage.read(new ChunkPos(0, 0)) != null,
                                "the editing copy reads chunks after the source payload is gone");
                        matchCopy.close();
                        editorCopy.close();
                        context.complete();
                    } catch (Throwable failure) {
                        try {
                            matchCopy.close();
                        } catch (Throwable closeFailure) {
                            failure.addSuppressed(closeFailure);
                        }
                        try {
                            editorCopy.close();
                        } catch (Throwable closeFailure) {
                            failure.addSuppressed(closeFailure);
                        }
                        crash(context, failure);
                    }
                });
            } catch (Throwable failure) {
                crash(context, failure);
            }
        }));
    }

    // ---------------------------------------------------------------------------------------------
    // Source comparison: a source edited after the capture, or one nobody can compare, is deleted
    // only under a confirmation that names the number of files
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-source-changed")
    public void sourceEditedAfterCaptureIsFlaggedAndNeedsItsOwnConfirmation(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "srcedit_" + RUN, false, (server, map) -> {
            Path dir = worldDir(server, map);
            Path regionFile = dir.resolve("region").resolve("r.0.0.mca");
            awaitInspection(context, SourceMapRetirement.inspect(server, map), 0, clean -> {
                try {
                    context.assertTrue(clean.source() != null
                                    && clean.source().state() == SlimeSourceManifest.State.VERIFIED && clean.source().files() == 0,
                            "an untouched source verifies against the capture record: " + clean.source());
                    context.assertTrue(clean.requiredConfirmation().equals(map.toString()),
                            "a verified source retires with the plain map id, got " + clean.requiredConfirmation());
                    context.assertTrue(clean.notes().stream().anyMatch(note -> note.startsWith("source_verified:")),
                            "the inspection says the source was compared: " + clean.notes());
                    // Rewriting a chunk with the content it already has moves sectors and stamps a
                    // new header time, as every save of a loaded world does. That is no edit.
                    writeSourceChunk(map, dir, new ChunkPos(1, 1), chunkTag(1, 1));
                    awaitInspection(context, SourceMapRetirement.inspect(server, map), 0, resaved -> {
                        try {
                            context.assertTrue(resaved.source() != null
                                            && resaved.source().state() == SlimeSourceManifest.State.VERIFIED,
                                    "a re-save without a content change is not reported as drift: " + resaved.notes());
                            NbtCompound edited = chunkTag(1, 1);
                            edited.putString("BuiltAfterCapture", "a wall nobody published");
                            writeSourceChunk(map, dir, new ChunkPos(1, 1), edited);
                            awaitInspection(context, SourceMapRetirement.inspect(server, map), 0,
                                    drifted -> changedSourcePhase(context, server, map, regionFile, drifted));
                        } catch (Throwable failure) {
                            crash(context, failure);
                        }
                    });
                } catch (Throwable failure) {
                    crash(context, failure);
                }
            });
        }));
    }

    /**
     * What a server writes on its own is no change to a map: the light of a chunk (computed on another thread, so a
     * chunk saved right after its blocks changed is saved again with other light), and chunks whose generation never
     * finished (started around every loaded area, written when they unload). Neither asks for an acknowledgement and
     * neither keeps a region file from being deleted. A block, or a finished chunk the capture never saw, still does.
     * 服务器自己写入的东西不算对地图的改动：区块的光照（在另一条线程上计算，所以方块刚改完就保存的区块会带着不同的光照再保存
     * 一次），以及生成从未完成的区块（在每片已加载区域周围启动，卸载时写盘）。两者都不需要确认，也都不会让区域文件免于删除。
     * 方块的改动，或捕获时不存在的已完成区块，仍然算。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-source-relit")
    public void relitAndUnfinishedChunksAreNoChangeToTheSource(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "srcrelit_" + RUN, false, (server, map) -> {
            Path dir = worldDir(server, map);
            Path knownRegion = dir.resolve("region").resolve("r.0.0.mca");
            Path newRegion = dir.resolve("region").resolve("r.1.1.mca");
            java.util.List<SourceStep> steps = new java.util.ArrayList<>();
            int[] recordedFiles = {0};
            // The record is taken of a chunk with blocks and half-computed light, as a capture right after a paste finds it.
            steps.add(new SourceStep(() -> {
                writeSourceChunk(map, dir, new ChunkPos(1, 1), litChunk(1, 1, "minecraft:stone", false));
                recordCapturedSource(server, map);
            }, recorded -> {
                context.assertTrue(recorded.source() != null && recorded.source().state() == SlimeSourceManifest.State.VERIFIED,
                        "the fixture source does not verify against the record just taken: " + recorded.source());
                recordedFiles[0] = recorded.deletableFiles();
                context.assertTrue(recordedFiles[0] > 0, "the fixture source has no file to delete");
            }));
            // The same blocks with finished light: other arrays, the flag set, a padding section that holds only light.
            steps.add(new SourceStep(() -> writeSourceChunk(map, dir, new ChunkPos(1, 1), litChunk(1, 1, "minecraft:stone", true)),
                    relit -> {
                        context.assertTrue(relit.source() != null && relit.source().state() == SlimeSourceManifest.State.VERIFIED
                                        && relit.requiredConfirmation().equals(map.toString()),
                                "a chunk saved again with recomputed light is reported as a changed source: " + relit.source());
                    }));
            // Unfinished chunks the capture never saw: one in a region file it recorded, one in a region file of its own.
            steps.add(new SourceStep(() -> {
                writeSourceChunk(map, dir, new ChunkPos(5, 5), unfinishedChunk(5, 5));
                writeSourceChunk(map, dir, new ChunkPos(40, 40), unfinishedChunk(40, 40));
            }, grown -> {
                context.assertTrue(Files.isRegularFile(newRegion), "the fixture wrote no new region file");
                context.assertTrue(grown.source() != null && grown.source().state() == SlimeSourceManifest.State.VERIFIED
                                && grown.requiredConfirmation().equals(map.toString()),
                        "chunks whose generation never finished are reported as a changed source: " + grown.source()
                                + " " + grown.notes());
                context.assertTrue(grown.blocking().isEmpty() && grown.deletableFiles() == recordedFiles[0] + 1,
                        "a region file is kept back because of an unfinished chunk: " + grown.deletableFiles()
                                + " deletable files, " + (recordedFiles[0] + 1) + " expected");
            }));
            // A block is content: the same chunk with another block in its palette.
            steps.add(new SourceStep(() -> writeSourceChunk(map, dir, new ChunkPos(1, 1), litChunk(1, 1, "minecraft:glass", true)),
                    built -> {
                        context.assertTrue(built.source() != null && built.source().state() == SlimeSourceManifest.State.CHANGED
                                        && built.source().examples().equals(java.util.List.of("region/r.0.0.mca")),
                                "a block changed after the capture is not reported: " + built.source());
                        context.assertTrue(built.requiredConfirmation().equals(map + " changed=1"),
                                "one changed file is not what the confirmation names: " + built.requiredConfirmation());
                    }));
            // So is a finished chunk the template has no copy of: its region file is kept and reported, never deleted.
            steps.add(new SourceStep(() -> {
                writeSourceChunk(map, dir, new ChunkPos(1, 1), litChunk(1, 1, "minecraft:stone", true));
                writeSourceChunk(map, dir, new ChunkPos(40, 40), chunkTag(40, 40));
            }, finished -> {
                context.assertTrue(finished.source() != null && finished.source().state() == SlimeSourceManifest.State.VERIFIED,
                        "putting the recorded block back does not verify again: " + finished.source());
                context.assertTrue(finished.deletableFiles() == recordedFiles[0],
                        "a finished chunk without a template entry does not keep its region file: "
                                + finished.deletableFiles() + " deletable files, " + recordedFiles[0] + " expected");
            }));
            // Back to unfinished chunks only: the plain map id retires the source, both region files included.
            steps.add(new SourceStep(() -> writeSourceChunk(map, dir, new ChunkPos(40, 40), unfinishedChunk(40, 40)), quiet -> {
                context.assertTrue(quiet.source() != null && quiet.source().state() == SlimeSourceManifest.State.VERIFIED
                                && quiet.requiredConfirmation().equals(map.toString())
                                && quiet.deletableFiles() == recordedFiles[0] + 1,
                        "the source does not verify once only unfinished chunks are new: " + quiet.source() + " " + quiet.notes());
                awaitInspection(context, SourceMapRetirement.retireNow(server, map, map.toString()), 0, done -> {
                    context.assertTrue(done.failure() == null && done.blocking().isEmpty() && done.alreadyRetired(),
                            "the plain map id does not retire the source: " + done.failure() + " " + done.blocking());
                    context.assertFalse(Files.exists(knownRegion) || Files.exists(newRegion),
                            "a region file holding only covered and unfinished chunks was left behind");
                    context.complete();
                });
            }));
            sourceSteps(context, server, map, steps.iterator());
        }));
    }

    @FunctionalInterface
    private interface SourceChange {
        void run() throws Exception;
    }

    /** One change to the source files on disk and what the inspection after it has to say. */
    private record SourceStep(SourceChange change, java.util.function.Consumer<SourceMapRetirement.Inspection> verdict) {
    }

    private static void sourceSteps(TestContext context, MinecraftServer server, Identifier map,
                                    java.util.Iterator<SourceStep> steps) {
        if (!steps.hasNext()) {
            return;
        }
        SourceStep step = steps.next();
        try {
            step.change().run();
        } catch (Throwable failure) {
            crash(context, failure);
            return;
        }
        awaitInspection(context, SourceMapRetirement.inspect(server, map), 0, inspection -> {
            step.verdict().accept(inspection);
            sourceSteps(context, server, map, steps);
        });
    }

    /**
     * A finished chunk with one block section. {@code relit} false is the chunk as a save right after a block change
     * writes it; true is the same blocks once the light thread is done: the flag set, other sky light, block light
     * present, and the padding section above the world, which exists only for its light.
     */
    private static NbtCompound litChunk(int x, int z, String block, boolean relit) {
        NbtCompound tag = chunkTag(x, z);
        tag.putBoolean("isLightOn", relit);
        net.minecraft.nbt.NbtList sections = new net.minecraft.nbt.NbtList();
        NbtCompound section = new NbtCompound();
        section.putByte("Y", (byte) 4);
        NbtCompound states = new NbtCompound();
        net.minecraft.nbt.NbtList palette = new net.minecraft.nbt.NbtList();
        NbtCompound entry = new NbtCompound();
        entry.putString("Name", block);
        palette.add(entry);
        states.put("palette", palette);
        section.put("block_states", states);
        byte[] sky = new byte[2048];
        java.util.Arrays.fill(sky, relit ? (byte) 0x7F : (byte) 0xFF);
        section.putByteArray("SkyLight", sky);
        if (relit) {
            section.putByteArray("BlockLight", new byte[2048]);
        }
        sections.add(section);
        if (relit) {
            NbtCompound padding = new NbtCompound();
            padding.putByte("Y", (byte) 20);
            padding.putByteArray("SkyLight", sky);
            sections.add(padding);
        }
        tag.put("sections", sections);
        return tag;
    }

    /** A chunk whose generation stopped early, as a server leaves them around every area it loads. */
    private static NbtCompound unfinishedChunk(int x, int z) {
        NbtCompound tag = chunkTag(x, z);
        tag.putString("Status", "minecraft:structure_starts");
        return tag;
    }

    private static void changedSourcePhase(TestContext context, MinecraftServer server, Identifier map,
                                           Path regionFile, SourceMapRetirement.Inspection drifted) {
        context.assertTrue(drifted.source() != null && drifted.source().state() == SlimeSourceManifest.State.CHANGED,
                "a chunk edited after the capture is reported as a changed source: " + drifted.notes());
        context.assertTrue(drifted.source().files() == 1
                        && drifted.source().examples().equals(java.util.List.of("region/r.0.0.mca")),
                "exactly the edited region file is counted and named: " + drifted.source());
        String phrase = map + " changed=1";
        context.assertTrue(drifted.requiredConfirmation().equals(phrase),
                "the required confirmation names the number of changed files, got " + drifted.requiredConfirmation());
        context.assertTrue(drifted.notes().stream().anyMatch(note -> note.startsWith("source_changed:")),
                "the inspection surfaces the drift: " + drifted.notes());
        awaitInspection(context, SourceMapRetirement.schedule(server, map, map.toString()), 0, plain -> {
            try {
                context.assertTrue(plain.blocking().stream().anyMatch(reason -> reason.startsWith("source_changed:")),
                        "the plain map id does not delete a changed source: " + plain.blocking());
                context.assertTrue(SourceMapRetirement.jobs(server).stream().noneMatch(job -> job.map().equals(map)),
                        "a refused confirmation persists no job");
                awaitInspection(context, SourceMapRetirement.retireNow(server, map, map + " changed=2"), 0, wrongCount -> {
                    try {
                        context.assertTrue(wrongCount.blocking().stream().anyMatch(reason -> reason.startsWith("source_changed:"))
                                        && !wrongCount.alreadyRetired(),
                                "a confirmation naming another count is refused: " + wrongCount.blocking());
                        awaitInspection(context, SourceMapRetirement.retireNow(server, map, map + " unverified=1"), 0, wrongWord -> {
                            try {
                                context.assertTrue(!wrongWord.blocking().isEmpty() && !wrongWord.alreadyRetired(),
                                        "the wording for an uncomparable source does not delete a changed one");
                                context.assertTrue(Files.isRegularFile(regionFile) && !SourceMapRetirement.isRetired(server, map),
                                        "every refusal leaves the changed source on disk");
                                awaitInspection(context, SourceMapRetirement.retireNow(server, map, phrase), 0, done -> {
                                    try {
                                        context.assertTrue(done.failure() == null && done.blocking().isEmpty() && done.alreadyRetired(),
                                                "the exact phrase deletes the changed source: " + done.failure() + " " + done.blocking());
                                        context.assertFalse(Files.exists(regionFile), "the acknowledged file is deleted");
                                        context.assertTrue(SourceMapRetirement.isRetired(server, map), "the source reads as retired");
                                        context.complete();
                                    } catch (Throwable failure) {
                                        crash(context, failure);
                                    }
                                });
                            } catch (Throwable failure) {
                                crash(context, failure);
                            }
                        });
                    } catch (Throwable failure) {
                        crash(context, failure);
                    }
                });
            } catch (Throwable failure) {
                crash(context, failure);
            }
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-source-unverifiable")
    public void templateWithoutSourceRecordIsUnverifiableAndNeedsItsOwnConfirmation(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "norecord_" + RUN, false, false, (server, map) -> {
            Path regionFile = worldDir(server, map).resolve("region").resolve("r.0.0.mca");
            awaitInspection(context, SourceMapRetirement.inspect(server, map), 0, inspection -> {
                try {
                    context.assertTrue(inspection.templateVerified() && inspection.blocking().isEmpty(),
                            "the template itself is sound: " + inspection.failure() + " " + inspection.blocking());
                    context.assertTrue(inspection.source() != null
                                    && inspection.source().state() == SlimeSourceManifest.State.UNVERIFIABLE,
                            "a template without a capture record cannot vouch for its source: " + inspection.source());
                    context.assertTrue(inspection.deletableFiles() >= 2
                                    && inspection.source().files() == inspection.deletableFiles(),
                            "every file that would be deleted counts as unchecked: " + inspection.source().files()
                                    + " of " + inspection.deletableFiles());
                    String phrase = map + " unverified=" + inspection.deletableFiles();
                    context.assertTrue(inspection.requiredConfirmation().equals(phrase),
                            "the required confirmation names the unchecked files, got " + inspection.requiredConfirmation());
                    context.assertTrue(inspection.notes().stream().anyMatch(note -> note.startsWith("source_unverifiable:")),
                            "the inspection says the source cannot be compared: " + inspection.notes());
                    awaitInspection(context, SourceMapRetirement.retireNow(server, map, map.toString()), 0, plain -> {
                        try {
                            context.assertTrue(plain.blocking().stream().anyMatch(reason -> reason.startsWith("source_unverifiable:"))
                                            && !plain.alreadyRetired(),
                                    "the plain map id does not delete an uncomparable source: " + plain.blocking());
                            context.assertTrue(Files.isRegularFile(regionFile) && !SourceMapRetirement.isRetired(server, map),
                                    "the refusal leaves the source on disk");
                            awaitInspection(context, SourceMapRetirement.schedule(server, map, phrase), 0, scheduled -> {
                                try {
                                    context.assertTrue(scheduled.failure() == null && scheduled.blocking().isEmpty(),
                                            "the exact phrase schedules the deletion: " + scheduled.failure() + " " + scheduled.blocking());
                                    context.assertTrue(Files.isRegularFile(regionFile), "scheduling deletes nothing online");
                                    SourceMapRetirement.executePendingPostShutdown(server);
                                    context.assertFalse(Files.exists(regionFile), "the acknowledged source is reclaimed at the safe point");
                                    context.assertTrue(SourceMapRetirement.isRetired(server, map), "the source reads as retired");
                                    context.complete();
                                } catch (Throwable failure) {
                                    crash(context, failure);
                                }
                            });
                        } catch (Throwable failure) {
                            crash(context, failure);
                        }
                    });
                } catch (Throwable failure) {
                    crash(context, failure);
                }
            });
        }));
    }

    // ---------------------------------------------------------------------------------------------
    // An unreadable job list is kept, never overwritten, and stops re-captures until it is settled
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT, batchId = "slime-retirement-registry-unreadable")
    public void unreadableRegistryIsKeptAsideAndForbidsRecapture(TestContext context) {
        context.runAtTick(2, () -> withImportedMap(context, "regbad_" + RUN, false, (server, map) -> {
            Path file = server.getSavePath(WorldSavePath.ROOT).resolve(SourceMapRetirement.REGISTRY_FILE);
            byte[] original = null;
            try {
                // The job list is server-wide: this test puts the real one back when it is done.
                SourceMapRetirement.jobs(server);
                original = Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
                context.assertTrue(!SourceMapRetirement.captureForbidden(server, map),
                        "a templated map with a readable job list may be captured");
                byte[] first = "this is not a job list".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                Files.createDirectories(file.getParent());
                Files.write(file, first);
                SourceMapRetirement.resetForTests();
                context.assertTrue(SourceMapRetirement.jobs(server).isEmpty(), "nothing can be read from the damaged list");
                java.util.List<Path> aside = unreadableRegistries(file);
                context.assertTrue(aside.size() == 1 && java.util.Arrays.equals(first, Files.readAllBytes(aside.get(0))),
                        "the unreadable list is kept under another name with its bytes intact: " + aside);
                context.assertFalse(Files.exists(file), "the unreadable list no longer sits where a new one is written");
                context.assertTrue(SourceMapRetirement.captureForbidden(server, map),
                        "with the job list unknown, a map that has a template is not re-captured");
                context.assertTrue(!SourceMapRetirement.captureForbidden(server, Identifier.of("wathe", "never-templated-" + RUN)),
                        "a map without a template has nothing to lose and is still captured");
                // A second damaged list (the next start) takes a name of its own.
                byte[] second = "damaged again".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                Files.write(file, second);
                SourceMapRetirement.resetForTests();
                SourceMapRetirement.jobs(server);
                java.util.List<Path> both = unreadableRegistries(file);
                context.assertTrue(both.size() == 2 && Files.isRegularFile(aside.get(0))
                                && java.util.Arrays.equals(first, Files.readAllBytes(aside.get(0))),
                        "an earlier unreadable list is never overwritten: " + both);
                context.assertTrue(both.stream().anyMatch(path -> {
                    try { return java.util.Arrays.equals(second, Files.readAllBytes(path)); }
                    catch (java.io.IOException unreadable) { return false; }
                }), "the second unreadable list is kept as well");
                // A restart alone settles nothing: the files are still there.
                SourceMapRetirement.resetForTests();
                context.assertTrue(SourceMapRetirement.captureForbidden(server, map),
                        "the refusal lasts until the operator has dealt with the unreadable lists");
                for (Path path : both) Files.delete(path);
                SourceMapRetirement.resetForTests();
                context.assertTrue(!SourceMapRetirement.captureForbidden(server, map),
                        "once the operator removed them, captures are allowed again");
                context.complete();
            } catch (Throwable failure) {
                crash(context, failure);
            } finally {
                try {
                    for (Path path : unreadableRegistries(file)) Files.deleteIfExists(path);
                    if (original != null) Files.write(file, original);
                    else Files.deleteIfExists(file);
                } catch (java.io.IOException cleanup) {
                    // the next assertion of any test reading the list reports it
                }
                SourceMapRetirement.resetForTests();
            }
        }));
    }

    private static java.util.List<Path> unreadableRegistries(Path file) throws java.io.IOException {
        String prefix = file.getFileName() + ".unreadable-";
        try (var siblings = Files.list(file.getParent())) {
            return siblings.filter(path -> path.getFileName().toString().startsWith(prefix)).sorted().toList();
        }
    }
}
