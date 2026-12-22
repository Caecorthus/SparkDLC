package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkSerializer;
import net.minecraft.world.World;

/**
 * Isolated verification of the prepared-editor and retired-copy API of {@link NativeSlimeWorld}:
 * the byte-level preparation completes off the server thread, the constructed copy boots frozen,
 * the commit-order activation works, and retirement closes the native world on the server thread
 * while the directory deletion lands in the background. Never deployed into a user's map save.
 * {@link NativeSlimeWorld} 预准备编辑副本与退役副本 API 的隔离验证：字节级准备在服务端线程之外完成，
 * 构建出的副本以冻结态启动，提交顺序的激活生效，退役在服务端线程关闭原生世界而目录删除落在后台。
 * 绝不部署进用户地图存档。
 */
public final class NativeSlimeRetirementGameTest implements FabricGameTest {
    private static final Queue<Runnable> END_WORK = new ArrayDeque<>();
    static {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Runnable action;
            while ((action = END_WORK.poll()) != null) action.run();
        });
    }

    private static <T> CompletableFuture<T> atEnd(Callable<T> action) {
        CompletableFuture<T> result = new CompletableFuture<>();
        END_WORK.add(() -> {
            try { result.complete(action.call()); }
            catch (Throwable failure) { result.completeExceptionally(failure); }
        });
        return result;
    }

    private static ExecutorService ioExecutor() {
        return Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "native-slime-retirement-test-io");
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Publishes one minimal chest template of {@code mapId} into a fresh temporary store. */
    private static SlimeTemplateStore publishTemplate(TestContext context, Path root, String mapId) throws Exception {
        ServerWorld source = context.getWorld();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));
        source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
        ((ChestBlockEntity) source.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.DIAMOND, 7));
        var chunk = source.getChunk(chestPos);
        NbtCompound chunkTag = ChunkSerializer.serialize(source, chunk);
        NbtCompound properties = source.getServer().getSaveProperties().cloneWorldNbt(source.getRegistryManager(), null);
        properties.putLong("Time", 1234);
        properties.putLong("DayTime", 6000);
        properties.putByte("Difficulty", (byte) 3);
        properties.put("GameRules", source.getGameRules().toNbt());
        properties.getCompound("GameRules").putString("doMobSpawning", "true");
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", properties);
        NbtCompound areas = new NbtCompound(), enhancements = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(source).writeToNbt(areas, source.getRegistryManager());
        MapEnhancementsWorldComponent.KEY.get(source).writeToNbt(enhancements, source.getRegistryManager());
        metadata.put("MapVariables", areas);
        metadata.put("MapEnhancements", enhancements);
        var store = new SlimeTemplateStore(root.resolve("templates"));
        try (var writer = store.begin(mapId)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put(SlimeChunkIo.entry("region", chunk.getPos()), SlimeNbt.encode(chunkTag));
            writer.publish();
        }
        return store;
    }

    private static boolean archiveClosed(SlimeTemplateStore.Archive archive) {
        try {
            archive.entries();
            return false;
        } catch (IllegalStateException closed) {
            return true;
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 1200)
    public void preparedEditorBootsFrozenAndRetiresInTheBackground(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));
        Path root = Files.createTempDirectory("sparkdlc-native-prepared-");
        var store = publishTemplate(context, root, mapId);
        ExecutorService io = ioExecutor();
        RegistryKey<World> logicalKey = source.getRegistryKey();
        CompletableFuture<NativeSlimeWorld.PreparedEditor> prepared = atEnd(() ->
                NativeSlimeWorld.prepareEditor(server, logicalKey, store.open(mapId), io).join());
        // The preparation itself runs off the server thread; 20 ticks is orders of magnitude more
        // than the tiny metadata decode and directory creation need even on a busy disk.
        context.waitAndRun(20, () -> {
            context.assertTrue(prepared.isDone() && !prepared.isCompletedExceptionally(),
                    "editor preparation did not finish off the server thread");
            NativeSlimeWorld.PreparedEditor preparation = prepared.join();
            context.assertTrue(Files.isRegularFile(preparation.directory().resolve(".sparkdlc-slime-owned")),
                    "prepared directory misses its ownership marker");
            context.assertTrue(mapId.equals(preparation.metadata().getString("MapId")),
                    "prepared metadata lost the map identity");
            context.assertTrue(preparation.revision() != null && !preparation.revision().isEmpty(),
                    "prepared revision must survive consumption");
            CompletableFuture<NativeSlimeWorld> created = atEnd(() ->
                    NativeSlimeWorld.createPreparedEditor(server, preparation));
            context.waitAndRun(2, () -> verifyFrozenThenRetire(context, server, io, created, chestPos, source));
        });
    }

    private static void verifyFrozenThenRetire(TestContext context, MinecraftServer server, ExecutorService io,
                                               CompletableFuture<NativeSlimeWorld> created, BlockPos chestPos, ServerWorld source) {
        context.assertTrue(created.isDone() && !created.isCompletedExceptionally(), "prepared editor world was not created");
        NativeSlimeWorld instance = created.join();
        ServerWorld world = instance.world();
        RegistryKey<World> runtimeKey = world.getRegistryKey();
        context.assertTrue(instance.frozen(), "prepared editor must boot frozen");
        context.assertTrue(world.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL,
                "the editor inherited a hard template's difficulty");
        context.assertTrue(instance.editor(), "prepared copy must be an editor copy");
        context.assertTrue(!instance.simulating(), "prepared copy must carry no simulation profile");
        context.assertTrue(server.getWorld(runtimeKey) == world, "prepared copy is not registered with the server");
        context.assertTrue(world.getBlockState(chestPos).isOf(Blocks.CHEST), "prepared copy lost the template blocks");
        long frozenTime = world.getTime();
        context.waitAndRun(5, () -> {
            context.assertTrue(world.getTime() == frozenTime, "frozen prepared copy advanced its clock");
            // The commit-order activation the reset pipeline performs: activate, then apply the
            // session's simulation profile.
            CompletableFuture<Boolean> activated = atEnd(() -> {
                instance.activate();
                instance.setSimulating(true);
                context.assertTrue(world.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL
                                && !world.spawnEntity(new net.minecraft.entity.mob.ZombieEntity(world)),
                        "full simulation allowed monsters in the editor");
                instance.setSimulating(false);
                return null;
            });
            context.waitAndRun(6, () -> {
                activated.join();
                context.assertTrue(!instance.frozen(), "commit-order activation did not unfreeze the copy");
                context.assertTrue(world.getTime() > frozenTime, "activated editor copy did not resume its clock");
                CompletableFuture<CompletableFuture<Void>> retired = atEnd(() -> instance.closeRetired(io));
                context.waitAndRun(2, () -> {
                    context.assertTrue(retired.isDone() && !retired.isCompletedExceptionally(), "closeRetired did not start");
                    CompletableFuture<Void> deletion = retired.join();
                    context.assertTrue(server.getWorld(runtimeKey) == null, "retired copy is still registered with the server");
                    context.assertTrue(NativeSlimeWorld.find(world) == null, "retired copy still answers as a live Slime instance");
                    context.assertTrue(instance.closeTimings() != null, "closeRetired recorded no server-thread timings");
                    context.assertTrue(instance.closeTimings().nativeCloseNanos() >= 0, "native close timing must be measurable");
                    Path directory = instance.directory();
                    context.waitAndRun(20, () -> {
                        context.assertTrue(deletion.isDone() && !deletion.isCompletedExceptionally(),
                                "the background directory deletion never settled");
                        context.assertTrue(!Files.exists(directory), "the retired copy directory survived its deletion");
                        context.assertTrue(source.getBlockState(chestPos).isOf(Blocks.CHEST),
                                "retiring a copy touched the source world");
                        io.shutdown();
                        context.complete();
                    });
                });
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 600)
    public void abandonedPreparationReleasesArchiveAndDirectory(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        String mapId = source.getRegistryKey().getValue().toString();
        Path root = Files.createTempDirectory("sparkdlc-native-abandon-");
        var store = publishTemplate(context, root, mapId);
        ExecutorService io = ioExecutor();
        SlimeTemplateStore.Archive archive = store.open(mapId);
        CompletableFuture<NativeSlimeWorld.PreparedEditor> prepared = atEnd(() ->
                NativeSlimeWorld.prepareEditor(server, source.getRegistryKey(), archive, io).join());
        context.waitAndRun(20, () -> {
            context.assertTrue(prepared.isDone() && !prepared.isCompletedExceptionally(), "preparation never finished");
            NativeSlimeWorld.PreparedEditor preparation = prepared.join();
            Path directory = preparation.directory();
            preparation.close();
            context.assertTrue(archiveClosed(archive), "abandoning a preparation did not release its archive");
            context.assertTrue(!Files.exists(directory), "abandoning a preparation left its directory behind");
            preparation.close();
            CompletableFuture<Boolean> rejected = atEnd(() -> {
                try {
                    NativeSlimeWorld.createPreparedEditor(server, preparation);
                    return false;
                } catch (IOException expected) {
                    return true;
                }
            });
            context.waitAndRun(2, () -> {
                context.assertTrue(Boolean.TRUE.equals(rejected.join()),
                        "a closed preparation must not construct a world");
                io.shutdown();
                context.complete();
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 600)
    public void preparationRejectsIdentityMismatchAndClosesTheArchive(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        MinecraftServer server = source.getServer();
        Path root = Files.createTempDirectory("sparkdlc-native-mismatch-");
        // The container carries a foreign identity, so the preparation must fail before any
        // Minecraft object is involved and must close the archive it owns from the call on.
        var store = publishTemplate(context, root, "sparkdlc:wrongmap_identity");
        ExecutorService io = ioExecutor();
        SlimeTemplateStore.Archive archive = store.open("sparkdlc:wrongmap_identity");
        CompletableFuture<Throwable> outcome = new CompletableFuture<>();
        CompletableFuture<Boolean> started = atEnd(() -> {
            NativeSlimeWorld.prepareEditor(server, source.getRegistryKey(), archive, io)
                    .whenComplete((preparation, failure) -> outcome.complete(failure));
            return null;
        });
        context.waitAndRun(20, () -> {
            started.join();
            context.assertTrue(outcome.isDone(), "the mismatched preparation never settled");
            context.assertTrue(outcome.join() != null, "a foreign-identity template must fail the preparation");
            context.assertTrue(archiveClosed(archive), "a failed preparation did not close the archive it owned");
            io.shutdown();
            context.complete();
        });
    }
}
