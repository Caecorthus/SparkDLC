package dev.caecorthus.sparkdlc.round.mapreset.slime;

import com.mojang.serialization.Dynamic;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.WorldGenerationProgressListener;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureSet;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.chunk.FlatChunkGenerator;
import net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.level.LevelProperties;

/** Native world objects backed only by immutable template memory and instance-local mutable memory.
 * 原图仍走原版存档；每局副本独立会话、内存区块/实体/POI/data，回收后仅剩可复用只读基线。
 *
 * <p>Editing copies are live worlds: they are activated at creation so doors, containers, block
 * entities, scheduled ticks and plain world time all work. What the default edit mode suppresses
 * is the ambient profile — natural mob spawning, random ticks, daylight/weather progression and
 * creature AI — implemented as a temporary in-memory game-rules override plus a mob-AI gate. The
 * override lives only in memory; capture/publish write the rules the map author authored instead,
 * so the temporary profile never reaches a template.
 * 编辑副本是活世界：创建即激活，门、容器、方块实体、计划刻与世界时间全部正常工作。默认编辑模式抑制的
 * 是环境形态——自然刷怪、随机刻、昼夜/天气推进与生物 AI——实现为仅内存的临时规则覆盖加生物 AI 门控。
 * 覆盖只存在于内存；捕获/发布写入的是地图作者制定的规则，因此临时形态绝不进入模板。
 */
public final class NativeSlimeWorld implements AutoCloseable {
    private static final String PREFIX = "slime_runtime/";
    private static final String INSTANCES = "_instances/";
    private static final Map<RegistryKey<World>, RegistryKey<World>> SOURCES = new ConcurrentHashMap<>();
    private static final Map<RegistryKey<World>, NativeSlimeWorld> OPEN = new ConcurrentHashMap<>();
    /**
     * The logical source key this copy was created for — pure identity, never a world object.
     * Runtime copies read template memory plus their own copy-on-write layers exclusively, so
     * they outlive the source dimension itself: closing or never loading the source world
     * changes nothing about a running match or editing copy.
     */
    private final RegistryKey<World> sourceKey;
    private final ServerWorld world;
    private final SlimeChunkIo.Mount mount;
    private final SlimeWorldData.Storage data;
    private final Path directory;
    private final NbtCompound metadata;
    private final MapEnhancementsConfiguration configuration;
    private final boolean editor;
    /** The rules the template author published, captured before the edit-mode override touches them. */
    private final NbtCompound authoredGameRules;
    private boolean frozen = true;
    private boolean simulating;
    private boolean closed;
    private volatile boolean discarding;

    private NativeSlimeWorld(RegistryKey<World> sourceKey, ServerWorld world, SlimeChunkIo.Mount mount,
                             SlimeWorldData.Storage data, Path directory, NbtCompound metadata,
                             MapEnhancementsConfiguration configuration, boolean editor) {
        this.sourceKey = sourceKey; this.world = world; this.mount = mount; this.data = data;
        this.directory = directory; this.metadata = metadata; this.configuration = configuration;
        this.editor = editor;
        this.authoredGameRules = world.getGameRules().toNbt();
    }

    /** The logical source key of this copy — identity only; no source world object need exist. */
    public RegistryKey<World> sourceKey() { return sourceKey; }
    public ServerWorld world() { return world; }
    public NbtCompound metadata() { return metadata.copy(); }
    public MapEnhancementsConfiguration configuration() { return configuration; }
    public Path directory() { return directory; }
    public SlimeWorldData.Storage savedData() { return data; }
    /** Point-in-time copies of the chunk/entity/POI copy-on-write layers, keyed by template entry. */
    public Map<String, Optional<byte[]>> chunkMutations() { return mount.chunkMutations(); }
    /** Editing persistence shares immutable owned encodings rather than cloning the full working map. */
    void foldMutationsInto(Map<String, Optional<byte[]>> target) { mount.foldMutationsInto(target); }
    /** Editor copies are shared mutable workspaces, never match runtimes; routing must not treat them as arenas. */
    public boolean editor() { return editor; }
    public boolean frozen() { return frozen; }
    public void activate() { frozen = false; }
    public void freeze() { frozen = true; }

