package dev.caecorthus.sparkdlc.round.mapreset.slime;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;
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
 *   <li>the diagnostic rules — {@link #DIAGNOSTIC_VERSION}, bumped whenever the scan rules,
 *       adaptation rules or report semantics change in a way that can alter verdicts even inside
 *       one mod build,</li>
 *   <li>the runtime environment — {@link #environment(MinecraftServer)}, a fingerprint of the
 *       Minecraft and Java versions, every mod's physical jar bytes (nested mods ride on their
 *       outermost jar, and the loader-synthesized {@code java} mod riding on its declared
 *       {@code java.home} origin proves itself by the pinned version lines), the ordered set
 *       of enabled data packs with content hashes of the world {@code datapacks} entries,
 *       and the actual config directory content.</li>
 * </ul>
 *
 * <p>The environment is only trustworthy when every input can be proven. A development
 * installation (class directories instead of jars), a mod whose origin the loader cannot tie to
 * physical files, an unreadable or oversized source, a symlink inside a hashed tree, or a data
 * pack that cannot be attributed to a file inside {@code world/datapacks} all make
 * {@link #environment(MinecraftServer)} return the empty string — and an empty environment
 * can never produce reuse, because {@link #reusable} and {@link #stamp} both refuse it. The same
 * fail-closed rule caps the hashing work: file-count, byte-total and per-file budgets are hard
 * limits that yield "unprovable" rather than partial proof. Every source is strictly read-only,
 * only irreversible hashes ever leave the machine's memory, and no configuration content or
 * credentials are logged or persisted — the fingerprint itself is a SHA-256 of the canonical
 * description.
 *
 * <p>False reuse is the only dangerous direction, and the design makes it structurally
 * unreachable: any tear, race or corruption in the computation merely produces a fingerprint
 * that never matches a later honest one, degrading to a rescan. Datapack reloads genuinely change
 * the environment, so {@link #register()} hooks {@code END_DATA_PACK_RELOAD} to invalidate the
 * per-server memo (success or failure — a failed reload still replaces the effective pack set),
 * and {@code SERVER_STOPPED} to drop it entirely. Mod jars cannot change meaningfully inside one
 * JVM session, so no other invalidation trigger exists.
 *
 * <p>{@link #environment} is designed for the background import IO thread: the expensive hashing
 * runs at most once per server per invalidation epoch and is memoized. {@link #reusable} and
 * {@link #stamp} are pure functions over the report compound: the three cache fields
 * ({@value #FIELD_CONTENT_IDENTITY}, {@value #FIELD_ENVIRONMENT},
 * {@value #FIELD_DIAGNOSTIC_VERSION}) are opaque passengers — every other key, including the
 * issue list, anomalies and any unknown future fields, is preserved verbatim, and the source
 * report is never mutated.
 */
public final class ImportCompatibilityCache {

    /**
     * Version of the diagnostic rule set this cache vouches for. The rules live inside the mod
     * jar whose hash already keys the environment, so in practice a rules change always arrives
     * with a new jar; this field is the explicit guard for the rare case where semantics depend
     * on something the jar hash cannot see, and it makes the dependency greppable. Bump it
     * whenever scan or adaptation semantics change without a jar change being guaranteed.
     */
    public static final int DIAGNOSTIC_VERSION = 1;

    /** Opaque report field: the caller-supplied full content identity of the scanned container. */
    public static final String FIELD_CONTENT_IDENTITY = "ContentIdentity";
    /** Opaque report field: the environment fingerprint the scan ran under. */
    public static final String FIELD_ENVIRONMENT = "Environment";
    /** Opaque report field: the diagnostic rule version the scan implemented. */
    public static final String FIELD_DIAGNOSTIC_VERSION = "DiagnosticVersion";

    // Hashing budgets. Exceeding any of them means the input cannot be proven, not that it is
    // big-but-fine: the fingerprint degrades to "unprovable" and every report is rescanned.
    /** One outer mod jar may not exceed this size for its bytes to be hashed. */
    private static final long MAX_MOD_FILE_BYTES = 1L << 30; // 1 GiB
    /** Total bytes hashed across all mod jars in one environment computation. */
    private static final long MAX_MOD_TOTAL_BYTES = 4L << 30; // 4 GiB
    /** Total bytes inside one tree (config directory or directory data pack). */
    private static final long MAX_TREE_TOTAL_BYTES = 256L << 20; // 256 MiB
    /** Regular files inside one tree. */
    private static final int MAX_TREE_FILES = 8192;
    /** Bytes of one zip data pack file. */
    private static final long MAX_PACK_FILE_BYTES = MAX_TREE_TOTAL_BYTES;

        private static final int PACKET_FIXER_CONFIG_LIMIT = 64 * 1024;
        private static final Pattern PACKET_FIXER_TIMESTAMP = Pattern.compile(
                "\\A#Packet Fixer config file\\.\\r?\\n#[^\\r\\n]*\\r?\\n#[^\\r\\n]*\\r?\\n"
                        + "(#[A-Z][a-z]{2} [A-Z][a-z]{2} [0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2} [A-Za-z0-9_:+-]+ [0-9]{4}\\r?\\n)");

    /**
     * Mods the loader synthesizes rather than discovers: they have no physical jar, so their
     * version string is the strongest identity available. Minecraft itself is additionally
     * pinned by the game/data version lines of the fingerprint, and the {@code java} runtime
     * mod by the java.version/java.vm lines — its loader-declared origin is the {@code
     * java.home} directory, proven by {@link #isRuntimeBuiltinDirectory} instead of a jar hash.
     * Any other mod without a provable origin makes the whole environment unprovable.
     */
    private static final Set<String> BUILTIN_MOD_IDS = Set.of("java", "minecraft", "fabricloader");

    /** Vanilla names enabled file packs after their {@code world/datapacks} entry: {@code file/<name>}. */
    private static final String FILE_PACK_PREFIX = "file/";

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
     * startup. Idempotent. A datapack reload — even a failed one — can replace the effective
     * pack set, so it always invalidates; server stop drops the memo entirely.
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
     * The environment fingerprint for {@code server}, or the empty string when the environment
     * cannot be proven from physical, hashed sources. Safe — and intended — to call from the
     * background import IO thread: the computation is memoized per server and reruns only after
     * {@link #invalidate}, which {@link #register()} wires to datapack reloads and server stop.
     * A memoized empty result is deliberate: it keeps a broken installation deterministic for
     * the rest of the session instead of re-failing on every scan.
     */
    public static String environment(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        return ENVIRONMENTS.computeIfAbsent(server, ImportCompatibilityCache::computeEnvironment);
    }

    private static String computeEnvironment(MinecraftServer server) {
        try {
            StringBuilder canonical = new StringBuilder(4096);
            var gameVersion = SharedConstants.getGameVersion();
            canonical.append("mc.name=").append(gameVersion.getName()).append('\n');
            canonical.append("mc.id=").append(gameVersion.getId()).append('\n');
            canonical.append("mc.data=").append(gameVersion.getSaveVersion().getId()).append('\n');
            canonical.append("java=").append(System.getProperty("java.version")).append('\n');
            canonical.append("java.vm=").append(System.getProperty("java.vm.name"))
                    .append('/').append(System.getProperty("java.vm.version")).append('\n');
            String mods = modFingerprints();
            if (mods == null) {
                return "";
            }
            canonical.append(mods);
            String packs = datapackFingerprints(server);
            if (packs == null) {
                return "";
            }
            canonical.append(packs);
            String config = configFingerprint();
            if (config == null) {
                return "";
            }
            canonical.append(config);
            return sha256Hex(canonical.toString().getBytes(StandardCharsets.UTF_8));
        } catch (RuntimeException failure) {
            LOGGER.warn("Import compatibility environment is unprovable; reports will be rescanned: {}",
                    failure.toString());
            return "";
        }
    }

    /**
     * One line per active mod: {@code mod <id>=<sha256 of its outermost physical jar>}. Nested
     * mods ride on the outermost carrier jar, exactly as the loader physically ships them, so a
     * jiJed dependency needs no separate hash — but it still gets its own line, because the
     * active-mod set itself is part of the environment. The synthesized {@code java} mod has
     * no jar: the loader declares the {@code java.home} directory as its origin, and the
     * java.version/java.vm lines already pin what that directory means, so a verified
     * runtime-home origin contributes the builtin version line instead of a tree hash. Returns
     * null when any mod cannot be tied to a provable source — every other directory origin is
     * exactly what a development class-directory installation produces.
     */
    private static String modFingerprints() {
        Map<String, String> hashCache = new HashMap<>();
        long[] remainingBudget = {MAX_MOD_TOTAL_BYTES};
        List<String> lines = new ArrayList<>();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            ModContainer carrier = mod;
            for (int depth = 0; depth < 16; depth++) {
                Optional<ModContainer> parent = carrier.getContainingMod();
                if (parent.isEmpty()) {
                    break;
                }
                carrier = parent.get();
            }
            String id = mod.getMetadata().getId();
            ModOrigin origin = carrier.getOrigin();
            switch (origin.getKind()) {
                case PATH -> {
                    List<Path> paths = origin.getPaths();
                    if (paths.isEmpty()) {
                        LOGGER.warn("Import compatibility environment is unprovable: mod {} has an empty origin", id);
                        return null;
                    }
                    if (isRuntimeBuiltinDirectory(id, carrier == mod, paths)) {
                        // The loader synthesizes "java" from the runtime home directory itself —
                        // a directory origin that is still provable, because the fingerprint
                        // pins the java.version/java.vm lines and the mod's own version string
                        // is the specification version. Hashing the JRE tree would only hide a
                        // JDK patch level the version lines already name.
                        lines.add("mod " + id + "=builtin:" + mod.getMetadata().getVersion().getFriendlyString());
                        continue;
                    }
                    List<String> keys = new ArrayList<>(paths.size());
                    for (Path path : paths) {
                        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                            LOGGER.warn("Import compatibility environment is unprovable: mod {} originates"
                                    + " from a directory or unreadable source (development installs are never cached)", id);
                            return null;
                        }
                        keys.add(path.toAbsolutePath().normalize().toString());
                    }
                    Collections.sort(keys);
                    List<String> hashes = new ArrayList<>(keys.size());
                    for (String key : keys) {
                        String hex = hashCache.get(key);
                        if (hex == null) {
                            hex = sha256File(Path.of(key), remainingBudget, MAX_MOD_FILE_BYTES);
                            if (hex == null) {
                                LOGGER.warn("Import compatibility environment is unprovable:"
                                        + " the jar of mod {} cannot be hashed within budget", id);
                                return null;
                            }
                            hashCache.put(key, hex);
                        }
                        hashes.add(hex);
                    }
                    String combined = hashes.size() == 1 ? hashes.get(0)
                            : sha256Hex(String.join(",", hashes).getBytes(StandardCharsets.UTF_8));
                    lines.add("mod " + id + "=" + combined);
                }
                case UNKNOWN -> {
                    if (carrier != mod || !BUILTIN_MOD_IDS.contains(id)) {
                        LOGGER.warn("Import compatibility environment is unprovable: mod {} has no known origin", id);
                        return null;
                    }
                    lines.add("mod " + id + "=builtin:" + mod.getMetadata().getVersion().getFriendlyString());
                }
                default -> {
                    // NESTED never reaches the switch: the containment walk above ends at the
                    // physical carrier. Future origin kinds are unprovable by definition.
                    LOGGER.warn("Import compatibility environment is unprovable: mod {} has a non-file origin", id);
                    return null;
                }
            }
        }
        Collections.sort(lines);
        return String.join("\n", lines) + "\n";
    }

    /**
     * The one directory origin that is still provable: the loader-synthesized {@code java} mod
     * is literally the running JRE, whose only declared origin path is {@code java.home}.
     * Requiring the own-mod id, an uncontained carrier and exactly the {@code java.home}
     * directory keeps every other directory origin — development installs above all —
     * unprovable. Pure for tests.
     */
    static boolean isRuntimeBuiltinDirectory(String modId, boolean ownMod, List<Path> paths) {
        if (!ownMod || !"java".equals(modId) || paths.size() != 1) {
            return false;
        }
        Path runtime = Path.of(System.getProperty("java.home")).toAbsolutePath().normalize();
        return paths.get(0).toAbsolutePath().normalize().equals(runtime)
                && Files.isDirectory(paths.get(0), LinkOption.NOFOLLOW_LINKS);
    }

    /**
     * The ordered enabled data pack id list — the order itself changes override resolution, so
     * it is part of the fingerprint. Packs living in {@code world/datapacks} (the vanilla
     * {@code file/<entry>} ids) additionally contribute their exact content hash; every other
     * id is the vanilla pack, a feature pack or a mod-provided pack, whose content already rides
     * on the game version and the mod jar hashes. Returns null when a file pack cannot be
     * attributed to a provable path or hashed within budget.
     */
    private static String datapackFingerprints(MinecraftServer server) {
        Collection<String> enabled = server.getDataPackManager().getEnabledIds();
        if (enabled.isEmpty()) {
            // The vanilla pack is always enabled; an empty set means the manager state itself
            // is mid-mutation and cannot be trusted as a fingerprint input.
            LOGGER.warn("Import compatibility environment is unprovable: no enabled data packs are visible");
            return null;
        }
        Path datapacksDir = server.getSavePath(WorldSavePath.DATAPACKS).toAbsolutePath().normalize();
        StringBuilder out = new StringBuilder("packs:\n");
        for (String id : enabled) {
            out.append("pack ").append(id);
            if (id.startsWith(FILE_PACK_PREFIX)) {
                String fileName = id.substring(FILE_PACK_PREFIX.length());
                Path packPath = datapacksDir.resolve(fileName).normalize();
                if (packPath.getParent() == null || !packPath.getParent().equals(datapacksDir)) {
                    LOGGER.warn("Import compatibility environment is unprovable: data pack {} does not"
                            + " name a direct entry of the world datapacks directory", id);
                    return null;
                }
                String hash = hashPack(packPath);
                if (hash == null) {
                    LOGGER.warn("Import compatibility environment is unprovable: data pack {} cannot be hashed", id);
                    return null;
                }
                out.append('=').append(hash);
            } else {
                out.append("=carried");
            }
            out.append('\n');
        }
        return out.toString();
    }

    /**
     * Content identity of the actual config tree: mods may gate registry content on
     * configuration, so a config edit must invalidate reuse exactly like a pack change. Only
     * hashes ever enter the fingerprint — no file content is logged or persisted. Returns null
     * when the tree cannot be fully read within budget.
     */
    private static String configFingerprint() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        if (!Files.exists(configDir, LinkOption.NOFOLLOW_LINKS)) {
            return "config=absent\n";
        }
        String hash = hashConfigTree(configDir);
        if (hash == null) {
            LOGGER.warn("Import compatibility environment is unprovable: the config directory cannot be hashed");
            return null;
        }
        return "config=" + hash + "\n";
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
     * every existing key — the issue list, anomalies, statistics and any unknown future fields —
     * verbatim; the source compound is never mutated. The report must already be a completed
     * scan: when {@code checked} is not true, or either identity value is empty, stamping the
     * fields would only pretend reusability, so the copy is instead stripped of all three cache
     * fields (including any stale ones the input happened to carry) and can never satisfy
     * {@link #reusable}.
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
    // Hashing primitives — read-only, budget-capped, fail-closed
    // =============================================================================================

    /** One zip data pack or one directory tree; null when unreadable, symlinks inside, or over budget. */
    private static String hashPack(Path packPath) {
        if (Files.isRegularFile(packPath)) {
            long[] budget = {MAX_PACK_FILE_BYTES};
            return sha256File(packPath, budget, MAX_PACK_FILE_BYTES);
        }
        if (Files.isDirectory(packPath)) {
            return hashTree(packPath, false);
        }
        return null;
    }

    /**
     * Content hash of one regular file, streamed; the file may not exceed {@code maxFileBytes}
     * and is charged against the shared {@code remainingBudget}. Null on any failure.
     */
    private static String sha256File(Path path, long[] remainingBudget, long maxFileBytes) {
        long size;
        try {
            size = Files.size(path);
        } catch (IOException failure) {
            return null;
        }
        if (size > maxFileBytes || size > remainingBudget[0]) {
            return null;
        }
        remainingBudget[0] -= size;
        MessageDigest digest = sha256();
        byte[] buffer = new byte[64 * 1024];
        try (InputStream in = Files.newInputStream(path)) {
            for (int read; (read = in.read(buffer)) >= 0; ) {
                digest.update(buffer, 0, read);
            }
        } catch (IOException failure) {
            return null;
        }
        return hex(digest.digest());
    }

    static String hashConfigTree(Path configDir) {
        return hashTree(configDir, true);
    }

    /** Packet Fixer rewrites this Java Properties timestamp on every startup. Keep all other bytes. */
    private static byte[] withoutPacketFixerTimestamp(byte[] bytes) {
        String content = new String(bytes, StandardCharsets.ISO_8859_1);
        var timestamp = PACKET_FIXER_TIMESTAMP.matcher(content);
        if (!timestamp.find()) return bytes;
        return (content.substring(0, timestamp.start(1)) + content.substring(timestamp.end(1)))
                .getBytes(StandardCharsets.ISO_8859_1);
    }
    /**
     * Order-independent-of-machine content hash of a directory tree: entries are sorted by their
     * root-relative path, each regular file contributes that path, its exact length and its
     * bytes. Any symbolic link inside the tree, any unreadable entry, or budget overflow fails
     * the whole tree — partial proof is no proof. The root itself may be a relocation symlink;
     * only its content matters.
     */
    private static String hashTree(Path root, boolean configTree) {
        if (!Files.isDirectory(root)) {
            return null;
        }
        List<Path> entries;
        try (var walk = Files.walk(root)) {
            entries = walk.sorted().toList();
        } catch (IOException | UncheckedIOException failure) {
            return null;
        }
        MessageDigest digest = sha256();
        long totalBytes = 0L;
        int files = 0;
        byte[] buffer = new byte[64 * 1024];
        for (Path entry : entries) {
            if (entry.equals(root)) {
                continue;
            }
            if (Files.isSymbolicLink(entry)) {
                return null;
            }
            if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
                continue; // plain directories contribute through their children alone
            }
            files++;
            if (files > MAX_TREE_FILES) {
                return null;
            }
            long size;
            try {
                size = Files.size(entry);
            } catch (IOException failure) {
                return null;
            }
            totalBytes += size;
            if (totalBytes > MAX_TREE_TOTAL_BYTES) {
                return null;
            }
            String relative = root.relativize(entry).toString().replace('\\', '/');
            byte[] normalized = null;
            if (configTree && relative.equals("packetfixer.properties") && size <= PACKET_FIXER_CONFIG_LIMIT) {
                try (InputStream input = Files.newInputStream(entry)) {
                    byte[] bytes = input.readNBytes(PACKET_FIXER_CONFIG_LIMIT + 1);
                    if (bytes.length != size) return null;
                    normalized = withoutPacketFixerTimestamp(bytes);
                    size = normalized.length;
                } catch (IOException failure) {
                    return null;
                }
            }
            digest.update(relative.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0xFF);
            for (int shift = 56; shift >= 0; shift -= 8) {
                digest.update((byte) (size >>> shift));
            }
            if (normalized != null) {
                digest.update(normalized);
                continue;
            }
            try (InputStream in = Files.newInputStream(entry)) {
                for (int read; (read = in.read(buffer)) >= 0; ) {
                    digest.update(buffer, 0, read);
                }
            } catch (IOException failure) {
                return null;
            }
        }
        return hex(digest.digest());
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is a required JRE algorithm", impossible);
        }
    }

    private static String sha256Hex(byte[] bytes) {
        MessageDigest digest = sha256();
        digest.update(bytes);
        return hex(digest.digest());
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return out.toString();
    }
}
