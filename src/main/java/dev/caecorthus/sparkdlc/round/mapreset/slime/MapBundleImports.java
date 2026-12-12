package dev.caecorthus.sparkdlc.round.mapreset.slime;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtInt;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.RegionBasedStorage;
import net.minecraft.world.storage.StorageKey;
import org.jetbrains.annotations.Nullable;

/**
 * Independent backend for map zips in two layouts: multi-map bundle archives (the {@code
 * world2-sparkdlc.zip} shape) and ordinary Anvil world zips ({@code region/entities/poi/data/
 * level.dat} at the zip root or inside a single wrapper folder). {@link #probe(Path)} catalogs
 * the archive from central-directory metadata plus the small config entries only, and
 * {@link #convert} streams exactly one selected map into a self-contained spkm v2 template
 * through the store's streaming writer. For an ordinary world the suggested id comes from
 * {@link #ordinaryWorldId(String)}, {@code level.dat} supplies the display name, dimension
 * options and seed, {@code datapacks/<pack>/data/wathe/areas/*.json} becomes the map
 * configuration verbatim, {@code immersive_furniture/hash/} is the shared furniture library,
 * and {@code playerdata/stats/advancements} never enter the archive.
 *
 * <p>Safety contract, all enforced before or during streaming, never after the fact:
 *
 * <ul>
 *   <li>entry names must be plain forward-slash relative paths: no absolute paths, drive letters,
 *   backslashes, dot segments, empty segments or control characters, and no duplicates;
 *   <li>extraction is bounded by {@link #PER_MAP_UNCOMPRESSED_BUDGET} per map and
 *   {@link #PER_ENTRY_UNCOMPRESSED_BUDGET} per file, checked against both the central directory
 *   and the actually streamed byte count — a bomb is refused before it lands, never written
 *   beyond the cap;</li>
 *   <li>zip entries are only ever materialized as ordinary files inside the converter's own
 *   spool (never symlinks, never device nodes), one region file at a time; the spool is deleted
 *   in {@code finally} and nothing outside it is ever touched — least of all the source zip;</li>
 *   <li>{@code _tools} scripts, {@code INSTALL.md} and other bundle documentation never enter the
 *   template and are never executed;</li>
 *   <li>publishing is create-new through {@link SlimeTemplateStore#beginNewCapture(String)}:
 *   an existing template of the same id is a hard refusal, never an overwrite.</li>
 * </ul>
 *
 * <p>Shared map art and furniture designs are carried as constrained entries whose destinations
 * are recorded in the {@code SharedAssets} metadata rows. Map art rides the ordinary per-instance
 * {@code data/} asset chain (the redirect bridge serves it inside round copies); furniture designs
 * stay out of {@code AssetPaths} because they belong to the server-wide furniture library, and
 * their lazy materialization is the runtime bridge's own contract. A furniture hash the bundle
 * does not ship a library file for may still be restored: every placed {@code
 * immersive_furniture:furniture} block entity carries its complete design in {@code
 * components['immersive_furniture:furniture']}, so a single consistent embedded design is
 * serialized as the same unnamed-root compressed NBT and marked {@code recovered} in its
 * provenance row. Embedded designs never outrank shipped files, disagreeing embeds stay missing.
 */
public final class MapBundleImports {

    private MapBundleImports() {
    }

    /** One convertible map inside a bundle, cataloged by {@link #probe(Path)}. */
    public record Entry(
            Identifier sourceId,
            String folder,
            @Nullable String displayName,
            @Nullable String description,
            int minPlayers,
            int maxPlayers,
            boolean votingEntryPresent,
            long compressedBytes,
            long uncompressedBytes,
            int regionFiles,
            int chunkHint,
            @Nullable String dimensionTypeId,
            boolean dimensionTypeInlined,
            int furnitureCount,
            List<String> mapArtIds,
            List<String> dependencies,
            List<String> notes) {

        public Entry {
            mapArtIds = List.copyOf(mapArtIds);
            dependencies = List.copyOf(dependencies);
            notes = List.copyOf(notes);
        }
    }

    // =============================================================================================
    // Budgets and limits
    // =============================================================================================

    /**
     * Total declared uncompressed bytes one map folder may occupy in the bundle. The largest
     * observed production-scale map is about half a gigabyte; the budget sits far above it and
     * far below anything that could fill a server disk in one import.
     */
    public static final long PER_MAP_UNCOMPRESSED_BUDGET = 2048L * 1024 * 1024;

    /** One extracted file may never exceed this size. */
    public static final long PER_ENTRY_UNCOMPRESSED_BUDGET = 512L * 1024 * 1024;

    /** All {@code data/} files of one dimension combined may not exceed this size in memory. */
    static final long DATA_ASSETS_BUDGET = 512L * 1024 * 1024;

    /** One nested datapack zip may not expand beyond this size. */
    static final long NESTED_ZIP_BUDGET = 64L * 1024 * 1024;

    /** Nested zips are read as configuration only; their entry count is bounded. */
    static final int NESTED_ZIP_ENTRY_LIMIT = 4096;

    private static final Pattern REGION_ENTRY = Pattern.compile("r\\.-?\\d+\\.-?\\d+\\.mca");
    private static final Pattern EXTERNAL_ENTRY = Pattern.compile("c\\.-?\\d+\\.-?\\d+\\.mcc");
    private static final Pattern BUNDLE_MAP_PATH =
            Pattern.compile("^(?:([^/]+)/)?([^/]+)/dimensions/([^/]+)/([^/]+)/");
    private static final Pattern DATAPACK_PATH =
            Pattern.compile("^(?:([^/]+)/)?([^/]+)/wathe_map_([^/]+)\\.zip$");
    private static final String LEVEL_NAME = "sparkdlc-bundle-import";
    private static final long SHARED_ASSET_CAP = 16L * 1024 * 1024;
    private static final long SHARED_ASSETS_TOTAL_CAP = 64L * 1024 * 1024;

    /** An ordinary world's {@code level.dat} is configuration-sized: it never decompresses larger. */
    private static final long LEVEL_DAT_CAP = 16L * 1024 * 1024;
    /** The authored {@code datapacks/<pack>/data/wathe/areas/<name>.json} document of a world. */
    private static final Pattern WORLD_AREAS =
            Pattern.compile("datapacks/[^/]+/data/wathe/areas/[^/]+\\.json");
    /** World roots whose contents are players, statistics and progress: never imported. */
    private static final List<String> WORLD_PLAYER_ROOTS =
            List.of("advancements/", "playerdata/", "stats/");
    /** World roots the converter reads; anything outside them stays out of the archive. */
    private static final List<String> WORLD_IMPORT_ROOTS = List.of(
            "region/", "entities/", "poi/", "data/", "datapacks/", "immersive_furniture/", "level.dat");
    /** A bracketed alias inside a title: {@code 幽灵船(Berry)} carries "Berry". */
    private static final Pattern BRACKETED_ALIAS =
            Pattern.compile("[(\\uFF08]([^()\\uFF08\\uFF09]{1,64})[)\\uFF09]");
    private static final int ID_FINGERPRINT_HEX = 12;

    // =============================================================================================
    // Test seam: reflective region storage (mirrors SlimeMapSnapshot/SlimeSourceWorldIO practice)
    // =============================================================================================

    interface RegionStorageOpener {
        RegionBasedStorage open(StorageKey key, Path directory) throws IOException;
    }

    private static volatile RegionStorageOpener regionStorageOpener;

    static void regionStorageOpenerForTests(RegionStorageOpener opener) {
        regionStorageOpener = opener;
    }

    private static RegionBasedStorage openRegionStorage(StorageKey key, Path directory) throws IOException {
        RegionStorageOpener opener = regionStorageOpener;
        if (opener != null) {
            return opener.open(key, directory);
        }
        return dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker
                .sparkdlc$open(key, directory, false);
    }

    // =============================================================================================
    // probe: central-directory catalog
    // =============================================================================================

    /**
     * Catalogs every convertible map of one archive zip. Reads only central-directory metadata
     * and the small configuration entries (stage2 voting JSON, the nested datapack's dimension
     * JSON, report/furniture lists for a bundle; level.dat, the areas datapack and the furniture
     * library for an ordinary world); terrain is never decompressed here. A zip that violates
     * the path rules is refused as a whole; structural defects of one map are reported on its
     * entry.
     */
    public static List<Entry> probe(Path zip) throws IOException {
        List<Entry> result = new ArrayList<>();
        try (BundleArchive bundle = BundleArchive.open(zip)) {
            for (String folder : bundle.mapFolders()) {
                result.add(bundle.layout() == BundleArchive.Layout.WORLD
                        ? probeWorld(bundle) : probeOne(bundle, folder));
            }
        }
        return result;
    }

    // =============================================================================================
    // Ordinary Anvil world zips
    // =============================================================================================

    /**
     * The suggested map id of an ordinary Anvil input, derived generically from its title
     * (zip file stem, level name or inbox directory name): a bracketed ASCII alias wins
     * ({@code 幽灵船(Berry)} → {@code berry}); a plain ASCII title normalizes to lowercase
     * identifier characters as-is; a title carrying no usable ASCII is reduced to {@code
     * map_<fingerprint>} — the stable, collision-resistant digest of the exact title. The same
     * derivation serves {@link SlimeImportValidator}'s ordinary inbox folders and world zips.
     */
    static Identifier ordinaryWorldId(@Nullable String title) {
        String slug = worldSlug(title);
        if (slug == null) {
            slug = "map_" + sha256((title == null ? "" : title)
                    .getBytes(StandardCharsets.UTF_8)).substring(0, ID_FINGERPRINT_HEX);
        }
        return Identifier.of("wathe", slug);
    }

    /**
     * The identifier path a title suggests on its own, or null when no usable slug exists: the
     * first bracketed alias, then the whole title sanitized to the identifier alphabet.
     */
    private static @Nullable String worldSlug(@Nullable String title) {
        if (title == null) {
            return null;
        }
        Matcher alias = BRACKETED_ALIAS.matcher(title);
        while (alias.find()) {
            String slug = sanitizeSlug(alias.group(1));
            if (slug != null) {
                return slug;
            }
        }
        return sanitizeSlug(title);
    }

