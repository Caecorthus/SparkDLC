package dev.caecorthus.sparkdlc.round.mapreset;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig;
import dev.caecorthus.sparkdlc.mapedit.MapSceneryTransform;
import dev.caecorthus.sparkdlc.mapedit.MapStructures;
import dev.caecorthus.sparkdlc.round.mapreset.slime.MapStructureAssembly;
import dev.caecorthus.sparkdlc.round.mapreset.slime.MapBundleAssets;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.AutoStartComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.component.type.MapIdComponent;
import net.minecraft.item.map.MapState;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings;
import net.minecraft.util.Identifier;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.ChunkSerializer;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * End-to-end regression of collaborative map editing on the real server: two editors share one
 * physical editing copy, block/entity/block-entity/data/config edits publish atomically, a match
 * copy pinned before publication keeps its baseline, drafts survive editor exit and a simulated
 * shutdown, and a second publication never rolls back the first one's content.
 * 真实服务端端到端回归：双人共享同一编辑副本；方块/实体/方块实体/data/配置编辑原子发布；
 * 发布前钉住的比赛副本基线不变；草稿经受退出重开与模拟停服；二次发布不回滚首次内容。
 */
public final class SlimeMapEditGameTest implements FabricGameTest {

    // ---------------------------------------------------------------------------------------------
    // Step sequencer (same discipline as the storage lifecycle test: retry per tick, per-step timeout)
    // ---------------------------------------------------------------------------------------------

    @FunctionalInterface
    private interface StepBody {
        boolean run(TestContext context) throws Exception;
    }

    private record Step(String name, StepBody body, int timeoutTicks) {
    }

    private static void poll(TestContext context, List<Step> steps, int index, int attempt) {
        Step step = steps.get(index);
        context.assertTrue(attempt <= step.timeoutTicks(), "map edit step timed out: " + step.name());
        context.waitAndRun(1, () -> {
            boolean finished;
            try {
                finished = step.body().run(context);
            } catch (RuntimeException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("map edit step crashed: " + step.name() + ": " + failure);
            }
            if (finished) {
                if (index + 1 == steps.size()) {
                    context.complete();
                } else {
                    poll(context, steps, index + 1, 0);
                }
            } else {
                poll(context, steps, index, attempt + 1);
            }
        });
    }

    private static final class Editor extends FakePlayer {
        private Editor(ServerWorld world, GameProfile profile) {
            super(world, profile);
        }

        static Editor create(ServerWorld world, String name) {
            return new Editor(world, new GameProfile(UUID.randomUUID(), name));
        }
    }

