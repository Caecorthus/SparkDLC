package dev.caecorthus.sparkdlc.round.mapreset.slime;

import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.MapCodec;
import dev.caecorthus.sparkdlc.SparkDLC;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.SharedConstants;
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.datafixer.Schemas;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.storage.VersionedChunkStorage;
import org.jetbrains.annotations.Nullable;

/**
 * One-shot data-version upgrade core for every import path that materializes native world data:
 * the multi-map bundle converter, ordinary Anvil/save-directory captures and installed .sparkmap
 * templates. A {@link Session} is opened per source map; each call site feeds records, saved-data
 * assets, one optional carried level.dat inner {@code Data} compound and finally the template
 * metadata document, then reads the bounded {@link #report()}.
 *
 * <p>The rules are deliberately the vanilla ones, nothing map-specific:
 * <ul>
 *   <li>the target is always {@code SharedConstants.getGameVersion().getSaveVersion().getId()} —
 *       the running build decides where data must end up, so the same code upgrades any older
 *       schema and rejects anything newer instead of hard-coding a version table;</li>
 *   <li>record types come from the channel ({@code region} → {@link DataFixTypes#CHUNK},
 *       {@code entities} → {@link DataFixTypes#ENTITY_CHUNK}, {@code poi} →
 *       {@link DataFixTypes#POI_CHUNK}); a record's own {@code DataVersion} selects the source
 *       schema, and the constructor fallback only stands in for genuinely missing tags;</li>
 *   <li>terrain records get the exact vanilla {@link VersionedChunkStorage#updateChunkNbt}
 *       pipeline (inject {@code __context} via {@code saveContextToNbt} with the source map as the
 *       dimension key and no generator claim, run the fixer, remove {@code __context} afterwards);
 *       entity and POI chunks run their own fixer types without a context exactly like vanilla;</li>
 *   <li>pre-{@value VersionedChunkStorage#FEATURE_UPDATING_VERSION} terrain whose upgraded body
 *       reports {@code hasLegacyStructureData} refuses honestly: reconstructing structure
 *       references needs the original world's persistent-state files, which an import never
 *       carries. The record is rejected with a clear message instead of silently losing
 *       structure starts;</li>
 *   <li>everything the fixer does not own — unknown keys, unknown mod ids, nested
 *       {@code minecraft:custom_data}, unknown saved-data files and CCA payloads — survives
 *       verbatim, because the real DFU chain only rewrites what it understands;</li>
 *   <li>the input compound and byte arrays are treated as read-only: everything mutates a copy,
 *       and data already at the current version is returned without decoding, re-encoding or
 *       touching the fixer. {@link Schemas#getFixer()} is reached lazily on the first record that
 *       actually needs migration, so callers whose inputs are current never pay the bootstrap;</li>
 *   <li>invalid versions — non-positive, missing without a positive fallback, or newer than the
 *       target — throw {@link IOException}; nothing guesses.</li>
 * </ul>
 */
public final class SlimeDataUpgrades {

    /** SharedAssets rows in metadata carry at most this many entries before validate() rejects. */
    private static final int MAX_REWRITTEN_ASSETS = 512;

    private SlimeDataUpgrades() { }

    // ---------------------------------------------------------------------------------------------
    // Static contract
    // ---------------------------------------------------------------------------------------------

    /** The save-format id this runtime writes; the only upgrade target that ever exists. */
    public static int targetVersion() {
        return SharedConstants.getGameVersion().getSaveVersion().getId();
    }

    /**
     * The import-side version gate every entry point shares. {@code sourceVersion} must be a
     * positive save-format id that this runtime can still read: at least the first schema the
     * bundled data fixer registers and never newer than the running build. Everything else —
     * missing tags, hand-assembled or corrupted ids, data from a future release — is refused
     * with an explicit message naming {@code context} and the offending value.
     */
    public static void requireSupportedVersion(int sourceVersion, String context) throws IOException {
        int target = targetVersion();
        if (sourceVersion <= 0) {
            throw new IOException(context + " declares no readable Minecraft data version "
                    + "(missing or invalid tag; this build reads " + target + ")");
        }
        if (sourceVersion > target) {
            throw new IOException(context + " was written by a newer Minecraft data version "
                    + sourceVersion + "; this build reads " + target + " and cannot downgrade it");
        }
        if (sourceVersion < 99) {
            throw new IOException(context + " was written by Minecraft data version "
                    + sourceVersion + "; this build only fixes data at version 99 or newer");
        }
    }

