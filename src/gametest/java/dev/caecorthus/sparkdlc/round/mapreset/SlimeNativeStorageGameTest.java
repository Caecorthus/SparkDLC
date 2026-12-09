package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.MapEffect;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.scanner.NbtCollector;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.storage.StorageKey;
import net.minecraft.world.ChunkSerializer;
import org.jetbrains.annotations.Nullable;

/** Temporary, isolated native-server verification. Never deployed into a user's map save. */
public final class SlimeNativeStorageGameTest implements FabricGameTest {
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

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void nativeRegionReadsAndScansUseIndependentCopyOnWriteLayers(TestContext context) throws Exception {
        Path root = Files.createTempDirectory("sparkdlc-slime-io-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        ChunkPos position = new ChunkPos(-3, 10);
        NbtCompound base = new NbtCompound();
        base.putString("OpaqueMod", "untouched 未知字段");
        base.putLongArray("Raw", new long[] {Long.MIN_VALUE, -1, Long.MAX_VALUE});
        NbtCompound nested = new NbtCompound();
        nested.putInt("ScheduledTickDelay", 23);
        base.put("Unrecognised", nested);
        try (var writer = store.begin("native-io")) {
            for (String channel : SlimeChunkIo.CHANNELS) writer.put(SlimeChunkIo.entry(channel, position), SlimeNbt.encode(base));
            writer.publish();
        }
        Path a = root.resolve("runtime-a"), b = root.resolve("runtime-b");
        try (var mountA = SlimeChunkIo.attach(a, store.open("native-io"));
             var mountB = SlimeChunkIo.attach(b, store.open("native-io"));
             var first = SlimeRegionStorageInvoker.sparkdlc$open(new StorageKey("test", context.getWorld().getRegistryKey(), "region"), a.resolve("region"), false);
             var second = SlimeRegionStorageInvoker.sparkdlc$open(new StorageKey("test", context.getWorld().getRegistryKey(), "region"), b.resolve("region"), false)) {
            context.assertTrue(base.equals(first.getTagAt(position)), "native region reader lost opaque NBT");
            NbtCollector collector = new NbtCollector();
            first.scanChunk(position, collector);
            context.assertTrue(base.equals(collector.getRoot()), "native scanner did not see the complete template");
            NbtCompound changed = base.copy();
            changed.putString("OpaqueMod", "changed in A");
            ((SlimeRegionStorageInvoker) (Object) first).sparkdlc$write(position, changed);
            changed.putString("OpaqueMod", "mutated caller buffer");
            context.assertTrue("changed in A".equals(first.getTagAt(position).getString("OpaqueMod")), "runtime writes retain mutable caller aliases");
            context.assertTrue(base.equals(second.getTagAt(position)), "one Slime runtime changed another");
            ((SlimeRegionStorageInvoker) (Object) first).sparkdlc$write(position, null);
            context.assertTrue(first.getTagAt(position) == null && base.equals(second.getTagAt(position)), "runtime deletion leaked into the template");
            for (String channel : java.util.List.of("entities", "poi")) {
                try (var reader = SlimeRegionStorageInvoker.sparkdlc$open(new StorageKey("test", context.getWorld().getRegistryKey(), channel), a.resolve(channel), false)) {
                    context.assertTrue(base.equals(reader.getTagAt(position)), "native " + channel + " storage was not mounted");
                }
            }
            context.assertTrue(!Files.exists(a.resolve("region/r.-1.0.mca")), "Slime runtime unexpectedly wrote Anvil terrain");
        }
        try (var archive = store.open("native-io")) {
            context.assertTrue(base.equals(SlimeNbt.decode(archive.read(SlimeChunkIo.entry("region", position)))), "template bytes changed after mutable runtimes closed");
        }
        context.complete();
    }

    // The publish-driven recovery adds an editing session plus three full publications to the
    // scenario; on the unpaced GameTest clock those are real-time IO work, so the lifecycle test
    // needs a wider budget than the capture-only flow ever did.
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 2400)
    public void actualWorldReloadsNativeBlocksAndFreezesUntilActivation(TestContext context) throws Exception {
        ServerWorld source = context.getWorld();
        BlockPos chestPos = context.getAbsolutePos(new BlockPos(1, 2, 1));
        source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
        ((ChestBlockEntity) source.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.DIAMOND, 7));
        var chunk = source.getChunk(chestPos);
        NbtCompound chunkTag = ChunkSerializer.serialize(source, chunk);
        NbtCompound properties = source.getServer().getSaveProperties().cloneWorldNbt(source.getRegistryManager(), null);
        properties.putLong("Time", 1234);
        properties.putLong("DayTime", 6000);
        properties.put("GameRules", source.getGameRules().toNbt());
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", source.getRegistryKey().getValue().toString());
        metadata.putInt("DataVersion", SharedConstants.getGameVersion().getSaveVersion().getId());
        metadata.put("Properties", properties);
        NbtCompound areas = new NbtCompound(), enhancements = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(source).writeToNbt(areas, source.getRegistryManager());
        MapEnhancementsWorldComponent.KEY.get(source).writeToNbt(enhancements, source.getRegistryManager());
        metadata.put("MapVariables", areas);
        metadata.put("MapEnhancements", enhancements);
        Path root = Files.createTempDirectory("sparkdlc-slime-world-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        try (var writer = store.begin(source.getRegistryKey().getValue().toString())) {
            writer.put("metadata.nbt", SlimeNbt.encode(metadata));
            writer.put(SlimeChunkIo.entry("region", chunk.getPos()), SlimeNbt.encode(chunkTag));
            writer.publish();
        }
        CompletableFuture<NativeSlimeWorld> created = atEnd(() ->
                NativeSlimeWorld.create(source.getServer(), source.getRegistryKey(),
                        store.open(source.getRegistryKey().getValue().toString())));
        context.waitAndRun(2, () -> {
            NativeSlimeWorld first = created.join();
            context.assertTrue(first.world().getBlockState(chestPos).isOf(Blocks.CHEST), "native chunk did not load from the Slime template");
            var chest = (ChestBlockEntity) first.world().getBlockEntity(chestPos);
            context.assertTrue(chest != null && chest.getStack(0).getCount() == 7, "native block entity inventory did not survive");
            long time = first.world().getTime();
            context.waitAndRun(5, () -> {
                context.assertTrue(first.world().getTime() == time, "prepared Slime world advanced its clock before the round");
                first.world().setBlockState(chestPos, Blocks.DIRT.getDefaultState());
                CompletableFuture<NativeSlimeWorld> reloaded = atEnd(() -> {
                    first.close();
                    return NativeSlimeWorld.create(source.getServer(), source.getRegistryKey(),
                            store.open(source.getRegistryKey().getValue().toString()));
                });
                context.waitAndRun(2, () -> {
                    NativeSlimeWorld second = reloaded.join();
                    context.assertTrue(second.world().getBlockState(chestPos).isOf(Blocks.CHEST), "a new Slime instance retained the prior round's block changes");
                    context.assertTrue(source.getBlockState(chestPos).isOf(Blocks.CHEST), "runtime reset modified the original map");
                    CompletableFuture<Void> closed = atEnd(() -> { second.close(); return null; });
                    context.waitAndRun(2, () -> {
                        closed.join();
                        // The manual archive lifecycle above is proven; continue into the managed
                        // SlimeMaps lifecycle instead of completing here.
                        managedLifecycle(context, source, chestPos);
                    });
                });
            });
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Managed SlimeMaps lifecycle regression
    // ---------------------------------------------------------------------------------------------

    private static ServerPlayerEntity onlineActor(ServerWorld world, String name, net.minecraft.util.math.Vec3d position) {
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), name),
                net.minecraft.network.packet.c2s.common.SyncedClientOptions.createDefault()) {
            @Override public void tick() { }
        };
        player.networkHandler = new net.fabricmc.fabric.impl.event.interaction.FakePlayerNetworkHandler(player);
        player.setPosition(position);
        world.onPlayerConnected(player);
        return player;
    }

    /** Side-effect-free game mode probe: records the exact locked start roster. */
    private static final class ProbeGameMode extends GameMode {
        final AtomicReference<ServerWorld> initializedWorld = new AtomicReference<>();
        int initializedFade = -1;
        List<UUID> initializedPlayers = List.of();

        ProbeGameMode(Identifier id) {
            super(id, 200, 0);
        }

        @Override
        public void tickServerGameLoop(ServerWorld world, GameWorldComponent game) {
        }

        @Override
        public void initializeGame(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
            initializedWorld.set(world);
            initializedFade = game.getFade();
            initializedPlayers = players.stream().map(ServerPlayerEntity::getUuid).toList();
        }
    }

    /** Side-effect-free map effect probe: records the world its effects were initialized on. */
    private static final class ProbeMapEffect extends MapEffect {
        final AtomicReference<ServerWorld> initializedWorld = new AtomicReference<>();

        ProbeMapEffect(Identifier id) {
            super(id);
        }

        @Override
        public void initializeMapEffects(ServerWorld world, List<ServerPlayerEntity> players) {
            initializedWorld.set(world);
        }

        @Override
        public void finalizeMapEffects(ServerWorld world, List<ServerPlayerEntity> players) {
        }
    }

    /** Step bodies may touch the filesystem, so they are allowed to throw checked exceptions. */
    @FunctionalInterface
    private interface StepBody {
        boolean run(TestContext context) throws Exception;
    }

    private record Step(String name, StepBody body, int timeoutTicks) {
    }

    /**
     * Runs one finite step sequence against the server tick loop: each step is retried every tick
     * until its body returns true, then the next step runs. Assertions inside a body fail the test
     * immediately; a step that never finishes fails after its own timeout.
     */
    private static void poll(TestContext context, List<Step> steps, int index, int attempt) {
        Step step = steps.get(index);
        context.assertTrue(attempt <= step.timeoutTicks(),
                "managed lifecycle step timed out: " + step.name() + "; state=" + SlimeMaps.status(context.getWorld()));
        context.waitAndRun(1, () -> {
            boolean finished;
            try {
                awaitTemplateIo(context.getWorld());
                finished = step.body().run(context);
            } catch (RuntimeException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new net.minecraft.test.GameTestException("managed lifecycle step crashed: " + step.name() + ": " + failure);
            }
            if (finished) {
                if (index + 1 == steps.size()) {
                    context.complete();
                } else {
                    poll(context, steps, index + 1, 0);
                }
            } else {
                // Unpaced spin ticks starve the IO workers of real CPU time: yield a slice every
                // retry so capture, session loading and publication threads actually advance.
                java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
                poll(context, steps, index, attempt + 1);
            }
        });
    }

    /** Mirrors {@code SlimeMapEdits.escapeFileName} (package-private) for fixture cleanup only. */
    private static String escapeFileNameForTest(String mapId) {
        StringBuilder out = new StringBuilder(mapId.length() + 8);
        for (int i = 0; i < mapId.length(); i++) {
            char c = mapId.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                out.append(c);
            } else {
                out.append('=');
                out.append(Character.forDigit((c >> 4) & 0xF, 16));
                out.append(Character.forDigit(c & 0xF, 16));
            }
        }
        return out.toString();
    }

    /** GameTestServer has an unpaced clock. Await submitted IO, then let the next native tick consume it.
     * Both executors drain here: template captures and preparation run on SlimeMaps' IO thread,
     * editing sessions and publications on SlimeMapEdits' own — a step waiting on either pipeline
     * must pump both, or the unpaced spin ticks starve the worker of real CPU time entirely. */
    private static void awaitTemplateIo(ServerWorld source) throws Exception {
        var mapsField = SlimeMaps.class.getDeclaredField("io");
        mapsField.setAccessible(true);
        var mapsExecutor = (java.util.concurrent.ExecutorService) mapsField.get(null);
        if (mapsExecutor != null) {
            mapsExecutor.submit(() -> { }).get(30, java.util.concurrent.TimeUnit.SECONDS);
        }
        var editsField = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.class.getDeclaredField("io");
        editsField.setAccessible(true);
        var editsExecutor = (java.util.concurrent.ExecutorService) editsField.get(null);
        if (editsExecutor != null) {
            editsExecutor.submit(() -> { }).get(30, java.util.concurrent.TimeUnit.SECONDS);
        }
    }

    private static @Nullable ServerWorld runtimeWorld(ServerWorld source) {
        // The editing copy shares the logical source key with match copies: it must never count
        // as the prepared runtime, or a session merely being open would mask preparation failures.
        for (net.minecraft.server.world.ServerWorld world : source.getServer().getWorlds()) {
            NativeSlimeWorld instance = NativeSlimeWorld.find(world);
            if (instance != null && !instance.editor() && instance.sourceKey().equals(source.getRegistryKey())) {
                return world;
            }
        }
        return null;
    }

    private static @Nullable Entity findEntity(ServerWorld world, UUID uuid) {
        for (Entity entity : world.iterateEntities()) {
            if (entity.getUuid().equals(uuid)) return entity;
        }
        return null;
    }

    private static @Nullable SlimeMaps.Status statusOf(ServerWorld source) {
        return SlimeMaps.status(source);
    }

    private static void assertNotFailed(TestContext context, ServerWorld source, String during) {
        SlimeMaps.Status status = statusOf(source);
        if (status != null && status.phase() == SlimeMaps.Phase.FAILED) {
            context.assertTrue(false, "Slime map entered FAILED during " + during + ": " + status.failure());
        }
    }

    private static boolean containsEntityId(NbtCompound entity, String id) {
        if (id.equals(entity.getString("id"))) return true;
        for (var passenger : entity.getList("Passengers", net.minecraft.nbt.NbtElement.COMPOUND_TYPE))
            if (containsEntityId((NbtCompound) passenger, id)) return true;
        return false;
    }
    /**
     * Full managed round trip on the real SlimeMaps singleton: administrator save of the live
     * source world, corrupted-archive failure with the source left intact, recovery through a new
     * save, runtime preparation with content verification, a real {@code GameFunctions.startGame}
     * redirect into the runtime world, round damage, finalization, disposal and template rebuild.
     */
    private static void managedLifecycle(TestContext context, ServerWorld source, BlockPos chestPos) {
        Identifier dimension = source.getRegistryKey().getValue();
        ProbeGameMode mode = new ProbeGameMode(Identifier.of("sparkdlc", "probe_mode"));
        ProbeMapEffect effect = new ProbeMapEffect(Identifier.of("sparkdlc", "probe_effect"));
        UUID boatUuid = UUID.randomUUID();
        UUID zombieUuid = UUID.randomUUID();
        AtomicReference<CompletableFuture<SlimeTemplateStore.Published>> saveResult = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> editingActor = new AtomicReference<>();
        AtomicReference<dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.Session> editSession = new AtomicReference<>();
        AtomicReference<CompletableFuture<dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.PublishResult>> editPublish = new AtomicReference<>();
        AtomicReference<ServerWorld> firstRuntime = new AtomicReference<>();
        AtomicReference<SlimeTemplateStore.Published> published = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> entrant = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> outside = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> lateJoin = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> warmObserver = new AtomicReference<>();

        List<Step> steps = new ArrayList<>();

        // 1. Fixtures on the live source: chest content, a riding pair with persistent state,
        //    distinct weather/daytime/gamerule values — everything the template must carry.
        steps.add(new Step("fixtures", ctx -> {
            var areas = MapVariablesWorldComponent.KEY.get(source);
            var spawn = new MapVariablesWorldComponent.PosWithOrientation(
                    net.minecraft.util.math.Vec3d.ofBottomCenter(chestPos.up()), 0, 0);
            areas.setSpawnPos(spawn);
            areas.setSpectatorSpawnPos(spawn);
            areas.setPlayArea(new net.minecraft.util.math.Box(chestPos).expand(4));
            areas.setReadyArea(new net.minecraft.util.math.Box(chestPos).expand(4));
            source.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
            ((ChestBlockEntity) source.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.EMERALD, 3));
            BoatEntity boat = new BoatEntity(EntityType.BOAT, source);
            boat.setUuid(boatUuid);
            boat.setNoGravity(true);
            boat.setPosition(chestPos.getX() + 2.5, chestPos.getY(), chestPos.getZ() + 0.5);
            source.spawnEntity(boat);
            ZombieEntity zombie = new ZombieEntity(source);
            zombie.setUuid(zombieUuid);
            zombie.setNoGravity(true);
            zombie.setAiDisabled(true);
            zombie.setPosition(chestPos.getX() + 2.5, chestPos.getY() + 1, chestPos.getZ() + 0.5);
            zombie.setPersistent();
            zombie.setCustomName(net.minecraft.text.Text.literal("Snapshot-僵尸"));
            zombie.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            source.spawnEntity(zombie);
            ctx.assertTrue(zombie.startRiding(boat, true), "zombie fixture failed to ride the boat");
            source.setTimeOfDay(6000);
            source.setWeather(0, 6000, true, false);
            source.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, source.getServer());
            // Native poi and data payloads of the live source world: the automatic first-boot
            // conversion must carry them byte-for-byte, exactly like the terrain. Written through
            // the native region writer / plain file IO, never re-serialized by the test.
            // 活体源世界的原生兴趣点与数据负载：首启自动转换必须像地形一样逐字节携带。
            // 通过原生区域写入器与普通文件 IO 写入，测试自身绝不重新序列化。
            // Keep this opaque disk record outside loaded POI sections; native save owns loaded records.
            ChunkPos poiChunk = new ChunkPos(new ChunkPos(chestPos).x + 128, new ChunkPos(chestPos).z + 128);
            NbtCompound poiRecord = new NbtCompound();
            poiRecord.putString("PoiSentinel", "portal-record-未解析");
            net.minecraft.nbt.NbtHelper.putDataVersion(poiRecord);
            Path worldDir = ((dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor) source.getServer())
                    .sparkdlc$getSession().getWorldDirectory(source.getRegistryKey());
            Path poiDir = worldDir.resolve("poi");
            Files.createDirectories(poiDir);
            try (var poiStorage = SlimeRegionStorageInvoker.sparkdlc$open(
                    new StorageKey("gametest", source.getRegistryKey(), "poi"), poiDir, false)) {
                ((SlimeRegionStorageInvoker) (Object) poiStorage).sparkdlc$write(poiChunk, poiRecord);
            }
            Files.createDirectories(worldDir.resolve("data"));
            Files.write(worldDir.resolve("data").resolve("conversion_probe.dat"), new byte[]{41, 42, 43});
            return true;
        }, 5));

        // 2. First-boot migration: registering the map without a template queues the automatic
        //    save on its own. Wait for that migration to finish before any explicit administrator
        //    save, or the explicit request would collide with the queued one.
        steps.add(new Step("register-map", ctx -> {
            // This test owns its isolated save. Repeated runs must exercise missing-template conversion,
            // rather than silently reuse the previous run's archive and skip all newly added sentinels.
            SlimeMaps.stop(source.getServer());
            SlimeMaps.clear(source.getServer());
            var fixtureStore = new SlimeTemplateStore(source.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT)
                    .resolve("sparkdlc/slime-templates"));
            Files.deleteIfExists(fixtureStore.templatePath(source.getRegistryKey().getValue().toString()));
            // A leftover editing draft of an earlier run pins a foreign revision; the session
            // load would refuse it as stale and this run's publications could never start.
            Path templatePath = fixtureStore.templatePath(source.getRegistryKey().getValue().toString());
            String escapedMap = escapeFileNameForTest(source.getRegistryKey().getValue().toString());
            Path draftsDir = templatePath.getParent().resolve("_drafts");
            Files.deleteIfExists(draftsDir.resolve(escapedMap + ".sdraft"));
            Files.deleteIfExists(draftsDir.resolve(escapedMap + ".srecovery"));
            Files.deleteIfExists(draftsDir.resolve(escapedMap + ".sresetdraft"));
            SlimeMaps.start(source.getServer());
            // This fixture doubles as the test lobby; startup legitimately restores its lobby spawn.
            // Author the match positions after that startup step, before the first queued capture.
            var variables = MapVariablesWorldComponent.KEY.get(source);
            var matchSpawn = new MapVariablesWorldComponent.PosWithOrientation(
                    net.minecraft.util.math.Vec3d.ofBottomCenter(chestPos.up()), 0, 0);
            variables.setSpawnPos(matchSpawn);
            variables.setSpectatorSpawnPos(matchSpawn);
            variables.setReadyArea(new net.minecraft.util.math.Box(chestPos).expand(4));
            SlimeMaps.registerMap(source);
            return true;
        }, 5));

        steps.add(new Step("migration-finished", ctx -> {
            assertNotFailed(ctx, source, "first-boot migration");
            SlimeMaps.Status status = statusOf(source);
            if (status == null || !status.hasTemplate() || status.phase() != SlimeMaps.Phase.IDLE) return false;
            // The exact first-boot conversion of the live Anvil source world: the automatic
            // capture published the v2 .sparkmap container, and every channel it observed —
            // terrain, entities, poi, data assets — survived byte-faithful into the archive.
            // 活体 Anvil 源世界的精确首启转换：自动捕获发布 v2 .sparkmap 容器，其观察到的每个
            // 通道——地形、实体、兴趣点、数据资产——都逐字节进入归档。
            String mapId = source.getRegistryKey().getValue().toString();
            SlimeTemplateStore liveStore = new SlimeTemplateStore(
                    source.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT).resolve("sparkdlc/slime-templates"));
            // Poll on plain file presence: opening or hashing a not-yet-written container is
            // either an exception or wasted work on the server thread.
            if (!Files.isRegularFile(liveStore.templatePath(mapId))) return false;
            ctx.assertTrue(liveStore.templatePath(mapId).getFileName().toString().endsWith(".sparkmap"),
                    "the first-boot conversion must publish the v2 .sparkmap container");
            // Keep this opaque disk record outside loaded POI sections; native save owns loaded records.
            ChunkPos poiChunk = new ChunkPos(new ChunkPos(chestPos).x + 128, new ChunkPos(chestPos).z + 128);
            try (SlimeTemplateStore.Archive archive = liveStore.open(mapId)) {
                boolean foundZombie = false, foundBoat = false;
                for (String entry : archive.entries()) {
                    if (!entry.startsWith("entities/")) continue;
                    NbtCompound entityChunk = SlimeNbt.decode(archive.read(entry));
                    for (var element : entityChunk.getList("Entities", net.minecraft.nbt.NbtElement.COMPOUND_TYPE)) {
                        NbtCompound entity = (NbtCompound) element;
                        foundZombie |= containsEntityId(entity, "minecraft:zombie");
                        foundBoat |= containsEntityId(entity, "minecraft:boat");
                    }
                }
                ctx.assertTrue(foundZombie && foundBoat, "the automatic conversion lost the boat/passenger entity tree");
                String poiEntry = "poi/" + poiChunk.x + "." + poiChunk.z + ".nbt";
                ctx.assertTrue(archive.has(poiEntry), "the automatic conversion lost the poi channel: " + poiEntry);
                ctx.assertTrue("portal-record-未解析".equals(
                                SlimeNbt.decode(archive.read(poiEntry)).getString("PoiSentinel")),
                        "the automatic conversion rewrote the poi record instead of preserving it");
                ctx.assertTrue(java.util.Arrays.equals(new byte[]{41, 42, 43},
                                archive.read("assets/data/conversion_probe.dat")),
                        "the automatic conversion lost or rewrote the data asset bytes");
                NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                ctx.assertTrue(metadata.getInt("DataVersion") == SharedConstants.getGameVersion().getSaveVersion().getId(),
                        "the automatic conversion stamped a foreign data version");
            }
            return true;
        }, 300));

        // 3. Explicit administrator save of the live scene: the managed path must publish it.
        // 3. Re-capturing the source over an existing template must now refuse: the editing
        //    publish flow is the only honest way to update a published template. The update
        //    itself then happens through a real editing session, exactly as production prescribes.
        steps.add(new Step("save-refused-over-template", ctx -> {
            CompletableFuture<SlimeTemplateStore.Published> future = SlimeMaps.save(source);
            ctx.assertTrue(future.isCompletedExceptionally(),
                    "re-capturing the source over a published template must refuse, not silently overwrite");
            editingActor.set(onlineActor(source.getServer().getOverworld(), "TemplateEditor",
                    net.minecraft.util.math.Vec3d.of(chestPos)));
            editSession.set(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.open(
                    source.getServer(), dimension, editingActor.get()));
            return true;
        }, 5));

        steps.add(new Step("publish-first-update", ctx -> {
            if (!editSession.get().ready()) return false;
            editPublish.set(dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.publish(dimension, editingActor.get()));
            return true;
        }, 300));

        steps.add(new Step("first-update-published", ctx -> {
            CompletableFuture<dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.PublishResult> future = editPublish.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "the first editing publish failed");
            SlimeTemplateStore liveStore = new SlimeTemplateStore(
                    source.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT)
                            .resolve("sparkdlc/slime-templates"));
            java.util.Optional<SlimeTemplateStore.Published> live = liveStore.published(dimension.toString());
            ctx.assertTrue(live.isPresent(), "no live template after the publish");
            published.set(live.get());
            return true;
        }, 300));

        // 3. Corrupt the published revision file before any runtime holds it open: the archive is
        //    unreadable now, but the pointer itself stays valid, so exists() still passes and only
        //    a real open detects the damage.
        steps.add(new Step("corrupt-revision", ctx -> {
            Path revision = published.get().path();
            byte[] bytes = Files.readAllBytes(revision);
            ctx.assertTrue(bytes.length > 16, "revision file unexpectedly small");
            for (int i = bytes.length / 2; i < bytes.length / 2 + 8; i++) bytes[i] ^= 0x5A;
            Files.write(revision, bytes);
            ctx.assertTrue(SlimeMaps.status(source).hasTemplate(), "corruption must not mask the template pointer");
            return true;
        }, 20));

        // 4. Preparation of the corrupted archive must end in FAILED, and the source map must be
        //    completely untouched by the failure.
        steps.add(new Step("select-map", ctx -> {
            // Prewarming now needs a real non-editor participant; put the observer outside the ready area.
            warmObserver.set(onlineActor(source, "PrewarmObserver",
                    net.minecraft.util.math.Vec3d.ofBottomCenter(chestPos.add(80, 1, 0))));
            SlimeMaps.selected(source.getServer(), dimension);
            return true;
        }, 5));

        steps.add(new Step("corrupt-archive-fails", ctx -> {
            SlimeMaps.Status status = statusOf(source);
            if (status == null || status.phase() != SlimeMaps.Phase.FAILED) return status == null;
            ctx.assertTrue(status.failure() != null && !status.failure().isEmpty(),
                    "corrupted archive failed without a diagnostic");
            ctx.assertTrue(runtimeWorld(source) == null,
                    "a broken archive still produced a runtime world");
            var chest = (ChestBlockEntity) source.getBlockEntity(chestPos);
            ctx.assertTrue(source.getBlockState(chestPos).isOf(Blocks.CHEST)
                            && chest != null && chest.getStack(0).isOf(Items.EMERALD) && chest.getStack(0).getCount() == 3,
                    "archive failure damaged the original map");
            ctx.assertTrue(findEntity(source, boatUuid) != null && findEntity(source, zombieUuid) != null,
                    "archive failure cost the source map its entities");
            return true;
        }, 200));

        // 5. Administrator recovery: the still-open editing session republishes the corrupted
        //    template — the editing copy materialized the baseline into memory before the damage,
        //    so the publish carries intact bytes — and the pending preparation continues on its own.
        steps.add(new Step("recover-publish", ctx -> {
            CompletableFuture<dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.PublishResult> future =
                    dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.publish(dimension, editingActor.get());
            ctx.assertTrue(future != null, "recovery publish was refused outright");
            editPublish.set(future);
            return true;
        }, 5));

        steps.add(new Step("recover-published", ctx -> {
            CompletableFuture<dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.PublishResult> future = editPublish.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "recovery publish failed");
            ctx.assertTrue(!future.join().revision().equals(published.get().revision()),
                    "recovery did not produce a new revision");
            SlimeTemplateStore liveStore = new SlimeTemplateStore(
                    source.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT)
                            .resolve("sparkdlc/slime-templates"));
            java.util.Optional<SlimeTemplateStore.Published> live = liveStore.published(dimension.toString());
            ctx.assertTrue(live.isPresent(), "no live template after the recovery publish");
            published.set(live.get());
            return true;
        }, 300));

        steps.add(new Step("prepared", ctx -> {
            assertNotFailed(ctx, source, "preparation");
            SlimeMaps.Status status = statusOf(source);
            if (status == null || status.phase() != SlimeMaps.Phase.READY) return false;
            ServerWorld runtime = runtimeWorld(source);
            ctx.assertTrue(runtime != null, "READY without a runtime world");
            firstRuntime.set(runtime);
            return true;
        }, 300));

        // 6. Runtime content: metadata-driven time/weather/gamerules and the captured scene.
        steps.add(new Step("runtime-content", ctx -> {
            ServerWorld runtime = firstRuntime.get();
            ctx.assertTrue(runtime.getTimeOfDay() == 6000,
                    "template did not restore DayTime, got " + runtime.getTimeOfDay());
            ctx.assertTrue(runtime.isRaining() && !runtime.isThundering(),
                    "template did not restore the weather state");
            ctx.assertTrue(!runtime.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE),
                    "template did not restore the game rule override");
            var chest = (ChestBlockEntity) runtime.getBlockEntity(chestPos);
            ctx.assertTrue(runtime.getBlockState(chestPos).isOf(Blocks.CHEST)
                            && chest != null && chest.getStack(0).isOf(Items.EMERALD) && chest.getStack(0).getCount() == 3,
                    "chest inventory did not round trip into the runtime");
            // The fixture boat sits one chunk over from the chest possibly; force both chunks into
            // the entity-loading pipeline, then poll until the riding pair streams in.
            runtime.getChunk(chestPos);
            runtime.getChunk(BlockPos.ofFloored(chestPos.getX() + 2.5, chestPos.getY(), chestPos.getZ() + 0.5));
            return findEntity(runtime, boatUuid) != null && findEntity(runtime, zombieUuid) != null;
        }, 150));

        steps.add(new Step("riding-and-persistence", ctx -> {
            ServerWorld runtime = firstRuntime.get();
            Entity boat = findEntity(runtime, boatUuid);
            Entity zombieEntity = findEntity(runtime, zombieUuid);
            ctx.assertTrue(boat != null && zombieEntity != null, "entities vanished between ticks");
            ctx.assertTrue(zombieEntity instanceof ZombieEntity, "the zombie came back as the wrong entity type");
            ZombieEntity zombie = (ZombieEntity) zombieEntity;
            ctx.assertTrue(zombie.getVehicle() == boat, "riding relationship did not round trip");
            ctx.assertTrue(boat.getPassengerList().contains(zombie), "boat lost its passenger");
            ctx.assertTrue(zombie.hasCustomName() && "Snapshot-僵尸".equals(zombie.getCustomName().getString()),
                    "entity custom name did not round trip");
            ctx.assertTrue(zombie.isPersistent(), "persistence flag did not round trip");
            ctx.assertTrue(zombie.getStackInHand(Hand.MAIN_HAND).isOf(Items.IRON_SWORD),
                    "entity equipment did not round trip");
            ctx.assertTrue(!zombie.isPlayer(), "a player payload leaked into the template");
            return true;
        }, 10));

        steps.add(new Step("measured-load-duration-sync", ctx -> {
            var progress = dev.caecorthus.sparkdlc.component.LobbyMapResetComponent.KEY.get(source.getScoreboard());
            ctx.assertTrue(progress.getLoadDurationMillis() >= 0, "native map preparation did not record its real elapsed time");
            var encoded = new net.minecraft.network.RegistryByteBuf(io.netty.buffer.Unpooled.buffer(), source.getRegistryManager());
            try {
                progress.writeSyncPacket(encoded, null);
                var mirrored = new dev.caecorthus.sparkdlc.component.LobbyMapResetComponent(new net.minecraft.scoreboard.Scoreboard());
                mirrored.applySyncPacket(encoded);
                ctx.assertTrue(mirrored.getProgress() == progress.getProgress()
                                && mirrored.getLoadDurationMillis() == progress.getLoadDurationMillis(),
                        "the client did not receive the exact server-measured load duration");
                encoded.clear();
                encoded.writeVarInt(101);
                mirrored.applySyncPacket(encoded);
                ctx.assertTrue(mirrored.getProgress() == 100 && mirrored.getLoadDurationMillis() == -1,
                        "a progress-only packet retained a stale load duration");
            } finally {
                encoded.release();
            }
            return true;
        }, 5));

        // 7. Keep the original start fade in the lobby and transfer only at full black.
        steps.add(new Step("start-round", ctx -> {
            warmObserver.get().getServerWorld().removePlayer(warmObserver.get(), Entity.RemovalReason.DISCARDED);
            warmObserver.set(null);
            var lobby = source.getServer().getOverworld();
            var areas = MapVariablesWorldComponent.KEY.get(lobby);
            areas.setReadyArea(new net.minecraft.util.math.Box(chestPos).expand(4));
            entrant.set(onlineActor(lobby, "ReadyEntrant", net.minecraft.util.math.Vec3d.ofBottomCenter(chestPos.up())));
            outside.set(onlineActor(lobby, "OutsideReady", net.minecraft.util.math.Vec3d.ofBottomCenter(chestPos.add(40, 1, 0))));
            // A match has no per-map ready area or old offset. Only the lobby's roster may participate.
            var matchAreas = MapVariablesWorldComponent.KEY.get(firstRuntime.get());
            matchAreas.setReadyArea(new net.minecraft.util.math.Box(0, 0, 0, 0, 0, 0));
            matchAreas.setPlayAreaOffset(new net.minecraft.util.math.Vec3i(500, 500, 500));
            GameFunctions.startGame(lobby, mode, effect, 200);
            ctx.assertTrue(GameWorldComponent.KEY.get(source).getGameStatus() == GameWorldComponent.GameStatus.STARTING,
                    "the start moved into the arena before the original lobby could fade to black");
            ctx.assertTrue(NativeSlimeWorld.find(firstRuntime.get()).frozen()
                            && GameWorldComponent.KEY.get(firstRuntime.get()).getGameStatus() == GameWorldComponent.GameStatus.INACTIVE,
                    "the arena was activated before the lobby fade covered the dimension transfer");
            return true;
        }, 5));

        steps.add(new Step("round-on-runtime", ctx -> {
            ServerWorld runtime = firstRuntime.get();
            if (mode.initializedWorld.get() == null || effect.initializedWorld.get() == null) return false;
            ctx.assertTrue(mode.initializedWorld.get() == runtime,
                    "the round was initialized on the original map instead of the runtime");
            ctx.assertTrue(effect.initializedWorld.get() == runtime,
                    "map effects were initialized on the original map instead of the runtime");
            ctx.assertTrue(mode.initializedFade == 60, "the destination did not inherit the fully black original start fade");
            ctx.assertTrue(mode.initializedPlayers.equals(List.of(entrant.get().getUuid())),
                    "the arena did not use the exact roster captured in the shared ready area: " + mode.initializedPlayers);
            ctx.assertTrue(entrant.get().getServerWorld() == runtime && outside.get().getServerWorld() == source.getServer().getOverworld(),
                    "the ready entrant or the player outside the ready area was routed to the wrong world");
            ctx.assertTrue(runtime.getBlockState(chestPos).isOf(Blocks.CHEST)
                            && entrant.get().getPos().distanceTo(net.minecraft.util.math.Vec3d.ofBottomCenter(chestPos.up())) < 2,
                    "the old play-area offset displaced an absolute match spawn");
            GameWorldComponent game = GameWorldComponent.KEY.get(runtime);
            ctx.assertTrue(game.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE,
                    "the runtime round never left INACTIVE");
            ctx.assertTrue(GameWorldComponent.KEY.get(source).getGameStatus() == GameWorldComponent.GameStatus.INACTIVE,
                    "the round leaked onto the original map");
            SlimeMaps.Status status = statusOf(source);
            ctx.assertTrue(status != null && status.phase() == SlimeMaps.Phase.ACTIVE,
                    "managed phase did not reach ACTIVE");
            return true;
        }, 150));

        steps.add(new Step("late-join-is-spectator", ctx -> {
            ServerWorld runtime = firstRuntime.get();
            var spectator = MapVariablesWorldComponent.KEY.get(runtime).getSpectatorSpawnPos();
            lateJoin.set(onlineActor(source.getServer().getOverworld(), "LateSpectator", net.minecraft.util.math.Vec3d.of(chestPos)));
            SlimeMaps.routeJoin(lateJoin.get());
            ctx.assertTrue(lateJoin.get().getServerWorld() == runtime && lateJoin.get().isSpectator(),
                    "a mid-round join did not become an arena spectator");
            ctx.assertTrue(lateJoin.get().getPos().distanceTo(spectator.pos) < 0.001,
                    "the spectator spawn acquired the old coordinate offset");
            ctx.assertTrue(!SlimeMaps.lockedStartPlayers(runtime).contains(lateJoin.get()),
                    "a late spectator entered the locked match roster");
            return true;
        }, 5));

        // 8. A player standing in the runtime must save with the lobby as the durable landing:
        //    SlimePlayerSaveMixin rewrites only the respawn/position tags, inventory survives.
        //    The probe player is constructed without any network handler and is never spawned
        //    into the world, so it cannot disturb the round or the world close.
        steps.add(new Step("player-save-lands-in-lobby", ctx -> {
            ServerWorld runtime = firstRuntime.get();
            ServerPlayerEntity player = new ServerPlayerEntity(source.getServer(), runtime,
                    new com.mojang.authlib.GameProfile(UUID.randomUUID(), "ProbePlayer"),
                    net.minecraft.network.packet.c2s.common.SyncedClientOptions.createDefault());
            player.setPosition(chestPos.getX() + 40.25, chestPos.getY() + 5.0, chestPos.getZ() + 40.75);
            player.getInventory().setStack(3, new ItemStack(Items.DIAMOND_PICKAXE));
            NbtCompound saved = player.writeNbt(new NbtCompound());

            ctx.assertTrue(dimension.toString().equals(saved.getString("Dimension")),
                    "player save kept the runtime dimension instead of the original map: " + saved.getString("Dimension"));
            ctx.assertTrue(dimension.toString().equals(saved.getString("SpawnDimension")),
                    "respawn dimension did not fall back to the original map");
            var expected = SlimeMaps.lobbySpawn(source.getServer().getOverworld()).pos;
            double expectedX = expected.x;
            double expectedY = expected.y;
            double expectedZ = expected.z;
            net.minecraft.nbt.NbtList pos = saved.getList("Pos", net.minecraft.nbt.NbtElement.DOUBLE_TYPE);
            ctx.assertTrue(pos.size() == 3, "player save has no position");
            ctx.assertTrue(Math.abs(pos.getDouble(0) - expectedX) < 0.001
                            && Math.abs(pos.getDouble(1) - expectedY) < 0.001
                            && Math.abs(pos.getDouble(2) - expectedZ) < 0.001,
                    "player save did not land at the lobby spawn: " + pos + " vs " + expected);
            ctx.assertTrue(Math.abs(pos.getDouble(0) - (chestPos.getX() + 40.25)) > 1,
                    "player save kept the live arena position");
            ctx.assertTrue(saved.getFloat("FallDistance") == 0, "fall distance was not neutralized");
            boolean foundPickaxe = false;
            net.minecraft.nbt.NbtList inventory = saved.getList("Inventory", net.minecraft.nbt.NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < inventory.size(); i++) {
                if (inventory.getCompound(i).getString("id").equals("minecraft:diamond_pickaxe")) foundPickaxe = true;
            }
            ctx.assertTrue(foundPickaxe, "the save rewrite destroyed the player inventory");
            player.discard();
            return true;
        }, 10));

        // 9. Round damage inside the runtime, then the real finalize path: the runtime is disposed
        //    and rebuilt from the template, which must restore the captured scene.
        steps.add(new Step("skip-legacy-copy-keeps-sabotage", ctx -> {
            ServerWorld runtime = firstRuntime.get();
            var areas = MapVariablesWorldComponent.KEY.get(runtime);
            NbtCompound savedAreas = new NbtCompound();
            areas.writeToNbt(savedAreas, runtime.getRegistryManager());
            BlockPos legacyTemplate = chestPos.add(4, 0, 0);
            runtime.setBlockState(legacyTemplate, Blocks.STONE.getDefaultState());
            try {
                areas.setResetTemplateArea(new net.minecraft.util.math.Box(legacyTemplate));
                areas.setResetPasteOffset(chestPos.subtract(legacyTemplate));
                areas.setPlayArea(new net.minecraft.util.math.Box(chestPos).expand(1));
                var sabotage = dev.caecorthus.sparkdlc.sabotage.SabotageWorldComponent.KEY.get(runtime);
                sabotage.beginRound(runtime.getTime());
                ctx.assertTrue(!GameFunctions.tryResetTrain(runtime), "prepared Slime arena requested legacy-copy retries");
                ctx.assertTrue(runtime.getBlockState(chestPos).isOf(Blocks.CHEST),
                        "Wathe's legacy block copy overwrote the restored Slime map");
                ctx.assertTrue(sabotage.isMapReady(), "Slime reset skipped the round's sabotage fixture scan");
            } finally {
                areas.readFromNbt(savedAreas, runtime.getRegistryManager());
            }
            return true;
        }, 5));

        steps.add(new Step("damage-runtime", ctx -> {
            ServerWorld runtime = firstRuntime.get();
            runtime.setBlockState(chestPos, Blocks.AIR.getDefaultState());
            ctx.assertTrue(runtime.getBlockState(chestPos).isOf(Blocks.AIR), "runtime damage did not apply");
            return true;
        }, 5));

        steps.add(new Step("publish-during-active-round", ctx -> {
            // Publications reflect the editing copy, never the live source: the content update
            // enters the template by editing the shared copy first, exactly as production prescribes.
            ServerWorld editingWorld = editSession.get().world();
            ctx.assertTrue(editingWorld != null, "the editing copy is unavailable for the round-time update");
            editingWorld.setBlockState(chestPos, Blocks.CHEST.getDefaultState());
            ((ChestBlockEntity) editingWorld.getBlockEntity(chestPos)).setStack(0, new ItemStack(Items.DIAMOND, 5));
            var future = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.publish(dimension, editingActor.get());
            ctx.assertTrue(future != null, "publishing during the active round was refused outright");
            editPublish.set(future);
            return true;
        }, 5));

        steps.add(new Step("active-save-preserves-running-instance", ctx -> {
            var future = editPublish.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "template update during the active round failed");
            ctx.assertTrue(!future.join().revision().equals(published.get().revision()), "active publish reused the old revision");
            ctx.assertTrue(runtimeWorld(source) == firstRuntime.get()
                            && statusOf(source).phase() == SlimeMaps.Phase.ACTIVE,
                    "publishing a template replaced or stopped the running instance");
            ctx.assertTrue(firstRuntime.get().getBlockState(chestPos).isOf(Blocks.AIR),
                    "publishing a template changed the running round's map");
            return true;
        }, 300));

        steps.add(new Step("finalize-round", ctx -> {
            GameFunctions.stopGame(source.getServer().getOverworld());
            ctx.assertTrue(GameWorldComponent.KEY.get(firstRuntime.get()).getGameStatus() == GameWorldComponent.GameStatus.STOPPING,
                    "a stop command issued from the shared lobby did not stop the active arena");
            ctx.assertTrue(GameWorldComponent.KEY.get(source.getServer().getOverworld()).getGameStatus() == GameWorldComponent.GameStatus.INACTIVE,
                    "stopping the arena changed the shared lobby game state");
            GameFunctions.finalizeGame(firstRuntime.get());
            return true;
        }, 5));

        steps.add(new Step("rebuilt-from-template", ctx -> {
            assertNotFailed(ctx, source, "the rebuild");
            ServerWorld runtime = runtimeWorld(source);
            if (runtime == null || runtime == firstRuntime.get()) return false;
            SlimeMaps.Status status = statusOf(source);
            if (status == null || status.phase() != SlimeMaps.Phase.READY) return false;
            var chest = (ChestBlockEntity) runtime.getBlockEntity(chestPos);
            if (!runtime.getBlockState(chestPos).isOf(Blocks.CHEST) || chest == null) return false;
            ctx.assertTrue(chest.getStack(0).isOf(Items.DIAMOND) && chest.getStack(0).getCount() == 5,
                    "the rebuilt runtime did not adopt the template updated during the prior round");
            ctx.assertTrue(source.getBlockState(chestPos).isOf(Blocks.CHEST),
                    "the managed lifecycle modified the original map");
            var lobby = source.getServer().getOverworld();
            var landing = SlimeMaps.lobbySpawn(lobby).pos;
            for (var actor : List.of(entrant.get(), outside.get(), lateJoin.get())) {
                ctx.assertTrue(actor.getServerWorld() == lobby, "a finalized player remained in the discarded arena");
                ctx.assertTrue(!actor.isSpectator(), "an arena spectator retained spectator mode in the shared lobby");
            }
            ctx.assertTrue(entrant.get().getPos().distanceTo(landing) < 0.001
                            && lateJoin.get().getPos().distanceTo(landing) < 0.001,
                    "round participants did not land at the exact shared lobby spawn");
            for (var actor : List.of(entrant.get(), outside.get(), lateJoin.get())) {
                lobby.removePlayer(actor, Entity.RemovalReason.DISCARDED);
            }
            return true;
        }, 300));

        poll(context, steps, 0, 0);
    }
}