    /**
     * The full-simulation switch of an editing copy. {@code false} is the default edit mode: the
     * world ticks (doors, containers, block entities, scheduled ticks, plain world time), but the
     * ambient profile is suppressed — natural mob spawning, random ticks, daylight/weather
     * progression and creature AI. {@code true} lifts the suppression and restores exactly the
     * rules the map author published. Match runtimes ignore this flag entirely.
     * 编辑副本的完整模拟开关。{@code false} 是默认编辑模式：世界走刻（门、容器、方块实体、计划刻、
     * 普通世界时间），但环境形态被抑制——自然刷怪、随机刻、昼夜/天气推进与生物 AI。{@code true} 解除
     * 抑制并精确恢复地图作者发布的规则。比赛运行副本完全无视此开关。
     */
    public boolean simulating() { return simulating; }

    /** Server thread only; rule mutation is world state and must stay serialized with ticks. */
    public void setSimulating(boolean value) {
        simulating = value;
        net.minecraft.world.GameRules rules = world.getGameRules();
        MinecraftServer server = world.getServer();
        if (!editor || value) restoreAuthoredRules(rules, server);
        else applyEditModeOverride(rules, server);
    }

    /** The rules the map author published, before any edit-mode override. / 编辑模式覆盖之前，地图作者发布的规则。 */
    public NbtCompound authoredGameRules() { return authoredGameRules.copy(); }

    private void applyEditModeOverride(net.minecraft.world.GameRules rules, MinecraftServer server) {
        rules.get(net.minecraft.world.GameRules.DO_MOB_SPAWNING).set(false, server);
        rules.get(net.minecraft.world.GameRules.RANDOM_TICK_SPEED).set(0, server);
        rules.get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(false, server);
        rules.get(net.minecraft.world.GameRules.DO_WEATHER_CYCLE).set(false, server);
    }

    /**
     * Restores the four suppressed keys to what the author published. Keys the template never
     * carried fall back to the vanilla default — exactly what an author who never customized the
     * rule expects.
     * 把四个被抑制的键恢复为作者发布的值。模板从未携带的键回落到原版默认——正是从未自定义该规则的作者
     * 所期望的。
     */
    private void restoreAuthoredRules(net.minecraft.world.GameRules rules, MinecraftServer server) {
        rules.get(net.minecraft.world.GameRules.DO_MOB_SPAWNING).set(authoredRule("doMobSpawning", true), server);
        rules.get(net.minecraft.world.GameRules.RANDOM_TICK_SPEED).set(
                authoredRuleInt("randomTickSpeed", net.minecraft.world.GameRules.DEFAULT_RANDOM_TICK_SPEED), server);
        rules.get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(authoredRule("doDaylightCycle", true), server);
        rules.get(net.minecraft.world.GameRules.DO_WEATHER_CYCLE).set(authoredRule("doWeatherCycle", true), server);
    }

    private boolean authoredRule(String key, boolean vanillaDefault) {
        return authoredGameRules.contains(key, net.minecraft.nbt.NbtElement.STRING_TYPE)
                ? Boolean.parseBoolean(authoredGameRules.getString(key)) : vanillaDefault;
    }

    private int authoredRuleInt(String key, int vanillaDefault) {
        if (!authoredGameRules.contains(key, net.minecraft.nbt.NbtElement.STRING_TYPE)) return vanillaDefault;
        try {
            return Integer.parseInt(authoredGameRules.getString(key));
        } catch (NumberFormatException malformed) {
            return vanillaDefault;
        }
    }

    public static RegistryKey<World> sourceKey(World world) { return sourceKey(world.getRegistryKey()); }

