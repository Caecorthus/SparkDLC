package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor;
import dev.caecorthus.sparkdlc.round.mapreset.slime.MapImportScanStatus;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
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
 * unique map first, because the runtime probe requires the loaded source world: template input →
 * materialization → registration → inspection with the independent-boot probe → scheduling with
 * revision pinning and manifest hashing → safe-point execution. Restart materialization behavior
 * is exercised by simulating the import module's restart (clear + start, catalog reload) after
 * evicting the in-memory world object.
 * 真实服务器端到端退役回归。每个 fixture 先热导入自己唯一的地图，因为运行时探针需要已加载的源世界：
 * 模板输入→物化→注册→带独立启动探针的检查→revision 钉死与 manifest 哈希的排定→安全点执行。
 * 重启物化行为通过在逐出内存世界对象后模拟导入模块重启（clear+start、目录重载）来检验。
 */
public final class SlimeSourceRetirementGameTest implements FabricGameTest {

    private static final String RUN = Long.toUnsignedString(System.nanoTime(), 36);
    // GameTest advances ticks without the dedicated server's 50 ms pacing. Allow the
    // sequential import, template probes and restart IO to finish within one bounded test.
    private static final int PUMP_LIMIT = 8000;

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

    /** Waits for one hot import to materialize and load its source world. */
    private static void awaitImport(TestContext context, MinecraftServer server, Identifier map, int waited,
                                    Runnable then) {
        context.assertTrue(waited <= PUMP_LIMIT - 20, "the hot import never finished for " + map);
        SlimeMapImports.tick(server);
        if (server.getWorld(RegistryKey.of(RegistryKeys.WORLD, map)) != null) {
            then.run();
            return;
        }
        context.waitAndRun(1, () -> awaitImport(context, server, map, waited + 1, then));
    }

    /** Hot-imports one unique map end to end, then hands off to the test body. */
    private static void withImportedMap(TestContext context, String leaf, boolean skipSpawnChunk,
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
        context.runAtTick(context.getTick() + 2, () -> awaitImport(context, server, map, 0, () -> body.accept(server, map)));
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
                            context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD,
                                            Identifier.of("wathe", good))) != null,
                                    "the successful import is actually loaded and registered");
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
                context.assertTrue(Files.isDirectory(dir), "the logical dimension directory survives");
                context.assertTrue(Files.isRegularFile(dir.resolve(SourceMapRetirement.RETIRED_MARKER)),
                        "the retired marker is durable");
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
     * Simulates the import module's restart after retirement: the in-memory world object is
     * evicted (a real restart has none), the catalog reloads and recovery must recreate only the
     * empty logical world with the flat retired generator — never re-materialize the payload.
     */
    private static void restartSimulationPhase(TestContext context, MinecraftServer server, Identifier map, Path dir) {
        try {
            SlimeServerAccessor access = (SlimeServerAccessor) server;
            ServerWorld live = server.getWorld(RegistryKey.of(RegistryKeys.WORLD, map));
            context.assertTrue(live != null, "the imported source world is loaded before the restart simulation");
            access.sparkdlc$getWorlds().remove(RegistryKey.of(RegistryKeys.WORLD, map));
            SlimeMapImports.clear(server);
            SlimeMapImports.start(server, new SlimeTemplateStore(
                    server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates")));
        } catch (Throwable failure) {
            crash(context, failure);
            return;
        }
        awaitImport(context, server, map, 0, () -> {
            try {
                context.assertTrue(!Files.exists(dir.resolve("region").resolve("r.0.0.mca")),
                        "recovery never re-materializes the retired payload");
                context.assertTrue(!Files.isDirectory(dir.resolve("entities"))
                                || !Files.exists(dir.resolve("entities").resolve("r.0.0.mca")),
                        "recovery never re-materializes the retired entities payload");
                ServerWorld recreated = server.getWorld(RegistryKey.of(RegistryKeys.WORLD, map));
                context.assertTrue(recreated != null,
                        "the empty logical world is still recreated: registration and matches keep working");
                context.assertTrue(recreated.getChunkManager().getChunkGenerator() instanceof FlatChunkGenerator,
                        "a retired import recovers with the cheap flat generator, not the original one: "
                                + recreated.getChunkManager().getChunkGenerator().getClass().getSimpleName());
                context.assertTrue(dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getMap(map) != null,
                        "the retired import re-registers into the map registry");
                context.assertTrue(SourceMapRetirement.isRetired(server, map),
                        "the source still reads as retired after recovery");
                context.complete();
            } catch (Throwable failure) {
                crash(context, failure);
            }
        });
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
}
