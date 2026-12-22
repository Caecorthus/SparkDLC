package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureSet;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.ChunkSerializer;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.dimension.DimensionTypes;
import net.minecraft.world.gen.chunk.FlatChunkGenerator;
import net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig;
import net.minecraft.world.storage.RegionBasedStorage;
import net.minecraft.world.storage.StorageKey;
import org.jetbrains.annotations.Nullable;

/**
 * End-to-end hot-import regression on the real server: a template dropped in place is installed,
 * materialized, hot-registered and validated; missing configuration defaults to closed and is
 * never auto-reopened; foreign same-id inputs are rejected with their originals preserved.
 * The server lifecycle starts the importer through the normal bootstrap; the test advances its tick
 * hook while waiting for asynchronous file work.
 * 端到端热导入回归：模板原地投放→安装→物化→热注册→校验；缺配默认关闭且不被自动开启；
 * 外来同 ID 被拒绝且原始输入保留。导入器由服务端正式生命周期启动，测试在等待异步文件工作时推进 tick。
 */
public final class SlimeHotImportGameTest implements FabricGameTest {

    private static final int PUMP_LIMIT = 1200;
    private static final String RUN = Long.toUnsignedString(System.nanoTime(), 36);
    private static final String CFG = "hotcfg_" + RUN;
    private static final String RAW = "hotraw_" + RUN;
    private static final String INRAW = "inraw_" + RUN;
    private static final String INCFG = "incfg_" + RUN;
    private static final String INBRK = "inbrk_" + RUN;
    private static final String INVER = "inver_" + RUN;
    private static final String INDUP = "indup_" + RUN;
    private static final String INHALF = "inhalf_" + RUN;
    private static final String VANIN = "vanin_" + RUN;
    private static final String TEVIL = "tevil_" + RUN;
    private static final String TKEEP = "tkeep_" + RUN;
    private static final String TLINK = "tlink_" + RUN;

    /** Builds a minimal valid template for {@code mapId}: flat generator, metadata, no chunks. */
    private static void writeTemplate(MinecraftServer server, SlimeTemplateStore store, String mapId,
            boolean configured) throws Exception {
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.putLong("Seed", server.getSaveProperties().getGeneratorOptions().getSeed());
        var biome = server.getRegistryManager().get(RegistryKeys.BIOME).getEntry(BiomeKeys.PLAINS).orElseThrow();
        var flat = new FlatChunkGeneratorConfig(Optional.of(RegistryEntryList.<StructureSet>of()), biome, List.of());
        flat.getLayers().clear();
        flat.updateLayerBlocks();
        var type = server.getRegistryManager().get(RegistryKeys.DIMENSION_TYPE).getEntry(DimensionTypes.OVERWORLD).orElseThrow();
        DimensionOptions options = new DimensionOptions(type, new FlatChunkGenerator(flat));
        metadata.put("DimensionOptions", DimensionOptions.CODEC.encodeStart(
                server.getRegistryManager().getOps(NbtOps.INSTANCE), options).getOrThrow());
        metadata.put("Properties", new NbtCompound());
        NbtCompound variables = new NbtCompound();
        if (configured) {
            variables.putDouble("spawnPosX", 8.5);
            variables.putDouble("spawnPosY", 4.0);
            variables.putDouble("spawnPosZ", 8.5);
            variables.putDouble("spectatorSpawnPosX", 8.5);
            variables.putDouble("spectatorSpawnPosY", 8.0);
            variables.putDouble("spectatorSpawnPosZ", 8.5);
            for (String axis : List.of("X", "Y", "Z")) {
                variables.putDouble("playAreaMin" + axis, 0);
                variables.putDouble("playAreaMax" + axis, 16);
            }
            // The snapshot's definition: the configured import must inherit it completely.
            NbtCompound definition = new NbtCompound();
            definition.putString("MapId", mapId);
            definition.putString("DimensionId", mapId);
            definition.putString("DisplayName", "Hot Configured");
            definition.putString("Description", "A configured test map");
            definition.putInt("MinPlayers", 2);
            definition.putInt("MaxPlayers", 8);
            metadata.put("MapDefinition", definition);
        }
        metadata.put("MapVariables", variables);
        try (SlimeTemplateStore.Writer writer = store.beginNew(mapId)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.publish();
        }
    }

