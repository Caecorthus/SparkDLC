package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Standalone placeholder-repair copy of a broken template archive. One streaming pass over the
 * source produces a new template whose genuinely unloadable block states are replaced by a loud
 * magenta placeholder block, while every original byte stays recoverable: the pre-repair record
 * of every changed chunk is stored verbatim under {@code repair/originals/<original entry>} and
 * the complete position inventory lives in the {@code repair/ledger.nbt} entry.
 *
 * <p>What counts as broken, mirroring {@link SlimeImportDiagnostics} exactly:
 * <ul>
 *   <li>Palette entries whose block id is unregistered or whose properties do not parse on the
 *   live state manager. Every stored cell of such an entry — and only those cells — is replaced
 *   with the placeholder and ledgered under group {@code kind="block", id=<the original full
 *   id>}. Valid states of the same id stored in other cells are never touched and never
 *   ledgered: 同 ID 的有问题状态并在同组，原来正常的同 ID 位置不入账。
 *   <li>Structurally broken packed storage (empty palette, missing data, wrong array length)
 *   and out-of-range or undecodable cells. Vanilla rejects the whole section in these cases and
 *   the true ids cannot be trusted, so every cell of a structurally broken section becomes a
 *   placeholder under the sentinel group {@code kind="block", id="sparkdlc:unresolvable"};
 *   individually out-of-range cells of an otherwise sound section land in the same sentinel
 *   group. Nothing is invented and nothing becomes silent air: the original bytes survive in
 *   {@code repair/originals/}.
 *   <li>Block entities whose type is unregistered, or whose type cannot live on the block at
 *   their position: vanilla drops those with a log line. The block entity is removed from the
 *   operative copy, a placeholder is placed at its in-chunk position and the position is
 *   ledgered under group {@code kind="block_entity", id=<the original block entity type id>}.
 *   A block entity sitting on a position that already broke as a block is dropped silently
 *   instead — it is covered by the block group (未知 block 上 BE 不重复造组). The full block
 *   entity NBT — items, mod fields, everything — survives in the preserved original chunk
 *   bytes, so nothing here is a data-loss decision.
 * </ul>
 *
 * <p>Changed chunks additionally lose their {@code block_ticks}/{@code fluid_ticks} entries at
 * placeholder positions, their per-section light arrays, {@code isLightOn} and the
 * {@code Heightmaps}, so the native loader recomputes lighting and heightmaps from scratch;
 * scheduled ticks aimed at untouched positions survive. Every entry the repair did not need to
 * change is copied byte for byte, including {@code entities/}, {@code poi/}, {@code data/},
 * {@code assets/} and unknown entries. {@code metadata.nbt} is preserved in full except the
 * identity fields: top-level {@code MapId} and {@code MapDefinition.MapId} become the repaired
 * id, the display name gains a {@code [修复]} suffix, and a {@code Repair} audit compound
 * carries {@code sourceMap}/{@code sourceRevision}/{@code ledgerEntry}/{@code placeholder} and
 * {@code Pending} — the initial unresolved position count the publishing flow uses as a
 * vote-banning flag until a final {@link #requireResolved} passes. Provenance such as
 * {@code LegacyCompatibility} is never touched.
 *
 * <p>Isolation contract: {@code target} must be physically isolated from {@code source}'s
 * store (the caller hands over a scratch store). The only write target ever touched is
 * {@code target.beginNew(repairedMapId)}; {@code source} is read-only and ownership of both
 * stays with the caller. A source archive already carrying {@code repair/} entries is
 * rejected — re-repairing a repaired copy is never the right operation; the original source
 * is. Entries whose chunk payload does not decode at all are copied verbatim: they were
 * unreadable before and stay unreadable, honestly visible in the remaining diagnostics.
 *
 * <p>The ledger entry {@value #LEDGER_ENTRY} is one NBT compound:
 * {@code Format="sparkdlc:map_repair", Version=1, sourceMap, sourceRevision, placeholder,
 * groups:[{key:"<kind>|<id>",kind,id,positions:LongArray of BlockPos.asLong in stable scan
 * order,detail?}]}. Positions are capped at {@value #MAX_POSITIONS} total and
 * {@value #MAX_GROUPS} groups; a source exceeding either budget fails loudly before publish
 * instead of truncating into a false success.
 */
public final class SlimeMapRepair {

    /** Entry name of the repair ledger inside a repaired archive. */
    public static final String LEDGER_ENTRY = "repair/ledger.nbt";
    /** Registry id of the loud placeholder written into repaired copies. */
    public static final String PLACEHOLDER_ID = "minecraft:magenta_stained_glass";

    /** Ledger format token stored in {@code Format}. */
    public static final String LEDGER_FORMAT = "sparkdlc:map_repair";
    /** Current ledger format version. */
    public static final int LEDGER_VERSION = 1;
    /** Hard budget of ledgered positions: the repair fails rather than silently truncating. */
    public static final int MAX_POSITIONS = 1_048_576;
    /** Hard budget of distinct ledger groups. */
    public static final int MAX_GROUPS = 4096;

    /** Group kind of block-level breakage. */
    public static final String KIND_BLOCK = "block";
    /** Group kind of block-entity breakage. */
    public static final String KIND_BLOCK_ENTITY = "block_entity";
    /** Sentinel group id for positions whose original block state cannot even be decoded. */
    public static final String UNRESOLVABLE_ID = "sparkdlc:unresolvable";

    private static final String METADATA_ENTRY = "metadata.nbt";
    private static final String ORIGINALS_PREFIX = "repair/originals/";
    private static final String REPAIR_PREFIX = "repair/";
    private static final int SECTION_CELLS = 4096;
    private static final int MAX_SAMPLES_PER_GROUP = 3;

    private SlimeMapRepair() {
    }

    /**
     * The repair outcome: {@code revision} is the freshly published revision of the repaired
     * copy inside the target store, {@code report} the bounded human-readable summary —
     * {@code repair=true}, source identity, {@code positions}/{@code pending} the initial
     * unresolved count, chunk tallies, {@code groupSummary} a bounded list of
     * {@code index/key/kind/id/count}, and {@code diagnostics} the post-repair
     * {@link SlimeImportDiagnostics} of the new archive (the placeholder positions never
     * appear in it: the placeholder itself is a legal block).
     */
    public record Result(String revision, NbtCompound report) {
        public Result {
            Objects.requireNonNull(revision, "revision");
            Objects.requireNonNull(report, "report");
        }
    }

    /**
     * Builds the repaired copy of {@code source} inside the isolated {@code target} store.
     * Heavy one-pass scan over every entry: run it on a background IO thread, never the server
     * tick path. Does not close either argument.
     *
     * @param source        the broken archive; stays open and byte-identical afterwards
     * @param target        a physically isolated scratch store; receives exactly one new template
     * @param repairedMapId the identity the repaired copy is published under
     * @param registries    the server's dynamic registry manager, forwarded to the post-repair
     *                      diagnostics for biome palette checks
     * @throws IOException if the budget is exceeded, the source already carries repair entries,
     *         its metadata is missing or undecodable, or the store rejects the write
     */
    public static Result create(SlimeTemplateStore.Archive source, SlimeTemplateStore target,
            String repairedMapId, DynamicRegistryManager registries) throws IOException {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(repairedMapId, "repairedMapId");
        Objects.requireNonNull(registries, "registries");

        List<String> entries = new ArrayList<>(source.entries());
        entries.sort(null);
        for (String entry : entries) {
            if (entry.startsWith(REPAIR_PREFIX)) {
                throw new IOException("the source archive already carries " + entry
                        + "; repair entries are write-only artifacts and re-repairing a repaired"
                        + " copy is never the right operation — repair the original source instead");
            }
        }
        if (!source.has(METADATA_ENTRY)) {
            throw new IOException("the source archive carries no metadata.nbt; a repaired copy"
                    + " could never boot and repairing is refused instead of inventing metadata");
        }
        final NbtCompound metadata;
        try {
            metadata = SlimeNbt.decode(source.read(METADATA_ENTRY));
        } catch (IOException | RuntimeException corrupt) {
            throw new IOException("the source metadata.nbt does not decode: " + corrupt, corrupt);
        }

        GroupRegistry groups = new GroupRegistry();
        // Backups are encoded immediately beside each repaired chunk; no whole-map raw byte cache.
        // Only the bounded position ledger and metadata wait until the entry scan is complete.
        int changedChunks = 0;
        int scannedRegionChunks = 0;

        SlimeTemplateStore.Writer writer = target.beginNew(repairedMapId);
        try {
            for (String entry : entries) {
                if (METADATA_ENTRY.equals(entry)) {
                    continue; // written last: identity rewrite plus the Repair audit
                }
                byte[] original = source.read(entry);
                int[] chunkCoords = parseChunkEntry("region", entry);
                if (chunkCoords == null) {
                    writer.put(entry, original);
                    continue;
                }
                NbtCompound chunk;
                try {
                    chunk = SlimeNbt.decode(original);
                } catch (IOException | RuntimeException corrupt) {
                    // A chunk that does not decode cannot be scanned. Copying it verbatim is the
                    // honest outcome — the native load fails on this record exactly as it did
                    // before, and the remaining diagnostics surface the damage. Nothing is hidden:
                    // the positions inside never reach the ledger because they cannot be known.
                    writer.put(entry, original);
                    continue;
                }
                scannedRegionChunks++;
                if (!repairChunk(chunk, chunkCoords[0], chunkCoords[1], groups)) {
                    writer.put(entry, original);
                    continue;
                }
                changedChunks++;
                writer.put(ORIGINALS_PREFIX + entry, original);
                writer.put(entry, SlimeNbt.encode(chunk));
            }
            long pending = groups.totalPositions();
            writer.put(LEDGER_ENTRY, SlimeNbt.encode(groups.toLedger(
                    source.mapId(), source.revision())));
            writer.put(METADATA_ENTRY, SlimeNbt.encode(repairedMetadata(
                    metadata, source, repairedMapId, pending)));
            SlimeTemplateStore.Published published = writer.publish();

            NbtCompound report = new NbtCompound();
            report.putBoolean("repair", true);
            report.putString("sourceMap", source.mapId());
            report.putString("sourceRevision", source.revision());
            report.putString("repairedMap", repairedMapId);
            report.putString("revision", published.revision());
            report.putString("placeholder", PLACEHOLDER_ID);
            report.putString("ledgerEntry", LEDGER_ENTRY);
            report.putInt("groups", groups.size());
            report.putLong("positions", pending);
            report.putLong("pending", pending);
            report.putInt("changedChunks", changedChunks);
            report.putInt("scannedRegionChunks", scannedRegionChunks);
            NbtList groupSummary = new NbtList();
            int index = 0;
            for (GroupBuilder group : groups.ordered()) {
                NbtCompound row = new NbtCompound();
                row.putInt("index", index++);
                row.putString("key", group.key);
                row.putString("kind", group.kind);
                row.putString("id", group.id);
                row.putLong("count", group.positions.size());
                groupSummary.add(row);
            }
            report.put("groupSummary", groupSummary);
            try (SlimeTemplateStore.Archive effective = target.open(repairedMapId)) {
                report.put("diagnostics", SlimeImportDiagnostics.inspect(effective, registries));
            }
            return new Result(published.revision(), report);
        } finally {
            writer.close();
        }
    }

    /** Rewritten metadata: identity moves to the repaired id, the audit trail is appended. */
    private static NbtCompound repairedMetadata(NbtCompound metadata, SlimeTemplateStore.Archive source,
            String repairedMapId, long pending) {
        metadata.putString("MapId", repairedMapId);
        if (metadata.contains("MapDefinition", NbtElement.COMPOUND_TYPE)) {
            NbtCompound definition = metadata.getCompound("MapDefinition");
            definition.putString("MapId", repairedMapId);
            // The whole identity chain moves together: the repaired copy is a new map and its
            // definition's dimension binding is its own, never the source's.
            definition.putString("DimensionId", repairedMapId);
            definition.putString("DisplayName", definition.getString("DisplayName") + "[修复]");
        }
        NbtCompound repair = new NbtCompound();
        repair.putString("sourceMap", source.mapId());
        repair.putString("sourceRevision", source.revision());
        repair.putString("ledgerEntry", LEDGER_ENTRY);
        repair.putString("placeholder", PLACEHOLDER_ID);
        repair.putLong("Pending", pending);
        metadata.put("Repair", repair);
        return metadata;
    }

    /**
     * The decoded ledger of a repaired archive, or an empty compound when the archive carries
     * none (never repaired). Never null; the returned tree is a fresh decode.
     */
    public static NbtCompound ledger(SlimeTemplateStore.Archive archive) throws IOException {
        Objects.requireNonNull(archive, "archive");
        if (!archive.has(LEDGER_ENTRY)) {
            return new NbtCompound();
        }
        return SlimeNbt.decode(archive.read(LEDGER_ENTRY));
    }

    /**
     * The positions of one ledger group in stable scan order, as an independent copy.
     * {@code groupIndex} is the index inside the ledger's {@code groups} list.
     *
     * @throws IndexOutOfBoundsException if the ledger has no group at that index
     */
    public static long[] positions(NbtCompound ledger, int groupIndex) {
        Objects.requireNonNull(ledger, "ledger");
        NbtList groups = ledger.getList("groups", NbtElement.COMPOUND_TYPE);
        if (groupIndex < 0 || groupIndex >= groups.size()) {
            throw new IndexOutOfBoundsException("ledger group " + groupIndex
                    + " of " + groups.size());
        }
        return groups.getCompound(groupIndex).getLongArray("positions").clone();
    }

    /**
     * Reconciles the ledger of a repaired archive with what is actually stored now: every
     * ledgered position whose current block state is still the placeholder is pending; a
     * position replaced by anything else — a legal block or air, the explicit "ignoring this"
     * decision — is resolved. Positions outside stored sections or in chunks whose data no
     * longer decodes count as resolved (no marker is there), while the freshly re-run
     * {@link SlimeImportDiagnostics} keeps blocking on any real damage that remains.
     *
     * <p>Result shape: {@code repair} whether the archive carries a ledger;
     * {@code sourceMap}/{@code sourceRevision}/{@code placeholder} when it does; {@code groups}
     * a list of {@code index/key/kind/id/total/remaining/samples(first ≤3 pending "x,y,z")/
     * sampleIndexes(IntArray of the ledger-array index each sample holds, one-to-one)/
     * firstIndex(the ledger-array index of the first pending position, or -1)}; {@code total}
     * and {@code remaining} overall; {@code diagnostics} the full re-inspection. The summary
     * deliberately contains no full position lists — positions are server-internal, clients
     * only ever receive the counts and the three indexed samples per group.
     */
    public static NbtCompound summarize(SlimeTemplateStore.Archive effective,
            DynamicRegistryManager registries) throws IOException {
        Objects.requireNonNull(effective, "effective");
        Objects.requireNonNull(registries, "registries");
        NbtCompound ledger = ledger(effective);
        NbtCompound out = new NbtCompound();
        boolean repaired = ledger.contains("groups", NbtElement.LIST_TYPE);
        out.putBoolean("repair", repaired);
        if (!repaired) {
            out.put("diagnostics", SlimeImportDiagnostics.inspect(effective, registries));
            return out;
        }
        out.putString("sourceMap", ledger.getString("sourceMap"));
        out.putString("sourceRevision", ledger.getString("sourceRevision"));
        String placeholder = ledger.getString("placeholder").isEmpty()
                ? PLACEHOLDER_ID : ledger.getString("placeholder");
        out.putString("placeholder", placeholder);

        NbtList groups = ledger.getList("groups", NbtElement.COMPOUND_TYPE);
        List<long[]> perGroup = new ArrayList<>(groups.size());
        // Chunk-keyed inversion of every ledgered position, so each region entry is decoded at
        // most once and discarded immediately after its positions answered — streaming, never
        // a whole-map materialization.
        Map<String, LongArrayList> positionsByChunk = new LinkedHashMap<>();
        for (int g = 0; g < groups.size(); g++) {
            long[] positions = groups.getCompound(g).getLongArray("positions");
            perGroup.add(positions);
            for (long packed : positions) {
                int x = BlockPos.unpackLongX(packed);
                int z = BlockPos.unpackLongZ(packed);
                String entry = "region/" + Math.floorDiv(x, 16) + "." + Math.floorDiv(z, 16) + ".nbt";
                positionsByChunk.computeIfAbsent(entry, key -> new LongArrayList()).add(packed);
            }
        }

        // One global pending set is correct even for hypothetically overlapping positions: the
        // resolution outcome of a position is identical whichever group asks for it.
        LongOpenHashSet pendingPositions = new LongOpenHashSet();
        List<String> chunkEntries = new ArrayList<>(positionsByChunk.keySet());
        chunkEntries.sort(null);
        for (String entry : chunkEntries) {
            if (!effective.has(entry)) {
                continue; // chunk gone entirely: no marker anywhere inside it
            }
            NbtCompound chunk;
            try {
                chunk = SlimeNbt.decode(effective.read(entry));
            } catch (IOException | RuntimeException corrupt) {
                continue; // undecodable: no marker is answerable; diagnostics keep blocking
            }
            SectionResolver resolver = new SectionResolver(chunk);
            LongArrayList positions = positionsByChunk.get(entry);
            for (int i = 0; i < positions.size(); i++) {
                long packed = positions.getLong(i);
                if (resolver.isPlaceholderAt(BlockPos.unpackLongX(packed), BlockPos.unpackLongY(packed),
                        BlockPos.unpackLongZ(packed), placeholder)) {
                    pendingPositions.add(packed);
                }
            }
        }

        NbtList groupReports = new NbtList();
        long total = 0;
        long remaining = 0;
        for (int g = 0; g < groups.size(); g++) {
            NbtCompound sourceGroup = groups.getCompound(g);
            long[] positions = perGroup.get(g);
            NbtCompound row = new NbtCompound();
            row.putInt("index", g);
            row.putString("key", sourceGroup.getString("key"));
            row.putString("kind", sourceGroup.getString("kind"));
            row.putString("id", sourceGroup.getString("id"));
            row.putLong("total", positions.length);
            NbtList samples = new NbtList();
            it.unimi.dsi.fastutil.ints.IntArrayList sampleIndexes =
                    new it.unimi.dsi.fastutil.ints.IntArrayList();
            int firstIndex = -1;
            long groupRemaining = 0;
            for (int i = 0; i < positions.length; i++) {
                if (!pendingPositions.contains(positions[i])) continue;
                groupRemaining++;
                if (firstIndex < 0) firstIndex = i;
                if (samples.size() < MAX_SAMPLES_PER_GROUP) {
                    samples.add(NbtString.of(BlockPos.unpackLongX(positions[i]) + ","
                            + BlockPos.unpackLongY(positions[i]) + ","
                            + BlockPos.unpackLongZ(positions[i])));
                    sampleIndexes.add(i);
                }
            }
            row.putLong("remaining", groupRemaining);
            row.put("samples", samples);
            // One-to-one with the samples: the original positions-array index of every sample,
            // so sparse pending sets stay individually locatable for the client highlight.
            row.putIntArray("sampleIndexes", sampleIndexes.toIntArray());
            row.putInt("firstIndex", firstIndex);
            groupReports.add(row);
            total += positions.length;
            remaining += groupRemaining;
        }
        out.put("groups", groupReports);
        out.putLong("total", total);
        out.putLong("remaining", remaining);
        out.put("diagnostics", SlimeImportDiagnostics.inspect(effective, registries));
        return out;
    }

    /**
     * The publish gate: fails while any placeholder position is still pending or the remaining
     * diagnostics of the effective archive block — entities, biomes, assets or fresh damage are
     * never swallowed silently. Passes when every ledgered position was replaced by a legal
     * block or air (or removed outright) and nothing else in the archive is unloadable.
     *
     * @throws IOException naming the concrete blockers when resolution is incomplete
     */
    public static void requireResolved(SlimeTemplateStore.Archive effective,
            DynamicRegistryManager registries) throws IOException {
        NbtCompound summary = summarize(effective, registries);
        long remaining = summary.getLong("remaining");
        boolean blocking = summary.getCompound("diagnostics").getBoolean("blocking");
        if (remaining == 0 && !blocking) {
            return;
        }
        StringBuilder message = new StringBuilder("the repaired archive is not fully resolved:");
        if (remaining > 0) {
            message.append(" ").append(remaining).append(" placeholder position(s) still pending in");
            NbtList groups = summary.getList("groups", NbtElement.COMPOUND_TYPE);
            int reported = 0;
            for (int i = 0; i < groups.size() && reported < 4; i++) {
                NbtCompound group = groups.getCompound(i);
                long left = group.getLong("remaining");
                if (left <= 0) continue;
                message.append(reported == 0 ? " " : "; ").append(group.getString("id"))
                        .append(" x").append(left);
                NbtList samples = group.getList("samples", NbtElement.STRING_TYPE);
                if (!samples.isEmpty()) {
                    message.append(" at ").append(samples.getString(0));
                }
                reported++;
            }
        }
        if (blocking) {
            message.append(remaining > 0 ? ";" : "").append(" remaining diagnostics still blocking:");
            NbtList issues = summary.getCompound("diagnostics").getList("issues", NbtElement.COMPOUND_TYPE);
            int reported = 0;
            for (int i = 0; i < issues.size() && reported < 4; i++) {
                NbtCompound issue = issues.getCompound(i);
                message.append(reported == 0 ? " " : "; ").append(issue.getString("kind"))
                        .append(" ").append(issue.getString("id"))
                        .append(" x").append(issue.getLong("count"));
                reported++;
            }
        }
        throw new IOException(message.toString());
    }

    // =============================================================================================
    // Chunk repair: pure scan first, then one canonical rewrite per damaged section
    // =============================================================================================

    /**
     * Repairs one decoded region chunk in place. Returns true when anything changed — only then
     * does the caller back up the original bytes and re-encode. The scan evaluates everything
     * against the pre-repair content before any section is rewritten: block entity support
     * checks see the original geometry, never the placeholder.
     */
    private static boolean repairChunk(NbtCompound chunk, int chunkX, int chunkZ, GroupRegistry groups)
            throws IOException {
        NbtList sections = chunk.getList("sections", NbtElement.COMPOUND_TYPE);

        // Pass 1 — pure scan: rewrite plans per damaged section, block groups ledgered.
        Map<Integer, SectionRepair> plans = new LinkedHashMap<>();
        for (int s = 0; s < sections.size(); s++) {
            NbtCompound section = sections.getCompound(s);
            int sectionY = section.getByte("Y");
            if (!section.contains("block_states", NbtElement.COMPOUND_TYPE)) continue;
            SectionRepair plan = scanSection(section.getCompound("block_states"), sectionY,
                    chunkX, chunkZ, groups);
            if (plan != null) {
                plans.put(sectionY, plan);
            }
        }

        // Pass 2 — block entities, evaluated against the untouched original sections.
        LongOpenHashSet allMarkers = new LongOpenHashSet();
        for (Map.Entry<Integer, SectionRepair> entry : plans.entrySet()) {
            int sectionY = entry.getKey();
            boolean[] marker = entry.getValue().markerCells;
            for (int cell = 0; cell < SECTION_CELLS; cell++) {
                if (marker[cell]) allMarkers.add(positionLong(chunkX, chunkZ, sectionY, cell));
            }
        }
        boolean entitiesChanged = scanBlockEntities(chunk, chunkX, chunkZ, sections, plans,
                allMarkers, groups);

        if (plans.isEmpty() && !entitiesChanged) {
            return false;
        }

        // Pass 3 — the rewrite: one canonical re-pack per damaged section, missing sections
        // materialized for block entity positions outside every stored section.
        for (int s = 0; s < sections.size(); s++) {
            NbtCompound section = sections.getCompound(s);
            SectionRepair plan = plans.get((int) section.getByte("Y"));
            if (plan != null && section.contains("block_states", NbtElement.COMPOUND_TYPE)) {
                rewriteSection(section.getCompound("block_states"), plan);
            }
        }
        for (Map.Entry<Integer, SectionRepair> entry : plans.entrySet()) {
            if (entry.getValue().materialize) {
                materializeSection(chunk, entry.getKey(), entry.getValue());
            }
        }

        // Consequences of a changed chunk: scheduled ticks aimed at placeholder positions would
        // error against the wrong block; stored lighting and heightmaps are stale over the
        // replaced geometry, so both are reset for the native recomputation.
        dropTicksAt(chunk, "block_ticks", allMarkers);
        dropTicksAt(chunk, "fluid_ticks", allMarkers);
        chunk.remove("Heightmaps");
        chunk.remove("isLightOn");
        for (int s = 0; s < sections.size(); s++) {
            NbtCompound section = sections.getCompound(s);
            section.remove("block_light");
            section.remove("sky_light");
        }
        return true;
    }

    /**
     * Scans one section's block states without mutating anything. Returns the rewrite plan, or
     * null when the section is completely sound — sound sections are never re-encoded, keeping
     * byte fidelity of untouched content.
     */
    private static @Nullable SectionRepair scanSection(NbtCompound blockStates, int sectionY,
            int chunkX, int chunkZ, GroupRegistry groups) throws IOException {
        NbtList paletteTag = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
        int paletteSize = paletteTag.size();
        PaletteResolution[] palette = new PaletteResolution[paletteSize];
        for (int i = 0; i < paletteSize; i++) {
            palette[i] = resolvePaletteEntry(paletteTag.getCompound(i));
        }
        boolean singleWithoutData = paletteSize == 1
                && !blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE);
        long[] data = null;
        int bits = 0;
        int perLong = 1;
        boolean structurallyBroken = false;
        if (paletteSize == 0) {
            structurallyBroken = true;
        } else if (!singleWithoutData) {
            bits = bitsFor(paletteSize);
            perLong = Math.max(1, 64 / bits);
            int expected = (SECTION_CELLS + perLong - 1) / perLong;
            if (!blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE)) {
                structurallyBroken = true;
            } else {
                data = blockStates.getLongArray("data");
                if (data.length != expected) {
                    structurallyBroken = true;
                }
            }
        }

        SectionRepair plan = new SectionRepair(palette);
        if (structurallyBroken) {
            // Vanilla rejects the whole section and the true ids cannot be trusted: everything
            // becomes a placeholder in the sentinel group. The original bytes carry the truth.
            GroupBuilder sentinel = groups.group(KIND_BLOCK, UNRESOLVABLE_ID,
                    "packed data missing, out of range or of a wrong length; the original bytes"
                            + " are preserved under repair/originals/");
            for (int cell = 0; cell < SECTION_CELLS; cell++) {
                plan.markerCells[cell] = true;
                sentinel.add(positionLong(chunkX, chunkZ, sectionY, cell));
            }
            return plan;
        }
        for (int cell = 0; cell < SECTION_CELLS; cell++) {
            plan.indices[cell] = cellIndex(data, singleWithoutData, bits, perLong, cell);
        }

        boolean anyMarker = false;
        boolean[] brokenEntry = new boolean[paletteSize];
        for (int i = 0; i < paletteSize; i++) {
            brokenEntry[i] = !palette[i].registered || !palette[i].invalidDetails.isEmpty();
        }
        for (int cell = 0; cell < SECTION_CELLS; cell++) {
            int index = plan.indices[cell];
            if (index >= 0 && index < paletteSize && brokenEntry[index]) {
                // Every stored cell of a genuinely unloadable state joins its id's group — and
                // only those cells; valid states of the same id elsewhere are never ledgered.
                plan.markerCells[cell] = true;
                anyMarker = true;
                PaletteResolution resolution = palette[index];
                groups.group(KIND_BLOCK, resolution.normalizedId,
                        resolution.invalidDetails.isEmpty() ? null : joinDetails(resolution.invalidDetails))
                        .add(positionLong(chunkX, chunkZ, sectionY, cell));
                continue;
            }
            if (index < 0 || index >= paletteSize) {
                // Out-of-range or undecodable inside otherwise sound storage: the true id is
                // unknowable, so the cell joins the sentinel group.
                plan.markerCells[cell] = true;
                anyMarker = true;
                groups.group(KIND_BLOCK, UNRESOLVABLE_ID,
                        "packed data references outside the palette or runs out early")
                        .add(positionLong(chunkX, chunkZ, sectionY, cell));
            }
        }
        return anyMarker ? plan : null;
    }

    /**
     * Evaluates block entities against the original (pre-rewrite) geometry. Entities vanilla
     * would drop are removed here; their in-chunk positions are folded into the rewrite plans
     * as additional marker cells, so exactly one canonical re-pack happens per section.
     */
    private static boolean scanBlockEntities(NbtCompound chunk, int chunkX, int chunkZ,
            NbtList sections, Map<Integer, SectionRepair> plans, LongOpenHashSet allMarkers,
            GroupRegistry groups) throws IOException {
        NbtList blockEntities = chunk.getList("block_entities", NbtElement.COMPOUND_TYPE);
        if (blockEntities.isEmpty()) {
            return false;
        }
        SectionStates states = new SectionStates(sections);
        // Phase A, order-independent: classify every block entity without mutating anything.
        // The final marker set is the union of the block-scan positions and every doomed
        // in-chunk position — anything else would make one block entity's fate depend on the
        // list order of its neighbours.
        boolean[] doomed = new boolean[blockEntities.size()];
        String[] doomedIds = new String[blockEntities.size()];
        String[] doomedDetails = new String[blockEntities.size()];
        for (int i = 0; i < blockEntities.size(); i++) {
            NbtCompound tag = blockEntities.getCompound(i);
            int x = tag.getInt("x");
            int y = tag.getInt("y");
            int z = tag.getInt("z");
            long packed = BlockPos.asLong(x, y, z);
            String normalized = normalizeId(tag.getString("id"));
            Identifier identifier = Identifier.tryParse(normalized);
            BlockEntityType<?> type = identifier == null
                    ? null
                    : Registries.BLOCK_ENTITY_TYPE.getOrEmpty(identifier).orElse(null);
            if (type == null) {
                doomed[i] = true;
                doomedIds[i] = normalized;
                doomedDetails[i] = "the block entity type is not registered";
                continue;
            }
            BlockState state = states.stateAt(x, y, z);
            if (state == null) {
                // The position broke as a block already (unresolvable or unloadable state):
                // vanilla drops the block entity against the substitution air regardless, so it
                // shares the block group's fate silently — never a duplicate group entry.
                doomed[i] = true;
                continue;
            }
            if (!type.supports(state)) {
                doomed[i] = true;
                doomedIds[i] = normalized;
                doomedDetails[i] = "type does not support the stored block "
                        + Registries.BLOCK.getId(state.getBlock());
            }
        }
        for (int i = 0; i < blockEntities.size(); i++) {
            if (!doomed[i] || doomedIds[i] == null) continue;
            NbtCompound tag = blockEntities.getCompound(i);
            int x = tag.getInt("x");
            int y = tag.getInt("y");
            int z = tag.getInt("z");
            if ((x >> 4) != chunkX || (z >> 4) != chunkZ) continue;
            allMarkers.add(BlockPos.asLong(x, y, z));
        }

        // Phase B: apply. A sound block entity whose position ends up marked for any reason is
        // dropped silently too — the placeholder it would land on can never host it, and the
        // position is already covered by whichever group put the marker there.
        boolean changed = false;
        for (int i = blockEntities.size() - 1; i >= 0; i--) {
            NbtCompound tag = blockEntities.getCompound(i);
            int x = tag.getInt("x");
            int y = tag.getInt("y");
            int z = tag.getInt("z");
            long packed = BlockPos.asLong(x, y, z);
            if (!doomed[i]) {
                if (allMarkers.contains(packed)) {
                    blockEntities.remove(i);
                    changed = true;
                }
                continue;
            }
            blockEntities.remove(i);
            changed = true;
            if (doomedIds[i] == null) {
                continue; // broken-block position: covered by the block group already
            }
            if (!allMarkers.contains(packed)) {
                // Out-of-chunk block entity: vanilla ignores it entirely. The position is still
                // ledgered so the removal is auditable, but no in-chunk cell can be marked; the
                // ledger truth and the summarize outcome agree because no marker ever appears.
                groups.group(KIND_BLOCK_ENTITY, doomedIds[i], doomedDetails[i]).add(packed);
                continue;
            }
            boolean blockGroupOwns = scanOwns(plans, chunkX, chunkZ, x, y, z);
            if (!blockGroupOwns) {
                groups.group(KIND_BLOCK_ENTITY, doomedIds[i], doomedDetails[i]).add(packed);
            }
            int sectionY = y >> 4;
            int cell = (x & 15) | ((z & 15) << 4) | ((y & 15) << 8);
            SectionRepair plan = plans.get(sectionY);
            if (plan == null) {
                plan = planForUntouched(sections, sectionY);
                plans.put(sectionY, plan);
            }
            plan.markerCells[cell] = true;
        }
        return changed;
    }

    /** Whether the block scan already ledgered this position, so the BE removal joins silently. */
    private static boolean scanOwns(Map<Integer, SectionRepair> plans, int chunkX, int chunkZ,
            int x, int y, int z) {
        SectionRepair plan = plans.get(y >> 4);
        if (plan == null) return false;
        int cell = (x & 15) | ((z & 15) << 4) | ((y & 15) << 8);
        return plan.markerCells[cell];
    }

    /**
     * The rewrite plan of a section the block scan found sound but a block entity position
     * needs marked. Sound sections decode cleanly by definition — structurally broken ones
     * already carry a full plan — so the lenient decode is exact here. Sections missing
     * entirely (or without block_states) are materialized as all-air plus the marker.
     */
    private static SectionRepair planForUntouched(NbtList sections, int sectionY) {
        for (int i = 0; i < sections.size(); i++) {
            NbtCompound section = sections.getCompound(i);
            if (section.getByte("Y") != (byte) sectionY) continue;
            if (!section.contains("block_states", NbtElement.COMPOUND_TYPE)) {
                return SectionRepair.airOnly(sectionY, true);
            }
            NbtCompound blockStates = section.getCompound("block_states");
            NbtList paletteTag = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
            PaletteResolution[] palette = new PaletteResolution[paletteTag.size()];
            for (int p = 0; p < palette.length; p++) {
                palette[p] = resolvePaletteEntry(paletteTag.getCompound(p));
            }
            boolean singleWithoutData = palette.length == 1
                    && !blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE);
            long[] data = blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE)
                    ? blockStates.getLongArray("data") : null;
            int bits = bitsFor(Math.max(palette.length, 1));
            int perLong = Math.max(1, 64 / bits);
            SectionRepair plan = new SectionRepair(palette);
            for (int cell = 0; cell < SECTION_CELLS; cell++) {
                int index = cellIndex(data, singleWithoutData, bits, perLong, cell);
                plan.indices[cell] = Math.max(index, 0);
            }
            return plan;
        }
        return SectionRepair.airOnly(sectionY, true);
    }

    /**
     * Rebuilds the block_states of a damaged section canonically: only the states of surviving
     * cells plus the placeholder remain, deduplicated in first-use order, re-packed at the bit
     * width vanilla computes for the new palette size. A single-entry palette carries no data
     * array, matching the vanilla single-palette storage shape exactly.
     */
    private static void rewriteSection(NbtCompound blockStates, SectionRepair plan) {
        List<NbtCompound> newPalette = new ArrayList<>();
        int markerIndex = -1;
        int[] remapped = new int[SECTION_CELLS];
        for (int cell = 0; cell < SECTION_CELLS; cell++) {
            if (plan.markerCells[cell]) {
                if (markerIndex < 0) {
                    NbtCompound placeholder = new NbtCompound();
                    placeholder.putString("Name", PLACEHOLDER_ID);
                    markerIndex = newPalette.size();
                    newPalette.add(placeholder);
                }
                remapped[cell] = markerIndex;
                continue;
            }
            int original = plan.indices[cell];
            if (original < 0 || original >= plan.palette.length) {
                // Unresolvable cells are always marked by the scan; reaching one here means the
                // scan and this rewrite disagree — fail loudly instead of writing corrupt data.
                throw new IllegalStateException("an unresolvable cell escaped the marker pass");
            }
            NbtCompound entryTag = plan.palette[original].storedTag.copy();
            int existing = indexOfEntry(newPalette, entryTag);
            if (existing < 0) {
                existing = newPalette.size();
                newPalette.add(entryTag);
            }
            remapped[cell] = existing;
        }

        NbtList paletteTag = new NbtList();
        for (NbtCompound entryTag : newPalette) {
            paletteTag.add(entryTag);
        }
        blockStates.put("palette", paletteTag);
        blockStates.remove("data");
        if (newPalette.size() > 1) {
            int bits = bitsFor(newPalette.size());
            int perLong = Math.max(1, 64 / bits);
            long[] data = new long[(SECTION_CELLS + perLong - 1) / perLong];
            long mask = (1L << bits) - 1;
            for (int cell = 0; cell < SECTION_CELLS; cell++) {
                int longIndex = cell / perLong;
                int offset = (cell % perLong) * bits;
                data[longIndex] |= ((long) remapped[cell] & mask) << offset;
            }
            blockStates.putLongArray("data", data);
        }
    }

    /** Palette dedupe by value equality: palette sizes are small, linear search is exact. */
    private static int indexOfEntry(List<NbtCompound> palette, NbtCompound entryTag) {
        for (int i = 0; i < palette.size(); i++) {
            if (palette.get(i).equals(entryTag)) return i;
        }
        return -1;
    }

    /**
     * Materializes a section the chunk never stored (or one without block_states, which vanilla
     * reads as all-air): every cell air except the marker positions the plan carries.
     */
    private static void materializeSection(NbtCompound chunk, int sectionY, SectionRepair plan) {
        NbtList sections = chunk.getList("sections", NbtElement.COMPOUND_TYPE);
        NbtCompound section = null;
        for (int i = 0; i < sections.size(); i++) {
            NbtCompound candidate = sections.getCompound(i);
            if (candidate.getByte("Y") == (byte) sectionY) {
                section = candidate;
                break;
            }
        }
        if (section == null) {
            section = new NbtCompound();
            section.putByte("Y", (byte) sectionY);
            sections.add(section);
            chunk.put("sections", sections);
        }
        NbtCompound blockStates = new NbtCompound();
        rewriteSection(blockStates, plan);
        section.put("block_states", blockStates);
    }

    /** Removes scheduled ticks aimed at placeholder positions; the rest survives untouched. */
    private static void dropTicksAt(NbtCompound chunk, String key, LongOpenHashSet markers) {
        if (markers.isEmpty() || !chunk.contains(key, NbtElement.LIST_TYPE)) {
            return;
        }
        NbtList ticks = chunk.getList(key, NbtElement.COMPOUND_TYPE);
        for (int i = ticks.size() - 1; i >= 0; i--) {
            NbtCompound tick = ticks.getCompound(i);
            long packed = BlockPos.asLong(tick.getInt("x"), tick.getInt("y"), tick.getInt("z"));
            if (markers.contains(packed)) {
                ticks.remove(i);
            }
        }
    }

    // =============================================================================================
    // Lenient packed-data decoding, palette resolution and grouping
    // =============================================================================================

    /** World position of one cell, packed exactly as {@link BlockPos#asLong}. */
    private static long positionLong(int chunkX, int chunkZ, int sectionY, int cell) {
        int x = chunkX * 16 + (cell & 15);
        int y = sectionY * 16 + (cell >> 8);
        int z = chunkZ * 16 + ((cell >> 4) & 15);
        return BlockPos.asLong(x, y, z);
    }

    /** Lenient per-cell palette index: -1 when the storage cannot answer this cell. */
    private static int cellIndex(long @Nullable [] data, boolean singleWithoutData,
            int bits, int perLong, int cell) {
        if (singleWithoutData) return 0;
        if (data == null) return -1;
        int longIndex = cell / perLong;
        if (longIndex >= data.length) return -1;
        int offset = (cell % perLong) * bits;
        long mask = (1L << bits) - 1;
        return (int) ((data[longIndex] >>> offset) & mask);
    }

    /** Resolves one palette entry against the live block registry with full property validation. */
    private static PaletteResolution resolvePaletteEntry(NbtCompound entryTag) {
        String raw = entryTag.getString("Name");
        String normalized = normalizeId(raw);
        PaletteResolution resolution = new PaletteResolution(normalized);
        resolution.storedTag = entryTag;
        Identifier identifier = Identifier.tryParse(normalized);
        Block block = identifier == null ? null : Registries.BLOCK.getOrEmpty(identifier).orElse(null);
        if (block == null) {
            resolution.registered = false;
            return resolution;
        }
        resolution.state = block.getDefaultState();
        if (!entryTag.contains("Properties", NbtElement.COMPOUND_TYPE)) {
            return resolution;
        }
        StateManager<Block, BlockState> manager = block.getStateManager();
        NbtCompound properties = entryTag.getCompound("Properties");
        for (String key : properties.getKeys()) {
            Property<?> property = manager.getProperty(key);
            if (property == null) {
                resolution.invalidDetails.add("unknown property " + key);
                continue;
            }
            String value = properties.getString(key);
            java.util.Optional<? extends Comparable<?>> parsed = property.parse(value);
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
        int shown = Math.min(details.size(), 3);
        for (int i = 0; i < shown; i++) {
            if (i > 0) out.append("; ");
            out.append(details.get(i));
        }
        if (details.size() > shown) {
            out.append("; +").append(details.size() - shown).append(" more");
        }
        return out.toString();
    }

    /** Bare names are vanilla identifiers, like every vanilla registry lookup treats them. */
    private static String normalizeId(String id) {
        return id.indexOf(':') >= 0 ? id : "minecraft:" + id;
    }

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

    private static int bitsFor(int paletteSize) {
        if (paletteSize <= 1) return 1;
        return Math.max(4, 32 - Integer.numberOfLeadingZeros(Math.max(1, paletteSize - 1)));
    }


    /** The rewrite plan of one section: pre-repair lenient indices plus the marker mask. */
    private static final class SectionRepair {
        final int[] indices = new int[SECTION_CELLS];
        final boolean[] markerCells = new boolean[SECTION_CELLS];
        final PaletteResolution[] palette;
        /** True when the section must be created (or its block_states invented) as all-air. */
        final boolean materialize;

        SectionRepair(PaletteResolution[] palette) {
            this.palette = palette;
            this.materialize = false;
        }

        private SectionRepair(boolean materialize) {
            this.palette = new PaletteResolution[]{airResolution()};
            this.materialize = materialize;
        }

        static SectionRepair airOnly(int sectionY, boolean materialize) {
            return new SectionRepair(materialize);
        }

        private static PaletteResolution airResolution() {
            PaletteResolution resolution = new PaletteResolution("minecraft:air");
            NbtCompound air = new NbtCompound();
            air.putString("Name", "minecraft:air");
            resolution.storedTag = air;
            resolution.state = Blocks.AIR.getDefaultState();
            return resolution;
        }
    }

    /** One palette entry's verdict, mirroring the diagnostics resolution semantics exactly. */
    private static final class PaletteResolution {
        final String normalizedId;
        boolean registered = true;
        BlockState state = Blocks.AIR.getDefaultState();
        final List<String> invalidDetails = new ArrayList<>();
        NbtCompound storedTag = new NbtCompound();

        PaletteResolution(String normalizedId) {
            this.normalizedId = normalizedId;
        }
    }

    /**
     * Lenient per-position state lookup over a chunk's pre-rewrite sections, mirroring the
     * diagnostics {@code stateAt} semantics: missing sections and sections without block_states
     * answer air; unloadable palette entries answer null (their substitution is not evidence).
     */
    private static final class SectionStates {
        private final Map<Integer, SectionView> views = new LinkedHashMap<>();

        SectionStates(NbtList sections) {
            for (int i = 0; i < sections.size(); i++) {
                NbtCompound section = sections.getCompound(i);
                views.put((int) section.getByte("Y"), new SectionView(section));
            }
        }

        @Nullable BlockState stateAt(int x, int y, int z) {
            SectionView view = views.get(y >> 4);
            if (view == null || view.missingBlockStates) {
                return Blocks.AIR.getDefaultState();
            }
            if (view.palette.length == 0) {
                return null;
            }
            int cell = (x & 15) | ((z & 15) << 4) | ((y & 15) << 8);
            int index = cellIndex(view.data, view.singleWithoutData, view.bits, view.perLong, cell);
            if (index < 0 || index >= view.palette.length) return null;
            PaletteResolution resolution = view.palette[index];
            return resolution.registered && resolution.invalidDetails.isEmpty() ? resolution.state : null;
        }
    }

    /** The pre-rewrite decode of one section, shared by every block entity position lookup. */
    private static final class SectionView {
        final boolean missingBlockStates;
        final PaletteResolution[] palette;
        final long @Nullable [] data;
        final int bits;
        final int perLong;
        final boolean singleWithoutData;

        SectionView(NbtCompound section) {
            if (!section.contains("block_states", NbtElement.COMPOUND_TYPE)) {
                missingBlockStates = true;
                palette = new PaletteResolution[0];
                data = null;
                bits = 1;
                perLong = 64;
                singleWithoutData = false;
                return;
            }
            missingBlockStates = false;
            NbtCompound blockStates = section.getCompound("block_states");
            NbtList paletteTag = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
            palette = new PaletteResolution[paletteTag.size()];
            for (int i = 0; i < palette.length; i++) {
                palette[i] = resolvePaletteEntry(paletteTag.getCompound(i));
            }
            singleWithoutData = palette.length == 1
                    && !blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE);
            bits = bitsFor(Math.max(palette.length, 1));
            perLong = Math.max(1, 64 / bits);
            data = blockStates.contains("data", NbtElement.LONG_ARRAY_TYPE)
                    ? blockStates.getLongArray("data") : null;
        }
    }

    /** Placeholder detection over a live chunk, shared by {@link #summarize}. */
    private static final class SectionResolver {
        private final Map<Integer, SectionView> views = new LinkedHashMap<>();

        SectionResolver(NbtCompound chunk) {
            NbtList sections = chunk.getList("sections", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < sections.size(); i++) {
                NbtCompound section = sections.getCompound(i);
                views.put((int) section.getByte("Y"), new SectionView(section));
            }
        }

        boolean isPlaceholderAt(int x, int y, int z, String placeholder) {
            SectionView view = views.get(y >> 4);
            if (view == null || view.missingBlockStates) {
                return false; // air is a resolution, never a pending marker
            }
            if (view.palette.length == 0) {
                return false;
            }
            int cell = (x & 15) | ((z & 15) << 4) | ((y & 15) << 8);
            int index = cellIndex(view.data, view.singleWithoutData, view.bits, view.perLong, cell);
            if (index < 0 || index >= view.palette.length) return false;
            // The name decides: any state written under the placeholder id is the marker,
            // regardless of how the rest of the entry looks.
            return placeholder.equals(view.palette[index].normalizedId);
        }
    }

    // =============================================================================================
    // Group registry: stable insertion order, bounded budgets, the ledger writer
    // =============================================================================================

    /**
     * Accumulates ledger groups in first-seen scan order. Budget breaches fail the whole repair
     * before publish — a truncated ledger would pass off a partial repair as complete.
     */
    private static final class GroupRegistry {
        private final LinkedHashMap<String, GroupBuilder> groups = new LinkedHashMap<>();
        private long totalPositions;

        GroupBuilder group(String kind, String id, @Nullable String detail) throws IOException {
            String key = kind + "|" + id;
            GroupBuilder existing = groups.get(key);
            if (existing != null) {
                if (detail != null) existing.noteDetail(detail);
                return existing;
            }
            if (groups.size() >= MAX_GROUPS) {
                throw new IOException("the repair would need more than " + MAX_GROUPS
                        + " distinct ledger groups; the damage is too fragmented for a placeholder"
                        + " pass and the archive stays untouched");
            }
            GroupBuilder created = new GroupBuilder(this, key, kind, id, detail);
            groups.put(key, created);
            return created;
        }

        private void notePosition() throws IOException {
            totalPositions++;
            if (totalPositions > MAX_POSITIONS) {
                throw new IOException("the repair would ledger more than " + MAX_POSITIONS
                        + " positions; the damage is too large for a placeholder pass and the"
                        + " archive stays untouched");
            }
        }

        long totalPositions() {
            return totalPositions;
        }

        int size() {
            return groups.size();
        }

        List<GroupBuilder> ordered() {
            return new ArrayList<>(groups.values());
        }

        NbtCompound toLedger(String sourceMap, String sourceRevision) {
            NbtCompound ledger = new NbtCompound();
            ledger.putString("Format", LEDGER_FORMAT);
            ledger.putInt("Version", LEDGER_VERSION);
            ledger.putString("sourceMap", sourceMap);
            ledger.putString("sourceRevision", sourceRevision);
            ledger.putString("placeholder", PLACEHOLDER_ID);
            NbtCompound result = ledger;
            NbtList list = new NbtList();
            for (GroupBuilder group : groups.values()) {
                NbtCompound row = new NbtCompound();
                row.putString("key", group.key);
                row.putString("kind", group.kind);
                row.putString("id", group.id);
                row.putLongArray("positions", group.positions.toLongArray());
                String detail = group.detail();
                if (detail != null) row.putString("detail", detail);
                list.add(row);
            }
            result.put("groups", list);
            return result;
        }
    }

    /** One ledger group under construction; every position is budgeted centrally. */
    private static final class GroupBuilder {
        private final GroupRegistry registry;
        final String key;
        final String kind;
        final String id;
        final LongArrayList positions = new LongArrayList();
        private final LinkedHashSet<String> details = new LinkedHashSet<>();
        private boolean detailOverflow;

        GroupBuilder(GroupRegistry registry, String key, String kind, String id, @Nullable String detail) {
            this.registry = registry;
            this.key = key;
            this.kind = kind;
            this.id = id;
            if (detail != null) noteDetail(detail);
        }

        void add(long position) throws IOException {
            registry.notePosition();
            positions.add(position);
        }

        void noteDetail(String detail) {
            if (details.size() < 3 || details.contains(detail)) {
                details.add(detail);
            } else {
                detailOverflow = true;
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
