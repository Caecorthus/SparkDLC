package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.MapEffect;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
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
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.scanner.NbtCollector;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.storage.ChunkPosKeyedStorage;
import net.minecraft.world.storage.StorageKey;
import net.minecraft.world.storage.VersionedChunkStorage;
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
    public void uniformSectionKeepsItsStateAndTheFirstEdit(TestContext context) {
        var ids = net.minecraft.block.Block.STATE_IDS;
        var provider = net.minecraft.world.chunk.PalettedContainer.PaletteProvider.BLOCK_STATE;
        var stone = Blocks.STONE.getDefaultState();
        var section = new net.minecraft.world.chunk.PalettedContainer<>(ids, stone, provider);
        var uniform = section.serialize(ids, provider);
        context.assertTrue(uniform.paletteEntries().equals(List.of(stone)) && uniform.storage().isEmpty(),
                "a uniform non-air section must save its one state without indices");
        section.set(15, 15, 15, Blocks.AIR.getDefaultState());
        var edited = section.serialize(ids, provider);
        context.assertTrue(edited.paletteEntries().equals(List.of(stone, Blocks.AIR.getDefaultState()))
                && edited.storage().isPresent(), "the last block was lost when the section stopped being uniform");
        context.complete();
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
            changed.putByteArray("Payload", new byte[4096]);
            NbtCompound expected = changed.copy();
            ((SlimeRegionStorageInvoker) (Object) first).sparkdlc$write(position, changed);
            changed.putString("OpaqueMod", "mutated caller buffer");
            context.assertTrue(expected.equals(first.getTagAt(position)), "runtime lost or aliased the vanilla write");
            context.assertTrue(base.equals(second.getTagAt(position)), "one Slime runtime changed another");

            SlimeChunkIo.ChunkStorage region = SlimeChunkIo.find(a.resolve("region"));
            byte[] noise = new byte[4096];
            new java.util.Random(54).nextBytes(noise);
            NbtCompound noisy = new NbtCompound();
            noisy.putByteArray("Payload", noise);
            writeWorkerSlice(region, position, SlimeNbt.encode(noisy));
            context.assertTrue(noisy.equals(first.getTagAt(position)), "incompressible worker write lost or aliased");

            changed.putString("OpaqueMod", "latest worker write");
            byte[] raw = SlimeNbt.encode(changed);
            writeWorkerSlice(region, position, raw);
            String entry = SlimeChunkIo.entry("region", position);
            byte[] snapshot = mountA.chunkMutations().get(entry).orElseThrow();
            context.assertTrue(Arrays.equals(raw, snapshot), "snapshot did not expose the latest raw NBT");
            Arrays.fill(snapshot, (byte) 0);
            try (var input = region.openInput(position)) {
                context.assertTrue(input != null && Arrays.equals(raw, input.readAllBytes()),
                        "worker input lost the latest NBT or shared the snapshot buffer");
            }
            ((SlimeRegionStorageInvoker) (Object) first).sparkdlc$write(position, null);
            context.assertTrue(region.openInput(position) == null && mountA.chunkMutations().get(entry).isEmpty(),
                    "deletion exposed a previous write or the template instead of a tombstone");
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

    private static void writeWorkerSlice(SlimeChunkIo.ChunkStorage region, ChunkPos position, byte[] raw)
            throws java.io.IOException {
        // C2ME skips a five-byte header in a slice and may immediately reuse the buffer.
        // C2ME 在切片内跳过五字节的头部，写完即可复用缓冲区。
        int header = Integer.BYTES + 1;
        ByteBuffer frame = ByteBuffer.allocate(header + raw.length + 2).position(1).slice();
        frame.position(header).put(raw).flip().position(header);
        region.writeSerialized(position, frame);
        Arrays.fill(frame.array(), (byte) 0);
    }

    // Use the real worker: C2ME's region-file calls bypass direct RegionBasedStorage tests.
    // 使用真实工作线程，覆盖 C2ME 直接访问区域文件、绕过 RegionBasedStorage 的路径。
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void chunkWorkersReadScanFlushAndDeleteOnlyInsideTheirMount(TestContext context) throws Exception {
        Path root = Files.createTempDirectory("sparkdlc-slime-workers-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        var key = context.getWorld().getRegistryKey();
        var fixer = context.getWorld().getServer().getDataFixer();
        ChunkPos pos = new ChunkPos(-3, 10);
        NbtCompound base = new NbtCompound();
        base.putString("Marker", "模板");
        try (var writer = store.begin("workers")) {
            for (String channel : SlimeChunkIo.CHANNELS) writer.put(SlimeChunkIo.entry(channel, pos), SlimeNbt.encode(base));
            writer.publish();
        }
        Path copy = root.resolve("copy");
        NbtCompound changed = new NbtCompound();
        changed.putString("Marker", "newest");
        try (var mount = SlimeChunkIo.attach(copy, store.open("workers"))) {
            var region = new StorageKey("test", key, "region");
            try (var chunks = new VersionedChunkStorage(region, copy.resolve("region"), fixer, false)) {
                var collector = new NbtCollector();
                chunks.getWorker().scanChunk(pos, collector).join();
                context.assertTrue(base.equals(collector.getRoot()), "worker scan skipped mounted template");
                context.assertTrue(base.equals(chunks.getNbt(pos).join().orElse(null)), "worker read skipped mounted template");
                chunks.setNbt(pos, base.copy());
                chunks.setNbt(pos, changed.copy());
                chunks.completeAll();
                context.assertTrue(changed.equals(SlimeChunkIo.find(copy.resolve("region")).read(pos)), "flush lost latest write");
                chunks.setNbt(pos, null);
                chunks.completeAll();
                context.assertTrue(chunks.getNbt(pos).join().isEmpty(), "deleted chunk reappeared from template");
            }
            for (String channel : List.of("entities", "poi")) {
                var type = channel.equals("poi") ? DataFixTypes.POI_CHUNK : DataFixTypes.ENTITY_CHUNK;
                try (var data = new ChunkPosKeyedStorage(new StorageKey("test", key, channel), copy.resolve(channel), fixer, false, type)) {
                    context.assertTrue(base.equals(data.read(pos).join().orElse(null)), "missing " + channel);
                    data.set(pos, changed.copy());
                    data.completeAll(true).join();
                }
                context.assertTrue(changed.equals(SlimeChunkIo.find(copy.resolve(channel)).read(pos)), "write bypassed " + channel);
            }
            for (String channel : SlimeChunkIo.CHANNELS) {
                context.assertTrue(!Files.exists(copy.resolve(channel).resolve("r.-1.0.mca")), "mounted worker opened Anvil " + channel);
            }
            // An identical key outside the mount must still persist to Anvil. / 同键的普通世界仍应写入 Anvil。
            Path ordinary = root.resolve("ordinary/region");
            try (var chunks = new VersionedChunkStorage(region, ordinary, fixer, false)) {
                chunks.setNbt(pos, changed.copy());
                chunks.completeAll();
            }
            try (var chunks = new VersionedChunkStorage(region, ordinary, fixer, false)) {
                context.assertTrue(changed.equals(chunks.getNbt(pos).join().orElse(null)), "ordinary Anvil write was intercepted");
            }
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
        properties.putByte("Difficulty", (byte) 3);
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
            context.assertTrue(first.world().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL,
                    "the arena inherited the template's hard difficulty");
            context.assertTrue(!first.world().spawnEntity(new net.minecraft.entity.mob.ZombieEntity(first.world())),
                    "a monster spawned on the map");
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

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void fallDamageRulesInheritOverrideAndClear(TestContext context) {
        var field = MapRules.Field.DISABLE_FALL_DAMAGE;
        NbtCompound map = new NbtCompound(), lobby = new NbtCompound();
        context.assertTrue(!MapRules.fallDamageDisabled(map, lobby), "missing rules suppressed normal fall damage");
        NbtCompound draft = lobby.copy(), patch = new NbtCompound();
        MapRules.set(draft, field, 1);
        MapRules.addLobbyPatch(patch, lobby, draft);
        MapRules.apply(lobby, patch);
        context.assertTrue(MapRules.fallDamageDisabled(map, lobby), "the map did not inherit the lobby's fall rule");
        MapRules.set(map, field, 0);
        var merged = MapEditConfig.mergeFields(new NbtCompound(), new NbtCompound(), map);
        context.assertTrue(!MapRules.fallDamageDisabled(merged, lobby), "an explicit allow was lost during sync");
        MapRules.set(merged, field, null);
        context.assertTrue(MapRules.fallDamageDisabled(merged, lobby), "clearing the map override did not resume inheritance");
        MapRules.set(lobby, field, 0);
        MapRules.set(map, field, 1);
        context.assertTrue(MapRules.fallDamageDisabled(map, lobby), "the map could not override an allowing lobby");
        map.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(MapRules.KEY).putInt(field.key, 2);
        context.assertTrue(MapRules.validate(map).contains("rules." + field.key + ":range")
                && !MapRules.fallDamageDisabled(map, lobby), "an invalid fall rule was accepted");
        context.complete();
    }

    private static void setRule(TestContext ctx, Identifier map, MapRules.Field field, @Nullable Integer value) {
        NbtCompound draft = SlimeMapEdits.draftConfig(map);
        MapRules.set(draft, field, value);
        ctx.assertTrue(SlimeMapEdits.writeConfig(map, draft, SlimeMapEdits.configRevision(map)),
                "the editor rejected " + field.key);
    }

    private static void checkFallDamage(TestContext ctx, ServerPlayerEntity player) throws ReflectiveOperationException {
        var snapshot = dev.caecorthus.sparkdlc.mapedit.MapEnvironmentService.snapshotFor(player.getServerWorld());
        ctx.assertTrue(MapRules.fallDamageDisabled(snapshot.configuration(), null),
                "a joining player would still hear the fall after the map was republished");
        // This actor never ticks or acknowledges dimension transfers. / 测试玩家不会走刻或确认传送。
        var joinProtection = ServerPlayerEntity.class.getDeclaredField("joinInvulnerabilityTicks");
        joinProtection.setAccessible(true);
        joinProtection.setInt(player, 0);
        player.onTeleportationDone();
        player.hurtTime = player.timeUntilRegen = 0;
        var mode = HealthModeComponent.KEY.get(player.getServerWorld().getScoreboard());
        boolean before = mode.isEnabled();
        var body = BodyHealthComponent.KEY.get(player);
        try {
            mode.setEnabled(true);
            var sources = player.getDamageSources();
            int pool = body.totalHealth();
            float health = player.getHealth();
            ctx.assertTrue(!player.getAbilities().allowFlying && GameFunctions.isPlayerPlayingAndAlive(player),
                    "the landing probe needs a grounded, playing actor");
            ctx.assertTrue(!player.handleFallDamage(8, 1, sources.fall()) && !player.damage(sources.fall(), 5)
                            && !player.handleFallDamage(8, 2, sources.stalagmite()), "fall damage or landing feedback escaped");
            ctx.assertTrue(player.hurtTime == 0 && player.timeUntilRegen == 0 && player.getHealth() == health
                            && body.totalHealth() == pool, "a blocked fall still hurt the player");
            ctx.assertTrue(player.damage(sources.generic(), 1) && body.totalHealth() < pool,
                    "the fall rule also blocked ordinary body damage");
        } finally {
            body.restoreAll();
            mode.setEnabled(before);
        }
    }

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

    /** Record the locked roster and give participants a real role so they remain in the match. */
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
            for (var player : players) game.addRole(player.getUuid(), dev.doctor4t.wathe.api.WatheRoles.CIVILIAN);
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

    private static boolean isNonEmptyFile(Path file) {
        try { return Files.isRegularFile(file) && Files.size(file) > 0; }
        catch (java.io.IOException unreadable) { return false; }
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
        UUID cowUuid = UUID.randomUUID();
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
            CowEntity cow = new CowEntity(EntityType.COW, source);
            cow.setUuid(cowUuid);
            cow.setNoGravity(true);
            cow.setAiDisabled(true);
            cow.setPosition(chestPos.getX() + 2.5, chestPos.getY() + 1, chestPos.getZ() + 0.5);
            cow.setPersistent();
            cow.setCustomName(net.minecraft.text.Text.literal("Snapshot-奶牛"));
            cow.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            source.spawnEntity(cow);
            ctx.assertTrue(cow.startRiding(boat, true), "cow fixture failed to ride the boat");
            source.setTimeOfDay(6000);
            source.setWeather(0, 6000, true, false);
            source.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, source.getServer());
            source.getGameRules().get(GameRules.RANDOM_TICK_SPEED).set(5, source.getServer());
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
            var fixtureStore = new SlimeTemplateStore(SlimeImportLayout.templatesRoot(source.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT)));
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
                    SlimeImportLayout.templatesRoot(source.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT)));
            // Poll on plain file presence: opening or hashing a not-yet-written container is
            // either an exception or wasted work on the server thread.
            if (!Files.isRegularFile(liveStore.templatePath(mapId))) return false;
            ctx.assertTrue(liveStore.templatePath(mapId).getFileName().toString().endsWith(".sparkmap"),
                    "the first-boot conversion must publish the v2 .sparkmap container");
            // Keep this opaque disk record outside loaded POI sections; native save owns loaded records.
            ChunkPos poiChunk = new ChunkPos(new ChunkPos(chestPos).x + 128, new ChunkPos(chestPos).z + 128);
            try (SlimeTemplateStore.Archive archive = liveStore.open(mapId)) {
                boolean foundCow = false, foundBoat = false;
                for (String entry : archive.entries()) {
                    if (!entry.startsWith("entities/")) continue;
                    NbtCompound entityChunk = SlimeNbt.decode(archive.read(entry));
                    for (var element : entityChunk.getList("Entities", net.minecraft.nbt.NbtElement.COMPOUND_TYPE)) {
                        NbtCompound entity = (NbtCompound) element;
                        foundCow |= containsEntityId(entity, "minecraft:cow");
                        foundBoat |= containsEntityId(entity, "minecraft:boat");
                    }
                }
                ctx.assertTrue(foundCow && foundBoat, "the automatic conversion lost the boat/passenger entity tree");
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
                // The capture records what it was taken from: one row per source file, so a later
                // clean-up can tell an untouched source from one edited after the capture.
                // 捕获会记下取材来源：每个源文件一行，日后清理时才能区分原样未动的源与捕获后被改过的源。
                var manifest = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceManifest.read(archive);
                ctx.assertTrue(manifest != null && manifest.size() > 0, "the capture wrote no record of its source files");
                Path worldDir = ((dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor) source.getServer())
                        .sparkdlc$getSession().getWorldDirectory(source.getRegistryKey()).toAbsolutePath().normalize();
                var probeRow = manifest.file("data/conversion_probe.dat");
                ctx.assertTrue(probeRow != null && probeRow.size() == 3
                                && probeRow.sha256().equals(java.util.HexFormat.of().formatHex(
                                java.security.MessageDigest.getInstance("SHA-256").digest(new byte[]{41, 42, 43}))),
                        "the source record does not carry the size and SHA-256 of the data asset: " + probeRow);
                java.util.List<Path> regionFiles = new ArrayList<>();
                for (String channel : SlimeChunkIo.CHANNELS) {
                    Path channelDir = worldDir.resolve(channel);
                    if (!Files.isDirectory(channelDir)) continue;
                    try (var listing = Files.list(channelDir)) {
                        listing.filter(file -> file.getFileName().toString().endsWith(".mca") && isNonEmptyFile(file))
                                .forEach(regionFiles::add);
                    }
                }
                ctx.assertTrue(!regionFiles.isEmpty(), "the source world has no region files to compare");
                for (Path regionFile : regionFiles) {
                    String relative = worldDir.relativize(regionFile).toString().replace(java.io.File.separatorChar, '/');
                    var row = manifest.file(relative);
                    ctx.assertTrue(row != null && row.sha256().length() == 64 && row.content() != null,
                            "the source record misses the size, SHA-256 or content digest of " + relative + ": " + row);
                }
                // The live source keeps saving after the capture (new header times, clocks), and
                // none of that is an edit: the very files the capture read still verify.
                var check = dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceManifest.check(manifest, worldDir, regionFiles);
                ctx.assertTrue(check.state() == dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceManifest.State.VERIFIED,
                        "the source the capture was just taken from does not verify against its own record: "
                                + check.files() + " " + check.examples());
                // The capture copied the region files aside to release the world's saving early;
                // that copy is gone once the template is published.
                Path spool = source.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT)
                        .resolve("sparkdlc/slime-capture-spool");
                boolean spoolEmpty = true;
                if (Files.isDirectory(spool)) {
                    try (var listing = Files.list(spool)) { spoolEmpty = listing.findAny().isEmpty(); }
                }
                ctx.assertTrue(spoolEmpty, "the capture left its private copy of the source files behind");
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
            var rules = editSession.get().world().getGameRules();
            int original = source.getGameRules().getInt(GameRules.RANDOM_TICK_SPEED);
            setRule(ctx, dimension, MapRules.Field.RANDOM_TICK_SPEED, 7);
            ctx.assertTrue(rules.getInt(GameRules.RANDOM_TICK_SPEED) == 0, "editing resumed random ticks while paused");
            SlimeMapEdits.setSimulating(dimension, true);
            ctx.assertTrue(rules.getInt(GameRules.RANDOM_TICK_SPEED) == 7, "simulation ignored the draft speed");
            setRule(ctx, dimension, MapRules.Field.RANDOM_TICK_SPEED, null);
            ctx.assertTrue(rules.getInt(GameRules.RANDOM_TICK_SPEED) == original, "clearing did not restore the map speed");
            setRule(ctx, dimension, MapRules.Field.RANDOM_TICK_SPEED, 0);
            ctx.assertTrue(rules.getInt(GameRules.RANDOM_TICK_SPEED) == 0, "zero did not stop live random ticks");
            setRule(ctx, dimension, MapRules.Field.DISABLE_FALL_DAMAGE, 1);
            ctx.assertTrue(!NativeSlimeWorld.find(editSession.get().world()).fallDamageDisabled(),
                    "the draft changed fall damage in the editor");
            SlimeMapEdits.setSimulating(dimension, false);
            editPublish.set(SlimeMapEdits.publish(dimension, editingActor.get()));
            return true;
        }, 300));

        steps.add(new Step("first-update-published", ctx -> {
            CompletableFuture<dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits.PublishResult> future = editPublish.get();
            if (!future.isDone()) return false;
            ctx.assertTrue(!future.isCompletedExceptionally(), "the first editing publish failed");
            // Read a never-loaded entry after rebase, without a worker cache masking a closed archive.
            // 发布换基后直接读取未加载的 POI，防止缓存掩盖副本句柄提前关闭的问题。
            var editor = NativeSlimeWorld.find(editSession.get().world());
            ChunkPos cold = new ChunkPos(new ChunkPos(chestPos).x + 128, new ChunkPos(chestPos).z + 128);
            NbtCompound poi = SlimeChunkIo.find(editor.directory().resolve("poi")).read(cold);
            ctx.assertTrue(poi != null && "portal-record-未解析".equals(poi.getString("PoiSentinel")),
                    "publication invalidated the live editor's cold POI data");
            SlimeTemplateStore liveStore = new SlimeTemplateStore(
                    SlimeImportLayout.templatesRoot(source.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT)));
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
            ctx.assertTrue(findEntity(source, boatUuid) != null && findEntity(source, cowUuid) != null,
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
                    SlimeImportLayout.templatesRoot(source.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT)));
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
            return findEntity(runtime, boatUuid) != null && findEntity(runtime, cowUuid) != null;
        }, 150));

        steps.add(new Step("riding-and-persistence", ctx -> {
            ServerWorld runtime = firstRuntime.get();
            Entity boat = findEntity(runtime, boatUuid);
            Entity cowEntity = findEntity(runtime, cowUuid);
            ctx.assertTrue(boat != null && cowEntity != null, "entities vanished between ticks");
            ctx.assertTrue(cowEntity instanceof CowEntity, "the cow came back as the wrong entity type");
            CowEntity cow = (CowEntity) cowEntity;
            ctx.assertTrue(cow.getVehicle() == boat, "riding relationship did not round trip");
            ctx.assertTrue(boat.getPassengerList().contains(cow), "boat lost its passenger");
            ctx.assertTrue(cow.hasCustomName() && "Snapshot-奶牛".equals(cow.getCustomName().getString()),
                    "entity custom name did not round trip");
            ctx.assertTrue(cow.isPersistent(), "persistence flag did not round trip");
            ctx.assertTrue(cow.getStackInHand(Hand.MAIN_HAND).isOf(Items.IRON_SWORD),
                    "entity equipment did not round trip");
            ctx.assertTrue(!cow.isPlayer(), "a player payload leaked into the template");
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
            ctx.assertTrue(runtime.getGameRules().getInt(GameRules.RANDOM_TICK_SPEED) == 0
                            && source.getGameRules().getInt(GameRules.RANDOM_TICK_SPEED) != 0,
                    "the published random tick override must stop only the match copy");
            ctx.assertTrue(mode.initializedWorld.get() == runtime,
                    "the round was initialized on the original map instead of the runtime");
            ctx.assertTrue(effect.initializedWorld.get() == runtime,
                    "map effects were initialized on the original map instead of the runtime");
            ctx.assertTrue(mode.initializedFade == 60, "the destination did not inherit the fully black original start fade");
            ctx.assertTrue(mode.initializedPlayers.equals(List.of(entrant.get().getUuid())),
                    "the arena did not use the exact roster captured in the shared ready area: " + mode.initializedPlayers);
            ctx.assertTrue(entrant.get().getServerWorld() == runtime && !entrant.get().isSpectator(),
                    "ready entrant routed to " + entrant.get().getServerWorld().getRegistryKey().getValue()
                            + " as " + entrant.get().interactionManager.getGameMode() + " at " + entrant.get().getPos());
            ctx.assertTrue(outside.get().getServerWorld() == runtime && outside.get().isSpectator(),
                    "the player outside the ready area did not join as a spectator");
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
            ctx.assertTrue(SlimeMaps.lockedStartPlayers(runtime) == null
                            && mode.initializedPlayers.equals(List.of(entrant.get().getUuid())),
                    "a late spectator changed the starting roster or left it locked");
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

            // A spawn point the player set outside the arenas is theirs: it is saved as it is,
            // while the position still lands in the lobby.
            // 玩家在场地之外设下的重生点属于玩家本人：原样保存，而位置仍落在大厅。
            BlockPos ownSpawn = new BlockPos(123, 70, -45);
            player.setSpawnPoint(World.NETHER, ownSpawn, 90.0F, false, false);
            NbtCompound own = player.writeNbt(new NbtCompound());
            ctx.assertTrue(World.NETHER.getValue().toString().equals(own.getString("SpawnDimension"))
                            && own.getInt("SpawnX") == 123 && own.getInt("SpawnY") == 70 && own.getInt("SpawnZ") == -45
                            && own.getFloat("SpawnAngle") == 90.0F && !own.getBoolean("SpawnForced"),
                    "the save rewrite replaced the player's own spawn point: " + own.getString("SpawnDimension")
                            + " " + own.getInt("SpawnX") + "," + own.getInt("SpawnY") + "," + own.getInt("SpawnZ"));
            ctx.assertTrue(dimension.toString().equals(own.getString("Dimension")),
                    "a player with a spawn point of their own no longer lands in the lobby");
            // A spawn point inside the copy will not exist at the next login: that one is replaced.
            player.setSpawnPoint(runtime.getRegistryKey(), ownSpawn, 0.0F, true, false);
            NbtCompound inside = player.writeNbt(new NbtCompound());
            BlockPos lobbyBlock = BlockPos.ofFloored(expected);
            ctx.assertTrue(dimension.toString().equals(inside.getString("SpawnDimension"))
                            && inside.getInt("SpawnX") == lobbyBlock.getX() && inside.getInt("SpawnY") == lobbyBlock.getY()
                            && inside.getInt("SpawnZ") == lobbyBlock.getZ(),
                    "a spawn point inside the discarded copy was saved: " + inside.getString("SpawnDimension"));
            // A vehicle ridden inside the copy is not saved with the player; vanilla would
            // recreate it in the lobby world at its arena coordinates on login.
            // 在副本内骑乘的载具不随玩家保存；否则登录时原版会在大厅世界按场地坐标重建它。
            player.networkHandler = new net.fabricmc.fabric.impl.event.interaction.FakePlayerNetworkHandler(player);
            BoatEntity arenaBoat = new BoatEntity(EntityType.BOAT, runtime);
            arenaBoat.setPosition(player.getPos());
            ctx.assertTrue(player.startRiding(arenaBoat, true) && player.getRootVehicle() == arenaBoat,
                    "the probe player could not board the arena boat");
            NbtCompound riding = player.writeNbt(new NbtCompound());
            ctx.assertTrue(!riding.contains("RootVehicle"), "the arena vehicle was saved with the player");
            player.stopRiding();
            arenaBoat.discard();
            player.discard();
            // The same situation outside any copy is vanilla's business and stays untouched.
            ServerPlayerEntity lobbyRider = new ServerPlayerEntity(source.getServer(), source,
                    new com.mojang.authlib.GameProfile(UUID.randomUUID(), "LobbyRider"),
                    net.minecraft.network.packet.c2s.common.SyncedClientOptions.createDefault());
            lobbyRider.networkHandler = new net.fabricmc.fabric.impl.event.interaction.FakePlayerNetworkHandler(lobbyRider);
            lobbyRider.setPosition(chestPos.getX() + 0.5, chestPos.getY() + 3.0, chestPos.getZ() + 0.5);
            BoatEntity lobbyBoat = new BoatEntity(EntityType.BOAT, source);
            lobbyBoat.setPosition(lobbyRider.getPos());
            ctx.assertTrue(lobbyRider.startRiding(lobbyBoat, true), "the control player could not board its boat");
            NbtCompound vanillaRiding = lobbyRider.writeNbt(new NbtCompound());
            ctx.assertTrue(vanillaRiding.contains("RootVehicle") && !vanillaRiding.contains("SpawnForced"),
                    "a player outside every copy must save exactly as vanilla does");
            lobbyRider.stopRiding();
            ctx.assertTrue(lobbyRider.handleFallDamage(8, 1, lobbyRider.getDamageSources().fall()),
                    "the running arena suppressed normal landing feedback in the lobby");
            lobbyBoat.discard();
            lobbyRider.discard();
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
            setRule(ctx, dimension, MapRules.Field.DISABLE_FALL_DAMAGE, 0);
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
            checkFallDamage(ctx, entrant.get());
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
            ctx.assertTrue(MapRules.get(NativeSlimeWorld.find(runtime).configDocument(),
                    MapRules.Field.DISABLE_FALL_DAMAGE).orElse(-1) == 0, "the next map lost its explicit allow");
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

    // ---------------------------------------------------------------------------------------------
    // The template writer and reader on their own: streaming, shared folders, hostile containers
    // ---------------------------------------------------------------------------------------------

    private static final java.util.regex.Pattern WRITER_TEMP = java.util.regex.Pattern.compile("\\.zwrite-[0-9a-f]{16}\\.tmp");

    private static List<Path> writerTemps(Path directory) throws java.io.IOException {
        if (!Files.isDirectory(directory)) return List.of();
        try (var listing = Files.list(directory)) {
            return listing.filter(file -> WRITER_TEMP.matcher(file.getFileName().toString()).matches()).sorted().toList();
        }
    }

    private static byte[] sha256(byte[] bytes) throws Exception {
        return java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
    }

    /**
     * The writer's memory does not grow with the map: what was put is compressed and on disk
     * long before publish(). Structural proof — 20 MiB of incompressible entries leave at most a
     * couple of 2 MiB blocks unwritten while the writer is still open.
     * 写入器占用的内存不随地图增长：put 进去的内容早在 publish() 之前就已压缩并落盘。结构性证明——写入器仍打开时，
     * 20 MiB 不可压缩的条目最多只有两三个 2 MiB 块尚未写出。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void templateWriterStreamsEntriesToDiskBeforePublish(TestContext context) throws Exception {
        Path root = Files.createTempDirectory("sparkdlc-slime-stream-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        String mapId = "wathe:stream_probe";
        Path folder = store.templatePath(mapId).getParent();
        java.util.Random random = new java.util.Random(54);
        int count = 16;
        byte[][] digests = new byte[count + 1][];
        byte[] buffer = new byte[1 << 20];
        byte[] spanning = new byte[5 * (1 << 20) + 12_345]; // crosses three block boundaries
        long put = 0;
        try (var writer = store.begin(mapId)) {
            for (int i = 0; i < count; i++) {
                random.nextBytes(buffer);
                digests[i] = sha256(buffer);
                writer.put("assets/data/blob_" + i + ".bin", buffer);
                put += buffer.length;
            }
            random.nextBytes(spanning);
            digests[count] = sha256(spanning);
            writer.put("assets/data/spanning.bin", spanning);
            put += spanning.length;
            writer.put("metadata.nbt", SlimeNbt.encode(new NbtCompound()));
            List<Path> temps = writerTemps(folder);
            context.assertTrue(temps.size() == 1, "an open writer owns exactly one temporary file, found " + temps);
            long onDisk = Files.size(temps.get(0));
            context.assertTrue(onDisk >= put - 3L * (2 << 20),
                    "the writer still holds the map in memory before publish: " + onDisk + " of " + put + " bytes are on disk");
            writer.publish();
        }
        context.assertTrue(writerTemps(folder).isEmpty(), "a published writer left its temporary file behind");
        byte[] head = new byte[8];
        try (var in = Files.newInputStream(store.templatePath(mapId))) {
            context.assertTrue(in.read(head) == 8, "the published container is implausibly short");
        }
        context.assertTrue(head[0] == 's' && head[1] == 'p' && head[2] == 'k' && head[3] == 'm' && head[4] == 2,
                "the streamed container is no longer the spkm v2 format");
        try (var archive = store.open(mapId)) {
            for (int i = 0; i < count; i++) {
                context.assertTrue(java.util.Arrays.equals(digests[i], sha256(archive.read("assets/data/blob_" + i + ".bin"))),
                        "streamed entry " + i + " does not read back intact");
            }
            context.assertTrue(java.util.Arrays.equals(digests[count], sha256(archive.read("assets/data/spanning.bin"))),
                    "an entry spanning several blocks does not read back intact");
        }
        context.complete();
    }

    /**
     * Every map of one namespace publishes into the same folder. A writer removes only its own
     * temporary file; leftovers of a crashed writer are swept only when no writer is live there.
     * 同一命名空间的所有地图都发布到同一个目录。写入器只删除自己的临时文件；崩溃写入器的残留只在该目录没有活动写入器时清理。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void writersInOneFolderNeverTouchEachOthersFiles(TestContext context) throws Exception {
        Path root = Files.createTempDirectory("sparkdlc-slime-folder-");
        var store = new SlimeTemplateStore(root.resolve("templates"));
        Path folder = store.templatePath("wathe:pub_a").getParent();
        byte[] a = "first map".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] b = "second map".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        try (var first = store.begin("wathe:pub_a")) {
            first.put("assets/data/a.bin", a);
            List<Path> firstTemp = writerTemps(folder);
            context.assertTrue(firstTemp.size() == 1, "the first writer has no temporary file");
            try (var second = store.begin("wathe:pub_b")) {
                List<Path> both = writerTemps(folder);
                context.assertTrue(both.size() == 2 && both.containsAll(firstTemp),
                        "opening a second writer in the folder removed the first writer's file: " + both);
                second.put("assets/data/b.bin", b);
                first.publish();
                second.publish();
            }
        }
        try (var archiveA = store.open("wathe:pub_a"); var archiveB = store.open("wathe:pub_b")) {
            context.assertTrue(java.util.Arrays.equals(a, archiveA.read("assets/data/a.bin"))
                    && java.util.Arrays.equals(b, archiveB.read("assets/data/b.bin")), "interleaved publications lost content");
        }

        // Truly concurrent publications: every round, all writers are open at the same moment.
        int writers = 4, rounds = 3;
        var pool = java.util.concurrent.Executors.newFixedThreadPool(writers);
        var allOpen = new java.util.concurrent.CyclicBarrier(writers);
        List<java.util.concurrent.Future<byte[]>> last = new ArrayList<>();
        try {
            for (int w = 0; w < writers; w++) {
                int index = w;
                last.add(pool.submit(() -> {
                    byte[] content = new byte[64 * 1024];
                    for (int round = 0; round < rounds; round++) {
                        new java.util.Random(index * 31L + round).nextBytes(content);
                        try (var writer = store.begin("wathe:concurrent_" + index)) {
                            writer.put("assets/data/content.bin", content);
                            allOpen.await(30, java.util.concurrent.TimeUnit.SECONDS);
                            writer.publish();
                        }
                    }
                    return content;
                }));
            }
            for (int w = 0; w < writers; w++) {
                byte[] expected = last.get(w).get(120, java.util.concurrent.TimeUnit.SECONDS);
                try (var archive = store.open("wathe:concurrent_" + w)) {
                    context.assertTrue(java.util.Arrays.equals(expected, archive.read("assets/data/content.bin")),
                            "concurrent publication " + w + " did not end with its own last content");
                }
            }
        } finally {
            pool.shutdownNow();
        }
        context.assertTrue(writerTemps(folder).isEmpty(), "concurrent writers left temporary files behind");

        // A crashed writer's leftover: kept while any writer is live in the folder, swept afterwards.
        Path leftover = folder.resolve(".zwrite-0123456789abcdef.tmp");
        Files.write(leftover, new byte[]{1, 2, 3});
        try (var live = store.begin("wathe:pub_a")) {
            live.put("assets/data/a.bin", a);
            context.assertTrue(store.cleanupAbandonedTemporaryFiles() == 0 && Files.exists(leftover)
                            && writerTemps(folder).size() == 2,
                    "the clean-up ran beside a live writer");
        }
        context.assertTrue(store.cleanupAbandonedTemporaryFiles() == 1 && !Files.exists(leftover),
                "the abandoned temporary file was not swept once no writer was live");
        try (var archiveA = store.open("wathe:pub_a")) {
            context.assertTrue(java.util.Arrays.equals(a, archiveA.read("assets/data/a.bin")),
                    "the sweep or the abandoned writer damaged a published template");
        }
        context.complete();
    }

    private static byte[] varint(long value) {
        var out = new java.io.ByteArrayOutputStream();
        while ((value & ~0x7FL) != 0) {
            out.write((int) ((value & 0x7F) | 0x80));
            value >>>= 7;
        }
        out.write((int) value);
        return out.toByteArray();
    }

    /** Re-seals a container after its header was edited: the 32-byte trailer is the SHA-256 of everything before it. */
    private static byte[] sealed(byte[] withoutTrailer) throws Exception {
        byte[] file = java.util.Arrays.copyOf(withoutTrailer, withoutTrailer.length + 32);
        System.arraycopy(sha256(withoutTrailer), 0, file, withoutTrailer.length, 32);
        return file;
    }

    private static byte[] withHeader(byte[] valid, long indexUncLen, int blockCount, int entryCount) throws Exception {
        byte[] body = java.util.Arrays.copyOf(valid, valid.length - 32);
        var header = java.nio.ByteBuffer.wrap(body, 0, 48).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        if (indexUncLen >= 0) header.putLong(24, indexUncLen);
        if (blockCount >= 0) header.putInt(32, blockCount);
        if (entryCount >= 0) header.putInt(36, entryCount);
        return sealed(body);
    }

    /** A container with no payload whose own index declares the given counts and then simply ends. */
    private static byte[] indexOnlyContainer(byte[] valid, String mapId, int blockCount, int entryCount) throws Exception {
        var index = new java.io.ByteArrayOutputStream();
        byte[] id = mapId.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        index.write(varint(id.length));
        index.write(id);
        index.write(varint(0)); // no source revision
        index.write(varint(blockCount));
        index.write(varint(entryCount));
        byte[] indexBody = index.toByteArray();
        byte[] plain = new byte[32 + indexBody.length];
        System.arraycopy(sha256(indexBody), 0, plain, 0, 32);
        System.arraycopy(indexBody, 0, plain, 32, indexBody.length);
        byte[] frame = com.github.luben.zstd.Zstd.compress(plain);
        byte[] body = new byte[48 + frame.length];
        System.arraycopy(valid, 0, body, 0, 48);
        var header = java.nio.ByteBuffer.wrap(body, 0, 48).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        header.putLong(8, 48).putLong(16, frame.length).putLong(24, plain.length).putInt(32, blockCount).putInt(36, entryCount);
        System.arraycopy(frame, 0, body, 48, frame.length);
        return sealed(body);
    }

    /**
     * A container is somebody else's file. Every count and size it declares is checked against
     * the bytes it really has before anything is allocated by it: a few hundred bytes cannot make
     * the server reserve tens of megabytes. Measured, not assumed — the refusals below allocate
     * less than a fraction of what the declared sizes ask for.
     * 容器是别人给的文件。它声明的每个计数和大小，在据此分配任何东西之前都要与文件真实拥有的字节核对：几百字节不可能让
     * 服务器预留几十兆。这是实测而非假设——下面每次拒绝分配的内存都远小于声明的大小。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void craftedContainerCountsAreRefusedBeforeAllocation(TestContext context) throws Exception {
        Path root = Files.createTempDirectory("sparkdlc-slime-hostile-");
        var staging = new SlimeTemplateStore(root.resolve("staging"));
        String mapId = "wathe:hostile_probe";
        try (var writer = staging.begin(mapId)) {
            writer.put("assets/data/small.bin", new byte[]{1, 2, 3, 4});
            writer.put("metadata.nbt", SlimeNbt.encode(new NbtCompound()));
            writer.publish();
        }
        byte[] valid = Files.readAllBytes(staging.templatePath(mapId));
        context.assertTrue(valid.length < 4096, "the fixture container is unexpectedly large: " + valid.length);
        Path untouched = root.resolve("valid.sparkmap");
        Files.write(untouched, valid);
        try (var archive = SlimeTemplateStore.openExternal(untouched)) {
            context.assertTrue(archive.has("assets/data/small.bin"), "the unedited fixture does not open");
        }

        java.util.Map<String, byte[]> crafted = new java.util.LinkedHashMap<>();
        crafted.put("a 64 MiB index for two entries", withHeader(valid, 64L * 1024 * 1024, -1, -1));
        crafted.put("sixteen million blocks in a file of " + valid.length + " bytes",
                withHeader(valid, 64L * 1024 * 1024, 16 * 1024 * 1024, 1 << 20));
        crafted.put("a million entries in the header only", withHeader(valid, -1, -1, 1 << 20));
        crafted.put("a million entries declared by an index that ends", indexOnlyContainer(valid, mapId, 0, 1 << 20));
        crafted.put("a million blocks without any payload", indexOnlyContainer(valid, mapId, 1 << 20, 0));
        crafted.put("more entries than the format allows", withHeader(valid, -1, -1, (1 << 20) + 1));

        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        context.assertTrue(threads.isThreadAllocatedMemorySupported() && threads.isThreadAllocatedMemoryEnabled(),
                "this JVM cannot measure per-thread allocation");
        long thread = Thread.currentThread().threadId();
        var target = new SlimeTemplateStore(root.resolve("target"));
        long allowance = 2L * 1024 * 1024;
        for (var entry : crafted.entrySet()) {
            Path file = root.resolve("crafted-" + crafted.keySet().stream().toList().indexOf(entry.getKey()) + ".sparkmap");
            Files.write(file, entry.getValue());
            for (boolean importing : new boolean[]{false, true}) {
                long before = threads.getThreadAllocatedBytes(thread);
                String refusal = null;
                try {
                    if (importing) {
                        target.importExternal(file, mapId);
                    } else {
                        SlimeTemplateStore.openExternal(file).close();
                    }
                } catch (java.io.IOException expected) {
                    refusal = String.valueOf(expected.getMessage());
                }
                long allocated = threads.getThreadAllocatedBytes(thread) - before;
                context.assertTrue(refusal != null,
                        "a container declaring " + entry.getKey() + " was accepted" + (importing ? " by the import" : ""));
                context.assertTrue(allocated < allowance,
                        "refusing " + entry.getKey() + " allocated " + allocated + " bytes (" + refusal + ")");
            }
        }
        context.assertTrue(!target.exists(mapId) && writerTemps(target.templatePath(mapId).getParent()).isEmpty(),
                "a refused import left a template or a temporary file behind");
        context.complete();
    }

    /**
     * The import bound: an external container may declare at most
     * {@code -Dsparkdlc.slimeImportMaxBytes} uncompressed bytes, checked from its index before a
     * single block is decompressed. Under the bound the import streams through the same writer
     * as every other publication and reads back identical.
     * 导入上限：外部容器声明的未压缩字节数不得超过 {@code -Dsparkdlc.slimeImportMaxBytes}，在解压任何块之前凭索引判定。
     * 低于上限时，导入与其它发布走同一个流式写入器，读回内容一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime-storage-import-bound")
    public void importRefusesContainersOverTheConfiguredBound(TestContext context) throws Exception {
        Path root = Files.createTempDirectory("sparkdlc-slime-bound-");
        var staging = new SlimeTemplateStore(root.resolve("staging"));
        String mapId = "wathe:bound_probe";
        byte[] zeros = new byte[6 * (1 << 20)]; // compresses to a few hundred bytes
        byte[] noise = new byte[300_000];
        new java.util.Random(7).nextBytes(noise);
        try (var writer = staging.begin(mapId)) {
            writer.put("assets/data/zeros.bin", zeros);
            writer.put("assets/data/noise.bin", noise);
            writer.put("metadata.nbt", SlimeNbt.encode(new NbtCompound()));
            writer.publish();
        }
        Path input = staging.templatePath(mapId);
        context.assertTrue(Files.size(input) < 1 << 20, "the zero-filled fixture did not compress: " + Files.size(input));
        var target = new SlimeTemplateStore(root.resolve("target"));
        String property = "sparkdlc.slimeImportMaxBytes";
        String previous = System.getProperty(property);
        try {
            System.setProperty(property, String.valueOf(1 << 20));
            context.assertTrue(SlimeTemplateStore.importMaxUncompressedBytes() == 1 << 20, "the bound is not configurable");
            String refusal = null;
            try {
                target.importExternal(input, mapId);
            } catch (java.io.IOException expected) {
                refusal = String.valueOf(expected.getMessage());
            }
            context.assertTrue(refusal != null && refusal.contains(property),
                    "a container over the bound must be refused with the setting named: " + refusal);
            context.assertTrue(!target.exists(mapId), "a refused import reserved the template id");
            boolean openRefused = false;
            try {
                SlimeTemplateStore.openExternal(input).close();
            } catch (java.io.IOException expected) {
                openRefused = true;
            }
            context.assertTrue(openRefused, "opening an input over the bound for inspection was not refused");
            System.setProperty(property, String.valueOf(64L << 20));
            target.importExternal(input, mapId);
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
        }
        try (var archive = target.open(mapId)) {
            context.assertTrue(java.util.Arrays.equals(zeros, archive.read("assets/data/zeros.bin"))
                            && java.util.Arrays.equals(noise, archive.read("assets/data/noise.bin")),
                    "the streamed import does not read back what the input held");
        }
        context.assertTrue(writerTemps(target.templatePath(mapId).getParent()).isEmpty(),
                "the import left a temporary file behind");
        context.complete();
    }

    /**
     * A capture holds the source world's region writes only while it copies the files, and a
     * write never waits longer than {@code -Dsparkdlc.slimeSnapshotWaitMillis}: past that the
     * write goes ahead and the capture is the one that fails.
     * 捕获只在复制文件期间挡住源世界的区域写入，而且一次写入的等待不会超过 {@code -Dsparkdlc.slimeSnapshotWaitMillis}：
     * 超时后写入照常进行，失败的是那次捕获。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime-storage-snapshot-wait")
    public void sourceWritesWaitForACaptureOnlyUpToTheBound(TestContext context) throws Exception {
        Path world = Files.createTempDirectory("sparkdlc-slime-lock-");
        Path region = world.resolve("region");
        Files.createDirectories(region);
        String property = SlimeChunkIo.SNAPSHOT_WAIT_PROPERTY;
        String previous = System.getProperty(property);
        try {
            System.setProperty(property, "300");
            // Released in time: the write waits for exactly that and the capture stays valid.
            SlimeChunkIo.SnapshotLock prompt = SlimeChunkIo.lockSource(world);
            var releaser = new Thread(() -> {
                java.util.concurrent.locks.LockSupport.parkNanos(60_000_000L);
                prompt.releaseIntact();
            });
            releaser.start();
            long started = System.nanoTime();
            SlimeChunkIo.awaitSourceWrite(region);
            long waited = (System.nanoTime() - started) / 1_000_000L;
            releaser.join();
            context.assertTrue(!prompt.broken(), "a capture that released in time (" + waited + " ms) was broken");

            // Never released: the write is let through at the bound and the capture is told.
            SlimeChunkIo.SnapshotLock stuck = SlimeChunkIo.lockSource(world);
            started = System.nanoTime();
            SlimeChunkIo.awaitSourceWrite(region);
            waited = (System.nanoTime() - started) / 1_000_000L;
            context.assertTrue(waited >= 250 && waited < 10_000,
                    "the write did not wait for the configured bound: " + waited + " ms");
            context.assertTrue(stuck.broken() && !stuck.releaseIntact(),
                    "a capture whose lock was taken away still believes its copy is consistent");
            // The folder is free again: the next capture can lock it, and nothing waits on the old lock.
            started = System.nanoTime();
            SlimeChunkIo.awaitSourceWrite(region);
            context.assertTrue((System.nanoTime() - started) / 1_000_000L < 200, "a broken lock still blocks writes");
            try (SlimeChunkIo.SnapshotLock next = SlimeChunkIo.lockSource(world)) {
                context.assertTrue(!next.broken(), "a fresh capture lock starts broken");
            }
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
        }
        context.complete();
    }
}