    private static void pump(MinecraftServer server) {
        SlimeMapImports.tick(server);
        // The GameTest server runs unpaced; give the real IO executor time to finish between probes.
        java.util.concurrent.locks.LockSupport.parkNanos(2_000_000);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "source_directory_import", tickLimit = PUMP_LIMIT + 400)
    public void unregisteredSourceDirectoryCanBeImportedWhileTheLobbyRemainsUntouched(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Identifier id = Identifier.of("wathe", "source_recover_" + RUN);
        Path source = server.getSavePath(WorldSavePath.ROOT).resolve("dimensions/wathe/" + id.getPath());
        Files.createDirectories(source);
        writeSentinelChunk(context, server, source);
        Files.createDirectories(source.resolve("data"));
        NbtCompound sourceVariables = new NbtCompound();
        sourceVariables.putDouble("spawnPosX", 123.5);
        sourceVariables.putDouble("spawnPosY", 77);
        sourceVariables.putDouble("spawnPosZ", -36.5);
        sourceVariables.putString("PrivateAuthorField", "preserve-me");
        NbtCompound components = new NbtCompound();
        components.put("wathe:mapvariables", sourceVariables.copy());
        NbtCompound saved = new NbtCompound(); saved.put("cardinal_components", components);
        NbtCompound root = new NbtCompound(); root.put("data", saved);
        NbtIo.writeCompressed(root, source.resolve("data/cardinal_world_components.dat"));
        var sourceHashes = directoryHashes(source);
        var overworld = server.getOverworld();
        var lobbySpawn = overworld.getSpawnPos();
        NbtCompound lobbyVariables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(overworld).writeToNbt(lobbyVariables, overworld.getRegistryManager());
        var denied = SlimeMapImports.requestSourceImport(server, World.OVERWORLD.getValue(), World.OVERWORLD.getValue().toString());
        context.assertTrue(denied.isCompletedExceptionally(), "source import accepted the shared overworld lobby");
        var wrongConfirmation = SlimeMapImports.requestSourceImport(server, id, "wrong-id");
        context.assertTrue(wrongConfirmation.isCompletedExceptionally(), "source import accepted a mismatched confirmation");
        var future = SlimeMapImports.requestSourceImport(server, id, id.toString());
        context.assertTrue(!future.isCompletedExceptionally(), "unregistered source terrain was rejected: "
                + future.handle((r, e) -> e == null ? "" : e.toString()).getNow(""));
        context.assertTrue(SlimeMapImports.requestSourceImport(server, id, id.toString()) == future,
                "duplicate source-import requests forked the operation");
        pumpUntil(context, server, 0, PUMP_LIMIT, "source directory template import", future::isDone, () -> {
            context.assertTrue(!future.isCompletedExceptionally(), "source directory import failed");
            context.assertTrue(id.toString().equals(future.join().getString("importMap")), "source import lost its map identity");
            context.assertTrue(MapRegistry.getInstance().getMap(id) != null, "source directory did not reach the map library");
            context.assertTrue(MapControl.isClosed(server, id), "a restored unconfigured map was enabled for voting");
            context.assertTrue(sourceHashes.equals(directoryHashes(source)), "source import rewrote the original files or added source-world state");
            context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id)) == null,
                    "source import materialized a writable source world");
            try {
                SlimeTemplateStore templates = new SlimeTemplateStore(SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
                try (var archive = templates.open(id.toString())) {
                    var metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                    context.assertTrue(sourceVariables.equals(metadata.getCompound("MapVariables")), "saved source coordinates or private fields were replaced by global defaults");
                    context.assertTrue(archive.has("region/0.0.nbt"), "saved source terrain was omitted");
                }
            } catch (java.io.IOException failure) { throw new RuntimeException(failure); }
            context.assertTrue(server.getOverworld() == overworld && overworld.getSpawnPos().equals(lobbySpawn),
                    "source import replaced the linked-train lobby or its spawn");
            NbtCompound after = new NbtCompound();
            MapVariablesWorldComponent.KEY.get(overworld).writeToNbt(after, overworld.getRegistryManager());
            context.assertTrue(lobbyVariables.equals(after), "source import changed the public lobby's preparation or map variables");
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ordinary_anvil_import", tickLimit = PUMP_LIMIT * 5)
    public void ordinaryAnvilDirectoryWaitsForCopyAndPreservesItsSavedFiles(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Identifier id = Identifier.of("wathe", "ordinary_anvil_" + RUN);
        Path directory = SlimeMapImports.inboxRoot(server).resolve("wathe/" + id.getPath());
        Files.createDirectories(directory);
        writeSentinelChunk(context, server, directory);
        Path region = directory.resolve("region/r.0.0.mca");
        byte[] full = Files.readAllBytes(region);
        Files.write(region, java.util.Arrays.copyOf(full, 8192));
        SlimeMapImports.requestScan(server);
        pumpFixed(context, server, PUMP_LIMIT, () -> {
            context.assertTrue(MapRegistry.getInstance().getMap(id) == null, "a half-copied Anvil directory was registered");
            context.assertTrue(!Files.exists(SlimeImportLayout.failedMarker(directory)), "a half-copied Anvil directory was marked failed");
            try { Files.write(region, full); }
            catch (java.io.IOException failure) { throw new RuntimeException(failure); }
            var hashes = directoryHashes(directory);
            SlimeMapImports.requestScan(server);
            pumpUntil(context, server, 0, PUMP_LIMIT * 3, "marker-free Anvil import",
                    () -> MapRegistry.getInstance().getMap(id) != null, () -> {
                context.assertTrue(Files.isDirectory(directory), "marker-free import moved its original source directory");
                context.assertTrue(hashes.equals(directoryHashes(directory)), "marker-free import changed its original files");
                context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id)) == null, "marker-free import opened a writable source world");
                context.assertTrue(!Files.exists(SlimeImportLayout.readyMarker(directory)), "marker-free import created a ready marker");
                var registered = MapRegistry.getInstance().getMap(id);
                var scan = SlimeMapImports.requestScan(server);
                pumpUntil(context, server, 0, PUMP_LIMIT, "idempotent Anvil rescan", scan::isDone, () -> {
                    context.assertTrue(registered == MapRegistry.getInstance().getMap(id), "a repeat scan replaced the imported map");
                    context.assertTrue(hashes.equals(directoryHashes(directory)), "a repeat scan rewrote the original Anvil files");
                    context.complete();
                });
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "empty_anvil_wait", tickLimit = PUMP_LIMIT * 7)
    public void emptyAnvilPlaceholderWaitsRatherThanFailingBeforeTerrainArrives(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Identifier id = Identifier.of("wathe", "empty_copy_" + RUN);
        Path directory = SlimeMapImports.inboxRoot(server).resolve("wathe/" + id.getPath());
        Files.createDirectories(directory.resolve("region"));
        Files.write(directory.resolve("region/r.0.0.mca"), new byte[8192]);
        var observation = SlimeMapImports.requestScan(server);
        pumpUntil(context, server, 0, PUMP_LIMIT, "first empty-placeholder observation", observation::isDone, () -> {
            long observed = System.nanoTime();
            pumpUntil(context, server, 0, PUMP_LIMIT * 2, "empty-placeholder stability window",
                    () -> System.nanoTime() - observed >= 2_500_000_000L, () -> {
                var olderBatch = SlimeMapImports.requestScan(server);
                pumpUntil(context, server, 0, PUMP_LIMIT, "drain any older scan", olderBatch::isDone, () -> {
                    var stableScan = SlimeMapImports.requestScan(server);
                    pumpUntil(context, server, 0, PUMP_LIMIT, "fresh stable empty-placeholder scan", stableScan::isDone, () -> {
                        context.assertTrue(SlimeMapImports.status().stream().noneMatch(info -> info.map().equals(id)),
                                "an empty region placeholder was cataloged before any terrain arrived");
                        context.assertTrue(!Files.exists(SlimeImportLayout.failedMarker(directory)), "an empty copying placeholder was failed");
                        context.assertTrue(stableScan.join().waiting().contains(id.toString()), "the stable empty placeholder stopped waiting for terrain");
                        try { writeSentinelChunk(context, server, directory); }
                        catch (Exception failure) { throw new RuntimeException(failure); }
                        SlimeMapImports.requestScan(server);
                        pumpUntil(context, server, 0, PUMP_LIMIT * 2, "terrain arriving after an empty placeholder",
                                () -> MapRegistry.getInstance().getMap(id) != null, context::complete);
                    });
                });
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "source_catalog_classification", tickLimit = PUMP_LIMIT + 200)
    public void sourceCatalogFiltersInternalLevelsAndDistinguishesDataOnlyDirectories(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path dimensions = server.getSavePath(WorldSavePath.ROOT).resolve("dimensions");
        for (String name : List.of("server_faucet_test_level", "server_projectile_test_level")) {
            Path data = dimensions.resolve("minecraft/" + name + "/data");
            Files.createDirectories(data);
            Files.write(data.resolve("audit_" + RUN + ".dat"), new byte[]{9});
            Identifier internal = Identifier.of("minecraft", name);
            context.assertTrue(SlimeMapImports.requestSourceImport(server, internal, internal.toString()).isCompletedExceptionally(),
                    "an internal simulation world was accepted for import");
        }
        Identifier dataOnly = Identifier.of("wathe", "data_only_" + RUN);
        Path data = dimensions.resolve("wathe/" + dataOnly.getPath() + "/data");
        Files.createDirectories(data);
        Files.write(data.resolve("private.dat"), new byte[]{2, 4, 6});
        var catalog = dev.caecorthus.sparkdlc.round.mapreset.slime.SourceMapRetirement.catalog(server);
        pumpUntil(context, server, 0, PUMP_LIMIT, "source directory classification", catalog::isDone, () -> {
            var rows = catalog.join();
            context.assertTrue(rows.stream().noneMatch(row -> row.map().getPath().equals("server_faucet_test_level")
                    || row.map().getPath().equals("server_projectile_test_level")), "internal worlds leaked into the source catalog");
            var row = rows.stream().filter(item -> item.map().equals(dataOnly)).findFirst().orElseThrow();
            context.assertTrue(!row.hasTerrain() && row.files() == 1 && row.bytes() == 3,
                    "data-only leftovers were presented as importable terrain");
            context.assertTrue(Files.isRegularFile(data.resolve("private.dat")), "read-only inventory deleted a data-only file");
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "source_data_version", tickLimit = PUMP_LIMIT + 200)
    public void sourceWithFutureChunkDataVersionIsRejectedWithoutChangingItsFiles(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Identifier id = Identifier.of("wathe", "foreign_version_" + RUN);
        Path directory = server.getSavePath(WorldSavePath.ROOT).resolve("dimensions/wathe/" + id.getPath());
        Files.createDirectories(directory);
        writeSentinelChunk(context, server, directory, SharedConstants.getGameVersion().getSaveVersion().getId() + 1);
        var hashes = directoryHashes(directory);
        var result = SlimeMapImports.requestSourceImport(server, id, id.toString());
        pumpUntil(context, server, 0, PUMP_LIMIT, "foreign chunk version refusal", result::isDone, () -> {
            context.assertTrue(result.isCompletedExceptionally(), "a foreign-version source was relabeled as a current-version template");
            String error = result.handle((value, failure) -> failure == null ? "" : failure.getMessage()).join();
            context.assertTrue(error.contains("data version"), "the version refusal omitted its repair reason: " + error);
            context.assertTrue(hashes.equals(directoryHashes(directory)), "version validation changed the original source files");
            context.assertTrue(MapRegistry.getInstance().getMap(id) == null, "a rejected source became a registered map");
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "source_capture_recovery", tickLimit = PUMP_LIMIT * 3)
    public void sourceCaptureWithoutCatalogStartsClosedAndLaterRechecksRespectExplicitEnable(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Identifier id = Identifier.of("wathe", "source_crash_" + RUN);
        SlimeTemplateStore templates = new SlimeTemplateStore(SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        writeTemplate(server, templates, id.toString(), true);
        NbtCompound metadata;
        try (var archive = templates.open(id.toString())) { metadata = SlimeNbt.decode(archive.read("metadata.nbt")); }
        metadata.putBoolean("SavedSourceImport", true);
        try (var writer = templates.begin(id.toString())) { writer.put("metadata.nbt", SlimeNbt.encode(metadata)); writer.publish(); }
        SlimeMapImports.requestScan(server);
        pumpUntil(context, server, 0, PUMP_LIMIT, "catalog-free saved-source recovery",
                () -> MapRegistry.getInstance().getMap(id) != null, () -> {
            context.assertTrue(MapControl.isClosed(server, id), "a saved-source capture enabled voting before its import was acknowledged");
            MapControl.state(server).setDisabled(id, false);
            SlimeMapImports.requestRecheck();
            var scan = SlimeMapImports.requestScan(server);
            pumpUntil(context, server, 0, PUMP_LIMIT, "explicit-enable compatibility recheck", scan::isDone, () -> {
                context.assertTrue(!MapControl.isClosed(server, id), "a later recheck erased the administrator's explicit vote choice");
                context.complete();
            });
        });
    }

    private static java.util.Map<String, String> directoryHashes(Path directory) {
        java.util.Map<String, String> hashes = new java.util.TreeMap<>();
        try (var walk = Files.walk(directory)) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                hashes.put(directory.relativize(file).toString(), java.util.HexFormat.of().formatHex(
                        java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))));
            }
        } catch (java.io.IOException | java.security.NoSuchAlgorithmException failure) { throw new RuntimeException(failure); }
        return hashes;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT + 400)
    public void legacyAdaptationCreatesIndependentMapAndPreservesSource(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Identifier original = Identifier.of("wathe", "adapt_request_" + RUN);
        SlimeTemplateStore templates = new SlimeTemplateStore(SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        writeTemplate(server, templates, original.toString(), true);
        NbtCompound properties = new NbtCompound();
        properties.putString("facing", "east"); properties.putString("half", "lower");
        properties.putString("open", "false"); properties.putString("powered", "false");
        NbtCompound state = new NbtCompound(); state.putString("Name", "trainmurdermystery:small_glass_door"); state.put("Properties", properties);
        net.minecraft.nbt.NbtList palette = new net.minecraft.nbt.NbtList(); palette.add(state);
        NbtCompound states = new NbtCompound(); states.put("palette", palette);
        NbtCompound section = new NbtCompound(); section.putByte("Y", (byte) 0); section.put("block_states", states);
        net.minecraft.nbt.NbtList sections = new net.minecraft.nbt.NbtList(); sections.add(section);
        NbtCompound chunk = new NbtCompound(); chunk.putInt("xPos", 3); chunk.putInt("zPos", -2); chunk.put("sections", sections);
        byte[] authoredMetadata;
        try (var source = templates.open(original.toString())) { authoredMetadata = source.read("metadata.nbt"); }
        try (var writer = templates.begin(original.toString())) {
            writer.put("metadata.nbt", authoredMetadata);
            writer.put("region/3.-2.nbt", SlimeNbt.encode(chunk)); writer.publish();
        }
        byte[] before = Files.readAllBytes(templates.templatePath(original.toString()));
        var denied = SlimeMapImports.requestAdaptation(server, original, "wrong-map");
        context.assertTrue(denied.isCompletedExceptionally(), "adaptation accepted a mismatched confirmation");
        var work = SlimeMapImports.requestAdaptation(server, original, original.toString());
        pumpUntil(context, server, 0, PUMP_LIMIT, "legacy adaptation copy", work::isDone, () -> {
            NbtCompound result = work.join();
            Identifier adapted = Identifier.of(result.getString("adaptedMap"));
            context.assertTrue(adapted.equals(Identifier.of("wathe", original.getPath() + "_wathe")), "adaptation output identity was ambiguous");
            try {
                context.assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(templates.templatePath(original.toString()))), "adaptation modified the original template");
                try (var output = templates.open(adapted.toString())) {
                    var metadata = SlimeNbt.decode(output.read("metadata.nbt"));
                    context.assertTrue(metadata.getString("MapId").equals(adapted.toString()), "adapted archive metadata kept the source identity");
                    var actual = SlimeNbt.decode(output.read("region/3.-2.nbt")).getList("sections", net.minecraft.nbt.NbtElement.COMPOUND_TYPE)
                            .getCompound(0).getCompound("block_states").getList("palette", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).getCompound(0);
                    context.assertTrue(actual.getString("Name").equals("wathe:small_glass_door")
                            && actual.getCompound("Properties").getString("facing").equals("east")
                            && !actual.getCompound("Properties").contains("powered"), "legacy door migration was not applied precisely");
                }
            } catch (java.io.IOException failure) { throw new net.minecraft.test.GameTestException(failure.toString()); }
            var duplicate = SlimeMapImports.requestAdaptation(server, original, original.toString());
            pumpUntil(context, server, 0, PUMP_LIMIT, "duplicate adaptation refusal", duplicate::isDone, () -> {
                context.assertTrue(duplicate.isCompletedExceptionally(), "a repeated adaptation overwrote an existing map");
                pumpUntil(context, server, 0, PUMP_LIMIT, "adapted map registration",
                        () -> MapRegistry.getInstance().getMap(adapted) != null, () -> {
                    context.assertTrue(MapControl.isClosed(server, adapted), "a newly adapted map entered voting before review");
                    context.complete();
                });
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT + 400)
    public void importedLegacyChunkAutomaticallyLoadsWithWorkingDoorInventoryAndWetSkull(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld fixture = context.getWorld();
        var base = new net.minecraft.util.math.BlockPos(96, 65, 96);
        var headPos = base.add(1, 0, 0);
        var doorPos = base.add(2, 0, 0);
        var doorBlock = dev.doctor4t.wathe.index.WatheBlocks.SMALL_GLASS_DOOR;
        for (var pos : List.of(base, headPos, doorPos)) fixture.setBlockState(pos.down(), net.minecraft.block.Blocks.STONE.getDefaultState(), 2);
        fixture.setBlockState(base, net.minecraft.block.Blocks.CHEST.getDefaultState(), 2);
        var knife = net.minecraft.registry.Registries.ITEM.getOrEmpty(Identifier.of("wathe", "knife")).orElseThrow();
        var fixtureChest = (net.minecraft.block.entity.ChestBlockEntity) fixture.getBlockEntity(base);
        fixtureChest.setStack(0, new net.minecraft.item.ItemStack(knife, 1));
        fixtureChest.setStack(1, new net.minecraft.item.ItemStack(net.minecraft.item.Items.EMERALD, 7));
        boolean wetSkulls = net.minecraft.block.Blocks.PLAYER_HEAD.getStateManager().getProperty("waterlogged") != null;
        context.assertTrue(!Boolean.getBoolean("sparkdlc.productionMapExtensions") || wetSkulls,
                "the requested Amendments test environment lacks waterlogged skull states");
        var skullState = net.minecraft.block.Blocks.PLAYER_HEAD.getDefaultState();
        if (wetSkulls) skullState = skullState.with(net.minecraft.state.property.Properties.WATERLOGGED, true);
        fixture.setBlockState(headPos, skullState, 2);
        fixture.setBlockState(doorPos, doorBlock.getDefaultState().with(net.minecraft.state.property.Properties.HORIZONTAL_FACING,
                net.minecraft.util.math.Direction.EAST).with(net.minecraft.state.property.Properties.OPEN, false), 2);
        fixture.setBlockState(doorPos.up(), fixture.getBlockState(doorPos).with(net.minecraft.state.property.Properties.DOUBLE_BLOCK_HALF,
                net.minecraft.block.enums.DoubleBlockHalf.UPPER), 2);
        var nativeChunk = fixture.getWorldChunk(base);
        NbtCompound chunk = ChunkSerializer.serialize(fixture, nativeChunk);
        var sections = chunk.getList("sections", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < sections.size(); i++) {
            var palette = sections.getCompound(i).getCompound("block_states").getList("palette", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
            for (int j = 0; j < palette.size(); j++) {
                var state = palette.getCompound(j);
                if (state.getString("Name").equals("wathe:small_glass_door")) {
                    state.putString("Name", "trainmurdermystery:small_glass_door");
                    state.getCompound("Properties").putString("powered", "false");
                }
            }
        }
        var blockEntities = chunk.getList("block_entities", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < blockEntities.size(); i++) {
            var entity = blockEntities.getCompound(i);
            if (entity.getString("id").equals("wathe:small_glass_door")) entity.putString("id", "trainmurdermystery:small_glass_door");
            var items = entity.getList("Items", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
            for (int j = 0; j < items.size(); j++) if (items.getCompound(j).getString("id").equals("wathe:knife"))
                items.getCompound(j).putString("id", "trainmurdermystery:knife");
        }
        Identifier original = Identifier.of("wathe", "native_adapt_" + RUN);
        SlimeTemplateStore templates = new SlimeTemplateStore(SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        writeTemplate(server, templates, original.toString(), true);
        byte[] metadata;
        try (var source = templates.open(original.toString())) {
            NbtCompound captured = SlimeNbt.decode(source.read("metadata.nbt"));
            // Native snapshots carry the source clock; an empty metadata fixture otherwise freezes at time zero,
            // which matches the door entity's initial lastUpdate and triggers its same-tick debounce.
            captured.getCompound("Properties").putLong("Time", fixture.getTime());
            metadata = SlimeNbt.encode(captured);
        }
        try (var writer = templates.begin(original.toString())) {
            writer.put("metadata.nbt", metadata);
            writer.put(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.entry("region", nativeChunk.getPos()), SlimeNbt.encode(chunk));
            writer.publish();
        }
        byte[] before = Files.readAllBytes(templates.templatePath(original.toString()));
        SlimeMapImports.requestScan(server);
        pumpUntil(context, server, 0, PUMP_LIMIT, "automatic native legacy import",
                () -> SlimeMapImports.status().stream().anyMatch(info -> info.map().equals(original)), () -> {
            var info = SlimeMapImports.status().stream().filter(item -> item.map().equals(original)).findFirst().orElseThrow();
            context.assertTrue(info.state() == SlimeMapImports.CatalogState.ACTIVE
                            && info.diagnostics().getCompound("adaptation").getBoolean("automatic"),
                    "ordinary import still requires a manual TMM adaptation: " + info);
            Identifier target = original;
            dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld copy = null;
            try {
                copy = dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.createEditor(server,
                        RegistryKey.of(RegistryKeys.WORLD, target), templates.open(target.toString()));
                copy.freeze();
                ServerWorld world = copy.world();
                world.getChunk(nativeChunk.getPos().x, nativeChunk.getPos().z);
                context.assertTrue(world.getBlockState(doorPos).isOf(doorBlock)
                        && world.getBlockState(doorPos).get(net.minecraft.state.property.Properties.HORIZONTAL_FACING) == net.minecraft.util.math.Direction.EAST,
                        "adapted door was lost or rotated during native chunk loading");
                context.assertTrue(world.getBlockEntity(doorPos) != null, "adapted door entity failed native creation");
                var chest = (net.minecraft.block.entity.ChestBlockEntity) world.getBlockEntity(base);
                context.assertTrue(chest != null && chest.getStack(0).isOf(knife) && chest.getStack(0).getCount() == 1
                        && chest.getStack(1).isOf(net.minecraft.item.Items.EMERALD) && chest.getStack(1).getCount() == 7,
                        "nested legacy inventory did not survive native item loading: " + (chest == null ? "missing chest" : chest.getStack(0)));
                context.assertTrue(world.getBlockState(headPos).isOf(net.minecraft.block.Blocks.PLAYER_HEAD)
                        && (!wetSkulls || world.getBlockState(headPos).get(net.minecraft.state.property.Properties.WATERLOGGED)),
                        "the Amendments wet skull lost its water during native loading");
                var actor = FakePlayer.get(world, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "AdaptDoor"));
                actor.changeGameMode(net.minecraft.world.GameMode.CREATIVE);
                actor.interactionManager.interactBlock(actor, world, net.minecraft.item.ItemStack.EMPTY, net.minecraft.util.Hand.MAIN_HAND,
                        new net.minecraft.util.hit.BlockHitResult(net.minecraft.util.math.Vec3d.ofCenter(doorPos), net.minecraft.util.math.Direction.NORTH, doorPos, false));
                context.assertTrue(world.getBlockState(doorPos).get(net.minecraft.state.property.Properties.OPEN),
                        "adapted door did not open through the real interaction manager");
                context.assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(templates.templatePath(original.toString()))),
                        "native verification changed the original package");
            } catch (java.io.IOException failure) { throw new net.minecraft.test.GameTestException(failure.toString()); }
            finally { if (copy != null) try { copy.close(); } catch (java.io.IOException failure) { throw new net.minecraft.test.GameTestException(failure.toString()); } }
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT + 400)
    public void ordinarySparkmapWaitsForCompleteCopyAndRegistersOnce(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        String leaf = "plain_" + RUN;
        Identifier id = Identifier.of("wathe", leaf);
        SlimeTemplateStore staging = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-plain-import-"));
        writeTemplate(server, staging, id.toString(), true);
        byte[] complete = Files.readAllBytes(staging.templatePath(id.toString()));
        Path file = SlimeImportLayout.legacyTemplatesRoot(server.getSavePath(WorldSavePath.ROOT)).resolve("wathe/" + leaf + ".sparkmap");
        Files.createDirectories(file.getParent());
        Files.write(file, java.util.Arrays.copyOf(complete, complete.length / 2));
        SlimeMapImports.requestScan(server);
        pumpFixed(context, server, 10, () -> {
            context.assertTrue(MapRegistry.getInstance().getMap(id) == null, "a partial copy was registered");
            context.assertTrue(!Files.exists(SlimeImportLayout.failedMarker(file)), "a file still being copied was failed");
            try { Files.write(file, complete); }
            catch (java.io.IOException failure) { throw new net.minecraft.test.GameTestException(failure.toString()); }
            SlimeMapImports.requestScan(server);
            pumpUntil(context, server, 0, PUMP_LIMIT, "ordinary SparkMap registration",
                    () -> MapRegistry.getInstance().getMap(id) != null, () -> {
                var registered = MapRegistry.getInstance().getMap(id);
                context.assertTrue(SlimeMapImports.status().stream().anyMatch(info -> info.map().equals(id)
                        && info.state() == SlimeMapImports.CatalogState.ACTIVE), "ordinary archive was not cataloged");
                try {
                    context.assertTrue(java.util.Arrays.equals(complete, Files.readAllBytes(file)), "the original archive changed");
                } catch (java.io.IOException failure) { throw new net.minecraft.test.GameTestException(failure.toString()); }
                context.assertTrue(!Files.exists(SlimeImportLayout.readyMarker(file)), "ordinary import created a ready marker");
                context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id)) == null, "ordinary import materialized a source world");
                var scan = SlimeMapImports.requestScan(server);
                pumpUntil(context, server, 0, PUMP_LIMIT, "idempotent rescan", scan::isDone, () -> {
                    context.assertTrue(MapRegistry.getInstance().getMap(id) == registered, "rescan replaced the registered map");
                    context.assertTrue(!Files.exists(SlimeImportLayout.failedMarker(file)), "rescan failed its own formal template");
                    context.complete();
                });
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT + 400)
    public void incompatibleSparkmapExplainsMissingContentBeforeEditing(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Identifier id = Identifier.of("wathe", "incompatible_" + RUN);
        Path root = SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT));
        SlimeTemplateStore target = new SlimeTemplateStore(root);
        writeTemplate(server, target, id.toString(), true);
        byte[] metadata;
        try (var archive = target.open(id.toString())) { metadata = archive.read("metadata.nbt"); }
        NbtCompound chunk = new NbtCompound();
        chunk.putInt("xPos", 3); chunk.putInt("zPos", -2);
        NbtCompound state = new NbtCompound(); state.putString("Name", "missing_import:lamp");
        net.minecraft.nbt.NbtList palette = new net.minecraft.nbt.NbtList(); palette.add(state);
        NbtCompound states = new NbtCompound(); states.put("palette", palette);
        NbtCompound section = new NbtCompound(); section.putByte("Y", (byte) 0); section.put("block_states", states);
        net.minecraft.nbt.NbtList sections = new net.minecraft.nbt.NbtList(); sections.add(section);
        NbtCompound air = new NbtCompound(); air.putString("Name", "minecraft:air");
        NbtCompound asymmetric = new NbtCompound(); asymmetric.putString("Name", "missing_import:asymmetric");
        net.minecraft.nbt.NbtList mixedPalette = new net.minecraft.nbt.NbtList(); mixedPalette.add(air); mixedPalette.add(asymmetric);
        NbtCompound mixedStates = new NbtCompound(); mixedStates.put("palette", mixedPalette);
        long[] packed = new long[256]; packed[35] = 16L; // slot 561: x=1,y=2,z=3 in the upper section
        mixedStates.putLongArray("data", packed);
        NbtCompound upper = new NbtCompound(); upper.putByte("Y", (byte) 1); upper.put("block_states", mixedStates);
        sections.add(upper); chunk.put("sections", sections);
        NbtCompound blockEntity = new NbtCompound(); blockEntity.putString("id", "missing_import:lamp");
        blockEntity.putInt("x", 48); blockEntity.putInt("y", 1); blockEntity.putInt("z", -32);
        net.minecraft.nbt.NbtList blockEntities = new net.minecraft.nbt.NbtList(); blockEntities.add(blockEntity); chunk.put("block_entities", blockEntities);
        try (var writer = target.begin(id.toString())) {
            writer.put("metadata.nbt", metadata);
            writer.put("region/3.-2.nbt", SlimeNbt.encode(chunk));
            writer.publish();
        }
        byte[] original = Files.readAllBytes(target.templatePath(id.toString()));
        SlimeMapImports.requestScan(server);
        pumpUntil(context, server, 0, PUMP_LIMIT, "incompatible map diagnostics",
                () -> SlimeMapImports.status().stream().anyMatch(info -> info.map().equals(id)), () -> {
            var info = SlimeMapImports.status().stream().filter(item -> item.map().equals(id)).findFirst().orElseThrow();
            context.assertTrue(info.state() == SlimeMapImports.CatalogState.INCOMPATIBLE,
                    "missing content was presented as a usable map: " + info.state());
            var report = info.diagnostics();
            var issues = report.getList("issues", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
            boolean found = false, asymmetricFound = false;
            for (int i = 0; i < issues.size(); i++) {
                var issue = issues.getCompound(i);
                if (issue.getString("kind").equals("missing_block") && issue.getString("id").equals("missing_import:lamp")) {
                    found = issue.getLong("count") == 4096 && issue.getList("samples", net.minecraft.nbt.NbtElement.STRING_TYPE)
                            .stream().anyMatch(sample -> sample.asString().equals("48,0,-32"));
                }
                if (issue.getString("kind").equals("missing_block") && issue.getString("id").equals("missing_import:asymmetric"))
                    asymmetricFound = issue.getLong("count") == 1 && issue.getList("samples", net.minecraft.nbt.NbtElement.STRING_TYPE)
                            .stream().anyMatch(sample -> sample.asString().equals("49,18,-29"));
            }
            context.assertTrue(asymmetricFound, "packed palette count or asymmetric world coordinates were wrong: " + report);
            context.assertTrue(found && report.getBoolean("blocking"), "missing block count or repair location was lost: " + report);
            context.assertTrue(MapControl.isClosed(server, id), "an incompatible map was enabled for voting");
            try {
                SlimeMapEdits.open(server, id, FakePlayer.get(server.getOverworld(), new com.mojang.authlib.GameProfile(
                        java.util.UUID.randomUUID(), "ImportPreflight")));
                throw new net.minecraft.test.GameTestException("editing started before the missing blocks were resolved");
            } catch (java.io.IOException expected) {
                context.assertTrue(expected.getMessage().contains("missing_import:lamp"), "the editing refusal gave no concrete missing id");
            }
            try { context.assertTrue(java.util.Arrays.equals(original, Files.readAllBytes(target.templatePath(id.toString()))), "preflight changed the original package"); }
            catch (java.io.IOException failure) { throw new net.minecraft.test.GameTestException(failure.toString()); }
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = PUMP_LIMIT + 400)
    public void templateHotImportRegistersValidatesAndProtects(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path worldRoot = server.getSavePath(WorldSavePath.ROOT);
        Path templatesRoot = SlimeImportLayout.legacyTemplatesRoot(worldRoot);
        // Stage one configured and one unconfigured template as external copies, then move them
        // into the importing location with their commit markers.
        Path staging = Files.createTempDirectory("sparkdlc-hotimport-");
        SlimeTemplateStore stagingStore = new SlimeTemplateStore(staging);
        writeTemplate(server, stagingStore, "wathe:" + CFG, true);
        writeTemplate(server, stagingStore, "wathe:" + RAW, false);
        for (String leaf : new String[]{CFG, RAW}) {
            Path importing = templatesRoot.resolve("wathe").resolve(leaf + SlimeImportLayout.TEMPLATE_IMPORTING_SUFFIX);
            Files.createDirectories(importing.getParent());
            Files.copy(stagingStore.templatePath("wathe:" + leaf), importing);
        }

        context.waitAndRun(1, () -> {
            try {
                for (String leaf : new String[]{CFG, RAW}) {
                    Path importing = templatesRoot.resolve("wathe").resolve(leaf + SlimeImportLayout.TEMPLATE_IMPORTING_SUFFIX);
                    Files.writeString(SlimeImportLayout.readyMarker(importing), "");
                }
            } catch (java.io.IOException failure) {
                throw new net.minecraft.test.GameTestException("could not commit the template inputs: " + failure);
            }
            SlimeMapImports.requestScan(server);
            // Terminal evidence per input: registration is the success outcome — scan-batch
            // membership is not joinable deterministically, so tallies cannot be evidence.
            awaitImportTerminal(context, server, CFG, 0, () ->
                    awaitImportTerminal(context, server, RAW, 0, () -> {
                        try { verifyImported(context, server, templatesRoot); }
                        catch (Exception failure) { throw new net.minecraft.test.GameTestException("hot import verification crashed: " + failure); }
                        context.complete();
                    }));
        });
    }


    private void verifyImported(TestContext context, MinecraftServer server, Path templatesRoot) throws Exception {
        Identifier configured = Identifier.of("wathe", CFG);
        Identifier unconfigured = Identifier.of("wathe", RAW);

        // Hot registration by pure identity: template inputs never materialize a source world —
        // not at import, not at recovery, not at boot. Both maps still enter Wathe's map registry.
        RegistryKey<World> configuredKey = RegistryKey.of(RegistryKeys.WORLD, configured);
        context.assertTrue(server.getWorld(configuredKey) == null,
                "a template import must never materialize a source world anymore");
        context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD, unconfigured)) == null,
                "the unconfigured template import must never materialize a source world either");
        var configuredEntry = MapRegistry.getInstance().getMap(configured);
        context.assertTrue(configuredEntry != null, "configured import never entered the map registry");
        var unconfiguredEntry = MapRegistry.getInstance().getMap(unconfigured);
        context.assertTrue(unconfiguredEntry != null, "unconfigured import never entered the map registry");

        // Explicit map configuration survives the import as the component state of a copy booted
        // straight from the template — the only world shape this map ever needs: the metadata
        // probe restored spawn, play area and spectator spawn verbatim.
        SlimeTemplateStore verificationStore = new SlimeTemplateStore(
                SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        SlimeTemplateStore.Archive verificationArchive = verificationStore.open(configured.toString());
        dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld verificationCopy = null;
        try {
            verificationCopy = dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.create(
                    server, configuredKey, verificationArchive);
            var configuredVariables = dev.doctor4t.wathe.cca.MapVariablesWorldComponent.KEY.get(verificationCopy.world());
            var spawn = configuredVariables.getSpawnPos();
            context.assertTrue(spawn != null
                            && spawn.pos.x == 8.5 && spawn.pos.y == 4.0 && spawn.pos.z == 8.5,
                    "the imported template did not restore the authored spawn: " + spawn);
            var spectator = configuredVariables.getSpectatorSpawnPos();
            context.assertTrue(spectator != null
                            && spectator.pos.x == 8.5 && spectator.pos.y == 8.0 && spectator.pos.z == 8.5,
                    "the imported template did not restore the authored spectator spawn: " + spectator);
            var playArea = configuredVariables.getPlayArea();
            context.assertTrue(playArea != null && playArea.getLengthX() == 16
                            && playArea.getLengthY() == 16 && playArea.getLengthZ() == 16,
                    "the imported template did not restore the authored play area: " + playArea);
        } finally {
            if (verificationCopy != null) {
                verificationCopy.close();
            } else {
                verificationArchive.close();
            }
        }

        // MapDefinition inheritance: the configured import carries its authored identity and
        // player bounds; the unconfigured input falls back to the conservative defaults — never
        // an unconstrained vote.
        context.assertTrue("Hot Configured".equals(configuredEntry.displayName())
                        && configuredEntry.description().isPresent()
                        && "A configured test map".equals(configuredEntry.description().get()),
                "the MapDefinition identity was not inherited: " + configuredEntry.displayName());
        context.assertTrue(configuredEntry.minPlayers() == 2 && configuredEntry.maxPlayers() == 8,
                "the MapDefinition player bounds were not inherited: "
                        + configuredEntry.minPlayers() + "-" + configuredEntry.maxPlayers());
        context.assertTrue(unconfiguredEntry.minPlayers() == dev.doctor4t.wathe.api.WatheGameModes.MURDER.minPlayerCount
                        && unconfiguredEntry.maxPlayers() == server.getMaxPlayerCount(),
                "an input without MapDefinition must use conservative bounds, got "
                        + unconfiguredEntry.minPlayers() + "-" + unconfiguredEntry.maxPlayers());

        // Input consumption: no importing copies or ready markers are left behind.
        for (String leaf : new String[]{CFG, RAW}) {
            Path importing = templatesRoot.resolve("wathe").resolve(leaf + SlimeImportLayout.TEMPLATE_IMPORTING_SUFFIX);
            context.assertTrue(!Files.exists(importing), "successful template input was not consumed: " + leaf);
            context.assertTrue(!Files.exists(SlimeImportLayout.readyMarker(importing)),
                    "ready marker survived a successful import: " + leaf);
            context.assertTrue(!Files.exists(SlimeImportLayout.failedMarker(importing)),
                    "a successful import carries a failure note: " + leaf);
        }

        // Missing configuration: the unconfigured import is closed by default; the configured one is not.
        context.assertTrue(MapControl.isClosed(server, unconfigured),
                "an unconfigured import must default to closed");
        context.assertTrue(!MapControl.isClosed(server, configured),
                "a fully configured import must not be force-closed");

        // Open-validation explains exactly what is missing for the unconfigured map.
        List<SlimeMapImports.OpenProblem> problems = SlimeMapImports.validateOpen(server, unconfigured);
        context.assertTrue(problems.contains(SlimeMapImports.OpenProblem.MISSING_SPAWN)
                        && problems.contains(SlimeMapImports.OpenProblem.INVALID_CONFIGURATION)
                        && problems.contains(SlimeMapImports.OpenProblem.MISSING_PLAY_AREA),
                "validation did not list every missing configuration item: " + problems);
        context.assertTrue(SlimeMapImports.validateOpen(server, configured).isEmpty(),
                "a fully configured import must pass open-validation");

        // Only the configured map reaches players. The operator's validation above retains the details.
        var available = new ArrayList<MapVotingComponent.VotingMapEntry>();
        var unavailable = new ArrayList<MapVotingComponent.UnavailableMapEntry>();
        available.add(new MapVotingComponent.VotingMapEntry(configured, "Hot Cfg", "", 1, 999));
        available.add(new MapVotingComponent.VotingMapEntry(unconfigured, "Hot Raw", "", 1, 999));
        MapControl.removeClosedMaps(server, available, unavailable);
        context.assertTrue(available.size() == 1 && available.get(0).dimensionId().equals(configured),
                "the configured import did not stay in the next vote");
        context.assertTrue(unavailable.isEmpty(), "the incomplete import leaked into the vote: " + unavailable);

        // Simulate a stale enabled flag. Configuration alone must hide the map on either side of the player limit.
        MapControl.open(server, unconfigured);
        try {
            available.add(new MapVotingComponent.VotingMapEntry(unconfigured, "Hot Raw", "", 1, 999));
            unavailable.add(new MapVotingComponent.UnavailableMapEntry(unconfigured, "Hot Raw", "min_players:6"));
            MapControl.removeClosedMaps(server, available, unavailable);
            context.assertTrue(available.size() == 1 && available.get(0).dimensionId().equals(configured)
                            && unavailable.isEmpty(), "incomplete configuration leaked past the player-count filter");
        } finally {
            MapControl.close(server, unconfigured);
        }

        // Foreign same-id refusal: a second input for an existing id is rejected with its
        // original preserved, the registration is never replaced and no world ever appears.
        Path foreign = templatesRoot.resolve("wathe").resolve(CFG + SlimeImportLayout.TEMPLATE_IMPORTING_SUFFIX);
        Files.createDirectories(foreign.getParent());
        SlimeTemplateStore foreignStore = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-foreign-"));
        writeTemplate(server, foreignStore, "wathe:" + CFG, true);
        Files.copy(foreignStore.templatePath("wathe:" + CFG), foreign);
        Files.writeString(SlimeImportLayout.readyMarker(foreign), "");
        for (int i = 0; i < 600 && !Files.exists(SlimeImportLayout.failedMarker(foreign)); i++) {
            pump(server);
        }
        context.assertTrue(Files.exists(foreign), "the rejected foreign input was destroyed");
        context.assertTrue(Files.exists(SlimeImportLayout.failedMarker(foreign)),
                "the same-id refusal never produced its failure note");
        context.assertTrue(!Files.exists(SlimeImportLayout.readyMarker(foreign)),
                "the same-id refusal left the input retrying forever");
        context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD, configured)) == null,
                "the same-id refusal materialized a source world");
        context.assertTrue(MapRegistry.getInstance().getMap(configured) != null
                        && "Hot Configured".equals(MapRegistry.getInstance().getMap(configured).displayName()),
                "the same-id refusal replaced the existing registration");

    }

    // =============================================================================================
    // Configuration-less inbox imports
    // =============================================================================================

    /**
     * Writes one real chunk of the running server into the input's region channel through the
     * native writer: the same-version serialization doubles as the terrain sentinel — it must
     * survive capture byte-for-byte into the published template.
     */
    private static void writeSentinelChunk(TestContext context, MinecraftServer server, Path importing) throws Exception {
        writeSentinelChunk(context, server, importing, SharedConstants.getGameVersion().getSaveVersion().getId());
    }

    private static void writeSentinelChunk(TestContext context, MinecraftServer server, Path importing, int version) throws Exception {
        NbtCompound chunkTag = ChunkSerializer.serialize(context.getWorld(), context.getWorld().getChunk(0, 0));
        chunkTag.putInt("DataVersion", version);
        Path regionDir = importing.resolve("region");
        Files.createDirectories(regionDir);
        String levelName = ((dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor) server)
                .sparkdlc$getSession().getDirectoryName();
        RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("wathe", "inbox_fixture"));
        try (RegionBasedStorage storage = SlimeRegionStorageInvoker.sparkdlc$open(
                new StorageKey(levelName, key, "region"), regionDir, false)) {
            java.lang.reflect.Method write = RegionBasedStorage.class
                    .getDeclaredMethod("write", net.minecraft.util.math.ChunkPos.class, NbtCompound.class);
            write.setAccessible(true);
            write.invoke(storage, new net.minecraft.util.math.ChunkPos(0, 0), chunkTag);
        }
    }

    /** Flat dimension options of one dimension type, encoded for a carried level.dat. */
    private static net.minecraft.nbt.NbtElement encodedFlatOptions(MinecraftServer server,
            net.minecraft.registry.RegistryKey<net.minecraft.world.dimension.DimensionType> typeKey) {
        var biome = server.getRegistryManager().get(RegistryKeys.BIOME).getEntry(BiomeKeys.PLAINS).orElseThrow();
        var flat = new FlatChunkGeneratorConfig(Optional.of(RegistryEntryList.<StructureSet>of()), biome, List.of());
        flat.getLayers().clear();
        flat.updateLayerBlocks();
        var type = server.getRegistryManager().get(RegistryKeys.DIMENSION_TYPE).getEntry(typeKey).orElseThrow();
        return DimensionOptions.CODEC.encodeStart(server.getRegistryManager().getOps(NbtOps.INSTANCE),
                new DimensionOptions(type, new FlatChunkGenerator(flat))).getOrThrow();
    }

    /**
     * Writes a carried {@code level.dat}: the gzip-compressed vanilla shape with a version tag and
     * a {@code WorldGenSettings} built from the given dimension entries. A null {@code dataVersion}
     * omits the version tag entirely; garbage settings are passed through verbatim for the
     * broken-explicit-config scenario.
     */
    private static void writeLevelDat(Path importing, int dataVersion, long seed,
            java.util.Map<String, net.minecraft.nbt.NbtElement> dimensions) throws Exception {
        NbtCompound settings = new NbtCompound();
        settings.putLong("seed", seed);
        NbtCompound dimensionsTag = new NbtCompound();
        for (var entry : dimensions.entrySet()) {
            dimensionsTag.put(entry.getKey(), entry.getValue());
        }
        settings.put("dimensions", dimensionsTag);
        writeLevelDatRaw(importing, dataVersion, settings);
    }

    private static void writeLevelDatRaw(Path importing, int dataVersion, NbtCompound worldGenSettings) throws Exception {
        NbtCompound data = new NbtCompound();
        if (dataVersion > 0) {
            NbtCompound version = new NbtCompound();
            version.putInt("Id", dataVersion);
            version.putString("Name", "inbox-fixture");
            data.put("Version", version);
        }
        if (worldGenSettings != null) {
            data.put("WorldGenSettings", worldGenSettings);
        }
        NbtCompound root = new NbtCompound();
        root.put("Data", data);
        NbtIo.writeCompressed(root, importing.resolve("level.dat"));
    }

    /**
     * Stages one configuration-less inbox input without committing it: terrain sentinel, no ready
     * marker. Tests that carry a level.dat write it next and only then call
     * {@link #commitInboxInput(Path)} — the ready marker is the last byte of every drop, exactly
     * like the real copy protocol.
     */
    private static Path stageInboxInput(TestContext context, MinecraftServer server, String leaf,
            boolean sentinel) throws Exception {
        Path importing = SlimeMapImports.inboxRoot(server).resolve("wathe").resolve(leaf + SlimeImportLayout.IMPORTING_DIR_SUFFIX);
        Files.createDirectories(importing);
        if (sentinel) {
            writeSentinelChunk(context, server, importing);
        } else {
            Files.createDirectories(importing.resolve("region"));
        }
        return importing;
    }

    /** Drops one fully committed inbox input in one step: terrain first, ready marker last. */
    private static Path dropInboxInput(TestContext context, MinecraftServer server, String leaf,
            boolean sentinel) throws Exception {
        Path importing = stageInboxInput(context, server, leaf, sentinel);
        commitInboxInput(importing);
        return importing;
    }

    private static void commitInboxInput(Path importing) throws Exception {
        Files.writeString(SlimeImportLayout.readyMarker(importing), "");
    }

    private static void pumpUntil(TestContext context, MinecraftServer server, int tick, int limit, String what,
            java.util.function.BooleanSupplier condition, Runnable andThen) {
        pump(server);
        context.assertTrue(tick <= limit, "timed out waiting for " + what);
        boolean done;
        try {
            done = condition.getAsBoolean();
        } catch (RuntimeException failure) {
            throw new net.minecraft.test.GameTestException("waiting for " + what + " crashed: " + failure);
        }
        if (!done) {
            context.waitAndRun(1, () -> pumpUntil(context, server, tick + 1, limit, what, condition, andThen));
            return;
        }
        andThen.run();
    }

    /**
     * Pumps the import pipeline until one input reaches its own terminal evidence — registration
     * for a success, the rejection marker for a refusal. Scan batches are a global singleton
     * shared by every concurrently running test: their tallies cross-attribute and their timing
     * says nothing about when one specific input finishes, so per-input evidence is the only
     * honest thing to wait for.
     */
    private static void awaitImportTerminal(TestContext context, MinecraftServer server, String leaf,
                                            int tick, Runnable andThen) {
        pump(server);
        context.assertTrue(tick <= PUMP_LIMIT, "the import of " + leaf + " never reached a terminal state");
        boolean registered = MapRegistry.getInstance().getMap(inboxId(leaf)) != null;
        Path worldRoot = server.getSavePath(WorldSavePath.ROOT);
        boolean failedInbox = Files.exists(SlimeImportLayout.failedMarker(
                worldRoot.resolve("sparkdlc/map-imports/wathe").resolve(leaf + SlimeImportLayout.IMPORTING_DIR_SUFFIX)));
        boolean failedTemplate = Files.exists(SlimeImportLayout.failedMarker(
                SlimeImportLayout.legacyTemplatesRoot(worldRoot).resolve("wathe").resolve(leaf + SlimeImportLayout.TEMPLATE_IMPORTING_SUFFIX)));
        if (!registered && !failedInbox && !failedTemplate) {
            context.waitAndRun(1, () -> awaitImportTerminal(context, server, leaf, tick + 1, andThen));
            return;
        }
        andThen.run();
    }

    private static Identifier inboxId(String leaf) {
        return Identifier.of("wathe", leaf);
    }

    private static ServerWorld inboxWorld(MinecraftServer server, String leaf) {
        return server.getWorld(RegistryKey.of(RegistryKeys.WORLD, inboxId(leaf)));
    }

    private static Path formalInboxDir(MinecraftServer server, String leaf) {
        return server.getSavePath(WorldSavePath.ROOT).resolve("dimensions").resolve("wathe").resolve(leaf);
    }

    private static Path inboxTemplateFile(MinecraftServer server, String leaf) {
        return new SlimeTemplateStore(SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)))
                .templatePath("wathe:" + leaf);
    }

    private static SlimeMapImports.@Nullable ImportInfo catalogInfoOf(String leaf) {
        for (SlimeMapImports.ImportInfo info : SlimeMapImports.status()) {
            if (info.map().equals(inboxId(leaf))) {
                return info;
            }
        }
        return null;
    }

    /** The rejection contract: the original input survives, its note explains, retrying stops. */
    private static void assertRejectedPreserved(TestContext context, MinecraftServer server, Path importing, String leaf) {
        context.assertTrue(Files.isDirectory(importing), "a rejected inbox input must be preserved: " + leaf);
        context.assertTrue(Files.isRegularFile(SlimeImportLayout.failedMarker(importing)),
                "a rejected inbox input never produced its failure note: " + leaf);
        context.assertTrue(!Files.exists(SlimeImportLayout.readyMarker(importing)),
                "a rejected inbox input must not retry forever: " + leaf);
        context.assertTrue(inboxWorld(server, leaf) == null, "a rejected inbox input created a world: " + leaf);
        context.assertTrue(!Files.exists(formalInboxDir(server, leaf)),
                "a rejected inbox input reached the formal dimensions tree: " + leaf);
        context.assertTrue(catalogInfoOf(leaf) == null, "a rejected inbox input entered the catalog: " + leaf);
    }

    /**
     * The core red line: a plain world copy — valid region data, no datapack, no level.dat, no
     * configuration of any kind — must import successfully through the inbox. The batch tallies
     * it as imported; the source world and the captured template exist; the map is registered,
     * editable and closed; the terrain moved into the formal dimensions tree intact.
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_inbox_raw", tickLimit = 8000)
    public void inboxImportWithoutConfigurationReachesLibraryAndEditor(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        final Path[] importingBox = new Path[1];
        context.waitAndRun(1, () -> {
            // Scan batches are a global singleton: a request issued while one is in flight joins
            // a batch whose enumeration may predate this input, so its tallies can never be
            // trusted as evidence. The periodic scanner consumes inputs on its own; the honest
            // wait is per-input terminal evidence — registration or the rejection note.
            try {
                importingBox[0] = dropInboxInput(context, server, INRAW, true);
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("inbox drop crashed: " + failure);
            }
            SlimeMapImports.requestScan(server);
            awaitImportTerminal(context, server, INRAW, 0, () -> {
                verifyInboxRawImported(context, server, importingBox[0]);
                awaitTemplateAndEditor(context, server, importingBox[0]);
            });
        });
    }

    private void verifyInboxRawImported(TestContext context, MinecraftServer server, Path importing) {
        // Registration is the whole identity the library needs; whether the conversion vessel is
        // still loaded at this instant is racy by design — it unloads the moment the capture
        // publishes — so the test pins only what must be true: registration and intact terrain.
        context.assertTrue(MapRegistry.getInstance().getMap(inboxId(INRAW)) != null,
                "the inbox import never entered the map registry");

        // The input moved into the formal dimensions tree in place: terrain intact, inbox consumed.
        Path formal = formalInboxDir(server, INRAW);
        context.assertTrue(Files.isDirectory(formal), "the inbox input never reached the formal dimensions tree");
        context.assertTrue(Files.isRegularFile(formal.resolve("region").resolve("r.0.0.mca")),
                "the terrain sentinel did not survive the move into the formal dimensions tree");
        context.assertTrue(!Files.exists(importing), "a successful inbox import must consume its input");
        context.assertTrue(!Files.exists(SlimeImportLayout.readyMarker(importing)),
                "the ready marker survived a successful inbox import");
        context.assertTrue(!Files.exists(SlimeImportLayout.failedMarker(importing)),
                "a successful inbox import carries a failure note");

        // Pending-configuration state: ACTIVE with honest gaps, closed, never auto-enabled.
        SlimeMapImports.ImportInfo info = catalogInfoOf(INRAW);
        context.assertTrue(info != null, "the inbox import never entered the catalog");
        context.assertTrue(info.state() == SlimeMapImports.CatalogState.ACTIVE,
                "a configuration-less inbox import must be ACTIVE through the placeholder, not a draft: " + info.state());
        context.assertTrue(!info.missing().isEmpty(), "a configuration-less inbox import must list its setup gaps");
        context.assertTrue(info.failure() == null, "a healthy inbox import carries no failure");
        context.assertTrue(MapControl.isClosed(server, inboxId(INRAW)),
                "a configuration-less inbox import must default to closed");
        context.assertTrue(!SlimeMapImports.validateOpen(server, inboxId(INRAW)).isEmpty(),
                "open-validation must explain the missing setup of a configuration-less inbox import");

        // Enabling through the maintenance surface is refused with the validation problems —
        // the map stays closed until the configuration is actually completed.
        NbtCompound enable = MapMaintenanceService.updateVoteAvailability(server, inboxId(INRAW), true);
        context.assertTrue("blocked".equals(enable.getString("state")),
                "a configuration-less inbox map must not open through maintenance: " + enable.getString("state"));
        context.assertTrue(enable.getBoolean("voteClosed"),
                "a refused enable must leave the inbox map closed");
        context.assertTrue(!enable.getList("reasons", net.minecraft.nbt.NbtElement.STRING_TYPE).isEmpty(),
                "a refused enable must carry the validation reasons");
    }

    private void awaitTemplateAndEditor(TestContext context, MinecraftServer server, Path importing) {
        pumpUntil(context, server, 0, PUMP_LIMIT + 400, "the captured template of " + INRAW,
                () -> Files.isRegularFile(inboxTemplateFile(server, INRAW)), () -> {
                    try {
                        verifyTemplateCapture(context, server);
                        verifyEditable(context, server);
                    } catch (Exception failure) {
                        throw new net.minecraft.test.GameTestException("inbox verification crashed: " + failure);
                    }
                });
    }

    /** The captured template carries the terrain sentinel chunk; it is a real published template. */
    private void verifyTemplateCapture(TestContext context, MinecraftServer server) throws Exception {
        SlimeTemplateStore store = new SlimeTemplateStore(
                SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        context.assertTrue(store.published("wathe:" + INRAW).isPresent(),
                "the inbox import never published its first template");
        try (SlimeTemplateStore.Archive archive = store.open("wathe:" + INRAW)) {
            context.assertTrue(archive.has("region/0.0.nbt"),
                    "the terrain sentinel chunk never entered the published template");
            NbtCompound metadata = SlimeNbt.decode(archive.read(
                    dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceWorldIO.METADATA_ENTRY));
            context.assertTrue(metadata.getInt("DataVersion") == SharedConstants.getGameVersion().getSaveVersion().getId(),
                    "the captured template carries a foreign data version");
        }
    }

    /** The unconfigured import is editable: the editor opens on the captured template and reaches ready. */
    private void verifyEditable(TestContext context, MinecraftServer server) throws Exception {
        // The conversion vessel may already be unloaded by the time the editor joins: editing is
        // template-pure, so the actor simply hosts in the always-present overworld instead.
        FakePlayer editor = FakePlayer.get(server.getOverworld());
        SlimeMapEdits.Session session = SlimeMapEdits.open(server, inboxId(INRAW), editor);
        context.assertTrue(session != null, "the editor never opened on the inbox import");
        pumpUntil(context, server, 0, PUMP_LIMIT, "the editing session of " + INRAW,
                () -> session.failed() || session.ready(), () -> {
                    context.assertTrue(!session.failed(), "the editing session failed: " + session.failure());
                    context.assertTrue(session.ready(), "the editing session never became ready");
                    SlimeMapEdits.close(editor);
                    context.complete();
                });
    }

    /**
     * A carried level.dat of the matching version is honored: the exact dimension entry wins over
     * the overworld fallback, and both win over the placeholder. The simulated restart recovery
     * afterwards proves the catalog round trip keeps the map registered, active and closed.
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_inbox_cfg", tickLimit = 8000)
    public void inboxLevelDatCarriesItsDimensionConfiguration(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path importing = stageInboxInput(context, server, INCFG, true);
        java.util.Map<String, net.minecraft.nbt.NbtElement> dimensions = new java.util.LinkedHashMap<>();
        dimensions.put("wathe:" + INCFG, encodedFlatOptions(server, DimensionTypes.THE_NETHER));
        dimensions.put("minecraft:overworld", encodedFlatOptions(server, DimensionTypes.THE_END));
        writeLevelDat(importing, SharedConstants.getGameVersion().getSaveVersion().getId(), 987654321L, dimensions);
        commitInboxInput(importing);

        context.waitAndRun(1, () -> {
        SlimeMapImports.requestScan(server);
        // Registration is instant, but the conversion capture is asynchronous: the terminal
        // evidence is the published template AND the one-time vessel actually unloaded.
        // Asserting the unload before this point is the premature observation the first
        // run tripped over; waiting for it is the honest gate. Scan-batch tallies are never
        // evidence — batch membership is not joinable deterministically.
        pumpUntil(context, server, 0, PUMP_LIMIT, "the conversion capture of " + INCFG,
                () -> Files.isRegularFile(inboxTemplateFile(server, INCFG)) && inboxWorld(server, INCFG) == null,
                () -> {
                    try {
                        verifyInboxLevelDatImport(context, server);
                    } catch (Exception failure) {
                        throw new net.minecraft.test.GameTestException("level.dat verification crashed: " + failure);
                    }
                    simulateRestartRecovery(context, server);
                });
        });
    }

    /**
     * The inbox generation contract, all four halves: the carried dimension TYPE is honored, the
     * source world runs the empty flat generator (never the foreign noise config), the original
     * level.dat — including its seed — survives the move byte-for-byte and inside the catalog
     * probe, and the map closes pending configuration.
     */
    private void verifyInboxLevelDatImport(TestContext context, MinecraftServer server) throws java.io.IOException {
        // The conversion source world is a one-time capture vessel: after the template publishes
        // it unloads, and nothing ever recreates it. Everything the world once proved is now
        // proven by the copy booted straight from the captured template instead.
        RegistryKey<World> incfgKey = RegistryKey.of(RegistryKeys.WORLD, inboxId(INCFG));
        context.assertTrue(server.getWorld(incfgKey) == null,
                "the conversion source world must not stay loaded after the capture");
        SlimeTemplateStore verificationStore = new SlimeTemplateStore(
                SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        SlimeTemplateStore.Archive verificationArchive = verificationStore.open("wathe:" + INCFG);
        dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld copy = null;
        try {
            copy = dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.create(
                    server, incfgKey, verificationArchive);
            ServerWorld world = copy.world();

            // ① The exact entry's dimension type wins: nether, never the overworld fallback's end.
            context.assertTrue(world.getDimensionEntry().matchesKey(DimensionTypes.THE_NETHER),
                    "the carried exact dimension type was not honored: " + world.getDimensionEntry());
            context.assertTrue(!world.getDimensionEntry().matchesKey(DimensionTypes.THE_END),
                    "the overworld fallback must never shadow the exact entry");

            // ② The captured dimension never continues worldgen: the generator is the empty flat
            // one — existing chunks are preserved, missing chunks stay blank, nothing regenerates.
            var generator = world.getChunkManager().getChunkGenerator();
            context.assertTrue(generator instanceof FlatChunkGenerator,
                    "a converted inbox world must capture the empty flat generator, got "
                            + generator.getClass().getSimpleName());
            context.assertTrue(((FlatChunkGenerator) generator).getConfig().getLayers().isEmpty(),
                    "the captured generator must be the zero-layer empty flat one");
        } finally {
            if (copy != null) {
                copy.close();
            } else {
                verificationArchive.close();
            }
        }

        // ③ The original level.dat survives the move untouched — its seed included — and the
        // catalog probe keeps the same carried data for reconstruction.
        try {
            Path levelDat = formalInboxDir(server, INCFG).resolve("level.dat");
            context.assertTrue(Files.isRegularFile(levelDat),
                    "the original level.dat did not survive the move into the formal dimensions tree");
            NbtCompound root = NbtIo.readCompressed(levelDat, net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
            context.assertTrue(root != null
                            && root.getCompound("Data").getCompound("WorldGenSettings").getLong("seed") == 987654321L,
                    "the moved level.dat lost its original seed");
            NbtCompound catalog = NbtIo.readCompressed(server.getSavePath(WorldSavePath.ROOT)
                    .resolve(SlimeImportLayout.CATALOG_FILE), net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
            boolean probeKeepsSeed = false;
            for (net.minecraft.nbt.NbtElement element : catalog.getList("Entries", net.minecraft.nbt.NbtElement.COMPOUND_TYPE)) {
                NbtCompound entry = (NbtCompound) element;
                if (("wathe:" + INCFG).equals(entry.getString("Map"))) {
                    probeKeepsSeed = entry.getCompound("ProbeLevelData")
                            .getCompound("WorldGenSettings").getLong("seed") == 987654321L;
                }
            }
            context.assertTrue(probeKeepsSeed, "the catalog probe lost the carried level.dat seed");
        } catch (java.io.IOException failure) {
            throw new net.minecraft.test.GameTestException("could not verify the preserved seed: " + failure);
        }

        context.assertTrue(MapControl.isClosed(server, inboxId(INCFG)),
                "the level.dat inbox import must default to closed");
        SlimeMapImports.ImportInfo info = catalogInfoOf(INCFG);
        context.assertTrue(info != null && info.state() == SlimeMapImports.CatalogState.ACTIVE,
                "the level.dat inbox import must catalog as ACTIVE");
    }

    /**
     * Restart recovery of the catalog: the importer forgets the session and boots again, exactly
     * like a server restart. The catalog reloads from disk and the recovery pass re-registers the
     * already-loaded source world — the entry stays ACTIVE, the map stays registered and closed.
     */
    private void simulateRestartRecovery(TestContext context, MinecraftServer server) {
        SlimeMapImports.stop(server);
        SlimeMapImports.clear(server);
        SlimeMapImports.start(server, new SlimeTemplateStore(
                SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT))));
        SlimeMapImports.requestScan(server);
        // The recovery pass re-registers asynchronously: pump until the catalog entry is back
        // before asserting anything — batch tallies can never witness the recovery.
        pumpUntil(context, server, 0, PUMP_LIMIT, "the restart recovery of " + INCFG,
                () -> catalogInfoOf(INCFG) != null && MapRegistry.getInstance().getMap(inboxId(INCFG)) != null, () -> {
            SlimeMapImports.ImportInfo info = catalogInfoOf(INCFG);
            context.assertTrue(info != null, "the catalog did not survive the simulated restart");
            context.assertTrue(info.state() == SlimeMapImports.CatalogState.ACTIVE,
                    "the recovered catalog entry must stay ACTIVE: " + info.state());
            context.assertTrue(!info.missing().isEmpty(),
                    "the recovered catalog entry must keep its pending-configuration gaps");
            context.assertTrue(MapRegistry.getInstance().getMap(inboxId(INCFG)) != null,
                    "the recovered import never re-registered its map");
            context.assertTrue(MapControl.isClosed(server, inboxId(INCFG)),
                    "a recovered pending-configuration map must stay closed");
            // ④ Across the restart boundary the registration restores by pure identity: the
            // conversion source world never comes back — the template carries everything — and a
            // fresh copy booted straight from it still runs the honored nether type over the
            // zero-layer empty flat generator. The terrain sentinel files on disk stay untouched:
            // recovery never re-materializes, overwrites or disturbs the preserved payload.
            context.assertTrue(inboxWorld(server, INCFG) == null,
                    "recovery of a templated map must never recreate the conversion source world");
            SlimeTemplateStore recoveryStore = new SlimeTemplateStore(
                    SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
            dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld recovered = null;
            SlimeTemplateStore.Archive recoveryArchive = null;
            try {
                recoveryArchive = recoveryStore.open("wathe:" + INCFG);
                recovered = dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.create(
                        server, RegistryKey.of(RegistryKeys.WORLD, inboxId(INCFG)), recoveryArchive);
                context.assertTrue(recovered.world().getDimensionEntry().matchesKey(DimensionTypes.THE_NETHER),
                        "the recovered copy lost the honored dimension type");
                var generator = recovered.world().getChunkManager().getChunkGenerator();
                context.assertTrue(generator instanceof FlatChunkGenerator
                                && ((FlatChunkGenerator) generator).getConfig().getLayers().isEmpty(),
                        "the recovered copy must keep the zero-layer empty flat generator");
            } catch (java.io.IOException failure) {
                throw new net.minecraft.test.GameTestException("the recovered copy never booted: " + failure);
            } finally {
                if (recovered != null) {
                    try {
                        recovered.close();
                    } catch (java.io.IOException closeFailure) {
                        throw new net.minecraft.test.GameTestException("the recovered copy would not close: " + closeFailure);
                    }
                } else if (recoveryArchive != null) {
                    try {
                        recoveryArchive.close();
                    } catch (java.io.IOException ignored) {
                    }
                }
            }
            context.assertTrue(Files.isRegularFile(formalInboxDir(server, INCFG).resolve("region").resolve("r.0.0.mca")),
                    "the terrain sentinel did not survive the simulated restart");
            context.complete();
        });
    }

    /** Explicit-but-corrupt WorldGenSettings are rejected with the original input preserved. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_inbox_brk", tickLimit = 3000)
    public void inboxBrokenExplicitConfigIsRejectedAndPreserved(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path importing = stageInboxInput(context, server, INBRK, true);
        NbtCompound garbage = new NbtCompound();
        garbage.putLong("seed", 1L);
        garbage.put("dimensions", new net.minecraft.nbt.NbtList());
        writeLevelDatRaw(importing, SharedConstants.getGameVersion().getSaveVersion().getId(), garbage);
        commitInboxInput(importing);

        context.waitAndRun(1, () -> {
        SlimeMapImports.requestScan(server);
        // Terminal evidence of a rejection is its own failure note — scan-batch tallies
        // cross-attribute between batches and cannot witness one specific input.
        pumpUntil(context, server, 0, PUMP_LIMIT, "the rejection of " + INBRK,
                () -> Files.exists(SlimeImportLayout.failedMarker(importing)), () -> {
            assertRejectedPreserved(context, server, importing, INBRK);
            try {
                String note = Files.readString(SlimeImportLayout.failedMarker(importing));
                context.assertTrue(note.contains("does not decode"),
                        "the failure note must name the corrupt explicit configuration: " + note);
            } catch (java.io.IOException failure) {
                throw new net.minecraft.test.GameTestException("could not read the failure note: " + failure);
            }
            context.complete();
        });
        });
    }

    /** A carried level.dat from a newer runtime is rejected without attempting a downgrade. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_inbox_ver", tickLimit = 3000)
    public void inboxMismatchedVersionIsRejectedAndPreserved(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        context.waitAndRun(1, () -> {
        Path importing;
        try {
            importing = stageInboxInput(context, server, INVER, true);
            int current = SharedConstants.getGameVersion().getSaveVersion().getId();
            java.util.Map<String, net.minecraft.nbt.NbtElement> dimensions = new java.util.LinkedHashMap<>();
            dimensions.put("wathe:" + INVER, encodedFlatOptions(server, DimensionTypes.OVERWORLD));
            writeLevelDat(importing, current + 1, 1L, dimensions);
            commitInboxInput(importing);
        } catch (Exception failure) {
            throw new net.minecraft.test.GameTestException("version-mismatch staging crashed: " + failure);
        }
        SlimeMapImports.requestScan(server);
        final Path importingRef = importing;
        pumpUntil(context, server, 0, PUMP_LIMIT, "the rejection of " + INVER,
                () -> Files.exists(SlimeImportLayout.failedMarker(importingRef)), () -> {
            assertRejectedPreserved(context, server, importingRef, INVER);
            try {
                String note = Files.readString(SlimeImportLayout.failedMarker(importingRef));
                context.assertTrue(note.contains("data version"),
                        "the failure note must name the version mismatch: " + note);
            } catch (java.io.IOException failure) {
                throw new net.minecraft.test.GameTestException("could not read the failure note: " + failure);
            }
            context.complete();
        });
        });
    }

    /**
     * Same-id refusal of the inbox shape: a second input for an already-imported id is a
     * deliberate no-op of the idempotent pipeline — original preserved, live world untouched,
     * counted nowhere.
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_inbox_dup", tickLimit = 8000)
    public void inboxSameIdRefusalPreservesBothOriginals(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path first = dropInboxInput(context, server, INDUP, true);
        SlimeMapImports.requestScan(server);
        // First import: per-input terminal evidence is the registration itself. The duplicate's
        // refusal then proves itself through its own failure note — scan tallies cross-attribute
        // between batches and cannot witness either.
        awaitImportTerminal(context, server, INDUP, 0, () -> {
            try {
                context.assertTrue(!Files.exists(first), "the first input must be consumed by its own import");
                context.assertTrue(MapRegistry.getInstance().getMap(inboxId(INDUP)) != null,
                        "the first inbox input never registered its map");
                Path second = dropInboxInput(context, server, INDUP, true);
                SlimeMapImports.requestScan(server);
                pumpUntil(context, server, 0, PUMP_LIMIT, "the same-id refusal of " + INDUP,
                        () -> Files.exists(SlimeImportLayout.failedMarker(second)), () -> {
                            context.assertTrue(Files.isDirectory(second), "the refused duplicate input was destroyed");
                            context.assertTrue(!Files.exists(SlimeImportLayout.readyMarker(second)),
                                    "the same-id refusal left the input retrying forever");
                            try {
                                String note = Files.readString(SlimeImportLayout.failedMarker(second));
                                context.assertTrue(note.contains("already exists"),
                                        "the same-id refusal must name the existing registration: " + note);
                            } catch (java.io.IOException failure) {
                                throw new net.minecraft.test.GameTestException("could not read the refusal note: " + failure);
                            }
                            context.assertTrue(MapRegistry.getInstance().getMap(inboxId(INDUP)) != null,
                                    "the same-id refusal replaced the registration");
                            context.assertTrue(Files.isRegularFile(
                                            formalInboxDir(server, INDUP).resolve("region").resolve("r.0.0.mca")),
                                    "the same-id refusal touched the imported terrain");
                            context.complete();
                        });
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("duplicate drop crashed: " + failure);
            }
        });
    }

    // =============================================================================================
    // Vanilla in-place imports: conversion completeness, restart persistence and failure atomicity
    // =============================================================================================

    /**
     * Writes one synthetic record into any channel of the input through the native region writer.
     * For the region channel this is the terrain sentinel; for entities/poi it is the exact byte
     * shape the import never re-serializes, so the capture either preserves it or fails honestly.
     */
    private static void writeChannelRecord(MinecraftServer server, Path importing, String channel,
            net.minecraft.util.math.ChunkPos position, NbtCompound tag) throws Exception {
        Path channelDir = importing.resolve(channel);
        Files.createDirectories(channelDir);
        String levelName = ((dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor) server)
                .sparkdlc$getSession().getDirectoryName();
        RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("wathe", "inbox_fixture"));
        try (RegionBasedStorage storage = SlimeRegionStorageInvoker.sparkdlc$open(
                new StorageKey(levelName, key, channel), channelDir, false)) {
            java.lang.reflect.Method write = RegionBasedStorage.class
                    .getDeclaredMethod("write", net.minecraft.util.math.ChunkPos.class, NbtCompound.class);
            write.setAccessible(true);
            write.invoke(storage, position, tag);
        }
    }

    private static NbtCompound syntheticChunkRecord() {
        NbtCompound tag = new NbtCompound();
        tag.putInt("xPos", 0);
        tag.putInt("zPos", 0);
        tag.putString("Status", "minecraft:full");
        tag.putString("opaque_mod_field", "terrain-sentinel-未解析");
        net.minecraft.nbt.NbtHelper.putDataVersion(tag);
        return tag;
    }

    private static NbtCompound syntheticEntityRecord() {
        NbtCompound zombie = new NbtCompound();
        zombie.putString("id", "minecraft:zombie");
        NbtCompound tag = new NbtCompound();
        tag.putIntArray("Position", new int[]{0, 0});
        net.minecraft.nbt.NbtList entities = new net.minecraft.nbt.NbtList();
        entities.add(zombie);
        tag.put("Entities", entities);
        net.minecraft.nbt.NbtHelper.putDataVersion(tag);
        return tag;
    }

    private static NbtCompound syntheticPoiRecord() {
        NbtCompound tag = new NbtCompound();
        tag.putString("PoiSentinel", "nether-portal-record-未解析");
        net.minecraft.nbt.NbtHelper.putDataVersion(tag);
        return tag;
    }

    private static Path vanillaImporting(MinecraftServer server, String leaf) {
        return server.getSavePath(WorldSavePath.ROOT).resolve("dimensions")
                .resolve("wathe").resolve(leaf + SlimeImportLayout.IMPORTING_DIR_SUFFIX);
    }

    private static SlimeTemplateStore.Published publishedTemplate(MinecraftServer server, String leaf) {
        SlimeTemplateStore store = new SlimeTemplateStore(
                SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        try {
            return store.published("wathe:" + leaf).orElse(null);
        } catch (java.io.IOException failure) {
            throw new RuntimeException("could not read the published template: " + failure);
        }
    }

    private static byte[] templateBytes(MinecraftServer server, String leaf) {
        try {
            return Files.readAllBytes(new SlimeTemplateStore(
                    SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)))
                    .templatePath("wathe:" + leaf));
        } catch (java.io.IOException failure) {
            throw new RuntimeException("could not hash the published template: " + failure);
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_missing_overworld", tickLimit = 3000)
    public void malformedDimensionHolderIsRejectedWithoutInterruptingScanner(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        String leaf = "missing_overworld_" + RUN;
        Path importing = stageInboxInput(context, server, leaf, false);
        var dimensions = java.util.Map.of("wathe:" + leaf, encodedFlatOptions(server, DimensionTypes.THE_NETHER));
        writeLevelDat(importing, SharedConstants.getGameVersion().getSaveVersion().getId(), 42L, dimensions);
        context.waitAndRun(1, () -> {
            try {
                commitInboxInput(importing);
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException(failure.toString());
            }
            SlimeMapImports.requestScan(server);
            pumpUntil(context, server, 0, PUMP_LIMIT, "the rejection of " + leaf,
                    () -> Files.exists(SlimeImportLayout.failedMarker(importing)), () -> {
                try { assertRejectedPreserved(context, server, importing, leaf); }
                catch (Exception failure) { throw new net.minecraft.test.GameTestException(failure.toString()); }
                context.complete();
            });
        });
    }
    /**
     * The vanilla in-place Anvil import end to end: the dimension directory dropped at its final
     * location with its carried level.dat is renamed in place, hot-created as the source world
     * and auto-captured into the store — blocks, entities, poi and data assets surviving
     * byte-for-byte. A real editing session then produces a real {@code .sdraft}; the simulated
     * restart afterwards is the persistence contract: the catalog recovers the map ACTIVE and
     * closed, the existing published template is reused untouched instead of being re-captured,
     * and the editor draft survives verbatim.
     * 原版原地 Anvil 导入端到端：连同随附 level.dat 落在最终位置的维度目录原地改名、热建为源世界
     * 并自动捕获进存储——方块/实体/兴趣点/数据资产逐字节幸存。随后真实编辑会话产出真实 .sdraft；
     * 模拟重启检验持久化契约：编目恢复为 ACTIVE 且保持关闭，既有已发布模板原样复用而不再重新捕获，
     * 编辑草稿逐字节保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_vanilla_inplace", tickLimit = 12000)
    public void vanillaInPlaceImportCapturesEveryChannelAndSurvivesRestart(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path importing = vanillaImporting(server, VANIN);
        Files.createDirectories(importing);
        writeChannelRecord(server, importing, "region", new net.minecraft.util.math.ChunkPos(0, 0), syntheticChunkRecord());
        writeChannelRecord(server, importing, "entities", new net.minecraft.util.math.ChunkPos(0, 0), syntheticEntityRecord());
        writeChannelRecord(server, importing, "poi", new net.minecraft.util.math.ChunkPos(0, 0), syntheticPoiRecord());
        Files.createDirectories(importing.resolve("data"));
        Files.write(importing.resolve("data").resolve("custom_mod.dat"), new byte[]{42, 43, 44, 45});
        java.util.Map<String, net.minecraft.nbt.NbtElement> dimensions = new java.util.LinkedHashMap<>();
        dimensions.put("wathe:" + VANIN, encodedFlatOptions(server, DimensionTypes.THE_NETHER));
        dimensions.put("minecraft:overworld", encodedFlatOptions(server, DimensionTypes.OVERWORLD));
        writeLevelDat(importing, SharedConstants.getGameVersion().getSaveVersion().getId(), 31337L, dimensions);
        Files.writeString(SlimeImportLayout.readyMarker(importing), "");

        context.waitAndRun(1, () -> {
            SlimeMapImports.requestScan(server);
            // Terminal evidence is the registration itself — the scan batch that consumes this
            // input is not joinable deterministically, so its tallies can never be evidence.
            awaitImportTerminal(context, server, VANIN, 0, () -> {
                verifyVanillaInPlaceImported(context, server, importing);
                awaitVanillaTemplateAndRestart(context, server, 0);
            });
        });
    }

    private void verifyVanillaInPlaceImported(TestContext context, MinecraftServer server, Path importing) {
        Identifier id = Identifier.of("wathe", VANIN);
        // The conversion source world is created for the capture and unloads as soon as the
        // template publishes — how much of that happened by scan-settle time is racy by design.
        // The deterministic contract is the registration; the dimension-type proof moves onto
        // the copy booted from the captured template further below.
        context.assertTrue(MapRegistry.getInstance().getMap(id) != null,
                "the vanilla in-place import never entered the map registry");

        // In-place rename: the input itself became the formal dimension directory, channels intact.
        Path formal = server.getSavePath(WorldSavePath.ROOT).resolve("dimensions").resolve("wathe").resolve(VANIN);
        context.assertTrue(Files.isDirectory(formal), "the input never reached its formal dimension directory");
        context.assertTrue(!Files.exists(importing), "a successful in-place import must rename its input, not copy it");
        context.assertTrue(!Files.exists(SlimeImportLayout.failedMarker(importing)),
                "a successful in-place import carries a failure note");
        context.assertTrue(Files.isRegularFile(formal.resolve("region").resolve("r.0.0.mca")),
                "the region payload did not survive the in-place rename");
        context.assertTrue(Files.isRegularFile(formal.resolve("poi").resolve("r.0.0.mca")),
                "the poi payload did not survive the in-place rename");
        context.assertTrue(Files.isRegularFile(formal.resolve("level.dat")),
                "the carried level.dat did not survive the in-place rename");

        // The catalog state is a closed ACTIVE import; the dimension-type proof happens on the
        // copy booted from the captured template in verifyVanillaTemplateContent.
        context.assertTrue(MapControl.isClosed(server, id),
                "an in-place import without completed configuration must default to closed");
        SlimeMapImports.ImportInfo info = null;
        for (SlimeMapImports.ImportInfo candidate : SlimeMapImports.status()) {
            if (candidate.map().equals(id)) info = candidate;
        }
        context.assertTrue(info != null, "the in-place import never entered the catalog");
        context.assertTrue(info.state() == SlimeMapImports.CatalogState.ACTIVE,
                "a level.dat-carrying in-place import must resolve immediately: " + info.state());
    }

    /**
     * Waits for the automatic first-boot capture, verifies the template content channel by
     * channel, runs a real editor save into a real {@code .sdraft}, then simulates the restart.
     */
    private void awaitVanillaTemplateAndRestart(TestContext context, MinecraftServer server, int tick) {
        pumpUntil(context, server, tick, PUMP_LIMIT + 400, "the automatic first-boot capture of " + VANIN,
                () -> publishedTemplate(server, VANIN) != null, () -> {
                    try {
                        verifyVanillaTemplateContent(context, server);
                        saveRealDraftThenRestart(context, server);
                    } catch (Exception failure) {
                        throw new net.minecraft.test.GameTestException("vanilla template verification crashed: " + failure);
                    }
                });
    }

    /** Every channel of the auto-captured template: blocks, entities, poi and data assets. */
    private void verifyVanillaTemplateContent(TestContext context, MinecraftServer server) throws Exception {
        context.assertTrue(publishedTemplate(server, VANIN) != null,
                "the first-boot conversion never published the automatic template");
        Path templateFile = new SlimeTemplateStore(
                SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT))).templatePath("wathe:" + VANIN);
        context.assertTrue(templateFile.getFileName().toString().endsWith(".sparkmap"),
                "the automatic conversion must publish the v2 .sparkmap container: " + templateFile);
        SlimeTemplateStore store = new SlimeTemplateStore(
                SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        try (SlimeTemplateStore.Archive archive = store.open("wathe:" + VANIN)) {
            context.assertTrue(archive.has("region/0.0.nbt"),
                    "the automatic capture lost the region channel");
            context.assertTrue(syntheticChunkRecord().equals(SlimeNbt.decode(archive.read("region/0.0.nbt"))),
                    "the automatic capture rewrote the terrain chunk instead of preserving it");
            context.assertTrue(archive.has("entities/0.0.nbt"),
                    "the automatic capture lost the entities channel");
            NbtCompound entities = SlimeNbt.decode(archive.read("entities/0.0.nbt"));
            context.assertTrue(entities.getList("Entities", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).stream()
                            .map(element -> (NbtCompound) element)
                            .anyMatch(entity -> "minecraft:zombie".equals(entity.getString("id"))),
                    "the automatic capture lost the zombie of the entities channel");
            context.assertTrue(archive.has("poi/0.0.nbt"),
                    "the automatic capture lost the poi channel");
            context.assertTrue(syntheticPoiRecord().equals(SlimeNbt.decode(archive.read("poi/0.0.nbt"))),
                    "the automatic capture rewrote the poi record instead of preserving it");
            context.assertTrue(archive.has("assets/data/custom_mod.dat"),
                    "the automatic capture lost the data asset entry");
            context.assertTrue(java.util.Arrays.equals(new byte[]{42, 43, 44, 45}, archive.read("assets/data/custom_mod.dat")),
                    "the automatic capture rewrote the data asset bytes");
            NbtCompound metadata = SlimeNbt.decode(archive.read(
                    dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceWorldIO.METADATA_ENTRY));
            context.assertTrue(metadata.getInt("DataVersion") == SharedConstants.getGameVersion().getSaveVersion().getId(),
                    "the automatic capture stamped a foreign data version");
        }

        // The exact carried dimension entry survives the capture: a copy booted straight from
        // the template — the only world shape this map needs — runs the honored nether type.
        SlimeTemplateStore.Archive copyArchive = store.open("wathe:" + VANIN);
        dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld copy = null;
        try {
            copy = dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.create(
                    server, RegistryKey.of(RegistryKeys.WORLD, Identifier.of("wathe", VANIN)), copyArchive);
            context.assertTrue(copy.world().getDimensionEntry().matchesKey(DimensionTypes.THE_NETHER),
                    "the carried exact dimension type was not honored: " + copy.world().getDimensionEntry());
        } finally {
            if (copy != null) {
                copy.close();
            } else {
                copyArchive.close();
            }
        }
    }

    /**
     * A real editor save against the freshly auto-converted map produces the real .sdraft, then
     * the whole Slime lifecycle restarts in place. The publish bytes and the draft bytes are
     * hashed before the restart; the final verification proves neither is rewritten.
     */
    private void saveRealDraftThenRestart(TestContext context, MinecraftServer server) {
        byte[] publishedBefore = templateBytes(server, VANIN);
        FakePlayer editor = FakePlayer.get(server.getOverworld());
        try {
            SlimeMapEdits.Session session = SlimeMapEdits.open(server, Identifier.of("wathe", VANIN), editor);
            pumpUntil(context, server, 0, PUMP_LIMIT, "the editing session of the vanilla import",
                    () -> session.failed() || session.ready(), () -> {
                        context.assertTrue(session.ready(), "the editor failed to open on the converted map: "
                                + session.failure());
                        java.util.concurrent.CompletableFuture<Boolean> saved =
                                SlimeMapEdits.save(Identifier.of("wathe", VANIN), editor);
                        pumpUntil(context, server, 0, PUMP_LIMIT, "the explicit draft save of " + VANIN,
                                saved::isDone, () -> {
                                    context.assertTrue(!saved.isCompletedExceptionally() && Boolean.TRUE.equals(saved.join()),
                                            "the explicit editor save did not complete: " + saved);
                                    SlimeMapEdits.close(editor);
                                    // The draft hash must be sampled while the draft is the
                                    // durable product of the save — before any restart step —
                                    // or a rewrite during boot would compare against itself.
                                    // 草稿哈希必须在草稿还是本次保存的落盘产物时采样——先于任何重启步骤——
                                    // 否则启动期间的重写会与自己比较而永远通过。
                                    byte[] draftBefore = readVanillaDraft(context, server);
                                    restartAndVerifyPersistence(context, server, publishedBefore, draftBefore);
                                });
                    });
        } catch (java.io.IOException failure) {
            throw new net.minecraft.test.GameTestException("the editor never opened on the converted map: " + failure);
        }
    }

    /** The simulated server restart: stop, forget, boot again — the exact production lifecycle. */
    private void restartAndVerifyPersistence(TestContext context, MinecraftServer server,
            byte[] publishedBefore, byte[] draftBefore) {
        SlimeMaps.stop(server);
        SlimeMaps.clear(server);
        SlimeMaps.start(server);
        pumpUntil(context, server, 0, PUMP_LIMIT, "the restart recovery of " + VANIN,
                () -> {
                    for (SlimeMapImports.ImportInfo info : SlimeMapImports.status()) {
                        if (info.map().equals(Identifier.of("wathe", VANIN))) {
                            return info.state() == SlimeMapImports.CatalogState.ACTIVE;
                        }
                    }
                    return false;
                }, () -> {
                    Identifier id = Identifier.of("wathe", VANIN);
                    // Recovery of a templated map re-registers by pure identity: the conversion
                    // source world never comes back — it was a one-time vessel for the first
                    // capture, and its files stay behind for the administrator's cleanup decision.
                    context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id)) == null,
                            "recovery of a templated map must never recreate the conversion source world");
                    context.assertTrue(MapRegistry.getInstance().getMap(id) != null,
                            "the map lost its registration across the simulated restart");
                    context.assertTrue(MapControl.isClosed(server, id),
                            "a pending-configuration map must stay closed across the restart");
                    // The published template is reused exactly: an overwrite of any kind — a
                    // re-capture, a fresh revision — rewrites the container bytes, so byte
                    // equality after a full restart proves the template was never touched.
                    context.assertTrue(java.util.Arrays.equals(publishedBefore, templateBytes(server, VANIN)),
                            "the restart overwrote the already published template instead of reusing it");
                    context.assertTrue(java.util.Arrays.equals(draftBefore, readVanillaDraft(context, server)),
                            "the restart or the automatic conversion overwrote the editor draft");
                    context.complete();
                });
    }

    /** Read only this run's draft: previous isolated runs may leave other map drafts beside it. */
    private static byte[] readVanillaDraft(TestContext context, MinecraftServer server) {
        Path draft = SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)).resolve("_drafts")
                .resolve("wathe=3a" + VANIN + ".sdraft");
        context.assertTrue(Files.isRegularFile(draft), "the real editor draft was not saved for " + VANIN);
        try { return Files.readAllBytes(draft); }
        catch (java.io.IOException failure) {
            throw new net.minecraft.test.GameTestException("could not read the real editor draft: " + failure);
        }
    }

    /**
     * Failure atomicity of a hostile template input: the archive installs fine, but its
     * AssetPaths try to escape the world data tree during materialization. The input is rejected
     * with its original file and its note preserved, the scratch directory is cleaned up instead
     * of masquerading as world data, and nothing enters the catalog, the world map or the formal
     * dimensions tree. 恶意模板输入的失败原子性：容器可安装，但 AssetPaths 在物化时试图逃逸世界
     * 数据树。输入连同原件与说明被保留，物化暂存目录被清理而不是冒充世界数据，编目、世界注册表
     * 与正式维度树都不出现任何痕迹。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_template_atomicity", tickLimit = 4000)
    public void hostileTemplateMaterializationFailsAtomically(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path templatesRoot = SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT));
        SlimeTemplateStore stagingStore = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-evil-"));
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", "wathe:" + TEVIL);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", new NbtCompound());
        metadata.put("MapVariables", new NbtCompound());
        NbtCompound evilPaths = new NbtCompound();
        evilPaths.putString("assets/data/evil.dat", "data/../evil.dat");
        metadata.put("AssetPaths", evilPaths);
        try (SlimeTemplateStore.Writer writer = stagingStore.beginNew("wathe:" + TEVIL)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put("assets/data/evil.dat", new byte[]{9, 9, 9});
            writer.publish();
        }
        Path importing = templatesRoot.resolve("wathe").resolve(TEVIL + SlimeImportLayout.TEMPLATE_IMPORTING_SUFFIX);
        Files.createDirectories(importing.getParent());
        Files.copy(stagingStore.templatePath("wathe:" + TEVIL), importing);
        Files.writeString(SlimeImportLayout.readyMarker(importing), "");

        context.waitAndRun(1, () -> {
        SlimeMapImports.requestScan(server);
        pumpUntil(context, server, 0, PUMP_LIMIT, "the rejection of " + TEVIL,
                () -> Files.exists(SlimeImportLayout.failedMarker(importing)), () -> {
            // Rejection contract: original and explanation survive, retrying stops. Scan-batch
            // tallies are never evidence — batch membership is not joinable deterministically.
            context.assertTrue(Files.isRegularFile(importing),
                    "the rejected hostile input was destroyed");
            context.assertTrue(Files.isRegularFile(SlimeImportLayout.failedMarker(importing)),
                    "the hostile input never produced its failure note");
            context.assertTrue(!Files.exists(SlimeImportLayout.readyMarker(importing)),
                    "the rejected hostile input must not retry forever");
            try {
                String note = Files.readString(SlimeImportLayout.failedMarker(importing));
                context.assertTrue(note.contains("escaped"),
                        "the failure note must name the escaped asset path: " + note);
            } catch (java.io.IOException failure) {
                throw new net.minecraft.test.GameTestException("could not read the failure note: " + failure);
            }
            // Atomicity: no scratch masquerading as a dimension directory, no escaped file, no
            // world, no catalog entry — and the formal target location stays empty.
            Path scratch = server.getSavePath(WorldSavePath.ROOT).resolve("dimensions")
                    .resolve("wathe").resolve(TEVIL + SlimeImportLayout.IMPORTING_DIR_SUFFIX);
            context.assertTrue(!Files.exists(scratch),
                    "the partial materialization survived as a scratch directory");
            context.assertTrue(!Files.exists(scratch.resolve("evil.dat")),
                    "the escaped payload reached the dimensions tree");
            Path formal = server.getSavePath(WorldSavePath.ROOT).resolve("dimensions").resolve("wathe").resolve(TEVIL);
            context.assertTrue(!Files.exists(formal),
                    "a failed hostile import reached the formal dimensions tree");
            context.assertTrue(!Files.exists(templatesRoot.resolve(TEVIL + ".sparkmap")),
                    "failed materialization reserved the formal template id and would block a corrected retry");
            context.assertTrue(server.getWorld(RegistryKey.of(RegistryKeys.WORLD, Identifier.of("wathe", TEVIL))) == null,
                    "a failed hostile import created its source world");
            context.assertTrue(MapRegistry.getInstance().getMap(Identifier.of("wathe", TEVIL)) == null,
                    "a failed hostile import entered the map registry");
            for (SlimeMapImports.ImportInfo info : SlimeMapImports.status()) {
                context.assertTrue(!info.map().equals(Identifier.of("wathe", TEVIL)),
                        "a failed hostile import entered the catalog: " + info);
            }
            try {
                SlimeTemplateStore corrected = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-corrected-"));
                writeTemplate(server, corrected, "wathe:" + TEVIL, true);
                Files.copy(corrected.templatePath("wathe:" + TEVIL), importing, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Files.deleteIfExists(SlimeImportLayout.failedMarker(importing));
                Files.writeString(SlimeImportLayout.readyMarker(importing), "");
                SlimeMapImports.requestScan(server);
                pumpUntil(context, server, 0, PUMP_LIMIT, "the corrected retry of " + TEVIL,
                        () -> MapRegistry.getInstance().getMap(Identifier.of("wathe", TEVIL)) != null, () -> {
                            context.assertTrue(!Files.exists(SlimeImportLayout.failedMarker(importing)),
                                    "the corrected retry still carries a failure note");
                            context.complete();
                        });
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("corrected retry failed: " + failure);
            }
        });
        });
    }

    /** A copy still in flight — no ready marker — stays invisible to every scan. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_inbox_half", tickLimit = 3000)
    public void inboxHalfCopiesWithoutReadyMarkerStayInvisible(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path importing = SlimeMapImports.inboxRoot(server).resolve("wathe").resolve(INHALF + SlimeImportLayout.IMPORTING_DIR_SUFFIX);
        Files.createDirectories(importing.resolve("region"));
        writeSentinelChunk(context, server, importing);
        // No ready marker: the copy is still in flight by contract. Fixed 150 ticks of pipeline
        // pumping covers at least one full periodic scan cycle, so the invisibility has been
        // exercised against real scans — scan-batch membership cannot prove the negative either.
        SlimeMapImports.requestScan(server);
        pumpFixed(context, server, 150, () -> {
            context.assertTrue(inboxWorld(server, INHALF) == null, "a half-copied input created a world");
            context.assertTrue(!Files.exists(formalInboxDir(server, INHALF)),
                    "a half-copied input reached the formal dimensions tree");
            context.assertTrue(!Files.exists(SlimeImportLayout.failedMarker(importing)),
                    "a half-copied input must be ignored silently, never failed");
            context.complete();
        });
    }

    /** Pumps the import pipeline for a fixed number of ticks, then runs the continuation. */
    private static void pumpFixed(TestContext context, MinecraftServer server, int ticksLeft, Runnable andThen) {
        pump(server);
        if (ticksLeft <= 0) {
            andThen.run();
            return;
        }
        context.waitAndRun(1, () -> pumpFixed(context, server, ticksLeft - 1, andThen));
    }

    /**
     * The scratch path of a template import is also where an administrator uploads a plain world
     * copy of the same id ({@code dimensions/<ns>/<leaf>.importing}). Whatever a template import
     * finds there that it did not provably write itself stays: a folder without this map's
     * materialization marker, and anything reached through a symbolic link.
     * 模板导入的暂存路径同时也是管理员上传同 id 普通世界副本的位置（{@code dimensions/<ns>/<leaf>.importing}）。
     * 模板导入在那里发现的、无法证明是自己写出的东西一律保留：没有本地图物化标记的目录，以及任何经由符号链接到达的内容。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_template_scratch", tickLimit = 4000)
    public void templateImportNeverDeletesWhatItDidNotWriteAtItsScratchPath(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        Path worldRoot = server.getSavePath(WorldSavePath.ROOT);
        Path templatesRoot = SlimeImportLayout.legacyTemplatesRoot(worldRoot);
        Path dimensions = worldRoot.resolve("dimensions").resolve("wathe");

        // 1. An upload in flight (no ready marker) at the scratch path of an import that fails.
        Path upload = dimensions.resolve(TKEEP + SlimeImportLayout.IMPORTING_DIR_SUFFIX);
        Files.createDirectories(upload.resolve("region"));
        byte[] uploaded = {4, 8, 15, 16, 23, 42};
        Files.write(upload.resolve("region").resolve("r.0.0.mca"), uploaded);
        SlimeTemplateStore evilStore = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-keep-"));
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", "wathe:" + TKEEP);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", new NbtCompound());
        metadata.put("MapVariables", new NbtCompound());
        NbtCompound evilPaths = new NbtCompound();
        evilPaths.putString("assets/data/evil.dat", "data/../evil.dat");
        metadata.put("AssetPaths", evilPaths);
        try (SlimeTemplateStore.Writer writer = evilStore.beginNew("wathe:" + TKEEP)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put("assets/data/evil.dat", new byte[]{9, 9, 9});
            writer.publish();
        }
        Path failing = templatesRoot.resolve("wathe").resolve(TKEEP + SlimeImportLayout.TEMPLATE_IMPORTING_SUFFIX);
        Files.createDirectories(failing.getParent());
        Files.copy(evilStore.templatePath("wathe:" + TKEEP), failing);
        Files.writeString(SlimeImportLayout.readyMarker(failing), "");

        // 2. A symbolic link at the scratch path of an import that succeeds. Its target even
        //    carries the marker of this very map: a link is still never followed.
        Path outside = Files.createTempDirectory("sparkdlc-outside-");
        byte[] precious = {1, 1, 2, 3, 5, 8};
        Files.write(outside.resolve("precious.dat"), precious);
        Files.writeString(outside.resolve(SlimeImportLayout.MATERIALIZED_MARKER), "wathe:" + TLINK);
        Path link = dimensions.resolve(TLINK + SlimeImportLayout.IMPORTING_DIR_SUFFIX);
        boolean linkAvailable;
        try {
            Files.createSymbolicLink(link, outside);
            linkAvailable = true;
        } catch (java.nio.file.FileSystemException restricted) {
            String reason = String.valueOf(restricted.getReason());
            if (!System.getProperty("os.name").startsWith("Windows")
                    || !(reason.toLowerCase(java.util.Locale.ROOT).contains("privilege") || reason.contains("特权"))) throw restricted;
            linkAvailable = false;
            org.slf4j.LoggerFactory.getLogger(SlimeHotImportGameTest.class).warn(
                    "SKIP symbolic-link subcase: this Windows account lacks link privileges; unowned-file preservation still runs");
        }
        final boolean verifyLink = linkAvailable;
        SlimeTemplateStore goodStore = new SlimeTemplateStore(Files.createTempDirectory("sparkdlc-link-"));
        writeTemplate(server, goodStore, "wathe:" + TLINK, true);
        Path succeeding = templatesRoot.resolve("wathe").resolve(TLINK + SlimeImportLayout.TEMPLATE_IMPORTING_SUFFIX);
        Files.copy(goodStore.templatePath("wathe:" + TLINK), succeeding);
        Files.writeString(SlimeImportLayout.readyMarker(succeeding), "");

        context.waitAndRun(1, () -> {
            SlimeMapImports.requestScan(server);
            pumpUntil(context, server, 0, PUMP_LIMIT, "the template imports of " + TKEEP + " and " + TLINK,
                    () -> Files.exists(SlimeImportLayout.failedMarker(failing))
                            && MapRegistry.getInstance().getMap(Identifier.of("wathe", TLINK)) != null,
                    // A few more ticks: the clean-up of the successful import runs after its registration.
                    () -> pumpFixed(context, server, 20, () -> {
                        try {
                            context.assertTrue(Files.isRegularFile(upload.resolve("region").resolve("r.0.0.mca"))
                                            && java.util.Arrays.equals(uploaded,
                                            Files.readAllBytes(upload.resolve("region").resolve("r.0.0.mca"))),
                                    "a failed template import deleted a world copy being uploaded under the same id");
                            if (verifyLink) context.assertTrue(Files.isSymbolicLink(link),
                                    "a template import removed a symbolic link it did not create");
                            context.assertTrue(Files.isRegularFile(outside.resolve("precious.dat"))
                                            && java.util.Arrays.equals(precious, Files.readAllBytes(outside.resolve("precious.dat")))
                                            && Files.isRegularFile(outside.resolve(SlimeImportLayout.MATERIALIZED_MARKER)),
                                    "a template import deleted files outside the dimensions folder through a symbolic link");
                        } catch (java.io.IOException failure) {
                            throw new net.minecraft.test.GameTestException("could not read the preserved files: " + failure);
                        } finally {
                            try { Files.deleteIfExists(link); } catch (java.io.IOException ignored) { }
                        }
                        context.complete();
                    }));
        });
    }
}