    /** Logical map ids are decodable on clients and after restart, including the old stable-key layout. */
    public static RegistryKey<World> sourceKey(RegistryKey<World> key) {
        RegistryKey<World> source = SOURCES.get(key);
        if (source != null) return source;
        Identifier id = key.getValue();
        if (!id.getNamespace().equals("sparkdlc") || !id.getPath().startsWith(PREFIX)) return key;
        String path = id.getPath().substring(PREFIX.length());
        if (path.startsWith(INSTANCES)) {
            String rest = path.substring(INSTANCES.length());
            int split = rest.indexOf('/');
            if (split < 0 || !rest.substring(0, split).matches("[0-9a-f]{32}")) return key;
            path = rest.substring(split + 1);
        }
        int separator = path.indexOf('/');
        if (separator <= 0 || separator == path.length() - 1) return key;
        Identifier logical = Identifier.tryParse(path.substring(0, separator) + ":" + path.substring(separator + 1));
        return logical == null ? key : RegistryKey.of(RegistryKeys.WORLD, logical);
    }

    public static NativeSlimeWorld find(World world) { return OPEN.get(world.getRegistryKey()); }

    /** Whether {@code key} names a runtime copy, live or long discarded. / 该键是否指向某个运行副本（无论仍在还是早已丢弃）。 */
    public static boolean isRuntimeKey(RegistryKey<World> key) { return !sourceKey(key).equals(key); }

    /**
     * True while {@code world} is a copy inside {@link #close()}: everything it would still save goes into
     * copy-on-write layers that close() throws away a moment later. The two save mixins
     * ({@code SlimeDiscardedChunkSaveMixin}, {@code SlimeDiscardedEntitySaveMixin}) skip the work.
     * {@code world} 是正处于 {@link #close()} 之中的副本时为 true：它此时还要保存的一切都会写进写时复制层，
     * 而 close() 紧接着就会丢弃这些层。两个保存 mixin 据此跳过这些工作。
     */
    public static boolean discarding(World world) {
        NativeSlimeWorld instance = OPEN.get(world.getRegistryKey());
        return instance != null && instance.world == world && instance.discarding;
    }
    public static boolean isRuntime(World world) { return !sourceKey(world).equals(world.getRegistryKey()); }

    /** A physical key is never reused: stale IO/file requests cannot address a later match. */
    public static RegistryKey<World> runtimeKey(RegistryKey<World> source) {
        Identifier id = source.getValue();
        String session = UUID.randomUUID().toString().replace("-", "");
        return RegistryKey.of(RegistryKeys.WORLD, SparkDLC.id(PREFIX + INSTANCES + session + "/" + id.getNamespace() + "/" + id.getPath()));
    }

    public static Path privateRoot(MinecraftServer server) {
        var key = RegistryKey.of(RegistryKeys.WORLD, SparkDLC.id("slime_runtime"));
        return ((SlimeServerAccessor) server).sparkdlc$getSession().getWorldDirectory(key).toAbsolutePath().normalize();
    }

    public static int sweepReleasedDirectories(MinecraftServer server) throws IOException {
        var active = OPEN.values().stream().map(instance -> instance.directory).collect(Collectors.toSet());
        return SlimeRuntimeDirectories.sweep(privateRoot(server), active);
    }


    /** Ownership of the read-only memory archive transfers on success. All creation stays on the server thread.
     * The logical key is enough: no source world object is required or consulted, so copies can be created
     * while the source dimension is unloaded or does not exist at all. */
    public static NativeSlimeWorld create(MinecraftServer server, RegistryKey<World> logicalKey,
                                          SlimeTemplateStore.Archive archive) throws IOException {
        return createInternal(server, logicalKey, archive, false);
    }


    /** Shared editing copy from a baseline/draft overlay. Overlay ownership remains with the caller.
     * Server thread only; the source identity is a key, never a loaded world. */
    public static NativeSlimeWorld createEditor(MinecraftServer server, RegistryKey<World> logicalKey,
                                                SlimeTemplateStore.Archive archive) throws IOException {
        return createInternal(server, logicalKey, archive, true);
    }

