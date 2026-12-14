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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.SharedConstants;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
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
 *       implement the scan and the legacy adaptation ({@code SlimeImportDiagnostics},
 *       {@code SlimeLegacyCompatibility} and their nested classes), read from the mod's own code
 *       source,</li>
 *   <li>what the scan looks things up in — {@link #environment(MinecraftServer)}: the game data
 *       version, every block with its state properties and values, every block entity type with
 *       the blocks it may sit on, every entity type and every biome.</li>
 * </ul>
 *
 * <p>Mods, data packs and configuration reach a verdict only through those registries, so a mod
 * update that leaves them as they were (the usual SparkDLC release) keeps every report of an
 * unchanged map valid; a mod that adds, removes or reshapes a block, a block entity, an entity or a
 * biome changes the fingerprint and every map is rescanned once.
 *
 * <p>False reuse is the only dangerous direction: any input that cannot be read (the rule classes
 * above all) makes {@link #environment} return the empty string, and an empty environment can
 * never produce reuse, because {@link #reusable} and {@link #stamp} both refuse it. Datapack
 * reloads may replace dynamic registries, so {@link #register()} hooks {@code END_DATA_PACK_RELOAD}
 * to invalidate the per-server memo, and {@code SERVER_STOPPED} to drop it entirely.
 *
 * <p>{@link #environment} is designed for the background import IO thread: the registries are
 * frozen by then, and the hashing runs at most once per server per invalidation epoch and is
 * memoized. {@link #reusable} and {@link #stamp} are pure functions over the report compound: the
 * three cache fields ({@value #FIELD_CONTENT_IDENTITY}, {@value #FIELD_ENVIRONMENT},
 * {@value #FIELD_DIAGNOSTIC_VERSION}) are opaque passengers — every other key, including the issue
 * list, anomalies and any unknown future fields, is preserved verbatim, and the source report is
 * never mutated.
 * <p>
 * 判断持久化的导入兼容报告能否复用、免去重扫整个模板包。扫描结论取决于三项输入，只有三者与报告产生时完全一致，复用才成立：
 * 容器字节（调用方提供的完整内容 SHA）、诊断规则（{@link #DIAGNOSTIC_VERSION} 与实现扫描和旧版适配的类的确切字节），以及扫描
 * 查询的对象：游戏数据版本、每个方块及其状态属性与取值、每个方块实体类型及其可附着的方块、每个实体类型与每个生物群系。模组、
 * 数据包与配置只能经由这些注册表影响结论，因此不改动它们的模组更新（通常的 SparkDLC 版本）让未改动地图的报告继续有效；
 * 增删或改变方块、方块实体、实体或生物群系的模组会改变指纹，所有地图各重扫一次。任何读不到的输入都让指纹为空，空指纹永不复用。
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

    /** Classes whose bytes are the scan rules, nested classes included. / 其字节即扫描规则的类，含嵌套类。 */
    private static final List<String> RULE_CLASS_PREFIXES = List.of(
            "dev/caecorthus/sparkdlc/round/mapreset/slime/SlimeImportDiagnostics",
            "dev/caecorthus/sparkdlc/round/mapreset/slime/SlimeLegacyCompatibility");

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
     * The environment fingerprint for {@code server}, or the empty string when it cannot be proven.
     * Safe — and intended — to call from the background import IO thread; memoized per server until
     * {@link #invalidate}.
     */
    public static String environment(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        return ENVIRONMENTS.computeIfAbsent(server, ImportCompatibilityCache::computeEnvironment);
    }

    private static String computeEnvironment(MinecraftServer server) {
        try {
            String rules = rulesFingerprint();
            if (rules == null) {
                return "";
            }
            MessageDigest digest = sha256();
            line(digest, "mc.data=" + SharedConstants.getGameVersion().getSaveVersion().getId());
            line(digest, "rules=" + rules);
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

    private static List<Identifier> sorted(java.util.Set<Identifier> ids) {
        List<Identifier> list = new ArrayList<>(ids);
        list.sort(null);
        return list;
    }

    /**
     * The exact bytes of the rule classes, read from wherever this mod's classes come from (its jar,
     * or the class directory of a development run); null when they cannot be found or read.
     * 规则类的确切字节，从本模组类的来源（jar，或开发运行的类目录）读取；找不到或读不出时为 null。
     */
    private static String rulesFingerprint() {
        Path source;
        try {
            source = Path.of(ImportCompatibilityCache.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException | RuntimeException failure) {
            LOGGER.warn("Import compatibility environment is unprovable: the rule classes have no readable source");
            return null;
        }
        List<String> names = new ArrayList<>();
        MessageDigest digest = sha256();
        try {
            if (Files.isDirectory(source)) {
                for (String prefix : RULE_CLASS_PREFIXES) {
                    Path dir = source.resolve(prefix).getParent();
                    String stem = prefix.substring(prefix.lastIndexOf('/') + 1);
                    try (var listing = Files.list(dir)) {
                        for (Path file : listing.toList()) {
                            String name = file.getFileName().toString();
                            if (isRuleClass(name, stem)) names.add(prefix.substring(0, prefix.lastIndexOf('/') + 1) + name);
                        }
                    }
                }
                names.sort(null);
                for (String name : names) {
                    line(digest, name);
                    digest.update(Files.readAllBytes(source.resolve(name)));
                }
            } else {
                try (ZipFile jar = new ZipFile(source.toFile())) {
                    for (ZipEntry entry : java.util.Collections.list(jar.entries())) {
                        String name = entry.getName();
                        for (String prefix : RULE_CLASS_PREFIXES) {
                            String folder = prefix.substring(0, prefix.lastIndexOf('/') + 1);
                            if (name.startsWith(folder) && isRuleClass(name.substring(folder.length()),
                                    prefix.substring(folder.length()))) names.add(name);
                        }
                    }
                    names.sort(null);
                    for (String name : names) {
                        line(digest, name);
                        try (InputStream in = jar.getInputStream(jar.getEntry(name))) {
                            digest.update(in.readAllBytes());
                        }
                    }
                }
            }
        } catch (IOException | UncheckedIOException failure) {
            LOGGER.warn("Import compatibility environment is unprovable: the rule classes cannot be read: {}",
                    failure.toString());
            return null;
        }
        if (names.size() < RULE_CLASS_PREFIXES.size()) {
            LOGGER.warn("Import compatibility environment is unprovable: rule classes are missing from {}", source);
            return null;
        }
        return hex(digest.digest());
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
        if (contentIdentity == null || environment == null || contentIdentity.isEmpty() || environment.isEmpty()) {
            return false;
        }
        if (!report.getBoolean("checked")) {
            return false;
        }
        if (report.getInt(FIELD_DIAGNOSTIC_VERSION) != DIAGNOSTIC_VERSION) {
            return false;
        }
        if (!contentIdentity.equals(report.getString(FIELD_CONTENT_IDENTITY))) {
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
