package dev.caecorthus.sparkdlc.round.mapreset;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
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
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkSerializer;
import org.jetbrains.annotations.Nullable;

/**
 * End-to-end regression of collaborative map editing on the real server: two editors share one
 * physical editing copy, block/entity/block-entity/data/config edits publish atomically, a match
 * copy pinned before publication keeps its baseline, drafts survive editor exit and a simulated
 * shutdown, and a second publication never rolls back the first one's content.
 * 真实服务端端到端回归：双人共享同一编辑副本；方块/实体/方块实体/data/配置编辑原子发布；
 * 发布前钉住的比赛副本基线不变；草稿经受退出重开与模拟停服；二次发布不回滚首次内容。
 */
public final class SlimeMapEditGameTest implements FabricGameTest {
    /** Shares the production sequencer with focused, independent regression suites. */
    public static void verifyRealMapMemory(TestContext context) throws Exception {
        String inputDirectory = System.getProperty("sparkdlc.realMapMemoryStore");
        if (inputDirectory == null || inputDirectory.isBlank())
            throw new IllegalArgumentException("Real-map memory audit requires the read-only sparkdlc.realMapMemoryStore template directory");
        java.nio.file.Path input = java.nio.file.Path.of(inputDirectory);
        java.nio.file.Path productionDraft = input.resolve("wathe/_drafts/wathe=3axiaozhen.sdraft");
        MinecraftServer server = context.getWorld().getServer();
        String mapId = "wathe:xiaozhen";
        var logical = net.minecraft.util.Identifier.of(mapId);
        var baseWorld = context.getWorld();
        var access = (dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor) server;
        var sourceKey = net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD, logical);
        var biome = server.getRegistryManager().get(net.minecraft.registry.RegistryKeys.BIOME)
                .getEntry(net.minecraft.world.biome.BiomeKeys.PLAINS).orElseThrow();
        var flat = new net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig(
                java.util.Optional.of(net.minecraft.registry.entry.RegistryEntryList.<net.minecraft.structure.StructureSet>of()),
                biome, List.of());
        flat.getLayers().clear(); flat.updateLayerBlocks();
        var options = new net.minecraft.world.dimension.DimensionOptions(baseWorld.getDimensionEntry(),
                new net.minecraft.world.gen.chunk.FlatChunkGenerator(flat));
        ServerWorld source = new ServerWorld(server, access.sparkdlc$getWorkerExecutor(), access.sparkdlc$getSession(),
                server.getSaveProperties().getMainWorldProperties(), sourceKey, options,
                new net.minecraft.server.WorldGenerationProgressListener() {
                    public void start(net.minecraft.util.math.ChunkPos pos) { }
                    public void setChunkStatus(net.minecraft.util.math.ChunkPos pos, net.minecraft.world.chunk.ChunkStatus status) { }
                    public void start() { } public void stop() { }
                }, false, 0, List.of(), false, null);
        access.sparkdlc$getWorlds().put(sourceKey, source);
        var editor = Editor.create(source, "memory-editor");
        var sharedStore = realStore(server);
        java.nio.file.Files.createDirectories(sharedStore.templatePath(mapId).getParent());
        java.nio.file.Files.copy(input.resolve("wathe/xiaozhen.sparkmap"), sharedStore.templatePath(mapId),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        java.nio.file.Files.createDirectories(draftFile(server, mapId).getParent());
        java.nio.file.Files.copy(productionDraft, draftFile(server, mapId), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        java.nio.file.Files.deleteIfExists(recoveryFile(server, mapId));
        // Use the normal opening pipeline against read-only copies of the actual template and draft.
        System.setProperty("sparkdlc.editorAutosaveTicks", "20");
        System.setProperty("sparkdlc.editorIdleTicks", "10");
        var session = SlimeMapEdits.open(source, editor);
        var sessionState = SlimeMapEdits.Session.class.getDeclaredField("state"); sessionState.setAccessible(true);
        Object state = sessionState.get(session);
        var stateClass = state.getClass();
        java.util.concurrent.atomic.AtomicReference<java.util.concurrent.CompletableFuture<Boolean>> save = new java.util.concurrent.atomic.AtomicReference<>();
        List<Step> steps = new ArrayList<>();
        steps.add(new Step("large-real-map-open", ctx -> {
            ctx.assertTrue(!session.failed(), "real map load failed: " + session.failure());
            if (!session.ready()) return false;
            long heap = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
            SparkDLC.LOGGER.info("Real Xiaozhen memory regression opened with {} MiB heap, max {} MiB", heap >> 20,
                    Runtime.getRuntime().maxMemory() >> 20);
            // Match room3's view-distance=4 near the coordinates in the crash report.
            int cx = -363 >> 4, cz = 169 >> 4;
            for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++)
                session.world().getChunk(x, z);
            var p = new BlockPos(-363, 149, 169);
            session.world().getChunk(p);
            ctx.assertTrue(session.world().setBlockState(p.up(5), Blocks.GOLD_BLOCK.getDefaultState()),
                    "real map edit position did not change");
            ctx.assertTrue(SlimeMapEdits.hasUnsavedChanges(logical), "real block write failed to mark generation");
            return true;
        }, 3000));
        steps.add(new Step("large-real-map-background-recovery", ctx -> {
            var pending = stateClass.getDeclaredField("persisting"); pending.setAccessible(true);
            var future = (java.util.concurrent.CompletableFuture<?>) pending.get(state);
            if (future == null) return false;
            // GameTest fast-forwards ticks; give the real 103 MiB disk roundtrip its bounded wall-clock budget.
            ctx.assertTrue(Boolean.TRUE.equals(future.get(45, java.util.concurrent.TimeUnit.SECONDS)),
                    "real large-map recovery write failed");
            ctx.assertTrue(java.nio.file.Files.isRegularFile(recoveryFile(server, mapId)), "recovery output missing");
            save.set(SlimeMapEdits.save(logical, editor)); return true;
        }, 3000));
        steps.add(new Step("large-real-map-explicit-save", ctx -> {
            if (!save.get().isDone()) {
                // The dedicated large-IO suite observes at 10 ms rather than consuming 3000 fast-forward ticks in a second.
                Thread.sleep(10);
                return false;
            }
            ctx.assertTrue(Boolean.TRUE.equals(save.get().join()), "large shared save failed");
            SparkDLC.LOGGER.info("Real Xiaozhen memory regression saved; used {} MiB",
                    (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20);
            SlimeMapEdits.close(editor); return true;
        }, 3000));
        steps.add(new Step("large-real-map-recycled", ctx -> session.world() == null, 3000));
        poll(context, steps, 0, 0);
    }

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
        try (SlimeTemplateStore.Writer writer = store.begin(mapId)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put(SlimeChunkIo.entry("region", chunk.getPos()), SlimeNbt.encode(chunkTag));
            writer.publish();
        }
    }

