package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import org.jetbrains.annotations.Nullable;

/**
 * Background-worker validation for hot imports. Everything here is pure reading: the scan
 * enumerates input candidates, header-level Anvil checks prove the copied region files are
 * structurally readable before the main thread ever touches them, symlink checks keep redirected
 * data out of the world, and the entity filter strips players from restored template chunks
 * (capture already excludes them, so this is defense-in-depth against hand-built archives).
 * 后台 worker 的导入校验：扫描候选、Anvil 区域文件头结构校验、符号链接拒绝、实体记录递归剔除玩家。
 * 全部为只读操作；主线程登记世界之前，拷贝进来的区域文件必须先通过这些检查。
 */
public final class SlimeImportValidator {

    /** An Anvil input; ordinary inbox folders carry no user-created completion marker. */
    public record VanillaCandidate(Path importing, @Nullable Path ready, net.minecraft.util.Identifier dimension) {
    }

    /** A normal archive or an explicitly committed staging input; normal archives need no marker. */
    public record TemplateCandidate(Path importing, @Nullable Path ready, net.minecraft.util.Identifier mapId) {
    }

    /** Inputs whose shape is wrong for a ready-committed import (bad segments, non-directory). */
    public record MalformedInput(Path path, String reason) {
    }

    private SlimeImportValidator() {
    }

    /** Stable filesystem facts used before and after a marker-free input is read. */
    public record FileStamp(long bytes, java.nio.file.attribute.FileTime modified, String key) { }
    public record DirectoryStamp(java.util.Map<String, FileStamp> files) {
        public DirectoryStamp { files = java.util.Map.copyOf(files); }
    }

    public static DirectoryStamp directoryStamp(Path root) throws IOException {
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(root))
            throw new IOException("The Anvil source is not a real directory");
        java.util.Map<String, FileStamp> files = new java.util.TreeMap<>();
        try (Stream<Path> walk = Files.walk(root, 65)) {
            var paths = walk.iterator();
            while (paths.hasNext()) {
                Path path = paths.next();
                var attributes = Files.readAttributes(path, java.nio.file.attribute.BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (attributes.isSymbolicLink()) throw new IOException("The Anvil source contains a symbolic link: " + root.relativize(path));
                if (files.size() >= 131072 || root.relativize(path).getNameCount() > 64)
                    throw new IOException("The Anvil source has too many files or directory levels");
                if (attributes.isRegularFile()) files.put(root.relativize(path).toString(), new FileStamp(
                        attributes.size(), attributes.lastModifiedTime(), String.valueOf(attributes.fileKey())));
            }
        }
        return new DirectoryStamp(files);
    }

    /** A stopped save may retain session.lock; the operating-system lock determines active ownership. */
    public static void requireWorldNotInUse(Path root) throws IOException {
        Path lockPath = root.resolve("session.lock");
        if (!Files.isRegularFile(lockPath, LinkOption.NOFOLLOW_LINKS)) return;
        try (var channel = java.nio.channels.FileChannel.open(lockPath, java.nio.file.StandardOpenOption.WRITE)) {
            try (var lock = channel.tryLock()) {
                if (lock == null) throw new IOException("The source save is still open in another game or server");
            } catch (java.nio.channels.OverlappingFileLockException busy) {
                throw new IOException("The source save is still open in this process", busy);
            }
        }
    }