    /** Whether {@code sourceVersion} already matches the running build — no migration needed. */
    public static boolean isCurrent(int sourceVersion) {
        return sourceVersion == targetVersion();
    }

    /**
     * Opens an upgrade session for one source map. {@code fallbackVersion} is the data version
     * assumed for records and saved-data files that carry no {@code DataVersion} tag of their
     * own; pass the version the surrounding metadata/report already claims for this source, or
     * the target when nothing better exists. It must be a positive supported version — a session
     * with no honest fallback is refused up front instead of being used to paper over unknowns.
     */
    public static Session session(Identifier sourceMap, int fallbackVersion) throws IOException {
        Objects.requireNonNull(sourceMap, "sourceMap");
        requireSupportedVersion(fallbackVersion,
                "the declared fallback data version for " + sourceMap);
        return new Session(sourceMap, fallbackVersion);
    }

    // ---------------------------------------------------------------------------------------------
    // Session
    // ---------------------------------------------------------------------------------------------

    /**
     * Per-source upgrade state. Not thread-safe by design — one conversion thread owns one
     * session; sharing would only multiply the bookkeeping the report has to reconstruct.
     */
    public static final class Session {
        private final Identifier sourceMap;
        private final int fallbackVersion;

        /** Lazily obtained on the first record that actually needs the fixer. */
        private @Nullable DataFixer fixer;

        /** Bounded digest cache for metadata(): relativePath -> upgraded content hash. */
        private final Map<String, String> assetDigests = new LinkedHashMap<>();
        private final Map<String, Long> assetSizes = new LinkedHashMap<>();

        /** Bounded upgrade accounting for report(); never written for untouched inputs. */
        private int upgradedRecords;
        private final TreeMap<String, Integer> byType = new TreeMap<>();
        private int lowestSource = Integer.MAX_VALUE;
        private int highestSource = Integer.MIN_VALUE;
        private int fallbackUses;

        private Session(Identifier sourceMap, int fallbackVersion) {
            this.sourceMap = sourceMap;
            this.fallbackVersion = fallbackVersion;
        }

        /**
         * Upgrades one chunk-storage record ({@code region}, {@code entities} or {@code poi}).
         * The record's own {@code DataVersion} selects the source schema; absent, the session
         * fallback applies — and both must be supported versions. The input is never mutated;
         * current records are returned untouched. {@code context} names the record in error
         * messages (for example {@code "bundle map x: saved entities chunk 0,0"}).
         */
        public NbtCompound record(String channel, NbtCompound source, String context)
                throws IOException {
            Objects.requireNonNull(source, "source record");
            DataFixTypes type = channelType(channel);
            int version = declaredVersion(source, context);
            requireSupportedVersion(version, context);
            if (isCurrent(version)) {
                return source;
            }
            NbtCompound upgraded = source.copy();
            if (type == DataFixTypes.CHUNK) {
                upgraded = upgradeTerrain(upgraded, version, context);
            } else {
                upgraded = type.update(fixer(), upgraded, version, targetVersion());
            }
            NbtHelper.putDataVersion(upgraded, targetVersion());
            noteUpgrade(type.name(), version);
            return upgraded;
        }

        /**
         * Upgrades the inner {@code Data} compound of a carried {@code level.dat}. The version
         * is read from this compound alone: {@code DataVersion} first, {@code Version.Id} as the
         * older-carrier spelling, never the enclosing metadata. A missing or unsupported version
         * fails; a current one returns the input untouched. After a real fix the result carries
         * both {@code DataVersion} and {@code Version.Id} at the target, with {@code Version.Name}
         * refreshed to this runtime's id, so a later capture of the product never re-derives a
         * stale fallback. {@code WorldGenSettings} rides inside the same LEVEL fixer chain.
         */
        public NbtCompound level(NbtCompound innerLevelData) throws IOException {
            Objects.requireNonNull(innerLevelData, "innerLevelData");
            int version = innerLevelData.contains("DataVersion")
                    ? innerLevelData.getInt("DataVersion")
                    : innerLevelData.getCompound("Version").getInt("Id");
            requireSupportedVersion(version, "carried level.dat data of " + sourceMap);
            if (isCurrent(version)) {
                return innerLevelData;
            }
            NbtCompound upgraded = DataFixTypes.LEVEL.update(fixer(), innerLevelData.copy(),
                    version, targetVersion());
            NbtHelper.putDataVersion(upgraded, targetVersion());
            NbtCompound versionTag = upgraded.getCompound("Version");
            versionTag.putInt("Id", targetVersion());
            versionTag.putString("Name", SharedConstants.getGameVersion().getId());
            upgraded.put("Version", versionTag);
            noteUpgrade(DataFixTypes.LEVEL.name(), version);
            return upgraded;
        }