    /**
     * Resolves the dimension type entry of one copy: the template's own {@code DimensionOptions}
     * first — every template captured by this pipeline carries it — then the import catalog's
     * proven encoding for templates written by older or external tooling, then the live datapack
     * dimension registry. A template resolvable through none of these fails the creation rather
     * than silently booting with the wrong type: guessing a type would mis-host every round.
     */
    private static net.minecraft.registry.entry.RegistryEntry<net.minecraft.world.dimension.DimensionType> dimensionTypeOf(
            MinecraftServer server, String mapId, NbtCompound metadata) throws IOException {
        if (metadata.contains("DimensionOptions")) {
            return DimensionOptions.CODEC.parse(server.getRegistryManager().getOps(NbtOps.INSTANCE), metadata.get("DimensionOptions"))
                    .getOrThrow().dimensionTypeEntry();
        }
        Identifier id = Identifier.tryParse(mapId);
        if (id != null) {
            NbtCompound encodedOptions = SlimeMapImports.catalogDimensionOptions(id);
            if (encodedOptions != null) {
                SlimeSourceWorldIO.Resolution resolution = SlimeSourceWorldIO.decodeDimensionOptions(
                        server.getRegistryManager(), encodedOptions);
                if (resolution.status() == SlimeSourceWorldIO.Status.RESOLVED) {
                    return resolution.options().dimensionTypeEntry();
                }
            }
            net.minecraft.world.dimension.DimensionOptions datapack = server.getRegistryManager().get(RegistryKeys.DIMENSION)
                    .getOrEmpty(RegistryKey.of(RegistryKeys.DIMENSION, id)).orElse(null);
            if (datapack != null) {
                return datapack.dimensionTypeEntry();
            }
        }
        throw new IOException("the template of " + mapId + " carries no dimension options and no catalog or datapack"
                + " definition resolves its dimension type; the copy refuses to boot with a guessed type");
    }

