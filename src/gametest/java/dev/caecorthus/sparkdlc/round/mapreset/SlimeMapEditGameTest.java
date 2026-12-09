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

    /** Bounded regression for shared edits, publication pins, rebasing and draft restart recovery. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_edit_suite", tickLimit = 8000)
    public void sharedDraftPublicationRoundTrip(TestContext context) throws Exception {
        poll(context, roundtripSteps(context), 0, 0);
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
