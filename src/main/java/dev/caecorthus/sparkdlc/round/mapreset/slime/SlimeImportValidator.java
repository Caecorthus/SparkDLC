package dev.caecorthus.sparkdlc.round.mapreset.slime;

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

    /** One ready-committed vanilla input directory and its derived dimension id. */
    public record VanillaCandidate(Path importing, Path ready, net.minecraft.util.Identifier dimension) {
    }

    /** One ready-committed template input file and its derived map id. */
    public record TemplateCandidate(Path importing, Path ready, net.minecraft.util.Identifier mapId) {
    }

    /** Inputs whose shape is wrong for a ready-committed import (bad segments, non-directory). */
    public record MalformedInput(Path path, String reason) {
    }

    private SlimeImportValidator() {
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
                try (Stream<Path> entries = Files.list(namespaceDir)) {
                    for (Path entry : entries.sorted().toList()) {
                        String name = entry.getFileName().toString();
                        if (!name.endsWith(SlimeImportLayout.IMPORTING_DIR_SUFFIX)) {
                            continue;
                        }
                        Path ready = SlimeImportLayout.readyMarker(entry);
                        if (!Files.isRegularFile(ready)) {
                            continue;
                        }
                        if (!Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                            malformed.add(new MalformedInput(entry, "input is not a directory or is a symbolic link"));
                            continue;
                        }
                        net.minecraft.util.Identifier id = inPlace
                                ? SlimeImportLayout.deriveDimensionId(root, entry)
                                : SlimeImportLayout.deriveInboxId(root, entry);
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

    /** Enumerates template inputs under {@code world/sparkdlc/slime-templates/<ns>/}. */
    public static List<TemplateCandidate> scanTemplateInputs(Path templatesRoot, List<MalformedInput> malformed)
            throws IOException {
        List<TemplateCandidate> found = new ArrayList<>();
        if (!Files.isDirectory(templatesRoot)) {
            return found;
        }
        try (Stream<Path> namespaces = Files.list(templatesRoot)) {
            for (Path namespaceDir : namespaces.sorted().toList()) {
                if (!Files.isDirectory(namespaceDir, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                try (Stream<Path> entries = Files.list(namespaceDir)) {
                    for (Path entry : entries.sorted().toList()) {
                        String name = entry.getFileName().toString();
                        if (SlimeImportLayout.templateImportingSuffix(name) == null) {
                            continue;
                        }
                        Path ready = SlimeImportLayout.readyMarker(entry);
                        if (!Files.isRegularFile(ready)) {
                            continue;
                        }
                        if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
                            malformed.add(new MalformedInput(entry, "input is not a regular file or is a symbolic link"));
                            continue;
                        }
                        net.minecraft.util.Identifier id = SlimeImportLayout.deriveTemplateId(templatesRoot, entry);
                        if (id == null) {
                            malformed.add(new MalformedInput(entry, "namespace/leaf is not a valid dimension identifier"));
                            continue;
                        }
                        found.add(new TemplateCandidate(entry, ready, id));
                    }
                }
            }
        }
        return found;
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
