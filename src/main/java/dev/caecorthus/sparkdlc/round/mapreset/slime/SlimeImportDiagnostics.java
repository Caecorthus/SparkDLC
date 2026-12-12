package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.mapedit.MapGameplaySupport;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import net.minecraft.world.biome.Biome;
import org.jetbrains.annotations.Nullable;

/**
 * Read-only compatibility inspection of one template archive before it is imported.
 * Runs on the background import IO thread: it never opens a ServerWorld, never triggers
 * native chunk or entity loading and never writes anything. Entries are streamed one at
 * a time through {@link SlimeTemplateStore.Archive#read} — which already verifies every
 * entry against its indexed CRC-32 — and discarded immediately after scanning; the
 * archive itself is never retained or closed here (ownership stays with the caller),
 * so its bytes survive untouched exactly as the "keep the input as-is" contract demands.
 *
 * <p>Known legacy TMM rules are applied to detached decoded entries before inspection, exactly as the native
 * copy reader applies them on load. The source bytes stay unchanged; the report carries an automatic
 * adaptation audit and lists only unresolved compatibility problems.
 *
 * <p>The report is an NBT compound because it travels straight into the UI:
 * {@code checked=true}, {@code blocking} whether any compatibility problem was found,
 * {@code revision} the archive revision token, {@code issues} a list of compounds with
 * {@code kind}/{@code id}/{@code count}/{@code samples}/{@code detail}, and {@code omitted}
 * counting how many distinct problem types stayed unreported because the bounded type
 * budget ({@value #MAX_ISSUE_TYPES}) ran out. Blocking never lies about truncation:
 * truncated types still exist, so the archive stays blocked even when they no longer
 * appear in the list.
 *
 * <p>Problem kinds: {@code missing_block} (unregistered/unparseable block id in a
 * palette), {@code invalid_block_property} (unknown property name or value), both of
 * which vanilla's codec would refuse and silently substitute with air;
 * {@code invalid_block_data} (packed block-state storage that structurally fails or
 * carries out-of-range palette indices); {@code missing_block_entity} /
 * {@code invalid_block_entity} (unknown block entity type, or one that cannot live on
 * the block actually stored at its position — vanilla drops those with a log line);
 * {@code missing_entity} (unknown entity type, recursing through passenger trees with
 * the same player-skipping semantics as the import filter); {@code missing_biome}
 * (biome palette id absent from the server's dynamic biome registry).
 *
 * <p>Occurrences are real: packed long data is decoded with the vanilla 1.21.1 layout
 * — entries never straddle longs, the bit width is max(4, ceilLog2(palette size)) and
 * the cell order is (y<<8)|(z<<4)|x, the exact order vanilla's PaletteProvider computes
 * (verified against bytecode and the sremap conversion probe) — so counts and the
 * world coordinates in {@code samples} are the true number of stored blocks, not a
 * palette-listing guess. A single-entry palette without data means all 4096 cells.
 * Counts for {@code invalid_block_data} count the cells that cannot be decoded or
 * reference beyond the palette; a structurally wrong array length invalidates the
 * whole section (vanilla's strict length check), so it counts 4096 affected cells.
 */
public final class SlimeImportDiagnostics {

    public static final String KIND_MISSING_BLOCK = "missing_block";
    public static final String KIND_INVALID_BLOCK_PROPERTY = "invalid_block_property";
    public static final String KIND_MISSING_BLOCK_ENTITY = "missing_block_entity";
    public static final String KIND_INVALID_BLOCK_ENTITY = "invalid_block_entity";
    public static final String KIND_MISSING_ENTITY = "missing_entity";
    public static final String KIND_MISSING_BIOME = "missing_biome";
    public static final String KIND_INVALID_BLOCK_DATA = "invalid_block_data";

    /** Anomaly kind for vanilla's own pending-block-entity marker: the bare id {@code DUMMY}. */
    public static final String ANOMALY_PENDING_BLOCK_ENTITY = "pending_block_entity";
    /** Vanilla compares the raw id string exactly; a namespaced spelling never matches. */
    private static final String VANILLA_PENDING_BLOCK_ENTITY_ID = "DUMMY";