    /** Lowercased identifier path; every non-alphanumeric run collapses to one underscore. */
    private static @Nullable String sanitizeSlug(String text) {
        StringBuilder out = new StringBuilder();
        boolean pending = false;
        for (int i = 0; i < text.length(); i++) {
            char c = Character.toLowerCase(text.charAt(i));
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '.' || c == '-') {
                if (pending && out.length() > 0) {
                    out.append('_');
                }
                pending = false;
                out.append(c);
            } else {
                pending = true;
            }
        }
        String slug = out.toString();
        while (slug.startsWith("_") || slug.startsWith(".")) {
            slug = slug.substring(1);
        }
        return slug.isEmpty() ? null : slug;
    }

    /** Parsed facts of one world's {@code level.dat}: name, save version, seed, dimension options. */
    private static final class WorldLevelData {
        @Nullable String displayName;
        int dataVersion = -1;
        long seed;
        DimensionSpec dimension;
    }

    /**
     * Reads {@code level.dat} of an ordinary world zip. A missing file yields null so the caller
     * can refuse with its own message; a malformed one is the error its context deserves.
     */
    private static @Nullable WorldLevelData readWorldLevelData(@Nullable byte[] bytes, String context)
            throws IOException {
        if (bytes == null) {
            return null;
        }
        WorldLevelData level = new WorldLevelData();
        NbtCompound root = readCompressedNbt(bytes, context);
        NbtCompound data = root.contains("Data", NbtElement.COMPOUND_TYPE)
                ? root.getCompound("Data") : root;
        level.displayName = data.contains("LevelName", NbtElement.STRING_TYPE)
                ? data.getString("LevelName") : null;
        if (data.contains("Version", NbtElement.COMPOUND_TYPE)) {
            level.dataVersion = data.getCompound("Version").getInt("Id");
        }
        if (level.dataVersion <= 0 && data.contains("DataVersion", NbtElement.INT_TYPE)) {
            level.dataVersion = data.getInt("DataVersion");
        }
        NbtCompound settings = data.getCompound("WorldGenSettings");
        if (settings.contains("seed", NbtElement.LONG_TYPE)) {
            level.seed = settings.getLong("seed");
        }
        DimensionSpec spec = new DimensionSpec();
        NbtCompound dimensions = settings.getCompound("dimensions");
        if (dimensions.contains("minecraft:overworld", NbtElement.COMPOUND_TYPE)) {
            NbtCompound overworld = dimensions.getCompound("minecraft:overworld");
            spec.dimensionJson = overworld.toString();
            NbtElement type = overworld.get("type");
            if (type instanceof NbtString id) {
                spec.typeId = id.asString();
            } else if (type instanceof NbtCompound inline) {
                spec.inlineType = inline;
            }
            NbtElement generator = overworld.get("generator");
            if (generator instanceof NbtCompound options) {
                spec.generator = options;
                NbtElement generatorType = options.get("type");
                if (generatorType instanceof NbtString id) {
                    spec.generatorTypeId = id.asString();
                }
            }
        }
        level.dimension = spec;
        return level;
    }

    /**
     * Chooses exactly one authored areas document among every {@code datapacks/<pack>/data/wathe/
     * areas/*.json} the world ships: {@code default.json} wins (the authored convention of the
     * real world zips), otherwise the lexicographically first candidate. Returns null when the
     * world carries none — the map then has no enhancement configuration rather than an invented
     * one.
     */
    private static @Nullable String[] worldAreasEntry(BundleArchive archive, String prefix) {
        List<String> candidates = new ArrayList<>();
        for (ZipEntry entry : archive.entriesUnder(prefix + "datapacks/")) {
            if (entry.isDirectory()) {
                continue;
            }
            String relative = entry.getName().substring(prefix.length());
            if (WORLD_AREAS.matcher(relative).matches()) {
                candidates.add(relative);
            }
        }
        candidates.sort(String::compareTo);
        for (String candidate : candidates) {
            if (candidate.endsWith("/default.json")) {
                return new String[]{candidate, Integer.toString(candidates.size())};
            }
        }
        return candidates.isEmpty() ? null : new String[]{candidates.get(0), Integer.toString(candidates.size())};
    }

    private static boolean worldPlayerPath(String relative) {
        for (String root : WORLD_PLAYER_ROOTS) {
            if (relative.startsWith(root)) {
                return true;
            }
        }
        return false;
    }

    /** Every file under the imported world roots, in stable order; budget-checked like a bundle map. */
    private static void requireWorldBudget(String id, BundleArchive archive, String prefix)
            throws IOException {
        long total = 0;
        long max = 0;
        for (String root : WORLD_IMPORT_ROOTS) {
            for (ZipEntry entry : archive.entriesUnder(prefix + root)) {
                if (entry.isDirectory()) {
                    continue;
                }
                total += Math.max(0, entry.getSize());
                max = Math.max(max, entry.getSize());
            }
        }
        requireBudget(id, total, max);
    }

    /**
     * Catalogs the single map of an ordinary Anvil world zip: {@code level.dat} supplies the
     * display name and dimension options, {@code immersive_furniture/hash/} the furniture count,
     * {@code data/map_<id>.dat} the map art hints, and {@code datapacks/<pack>/data/wathe/areas/
     * *.json} the room/fog configuration. Player roots are visible in the probe summary only as
     * an explicit exclusion note.
     */
    private static Entry probeWorld(BundleArchive bundle) throws IOException {
        String folder = bundle.mapFolders().get(0);
        Identifier sourceId = Identifier.of("wathe", folder);
        String prefix = bundle.mapPrefix(folder);
        List<String> notes = new ArrayList<>();
        List<String> dependencies = new ArrayList<>();
        long compressed = 0;
        long uncompressed = 0;
        int regionFiles = 0;
        int playerFiles = 0;
        int furnitureCount = 0;
        List<String> mapArtIds = new ArrayList<>();
        for (ZipEntry entry : bundle.entriesUnder(prefix)) {
            if (entry.isDirectory()) {
                continue;
            }
            String relative = entry.getName().substring(prefix.length());
            if (worldPlayerPath(relative)) {
                playerFiles++;
                continue;
            }
            compressed += Math.max(0, entry.getCompressedSize());
            uncompressed += Math.max(0, entry.getSize());
            if (relative.startsWith("region/") && relative.endsWith(".mca")) {
                regionFiles++;
            } else if (relative.startsWith("immersive_furniture/hash/") && relative.endsWith(".nbt")) {
                furnitureCount++;
            } else if (relative.startsWith("data/map_") && relative.endsWith(".dat")) {
                mapArtIds.add(relative.substring("data/map_".length(), relative.length() - 4));
            }
        }
        if (playerFiles > 0) {
            notes.add(playerFiles + " player/statistics/advancement file(s) are never part of the"
                    + " archive; they were excluded from the import");
        }
        byte[] levelBytes = bundle.readSmall(prefix + "level.dat", LEVEL_DAT_CAP);
        String displayName = null;
        String dimensionTypeId = null;
        boolean dimensionTypeInlined = false;
        if (levelBytes == null) {
            notes.add("the world carries no readable level.dat; the overworld reference is used");
        } else {
            try {
                WorldLevelData level = readWorldLevelData(levelBytes, "level.dat");
                displayName = level.displayName;
                if (level.dimension != null) {
                    dimensionTypeId = level.dimension.typeId;
                    dimensionTypeInlined = level.dimension.inlineType != null;
                }
                if (dimensionTypeId == null && !dimensionTypeInlined) {
                    notes.add("level.dat carries no overworld dimension options");
                }
            } catch (IOException malformed) {
                notes.add("level.dat does not read: " + malformed.getMessage());
            }
        }
        String[] areas = worldAreasEntry(bundle, prefix);
        if (areas == null) {
            notes.add("the world carries no datapacks/<pack>/data/wathe/areas/*.json;"
                    + " the map has no enhancement configuration");
        } else if (!areas[1].equals("1")) {
            notes.add("the world carries " + areas[1] + " areas documents; " + areas[0]
                    + " is the map configuration");
        }
        return new Entry(sourceId, folder, displayName, null, 0, 0, false,
                compressed, uncompressed, regionFiles, 0, dimensionTypeId, dimensionTypeInlined,
                furnitureCount, mapArtIds, dependencies, notes);
    }


    private static Entry probeOne(BundleArchive bundle, String folder) throws IOException {
        Identifier sourceId;
        try {
            sourceId = Identifier.of("wathe", folder);
        } catch (RuntimeException invalid) {
            throw new IOException("the bundle folder " + folder + " is not a usable map id", invalid);
        }
        List<String> dependencies = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        long compressed = 0;
        long uncompressed = 0;
        int regionFiles = 0;
        String prefix = bundle.mapPrefix(folder);
        for (ZipEntry entry : bundle.entriesUnder(prefix)) {
            compressed += Math.max(0, entry.getCompressedSize());
            uncompressed += Math.max(0, entry.getSize());
            String relative = entry.getName().substring(prefix.length());
            if (relative.startsWith("dimensions/") && relative.endsWith(".mca")
                    && relative.contains("/region/")) {
                regionFiles++;
            }
        }
        if (!bundle.hasEntriesUnder(prefix + "dimensions/wathe/" + folder + "/")) {
            dependencies.add("the bundle carries no dimensions/wathe/" + folder + "/ directory for map " + folder);
        }

        // Voting entry (stage2).
        String displayName = null;
        String description = null;
        int minPlayers = 0;
        int maxPlayers = 0;
        boolean votingPresent = false;
        byte[] votingBytes = bundle.readSmall(prefix + "stage2/data/wathe/maps/" + folder + ".json", 1 << 20);
        if (votingBytes != null) {
            try {
                JsonObject voting = JsonParser.parseString(new String(votingBytes, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                votingPresent = true;
                if (voting.has("display_name") && voting.get("display_name").isJsonPrimitive()) {
                    displayName = voting.get("display_name").getAsString();
                }
                if (voting.has("description") && voting.get("description").isJsonPrimitive()) {
                    description = voting.get("description").getAsString();
                }
                if (voting.has("min_players") && voting.get("min_players").isJsonPrimitive()) {
                    minPlayers = voting.get("min_players").getAsInt();
                }
                if (voting.has("max_players") && voting.get("max_players").isJsonPrimitive()) {
                    maxPlayers = voting.get("max_players").getAsInt();
                }
                if (!voting.has("dimension")) {
                    notes.add("the voting entry carries no dimension field");
                }
            } catch (RuntimeException malformed) {
                notes.add("the stage2 voting JSON does not parse: " + malformed.getMessage());
            }
        }

        // Dimension datapack.
        String dimensionTypeId = null;
        boolean dimensionTypeInlined = false;
        byte[] datapack = bundle.readSmall(prefix + "wathe_map_" + folder + ".zip", NESTED_ZIP_BUDGET);
        if (datapack == null) {
            notes.add("no wathe_map_" + folder + ".zip datapack: conversion falls back to the overworld reference");
        } else {
            try {
                DimensionSpec spec = readDimensionSpec(datapack, folder);
                dimensionTypeId = spec.typeId;
                dimensionTypeInlined = spec.inlineType != null;
                if (dimensionTypeId == null) {
                    notes.add("the datapack carries no data/wathe/dimension/" + folder + ".json");
                }
            } catch (IOException malformed) {
                notes.add("the nested datapack does not read: " + malformed.getMessage());
            }
        }

        // Authoring report.
        int chunkHint = 0;
        int furnitureCount = 0;
        List<String> mapArtIds = new ArrayList<>();
        byte[] reportBytes = bundle.readSmall(prefix + "report.json", 1 << 20);
        if (reportBytes != null) {
            try {
                JsonObject report = JsonParser.parseString(new String(reportBytes, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                if (report.has("furniture")) {
                    furnitureCount = report.get("furniture").getAsInt();
                }
                if (report.has("map_ids") && report.get("map_ids").isJsonArray()) {
                    for (JsonElement id : report.getAsJsonArray("map_ids")) {
                        mapArtIds.add(String.valueOf(id.getAsInt()));
                    }
                }
                if (report.has("files") && report.get("files").isJsonObject()) {
                    JsonObject files = report.getAsJsonObject("files");
                    if (files.has("region")) {
                        chunkHint = files.get("region").getAsInt();
                    }
                }
                if (report.has("note") && report.get("note").isJsonPrimitive()
                        && !report.get("note").getAsString().isBlank()) {
                    notes.add(report.get("note").getAsString());
                }
            } catch (RuntimeException malformed) {
                notes.add("report.json does not parse: " + malformed.getMessage());
            }
        }
        byte[] hashes = bundle.readSmall(prefix + "furniture-hashes.txt", 1 << 20);
        if (hashes != null && furnitureCount == 0) {
            for (String line : new String(hashes, StandardCharsets.UTF_8).split("\\R")) {
                if (!line.isBlank()) {
                    furnitureCount++;
                }
            }
        }
        return new Entry(sourceId, folder, displayName, description, minPlayers, maxPlayers,
                votingPresent, compressed, uncompressed, regionFiles, chunkHint,
                dimensionTypeId, dimensionTypeInlined, furnitureCount, mapArtIds, dependencies, notes);
    }

    // =============================================================================================
    // convert: one map, one self-contained template
    // =============================================================================================

    /**
     * Converts exactly one map of the archive — one bundle folder, or the single world an
     * ordinary Anvil zip carries — into a new self-contained template. Runs on a background
     * thread: the conversion is pure IO over the source zip, the caller-owned scratch root and
     * the store. Cancellation is checked between every file and every chunk record; a cancelled
     * or failed conversion publishes nothing and deletes only its own spool.
     *
     * @return the conversion report as a plain NBT document — see the class comment of the
     *         inbox pipeline: counts, referenced/carried/missing assets, dependencies, warnings
     * @throws FileAlreadyExistsException when a live template already exists for {@code outputId}
     * @throws IOException                  when the input violates the safety contract, the map
     *                                      data is inconsistent, or conversion is cancelled
     */
    public static NbtCompound convert(Path zip, Identifier sourceId, Identifier outputId,
            SlimeTemplateStore target, DynamicRegistryManager registries, Path scratchRoot,
            BooleanSupplier cancelled) throws IOException {
        String folder = sourceId.getPath();
        if (!sourceId.getNamespace().equals("wathe")) {
            // The bundle layout is namespaced under wathe by construction; foreign namespaces are
            // a caller mistake, never a different bundle layout to guess at.
            throw new IOException("bundle map ids live in the wathe namespace, not " + sourceId);
        }
        validateIdentifierPath(folder, "source id");
        validateIdentifierPath(outputId.getPath(), "output id");
        validateIdentifierPath(outputId.getNamespace(), "output namespace");

        List<String> warnings = new ArrayList<>();
        List<String> dependencies = new ArrayList<>();
        NbtCompound report = new NbtCompound();
        report.putString("MapId", outputId.toString());
        report.putString("SourceId", sourceId.toString());

        try (BundleArchive bundle = BundleArchive.open(zip)) {
            boolean world = bundle.layout() == BundleArchive.Layout.WORLD;
            if (!bundle.mapFolders().contains(folder)) {
                throw new IOException(world
                        ? "the world archive carries no map " + sourceId + bundleRootNote(bundle)
                        : "the bundle carries no map folder " + folder + bundleRootNote(bundle));
            }
            String prefix = bundle.mapPrefix(folder);
            String dimPrefix = world ? prefix : prefix + "dimensions/wathe/" + folder + "/";
            if (world) {
                requireWorldBudget(folder, bundle, prefix);
            } else {
                requireBudget(folder, bundle.uncompressedTotal(prefix), bundle.maxEntrySize(prefix));
            }
            checkCancelled(cancelled);

            // ---- Configuration entries (small, memory-resident). ----
            byte[] levelBytes = null;
            byte[] areasBytes = null;
            byte[] votingBytes = null;
            byte[] datapackBytes = null;
            byte[] hashesBytes = null;
            byte[] reportBytes = null;
            if (world) {
                levelBytes = bundle.readSmall(prefix + "level.dat", LEVEL_DAT_CAP);
                String[] areas = worldAreasEntry(bundle, prefix);
                if (areas != null) {
                    areasBytes = bundle.readSmall(prefix + areas[0], 1 << 20);
                    if (!areas[1].equals("1")) {
                        warnings.add("the world carries " + areas[1] + " areas documents; "
                                + areas[0] + " is the map configuration");
                    }
                }
            } else {
                votingBytes = bundle.readSmall(prefix + "stage2/data/wathe/maps/" + folder + ".json", 1 << 20);
                datapackBytes = bundle.readSmall(prefix + "wathe_map_" + folder + ".zip", NESTED_ZIP_BUDGET);
                hashesBytes = bundle.readSmall(prefix + "furniture-hashes.txt", 1 << 20);
                reportBytes = bundle.readSmall(prefix + "report.json", 1 << 20);
            }

            // ---- Dimension options: level.dat for a world, the nested datapack for a bundle;
            // inline shipped types and exact references otherwise. ----
            DimensionSpec dimension = null;
            WorldLevelData worldLevel = null;
            if (world) {
                if (levelBytes == null) {
                    warnings.add("the world carries no readable level.dat;"
                            + " the overworld reference is used");
                } else {
                    try {
                        worldLevel = readWorldLevelData(levelBytes, "level.dat");
                        dimension = worldLevel.dimension;
                    } catch (IOException malformed) {
                        warnings.add("level.dat does not read (" + malformed.getMessage()
                                + "); the overworld reference is used");
                    }
                }
            } else if (datapackBytes != null) {
                try {
                    dimension = readDimensionSpec(datapackBytes, folder);
                } catch (IOException malformed) {
                    warnings.add("the nested datapack does not read (" + malformed.getMessage()
                            + "); the overworld reference is used");
                }
            }
            if (dimension == null || (dimension.typeId == null && dimension.inlineType == null)) {
                warnings.add("no dimension definition ships with the map; the overworld reference is used");
            }
            if (world && areasBytes == null) {
                warnings.add("the world carries no datapacks/<pack>/data/wathe/areas/*.json;"
                        + " the map has no enhancement configuration");
            }
            NbtCompound dimensionOptions = buildDimensionOptions(dimension, registries, dependencies);
            checkCancelled(cancelled);

            // Records without their own DataVersion tag inherit the version level.dat declares;
            // without a readable level.dat the running build's own version is the only honest one.
            var upgrades = SlimeDataUpgrades.session(sourceId,
                    worldLevel != null && worldLevel.dataVersion > 0
                            ? worldLevel.dataVersion : SlimeDataUpgrades.targetVersion());

            // ---- data/ assets of the dimension, memory-resident. ----
            String dataPrefix = dimPrefix + "data/";
            Map<String, byte[]> assets = new TreeMap<>();
            long assetBytes = 0;
            for (ZipEntry entry : bundle.entriesUnder(dataPrefix)) {
                if (entry.isDirectory()) {
                    continue;
                }
                String relative = entry.getName().substring(dataPrefix.length());
                if (relative.isEmpty() || relative.startsWith("/")) {
                    continue;
                }
                requireValidDataFileName(relative, folder);
                byte[] bytes = bundle.readEntry(entry, PER_ENTRY_UNCOMPRESSED_BUDGET);
                assetBytes += bytes.length;
                if (assetBytes > DATA_ASSETS_BUDGET) {
                    throw new IOException("the data files of bundle map " + folder
                            + " exceed the in-memory asset budget");
                }
                assets.put("data/" + relative, bytes);
            }
            checkCancelled(cancelled);

            // ---- Cardinal components: the three wathe component trees, verbatim. ----
            NbtCompound components = new NbtCompound();
            byte[] cardinal = assets.get("data/cardinal_world_components.dat");
            if (cardinal != null) {
                NbtCompound root = readCompressedNbt(cardinal, "data/cardinal_world_components.dat");
                components = root.getCompound("data").getCompound("cardinal_components");
            }
            NbtCompound mapVariables = componentCopy(components, "wathe:mapvariables");
            NbtCompound mapEnhancements = componentCopy(components, "wathe:map_enhancements");
            NbtCompound gameSettings = componentCopy(components, "wathe:game");
            if (!components.contains("wathe:mapvariables")) {
                warnings.add("the dimension carries no wathe:mapvariables component");
            }

            // ---- Extraction spool: ours alone, created and reclaimed here. ----
            Path spool = Files.createDirectories(scratchRoot).resolve("import-" + folder + "-"
                    + java.util.UUID.randomUUID().toString().replace("-", ""));
            boolean spoolCreated = false;
            SlimeTemplateStore.Writer writer = null;
            boolean published = false;
            try {
                Files.createDirectories(spool);
                spoolCreated = true;
                writer = target.beginNewCapture(outputId.toString());
                SlimeSourceManifest.Builder manifest = new SlimeSourceManifest.Builder();
                ConversionScan scan = new ConversionScan();
                long[] counts = new long[4]; // chunks, entries written, uncompressed streamed, players stripped

                // Native channels, one region file at a time.
                for (String channel : SlimeChunkIo.CHANNELS) {
                    String channelPrefix = dimPrefix + channel + "/";
                    writeChannel(bundle, channelPrefix, channel, folder, spool, writer, manifest,
                            scan, counts, cancelled, outputId, upgrades,
                            world && channel.equals("entities"));
                    checkCancelled(cancelled);
                }

                // Shared assets: map art by actual reference, furniture by actual reference.
                SharedAssetSelection shared = selectSharedAssets(bundle, prefix, scan, assets,
                        hashesBytes);
                checkCancelled(cancelled);

                // Validate the original version before raising the counter writes a current-version tag.
                String counter = "data/idcounts.dat";
                if (assets.containsKey(counter)) assets.put(counter, upgrades.asset(counter, assets.get(counter)));
                adjustIdCounts(assets, scan.referencedMapIds);

                // Write the data assets of the dimension.
                Map<String, String> assetPaths = new LinkedHashMap<>();
                Map<String, byte[]> writtenAssets = new java.util.HashMap<>();
                for (Map.Entry<String, byte[]> asset : assets.entrySet()) {
                    String relative = asset.getKey();
                    byte[] upgradedBytes = relative.equals(counter) ? asset.getValue() : upgrades.asset(relative, asset.getValue());
                    writtenAssets.put(relative, upgradedBytes);
                    String entryName = "assets/" + relative;
                    String written;
                    try {
                        writer.put(entryName, upgradedBytes);
                        written = entryName;
                    } catch (IllegalArgumentException rejected) {
                        written = SlimeMapSnapshot.encodeAssetEntryName(relative);
                        writer.put(written, upgradedBytes);
                    }
                    assetPaths.put(written, relative);
                    SlimeSourceManifest.addDataFile(manifest, relative, asset.getValue());
                    checkCancelled(cancelled);
                }

                // Shared asset archive entries + provenance rows.
                NbtList sharedRows = new NbtList();
                int carriedMapArt = 0;
                int carriedFurniture = 0;
                int recoveredFurniture = 0;
                for (SharedAsset asset : shared.selected) {
                    byte[] upgradedBytes = asset.alreadyWritten ? writtenAssets.get(asset.targetRelative)
                            : upgrades.asset(asset.targetRelative, asset.bytes);
                    if (!asset.alreadyWritten) {
                        writer.put(asset.archiveEntry, upgradedBytes);
                        if (asset.kind == SharedAsset.Kind.MAP_ART) {
                            // Map art rides the ordinary per-instance data chain.
                            assetPaths.put(asset.archiveEntry, asset.targetRelative);
                        }
                    }
                    if (asset.kind == SharedAsset.Kind.MAP_ART) {
                        carriedMapArt++;
                    } else {
                        carriedFurniture++;
                        if (asset.recovered) {
                            recoveredFurniture++;
                        }
                    }
                    NbtCompound row = new NbtCompound();
                    row.putString("kind", asset.kind == SharedAsset.Kind.MAP_ART ? "map_art" : "furniture_design");
                    row.putString("archiveEntry", asset.archiveEntry);
                    row.putString("targetRelativePath", asset.targetRelative);
                    row.putString("sha256", sha256(upgradedBytes));
                    row.putLong("size", upgradedBytes.length);
                    row.putString("sourceEntry", asset.sourceEntry);
                    row.putBoolean("instanceData", asset.kind == SharedAsset.Kind.MAP_ART);
                    row.putBoolean("recovered", asset.recovered);
                    sharedRows.add(row);
                    checkCancelled(cancelled);
                }

                // ---- Metadata document. ----
                NbtCompound metadata = new NbtCompound();
                metadata.putString("MapId", outputId.toString());
                metadata.putInt("DataVersion", net.minecraft.SharedConstants.getGameVersion()
                        .getSaveVersion().getId());
                metadata.putInt("TemplateSchema", 2);
                metadata.putBoolean("BundleImport", true);
                metadata.putLong("Seed", world && worldLevel != null ? worldLevel.seed : 0L);
                metadata.put("Properties", new NbtCompound());
                metadata.put("DimensionOptions", dimensionOptions);
                metadata.put("MapVariables", mapVariables);
                metadata.put("MapEnhancements", mapEnhancements);
                metadata.put("GameSettings", gameSettings);
                metadata.put("TraitSettings", componentCopy(components, "sparkdlc:trait_world"));
                metadata.put("MapDefinition", world
                        ? buildWorldDefinition(outputId, worldLevel, gameSettings)
                        : buildDefinition(folder, outputId, votingBytes, gameSettings));
                metadata.put("MapConfiguration", world
                        ? buildWorldConfiguration(areasBytes, warnings)
                        : buildConfiguration(votingBytes, warnings));
                dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings.adoptLegacy(metadata, metadata);
                metadata.put("BundleProvenance", buildProvenance(zip, bundle, dimPrefix, folder,
                        reportBytes, levelBytes, dimension));
                metadata.put("SharedAssets", sharedRows);
                if (upgrades.changed()) {
                    metadata.put("DataUpgrades", upgrades.report());
                    report.put("DataUpgrades", upgrades.report());
                }

                writer.put(SlimeSourceManifest.ENTRY, manifest.encode(outputId.toString()));
                metadata.put("AssetPaths", assetPathsNbt(assetPaths));
                writer.put("metadata.nbt", SlimeNbt.encode(metadata.copy()));

                if (counts[0] == 0) {
                    throw new IOException("the bundle map " + folder
                            + " carries no readable chunk records; nothing was published");
                }
                checkCancelled(cancelled);
                SlimeTemplateStore.Published publishedResult = writer.publish();
                published = true;
                report.putString("PublishedRevision", publishedResult.revision());

                // ---- Report. ----
                report.putInt("Chunks", (int) counts[0]);
                report.putInt("EntriesWritten", (int) counts[1]);
                report.putLong("UncompressedBytes", counts[2]);
                if (world) {
                    int skippedPlayers = 0;
                    for (String root : WORLD_PLAYER_ROOTS) {
                        for (ZipEntry entry : bundle.entriesUnder(prefix + root)) {
                            if (!entry.isDirectory()) {
                                skippedPlayers++;
                            }
                        }
                    }
                    report.putInt("SkippedPlayerFiles", skippedPlayers);
                    report.putInt("StrippedPlayerEntities", (int) counts[3]);
                    if (worldLevel != null && worldLevel.dataVersion > 0) {
                        report.putInt("SourceDataVersion", worldLevel.dataVersion);
                    }
                }
                report.putIntArray("ReferencedMapIds", scan.referencedMapIds.stream()
                        .mapToInt(Integer::intValue).sorted().toArray());
                report.putInt("CarriedMapData", carriedMapArt);
                report.putInt("CarriedFurniture", carriedFurniture);
                report.putInt("RecoveredFurniture", recoveredFurniture);
                report.put("MissingMapData", stringList(scan.missingMapData));
                report.put("MissingFurniture", stringList(scan.missingFurniture));
                report.put("Dependencies", stringList(dependencies));
                report.put("Warnings", stringList(warnings));
                if (dimension != null && dimension.typeId != null) {
                    report.putString("DimensionTypeId", dimension.typeId);
                    report.putBoolean("DimensionTypeInlined", dimension.inlineType != null);
                }
                return report;
            } finally {
                if (writer != null && !published) {
                    try {
                        writer.close();
                    } catch (IOException closeFailure) {
                        SparkDLC.LOGGER.warn("could not discard the aborted bundle conversion of {}", folder,
                                closeFailure);
                    }
                }
                if (spoolCreated) {
                    try {
                        SlimeSourceWorldIO.deleteTree(spool);
                    } catch (IOException | RuntimeException cleanup) {
                        SparkDLC.LOGGER.warn("could not delete the bundle conversion spool {}", spool, cleanup);
                    }
                }
            }
        }
    }

    // =============================================================================================
    // Channel conversion: native records, byte-preserving
    // =============================================================================================

    private static void writeChannel(BundleArchive bundle, String channelPrefix, String channel,
            String folder, Path spool, SlimeTemplateStore.Writer writer,
            SlimeSourceManifest.Builder manifest, ConversionScan scan, long[] counts,
            BooleanSupplier cancelled, Identifier outputId, SlimeDataUpgrades.Session upgrades,
            boolean stripPlayers) throws IOException {
        List<ZipEntry> files = new ArrayList<>();
        List<ZipEntry> external = new ArrayList<>();
        for (ZipEntry entry : bundle.entriesUnder(channelPrefix)) {
            if (entry.isDirectory()) {
                continue;
            }
            String fileName = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
            if (REGION_ENTRY.matcher(fileName).matches()) {
                files.add(entry);
            } else if (EXTERNAL_ENTRY.matcher(fileName).matches()) {
                external.add(entry);
            }
        }
        if (files.isEmpty() && external.isEmpty()) {
            return;
        }
        RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, outputId);
        Path channelDir = spool.resolve(channel);
        Files.createDirectories(channelDir);

        // Oversized-chunk sidecars are extracted first and kept for the whole channel pass:
        // native region records may reach out to them, and each is counted once.
        for (ZipEntry entry : external) {
            String fileName = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
            long size = extractOne(bundle.zip(), entry, channelDir.resolve(fileName),
                    PER_ENTRY_UNCOMPRESSED_BUDGET);
            counts[2] += size;
            manifest.file(channel + "/" + fileName, size, sha256Of(channelDir.resolve(fileName)), null);
            checkCancelled(cancelled);
        }

        files.sort((a, b) -> a.getName().compareTo(b.getName()));
        for (ZipEntry entry : files) {
            String fileName = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
            int[] coords = SlimeMapSnapshot.parseRegionFileName(fileName);
            if (coords == null) {
                continue;
            }
            Path extracted = channelDir.resolve(fileName);
            long size = extractOne(bundle.zip(), entry, extracted, PER_ENTRY_UNCOMPRESSED_BUDGET);
            counts[2] += size;
            String sha = sha256Of(extracted);
            manifest.file(channel + "/" + fileName, size, sha, null);
            try {
                boolean[] expected = SlimeMapSnapshot.readExpectedSlots(extracted);
                if (expected == null) {
                    continue; // untouched zero-length placeholder: no records exist at all
                }
                SlimeSourceManifest.RegionContent content = new SlimeSourceManifest.RegionContent();
                int regionX = coords[0];
                int regionZ = coords[1];
                try (RegionBasedStorage storage = openRegionStorage(
                        new StorageKey(LEVEL_NAME, key, channel), channelDir)) {
                    for (int localX = 0; localX < 32; localX++) {
                        for (int localZ = 0; localZ < 32; localZ++) {
                            int index = localX + localZ * 32;
                            if (!expected[index]) {
                                continue;
                            }
                            ChunkPos pos = new ChunkPos(regionX * 32 + localX, regionZ * 32 + localZ);
                            NbtCompound disk = storage.getTagAt(pos);
                            if (disk == null) {
                                throw new IOException("bundle map " + folder + ": region file " + fileName
                                        + " slot (" + localX + "," + localZ + ") reserves sectors but the chunk"
                                        + " record at " + pos.x + "," + pos.z + " is unreadable or corrupt"
                                        + " in channel " + channel);
                            }
                            content.chunk(index, disk);
                            NbtCompound upgraded = upgrades.record(channel, disk, "bundle map " + folder
                                    + ": saved " + channel + " chunk " + pos.x + "," + pos.z);
                            if (stripPlayers) {
                                // Ordinary worlds save players inside the entity channel; capture
                                // semantics exclude them, so an imported world never ships players.
                                NbtCompound stripped = SlimeImportValidator.stripPlayers(upgraded);
                                if (!stripped.equals(upgraded)) {
                                    counts[3]++;
                                    upgraded = stripped;
                                }
                            }
                            scanChunk(scan, channel, pos, upgraded);
                            writer.put(SlimeChunkIo.entry(channel, pos), SlimeNbt.encode(upgraded));
                            counts[0]++;
                            counts[1]++;
                            checkCancelled(cancelled);
                        }
                    }
                }
                manifest.content(channel + "/" + fileName, content.finish());
            } finally {
                // The spool holds at most one region file at a time: conversion of a half-gigabyte
                // map never materializes the whole dimension tree.
                Files.deleteIfExists(extracted);
            }
        }
        for (ZipEntry entry : external) {
            String fileName = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
            Files.deleteIfExists(channelDir.resolve(fileName));
        }
    }

    // =============================================================================================
    // Reference scan: map art and furniture designs actually referenced by the map
    // =============================================================================================

    private static final class ConversionScan {
        final TreeSet<Integer> referencedMapIds = new TreeSet<>();
        final TreeSet<String> referencedFurniture = new TreeSet<>();
        final List<String> missingMapData = new ArrayList<>();
        final List<String> missingFurniture = new ArrayList<>();
        /** Complete furniture designs embedded inside map block entities, keyed by their hash. */
        final Map<String, NbtCompound> embeddedDesigns = new TreeMap<>();
        final Map<String, String> embeddedSources = new TreeMap<>();
        /** Hashes whose embedded designs disagree with each other; never recovered. */
        final TreeSet<String> embeddedConflicts = new TreeSet<>();
        /** Location of the record currently scanned ("region chunk 0,0"); empty otherwise. */
        String currentSource = "";
    }

    private static void scanChunk(ConversionScan scan, String channel, ChunkPos pos, NbtCompound chunk) {
        scan.currentSource = channel + " chunk " + pos.x + "," + pos.z;
        try {
            scanNode(scan, chunk);
        } finally {
            scan.currentSource = "";
        }
    }

    /**
     * Recursive scan of one chunk record: {@code minecraft:map_id} integer components anywhere
     * (item frames, inventories, lecterns) and {@code FurnitureHash} hex strings anywhere
     * (immersive furniture block entities and items). A complete {@code
     * immersive_furniture:furniture} block entity additionally records the design embedded in
     * its {@code components['immersive_furniture:furniture']} — the block entity carries the
     * whole design in world, so a hash whose library file the bundle forgot can be recovered
     * verbatim from the reference itself. Two disagreeing designs under one hash make the hash
     * a conflict candidate; a standalone library file always outranks embedded content.
     */
    private static void scanNode(ConversionScan scan, NbtElement node) {
        if (node instanceof NbtCompound compound) {
            if (compound.contains("id", NbtElement.STRING_TYPE)
                    && "immersive_furniture:furniture".equals(compound.getString("id"))) {
                scanFurnitureBlockEntity(scan, compound);
            }
            for (String keyName : compound.getKeys()) {
                NbtElement value = compound.get(keyName);
                if (keyName.equals("minecraft:map_id") && value instanceof NbtInt id) {
                    scan.referencedMapIds.add(id.intValue());
                    continue;
                }
                if (keyName.equals("FurnitureHash") && value instanceof NbtString hex
                        && hex.asString().matches("[0-9a-fA-F]{64}")) {
                    scan.referencedFurniture.add(hex.asString().toLowerCase(java.util.Locale.ROOT));
                    continue;
                }
                scanNode(scan, value);
            }
        } else if (node instanceof NbtList list) {
            for (int i = 0; i < list.size(); i++) {
                scanNode(scan, list.get(i));
            }
        }
    }

    /** Exact identifier + design field shape only: no id variant or foreign component is a candidate. */
    private static void scanFurnitureBlockEntity(ConversionScan scan, NbtCompound blockEntity) {
        String hash;
        NbtElement hashValue = blockEntity.get("FurnitureHash");
        if (hashValue instanceof NbtString hex && hex.asString().matches("[0-9a-fA-F]{64}")) {
            hash = hex.asString().toLowerCase(java.util.Locale.ROOT);
        } else {
            return;
        }
        if (!blockEntity.contains("components", NbtElement.COMPOUND_TYPE)) {
            return;
        }
        NbtCompound design = blockEntity.getCompound("components")
                .getCompound("immersive_furniture:furniture");
        if (!isCompleteFurnitureDesign(design)) {
            return;
        }
        NbtCompound existing = scan.embeddedDesigns.get(hash);
        if (existing == null) {
            scan.embeddedDesigns.put(hash, design.copy());
            scan.embeddedSources.put(hash, scan.currentSource
                    + " block entity components['immersive_furniture:furniture']");
        } else if (!existing.equals(design)) {
            scan.embeddedConflicts.add(hash);
        }
    }

    /**
     * A complete embedded furniture design in the shape the real library files carry: a non-empty
     * {@code Elements} list plus the positive {@code SizeX/SizeY/SizeZ} bounding box. Anything
     * less is a component remnant, never a candidate for recovery.
     */
    private static boolean isCompleteFurnitureDesign(NbtCompound design) {
        if (design.getList("Elements", NbtElement.COMPOUND_TYPE).isEmpty()) {
            return false;
        }
        return design.getInt("SizeX") > 0 && design.getInt("SizeY") > 0 && design.getInt("SizeZ") > 0;
    }

    // =============================================================================================
    // Shared assets
    // =============================================================================================

    private static final class SharedAsset {
        enum Kind { MAP_ART, FURNITURE }

        final Kind kind;
        final byte[] bytes;
        final String sha256;
        final String sourceEntry;
        final String targetRelative;
        /** The final archive entry the row describes; alreadyWritten means the file reaches the
         *  archive as an ordinary data asset and needs no extra put. */
        final String archiveEntry;
        final boolean alreadyWritten;
        /** True when the bytes were recovered from a block entity's embedded design rather than
         *  carried as a library file of the bundle. */
        final boolean recovered;

        SharedAsset(Kind kind, byte[] bytes, String sha256, String sourceEntry,
                String targetRelative, String archiveEntry, boolean alreadyWritten,
                boolean recovered) {
            this.kind = kind;
            this.bytes = bytes;
            this.sha256 = sha256;
            this.sourceEntry = sourceEntry;
            this.targetRelative = targetRelative;
            this.archiveEntry = archiveEntry;
            this.alreadyWritten = alreadyWritten;
            this.recovered = recovered;
        }
    }

    private static final class SharedAssetSelection {
        final List<SharedAsset> selected = new ArrayList<>();
    }

    /**
     * Resolves every referenced shared asset to exactly one byte source. Map art may live in the
     * dimension's own {@code data/} (already an asset) or in the bundle-wide {@code _shared/data/};
     * both present with different bytes is a hard conflict, identical bytes are one asset. A
     * reference nowhere present is a source-side blank and is reported, never invented.
     * Furniture designs prefer the shipped library file; only when the bundle carries none may a
     * single consistent embedded design take its place — a hash the map disagrees on is reported
     * missing, never guessed.
     */
    private static SharedAssetSelection selectSharedAssets(BundleArchive bundle, String prefix,
            ConversionScan scan, Map<String, byte[]> assets, @Nullable byte[] hashesBytes)
            throws IOException {
        SharedAssetSelection selection = new SharedAssetSelection();
        long sharedTotal = 0;

        // The furniture-hashes authoring list is evidence of references the scan may miss
        // (furniture placed inside containers, or references in channels without terrain records).
        if (hashesBytes != null) {
            for (String line : new String(hashesBytes, StandardCharsets.UTF_8).split("\\R")) {
                String hex = line.strip().toLowerCase(java.util.Locale.ROOT);
                if (hex.matches("[0-9a-f]{64}")) {
                    scan.referencedFurniture.add(hex);
                }
            }
        }

        // Map art.
        for (int id : scan.referencedMapIds) {
            String fileName = "map_" + id + ".dat";
            byte[] local = assets.get("data/" + fileName);
            String sharedPath = "_shared/data/" + fileName;
            // readShared resolves names relative to the bundle's _shared root.
            byte[] shared = bundle.readShared("data/" + fileName);
            String ordinaryEntry = "assets/data/" + fileName;
            if (local != null && shared != null) {
                if (!java.util.Arrays.equals(local, shared)) {
                    throw new IOException("shared map art " + fileName + " conflicts: the dimension data"
                            + " file and the bundle _shared copy have different bytes");
                }
                // Identical: the dimension asset already carries it; provenance points at both.
                selection.selected.add(new SharedAsset(SharedAsset.Kind.MAP_ART, local,
                        sha256(local), "dimension data/" + fileName + " (= " + sharedPath + ")",
                        "data/" + fileName, ordinaryEntry, true, false));
            } else if (local != null) {
                selection.selected.add(new SharedAsset(SharedAsset.Kind.MAP_ART, local,
                        sha256(local), "dimension data/" + fileName, "data/" + fileName,
                        ordinaryEntry, true, false));
            } else if (shared != null) {
                sharedTotal += shared.length;
                if (sharedTotal > SHARED_ASSETS_TOTAL_CAP) {
                    throw new IOException("the referenced shared assets of the bundle map exceed the carry cap");
                }
                selection.selected.add(new SharedAsset(SharedAsset.Kind.MAP_ART, shared,
                        sha256(shared), sharedPath, "data/" + fileName, ordinaryEntry, false, false));
            } else {
                scan.missingMapData.add(fileName + " (referenced by the map's entities;"
                        + " the source server itself had no data for it)");
            }
        }

        // Furniture designs. The shipped library file is authoritative whenever it exists;
        // only a missing file opens the embedded-design recovery path.
        for (String hash : scan.referencedFurniture) {
            String sourcePath = "_shared/immersive_furniture/hash/" + hash + ".nbt";
            // readShared resolves names relative to the bundle's _shared root.
            byte[] bytes = bundle.readShared("immersive_furniture/hash/" + hash + ".nbt");
            String sourceEntry = sourcePath;
            boolean recovered = false;
            if (bytes == null) {
                if (scan.embeddedConflicts.contains(hash)) {
                    scan.missingFurniture.add(hash + " (referenced by the map's furniture;"
                            + " the bundle carries no design file for it and its embedded designs"
                            + " disagree; nothing was recovered)");
                    continue;
                }
                NbtCompound embedded = scan.embeddedDesigns.get(hash);
                if (embedded == null) {
                    scan.missingFurniture.add(hash + " (referenced by the map's furniture;"
                            + " the bundle carries no design file for it)");
                    continue;
                }
                // The same unnamed-root compressed shape every library file has.
                java.io.ByteArrayOutputStream serialized = new java.io.ByteArrayOutputStream();
                NbtIo.writeCompressed(embedded, serialized);
                bytes = serialized.toByteArray();
                if (bytes.length > SHARED_ASSET_CAP) {
                    scan.missingFurniture.add(hash + " (referenced by the map's furniture;"
                            + " the bundle carries no design file for it and its embedded design"
                            + " serializes beyond the shared asset cap)");
                    continue;
                }
                sourceEntry = scan.embeddedSources.get(hash);
                recovered = true;
            }
            sharedTotal += bytes.length;
            if (sharedTotal > SHARED_ASSETS_TOTAL_CAP) {
                throw new IOException("the referenced shared assets of the bundle map exceed the carry cap");
            }
            selection.selected.add(new SharedAsset(SharedAsset.Kind.FURNITURE, bytes,
                    sha256(bytes), sourceEntry, "immersive_furniture/hash/" + hash + ".nbt",
                    "shared/immersive_furniture/hash/" + hash + ".nbt", false, recovered));
        }
        return selection;
    }

    /**
     * Raises the instance {@code idcounts.dat} map counter beyond every referenced art id so a
     * freshly drawn map inside a round can never reuse an id the authored frames already display.
     * An existing idcounts file keeps its other counters; without references nothing is written.
     */
    private static void adjustIdCounts(Map<String, byte[]> assets, TreeSet<Integer> referenced)
            throws IOException {
        if (referenced.isEmpty()) {
            return;
        }
        int required = referenced.last();
        NbtCompound root;
        byte[] existing = assets.get("data/idcounts.dat");
        if (existing != null) {
            root = readCompressedNbt(existing, "data/idcounts.dat");
        } else {
            root = new NbtCompound();
        }
        NbtCompound data = root.getCompound("data");
        int current = data.getInt("map");
        if (current >= required) {
            return;
        }
        data.putInt("map", required);
        root.put("data", data);
        net.minecraft.nbt.NbtHelper.putDataVersion(root);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        NbtIo.writeCompressed(root, bytes);
        assets.put("data/idcounts.dat", bytes.toByteArray());
    }

    // =============================================================================================
    // Metadata builders
    // =============================================================================================

    private static NbtCompound componentCopy(NbtCompound components, String key) {
        return components.contains(key, NbtElement.COMPOUND_TYPE)
                ? components.getCompound(key).copy() : new NbtCompound();
    }

    private static NbtCompound buildDefinition(String folder, Identifier outputId,
            @Nullable byte[] votingBytes, NbtCompound gameSettings) {
        NbtCompound definition = new NbtCompound();
        definition.putString("MapId", outputId.toString());
        definition.putString("DimensionId", outputId.toString());
        definition.putString("SourceDimension", "wathe:" + folder);
        if (votingBytes != null) {
            try {
                JsonObject voting = JsonParser.parseString(
                        new String(votingBytes, StandardCharsets.UTF_8)).getAsJsonObject();
                if (voting.has("display_name")) {
                    definition.putString("DisplayName", voting.get("display_name").getAsString());
                }
                if (voting.has("description")) {
                    definition.putString("Description", voting.get("description").getAsString());
                }
                if (voting.has("min_players") && voting.has("max_players")) {
                    definition.putInt("MinPlayers", voting.get("min_players").getAsInt());
                    definition.putInt("MaxPlayers", voting.get("max_players").getAsInt());
                }
            } catch (RuntimeException malformed) {
                // The voting entry is also converted verbatim into MapConfiguration; a malformed
                // document degrades this profile only, never the stored bytes.
            }
        }
        putSourceGameFields(definition, gameSettings);
        return definition;
    }

    /** The definition an ordinary world carries: the level name and overworld as authored. */
    private static NbtCompound buildWorldDefinition(Identifier outputId,
            @Nullable WorldLevelData level, NbtCompound gameSettings) {
        NbtCompound definition = new NbtCompound();
        definition.putString("MapId", outputId.toString());
        definition.putString("DimensionId", outputId.toString());
        definition.putString("SourceDimension", "minecraft:overworld");
        if (level != null && level.displayName != null && !level.displayName.isBlank()) {
            definition.putString("DisplayName", level.displayName);
        }
        putSourceGameFields(definition, gameSettings);
        return definition;
    }

    private static void putSourceGameFields(NbtCompound definition, NbtCompound gameSettings) {
        if (gameSettings.contains("GameMode", NbtElement.STRING_TYPE)) {
            definition.putString("SourceGameMode", gameSettings.getString("GameMode"));
        }
        if (gameSettings.contains("MapEffect", NbtElement.STRING_TYPE)) {
            definition.putString("SourceMapEffect", gameSettings.getString("MapEffect"));
        }
    }

    /**
     * The stage2 {@code enhancements} object converted to NBT verbatim: every authored key —
     * including {@code _comment} markers and fields the codec does not know — survives exactly,
     * with integral numbers staying integral so the strict codec decoding accepts them.
     */
    private static NbtCompound buildConfiguration(@Nullable byte[] votingBytes, List<String> warnings) {
        if (votingBytes == null) {
            return new NbtCompound();
        }
        try {
            JsonObject voting = JsonParser.parseString(
                    new String(votingBytes, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!voting.has("enhancements") || !voting.get("enhancements").isJsonObject()) {
                return new NbtCompound();
            }
            return jsonObjectToNbt(voting.getAsJsonObject("enhancements"));
        } catch (RuntimeException malformed) {
            warnings.add("the stage2 voting JSON does not parse (" + malformed.getMessage()
                    + "); the map carries no enhancement configuration");
            return new NbtCompound();
        }
    }

    /**
     * An ordinary world's authored areas document converted to NBT verbatim — the same
     * keep-every-authored-key contract as the bundle enhancements object, whole document here
     * because the world has no stage2 voting wrapper around it.
     */
    private static NbtCompound buildWorldConfiguration(@Nullable byte[] areasBytes,
            List<String> warnings) {
        if (areasBytes == null) {
            return new NbtCompound();
        }
        try {
            return jsonObjectToNbt(JsonParser.parseString(
                    new String(areasBytes, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (RuntimeException malformed) {
            warnings.add("the world's areas JSON does not parse (" + malformed.getMessage()
                    + "); the map carries no enhancement configuration");
            return new NbtCompound();
        }
    }

    private static NbtCompound buildProvenance(Path zip, BundleArchive bundle, String dimPrefix,
            String folder, @Nullable byte[] reportBytes, @Nullable byte[] levelBytes,
            @Nullable DimensionSpec dimension) {
        NbtCompound provenance = new NbtCompound();
        provenance.putString("BundleFile", zip.getFileName() == null ? zip.toString()
                : zip.getFileName().toString());
        provenance.putString("BundleRoot", bundle.rootPrefix());
        provenance.putString("ArchiveLayout", bundle.layout() == BundleArchive.Layout.WORLD
                ? "anvil-world" : "multi-map-bundle");
        provenance.putString("Folder", folder);
        provenance.putString("SourceDimensionDirectory", dimPrefix);
        if (reportBytes != null) {
            provenance.putString("ReportJson", new String(reportBytes, StandardCharsets.UTF_8));
        }
        if (levelBytes != null) {
            provenance.putString("LevelDatSha256", sha256(levelBytes));
        }
        if (dimension != null && dimension.dimensionJson != null) {
            provenance.putString("DimensionJson", dimension.dimensionJson);
        }
        return provenance;
    }

    /**
     * Dimension options in the exact authored shape: the type inline when the bundle ships its
     * definition (a copy then boots without any datapack), the plain reference otherwise. Missing
     * types and unknown generator families are reported as accurate dependencies — the options are
     * still written verbatim, because importing must never silently substitute semantics.
     */
    private static NbtCompound buildDimensionOptions(@Nullable DimensionSpec dimension,
            DynamicRegistryManager registries, List<String> dependencies) {
        NbtCompound options = new NbtCompound();
        if (dimension != null && dimension.inlineType != null) {
            options.put("type", dimension.inlineType);
        } else {
            String typeId = dimension != null && dimension.typeId != null
                    ? dimension.typeId : "minecraft:overworld";
            options.putString("type", typeId);
            if (!typeId.startsWith("minecraft:")
                    && (dimension == null || dimension.inlineType == null)) {
                Identifier id = Identifier.tryParse(typeId);
                boolean resolvable = id != null && registries.getOptional(RegistryKeys.DIMENSION_TYPE)
                        .flatMap(registry -> registry.getOrEmpty(RegistryKey.of(RegistryKeys.DIMENSION_TYPE, id)))
                        .isPresent();
                if (!resolvable) {
                    dependencies.add("dimension type " + typeId + " is not shipped inline and not registered"
                            + " on this server; place its definition at data/" + idNamespace(typeId)
                            + "/dimension_type/" + idPath(typeId) + ".json in a datapack");
                }
            }
        }
        if (dimension != null && dimension.generator != null) {
            options.put("generator", dimension.generator);
            String generatorType = dimension.generatorTypeId;
            if (generatorType != null && !generatorType.startsWith("minecraft:")) {
                dependencies.add("chunk generator type " + generatorType + " is not a vanilla generator;"
                        + " the mods or datapacks providing it must be installed before the copy can boot");
            }
        } else {
            NbtCompound generator = new NbtCompound();
            generator.putString("type", "minecraft:flat");
            NbtCompound settings = new NbtCompound();
            settings.putString("biome", "minecraft:plains");
            generator.put("settings", settings);
            options.put("generator", generator);
        }
        return options;
    }

    private static @Nullable String idNamespace(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? "minecraft" : id.substring(0, colon);
    }

    private static String idPath(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }

    // =============================================================================================
    // Nested datapack parsing
    // =============================================================================================

    private static final class DimensionSpec {
        @Nullable String typeId;
        @Nullable NbtCompound inlineType;
        @Nullable NbtCompound generator;
        @Nullable String generatorTypeId;
        @Nullable String dimensionJson;
    }

    /**
     * Reads the dimension JSON (and, when present, the shipped dimension-type definition) of one
     * nested {@code wathe_map_<id>.zip} datapack. Everything is memory-resident configuration;
     * nested entries obey the same name rules as the outer zip.
     */
    private static DimensionSpec readDimensionSpec(byte[] datapackBytes, String folder) throws IOException {
        DimensionSpec spec = new DimensionSpec();
        // The nested datapack is configuration only: it is read in memory, entry names obey the
        // same rules as the outer zip, and nothing is ever written out of it.
        Map<String, byte[]> nestedEntries = new LinkedHashMap<>();
        try (java.util.zip.ZipInputStream nested = new java.util.zip.ZipInputStream(
                new ByteArrayInputStream(datapackBytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            int count = 0;
            byte[] buffer = new byte[65536];
            while ((entry = nested.getNextEntry()) != null) {
                if (++count > NESTED_ZIP_ENTRY_LIMIT) {
                    throw new IOException("the nested datapack carries too many entries");
                }
                validateEntryName(entry.getName());
                if (entry.isDirectory()) {
                    continue;
                }
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                long total = 0;
                int read;
                while ((read = nested.read(buffer)) >= 0) {
                    total += read;
                    if (total > NESTED_ZIP_BUDGET) {
                        throw new IOException("nested datapack entry " + entry.getName()
                                + " expands beyond its budget");
                    }
                    bytes.write(buffer, 0, read);
                }
                if (nestedEntries.put(entry.getName(), bytes.toByteArray()) != null) {
                    throw new IOException("the nested datapack contains a duplicate entry: " + entry.getName());
                }
            }
        }
        byte[] json = nestedEntries.get("data/wathe/dimension/" + folder + ".json");
        if (json == null) {
            return spec;
        }
        spec.dimensionJson = new String(json, StandardCharsets.UTF_8);
        JsonObject dimension;
        try {
            dimension = JsonParser.parseString(spec.dimensionJson).getAsJsonObject();
        } catch (RuntimeException malformed) {
            throw new IOException("the dimension JSON of " + folder + " does not parse", malformed);
        }
        if (dimension.has("type") && dimension.get("type").isJsonPrimitive()) {
            spec.typeId = dimension.get("type").getAsString();
        }
        if (dimension.has("generator") && dimension.get("generator").isJsonObject()) {
            spec.generator = jsonObjectToNbt(dimension.getAsJsonObject("generator"));
            if (dimension.getAsJsonObject("generator").has("type")) {
                spec.generatorTypeId = dimension.getAsJsonObject("generator").get("type").getAsString();
            }
        }
        if (spec.typeId != null) {
            String typePath = "data/" + idNamespace(spec.typeId) + "/dimension_type/"
                    + idPath(spec.typeId) + ".json";
            byte[] typeJson = nestedEntries.get(typePath);
            if (typeJson != null) {
                try {
                    JsonObject type = JsonParser.parseString(
                            new String(typeJson, StandardCharsets.UTF_8)).getAsJsonObject();
                    spec.inlineType = jsonObjectToNbt(type);
                } catch (RuntimeException malformed) {
                    throw new IOException("the shipped dimension type definition of " + spec.typeId
                            + " does not parse", malformed);
                }
            }
        }
        return spec;
    }

    // =============================================================================================
    // JSON → NBT (verbatim, codec-friendly)
    // =============================================================================================

    /**
     * Converts one JSON object to NBT verbatim: integral numbers become ints (longs beyond the
     * int range), fractional numbers doubles, booleans bytes — the exact shapes Mojang's NBT
     * codecs read back. Visible in the public API for the pure unit tests.
     */
    public static Optional<NbtCompound> jsonToNbt(JsonElement element) {
        if (!element.isJsonObject()) {
            return Optional.empty();
        }
        return Optional.of(jsonObjectToNbt(element.getAsJsonObject()));
    }

    static NbtCompound jsonObjectToNbt(JsonObject object) {
        NbtCompound compound = new NbtCompound();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            NbtElement converted = jsonElementToNbt(entry.getValue());
            if (converted != null) {
                compound.put(entry.getKey(), converted);
            }
        }
        return compound;
    }

    private static @Nullable NbtElement jsonElementToNbt(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonObject()) {
            return jsonObjectToNbt(element.getAsJsonObject());
        }
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            NbtList list = new NbtList();
            byte unified = -1;
            List<NbtElement> items = new ArrayList<>();
            boolean homogeneous = true;
            for (JsonElement item : array) {
                NbtElement converted = jsonElementToNbt(item);
                if (converted == null) {
                    homogeneous = false;
                    continue;
                }
                if (unified == -1) {
                    unified = converted.getType();
                } else if (converted.getType() != unified) {
                    homogeneous = false;
                }
                items.add(converted);
            }
            if (homogeneous || unified == -1) {
                for (NbtElement item : items) {
                    list.add(item);
                }
                return list;
            }
            // Mixed JSON arrays have no NBT list shape: they degrade to a list of compounds
            // keyed by index so nothing is ever dropped silently.
            NbtList wrapped = new NbtList();
            for (int i = 0; i < items.size(); i++) {
                NbtCompound row = new NbtCompound();
                row.putInt("index", i);
                row.put("value", items.get(i));
                wrapped.add(row);
            }
            return wrapped;
        }
        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isBoolean()) {
                return net.minecraft.nbt.NbtByte.of(primitive.getAsBoolean());
            }
            if (primitive.isString()) {
                return NbtString.of(primitive.getAsString());
            }
            if (primitive.isNumber()) {
                String raw = primitive.getAsString();
                if (raw.indexOf('.') < 0 && raw.indexOf('e') < 0 && raw.indexOf('E') < 0) {
                    try {
                        long integral = Long.parseLong(raw);
                        if (integral >= Integer.MIN_VALUE && integral <= Integer.MAX_VALUE) {
                            return NbtInt.of((int) integral);
                        }
                        return net.minecraft.nbt.NbtLong.of(integral);
                    } catch (NumberFormatException notIntegral) {
                        // fall through to double
                    }
                }
                return net.minecraft.nbt.NbtDouble.of(primitive.getAsDouble());
            }
        }
        return null;
    }

    // =============================================================================================
    // Zip safety and extraction
    // =============================================================================

    /** Visible for tests: the per-map budget guard, enforced before any streaming happens. */
    public static void requireBudget(String folder, long totalUncompressed, long maxEntry) throws IOException {
        if (totalUncompressed > PER_MAP_UNCOMPRESSED_BUDGET) {
            throw new IOException("bundle map " + folder + " declares " + totalUncompressed
                    + " uncompressed bytes, beyond the per-map budget of " + PER_MAP_UNCOMPRESSED_BUDGET
                    + "; refusing to extract it");
        }
        if (maxEntry > PER_ENTRY_UNCOMPRESSED_BUDGET) {
            throw new IOException("bundle map " + folder + " declares one entry of " + maxEntry
                    + " uncompressed bytes, beyond the per-entry budget of " + PER_ENTRY_UNCOMPRESSED_BUDGET);
        }
    }

    /**
     * A strict zip view of the bundle: every entry name is validated at open time (traversal,
     * absolute paths, backslashes, dot/empty segments, control characters and duplicates refuse
     * the whole archive), and read access is by exact entry name only.
     */
    static final class BundleArchive implements AutoCloseable {
        /** Which of the two supported zip shapes this archive carries. */
        enum Layout { BUNDLE, WORLD }

        private final ZipFile zip;
        private final Layout layout;
        private final String rootPrefix;
        private final Map<String, ZipEntry> entries;
        private final List<String> mapFolders;
        private final Map<String, String> mapPrefixes;
        private final String sharedPrefix;

        private BundleArchive(ZipFile zip, Layout layout, String rootPrefix,
                Map<String, ZipEntry> entries, List<String> mapFolders,
                Map<String, String> mapPrefixes, String sharedPrefix) {
            this.zip = zip;
            this.layout = layout;
            this.rootPrefix = rootPrefix;
            this.entries = entries;
            this.mapFolders = mapFolders;
            this.mapPrefixes = mapPrefixes;
            this.sharedPrefix = sharedPrefix;
        }

        static BundleArchive open(Path file) throws IOException {
            ZipFile zip = new ZipFile(file.toFile());
            try {
                Map<String, ZipEntry> entries = new TreeMap<>();
                Map<String, String> datapackRoots = new TreeMap<>();
                var enumeration = zip.entries();
                while (enumeration.hasMoreElements()) {
                    ZipEntry entry = enumeration.nextElement();
                    validateEntryName(entry.getName());
                    if (entries.put(entry.getName(), entry) != null) {
                        throw new IOException("the bundle contains a duplicate entry: " + entry.getName());
                    }
                }

                // The bundle root is detected structurally: for every map folder F of root R the
                // terrain lives at R/F/dimensions/wathe/F/. A rootless zip has R = "".
                Map<String, String> folders = new TreeMap<>();
                for (String name : entries.keySet()) {
                    Matcher matcher = BUNDLE_MAP_PATH.matcher(name);
                    if (!matcher.find() || matcher.start() != 0) {
                        // A wathe_map_<folder>.zip datapack also identifies its folder, so a map
                        // whose dimension directory was named after another id still surfaces
                        // (with the defect reported on its entry) instead of vanishing.
                        Matcher pack = DATAPACK_PATH.matcher(name);
                        if (pack.find() && pack.start() == 0 && pack.group(3).equals(pack.group(2))) {
                            datapackRoots.putIfAbsent(pack.group(2), pack.group(1) == null ? "" : pack.group(1));
                        }
                        continue;
                    }
                    String root = matcher.group(1) == null ? "" : matcher.group(1);
                    String folder = matcher.group(2);
                    String dimensionNamespace = matcher.group(3);
                    String dimensionName = matcher.group(4);
                    if (!dimensionName.equals(folder) || !dimensionNamespace.equals("wathe")) {
                        continue;
                    }
                    folders.put(folder, root);
                }
                for (Map.Entry<String, String> datapack : datapackRoots.entrySet()) {
                    folders.putIfAbsent(datapack.getKey(), datapack.getValue());
                }
                BundleArchive archive;
                if (folders.isEmpty()) {
                    // No bundle structure at all: an ordinary Anvil world zip carries level.dat
                    // at its root or inside a single wrapper folder.
                    archive = openWorld(zip, file, entries);
                } else {
                    TreeSet<String> distinctRoots = new TreeSet<>(folders.values());
                    if (distinctRoots.size() > 1) {
                        throw new IOException("the bundle mixes several root prefixes " + distinctRoots
                                + "; a bundle conversion needs one consistent layout");
                    }
                    String root = distinctRoots.first();
                    String rootPrefix = root.isEmpty() ? "" : root + "/";
                    Map<String, String> mapPrefixes = new TreeMap<>();
                    for (String folder : folders.keySet()) {
                        mapPrefixes.put(folder, rootPrefix + folder + "/");
                    }
                    archive = new BundleArchive(zip, Layout.BUNDLE, rootPrefix, entries,
                            List.copyOf(folders.keySet()), mapPrefixes, rootPrefix + "_shared/");
                }
                zip = null; // ownership transferred; the catch below must not close it twice
                return archive;
            } catch (IOException | RuntimeException failure) {
                try {
                    if (zip != null) {
                        zip.close();
                    }
                } catch (IOException suppressed) {
                    failure.addSuppressed(suppressed);
                }
                throw failure;
            }
        }

        /**
         * Detects the world root of an ordinary Anvil zip: the directory carrying {@code
         * level.dat}, either the zip root itself or exactly one wrapper folder. The suggested
         * map id derives from the archive file name first and the level name second, both
         * through {@link #ordinaryWorldId(String)} — nothing is hardcoded to one world.
         */
        private static BundleArchive openWorld(ZipFile zip, Path file, Map<String, ZipEntry> entries)
                throws IOException {
            TreeSet<String> worldRoots = new TreeSet<>();
            for (String name : entries.keySet()) {
                if (!name.endsWith("level.dat")) {
                    continue;
                }
                String root = name.length() == "level.dat".length() ? ""
                        : name.substring(0, name.length() - "level.dat".length() - 1);
                if (!root.isEmpty() && root.contains("/")) {
                    continue; // a save nested more than one folder deep is an archive, not a world
                }
                worldRoots.add(root);
            }
            if (worldRoots.isEmpty()) {
                throw new IOException("the archive carries neither a bundle map"
                        + " (<folder>/dimensions/wathe/<folder>/) nor an ordinary world"
                        + " (level.dat at the root or inside one wrapper folder)");
            }
            if (worldRoots.size() > 1) {
                throw new IOException("the zip carries several world roots " + worldRoots
                        + "; an ordinary world archive needs exactly one root or wrapper folder");
            }
            String root = worldRoots.first();
            String worldPrefix = root.isEmpty() ? "" : root + "/";
            String levelName = null;
            ZipEntry levelEntry = entries.get(worldPrefix + "level.dat");
            if (levelEntry != null && !levelEntry.isDirectory() && levelEntry.getSize() <= LEVEL_DAT_CAP) {
                try (InputStream input = zip.getInputStream(levelEntry)) {
                    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                    byte[] buffer = new byte[65536];
                    long total = 0;
                    int read;
                    while ((read = input.read(buffer)) >= 0) {
                        total += read;
                        if (total > LEVEL_DAT_CAP) {
                            break;
                        }
                        bytes.write(buffer, 0, read);
                    }
                    if (total <= LEVEL_DAT_CAP) {
                        levelName = worldLevelName(bytes.toByteArray());
                    }
                } catch (IOException | RuntimeException unreadable) {
                    // An unreadable level.dat still yields a convertable world: the fingerprint
                    // of the file name becomes the id and the convert reports the missing fields.
                }
            }
            Path fileName = file.getFileName();
            String stem = fileName == null ? "" : fileName.toString();
            int dot = stem.lastIndexOf('.');
            if (dot > 0) {
                stem = stem.substring(0, dot);
            }
            String slug = worldSlug(stem);
            Identifier id = slug != null ? Identifier.of("wathe", slug)
                    : ordinaryWorldId(levelName != null ? levelName : stem);
            Map<String, String> mapPrefixes = Map.of(id.getPath(), worldPrefix);
            return new BundleArchive(zip, Layout.WORLD, worldPrefix, entries,
                    List.of(id.getPath()), mapPrefixes, worldPrefix);
        }

        /** The LevelName tag of a compressed level.dat, or null when it cannot be read. */
        private static @Nullable String worldLevelName(byte[] bytes) {
            try {
                NbtCompound root = NbtIo.readCompressed(new ByteArrayInputStream(bytes),
                        NbtSizeTracker.of(32L * 1024 * 1024));
                NbtCompound data = root.contains("Data", NbtElement.COMPOUND_TYPE)
                        ? root.getCompound("Data") : root;
                return data.contains("LevelName", NbtElement.STRING_TYPE)
                        ? data.getString("LevelName") : null;
            } catch (IOException | RuntimeException unreadable) {
                return null;
            }
        }

        ZipFile zip() {
            return zip;
        }

        Layout layout() {
            return layout;
        }

        String rootPrefix() {
            return rootPrefix;
        }

        List<String> mapFolders() {
            return mapFolders;
        }

        String mapPrefix(String folder) {
            return mapPrefixes.get(folder);
        }

        boolean hasEntriesUnder(String prefix) {
            for (String name : entries.keySet()) {
                if (name.startsWith(prefix)) {
                    return true;
                }
            }
            return false;
        }

        List<ZipEntry> entriesUnder(String prefix) {
            List<ZipEntry> result = new ArrayList<>();
            for (Map.Entry<String, ZipEntry> entry : entries.entrySet()) {
                if (entry.getKey().startsWith(prefix)) {
                    result.add(entry.getValue());
                }
            }
            return result;
        }

        long uncompressedTotal(String prefix) {
            long total = 0;
            for (ZipEntry entry : entriesUnder(prefix)) {
                if (!entry.isDirectory()) {
                    total += Math.max(0, entry.getSize());
                }
            }
            return total;
        }

        long maxEntrySize(String prefix) {
            long max = 0;
            for (ZipEntry entry : entriesUnder(prefix)) {
                if (!entry.isDirectory()) {
                    max = Math.max(max, entry.getSize());
                }
            }
            return max;
        }

        /**
         * Reads one small configuration entry fully into memory, bounded to {@code cap} bytes,
         * or null when the entry does not exist. The streamed byte count is verified against
         * the cap itself, so a central-directory lie cannot smuggle a bomb through.
         */
        @Nullable byte[] readSmall(String name, long cap) {
            ZipEntry entry = entries.get(name);
            if (entry == null || entry.isDirectory()) {
                return null;
            }
            try {
                return readEntry(entry, cap);
            } catch (IOException failure) {
                return null;
            }
        }

        byte[] readEntry(ZipEntry entry, long cap) throws IOException {
            if (entry.getSize() > cap) {
                throw new IOException("bundle entry " + entry.getName() + " declares " + entry.getSize()
                        + " bytes, beyond the configuration cap");
            }
            try (InputStream input = zip.getInputStream(entry)) {
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[65536];
                long total = 0;
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    total += read;
                    if (total > cap) {
                        throw new IOException("bundle entry " + entry.getName()
                                + " expands beyond the configuration cap while streaming");
                    }
                    bytes.write(buffer, 0, read);
                }
                return bytes.toByteArray();
            }
        }

        @Nullable byte[] readShared(String relative) {
            return readSmall(sharedPrefix + relative, SHARED_ASSET_CAP);
        }

        @Override
        public void close() throws IOException {
            zip.close();
        }
    }

    private static String bundleRootNote(BundleArchive bundle) {
        return " (bundle root: " + (bundle.rootPrefix().isEmpty() ? "<zip root>" : bundle.rootPrefix()) + ")";
    }

    /**
     * One zip entry name of the outer bundle or a nested datapack. Plain forward-slash relative
     * paths only: an archive carrying anything else is hostile or corrupt and refused as a whole.
     */
    static void validateEntryName(String name) throws IOException {
        if (name.isEmpty() || name.length() > 1024) {
            throw new IOException("bundle entry name is empty or unreasonably long");
        }
        if (name.startsWith("/") || name.startsWith("\\") || name.contains("\\")) {
            throw new IOException("bundle entry escapes its root or uses backslashes: " + printable(name));
        }
        if (name.indexOf(':') >= 0) {
            throw new IOException("bundle entry carries a drive-qualified or stream path: " + printable(name));
        }
        if (name.contains("//")) {
            throw new IOException("bundle entry carries an empty path segment: " + printable(name));
        }
        for (String segment : name.split("/", -1)) {
            if (segment.equals(".") || segment.equals("..")) {
                throw new IOException("bundle entry carries a dot-segment path traversal: " + printable(name));
            }
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new IOException("bundle entry carries control characters: " + printable(name));
            }
        }
    }

    private static String printable(String name) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length() && i < 80; i++) {
            char c = name.charAt(i);
            out.append(c < 0x20 || c == 0x7F ? '?' : c);
        }
        return out.toString();
    }

    /** Streams one zip entry to one plain file inside the spool, capped while streaming. */
    private static long extractOne(ZipFile zip, ZipEntry entry, Path target, long cap) throws IOException {
        if (entry.getSize() > cap) {
            throw new IOException("bundle entry " + entry.getName() + " declares " + entry.getSize()
                    + " bytes, beyond the extraction cap");
        }
        long total = 0;
        byte[] buffer = new byte[1 << 20];
        try (InputStream input = zip.getInputStream(entry);
                OutputStream output = Files.newOutputStream(target,
                        StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            int read;
            while ((read = input.read(buffer)) >= 0) {
                total += read;
                if (total > cap) {
                    throw new IOException("bundle entry " + entry.getName()
                            + " expands beyond the extraction cap while streaming");
                }
                output.write(buffer, 0, read);
            }
        } catch (IOException | RuntimeException failure) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException suppressed) {
                failure.addSuppressed(suppressed);
            }
            throw failure;
        }
        return total;
    }



    // =============================================================================================
    // Small utilities
    // =============================================================================================

    private static void validateIdentifierPath(String path, String what) throws IOException {
        if (!path.matches(what.contains("namespace") ? "[a-z0-9_.-]+" : "[a-z0-9_./-]+")) {
            throw new IOException("invalid " + what + " for a bundle conversion: " + path);
        }
    }

    private static void requireValidDataFileName(String relative, String folder) throws IOException {
        if (relative.indexOf('\\') >= 0 || relative.indexOf(':') >= 0 || relative.indexOf('\0') >= 0
                || relative.startsWith("/")) {
            throw new IOException("bundle map " + folder + " carries an invalid data file name: " + relative);
        }
        for (String segment : relative.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new IOException("bundle map " + folder + " carries an escaping data file name: " + relative);
            }
        }
    }

    private static void checkCancelled(BooleanSupplier cancelled) throws IOException {
        if (cancelled.getAsBoolean()) {
            throw new IOException("the bundle conversion was cancelled");
        }
    }

    private static NbtCompound readCompressedNbt(byte[] bytes, String what) throws IOException {
        try {
            return NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtSizeTracker.of(32L * 1024 * 1024));
        } catch (IOException failure) {
            throw new IOException("the archive's " + what + " does not decode: " + failure.getMessage(), failure);
        }
    }

    private static NbtCompound assetPathsNbt(Map<String, String> assetPaths) {
        NbtCompound nbt = new NbtCompound();
        for (Map.Entry<String, String> mapping : assetPaths.entrySet()) {
            nbt.putString(mapping.getKey(), mapping.getValue());
        }
        return nbt;
    }

    private static NbtList stringList(List<String> values) {
        NbtList list = new NbtList();
        for (String value : values) {
            list.add(NbtString.of(value));
        }
        return list;
    }

    private static String sha256Of(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file)) {
                byte[] buffer = new byte[1 << 20];
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    digest.update(buffer, 0, read);
                }
            }
            return hex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IOException("SHA-256 is unavailable", impossible);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return hex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >> 4) & 0xF, 16));
            out.append(Character.forDigit(b & 0xF, 16));
        }
        return out.toString();
    }
}