        /**
         * Upgrades one {@code data/**} file of the source dimension. Only the vanilla saved-data
         * names a {@link DataFixTypes} exists for are touched — {@code map_*.dat},
         * {@code idcounts.dat}, {@code raids*.dat}, {@code scoreboard.dat},
         * {@code command_storage*.dat}, {@code forcedchunks.dat}, {@code random_sequences*.dat}
         * and {@code structures.dat} — everything else (CCA payloads, mod files, raw bytes that
         * are not readable NBT when no upgrade is owed) is returned byte-identical.
         *
         * <p>Bytes at the current version come back unchanged — including opaque non-NBT
         * payloads under a current fallback, which stay preserved verbatim exactly like unknown
         * names. A file that owes an upgrade but cannot be decoded as gzip NBT, or whose stored
         * version is invalid with no usable fallback, is refused rather than rewritten.
         */
        public byte[] asset(String relativePath, byte[] original) throws IOException {
            Objects.requireNonNull(original, "asset bytes");
            DataFixTypes type = savedDataType(relativePath);
            if (type == null) {
                return original;
            }
            NbtCompound decoded = tryReadSavedData(original);
            if (decoded == null && isCurrent(fallbackVersion)) {
                // The session claims current data: opaque non-NBT bytes stay verbatim, never
                // decoded. Any decodable file still goes through the version check below.
                return original;
            }
            if (decoded == null) {
                throw new IOException("the saved-data file " + relativePath + " of " + sourceMap
                        + " is not readable gzip NBT; it owes an upgrade and cannot be passed"
                        + " through safely");
            }
            int version = declaredVersion(decoded, "saved data " + relativePath + " of " + sourceMap);
            if (!decoded.contains("DataVersion") && isCurrent(version)) {
                // Vanilla saved data only carries a top-level DataVersion since 1.9+: a current
                // fallback beside a missing tag means a current file. Files that declare an older
                // version, or owe an upgrade, pass through the fixer below.
                return original;
            }
            requireSupportedVersion(version, "saved data " + relativePath + " of " + sourceMap);
            if (isCurrent(version)) {
                return original;
            }
            NbtCompound upgraded = type.update(fixer(), decoded, version, targetVersion());
            NbtHelper.putDataVersion(upgraded, targetVersion());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.writeCompressed(upgraded, out);
            byte[] bytes = out.toByteArray();
            noteUpgrade(type.name(), version);
            rememberAsset(relativePath, bytes);
            return bytes;
        }

        /**
         * Upgrades the template's {@code metadata.nbt} document. The metadata's own
         * {@code DataVersion} is validated first — future or unversioned metadata is rejected
         * before content is trusted — then normalized to the target. A {@code Properties}
         * compound holding a carried level.dat inner {@code Data} is upgraded through
         * {@link #level} on its own version, so a metadata header claiming the current version
         * never hides an older payload inside Properties. {@code MapVariables},
         * {@code MapConfiguration}, {@code MapEnhancements}, {@code GameSettings},
         * {@code DimensionOptions} and every unknown key pass through verbatim.
         *
         * <p>The stale {@code ImportDiagnostics} report is dropped from the returned copy: the
         * scan it cached described the pre-upgrade bytes and the caller re-inspects the result.
         * {@code SharedAssets} rows whose {@code targetRelativePath} this session rewrote get
         * their {@code sha256}/{@code size} refreshed to the written bytes so
         * {@link MapBundleAssets#validate} keeps matching the archive.
         *
         * <p>A fully current, unmigrated input returns an equal copy and leaves
         * {@link #changed()} false — the same-id byte-identical install path keeps working.
         */
        public NbtCompound metadata(NbtCompound metadata) throws IOException {
            Objects.requireNonNull(metadata, "metadata");
            int sourceVersion = metadata.getInt("DataVersion");
            requireSupportedVersion(sourceVersion, "template metadata of " + sourceMap);
            NbtCompound out = metadata.copy();
            NbtCompound properties = out.getCompound("Properties");
            // Properties may be a small fragment (e.g. world border), not a carried level.dat.
            if (properties.contains("DataVersion") || properties.getCompound("Version").contains("Id")) {
                NbtCompound upgraded = level(properties);
                if (upgraded != properties) out.put("Properties", upgraded);
            }
            if (!isCurrent(sourceVersion)) {
                out.putInt("DataVersion", targetVersion());
                noteUpgrade("METADATA", sourceVersion);
            }
            if (changed()) out.remove("ImportDiagnostics");
            refreshSharedAssetRows(out);
            return out;
        }