    private static @Nullable Entity findEntity(ServerWorld world, UUID uuid) {
        for (Entity entity : world.iterateEntities()) {
            if (entity.getUuid().equals(uuid)) return entity;
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------
    // Template fixture: one chest chunk captured from the live source world
    // ---------------------------------------------------------------------------------------------

    static final String MAP_ART = "assets/data/map_9014.dat";

    static byte[] mapArt(ServerWorld world, int color) throws Exception {
        var state = MapState.of((byte) 0, false, world.getRegistryKey());
        state.setColor(0, 0, (byte) color);
        var root = new NbtCompound();
        root.put("data", state.writeNbt(new NbtCompound(), world.getRegistryManager()));
        net.minecraft.nbt.NbtHelper.putDataVersion(root);
        var out = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.NbtIo.writeCompressed(root, out);
        return out.toByteArray();
    }

    static void describeMapArt(NbtCompound metadata, byte[] art) throws Exception {
        var paths = new NbtCompound();
        paths.putString(MAP_ART, "data/map_9014.dat");
        metadata.put("AssetPaths", paths);
        var row = new NbtCompound();
        row.putString("kind", "map_art");
        row.putString("archiveEntry", MAP_ART);
        row.putString("targetRelativePath", paths.getString(MAP_ART));
        row.putLong("size", art.length);
        row.putString("sha256", java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(art)));
        row.putString("source", "original-map-art");
        var rows = new net.minecraft.nbt.NbtList();
        rows.add(row);
        metadata.put("SharedAssets", rows);
    }

    private static void writeInitialTemplate(ServerWorld source, SlimeTemplateStore store, String mapId,
            net.minecraft.world.chunk.WorldChunk chunk) throws Exception {
        NbtCompound chunkTag = ChunkSerializer.serialize(source, chunk);
        NbtCompound properties = source.getServer().getSaveProperties().cloneWorldNbt(source.getRegistryManager(), null);
        properties.put("GameRules", source.getGameRules().toNbt());
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", properties);
        NbtCompound variables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(source).writeToNbt(variables, source.getRegistryManager());
        metadata.put("MapVariables", variables);
        byte[] art = mapArt(source, 7);
        describeMapArt(metadata, art);
        try (SlimeTemplateStore.Writer writer = store.begin(mapId)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put(SlimeChunkIo.entry("region", chunk.getPos()), SlimeNbt.encode(chunkTag));
            writer.put(MAP_ART, art);
            writer.put("assets/data/editor_pin_probe.dat", new byte[]{42});
            writer.publish();
        }
    }

    private static SlimeTemplateStore realStore(MinecraftServer server) {
        return SlimeTemplateStore.shared(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
    }

    /**
     * The store directory survives across batches and repeated runs in the same run directory, so each fixture
     * must start from a clean slate: no leftover template and no leftover draft pinning a foreign revision.
     */
    private static void removeStoredMap(MinecraftServer server, String mapId) throws java.io.IOException {
        java.nio.file.Files.deleteIfExists(realStore(server).templatePath(mapId));
        java.nio.file.Files.deleteIfExists(draftFile(server, mapId));
        java.nio.file.Files.deleteIfExists(recoveryFile(server, mapId));
    }


    // ---------------------------------------------------------------------------------------------
    // The full edit/publish/recover round trip
    // ---------------------------------------------------------------------------------------------

    private static NbtCompound structureMap() throws Exception {
        return net.minecraft.nbt.StringNbtReader.parse("""
                {MapVariables:{playAreaMinX:0d,playAreaMinY:64d,playAreaMinZ:0d,playAreaMaxX:4d,playAreaMaxY:69d,
                playAreaMaxZ:4d,spectatorSpawnPosX:2d,spectatorSpawnPosY:68d,spectatorSpawnPosZ:2d},
                MapConfiguration:{sparkdlc_structures:{slots:[{name:'cabin',x:0,y:64,z:0,sx:2,sy:3,sz:2,variants:[
                {name:'a',x:0,y:64,z:8,weight:1},{name:'b',x:4,y:64,z:8,weight:1}]}]},
                rooms:[{name:'Room 101',max_players:1,spawn_points:[
                {x:0.5d,y:65d,z:8.5d,yaw:0f,pitch:0f},{x:5.5d,y:65d,z:8.5d,yaw:90f,pitch:0f}]}]}}
                """);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_structure_rules")
    public void everyActiveVariantNeedsARoomLanding(TestContext context) throws Exception {
        NbtCompound config = structureMap();
        MapEditConfig.Room room = MapEditConfig.rooms(config).getFirst();
        MapEditConfig.writeRooms(config, List.of(new MapEditConfig.Room(room.spawnPoints().subList(1, 2), 1, room.name())));
        context.assertTrue(MapEditValidation.hasProblems(config), "one roll would strand a guest");
        NbtCompound change = config.copy();
        MapStructures.setWeight(change, 0, 0, 0);
        context.assertTrue(!MapStructures.setWeight(change, 0, 1, 0), "the last active variant cannot be disabled");
        NbtCompound merged = MapEditConfig.mergeFields(config, config, change);
        context.assertTrue(!MapEditValidation.hasProblems(merged), "disabled room layout still required a landing");
        MapEditConfig.configuration(merged).remove("sparkdlc_structures");
        context.assertTrue(MapEditValidation.hasProblems(merged), "ordinary maps accepted a spawn outside the arena");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_structure_copy", tickLimit = 4000)
    public void previewAndMatchUseSeparateDraws(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        Identifier id = source.getRegistryKey().getValue();
        Editor editor = Editor.create(source, "layout-editor");
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();
        AtomicReference<CompletableFuture<Boolean>> preview = new AtomicReference<>();
        AtomicReference<NativeSlimeWorld> match = new AtomicReference<>();
        AtomicReference<MapStructureAssembly> job = new AtomicReference<>();
        BlockPos floor = new BlockPos(1, 64, 0);
        poll(context, List.of(resetStep(server, "structure-start"), new Step("structure-fixture", ctx -> {
            removeStoredMap(server, id.toString());
            NbtCompound metadata = structureMap();
            MapStructures.setWeight(metadata, 0, 0, 0);
            metadata.putString("MapId", id.toString());
            metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
            metadata.put("DimensionOptions", dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapConfiguration.dimensionOptions(source));
            try (SlimeTemplateStore.Writer writer = realStore(server).begin(id.toString())) {
                writer.put("metadata.nbt", SlimeNbt.encode(metadata));
                writer.publish();
            }
            session.set(SlimeMapEdits.open(source, editor));
            return true;
        }, 30), new Step("structure-preview", ctx -> {
            if (!session.get().ready()) return false;
            ServerWorld copy = session.get().world();
            copy.setBlockState(floor.south(8), Blocks.GOLD_BLOCK.getDefaultState());
            preview.set(SlimeMapEdits.previewStructures(id, editor.getUuid(), true));
            return true;
        }, 1000), new Step("structure-roll", ctx -> {
            if (!preview.get().isDone()) return false;
            ctx.assertTrue(preview.get().join() && session.get().world().getBlockState(floor).isOf(Blocks.GOLD_BLOCK),
                    "first-template preview missed the workshop edit");
            NativeSlimeWorld arena = NativeSlimeWorld.create(server, source.getRegistryKey(), realStore(server).open(id.toString()));
            match.set(arena);
            arena.world().setBlockState(floor.add(4, 0, 8), Blocks.EMERALD_BLOCK.getDefaultState());
            job.set(new MapStructureAssembly(arena, false));
            return true;
        }, 1000), new Step("structure-landing", ctx -> {
            if (!job.get().advance()) return false;
            try (MapStructureAssembly assembly = job.get()) {
                ctx.assertTrue(match.get().world().getBlockState(floor).isOf(Blocks.EMERALD_BLOCK), "wrong room variant");
                var points = MapEditConfig.rooms(match.get().configDocument()).getFirst().spawnPoints();
                ctx.assertTrue(points.size() == 1 && points.getFirst().pos().equals(floor.up().toBottomCenterPos())
                        && points.getFirst().yaw() == 90, "wrong room landing: " + points);
                ctx.assertTrue(MapEditConfig.rooms(SlimeMapEdits.draftConfig(id)).getFirst().spawnPoints().size() == 2,
                        "the match rewrote the workshop");
            } finally {
                match.get().close();
                SlimeMapEdits.close(editor);
            }
            return true;
        }, 1000), resetStep(server, "structure-end")), 0, 0);
    }

    /** Bounded regression for shared edits, publication pins, rebasing and draft restart recovery. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_edit_suite", tickLimit = 8000)
    public void sharedDraftPublicationRoundTrip(TestContext context) throws Exception {
        poll(context, roundtripSteps(context), 0, 0);
    }

    /** Completion observers must see a settled result, not a false idle/empty workspace. / 完成监听者必须看到已落定结果，而非空闲但无结果的工作区。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_stats_completion", tickLimit = 6000)
    public void statisticsCompletionPublishesBeforeObservers(TestContext context) throws Exception {        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        var map = source.getRegistryKey().getValue();
        String mapId = map.toString();
        BlockPos pos = context.getAbsolutePos(new BlockPos(2, 2, 2));
        AtomicReference<Editor> editor = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();
        AtomicReference<NbtCompound> observed = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<CompletableFuture<NbtCompound>> retry = new AtomicReference<>();
        List<Step> steps = new ArrayList<>();
        steps.add(resetStep(server, "stats-start-clean"));
        steps.add(new Step("stats-fixture", ctx -> {
            removeStoredMap(server, mapId);
            source.setBlockState(pos, Blocks.GOLD_BLOCK.getDefaultState());
            writeInitialTemplate(source, realStore(server), mapId, source.getChunk(pos.getX() >> 4, pos.getZ() >> 4));
            editor.set(Editor.create(source, "stats-editor"));
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 30));
        steps.add(new Step("stats-ready", ctx -> {
            ctx.assertTrue(!session.get().failed(), "statistics fixture failed to open");
            return session.get().ready();
        }, 2000));
        steps.add(new Step("stats-register-observer-before-io", ctx -> {
            var ioField = SlimeMapEdits.class.getDeclaredField("io");
            ioField.setAccessible(true);
            var executor = (java.util.concurrent.ExecutorService) ioField.get(null);
            var release = new java.util.concurrent.CountDownLatch(1);
            executor.submit(() -> {
                try { release.await(5, java.util.concurrent.TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            });
            try {
                var scan = SlimeMapEdits.statistics(map);
                ctx.assertTrue(scan == SlimeMapEdits.statistics(map), "duplicate request started a different scan");
                scan.whenComplete((result, error) -> {
                    if (error != null) { failure.set(error); return; }
                    try { observed.set(SlimeMapEdits.workspace(map, editor.get().getUuid())); }
                    catch (Throwable problem) { failure.set(problem); }
                });
            } finally { release.countDown(); }
            return true;
        }, 30));
        steps.add(new Step("stats-completion-is-visible", ctx -> {
            ctx.assertTrue(failure.get() == null, "statistics failed: " + failure.get());
            NbtCompound info = observed.get();
            if (info == null) return false;
            ctx.assertTrue(info.contains("stats", net.minecraft.nbt.NbtElement.COMPOUND_TYPE),
                    "statistics future completed before the result reached workspace");
            ctx.assertTrue(!info.getBoolean("statsLoading"), "completed statistics still report loading");
            ctx.assertTrue(info.getCompound("stats").getLong("nonAir") > 0, "statistics result is empty");
            return true;
        }, 2000));
        steps.add(new Step("stats-failure-has-terminal-facts", ctx -> {
            // An editor's edit (only those count; the world moving by itself does not).
            // 编辑者的编辑（只有这些计入；世界自己的变化不计）。
            session.get().world().setBlockState(pos.up(), Blocks.DIAMOND_BLOCK.getDefaultState());
            SlimeMapEdits.markWorldChanged(session.get().world());
            var mutations = statisticsMutations(session.get());
            mutations.put("region/2147483646.2147483646.nbt", java.util.Optional.of(new byte[]{1, 2, 3}));
            observed.set(null); failure.set(null);
            var scan = SlimeMapEdits.statistics(map);
            retry.set(scan);
            scan.whenComplete((result, error) -> {
                failure.set(error);
                observed.set(SlimeMapEdits.workspace(map, editor.get().getUuid()));
            });
            return true;
        }, 30));
        steps.add(new Step("stats-failure-settled", ctx -> {
            if (observed.get() == null) return false;
            ctx.assertTrue(failure.get() != null, "corrupt statistics input unexpectedly succeeded");
            ctx.assertTrue(!observed.get().getBoolean("statsLoading"), "failed statistics still report loading");
            ctx.assertTrue(!observed.get().getString("statsError").isEmpty(), "statistics error was not installed before completion");
            ctx.assertTrue(observed.get().contains("stats", net.minecraft.nbt.NbtElement.COMPOUND_TYPE),
                    "failed refresh hid the last successful statistics snapshot");
            statisticsMutations(session.get()).remove("region/2147483646.2147483646.nbt");
            retry.set(SlimeMapEdits.statistics(map));
            session.get().world().setBlockState(pos.up(2), Blocks.EMERALD_BLOCK.getDefaultState());
            SlimeMapEdits.markWorldChanged(session.get().world());
            return true;
        }, 2000));
        steps.add(new Step("stats-stale-snapshot-remains-visible", ctx -> {
            if (!retry.get().isDone()) return false;
            ctx.assertTrue(!retry.get().isCompletedExceptionally(), "statistics retry failed after input repair");
            var info = SlimeMapEdits.workspace(map, editor.get().getUuid());
            ctx.assertTrue(info.contains("stats", net.minecraft.nbt.NbtElement.COMPOUND_TYPE), "completed snapshot disappeared after an edit");
            ctx.assertTrue(info.getBoolean("statsStale"), "an edit during scan was not marked as a stale snapshot");
            ctx.assertTrue(!info.getBoolean("statsLoading"), "completed stale snapshot restarted itself");
            retry.set(SlimeMapEdits.statistics(map));
            return true;
        }, 2000));
        steps.add(new Step("stats-explicit-refresh-is-current", ctx -> {
            if (!retry.get().isDone()) return false;
            ctx.assertTrue(!retry.get().isCompletedExceptionally(), "explicit statistics refresh failed");
            var info = SlimeMapEdits.workspace(map, editor.get().getUuid());
            ctx.assertTrue(!info.getBoolean("statsStale"), "explicit refresh did not settle on the current revision");
            ctx.assertTrue(info.getString("statsError").isEmpty(), "successful retry retained an obsolete error");
            SlimeMapEdits.close(editor.get());
            return true;
        }, 2000));
        steps.add(resetStep(server, "stats-cleanup"));
        poll(context, steps, 0, 0);
    }

    // ---------------------------------------------------------------------------------------------
    // Environment configuration end-to-end / 环境配置端到端
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_environment_geometry")
    public void rotatedDistantClipsMeetAtTheSameEdge(TestContext context) {
        Box source = new Box(10_000_000, 64, 0, 10_000_030, 72, 20);
        var scene = new MapSceneryConfig.Scene(true, new MapEditConfig.OrientedPos(0, 64, 0, 30, 0),
                8, 0, 0, false, List.of(new MapSceneryConfig.Clip("clip", "clip", source)));
        List<MapSceneryTransform.Placement> copies = MapSceneryTransform.positions(scene, 0, 1);
        Vec3d camera = new Vec3d(0, 64, 0);
        Vector3f end = copies.get(1).chunkOffset(camera, source.minX, source.minY, source.minZ)
                .add((float) source.getLengthX(), 0, 0);
        Vector3f start = copies.get(2).chunkOffset(camera, source.minX, source.minY, source.minZ);
        context.assertTrue(end.equals(start, 0.0001F), "a rotated scenery loop split at the seam: " + end + " vs " + start);
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_environment_geometry")
    public void sceneryFogFollowsEachDisplayedCopy(TestContext context) {
        Box source = new Box(-48, 64, 21, -32, 72, 28);
        var camera = new Vec3d(5.5, 71, -3.5);
        var vertex = new Vector3f(2, 3, 4);
        for (float yaw : new float[]{0, 37, 90, -140}) {
            var scene = new MapSceneryConfig.Scene(true, new MapEditConfig.OrientedPos(4, 68, 25, yaw, 0),
                    8, 0, 1, false, List.of(new MapSceneryConfig.Clip("clip", "clip", source)));
            for (var copy : MapSceneryTransform.positions(scene, 3.5, 2)) {
                Vector3f expected = copy.matrix().transformPosition(new Vector3f(vertex).add(-48, 64, 21))
                        .sub(camera.toVector3f());
                Vector3f shader = copy.chunkOffset(camera, source.minX, source.minY, source.minZ).add(vertex);
                context.assertTrue(Math.abs(expected.length() - shader.length()) < 0.0001F,
                        "shader used source-local instead of camera-relative fog distance");
                context.assertTrue(copy.matrix().transformDirection(shader).equals(expected, 0.0001F),
                        "fog offset displaced a rotated scenery copy");
            }
        }
        context.complete();
    }

    /**
     * The environment chain on the real server: the template's environment reaches the editing copy's
     * live component, an invalid write is refused atomically without touching the draft or the revision,
     * a valid write re-resolves the live configuration in place and advances the per-instance snapshot
     * revision exactly once, the snapshot targeting follows the player across worlds, and the custom
     * {@code sparkdlc_environment} subtree survives the draft round trip and publication — while a match
     * copy pinned before publication keeps the environment of its own revision.
     * 真实服务端上的环境链路：模板的环境到达编辑副本的活动组件；无效写入被原子拒绝，不触碰草稿与修订号；
     * 有效写入就地重新解析活动配置并把按实例的快照修订恰好推进一次；快照定向随玩家跨世界跟随；
     * 自定义 {@code sparkdlc_environment} 子树经受草稿往返与发布——而发布前钉住的比赛副本保持自己修订的环境。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_environment", tickLimit = 8000)
    public void environmentEditingRoundTrip(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        net.minecraft.util.Identifier mapIdentifier = source.getRegistryKey().getValue();
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 2, 1));

        AtomicReference<Editor> editor = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();
        AtomicReference<ServerWorld> editWorld = new AtomicReference<>();
        AtomicReference<NativeSlimeWorld> pinnedCopy = new AtomicReference<>();
        AtomicReference<NativeSlimeWorld> freshCopy = new AtomicReference<>();
        AtomicReference<CompletableFuture<SlimeMapEdits.PublishResult>> publishFuture = new AtomicReference<>();
        long[] revisionBefore = new long[1];

        List<Step> steps = new ArrayList<>();
        steps.add(resetStep(server, "env-start-clean"));

        // 1. Fixture carries a real environment: native scenery plus the module's custom subtree.
        steps.add(new Step("env-fixture", ctx -> {
            removeStoredMap(server, mapId);
            writeEnvironmentTemplate(source, realStore(server), mapId,
                    source.getChunk(pos.getX() >> 4, pos.getZ() >> 4));
            editor.set(Editor.create(source, "env-editor"));
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 30));

        steps.add(new Step("env-ready", ctx -> {
            ctx.assertTrue(!session.get().failed(), "environment fixture failed to open: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            ServerWorld world = session.get().world();
            editWorld.set(world);
            // The live component resolves the template environment on the server side — this is the
            // exact input the CCA sync serializes for clients. / 活动组件在服务端解析模板环境——这正是
            // CCA 同步为客户端序列化的输入。
            var component = dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent.KEY.get(world);
            ctx.assertTrue(component.getSceneryConfig().heightOffset() == 120,
                    "the editing copy did not resolve the template scenery, got "
                            + component.getSceneryConfig().heightOffset());
            NativeSlimeWorld instance = NativeSlimeWorld.find(world);
            ctx.assertTrue(instance != null, "editing copy missing from the runtime registry");
            ctx.assertTrue(instance.configDocument().getCompound("MapConfiguration")
                            .getCompound("sparkdlc_environment").getDouble("wind_x") == 3.0,
                    "the custom environment subtree did not reach the copy's live document");
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.motion(instance.configDocument())
                            == dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Motion.STATIC,
                    "the fixture motion mode did not round trip");
            return true;
        }, 2000));

        // 2. Invalid candidates are refused atomically: no revision, no document mutation, no exception escape.
        steps.add(new Step("env-invalid-write-atomic", ctx -> {
            long revision = SlimeMapEdits.configRevision(mapIdentifier);
            NbtCompound before = SlimeMapEdits.draftConfig(mapIdentifier);
            NbtCompound reversed = before.copy();
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(reversed,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SCENERY_MIN_X, 500);
            boolean refused = false;
            try {
                SlimeMapEdits.writeConfig(mapIdentifier, reversed, revision);
            } catch (IllegalStateException expected) {
                refused = true;
            }
            ctx.assertTrue(refused, "a reversed scenery range was written instead of refused");
            ctx.assertTrue(SlimeMapEdits.configRevision(mapIdentifier) == revision,
                    "the refused write still advanced the configuration revision");
            ctx.assertTrue(SlimeMapEdits.draftConfig(mapIdentifier).equals(before),
                    "the refused write still mutated the draft document");
            NbtCompound mistyped = before.copy();
            mistyped.getCompound("MapConfiguration").getCompound("scenery").putString("height_offset", "banana");
            refused = false;
            try {
                SlimeMapEdits.writeConfig(mapIdentifier, mistyped, revision);
            } catch (IllegalStateException expected) {
                refused = true;
            }
            ctx.assertTrue(refused, "a wrong-typed scenery leaf was written instead of refused");
            ctx.assertTrue(SlimeMapEdits.configRevision(mapIdentifier) == revision,
                    "the wrong-typed write still advanced the configuration revision");
            return true;
        }, 30));

        // 3. A valid write re-resolves the live copy in place and counts exactly one snapshot revision.
        steps.add(new Step("env-valid-write", ctx -> {
            long revision = SlimeMapEdits.configRevision(mapIdentifier);
            revisionBefore[0] = dev.caecorthus.sparkdlc.mapedit.MapEnvironmentService
                    .currentRevision(editWorld.get().getRegistryKey().getValue());
            NbtCompound config = SlimeMapEdits.draftConfig(mapIdentifier);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SCENERY_HEIGHT, 130);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setMotion(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Motion.TRAIN);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setSound(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.SoundField.OUTSIDE, "minecraft:ambient.cave");
            String sceneryClip = dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.addClip(config, "Published terrain");
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.updateClip(config,
                    new dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.Clip(sceneryClip, "Published terrain",
                            new net.minecraft.util.math.Box(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 2, pos.getY() + 3, pos.getZ() + 4)));
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.setCenter(config,
                    new dev.caecorthus.sparkdlc.mapedit.MapEditConfig.OrientedPos(100, 64, 200, 90, 0));
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.setEnabled(config, true);
            MapTaskConfiguration.setEnabled(config, MapTaskConfiguration.Feature.TRANSPORT, true);
            MapTaskConfiguration.setEnabled(config, MapTaskConfiguration.Feature.MINIGAMES, false);
            MapTaskConfiguration.setMinigameEnabled(config, "math", false);
            MapTaskConfiguration.setNumber(config, MapTaskConfiguration.NumberField.REFRESH_SECONDS, 90);
            config.getCompound("MapConfiguration").getCompound(MapTaskConfiguration.KEY).putString("PrivateTaskField", "preserved-task-settings");
            ctx.assertTrue(SlimeMapEdits.writeConfig(mapIdentifier, config, revision),
                    "the valid environment write was rejected");
            ctx.assertTrue("E406060B".equals(SlimeMapEdits.draftConfig(mapIdentifier).getCompound("MapConfiguration")
                            .getCompound("fog").getString("night_color")), "saving another field changed the imported fog");
            var component = dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent.KEY.get(editWorld.get());
            ctx.assertTrue(component.getSceneryConfig().heightOffset() == 130,
                    "the live copy kept rendering the stale height after the write, got "
                            + component.getSceneryConfig().heightOffset());
            NativeSlimeWorld instance = NativeSlimeWorld.find(editWorld.get());
            ctx.assertTrue(instance.configuration().getSceneryOrDefault().heightOffset() == 130,
                    "the instance configuration record did not move with the write");
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.motion(instance.configDocument())
                            == dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Motion.TRAIN,
                    "the custom motion edit did not reach the live document");
            assertTaskSettings(ctx, MapTaskService.configuration(editWorld.get()));
            long revisionAfter = dev.caecorthus.sparkdlc.mapedit.MapEnvironmentService
                    .currentRevision(editWorld.get().getRegistryKey().getValue());
            ctx.assertTrue(revisionAfter == revisionBefore[0] + 1,
                    "one accepted write must advance the snapshot revision exactly once, went "
                            + revisionBefore[0] + " -> " + revisionAfter);
            return true;
        }, 30));

        // 4. Snapshot content at the real construction boundary: inside the copy the payload carries the
        //    runtime world id, the editor flag and the live environment; outside it is the clearing form
        //    of the source world. The wire codec round-trip is what the client actually decodes. The
        //    teleports still exercise the real listener trigger; end-to-end delivery stays with the
        //    native client audit. / 真实构造边界上的快照内容：副本内负载携带运行世界 id、editor 标记与
        //    活动环境；副本外是源世界的清除形态。线格式 codec 往返即客户端实际解码的内容。传送仍演练
        //    真实监听器触发；端到端送达由原生客户端审计验证。
        steps.add(new Step("env-snapshot-targeting", ctx -> {
            editor.get().teleport(editWorld.get(), pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5, 0, 0);
            editor.get().teleport(source, pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5, 0, 0);
            var inside = dev.caecorthus.sparkdlc.mapedit.MapEnvironmentService.snapshotFor(editWorld.get());
            ctx.assertTrue(editWorld.get().getRegistryKey().getValue().equals(inside.worldId()),
                    "the copy snapshot must be keyed by its own runtime world id");
            ctx.assertTrue(inside.editor(), "the editing copy snapshot lost the editor flag");
            ctx.assertTrue(!inside.empty(), "the editing copy snapshot must not read as a clearing payload");
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(inside.configuration(),
                            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SCENERY_HEIGHT) == 130.0,
                    "the copy snapshot does not carry the live environment height");
            ctx.assertTrue(inside.revision() == revisionBefore[0] + 1,
                    "the copy snapshot must carry the revision of the accepted write");
            net.minecraft.network.RegistryByteBuf buf = new net.minecraft.network.RegistryByteBuf(
                    io.netty.buffer.Unpooled.buffer(), server.getRegistryManager());
            dev.caecorthus.sparkdlc.mapedit.net.MapEnvironmentS2CPayload.CODEC.encode(buf, inside);
            var decoded = dev.caecorthus.sparkdlc.mapedit.net.MapEnvironmentS2CPayload.CODEC.decode(buf);
            ctx.assertTrue(decoded.worldId().equals(inside.worldId()) && decoded.editor()
                            && decoded.revision() == inside.revision()
                            && decoded.configuration().equals(inside.configuration()),
                    "the environment payload did not survive its own wire codec");
            buf.release();
            var outside = dev.caecorthus.sparkdlc.mapedit.MapEnvironmentService.snapshotFor(source);
            ctx.assertTrue(source.getRegistryKey().getValue().equals(outside.worldId()),
                    "the clearing payload must be keyed by the world the player actually stands in");
            ctx.assertTrue(outside.empty() && !outside.editor(),
                    "a world without a map environment must answer with the clearing form");
            return true;
        }, 30));

        // 5. Pin a match copy on the pre-edit template before publishing.
        steps.add(new Step("env-pin-match-copy", ctx -> {
            SlimeTemplateStore store = realStore(server);
            pinnedCopy.set(NativeSlimeWorld.create(server, source.getRegistryKey(), store.open(mapId)));
            ctx.assertTrue(pinnedCopy.get().configuration().getSceneryOrDefault().heightOffset() == 120,
                    "the pinned match copy must boot on the published baseline height of 120");
            return true;
        }, 30));

        // 6. Publish: the custom subtree must survive into the published document.
        steps.add(new Step("env-publish", ctx -> {
            publishFuture.set(SlimeMapEdits.publish(mapIdentifier, editor.get()));
            return true;
        }, 5));

        steps.add(new Step("env-publish-done", ctx -> {
            CompletableFuture<SlimeMapEdits.PublishResult> future = publishFuture.get();
            if (!future.isDone()) return false;
            future.join();
            NbtCompound published = SlimeMapEdits.publishedConfig(mapIdentifier);
            assertTaskSettings(ctx, published);
            ctx.assertTrue(!MapTaskConfiguration.enabled(MapTaskService.configuration(pinnedCopy.get().world()), MapTaskConfiguration.Feature.TRANSPORT),
                    "publishing changed the task settings of a previously pinned match");
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.motion(published)
                            == dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Motion.TRAIN,
                    "the custom motion mode did not survive publication");
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(published,
                            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SCENERY_HEIGHT) == 130.0,
                    "the scenery edit did not survive publication");
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getSound(published,
                            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.SoundField.OUTSIDE)
                            .equals("minecraft:ambient.cave"),
                    "the custom sound did not survive publication");
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.read(published).enabled()
                            && dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.read(published).clips().size() == 1,
                    "the clip loop did not survive publication");
            ctx.assertTrue(!dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.read(pinnedCopy.get().configDocument()).enabled(),
                    "publication replaced the loop of a previously pinned match copy");
            ctx.assertTrue(pinnedCopy.get().configuration().getSceneryOrDefault().heightOffset() == 120,
                    "publication rewrote the pinned match copy's environment");
            SlimeTemplateStore store = realStore(server);
            freshCopy.set(NativeSlimeWorld.create(server, source.getRegistryKey(), store.open(mapId)));
            assertTaskSettings(ctx, MapTaskService.configuration(freshCopy.get().world()));
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.read(freshCopy.get().configDocument()).enabled(),
                    "a fresh match copy lost the published clip loop");
            ctx.assertTrue(freshCopy.get().configuration().getSceneryOrDefault().heightOffset() == 130,
                    "a fresh match copy did not boot on the newly published environment, got "
                            + freshCopy.get().configuration().getSceneryOrDefault().heightOffset());
            return true;
        }, 2000));

        // 7. The draft round trip: close, wait for recycling, reopen — the unpublished-then-published
        //    environment must still read back from the persisted draft/document chain.
        steps.add(new Step("env-close", ctx -> {
            SlimeMapEdits.close(editor.get());
            return true;
        }, 10));

        steps.add(new Step("env-copy-recycled", ctx -> {
            return NativeSlimeWorld.find(editWorld.get()) == null;
        }, 2000));

        steps.add(new Step("env-reopen", ctx -> {
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("env-reopened-document", ctx -> {
            ctx.assertTrue(!session.get().failed(), "environment reopen failed: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            NbtCompound config = SlimeMapEdits.draftConfig(mapIdentifier);
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.motion(config)
                            == dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Motion.TRAIN,
                    "the custom motion mode did not survive the draft round trip");
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(config,
                            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SCENERY_HEIGHT) == 130.0,
                    "the scenery edit did not survive the draft round trip");
            assertTaskSettings(ctx, config);
            assertTaskSettings(ctx, MapTaskService.configuration(session.get().world()));
            var scenery = dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.read(config);
            ctx.assertTrue(scenery.enabled() && scenery.clips().size() == 1
                            && scenery.center() != null && scenery.center().yaw() == 90,
                    "the persisted draft lost its clip source, display center or heading");
            var component = dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent.KEY.get(session.get().world());
            ctx.assertTrue(component.getSceneryConfig().heightOffset() == 130,
                    "the rebuilt copy did not boot on the persisted environment");
            return true;
        }, 2000));

        steps.add(new Step("env-cleanup", ctx -> {
            try {
                pinnedCopy.get().close();
                freshCopy.get().close();
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("environment match copy close failed: " + failure);
            }
            SlimeMapEdits.close(editor.get());
            return true;
        }, 30));
        steps.add(resetStep(server, "env-final-cleanup"));
        poll(context, steps, 0, 0);
    }

    // ---------------------------------------------------------------------------------------------
    // Cross-server template transfer / 跨服务器模板迁移
    // ---------------------------------------------------------------------------------------------

    /**
     * The operator workflow end to end: a fully configured map is published on one server, its
     * {@code .sparkmap} file — and nothing else — is copied into a fresh server's import inbox,
     * the hot import installs it by raw bytes, and a brand-new editing copy plus a brand-new
     * Native copy booted from the installed template carry every configuration leaf: the
     * {@code MapVariables} spawn/spectator/play-area leaves including unknown private keys, the
     * native and the module's own task switches with custom coin/token/sanity rewards, the
     * wind/snow parameters, the scenery loop's clip order, sources, center, speed, derived
     * period and reverse flag, the room list with capacities and spawn points, and unknown
     * private fields at every level of {@code MapConfiguration}.
     *
     * <p>The transfer is honest about the server's static caches: between publication and import
     * the edit and the import subsystems are stopped, cleared and started again exactly like a
     * fresh boot, the formal template file, the draft and the recovery files of the publishing
     * life are deleted, and only then are the copied bytes dropped as
     * {@code <leaf>.importing.sparkmap}. Nothing in memory can satisfy an assertion afterwards:
     * every read goes through the freshly scanned file, the freshly written catalog and freshly
     * created store objects. A republish on the receiving side proves the chain does not erode
     * the document even when it round-trips through a live editing copy a second time.
     * 操作者工作流端到端：完整配置的地图在一台服务器发布，仅其 {@code .sparkmap} 文件被复制进
     * 全新服务器的导入收件箱，热导入按原始字节安装，全新的编辑副本与全新 Native 运行副本携带每一片
     * 配置叶子——{@code MapVariables} 的出生/旁观/游玩区叶子含未知私有键、原生与本模块任务开关与
     * 自定义金币/代币/理智奖励、风雪参数、外景循环的片段顺序/框选/中心/速度/推算周期/反向、
     * 房间列表含容量与落点，以及 {@code MapConfiguration} 各层级的未知私有字段。
     *
     * <p>迁移对服务端静态缓存是诚实的：发布与导入之间，编辑与导入两个子系统按全新开机精确地
     * 停止/清空/重启，发布期产生的正式模板文件、草稿与恢复文件全部删除，然后才把复制的字节作为
     * {@code <leaf>.importing.sparkmap} 投放。之后内存中没有任何东西能满足断言：每次读取都经过
     * 新鲜扫描的文件、新鲜写入的编目与新建的存储对象。接收侧的一次再发布证明链路即使在活动编辑
     * 副本上第二次往返也不侵蚀文档。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_xserver_import", tickLimit = 12000)
    public void publishedTemplateTransfersAcrossServers(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        net.minecraft.util.Identifier mapIdentifier = net.minecraft.util.Identifier.of("sparkdlc_xfer", "configured_" + UUID.randomUUID().toString().replace("-", ""));
        String mapId = mapIdentifier.toString();
        Path importingFile = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout.inboxRoot(server.getSavePath(WorldSavePath.ROOT))
                .resolve(mapIdentifier.getPath() + ".sparkmap");
        BlockPos pos = context.getAbsolutePos(new BlockPos(1, 2, 1));
        double ax = pos.getX(), ay = pos.getY(), az = pos.getZ();

        AtomicReference<Editor> editor = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();
        AtomicReference<ServerWorld> aWorld = new AtomicReference<>();
        AtomicReference<NativeSlimeWorld> runCopy = new AtomicReference<>();
        AtomicReference<CompletableFuture<SlimeMapEdits.PublishResult>> publishFuture = new AtomicReference<>();
        NbtCompound[] truthVariables = new NbtCompound[1];
        NbtCompound[] truthConfiguration = new NbtCompound[1];

        List<Step> steps = new ArrayList<>();
        steps.add(resetStep(server, "xfer-start-clean"));

        steps.add(new Step("xfer-fixture", ctx -> {
            SlimeMapImports.stop(server);
            SlimeMapImports.clear(server);
            removeStoredMap(server, mapId);
            java.nio.file.Files.deleteIfExists(importingFile);
            java.nio.file.Files.deleteIfExists(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout.readyMarker(importingFile));
            writeEnvironmentTemplate(source, realStore(server), mapId,
                    source.getChunk(pos.getX() >> 4, pos.getZ() >> 4));
            editor.set(Editor.create(source, "xfer-editor"));
            session.set(SlimeMapEdits.open(server, mapIdentifier, editor.get()));
            return true;
        }, 30));

        steps.add(new Step("xfer-editor-ready", ctx -> {
            ctx.assertTrue(!session.get().failed(), "transfer fixture failed to open: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            aWorld.set(session.get().world());
            return true;
        }, 2000));

        // One CAS write installs the whole configuration the operator would have authored: spawn
        // and play area, environment, weather, tasks and rewards, the scenery loop, rooms, and
        // unknown private fields at every level the tree allows. / 一次 CAS 写入安装操作者会配置的
        // 全部内容：出生点与游玩区、环境、风雪、任务与奖励、外景循环、房间，以及树允许的每级未知私有字段。
        steps.add(new Step("xfer-write-config", ctx -> {
            NbtCompound config = SlimeMapEdits.draftConfig(mapIdentifier);
            long revision = SlimeMapEdits.configRevision(mapIdentifier);

            dev.caecorthus.sparkdlc.mapedit.MapEditConfig.writeBox(config, "playArea",
                    new net.minecraft.util.math.Box(Math.min(-512, ax - 10), -64, Math.min(-512, az - 10), Math.max(512, ax + 64), 320, Math.max(512, az + 64)));
            dev.caecorthus.sparkdlc.mapedit.MapEditConfig.writeOrientedPos(config, "spawnPos",
                    new dev.caecorthus.sparkdlc.mapedit.MapEditConfig.OrientedPos(8.5, 4.0, 8.5, 45.0f, -5.0f));
            dev.caecorthus.sparkdlc.mapedit.MapEditConfig.writeOrientedPos(config, "spectatorSpawnPos",
                    new dev.caecorthus.sparkdlc.mapedit.MapEditConfig.OrientedPos(9.5, 5.0, 9.5, 90.0f, 10.0f));
            config.getCompound("MapVariables").putString("PrivateAuthorField", "preserve-me-cross-server");

            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SCENERY_HEIGHT, 130);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SCENERY_MIN_X, -500);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SCENERY_MAX_X, 500);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.FOG_START, 10);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.FOG_END_MOVING, 90);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.FOG_END_STATIONARY, 70);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.FOG_NIGHT_COLOR, 0x336699);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setFlag(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.FlagField.CAMERA_SHAKE, false);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setFlag(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.FlagField.AMBIENCE_REQUIRE_MOVING, false);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setSound(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.SoundField.INSIDE, "minecraft:ambient.cave");
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setSound(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.SoundField.OUTSIDE, "minecraft:ambient.underwater.enter");
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setMotion(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Motion.TRAIN);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setSnow(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Snow.ON);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.WIND_X, 3.5);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.WIND_Y, -1.25);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.WIND_Z, 0.5);
            dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SNOW_DENSITY, 1.75);

            MapTaskConfiguration.setTaskEnabled(config, MapTaskConfiguration.TaskType.SLEEP, false);
            MapSelectionSettings.set(config, MapSelectionSettings.Kind.ROLE, Identifier.of("noellesroles", "time_keeper"), MapSelectionSettings.Choice.DISABLED);
            MapSelectionSettings.set(config, MapSelectionSettings.Kind.ROLE, Identifier.of("wathe", "veteran"), MapSelectionSettings.Choice.ENABLED);
            MapSelectionSettings.set(config, MapSelectionSettings.Kind.TRAIT, Identifier.of("sparkdlc", "introverted"), MapSelectionSettings.Choice.DISABLED);
            MapTaskConfiguration.setEnabled(config, MapTaskConfiguration.Feature.TRANSPORT, true);
            MapTaskConfiguration.setEnabled(config, MapTaskConfiguration.Feature.PRAY, true);
            MapTaskConfiguration.setEnabled(config, MapTaskConfiguration.Feature.MINIGAMES, true);
            MapTaskConfiguration.setMinigameEnabled(config, "math", false);
            MapTaskConfiguration.setNumber(config, MapTaskConfiguration.NumberField.REFRESH_SECONDS, 90);
            MapTaskConfiguration.setNumber(config, MapTaskConfiguration.NumberField.COOLDOWN_SECONDS, 45);
            MapTaskConfiguration.setNumber(config, MapTaskConfiguration.NumberField.TOKEN_REWARD, 5);
            MapTaskConfiguration.setReward(config, MapTaskConfiguration.TaskType.TRANSPORT,
                    new MapTaskConfiguration.Reward(MapTaskConfiguration.RewardMode.CUSTOM, 120, 7, 30));
            MapTaskConfiguration.setReward(config, MapTaskConfiguration.TaskType.OUTSIDE,
                    new MapTaskConfiguration.Reward(MapTaskConfiguration.RewardMode.CUSTOM, 55, 3, 15));
            MapTaskConfiguration.setReward(config, MapTaskConfiguration.TaskType.MATH,
                    new MapTaskConfiguration.Reward(MapTaskConfiguration.RewardMode.CUSTOM, 40, 9, 5));
            config.getCompound("MapConfiguration").getCompound(MapTaskConfiguration.KEY)
                    .putString("PrivateTaskField", "preserved-task-settings-cross-server");

            String clipA = dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.addClip(config, "platform");
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.updateClip(config,
                    new dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.Clip(clipA, "platform",
                            new net.minecraft.util.math.Box(ax, ay, az, ax + 5, ay + 3, az + 2)));
            String clipB = dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.addClip(config, "mountain");
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.updateClip(config,
                    new dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.Clip(clipB, "mountain",
                            new net.minecraft.util.math.Box(ax + 20, ay, az + 10, ax + 27, ay + 4, az + 12)));
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.setCenter(config,
                    new dev.caecorthus.sparkdlc.mapedit.MapEditConfig.OrientedPos(100.0, 64.0, 200.0, 90.0f, 0.0f));
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.NumberField.SPEED, 12.5);
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.NumberField.OFFSET, 3.0);
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.setNumber(config,
                    dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.NumberField.GAP, 4.0);
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.setReverse(config, true);
            dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.setEnabled(config, true);
            NbtCompound loopCompound = config.getCompound("MapConfiguration")
                    .getCompound("sparkdlc_environment").getCompound("scenery_loop");
            loopCompound.putInt("PrivateLoopField", 424242);
            loopCompound.getList("clips", net.minecraft.nbt.NbtElement.COMPOUND_TYPE)
                    .getCompound(0).putString("PrivateClipField", "clip-private-data");

            dev.caecorthus.sparkdlc.mapedit.MapEditConfig.writeRooms(config, List.of(
                    new dev.caecorthus.sparkdlc.mapedit.MapEditConfig.Room(List.of(
                            new dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint(ax + 2.5, ay + 1.0, az + 2.5, 15.0f, 0.0f),
                            new dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint(ax + 4.5, ay + 1.0, az + 4.5, 270.0f, 5.0f)),
                            2, "观景车厢"),
                    new dev.caecorthus.sparkdlc.mapedit.MapEditConfig.Room(List.of(
                            new dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint(ax + 6.5, ay + 1.0, az + 6.5, 180.0f, 0.0f)),
                            1, "动力舱")));
            config.getCompound("MapConfiguration").putString("PrivateConfigField", "unknown-config-payload");
            config.getCompound("MapConfiguration").getCompound("sparkdlc_environment")
                    .putBoolean("PrivateEnvField", true);

            ctx.assertTrue(SlimeMapEdits.writeConfig(mapIdentifier, config, revision),
                    "the cross-server fixture configuration was rejected");
            return true;
        }, 30));

        steps.add(new Step("xfer-publish", ctx -> {
            publishFuture.set(SlimeMapEdits.publish(mapIdentifier, editor.get()));
            return true;
        }, 5));

        steps.add(new Step("xfer-publish-done", ctx -> {
            CompletableFuture<SlimeMapEdits.PublishResult> future = publishFuture.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "the transfer fixture publication failed");
            NbtCompound published = SlimeMapEdits.publishedConfig(mapIdentifier);
            truthVariables[0] = published.getCompound("MapVariables").copy();
            truthConfiguration[0] = published.getCompound("MapConfiguration").copy();
            assertTransferLeaves(ctx, truthVariables[0], truthConfiguration[0], pos, "publication");
            return true;
        }, 2000));

        steps.add(new Step("xfer-close-publisher", ctx -> {
            SlimeMapEdits.close(editor.get());
            return true;
        }, 10));

        steps.add(new Step("xfer-copy-recycled", ctx -> {
            return NativeSlimeWorld.find(aWorld.get()) == null;
        }, 2000));

        // The receiving server, honestly simulated: both subsystems restart from empty memory,
        // the publishing life's formal template, draft and recovery files are deleted, and the
        // only input is the copied byte file at the exact operator drop location. Everything is
        // synchronous on this server thread, so no scan can start before the drop.
        // 接收服务器，诚实模拟：两个子系统从空内存重启，发布期的正式模板、草稿与恢复文件删除，唯一输入是
        // 精确操作者投放位置的复制字节文件。一切在本服务器线程同步完成，扫描不可能先于投放启动。
        steps.add(new Step("xfer-drop-on-receiving-server", ctx -> {
            SlimeMapEdits.onStop(server);
            SlimeMapEdits.clear(server);
            dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.stop(server);
            dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.clear(server);
            SlimeTemplateStore store = realStore(server);
            byte[] copied = java.nio.file.Files.readAllBytes(store.templatePath(mapId));
            java.nio.file.Files.deleteIfExists(store.templatePath(mapId));
            java.nio.file.Files.deleteIfExists(draftFile(server, mapId));
            java.nio.file.Files.deleteIfExists(recoveryFile(server, mapId));
            ctx.assertTrue(server.getWorld(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD, mapIdentifier)) == null
                            && dev.doctor4t.wathe.config.datapack.MapRegistry.getInstance().getMap(mapIdentifier) == null,
                    "the receiving fixture still has a source world or cached map definition");
            SlimeMapEdits.start(server, realStore(server));
            dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.start(server, realStore(server));
            java.nio.file.Files.createDirectories(importingFile.getParent());
            java.nio.file.Files.write(importingFile, copied);
            dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.requestScan(server);
            return true;
        }, 30));

        steps.add(new Step("xfer-import-settles", ctx -> {
            dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports.tick(server);
            java.util.concurrent.locks.LockSupport.parkNanos(2_000_000);
            return SlimeMapImports.status().stream().anyMatch(info -> info.map().equals(mapIdentifier)
                    && info.state() == SlimeMapImports.CatalogState.ACTIVE);
        }, 2000));

        steps.add(new Step("xfer-import-verified", ctx -> {
            SlimeTemplateStore store = realStore(server);

            ctx.assertTrue(!java.nio.file.Files.exists(
                            dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout.failedMarker(importingFile)),
                    "the copied template carried a failure note");
            ctx.assertTrue(java.nio.file.Files.isRegularFile(store.templatePath(mapId)),
                    "the copied template never reached the formal store file");
            SlimeMapImports.ImportInfo info = null;
            for (SlimeMapImports.ImportInfo candidate : SlimeMapImports.status()) {
                if (candidate.map().equals(mapIdentifier)) info = candidate;
            }
            ctx.assertTrue(info != null, "the copied template never entered the import catalog");
            ctx.assertTrue(info.state() == SlimeMapImports.CatalogState.ACTIVE,
                    "a configured map must import ACTIVE, got " + info.state());
            ctx.assertTrue(info.missing().isEmpty(),
                    "the fully configured map imported with configuration gaps: " + info.missing());
            // The byte-proof: the installed container's metadata carries both configuration
            // subtrees exactly as the publication wrote them, deep equality on the raw NBT.
            // 字节证明：安装的容器元数据精确携带发布写出的两棵配置子树，原始 NBT 深层相等。
            try (SlimeTemplateStore.Archive archive = store.open(mapId)) {
                NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                ctx.assertTrue(truthVariables[0].equals(metadata.getCompound("MapVariables")),
                        "the installed template rewrote MapVariables");
                ctx.assertTrue(truthConfiguration[0].equals(metadata.getCompound("MapConfiguration")),
                        "the installed template rewrote MapConfiguration");
            }
            return true;
        }, 30));

        steps.add(new Step("xfer-open-on-receiving-server", ctx -> {
            editor.set(Editor.create(server.getOverworld(), "xfer-receiver"));
            session.set(SlimeMapEdits.open(server, mapIdentifier, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("xfer-editor-document", ctx -> {
            ctx.assertTrue(!session.get().failed(), "the receiving editor failed to open: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            ServerWorld world = session.get().world();
            NativeSlimeWorld instance = NativeSlimeWorld.find(world);
            ctx.assertTrue(instance != null, "the receiving editing copy is not a runtime copy");
            // The live document of the fresh copy carries both subtrees exactly — this is what the
            // client environment snapshot reads, so it is the operator-visible configuration.
            // 全新副本的活动文档精确携带两棵子树——这正是客户端环境快照读取的内容，即操作者可见的配置。
            ctx.assertTrue(truthVariables[0].equals(instance.configDocument().getCompound("MapVariables")),
                    "the fresh editing copy lost MapVariables leaves");
            ctx.assertTrue(truthConfiguration[0].equals(instance.configDocument().getCompound("MapConfiguration")),
                    "the fresh editing copy lost MapConfiguration leaves");
            NbtCompound draft = SlimeMapEdits.draftConfig(mapIdentifier);
            ctx.assertTrue(truthVariables[0].equals(draft.getCompound("MapVariables")),
                    "the receiving editor's draft lost MapVariables leaves");
            ctx.assertTrue(truthConfiguration[0].equals(draft.getCompound("MapConfiguration")),
                    "the receiving editor's draft lost MapConfiguration leaves");
            assertTransferLeaves(ctx, truthVariables[0], truthConfiguration[0], pos, "receiving editor");
            // The live world component of the fresh copy resolves the carried values — the server
            // side proof the configuration is not just stored but effective. / 全新副本的活动世界
            // 组件解析出随附值——配置不仅被存储而且生效的服务端证明。
            var variables = MapVariablesWorldComponent.KEY.get(world);
            ctx.assertTrue(variables.getSpawnPos().pos.x == 8.5 && variables.getSpawnPos().yaw == 45.0f,
                    "the fresh copy's live component did not adopt the carried spawn");
            var component = dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent.KEY.get(world);
            ctx.assertTrue(component.getSceneryConfig().heightOffset() == 130,
                    "the fresh copy's live component did not adopt the carried scenery");
            ctx.assertTrue(component.getRoomCount() == 2, "the fresh copy's live component lost the rooms");
            assertTransferRuntime(ctx, MapTaskService.configuration(world), pos);
            return true;
        }, 2000));

        steps.add(new Step("xfer-native-copy", ctx -> {
            SlimeTemplateStore store = realStore(server);
            runCopy.set(NativeSlimeWorld.create(server, net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD, mapIdentifier), store.open(mapId)));
            NativeSlimeWorld copy = runCopy.get();
            ctx.assertTrue(truthVariables[0].equals(copy.configDocument().getCompound("MapVariables")),
                    "a fresh native copy lost MapVariables leaves");
            ctx.assertTrue(truthConfiguration[0].equals(copy.configDocument().getCompound("MapConfiguration")),
                    "a fresh native copy lost MapConfiguration leaves");
            ctx.assertTrue(copy.configuration().getSceneryOrDefault().heightOffset() == 130,
                    "a fresh native copy did not boot on the copied environment");
            ctx.assertTrue(copy.configuration().getRoomCount() == 2,
                    "a fresh native copy booted without the copied rooms");
            assertTransferLeaves(ctx, copy.configDocument().getCompound("MapVariables"),
                    copy.configDocument().getCompound("MapConfiguration"), pos, "fresh native copy");
            assertTransferRuntime(ctx, MapTaskService.configuration(copy.world()), pos);
            return true;
        }, 30));

        // A republish on the receiving server, without a single edit: the round trip through the
        // live copy and the capture chain must reproduce exactly the document that arrived.
        // 接收服务器上的一次再发布，不带任何编辑：经活动副本与捕获链的往返必须精确复现到达的文档。
        steps.add(new Step("xfer-republish", ctx -> {
            publishFuture.set(SlimeMapEdits.publish(mapIdentifier, editor.get()));
            return true;
        }, 5));

        steps.add(new Step("xfer-republish-done", ctx -> {
            CompletableFuture<SlimeMapEdits.PublishResult> future = publishFuture.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "the receiving-side republication failed");
            SlimeTemplateStore store = realStore(server);
            try (SlimeTemplateStore.Archive archive = store.open(mapId)) {
                NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                ctx.assertTrue(truthVariables[0].equals(metadata.getCompound("MapVariables")),
                        "a republication on the receiving server eroded MapVariables");
                ctx.assertTrue(truthConfiguration[0].equals(metadata.getCompound("MapConfiguration")),
                        "a republication on the receiving server eroded MapConfiguration");
            }
            assertTransferLeaves(ctx, SlimeMapEdits.publishedConfig(mapIdentifier).getCompound("MapVariables"),
                    SlimeMapEdits.publishedConfig(mapIdentifier).getCompound("MapConfiguration"), pos, "republication");
            return true;
        }, 2000));

        steps.add(new Step("xfer-cleanup", ctx -> {
            try {
                if (runCopy.get() != null) runCopy.get().close();
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("transfer native copy close failed: " + failure);
            }
            SlimeMapEdits.close(editor.get());
            java.nio.file.Files.deleteIfExists(importingFile);
            java.nio.file.Files.deleteIfExists(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout.failedMarker(importingFile));
            return true;
        }, 30));
        // Only Wathe's vote survives a restart; the import scan rebuilds the map registry later.
        // 重启时只留下 Wathe 的投票结果；导入扫描随后才会重建地图注册表。
        MapVotingComponent voting = MapVotingComponent.KEY.get(server.getScoreboard());
        Identifier previousSelection = voting.getLastSelectedDimension();
        steps.add(new Step("xfer-restart-after-vote", ctx -> {
            SlimeMaps.stop(server);
            SlimeMaps.clear(server);
            MapRegistry.getInstance().clear();
            voting.setLastSelectedDimensionDirect(mapIdentifier);
            SlimeMaps.resume(server);
            return true;
        }, 30));
        steps.add(new Step("xfer-countdown-without-revote", ctx -> {
            if (MapRegistry.getInstance().getMap(mapIdentifier) == null || SlimeMaps.voteBlock(server, mapIdentifier) != null) {
                return false;
            }
            try {
                assertCountdownResumes(ctx, server.getOverworld(), pos);
            } finally {
                voting.setLastSelectedDimensionDirect(previousSelection);
            }
            return true;
        }, 2000));
        poll(context, steps, 0, 0);
    }

    private static void assertCountdownResumes(TestContext context, ServerWorld lobby, BlockPos pos) {
        MapVariablesWorldComponent areas = MapVariablesWorldComponent.KEY.get(lobby);
        AutoStartComponent clock = AutoStartComponent.KEY.get(lobby);
        var previousArea = areas.getReadyArea();
        int previousStart = clock.startTime;
        List<Editor> players = new ArrayList<>();
        try {
            areas.setReadyArea(new net.minecraft.util.math.Box(pos).expand(1));
            int minimum = GameWorldComponent.KEY.get(lobby).getGameMode().minPlayerCount;
            for (int i = 0; i < minimum; i++) {
                Editor player = Editor.create(lobby, "Ready" + i);
                player.setPosition(pos.toCenterPos());
                lobby.onPlayerConnected(player);
                players.add(player);
            }
            clock.setStartTime(30 * 20);
            clock.tick();
            context.assertTrue(clock.time == clock.startTime - 1, "the recovered map still needs a vote to start the countdown");
        } finally {
            for (Editor player : players) {
                lobby.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            clock.setStartTime(previousStart);
            areas.setReadyArea(previousArea);
        }
    }

    /**
     * Every concrete leaf the transfer must preserve, asserted against any document in the chain:
     * spawns and the play area with the unknown private key in {@code MapVariables}, native and
     * module task switches, custom rewards, task pacing, the environment with the wind/snow
     * profile, the scenery loop with its clip order, boxes, center, speed, derived period and
     * reverse flag, the rooms with capacities and spawn points, and the unknown private fields
     * at every level. / 迁移必须保留的每一片具体叶子，对链路中任意文档断言：出生点与游玩区含
     * {@code MapVariables} 未知私有键、原生与模块任务开关、自定义奖励、任务节奏、含风雪形态的环境、
     * 外景循环的片段顺序/框选/中心/速度/推算周期/反向、房间含容量与落点，以及各层级的未知私有字段。
     */
    private static void assertTransferLeaves(TestContext ctx, NbtCompound variables, NbtCompound configuration,
            BlockPos pos, String where) {
        double ax = pos.getX(), ay = pos.getY(), az = pos.getZ();
        // MapVariables: spawns, play area and the unknown private key. / MapVariables：出生点、游玩区与未知私有键。
        ctx.assertTrue(variables.getDouble("spawnPosX") == 8.5 && variables.getDouble("spawnPosY") == 4.0
                        && variables.getDouble("spawnPosZ") == 8.5 && variables.getDouble("spawnPosYaw") == 45.0,
                where + ": the spawn position did not survive");
        ctx.assertTrue(variables.getDouble("spectatorSpawnPosX") == 9.5 && variables.getDouble("spectatorSpawnPosPitch") == 10.0,
                where + ": the spectator spawn did not survive");
        ctx.assertTrue(variables.getDouble("playAreaMinX") == Math.min(-512, ax - 10) && variables.getDouble("playAreaMaxX") == Math.max(512, ax + 64)
                        && variables.getDouble("playAreaMaxY") == 320.0,
                where + ": the play area did not survive");
        ctx.assertTrue("preserve-me-cross-server".equals(variables.getString("PrivateAuthorField")),
                where + ": the unknown private MapVariables key was erased");

        NbtCompound root = new NbtCompound();
        root.put("MapVariables", variables.copy());
        root.put("MapConfiguration", configuration.copy());

        ctx.assertTrue(MapSelectionSettings.choice(root, MapSelectionSettings.Kind.ROLE, Identifier.of("noellesroles", "time_keeper")) == MapSelectionSettings.Choice.DISABLED
                        && MapSelectionSettings.choice(root, MapSelectionSettings.Kind.ROLE, Identifier.of("wathe", "veteran")) == MapSelectionSettings.Choice.ENABLED
                        && MapSelectionSettings.choice(root, MapSelectionSettings.Kind.TRAIT, Identifier.of("sparkdlc", "introverted")) == MapSelectionSettings.Choice.DISABLED,
                where + ": per-map role and trait overrides did not survive");

        // Environment: native leaves and the wind/snow profile. / 环境：原生叶子与风雪形态。
        ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(root,
                        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SCENERY_HEIGHT) == 130.0,
                where + ": the scenery height did not survive");
        ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(root,
                        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.FOG_END_MOVING) == 90.0,
                where + ": the moving fog end did not survive");
        ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(root,
                        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.FOG_NIGHT_COLOR) == 0x336699,
                where + ": the fog night color did not survive");
        ctx.assertTrue(!dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getFlag(root,
                        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.FlagField.CAMERA_SHAKE),
                where + ": the camera shake switch did not survive");
        ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getSound(root,
                        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.SoundField.OUTSIDE)
                        .equals("minecraft:ambient.underwater.enter"),
                where + ": the outside ambience did not survive");
        ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.motion(root)
                        == dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Motion.TRAIN,
                where + ": the motion mode did not survive");
        ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.snow(root)
                        == dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.Snow.ON,
                where + ": the snow switch did not survive");
        ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(root,
                        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.WIND_X) == 3.5
                        && dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(root,
                        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.WIND_Y) == -1.25
                        && dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(root,
                        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.WIND_Z) == 0.5
                        && dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.getNumber(root,
                        dev.caecorthus.sparkdlc.mapedit.MapEditEnvironment.NumberField.SNOW_DENSITY) == 1.75,
                where + ": the wind vector or snow density did not survive");
        ctx.assertTrue(configuration.getCompound("sparkdlc_environment").getBoolean("PrivateEnvField"),
                where + ": the unknown private environment key was erased");

        // Scenery loop: order, sources, center, speed, period, reverse. / 外景循环：顺序、框选、中心、速度、周期、反向。
        var scene = dev.caecorthus.sparkdlc.mapedit.MapSceneryConfig.read(root);
        ctx.assertTrue(scene.enabled(), where + ": the scenery loop lost its enabled flag");
        ctx.assertTrue(scene.reverse(), where + ": the scenery loop lost its reverse flag");
        ctx.assertTrue(scene.speed() == 12.5 && scene.gap() == 4.0 && scene.offset() == 3.0,
                where + ": the scenery loop lost its speed, gap or offset");
        ctx.assertTrue(scene.center() != null && scene.center().x() == 100.0 && scene.center().y() == 64.0
                        && scene.center().z() == 200.0 && scene.center().yaw() == 90.0f,
                where + ": the scenery loop lost its display center");
        ctx.assertTrue(scene.clips().size() == 2, where + ": the scenery loop lost a clip");
        if (scene.clips().size() == 2) {
            var first = scene.clips().get(0);
            var second = scene.clips().get(1);
            ctx.assertTrue("platform".equals(first.name()) && "mountain".equals(second.name()),
                    where + ": the scenery loop reordered its clips");
            ctx.assertTrue(first.source() != null && first.source().minX == ax && first.source().maxX == ax + 5
                            && first.source().maxY == ay + 3 && first.source().maxZ == az + 2,
                    where + ": the first clip's source box did not survive");
            ctx.assertTrue(second.source() != null && second.source().minX == ax + 20
                            && second.source().maxX == ax + 27,
                    where + ": the second clip's source box did not survive");
            ctx.assertTrue(scene.period() == first.length() + second.length() + 2 * scene.gap(),
                    where + ": the scenery loop's period no longer derives from its clips");
        }
        NbtCompound storedLoop = configuration.getCompound("sparkdlc_environment").getCompound("scenery_loop");
        ctx.assertTrue(storedLoop.getInt("PrivateLoopField") == 424242,
                where + ": the unknown private loop key was erased");
        ctx.assertTrue(storedLoop.getList("clips", net.minecraft.nbt.NbtElement.COMPOUND_TYPE).size() == 2
                        && "clip-private-data".equals(storedLoop.getList("clips", net.minecraft.nbt.NbtElement.COMPOUND_TYPE)
                        .getCompound(0).getString("PrivateClipField")),
                where + ": the unknown private clip key was erased");

        // Rooms: count, names, capacities, spawn points. / 房间：数量、名字、容量、落点。
        var rooms = dev.caecorthus.sparkdlc.mapedit.MapEditConfig.rooms(root);
        ctx.assertTrue(rooms.size() == 2, where + ": the room list did not survive");
        if (rooms.size() == 2) {
            var first = rooms.get(0);
            var second = rooms.get(1);
            ctx.assertTrue("观景车厢".equals(first.name()) && first.maxPlayers() == 2 && first.spawnPoints().size() == 2,
                    where + ": the first room lost its name, capacity or a spawn point");
            ctx.assertTrue("动力舱".equals(second.name()) && second.maxPlayers() == 1 && second.spawnPoints().size() == 1,
                    where + ": the second room lost its name, capacity or spawn point");
            ctx.assertTrue(first.spawnPoints().get(0).x() == ax + 2.5 && first.spawnPoints().get(0).yaw() == 15.0f
                            && first.spawnPoints().get(1).pitch() == 5.0f
                            && second.spawnPoints().get(0).z() == az + 6.5,
                    where + ": a room spawn point did not survive");
        }

        // Tasks: native and module switches, pacing, custom rewards, private fields.
        // 任务：原生与模块开关、节奏、自定义奖励、私有字段。
        assertTransferTasks(ctx, root, configuration, where);
    }

    /** Task and reward leaves, shared by the document and the live-service assertions. / 任务与奖励叶子，文档与活动服务断言共用。 */
    private static void assertTransferTasks(TestContext ctx, NbtCompound root, NbtCompound configuration, String where) {
        ctx.assertTrue(!MapTaskConfiguration.taskEnabled(root, MapTaskConfiguration.TaskType.SLEEP),
                where + ": the disabled native sleep task became enabled");
        ctx.assertTrue(MapTaskConfiguration.taskEnabled(root, MapTaskConfiguration.TaskType.TRANSPORT),
                where + ": the transport task did not survive");
        ctx.assertTrue(MapTaskConfiguration.taskEnabled(root, MapTaskConfiguration.TaskType.PRAY),
                where + ": the pray task did not survive");
        ctx.assertTrue(MapTaskConfiguration.enabled(root, MapTaskConfiguration.Feature.MINIGAMES)
                        && !MapTaskConfiguration.minigameEnabled(root, "math"),
                where + ": the minigame switches did not survive");
        ctx.assertTrue(MapTaskConfiguration.number(root, MapTaskConfiguration.NumberField.REFRESH_SECONDS) == 90
                        && MapTaskConfiguration.number(root, MapTaskConfiguration.NumberField.COOLDOWN_SECONDS) == 45
                        && MapTaskConfiguration.number(root, MapTaskConfiguration.NumberField.TOKEN_REWARD) == 5,
                where + ": the task pacing numbers did not survive");
        var transport = MapTaskConfiguration.reward(root, MapTaskConfiguration.TaskType.TRANSPORT);
        ctx.assertTrue(transport.mode() == MapTaskConfiguration.RewardMode.CUSTOM
                        && transport.coins() == 120 && transport.tokens() == 7 && transport.sanityPercent() == 30,
                where + ": the custom transport reward did not survive");
        var outside = MapTaskConfiguration.reward(root, MapTaskConfiguration.TaskType.OUTSIDE);
        ctx.assertTrue(outside.mode() == MapTaskConfiguration.RewardMode.CUSTOM
                        && outside.coins() == 55 && outside.tokens() == 3 && outside.sanityPercent() == 15,
                where + ": the custom outside reward did not survive");
        var math = MapTaskConfiguration.reward(root, MapTaskConfiguration.TaskType.MATH);
        ctx.assertTrue(math.mode() == MapTaskConfiguration.RewardMode.CUSTOM
                        && math.coins() == 40 && math.tokens() == 9 && math.sanityPercent() == 5,
                where + ": the custom minigame reward did not survive");
        ctx.assertTrue("preserved-task-settings-cross-server".equals(
                        configuration.getCompound(MapTaskConfiguration.KEY).getString("PrivateTaskField")),
                where + ": the unknown private task key was erased");
        ctx.assertTrue("unknown-config-payload".equals(configuration.getString("PrivateConfigField")),
                where + ": the unknown private MapConfiguration key was erased");
    }

    /** The runtime read-back of the task service on one world copy. / 任务服务在某个世界副本上的运行时读回。 */
    private static void assertTransferRuntime(TestContext ctx, NbtCompound runtimeConfig, BlockPos pos) {
        ctx.assertTrue(MapTaskConfiguration.taskEnabled(runtimeConfig, MapTaskConfiguration.TaskType.TRANSPORT),
                "the running copy did not activate the transport task");
        ctx.assertTrue(!MapTaskConfiguration.taskEnabled(runtimeConfig, MapTaskConfiguration.TaskType.SLEEP),
                "the running copy re-enabled the disabled native sleep task");
        var transport = MapTaskConfiguration.reward(runtimeConfig, MapTaskConfiguration.TaskType.TRANSPORT);
        ctx.assertTrue(transport.mode() == MapTaskConfiguration.RewardMode.CUSTOM
                        && transport.coins() == 120 && transport.tokens() == 7 && transport.sanityPercent() == 30,
                "the running copy lost the custom transport reward");
    }

    private static void assertTaskSettings(TestContext context, NbtCompound config) {
        context.assertTrue(MapTaskConfiguration.enabled(config, MapTaskConfiguration.Feature.TRANSPORT), "transport setting was lost through the real snapshot chain");
        context.assertTrue(!MapTaskConfiguration.enabled(config, MapTaskConfiguration.Feature.MINIGAMES), "explicitly disabled minigames became enabled");
        context.assertTrue(!MapTaskConfiguration.minigameEnabled(config, "math"), "explicitly disabled math became the absent default");
        context.assertTrue(MapTaskConfiguration.number(config, MapTaskConfiguration.NumberField.REFRESH_SECONDS) == 90, "task pacing was lost through publication or reopen");
        context.assertTrue("preserved-task-settings".equals(config.getCompound("MapConfiguration").getCompound(MapTaskConfiguration.KEY).getString("PrivateTaskField")), "private task metadata was lost");
    }
    /** The fixture template of the environment suite: identical capture pipeline, plus a real environment
     * document — baseline scenery and the module's custom subtree — inside {@code MapConfiguration}. */
    private static void writeEnvironmentTemplate(ServerWorld source, SlimeTemplateStore store, String mapId,
            net.minecraft.world.chunk.WorldChunk chunk) throws Exception {
        NbtCompound chunkTag = ChunkSerializer.serialize(source, chunk);
        NbtCompound properties = source.getServer().getSaveProperties().cloneWorldNbt(source.getRegistryManager(), null);
        properties.put("GameRules", source.getGameRules().toNbt());
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", properties);
        NbtCompound variables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(source).writeToNbt(variables, source.getRegistryManager());
        metadata.put("MapVariables", variables);
        metadata.put("DimensionOptions", dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceWorldIO.encodeDimensionOptions(source.getRegistryManager(),
                new net.minecraft.world.dimension.DimensionOptions(source.getDimensionEntry(), source.getChunkManager().getChunkGenerator())));
        NbtCompound configuration = new NbtCompound();
        NbtCompound scenery = new NbtCompound();
        scenery.putInt("height_offset", 120);
        configuration.put("scenery", scenery);
        NbtCompound fog = new NbtCompound();
        fog.putString("night_color", "E406060B");
        configuration.put("fog", fog);
        NbtCompound custom = new NbtCompound();
        custom.putString("motion", "static");
        custom.putDouble("wind_x", 3.0);
        configuration.put("sparkdlc_environment", custom);
        metadata.put("MapConfiguration", configuration);
        try (SlimeTemplateStore.Writer writer = store.begin(mapId)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put(SlimeChunkIo.entry("region", chunk.getPos()), SlimeNbt.encode(chunkTag));
            writer.publish();
        }
    }

    /** Full subsystem restart between stages: final drafts flush, every world pin releases, and the next fixture starts from a clean memory and a rewritable template file. */
    private static Step resetStep(MinecraftServer server, String name) {
        return new Step(name, ctx -> {
            SlimeMapEdits.onStop(server);
            SlimeMapEdits.clear(server);
            SlimeMapEdits.start(server, realStore(server));
            return true;
        }, 30);
    }
    @SuppressWarnings("unchecked")
    private static Map<String, java.util.Optional<byte[]>> statisticsMutations(SlimeMapEdits.Session session) throws ReflectiveOperationException {
        var stateField = SlimeMapEdits.Session.class.getDeclaredField("state");
        stateField.setAccessible(true);
        Object state = stateField.get(session);
        var mutations = state.getClass().getDeclaredField("mutations");
        mutations.setAccessible(true);
        return (Map<String, java.util.Optional<byte[]>>) mutations.get(state);
    }

    private static List<Step> roundtripSteps(TestContext context) {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        net.minecraft.util.Identifier mapIdentifier = source.getRegistryKey().getValue();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos goldPos = context.getAbsolutePos(new BlockPos(3, 2, 1));
        BlockPos diamondPos = context.getAbsolutePos(new BlockPos(5, 2, 1));
        BlockPos lapisPos = context.getAbsolutePos(new BlockPos(7, 2, 1));
        BlockPos redstonePos = context.getAbsolutePos(new BlockPos(9, 2, 1));
        UUID cowUuid = UUID.randomUUID();

        AtomicReference<Editor> first = new AtomicReference<>();
        AtomicReference<Editor> second = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> sessionA = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> sessionB = new AtomicReference<>();
        AtomicReference<ServerWorld> editWorld = new AtomicReference<>();
        AtomicReference<NativeSlimeWorld> matchCopy = new AtomicReference<>();
        AtomicReference<CompletableFuture<SlimeMapEdits.PublishResult>> publishFuture = new AtomicReference<>();
        AtomicReference<String> firstRevision = new AtomicReference<>();
        AtomicReference<byte[]> dataProbe = new AtomicReference<>(new byte[]{41, 42, 43});

        List<Step> steps = new ArrayList<>();

        // 1. Fixture: a chest with emeralds in the source world, captured into the real template store.
        // A short idle cache keeps the cold-reload assertions inside the tick budget.
        // 短空闲缓存让冷加载断言留在刻预算内。
        steps.add(new Step("fixture-template", ctx -> {
            System.setProperty("sparkdlc.editorIdleTicks", "10");
            removeStoredMap(server, mapId);
            source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
            ((ChestBlockEntity) source.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.EMERALD, 3));
            writeInitialTemplate(source, realStore(server), mapId, source.getChunk(chestPos.getX() >> 4, chestPos.getZ() >> 4));
            return true;
        }, 20));

        // 2. Two editors open the same map: the sessions must share one physical copy.
        steps.add(new Step("open-editors", ctx -> {
            first.set(Editor.create(source, "editor-one"));
            second.set(Editor.create(source, "editor-two"));
            sessionA.set(SlimeMapEdits.open(source, first.get()));
            sessionB.set(SlimeMapEdits.open(source, second.get()));
            ctx.assertTrue(SlimeMapEdits.current(first.get()) == sessionA.get(), "first editor session not registered");
            ctx.assertTrue(SlimeMapEdits.current(second.get()) == sessionB.get(), "second editor session not registered");
            return true;
        }, 20));

        steps.add(new Step("session-ready", ctx -> {
            SlimeMapEdits.Session a = sessionA.get();
            SlimeMapEdits.Session b = sessionB.get();
            ctx.assertTrue(!a.failed(), "editing session failed to load: " + a.failure());
            if (!a.ready() || !b.ready()) return false;
            ctx.assertTrue(a.world() != null && a.world() == b.world(),
                    "two editors of one map did not share one physical editing copy");
            editWorld.set(a.world());
            NativeSlimeWorld instance = NativeSlimeWorld.find(a.world());
            ctx.assertTrue(instance != null && instance.editor(), "the editing copy is not marked as an editor copy");
            ctx.assertTrue(a.world().getBlockState(chestPos).isOf(Blocks.CHEST),
                    "the editing copy did not load the published baseline");
            return true;
        }, 1500));


        // 3. Shared edits: blocks, a block entity, one entity, instance data and CAS configuration.
        steps.add(new Step("shared-edits", ctx -> {
            ServerWorld world = editWorld.get();
            world.getChunk(goldPos);
            world.setBlockState(goldPos, Blocks.GOLD_BLOCK.getDefaultState());
            ChestBlockEntity chest = (ChestBlockEntity) world.getBlockEntity(chestPos);
            ctx.assertTrue(chest != null, "baseline chest block entity missing in the editing copy");
            chest.setStack(1, new ItemStack(Items.DIAMOND, 5));
            CowEntity cow = new CowEntity(net.minecraft.entity.EntityType.COW, world);
            cow.setUuid(cowUuid);
            cow.setNoGravity(true);
            cow.setAiDisabled(true);
            cow.setPersistent();
            cow.setPosition(goldPos.getX() + 0.5, goldPos.getY() + 1, goldPos.getZ() + 0.5);
            world.spawnEntity(cow);
            NativeSlimeWorld instance = NativeSlimeWorld.find(world);
            instance.savedData().write("editprobe.dat", dataProbe.get());
            var art = world.getMapState(new MapIdComponent(9014));
            ctx.assertTrue(art != null && art.colors[0] == 7, "the editor did not load the original map art");
            art.setColor(0, 0, (byte) 53);

            NbtCompound config = SlimeMapEdits.draftConfig(mapIdentifier);
            long revision = SlimeMapEdits.configRevision(mapIdentifier);
            ctx.assertTrue(!SlimeMapEdits.writeConfig(mapIdentifier, config, revision + 1),
                    "a stale CAS revision must never write");
            NbtCompound variables = config.getCompound("MapVariables");
            variables.putDouble("spawnPosX", chestPos.getX() + 0.5);
            variables.putDouble("spawnPosY", chestPos.getY() + 2.0);
            variables.putDouble("spawnPosZ", chestPos.getZ() + 0.5);
            ctx.assertTrue(SlimeMapEdits.writeConfig(mapIdentifier, config, revision),
                    "the valid CAS write was rejected");
            ctx.assertTrue(SlimeMapEdits.configRevision(mapIdentifier) == revision + 1,
                    "CAS write did not bump the revision");
            return true;
        }, 20));

        // 4. Pin a match copy on the pre-edit template: publication must never disturb it.
        steps.add(new Step("pin-match-copy-create", ctx -> {
            SlimeTemplateStore store = realStore(server);
            SlimeTemplateStore.Archive archive = store.open(mapId);
            matchCopy.set(NativeSlimeWorld.create(server, source.getRegistryKey(), archive));
            ctx.assertTrue(matchCopy.get().world().getBlockState(chestPos).isOf(Blocks.CHEST),
                    "the match copy did not load the baseline");
            ctx.assertTrue(!matchCopy.get().world().getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "the match copy already shows unpublished edits");
            return true;
        }, 20));

        // 5. First publication: atomic, and the pinned match copy keeps its baseline.
        steps.add(new Step("publish-first", ctx -> {
            publishFuture.set(SlimeMapEdits.publish(mapIdentifier, first.get()));
            return true;
        }, 5));

        steps.add(new Step("publish-first-done", ctx -> {
            CompletableFuture<SlimeMapEdits.PublishResult> future = publishFuture.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "first publication failed");
            firstRevision.set(future.join().revision());
            try (var published = realStore(server).open(mapId)) {
                var metadata = SlimeNbt.decode(published.read("metadata.nbt"));
                MapBundleAssets.validate(published, metadata);
                var row = metadata.getList("SharedAssets", 10).getCompound(0);
                ctx.assertTrue("original-map-art".equals(row.getString("source")), "publication dropped map provenance");
                var saved = net.minecraft.nbt.NbtIo.readCompressed(new java.io.ByteArrayInputStream(published.read(MAP_ART)),
                        net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
                ctx.assertTrue(saved.getCompound("data").getByteArray("colors")[0] == 53, "published map art lost the edit");
            }
            ServerWorld match = matchCopy.get().world();
            ctx.assertTrue(match.getMapState(new MapIdComponent(9014)).colors[0] == 7, "map art changed in the pinned match");
            ctx.assertTrue(!match.getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "publication rewrote the pinned match baseline");
            ChestBlockEntity chest = (ChestBlockEntity) match.getBlockEntity(chestPos);
            ctx.assertTrue(chest != null && chest.getStack(0).getCount() == 3 && chest.getStack(1).isEmpty(),
                    "the pinned match baseline lost or gained block-entity content");
            ctx.assertTrue(editWorld.get().getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "the editing copy lost its own block after publishing");
                    var instance = NativeSlimeWorld.find(editWorld.get());
                    var asset = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeWorldData.forFile(
                            instance.directory().resolve("data/editor_pin_probe.dat"));
                    ctx.assertTrue(asset != null && asset.storage().read(asset.name())[0] == 42,
                            "open editor lost its original archive after publishing");
            return true;
        }, 1500));

        // 6. Edits after the first publication, then a second publication. The second merge must
        //    not roll the first publication back (baseline rebase regression).
        steps.add(new Step("edits-after-first-publish", ctx -> {
            ServerWorld world = editWorld.get();
            world.getChunk(diamondPos);
            world.setBlockState(diamondPos, Blocks.DIAMOND_BLOCK.getDefaultState());
            NbtCompound config = SlimeMapEdits.draftConfig(mapIdentifier);
            long revision = SlimeMapEdits.configRevision(mapIdentifier);
            NbtCompound variables = config.getCompound("MapVariables");
            variables.putDouble("spectatorSpawnPosX", chestPos.getX() + 1.5);
            variables.putDouble("spectatorSpawnPosY", chestPos.getY() + 2.0);
            variables.putDouble("spectatorSpawnPosZ", chestPos.getZ() + 1.5);
            ctx.assertTrue(SlimeMapEdits.writeConfig(mapIdentifier, config, revision),
                    "post-publish CAS write was rejected");
            publishFuture.set(SlimeMapEdits.publish(mapIdentifier, second.get()));
            return true;
        }, 20));

        steps.add(new Step("publish-second-done", ctx -> {
            CompletableFuture<SlimeMapEdits.PublishResult> future = publishFuture.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "second publication failed");
            ctx.assertTrue(!future.join().revision().equals(firstRevision.get()),
                    "second publication did not produce a new revision");
            return true;
        }, 1500));

        // 7. Close both editors: the copy is recycled and the draft persisted.
        steps.add(new Step("close-editors", ctx -> {
            SlimeMapEdits.close(first.get());
            SlimeMapEdits.close(second.get());
            ctx.assertTrue(SlimeMapEdits.current(first.get()) == null, "first membership survived close");
            return true;
        }, 10));

        steps.add(new Step("copy-recycled", ctx -> {
            NativeSlimeWorld instance = NativeSlimeWorld.find(editWorld.get());
            return instance == null;
        }, 1500));

        // 8. Reopen: draft + both publications must be visible. Gold (first publish) still present
        //    proves the rebase never rolled content back; diamond (second publish) proves the chain.
        steps.add(new Step("reopen-after-close", ctx -> {
            sessionA.set(SlimeMapEdits.open(source, first.get()));
            return true;
        }, 20));

        steps.add(new Step("reopened-content", ctx -> {
            SlimeMapEdits.Session session = sessionA.get();
            ctx.assertTrue(!session.failed(), "reopen failed: " + session.failure());
            if (!session.ready() || session.world() == null) return false;
            ServerWorld world = session.world();
            editWorld.set(world);
            ctx.assertTrue(world.getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "the first publication was rolled back (rebase regression)");
            ctx.assertTrue(world.getBlockState(diamondPos).isOf(Blocks.DIAMOND_BLOCK),
                    "the second publication did not survive the reopen");
            ChestBlockEntity chest = (ChestBlockEntity) world.getBlockEntity(chestPos);
            ctx.assertTrue(chest != null && chest.getStack(1).getCount() == 5,
                    "edited chest content did not round trip through publish");
            NativeSlimeWorld instance = NativeSlimeWorld.find(world);
            ctx.assertTrue(java.util.Arrays.equals(instance.savedData().read("editprobe.dat"), dataProbe.get()),
                    "instance data edit did not round trip through publish");
            NbtCompound config = SlimeMapEdits.draftConfig(mapIdentifier);
            ctx.assertTrue(config.getCompound("MapVariables").getDouble("spawnPosX") == chestPos.getX() + 0.5,
                    "CAS configuration did not round trip through publish");
            ctx.assertTrue(config.getCompound("MapVariables").getDouble("spectatorSpawnPosX") == chestPos.getX() + 1.5,
                    "post-publish configuration edit did not round trip");
            world.getChunk(goldPos);
            return findEntity(world, cowUuid) != null;
        }, 1500));

        steps.add(new Step("reopened-entity", ctx -> {
            Entity cow = findEntity(editWorld.get(), cowUuid);
            ctx.assertTrue(cow instanceof CowEntity, "the edited entity did not round trip through publish");
            return true;
        }, 20));

        // 9. One unpublished edit, then a simulated shutdown: onStop must flush, fold and persist.
        steps.add(new Step("unpublished-edit-before-stop", ctx -> {
            ServerWorld world = editWorld.get();
            world.getChunk(lapisPos);
            world.setBlockState(lapisPos, Blocks.LAPIS_BLOCK.getDefaultState());
            NbtCompound config = SlimeMapEdits.draftConfig(mapIdentifier);
            long revision = SlimeMapEdits.configRevision(mapIdentifier);
            config.getCompound("MapVariables").putDouble("spawnPosY", chestPos.getY() + 3.0);
            ctx.assertTrue(SlimeMapEdits.writeConfig(mapIdentifier, config, revision),
                    "pre-stop CAS write was rejected");
            return true;
        }, 20));

        steps.add(new Step("simulate-shutdown", ctx -> {
            SlimeMapEdits.close(first.get());
            SlimeMapEdits.onStop(server);
            SlimeMapEdits.clear(server);
            // Simulate the next boot against the same template root.
            SlimeMapEdits.start(server, realStore(server));
            return true;
        }, 30));

        steps.add(new Step("reopen-after-shutdown", ctx -> {
            sessionA.set(SlimeMapEdits.open(source, first.get()));
            return true;
        }, 20));

        steps.add(new Step("shutdown-recovered", ctx -> {
            SlimeMapEdits.Session session = sessionA.get();
            ctx.assertTrue(!session.failed(), "post-shutdown reopen failed: " + session.failure());
            if (!session.ready() || session.world() == null) return false;
            ctx.assertTrue(SlimeMapEdits.workspace(mapIdentifier, first.get().getUuid()).getBoolean("recovery"),
                    "shutdown recovery was not offered separately");
            ctx.assertTrue(!session.world().getBlockState(lapisPos).isOf(Blocks.LAPIS_BLOCK),
                    "unconfirmed recovery was silently applied");
            SlimeMapEdits.resolveRecovery(mapIdentifier, true);
            ServerWorld world = session.world();
            editWorld.set(world);
            ctx.assertTrue(world.getBlockState(lapisPos).isOf(Blocks.LAPIS_BLOCK),
                    "the shutdown lost the unpublished draft edit");
            ctx.assertTrue(world.getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK)
                            && world.getBlockState(diamondPos).isOf(Blocks.DIAMOND_BLOCK),
                    "published content regressed after the shutdown recovery");
            NbtCompound config = SlimeMapEdits.draftConfig(mapIdentifier);
            ctx.assertTrue(config.getCompound("MapVariables").getDouble("spawnPosY") == chestPos.getY() + 3.0,
                    "the shutdown lost the unpublished configuration edit");
            return true;
        }, 1500));

        // 10. Shutdown mid-publication: the edit is published and onStop runs in the same server
        //     task — no tick ever settles the publication. The shutdown path itself must drain the
        //     IO queue, settle the rebase and still persist a recoverable draft.
        steps.add(new Step("shutdown-mid-publication", ctx -> {
            ServerWorld world = editWorld.get();
            ctx.assertTrue(world == sessionA.get().world(),
                    "the fixture edits a disposed copy instead of the live editing session");
            world.getChunk(redstonePos);
            world.setBlockState(redstonePos, Blocks.REDSTONE_BLOCK.getDefaultState());
            publishFuture.set(SlimeMapEdits.publish(mapIdentifier, first.get()));
            SlimeMapEdits.onStop(server);
            SlimeMapEdits.clear(server);
            SlimeMapEdits.start(server, realStore(server));
            return true;
        }, 30));

        steps.add(new Step("reopen-after-mid-publish-stop", ctx -> {
            sessionA.set(SlimeMapEdits.open(source, first.get()));
            return true;
        }, 20));

        steps.add(new Step("mid-publish-shutdown-recovered", ctx -> {
            SlimeMapEdits.Session session = sessionA.get();
            ctx.assertTrue(!session.failed(),
                    "reopen after a mid-publication shutdown failed — the draft pin went stale: " + session.failure());
            if (!session.ready() || session.world() == null) return false;
            ServerWorld world = session.world();
            editWorld.set(world);
            ctx.assertTrue(world.getBlockState(redstonePos).isOf(Blocks.REDSTONE_BLOCK),
                    "the mid-publication shutdown lost the published edit");
            ctx.assertTrue(world.getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK)
                            && world.getBlockState(diamondPos).isOf(Blocks.DIAMOND_BLOCK),
                    "earlier publications regressed after the mid-publication shutdown");
            return true;
        }, 1500));

        // 11. Cleanup: close the match copy and the edit session; the stage reset disposes the rest.
        steps.add(new Step("cleanup", ctx -> {
            try {
                matchCopy.get().close();
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("match copy close failed: " + failure);
            }
            SlimeMapEdits.close(first.get());
            return true;
        }, 30));

        return steps;
    }

    private static void deleteRecursively(Path path) throws java.io.IOException {
        if (!java.nio.file.Files.exists(path)) return;
        try (var stream = java.nio.file.Files.walk(path)) {
            for (Path entry : stream.sorted(java.util.Comparator.reverseOrder()).toList()) {
                java.nio.file.Files.deleteIfExists(entry);
            }
        }
    }

    private static Path recoveryFile(MinecraftServer server, String mapId) {
        Path draft = draftFile(server, mapId);
        return draft.resolveSibling(draft.getFileName().toString().replace(".sdraft", ".srecovery"));
    }

    /** Replicates the store layout: the draft of a flat namespaced id lives beside the template directory. */
    private static Path draftFile(MinecraftServer server, String mapId) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < mapId.length(); i++) {
            char c = mapId.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                escaped.append(c);
            } else {
                escaped.append('=').append(Character.forDigit((c >> 4) & 0xF, 16)).append(Character.forDigit(c & 0xF, 16));
            }
        }
        return realStore(server).templatePath(mapId).resolveSibling("_drafts").resolve(escaped + ".sdraft");
    }
}