    private static NativeSlimeWorld createInternal(MinecraftServer server, RegistryKey<World> logicalKey,
                                                   SlimeTemplateStore.Archive archive, boolean editor) throws IOException {
        if (!server.isOnThread()) throw new IllegalStateException("Slime worlds must be created on the server thread");
        NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
        String mapId = logicalKey.getValue().toString();
        if (!mapId.equals(metadata.getString("MapId")) || !mapId.equals(archive.mapId())) {
            throw new IOException("Slime template map identity mismatch");
        }
        if (metadata.getInt("DataVersion") != SharedConstants.getGameVersion().getSaveVersion().getId()) {
            throw new IOException("Slime template belongs to a different Minecraft data version");
        }
        RegistryKey<World> key = runtimeKey(logicalKey);
        SlimeServerAccessor access = (SlimeServerAccessor) server;
        Path directory = access.sparkdlc$getSession().getWorldDirectory(key).toAbsolutePath().normalize();
        SlimeChunkIo.Mount mount = null;
        SlimeWorldData.Storage data = null;
        ServerWorld created = null;
        boolean loadedEvent = false;
        try {
            SlimeRuntimeDirectories.prepare(privateRoot(server), directory, mapId);
            NbtCompound propertiesTag = metadata.getCompound("Properties");
            var save = server.getSaveProperties();
            GeneratorOptions generator = propertiesTag.contains("WorldGenSettings")
                    ? GeneratorOptions.CODEC.codec().parse(NbtOps.INSTANCE, propertiesTag.get("WorldGenSettings")).result().orElse(save.getGeneratorOptions())
                    : save.getGeneratorOptions();
            LevelInfo info = LevelInfo.fromDynamic(new Dynamic<>(NbtOps.INSTANCE, propertiesTag), save.getDataConfiguration());
            LevelProperties properties = LevelProperties.readProperties(new Dynamic<>(NbtOps.INSTANCE, propertiesTag),
                    info, LevelProperties.SpecialProperty.NONE, generator, save.getLifecycle());
            var biome = server.getRegistryManager().get(RegistryKeys.BIOME).getEntry(BiomeKeys.PLAINS).orElseThrow();
            var flat = new FlatChunkGeneratorConfig(Optional.of(RegistryEntryList.<StructureSet>of()), biome, List.of());
            flat.getLayers().clear();
            flat.updateLayerBlocks();
            var type = dimensionTypeOf(server, mapId, metadata);
            DimensionOptions options = new DimensionOptions(type, new FlatChunkGenerator(flat));
            MapEnhancementsConfiguration configuration = SlimeMapConfiguration.read(server.getRegistryManager(), metadata);
            mount = SlimeChunkIo.attach(directory, archive);
            data = SlimeWorldData.attach(directory, archive, metadata.getCompound("AssetPaths"));
            SOURCES.put(key, logicalKey);
            long seed = metadata.contains("Seed") ? metadata.getLong("Seed") : generator.getSeed();
            created = new ServerWorld(server, access.sparkdlc$getWorkerExecutor(), access.sparkdlc$getSession(),
                    properties, key, options, new QuietProgress(), false, seed, List.of(), true, null);
            NativeSlimeWorld instance = new NativeSlimeWorld(logicalKey, created, mount, data, directory, metadata, configuration, editor);
            OPEN.put(key, instance);
            var variables = MapVariablesWorldComponent.KEY.get(created);
            // A match copy of a legacy map without rooms enters at the spawn derived from its legacy data. New
            // captures store that spawn; a template captured before the migration existed gets it here, in memory.
            // The editing copy shows the template as it is stored.
            // 没有房间的旧地图的比赛副本从由旧数据推出的出生点入场。新的捕获会存下这个出生点；早于迁移捕获的模板在这里
            // （仅在内存中）得到它。编辑副本按模板存储的原样显示。
            NbtCompound effective = editor ? metadata : LegacyMapMigration.migrated(metadata);
            variables.readFromNbt(effective.getCompound("MapVariables"), created.getRegistryManager());
            // Legacy geometry stays inert even for integrations that read Wathe's component directly.
            variables.setReadyArea(new net.minecraft.util.math.Box(0, 0, 0, 0, 0, 0));
            variables.setPlayAreaOffset(net.minecraft.util.math.Vec3i.ZERO);
            variables.setResetTemplateArea(new net.minecraft.util.math.Box(0, 0, 0, 0, 0, 0));
            variables.setResetPasteOffset(net.minecraft.util.math.Vec3i.ZERO);
            MapEnhancementsWorldComponent.KEY.get(created).readFromNbt(metadata.getCompound("MapEnhancements"), created.getRegistryManager());
            GameWorldComponent game = GameWorldComponent.KEY.get(created);
            game.clearRoleMap(); game.clearRooms(); game.getGameProfiles().clear();
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().clear();
            game.setFade(0);
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            created.getWorldBorder().load(properties.getWorldBorder());
            access.sparkdlc$getWorlds().put(key, created);
            loadedEvent = true;
            try (var ignored = SlimeWorldContext.enter(created)) {
                ServerWorldEvents.LOAD.invoker().onWorldLoad(server, created);
            }
            if (editor) {
                // Wathe forces PlayerManager's distance to 32 at dedicated-server startup.
                // Its scenery needs that for matches; editor copies use the operator's actual
                // configured distance instead, including the ticket propagation radius.
                int distance = server instanceof net.minecraft.server.dedicated.MinecraftDedicatedServer dedicated
                        ? dedicated.getProperties().viewDistance : server.getPlayerManager().getViewDistance();
                created.getChunkManager().applyViewDistance(Math.max(2, Math.min(32, distance)));
                // Editing copies are live worlds from the first tick on: doors, containers, block
                // entities, scheduled ticks and the plain world clock all move; the edit-mode
                // override holds back only the ambient profile. Match copies stay frozen until the
                // round dispatch activates them.
                // 编辑副本从第一刻起就是活世界：门、容器、方块实体、计划刻与普通世界时钟全部运行；
                // 编辑模式覆盖只抑制环境形态。比赛副本保持冻结，直到比赛分发时激活。
                instance.activate();
                instance.setSimulating(false);
            }
            instance.checkHealthy();
            return instance;
        } catch (Throwable failure) {
            if (created != null) {
                if (loadedEvent) try { ServerWorldEvents.UNLOAD.invoker().onWorldUnload(server, created); }
                catch (Throwable close) { failure.addSuppressed(close); }
                try { created.close(); } catch (Throwable close) { failure.addSuppressed(close); }
            }
            access.sparkdlc$getWorlds().remove(key);
            OPEN.remove(key); SOURCES.remove(key);
            if (data != null) data.close();
            if (mount != null) try { mount.close(); } catch (IOException close) { failure.addSuppressed(close); }
            try { SlimeRuntimeDirectories.delete(privateRoot(server), directory, mapId); }
            catch (IOException close) { failure.addSuppressed(close); }
            if (failure instanceof IOException io) throw io;
            throw new IOException("Could not create Slime runtime world", failure);
        }
    }

