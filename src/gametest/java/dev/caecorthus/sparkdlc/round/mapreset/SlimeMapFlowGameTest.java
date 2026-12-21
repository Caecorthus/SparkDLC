package dev.caecorthus.sparkdlc.round.mapreset;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.component.LobbyMapResetComponent;
import dev.caecorthus.sparkdlc.faction.thirdfaction.ThirdFactionDraw;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualRoleSelectionComponent;
import dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComms;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComponent;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectFlowAccess;
import dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCaseRules;
import dev.caecorthus.sparkdlc.role.civilian.detective.DetectiveCaseWorldComponent;
import dev.caecorthus.sparkdlc.tablet.TabletWorldComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor;
import dev.caecorthus.sparkdlc.round.mapcontrol.MapControl;
import dev.caecorthus.sparkdlc.round.mapreset.slime.LegacyMapMigration;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeChunkIo;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapImports;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeNbt;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeSourceManifest;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SourceMapRetirement;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.MapEffect;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.MapVotingComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import dev.doctor4t.wathe.game.GameFunctions;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.test.GameTestException;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec2f;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.dimension.DimensionTypes;
import net.minecraft.world.gen.chunk.FlatChunkGenerator;
import net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig;
import net.minecraft.world.storage.StorageKey;
import org.jetbrains.annotations.Nullable;

/**
 * Round flow and map lifecycle on a real server, for the cases where a map must never hold the lobby:
 * <ul>
 * <li>a legacy map (its own dimension, a reset template, no rooms, a ready area and a play-area offset) becomes a
 * template that is clean, enters at a spawn inside the play area and leaves nobody behind in its dimension;</li>
 * <li>a round never initialises in the shared lobby, not even when Wathe's own ready count would accept the start;</li>
 * <li>a selected map that cannot host a round is replaced on the server's own initiative, and is out of the vote;</li>
 * <li>a legacy configuration that cannot host a round is closed with its reason;</li>
 * <li>a round whose start a game mode holds (the dual-select pick, the self-select opening) waits in its match copy
 * and starts there, once; the held start is attempted in every tick, so the self-select opening is never taken for an
 * abandoned one;</li>
 * <li>the lobby configuration of a world from before the shared lobby is adopted once.</li>
 * </ul>
 * 真实服务端上的对局流程与地图生命周期，覆盖“地图绝不能卡住大厅”的各种情况：旧地图（独立维度、带重置模板、无房间、有准备区与
 * 游玩区偏移）变成干净的模板，从游玩区内的出生点入场，其维度里不留任何人；对局绝不在共享大厅初始化，即使 Wathe 自己的准备人数
 * 会接受这次开局；选中的地图无法开局时由服务器自行换掉，并退出投票；无法开局的旧配置连同原因一起被关闭；开局被模式按住的对局
 * （双选抉择、自选开局阶段）在比赛副本里等待，并只在那里开始一次，且被按住的开局每一刻都会被尝试，因此自选开局阶段不会被当成
 * 已放弃；来自共享大厅之前的世界的大厅配置只被采用一次。
 */
public final class SlimeMapFlowGameTest implements FabricGameTest {
    /** Unique per run: the suite's save is kept between runs, and a template of an earlier run must not be reused. */
    private static final String RUN = Long.toString(System.nanoTime(), 36);
    private static final Identifier MAP_A = Identifier.of("sparkdlc_gametest", "flow_a_" + RUN);
    private static final Identifier MAP_B = Identifier.of("sparkdlc_gametest", "flow_b_" + RUN);
    private static final Identifier MAP_C = Identifier.of("sparkdlc_gametest", "flow_c_" + RUN);

    // Legacy geometry of map A, all inside chunk (0, 0) apart from the old ready area.
    private static final Box TEMPLATE = new Box(0, 64, 0, 4, 67, 4);
    private static final Vec3i PASTE_OFFSET = new Vec3i(0, 36, 0);
    private static final Box PLAY_AREA = new Box(-2, 98, -2, 7, 110, 7);
    private static final Box LEGACY_READY_AREA = new Box(40, 64, 40, 45, 68, 45);
    private static final Vec3d LEGACY_SPAWN = new Vec3d(42.5, 65, 42.5);
    private static final Vec3i PLAY_AREA_OFFSET = new Vec3i(-41, 35, -39);
    /** Where Wathe moved a player standing at the legacy spawn: spawn + offset, one block up. */
    private static final Vec3d DERIVED_SPAWN = new Vec3d(1.5, 101, 3.5);
    private static final Vec3d SPECTATOR_SPAWN = new Vec3d(2.5, 105, 2.5);
    private static final BlockPos DIRT_LEFT_BY_A_ROUND = new BlockPos(1, 101, 1);
    private static final BlockPos FLOOR = new BlockPos(2, 100, 2);
    private static final BlockPos SCENERY = new BlockPos(2, 101, 2);

    // ---------------------------------------------------------------------------------------------
    // Step sequencer, same discipline as the other map suites
    // ---------------------------------------------------------------------------------------------

    @FunctionalInterface
    private interface StepBody {
        boolean run(TestContext context) throws Exception;
    }

    private record Step(String name, StepBody body, int timeoutTicks) {
    }

    private static void poll(TestContext context, List<Step> steps, int index, int attempt) {
        Step step = steps.get(index);
        context.assertTrue(attempt <= step.timeoutTicks(), "map flow step timed out: " + step.name()
                + "; maps=" + SlimeMaps.status(context.getWorld().getServer()));
        context.waitAndRun(1, () -> {
            boolean finished;
            try {
                awaitTemplateIo();
                finished = step.body().run(context);
            } catch (RuntimeException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new GameTestException("map flow step crashed: " + step.name() + ": " + failure);
            }
            if (finished) {
                if (index + 1 == steps.size()) {
                    context.complete();
                } else {
                    poll(context, steps, index + 1, 0);
                }
            } else {
                // Unpaced ticks starve the IO workers and the chunk loaders of real CPU time.
                java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
                poll(context, steps, index, attempt + 1);
            }
        });
    }

