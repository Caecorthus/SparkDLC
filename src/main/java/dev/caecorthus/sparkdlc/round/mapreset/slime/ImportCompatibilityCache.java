package dev.caecorthus.sparkdlc.round.mapreset.slime;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.SharedConstants;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decides whether a persisted import-compatibility report may be reused instead of rescanning
 * the whole template archive. A scan's verdict depends on three inputs, and reuse is only sound
 * when all three are exactly the same as when the report was produced:
 *
 * <ul>
 *   <li>the container bytes — supplied by the caller as {@code contentIdentity} (the archive's
 *       full content SHA; this class deliberately never opens archives itself),</li>
 *   <li>the diagnostic rules — {@link #DIAGNOSTIC_VERSION} and the exact bytes of the classes that
 *       implement the scan, the legacy adaptation and the gameplay-support facts of the report
 *       ({@code SlimeImportDiagnostics}, {@code SlimeLegacyCompatibility},
 *       {@code mapedit.MapGameplaySupport}, {@code mapedit.MapTaskConfiguration} for its minigame
 *       list, and their nested classes), read from the mod's own code source,</li>
 *   <li>what the scan looks things up in — {@link #environment(MinecraftServer)}: the game data
 *       version, every block with its state properties and values, every block entity type with
 *       the blocks it may sit on, every entity type, every item (the adaptation audit resolves
 *       item ids) and every biome; and the registry aliases, which the scan follows
 *       ({@code getOrEmpty}) but no registry lists: the bytes of the classes that add the mod's
 *       aliases ({@code legacy.LegacyRegistryAliases}, {@code legacy.LegacyIds},
 *       {@code compat.mapcontent.SceneItems}), the block, block entity, entity and item rows of
 *       the alias table {@code /sparkdlc/legacy-ids.tsv}, and the loaded versions of Wathe and
 *       NoellesRoles, which stand for the aliases those jars add themselves.</li>
 * </ul>
 *
 * <p>Mods, data packs and configuration reach a verdict only through those registries and
 * aliases, so a mod update that leaves them as they were (the usual SparkDLC release: its own
 * version is deliberately not an input) keeps every report of an unchanged map valid; a mod that
 * adds, removes or reshapes a block, a block entity, an entity, an item, a biome or one of the
 * aliases above changes the fingerprint and every map is rescanned once. One input is out of
 * reach: an alias that some other mod adds or drops without changing any canonical id is not
 * seen (Fabric keeps no public list of aliases); Recheck rescans such a map.
 *
 * <p>False reuse is the only dangerous direction: any input that cannot be read (a rule or alias
 * class, the alias table, a required mod) makes {@link #environment} return the empty string, and
 * an empty environment can never produce reuse, because {@link #reusable}, {@link #sameRules}
 * and {@link #stamp} all refuse it. Datapack reloads may replace dynamic registries, so
 * {@link #register()} hooks {@code END_DATA_PACK_RELOAD} to invalidate the per-server memo, and
 * {@code SERVER_STOPPED} to drop it entirely.
 *
 * <p>{@link #environment} is designed for the background import IO thread (the restart recovery
 * asks it once from the server thread, see there): the registries are frozen by then, and the
 * hashing runs at most once per server per invalidation epoch and is memoized.
 * {@link #reusable}, {@link #sameRules} and {@link #stamp} are pure functions over the report
 * compound: the three cache fields ({@value #FIELD_CONTENT_IDENTITY}, {@value #FIELD_ENVIRONMENT},
 * {@value #FIELD_DIAGNOSTIC_VERSION}) are opaque passengers — every other key, including the issue
 * list, anomalies and any unknown future fields, is preserved verbatim, and the source report is
 * never mutated.
 * <p>
 * 判断持久化的导入兼容报告能否复用、免去重扫整个模板包。扫描结论取决于三项输入，只有三者与报告产生时完全一致，复用才成立：
 * 容器字节（调用方提供的完整内容 SHA）；诊断规则（{@link #DIAGNOSTIC_VERSION}，以及实现扫描、旧版适配和报告中玩法支持项的类的
 * 确切字节：{@code SlimeImportDiagnostics}、{@code SlimeLegacyCompatibility}、{@code mapedit.MapGameplaySupport}、提供小游戏
 * 列表的 {@code mapedit.MapTaskConfiguration} 及其嵌套类）；以及扫描查询的对象：游戏数据版本、每个方块及其状态属性与取值、
 * 每个方块实体类型及其可附着的方块、每个实体类型、每个物品（适配审计会解析物品 id）与每个生物群系，再加上注册表别名——扫描经
 * {@code getOrEmpty} 跟随别名，而注册表并不列出它们：添加本模组别名的类（{@code legacy.LegacyRegistryAliases}、
 * {@code legacy.LegacyIds}、{@code compat.mapcontent.SceneItems}）的字节、别名表 {@code /sparkdlc/legacy-ids.tsv} 中方块、
 * 方块实体、实体与物品的行，以及已加载的 Wathe 与 NoellesRoles 版本（代表这两个 jar 自己添加的别名）。
 *
 * <p>模组、数据包与配置只能经由这些注册表与别名影响结论，因此不改动它们的模组更新（通常的 SparkDLC 版本；本模组自身的版本
 * 特意不作为输入）让未改动地图的报告继续有效；增删或改变方块、方块实体、实体、物品、生物群系或上述别名的模组会改变指纹，所有
 * 地图各重扫一次。有一项输入无从得知：其他模组在不改动任何规范 id 的情况下增删的别名（Fabric 没有公开的别名列表），这类地图
 * 需要手动“重新检查”。任何读不到的输入（规则类或别名类、别名表、必需的模组）都让指纹为空，空指纹永不复用。
 * {@link #environment} 面向后台导入 IO 线程（重启恢复会在服务器线程上询问一次，见该方法）。
 */
public final class ImportCompatibilityCache {

    /**
     * Version of the diagnostic rule set this cache vouches for. The rule classes' bytes already
     * key the environment; this field is the explicit guard for semantics that live elsewhere.
     * Bump it whenever scan or adaptation semantics change outside those classes.
     */
    public static final int DIAGNOSTIC_VERSION = 2;

    /** Opaque report field: the caller-supplied full content identity of the scanned container. */
    public static final String FIELD_CONTENT_IDENTITY = "ContentIdentity";
    /** Opaque report field: the environment fingerprint the scan ran under. */
    public static final String FIELD_ENVIRONMENT = "Environment";
    /** Opaque report field: the diagnostic rule version the scan implemented. */
    public static final String FIELD_DIAGNOSTIC_VERSION = "DiagnosticVersion";

    /**
     * Classes whose bytes are part of the fingerprint, nested classes included; every one must be found. They are
     * named by path, never as types: the shared core may not name {@code legacy} or {@code compat}
     * ({@code verifyLayering}), and {@code verifyNoLookupByName} checks that each name is a real class of the jar.
     * 其字节计入指纹的类（含嵌套类），每一个都必须找到。这里只写路径、不作为类型引用：共享核心不得引用 {@code legacy} 与
     * {@code compat}（{@code verifyLayering}），而 {@code verifyNoLookupByName} 会检查每个名字都是 jar 中确有的类。
     */
    private static final List<String> FINGERPRINT_CLASS_PREFIXES = List.of(
            // The scan and adaptation rules. / 扫描与适配规则。
            "dev/caecorthus/sparkdlc/round/mapreset/slime/SlimeImportDiagnostics",
            "dev/caecorthus/sparkdlc/round/mapreset/slime/SlimeLegacyCompatibility",
            // The report's gameplaySupport facts, and the minigame list they are judged by.
            // 报告中的 gameplaySupport 项，以及判定它们所依据的小游戏列表。
            "dev/caecorthus/sparkdlc/mapedit/MapGameplaySupport",
            "dev/caecorthus/sparkdlc/mapedit/MapTaskConfiguration",
            // Everything of the mod that calls Registry#addAlias, and the reader of the alias table.
            // 本模组中调用 Registry#addAlias 的全部类，以及别名表的读取方。
            "dev/caecorthus/sparkdlc/legacy/LegacyRegistryAliases",
            "dev/caecorthus/sparkdlc/legacy/LegacyIds",
            "dev/caecorthus/sparkdlc/compat/mapcontent/SceneItems");

    /**
     * The alias table {@code LegacyIds} reads ({@code tools/unify/legacy-ids.tsv}, bundled by {@code build.gradle}).
     * {@code LegacyIds} 读取的别名表（{@code tools/unify/legacy-ids.tsv}，由 {@code build.gradle} 打包）。
     */
    private static final String ALIAS_TABLE = "/sparkdlc/legacy-ids.tsv";

    /**
     * Required dependencies whose aliases are in their own jars; the loaded version stands for the alias set. Wathe
     * aliases blocks, block entities and items ({@code WatheBlocks}, {@code WatheBlockEntities}, {@code WatheItems});
     * the pinned NoellesRoles adds none, and is listed so that one it adds later is seen.
     * 别名位于自身 jar 中的必需依赖；以已加载的版本代表其别名集合。Wathe 为方块、方块实体与物品添加别名（{@code WatheBlocks}、
     * {@code WatheBlockEntities}、{@code WatheItems}）；当前固定版本的 NoellesRoles 没有别名，列入是为了日后它添加时能被察觉。
     */
    private static final List<String> ALIASING_DEPENDENCIES = List.of("wathe", "noellesroles");

    private static final Logger LOGGER = LoggerFactory.getLogger(ImportCompatibilityCache.class);
    private static final ConcurrentHashMap<MinecraftServer, String> ENVIRONMENTS = new ConcurrentHashMap<>();
    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    private ImportCompatibilityCache() {
    }

    // =============================================================================================
    // Lifecycle
    // =============================================================================================

    /**
     * One-time wiring of the invalidation triggers; the parent service calls this from its own
     * startup. Idempotent. A datapack reload — even a failed one — can replace dynamic registries,
     * so it always invalidates; server stop drops the memo entirely.
     */
    public static void register() {
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> invalidate(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(ImportCompatibilityCache::invalidate);
    }

    /** Drops the memoized environment of one server; the next {@link #environment} recomputes it. */
    public static void invalidate(MinecraftServer server) {
        if (server != null) {
            ENVIRONMENTS.remove(server);
        }
    }

    // =============================================================================================
    // Environment fingerprint
    // =============================================================================================

    /**
     * The environment fingerprint for {@code server}, or the empty string when it cannot be proven. Memoized per
     * server until {@link #invalidate}; an empty result is memoized like any other, deliberately: an unprovable
     * environment stays unprovable (and is logged once) until the next invalidation instead of failing again on
     * every scan.
     *
     * <p>Intended for the background import IO thread, where every scan asks. The restart recovery also asks once
     * from the server thread, to decide whether a stored report may keep its map available while it is rechecked
     * ({@code SlimeMapImports#queueCompatibilityCheck}). That is acceptable: recovery runs inside a server tick, so
     * the static registries are frozen and the dynamic ones are loaded; the computation walks registries and reads a
     * few classes and one table of the mod itself, never a map archive; and it happens at most once per invalidation
     * epoch, whichever thread comes first (the other one waits for that result, it does not compute a second one).
     * <p>
     * {@code server} 的环境指纹，无法证明时为空串。按服务器缓存到 {@link #invalidate} 为止；空结果同样被缓存，这是有意为之：
     * 无法证明的环境在下次失效前一直无法证明（只记一次日志），而不是每次扫描都再失败一遍。
     *
     * <p>它面向后台导入 IO 线程，每次扫描都在那里询问。重启恢复也会在服务器线程上询问一次，用来判断已存报告能否让地图在重新检查
     * 期间保持可用（{@code SlimeMapImports#queueCompatibilityCheck}）。这是可以接受的：恢复在服务器 tick 内执行，静态注册表已
     * 冻结、动态注册表已加载；计算只遍历注册表并读取本模组的几个类和一张表，从不打开地图包；并且每个失效周期最多计算一次，
     * 先到的线程负责计算（另一个线程等待其结果，不会再算一遍）。
     */
    public static String environment(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        return ENVIRONMENTS.computeIfAbsent(server, ImportCompatibilityCache::computeEnvironment);
    }

    private static String computeEnvironment(MinecraftServer server) {
        try {
            String classes = classFingerprint();
            if (classes == null) {
                return "";
            }
            MessageDigest digest = sha256();
            line(digest, "mc.data=" + SharedConstants.getGameVersion().getSaveVersion().getId());
            line(digest, "classes=" + classes);
            if (!aliasRows(digest) || !aliasingDependencies(digest)) {
                return "";
            }
            for (Identifier id : sorted(Registries.BLOCK.getIds())) {
                StringBuilder block = new StringBuilder("block ").append(id);
                List<Property<?>> properties = new ArrayList<>(Registries.BLOCK.get(id).getStateManager().getProperties());
                properties.sort(Comparator.comparing(Property::getName));
                for (Property<?> property : properties) {
                    block.append(' ').append(property.getName()).append('=').append(values(property));
                }
                line(digest, block.toString());
            }
            List<Block> blocks = new ArrayList<>();
            for (Identifier id : sorted(Registries.BLOCK.getIds())) blocks.add(Registries.BLOCK.get(id));
            for (Identifier id : sorted(Registries.BLOCK_ENTITY_TYPE.getIds())) {
                BlockEntityType<?> type = Registries.BLOCK_ENTITY_TYPE.get(id);
                StringBuilder entity = new StringBuilder("block_entity ").append(id);
                for (Block block : blocks) {
                    if (type.supports(block.getDefaultState())) entity.append(' ').append(Registries.BLOCK.getId(block));
                }
                line(digest, entity.toString());
            }
            for (Identifier id : sorted(Registries.ENTITY_TYPE.getIds())) line(digest, "entity " + id);
            // The adaptation audit canonicalizes the item ids of stored stacks. / 适配审计会规范化已存物品堆的物品 id。
            for (Identifier id : sorted(Registries.ITEM.getIds())) line(digest, "item " + id);
            var biomes = server.getRegistryManager().getOptional(RegistryKeys.BIOME);
            if (biomes.isPresent()) {
                for (Identifier id : sorted(biomes.get().getIds())) line(digest, "biome " + id);
            }
            return hex(digest.digest());
        } catch (RuntimeException failure) {
            LOGGER.warn("Import compatibility environment is unprovable; reports will be rescanned: {}",
                    failure.toString());
            return "";
        }
    }

    private static <T extends Comparable<T>> String values(Property<T> property) {
        List<String> names = new ArrayList<>();
        for (T value : property.getValues()) names.add(property.name(value));
        names.sort(null);
        return String.join(",", names);
    }

    private static List<Identifier> sorted(Set<Identifier> ids) {
        List<Identifier> list = new ArrayList<>(ids);
        list.sort(null);
        return list;
    }

    /**
     * Adds the rows of the alias table that become aliases in a registry the scan resolves ids in (kind, old id, new
     * id; the kind of a row is the registry's path, exactly as {@code LegacyRegistryAliases} reads it). The other
     * kinds of the table (commands, components, payloads, …) never reach a verdict and are left out, so that renaming
     * a command does not rescan every map. False when the table cannot be read.
     * 加入别名表中会在扫描所查注册表里成为别名的行（种类、旧 id、新 id；行的种类即注册表的路径，与
     * {@code LegacyRegistryAliases} 的读法完全一致）。表中其余种类（命令、组件、数据包……）不会影响结论，故不计入，这样给命令
     * 改名不会让所有地图重扫。读不到该表时返回 false。
     */
    private static boolean aliasRows(MessageDigest digest) {
        Set<String> kinds = Set.of(kind(Registries.BLOCK), kind(Registries.BLOCK_ENTITY_TYPE),
                kind(Registries.ENTITY_TYPE), kind(Registries.ITEM));
        try (InputStream in = ImportCompatibilityCache.class.getResourceAsStream(ALIAS_TABLE)) {
            if (in == null) {
                LOGGER.warn("Import compatibility environment is unprovable: the alias table {} is missing", ALIAS_TABLE);
                return false;
            }
            for (String row : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String[] cells = row.split("\t", -1);
                if (cells.length >= 3 && kinds.contains(cells[0])) {
                    line(digest, "alias " + cells[0] + ' ' + cells[1] + ' ' + cells[2]);
                }
            }
            return true;
        } catch (IOException failure) {
            LOGGER.warn("Import compatibility environment is unprovable: the alias table {} cannot be read: {}",
                    ALIAS_TABLE, failure.toString());
            return false;
        }
    }

    private static String kind(Registry<?> registry) {
        return registry.getKey().getValue().getPath();
    }

    /**
     * Adds the loaded version of each dependency that brings aliases of its own; false when one is not loaded.
     * 加入每个自带别名的依赖的已加载版本；有依赖未加载时返回 false。
     */
    private static boolean aliasingDependencies(MessageDigest digest) {
        for (String id : ALIASING_DEPENDENCIES) {
            Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer(id);
            if (mod.isEmpty()) {
                LOGGER.warn("Import compatibility environment is unprovable: the required mod {} is not loaded", id);
                return false;
            }
            line(digest, "mod " + id + ' ' + mod.get().getMetadata().getVersion().getFriendlyString());
        }
        return true;
    }

    /**
     * The exact bytes of {@link #FINGERPRINT_CLASS_PREFIXES}, read from wherever this mod's classes come from (its
     * jar, or the class directory of a development run); null when the source cannot be read or any one of the
     * listed classes is not in it.
     * {@link #FINGERPRINT_CLASS_PREFIXES} 的确切字节，从本模组类的来源（jar，或开发运行的类目录）读取；来源读不出、或所列的类
     * 有任何一个不在其中时为 null。
     */
    private static String classFingerprint() {
        Path source;
        try {
            source = Path.of(ImportCompatibilityCache.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException | RuntimeException failure) {
            LOGGER.warn("Import compatibility environment is unprovable: the mod's classes have no readable source");
            return null;
        }
        List<String> names = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        MessageDigest digest = sha256();
        try {
            if (Files.isDirectory(source)) {
                for (String prefix : FINGERPRINT_CLASS_PREFIXES) {
                    String folder = prefix.substring(0, prefix.lastIndexOf('/') + 1);
                    String stem = prefix.substring(folder.length());
                    int before = names.size();
                    Path directory = source.resolve(folder);
                    if (Files.isDirectory(directory)) {
                        try (var listing = Files.list(directory)) {
                            for (Path file : listing.toList()) {
                                String name = file.getFileName().toString();
                                if (isRuleClass(name, stem)) names.add(folder + name);
                            }
                        }
                    }
                    if (names.size() == before) missing.add(prefix);
                }
                names.sort(null);
                for (String name : names) {
                    classBytes(digest, name, Files.readAllBytes(source.resolve(name)));
                }
            } else {
                try (ZipFile jar = new ZipFile(source.toFile())) {
                    List<String> entries = new ArrayList<>();
                    for (ZipEntry entry : java.util.Collections.list(jar.entries())) entries.add(entry.getName());
                    for (String prefix : FINGERPRINT_CLASS_PREFIXES) {
                        String folder = prefix.substring(0, prefix.lastIndexOf('/') + 1);
                        String stem = prefix.substring(folder.length());
                        int before = names.size();
                        for (String name : entries) {
                            if (name.startsWith(folder) && isRuleClass(name.substring(folder.length()), stem)) names.add(name);
                        }
                        if (names.size() == before) missing.add(prefix);
                    }
                    names.sort(null);
                    for (String name : names) {
                        try (InputStream in = jar.getInputStream(jar.getEntry(name))) {
                            classBytes(digest, name, in.readAllBytes());
                        }
                    }
                }
            }
        } catch (IOException | UncheckedIOException failure) {
            LOGGER.warn("Import compatibility environment is unprovable: the mod's classes cannot be read: {}",
                    failure.toString());
            return null;
        }
        // Per class, not by count: one class with two nested files must not stand in for another that is absent.
        // 按类逐个检查而不是比较数量：一个带两个嵌套文件的类不能顶替另一个缺失的类。
        if (!missing.isEmpty()) {
            LOGGER.warn("Import compatibility environment is unprovable: {} is missing from {}", missing, source);
            return null;
        }
        return hex(digest.digest());
    }

    private static void classBytes(MessageDigest digest, String name, byte[] bytes) {
        line(digest, name + ' ' + bytes.length);
        digest.update(bytes);
    }

    private static boolean isRuleClass(String fileName, String stem) {
        return fileName.equals(stem + ".class") || fileName.startsWith(stem + "$") && fileName.endsWith(".class");
    }

    // =============================================================================================
    // Report stamping and reuse
    // =============================================================================================

    /**
     * True only when {@code report} was stamped for exactly this {@code contentIdentity} and
     * {@code environment} under the current {@link #DIAGNOSTIC_VERSION} and carries
     * {@code checked=true}. Every failure mode — missing fields, wrong types, empty caller
     * values, a stale rule version — is a plain miss, never an error and never a reuse.
     */
    public static boolean reusable(NbtCompound report, String contentIdentity, String environment) {
        Objects.requireNonNull(report, "report");
        if (contentIdentity == null || contentIdentity.isEmpty()) {
            return false;
        }
        return sameRules(report, environment) && contentIdentity.equals(report.getString(FIELD_CONTENT_IDENTITY));
    }

    /**
     * The part of {@link #reusable} that can be told without the container's bytes: {@code report} is a finished
     * ({@code checked=true}) report stamped under the current {@link #DIAGNOSTIC_VERSION} and exactly this non-empty
     * {@code environment}, for some content identity. It does not prove reuse: the content identity is a hash of
     * the whole archive, which only the worker computes. It tells the restart recovery, on the server thread, whether
     * the stored verdict is still about today's rules and registries, so that a report from an older rule set or from
     * before a mod was removed never keeps a map available.
     * {@link #reusable} 中无需容器字节即可判断的部分：{@code report} 是一份已完成（{@code checked=true}）的报告，其印记为当前
     * {@link #DIAGNOSTIC_VERSION} 与完全相同的非空 {@code environment}，并带有某个内容标识。它并不证明可以复用：内容标识是整个
     * 包的哈希，只有后台线程才会计算。它让重启恢复在服务器线程上判断已存结论是否仍针对今天的规则与注册表，从而使旧规则集下、
     * 或某个模组被移除之前的报告绝不会让地图保持可用。
     */
    public static boolean sameRules(NbtCompound report, String environment) {
        Objects.requireNonNull(report, "report");
        if (environment == null || environment.isEmpty()) {
            return false;
        }
        if (!report.getBoolean("checked")) {
            return false;
        }
        if (report.getInt(FIELD_DIAGNOSTIC_VERSION) != DIAGNOSTIC_VERSION) {
            return false;
        }
        if (report.getString(FIELD_CONTENT_IDENTITY).isEmpty()) {
            return false;
        }
        return environment.equals(report.getString(FIELD_ENVIRONMENT));
    }

    /**
     * Returns a copy of {@code report} carrying the three opaque cache fields. The copy keeps
     * every existing key verbatim; the source compound is never mutated. When {@code checked} is not
     * true, or either identity value is empty, the copy is instead stripped of all three cache fields
     * and can never satisfy {@link #reusable}.
     */
    public static NbtCompound stamp(NbtCompound report, String contentIdentity, String environment) {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(contentIdentity, "contentIdentity");
        Objects.requireNonNull(environment, "environment");
        NbtCompound copy = report.copy();
        boolean stampable = copy.getBoolean("checked") && !contentIdentity.isEmpty() && !environment.isEmpty();
        if (!stampable) {
            copy.remove(FIELD_CONTENT_IDENTITY);
            copy.remove(FIELD_ENVIRONMENT);
            copy.remove(FIELD_DIAGNOSTIC_VERSION);
            return copy;
        }
        copy.putString(FIELD_CONTENT_IDENTITY, contentIdentity);
        copy.putString(FIELD_ENVIRONMENT, environment);
        copy.putInt(FIELD_DIAGNOSTIC_VERSION, DIAGNOSTIC_VERSION);
        return copy;
    }

    // =============================================================================================
    // Hashing primitives
    // =============================================================================================

    private static void line(MessageDigest digest, String text) {
        digest.update(text.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) '\n');
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is a required JRE algorithm", impossible);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return out.toString();
    }
}