    /** Header-declared sectors that have not arrived yet keep an ordinary folder in copying state. */
    public static boolean anvilCopyIncomplete(Path root) throws IOException {
        for (String channelName : SlimeChunkIo.CHANNELS) {
            Path channelDir = root.resolve(channelName);
            if (!Files.isDirectory(channelDir, LinkOption.NOFOLLOW_LINKS)) continue;
            try (Stream<Path> files = Files.list(channelDir)) {
                for (Path path : files.filter(file -> file.getFileName().toString().endsWith(".mca")).toList()) {
                    long length = Files.size(path);
                    if (length == 0) continue; // Native storage may leave an empty, record-free region placeholder.
                    if (length < 8192 || length % 4096 != 0) return true;
                    try (var input = new java.io.DataInputStream(Files.newInputStream(path))) {
                        for (int slot = 0; slot < 1024; slot++) {
                            int location = input.readInt();
                            if (location != 0 && ((long) (location >>> 8) + (location & 255)) * 4096 > length) return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Presence of saved terrain, as opposed to data-only or empty region directories. Worker-thread IO. */
    public static boolean hasAnvilTerrain(Path root) throws IOException {
        Path regions = root.resolve("region");
        if (!Files.isDirectory(regions, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(regions)) return false;
        try (Stream<Path> files = Files.list(regions)) {
            for (Path path : files.filter(file -> file.getFileName().toString().matches("r\\.-?\\d+\\.-?\\d+\\.mca")).toList()) {
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path)) continue;
                try (var channel = java.nio.channels.FileChannel.open(path, java.nio.file.StandardOpenOption.READ)) {
                    java.nio.ByteBuffer locations = java.nio.ByteBuffer.allocate(4096);
                    while (locations.hasRemaining() && channel.read(locations) > 0) { }
                    locations.flip();
                    while (locations.remaining() >= 4) if (locations.getInt() != 0) return true;
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // Scanning (worker thread; enumeration only, no content reads beyond names)
    // ---------------------------------------------------------------------------------------------

    /**
     * Enumerates vanilla inputs under {@code world/dimensions/<ns>/}: entries ending with
     * {@code .importing} that carry a sibling {@code .ready} marker. Inputs without the marker
     * are invisible — they are still being copied.
     */
    public static List<VanillaCandidate> scanVanillaInputs(Path dimensionsRoot, List<MalformedInput> malformed)
            throws IOException {
        return scanVanillaShape(dimensionsRoot, malformed, true);
    }

    /**
     * Enumerates configuration-less inbox inputs under {@code world/sparkdlc/map-imports/<ns>/}:
     * the exact same vanilla-shape contract as the in-place form, only the root differs. The
     * inbox never competes with the in-place shape: the id decides the formal target either way.
     */
    public static List<VanillaCandidate> scanInboxInputs(Path inboxRoot, List<MalformedInput> malformed)
            throws IOException {
        return scanVanillaShape(inboxRoot, malformed, false);
    }

    private static List<VanillaCandidate> scanVanillaShape(Path root, List<MalformedInput> malformed, boolean inPlace)
            throws IOException {
        List<VanillaCandidate> found = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            return found;
        }
        try (Stream<Path> namespaces = Files.list(root)) {
            for (Path namespaceDir : namespaces.sorted().toList()) {
                if (!Files.isDirectory(namespaceDir, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                String directoryName = namespaceDir.getFileName().toString();
                if (!inPlace && !directoryName.startsWith(".") && !directoryName.startsWith("_")
                        && !directoryName.endsWith(SlimeImportLayout.IMPORTING_DIR_SUFFIX)
                        && Files.isDirectory(namespaceDir.resolve("region"), LinkOption.NOFOLLOW_LINKS)) {
                    found.add(new VanillaCandidate(namespaceDir, null, MapBundleImports.ordinaryWorldId(directoryName)));
                    continue;
                }
                try (Stream<Path> entries = Files.list(namespaceDir)) {
                    for (Path entry : entries.sorted().toList()) {
                        String name = entry.getFileName().toString();
                        boolean staged = name.endsWith(SlimeImportLayout.IMPORTING_DIR_SUFFIX);
                        if (!staged && (inPlace || name.startsWith(".") || name.startsWith("_"))) continue;
                        Path ready = staged ? SlimeImportLayout.readyMarker(entry) : null;
                        if (staged && !Files.isRegularFile(ready)) continue;
                        if (!staged && !Files.isDirectory(entry.resolve("region"), LinkOption.NOFOLLOW_LINKS)) continue;
                        if (!Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                            malformed.add(new MalformedInput(entry, "input is not a directory or is a symbolic link"));
                            continue;
                        }
                        net.minecraft.util.Identifier id = inPlace
                                ? SlimeImportLayout.deriveDimensionId(root, entry)
                                : staged ? SlimeImportLayout.deriveInboxId(root, entry)
                                : SlimeImportLayout.deriveOrdinaryInboxId(root, entry);
                        if (id == null) {
                            malformed.add(new MalformedInput(entry, "namespace/leaf is not a valid dimension identifier"));
                            continue;
                        }
                        found.add(new VanillaCandidate(entry, ready, id));
                    }
                }
            }
        }
        return found;
    }

    /** Header lengths distinguish a still-incomplete copy from a complete file awaiting verification. */
    public static boolean templateCopyIncomplete(Path file) throws IOException {
        try (var channel = Files.newByteChannel(file, java.nio.file.StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            long size = channel.size();
            if (size < 48) return true;
            java.nio.ByteBuffer header = java.nio.ByteBuffer.allocate(48).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            while (header.hasRemaining()) if (channel.read(header) < 0) return true;
            byte[] bytes = header.array();
            if (bytes[0] != 's' || bytes[1] != 'p' || bytes[2] != 'k' || bytes[3] != 'm' || bytes[4] != 2) return false;
            long offset = header.getLong(8), length = header.getLong(16);
            return offset >= 48 && length > 0 && offset <= Long.MAX_VALUE - length - 32
                    && offset + length + 32 > size;
        }
    }

    /**
     * Enumerates ordinary archives and committed staging inputs in the template directory.
     * Root files can use short names tied to their embedded ID. The previous flat and nested
     * namespace-based names still work. Workspaces and internal hash fallbacks are skipped.
     */
    public static List<TemplateCandidate> scanTemplateInputs(Path templatesRoot, List<MalformedInput> malformed)
            throws IOException {
        return scanTemplateInputs(templatesRoot, SlimeTemplateStore.shared(templatesRoot), malformed);
    }

    public static List<TemplateCandidate> scanTemplateInputs(Path templatesRoot, SlimeTemplateStore store,
            List<MalformedInput> malformed)
            throws IOException {
        List<TemplateCandidate> found = new ArrayList<>();
        if (!Files.isDirectory(templatesRoot)) {
            return found;
        }
        try (Stream<Path> namespaces = Files.list(templatesRoot)) {
            for (Path namespaceDir : namespaces.sorted().toList()) {
                String namespaceName = namespaceDir.getFileName().toString();
                if (namespaceName.startsWith("~") || namespaceName.equals("_drafts")
                        && Files.isDirectory(namespaceDir, LinkOption.NOFOLLOW_LINKS)) continue;
                if (!Files.isDirectory(namespaceDir, LinkOption.NOFOLLOW_LINKS)) {
                    admitTemplateCandidate(templatesRoot, store, namespaceDir, found, malformed);
                    continue;
                }
                // The legacy store uses one directory per path segment. Do not follow links.
                try (Stream<Path> entries = Files.walk(namespaceDir)) {
                    for (Path entry : entries.filter(p -> p.getFileName().toString().endsWith(SlimeImportLayout.TEMPLATE_SUFFIX))
                            .sorted().toList()) {
                        admitTemplateCandidate(templatesRoot, store, entry, found, malformed);
                    }
                }
            }
        }
        return found;
    }

    private static void admitTemplateCandidate(Path templatesRoot, SlimeTemplateStore store, Path entry,
            List<TemplateCandidate> found, List<MalformedInput> malformed) {
        String name = entry.getFileName().toString();
        if (name.startsWith("~") || !name.endsWith(SlimeImportLayout.TEMPLATE_SUFFIX)) return;
        Path ready = SlimeImportLayout.templateImportingSuffix(name) == null
                ? null : SlimeImportLayout.readyMarker(entry);
        if (ready != null && !Files.isRegularFile(ready, LinkOption.NOFOLLOW_LINKS)) return;
        if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
            malformed.add(new MalformedInput(entry, "input is not a regular file or is a symbolic link"));
            return;
        }
        net.minecraft.util.Identifier id = SlimeImportLayout.deriveTemplateId(templatesRoot, entry);
        if (id == null && ready == null && entry.getParent().equals(templatesRoot) && name.indexOf('~') < 0) {
            try {
                if (templateCopyIncomplete(entry)) return;
                id = net.minecraft.util.Identifier.tryParse(store.templateIdentity(entry));
                if (id == null || !store.isShortTemplatePath(entry, id.toString())) {
                    malformed.add(new MalformedInput(entry, "Place packages with custom filenames in map-imports"));
                    return;
                }
            } catch (IOException failure) {
                malformed.add(new MalformedInput(entry, failure.getMessage()));
                return;
            }
        }
        if (id == null) {
            malformed.add(new MalformedInput(entry, "namespace/leaf is not a valid dimension identifier"));
            return;
        }
        found.add(new TemplateCandidate(entry, ready, id));
    }

    // ---------------------------------------------------------------------------------------------
    // Vanilla input validation (worker thread)
    // ---------------------------------------------------------------------------------------------

    /**
     * Refuses the whole input when any entry inside it is a symbolic link, mirroring the
     * snapshot's own hardening: redirected world data must never be imported silently.
     */
    public static void refuseSymlinks(Path inputRoot) throws IOException {
        try (Stream<Path> walk = Files.walk(inputRoot)) {
            for (Path file : walk.toList()) {
                if (Files.isSymbolicLink(file)) {
                    throw new IOException("refusing to import: " + file + " is a symbolic link");
                }
            }
        }
    }

    /**
     * Header-level structural check of every region file in every channel. Uses the snapshot's
     * own location-header reader: zero-length placeholder files are fine, truncated headers and
     * unparsable names fail the import before anything is registered.
     */
    public static void checkRegionHeaders(Path worldDir) throws IOException {
        for (String channel : SlimeChunkIo.CHANNELS) {
            Path channelDir = worldDir.resolve(channel);
            if (!Files.isDirectory(channelDir, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            List<Path> regionFiles;
            try (Stream<Path> stream = Files.list(channelDir)) {
                regionFiles = stream
                        .filter(path -> path.getFileName().toString().endsWith(".mca"))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .toList();
            }
            for (Path regionFile : regionFiles) {
                if (SlimeMapSnapshot.parseRegionFileName(regionFile.getFileName().toString()) == null) {
                    throw new IOException("region file " + regionFile
                            + " does not follow the r.<x>.<z>.mca naming scheme");
                }
                SlimeMapSnapshot.readExpectedSlots(regionFile);
            }
        }
    }

    /**
     * Reads an optional per-dimension {@code level.dat} carried by the input (plain vanilla
     * dimension directories never have one; full save copies do). Only the raw compound is read
     * here — registry-dependent decoding happens on the server thread.
     *
     * @return the {@code Data} compound, or null when no level.dat exists
     */
    public static @Nullable NbtCompound readLevelData(Path worldDir) throws IOException {
        Path levelDat = worldDir.resolve("level.dat");
        if (!Files.exists(levelDat)) {
            return null;
        }
        if (!Files.isRegularFile(levelDat, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("level.dat is not a regular file: " + levelDat);
        }
        NbtCompound root;
        try {
            root = NbtIo.readCompressed(levelDat, NbtSizeTracker.ofUnlimitedBytes());
        } catch (NoSuchFileException missing) {
            return null;
        }
        if (root == null) {
            throw new IOException("level.dat is unreadable: " + levelDat);
        }
        if (!root.contains("Data", NbtElement.COMPOUND_TYPE)) {
            throw new IOException("level.dat has no Data compound: " + levelDat);
        }
        return root.getCompound("Data");
    }

    /**
     * The save-format id a carried level.dat was written with: {@code Data.Version.Id}, or -1
     * when the version tag is absent or malformed. Vanilla always writes this tag, so a missing
     * one means a hand-assembled or corrupted file — never a reason to guess.
     * 随附 level.dat 写入时所用的存档格式 id：{@code Data.Version.Id}；缺失或畸形返回 -1。
     * 原版总会写入此标记，缺失意味着手工拼装或损坏的文件——绝不是猜测的理由。
     */
    public static int extractDataVersion(NbtCompound levelData) {
        if (!levelData.contains("Version", NbtElement.COMPOUND_TYPE)) {
            return -1;
        }
        NbtCompound version = levelData.getCompound("Version");
        return version.contains("Id", NbtElement.INT_TYPE) ? version.getInt("Id") : -1;
    }

    // ---------------------------------------------------------------------------------------------
    // Player filtering for restored template entity chunks
    // ---------------------------------------------------------------------------------------------

    /**
     * Removes player entities from one entities-channel chunk record, recursively through
     * passenger trees: a player entry disappears together with everything riding it. Capture
     * never writes players in the first place; this filter guards the restore path against
     * hand-assembled or legacy archives.
     */
    public static NbtCompound stripPlayers(NbtCompound chunkRecord) {
        NbtCompound result = chunkRecord.copy();
        if (!result.contains(SlimeEntityCapture.ENTITIES_KEY, NbtElement.LIST_TYPE)) {
            return result;
        }
        NbtList filtered = new NbtList();
        for (NbtElement element : result.getList(SlimeEntityCapture.ENTITIES_KEY, NbtElement.COMPOUND_TYPE)) {
            if (element instanceof NbtCompound entity && !isPlayerTree(entity)) {
                filtered.add(stripPlayerPassengers(entity));
            }
        }
        if (filtered.isEmpty()) {
            result.remove(SlimeEntityCapture.ENTITIES_KEY);
        } else {
            result.put(SlimeEntityCapture.ENTITIES_KEY, filtered);
        }
        return result;
    }

    private static boolean isPlayerTree(NbtCompound entity) {
        return "minecraft:player".equals(entity.getString(SlimeEntityCapture.ID_KEY));
    }

    private static NbtCompound stripPlayerPassengers(NbtCompound entity) {
        NbtCompound copy = entity.copy();
        if (!copy.contains(SlimeEntityCapture.PASSENGERS_KEY, NbtElement.LIST_TYPE)) {
            return copy;
        }
        NbtList passengers = new NbtList();
        for (NbtElement element : copy.getList(SlimeEntityCapture.PASSENGERS_KEY, NbtElement.COMPOUND_TYPE)) {
            if (element instanceof NbtCompound passenger && !isPlayerTree(passenger)) {
                passengers.add(stripPlayerPassengers(passenger));
            }
        }
        if (passengers.isEmpty()) {
            copy.remove(SlimeEntityCapture.PASSENGERS_KEY);
        } else {
            copy.put(SlimeEntityCapture.PASSENGERS_KEY, passengers);
        }
        return copy;
    }
}
