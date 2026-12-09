package dev.caecorthus.sparkdlc.compat.furniture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;
import org.jetbrains.annotations.Nullable;

/**
 * Path model of Immersive Furniture's process-global furniture content library.
 *
 * <p>The mod resolves hash content as {@code <root>/<namespace>/<leaf>.nbt} under two fixed roots,
 * both outside every dimension's {@code data/} directory:
 *
 * <ul>
 *   <li>{@code worldRoot} = {@code <save>/immersive_furniture} ({@code SERVER_STARTING} binds it to
 *   {@code server.getSavePath(WorldSavePath.ROOT).resolve("immersive_furniture")})</li>
 *   <li>{@code gameRoot} = {@code ./immersive_furniture} relative to the process working directory;
 *   a file present here shadows the same relative name of {@code worldRoot}</li>
 * </ul>
 *
 * <p>Both roots hold immutable content-addressed bytes, so the template freezes them as read-only
 * dependencies while runtime additions must land in instance memory instead of either root.
 * 路径模型：immersive_furniture 进程级家具内容库。两个固定根都在任何维度的 data/ 之外；命中 gameRoot 的文件遮蔽
 * worldRoot 同名文件。内容寻址的不可变字节可在发布时冻结为只读依赖，runtime 新增则必须进入实例内存。
 */
public final class SlimeFurnitureStorage {
    static final String LIBRARY_ROOT = "immersive_furniture";
    private static final String SUFFIX = ".nbt";

    private SlimeFurnitureStorage() { }

    /** {@code ./immersive_furniture}, normalized the same way {@code Path.of("./immersive_furniture")} resolves. */
    static Path gameLibraryRoot() {
        return Path.of(".").toAbsolutePath().normalize().resolve(LIBRARY_ROOT).normalize();
    }

    /** {@code <save>/immersive_furniture} of the running server. */
    static Path worldLibraryRoot(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(LIBRARY_ROOT).normalize();
    }

    /**
     * Maps one resolved library file to the instance-relative data name
     * {@code immersive_furniture/<ns>/<leaf>.nbt}. Returns null when the path belongs to neither root
     * or the relative name cannot survive the strict instance-data validation (no {@code \}, no
     * {@code :}, no dot-only or empty segments).
     */
    static @Nullable String libraryDataName(Path normalizedAbsolute, @Nullable Path worldRoot, Path gameRoot) {
        String relative = relativizeLibraryFile(normalizedAbsolute, worldRoot);
        if (relative == null) relative = relativizeLibraryFile(normalizedAbsolute, gameRoot);
        if (relative == null || !relative.endsWith(SUFFIX)) return null;
        String name = LIBRARY_ROOT + "/" + relative;
        return validDataName(name) ? name : null;
    }

    /** Forward-slash two-level relative path inside {@code root}, or null when the file is not one. */
    static @Nullable String relativizeLibraryFile(Path normalizedAbsolute, @Nullable Path root) {
        if (root == null || !normalizedAbsolute.startsWith(root)) return null;
        Path relative = root.relativize(normalizedAbsolute);
        if (relative.getNameCount() != 2) return null;
        String first = relative.getName(0).toString();
        String leaf = relative.getName(1).toString();
        if (first.isEmpty() || leaf.isEmpty()) return null;
        return first + "/" + leaf;
    }

    /** Mirrors {@code SlimeWorldData.checkName} without depending on slime internals. */
    static boolean validDataName(String name) {
        if (name.isEmpty() || name.startsWith("/") || name.indexOf('\\') >= 0
                || name.indexOf(':') >= 0 || name.indexOf('\0') >= 0) {
            return false;
        }
        for (String segment : name.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) return false;
        }
        return true;
    }

    /**
     * Freezes the effective library exactly as the mod resolves it: the world root first, then the
     * game root overwriting the same relative names (a game-root file shadows the world copy at
     * runtime, so the template must freeze the shadowing bytes). Missing roots are valid: the
     * library is simply smaller, never defaulted.
     *
     * @throws IOException when a present library file or directory cannot be read; never silently skipped
     */
    static void scanLibraryInto(Path worldRoot, Path gameRoot, Map<String, byte[]> assets) throws IOException {
        scanRootInto(worldRoot, assets);
        scanRootInto(gameRoot, assets);
    }

    private static void scanRootInto(Path root, Map<String, byte[]> assets) throws IOException {
        if (Files.isSymbolicLink(root)) {
            throw new IOException("refusing to capture the furniture library: " + root + " is a symbolic link");
        }
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> namespaces = Files.list(root)) {
            for (Path namespace : namespaces.sorted().toList()) {
                if (!Files.isDirectory(namespace, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(namespace)) continue;
                try (Stream<Path> files = Files.list(namespace)) {
                    for (Path file : files.sorted().toList()) {
                        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                        String relative = namespace.getFileName() + "/" + file.getFileName();
                        String name = LIBRARY_ROOT + "/" + relative;
                        if (!relative.endsWith(SUFFIX) || !validDataName(name)) continue;
                        assets.put("data/" + name, Files.readAllBytes(file));
                    }
                }
            }
        }
    }

    /**
     * Emulates {@code Set.add(hash)} for the mod's process-global {@code alreadySaved} ledger without
     * mutating it. Inside a runtime instance the write being deduplicated lands in instance memory, so the
     * ledger must stay untouched: a hash the source world never persisted itself must not count as saved,
     * or a later source-side first save of the same content would be wrongly skipped and lost across a
     * restart. The return value is exactly what {@code Set.add} would have answered against the untouched
     * ledger: {@code true} when the hash was not present, {@code false} when it already was.
     * 在不改动进程级 alreadySaved 的前提下模拟 Set.add 的返回语义：runtime 实例内的写入落在实例内存，
     * 账本绝不能记录它们，否则源图之后对同 hash 的真实首次保存会被误跳过、重启后丢资源。返回值与对未改动
     * 账本执行真实 add 完全一致：原本不存在则为 true，已存在则为 false。
     */
    public static boolean emulateLedgerAdd(java.util.Set<?> ledger, String hash) {
        return !ledger.contains(hash);
    }
}
