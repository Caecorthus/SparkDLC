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
}