    private static SlimeTemplateStore realStore(MinecraftServer server) {
        return new SlimeTemplateStore(server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
    }

    /**
     * The store directory survives across batches and repeated runs in the same run directory, so each fixture
     * must start from a clean slate: no leftover template and no leftover draft pinning a foreign revision.
     */
    private static void removeStoredMap(MinecraftServer server, String mapId) throws java.io.IOException {
        Path storeDir = server.getSavePath(WorldSavePath.ROOT).resolve("sparkdlc/slime-templates");
        int colon = mapId.indexOf(':');
        Path dir = storeDir.resolve(escapeSegmentForTest(mapId.substring(0, colon)));
        String[] segments = mapId.substring(colon + 1).split("/", -1);
        for (int i = 0; i < segments.length - 1; i++) {
            dir = dir.resolve(escapeSegmentForTest(segments[i]));
        }
        java.nio.file.Files.deleteIfExists(dir.resolve(escapeSegmentForTest(segments[segments.length - 1]) + ".sparkmap"));
        java.nio.file.Files.deleteIfExists(draftFile(server, mapId));
        java.nio.file.Files.deleteIfExists(recoveryFile(server, mapId));
    }

    /** Mirrors {@code SlimeTemplateStore.escapeSegment} for the flat test ids used here. */
    private static String escapeSegmentForTest(String segment) {
        StringBuilder out = new StringBuilder(segment.length() + 4);
        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                out.append(c);
            } else {
                out.append('=').append(Character.forDigit((c >> 4) & 0xF, 16)).append(Character.forDigit(c & 0xF, 16));
            }
        }
        return out.toString();
    }

    // ---------------------------------------------------------------------------------------------
    // The full edit/publish/recover round trip
    // ---------------------------------------------------------------------------------------------

    // The slime subsystem keys every editing session by the source dimension id, so every editing
    // copy of a gametest server is the same shared object: concurrent tests would edit — and
    // rewrite the template and draft files of — one another's fixture. The suite therefore runs as
    // a single sequential test with a full subsystem reset between stages; the stage bodies below
    // read exactly like independent tests because each one builds its own step list.
    // slime 子系统按源维度 id 键控每个编辑会话，因此 gametest 服务器的所有编辑副本都是同一个共享对象：
    // 并发测试会互相编辑——并互相重写模板与草稿文件——彼此的 fixture。套件因此以单个顺序测试运行，
    // 阶段之间完全重置子系统；下面的各阶段主体读起来与独立测试一致，因为每个都构建自己的步骤列表。
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_edit_suite", tickLimit = 20000)
    public void editingCopyLifecycleEndToEnd(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        List<Step> steps = new ArrayList<>();
        steps.addAll(roundtripSteps(context));
        steps.add(resetStep(server, "reset-after-roundtrip"));
        steps.addAll(autosaveSteps(context));
        steps.add(resetStep(server, "reset-after-autosave"));
        steps.addAll(ticksSteps(context));
        steps.add(resetStep(server, "reset-after-ticks"));
        steps.addAll(lifecycleSteps(context));
        steps.add(resetStep(server, "reset-after-lifecycle"));
        steps.addAll(rulesSteps(context));
        steps.add(resetStep(server, "reset-after-rules"));
        steps.addAll(capSteps(context));
        poll(context, steps, 0, 0);
    }

    /** Completion observers must see a settled result, not a false idle/empty workspace. / 完成监听者必须看到已落定结果，而非空闲但无结果的工作区。 */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_stats_completion", tickLimit = 6000)
    public void statisticsCompletionPublishesBeforeObservers(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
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
            session.get().world().setBlockState(pos.up(), Blocks.DIAMOND_BLOCK.getDefaultState());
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

    @SuppressWarnings("unchecked")
    private static Map<String, java.util.Optional<byte[]>> statisticsMutations(SlimeMapEdits.Session session) throws ReflectiveOperationException {
        var stateField = SlimeMapEdits.Session.class.getDeclaredField("state");
        stateField.setAccessible(true);
        Object state = stateField.get(session);
        var mutations = state.getClass().getDeclaredField("mutations");
        mutations.setAccessible(true);
        return (Map<String, java.util.Optional<byte[]>>) mutations.get(state);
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
        UUID zombieUuid = UUID.randomUUID();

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

        steps.add(new Step("baseline-refresh-has-no-file-io", ctx -> {
            Path template = realStore(server).templatePath(mapId);
            Path hidden = template.resolveSibling(template.getFileName() + ".cache-proof");
            NbtCompound expected = SlimeMapEdits.publishedConfig(mapIdentifier);
            java.nio.file.Files.move(template, hidden);
            long started = System.nanoTime();
            try {
                for (int i = 0; i < 100; i++) {
                    NbtCompound result = SlimeMapEdits.publishedConfig(mapIdentifier);
                    ctx.assertTrue(expected.equals(result), "cached baseline changed during refresh");
                    result.putString("client-mutation", "must-not-escape");
                }
            } finally {
                java.nio.file.Files.move(hidden, template);
            }
            dev.caecorthus.sparkdlc.SparkDLC.LOGGER.info("Editor baseline refresh: 100 calls in {} us, template file unavailable",
                    (System.nanoTime() - started) / 1000);
            return true;
        }, 20));

        // 3. Shared edits: blocks, a block entity, one entity, instance data and CAS configuration.
        steps.add(new Step("shared-edits", ctx -> {
            ServerWorld world = editWorld.get();
            world.getChunk(goldPos);
            world.setBlockState(goldPos, Blocks.GOLD_BLOCK.getDefaultState());
            ChestBlockEntity chest = (ChestBlockEntity) world.getBlockEntity(chestPos);
            ctx.assertTrue(chest != null, "baseline chest block entity missing in the editing copy");
            chest.setStack(1, new ItemStack(Items.DIAMOND, 5));
            ZombieEntity zombie = new ZombieEntity(world);
            zombie.setUuid(zombieUuid);
            zombie.setNoGravity(true);
            zombie.setAiDisabled(true);
            zombie.setPersistent();
            zombie.setPosition(goldPos.getX() + 0.5, goldPos.getY() + 1, goldPos.getZ() + 0.5);
            world.spawnEntity(zombie);
            NativeSlimeWorld instance = NativeSlimeWorld.find(world);
            instance.savedData().write("editprobe.dat", dataProbe.get());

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
            matchCopy.set(NativeSlimeWorld.create(source, archive));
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
            ServerWorld match = matchCopy.get().world();
            ctx.assertTrue(!match.getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "publication rewrote the pinned match baseline");
            ChestBlockEntity chest = (ChestBlockEntity) match.getBlockEntity(chestPos);
            ctx.assertTrue(chest != null && chest.getStack(0).getCount() == 3 && chest.getStack(1).isEmpty(),
                    "the pinned match baseline lost or gained block-entity content");
            ctx.assertTrue(editWorld.get().getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "the editing copy lost its own block after publishing");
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
            return findEntity(world, zombieUuid) != null;
        }, 1500));

        steps.add(new Step("reopened-entity", ctx -> {
            Entity zombie = findEntity(editWorld.get(), zombieUuid);
            ctx.assertTrue(zombie instanceof ZombieEntity, "the edited entity did not round trip through publish");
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

    // ---------------------------------------------------------------------------------------------
    // Autosave: pure block edits must reach the draft without close, publish or config writes
    // ---------------------------------------------------------------------------------------------

    private static List<Step> autosaveSteps(TestContext context) {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        net.minecraft.util.Identifier mapIdentifier = source.getRegistryKey().getValue();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos ironPos = context.getAbsolutePos(new BlockPos(3, 2, 1));

        AtomicReference<Editor> editor = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();
        AtomicReference<ServerWorld> editWorld = new AtomicReference<>();

        List<Step> steps = new ArrayList<>();

        steps.add(new Step("autosave-fixture-template", ctx -> {
            System.setProperty("sparkdlc.editorAutosaveTicks", "40");
            removeStoredMap(server, mapId);
            source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
            ((ChestBlockEntity) source.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.EMERALD, 1));
            writeInitialTemplate(source, realStore(server), mapId, source.getChunk(chestPos.getX() >> 4, chestPos.getZ() >> 4));
            return true;
        }, 20));

        steps.add(new Step("autosave-open", ctx -> {
            editor.set(Editor.create(source, "autosave-editor"));
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("autosave-ready", ctx -> {
            ctx.assertTrue(!session.get().failed(), "autosave session failed: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            editWorld.set(session.get().world());
            // The fixture wiped any stale draft before opening; anything that exists later is
            // genuinely the product of the periodic autosave.
            ServerWorld world = editWorld.get();
            world.getChunk(ironPos);
            world.setBlockState(ironPos, Blocks.IRON_BLOCK.getDefaultState());
            return true;
        }, 1500));

        // No close, no publish, no writeConfig: only the periodic autosave may persist this edit.
        steps.add(new Step("autosave-draft-written", ctx -> {
            Path draft = recoveryFile(server, mapId);
            ctx.assertTrue(!java.nio.file.Files.exists(draftFile(server, mapId)),
                    "background recovery silently committed the saved draft");
            if (!java.nio.file.Files.isRegularFile(draft)) return false;
            byte[] raw;
            try (var input = new java.util.zip.GZIPInputStream(java.nio.file.Files.newInputStream(draft));
                 var output = new java.io.ByteArrayOutputStream()) {
                input.transferTo(output);
                raw = output.toByteArray();
            }
            byte[] probe = "iron_block".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            boolean found = false;
            for (int i = 0; i + probe.length <= raw.length; i++) {
                boolean match = true;
                for (int j = 0; j < probe.length; j++) {
                    if (raw[i + j] != probe[j]) {
                        match = false;
                        break;
                    }
                }
                if (match) {
                    found = true;
                    break;
                }
            }
            ctx.assertTrue(found, "the autosave draft does not contain the pure block edit");
            ctx.assertTrue(editWorld.get().getBlockState(ironPos).isOf(Blocks.IRON_BLOCK),
                    "autosave damaged the live editing copy");
            return true;
        }, 1500));

        steps.add(new Step("autosave-cleanup", ctx -> {
            SlimeMapEdits.close(editor.get());
            return true;
        }, 10));

        return steps;
    }

    // ---------------------------------------------------------------------------------------------
    // Editing-copy simulation: the shared copy is a live world, not a frozen render of the template
    // ---------------------------------------------------------------------------------------------
    //
    // Regression targets, each observed broken while the copy was never activated (the freeze mixin
    // cancels the whole ServerWorld.tick of every native copy):
    //   * world time never advances, so the Wathe door debounce (lastUpdate == world time) swallows
    //     every toggle after the first — the reported "door sounds but never moves";
    //   * block entities never tick, so the door's auto-close countdown and every container/hopper
    //     logic freeze solid;
    //   * scheduled ticks never fire.
    // The prepared match copy of the round lifecycle must stay frozen the whole time.
    // 回归目标，每一项都在副本从未激活时实际坏过（冻结 mixin 取消每个原生副本的整个 ServerWorld.tick）：
    //   * 世界时间永不前进，Wathe 门的去抖（lastUpdate == 世界时间）会吞掉第一次之后的每次开关——
    //     即用户报告的"门有声音但不动"；
    //   * 方块实体从不走刻，门的自动关闭倒计时与所有容器/漏斗逻辑完全冻结；
    //   * 计划刻从不触发。
    // 比赛生命周期的预热副本则必须全程保持冻结。

    private static List<Step> ticksSteps(TestContext context) {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos doorPos = context.getAbsolutePos(new BlockPos(4, 2, 1));
        BlockPos doorTopPos = doorPos.up();
        BlockPos hopperChestPos = context.getAbsolutePos(new BlockPos(6, 2, 1));
        BlockPos hopperPos = context.getAbsolutePos(new BlockPos(7, 2, 1));

        AtomicReference<Editor> editor = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();
        AtomicReference<ServerWorld> editWorld = new AtomicReference<>();
        AtomicReference<NativeSlimeWorld> matchCopy = new AtomicReference<>();
        AtomicReference<dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity> doorEntity = new AtomicReference<>();
        long[] timeProbe = new long[2];
        long[] dayProbe = new long[2];

        List<Step> steps = new ArrayList<>();

        steps.add(new Step("ticks-fixture-template", ctx -> {
            removeStoredMap(server, mapId);
            source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
            ((ChestBlockEntity) source.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.EMERALD, 1));
            writeInitialTemplate(source, realStore(server), mapId, source.getChunk(chestPos.getX() >> 4, chestPos.getZ() >> 4));
            return true;
        }, 20));

        steps.add(new Step("ticks-open", ctx -> {
            editor.set(Editor.create(source, "ticks-editor"));
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("ticks-ready", ctx -> {
            ctx.assertTrue(!session.get().failed(), "ticks session failed: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            ServerWorld world = session.get().world();
            editWorld.set(world);
            // The copy is shared infrastructure: force-load the probe chunks exactly like the
            // player presence does in production, so block entities are on the ticking level.
            // 副本是共享设施：像生产中的玩家在场一样强加载探测区块，使方块实体处于走刻层级。
            for (BlockPos pos : new BlockPos[]{chestPos, doorPos, hopperPos}) {
                world.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, true);
                world.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
            }
            // A wathe small door (both halves), a hopper feeding a chest.
            // 一扇 wathe 小门（上下两半）、一个朝箱子输出的漏斗。
            var doorState = dev.doctor4t.wathe.index.WatheBlocks.SMALL_WOOD_DOOR.getDefaultState()
                    .with(net.minecraft.block.HorizontalFacingBlock.FACING, net.minecraft.util.math.Direction.NORTH);
            world.setBlockState(doorPos, doorState.with(dev.doctor4t.wathe.block.SmallDoorBlock.HALF,
                    net.minecraft.block.enums.DoubleBlockHalf.LOWER));
            world.setBlockState(doorTopPos, doorState.with(dev.doctor4t.wathe.block.SmallDoorBlock.HALF,
                    net.minecraft.block.enums.DoubleBlockHalf.UPPER));
            world.setBlockState(hopperChestPos, Blocks.CHEST.getDefaultState());
            world.setBlockState(hopperPos, Blocks.HOPPER.getDefaultState()
                    .with(net.minecraft.block.HopperBlock.FACING, net.minecraft.util.math.Direction.WEST));
            var hopper = world.getBlockEntity(hopperPos);
            ctx.assertTrue(hopper instanceof net.minecraft.block.entity.HopperBlockEntity,
                    "hopper block entity missing in the editing copy");
            ((net.minecraft.block.entity.HopperBlockEntity) hopper).setStack(0, new ItemStack(Items.DIAMOND, 2));
            Object door = world.getBlockEntity(doorPos);
            ctx.assertTrue(door instanceof dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity,
                    "the wathe small door has no block entity in the editing copy: " + door);
            doorEntity.set((dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity) door);
            // The pinned match copy: created exactly like the round lifecycle prepares it.
            // 钉住的比赛副本：与比赛生命周期预热完全一致的方式创建。
            matchCopy.set(NativeSlimeWorld.create(source, realStore(server).open(mapId)));
            matchCopy.get().world().setChunkForced(chestPos.getX() >> 4, chestPos.getZ() >> 4, true);
            return true;
        }, 1500));

        steps.add(new Step("ticks-time-advances", ctx -> {
            ServerWorld world = editWorld.get();
            timeProbe[0] = world.getTime();
            dayProbe[0] = world.getTimeOfDay();
            timeProbe[1] = matchCopy.get().world().getTime();
            return true;
        }, 10));

        steps.add(new Step("ticks-time-advanced-check", ctx -> {
            ServerWorld world = editWorld.get();
            ctx.assertTrue(world.getTime() > timeProbe[0],
                    "the editing copy's world time never advances; door debounce and logic freeze");
            ctx.assertTrue(matchCopy.get().world().getTime() == timeProbe[1],
                    "the prepared match copy must stay frozen but its world time advanced");
            return true;
        }, 20));

        // Default edit mode: doors/containers tick, but the authored rules are suppressed live —
        // no daylight/weather drift, no natural mob logic. This is the interaction profile map
        // authors work in; the full simulation switch lifts it.
        // 默认编辑模式：门/容器走刻，但作者规则被现场抑制——昼夜/天气不漂移、没有自然生物逻辑。
        // 这是地图作者工作的交互形态；完整模拟开关会解除它。
        steps.add(new Step("ticks-default-edit-mode", ctx -> {
            ServerWorld world = editWorld.get();
            ctx.assertTrue(!world.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_MOB_SPAWNING),
                    "default edit mode must suppress natural mob spawning");
            ctx.assertTrue(!world.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE),
                    "default edit mode must hold the daylight cycle still");
            ctx.assertTrue(!world.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_WEATHER_CYCLE),
                    "default edit mode must hold the weather cycle still");
            ctx.assertTrue(world.getGameRules().getInt(net.minecraft.world.GameRules.RANDOM_TICK_SPEED) == 0,
                    "default edit mode must suppress random ticks");
            return true;
        }, 10));

        steps.add(new Step("ticks-daylight-held", ctx -> {
            ServerWorld world = editWorld.get();
            return world.getTime() > timeProbe[0] + 20;
        }, 40));

        steps.add(new Step("ticks-daylight-held-check", ctx -> {
            ctx.assertTrue(editWorld.get().getTimeOfDay() == dayProbe[0],
                    "the daylight cycle advanced in default edit mode: " + dayProbe[0] + " -> "
                            + editWorld.get().getTimeOfDay());
            return true;
        }, 10));

        steps.add(new Step("ticks-hopper-transfers", ctx -> {
            var chest = world3(editWorld).getBlockEntity(hopperChestPos);
            if (!(chest instanceof ChestBlockEntity chestEntity)) return false;
            return chestEntity.getStack(0).getCount() >= 1;
        }, 200));

        steps.add(new Step("ticks-hopper-check", ctx -> {
            var chest = (ChestBlockEntity) editWorld.get().getBlockEntity(hopperChestPos);
            ctx.assertTrue(chest.getStack(0).isOf(Items.DIAMOND),
                    "the hopper never moved its diamond into the chest: block entities do not tick in the editing copy");
            return true;
        }, 10));

        // The wathe door regression, server side: two quick toggles must both land (the debounce
        // measures world time — frozen time makes the second one a no-op forever), and the
        // auto-close countdown must tick the door shut again on its own.
        // wathe 门回归的服务端证据：两次快速开关必须都生效（去抖以世界时间为尺——时间冻结时第二次永远被吞），
        // 且自动关闭倒计时必须自己把门重新关上。
        steps.add(new Step("ticks-door-toggle-twice", ctx -> {
            ServerWorld world = editWorld.get();
            dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity door = doorEntity.get();
            ctx.assertTrue(!door.isOpen(), "the door fixture started open");
            door.toggle(false);
            ctx.assertTrue(door.isOpen(), "the first door toggle did not open the door");
            return true;
        }, 10));

        steps.add(new Step("ticks-door-second-toggle", ctx -> {
            // One tick later the world time has moved; a frozen clock still pins the debounce.
            // 一刻之后世界时间已经前进；冻结的钟仍然压着去抖。
            return editWorld.get().getTime() > 0;
        }, 5));

        steps.add(new Step("ticks-door-second-toggle-check", ctx -> {
            dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity door = doorEntity.get();
            door.toggle(false);
            ctx.assertTrue(!door.isOpen(),
                    "the second door toggle was swallowed by the debounce: the editing copy's clock is frozen");
            return true;
        }, 10));

        steps.add(new Step("ticks-door-reopen", ctx -> {
            // One full step later the world clock has moved past the closing toggle, so the
            // debounce lets this one through — exactly the distinction the frozen clock destroys.
            // 整整一步之后世界时钟已越过关闭那一按，去抖放行这次开门——正是冻结时钟摧毁的区别。
            dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity door = doorEntity.get();
            door.toggle(false);
            ctx.assertTrue(door.isOpen(), "re-opening the door for the auto-close probe failed");
            return true;
        }, 10));

        steps.add(new Step("ticks-door-autoclose", ctx -> {
            return !doorEntity.get().isOpen();
        }, dev.doctor4t.wathe.game.GameConstants.DOOR_AUTOCLOSE_TIME + 200));

        steps.add(new Step("ticks-door-autoclose-check", ctx -> {
            ctx.assertTrue(!doorEntity.get().isOpen(),
                    "the door never auto-closed: block entity server ticks do not run in the editing copy");
            ctx.assertTrue(matchCopy.get().frozen(), "the prepared match copy must stay frozen");
            return true;
        }, 10));

        steps.add(new Step("ticks-cleanup", ctx -> {
            try {
                matchCopy.get().close();
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("match copy close failed: " + failure);
            }
            SlimeMapEdits.close(editor.get());
            return true;
        }, 30));

        return steps;
    }

    private static ServerWorld world3(AtomicReference<ServerWorld> ref) {
        return ref.get();
    }

    // ---------------------------------------------------------------------------------------------
    // Exit durability and idle reclamation lifecycle
    // ---------------------------------------------------------------------------------------------

    /**
     * The explicit close contract, storage level: the member is removed only after the draft write
     * is durable; a quick rejoin reuses the still-warm physical copy instead of rebuilding it; a
     * failing disk keeps both the membership and the copy so nothing is lost and the exit is
     * retryable; and the copy outlives the cache timeout exactly until the save succeeds.
     * 显式关闭契约的存储层证据：成员只在草稿落盘后移除；快速重入复用仍温热的物理副本而不重建；
     * 磁盘失败同时保留成员与副本，什么都不丢且退出可重试；副本严格活到保存成功之后才按缓存超时回收。
     */
    private static List<Step> lifecycleSteps(TestContext context) {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos goldPos = context.getAbsolutePos(new BlockPos(3, 2, 1));

        AtomicReference<Editor> editor = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();
        AtomicReference<ServerWorld> editWorld = new AtomicReference<>();
        AtomicReference<CompletableFuture<Boolean>> closeFuture = new AtomicReference<>();

        List<Step> steps = new ArrayList<>();

        steps.add(new Step("lc-fixture-template", ctx -> {
            System.setProperty("sparkdlc.editorIdleTicks", "30");
            System.setProperty("sparkdlc.editorPersistRetryTicks", "20");
            removeStoredMap(server, mapId);
            source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
            ((ChestBlockEntity) source.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.EMERALD, 1));
            writeInitialTemplate(source, realStore(server), mapId, source.getChunk(chestPos.getX() >> 4, chestPos.getZ() >> 4));
            return true;
        }, 20));

        steps.add(new Step("lc-open", ctx -> {
            editor.set(Editor.create(source, "lifecycle-editor"));
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("lc-ready", ctx -> {
            ctx.assertTrue(!session.get().failed(), "lifecycle session failed: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            editWorld.set(session.get().world());
            ServerWorld world = editWorld.get();
            world.getChunk(goldPos);
            world.setBlockState(goldPos, Blocks.GOLD_BLOCK.getDefaultState());
            return true;
        }, 1500));

        // First close: the write is fast, so the future completes quickly; the member is gone only
        // after it did. A rejoin inside the warm window must hand back the very same physical copy.
        // 首次关闭：写入很快，future 迅速完成；成员只在完成后消失。温热窗口内的重入必须交还同一个物理副本。
        steps.add(new Step("lc-close-first", ctx -> {
            closeFuture.set(SlimeMapEdits.closeAfterSave(editor.get()));
            ctx.assertTrue(SlimeMapEdits.current(editor.get()) == session.get(),
                    "the member must not be removed before the draft write is durable");
            return true;
        }, 10));

        steps.add(new Step("lc-close-first-done", ctx -> {
            CompletableFuture<Boolean> future = closeFuture.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(Boolean.TRUE.equals(future.join()), "the close-save reported failure on a healthy disk");
            ctx.assertTrue(SlimeMapEdits.current(editor.get()) == null, "the membership survived a durable close-save");
            return true;
        }, 1500));

        steps.add(new Step("lc-reopen-warm", ctx -> {
            ctx.assertTrue(NativeSlimeWorld.find(editWorld.get()) != null,
                    "the copy was evicted inside the warm window");
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("lc-warm-reuse", ctx -> {
            if (!session.get().ready() || session.get().world() == null) return false;
            ctx.assertTrue(session.get().world() == editWorld.get(),
                    "the warm rejoin rebuilt the copy instead of reusing it");
            ctx.assertTrue(editWorld.get().getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "the warm copy lost the edit");
            return true;
        }, 100));

        // Poison the draft write with a directory sitting at the draft path: every create/write
        // fails, so the close must report failure and keep both member and copy. The healthy draft
        // file from the first close goes first — a file already there breaks the poisoning itself.
        // 用在草稿路径上的目录毒化草稿写入：每次创建/写入都失败，关闭必须报告失败并同时保留成员与副本。
        // 首次关闭留下的健康草稿文件先删除——已有文件会破坏毒化本身。
        steps.add(new Step("lc-poison-and-close", ctx -> {
            java.nio.file.Files.deleteIfExists(recoveryFile(server, mapId));
            java.nio.file.Files.createDirectories(recoveryFile(server, mapId));
            closeFuture.set(SlimeMapEdits.closeAfterSave(editor.get()));
            return true;
        }, 10));

        steps.add(new Step("lc-close-fails", ctx -> {
            CompletableFuture<Boolean> future = closeFuture.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(Boolean.FALSE.equals(future.join()),
                    "a broken disk was reported as a durable save");
            ctx.assertTrue(SlimeMapEdits.current(editor.get()) == session.get(),
                    "the membership was removed even though the save failed");
            ctx.assertTrue(NativeSlimeWorld.find(editWorld.get()) != null,
                    "the copy was discarded even though the save failed");
            return true;
        }, 1500));

        // Heal the disk and retry the very same exit: it must succeed now, and the copy then
        // counts down the cache timeout and is released — with the gold block already durable.
        // 修复磁盘并重试同一个退出：现在必须成功，副本随后按缓存超时倒计时并释放——金块已经落盘。
        steps.add(new Step("lc-heal-and-retry", ctx -> {
            deleteRecursively(recoveryFile(server, mapId));
            closeFuture.set(SlimeMapEdits.closeAfterSave(editor.get()));
            return true;
        }, 10));

        steps.add(new Step("lc-retry-succeeds", ctx -> {
            CompletableFuture<Boolean> future = closeFuture.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(Boolean.TRUE.equals(future.join()), "the retried close-save failed on a healthy disk");
            ctx.assertTrue(SlimeMapEdits.current(editor.get()) == null, "the membership survived the retried close");
            return true;
        }, 1500));

        steps.add(new Step("lc-copy-expires", ctx ->
                NativeSlimeWorld.find(editWorld.get()) == null, 1500));

        steps.add(new Step("lc-expired-check", ctx -> {
            ctx.assertTrue(NativeSlimeWorld.find(editWorld.get()) == null,
                    "the saved idle copy outlived its cache timeout");
            // The cold reload must see the gold block: it rode the retried close-save onto disk.
            // 冷加载必须看到金块：它随重试成功的关闭保存落了盘。
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("lc-cold-reload", ctx -> {
            ctx.assertTrue(!session.get().failed(), "cold reload failed: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            ctx.assertTrue(!session.get().world().getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "unsaved recovery silently replaced the committed state");
            SlimeMapEdits.resolveRecovery(net.minecraft.util.Identifier.of(mapId), true);
            ctx.assertTrue(session.get().world().getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "the edit was lost even though the close-save reported durable");
            return true;
        }, 1500));

        steps.add(new Step("lc-explicit-save-failure", ctx -> {
            deleteRecursively(draftFile(server, mapId));
            java.nio.file.Files.createDirectories(draftFile(server, mapId));
            closeFuture.set(SlimeMapEdits.save(net.minecraft.util.Identifier.of(mapId), editor.get()));
            return true;
        }, 10));
        steps.add(new Step("lc-explicit-save-failure-retains-work", ctx -> {
            if (!closeFuture.get().isDone()) return false;
            ctx.assertTrue(closeFuture.get().isCompletedExceptionally(), "explicit save acknowledged a failing disk");
            ctx.assertTrue(SlimeMapEdits.hasUnsavedChanges(net.minecraft.util.Identifier.of(mapId)),
                    "failed save advanced the committed generation");
            ctx.assertTrue(session.get().world().getBlockState(goldPos).isOf(Blocks.GOLD_BLOCK),
                    "failed save lost the current edit");
            deleteRecursively(draftFile(server, mapId));
            return true;
        }, 1500));
        steps.add(new Step("lc-explicit-save-request", ctx -> {
            closeFuture.set(SlimeMapEdits.save(net.minecraft.util.Identifier.of(mapId), editor.get()));
            return true;
        }, 10));
        steps.add(new Step("lc-explicit-save-durable", ctx -> {
            if (!closeFuture.get().isDone()) return false;
            ctx.assertTrue(closeFuture.get().join(), "explicit shared save failed");
            ctx.assertTrue(java.nio.file.Files.isRegularFile(draftFile(server, mapId)), "explicit save did not write sdraft");
            ctx.assertTrue(!SlimeMapEdits.hasUnsavedChanges(net.minecraft.util.Identifier.of(mapId)), "save did not advance saved snapshot");
            return true;
        }, 1500));
        steps.add(new Step("lc-cleanup", ctx -> {
            SlimeMapEdits.close(editor.get());
            return true;
        }, 10));

        return steps;
    }

    /**
     * The authored game rules reach the template, never the edit-mode profile: with natural
     * spawning enabled in the source map, the published template still carries it enabled even
     * though the live editing copy ran with spawning suppressed the whole time.
     * 模板得到的是作者制定的游戏规则，绝非编辑模式形态：源图启用自然刷怪时，发布的模板仍携带启用值，
     * 尽管活动编辑副本全程在刷怪抑制下运行。
     */
    private static List<Step> rulesSteps(TestContext context) {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        net.minecraft.util.Identifier mapIdentifier = source.getRegistryKey().getValue();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));

        AtomicReference<Editor> editor = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();
        AtomicReference<CompletableFuture<SlimeMapEdits.PublishResult>> publishFuture = new AtomicReference<>();
        boolean[] authoredSpawning = new boolean[1];
        boolean[] originalSpawning = new boolean[1];
        int[] authoredTickSpeed = new int[1];

        List<Step> steps = new ArrayList<>();

        steps.add(new Step("rules-fixture-template", ctx -> {
            System.setProperty("sparkdlc.editorIdleTicks", "10");
            removeStoredMap(server, mapId);
            source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
            // The fixture authors mob spawning ON regardless of the harness default: the published
            // template must then carry exactly this authored value, not the suppressed live one.
            // fixture 无论 harness 默认如何都把刷怪规则制定为开：发布的模板必须携带这个作者值，而非被抑制的现场值。
            originalSpawning[0] = source.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_MOB_SPAWNING);
            source.getGameRules().get(net.minecraft.world.GameRules.DO_MOB_SPAWNING).set(true, server);
            authoredSpawning[0] = source.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_MOB_SPAWNING);
            authoredTickSpeed[0] = source.getGameRules().getInt(net.minecraft.world.GameRules.RANDOM_TICK_SPEED);
            writeInitialTemplate(source, realStore(server), mapId, source.getChunk(chestPos.getX() >> 4, chestPos.getZ() >> 4));
            return true;
        }, 20));

        steps.add(new Step("rules-open", ctx -> {
            editor.set(Editor.create(source, "rules-editor"));
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("rules-ready", ctx -> {
            ctx.assertTrue(!session.get().failed(), "rules session failed: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            ServerWorld world = session.get().world();
            ctx.assertTrue(!world.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_MOB_SPAWNING),
                    "the live editing copy must run with mob spawning suppressed");
            publishFuture.set(SlimeMapEdits.publish(mapIdentifier, editor.get()));
            return true;
        }, 1500));

        steps.add(new Step("rules-publish-done", ctx -> {
            CompletableFuture<SlimeMapEdits.PublishResult> future = publishFuture.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "the rules publication failed");
            // Read the published metadata straight off the store: the only honest witness.
            // 直接从存储读取已发布元数据：唯一诚实的证人。
            try (SlimeTemplateStore.Archive archive = realStore(server).open(mapId)) {
                NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                NbtCompound rules = metadata.getCompound("Properties").getCompound("GameRules");
                ctx.assertTrue(Boolean.parseBoolean(rules.getString("doMobSpawning")) == authoredSpawning[0],
                        "the published template carries the edit-mode suppression as the map's own rules");
                ctx.assertTrue(rules.getString("randomTickSpeed").equals(String.valueOf(authoredTickSpeed[0])),
                        "the published template lost the authored random tick speed: "
                                + rules.getString("randomTickSpeed") + " != " + authoredTickSpeed[0]);
            }
            return true;
        }, 1500));

        steps.add(new Step("rules-cleanup", ctx -> {
            source.getGameRules().get(net.minecraft.world.GameRules.DO_MOB_SPAWNING).set(originalSpawning[0], server);
            SlimeMapEdits.close(editor.get());
            return true;
        }, 10));

        return steps;
    }

    /**
     * The warm cache holds at most one idle copy: with two maps closed in sequence, the first one's
     * copy is evicted as soon as the second goes idle — the freshest one keeps its warm window.
     * 热缓存最多保留一个空闲副本：两张图先后关闭时，第一张的副本在第二张进入空闲的那一刻被释放
     * ——最新的一张保留其温热窗口。
     */
    private static List<Step> capSteps(TestContext context) {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        ServerWorld endWorld = server.getWorld(net.minecraft.world.World.END);
        context.assertTrue(endWorld != null, "the game test server has no End dimension");
        String endId = endWorld.getRegistryKey().getValue().toString();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos endPos = new BlockPos(0, 65, 0);

        AtomicReference<Editor> editor = new AtomicReference<>();
        AtomicReference<ServerWorld> copyA = new AtomicReference<>();
        AtomicReference<ServerWorld> copyB = new AtomicReference<>();
        AtomicReference<SlimeMapEdits.Session> session = new AtomicReference<>();

        List<Step> steps = new ArrayList<>();

        steps.add(new Step("cap-fixture", ctx -> {
            System.setProperty("sparkdlc.editorIdleTicks", "200");
            removeStoredMap(server, mapId);
            removeStoredMap(server, endId);
            source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
            ((ChestBlockEntity) source.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.EMERALD, 1));
            writeInitialTemplate(source, realStore(server), mapId, source.getChunk(chestPos.getX() >> 4, chestPos.getZ() >> 4));
            endWorld.setBlockState(endPos, Blocks.CHEST.getDefaultState());
            writeInitialTemplate(endWorld, realStore(server), endId, endWorld.getChunk(endPos.getX() >> 4, endPos.getZ() >> 4));
            editor.set(Editor.create(source, "cap-editor"));
            return true;
        }, 20));

        steps.add(new Step("cap-open-a", ctx -> {
            session.set(SlimeMapEdits.open(source, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("cap-a-ready", ctx -> {
            ctx.assertTrue(!session.get().failed(), "cap A failed: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            copyA.set(session.get().world());
            SlimeMapEdits.closeAfterSave(editor.get());
            return true;
        }, 1500));

        steps.add(new Step("cap-a-closed", ctx -> {
            if (SlimeMapEdits.current(editor.get()) != null) return false;
            ctx.assertTrue(NativeSlimeWorld.find(copyA.get()) != null,
                    "the first copy must stay warm after its close");
            return true;
        }, 1500));

        steps.add(new Step("cap-open-b", ctx -> {
            session.set(SlimeMapEdits.open(endWorld, editor.get()));
            return true;
        }, 20));

        steps.add(new Step("cap-b-ready", ctx -> {
            ctx.assertTrue(!session.get().failed(), "cap B failed: " + session.get().failure());
            if (!session.get().ready() || session.get().world() == null) return false;
            copyB.set(session.get().world());
            SlimeMapEdits.closeAfterSave(editor.get());
            return true;
        }, 1500));

        steps.add(new Step("cap-first-evicted", ctx -> {
            if (SlimeMapEdits.current(editor.get()) != null) return false;
            if (NativeSlimeWorld.find(copyA.get()) != null) return false;
            ctx.assertTrue(NativeSlimeWorld.find(copyB.get()) != null,
                    "the freshest copy must keep its warm window");
            return true;
        }, 1500));

        steps.add(new Step("cap-b-expires", ctx -> {
            return NativeSlimeWorld.find(copyB.get()) == null;
        }, 1500));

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
        String namespace = mapId.substring(0, mapId.indexOf(':'));
        return server.getSavePath(WorldSavePath.ROOT)
                .resolve("sparkdlc/slime-templates").resolve(namespace).resolve("_drafts")
                .resolve(escaped + ".sdraft");
    }
}