    /** Distinct (kind, id) problem types ever reported; beyond that only the type count is kept. */
    public static final int MAX_ISSUE_TYPES = 128;
    /** Sample positions or entry paths retained per issue type. */
    public static final int MAX_SAMPLES_PER_ISSUE = 3;
    /** Distinct property problems spelled out in one issue's detail before the remainder is elided. */
    private static final int MAX_DETAIL_PARTS = 3;
    /**
     * Most distinct palette entries whose registry resolution is reused within one scan. Real
     * sections repeat the same few entries thousands of times, so one scan resolves each distinct
     * entry once; the bound keeps a hostile archive of all-unique entries from growing the map
     * without limit.
     */
    private static final int MAX_PALETTE_RESOLUTION_CACHE = 4096;

    private static final int SECTION_CELLS = 4096;
    private static final String ENTITY_PLAYER_ID = "minecraft:player";

    private SlimeImportDiagnostics() {
    }

    /**
     * Inspects every entry of {@code archive} for content the running server could not load,
     * without mutating anything. Safe to call from the background import IO thread; never call
     * it from the server thread of a large template without measuring first — it reads the
     * whole archive once.
     *
     * @param archive    the template to inspect; stays open and byte-identical afterwards
     * @param registries the server's dynamic registry manager, used for biome palette checks
     */
    public static NbtCompound inspect(SlimeTemplateStore.Archive archive,
            net.minecraft.registry.DynamicRegistryManager registries) throws IOException {
        IssueSink sink = new IssueSink();
        IssueSink anomalies = new IssueSink();
        ScanStats stats = new ScanStats();
        var gameplay = new MapGameplaySupport();
        SlimeLegacyCompatibility.Automatic adaptation = new SlimeLegacyCompatibility.Automatic();
        Optional<Registry<Biome>> biomes = registries.getOptional(RegistryKeys.BIOME);
        List<String> entries = new ArrayList<>(archive.entries());
        entries.sort(null);
        for (String entry : entries) {
            // Every entry is read regardless of shape: this is what hash-verifies the whole
            // container end to end, and it is the only thing this scan ever does with bytes it
            // does not understand — unknown payloads are preserved by the archive, untouched.
            byte[] bytes = archive.read(entry);
            int[] chunk = parseChunkEntry("region", entry);
            if (chunk != null) {
                NbtCompound decoded = SlimeNbt.decode(bytes);
                adaptation.apply(entry, decoded);
                scanRegionChunk(sink, anomalies, stats, gameplay, entry, chunk[0], chunk[1], decoded, biomes);
                continue;
            }
            chunk = parseChunkEntry("entities", entry);
            if (chunk != null) {
                NbtCompound decoded = SlimeNbt.decode(bytes);
                adaptation.apply(entry, decoded);
                scanEntityChunk(sink, entry, decoded);
            }
        }
        NbtCompound report = sink.toReport(archive.revision());
        report.put("anomalies", anomalies.toIssueList());
        report.put("scanStats", stats.toNbt());
        NbtCompound audit = adaptation.report(archive.revision());
        if (audit.getBoolean("changed")) report.put("adaptation", audit);
        report.put("gameplaySupport", gameplay.report());
        return report;
    }

    // ---------------------------------------------------------------------------------------------
    // Region channel: block palettes, packed storage, block entities, biome palettes
    // ---------------------------------------------------------------------------------------------

    private static void scanRegionChunk(IssueSink sink, IssueSink anomalies, ScanStats stats, MapGameplaySupport gameplay,
            String entry, int chunkX, int chunkZ,
            NbtCompound chunk, Optional<Registry<Biome>> biomeRegistry) {
        Map<Integer, SectionScan> sections = new LinkedHashMap<>();
        NbtList sectionList = chunk.getList("sections", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < sectionList.size(); i++) {
            NbtCompound sectionTag = sectionList.getCompound(i);
            int sectionY = sectionTag.getByte("Y");
            SectionScan scan = new SectionScan(sectionY);
            sections.put(sectionY, scan);
            if (!sectionTag.contains("block_states", NbtElement.COMPOUND_TYPE)) {
                // A section without block_states is all-air in vanilla; no incompatibility.
                scan.missingBlockStates = true;
            } else {
                scanBlockStates(sink, stats, gameplay, entry, chunkX, chunkZ, scan,
                        sectionTag.getCompound("block_states"));
            }
            scanBiomes(sink, entry, sectionTag, biomeRegistry);
        }
        scanBlockEntities(sink, anomalies, gameplay, chunk, sections);
    }