        /** Whether this session actually migrated anything; drives the caller's DataUpgrades tag. */
        public boolean changed() {
            return upgradedRecords > 0;
        }

        /**
         * Bounded audit of what this session rewrote: {@code TargetDataVersion}, the migrated
         * {@code UpgradedRecords} total, a {@code ByType} compound of per-fixer-type counts, the
         * observed {@code LowestSourceVersion}/{@code HighestSourceVersion} and how many records
         * relied on the session fallback ({@code FallbackRecords}). Only meaningful — and only
         * attached by callers — when {@link #changed()} is true; an untouched session reports a
         * near-empty document rather than fabricating a migration.
         */
        public NbtCompound report() {
            NbtCompound report = new NbtCompound();
            report.putInt("TargetDataVersion", targetVersion());
            if (upgradedRecords == 0) {
                return report;
            }
            report.putInt("UpgradedRecords", upgradedRecords);
            NbtCompound types = new NbtCompound();
            for (Map.Entry<String, Integer> entry : byType.entrySet()) {
                types.putInt(entry.getKey(), entry.getValue());
            }
            report.put("ByType", types);
            if (lowestSource != Integer.MAX_VALUE) {
                report.putInt("LowestSourceVersion", lowestSource);
                report.putInt("HighestSourceVersion", highestSource);
            }
            if (fallbackUses > 0) {
                report.putInt("FallbackRecords", fallbackUses);
            }
            return report;
        }

        // -----------------------------------------------------------------------------------------
        // Internals
        // -----------------------------------------------------------------------------------------

        /** Lazy fixer: plain-JVM fixtures at the current version must never boot the schemas. */
        private DataFixer fixer() {
            DataFixer resolved = fixer;
            if (resolved == null) {
                resolved = Schemas.getFixer();
                fixer = resolved;
            }
            return resolved;
        }

        /** The record's own DataVersion, or the session fallback when the tag is absent. */
        private int declaredVersion(NbtCompound tag, String context) throws IOException {
            if (tag.contains("DataVersion")) {
                return tag.getInt("DataVersion");
            }
            if (fallbackVersion > 0) {
                fallbackUses++;
                return fallbackVersion;
            }
            throw new IOException(context + " carries no DataVersion tag and no trustworthy"
                    + " fallback version was declared for " + sourceMap);
        }

        private static @Nullable DataFixTypes channelType(String channel) throws IOException {
            switch (channel) {
                case "region" -> { return DataFixTypes.CHUNK; }
                case "entities" -> { return DataFixTypes.ENTITY_CHUNK; }
                case "poi" -> { return DataFixTypes.POI_CHUNK; }
                default -> throw new IOException("unknown native channel " + channel);
            }
        }

        /**
         * The vanilla {@link VersionedChunkStorage#updateChunkNbt} pipeline for terrain, minus
         * the live-world pieces an import cannot supply. Chunks written before the 1.13 feature
         * boundary are first brought to it; when that result still flags legacy structure data,
         * rebuilding the references would need the source world's structure persistent-state
         * files — never present in an import — so the record is refused explicitly instead of
         * dropping the structures.
         */
        private NbtCompound upgradeTerrain(NbtCompound upgraded, int version, String context)
                throws IOException {
            if (version < VersionedChunkStorage.FEATURE_UPDATING_VERSION) {
                upgraded = DataFixTypes.CHUNK.update(fixer(), upgraded, version,
                        VersionedChunkStorage.FEATURE_UPDATING_VERSION);
                if (upgraded.getCompound("Level").getBoolean("hasLegacyStructureData")
                        || upgraded.getBoolean("hasLegacyStructureData")) {
                    throw new IOException(context + " of " + sourceMap + " relies on the legacy"
                            + " structure references its original world kept as persistent state;"
                            + " those files were never part of this input, so the structures"
                            + " cannot be reconstructed here and the record is kept untouched"
                            + " (re-import from a world first opened by Minecraft 1.13 or newer)");
                }
                version = VersionedChunkStorage.FEATURE_UPDATING_VERSION;
            }
            VersionedChunkStorage.saveContextToNbt(upgraded, sourceDimensionKey(),
                    Optional.<RegistryKey<MapCodec<? extends ChunkGenerator>>>empty());
            upgraded = DataFixTypes.CHUNK.update(fixer(), upgraded, version);
            upgraded.remove("__context");
            return upgraded;
        }

