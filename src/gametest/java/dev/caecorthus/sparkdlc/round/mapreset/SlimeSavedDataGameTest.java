package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeWorldData;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.block.Blocks;
import net.minecraft.component.type.MapIdComponent;
import net.minecraft.item.map.MapState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.nbt.scanner.NbtCollector;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkSerializer;
import net.minecraft.world.IdCountsState;
import net.minecraft.world.PersistentStateManager;
import net.minecraft.world.World;

/**
 * Real-path verification of the in-memory saved-data bridge: template assets are mounted through
 * {@link SlimeWorldData#attach}, then the genuine vanilla/mod IO paths — a fresh
 * {@link PersistentStateManager} reading {@code File.exists}, {@link NbtIo} path IO and the
 * world map-state indirection — must observe memory only, with the instance {@code data}
 * directory never materializing a single file. Temporary, isolated: never touches a user save.
 */
public final class SlimeSavedDataGameTest implements FabricGameTest {
    // Independent queue on a distinct batch of tests: never shares END_WORK with the
    // overworld-preparation tests in SlimeNativeStorageGameTest.
    private static final Queue<Runnable> SAVE_DATA_WORK = new ArrayDeque<>();
    static {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Runnable action;
            while ((action = SAVE_DATA_WORK.poll()) != null) action.run();
        });
    }

    private static <T> CompletableFuture<T> atEnd(Callable<T> action) {
        CompletableFuture<T> result = new CompletableFuture<>();
        SAVE_DATA_WORK.add(() -> {
            try {
                result.complete(action.call());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result;
    }

    // ---------------------------------------------------------------------------------------------
    // Fixtures
    // ---------------------------------------------------------------------------------------------

    /** Vanilla compressed persistent-state file shape: gzip of {data:..., DataVersion:n}. */
    private static byte[] compressedState(NbtCompound data) throws IOException {
        NbtCompound root = new NbtCompound();
        root.put("data", data);
        NbtHelper.putDataVersion(root);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        NbtIo.writeCompressed(root, out);
        return out.toByteArray();
    }

    private static NbtCompound assetPaths(String[][] pairs) {
        NbtCompound paths = new NbtCompound();
        for (String[] pair : pairs) {
            paths.putString(pair[0], pair[1]);
        }
        return paths;
    }

    /** Writes a template whose only meaningful asset is {@code idcounts.dat} holding map id 5. */
    private static SlimeTemplateStore.Published publishIdCounts(SlimeTemplateStore store, String mapId)
            throws IOException {
        NbtCompound idCounts = new NbtCompound();
        idCounts.putInt("map", 5);
        try (var writer = store.begin(mapId)) {
            writer.put("assets/data/idcounts.dat", compressedState(idCounts));
            writer.put("metadata.nbt", SlimeNbt.encode(new NbtCompound()));
            return writer.publish();
        }
    }

    private static int readNextMapId(PersistentStateManager manager) {
        IdCountsState state = manager.getOrCreate(IdCountsState.getPersistentStateType(), "idcounts");
        return state.increaseAndGetMapId().id() - 1;
    }

    private static boolean anyFileUnder(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return false;
        }
        try (var paths = Files.walk(directory)) {
            return paths.anyMatch(path -> Files.isRegularFile(path)
                    && !path.getFileName().toString().equals(".sparkdlc-slime-owned"));
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 1+2. PersistentStateManager reads and writes through memory; nothing touches disk
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void persistentStateManagerReadsAndWritesInMemoryOnly(TestContext context) throws Exception {
        ServerWorld serverWorld = context.getWorld();
        Path root = Files.createTempDirectory("sparkdlc-saved-data-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        publishIdCounts(store, "memory-data");
        Path worldDir = root.resolve("instance-a");
        Path dataDir = worldDir.resolve("data");

        SlimeTemplateStore.Archive baseline = store.open("memory-data");
        SlimeWorldData.Storage lease = SlimeWorldData.attach(worldDir, baseline,
                assetPaths(new String[][]{{"assets/data/idcounts.dat", "data/idcounts.dat"}}));

        // 1. Before mounting, no data file exists anywhere; a fresh manager pointed at the
        //    instance data directory reads the template through the File.exists probe hook.
        context.assertTrue(!Files.exists(dataDir), "data directory exists before any IO");
        PersistentStateManager manager = new PersistentStateManager(dataDir.toFile(),
                serverWorld.getServer().getDataFixer(), serverWorld.getRegistryManager());
        IdCountsState state = manager.getOrCreate(IdCountsState.getPersistentStateType(), "idcounts");
        MapIdComponent first = state.increaseAndGetMapId();
        context.assertTrue(first.id() == 6, "memory mount did not restore the template id count, got " + first.id());
        context.assertTrue(!anyFileUnder(worldDir), "the manager materialized files inside the instance");

        // 2. Saving writes instance memory only; a fresh manager observes the update, while the
        //    template baseline keeps the original bytes and disk stays empty.
        manager.save();
        PersistentStateManager reloaded = new PersistentStateManager(dataDir.toFile(),
                serverWorld.getServer().getDataFixer(), serverWorld.getRegistryManager());
        IdCountsState reloadedState = reloaded.getOrCreate(IdCountsState.getPersistentStateType(), "idcounts");
        MapIdComponent second = reloadedState.increaseAndGetMapId();
        context.assertTrue(second.id() == 7, "instance memory did not keep the saved id count, got " + second.id());
        context.assertTrue(!anyFileUnder(worldDir), "saving the manager wrote real files");

        try (SlimeTemplateStore.Archive archive = store.open("memory-data")) {
            NbtCompound templateRoot = NbtIo.readCompressed(
                    new java.io.ByteArrayInputStream(archive.read("assets/data/idcounts.dat")),
                    NbtSizeTracker.ofUnlimitedBytes());
            context.assertTrue(templateRoot.getCompound("data").getInt("map") == 5,
                    "the immutable template changed while instances wrote memory");
        }

        // 3. Raw NbtIo path IO is memory-backed in both directions, including scanning.
        Path randoms = dataDir.resolve("random_sequences.dat");
        NbtCompound randomsTag = new NbtCompound();
        randomsTag.putInt("seed", 4242);
        NbtIo.writeCompressed(randomsTag, randoms);
        context.assertTrue(!Files.exists(randoms), "path write materialized a file");
        NbtCompound readBack = NbtIo.readCompressed(randoms, NbtSizeTracker.ofUnlimitedBytes());
        context.assertTrue(readBack != null && readBack.getInt("seed") == 4242,
                "path read did not observe memory bytes");
        NbtCollector collector = new NbtCollector();
        NbtIo.scanCompressed(randoms, collector, NbtSizeTracker.ofUnlimitedBytes());
        context.assertTrue(collector.getRoot() instanceof NbtCompound scanned && scanned.getInt("seed") == 4242,
                "path scan did not observe memory bytes");
        NbtIo.write(randomsTag, dataDir.resolve("plain.dat"));
        NbtCompound plainBack = NbtIo.read(dataDir.resolve("plain.dat"));
        context.assertTrue(plainBack != null && plainBack.getInt("seed") == 4242,
                "plain path IO did not round trip through memory");
        context.assertTrue(!anyFileUnder(worldDir), "path IO wrote real files");
        lease.close();
        baseline.close();
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // 4. A closed lease rejects late IO and cannot pollute a successor lease
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void closedLeaseRejectsLateIoAndSuccessorsStayClean(TestContext context) throws Exception {
        ServerWorld serverWorld = context.getWorld();
        Path root = Files.createTempDirectory("sparkdlc-saved-data-close-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        publishIdCounts(store, "memory-close");
        Path worldDir = root.resolve("instance-b");
        Path dataDir = worldDir.resolve("data");

        SlimeTemplateStore.Archive firstBaseline = store.open("memory-close");
        SlimeWorldData.Storage leaseOne = SlimeWorldData.attach(worldDir, firstBaseline,
                assetPaths(new String[][]{{"assets/data/idcounts.dat", "data/idcounts.dat"}}));
        PersistentStateManager staleManager = new PersistentStateManager(dataDir.toFile(),
                serverWorld.getServer().getDataFixer(), serverWorld.getRegistryManager());
        // Bind the manager while the lease is alive.
        staleManager.getOrCreate(IdCountsState.getPersistentStateType(), "idcounts");
        leaseOne.close();
        leaseOne.close(); // idempotent
        firstBaseline.close();

        // Late direct writes fail loudly.
        boolean writeFailed = false;
        try {
            leaseOne.write("idcounts.dat", new byte[]{1});
        } catch (IOException expected) {
            writeFailed = true;
        }
        context.assertTrue(writeFailed, "a released lease accepted direct writes");

        // Late reads through a stale manager fail instead of falling back to disk.
        boolean readFailed = false;
        try {
            staleManager.readNbt("idcounts", net.minecraft.datafixer.DataFixTypes.SAVED_DATA_MAP_INDEX,
                    SharedConstants.getGameVersion().getSaveVersion().getId());
        } catch (IOException expected) {
            readFailed = true;
        }
        context.assertTrue(readFailed, "a manager bound to a released lease still reads");

        // The late save must not recreate the directory or write anything.
        staleManager.getOrCreate(IdCountsState.getPersistentStateType(), "idcounts").increaseAndGetMapId();
        staleManager.save();
        context.assertTrue(!anyFileUnder(worldDir), "a stale manager recreated instance files");

        // A successor lease on the same directory starts clean from the original template bytes:
        // nothing the dead manager attempted can leak through.
        SlimeTemplateStore.Archive nextBaseline = store.open("memory-close");
        SlimeWorldData.Storage leaseTwo = SlimeWorldData.attach(worldDir, nextBaseline,
                assetPaths(new String[][]{{"assets/data/idcounts.dat", "data/idcounts.dat"}}));
        PersistentStateManager freshManager = new PersistentStateManager(dataDir.toFile(),
                serverWorld.getServer().getDataFixer(), serverWorld.getRegistryManager());
        IdCountsState fresh = freshManager.getOrCreate(IdCountsState.getPersistentStateType(), "idcounts");
        MapIdComponent next = fresh.increaseAndGetMapId();
        context.assertTrue(next.id() == 6,
                "the successor lease inherited writes from a dead manager, got " + next.id());
        leaseTwo.close();
        nextBaseline.close();
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // 5. A real NativeSlimeWorld: instance map state never touches the overworld, and the private
    //    directory is reclaimed on close
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 1200)
    public void nativeWorldMapStateAndDataStayInstanceLocal(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        BlockPos marker = context.getAbsolutePos(new BlockPos(1, 2, 1));
        source.setBlockState(marker, Blocks.CHEST.getDefaultState());
        var chunk = source.getChunk(marker);
        NbtCompound chunkTag = ChunkSerializer.serialize(source, chunk);
        NbtCompound properties = source.getServer().getSaveProperties()
                .cloneWorldNbt(source.getRegistryManager(), null);
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", source.getRegistryKey().getValue().toString());
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", properties);
        metadata.put("AssetPaths", assetPaths(new String[][]{{"assets/data/idcounts.dat", "data/idcounts.dat"}}));
        Path root = Files.createTempDirectory("sparkdlc-saved-data-world-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        NbtCompound idCounts = new NbtCompound();
        idCounts.putInt("map", 5);
        try (var writer = store.begin(source.getRegistryKey().getValue().toString())) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put("assets/data/idcounts.dat", compressedState(idCounts));
            writer.put(SlimeChunkIo.entry("region", chunk.getPos()), SlimeNbt.encode(chunkTag));
            writer.publish();
        }

        // Overworld reference state before the runtime exists.
        ServerWorld overworld = source.getServer().getOverworld();
        IdCountsState overworldCounts = overworld.getPersistentStateManager()
                .getOrCreate(IdCountsState.getPersistentStateType(), "idcounts");
        NbtCompound overworldBefore = overworldCounts.writeNbt(new NbtCompound(), source.getRegistryManager()).copy();
        boolean overworldUsesOwnManager = overworld != source;

        CompletableFuture<NativeSlimeWorld> created = atEnd(() ->
                NativeSlimeWorld.create(source.getServer(), source.getRegistryKey(),
                        store.open(source.getRegistryKey().getValue().toString())));
        context.waitAndRun(2, () -> {
            NativeSlimeWorld instance = created.join();
            ServerWorld runtime = instance.world();

            // The runtime's own manager reads the template count (5), never the overworld one.
            MapIdComponent next = runtime.increaseAndGetMapId();
            context.assertTrue(next.id() == 6,
                    "runtime map ids did not come from the template idcounts, got " + next.id());

            // getMapState/putMapState round trip inside the instance without touching the overworld.
            MapState mapState = MapState.of((byte) 1, false, runtime.getRegistryKey());
            runtime.putMapState(next, mapState);
            MapState fetched = runtime.getMapState(next);
            context.assertTrue(fetched != null, "instance map state did not round trip");

            IdCountsState overworldAfter = overworld.getPersistentStateManager()
                    .getOrCreate(IdCountsState.getPersistentStateType(), "idcounts");
            NbtCompound overworldAfterTag = overworldAfter.writeNbt(new NbtCompound(), source.getRegistryManager());
            context.assertTrue(overworldBefore.equals(overworldAfterTag),
                    "the overworld idcounts changed while a runtime allocated map ids");
            if (overworldUsesOwnManager) {
                context.assertTrue(overworld.getMapState(next) == null,
                        "instance map state leaked into the overworld");
            }
            boolean instanceFilesPresent;
            try {
                instanceFilesPresent = anyFileUnder(instance.directory());
            } catch (IOException failure) {
                throw new RuntimeException(failure);
            }
            context.assertTrue(!instanceFilesPresent,
                    "the runtime instance wrote real files into its private directory");

            CompletableFuture<Boolean> closed = atEnd(() -> {
                boolean writeFailed = false;
                try {
                    instance.close();
                } catch (IOException failure) {
                    throw new RuntimeException(failure);
                }
                try {
                    instance.savedData().write("idcounts.dat", new byte[]{1});
                } catch (IOException expected) {
                    writeFailed = true;
                }
                return writeFailed;
            });
            context.waitAndRun(2, () -> {
                context.assertTrue(closed.join(), "the instance storage accepted writes after close");
                context.assertTrue(!Files.exists(instance.directory()),
                        "the private instance directory was not reclaimed on close");
                context.complete();
            });
        });
    }

    /**
     * Release tombstones are paths of instances that are gone; one is added per round and editing
     * session and nothing ever came back for them. Only the newest are kept, and those still
     * reject a late write.
     * 释放墓碑是已消失副本的路径；每局、每次编辑会话都会新增一条，而它们永远不会再被用到。只保留最新的那些，
     * 而这些仍然会拒绝迟到的写入。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void releaseTombstonesStayBounded(TestContext context) throws Exception {
        Path root = Files.createTempDirectory("sparkdlc-saved-data-tombstones-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        publishIdCounts(store, "tombstones");
        NbtCompound paths = assetPaths(new String[][]{{"assets/data/idcounts.dat", "data/idcounts.dat"}});
        int instances = SlimeWorldData.RELEASED_LIMIT + 200;
        try (SlimeTemplateStore.Archive archive = store.open("tombstones")) {
            for (int i = 0; i < instances; i++) {
                SlimeWorldData.attach(root.resolve("instance-" + i), archive, paths).close();
            }
        }
        context.assertTrue(SlimeWorldData.releasedTombstones() <= SlimeWorldData.RELEASED_LIMIT,
                "the tombstone set grew past its bound: " + SlimeWorldData.releasedTombstones());
        java.io.File newest = root.resolve("instance-" + (instances - 1)).resolve("data").toFile();
        context.assertTrue(SlimeWorldData.forDirectory(newest) != null,
                "the most recently released instance no longer rejects late writes");
        boolean lateWriteRefused = false;
        try {
            SlimeWorldData.forDirectory(newest).write("idcounts.dat", new byte[]{1});
        } catch (IOException expected) {
            lateWriteRefused = true;
        }
        context.assertTrue(lateWriteRefused, "a late write into a released instance was accepted");
        context.assertTrue(SlimeWorldData.forDirectory(root.resolve("instance-0").resolve("data").toFile()) == null,
                "the oldest tombstone was never dropped");
        context.complete();
    }

    /**
     * Closing a copy serialises nothing: vanilla's world close would save every loaded chunk and
     * entity section first, on the server thread, into layers the close then throws away. The
     * probes below count real serialisation calls; a live copy still saves when asked to.
     * 关闭副本时不做任何序列化：原版关闭世界会先在服务器线程上保存所有已加载的区块和实体分段，而这些内容随后就被丢弃。
     * 下面的探针统计真实的序列化调用；仍在运行的副本在被要求保存时照常保存。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 1200, batchId = "slime-saved-data-discard")
    public void closingADiscardedCopySerialisesNothing(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        BlockPos marker = context.getAbsolutePos(new BlockPos(1, 2, 1));
        source.setBlockState(marker, Blocks.CHEST.getDefaultState());
        var chunk = source.getChunk(marker);
        NbtCompound chunkTag = ChunkSerializer.serialize(source, chunk);
        NbtCompound metadata = new NbtCompound();
        // The test world's own key: its dimension type resolves without a registered map.
        var logicalKey = source.getRegistryKey();
        String mapId = logicalKey.getValue().toString();
        metadata.putString("MapId", mapId);
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", source.getServer().getSaveProperties().cloneWorldNbt(source.getRegistryManager(), null));
        metadata.put("AssetPaths", new NbtCompound());
        Path root = Files.createTempDirectory("sparkdlc-saved-data-discard-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        try (var writer = store.begin(mapId)) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put(SlimeChunkIo.entry("region", chunk.getPos()), SlimeNbt.encode(chunkTag));
            writer.publish();
        }
        java.util.concurrent.atomic.AtomicInteger blockEntityWrites = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger entityWrites = new java.util.concurrent.atomic.AtomicInteger();
        CompletableFuture<NativeSlimeWorld> created = atEnd(() ->
                NativeSlimeWorld.create(source.getServer(), logicalKey, store.open(mapId)));
        context.waitAndRun(2, () -> {
            NativeSlimeWorld instance = created.join();
            ServerWorld runtime = instance.world();
            BlockPos probePos = marker.up(3);
            // One uninterrupted server-thread stretch: nothing may unload (and thereby save) the
            // probes between the live save and the close.
            CompletableFuture<int[]> run = atEnd(() -> {
                runtime.getChunk(marker);
                runtime.setBlockState(probePos, Blocks.CHEST.getDefaultState());
                var chestProbe = new net.minecraft.block.entity.ChestBlockEntity(probePos, runtime.getBlockState(probePos)) {
                    @Override protected void writeNbt(NbtCompound nbt, net.minecraft.registry.RegistryWrapper.WrapperLookup registries) {
                        blockEntityWrites.incrementAndGet();
                        super.writeNbt(nbt, registries);
                    }
                };
                runtime.addBlockEntity(chestProbe);
                java.util.function.IntFunction<net.minecraft.entity.Entity> spawnProbe = height -> {
                    var zombie = new net.minecraft.entity.mob.ZombieEntity(net.minecraft.entity.EntityType.ZOMBIE, runtime) {
                        @Override public NbtCompound writeNbt(NbtCompound nbt) {
                            entityWrites.incrementAndGet();
                            return super.writeNbt(nbt);
                        }
                    };
                    zombie.setAiDisabled(true);
                    zombie.setNoGravity(true);
                    zombie.setPersistent();
                    zombie.setPosition(marker.getX() + 0.5, marker.getY() + height, marker.getZ() + 0.5);
                    runtime.spawnEntity(zombie);
                    return zombie;
                };
                spawnProbe.apply(5);
                // A live copy that is asked to save does save: the probes see it.
                ((dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerWorldAccessor) runtime).sparkdlc$getEntityManager().flush();
                runtime.save(null, true, false);
                int liveBlockEntity = blockEntityWrites.get(), liveEntity = entityWrites.get();
                // Vanilla's close would have work to do: the chunk is loaded and dirty again, and
                // both probes are still the objects it would serialise.
                // (The entity flush above stores and unloads entities nobody is tracking, so the
                // close gets a probe of its own.)
                runtime.setBlockState(marker.up(4), Blocks.STONE.getDefaultState());
                var zombie = spawnProbe.apply(7);
                context.assertTrue(runtime.getBlockEntity(probePos) == chestProbe && !zombie.isRemoved()
                                && runtime.getChunk(marker).needsSaving(),
                        "the probes were unloaded before the close; the test would prove nothing: block entity "
                                + (runtime.getBlockEntity(probePos) == chestProbe) + ", entity removed "
                                + zombie.getRemovalReason() + ", chunk dirty " + runtime.getChunk(marker).needsSaving());
                context.assertTrue(!NativeSlimeWorld.discarding(runtime), "a live copy reads as being discarded");
                blockEntityWrites.set(0);
                entityWrites.set(0);
                instance.close();
                return new int[]{liveBlockEntity, liveEntity, blockEntityWrites.get(), entityWrites.get()};
            });
            context.waitAndRun(2, () -> {
                int[] seen = run.join();
                context.assertTrue(seen[0] > 0 && seen[1] > 0,
                        "the probes did not observe a live copy saving: " + seen[0] + " block entity, " + seen[1] + " entity writes");
                context.assertTrue(seen[2] == 0 && seen[3] == 0,
                        "closing a discarded copy serialised " + seen[2] + " block entity and " + seen[3] + " entity records");
                context.assertTrue(!Files.exists(instance.directory()),
                        "the private instance directory was not reclaimed on close");
                context.assertTrue(source.getServer().getWorld(runtime.getRegistryKey()) == null,
                        "the discarded copy is still registered");
                context.complete();
            });
        });
    }
}