    /** GameTestServer has an unpaced clock: await submitted template IO so the next tick can consume it. */
    private static void awaitTemplateIo() throws Exception {
        for (Class<?> owner : new Class<?>[]{SlimeMaps.class, SlimeMapEdits.class}) {
            var field = owner.getDeclaredField("io");
            field.setAccessible(true);
            var executor = (java.util.concurrent.ExecutorService) field.get(null);
            if (executor != null) executor.submit(() -> { }).get(30, java.util.concurrent.TimeUnit.SECONDS);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Fixtures
    // ---------------------------------------------------------------------------------------------

    /** A player that really populates a world's player list and never moves on its own. */
    private static ServerPlayerEntity onlineActor(ServerWorld world, String name, Vec3d position) {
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

    private static void removeOnline(@Nullable ServerPlayerEntity player) {
        if (player != null) player.getServerWorld().removePlayer(player, net.minecraft.entity.Entity.RemovalReason.DISCARDED);
    }

    /**
     * A player who logs in through the server's own login path ({@code PlayerManager.onPlayerConnect}: the lists of
     * online players, the world, Fabric's join event and with it the map workflow's join route), standing at
     * {@code position} of the lobby as a returning player stands where they logged out. The connection's socket goes
     * nowhere.
     * 通过服务器自己的登录路径进服的玩家（{@code PlayerManager.onPlayerConnect}：在线玩家列表、世界、Fabric 的进服事件，以及由它
     * 触发的地图流程进服分流），站在大厅的 {@code position}，如同回到服务器的玩家站在自己下线的位置。连接的套接字不通向任何地方。
     */
    private static ServerPlayerEntity loggedInActor(MinecraftServer server, String name, Vec3d position) {
        var profile = new com.mojang.authlib.GameProfile(UUID.randomUUID(), name);
        ServerPlayerEntity player = new ServerPlayerEntity(server, server.getOverworld(), profile,
                net.minecraft.network.packet.c2s.common.SyncedClientOptions.createDefault()) {
            @Override public void tick() { }
        };
        player.setPosition(position);
        NowhereConnection connection = new NowhereConnection();
        server.getPlayerManager().onPlayerConnect(connection, player,
                net.minecraft.server.network.ConnectedClientData.createDefault(profile, false));
        expect(server.getPlayerManager().getPlayer(profile.getId()) == player && !player.isRemoved(), name + " is not logged in");
        LOGINS.put(player, connection);
        return player;
    }

    /**
     * A player {@link #loggedInActor} brought in leaves as a dropped connection does: the socket closes (Fabric's
     * disconnect event), then the server's network tick hands the closed connection to vanilla's clean-up.
     * 由 {@link #loggedInActor} 带进来的玩家像掉线那样离开：套接字关闭（Fabric 的断线事件），随后服务器的网络 tick 把这条已关闭的
     * 连接交给原版的清理流程。
     */
    private static void logOut(@Nullable ServerPlayerEntity player) {
        NowhereConnection connection = player == null ? null : LOGINS.remove(player);
        if (connection != null) {
            connection.socket.close();
            connection.handleDisconnection();
        }
    }

    private static final Map<ServerPlayerEntity, NowhereConnection> LOGINS = new java.util.IdentityHashMap<>();

    /** A server-side connection whose socket is a channel that goes nowhere; it sends nothing. / 一条服务端连接，其套接字是不通向任何地方的通道；它什么都不发送。 */
    private static final class NowhereConnection extends net.minecraft.network.ClientConnection {
        final io.netty.channel.embedded.EmbeddedChannel socket;

        NowhereConnection() {
            super(net.minecraft.network.NetworkSide.SERVERBOUND);
            socket = new io.netty.channel.embedded.EmbeddedChannel(this);
            // The component sync channels a real client declares before the play protocol (Fabric keeps them here
            // for the play handler); a client without them is kicked by the first component sync.
            // 真实客户端在进入游戏协议之前声明的组件同步频道（Fabric 在此为游戏阶段处理器保存）；没有它们的客户端会在第一次组件
            // 同步时被踢出。
            var declared = ((net.fabricmc.fabric.impl.networking.ChannelInfoHolder) (Object) this)
                    .fabric_getPendingChannelsNames(net.minecraft.network.NetworkPhase.PLAY);
            for (String sync : List.of("entity_sync", "world_sync", "scoreboard_sync", "team_sync")) {
                declared.add(Identifier.of("cardinal-components", sync));
            }
        }

        @Override
        public void send(net.minecraft.network.packet.Packet<?> packet,
                         @Nullable net.minecraft.network.PacketCallbacks callbacks, boolean flush) {
            if (callbacks != null) callbacks.onSuccess();
        }
    }

    /** Side-effect-free game mode probe: records where and with whom a round was initialised. */
    private static final class ProbeGameMode extends GameMode {
        final AtomicReference<ServerWorld> initializedWorld = new AtomicReference<>();
        final AtomicReference<ServerWorld> finalizedWorld = new AtomicReference<>();
        List<UUID> initializedPlayers = List.of();
        int initializationCount;

        ProbeGameMode(Identifier id, int minPlayers) {
            super(id, 200, minPlayers);
        }

        @Override
        public void tickServerGameLoop(ServerWorld world, GameWorldComponent game) {
        }

        @Override
        public void initializeGame(ServerWorld world, GameWorldComponent game, List<ServerPlayerEntity> players) {
            initializationCount++;
            initializedWorld.set(world);
            initializedPlayers = players.stream().map(ServerPlayerEntity::getUuid).toList();
        }

        @Override
        public void finalizeGame(ServerWorld world, GameWorldComponent game) {
            finalizedWorld.set(world);
        }
    }

    // Fabric events cannot be unregistered: the listener is registered once and only counts.
    // Fabric 事件无法注销：监听器只注册一次，且只计数。
    private static int dualSelectStarts;
    private static boolean countingStarts;

    /** Counts the real starts of dual-select rounds: Wathe fires the event at the top of a start that is not held. */
    private static void countDualSelectStarts() {
        if (countingStarts) return;
        countingStarts = true;
        GameEvents.ON_GAME_START.register(started -> {
            if (DualSelectService.MODE_ID.equals(started.identifier)) dualSelectStarts++;
        });
    }

    // The self-select opening as the server's own listeners see it. Registered once, after the mod's own listeners:
    // the tick-end listener therefore runs right after the service's abandonment check of the same tick.
    // 服务端自身监听器眼中的自选开局阶段。只注册一次，且晚于本 mod 自己的监听器：因此刻末监听器紧跟在同一刻的放弃检查之后运行。
    private static @Nullable MinecraftServer selfSelectWatched;
    private static boolean watchingSelfSelect;
    private static int selfSelectStarts;
    /** What the start attempt that was let through found, at the top of Wathe's start. / 被放行的那次开局尝试在 Wathe 开局开头看到的状态。 */
    private static @Nullable String selfSelectStartState;
    /** Server ticks that ended with an opening running. / 结束时仍有开局阶段在进行的服务器刻数。 */
    private static int selfSelectTicksHeld;
    /** The oldest the last held attempt ever was at the end of a tick, in ticks. / 刻末时“最近一次被按住的尝试”最久远的程度（刻）。 */
    private static int selfSelectWorstGap;

    private static void watchSelfSelect(MinecraftServer server) {
        if (!watchingSelfSelect) {
            watchingSelfSelect = true;
            GameEvents.ON_GAME_START.register(started -> {
                if (!SelfSelectService.MODE_ID.equals(started.identifier)) return;
                selfSelectStarts++;
                MinecraftServer watched = selfSelectWatched;
                if (watched == null) return;
                selfSelectStartState = "phase " + SelfSelectComponent.KEY.get(watched.getScoreboard()).phase()
                        + ", last attempt " + (watched.getTicks() - SelfSelectFlowAccess.lastHoldTick(watched)) + " ticks ago"
                        + ", silence " + (SelfSelectComms.isOpen() ? "on" : "off")
                        + ", opening " + (SelfSelectFlowAccess.opening(watched) == null ? "gone" : "running");
            });
            ServerTickEvents.END_SERVER_TICK.register(ticked -> {
                if (ticked != selfSelectWatched || SelfSelectFlowAccess.opening(ticked) == null) return;
                selfSelectTicksHeld++;
                selfSelectWorstGap = Math.max(selfSelectWorstGap, ticked.getTicks() - SelfSelectFlowAccess.lastHoldTick(ticked));
            });
        }
        selfSelectWatched = server;
        selfSelectStartState = null;
        selfSelectTicksHeld = 0;
        selfSelectWorstGap = 0;
    }

    private static final class ProbeMapEffect extends MapEffect {
        ProbeMapEffect(Identifier id) {
            super(id);
        }

        @Override
        public void initializeMapEffects(ServerWorld world, List<ServerPlayerEntity> players) {
        }

        @Override
        public void finalizeMapEffects(ServerWorld world, List<ServerPlayerEntity> players) {
        }
    }

    private static MapEnhancementsConfiguration enhancements() {
        return new MapEnhancementsConfiguration(List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty());
    }

    private static RegistryKey<World> key(Identifier map) {
        return RegistryKey.of(RegistryKeys.WORLD, map);
    }

    /** A legacy map dimension as an old server had it: a live, empty world of its own. */
    private static ServerWorld legacyWorld(MinecraftServer server, Identifier map) {
        DimensionOptions options = new DimensionOptions(
                server.getRegistryManager().get(RegistryKeys.DIMENSION_TYPE).getEntry(DimensionTypes.OVERWORLD).orElseThrow(),
                new FlatChunkGenerator(new FlatChunkGeneratorConfig(Optional.of(RegistryEntryList.of()),
                        server.getRegistryManager().get(RegistryKeys.BIOME).getEntry(BiomeKeys.PLAINS).orElseThrow(), List.of())));
        return SlimeMapImports.createSourceWorld(server, key(map), options, null, null);
    }

    private static void register(MinecraftServer server, Identifier map, String name) {
        MapRegistry.getInstance().register(map, new MapRegistryEntry(map, name, Optional.empty(), enhancements(), 1, 16));
        SlimeMaps.registerMapKey(server, key(map));
    }

    private static @Nullable ServerWorld matchCopyOf(MinecraftServer server, Identifier map) {
        for (ServerWorld world : server.getWorlds()) {
            NativeSlimeWorld instance = NativeSlimeWorld.find(world);
            if (instance != null && !instance.editor() && instance.sourceKey().equals(key(map))) return world;
        }
        return null;
    }

    private static SlimeMaps.Status statusOf(MinecraftServer server, Identifier map) {
        SlimeMaps.Status status = SlimeMaps.status(server, key(map));
        if (status == null) throw new GameTestException(map + " is not managed");
        return status;
    }

    private static NbtCompound publishedMetadata(MinecraftServer server, Identifier map) throws Exception {
        SlimeTemplateStore store = new SlimeTemplateStore(
                dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
            return SlimeNbt.decode(archive.read("metadata.nbt"));
        }
    }

    private static NbtCompound publishedChunk(MinecraftServer server, Identifier map, ChunkPos pos) throws Exception {
        SlimeTemplateStore store = new SlimeTemplateStore(
                dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeImportLayout.templatesRoot(server.getSavePath(WorldSavePath.ROOT)));
        try (SlimeTemplateStore.Archive archive = store.open(map.toString())) {
            return SlimeNbt.decode(archive.read(SlimeChunkIo.entry("region", pos)));
        }
    }

    /** One terrain chunk of an unloaded source dimension, read from a copy of its region file: the source stays as it is. */
    private static NbtCompound sourceChunk(MinecraftServer server, Identifier map, ChunkPos pos) throws Exception {
        Path regions = ((SlimeServerAccessor) server).sparkdlc$getSession().getWorldDirectory(key(map)).resolve("region");
        String file = "r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca";
        Path copy = Files.createTempDirectory("sparkdlc-flow-source-");
        Files.copy(regions.resolve(file), copy.resolve(file));
        try (var storage = SlimeRegionStorageInvoker.sparkdlc$open(new StorageKey("gametest", key(map), "region"), copy, false)) {
            NbtCompound chunk = storage.getTagAt(pos);
            if (chunk == null) throw new GameTestException("the source of " + map + " holds no chunk at " + pos);
            return chunk;
        }
    }

    private static ServerCommandSource administrator(ServerWorld world) {
        return new ServerCommandSource(CommandOutput.DUMMY, Vec3d.ZERO, Vec2f.ZERO, world, 4, "SlimeMapFlowGameTest",
                Text.literal("SlimeMapFlowGameTest"), world.getServer(), null);
    }

    private static int run(ServerCommandSource source, String command) {
        try {
            return source.getServer().getCommandManager().getDispatcher().execute(command, source);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException failure) {
            throw new GameTestException("'" + command + "' failed: " + failure.getMessage());
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new GameTestException(message);
    }

    private static boolean near(Vec3d actual, Vec3d expected) {
        return actual.squaredDistanceTo(expected) < 1.0E-6;
    }

    // ---------------------------------------------------------------------------------------------
    // Entry point of a map without rooms (pure)
    // ---------------------------------------------------------------------------------------------

    /**
     * Wathe's stock geometry is the room-less case itself: the spawn is in the lobby, and the offset moves the ready
     * area into the train. A player at the spawn would land outside the play area, so the entry point must come
     * from the ready area.
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_flow_units_migration")
    public void roomlessLegacyMapEntersWhereTheOffsetPutItsReadyArea(TestContext context) {
        NbtCompound variables = new NbtCompound();
        new MapVariablesWorldComponent(context.getWorld()).writeToNbt(variables, context.getWorld().getRegistryManager());
        NbtCompound stock = new NbtCompound();
        stock.put("MapVariables", variables);

        expect(LegacyMapMigration.problems(stock).contains("outside_play_area"),
                "the stock legacy configuration is expected to need migration, found " + LegacyMapMigration.problems(stock));
        NbtCompound migrated = stock.copy();
        expect(LegacyMapMigration.migrate(migrated, null), "the stock room-less map was not migrated");
        MapEditConfig.OrientedPos spawn = MapEditConfig.spawnPos(migrated);
        // Ready-area centre (-915, 0, -360.5) + playAreaOffset (963, 121, -175), one block up.
        expect(spawn != null && near(spawn.pos(), new Vec3d(48, 122, -535.5)),
                "the derived entry point is not where Wathe moved the ready area: " + spawn);
        expect(MapEditConfig.playArea(migrated).contains(spawn.pos()), "the derived entry point is outside the play area");
        expect(spawn.yaw() == 90.0F && spawn.pitch() == 0.0F, "the legacy orientation was lost: " + spawn);
        expect(LegacyMapMigration.problems(migrated).isEmpty(),
                "the migrated stock map still fails validation: " + LegacyMapMigration.problems(migrated));
        expect(stock.getCompound("MapVariables").getDouble("spawnPosX") == -872.5, "migrate changed a tree it was not given");

        NbtCompound again = migrated.copy();
        expect(!LegacyMapMigration.migrate(again, null) && again.equals(migrated), "the migration is not idempotent");
        expect(LegacyMapMigration.migrated(stock).equals(migrated) && stock.getCompound("MapVariables").getDouble("spawnPosX") == -872.5,
                "the copying variant disagrees with the in-place one or changed its argument");

        // A standing check prefers a landing point with room for a player.
        Vec3d second = new Vec3d(48, 122, -537.125);
        NbtCompound picky = stock.copy();
        expect(LegacyMapMigration.migrate(picky, point -> near(point, second)),
                "no landing point was taken although one is standable");
        expect(near(MapEditConfig.spawnPos(picky).pos(), second),
                "the standable landing point was not preferred: " + MapEditConfig.spawnPos(picky));
        NbtCompound nowhere = stock.copy();
        expect(LegacyMapMigration.migrate(nowhere, point -> false)
                        && near(MapEditConfig.spawnPos(nowhere).pos(), new Vec3d(48, 122, -535.5)),
                "with nowhere to stand the first landing point inside the play area must still be used");

        // Nothing to derive from: the map is reported instead of guessed.
        NbtCompound noOffset = stock.copy();
        for (String axis : new String[]{"X", "Y", "Z"}) noOffset.getCompound("MapVariables").putInt("playAreaOffset" + axis, 0);
        expect(!LegacyMapMigration.migrate(noOffset, null), "a map without an offset was migrated from nothing");
        expect(LegacyMapMigration.problems(noOffset).contains("outside_play_area"),
                "a map nobody can enter passed validation: " + LegacyMapMigration.problems(noOffset));

        // A map with rooms enters through its rooms; its lobby spawn is not touched.
        NbtCompound rooms = stock.copy();
        MapEditConfig.writeRooms(rooms, List.of(new MapEditConfig.Room(
                List.of(MapEditConfig.spawnFrom(new Vec3d(10, 122, -535.5), 0, 0)), 4, null)));
        expect(!LegacyMapMigration.migrate(rooms, null), "a map with rooms had its spawn rewritten");
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // lobby.nbt adoption
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_flow_units_lobby")
    public void lobbyOfAWorldFromBeforeTheSharedLobbyIsAdoptedOnce(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld lobby = server.getOverworld();
        MapVariablesWorldComponent component = MapVariablesWorldComponent.KEY.get(lobby);
        Path file = server.getSavePath(WorldSavePath.ROOT).resolve(SharedLobbyConfig.FILE);
        NbtCompound before = new NbtCompound();
        component.writeToNbt(before, lobby.getRegistryManager());
        byte[] fileBefore = Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
        HashMap<Identifier, MapRegistryEntry> previousMaps = new HashMap<>(MapRegistry.getInstance().getMaps());
        try {
            Box area = new Box(100, 60, 100, 110, 64, 106);
            Vec3d spawn = new Vec3d(105.5, 61, 103.5);

            // 1. No file yet, a valid ready area in the overworld: kept, and written down.
            Files.deleteIfExists(file);
            component.setReadyArea(area);
            component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(spawn, 45, 10));
            SharedLobbyConfig.load(server);
            expect(area.equals(component.getReadyArea()), "the existing ready area was wiped: " + component.getReadyArea());
            expect(near(component.getSpawnPos().pos, spawn) && component.getSpawnPos().yaw == 45 && component.getSpawnPos().pitch == 10,
                    "the existing lobby spawn was replaced: " + component.getSpawnPos().pos);
            expect(Files.isRegularFile(file), "the adopted lobby was not written to " + SharedLobbyConfig.FILE);

            // 2. From then on the file is the lobby, whatever the component holds.
            component.setReadyArea(new Box(0, 0, 0, 0, 0, 0));
            component.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(new Vec3d(7, 7, 7), 0, 0));
            SharedLobbyConfig.load(server);
            expect(area.equals(component.getReadyArea()) && near(component.getSpawnPos().pos, spawn)
                            && component.getSpawnPos().yaw == 45 && component.getSpawnPos().pitch == 10,
                    "the adopted lobby did not come back from the file: " + component.getReadyArea() + " " + component.getSpawnPos().pos);

            // 3. Nothing valid to adopt: "not configured", and no file is invented.
            Files.deleteIfExists(file);
            component.setReadyArea(new Box(0, 0, 0, 0, 0, 0));
            SharedLobbyConfig.load(server);
            Box unset = component.getReadyArea();
            expect(unset.getLengthX() == 0 && unset.getLengthY() == 0 && unset.getLengthZ() == 0,
                    "a lobby without a ready area did not stay unconfigured: " + unset);
            expect(!Files.exists(file), "a lobby file was written for a world with nothing to adopt");
            expect(SlimeMaps.blocksAutoStart(lobby), "the countdown runs in a lobby without a ready area");

            // 4. Wathe's untouched default geometry is a lobby only where the stock map is: in an overworld that
            //    is itself a registered map. On a fresh server it must not arm anything.
            MapVariablesWorldComponent defaults = new MapVariablesWorldComponent(lobby);
            MapRegistry registry = MapRegistry.getInstance();
            registry.clear();
            component.setReadyArea(defaults.getReadyArea());
            component.setSpawnPos(defaults.getSpawnPos());
            SharedLobbyConfig.load(server);
            unset = component.getReadyArea();
            expect(unset.getLengthX() == 0 && !Files.exists(file),
                    "Wathe's default geometry became the lobby of an overworld that is no map: " + unset);
            Identifier overworld = World.OVERWORLD.getValue();
            registry.register(overworld, new MapRegistryEntry(overworld, "Stock", Optional.empty(), enhancements(), 1, 16));
            component.setReadyArea(defaults.getReadyArea());
            component.setSpawnPos(defaults.getSpawnPos());
            SharedLobbyConfig.load(server);
            expect(defaults.getReadyArea().equals(component.getReadyArea())
                            && near(component.getSpawnPos().pos, defaults.getSpawnPos().pos) && Files.isRegularFile(file),
                    "the stock map's own lobby was not adopted: " + component.getReadyArea());
        } finally {
            MapRegistry.getInstance().clear();
            previousMaps.forEach(MapRegistry.getInstance()::register);
            component.readFromNbt(before, lobby.getRegistryManager());
            component.sync();
            if (fileBefore == null) Files.deleteIfExists(file);
            else Files.write(file, fileBefore);
        }
        context.complete();
    }

    // ---------------------------------------------------------------------------------------------
    // The lifecycle: one sequential test, because maps, the vote and the lobby are server-wide singletons
    // ---------------------------------------------------------------------------------------------

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "slime_flow_lifecycle", tickLimit = 12000)
    public void legacyMapsNeverHoldTheLobby(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        // Restarting the lifecycle mid-test adopts the fixture lobby into the suite's kept save; put the file back.
        Path lobbyFile = server.getSavePath(WorldSavePath.ROOT).resolve(SharedLobbyConfig.FILE);
        byte[] lobbyFileBefore = Files.isRegularFile(lobbyFile) ? Files.readAllBytes(lobbyFile) : null;
        ServerWorld lobby = server.getOverworld();
        MapVotingComponent voting = MapVotingComponent.KEY.get(server.getScoreboard());
        MapVariablesWorldComponent lobbyAreas = MapVariablesWorldComponent.KEY.get(lobby);
        GameWorldComponent lobbyGame = GameWorldComponent.KEY.get(lobby);
        var lobbyTraits = TraitWorldComponent.KEY.get(lobby);
        var role = dev.doctor4t.wathe.api.WatheRoles.VETERAN;
        var otherRole = dev.doctor4t.wathe.api.WatheRoles.VIGILANTE;
        Identifier trait = Identifier.of("sparkdlc", "introverted");
        Identifier otherTrait = Identifier.of("sparkdlc", "anxiety");
        boolean roleBefore = lobbyGame.isRoleEnabled(role), otherRoleBefore = lobbyGame.isRoleEnabled(otherRole);
        boolean traitBefore = lobbyTraits.isTraitEnabled(trait), otherTraitBefore = lobbyTraits.isTraitEnabled(otherTrait);
        // Server-wide settings kept in world components: the lobby's values must be the round's.
        // 保存在世界组件里的全服设置：对局必须使用大厅的值。
        TabletWorldComponent lobbyTablet = TabletWorldComponent.KEY.get(lobby);
        DetectiveCaseWorldComponent lobbyCases = DetectiveCaseWorldComponent.KEY.get(lobby);
        int chancesBefore = lobbyTablet.emergencyMeetingChances(), voteTicksBefore = lobbyTablet.meetingDurationTicks();
        int chatTicksBefore = lobbyTablet.chatIntervalTicks(), suspectsBefore = lobbyCases.getSuspectLimit();
        float slotChanceBefore = lobbyTraits.getTraitSlotRollChance();
        int chances = chancesBefore + 3, voteTicks = voteTicksBefore + 340, chatTicks = chatTicksBefore + 50;
        int suspects = suspectsBefore == DetectiveCaseRules.MAX_SUSPECT_LIMIT
                ? DetectiveCaseRules.MIN_SUSPECT_LIMIT : DetectiveCaseRules.MAX_SUSPECT_LIMIT;
        // Never the default a fresh template has. / 绝不取新模板的默认值。
        float slotChance = slotChanceBefore == 0.35F ? 0.45F : 0.35F;
        LobbyMapResetComponent synced = LobbyMapResetComponent.KEY.get(server.getScoreboard());
        BlockPos origin = context.getAbsolutePos(new BlockPos(1, 2, 1));
        Vec3d inReadyArea = Vec3d.ofBottomCenter(origin.up());
        Vec3d outsideReadyArea = Vec3d.ofBottomCenter(origin.add(40, 1, 0));

        HashMap<Identifier, MapRegistryEntry> previousMaps = new HashMap<>(MapRegistry.getInstance().getMaps());
        NbtCompound lobbyBefore = new NbtCompound();
        lobbyAreas.writeToNbt(lobbyBefore, lobby.getRegistryManager());
        GameMode modeBefore = lobbyGame.getGameMode();
        ProbeGameMode mode = new ProbeGameMode(Identifier.of("sparkdlc_gametest", "flow_mode"), 1);
        ProbeMapEffect effect = new ProbeMapEffect(Identifier.of("sparkdlc_gametest", "flow_effect"));
        AtomicReference<ServerPlayerEntity> stranded = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> voter = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> editor = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> entrant = new AtomicReference<>();
        AtomicReference<ServerPlayerEntity> rejoiner = new AtomicReference<>();
        // Logs in while the self-select opening is held in the copy. / 在自选开局阶段于副本中被按住期间登录。
        AtomicReference<ServerPlayerEntity> lateLogin = new AtomicReference<>();
        AtomicReference<ServerWorld> copy = new AtomicReference<>();
        AtomicReference<CompletableFuture<SourceMapRetirement.Inspection>> retirement = new AtomicReference<>();
        int[] quiet = {0};
        GameMode dualSelect = WatheGameModes.GAME_MODES.get(DualSelectService.MODE_ID);
        DualRoleSelectionComponent pick = DualRoleSelectionComponent.KEY.get(server.getScoreboard());
        List<ServerPlayerEntity> table = new ArrayList<>();
        AtomicReference<ServerPlayerEntity> outsider = new AtomicReference<>();
        int[] startsBefore = {0};
        GameMode selfSelect = WatheGameModes.GAME_MODES.get(SelfSelectService.MODE_ID);
        SelfSelectComponent opening = SelfSelectComponent.KEY.get(server.getScoreboard());
        AtomicReference<Object> held = new AtomicReference<>();
        // The server tick and the opening's ticks left when the test first saw it in the copy.
        // 测试第一次在副本里看到开局阶段时的服务器刻，以及当时开局阶段剩余的刻数。
        int[] firstSeen = {0, 0};
        Map<UUID, Role> shownRoles = new HashMap<>();
        Map<UUID, List<Identifier>> shownTraits = new HashMap<>();

        List<Step> steps = new ArrayList<>();

        // 1. A legacy map as an old server left it: the play area still shows the last round, the only clean copy
        //    is the reset template, the spawn and ready area are the map's own lobby, and somebody logged out inside.
        steps.add(new Step("legacy-map-fixture", ctx -> {
            voting.reset();
            MapRegistry.getInstance().clear();
            lobbyAreas.setReadyArea(new Box(origin).expand(4));
            lobbyAreas.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(outsideReadyArea, 0, 0));

            ServerWorld legacy = legacyWorld(server, MAP_A);
            GameWorldComponent.KEY.get(legacy).setRoleEnabled(role, false);
            TraitWorldComponent.KEY.get(legacy).setTraitEnabled(trait, false);
            for (int x = 0; x <= 4; x++) {
                for (int z = 0; z <= 4; z++) legacy.setBlockState(new BlockPos(x, 64, z), Blocks.STONE.getDefaultState());
            }
            legacy.setBlockState(new BlockPos(2, 65, 2), Blocks.GOLD_BLOCK.getDefaultState());
            legacy.setBlockState(DIRT_LEFT_BY_A_ROUND, Blocks.TNT.getDefaultState());
            MapVariablesWorldComponent areas = MapVariablesWorldComponent.KEY.get(legacy);
            areas.setResetTemplateArea(TEMPLATE);
            areas.setResetPasteOffset(PASTE_OFFSET);
            areas.setPlayArea(PLAY_AREA);
            areas.setReadyArea(LEGACY_READY_AREA);
            areas.setPlayAreaOffset(PLAY_AREA_OFFSET);
            areas.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(LEGACY_SPAWN, 180, 0));
            areas.setSpectatorSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(SPECTATOR_SPAWN, 0, 0));
            expect(!legacy.getBlockState(FLOOR).isOf(Blocks.STONE) && legacy.getBlockState(DIRT_LEFT_BY_A_ROUND).isOf(Blocks.TNT),
                    "the fixture play area is expected to be dirty before the capture");
            stranded.set(onlineActor(legacy, "FlowStranded", LEGACY_SPAWN));
            register(server, MAP_A, "Flow A");
            expect(MapControl.PREPARING_REASON.equals(SlimeMaps.voteBlock(server, MAP_A)),
                    "a map without a template is offered in the vote: " + SlimeMaps.voteBlock(server, MAP_A));
            return true;
        }, 20));

        // 2. The first capture publishes: clean, migrated, valid, and nobody is left in the legacy dimension.
        steps.add(new Step("legacy-map-captured", ctx -> {
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(status.phase() != SlimeMaps.Phase.FAILED, "the legacy capture failed: " + status.failure());
            if (!status.hasTemplate() || status.phase() != SlimeMaps.Phase.IDLE) return false;
            expect(status.problems().isEmpty(), "the migrated legacy map needs configuration: " + status.problems());
            expect(!MapControl.isClosed(server, MAP_A) && SlimeMaps.voteBlock(server, MAP_A) == null,
                    "a valid converted map is kept out of the vote: " + SlimeMaps.voteBlock(server, MAP_A));
            NbtCompound metadata = publishedMetadata(server, MAP_A);
            MapEditConfig.OrientedPos spawn = MapEditConfig.spawnPos(metadata);
            expect(spawn != null && near(spawn.pos(), DERIVED_SPAWN) && spawn.yaw() == 180,
                    "the template does not carry the derived match spawn: " + spawn);
            expect(stranded.get().getServerWorld() == lobby,
                    "a player inside the legacy dimension was captured with it instead of being moved to the lobby");
            return true;
        }, 2400));

        steps.add(new Step("legacy-dimension-unloaded", ctx -> server.getWorld(key(MAP_A)) == null, 200));

        // 2b. The converted source, as the reset paste and the unload after the capture left it on disk, is still
        //     what the template was captured from: retiring a freshly migrated legacy map asks for the map id and
        //     nothing else. The unload saves the pasted chunk once more (its light was computed after the paste),
        //     and that is no change to the map. The capture itself waited for that light: the template's chunk is
        //     the chunk the unload saved, light included.
        //     转换后的原图——经过重置粘贴、以及捕获之后的那次卸载——在磁盘上仍是模板取材时的样子：刚迁移完的旧地图退役时
        //     只需要输入地图 id。卸载会把粘贴过的区块再保存一次（它的光照是粘贴之后才算出来的），这不算对地图的改动。
        //     捕获本身等过了这份光照：模板里的区块就是卸载保存的那个区块，光照也一致。
        steps.add(new Step("converted-source-verifies-for-retirement", ctx -> {
            if (retirement.get() == null) retirement.set(SourceMapRetirement.inspect(server, MAP_A));
            if (!retirement.get().isDone()) return false;
            SourceMapRetirement.Inspection inspection = retirement.get().join();
            expect(inspection.failure() == null && inspection.templateVerified(),
                    "the template of the migrated legacy map does not verify: " + inspection.failure());
            expect(inspection.deletableFiles() > 0, "the converted source left no file to compare with its record");
            SlimeSourceManifest.Check source = inspection.source();
            expect(source != null && source.state() == SlimeSourceManifest.State.VERIFIED && source.files() == 0,
                    "a legacy source nobody touched after its first capture is reported as changed: " + source);
            expect(inspection.notes().stream().anyMatch(note -> note.startsWith("source_verified:")),
                    "the inspection does not say the source was compared: " + inspection.notes());
            expect(MAP_A.toString().equals(inspection.requiredConfirmation()),
                    "retiring a freshly migrated legacy map asks for more than its id: " + inspection.requiredConfirmation());
            NbtCompound captured = publishedChunk(server, MAP_A, new ChunkPos(0, 0));
            NbtCompound unloaded = sourceChunk(server, MAP_A, new ChunkPos(0, 0));
            expect(captured.contains("sections") && Objects.equals(captured.get("sections"), unloaded.get("sections"))
                            && captured.getBoolean("isLightOn") && unloaded.getBoolean("isLightOn"),
                    "the template froze the light from before the reset paste: its pasted chunk differs from the one the unload saved");
            return true;
        }, 2400));

        // 3. The match copy holds the reset template's map, not the state the last round left behind, and its
        //    component enters at the derived spawn.
        steps.add(new Step("select-legacy-map", ctx -> {
            removeOnline(stranded.getAndSet(null));
            voter.set(onlineActor(lobby, "FlowVoter", outsideReadyArea));
            SlimeMaps.selected(server, MAP_A);
            return true;
        }, 20));

        steps.add(new Step("match-copy-is-clean", ctx -> {
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(status.phase() != SlimeMaps.Phase.FAILED, "preparing the legacy map failed: " + status.failure());
            expect(status.problems().isEmpty(), "the prepared legacy map was reported as unconfigured: " + status.problems());
            if (status.phase() != SlimeMaps.Phase.READY) return false;
            ServerWorld runtime = matchCopyOf(server, MAP_A);
            expect(runtime != null, "READY without a match copy");
            copy.set(runtime);
            expect(runtime.getBlockState(FLOOR).isOf(Blocks.STONE) && runtime.getBlockState(SCENERY).isOf(Blocks.GOLD_BLOCK),
                    "the capture did not wait for the legacy reset: the play area was captured without its template");
            expect(runtime.getBlockState(DIRT_LEFT_BY_A_ROUND).isAir(),
                    "the template still holds what the last round left behind: " + runtime.getBlockState(DIRT_LEFT_BY_A_ROUND));
            MapVariablesWorldComponent areas = MapVariablesWorldComponent.KEY.get(runtime);
            expect(near(areas.getSpawnPos().pos, DERIVED_SPAWN), "the match copy spawns at " + areas.getSpawnPos().pos);
            expect(areas.getPlayArea().contains(areas.getSpawnPos().pos), "the match spawn is outside the play area");
            expect(!SlimeMaps.blocksAutoStart(lobby), "a ready map still parks the lobby countdown");
            return true;
        }, 2400));

        // 4. Nobody who counts is ready. Wathe's own count would see the editor standing in the ready area and start
        //    the round in the lobby itself; the start must be refused, and a start that slipped through must not
        //    initialise there either.
        steps.add(new Step("no-round-in-the-lobby", ctx -> {
            editor.set(onlineActor(lobby, "FlowEditor", inReadyArea));
            SlimeMapEdits.open(server, MAP_A, editor.get());
            expect(VoteParticipation.isToolUser(editor.get()), "the editor has no editing membership");
            expect(lobbyAreas.getReadyArea().contains(editor.get().getPos()), "the editor does not stand in the ready area");
            GameFunctions.startGame(lobby, mode, effect, 200);
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE,
                    "a start with only a tool user in the ready area was accepted: " + lobbyGame.getGameStatus());

            lobbyGame.setGameMode(mode);
            lobbyGame.setGameStatus(GameWorldComponent.GameStatus.STARTING);
            lobbyGame.setFade(60);
            GameFunctions.initializeGame(lobby);
            expect(mode.initializedWorld.get() == null, "a round was initialised in the shared lobby");
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE && lobbyGame.getFade() == 0,
                    "the stray start was not put back: " + lobbyGame.getGameStatus() + " fade " + lobbyGame.getFade());
            quiet[0] = 0;
            return true;
        }, 20));

        steps.add(new Step("lobby-stays-idle", ctx -> {
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE && mode.initializedWorld.get() == null,
                    "the lobby left INACTIVE on its own: " + lobbyGame.getGameStatus());
            return ++quiet[0] >= 80;
        }, 100));

        steps.add(new Step("editor-leaves", ctx -> {
            SlimeMapEdits.close(editor.get());
            removeOnline(editor.getAndSet(null));
            return true;
        }, 20));

        // 5. A real start: the roster leaves the lobby's ready area and enters the legacy map at the derived spawn,
        //    which is where such a map used to throw.
        steps.add(new Step("copy-ready-for-the-round", ctx -> {
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(status.phase() != SlimeMaps.Phase.FAILED, "the legacy map failed before its round: " + status.failure());
            if (status.phase() != SlimeMaps.Phase.READY || matchCopyOf(server, MAP_A) == null) return false;
            copy.set(matchCopyOf(server, MAP_A));
            var instance = NativeSlimeWorld.find(copy.get());
            var config = instance.configDocument();
            expect(MapSelectionSettings.choice(config, MapSelectionSettings.Kind.ROLE, role.identifier()) == MapSelectionSettings.Choice.DISABLED
                    && MapSelectionSettings.choice(config, MapSelectionSettings.Kind.TRAIT, trait) == MapSelectionSettings.Choice.DISABLED,
                    "the source dimension bans did not survive capture");
            MapSelectionSettings.set(config, MapSelectionSettings.Kind.ROLE, otherRole.identifier(), MapSelectionSettings.Choice.ENABLED);
            MapSelectionSettings.set(config, MapSelectionSettings.Kind.TRAIT, otherTrait, MapSelectionSettings.Choice.ENABLED);
            // The lobby's vigilante dividend stays inherited. / 义警除数沿用大厅的。
            lobbyGame.setKillerDividend(6);
            lobbyGame.setVigilanteDividend(7);
            MapRules.set(config, MapRules.Field.KILLER_DIVIDEND, 4);
            MapRules.set(config, MapRules.Field.THIRD_FACTION_DIVIDEND, 13);
            instance.updateConfiguration(config, instance.configuration());
            lobbyGame.setRoleEnabled(role, true);
            lobbyGame.setRoleEnabled(otherRole, false);
            lobbyTraits.setTraitEnabled(trait, true);
            lobbyTraits.setTraitEnabled(otherTrait, false);
            // Set on the lobby alone, with the copy already built from its template: only the round start can
            // bring them over. / 只设置在大厅上，而副本已由模板建成：只有开局流程能把它们带过去。
            lobbyTablet.setEmergencyMeetingChances(chances);
            lobbyTablet.setMeetingDurationTicks(voteTicks);
            lobbyTablet.setChatIntervalTicks(chatTicks);
            lobbyCases.setSuspectLimit(suspects);
            lobbyTraits.setTraitSlotRollChance(slotChance);
            TabletWorldComponent copyTablet = TabletWorldComponent.KEY.get(copy.get());
            expect(copyTablet.emergencyMeetingChances() != chances && copyTablet.meetingDurationTicks() != voteTicks
                    && copyTablet.chatIntervalTicks() != chatTicks
                    && DetectiveCaseWorldComponent.KEY.get(copy.get()).getSuspectLimit() != suspects
                    && TraitWorldComponent.KEY.get(copy.get()).getTraitSlotRollChance() != slotChance,
                    "the prepared copy already has the lobby's settings: the fixture proves nothing");
            entrant.set(onlineActor(lobby, "FlowEntrant", inReadyArea));
            GameFunctions.startGame(lobby, mode, effect, 200);
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.STARTING, "the lobby did not begin its start fade");
            return true;
        }, 2400));

        steps.add(new Step("round-enters-at-the-derived-spawn", ctx -> {
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(status.phase() != SlimeMaps.Phase.FAILED && status.problems().isEmpty(),
                    "the round could not start on the legacy map: " + status.failure() + " " + status.problems());
            if (mode.initializedWorld.get() == null) return false;
            expect(mode.initializedWorld.get() == copy.get(), "the round was initialised outside the match copy");
            var arenaGame = GameWorldComponent.KEY.get(copy.get());
            var arenaTraits = TraitWorldComponent.KEY.get(copy.get());
            expect(!arenaGame.isRoleEnabled(role) && arenaGame.isRoleEnabled(otherRole)
                    && !arenaTraits.isTraitEnabled(trait) && arenaTraits.isTraitEnabled(otherTrait), "map choices did not override lobby settings");
            expect(lobbyGame.isRoleEnabled(role) && !lobbyGame.isRoleEnabled(otherRole)
                    && lobbyTraits.isTraitEnabled(trait) && !lobbyTraits.isTraitEnabled(otherTrait), "map choices leaked to the lobby");
            TabletWorldComponent arenaTablet = TabletWorldComponent.KEY.get(copy.get());
            expect(arenaTablet.emergencyMeetingChances() == chances && arenaTablet.meetingDurationTicks() == voteTicks
                    && arenaTablet.chatIntervalTicks() == chatTicks,
                    "the round did not take the lobby's tablet settings: " + arenaTablet.emergencyMeetingChances() + " chances, "
                            + arenaTablet.meetingDurationTicks() + " vote ticks, " + arenaTablet.chatIntervalTicks() + " chat ticks");
            expect(DetectiveCaseWorldComponent.KEY.get(copy.get()).getSuspectLimit() == suspects,
                    "the round did not take the lobby's suspect limit: "
                            + DetectiveCaseWorldComponent.KEY.get(copy.get()).getSuspectLimit());
            expect(arenaTraits.getTraitSlotRollChance() == slotChance,
                    "the round did not take the lobby's trait slot chance: " + arenaTraits.getTraitSlotRollChance());
            expect(arenaGame.getKillerDividend() == 4 && arenaGame.getVigilanteDividend() == 7
                    && ThirdFactionDraw.settings(copy.get()).dividend() == 13, "the round does not use the map's dividends");
            expect(lobbyGame.getKillerDividend() == 6 && ThirdFactionDraw.settings(lobby).dividend() != 13,
                    "the map's dividends leaked to the lobby");
            expect(mode.initializedPlayers.equals(List.of(entrant.get().getUuid())), "wrong roster: " + mode.initializedPlayers);
            expect(entrant.get().getServerWorld() == copy.get() && entrant.get().getPos().distanceTo(DERIVED_SPAWN) < 2,
                    "the entrant is not at the derived spawn: " + entrant.get().getServerWorld().getRegistryKey().getValue()
                            + " " + entrant.get().getPos());
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE, "the round leaked into the lobby");
            expect(status.phase() == SlimeMaps.Phase.ACTIVE, "the map is not ACTIVE: " + status.phase());
            return true;
        }, 200));

        // 5a. The same settings changed by command while the round runs. The tablet's and the Detective's apply at
        //     once wherever a round is, from anywhere; the trait pool is written in the lobby and where the
        //     command is run, so a lobby command leaves the map's own choices in the running match alone.
        // 5a. 对局进行中用命令修改同样的设置。平板与侦探的设置无论在哪里执行都立即作用于对局所在之处；词条池写入大厅以及命令
        //     执行处，因此大厅里的命令不会动进行中对局里地图自己的选择。
        steps.add(new Step("commands-reach-the-round-and-the-lobby", ctx -> {
            ServerWorld arena = copy.get();
            ServerCommandSource inLobby = administrator(lobby), inArena = administrator(arena);
            TabletWorldComponent arenaTablet = TabletWorldComponent.KEY.get(arena);
            DetectiveCaseWorldComponent arenaCases = DetectiveCaseWorldComponent.KEY.get(arena);
            var arenaTraits = TraitWorldComponent.KEY.get(arena);
            Map<ServerWorld, int[]> before = new HashMap<>();
            for (ServerWorld loaded : server.getWorlds()) {
                TabletWorldComponent tablet = TabletWorldComponent.KEY.get(loaded);
                before.put(loaded, new int[] {tablet.emergencyMeetingChances(), tablet.meetingDurationTicks(),
                        tablet.chatIntervalTicks(), DetectiveCaseWorldComponent.KEY.get(loaded).getSuspectLimit()});
            }
            try {
                int seconds = voteTicks / 20 + 7;
                run(inLobby, "sparkdlc voteTime " + seconds);
                run(inLobby, "sparkdlc emergencyMeetingChances " + (chances + 1));
                run(inArena, "sparkdlc tabletChatInterval 4.5");
                run(inArena, "sparkdlc detectiveCaseLimit " + suspectsBefore);
                for (ServerWorld world : List.of(lobby, arena)) {
                    TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
                    expect(tablet.meetingDurationTicks() == seconds * 20 && tablet.emergencyMeetingChances() == chances + 1
                                    && tablet.chatIntervalTicks() == 90
                                    && DetectiveCaseWorldComponent.KEY.get(world).getSuspectLimit() == suspectsBefore,
                            "a tablet or Detective setting command did not reach " + world.getRegistryKey().getValue());
                }
            } finally {
                before.forEach((world, values) -> {
                    TabletWorldComponent tablet = TabletWorldComponent.KEY.get(world);
                    tablet.setEmergencyMeetingChances(values[0]);
                    tablet.setMeetingDurationTicks(values[1]);
                    tablet.setChatIntervalTicks(values[2]);
                    DetectiveCaseWorldComponent.KEY.get(world).setSuspectLimit(values[3]);
                });
            }
            expect(arenaTablet.emergencyMeetingChances() == chances && arenaCases.getSuspectLimit() == suspects,
                    "the round's settings were not put back");

            // From the lobby: the lobby alone. The match keeps what its map chose (trait off, otherTrait on).
            // 在大厅执行：只改大厅。对局保留其地图的选择（trait 关、otherTrait 开）。
            int percent = Math.round(slotChance * 100) + 10;
            expect(run(inLobby, "sparkdlc traitSlotRollChance " + percent) == percent
                            && run(inLobby, "sparkdlc traitSlotRollChance") == percent
                            && run(inArena, "sparkdlc traitSlotRollChance") == Math.round(slotChance * 100),
                    "a lobby trait slot command changed the running match, or did not change the lobby");
            run(inLobby, "sparkdlc enableTrait " + otherTrait);
            run(inLobby, "sparkdlc disableTrait " + otherTrait);
            run(inLobby, "sparkdlc disableTrait " + trait);
            run(inLobby, "sparkdlc enableTrait " + trait);
            expect(!arenaTraits.isTraitEnabled(trait) && arenaTraits.isTraitEnabled(otherTrait)
                            && lobbyTraits.isTraitEnabled(trait) && !lobbyTraits.isTraitEnabled(otherTrait),
                    "a lobby trait command undid the map's choices in the running match");
            // From inside the match: the match and the lobby, so the change outlives the round.
            // 在对局里执行：对局和大厅都改，因此改动不会随这一局结束而消失。
            run(inArena, "sparkdlc enableTrait " + trait);
            expect(arenaTraits.isTraitEnabled(trait) && lobbyTraits.isTraitEnabled(trait),
                    "enableTrait run in a match did not enable the trait there");
            run(inArena, "sparkdlc disableTrait " + trait);
            expect(!arenaTraits.isTraitEnabled(trait) && !lobbyTraits.isTraitEnabled(trait),
                    "disableTrait run in a match did not reach the lobby: the next round would have the trait again");
            expect(run(inArena, "sparkdlc traitSlotRollChance " + (percent + 10)) == percent + 10
                            && Math.round(arenaTraits.getTraitSlotRollChance() * 100) == percent + 10
                            && Math.round(lobbyTraits.getTraitSlotRollChance() * 100) == percent + 10,
                    "traitSlotRollChance run in a match did not reach both the match and the lobby");
            lobbyTraits.setTraitEnabled(trait, true);
            lobbyTraits.setTraitSlotRollChance(slotChance);
            arenaTraits.setTraitSlotRollChance(slotChance);
            return true;
        }, 20));

        steps.add(new Step("non-roster-and-late-join-spectate", ctx -> {
            ServerWorld arena = copy.get();
            expect(voter.get().isSpectator() && voter.get().getServerWorld() == arena
                    && near(voter.get().getPos(), SPECTATOR_SPAWN), "the player outside the ready area did not spectate");
            rejoiner.set(onlineActor(lobby, "FlowLateJoin", outsideReadyArea));
            SlimeMaps.joined(rejoiner.get());
            return true;
        }, 20));
        steps.add(new Step("single-round-and-late-join-spawn", ctx -> {
            ServerWorld arena = copy.get();
            if (rejoiner.get().getServerWorld() != arena) return false;
            expect(rejoiner.get().isSpectator() && near(rejoiner.get().getPos(), SPECTATOR_SPAWN),
                    "the late join did not enter the spectator spawn");
            boolean entrantWasSpectator = entrant.get().isSpectator();
            GameFunctions.startGame(lobby, mode, effect, 200);
            GameFunctions.initializeGame(arena);
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE
                    && statusOf(server, MAP_A).phase() == SlimeMaps.Phase.ACTIVE
                    && matchCopyOf(server, MAP_A) == arena, "a duplicate start disturbed the active match");
            expect(mode.initializationCount == 1 && mode.initializedPlayers.equals(List.of(entrant.get().getUuid()))
                    && entrant.get().isSpectator() == entrantWasSpectator,
                    "a duplicate start reran role assignment or changed the entrant's game mode");
            removeOnline(rejoiner.getAndSet(null));
            return true;
        }, 40));

        // 5b. The server stops in the middle of that round: the round is finalized like any other before its copy
        //     goes away, nobody is left in it, and no vote is opened for a server that is going down. The lifecycle
        //     is then started again, as the next boot does.
        steps.add(new Step("server-stop-finalizes-the-round", ctx -> {
            ServerWorld runtime = copy.get();
            expect(mode.finalizedWorld.get() == null, "the round was finalized before anything ended it");
            SlimeMaps.stop(server);
            expect(mode.finalizedWorld.get() == runtime, "the running round was dropped without being finalized");
            expect(GameWorldComponent.KEY.get(runtime).getGameStatus() == GameWorldComponent.GameStatus.INACTIVE,
                    "the round was left running in a world that is going away");
            expect(entrant.get().getServerWorld() == lobby, "a player was left in the disposed match copy");
            expect(matchCopyOf(server, MAP_A) == null, "the match copy survived the stop");
            expect(!voting.isVotingActive(), "a map vote was opened while the server stops");
            SlimeMaps.clear(server);
            SlimeMaps.start(server);
            // Start-up restores the lobby from its file; the fixture's lobby is authored again.
            lobbyAreas.setReadyArea(new Box(origin).expand(4));
            lobbyAreas.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(outsideReadyArea, 0, 0));
            expect(statusOf(server, MAP_A).hasTemplate() && SlimeMaps.voteBlock(server, MAP_A) == null,
                    "the converted map is not votable after a restart of the lifecycle");
            return true;
        }, 20));

        // 6. A map that cannot be captured fails. It is out of the vote with its own reason, and a join inside its
        //    still-loaded legacy dimension is routed to the lobby with the join-time wipe.
        steps.add(new Step("register-broken-map", ctx -> {
            removeOnline(entrant.getAndSet(null));
            voting.reset();
            // No source dimension is loaded for B: its first capture cannot run.
            register(server, MAP_B, "Flow B");
            return true;
        }, 20));

        steps.add(new Step("broken-map-is-out-of-the-vote", ctx -> {
            SlimeMaps.Status status = statusOf(server, MAP_B);
            if (status.phase() != SlimeMaps.Phase.FAILED) return false;
            expect(status.failure() != null && !status.failure().isBlank(), "a failure without a diagnostic for the operator");
            List<MapVotingComponent.VotingMapEntry> available = new ArrayList<>();
            available.add(new MapVotingComponent.VotingMapEntry(MAP_A, "Flow A", "", 1, 16));
            available.add(new MapVotingComponent.VotingMapEntry(MAP_B, "Flow B", "", 1, 16));
            List<MapVotingComponent.UnavailableMapEntry> unavailable = new ArrayList<>();
            MapControl.removeClosedMaps(server, available, unavailable);
            expect(available.size() == 1 && available.get(0).dimensionId().equals(MAP_A),
                    "the failed map is still offered in the vote: " + available);
            expect(unavailable.size() == 1 && unavailable.get(0).dimensionId().equals(MAP_B)
                            && MapControl.FAILED_REASON.equals(unavailable.get(0).reason()),
                    "the failed map is not listed with its reason: " + unavailable);

            ServerWorld legacy = legacyWorld(server, MAP_B);
            rejoiner.set(onlineActor(legacy, "FlowRejoiner", new Vec3d(0.5, 80, 0.5)));
            rejoiner.get().getInventory().setStack(0, new ItemStack(Items.DIAMOND));
            HeadsetSlots.set(rejoiner.get(), new ItemStack(SparkDlcItems.comTac()));
            SlimeMaps.joined(rejoiner.get());
            return true;
        }, 400));

        steps.add(new Step("join-in-a-legacy-dimension-lands-in-the-lobby", ctx -> {
            if (rejoiner.get().getServerWorld() != lobby) return false;
            expect(rejoiner.get().getInventory().isEmpty(), "the join route kept the inventory");
            expect(HeadsetSlots.get(rejoiner.get()).isEmpty(), "the join route kept the headset slot");
            expect(near(rejoiner.get().getPos(), SlimeMaps.lobbySpawn(lobby).pos), "the join did not land at the lobby spawn");
            removeOnline(rejoiner.getAndSet(null));
            return true;
        }, 40));

        // 7. The broken map becomes the selection (a vote can end on a map that broke meanwhile). The lobby is
        //    parked, clients are told so, and the server replaces the map on its own: with one other votable map
        //    Wathe selects it directly.
        steps.add(new Step("select-broken-map", ctx -> {
            expect(statusOf(server, MAP_A).phase() != SlimeMaps.Phase.FAILED, "map A failed: " + statusOf(server, MAP_A).failure());
            SlimeMaps.selected(server, MAP_B);
            expect(SlimeMaps.blocksAutoStart(lobby), "the countdown runs towards a map that cannot host a round");
            GameFunctions.startGame(lobby, mode, effect, 200);
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE,
                    "a start on a failed map was accepted: " + lobbyGame.getGameStatus());
            return true;
        }, 20));

        steps.add(new Step("lobby-recovers-on-its-own", ctx -> {
            expect(statusOf(server, MAP_B).phase() == SlimeMaps.Phase.FAILED, "the broken map stopped being failed");
            if (!MAP_A.equals(voting.getLastSelectedDimension())) return false;
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(status.phase() != SlimeMaps.Phase.FAILED, "the replacement map failed: " + status.failure());
            if (status.phase() != SlimeMaps.Phase.READY) return false;
            expect(!voting.isVotingActive(), "a vote is still open although the map was selected directly");
            if (SlimeMaps.blocksAutoStart(lobby) || synced.isAutoStartHeld()) return false;
            return true;
        }, 2400));

        steps.add(new Step("auto-start-hold-reaches-clients", ctx -> {
            var encoded = new net.minecraft.network.RegistryByteBuf(io.netty.buffer.Unpooled.buffer(), lobby.getRegistryManager());
            try {
                LobbyMapResetComponent mirrored = new LobbyMapResetComponent(new net.minecraft.scoreboard.Scoreboard());
                synced.setAutoStartHeld(true);
                synced.writeSyncPacket(encoded, null);
                mirrored.applySyncPacket(encoded);
                expect(mirrored.isAutoStartHeld() && mirrored.getProgress() == synced.getProgress()
                                && mirrored.getLoadDurationMillis() == synced.getLoadDurationMillis(),
                        "the auto-start hold did not reach the client copy");
                encoded.clear();
                synced.setAutoStartHeld(false);
                synced.writeSyncPacket(encoded, null);
                mirrored.applySyncPacket(encoded);
                expect(!mirrored.isAutoStartHeld(), "the released hold did not reach the client copy");
            } finally {
                encoded.release();
            }
            return true;
        }, 20));

        // 8. A legacy map nobody can enter (no rooms, the spawn outside the play area, nothing to derive it from)
        //    is captured, then closed for voting with the reason an administrator can act on.
        steps.add(new Step("unconfigured-legacy-map", ctx -> {
            ServerWorld legacy = legacyWorld(server, MAP_C);
            MapVariablesWorldComponent areas = MapVariablesWorldComponent.KEY.get(legacy);
            areas.setResetTemplateArea(new Box(0, 0, 0, 0, 0, 0));
            areas.setResetPasteOffset(Vec3i.ZERO);
            areas.setPlayArea(PLAY_AREA);
            areas.setReadyArea(LEGACY_READY_AREA);
            areas.setPlayAreaOffset(Vec3i.ZERO);
            areas.setSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(LEGACY_SPAWN, 0, 0));
            areas.setSpectatorSpawnPos(new MapVariablesWorldComponent.PosWithOrientation(SPECTATOR_SPAWN, 0, 0));
            register(server, MAP_C, "Flow C");
            return true;
        }, 20));

        steps.add(new Step("unconfigured-map-is-closed-with-its-reason", ctx -> {
            SlimeMaps.Status status = statusOf(server, MAP_C);
            expect(status.phase() != SlimeMaps.Phase.FAILED, "an unconfigured map is not a failed one: " + status.failure());
            if (!status.hasTemplate()) return false;
            expect(status.problems().contains("outside_play_area"), "the status names no reason: " + status.problems());
            expect(MapControl.isClosed(server, MAP_C), "a map nobody can enter was left open for voting");
            expect(MapControl.INCOMPLETE_REASON.equals(SlimeMaps.voteBlock(server, MAP_C)),
                    "wrong vote reason for an unconfigured map: " + SlimeMaps.voteBlock(server, MAP_C));
            expect(MAP_A.equals(voting.getLastSelectedDimension()) && statusOf(server, MAP_A).phase() != SlimeMaps.Phase.FAILED,
                    "another map's configuration problem disturbed the selected map");
            return true;
        }, 2400));

        // 9. A dual-select round. Its opening pick holds Wathe's start: the dispatcher's own initializeGame call comes
        //    back with the copy still STARTING, and Wathe asks again every tick until the pick is over. The copy must
        //    stay the round's place all that time: the players wait in it, then the round starts there, once.
        // 9. 一局双选。开局抉择会按住 Wathe 的开局：分发流程自己的那次 initializeGame 调用返回时副本仍是 STARTING，此后 Wathe
        //    每刻再问一次，直到抉择结束。这期间副本必须一直是这一局的所在：玩家在里面等待，随后对局就在那里开始，且只开始一次。
        steps.add(new Step("dual-select-round-leaves-the-lobby", ctx -> {
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(status.phase() != SlimeMaps.Phase.FAILED, "map A failed before the dual-select round: " + status.failure());
            if (status.phase() != SlimeMaps.Phase.READY || matchCopyOf(server, MAP_A) == null) return false;
            copy.set(matchCopyOf(server, MAP_A));
            expect(dualSelect != null, "the dual-select mode is not registered");
            expect(pick.phase() == DualRoleSelectionComponent.Phase.IDLE, "a dual-select pick is already running");
            for (int seat = 0; seat < 12; seat++) table.add(onlineActor(lobby, "FlowDual" + seat, inReadyArea));
            countDualSelectStarts();
            startsBefore[0] = dualSelectStarts;
            GameFunctions.startGame(lobby, dualSelect, effect, dualSelect.defaultStartTime * 60 * 20);
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.STARTING,
                    "the lobby did not begin the start fade of the dual-select round");
            return true;
        }, 2400));

        steps.add(new Step("dual-select-pick-waits-in-the-copy", ctx -> {
            ServerWorld arena = copy.get();
            if (table.get(0).getServerWorld() != arena) {
                expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.STARTING,
                        "the dual-select start was dropped before its players left the lobby");
                return false;
            }
            GameWorldComponent.GameStatus arenaStatus = GameWorldComponent.KEY.get(arena).getGameStatus();
            expect(arenaStatus != GameWorldComponent.GameStatus.INACTIVE,
                    "the start held for the pick was refused: the copy is INACTIVE with its " + arena.getPlayers().size()
                            + " players inside, pick " + pick.phase());
            expect(arenaStatus == GameWorldComponent.GameStatus.STARTING && pick.phase() == DualRoleSelectionComponent.Phase.CHOOSING,
                    "the preview offered nobody a pick (copy " + arenaStatus + ", pick " + pick.phase() + "): the fixture proves nothing");
            // The hold can undo a teleport, but not an inventory wipe. The same sweep must still reset a bystander.
            // 按住开局能把传送走的玩家拉回来，却不能恢复背包。同一次清理仍须重置名单外的玩家。
            ServerPlayerEntity participant = table.getFirst();
            outsider.set(onlineActor(arena, "FlowOutsider", participant.getPos()));
            participant.getInventory().setStack(0, new ItemStack(Items.DIAMOND));
            outsider.get().getInventory().setStack(0, new ItemStack(Items.DIAMOND));
            quiet[0] = 0;
            return true;
        }, 400));

        steps.add(new Step("dual-select-pick-holds-the-start", ctx -> {
            ServerWorld arena = copy.get();
            GameWorldComponent arenaGame = GameWorldComponent.KEY.get(arena);
            expect(arenaGame.getGameStatus() == GameWorldComponent.GameStatus.STARTING,
                    "the start held for the pick was refused after " + quiet[0] + " ticks: the copy is "
                            + arenaGame.getGameStatus() + " with its " + arena.getPlayers().size() + " players inside");
            expect(pick.phase() == DualRoleSelectionComponent.Phase.CHOOSING, "the pick ended early: " + pick.phase());
            expect(dualSelectStarts == startsBefore[0] && arenaGame.getRoles().isEmpty(), "the round started during the pick");
            expect(table.stream().allMatch(player -> player.getServerWorld() == arena), "a player left the copy during the pick");
            expect(voter.get().getServerWorld() == lobby, "an observer entered the copy before the roles were dealt");
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE
                            && statusOf(server, MAP_A).phase() == SlimeMaps.Phase.ACTIVE,
                    "the held round is not the copy's alone: lobby " + lobbyGame.getGameStatus() + ", map " + statusOf(server, MAP_A).phase());
            if (++quiet[0] < 60) return false;
            expect(outsider.get().getInventory().isEmpty(), "the periodic reset skipped a bystander in the play area");
            removeOnline(outsider.getAndSet(null));
            expect(table.getFirst().getInventory().getStack(0).isOf(Items.DIAMOND),
                    "the periodic reset wiped a held dual-select player");
            // Every tick's attempt reached the pick: its clock ran. / 每一刻的尝试都到达了抉择：它的计时在走。
            expect(pick.ticksLeft() <= DualRoleSelectionComponent.TOTAL_TICKS - 50, "the pick's clock stands still: " + pick.ticksLeft());
            return true;
        }, 80));

        steps.add(new Step("dual-select-round-starts-once-in-the-copy", ctx -> {
            ServerWorld arena = copy.get();
            GameWorldComponent arenaGame = GameWorldComponent.KEY.get(arena);
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(arenaGame.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE && status.phase() == SlimeMaps.Phase.ACTIVE,
                    "the dual-select round was dropped at the end of its pick: copy " + arenaGame.getGameStatus()
                            + ", map " + status.phase() + " " + status.failure());
            expect(table.stream().allMatch(player -> player.getServerWorld() == arena), "a player left the copy before the round started");
            if (arenaGame.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return false;
            expect(dualSelectStarts == startsBefore[0] + 1, "the round started " + (dualSelectStarts - startsBefore[0]) + " times");
            expect(pick.phase() == DualRoleSelectionComponent.Phase.IDLE, "the pick outlived the start of its round: " + pick.phase());
            expect(table.stream().allMatch(player -> arenaGame.getRole(player) != null),
                    "a player of the locked roster has no seat in the round: " + arenaGame.getRoles().size() + " roles");
            expect(SlimeMaps.lockedStartPlayers(arena) == null, "the start roster stayed locked after the round started");
            expect(voter.get().getServerWorld() == arena && voter.get().isSpectator(),
                    "the observer does not watch the started round");
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE, "the round leaked into the lobby");
            // A start attempt on the running round deals nothing again. / 对进行中的对局再尝试开局，不会重新发牌。
            var roles = new HashMap<>(arenaGame.getRoles());
            GameFunctions.initializeGame(arena);
            expect(dualSelectStarts == startsBefore[0] + 1 && roles.equals(arenaGame.getRoles())
                            && arenaGame.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                    "a duplicate start reran the dual-select round");
            GameFunctions.stopGame(lobby);
            return true;
        }, DualRoleSelectionComponent.TOTAL_TICKS + 200));

        steps.add(new Step("dual-select-round-ends-in-the-lobby", ctx -> {
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(status.phase() != SlimeMaps.Phase.FAILED, "map A failed when the dual-select round ended: " + status.failure());
            if (!table.stream().allMatch(player -> player.getServerWorld() == lobby) || voter.get().getServerWorld() != lobby) return false;
            table.forEach(SlimeMapFlowGameTest::removeOnline);
            table.clear();
            return true;
        }, 400));

        // 10. A self-select round. Its opening holds Wathe's start for 45 s, and the service drops an opening whose
        //     start is no longer attempted (its last attempt more than one tick old at the end of a tick). So the
        //     pipeline must bring every tick's attempt of the copy to the opening: the dispatcher's first call opens
        //     it (the copy's own attempt later in that tick must not move its clock), each later tick counts it down
        //     by exactly one, and the attempt that ends it, 900 ticks after the first, runs the real start in that
        //     same call, after the silence is lifted. The round then starts once, with the roles and traits the
        //     opening settled. A player who logs in once the start is dispatched, while the copy is STARTING, is
        //     routed to the lobby and stays outside all of it: no opening view, no silence, no faction line, no
        //     role; like every other player outside the roster, they watch the round once it runs.
        // 10. 一局自选。开局阶段会按住 Wathe 的开局 45 秒，而服务会丢弃开局不再被尝试的开局阶段（刻末时最近一次尝试已超过
        //     一刻）。因此流程必须把副本每一刻的尝试都送到开局阶段：分发流程的第一次调用打开它（同一刻稍后副本自己的尝试不得推进
        //     计时），此后每一刻恰好让它倒数一刻，第一次尝试之后第 900 刻的那次尝试结束它，并在同一次调用里、沉默解除之后运行真正的
        //     开局。随后对局只开始一次，使用开局阶段确定的身份与词条。在开局已被分发、副本处于 STARTING 期间登录的玩家会被送往
        //     大厅，并始终处于这一切之外：没有开局视图、不被沉默、没有阵营频道、没有身份；与名单外的其他玩家一样，对局开始后
        //     他进入观战。
        steps.add(new Step("self-select-round-leaves-the-lobby", ctx -> {
            if (voting.isVotingActive()) voting.reset();
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(status.phase() != SlimeMaps.Phase.FAILED, "map A failed before the self-select round: " + status.failure());
            if (status.phase() != SlimeMaps.Phase.READY || matchCopyOf(server, MAP_A) == null
                    || lobbyGame.getGameStatus() != GameWorldComponent.GameStatus.INACTIVE) return false;
            copy.set(matchCopyOf(server, MAP_A));
            expect(selfSelect != null, "the self-select mode is not registered");
            expect(opening.phase() == SelfSelectComponent.Phase.IDLE && SelfSelectFlowAccess.opening(server) == null
                    && !SelfSelectComms.isOpen(), "a self-select opening is already running");
            for (int seat = 0; seat < 12; seat++) table.add(onlineActor(lobby, "FlowSelf" + seat, inReadyArea));
            watchSelfSelect(server);
            startsBefore[0] = selfSelectStarts;
            GameFunctions.startGame(lobby, selfSelect, effect, selfSelect.defaultStartTime * 60 * 20);
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.STARTING,
                    "the lobby did not begin the start fade of the self-select round");
            return true;
        }, 2400));

        steps.add(new Step("self-select-opening-waits-in-the-copy", ctx -> {
            ServerWorld arena = copy.get();
            if (table.get(0).getServerWorld() != arena) {
                expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.STARTING,
                        "the self-select start was dropped before its players left the lobby");
                expect(SelfSelectFlowAccess.opening(server) == null, "the opening began in the lobby");
                return false;
            }
            GameWorldComponent.GameStatus arenaStatus = GameWorldComponent.KEY.get(arena).getGameStatus();
            expect(arenaStatus == GameWorldComponent.GameStatus.STARTING && opening.phase() == SelfSelectComponent.Phase.CHOOSING
                            && SelfSelectFlowAccess.runsIn(server, arena),
                    "the dispatcher's start attempt did not open the opening in the copy (copy " + arenaStatus
                            + ", opening " + opening.phase() + ")");
            held.set(SelfSelectFlowAccess.opening(server));
            table.getFirst().getInventory().setStack(0, new ItemStack(Items.DIAMOND));
            firstSeen[0] = server.getTicks();
            firstSeen[1] = opening.ticksLeft();
            // The lobby's dispatch opened it in this tick and the copy's own tick attempted the start again: the
            // clock counts ticks, not attempts, so the whole time is left.
            // 大厅的分发在这一刻打开了它，副本自己的 tick 又尝试了一次开局：计时按刻而不是按尝试次数，因此时间一刻未少。
            expect(firstSeen[1] == SelfSelectComponent.TOTAL_TICKS,
                    "the opening lost time in the tick it began: " + firstSeen[1] + " ticks left");
            expect(SelfSelectFlowAccess.lastHoldTick(server) == server.getTicks(),
                    "the opening was not attempted in the tick that opened it");
            expect(SelfSelectComms.isOpen() && table.stream().allMatch(player -> SelfSelectComms.isParticipant(player.getUuid())),
                    "the roster is not under the opening's silence");
            // The start is dispatched, the copy is STARTING and the opening runs: now somebody logs in, standing in
            // the lobby's ready area as a player who logged out there would.
            // 开局已分发，副本处于 STARTING，开局阶段正在进行：此时有人登录，并像在准备区下线的玩家那样站在大厅的准备区里。
            lateLogin.set(loggedInActor(server, "FlowSelfLate", inReadyArea));
            expect(lateLogin.get().getServerWorld() == lobby, "the login during the opening did not land in the lobby");
            return true;
        }, 400));

        steps.add(new Step("self-select-opening-is-attempted-every-tick", ctx -> {
            ServerWorld arena = copy.get();
            GameWorldComponent arenaGame = GameWorldComponent.KEY.get(arena);
            int tick = server.getTicks();
            int left = firstSeen[1] - (tick - firstSeen[0]);
            String at = " (" + (tick - firstSeen[0]) + " ticks in, " + opening.phase() + ", " + opening.ticksLeft() + " ticks left)";
            expect(SelfSelectFlowAccess.opening(server) == held.get(), "the opening was dropped or replaced" + at);
            expect(table.getFirst().getInventory().getStack(0).isOf(Items.DIAMOND),
                    "the periodic reset wiped a held self-select player" + at);
            expect(arenaGame.getGameStatus() == GameWorldComponent.GameStatus.STARTING,
                    "the start held for the opening was refused: the copy is " + arenaGame.getGameStatus() + at);
            // Exactly one attempt reached the opening in this tick: its clock moved by one, and the attempt is this
            // tick's. / 这一刻恰好有一次尝试到达开局阶段：它的计时走了一刻，且这次尝试就发生在这一刻。
            expect(opening.ticksLeft() == left, "the opening's clock is not one tick per server tick: expected " + left + at);
            expect(SelfSelectFlowAccess.lastHoldTick(server) == tick,
                    "no start attempt reached the opening in this tick: the last was at "
                            + SelfSelectFlowAccess.lastHoldTick(server) + ", now " + tick + at);
            expect(opening.phase() == (left > SelfSelectComponent.READ_TICKS
                            ? SelfSelectComponent.Phase.CHOOSING : SelfSelectComponent.Phase.READING),
                    "the opening is in the wrong phase" + at);
            if (left == SelfSelectComponent.SHEET_TICKS) {
                SelfSelectFlowAccess.pickFirstOption(server, table);
            }
            expect(selfSelectStarts == startsBefore[0] && arenaGame.getRoles().isEmpty(), "the round started during the opening" + at);
            expect(SelfSelectComms.isOpen(), "the silence ended during the opening" + at);
            expect(table.stream().allMatch(player -> player.getServerWorld() == arena), "a player left the copy during the opening");
            expect(voter.get().getServerWorld() == lobby, "an observer entered the copy before the roles were dealt");
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE
                            && statusOf(server, MAP_A).phase() == SlimeMaps.Phase.ACTIVE,
                    "the held round is not the copy's alone: lobby " + lobbyGame.getGameStatus() + ", map " + statusOf(server, MAP_A).phase());
            // The player who logged in after the dispatch is no part of the opening, in any tick of it.
            // 在分发之后登录的玩家，在开局阶段的任何一刻都不属于它。
            ServerPlayerEntity late = lateLogin.get();
            expect(late.getServerWorld() == lobby && !late.isSpectator(), "the late login left the lobby during the opening" + at);
            if (tick - firstSeen[0] >= 10) {
                expect(near(late.getPos(), SlimeMaps.lobbySpawn(lobby).pos),
                        "the late login was not routed to the lobby spawn: " + late.getPos() + at);
            }
            expect(!SelfSelectFlowAccess.shown(server, late).concerns(), "the late login was given an opening view" + at);
            expect(!SelfSelectComms.isParticipant(late.getUuid()) && SelfSelectComms.talkGroupOf(late.getUuid()) == null,
                    "the late login is under the opening's silence or in a faction line" + at);
            expect(!SelfSelectFlowAccess.startRoles(server).containsKey(late.getUuid())
                            && !SelfSelectFlowAccess.plannedTraits(server).containsKey(late.getUuid())
                            && !arenaGame.getRoles().containsKey(late.getUuid()) && !lobbyGame.getRoles().containsKey(late.getUuid()),
                    "the late login was settled or dealt a role" + at);
            if (opening.phase() == SelfSelectComponent.Phase.READING) {
                shownRoles.clear();
                shownRoles.putAll(SelfSelectFlowAccess.startRoles(server));
                shownTraits.clear();
                shownTraits.putAll(SelfSelectFlowAccess.plannedTraits(server));
            }
            // The next tick's attempt is the one that ends the opening. / 下一刻的尝试就是结束开局阶段的那一次。
            return left == 1;
        }, SelfSelectComponent.TOTAL_TICKS + 20));

        steps.add(new Step("self-select-round-starts-once-with-the-final-roles", ctx -> {
            ServerWorld arena = copy.get();
            GameWorldComponent arenaGame = GameWorldComponent.KEY.get(arena);
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(server.getTicks() == firstSeen[0] + firstSeen[1], "the test missed the tick of the start");
            expect(arenaGame.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE && status.phase() == SlimeMaps.Phase.ACTIVE,
                    "the attempt that ended the opening did not start the round in the same tick: copy "
                            + arenaGame.getGameStatus() + ", map " + status.phase() + " " + status.failure()
                            + ", opening " + opening.phase());
            expect(selfSelectStarts == startsBefore[0] + 1, "the round started " + (selfSelectStarts - startsBefore[0]) + " times");
            // At the top of Wathe's start, before it deals anything: the opening is READY, this very attempt is the
            // last one it saw, and the silence is already lifted.
            // 在 Wathe 开局的开头、发放任何东西之前：开局阶段处于 READY，它看到的最近一次尝试就是这一次，且沉默已经解除。
            expect("phase READY, last attempt 0 ticks ago, silence off, opening running".equals(selfSelectStartState),
                    "the real start found: " + selfSelectStartState);
            // The abandonment check never saw an attempt older than the tick it ran in.
            // 放弃检查从未见到早于其所在那一刻的尝试。
            expect(selfSelectWorstGap == 0, "at the end of some tick the last start attempt was " + selfSelectWorstGap + " ticks old");
            expect(selfSelectTicksHeld == SelfSelectComponent.TOTAL_TICKS,
                    "the opening was held for " + selfSelectTicksHeld + " ticks instead of " + SelfSelectComponent.TOTAL_TICKS);
            expect(opening.phase() == SelfSelectComponent.Phase.IDLE && SelfSelectFlowAccess.opening(server) == null,
                    "the opening outlived the start of its round: " + opening.phase());
            expect(!SelfSelectComms.isOpen() && table.stream().noneMatch(player -> SelfSelectFlowAccess.silenced(player.getUuid())),
                    "somebody is still silenced in the running round");
            expect(shownRoles.keySet().equals(table.stream().map(ServerPlayerEntity::getUuid).collect(java.util.stream.Collectors.toSet())),
                    "the opening did not settle a role for every player of the roster: " + shownRoles.size());
            for (ServerPlayerEntity player : table) {
                Role played = arenaGame.getRole(player);
                expect(played == shownRoles.get(player.getUuid()), player.getGameProfile().getName() + " plays "
                        + (played == null ? "nothing" : played.identifier()) + ", the opening settled "
                        + shownRoles.get(player.getUuid()).identifier());
                expect(TraitPlayerComponent.KEY.get(player).getActiveTraitIds().containsAll(shownTraits.get(player.getUuid())),
                        player.getGameProfile().getName() + " lacks a trait the opening showed: " + shownTraits.get(player.getUuid()));
            }
            expect(table.stream().allMatch(player -> player.getServerWorld() == arena), "a player left the copy at the start");
            expect(SlimeMaps.lockedStartPlayers(arena) == null, "the start roster stayed locked after the round started");
            expect(voter.get().getServerWorld() == arena && voter.get().isSpectator(),
                    "the observer does not watch the started round");
            // The late login was dealt nothing and watches the round like any player outside the roster.
            // 中途登录的玩家没有被发任何东西，并与名单外的其他玩家一样观战。
            ServerPlayerEntity late = lateLogin.get();
            expect(!arenaGame.getRoles().containsKey(late.getUuid()) && arenaGame.getRole(late) == null
                            && !lobbyGame.getRoles().containsKey(late.getUuid())
                            && TraitPlayerComponent.KEY.get(late).getActiveTraitIds().isEmpty(),
                    "the late login was dealt a role or traits: " + arenaGame.getRole(late));
            expect(arenaGame.getRoles().size() == table.size(), "the round dealt " + arenaGame.getRoles().size()
                    + " roles to a roster of " + table.size());
            expect(late.getServerWorld() == arena && late.isSpectator(), "the late login does not watch the started round");
            expect(lobbyGame.getGameStatus() == GameWorldComponent.GameStatus.INACTIVE, "the round leaked into the lobby");
            // A start attempt on the running round opens nothing and deals nothing again.
            // 对进行中的对局再尝试开局，不会再打开开局阶段，也不会重新发牌。
            var roles = new HashMap<>(arenaGame.getRoles());
            GameFunctions.initializeGame(arena);
            expect(selfSelectStarts == startsBefore[0] + 1 && roles.equals(arenaGame.getRoles())
                            && arenaGame.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                            && SelfSelectFlowAccess.opening(server) == null && !SelfSelectComms.isOpen(),
                    "a duplicate start reran the self-select round");
            selfSelectWatched = null;
            GameFunctions.stopGame(lobby);
            return true;
        }, 5));

        steps.add(new Step("self-select-round-ends-in-the-lobby", ctx -> {
            SlimeMaps.Status status = statusOf(server, MAP_A);
            expect(status.phase() != SlimeMaps.Phase.FAILED, "map A failed when the self-select round ended: " + status.failure());
            if (!table.stream().allMatch(player -> player.getServerWorld() == lobby) || voter.get().getServerWorld() != lobby
                    || lateLogin.get().getServerWorld() != lobby) return false;
            table.forEach(SlimeMapFlowGameTest::removeOnline);
            table.clear();
            logOut(lateLogin.getAndSet(null));
            return true;
        }, 400));

        steps.add(new Step("cleanup", ctx -> {
            voting.reset();
            removeOnline(voter.getAndSet(null));
            MapControl.open(server, MAP_C);
            MapRegistry registry = MapRegistry.getInstance();
            registry.clear();
            previousMaps.forEach(registry::register);
            lobbyAreas.readFromNbt(lobbyBefore, lobby.getRegistryManager());
            lobbyAreas.sync();
            lobbyGame.setGameMode(modeBefore);
            lobbyGame.setRoleEnabled(role, roleBefore);
            lobbyGame.setRoleEnabled(otherRole, otherRoleBefore);
            lobbyTraits.setTraitEnabled(trait, traitBefore);
            lobbyTraits.setTraitEnabled(otherTrait, otherTraitBefore);
            lobbyTraits.setTraitSlotRollChance(slotChanceBefore);
            lobbyTablet.setEmergencyMeetingChances(chancesBefore);
            lobbyTablet.setMeetingDurationTicks(voteTicksBefore);
            lobbyTablet.setChatIntervalTicks(chatTicksBefore);
            lobbyCases.setSuspectLimit(suspectsBefore);
            if (lobbyFileBefore == null) Files.deleteIfExists(lobbyFile);
            else Files.write(lobbyFile, lobbyFileBefore);
            return true;
        }, 20));

        // With nobody online the unused prepared copy is released: the suite leaves no world behind.
        steps.add(new Step("copy-released", ctx -> matchCopyOf(server, MAP_A) == null, 400));

        poll(context, steps, 0, 0);
    }
}