    /**
     * One palette entry's registry resolution, reused across every section of the scan. The
     * registry cannot change underneath one inspection, and palette entries repeat thousands of
     * times across a real map, so identical NBT shares one resolution.
     */
    private static PaletteResolution resolvePaletteEntryCached(NbtCompound entryTag,
            Map<NbtCompound, PaletteResolution> cache, ScanStats stats, MapGameplaySupport gameplay) {
        PaletteResolution cached = cache.get(entryTag);
        if (cached != null) {
            stats.paletteCacheHits++;
            return cached;
        }
        PaletteResolution resolved = resolvePaletteEntry(entryTag);
        gameplay.inspectBlock(resolved.normalizedId);
        if (cache.size() < MAX_PALETTE_RESOLUTION_CACHE) {
            cache.put(entryTag, resolved);
        }
        return resolved;
    }

    private static void scanBlockStates(IssueSink sink, ScanStats stats, MapGameplaySupport gameplay, String entry, int chunkX, int chunkZ,
            SectionScan scan, NbtCompound blockStates) {
        NbtList paletteTag = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
        int paletteSize = paletteTag.size();
        stats.sectionsScanned++;
        scan.palette = new PaletteResolution[paletteSize];
        for (int i = 0; i < paletteSize; i++) {
            scan.palette[i] = resolvePaletteEntryCached(paletteTag.getCompound(i), stats.paletteCache, stats, gameplay);
        }

        long[] data = null;
        scan.singleWithoutData = paletteSize == 1
                && !blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE);
        if (paletteSize == 0) {
            scan.structurallyBroken = "block_states carries an empty palette; vanilla reads nothing";
            scan.structuralAffected = SECTION_CELLS;
        } else if (!scan.singleWithoutData) {
            scan.bits = bitsFor(paletteSize);
            scan.perLong = Math.max(1, 64 / scan.bits);
            int expected = (SECTION_CELLS + scan.perLong - 1) / scan.perLong;
            if (!blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE)) {
                scan.structurallyBroken = "block_states data is missing for a palette of " + paletteSize;
                scan.structuralAffected = SECTION_CELLS;
            } else {
                data = blockStates.getLongArray("data");
                scan.data = data;
                if (data.length != expected) {
                    scan.structurallyBroken = "packed data has " + data.length + " longs, vanilla requires exactly "
                            + expected + " for " + scan.bits + "-bit cells";
                    scan.structuralAffected = SECTION_CELLS;
                }
            }
        }

        // Per-cell scan: counts per palette index plus the first few positions each, so the
        // report quotes true occurrences instead of guessing from palette presence.
        long[] counts = new long[Math.max(paletteSize, 1)];
        int[] sampleCells = new int[Math.max(paletteSize, 1) * MAX_SAMPLES_PER_ISSUE];
        java.util.Arrays.fill(sampleCells, -1);
        int[] sampleCount = new int[Math.max(paletteSize, 1)];
        long undecodable = 0;
        long outOfRange = 0;
        int[] defectCells = new int[MAX_SAMPLES_PER_ISSUE];
        java.util.Arrays.fill(defectCells, -1);
        int defectCount = 0;

        if (scan.singleWithoutData) {
            // Every cell holds the one palette entry: decoding 4096 identical indices proves
            // nothing the palette itself does not already state. The count is the full section,
            // the samples the first cells in scan order — bit-identical to what the per-cell
            // walk produced, without the walk.
            stats.singlePaletteSections++;
            counts[0] = SECTION_CELLS;
            int samples = Math.min(MAX_SAMPLES_PER_ISSUE, SECTION_CELLS);
            for (int cell = 0; cell < samples; cell++) {
                sampleCells[cell] = cell;
            }
            sampleCount[0] = samples;
        } else {
            stats.cellsDecoded += SECTION_CELLS;
            for (int cell = 0; cell < SECTION_CELLS; cell++) {
                int index = cellIndex(scan, cell);
                if (index < 0) {
                    undecodable++;
                    defectCount = noteCell(defectCells, defectCount, cell);
                    continue;
                }
                if (index >= paletteSize) {
                    outOfRange++;
                    defectCount = noteCell(defectCells, defectCount, cell);
                    continue;
                }
                counts[index]++;
                if (sampleCount[index] < MAX_SAMPLES_PER_ISSUE) {
                    sampleCells[index * MAX_SAMPLES_PER_ISSUE + sampleCount[index]] = cell;
                    sampleCount[index]++;
                }
            }
        }

        // Structural array-length breakage is counted over the cells the lenient scan additionally
        // failed on; a truncated array already surfaces those cells as undecodable, and an excess
        // or missing array (which vanilla rejects wholesale) surfaces all 4096.
        long invalidDataCount = scan.structurallyBroken != null
                ? Math.max(scan.structuralAffected, undecodable + outOfRange)
                : undecodable + outOfRange;
        if (scan.structurallyBroken != null) {
            reportPositions(sink, KIND_INVALID_BLOCK_DATA, entry, invalidDataCount,
                    firstDefectCells(scan, defectCells), entry, chunkX, chunkZ, scan.sectionY, scan.structurallyBroken);
        } else if (invalidDataCount > 0) {
            reportPositions(sink, KIND_INVALID_BLOCK_DATA, entry, invalidDataCount,
                    firstDefectCells(scan, defectCells), entry, chunkX, chunkZ, scan.sectionY,
                    "packed data references outside the palette or runs out early");
        }

        for (int i = 0; i < paletteSize; i++) {
            PaletteResolution resolution = scan.palette[i];
            if (counts[i] == 0) continue;
            int[] cells = firstCells(sampleCells, i, sampleCount[i]);
            if (!resolution.registered) {
                reportPositions(sink, KIND_MISSING_BLOCK, resolution.normalizedId, counts[i], cells,
                        entry, chunkX, chunkZ, scan.sectionY, null);
            } else if (!resolution.invalidDetails.isEmpty()) {
                String detail = joinDetails(resolution.invalidDetails);
                reportPositions(sink, KIND_INVALID_BLOCK_PROPERTY, resolution.normalizedId, counts[i], cells,
                        entry, chunkX, chunkZ, scan.sectionY, detail);
            }
        }
    }

    /**
     * Decodes the palette index stored for {@code cell}, or -1 when no data can answer it.
     * Wrong-length arrays are rejected wholesale by vanilla; this lenient reader still decodes
     * what fits so palette problems on decodable cells surface alongside the structural one.
     */
    private static int cellIndex(SectionScan scan, int cell) {
        if (scan.singleWithoutData) return 0;
        if (scan.data == null) return -1;
        int longIndex = cell / scan.perLong;
        if (longIndex >= scan.data.length) return -1;
        int offset = (cell % scan.perLong) * scan.bits;
        long mask = (1L << scan.bits) - 1;
        return (int) ((scan.data[longIndex] >>> offset) & mask);
    }

    private static int[] firstDefectCells(SectionScan scan, int[] defectCells) {
        int count = 0;
        for (int cell : defectCells) if (cell >= 0) count++;
        if (count == 0) {
            // Structural failure with no per-cell detail: point at the section origin.
            return new int[]{0};
        }
        int[] out = new int[count];
        System.arraycopy(defectCells, 0, out, 0, count);
        return out;
    }

    private static int[] firstCells(int[] sampleCells, int index, int count) {
        int[] out = new int[count];
        System.arraycopy(sampleCells, index * MAX_SAMPLES_PER_ISSUE, out, 0, count);
        return out;
    }

    private static int noteCell(int[] defectCells, int defectCount, int cell) {
        if (defectCount < MAX_SAMPLES_PER_ISSUE) {
            defectCells[defectCount] = cell;
            return defectCount + 1;
        }
        return defectCount;
    }

    private static void reportPositions(IssueSink sink, String kind, String id, long count, int[] cells,
            String entry, int chunkX, int chunkZ, int sectionY, @Nullable String detail) {
        List<String> samples = new ArrayList<>(cells.length);
        for (int cell : cells) {
            if (cell < 0) continue;
            int x = cell & 15;
            int z = (cell >> 4) & 15;
            int y = (cell >> 8) & 15;
            samples.add((chunkX * 16 + x) + "," + (sectionY * 16 + y) + "," + (chunkZ * 16 + z));
            if (samples.size() >= MAX_SAMPLES_PER_ISSUE) break;
        }
        if (samples.isEmpty()) {
            samples.add(entry);
        }
        sink.report(kind, id, count, samples, detail);
    }

    /** Resolves one palette entry against the block registry, with full property validation. */
    private static PaletteResolution resolvePaletteEntry(NbtCompound entry) {
        String raw = entry.getString("Name");
        String normalized = normalizeId(raw);
        PaletteResolution resolution = new PaletteResolution(normalized);
        Identifier identifier = Identifier.tryParse(normalized);
        Block block = identifier == null ? null : Registries.BLOCK.getOrEmpty(identifier).orElse(null);
        if (block == null) {
            resolution.registered = false;
            return resolution;
        }
        resolution.state = block.getDefaultState();
        if (!entry.contains("Properties", NbtElement.COMPOUND_TYPE)) {
            return resolution;
        }
        StateManager<Block, BlockState> manager = block.getStateManager();
        NbtCompound properties = entry.getCompound("Properties");
        for (String key : properties.getKeys()) {
            Property<?> property = manager.getProperty(key);
            if (property == null) {
                resolution.invalidDetails.add("unknown property " + key);
                continue;
            }
            String value = properties.getString(key);
            Optional<? extends Comparable<?>> parsed = property.parse(value);
            if (parsed.isEmpty()) {
                resolution.invalidDetails.add("invalid value " + key + "=" + value);
                continue;
            }
            resolution.state = applyProperty(resolution.state, property, parsed.get());
        }
        return resolution;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState applyProperty(BlockState state, Property property, Object value) {
        return state.with(property, (Comparable) value);
    }

    private static String joinDetails(List<String> details) {
        StringBuilder out = new StringBuilder();
        int shown = Math.min(details.size(), MAX_DETAIL_PARTS);
        for (int i = 0; i < shown; i++) {
            if (i > 0) out.append("; ");
            out.append(details.get(i));
        }
        if (details.size() > shown) {
            out.append("; +").append(details.size() - shown).append(" more");
        }
        return out.toString();
    }

    private static void scanBiomes(IssueSink sink, String entry, NbtCompound sectionTag,
            Optional<Registry<Biome>> biomeRegistry) {
        if (biomeRegistry.isEmpty()) return;
        if (!sectionTag.contains("biomes", NbtElement.COMPOUND_TYPE)) return;
        NbtList palette = sectionTag.getCompound("biomes").getList("palette", NbtElement.STRING_TYPE);
        for (int i = 0; i < palette.size(); i++) {
            String raw = palette.getString(i);
            String normalized = normalizeId(raw);
            Identifier identifier = Identifier.tryParse(normalized);
            boolean present = identifier != null && biomeRegistry.get().containsId(identifier);
            if (!present) {
                sink.report(KIND_MISSING_BIOME, normalized, 1, List.of(entry), null);
            }
        }
    }

    private static void scanBlockEntities(IssueSink sink, IssueSink anomalies, MapGameplaySupport gameplay,
            NbtCompound chunk, Map<Integer, SectionScan> sections) {
        NbtList list = chunk.getList("block_entities", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound tag = list.getCompound(i);
            int x = tag.getInt("x");
            int y = tag.getInt("y");
            int z = tag.getInt("z");
            String position = x + "," + y + "," + z;
            String rawId = tag.getString("id");
            gameplay.inspectBlockEntity(rawId, tag);
            // Vanilla's own pending marker: WorldChunk.loadBlockEntity special-cases the bare
            // string "DUMMY" before any registry lookup. On a block-entity block it materializes
            // a fresh block entity and discards the stored payload (the MC-237493 trade); anywhere
            // else it logs one line and drops the record. Neither outcome ever errors the load,
            // so a DUMMY record is an anomaly — never a missing mod, and the original bytes stay
            // exactly as stored. Only the bare string matches: a namespaced or differently-cased
            // spelling is an ordinary unknown id.
            if (VANILLA_PENDING_BLOCK_ENTITY_ID.equals(rawId)) {
                BlockState state = stateAt(sections, x, y, z);
                String detail;
                if (state == null) {
                    detail = "the packed data cannot resolve this position; vanilla would decide on the live world";
                } else if (state.hasBlockEntity()) {
                    detail = "vanilla materializes a fresh " + Registries.BLOCK.getId(state.getBlock())
                            + " block entity here and discards the stored payload";
                } else {
                    detail = "no block-entity block is stored at this position ("
                            + Registries.BLOCK.getId(state.getBlock()) + "); vanilla drops the record with one log line";
                }
                anomalies.report(ANOMALY_PENDING_BLOCK_ENTITY, VANILLA_PENDING_BLOCK_ENTITY_ID, 1,
                        List.of(position), detail);
                continue;
            }
            String normalized = normalizeId(rawId);
            Identifier identifier = Identifier.tryParse(normalized);
            BlockEntityType<?> type = identifier == null
                    ? null
                    : Registries.BLOCK_ENTITY_TYPE.getOrEmpty(identifier).orElse(null);
            if (type == null) {
                sink.report(KIND_MISSING_BLOCK_ENTITY, normalized, 1, List.of(position), null);
                continue;
            }
            // Vanilla drops a block entity whose type cannot live on the block at its position
            // (BlockEntity.validateSupports logs and discards). Resolve that state through the
            // same lenient decoder the palette scan used; a structurally unresolvable position
            // is skipped honestly instead of guessing.
            BlockState state = stateAt(sections, x, y, z);
            if (state != null && !type.supports(state)) {
                Identifier stateId = Registries.BLOCK.getId(state.getBlock());
                sink.report(KIND_INVALID_BLOCK_ENTITY, normalized, 1, List.of(position),
                        "type does not support the stored block " + stateId);
            }
        }
    }

    /**
     * The block state stored at one world position, or null when the packed data cannot answer
     * it. Sections absent from the chunk (or without block_states) are all-air, mirroring how
     * vanilla materializes missing sections into air containers.
     */
    private static @Nullable BlockState stateAt(Map<Integer, SectionScan> sections, int x, int y, int z) {
        SectionScan scan = sections.get(y >> 4);
        if (scan == null || scan.missingBlockStates || scan.palette == null) {
            return Blocks.AIR.getDefaultState();
        }
        if (scan.palette.length == 0) {
            return null; // empty palette: nothing can answer
        }
        int localX = x & 15;
        int localY = y & 15;
        int localZ = z & 15;
        // Vanilla's PaletteProvider packs cells as (y<<8)|(z<<4)|x, y outermost, x fastest.
        int cell = localX | (localZ << 4) | (localY << 8);
        int index = cellIndex(scan, cell);
        if (index < 0 || index >= scan.palette.length) return null;
        PaletteResolution resolution = scan.palette[index];
        // An unknown source block has its own missing-ID finding; its placeholder is not evidence of stored air.
        return resolution.registered ? resolution.state : null;
    }

    // ---------------------------------------------------------------------------------------------
    // Entities channel: recursive entity type checks with the import's player-skipping semantics
    // ---------------------------------------------------------------------------------------------

    private static void scanEntityChunk(IssueSink sink, String entry, NbtCompound chunk) {
        NbtList entities = chunk.getList("Entities", NbtElement.COMPOUND_TYPE);
        // Iterative walk instead of recursion: passenger depth in a hostile archive must never
        // decide whether the JVM stack survives the scan.
        List<NbtCompound> pending = new ArrayList<>();
        for (int i = 0; i < entities.size(); i++) {
            NbtCompound entity = entities.getCompound(i);
            if (!isPlayerTree(entity)) pending.add(entity);
        }
        while (!pending.isEmpty()) {
            NbtCompound entity = pending.remove(pending.size() - 1);
            String rawId = entity.getString("id");
            String normalized = normalizeId(rawId);
            Identifier identifier = Identifier.tryParse(normalized);
            EntityType<?> type = identifier == null
                    ? null
                    : Registries.ENTITY_TYPE.getOrEmpty(identifier).orElse(null);
            if (type == null) {
                sink.report(KIND_MISSING_ENTITY, normalized, 1, List.of(entityPosition(entity, entry)), null);
            }
            NbtList passengers = entity.getList("Passengers", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < passengers.size(); i++) {
                NbtCompound passenger = passengers.getCompound(i);
                if (!isPlayerTree(passenger)) pending.add(passenger);
            }
        }
    }

    /** Same player-filter contract as the import path: a player id drops the whole subtree. */
    private static boolean isPlayerTree(NbtCompound entity) {
        return ENTITY_PLAYER_ID.equals(entity.getString("id"));
    }

    /** The entity's stored position when it is a clean double triple, the entry path otherwise. */
    private static String entityPosition(NbtCompound entity, String entry) {
        if (entity.contains("Pos", NbtElement.LIST_TYPE)) {
            NbtList pos = entity.getList("Pos", NbtElement.DOUBLE_TYPE);
            if (pos.size() == 3) {
                return coordinate(pos.getDouble(0)) + "," + coordinate(pos.getDouble(1)) + "," + coordinate(pos.getDouble(2));
            }
        }
        return entry;
    }

    private static String coordinate(double value) {
        long whole = (long) value;
        return value == whole ? Long.toString(whole) : Double.toString(value);
    }

    // ---------------------------------------------------------------------------------------------
    // Shared helpers
    // ---------------------------------------------------------------------------------------------

    /** Chunk entries are {@code <channel>/<x>.<z>.nbt}; anything else parses to null. */
    private static int @Nullable [] parseChunkEntry(String channel, String entryName) {
        String prefix = channel + "/";
        if (!entryName.startsWith(prefix) || !entryName.endsWith(".nbt")) {
            return null;
        }
        String body = entryName.substring(prefix.length(), entryName.length() - ".nbt".length());
        int dot = body.indexOf('.');
        if (dot <= 0 || dot == body.length() - 1) {
            return null;
        }
        try {
            return new int[]{Integer.parseInt(body.substring(0, dot)), Integer.parseInt(body.substring(dot + 1))};
        } catch (NumberFormatException notChunk) {
            return null;
        }
    }

    /** Bare names are vanilla identifiers, like every vanilla registry lookup treats them. */
    private static String normalizeId(String id) {
        return id.indexOf(':') >= 0 ? id : "minecraft:" + id;
    }

    private static int bitsFor(int paletteSize) {
        if (paletteSize <= 1) return 1;
        return Math.max(4, 32 - Integer.numberOfLeadingZeros(Math.max(1, paletteSize - 1)));
    }

    /** One section's block-state scan, reused when block entities resolve the block under them. */
    private static final class SectionScan {
        final int sectionY;
        PaletteResolution[] palette;
        long[] data;
        int bits;
        int perLong;
        boolean singleWithoutData;
        boolean missingBlockStates;
        @Nullable String structurallyBroken;
        long structuralAffected;

        SectionScan(int sectionY) {
            this.sectionY = sectionY;
        }
    }

    /** One palette entry's verdict: registered or not, the best-effort state, property problems. */
    private static final class PaletteResolution {
        final String normalizedId;
        boolean registered = true;
        BlockState state = Blocks.AIR.getDefaultState();
        final List<String> invalidDetails = new ArrayList<>();

        PaletteResolution(String normalizedId) {
            this.normalizedId = normalizedId;
        }
    }

    /** Aggregates occurrences per (kind, id), bounded in both type count and samples per type. */
    private static final class IssueSink {
        /** Cap on the deduplicated omitted-type keys; past it the count becomes a lower bound. */
        static final int MAX_OMITTED_TYPES = 4096;

        private final Map<String, IssueAggregate> issues = new LinkedHashMap<>();
        private final LinkedHashSet<String> omittedTypes = new LinkedHashSet<>();
        private boolean omittedAtLeast;

        void report(String kind, String id, long count, List<String> positions, @Nullable String detail) {
            // The separator must be impossible inside registry ids: identifiers never contain '|'.
            String key = kind + "|" + id;
            IssueAggregate aggregate = issues.get(key);
            if (aggregate == null) {
                if (issues.size() >= MAX_ISSUE_TYPES) {
                    if (omittedTypes.size() < MAX_OMITTED_TYPES) {
                        omittedTypes.add(key);
                    } else {
                        omittedAtLeast = true;
                    }
                    return;
                }
                aggregate = new IssueAggregate(kind, id);
                issues.put(key, aggregate);
            }
            aggregate.count += count;
            for (String position : positions) {
                if (aggregate.samples.size() >= MAX_SAMPLES_PER_ISSUE) break;
                aggregate.samples.add(position);
            }
            if (detail != null) aggregate.mergeDetail(detail);
        }

        /** The sorted, deduplicated findings of this sink as an NBT list — issues or anomalies alike. */
        NbtList toIssueList() {
            List<IssueAggregate> ordered = new ArrayList<>(issues.values());
            ordered.sort((a, b) -> {
                int byKind = a.kind.compareTo(b.kind);
                return byKind != 0 ? byKind : a.id.compareTo(b.id);
            });
            NbtList list = new NbtList();
            for (IssueAggregate aggregate : ordered) {
                NbtCompound issue = new NbtCompound();
                issue.putString("kind", aggregate.kind);
                issue.putString("id", aggregate.id);
                issue.putLong("count", aggregate.count);
                NbtList samples = new NbtList();
                for (String sample : aggregate.samples) samples.add(NbtString.of(sample));
                issue.put("samples", samples);
                String detail = aggregate.detail();
                if (detail != null) issue.putString("detail", detail);
                list.add(issue);
            }
            return list;
        }

        NbtCompound toReport(String revision) {
            NbtCompound report = new NbtCompound();
            report.putBoolean("checked", true);
            report.putBoolean("blocking", !issues.isEmpty() || !omittedTypes.isEmpty() || omittedAtLeast);
            report.putString("revision", revision);
            report.put("issues", toIssueList());
            report.putInt("omitted", omittedTypes.size());
            if (omittedAtLeast) report.putBoolean("omittedAtLeast", true);
            return report;
        }
    }

    /**
     * Scan-work statistics of one inspection, reported back to the caller: they are the observable
     * proof that single-palette sections skip the per-cell walk while their counts stay exact.
     * The palette-resolution cache lives here so it never escapes one inspection — registry truth
     * is pinned to the exact environment the scan ran in.
     */
    private static final class ScanStats {
        final Map<NbtCompound, PaletteResolution> paletteCache = new java.util.HashMap<>();
        int sectionsScanned;
        int singlePaletteSections;
        long cellsDecoded;
        int paletteCacheHits;

        NbtCompound toNbt() {
            NbtCompound out = new NbtCompound();
            out.putInt("sectionsScanned", sectionsScanned);
            out.putInt("singlePaletteSections", singlePaletteSections);
            out.putLong("cellsDecoded", cellsDecoded);
            out.putInt("paletteResolutions", paletteCache.size());
            out.putInt("paletteCacheHits", paletteCacheHits);
            return out;
        }
    }

    private static final class IssueAggregate {
        final String kind;
        final String id;
        long count;
        final List<String> samples = new ArrayList<>();
        private final LinkedHashSet<String> details = new LinkedHashSet<>();
        private boolean detailOverflow;

        IssueAggregate(String kind, String id) {
            this.kind = kind;
            this.id = id;
        }

        void mergeDetail(String detail) {
            for (String part : detail.split("; ")) {
                if (part.startsWith("+")) continue;
                if (details.size() < MAX_DETAIL_PARTS) {
                    details.add(part);
                } else if (!details.contains(part)) {
                    detailOverflow = true;
                }
            }
        }

        @Nullable String detail() {
            if (details.isEmpty()) return null;
            StringBuilder out = new StringBuilder();
            boolean first = true;
            for (String part : details) {
                if (!first) out.append("; ");
                out.append(part);
                first = false;
            }
            if (detailOverflow) out.append("; +more");
            return out.toString();
        }
    }
}