        private RegistryKey<World> sourceDimensionKey() {
            return RegistryKey.of(RegistryKeys.WORLD, sourceMap);
        }

        private void noteUpgrade(String typeName, int sourceVersion) {
            upgradedRecords++;
            byType.merge(typeName, 1, Integer::sum);
            if (sourceVersion > 0) {
                lowestSource = Math.min(lowestSource, sourceVersion);
                highestSource = Math.max(highestSource, sourceVersion);
            }
        }

        /**
         * The vanilla saved-data type behind a {@code data/…} relative path, or null for every
         * name the data fixer does not own — those files ride through byte-identical.
         */
        private static @Nullable DataFixTypes savedDataType(String relativePath) {
            String path = relativePath.replace('\\', '/');
            String name = path;
            int slash = name.lastIndexOf('/');
            if (slash >= 0) name = name.substring(slash + 1);
            if (!name.endsWith(".dat")) {
                return null;
            }
            String base = name.substring(0, name.length() - ".dat".length());
            if (base.equals("idcounts")) {
                return DataFixTypes.SAVED_DATA_MAP_INDEX;
            }
            if (base.startsWith("map_")) {
                return DataFixTypes.SAVED_DATA_MAP_DATA;
            }
            if (base.equals("raids") || base.startsWith("raids_")) {
                return DataFixTypes.SAVED_DATA_RAIDS;
            }
            if (base.equals("scoreboard")) {
                return DataFixTypes.SAVED_DATA_SCOREBOARD;
            }
            if (base.equals("command_storage") || base.startsWith("command_storage_")) {
                return DataFixTypes.SAVED_DATA_COMMAND_STORAGE;
            }
            if (base.equals("forcedchunks")) {
                return DataFixTypes.SAVED_DATA_FORCED_CHUNKS;
            }
            if (base.equals("random_sequences")) {
                return DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES;
            }
            if (base.equals("structures")) {
                return DataFixTypes.SAVED_DATA_STRUCTURE_FEATURE_INDICES;
            }
            return null;
        }

        /**
         * Reads {@code original} as a gzip-compressed NBT compound, tolerating the plain
         * uncompressed form some tools emit; null when the bytes are neither.
         */
        private static @Nullable NbtCompound tryReadSavedData(byte[] original) {
            try {
                if (original.length >= 2 && (original[0] & 0xFF) == 0x1F && (original[1] & 0xFF) == 0x8B) {
                    return NbtIo.readCompressed(new ByteArrayInputStream(original),
                            NbtSizeTracker.ofUnlimitedBytes());
                }
                try (java.io.DataInputStream input =
                        new java.io.DataInputStream(new ByteArrayInputStream(original))) {
                    return NbtIo.readCompound(input, NbtSizeTracker.ofUnlimitedBytes());
                }
            } catch (IOException | RuntimeException failure) {
                return null;
            }
        }

        private void rememberAsset(String relativePath, byte[] bytes) {
            if (assetDigests.size() >= MAX_REWRITTEN_ASSETS && !assetDigests.containsKey(relativePath)) {
                SparkDLC.LOGGER.warn("more than {} upgraded saved-data files in {}; shared-asset"
                        + " digest refresh keeps only the first {} (row hashes are still exact for"
                        + " those)", MAX_REWRITTEN_ASSETS, sourceMap, MAX_REWRITTEN_ASSETS);
                return;
            }
            assetDigests.put(relativePath, sha256Hex(bytes));
            assetSizes.put(relativePath, (long) bytes.length);
        }

        /**
         * Rewrites {@code SharedAssets} provenance rows of the metadata copy to match the bytes
         * this session actually rewrote, so downstream validation never compares the fresh
         * content against the pre-upgrade digest.
         */
        private void refreshSharedAssetRows(NbtCompound out) {
            if (assetDigests.isEmpty()) {
                return;
            }
            var rows = out.getList("SharedAssets", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < rows.size(); i++) {
                NbtCompound row = rows.getCompound(i);
                String target = row.getString("targetRelativePath");
                String digest = assetDigests.get(target);
                if (digest == null) {
                    continue;
                }
                row.putString("sha256", digest);
                Long size = assetSizes.get(target);
                if (size != null) {
                    row.putLong("size", size);
                }
            }
        }
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is a required JRE algorithm", impossible);
        }
    }
}
