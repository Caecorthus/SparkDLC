package dev.caecorthus.sparkdlc.round.mapreset.slime;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Set;

/** Owns only private runtime directories carrying this module's marker; source maps and unknown folders are untouched. */
public final class SlimeRuntimeDirectories {
    static final String OWNER = ".sparkdlc-slime-owned";
    private SlimeRuntimeDirectories() { }

    public static void prepare(Path root, Path directory, String mapId) throws IOException {
        checkRoot(root, directory);
        if (Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            if (!owned(directory, mapId)) throw new IOException("Refusing to reuse an unowned runtime directory");
            delete(root, directory, mapId);
        }
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(OWNER), mapId, StandardCharsets.UTF_8);
    }

    public static void delete(Path root, Path directory, String mapId) throws IOException {
        checkRoot(root, directory);
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) return;
        if (!owned(directory, mapId)) throw new IOException("Runtime ownership marker mismatch; preserving directory");
        try (var paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
        pruneEmptyParents(root, directory.getParent());
    }

    /** Restart cleanup of known old/current instance layouts, without following links or touching live instances. */
    public static int sweep(Path root, Set<Path> active) throws IOException {
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return 0;
        if (Files.isSymbolicLink(root)) throw new IOException("Runtime root is a symbolic link");
        java.util.List<Path> markers;
        try (var paths = Files.walk(root)) {
            markers = paths.filter(path -> path.getFileName().toString().equals(OWNER)
                    && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)).toList();
        }
        int deleted = 0;
        for (Path marker : markers) {
            Path directory = marker.getParent().toAbsolutePath().normalize();
            if (active.contains(directory)) continue;
            String mapId = Files.readString(marker, StandardCharsets.UTF_8);
            if (!mapId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) continue;
            delete(root, directory, mapId);
            deleted++;
        }
        return deleted;
    }

    private static boolean owned(Path directory, String mapId) throws IOException {
        Path marker = directory.resolve(OWNER);
        return !Files.isSymbolicLink(directory) && Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)
                && mapId.equals(Files.readString(marker, StandardCharsets.UTF_8));
    }

    private static void checkRoot(Path root, Path directory) throws IOException {
        root = root.toAbsolutePath().normalize();
        directory = directory.toAbsolutePath().normalize();
        if (root.equals(directory) || !directory.startsWith(root)) throw new IOException("Runtime path escaped its private root");
        for (Path cursor = directory; cursor != null && cursor.startsWith(root); cursor = cursor.getParent()) {
            if (Files.isSymbolicLink(cursor)) throw new IOException("Runtime path contains a symbolic link");
        }
    }

    private static void pruneEmptyParents(Path root, Path directory) throws IOException {
        root = root.toAbsolutePath().normalize();
        while (directory != null && directory.toAbsolutePath().normalize().startsWith(root)) {
            try { Files.deleteIfExists(directory); }
            catch (DirectoryNotEmptyException occupied) { return; }
            if (directory.toAbsolutePath().normalize().equals(root)) return;
            directory = directory.getParent();
        }
    }
}
