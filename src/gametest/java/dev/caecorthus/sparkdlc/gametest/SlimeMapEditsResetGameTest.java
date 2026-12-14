package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.GameMode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The transactional reset-onto-published of the editing workspace, end to end against one real
 * editable map: a successful reset rebuilds the shared copy on the published template, teleports
 * the single editor across with position and rotation preserved, strictly advances the configuration
 * revision past its pre-reset value and leaves no draft files behind — a reopen starts from the
 * published content again; a world rebuild that fails after the files already committed rolls the
 * session and the files back byte-for-byte, so nothing is lost; and a multi-editor session is
 * refused before anything moves. The game mode assertion piggybacks the survival editor never
 * switching modes: the reset must not change it either.
 * 编辑工作区事务式重置到已发布版本的端到端验证：成功重置把共享副本重建在已发布模板上，唯一编辑者
 * 按原位置与朝向转移，配置修订号严格超过重置前的值，且不留任何草稿文件——重开从已发布内容重新
 * 开始；文件已提交后世界重建失败会把会话与文件逐字节回滚，什么都不丢失；多人会话在任何移动之前
 * 被拒绝。游戏模式断言搭载从不切换模式的生存编辑者：重置同样不得改变它。
 */
public final class SlimeMapEditsResetGameTest implements FabricGameTest {
    private static final Identifier MAP_ID = net.minecraft.world.World.OVERWORLD.getValue();
    private static final net.minecraft.server.world.ChunkTicketType<UUID> STOP_RESET_RETIREMENT_HOLD =
            net.minecraft.server.world.ChunkTicketType.create("sparkdlc_stop_reset_retirement_hold", UUID::compareTo, 40);

    @FunctionalInterface
    private interface FlowStep {
        boolean run(TestContext context) throws Exception;
    }

    private record TimedStep(String name, FlowStep body, int timeoutTicks) { }

    private static void flow(TestContext context, List<TimedStep> steps, int index, int attempt) {
        TimedStep step = steps.get(index);
        context.assertTrue(attempt <= step.timeoutTicks(), "map edit reset step timed out: " + step.name());
        context.waitAndRun(1, () -> {
            java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
            boolean finished;
            try {
                finished = step.body().run(context);
            } catch (RuntimeException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new GameTestException("map edit reset step crashed: " + step.name() + ": " + failure);
            }
            if (finished) {
                if (index + 1 == steps.size()) {
                    context.complete();
                } else {
                    flow(context, steps, index + 1, 0);
                }
            } else {
                flow(context, steps, index, attempt + 1);
            }
        });
    }

    /**
     * Returns once every draft write queued so far has finished: the editor's IO executor runs one task at a time,
     * in order, so an empty task queued now runs after them.
     * 等到目前已排队的草稿写入全部完成后返回：编辑器的 IO 执行器一次只按顺序跑一个任务，所以现在排入的空任务会排在它们之后。
     */
    private static void awaitDraftIo() throws Exception {
        var field = SlimeMapEdits.class.getDeclaredField("io");
        field.setAccessible(true);
        var executor = (java.util.concurrent.ExecutorService) field.get(null);
        if (executor != null) executor.submit(() -> { }).get(30, java.util.concurrent.TimeUnit.SECONDS);
    }

