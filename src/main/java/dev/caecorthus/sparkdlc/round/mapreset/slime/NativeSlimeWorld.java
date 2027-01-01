package dev.caecorthus.sparkdlc.round.mapreset.slime;

import com.mojang.serialization.Dynamic;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mapedit.MapRules;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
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
    /**
     * The decoded live configuration. Editor copies replace it on every accepted configuration write,
     * so the world component — and through it the server getters and the CCA sync — always resolve the
     * newest draft; match copies keep the revision their template pinned for the whole round.
     * 解码后的活动配置。编辑副本在每次被接受的配置写入时替换它，世界组件——以及经由它的服务端 getter
     * 与 CCA 同步——因此总是解析最新草稿；比赛副本整场保持其模板钉住的修订。
     */
    private volatile MapEnhancementsConfiguration configuration;
    /**
     * The root-shaped configuration document ({@code MapVariables}/{@code MapConfiguration}) backing the
     * decoded configuration. It is the source of the client environment snapshot: the codec record drops
     * this module's custom subtree by design, so the document — not the record — is what the snapshot
     * reads. / 解码配置背后的根形状配置文档（{@code MapVariables}/{@code MapConfiguration}）。它是客户端
     * 环境快照的来源：codec 记录按设计丢弃本模块的自定义子树，因此快照读取的是文档而非记录。
     */
    private volatile NbtCompound configDocument;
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
        metadata = MapTaskConfiguration.fromMetadata(metadata);
        NbtCompound initialDocument = new NbtCompound();
        initialDocument.put("MapVariables", metadata.getCompound("MapVariables").copy());
        if (metadata.contains("MapConfiguration", net.minecraft.nbt.NbtElement.COMPOUND_TYPE)) {
            initialDocument.put("MapConfiguration", metadata.getCompound("MapConfiguration").copy());
        }
        dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings.adoptLegacy(metadata, initialDocument);
        this.configDocument = initialDocument;
        this.authoredGameRules = world.getGameRules().toNbt();
    }

    /** The logical source key of this copy — identity only; no source world object need exist. */
    public RegistryKey<World> sourceKey() { return sourceKey; }
    public ServerWorld world() { return world; }
    public NbtCompound metadata() { return metadata.copy(); }
    public MapEnhancementsConfiguration configuration() { return configuration; }

    /**
     * The live configuration document of this copy, root-shaped as {@code SlimeMapEdits.draftConfig}
     * exposes it. Editor copies move it forward on every accepted write. / 本副本的活动配置文档，与
     * {@code SlimeMapEdits.draftConfig} 暴露的根形状一致。编辑副本在每次被接受的写入时推进它。
     */
    public NbtCompound configDocument() { return configDocument.copy(); }

    /** One player baseline multiplier, read without copying the document. / 读取一项玩家基准倍率，不复制文档。 */
    public double playerMultiplier(dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.Field field) {
        return dev.caecorthus.sparkdlc.mapedit.MapPlayerSettings.get(configDocument, field);
    }

    private volatile int roundTimeOfDay = dev.caecorthus.sparkdlc.mapedit.MapRules.MAP_TIME;
    private volatile int roundTimeFlow = dev.caecorthus.sparkdlc.mapedit.MapRules.FLOW_MAP;
    private boolean fallDamageDisabled;

    public boolean fallDamageDisabled() { return !editor && !frozen && fallDamageDisabled; }

    /** Apply the rules captured at boarding to this round only. / 仅对本局应用登车时确定的规则。 */
    public void startRoundRules(int timeOfDay, int flow, boolean disableFallDamage) {
        fallDamageDisabled = disableFallDamage;
        roundTimeOfDay = timeOfDay;
        roundTimeFlow = flow;
        if (timeOfDay != dev.caecorthus.sparkdlc.mapedit.MapRules.MAP_TIME) world.setTimeOfDay(timeOfDay);
        // "Follow the map" restores the author's rule, so a copy reused for the next round never keeps the last
        // round's choice. / “跟随地图”恢复作者的规则，复用于下一局的副本不会沿用上一局的选择。
        boolean daylight = flow == dev.caecorthus.sparkdlc.mapedit.MapRules.FLOW_MAP ? authoredRule("doDaylightCycle", true)
                : flow == dev.caecorthus.sparkdlc.mapedit.MapRules.FLOW_CYCLE;
        world.getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(daylight, world.getServer());
    }

    /** The round's time of day, or {@code MapRules.MAP_TIME}. / 本局时刻，或地图原有时间。 */
    public int roundTimeOfDay() { return roundTimeOfDay; }
    public int roundTimeFlow() { return roundTimeFlow; }

    /**
     * The clock of an editing copy from before its time-rule preview; null while it shows its own time.
     * 编辑副本在预览时间规则之前的时钟；显示自身时间时为 null。
     */
    private @org.jetbrains.annotations.Nullable Long authoredDayTime;

    /**
     * Editing copy, server thread: shows {@code timeOfDay}, the map's own time rule, as a preview, or puts the clock
     * back for {@code MapRules.MAP_TIME}. The clock from before the first preview stays the map's authored time
     * ({@link #authoredDayTime}), so a draft or a template never stores a preview as the map's own time.
     * 编辑副本，服务端线程：把地图自身的时间规则 {@code timeOfDay} 作为预览显示；{@code MapRules.MAP_TIME} 时把时钟拨回。首次预览
     * 之前的时钟仍是地图作者设定的时间（{@link #authoredDayTime}），草稿与模板因此不会把预览存成地图自己的时间。
     */
    public void previewTimeOfDay(int timeOfDay) {
        if (timeOfDay == dev.caecorthus.sparkdlc.mapedit.MapRules.MAP_TIME) {
            if (authoredDayTime != null) world.setTimeOfDay(authoredDayTime);
            authoredDayTime = null;
            return;
        }
        if (authoredDayTime == null) authoredDayTime = world.getTimeOfDay();
        world.setTimeOfDay(timeOfDay);
    }

    /** The day time the map's author set: the clock, or the one a preview replaced. / 地图作者设定的时间：时钟本身，或被预览顶替的那个。 */
    public long authoredDayTime() {
        return authoredDayTime != null ? authoredDayTime : world.getTimeOfDay();
    }

    /** Per-player tick checks must not copy the full environment, room list and map variables. */
    public boolean taskEnabled(MapTaskConfiguration.TaskType type) {
        return MapTaskConfiguration.taskEnabled(configDocument, type);
    }

    public boolean sceneTasksEnabled() {
        return MapTaskConfiguration.sceneTasksEnabled(configDocument);
    }

    /**
     * Replaces the live configuration of this copy after an accepted configuration write and pushes the
     * resolved values to tracking clients through the world component's own sync. The document replaces
     * the record wholesale — partial states never exist outside the caller's atomic commit. Server
     * thread only; the caller validates and decodes first, so construction here never fails.
     * 在一次被接受的配置写入后替换本副本的活动配置，并通过世界组件自身的同步把解析值推给追踪客户端。
     * 文档整体替换记录——部分状态绝不存在于调用方的原子提交之外。仅限服务端线程；调用方先校验与解码，
     * 因此这里的构造绝不失败。
     */
    public void updateConfiguration(NbtCompound document, MapEnhancementsConfiguration decoded) {
        MinecraftServer server = world.getServer();
        if (server != null && !server.isOnThread()) {
            throw new IllegalStateException("Slime world configuration updates must run on the server thread");
        }
        this.configuration = decoded;
        this.configDocument = document.copy();
        if (editor && simulating) applyRandomTickSpeed();
        MapEnhancementsWorldComponent.KEY.get(world).sync();
    }

    public Path directory() { return directory; }
    public SlimeWorldData.Storage savedData() { return data; }
    /** Point-in-time copies of the chunk/entity/POI copy-on-write layers, keyed by template entry. */
    public Map<String, Optional<byte[]>> chunkMutations() { return mount.chunkMutations(); }
    /** Editing persistence shares immutable owned encodings rather than cloning the full working map. */
    void foldMutationsInto(Map<String, Optional<byte[]>> target) { mount.foldMutationsInto(target); }
    /** Editor copies are shared mutable workspaces, never match runtimes; routing must not treat them as arenas. */
    public boolean editor() { return editor; }
    public boolean frozen() { return frozen; }
    public void activate() {
        if (!editor) applyRandomTickSpeed();
        frozen = false;
    }
    public void freeze() { frozen = true; }

    /**
     * The full-simulation switch of an editing copy. {@code false} is the default edit mode: the
     * world ticks (doors, containers, block entities, scheduled ticks, plain world time), but the
     * ambient profile is suppressed — natural mob spawning, random ticks, daylight/weather
     * progression and creature AI. {@code true} restores the authored rules with the draft's random
     * tick speed. Match runtimes ignore this flag entirely.
     * 编辑副本的完整模拟开关。{@code false} 是默认编辑模式：世界走刻（门、容器、方块实体、计划刻、
     * 普通世界时间），但环境形态被抑制——自然刷怪、随机刻、昼夜/天气推进与生物 AI。{@code true} 解除
     * 抑制并按草稿设置随机刻速度，其他规则恢复地图原值。比赛运行副本完全无视此开关。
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

    /** The copy ticks against its own rules, not the overworld's /gamerule values. Never overwrite the template.
     * 副本使用自己的规则走刻，不读主世界的 /gamerule。覆盖值不写回模板原值。 */
    private void applyRandomTickSpeed() {
        int speed = MapRules.get(configDocument, MapRules.Field.RANDOM_TICK_SPEED).orElseGet(() ->
                authoredRuleInt("randomTickSpeed", net.minecraft.world.GameRules.DEFAULT_RANDOM_TICK_SPEED));
        world.getGameRules().get(net.minecraft.world.GameRules.RANDOM_TICK_SPEED).set(speed, world.getServer());
    }

    private void restoreAuthoredRules(net.minecraft.world.GameRules rules, MinecraftServer server) {
        rules.get(net.minecraft.world.GameRules.DO_MOB_SPAWNING).set(authoredRule("doMobSpawning", true), server);
        applyRandomTickSpeed();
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

    // =============================================================================================
    // Prepared editor copies and retired-copy reclamation (reset pipeline)
    // =============================================================================================

    /**
     * Server thread entry: captures every pure input and hands the byte-level preparation to the
     * given executor. The background half reads the template metadata into immutable memory
     * (archive reads are memory-resident decompression, never live file IO), validates identity,
     * data version and paths, and creates the instance directory with its ownership marker —
     * nothing that touches registries, worlds or native Minecraft objects ever leaves the server
     * thread. The future completes with a {@link PreparedEditor} whose ownership of {@code archive}
     * transfers at this call: on any failure the archive is closed for the caller and it must not
     * be reused. / 服务端线程入口：捕获全部纯输入，把字节级准备工作交给给定执行器。后台一半把模板元数据
     * 读入不可变内存（归档读取是常驻内存的解压，绝不触碰活动文件），校验身份、数据版本与路径，并创建
     * 带归属标记的实例目录——任何涉及注册表、世界或原生 Minecraft 对象的工作绝不离开服务端线程。future 以
     * 一个 {@link PreparedEditor} 完成，其 {@code archive} 所有权在本次调用即转移：失败时由本侧关闭归档，
     * 调用方不得再使用它。
     */
    public static java.util.concurrent.CompletableFuture<PreparedEditor> prepareEditor(
            MinecraftServer server, RegistryKey<World> logicalKey, SlimeTemplateStore.Archive archive,
            java.util.concurrent.Executor executor) {
        if (!server.isOnThread()) throw new IllegalStateException("Slime editor preparation must start on the server thread");
        SlimeServerAccessor access = (SlimeServerAccessor) server;
        RegistryKey<World> key = runtimeKey(logicalKey);
        Path root = privateRoot(server);
        Path directory = access.sparkdlc$getSession().getWorldDirectory(key).toAbsolutePath().normalize();
        java.util.concurrent.CompletableFuture<PreparedEditor> future = new java.util.concurrent.CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    NbtCompound metadata = SlimeNbt.decode(archive.read("metadata.nbt"));
                    String mapId = logicalKey.getValue().toString();
                    if (!mapId.equals(metadata.getString("MapId")) || !mapId.equals(archive.mapId())) {
                        throw new IOException("Slime template map identity mismatch");
                    }
                    if (metadata.getInt("DataVersion") != SharedConstants.getGameVersion().getSaveVersion().getId()) {
                        throw new IOException("Slime template belongs to a different Minecraft data version");
                    }
                    SlimeRuntimeDirectories.prepare(root, directory, mapId);
                    future.complete(new PreparedEditor(logicalKey, key, archive, metadata, directory, root, mapId));
                } catch (IOException | RuntimeException failure) {
                    try { archive.close(); } catch (IOException close) { failure.addSuppressed(close); }
                    try { SlimeRuntimeDirectories.delete(root, directory, logicalKey.getValue().toString()); }
                    catch (IOException cleanup) { failure.addSuppressed(cleanup); }
                    future.completeExceptionally(failure);
                }
            });
        } catch (RuntimeException rejected) {
            try { archive.close(); } catch (IOException close) { rejected.addSuppressed(close); }
            try { SlimeRuntimeDirectories.delete(root, directory, logicalKey.getValue().toString()); }
            catch (IOException cleanup) { rejected.addSuppressed(cleanup); }
            future.completeExceptionally(rejected);
        }
        return future;
    }

    /**
     * Server thread: builds the frozen editing copy from a completed {@link PreparedEditor}. Every
     * Minecraft object operation — the ServerWorld construction, registries, CCA wiring, the LOAD
     * event — runs here on the server thread, exactly as in {@link #createEditor}; the preparation
     * only saved this stage the metadata read and the directory creation. The world is registered
     * and frozen: it loads chunks and entities on demand but never simulates, carries no editor,
     * and stays invisible to sessions until the caller activates it and applies the simulation
     * profile at commit time, in the normal {@code activate(); setSimulating(...)} order.
     * 服务端线程：用已完成的 {@link PreparedEditor} 构建冻结的编辑副本。每一个 Minecraft 对象操作——ServerWorld
     * 构造、注册表、CCA 接线、LOAD 事件——都照 {@link #createEditor} 在这里的服务端线程执行；准备工作只为这一阶段
     * 省掉了元数据读取与目录创建。世界已注册且处于冻结态：按需加载区块与实体但绝不模拟，不承载编辑者，在调用方
     * 于提交时按常规 {@code activate(); setSimulating(...)} 顺序激活并应用模拟形态之前，对会话保持不可见。
     *
     * <p>Ownership: a successful call consumes the preparation and returns the owning instance; a
     * failure consumes it too — the archive is closed here exactly once, the half-built world is
     * unwound and the prepared directory is deleted, all inside this call. The preparation is
     * single-use: passing one already consumed or closed fails.
     * 所有权：成功调用消耗准备物并返回持有方实例；失败同样消耗它——归档在这里恰好关闭一次，半成品世界被解开，
     * 准备好的目录被删除，全部在本次调用内完成。准备物只能使用一次：传入已消耗或已关闭的准备物会失败。
     */
    public static NativeSlimeWorld createPreparedEditor(MinecraftServer server, PreparedEditor prepared) throws IOException {
        if (!server.isOnThread()) throw new IllegalStateException("Slime worlds must be created on the server thread");
        prepared.consume();
        NbtCompound metadata = prepared.metadata.copy();
        RegistryKey<World> key = prepared.runtimeKey;
        SlimeServerAccessor access = (SlimeServerAccessor) server;
        Path directory = prepared.directory;
        String mapId = prepared.mapId;
        SlimeTemplateStore.Archive archive = prepared.archive;
        try {
            return buildWorld(server, access, prepared.logicalKey,
                    key, archive, metadata, mapId, directory, true, false);
        } catch (Throwable failure) {
            try { SlimeRuntimeDirectories.delete(privateRoot(server), directory, mapId); }
            catch (IOException close) { failure.addSuppressed(close); }
            if (failure instanceof IOException io) throw io;
            throw new IOException("Could not create Slime runtime world", failure);
        }
    }

    /**
     * Server thread: builds and registers the copy, wiring every component exactly once. Shared by
     * the ordinary creation paths (metadata read and directory preparation done in-line) and the
     * prepared path (both already done off-thread). Archive ownership: the caller transfers it
     * into this method — failures close it here, success moves it into the mount. Activate tells
     * whether an editor copy starts live (ordinary path) or stays frozen (prepared path).
     */
    private static NativeSlimeWorld buildWorld(MinecraftServer server, SlimeServerAccessor access,
                                               RegistryKey<World> logicalKey,
                                               RegistryKey<World> key, SlimeTemplateStore.Archive archive,
                                               NbtCompound metadata, String mapId, Path directory,
                                               boolean editor, boolean activateEditor) throws IOException {
        SlimeChunkIo.Mount mount = null;
        SlimeWorldData.Storage data = null;
        ServerWorld created = null;
        boolean loadedEvent = false;
        try {
            NbtCompound propertiesTag = metadata.getCompound("Properties");
            var save = server.getSaveProperties();
            GeneratorOptions generator = propertiesTag.contains("WorldGenSettings")
                    ? GeneratorOptions.CODEC.codec().parse(NbtOps.INSTANCE, propertiesTag.get("WorldGenSettings")).result().orElse(save.getGeneratorOptions())
                    : save.getGeneratorOptions();
            LevelInfo info = LevelInfo.fromDynamic(new Dynamic<>(NbtOps.INSTANCE, propertiesTag), save.getDataConfiguration())
                    .withDifficulty(net.minecraft.world.Difficulty.PEACEFUL);
            LevelProperties properties = LevelProperties.readProperties(new Dynamic<>(NbtOps.INSTANCE, propertiesTag),
                    info, LevelProperties.SpecialProperty.NONE, generator, save.getLifecycle());
            var biome = server.getRegistryManager().get(RegistryKeys.BIOME).getEntry(BiomeKeys.PLAINS).orElseThrow();
            var flat = new FlatChunkGeneratorConfig(Optional.of(RegistryEntryList.<StructureSet>of()), biome, List.of());
            flat.getLayers().clear();
            flat.updateLayerBlocks();
            var type = dimensionTypeOf(server, mapId, metadata);
            DimensionOptions options = new DimensionOptions(type, new FlatChunkGenerator(flat));
            metadata = SlimeMapConfiguration.withLegacyJump(metadata);
            MapEnhancementsConfiguration configuration = SlimeMapConfiguration.read(server.getRegistryManager(), metadata);
            mount = SlimeChunkIo.attach(directory, archive, editor);
            data = SlimeWorldData.attach(directory, archive, metadata.getCompound("AssetPaths"));
            MapBundleAssets.attach(directory, archive, metadata);
            SOURCES.put(key, logicalKey);
            long seed = metadata.contains("Seed") ? metadata.getLong("Seed") : generator.getSeed();
            created = new ServerWorld(server, access.sparkdlc$getWorkerExecutor(), access.sparkdlc$getSession(),
                    properties, key, options, new QuietProgress(), false, seed, List.of(), true, null);
            created.setMobSpawnOptions(false, true);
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
            }
            if (activateEditor) {
                // Editing copies are live worlds from the first tick on: doors, containers, block
                // entities, scheduled ticks and the plain world clock all move; the edit-mode
                // override holds back only the ambient profile. Prepared editor copies skip this
                // branch entirely: they stay frozen and carry no simulation profile until the
                // reset commit activates them in the ordinary order.
                // 编辑副本从第一刻起就是活世界：门、容器、方块实体、计划刻与普通世界时钟全部运行；
                // 编辑模式覆盖只抑制环境形态。预准备的编辑副本完全跳过这一分支：它们保持冻结、不携带
                // 模拟形态，直到重置提交按常规顺序激活它们。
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
            MapBundleAssets.detach(directory);
            if (data != null) data.close();
            if (mount != null) try { mount.close(); } catch (IOException close) { failure.addSuppressed(close); }
            else try { archive.close(); } catch (IOException close) { failure.addSuppressed(close); }
            if (failure instanceof IOException io) throw io;
            throw new IOException("Could not create Slime runtime world", failure);
        }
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
            var decoded=SlimeSourceWorldIO.decodeDimensionOptions(server.getRegistryManager(),metadata.getCompound("DimensionOptions"));
            if(decoded.status()==SlimeSourceWorldIO.Status.RESOLVED)return decoded.options().dimensionTypeEntry();
            throw new IOException(decoded.detail()==null?"The carried dimension type cannot be used for this native world":decoded.detail());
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
        try {
            SlimeRuntimeDirectories.prepare(privateRoot(server), directory, mapId);
            return buildWorld(server, access, logicalKey, key,
                    archive, metadata, mapId, directory, editor, editor);
        } catch (Throwable failure) {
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
        MapBundleAssets.detach(directory);
        data.close();
        try { mount.close(); }
        catch (IOException error) { if (failure == null) failure = error; else failure.addSuppressed(error); }
        OPEN.remove(world.getRegistryKey(), this);
        SOURCES.remove(world.getRegistryKey());
        try { SlimeRuntimeDirectories.delete(privateRoot(server), directory, sourceKey.getValue().toString()); }
        catch (IOException error) { if (failure == null) failure = error; else failure.addSuppressed(error); }
        if (failure != null) throw failure;
    }

    // =============================================================================================
    // Retired copies: native close on the server thread, directory deletion in the background
    // =============================================================================================

    /**
     * The three measured pieces of the server-thread half of {@link #closeRetired}, in nanoseconds:
     * the UNLOAD event listeners, the indivisible {@code ServerWorld.close()} (worker shutdown,
     * queue joins — chunk saves are discarded exactly as in {@link #close()}), and the in-memory
     * storage release. The directory deletion is not part of the server thread at all; measure it
     * through the returned future instead. / {@link #closeRetired} 服务端线程一半的三段实测耗时（纳秒）：
     * UNLOAD 事件监听、不可拆分的 {@code ServerWorld.close()}（工作线程关闭与队列并入——区块保存与
     * {@link #close()} 一样被丢弃），以及内存存储释放。目录删除完全不占用服务端线程；请通过返回的
     * future 计量它。
     */
    public record CloseTimings(long unloadEventNanos, long nativeCloseNanos, long storageReleaseNanos) { }

    private volatile CloseTimings closeTimings;
    private volatile java.util.concurrent.CompletableFuture<Void> retiredFuture;

    /** The server-thread timing record of this copy's {@link #closeRetired}; null before it ran. */
    public @org.jetbrains.annotations.Nullable CloseTimings closeTimings() { return closeTimings; }

    /**
     * True while the loadable/saveable work queues of this copy are quiet enough that
     * {@code ServerWorld.close()} is a worker-shutdown join rather than real IO: the chunk-storage
     * worker reports no pending shutdown work, the ticket/shutdown check is clear, and the lighting
     * engine has no queued updates. Best-effort and server-thread oriented — the caller polls it
     * across ticks to pick the cheapest moment for the indivisible close; closing while it is
     * false is still correct, just potentially slower. / 当本副本的可加载/可保存工作队列足够安静，
     * 使得 {@code ServerWorld.close()} 只是工作线程并入而非真实 IO 时为 true：区块存储工作线程没有
     * 未决的关闭工作、票据/关闭检查干净、光照引擎没有排队更新。尽力而为且面向服务端线程——调用方跨 tick
     * 轮询它，为不可拆分的关闭挑选最省的时刻；在它为 false 时关闭依然正确，只是可能更慢。
     */
    public boolean isReadyToClose() {
        var chunks = world.getChunkManager();
        if (chunks.chunkLoadingManager.shouldDelayShutdown()) return false;
        if (chunks.chunkLoadingManager.getTicketManager().shouldDelayShutdown()) return false;
        if (world.getLightingProvider().hasUpdates()) return false;
        return true;
    }

    /**
     * Server thread: the reset pipeline's deferred retirement of this copy. Everything Minecraft —
     * the UNLOAD event, the world unregistration, the indivisible {@code ServerWorld.close()} and
     * the in-memory storage release — stays exactly where {@link #close()} keeps it, on the server
     * thread; only the recursive instance-directory deletion, which never involves a Minecraft
     * object, is handed to {@code executor}. The returned future completes when that deletion
     * settled, exceptionally when either half failed; a deletion failure leaves the owned directory
     * on disk for the startup sweep and is never hidden.
     * 服务端线程：重置管线对本副本的延后退役。一切 Minecraft 相关——UNLOAD 事件、世界注销、不可拆分的
     * {@code ServerWorld.close()} 与内存存储释放——完全保持在 {@link #close()} 所在的服务端线程；只有不涉及任何
     * Minecraft 对象的实例目录递归删除交给 {@code executor}。返回的 future 在删除结算时完成，任一半失败则以异常
     * 完成；删除失败会把带归属标记的目录留在磁盘等待启动清扫，绝不隐瞒。
     *
     * <p>The ordinary {@link #close()} keeps its fully synchronous contract for the session
     * lifecycle; this method is the retirement path and never replaces it. Idempotent: a second
     * call returns the in-flight future, and a call after {@link #close()} completes immediately.
     * The physical runtime key is never reused, so no later session can be touched by the
     * background deletion. / 普通 {@link #close()} 为会话生命周期保留其完全同步的契约；本方法是退役路径，
     * 绝不取而代之。幂等：第二次调用返回在途 future；在 {@link #close()} 之后调用立即完成。物理运行键
     * 绝不复用，因此后台删除绝不可能触及任何后续会话。
     */
    public java.util.concurrent.CompletableFuture<Void> closeRetired(java.util.concurrent.Executor executor) throws IOException {
        if (closed) {
            java.util.concurrent.CompletableFuture<Void> inFlight = retiredFuture;
            return inFlight == null ? java.util.concurrent.CompletableFuture.completedFuture(null) : inFlight;
        }
        if (!world.getPlayers().isEmpty()) throw new IOException("Players are still inside the Slime runtime");
        MinecraftServer server = world.getServer();
        if (!server.isOnThread()) throw new IllegalStateException("Slime worlds must be closed on the server thread");
        closed = true;
        IOException failure = null;
        long start = System.nanoTime();
        long unloadNanos;
        try (var ignored = SlimeWorldContext.enter(world)) { ServerWorldEvents.UNLOAD.invoker().onWorldUnload(server, world); }
        catch (Throwable error) { failure = new IOException("A world-unload listener failed", error); }
        unloadNanos = System.nanoTime() - start;
        ((SlimeServerAccessor) server).sparkdlc$getWorlds().remove(world.getRegistryKey(), world);
        discarding = true;
        long closeStart = System.nanoTime();
        try (var ignored = SlimeWorldContext.enter(world)) { world.close(); }
        catch (Throwable error) { if (failure == null) failure = new IOException("Native world close failed", error); else failure.addSuppressed(error); }
        long nativeCloseNanos = System.nanoTime() - closeStart;
        long storageStart = System.nanoTime();
        MapBundleAssets.detach(directory);
        data.close();
        try { mount.close(); }
        catch (IOException error) { if (failure == null) failure = error; else failure.addSuppressed(error); }
        OPEN.remove(world.getRegistryKey(), this);
        SOURCES.remove(world.getRegistryKey());
        long storageNanos = System.nanoTime() - storageStart;
        closeTimings = new CloseTimings(unloadNanos, nativeCloseNanos, storageNanos);
        Path root = privateRoot(server);
        String mapId = sourceKey.getValue().toString();
        java.util.concurrent.CompletableFuture<Void> future = new java.util.concurrent.CompletableFuture<>();
        retiredFuture = future;
        IOException serverFailure = failure;
        Runnable deletion = () -> {
            try {
                SlimeRuntimeDirectories.delete(root, directory, mapId);
                if (serverFailure != null) future.completeExceptionally(serverFailure);
                else future.complete(null);
            } catch (IOException | RuntimeException error) {
                SparkDLC.LOGGER.warn("The retired Slime copy directory {} could not be deleted;"
                        + " the ownership marker keeps it recoverable for the startup sweep", directory, error);
                IOException ioError = error instanceof IOException io ? io : new IOException("Retired directory deletion failed", error);
                if (serverFailure != null) {
                    serverFailure.addSuppressed(ioError);
                    future.completeExceptionally(serverFailure);
                } else {
                    future.completeExceptionally(ioError);
                }
            }
        };
        try {
            executor.execute(deletion);
        } catch (RuntimeException rejected) {
            SparkDLC.LOGGER.warn("The retired Slime copy directory {} could not be scheduled for deletion;"
                    + " the ownership marker keeps it recoverable for the startup sweep", directory, rejected);
            IOException ioError = new IOException("Retired directory deletion was rejected by the executor", rejected);
            if (serverFailure != null) {
                serverFailure.addSuppressed(ioError);
                future.completeExceptionally(serverFailure);
            } else {
                future.completeExceptionally(ioError);
            }
        }
        return future;
    }

    /**
     * The preparation output of {@link #prepareEditor}: immutable inputs captured for the
     * server-thread construction. It owns the template archive exactly once — consumption by
     * {@link #createPreparedEditor} moves that ownership into the world (or closes it on failure),
     * and {@link #close()} releases it together with the prepared directory when the pipeline
     * abandons the preparation. Both terminal transitions are idempotent and single-use.
     * {@link #prepareEditor} 的准备产物：为服务端线程构造捕获的不可变输入。它恰好一次持有模板归档——被
     * {@link #createPreparedEditor} 消耗会把所有权移入世界（失败时在本侧关闭），而管线放弃准备时 {@link #close()}
     * 连归档带准备好的目录一并释放。两个终态转换都幂等，且只能生效一次。
     */
    public static final class PreparedEditor {
        private final RegistryKey<World> logicalKey;
        private final RegistryKey<World> runtimeKey;
        private final SlimeTemplateStore.Archive archive;
        private final NbtCompound metadata;
        private final Path directory;
        private final Path root;
        private final String mapId;
        private final String revision;
        private boolean terminal;

        private PreparedEditor(RegistryKey<World> logicalKey, RegistryKey<World> runtimeKey,
                               SlimeTemplateStore.Archive archive, NbtCompound metadata,
                               Path directory, Path root, String mapId) {
            this.logicalKey = logicalKey;
            this.runtimeKey = runtimeKey;
            this.archive = archive;
            this.metadata = metadata;
            this.directory = directory;
            this.root = root;
            this.mapId = mapId;
            this.revision = archive.revision();
        }

        public RegistryKey<World> logicalKey() { return logicalKey; }
        /** The never-reused physical key the prepared copy will be registered under. */
        public RegistryKey<World> runtimeKey() { return runtimeKey; }
        /** The prepared instance directory carrying this module's ownership marker. */
        public Path directory() { return directory; }
        /** Immutable copy of the prepared template metadata. / 准备好的模板元数据的不可变拷贝。 */
        public NbtCompound metadata() { return metadata.copy(); }
        /** The pinned template revision, answerable even after consumption or close. */
        public String revision() { return revision; }

        private synchronized void consume() throws IOException {
            if (terminal) throw new IOException("The prepared editor copy was already consumed or closed");
            terminal = true;
        }

        /**
         * Releases the prepared archive and deletes the prepared directory when the pipeline
         * abandons this preparation. Synchronous constant-time IO: at this stage the directory
         * holds only the ownership marker. Idempotent; nothing happens after consumption.
         * 管线放弃这次准备时释放准备好的归档并删除准备好的目录。同步的常量时间 IO：此阶段目录里只有
         * 归属标记。幂等；消耗之后不再有任何效果。
         */
        public synchronized void close() {
            if (terminal) return;
            terminal = true;
            try { archive.close(); }
            catch (IOException error) { SparkDLC.LOGGER.warn("Could not close an abandoned prepared Slime archive of {}", mapId, error); }
            try { SlimeRuntimeDirectories.delete(root, directory, mapId); }
            catch (IOException error) { SparkDLC.LOGGER.warn("Could not delete the abandoned prepared Slime directory {}", directory, error); }
        }
    }

    private static final class QuietProgress implements WorldGenerationProgressListener {
        @Override public void start(ChunkPos position) { }
        @Override public void setChunkStatus(ChunkPos position, ChunkStatus status) { }
        @Override public void start() { }
        @Override public void stop() { }
    }
}