    /** Unsupported direct world-data writes fail closed rather than silently falling back to Anvil files. */
    public void checkHealthy() throws IOException {
        data.checkHealthy();
        Path dataDirectory = directory.resolve("data");
        if (Files.exists(dataDirectory)) {
            try (var paths = Files.walk(dataDirectory)) {
                var diskFile = paths.filter(Files::isRegularFile).findFirst();
                if (diskFile.isPresent()) throw new IOException("A mod bypassed instance-memory storage: " + directory.relativize(diskFile.get()));
            }
        }
    }

    @Override public void close() throws IOException {
        if (closed) return;
        if (!world.getPlayers().isEmpty()) throw new IOException("Players are still inside the Slime runtime");
        MinecraftServer server = world.getServer();
        if (!server.isOnThread()) throw new IllegalStateException("Slime worlds must be closed on the server thread");
        closed = true;
        IOException failure = null;
        try (var ignored = SlimeWorldContext.enter(world)) { ServerWorldEvents.UNLOAD.invoker().onWorldUnload(server, world); }
        catch (Throwable error) { failure = new IOException("A world-unload listener failed", error); }
        ((SlimeServerAccessor) server).sparkdlc$getWorlds().remove(world.getRegistryKey(), world);
        // ServerWorld.close() saves every loaded chunk and every entity section first. For a copy that
        // means serialising the whole loaded arena on the server thread into layers the next two lines
        // discard, so the saving is switched off for the duration; the close itself (queues drained,
        // storage workers and lighting shut down) runs unchanged.
        // ServerWorld.close() 会先保存所有已加载区块和实体分段。对副本来说，这等于在服务器线程上把整个已加载的
        // 场地序列化进下面两行马上就丢弃的层里，所以关闭期间停掉保存；关闭本身（排空队列、关闭存储线程和光照）照常进行。
        discarding = true;
        try (var ignored = SlimeWorldContext.enter(world)) { world.close(); }
        catch (Throwable error) { if (failure == null) failure = new IOException("Native world close failed", error); else failure.addSuppressed(error); }
        data.close();
        try { mount.close(); }
        catch (IOException error) { if (failure == null) failure = error; else failure.addSuppressed(error); }
        OPEN.remove(world.getRegistryKey(), this);
        SOURCES.remove(world.getRegistryKey());
        try { SlimeRuntimeDirectories.delete(privateRoot(server), directory, sourceKey.getValue().toString()); }
        catch (IOException error) { if (failure == null) failure = error; else failure.addSuppressed(error); }
        if (failure != null) throw failure;
    }

    private static final class QuietProgress implements WorldGenerationProgressListener {
        @Override public void start(ChunkPos position) { }
        @Override public void setChunkStatus(ChunkPos position, ChunkStatus status) { }
        @Override public void start() { }
        @Override public void stop() { }
    }
}