    private static Path templateDir(MinecraftServer server) {
        return SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT));
    }

    private static Path draftFile(MinecraftServer server) {
        return templateDir(server).resolve("_drafts").resolve("minecraft=3aoverworld.sdraft");
    }

    private static Path recoveryFile(MinecraftServer server) {
        return templateDir(server).resolve("_drafts").resolve("minecraft=3aoverworld.srecovery");
    }

    private static void cleanDrafts(MinecraftServer server) throws IOException {
        Path drafts = templateDir(server).resolve("_drafts");
        if (!Files.exists(drafts)) return;
        try (var stream = Files.list(drafts)) {
            for (Path entry : stream.toList()) {
                if (entry.getFileName().toString().startsWith("minecraft=3aoverworld")) {
                    Files.deleteIfExists(entry);
                }
            }
        }
    }

    /**
     * Every test in this class shares the server's global editing bookkeeping: members, sessions
     * and copies survive the end of one test for far longer than the whole run (the idle cache
     * counts 30 seconds; the suite finishes in two). Without a full reset, later tests inherit
     * phantom members — reset gates count them, same-map rejoins skip the load, stale pins refuse
     * opens — which is exactly how one leak cascaded into five failures. The purge is safe here
     * because every test rewrites the template and recreates its players anyway; the physical
     * copies it orphans are reclaimed by the runtime-directory sweep at the next start.
     * 本类每个测试共享服务器全局编辑簿记：成员、会话与副本在一例结束后的存活远超整个运行
     * （空闲缓存计 30 秒；套件两秒就跑完）。不做完全重置，后续测试继承幻影成员——重置门禁
     * 计数它们、同图重入跳过加载、过期 pin 拒绝打开——正是一次泄漏级联成五次失败的方式。
     * 这里的清除是安全的，因为每个测试都重写模板并重建玩家；被遗弃的物理副本由下次启动的
     * 运行时目录清扫回收。
     */
    private static void purgeEditingState(MinecraftServer server, ServerPlayerEntity... editors) {
        for (ServerPlayerEntity editor : editors) {
            SlimeMapEdits.close(editor);
        }
        SlimeMapEdits.clear(server);
        // clear() drops the executor and the owner together with the bookkeeping, so the service
        // must be booted again against this batch's isolated store — the same restart the sibling
        // editing tests perform.  clear() 连同簿记一起丢弃执行器与宿主，因此必须对着本批次
        // 的隔离 store 重新启动服务——与相邻编辑测试的重启方式相同。
        SlimeMapEdits.start(server, new SlimeTemplateStore(
                templateDir(server)));
    }

    /** One chunk of the overworld as the editing baseline, same fixture as the service tests. */
    private static void writeOverworldTemplate(MinecraftServer server) throws Exception {
        ServerWorld overworld = server.getOverworld();
        String mapId = overworld.getRegistryKey().getValue().toString();
        cleanDrafts(server);
        Files.deleteIfExists(templateDir(server).resolve("overworld.sparkmap"));
        var store = new SlimeTemplateStore(templateDir(server));
        var pos = overworld.getSpawnPos();
        var chunk = overworld.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        NbtCompound chunkTag = net.minecraft.world.ChunkSerializer.serialize(overworld, chunk);
        NbtCompound properties = server.getSaveProperties().cloneWorldNbt(overworld.getRegistryManager(), null);
        properties.put("GameRules", overworld.getGameRules().toNbt());
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", net.minecraft.SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", properties);
        NbtCompound variables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(overworld).writeToNbt(variables, overworld.getRegistryManager());
        metadata.put("MapVariables", variables);
        writeTemplateEntries(store, mapId, metadata, chunkTag, pos);
    }

    private static void writeTemplateEntries(SlimeTemplateStore store, String mapId, NbtCompound metadata,
            NbtCompound chunkTag, net.minecraft.util.math.BlockPos pos) throws IOException {
        try (var writer = store.begin(mapId)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.entry("region",
                    new net.minecraft.util.math.ChunkPos(pos)), SlimeNbt.encode(chunkTag));
            writer.publish();
        }
    }

    /**
     * Rewrites the published template with a foreign data version. The metadata stays decodable —
     * so the reset's IO validation passes — but the world rebuild refuses the version and the
     * rollback path is what the test actually exercises.
     * 用外来数据版本重写已发布模板。元数据保持可解码——因此重置的 IO 验证通过——但世界重建拒绝该版本，
     * 测试真正锻炼的是回滚路径。
     */
    private static void corruptTemplateDataVersion(MinecraftServer server) throws IOException {
        String mapId = MAP_ID.toString();
        var store = new SlimeTemplateStore(templateDir(server));
        try (var archive = store.open(mapId)) {
            NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
            metadata.putInt("DataVersion", net.minecraft.SharedConstants.getGameVersion().getSaveVersion().getId() + 1);
            var entries = new ArrayList<>(archive.entries());
            entries.remove("metadata.nbt");
            try (var writer = store.begin(mapId)) {
                writer.put("metadata.nbt", SlimeNbt.encode(metadata));
                for (String entry : entries) {
                    writer.put(entry, archive.read(entry));
                }
                writer.publish();
            }
        }
    }

    /** FakePlayer's constructor is protected; the tests only need a plain stand-in, same pattern as the service tests. */
    private static final class ResetTestPlayer extends FakePlayer {
        private ResetTestPlayer(ServerWorld world, GameProfile profile) {
            super(world, profile);
        }
    }

    private static ServerPlayerEntity fakePlayer(ServerWorld world, String name) {
        return new ResetTestPlayer(world, new GameProfile(UUID.randomUUID(), name));
    }

    /** Failure detail of a completed future, for assertions that must say WHY a reset was refused. */
    private static String failureDetail(CompletableFuture<Void> future) {
        if (!future.isCompletedExceptionally()) return "not failed";
        return future.handle((ok, err) -> {
            if (err == null) return "none";
            Throwable cause = err instanceof java.util.concurrent.CompletionException && err.getCause() != null
                    ? err.getCause() : err;
            return cause.toString();
        }).join();
    }

    /**
     * Marks the editing configuration through {@code spawnPosX}: it is a real, component-backed
     * field, so it survives the capture round-trip (the live component writes exactly the keys
     * it knows) — an invented key would be silently dropped every time the live state is folded
     * back into the draft, which is precisely what hid the frozen edits in earlier runs.
     * 通过 {@code spawnPosX} 标记编辑配置：它是真实的组件字段，因此经捕获往返存活（活动组件
     * 只写它认识的键）——捏造的键每次活动状态折回草稿都会被静默丢弃，这正是早先运行中
     * 冻结编辑消失的原因。
     */
    private static final double BASELINE_SPAWN_X = 0.5;

    private static NbtCompound editedConfig(NbtCompound current, double marker) {
        NbtCompound next = current.copy();
        NbtCompound variables = next.getCompound("MapVariables");
        variables.putDouble("spawnPosX", marker);
        next.put("MapVariables", variables);
        return next;
    }

    /** Reads the spawn-X marker of a draft configuration document. */
    private static double markerOf(NbtCompound config) {
        return config.getCompound("MapVariables").getDouble("spawnPosX");
    }

    /**
     * Success and reopen: the draft is edited, the reset runs to completion, the editor rides
     * into the rebuilt copy with position and rotation preserved, the revision strictly passes
     * its pre-reset value, no draft files survive, and a full close/reopen cycle starts the
     * session from the published content with the edit gone.
     * 成功与重开：草稿被编辑，重置运行至完成，编辑者按原位置与朝向进入重建副本，修订号严格超过
     * 重置前的值，没有草稿文件留存，且完整的关闭/重开循环从已发布内容开始、编辑不复存在。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_save_barrier", tickLimit = 8000)
    public void resetWaitsForInflightSaveAndKeepsOneOperationIdentity(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "ResetSaveBarrier");
        AtomicReference<CompletableFuture<Void>> resetting = new AtomicReference<>();
        AtomicReference<CompletableFuture<Boolean>> saving = new AtomicReference<>();
        AtomicReference<ServerWorld> before = new AtomicReference<>();
        AtomicReference<String> operationId = new AtomicReference<>();
        List<TimedStep> steps = new ArrayList<>();
        steps.add(new TimedStep("save-barrier-fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));
        steps.add(new TimedStep("save-barrier-ready", ctx -> SlimeMapEdits.current(editor).ready(), 2000));
        steps.add(new TimedStep("save-barrier-request", ctx -> {
            ServerWorld copy = SlimeMapEdits.current(editor).world(); before.set(copy);
            editor.teleport(copy, 8.5, 80, -4.5, 133, -21);
            copy.setBlockState(copy.getSpawnPos().up(), net.minecraft.block.Blocks.GOLD_BLOCK.getDefaultState());
            SlimeMapEdits.setSimulating(MAP_ID, true);
            saving.set(SlimeMapEdits.save(MAP_ID, editor));
            ctx.assertTrue(!saving.get().isDone(), "the save fixture did not keep its acknowledgement pending");
            resetting.set(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()));
            ctx.assertTrue(!resetting.get().isCompletedExceptionally(), "reset rejected the in-flight save instead of waiting");
            NbtCompound info = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            operationId.set(info.getString("resetId"));
            ctx.assertTrue(info.getBoolean("resetting") && !operationId.get().isEmpty()
                    && info.getString("resetPhase").equals("wait_persistence"), "reset admission supplied no true save-wait progress");
            ctx.assertTrue(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()) == resetting.get(),
                    "a duplicate request forked or replaced the pending reset operation");
            ctx.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.find(copy).frozen(),
                    "the accepted reset left simulation running during its snapshot");
            ctx.assertTrue(!copy.setBlockState(copy.getSpawnPos().up(), net.minecraft.block.Blocks.DIAMOND_BLOCK.getDefaultState()),
                    "the frozen reset source accepted a conflicting block edit");
            ctx.assertTrue(SlimeMapEdits.setSimulating(MAP_ID, false), "a concurrent toggle changed the captured simulation mode");
            return true;
        }, 20));
        steps.add(new TimedStep("save-barrier-settled", ctx -> {
            if (!resetting.get().isDone()) return false;
            ctx.assertTrue(!resetting.get().isCompletedExceptionally(), "reset after save failed: " + failureDetail(resetting.get()));
            ctx.assertTrue(saving.get().join(), "the save barrier never completed durably");
            NbtCompound info = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            ctx.assertTrue(!info.getBoolean("resetting") && info.getString("resetId").equals(operationId.get())
                    && info.getString("resetPhase").equals("complete"), "reset completion lost its operation identity");
            ctx.assertTrue(SlimeMapEdits.current(editor).world() != before.get()
                    && editor.getServerWorld() == SlimeMapEdits.current(editor).world(), "the saved reset did not move the editor");
            editor.teleport(overworld, .5, 90, .5, 0, 0);
            purgeEditingState(server, editor);
            return true;
        }, 4000));
        flow(context, steps, 0, 0);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_shutdown", tickLimit = 8000)
    public void stoppingDuringResetSettlesTheFutureAndPreservesUnsavedRecovery(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerPlayerEntity editor = fakePlayer(server.getOverworld(), "ResetStopEditor");
        List<TimedStep> steps = new ArrayList<>();
        steps.add(new TimedStep("stop-fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));
        steps.add(new TimedStep("stop-ready", ctx -> SlimeMapEdits.current(editor).ready(), 2000));
        steps.add(new TimedStep("stop-before-commit", ctx -> {
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 107.5), SlimeMapEdits.configRevision(MAP_ID)),
                    "shutdown fixture edit was refused");
            CompletableFuture<Void> reset = SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid());
            SlimeMapEdits.onStop(server);
            ctx.assertTrue(reset.isCompletedExceptionally(), "shutdown left the accepted reset future pending");
            ctx.assertTrue(Files.isRegularFile(recoveryFile(server)), "shutdown lost the pre-commit recovery");
            try (var input = Files.newInputStream(recoveryFile(server))) {
                NbtCompound recovery = net.minecraft.nbt.NbtIo.readCompressed(input, net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
                ctx.assertTrue(Math.abs(markerOf(recovery.getCompound("Config")) - 107.5) < 1e-9,
                        "shutdown recovery did not preserve the latest unsaved edit");
            }
            purgeEditingState(server);
            return true;
        }, 20));
        flow(context, steps, 0, 0);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_shutdown_after_swap", tickLimit = 8000)
    public void stoppingAfterWorldSwapKeepsCommittedResetAndClosesRetiredCopy(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "ResetStopAfterSwap");
        AtomicReference<CompletableFuture<Void>> reset = new AtomicReference<>();
        AtomicReference<ServerWorld> retiredWorld = new AtomicReference<>();
        AtomicReference<byte[]> publishedBytes = new AtomicReference<>(), witnessBytes = new AtomicReference<>();
        List<TimedStep> steps = new ArrayList<>();
        steps.add(new TimedStep("stop-after-swap-fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            Path witness = writeWitnessTemplate(server);
            publishedBytes.set(Files.readAllBytes(templateDir(server).resolve("overworld.sparkmap")));
            witnessBytes.set(Files.readAllBytes(witness));
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));
        steps.add(new TimedStep("stop-after-swap-ready", ctx -> {
            var session = SlimeMapEdits.current(editor);
            return session != null && session.ready() && session.world() != null;
        }, 2000));
        steps.add(new TimedStep("stop-after-swap-edit", ctx -> {
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 108.5), SlimeMapEdits.configRevision(MAP_ID)),
                    "the pre-stop edit was refused");
            retiredWorld.set(SlimeMapEdits.current(editor).world());
            editor.teleport(retiredWorld.get(), 8.5, 80, -4.5, 133, -21);
            retiredWorld.get().getChunkManager().addTicket(STOP_RESET_RETIREMENT_HOLD, editor.getChunkPos(), 0, UUID.randomUUID());
            reset.set(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()));
            return true;
        }, 20));
        steps.add(new TimedStep("stop-after-swap-wait", ctx -> {
            if (!"retire_world".equals(SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getString("resetPhase"))) return false;
            ctx.assertTrue(!reset.get().isDone(), "the reset fully settled before the stop-after-swap checkpoint");
            SlimeMapEdits.onStop(server);
            ctx.assertTrue(reset.get().isDone() && !reset.get().isCompletedExceptionally(),
                    "server stop rolled back or stranded the already-swapped reset: " + failureDetail(reset.get()));
            NbtCompound info = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            ctx.assertTrue(!info.getBoolean("resetting") && "complete".equals(info.getString("resetPhase")),
                    "the committed reset did not publish a terminal success status on stop");
            ctx.assertTrue(dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld.find(retiredWorld.get()) == null,
                    "the pre-reset runtime remained registered after shutdown");
            return true;
        }, 4000));
        steps.add(new TimedStep("stop-after-swap-files", ctx -> {
            Path witness = templateDir(server).resolve("resetwitness.sparkmap");
            if (!Files.isRegularFile(draftFile(server)) || !Files.isRegularFile(witness)) return false;
            ctx.assertTrue(!Files.exists(recoveryFile(server)), "the successful reset retained an obsolete recovery file");
            NbtCompound committed;
            try (var input = Files.newInputStream(draftFile(server))) {
                committed = net.minecraft.nbt.NbtIo.readCompressed(input, net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
            }
            ctx.assertTrue(committed.getCompound("Mutations").getKeys().isEmpty()
                            && Math.abs(markerOf(committed.getCompound("Config")) - BASELINE_SPAWN_X) < 1e-9,
                    "the shutdown path restored a pre-reset draft over the committed published baseline");
            ctx.assertTrue(java.util.Arrays.equals(publishedBytes.get(), Files.readAllBytes(templateDir(server).resolve("overworld.sparkmap"))),
                    "the reset or shutdown changed the published template");
            ctx.assertTrue(java.util.Arrays.equals(witnessBytes.get(), Files.readAllBytes(witness)),
                    "the reset or shutdown changed the unrelated template");
            Files.deleteIfExists(witness); purgeEditingState(server, editor);
            return true;
        }, 100));
        flow(context, steps, 0, 0);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_success", tickLimit = 8000)
    public void resetSuccessReopensOntoPublishedTemplate(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "ResetEditor");
        AtomicReference<CompletableFuture<Void>> reset = new AtomicReference<>();
        AtomicReference<ServerWorld> originalCopy = new AtomicReference<>();
        long[] revisionBefore = new long[1];
        double[] posBefore = new double[3];
        float[] rotBefore = new float[2];
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("ready", ctx -> {
            var session = SlimeMapEdits.current(editor);
            return session != null && session.ready() && session.world() != null;
        }, 2000));

        steps.add(new TimedStep("edit-and-enter", ctx -> {
            var session = SlimeMapEdits.current(editor);
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            long revision = SlimeMapEdits.configRevision(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 101.5), revision),
                    "the marker config write was refused");
            revisionBefore[0] = SlimeMapEdits.configRevision(MAP_ID);
            ServerWorld copy = session.world();
            originalCopy.set(copy);
            editor.teleport(copy, 8.5, 80.0, -4.5, 133.0f, -21.0f);
            editor.changeGameMode(GameMode.SURVIVAL);
            posBefore[0] = editor.getX(); posBefore[1] = editor.getY(); posBefore[2] = editor.getZ();
            rotBefore[0] = editor.getYaw(); rotBefore[1] = editor.getPitch();
            reset.set(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()));
            ctx.assertTrue(!reset.get().isDone() || !reset.get().isCompletedExceptionally()
                    || SlimeMapEdits.resetInFlight(MAP_ID),
                    "the reset was refused at the gate: " + failureDetail(reset.get()));
            ctx.assertTrue(SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("resetting"),
                    "the workspace does not mirror the in-flight reset");
            return true;
        }, 20));

        steps.add(new TimedStep("reset-settled", ctx -> {
            CompletableFuture<Void> future = reset.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(),
                    "the reset failed: " + future.handle((ok, err) -> err == null ? "none" : err.toString()).join());
            ctx.assertTrue(!SlimeMapEdits.resetInFlight(MAP_ID), "the workspace still shows the reset in flight");
            ctx.assertTrue(!SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).contains("resetError", NbtElement.STRING_TYPE),
                    "a successful reset left an error behind");
            return true;
        }, 2000));

        steps.add(new TimedStep("reset-effects", ctx -> {
            var session = SlimeMapEdits.current(editor);
            ctx.assertTrue(session != null && session.world() != null, "the session lost its world");
            ctx.assertTrue(session.world() != originalCopy.get(), "the copy was not rebuilt");
            ctx.assertTrue(editor.getServerWorld() == session.world(),
                    "the editor was not teleported into the rebuilt copy");
            ctx.assertTrue(Math.abs(editor.getX() - posBefore[0]) < 0.01 && Math.abs(editor.getZ() - posBefore[2]) < 0.01,
                    "the editor's position was not preserved: " + editor.getX() + "," + editor.getZ());
            ctx.assertTrue(Math.abs(editor.getYaw() - rotBefore[0]) < 0.01f,
                    "the editor's rotation was not preserved");
            ctx.assertTrue(editor.interactionManager.getGameMode() == GameMode.SURVIVAL,
                    "the reset changed the editor's game mode");
            long revision = SlimeMapEdits.configRevision(MAP_ID);
            ctx.assertTrue(revision > revisionBefore[0],
                    "the revision did not strictly advance: " + revisionBefore[0] + " -> " + revision);
            ctx.assertTrue(Math.abs(markerOf(SlimeMapEdits.draftConfig(MAP_ID)) - BASELINE_SPAWN_X) < 1e-9,
                    "the edit survived the reset");
            return true;
        }, 200));

        steps.add(new TimedStep("files-settled", ctx -> {
            // The commit record IS the pristine draft — it must exist — while the recovery file
            // and both backups must be gone. The cleanup runs on the tail of the FIFO executor,
            // so the backups get a few ticks before the test insists.
            // 提交记录即纯净草稿——必须存在——而恢复文件与两份备份必须消失。清理由 FIFO 执行器尾部
            // 运行，因此备份在被断言之前有数 tick 宽限。
            if (!Files.isRegularFile(draftFile(server))) return false;
            if (Files.isRegularFile(recoveryFile(server))) return false;
            Path backupDir = templateDir(server).resolve("_drafts");
            try (var stream = Files.list(backupDir)) {
                boolean backupsLeft = stream.anyMatch(entry -> {
                    String name = entry.getFileName().toString();
                    return name.endsWith(".sresetdraft") || name.endsWith(".sresetrecovery");
                });
                if (backupsLeft) return false;
            }
            return true;
        }, 200));

        steps.add(new TimedStep("commit-record-pristine", ctx -> {
            NbtCompound committed;
            try (var input = Files.newInputStream(draftFile(server))) {
                committed = net.minecraft.nbt.NbtIo.readCompressed(input, net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
            }
            ctx.assertTrue(committed.getCompound("Mutations").getKeys().isEmpty()
                            && committed.getList("Deleted", NbtElement.STRING_TYPE).isEmpty(),
                    "the commit record carries pre-reset mutations");
            ctx.assertTrue(Math.abs(markerOf(committed.getCompound("Config")) - BASELINE_SPAWN_X) < 1e-9,
                    "the commit record carries the reset edit");
            ctx.assertTrue(committed.getLong("ConfigRevision") > revisionBefore[0],
                    "the commit record's revision does not cross restarts monotonically: "
                            + committed.getLong("ConfigRevision") + " vs " + revisionBefore[0]);
            return true;
        }, 60));

        steps.add(new TimedStep("close-out", ctx -> {
            editor.teleport(overworld, overworld.getSpawnPos().getX() + 0.5, overworld.getSpawnPos().getY() + 1,
                    overworld.getSpawnPos().getZ() + 0.5, 0, 0);
            SlimeMapEdits.close(editor);
            return true;
        }, 20));

        steps.add(new TimedStep("release", ctx -> SlimeMapEdits.releaseUnused(MAP_ID), 2000));

        steps.add(new TimedStep("reopen", ctx -> {
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("reopen-check", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready()) return false;
            ctx.assertTrue(Math.abs(markerOf(SlimeMapEdits.draftConfig(MAP_ID)) - BASELINE_SPAWN_X) < 1e-9,
                    "the reopened draft resurrected the reset edit");
            ctx.assertTrue(!SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("hasDraftChanges"),
                    "the reopened session reports draft changes on a pristine reset");
            SlimeMapEdits.close(editor);
            return true;
        }, 2000));

        flow(context, steps, 0, 0);
    }

    /**
     * Failure rollback: the published template is rewritten with a foreign data version after the
     * session opened, so validation passes but the world rebuild refuses it. The reset fails, the
     * editor keeps the pre-reset copy, the edit survives in memory, and the draft files return
     * byte-for-byte — the transaction loses nothing when it cannot win.
     * 失败回滚：会话打开后已发布模板被重写为外来数据版本，因此验证通过但世界重建拒绝它。重置失败，
     * 编辑者保留重置前副本，编辑在内存中存活，草稿文件逐字节回归——事务无法取胜时什么都不失去。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_failure", tickLimit = 8000)
    public void resetFailureRollsBackFilesAndSession(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "ResetFailEditor");
        net.minecraft.util.math.BlockPos snapshotChest = new net.minecraft.util.math.BlockPos(2, 100, 2);
        AtomicReference<UUID> snapshotBoat = new AtomicReference<>();
        AtomicReference<CompletableFuture<Void>> reset = new AtomicReference<>();
        AtomicReference<ServerWorld> originalCopy = new AtomicReference<>();
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("ready-and-edit", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready()) return false;
            originalCopy.set(session.world());
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            long revision = SlimeMapEdits.configRevision(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 102.5), revision),
                    "the marker config write was refused");
            ServerWorld copy = session.world();
            copy.setBlockState(snapshotChest, net.minecraft.block.Blocks.CHEST.getDefaultState());
            ((net.minecraft.block.entity.ChestBlockEntity) copy.getBlockEntity(snapshotChest)).setStack(0,
                    new net.minecraft.item.ItemStack(net.minecraft.item.Items.DIAMOND, 13));
            var boat = new net.minecraft.entity.vehicle.BoatEntity(net.minecraft.entity.EntityType.BOAT, copy);
            boat.refreshPositionAndAngles(4.5, 103, 4.5, 90, 0); boat.setNoGravity(true);
            snapshotBoat.set(boat.getUuid());
            ctx.assertTrue(copy.spawnEntity(boat), "the unsaved boat fixture could not spawn");
            var workstation = snapshotChest.east(4);
            copy.setBlockState(workstation, net.minecraft.block.Blocks.COMPOSTER.getDefaultState());
            var poi = copy.getPointOfInterestStorage();
            if (!poi.hasTypeAt(net.minecraft.world.poi.PointOfInterestTypes.FARMER, workstation))
                poi.add(workstation, net.minecraft.world.poi.PointOfInterestTypes.getTypeForState(
                        net.minecraft.block.Blocks.COMPOSTER.getDefaultState()).orElseThrow());
            var ids = copy.getPersistentStateManager().getOrCreate(net.minecraft.world.IdCountsState.getPersistentStateType(), "idcounts");
            int last = -1;
            for (int i = 0; i < 43; i++) last = ids.increaseAndGetMapId().id();
            ctx.assertTrue(last == 42, "the isolated id-count fixture already contained map state");
            // No close: the edit stays in memory only. The transaction itself freezes it into the
            // recovery file before anything moves, so the rollback restores exactly this state.
            // 不关闭：编辑只留在内存。事务本身在任何移动之前把它冻结进恢复文件，因此回滚恢复的
            // 正是这个状态。
            return true;
        }, 2000));

        steps.add(new TimedStep("corrupt-and-reset", ctx -> {
            corruptTemplateDataVersion(server);
            reset.set(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()));
            return true;
        }, 60));

        steps.add(new TimedStep("reset-failed", ctx -> {
            CompletableFuture<Void> future = reset.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(future.isCompletedExceptionally(), "a reset onto a foreign data version succeeded");
            ctx.assertTrue(!SlimeMapEdits.resetInFlight(MAP_ID), "the failed reset never left the in-flight state");
            ctx.assertTrue(SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).contains("resetError", NbtElement.STRING_TYPE),
                    "the workspace does not carry the failure");
            return true;
        }, 2000));

        steps.add(new TimedStep("rollback-memory", ctx -> {
            var session = SlimeMapEdits.current(editor);
            ctx.assertTrue(session != null && session.world() == originalCopy.get(),
                    "the session lost its pre-reset copy");
            ctx.assertTrue(Math.abs(markerOf(SlimeMapEdits.draftConfig(MAP_ID)) - 102.5) < 1e-9,
                    "the edit was lost although the reset failed: "
                            + SlimeMapEdits.draftConfig(MAP_ID).getCompound("MapVariables"));
            return true;
        }, 200));

        steps.add(new TimedStep("rollback-files", ctx -> {
            if (!Files.isRegularFile(recoveryFile(server))) return false;
            NbtCompound restored;
            try (var input = Files.newInputStream(recoveryFile(server))) {
                restored = net.minecraft.nbt.NbtIo.readCompressed(input, net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
            }
            ctx.assertTrue(Math.abs(markerOf(restored.getCompound("Config")) - 102.5) < 1e-9,
                    "the restored recovery file lost the frozen edit: " + restored.getCompound("Config"));
            NbtCompound mutations = restored.getCompound("Mutations");
            var chunkPos = new net.minecraft.util.math.ChunkPos(snapshotChest);
            NbtCompound terrain = SlimeNbt.decode(mutations.getByteArray(
                    dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.entry("region", chunkPos)));
            NbtCompound chest = null;
            for (var tag : terrain.getList("block_entities", NbtElement.COMPOUND_TYPE)) {
                NbtCompound candidate = (NbtCompound) tag;
                if (candidate.getInt("x") == 2 && candidate.getInt("y") == 100 && candidate.getInt("z") == 2) chest = candidate;
            }
            ctx.assertTrue(chest != null && chest.getList("Items", NbtElement.COMPOUND_TYPE).getCompound(0).getInt("count") == 13,
                    "the incremental snapshot lost the unsaved chest inventory");
            NbtCompound entities = SlimeNbt.decode(mutations.getByteArray(
                    dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.entry("entities", chunkPos)));
            boolean boatFound = false;
            for (var tag : entities.getList("Entities", NbtElement.COMPOUND_TYPE))
                if (((NbtCompound) tag).containsUuid("UUID") && ((NbtCompound) tag).getUuid("UUID").equals(snapshotBoat.get())) boatFound = true;
            ctx.assertTrue(boatFound, "the incremental snapshot lost the newly spawned unsaved boat");
            NbtCompound poi = SlimeNbt.decode(mutations.getByteArray(
                    dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo.entry("poi", chunkPos)));
            ctx.assertTrue(poi.toString().contains("minecraft:farmer"), "the incremental snapshot lost the unsaved POI");
            try (var input = new java.io.ByteArrayInputStream(mutations.getByteArray("assets/data/idcounts.dat"))) {
                NbtCompound data = net.minecraft.nbt.NbtIo.readCompressed(input, net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
                ctx.assertTrue(data.getCompound("data").getInt("map") == 42, "the incremental snapshot lost dirty persistent state");
            }
            SlimeMapEdits.close(editor);
            return true;
        }, 2000));

        steps.add(new TimedStep("release-after-failure", ctx -> {
            // Unsaved work is durable in the restored recovery file, so the copy may leave.
            if (!Files.isRegularFile(recoveryFile(server))) return false;
            return SlimeMapEdits.releaseUnused(MAP_ID);
        }, 2000));

        flow(context, steps, 0, 0);
    }

    /**
     * The multi-editor refusal: two members share the session, and the reset is refused before a
     * single byte moves — destroying shared work silently is exactly what the gate exists against.
     * 多人拒绝：两名成员共享会话，重置在任何字节移动之前被拒绝——悄悄毁掉共享工作正是这道门槛存在的意义。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_refused", tickLimit = 4000)
    public void resetIsRefusedWithMultipleEditors(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity first = fakePlayer(overworld, "ResetFirst");
        ServerPlayerEntity second = fakePlayer(overworld, "ResetSecond");
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            SlimeMapEdits.open(server, MAP_ID, first);
            SlimeMapEdits.open(server, MAP_ID, second);
            return true;
        }, 20));

        steps.add(new TimedStep("ready", ctx -> {
            var session = SlimeMapEdits.current(first);
            return session != null && session.ready();
        }, 2000));

        steps.add(new TimedStep("refused", ctx -> {
            CompletableFuture<Void> future = SlimeMapEdits.resetPublishedAsync(MAP_ID, first.getUuid());
            ctx.assertTrue(future.isCompletedExceptionally(),
                    "a reset with two editors in the session was accepted");
            ctx.assertTrue(!SlimeMapEdits.resetInFlight(MAP_ID), "the refused reset still entered the in-flight state");
            ctx.assertTrue(!Files.isRegularFile(recoveryFile(server)),
                    "the refused reset touched the recovery file");
            NbtCompound workspace = SlimeMapEdits.workspace(MAP_ID, first.getUuid());
            ctx.assertTrue(workspace.contains("resetError", NbtElement.STRING_TYPE)
                            && workspace.getString("resetError").contains("single-editor"),
                    "the gate refusal never reached the workspace mirror: " + workspace);
            // A stale refusal must not poison a later legitimate reset: the error clears when one starts.
            // 过期的拒绝绝不能毒害之后合法的重置：新的重置开始时错误被清除。
            SlimeMapEdits.close(second);
            CompletableFuture<Void> legitimate = SlimeMapEdits.resetPublishedAsync(MAP_ID, first.getUuid());
            ctx.assertTrue(!legitimate.isCompletedExceptionally(),
                    "the single-editor reset after the other editor left was still refused: " + failureDetail(legitimate));
            ctx.assertTrue(!SlimeMapEdits.workspace(MAP_ID, first.getUuid()).contains("resetError", NbtElement.STRING_TYPE),
                    "the error of the earlier refusal survived into the legitimate reset");
            SlimeMapEdits.close(first);
            return true;
        }, 40));

        flow(context, steps, 0, 0);
    }

    /**
     * The durability regression the idle pinning came from: an undecided recovery offer with no
     * newer edits releases the copy honestly — the file stays — while newer edits on top of it
     * keep the copy warm, because nothing can persist them without erasing the decision boundary.
     * 空闲钉住回归的来源：未决恢复且无更新编辑时副本诚实释放——文件保留——而其上的新编辑让副本保持
     * 温暖，因为没有任何地方能在不抹除决策边界的情况下持久化它们。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_release", tickLimit = 4000)
    public void releaseUnusedHonorsRecoveryDurability(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "ReleaseEditor");
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("ready-and-edit", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready()) return false;
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            long revision = SlimeMapEdits.configRevision(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 103.5), revision),
                    "the marker config write was refused");
            return true;
        }, 2000));

        steps.add(new TimedStep("close-persists", ctx -> {
            editor.teleport(overworld, overworld.getSpawnPos().getX() + 0.5, overworld.getSpawnPos().getY() + 1,
                    overworld.getSpawnPos().getZ() + 0.5, 0, 0);
            SlimeMapEdits.close(editor);
            return true;
        }, 20));

        steps.add(new TimedStep("release-after-close", ctx -> {
            if (!Files.isRegularFile(recoveryFile(server))) return false;
            // The recovery file appears with the atomic rename inside the draft write; the write records the
            // generation it made durable, and completes, a moment later on the IO thread. A release asked for in
            // between answers "keep polling" by contract (a draft write is in flight), so the one-shot assertion
            // below is made once that write has returned.
            // 恢复文件随草稿写入内部的原子重命名出现；写入要稍后才在 IO 线程上记下它已持久化的代际并完成。在这中间请求释放，
            // 按约定会回答“继续轮询”（草稿写入在途），所以下面这次一次性断言要等该写入返回之后再做。
            awaitDraftIo();
            ctx.assertTrue(SlimeMapEdits.releaseUnused(MAP_ID),
                    "a copy whose newest edits are durable in the recovery file stayed resident");
            return true;
        }, 2000));

        flow(context, steps, 0, 0);
    }

    /**
     * The world moving by itself is no edit: block writes nobody made (scheduled ticks, block entities, chunk
     * post-processing, timed scene devices) leave the workspace clean and write no recovery copy when the editor
     * leaves; the editor's own block edit counts at once; with the environment running, natural changes count too.
     * 世界自己的变化不算编辑：无人做出的方块写入（计划刻、方块实体、区块后处理、定时场景装置）让工作区保持干净，编辑者
     * 离开时也不写恢复副本；编辑者自己的方块编辑立即计入；开启环境运行后，自然变化同样计入。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_world_drift", tickLimit = 8000)
    public void worldDriftAloneLeavesTheWorkspaceClean(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "DriftEditor");
        var drift = overworld.getSpawnPos().up(3);
        AtomicReference<CompletableFuture<Boolean>> saved = new AtomicReference<>();
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("drift", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready() || session.world() == null) return false;
            ServerWorld copy = session.world();
            copy.setBlockState(drift, net.minecraft.block.Blocks.REDSTONE_BLOCK.getDefaultState());
            copy.setBlockState(drift.east(), net.minecraft.block.Blocks.GLOWSTONE.getDefaultState());
            NbtCompound workspace = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            ctx.assertTrue(!workspace.getBoolean("unsaved") && !workspace.getBoolean("hasDraftChanges"),
                    "world-driven block writes counted as edits: " + workspace);
            return true;
        }, 2000));

        steps.add(new TimedStep("leave-clean", ctx -> {
            SlimeMapEdits.close(editor);
            awaitDraftIo();
            ctx.assertTrue(SlimeMapEdits.releaseUnused(MAP_ID), "a copy that only drifted stayed resident");
            awaitDraftIo();
            ctx.assertTrue(!Files.exists(recoveryFile(server)) && !Files.exists(draftFile(server)),
                    "leaving a drifted copy wrote a recovery copy or draft");
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 2000));

        steps.add(new TimedStep("own-edit", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready() || session.world() == null) return false;
            ServerWorld copy = session.world();
            ctx.assertTrue(!SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("recovery"),
                    "a recovery offer came back for a copy that only drifted");
            editor.teleport(copy, drift.getX() + 0.5, drift.getY() + 2, drift.getZ() + 0.5, 0, 0);
            try (var scope = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.begin(editor)) {
                copy.setBlockState(drift.west(), net.minecraft.block.Blocks.DIAMOND_BLOCK.getDefaultState());
            }
            ctx.assertTrue(SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("unsaved"),
                    "the editor's own block edit did not count");
            saved.set(SlimeMapEdits.save(MAP_ID, editor));
            return true;
        }, 2000));

        steps.add(new TimedStep("simulated-drift", ctx -> {
            if (!saved.get().isDone()) return false;
            ctx.assertTrue(Boolean.TRUE.equals(saved.get().join()), "saving the editor's edit failed");
            ServerWorld copy = SlimeMapEdits.current(editor).world();
            ctx.assertTrue(!SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("unsaved"), "the save left edits unsaved");
            ctx.assertTrue(SlimeMapEdits.setSimulating(MAP_ID, true), "the environment would not start");
            copy.setBlockState(drift.north(), net.minecraft.block.Blocks.GOLD_BLOCK.getDefaultState());
            ctx.assertTrue(SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("unsaved"),
                    "a natural change with the environment running did not count");
            SlimeMapEdits.setSimulating(MAP_ID, false);
            editor.teleport(overworld, overworld.getSpawnPos().getX() + 0.5, overworld.getSpawnPos().getY() + 1,
                    overworld.getSpawnPos().getZ() + 0.5, 0, 0);
            purgeEditingState(server, editor);
            cleanDrafts(server);
            return true;
        }, 2000));

        flow(context, steps, 0, 0);
    }

    /**
     * A command the editor types counts as unsaved work whatever it changed, also when it wrote no block (an entity
     * summoned): the change would otherwise be dropped when the editor leaves without saving. A command that cannot
     * change a map (reading, messaging, moving, the editor's own tool toggle) leaves a saved workspace clean. A
     * command's block writes count, but stay out of the editor's personal undo list: "Discard my unsaved changes"
     * promises not to undo command changes. The environment is off throughout, so nothing else counts.
     * 编辑者输入的命令无论改动了什么都计为未保存工作，没有写方块时（召唤实体）也一样：否则编辑者不保存就离开时改动会被丢掉。
     * 不可能改动地图的命令（读取、发消息、移动、编辑器自己的工具开关）让已保存的工作区保持干净。命令的方块写入计入，但不进入
     * 编辑者的个人撤销列表：“丢弃我未保存的改动”承诺不撤销命令造成的改动。全程环境关闭，因此没有别的东西计入。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_typed_commands", tickLimit = 8000)
    public void typedCommandsCountWithoutEnteringThePersonalUndoList(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "CommandEditor");
        var stand = overworld.getSpawnPos().up(3);
        AtomicReference<CompletableFuture<Boolean>> saved = new AtomicReference<>();
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.clear(MAP_ID);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("command-without-block-write", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready() || session.world() == null) return false;
            ServerWorld copy = session.world();
            editor.teleport(copy, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0, 0);
            ctx.assertTrue(editor.getServerWorld() == copy, "the editor did not arrive in the editing copy");
            ctx.assertTrue(!SlimeMapEdits.simulating(MAP_ID), "the fixture copy runs its environment");
            ctx.assertTrue(!SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("unsaved"),
                    "the freshly opened copy already has unsaved work");
            // The fake editor is no operator; the hook keys on the source's entity, so a raised level still is "the
            // editor typed it". / 假编辑者不是管理员；钩子看的是命令源的实体，因此提升等级后仍是“编辑者输入的命令”。
            server.getCommandManager().executeWithPrefix(editor.getCommandSource().withLevel(2),
                    "summon minecraft:armor_stand ~ ~ ~");
            ctx.assertTrue(SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("unsaved"),
                    "a typed command that wrote no block did not count as unsaved work");
            saved.set(SlimeMapEdits.save(MAP_ID, editor));
            return true;
        }, 2000));

        steps.add(new TimedStep("neutral-command-and-setblock", ctx -> {
            if (!saved.get().isDone()) return false;
            ctx.assertTrue(Boolean.TRUE.equals(saved.get().join()), "saving the summoned entity failed");
            ServerWorld copy = SlimeMapEdits.current(editor).world();
            ctx.assertTrue(!SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("unsaved"), "the save left edits unsaved");

            server.getCommandManager().executeWithPrefix(editor.getCommandSource().withLevel(2), "list");
            ctx.assertTrue(!SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("unsaved"),
                    "a read-only command counted as unsaved work");
            for (String neutral : List.of("/TP @s ~ ~ ~", "teleport @s ~ ~ ~", "msg Someone hello", "seed", "locate structure minecraft:village",
                    "sparkdlc map edit", "/sparkdlc map edit on", "sparkdlc map edit off", "")) {
                ctx.assertTrue(!dev.caecorthus.sparkdlc.mapedit.MapNeutralCommands.mayChangeMap(neutral),
                        "a command that cannot change a map counts: '" + neutral + "'");
            }
            for (String changing : List.of("summon minecraft:armor_stand", "/kill @e[type=minecraft:armor_stand]",
                    "execute run tp @e ~ ~ ~", "setworldspawn", "sparkdlc map edit on now", "sparkdlc mapControl", "sparkdlc")) {
                ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapNeutralCommands.mayChangeMap(changing),
                        "a command that may change a map does not count: '" + changing + "'");
            }

            var block = stand.up(3);
            // /setblock refuses an unloaded position; the fake editor holds no chunk ticket, so load it this tick.
            // /setblock 拒绝未加载的位置；假编辑者不持有区块票据，因此在本 tick 内把它加载进来。
            copy.getWorldChunk(block);
            int mine = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.counts(MAP_ID, editor.getUuid()).mine();
            server.getCommandManager().executeWithPrefix(editor.getCommandSource().withLevel(2),
                    "setblock ~ ~3 ~ minecraft:diamond_block");
            ctx.assertTrue(copy.getBlockState(block).isOf(net.minecraft.block.Blocks.DIAMOND_BLOCK),
                    "the editor's /setblock did not place its block at " + block + ": " + copy.getBlockState(block));
            ctx.assertTrue(SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("unsaved"),
                    "the editor's /setblock did not count as unsaved work");
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.counts(MAP_ID, editor.getUuid()).mine() == mine,
                    "the editor's /setblock entered the personal undo list");
            // The same count does move for a block placed by hand, so the line above is no empty statement.
            // 亲手放置的方块会让同一个计数变化，因此上面那条断言不是空话。
            try (var scope = dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.begin(editor)) {
                copy.setBlockState(block.up(), net.minecraft.block.Blocks.GOLD_BLOCK.getDefaultState());
            }
            ctx.assertTrue(dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.counts(MAP_ID, editor.getUuid()).mine() == mine + 1,
                    "the editor's own block edit did not enter the personal undo list");

            editor.teleport(overworld, overworld.getSpawnPos().getX() + 0.5, overworld.getSpawnPos().getY() + 1,
                    overworld.getSpawnPos().getZ() + 0.5, 0, 0);
            purgeEditingState(server, editor);
            dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.clear(MAP_ID);
            cleanDrafts(server);
            return true;
        }, 2000));

        flow(context, steps, 0, 0);
    }

    /**
     * The undecided-recovery reset: an offered recovery is pending when the single editor resets.
     * The reset is NOT refused — the user asked to abandon the unpublished changes and the recovery
     * copy — and a successful run destroys both: no recovery file, no recovery offer in the
     * workspace, no edit anywhere, and a pristine commit record.
     * 未决恢复的重置：唯一编辑者重置时有恢复要约未决。重置不被拒绝——用户要求放弃未发布改动及
     * 恢复副本——成功运行把两者一并摧毁：没有恢复文件、工作区没有恢复要约、编辑无处可寻、
     * 以及纯净的提交记录。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_recsuccess", tickLimit = 8000)
    public void resetWithPendingRecoveryDestroysBothOnSuccess(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "RecoveryResetEditor");
        AtomicReference<CompletableFuture<Void>> reset = new AtomicReference<>();
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("edit-close-reopen", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready()) return false;
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            long revision = SlimeMapEdits.configRevision(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 104.5), revision),
                    "the marker config write was refused");
            SlimeMapEdits.close(editor);
            return true;
        }, 2000));

        steps.add(new TimedStep("release-copy", ctx -> {
            // A rejoin while the copy is still resident continues the live session — the recovery
            // offer only surfaces on a cold load, so the copy must be released first. The write
            // is asynchronous, hence the file gate here.
            // 副本仍然驻留时的重入会延续活会话——恢复要约只在冷加载上出现，因此必须先释放副本。
            // 写入是异步的，故在此先等文件。
            if (!Files.isRegularFile(recoveryFile(server))) return false;
            return SlimeMapEdits.releaseUnused(MAP_ID);
        }, 2000));

        steps.add(new TimedStep("reopen-with-offer", ctx -> {
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("offer-pending", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready()) return false;
            NbtCompound workspace = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            if (!workspace.getBoolean("recovery")) return false;
            // A fresh edit on top of the undecided offer: the freeze must now embed the offer,
            // because overwriting it would destroy the rollback's restore target.
            // 未决要约之上的新编辑：冻结必须嵌入要约，因为覆盖它会毁掉回滚的恢复目标。
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            long revision = SlimeMapEdits.configRevision(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 105.5), revision),
                    "the on-top config write was refused");
            reset.set(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()));
            ctx.assertTrue(!reset.get().isCompletedExceptionally(),
                    "a reset with an undecided recovery was refused — it must abandon both instead: " + failureDetail(reset.get()));
            return true;
        }, 2000));

        steps.add(new TimedStep("reset-settled", ctx -> {
            CompletableFuture<Void> future = reset.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "the pending-recovery reset failed: " + failureDetail(future));
            return true;
        }, 2000));

        steps.add(new TimedStep("both-destroyed", ctx -> {
            if (!Files.isRegularFile(draftFile(server))) return false;
            ctx.assertTrue(!Files.isRegularFile(recoveryFile(server)),
                    "the recovery file survived a successful reset");
            NbtCompound workspace = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            ctx.assertTrue(!workspace.getBoolean("recovery"), "the recovery offer survived the reset");
            ctx.assertTrue(!workspace.getBoolean("hasDraftChanges"), "the reset session reports draft changes");
            ctx.assertTrue(Math.abs(markerOf(SlimeMapEdits.draftConfig(MAP_ID)) - BASELINE_SPAWN_X) < 1e-9,
                    "an offered edit survived the reset");
            SlimeMapEdits.close(editor);
            return true;
        }, 2000));

        flow(context, steps, 0, 0);
    }

    /**
     * The same pending offer with a doomed rebuild: the rollback must re-separate the embedded
     * offer — the recovery file becomes the ORIGINAL offer again (not the freeze), the in-memory
     * edit survives, and the workspace offers the recovery decision once more.
     * 同样的未决要约加上注定失败的重建：回滚必须把嵌入的要约重新分离——恢复文件变回原始要约
     * （而非冻结内容），内存中的编辑存活，工作区再次提供恢复决策。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_recfailure", tickLimit = 8000)
    public void resetWithPendingRecoveryRestoresOfferOnFailure(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "RecoveryFailEditor");
        AtomicReference<CompletableFuture<Void>> reset = new AtomicReference<>();
        AtomicReference<ServerWorld> originalCopy = new AtomicReference<>();
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("edit-close-reopen", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready()) return false;
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            long revision = SlimeMapEdits.configRevision(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 104.5), revision),
                    "the marker config write was refused");
            SlimeMapEdits.close(editor);
            return true;
        }, 2000));

        steps.add(new TimedStep("release-copy", ctx -> {
            // A rejoin while the copy is still resident continues the live session — the recovery
            // offer only surfaces on a cold load, so the copy must be released first. The write
            // is asynchronous, hence the file gate here.
            // 副本仍然驻留时的重入会延续活会话——恢复要约只在冷加载上出现，因此必须先释放副本。
            // 写入是异步的，故在此先等文件。
            if (!Files.isRegularFile(recoveryFile(server))) return false;
            return SlimeMapEdits.releaseUnused(MAP_ID);
        }, 2000));

        steps.add(new TimedStep("reopen-with-offer", ctx -> {
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("offer-pending-edit-corrupt", ctx -> {
            var session = SlimeMapEdits.current(editor);
            if (session == null || !session.ready()) return false;
            NbtCompound workspace = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            if (!workspace.getBoolean("recovery")) return false;
            originalCopy.set(session.world());
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            long revision = SlimeMapEdits.configRevision(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 105.5), revision),
                    "the on-top config write was refused");
            corruptTemplateDataVersion(server);
            reset.set(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()));
            return true;
        }, 2000));

        steps.add(new TimedStep("reset-failed", ctx -> {
            CompletableFuture<Void> future = reset.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(future.isCompletedExceptionally(), "a reset onto a foreign data version succeeded");
            return true;
        }, 2000));

        steps.add(new TimedStep("offer-restored", ctx -> {
            // The future settles only after the file rollback finished, so the offer must already
            // be back — as the ORIGINAL offer, never the freeze that embedded it.
            // future 只在文件回滚完成后结算，因此要约必须已经回归——作为原始要约，绝非嵌入它的冻结内容。
            if (!Files.isRegularFile(recoveryFile(server))) return false;
            NbtCompound restored;
            try (var input = Files.newInputStream(recoveryFile(server))) {
                restored = net.minecraft.nbt.NbtIo.readCompressed(input, net.minecraft.nbt.NbtSizeTracker.ofUnlimitedBytes());
            }
            ctx.assertTrue(!restored.contains("OfferedRecovery"),
                    "the rollback left the freeze in place instead of re-separating the offer");
            ctx.assertTrue(Math.abs(markerOf(restored.getCompound("Config")) - 104.5) < 1e-9,
                    "the restored recovery file is not the original offer: "
                            + restored.getCompound("Config").getCompound("MapVariables"));
            var session = SlimeMapEdits.current(editor);
            ctx.assertTrue(session != null && session.world() == originalCopy.get(),
                    "the session lost its pre-reset copy");
            ctx.assertTrue(Math.abs(markerOf(SlimeMapEdits.draftConfig(MAP_ID)) - 105.5) < 1e-9,
                    "the in-memory edit was lost although the reset failed: "
                            + SlimeMapEdits.draftConfig(MAP_ID).getCompound("MapVariables"));
            ctx.assertTrue(SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getBoolean("recovery"),
                    "the workspace no longer offers the recovery decision after the rollback");
            SlimeMapEdits.close(editor);
            return true;
        }, 2000));

        flow(context, steps, 0, 0);
    }

    // =============================================================================================
    // In-flight ownership and mid-reset departure
    // =============================================================================================

    /**
     * Parks the editing IO executor behind a latch. Everything the reset pipeline needs off the
     * server thread — the snapshot health check and the template preparation — queues behind the
     * blocker in FIFO order, so the transaction observably stays in flight for as long as the test
     * needs the window; opening the latch lets it finish. The blocker bounds its own wait, so even
     * an abandoned gate can never wedge the shared executor.
     * 用门闩把编辑 IO 执行器停住。重置管线在服务端线程之外需要的一切——快照健康检查与模板准备——
     * 按 FIFO 顺序排在阻塞任务之后，因此事务在测试需要的窗口内可观察地保持在途；打开门闩即可放行。
     * 阻塞任务自带等待上限，即使门闩被遗弃也绝不会卡死共享执行器。
     */
    private static final class ResetIoGate implements AutoCloseable {
        private final java.util.concurrent.CountDownLatch open = new java.util.concurrent.CountDownLatch(1);
        private boolean blocked;

        /** Queues the blocker on the editing IO executor; must run on the server thread after start(). */
        void block() {
            try {
                var field = SlimeMapEdits.class.getDeclaredField("io");
                field.setAccessible(true);
                var executor = (java.util.concurrent.ExecutorService) field.get(null);
                if (executor == null || executor.isShutdown()) return;
                executor.submit(() -> {
                    try {
                        open.await(120, java.util.concurrent.TimeUnit.SECONDS);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                });
                blocked = true;
            } catch (ReflectiveOperationException | RuntimeException failure) {
                blocked = false;
            }
        }

        boolean blocked() { return blocked; }

        @Override public void close() { open.countDown(); }
    }

    /** Publishes an unrelated map template next to the reset target's, byte-captured for isolation assertions. */
    private static Path writeWitnessTemplate(MinecraftServer server) throws Exception {
        String witnessId = "sparkdlc:resetwitness";
        ServerWorld overworld = server.getOverworld();
        var store = new SlimeTemplateStore(templateDir(server));
        var pos = overworld.getSpawnPos();
        var chunk = overworld.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        NbtCompound chunkTag = net.minecraft.world.ChunkSerializer.serialize(overworld, chunk);
        NbtCompound properties = server.getSaveProperties().cloneWorldNbt(overworld.getRegistryManager(), null);
        properties.put("GameRules", overworld.getGameRules().toNbt());
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", witnessId);
        metadata.putInt("DataVersion", net.minecraft.SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", properties);
        NbtCompound variables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(overworld).writeToNbt(variables, overworld.getRegistryManager());
        metadata.put("MapVariables", variables);
        writeTemplateEntries(store, witnessId, metadata, chunkTag, pos);
        return templateDir(server).resolve("resetwitness.sparkmap");
    }

    /**
     * In-flight ownership: while one editor's reset is running, a request carrying another UUID is
     * refused as an already-completed failure and interferes with nothing — the owner's future is
     * the identical object and the workspace keeps the operation id minted at admission — and the
     * frozen source copy refuses block edits. Once the IO latch opens, the original reset completes
     * normally: proof that the foreign request and the refusal noise did not fork, replace or
     * corrupt the operation. / 在途归属：一名编辑者的重置运行期间，携带另一个 UUID 的请求以即完成的
     * 失败被拒绝且不干扰任何事物——属主的 future 是同一对象，工作区保持准入时铸造的操作 ID——
     * 冻结的源副本拒绝方块编辑。IO 门闩放行后，原重置正常完成：证明外来请求与拒绝噪声没有分叉、
     * 替换或破坏这次操作。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_owner", tickLimit = 8000)
    public void resetInFlightRejectsForeignUuidAndFrozenEdits(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "ResetOwner");
        UUID foreignUuid = UUID.randomUUID();
        AtomicReference<CompletableFuture<Void>> reset = new AtomicReference<>();
        AtomicReference<ServerWorld> originalCopy = new AtomicReference<>();
        AtomicReference<String> operationId = new AtomicReference<>();
        ResetIoGate gate = new ResetIoGate();
        long[] revisionBefore = new long[1];
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("owner-fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("owner-ready", ctx -> {
            var session = SlimeMapEdits.current(editor);
            return session != null && session.ready() && session.world() != null;
        }, 2000));

        steps.add(new TimedStep("owner-edit-and-reset", ctx -> {
            var session = SlimeMapEdits.current(editor);
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 106.5), SlimeMapEdits.configRevision(MAP_ID)),
                    "the owner fixture config write was refused");
            revisionBefore[0] = SlimeMapEdits.configRevision(MAP_ID);
            ServerWorld copy = session.world();
            originalCopy.set(copy);
            editor.teleport(copy, 8.5, 80.0, -4.5, 133.0f, -21.0f);
            gate.block();
            ctx.assertTrue(gate.blocked(), "the IO gate fixture never engaged");
            reset.set(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()));
            ctx.assertTrue(!reset.get().isCompletedExceptionally(), "the owner's reset was refused at admission: " + failureDetail(reset.get()));
            ctx.assertTrue(SlimeMapEdits.resetInFlight(MAP_ID), "the accepted reset never entered the in-flight state");
            NbtCompound info = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            operationId.set(info.getString("resetId"));
            ctx.assertTrue(info.getBoolean("resetting") && !operationId.get().isEmpty(), "the in-flight reset carries no operation identity");
            return true;
        }, 40));

        steps.add(new TimedStep("owner-foreign-refused", ctx -> {
            ctx.assertTrue(SlimeMapEdits.resetInFlight(MAP_ID), "the reset already settled before the foreign probe");
            ctx.assertTrue(!reset.get().isDone(), "the reset future completed before the foreign probe — the IO gate did not hold");
            CompletableFuture<Void> foreign = SlimeMapEdits.resetPublishedAsync(MAP_ID, foreignUuid);
            ctx.assertTrue(foreign.isCompletedExceptionally(), "a foreign UUID hijacked the in-flight reset");
            ctx.assertTrue(failureDetail(foreign).contains("Another editor owns"),
                    "the foreign refusal does not name the real owner: " + failureDetail(foreign));
            ctx.assertTrue(foreign != reset.get(), "the foreign request was handed the owner's future");
            ctx.assertTrue(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()) == reset.get(),
                    "the owner's duplicate request forked or replaced the in-flight operation");
            NbtCompound info = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            ctx.assertTrue(info.getBoolean("resetting") && info.getString("resetId").equals(operationId.get()),
                    "the foreign request replaced the operation identity");
            ctx.assertTrue(!info.contains("resetError", NbtElement.STRING_TYPE),
                    "the foreign request leaked an error into the owner's workspace");
            ServerWorld copy = originalCopy.get();
            ctx.assertTrue(!copy.setBlockState(copy.getSpawnPos().up(), net.minecraft.block.Blocks.DIAMOND_BLOCK.getDefaultState()),
                    "the frozen reset source accepted a conflicting block edit");
            gate.close();
            return true;
        }, 2000));

        steps.add(new TimedStep("owner-settled", ctx -> {
            if (!reset.get().isDone()) return false;
            ctx.assertTrue(!reset.get().isCompletedExceptionally(),
                    "the owner's reset failed after the foreign refusal: " + failureDetail(reset.get()));
            NbtCompound info = SlimeMapEdits.workspace(MAP_ID, editor.getUuid());
            ctx.assertTrue(!info.getBoolean("resetting") && info.getString("resetId").equals(operationId.get())
                            && info.getString("resetPhase").equals("complete"),
                    "the operation identity did not survive to completion");
            var session = SlimeMapEdits.current(editor);
            ctx.assertTrue(session != null && session.world() != null && session.world() != originalCopy.get(),
                    "the copy was not rebuilt after the undisturbed reset");
            ctx.assertTrue(SlimeMapEdits.configRevision(MAP_ID) > revisionBefore[0],
                    "the revision did not advance after the undisturbed reset");
            ctx.assertTrue(Math.abs(markerOf(SlimeMapEdits.draftConfig(MAP_ID)) - BASELINE_SPAWN_X) < 1e-9,
                    "the reset edit survived although nothing interfered with the transaction");
            editor.teleport(overworld, overworld.getSpawnPos().getX() + 0.5, overworld.getSpawnPos().getY() + 1,
                    overworld.getSpawnPos().getZ() + 0.5, 0, 0);
            purgeEditingState(server, editor);
            return true;
        }, 4000));

        flow(context, steps, 0, 0);
    }

    /**
     * Mid-transaction departure: the only editor leaves the copy and closes the membership while
     * the reset is parked in its snapshot/preparation window. The transaction must still settle —
     * the reset cannot be abandoned half-committed just because its owner walked away — the
     * session's copy must become releasable afterwards, and neither the reset map's published
     * template nor an unrelated template may gain or lose a single byte in the process.
     * 事务中途离开：唯一编辑者在重置停在快照/准备窗口时离开副本并退出成员关系。事务仍必须终结——
     * 不能因为属主离开就把重置遗弃在半提交状态——会话副本此后必须变得可释放，且重置地图的已发布
     * 模板与一张无关模板在此过程中都不得增减一个字节。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapedit_reset_depart", tickLimit = 8000)
    public void editorDepartureDuringResetStillSettlesAndReleases(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld overworld = server.getOverworld();
        ServerPlayerEntity editor = fakePlayer(overworld, "ResetDeparting");
        AtomicReference<CompletableFuture<Void>> reset = new AtomicReference<>();
        AtomicReference<byte[]> targetBefore = new AtomicReference<>();
        AtomicReference<byte[]> witnessBefore = new AtomicReference<>();
        ResetIoGate gate = new ResetIoGate();
        List<TimedStep> steps = new ArrayList<>();

        steps.add(new TimedStep("depart-fixture", ctx -> {
            purgeEditingState(server);
            writeOverworldTemplate(server);
            cleanDrafts(server);
            Path witness = writeWitnessTemplate(server);
            ctx.assertTrue(Files.isRegularFile(witness), "the witness template was not written");
            targetBefore.set(Files.readAllBytes(templateDir(server).resolve("overworld.sparkmap")));
            witnessBefore.set(Files.readAllBytes(witness));
            SlimeMapEdits.open(server, MAP_ID, editor);
            return true;
        }, 20));

        steps.add(new TimedStep("depart-ready", ctx -> {
            var session = SlimeMapEdits.current(editor);
            return session != null && session.ready() && session.world() != null;
        }, 2000));

        steps.add(new TimedStep("depart-request", ctx -> {
            NbtCompound config = SlimeMapEdits.draftConfig(MAP_ID);
            ctx.assertTrue(SlimeMapEdits.writeConfig(MAP_ID, editedConfig(config, 108.5), SlimeMapEdits.configRevision(MAP_ID)),
                    "the departing editor's fixture edit was refused");
            ServerWorld copy = SlimeMapEdits.current(editor).world();
            editor.teleport(copy, 8.5, 80.0, -4.5, 133.0f, -21.0f);
            gate.block();
            ctx.assertTrue(gate.blocked(), "the IO gate fixture never engaged");
            reset.set(SlimeMapEdits.resetPublishedAsync(MAP_ID, editor.getUuid()));
            ctx.assertTrue(!reset.get().isCompletedExceptionally(), "the departing editor's reset was refused at admission: " + failureDetail(reset.get()));
            ctx.assertTrue(SlimeMapEdits.resetInFlight(MAP_ID), "the accepted reset never entered the in-flight state");
            return true;
        }, 40));

        steps.add(new TimedStep("depart-parked", ctx -> {
            String phase = SlimeMapEdits.workspace(MAP_ID, editor.getUuid()).getString("resetPhase");
            ctx.assertTrue(!"complete".equals(phase) && !"failed".equals(phase),
                    "the reset settled before the editor left although the IO executor is parked");
            editor.teleport(overworld, overworld.getSpawnPos().getX() + 0.5, overworld.getSpawnPos().getY() + 1,
                    overworld.getSpawnPos().getZ() + 0.5, 0, 0);
            SlimeMapEdits.close(editor);
            ctx.assertTrue(SlimeMapEdits.current(editor) == null, "the close left the membership behind");
            ctx.assertTrue(SlimeMapEdits.resetInFlight(MAP_ID), "the editor's departure cancelled the in-flight reset");
            ctx.assertTrue(!reset.get().isDone(), "the reset settled in the same tick as the departure");
            gate.close();
            return true;
        }, 2000));

        steps.add(new TimedStep("depart-settled", ctx -> {
            if (!reset.get().isDone()) return false;
            ctx.assertTrue(!SlimeMapEdits.resetInFlight(MAP_ID), "the workspace still shows the departed reset in flight");
            // Either settlement is a legal transactional outcome — success commits, failure rolls
            // back — what must never happen is the future staying pending forever.
            // 两种终结都是合法的事务结果——成功即提交，失败即回滚——绝不能发生的是 future 永远悬而未决。
            return true;
        }, 4000));

        steps.add(new TimedStep("depart-releasable", ctx -> SlimeMapEdits.releaseUnused(MAP_ID), 2000));

        steps.add(new TimedStep("depart-isolation", ctx -> {
            ctx.assertTrue(SlimeMapEdits.releaseUnused(MAP_ID), "the settled session still blocks release");
            Path witness = templateDir(server).resolve("resetwitness.sparkmap");
            ctx.assertTrue(Files.isRegularFile(witness), "the unrelated template vanished during the reset");
            ctx.assertTrue(java.util.Arrays.equals(witnessBefore.get(), Files.readAllBytes(witness)),
                    "the unrelated template changed during the reset");
            ctx.assertTrue(java.util.Arrays.equals(targetBefore.get(), Files.readAllBytes(templateDir(server).resolve("overworld.sparkmap"))),
                    "the published template of the reset map itself changed — a reset must rebuild, never rewrite");
            Files.deleteIfExists(witness);
            purgeEditingState(server);
            return true;
        }, 60));

        flow(context, steps, 0, 0);
    }
}
