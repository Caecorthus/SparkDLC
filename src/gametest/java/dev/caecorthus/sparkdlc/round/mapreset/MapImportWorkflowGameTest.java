package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.slime.*;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.dimension.DimensionOptions;

/** User-facing root inbox discovery: filenames never choose the logical map identity. */
public final class MapImportWorkflowGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "removed_template", tickLimit = 3000)
    public void aRemovedTemplateLeavesTheLibraryUntilRestored(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        var id = Identifier.of("portable", "removed_" + UUID.randomUUID().toString().replace("-", ""));
        Path world = server.getSavePath(WorldSavePath.ROOT);
        var staging = new SlimeTemplateStore(world.resolve("sparkdlc/test-import-fixtures"));
        write(context, staging, id);
        Path original = staging.templatePath(id.toString());
        Path installed = SlimeImportLayout.templatesRoot(world).resolve(id.getPath() + ".sparkmap");
        Path source = Files.createDirectories(SlimeMapImports.inboxRoot(server)).resolve(id.getPath() + ".sparkmap");
        Files.copy(original, source);
        SlimeMapImports.requestScan(server);
        await(context, server, 0, () -> MapRegistry.getInstance().getMap(id) != null && Files.isRegularFile(installed), () -> {
            try { Files.delete(installed); } catch (Exception error) { throw new IllegalStateException(error); }
            await(context, server, 0, () -> SlimeMapImports.status().stream().noneMatch(info -> info.map().equals(id)), () -> {
                context.assertTrue(SlimeMaps.voteBlock(server, id) != null, "removed map still votable");
                context.assertTrue(!Files.exists(installed), "the retained inbox automatically republished a removed template");
                try { Files.copy(original, installed); } catch (Exception error) { throw new IllegalStateException(error); }
                await(context, server, 0, () -> SlimeMapImports.status().stream().anyMatch(info -> info.map().equals(id)
                        && info.state() == SlimeMapImports.CatalogState.ACTIVE), () -> {
                    context.assertTrue(dev.caecorthus.sparkdlc.round.mapcontrol.MapControl.isClosed(server, id),
                            "restoring the map lost the vote setting");
                    context.complete();
                });
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "removed_bundle_reimport", tickLimit = 6000)
    public void aDeletedTemplateCanBeImportedAgainFromZipUnderItsOriginalId(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        String alias = "berry" + Long.toUnsignedString(System.nanoTime(), 36);
        Identifier id = Identifier.of("wathe", alias);
        Path zip = MapBundleImportGameTest.writeWorldZip(server, "reimport", "", "ship.zip", "幽灵船(" + alias + ")", true);
        String updatedName = "新版幽灵船(" + alias + ")";
        Path replacement = MapBundleImportGameTest.writeWorldZip(server, "replacement", "", "update.zip", updatedName, false);
        Path inbox = Files.createDirectories(SlimeMapImports.inboxRoot(server));
        Path update = inbox.resolve("再次导入(" + alias + ").zip");
        Path original = Files.copy(zip, inbox.resolve(alias + ".zip"));
        Path installed = SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)).resolve(alias + ".sparkmap");
        Path drafts = Files.createDirectories(installed.resolveSibling("_drafts"));
        Path recovery = drafts.resolve("wathe=3a" + alias + ".srecovery");
        Path draft = drafts.resolve("wathe=3a" + alias + ".sdraft");
        SlimeMapImports.requestScan(server);
        await(context, server, 0, () -> inbox(id, "imported") != null || inbox(id, "blocked") != null, () -> {
            try {
                Files.copy(replacement, update);
                SlimeMapImports.requestScan(server);
            } catch (Exception failure) { throw new IllegalStateException(failure); }
            await(context, server, 0, () -> inbox(id, "conflict") != null, () -> {
                String token = inbox(id, "conflict").getString("token");
                context.assertTrue(SlimeMapImports.requestInboxImport(server, token, id).isCompletedExceptionally(),
                        "an installed template could be overwritten");
                try {
                    Files.writeString(draft, "old draft");
                    Files.writeString(recovery, "old recovery");
                    Files.delete(installed);
                    Files.copy(zip, inbox.resolve("移除后(" + alias + ").zip"));
                    SlimeMapImports.requestScan(server);
                } catch (Exception failure) { throw new IllegalStateException(failure); }
                await(context, server, 0, () -> SlimeMapImports.templateAbsent(id) && SlimeMapImports.inboxEntries().stream()
                        .filter(v -> id.toString().equals(((NbtCompound) v).getString("map"))).count() == 3, () -> {
                    context.assertTrue(!Files.exists(installed), "a retained ZIP silently undid the deletion");
                    var states = SlimeMapImports.inboxEntries().stream().map(v -> (NbtCompound) v)
                            .filter(row -> id.toString().equals(row.getString("map")))
                            .map(row -> row.getString("state")).toList();
                    context.assertTrue(states.equals(java.util.List.of("ready", "ready", "ready")),
                            "deleted template still prevents same-ID ZIP import: " + states);
                    context.assertTrue(inbox(id, "ready").getBoolean("reimport"), "missing original-ID action");
                    var result = SlimeMapImports.requestInboxImport(server, token, id);
                    context.assertTrue(SlimeMapImports.requestInboxImport(server, token, id).isCompletedExceptionally(),
                            "duplicate request accepted while the ID was reserved");
                    await(context, server, 0, result::isDone, () -> {
                        context.assertTrue(id.toString().equals(result.join().getString("importMap")), "the restored ID changed");
                        context.assertTrue(!SlimeMapImports.templateAbsent(id) && "ACTIVE".equals(result.join().getString("importState"))
                                && updatedName.equals(MapRegistry.getInstance().getMap(id).displayName()),
                                "the replacement did not register its own name and compatibility state: " + result.join());
                        context.assertTrue(MapControl.isClosed(server, id) && inbox(id, "ready") == null,
                                "a restored map was enabled or still offered for reimport");
                        try (var archive = SlimeTemplateStore.openExternal(installed); var backups = Files.list(drafts)) {
                            context.assertTrue(id.toString().equals(archive.mapId()) && Files.mismatch(original, zip) == -1
                                    && Files.mismatch(update, replacement) == -1,
                                    "restoring a ZIP changed the source or its identity");
                            Path saved = backups.filter(dir -> Files.isRegularFile(dir.resolve(draft.getFileName())))
                                    .findFirst().orElseThrow();
                            context.assertTrue(!Files.exists(draft) && !Files.exists(recovery)
                                    && Files.readString(saved.resolve(draft.getFileName())).equals("old draft")
                                    && Files.readString(saved.resolve(recovery.getFileName())).equals("old recovery"),
                                    "the old draft or recovery was reused or lost");
                        } catch (Exception failure) { throw new IllegalStateException(failure); }
                        context.complete();
                    });
                });
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "reimport_registration_race", tickLimit = 3000)
    public void aNewRegistrationPreventsQueuedReimport(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        var id = Identifier.of("portable", "claimed_" + Long.toUnsignedString(System.nanoTime(), 36));
        Path world = server.getSavePath(WorldSavePath.ROOT);
        var fixtures = new SlimeTemplateStore(world.resolve("sparkdlc/test-import-fixtures"));
        write(context, fixtures, id);
        Path installed = SlimeImportLayout.templatesRoot(world).resolve(id.getPath() + ".sparkmap");
        Path source = Files.createDirectories(SlimeMapImports.inboxRoot(server)).resolve(installed.getFileName());
        Files.copy(fixtures.templatePath(id.toString()), source);
        SlimeMapImports.requestScan(server);
        await(context, server, 0, () -> inbox(id, "imported") != null, () -> {
            var registry = MapRegistry.getInstance();
            var original = registry.getMap(id);
            // Switching to old rounds and back restarts the importer, not Wathe's registry.
            // 切换旧版开局再切回只重启导入器，Wathe 的注册表仍在。
            SlimeMapImports.stop(server);
            SlimeMapImports.clear(server);
            SlimeMapImports.start(server, SlimeTemplateStore.shared(SlimeImportLayout.templatesRoot(world)));
            try { Files.delete(installed); } catch (Exception error) { throw new IllegalStateException(error); }
            SlimeMapImports.requestScan(server);
            await(context, server, 0, () -> inbox(id, "ready") != null, () -> {
                var token = inbox(id, "ready").getString("token");
                var pending = SlimeMapImports.requestInboxImport(server, token, id);
                context.assertTrue(!pending.isDone(), "the reimport was never queued");
                var foreign = new MapRegistryEntry(id, "External map", original.description(), original.enhancements(), 2, 8);
                registry.register(id, foreign);
                await(context, server, 0, pending::isDone, () -> {
                    context.assertTrue(pending.isCompletedExceptionally() && !Files.exists(installed)
                            && registry.getMap(id) == foreign, "queued reimport published over another owner");
                    context.assertTrue(inbox(id, "conflict") != null
                            && SlimeMapImports.requestInboxImport(server, token, id).isCompletedExceptionally(),
                            "another registration did not retain the conflicting ID");
                    context.complete();
                });
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "template_weather")
    public void nativeParticleSwitchSurvivesEnvironmentSync(TestContext context) {
        NbtCompound root = new NbtCompound();
        NbtCompound particles = new NbtCompound();
        particles.putInt("count", 200);
        particles.putBoolean("enabled", false);
        dev.caecorthus.sparkdlc.mapedit.MapEditConfig.configuration(root).put("snow_particles", particles);
        context.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.snow(
                dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.snapshot(root)) == dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Snow.OFF,
                "off with positive count became train snow");
        particles.remove("enabled");
        particles.putInt("count", 0);
        context.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.snow(
                dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.snapshot(root)) == dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Snow.OFF,
                "zero-count particles became train snow");
        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setSnow(root, dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Snow.ON);
        context.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.snow(
                dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.snapshot(root)) == dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Snow.ON,
                "the explicit editor override was lost");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "published_art_recheck", tickLimit = 3000)
    public void onlyAnExactLocalPublicationDraftCanConfirmStaleMapArt(TestContext context) throws Exception {
        var world = context.getWorld();
        var server = world.getServer();
        var root = SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT));
        var store = SlimeTemplateStore.shared(root);
        var suffix = UUID.randomUUID().toString().replace("-", "");
        var old = SlimeMapEditGameTest.mapArt(world, 7);
        var edited = SlimeMapEditGameTest.mapArt(world, 53);
        var checks = new java.util.LinkedHashMap<String, java.util.concurrent.CompletableFuture<NbtCompound>>();
        var originals = new java.util.LinkedHashMap<Path, byte[]>();
        var direct = Identifier.of("wathe", "direct" + suffix);
        for (String scenario : java.util.List.of("exact", "wrongpin", "otheredit", "missing", "badpixels", "direct")) {
            var id = Identifier.of("wathe", scenario + suffix);
            byte[] replacement = scenario.equals("badpixels") ? new byte[]{1, 2, 3} : edited;
            var metadata = new NbtCompound();
            metadata.putString("MapId", id.toString());
            metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
            metadata.put("DimensionOptions", SlimeSourceWorldIO.encodeDimensionOptions(world.getRegistryManager(),
                    new DimensionOptions(world.getDimensionEntry(), world.getChunkManager().getChunkGenerator())));
            var variables = new NbtCompound();
            dev.doctor4t.wathe.cca.MapVariablesWorldComponent.KEY.get(world).writeToNbt(variables, world.getRegistryManager());
            metadata.put("MapVariables", variables);
            metadata.put("MapConfiguration", new NbtCompound());
            SlimeMapEditGameTest.describeMapArt(metadata, old);
            String revision;
            try (var writer = store.beginNewCapture(id.toString())) {
                writer.put("metadata.nbt", SlimeNbt.encode(metadata));
                writer.put(SlimeMapEditGameTest.MAP_ART, replacement);
                revision = writer.publish().revision();
            }
            var path = store.templatePath(id.toString());
            originals.put(path, Files.readAllBytes(path));
            if (!scenario.equals("missing")) {
                var draft = new NbtCompound();
                draft.putString("Format", "sparkdlc-slime-draft");
                draft.putInt("Version", 1);
                draft.putString("MapId", id.toString());
                draft.putString("BaseRevision", scenario.equals("wrongpin") ? "older" : revision);
                var changes = new NbtCompound();
                changes.putByteArray(SlimeMapEditGameTest.MAP_ART, scenario.equals("otheredit") ? old : replacement);
                draft.put("Mutations", changes);
                var file = Files.createDirectories(root.resolve("_drafts")).resolve("wathe=3a" + id.getPath() + ".sdraft");
                net.minecraft.nbt.NbtIo.writeCompressed(draft, file);
                originals.put(file, Files.readAllBytes(file));
            }
            if (!id.equals(direct)) checks.put(scenario, SlimeMapImports.requestMapRecheck(server, id));
        }
        SlimeMapImports.requestScan(server);
        await(context, server, 0, () -> checks.values().stream().allMatch(java.util.concurrent.CompletableFuture::isDone)
                && SlimeMapImports.status().stream().anyMatch(info -> direct.equals(info.map())
                && info.state() == SlimeMapImports.CatalogState.ACTIVE), () -> {
            for (var pair : checks.entrySet()) {
                if (pair.getKey().equals("exact")) {
                    context.assertTrue("ACTIVE".equals(pair.getValue().join().getString("importState")), "matching draft did not recover map art");
                } else {
                    context.assertTrue(pair.getValue().isCompletedExceptionally(), "unexpected recovery for " + pair.getKey());
                }
            }
            try {
                for (var entry : originals.entrySet()) context.assertTrue(Arrays.equals(entry.getValue(), Files.readAllBytes(entry.getKey())),
                        "recheck modified the original file: " + entry.getKey());
                try (var archive = SlimeTemplateStore.openExternal(originals.keySet().iterator().next())) {
                    MapBundleAssets.validate(archive, SlimeNbt.decode(archive.read("metadata.nbt")));
                    context.assertTrue(false, "ordinary import accepted a stale asset digest");
                }
            } catch (java.io.IOException expected) {
                context.assertTrue(expected.getMessage().contains("Map asset hash/length mismatch: data/map_9014.dat"), expected.toString());
            }
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "portable_templates")
    public void publishedLayoutsRegisterWithoutSourceDimensions(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        Path worldRoot = server.getSavePath(WorldSavePath.ROOT);
        var store = new SlimeTemplateStore(SlimeImportLayout.templatesRoot(worldRoot));
        var staging = new SlimeTemplateStore(worldRoot.resolve("sparkdlc/test-import-fixtures"));
        String suffix = UUID.randomUUID().toString().replace("-", "");
        var flat = Identifier.of("portable", "flat_" + suffix);
        var legacy = Identifier.of("portable", "legacy_" + suffix);
        for (var id : java.util.List.of(flat, legacy)) {
            write(context, staging, id);
            Path destination = id.equals(flat)
                    ? SlimeImportLayout.templatesRoot(worldRoot).resolve(id.getPath() + ".sparkmap")
                    : SlimeImportLayout.legacyTemplatesRoot(worldRoot).resolve(id.getNamespace()).resolve(id.getPath() + ".sparkmap");
            Files.createDirectories(destination.getParent());
            Files.copy(staging.templatePath(id.toString()), destination);
            var key = RegistryKey.of(RegistryKeys.WORLD, id);
            context.assertTrue(server.getWorld(key) == null, "fixture must have no source dimension");
            SlimeMaps.registerMapKey(server, key);
            var status = SlimeMaps.status(server, key);
            context.assertTrue(status != null && status.hasTemplate() && status.phase() == SlimeMaps.Phase.IDLE,
                    "published template was not recognized: " + id + " (" + status + ")");
            context.assertTrue(SlimeMaps.voteBlock(server, id) == null, "the template gate blocked " + id);
            context.assertTrue(Files.mismatch(staging.templatePath(id.toString()), store.existingTemplatePath(id.toString())) == -1L,
                    "template bytes changed during registration: " + id);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "legacy_nested", tickLimit = 2500)
    public void scanDiscoversEscapedNestedLegacyTemplatesWithoutACatalog(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        Path root = server.getSavePath(WorldSavePath.ROOT);
        var id = Identifier.of("portable.maps", "city.v1/subway/platform_" + UUID.randomUUID().toString().replace("-", ""));
        var staging = new SlimeTemplateStore(root.resolve("sparkdlc/test-import-fixtures"));
        var store = new SlimeTemplateStore(SlimeImportLayout.templatesRoot(root));
        write(context, staging, id);
        Path legacy = store.legacyTemplatePath(id.toString());
        Files.createDirectories(legacy.getParent());
        Files.copy(staging.templatePath(id.toString()), legacy);
        SlimeMapImports.requestScan(server);
        await(context, server, 0, () -> MapRegistry.getInstance().getMap(id) != null, () -> {
            context.assertTrue(Files.isRegularFile(legacy) && !Files.exists(store.templatePath(id.toString())),
                    "the scan moved or rewrote an already published legacy map");
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "legacy_workspace")
    public void legacyWorkspaceIsVisibleUntilACurrentWorkspaceExists(TestContext context) throws Exception {
        var root = context.getWorld().getServer().getSavePath(WorldSavePath.ROOT);
        var id = Identifier.of("portable", "draft_" + UUID.randomUUID().toString().replace("-", ""));
        var stem = "portable=3a" + id.getPath();
        var legacy = Files.createDirectories(SlimeImportLayout.legacyTemplatesRoot(root).resolve("portable/_drafts"));
        var current = Files.createDirectories(SlimeImportLayout.templatesRoot(root).resolve("_drafts"));
        Files.createFile(legacy.resolve(stem + ".sdraft"));
        Files.createFile(legacy.resolve(stem + ".srecovery"));
        var info = SlimeMapEdits.catalogInfo(id);
        context.assertTrue(info.getBoolean("hasDraft") && info.getBoolean("recovery"),
                "an upgrade hid a saved draft and its crash recovery");
        Files.createFile(current.resolve(stem + ".sdraft"));
        info = SlimeMapEdits.catalogInfo(id);
        context.assertTrue(info.getBoolean("hasDraft") && !info.getBoolean("recovery"),
                "the new draft picked up an old workspace's recovery");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "vote_refusal_no_sweep", tickLimit = 3000)
    public void refusedVoteEnableNeverSweepsInstalledTemplates(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        var id = Identifier.of("author_pack", "vote_blocked_" + UUID.randomUUID().toString().replace("-", ""));
        var sibling = id.withSuffixedPath("_sibling");
        Path staging = server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/test-import-fixtures");
        var store = new SlimeTemplateStore(staging);
        Path inbox = Files.createDirectories(SlimeMapImports.inboxRoot(server));
        for (var map : java.util.List.of(id, sibling)) {
            write(context, store, map);
            Files.copy(store.templatePath(map.toString()), inbox.resolve(map.getPath() + ".sparkmap"));
        }
        var initialScan = SlimeMapImports.requestScan(server);
        await(context, server, 0, () -> initialScan.isDone() && MapRegistry.getInstance().getMap(id) != null
                && MapRegistry.getInstance().getMap(sibling) != null, () -> {
            var refused = dev.caecorthus.sparkdlc.mapedit.MapMaintenanceService.updateVoteAvailability(server, id, true);
            context.assertTrue("blocked".equals(refused.getString("state")) && !refused.getList("reasons", 8).isEmpty(),
                    "the installed map with no setup should report validation reasons");
            var rescan = SlimeMapImports.requestScan(server);
            await(context, server, 0, () -> {
                context.assertTrue(SlimeMapImports.status().stream().noneMatch(info -> (info.map().equals(id) || info.map().equals(sibling))
                        && info.state() == SlimeMapImports.CatalogState.CHECKING), "one refused vote triggered a compatibility sweep");
                return rescan.isDone();
            }, context::complete);
        });
    }
    @GameTest(templateName=EMPTY_STRUCTURE,batchId="root_inbox",tickLimit=2500)
    public void rootInboxUsesEmbeddedIdentityAndPreservesOriginal(TestContext context) throws Exception {
        var server=context.getWorld().getServer();
        var id=Identifier.of("author_pack","from_archive_"+UUID.randomUUID().toString().replace("-",""));
        Path staging=server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/test-import-fixtures");
        var store=new SlimeTemplateStore(staging);
        write(context,store,id);
        byte[] original=Files.readAllBytes(store.templatePath(id.toString()));
        Path source=SlimeMapImports.inboxRoot(server).resolve("arbitrary-friendly-filename-"+id.getPath()+".sparkmap");
        Files.createDirectories(source.getParent());Files.write(source,original);
        SlimeMapImports.requestScan(server);
        await(context,server,0,()->MapRegistry.getInstance().getMap(id)!=null,()->{
            try {
                context.assertTrue(Arrays.equals(original,Files.readAllBytes(source)),"inbox import changed its original file");
                Path installed=server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/map-templates/"+id.getPath()+".sparkmap");
                context.assertTrue(Files.isRegularFile(installed),"embedded namespace was not installed automatically");
                context.assertTrue(Arrays.equals(original,Files.readAllBytes(installed)),"same-identity import rewrote the verified container");
                var entry=MapRegistry.getInstance().getMap(id);
                Path duplicate=source.resolveSibling("second-name-"+source.getFileName());Files.write(duplicate,original);
                SlimeMapImports.requestScan(server);
                await(context,server,0,()->{
                    context.assertTrue(SlimeMapImports.status().stream().filter(info->info.map().equals(id))
                            .noneMatch(info->info.state()==SlimeMapImports.CatalogState.CHECKING),
                            "scanning new files requeued the already checked map");
                    return inbox(id,"duplicate")!=null;
                },()->{context.assertTrue(MapRegistry.getInstance().getMap(id)==entry,"rescan replaced an existing map");context.complete();});
            }catch(Exception error){throw new IllegalStateException(error);}
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "invalid_extensions", tickLimit = 2500)
    public void invalidCustomSettingsStayEditableAndBlockVoting(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        var id = Identifier.of("sre_audit", "invalid_" + UUID.randomUUID().toString().replace("-", ""));
        var staging = new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/test-import-fixtures"));
        write(context, staging, id);
        var sleep = MapTaskConfiguration.TaskType.SLEEP;
        try (var initial = staging.open(id.toString()); var writer = staging.begin(id.toString())) {
            var metadata = SlimeNbt.decode(initial.read("metadata.nbt"));
            MapEditConfig.writeBox(metadata, "playArea", new net.minecraft.util.math.Box(-16, -16, -16, 16, 16, 16));
            MapEditConfig.writeOrientedPos(metadata, "spawnPos", new MapEditConfig.OrientedPos(1, 2, 3, 0, 0));
            MapEditConfig.writeOrientedPos(metadata, "spectatorSpawnPos", new MapEditConfig.OrientedPos(4, 5, 6, 0, 0));
            context.assertTrue(MapEditValidation.validate(metadata).isEmpty(), "fixture lacks required map settings");
            var config = metadata.getCompound("MapConfiguration");
            config.putString(MapTaskConfiguration.KEY, "bad");
            context.assertTrue(!MapTaskConfiguration.validate(MapTaskConfiguration.fromMetadata(metadata)).isEmpty(),
                    "legacy defaults hid the malformed task settings");
            MapTaskConfiguration.setReward(metadata, sleep, new MapTaskConfiguration.Reward(
                    MapTaskConfiguration.RewardMode.CUSTOM, 1, 2, 3));
            config.getCompound(MapTaskConfiguration.KEY).getCompound("task_rewards").getCompound(sleep.id())
                    .putInt("coins", MapTaskConfiguration.MAX_COINS + 1);
            var environment = new NbtCompound();
            environment.putDouble("snow_density", 9999);
            config.put(MapEditEnvironment.KEY_CUSTOM_ENVIRONMENT, environment);
            var preview = MapTaskConfiguration.reward(metadata, sleep);
            context.assertTrue(preview.coins() == 0 && preview.tokens() == 2 && preview.sanityPercent() == 3,
                    "a malformed reward prevented previewing the valid amounts");
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.publish();
        }
        Path source = Files.createDirectories(SlimeMapImports.inboxRoot(server)).resolve(id.getPath() + ".sparkmap");
        Files.copy(staging.templatePath(id.toString()), source);
        SlimeMapImports.requestScan(server);
        await(context, server, 0, () -> MapRegistry.getInstance().getMap(id) != null, () -> {
            var info = SlimeMapImports.status().stream().filter(row -> row.map().equals(id)).findFirst().orElseThrow();
            context.assertTrue(info.state() == SlimeMapImports.CatalogState.ACTIVE && info.missing().contains("invalid_tasks")
                    && info.missing().contains("env_out_of_bounds"), "import lost extension errors: " + info);
            context.assertTrue(SlimeMapImports.validateOpen(server, id).contains(SlimeMapImports.OpenProblem.INVALID_CONFIGURATION),
                    "voting could be enabled with invalid map settings");
            context.assertTrue(MapControl.INCOMPLETE_REASON.equals(SlimeMaps.voteBlock(server, id)),
                    "the match selection gate ignored invalid custom settings");
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "sre_minigame_config", tickLimit = 3000)
    public void sreMinigameSettingsSurviveInboxImportAndReachTheRuntime(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        var id = Identifier.of("sre_audit", "tasks_" + UUID.randomUUID().toString().replace("-", ""));
        var staging = new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/test-import-fixtures"));
        write(context, staging, id);
        var metadata = new NbtCompound();
        var minigames = new net.minecraft.nbt.NbtList();
        minigames.add(net.minecraft.nbt.NbtString.of("cooking"));
        var settings = new NbtCompound(); settings.putInt("minigameQuestEnabled", 1);
        var sourceData = new NbtCompound();
        sourceData.put("availableMinigameIds", minigames); sourceData.put("settings", settings);
        var sourceInfo = new NbtCompound(); sourceInfo.put("sourceData", sourceData);
        var quest = new NbtCompound();
        quest.putString("id", "trainmurdermystery:minigame_quest");
        quest.putInt("x", 0); quest.putInt("y", 0); quest.putInt("z", 0);
        quest.putString("MinigameId", "cooking"); quest.putInt("IsTaskMarker", 1);
        quest.putInt("IsSabotageTrigger", 0); quest.putInt("MarkerColor", 0xffd700);
        quest.putInt("SabotageDuration", 60); quest.putInt("SabotageCooldown", 300);
        var questEntities = new net.minecraft.nbt.NbtList(); questEntities.add(quest);
        var chunk = new NbtCompound();
        chunk.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        chunk.putInt("xPos", 0); chunk.putInt("zPos", 0); chunk.put("block_entities", questEntities);
        try (var initial = staging.open(id.toString()); var writer = staging.begin(id.toString())) {
            metadata.copyFrom(SlimeNbt.decode(initial.read("metadata.nbt")));
            metadata.put("SparkDLCImport", sourceInfo);
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put("region/0.0.nbt", SlimeNbt.encode(chunk));
            writer.publish();
        }
        var inboxFile = Files.createDirectories(SlimeMapImports.inboxRoot(server)).resolve(id.getPath() + ".sparkmap");
        var original = Files.readAllBytes(staging.templatePath(id.toString()));
        Files.write(inboxFile, original);
        SlimeMapImports.requestScan(server);
        await(context, server, 0, () -> MapRegistry.getInstance().getMap(id) != null, () -> {
            var installed = new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve(SlimeImportLayout.TEMPLATES_DIRECTORY));
            var worldKey = net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD, id);
            try (var archive = installed.open(id.toString()); var runtime = NativeSlimeWorld.create(server, worldKey, archive)) {
                var config = dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService.configuration(runtime.world());
                var cooking = dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration.TaskType.COOKING;
                var math = dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration.TaskType.MATH;
                context.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration.taskEnabled(config, cooking), "authored cooking task was not enabled");
                context.assertTrue(!dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration.taskEnabled(config, math), "an unlisted math task was enabled");
                var region = SlimeChunkIo.find(runtime.directory().resolve("region"));
                var loaded = region.read(new net.minecraft.util.math.ChunkPos(0, 0)).getList("block_entities", 10).getCompound(0);
                var expected = quest.copy(); expected.putString("id", "starrailexpress:minigame_quest");
                context.assertTrue(expected.equals(loaded), "mounted quest lost its authored fields: " + loaded);
                context.assertTrue(Arrays.equals(original, Files.readAllBytes(inboxFile)), "import modified the original map package");
            } catch (Exception failure) { throw new IllegalStateException(failure); }
            context.complete();
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="root_conflict",tickLimit=3000)
    public void conflictingMapRequiresExplicitNewIdentityAndPreservesExistingBytes(TestContext context)throws Exception{
        var server=context.getWorld().getServer();var id=Identifier.of("author_pack","collision_"+UUID.randomUUID().toString().replace("-",""));
        var existing=new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/map-templates"));write(context,existing,id);
        byte[] baseline=Files.readAllBytes(existing.templatePath(id.toString()));
        var incoming=new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/incoming-fixtures"));
        write(context,incoming,id);
        try(var archive=incoming.open(id.toString());var writer=incoming.begin(id.toString())){
            for(String entry:archive.entries()){var bytes=archive.read(entry);if(entry.equals("metadata.nbt")){var n=SlimeNbt.decode(bytes);n.putString("PrivateAuthorField","new-map-content");bytes=SlimeNbt.encode(n);}writer.put(entry,bytes);}writer.publish();
        }
        byte[] sourceBytes=Files.readAllBytes(incoming.templatePath(id.toString()));
        Path source=SlimeMapImports.inboxRoot(server).resolve("friendly-conflict-"+id.getPath()+".sparkmap");Files.createDirectories(source.getParent());Files.write(source,sourceBytes);
        SlimeMapImports.requestScan(server);
        await(context,server,0,()->inbox(id,"conflict")!=null,()->{
            var candidate=inbox(id,"conflict");var output=Identifier.of("author_pack",id.getPath()+"_copy");
            var copied=SlimeMapImports.requestInboxImport(server,candidate.getString("token"),output);
            await(context,server,0,copied::isDone,()->{
                try{copied.join();context.assertTrue(Arrays.equals(baseline,Files.readAllBytes(existing.templatePath(id.toString()))),"independent copy overwrote the existing map");context.assertTrue(Arrays.equals(sourceBytes,Files.readAllBytes(source)),"independent copy changed its source file");
                    try(var archive=existing.open(output.toString())){var metadata=SlimeNbt.decode(archive.read("metadata.nbt"));context.assertTrue(archive.mapId().equals(output.toString())&&metadata.getString("MapId").equals(output.toString()),"independent copy retained the old identity");context.assertTrue(metadata.getString("PrivateAuthorField").equals("new-map-content"),"copy lost private metadata");}
                    context.complete();
                }catch(Exception failure){throw new IllegalStateException(failure);}
            });
        });
    }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "changed_inbox_copy", tickLimit = 2500)
    public void changedFileCompletesThePendingCopyRequest(TestContext context) throws Exception {
        var server = context.getWorld().getServer();
        var id = Identifier.of("author_pack", "removed_" + UUID.randomUUID().toString().replace("-", ""));
        var output = id.withSuffixedPath("_copy");
        var staging = new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/test-import-fixtures"));
        write(context, staging, id);
        var source = Files.createDirectories(SlimeMapImports.inboxRoot(server)).resolve(id.getPath() + ".sparkmap");
        Files.copy(staging.templatePath(id.toString()), source);
        SlimeMapImports.requestScan(server);
        await(context, server, 0, () -> inbox(id, "imported") != null, () -> {
            var token = inbox(id, "imported").getString("token");
            var copy = SlimeMapImports.requestInboxImport(server, token, output);
            context.assertTrue(!copy.isDone(), "the copy must be queued until the next server tick");
            try {
                Files.delete(source);
            } catch (java.io.IOException failure) {
                throw new IllegalStateException(failure);
            }
            await(context, server, 0, copy::isDone, () -> {
                context.assertTrue(copy.isCompletedExceptionally(), "a removed input was reported as imported");
                context.assertTrue(MapRegistry.getInstance().getMap(output) == null, "a missing source produced a copy");
                context.assertTrue(inbox(id, "queued") == null, "the abandoned file token is still queued");
                context.assertTrue(SlimeMapImports.requestMapRecheck(server, output) != copy,
                        "a later recheck inherited the abandoned request");
                context.complete();
            });
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="archive_data_upgrade",tickLimit=20000)
    public void oldSparkmapImportsThroughTheSameVersionUpgradePipeline(TestContext context)throws Exception{
        var server=context.getWorld().getServer();
        var id=Identifier.of("upgrade_audit","archive_"+UUID.randomUUID().toString().replace("-",""));
        var sourceStore=new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/upgrade-archive-fixtures"));
        write(context,sourceStore,id);
        try(var archive=sourceStore.open(id.toString());var writer=sourceStore.begin(id.toString())){
            var metadata=SlimeNbt.decode(archive.read("metadata.nbt"));metadata.putInt("DataVersion",3465);metadata.putString("UpgradePrivate","keep-metadata");
            writer.put("metadata.nbt",SlimeNbt.encode(metadata));writer.put("entities/0.0.nbt",SlimeNbt.encode(legacyEntityRecord()));writer.publish();
        }
        byte[] original=Files.readAllBytes(sourceStore.templatePath(id.toString()));
        Path source=SlimeMapImports.inboxRoot(server).resolve("old-version-"+id.getPath()+".sparkmap");Files.createDirectories(source.getParent());Files.write(source,original);
        SlimeMapImports.requestScan(server);
        awaitUpgrade(context,server,0,()->{var failed=inbox(id,"failed");context.assertTrue(failed==null,"old archive rejected instead of migrated: "+failed);return MapRegistry.getInstance().getMap(id)!=null;},()->{
            try{verifyMigratedEntity(server,id);context.assertTrue(Arrays.equals(original,Files.readAllBytes(source)),"archive migration changed its original file");
                try(var archive=new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/map-templates")).open(id.toString())){context.assertTrue("keep-metadata".equals(SlimeNbt.decode(archive.read("metadata.nbt")).getString("UpgradePrivate")),"archive migration lost private metadata");}
                context.complete();}catch(Exception failure){throw new IllegalStateException(failure);}
        });
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="anvil_data_upgrade",tickLimit=20000)
    public void mixedVersionAnvilSourceImportsWithoutChangingItsFiles(TestContext context)throws Exception{
        var server=context.getWorld().getServer();var id=Identifier.of("wathe","anvil_"+UUID.randomUUID().toString().replace("-",""));
        Path source=SlimeMapImports.inboxRoot(server).resolve(id.getPath());
        var terrain=new NbtCompound();terrain.putInt("xPos",0);terrain.putInt("zPos",0);terrain.putString("Status","minecraft:full");terrain.putInt("DataVersion",SharedConstants.getGameVersion().getSaveVersion().getId());
        for(var channel:java.util.List.of("region","entities")){
            Path directory=Files.createDirectories(source.resolve(channel));
            try(var storage=dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker.sparkdlc$open(
                    new net.minecraft.world.storage.StorageKey("upgrade-fixture",net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD,id),channel),directory,false)){
                var method=net.minecraft.world.storage.RegionBasedStorage.class.getDeclaredMethod("write",net.minecraft.util.math.ChunkPos.class,NbtCompound.class);method.setAccessible(true);
                method.invoke(storage,new net.minecraft.util.math.ChunkPos(0,0),channel.equals("region")?terrain:legacyEntityRecord());
            }
        }
        var original=new java.util.TreeMap<Path,byte[]>();try(var files=Files.walk(source)){for(Path path:files.filter(Files::isRegularFile).toList())original.put(path,Files.readAllBytes(path));}
        SlimeMapImports.requestScan(server);
        awaitUpgrade(context,server,0,()->MapRegistry.getInstance().getMap(id)!=null,()->{
            try {
                verifyMigratedEntity(server,id);
                for(var entry:original.entrySet())context.assertTrue(Arrays.equals(entry.getValue(),Files.readAllBytes(entry.getKey())),"Anvil upgrade modified source "+entry.getKey());
                var store = new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/map-templates"));
                byte[] installed = Files.readAllBytes(store.templatePath(id.toString()));
                var check = SlimeMapImports.requestMapRecheck(server,id);
                context.assertTrue(MapControl.PREPARING_REASON.equals(SlimeMaps.voteBlock(server, id)),
                        "a registered map was available during its compatibility check");
                awaitUpgrade(context,server,0,check::isDone,()->{
                    try {
                        context.assertTrue(id.toString().equals(check.join().getString("importMap")),"recheck lost the upgraded map identity");
                        context.assertTrue(Arrays.equals(installed,Files.readAllBytes(store.templatePath(id.toString()))),"recheck rewrote an upgraded template");
                        context.complete();
                    } catch(Exception failure){throw new IllegalStateException(failure);}
                });
            }
            catch(Exception failure){throw new IllegalStateException(failure);}
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "real_berry_inbox", tickLimit = 20000)
    public void realBerryZipAutomaticallyPublishesAFlatSelfContainedTemplate(TestContext context) throws Exception {
        String source = System.getProperty("sparkdlc.realBerrySource");
        if (source == null) { context.complete(); return; }
        var server = context.getWorld().getServer();
        var id = Identifier.of("wathe", "berry");
        Path original = Path.of(source);
        Path inbox = SlimeMapImports.inboxRoot(server);
        Files.createDirectories(inbox);
        Path zip = inbox.resolve(original.getFileName());
        if (!Files.exists(zip)) Files.copy(original, zip);
        context.assertTrue(Files.mismatch(original, zip) == -1, "isolated inbox copy differs from the provided ZIP");
        SlimeMapImports.requestScan(server);
        awaitUpgrade(context, server, 0, () -> {
            for (var value : SlimeMapImports.inboxEntries()) {
                if (value instanceof NbtCompound row && row.getString("fileName").equals(zip.getFileName().toString())) {
                    context.assertTrue(!row.getString("state").equals("failed"), "Berry import failed: " + row);
                }
            }
            return SlimeMapImports.status().stream().anyMatch(info -> id.equals(info.map()) && info.templateInstalled()
                    && info.state() != SlimeMapImports.CatalogState.CHECKING);
        }, () -> {
            Path path = server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/map-templates/berry.sparkmap");
            try (var archive = SlimeTemplateStore.openExternal(path)) {
                var metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                var config = metadata.getCompound("MapConfiguration");
                context.assertTrue(id.toString().equals(archive.mapId()), "Berry lost its identity");
                context.assertTrue(config.getList("rooms", 10).size() == 8, "Berry lost its eight rooms: " + config);
                context.assertTrue(config.contains("fog"), "Berry lost its fog settings");
                context.assertTrue(MapEditEnvironment.validate(metadata).isEmpty(),
                        "Berry cannot be saved: " + MapEditEnvironment.validate(metadata));
                context.assertTrue(MapEditEnvironment.getNumber(metadata, MapEditEnvironment.NumberField.FOG_NIGHT_COLOR)
                        == 0xE406060BL, "Berry lost the original night color");
                MapBundleAssets.validate(archive, metadata);
                long furniture = archive.entries().stream().filter(name -> name.startsWith("shared/immersive_furniture/hash/")).count();
                context.assertTrue(furniture > 0, "Berry lost its shared furniture");
                context.assertTrue(archive.entries().stream().noneMatch(name -> name.contains("playerdata/")
                        || name.contains("advancements/") || name.contains("stats/")), "Berry carried player files");
                context.assertTrue(Files.mismatch(original, zip) == -1, "the original inbox ZIP changed");
                System.out.println("[berry-inbox] map=" + id + " rooms=8 furniture=" + furniture + " path=" + path.toAbsolutePath());
                context.complete();
            } catch (Exception failure) { throw new IllegalStateException(failure); }
        });
    }

    private static NbtCompound legacyEntityRecord(){
        var item=new NbtCompound();item.putString("id","minecraft:stone");item.putByte("Count",(byte)3);
        var entity=new NbtCompound();entity.putString("id","minecraft:item");entity.put("Item",item);entity.putString("UpgradePrivate","keep-entity");
        var entities=new net.minecraft.nbt.NbtList();entities.add(entity);var root=new NbtCompound();root.putInt("DataVersion",3465);root.putIntArray("Position",new int[]{0,0});root.put("Entities",entities);return root;
    }
    private static void verifyMigratedEntity(MinecraftServer server,Identifier id)throws Exception{
        try(var archive=new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/map-templates")).open(id.toString())){
            var entities=SlimeNbt.decode(archive.read("entities/0.0.nbt"));var entity=entities.getList("Entities",10).getCompound(0);
            if(entities.getInt("DataVersion")!=SharedConstants.getGameVersion().getSaveVersion().getId()||entity.getCompound("Item").getInt("count")!=3||!"keep-entity".equals(entity.getString("UpgradePrivate")))throw new IllegalStateException("entrypoint failed the real entity/item migration: "+entities);
        }
    }
    private static void awaitUpgrade(TestContext context,MinecraftServer server,int count,BooleanSupplier condition,Runnable done){
        context.assertTrue(count<15000,"version-aware import did not complete");
        context.waitAndRun(1,()->{SlimeMapImports.tick(server);java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);if(condition.getAsBoolean())done.run();else awaitUpgrade(context,server,count+1,condition,done);});
    }

    private static NbtCompound inbox(Identifier id,String state){for(var item:SlimeMapImports.inboxEntries()){var n=(NbtCompound)item;if(n.getString("map").equals(id.toString())&&n.getString("state").equals(state))return n;}return null;}

    private static void write(TestContext context,SlimeTemplateStore store,Identifier id)throws Exception{
        var world=context.getWorld();var metadata=new NbtCompound();metadata.putString("MapId",id.toString());metadata.putInt("DataVersion",SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("DimensionOptions",SlimeSourceWorldIO.encodeDimensionOptions(world.getRegistryManager(),new DimensionOptions(world.getDimensionEntry(),world.getChunkManager().getChunkGenerator())));
        var variables=new NbtCompound();dev.doctor4t.wathe.cca.MapVariablesWorldComponent.KEY.get(world).writeToNbt(variables,world.getRegistryManager());metadata.put("MapVariables",variables);metadata.put("MapConfiguration",new NbtCompound());
        try(var writer=store.beginNewCapture(id.toString())){writer.put("metadata.nbt",SlimeNbt.encode(metadata));writer.publish();}
    }
    private static void await(TestContext context,MinecraftServer server,int count,BooleanSupplier condition,Runnable done){
        context.assertTrue(count<1600,"root inbox was never imported from its embedded identity");
        context.waitAndRun(1,()->{SlimeMapImports.tick(server);java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);if(condition.getAsBoolean())done.run();else await(context,server,count+1,condition,done);});
    }
}
