package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.block.DoorPartBlock;
import dev.doctor4t.wathe.block.FoodPlatterBlock;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.state.StateManager;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * One-shot, rule-confirmed adaptation of a legacy Train-Murder-Mystery era template archive
 * into the current Wathe content reality. The migration is deliberately narrow: it never
 * invents new gameplay, never resolves an id that does not exist, never drops a field it does
 * not understand and never rewrites a namespace blindly.
 *
 * <p>What it does, per entry, in one streaming pass:
 * <ul>
 *   <li><b>Canonical id migration</b> — every stored registry id (palette {@code Name}s in
 *   {@code region/*.nbt}, block entity {@code id}s, entity {@code id}s in {@code entities/*.nbt}
 *   including the {@code Passengers} tree, and item {@code id}s inside known vanilla item-stack
 *   shapes) is resolved through the live registries. Wathe itself registers real registry
 *   aliases for the old content ({@code trainmurdermystery:*} plus renames such as
 *   {@code wathe:small_train_door} to {@code wathe:navy_steel_door}), so resolution is the only
 *   truth source: an id is rewritten to the canonical {@code Registry.getId} of the object it
 *   resolves to, only after that object is re-verified to be the exact same instance the
 *   canonical id resolves back to. Unresolvable ids are preserved verbatim — they stay
 *   blocking in the remaining diagnostics instead of becoming silent air.
 *   <li><b>Confirmed redundant properties</b> — the legacy {@code powered} door property is
 *   gone from the current {@code DoorPartBlock} state family. {@code powered=false} was the
 *   ubiquitous default (an unpowered door), so it is dropped only when the stored value is
 *   exactly {@code false} <i>and</i> the block is a live {@link DoorPartBlock} whose state
 *   manager provably lacks the property. {@code powered=true} is a real behavioral fact about
 *   the old save (a door held open by power) that the current content cannot express; it is
 *   kept in place, counted in the report, and remains blocking in the remaining diagnostics
 *   for a human decision. The legacy {@code facing} of {@link FoodPlatterBlock} likewise no
 *   longer exists — the platter renders without orientation now — so it is dropped with the
 *   visual/behavioral change explicitly audited. Any other unknown property, and any
 *   unknown-to-us property on any other block, stays put.
 *   <li><b>Extension-owned content is never touched</b> — {@code player_head}/{@code player_wall_head}
 *   {@code waterlogged} and {@code water_cauldron} {@code boiling} are real properties added by
 *   the production Amendments extension; they resolve in the live state managers and pass
 *   through untouched, skull {@code Owner}/{@code profile} NBT included.
 *   <li><b>Byte fidelity</b> — entries the scan did not need to change are copied with their
 *   original bytes verbatim; only semantically adapted entries are re-encoded.
 *   {@code data/}, {@code assets/} and every unknown entry are byte copies by definition.
 *   If dropping a property makes two palette entries identical the duplicate is kept as-is:
 *   Minecraft's palette contract tolerates duplicates and the packed data indices stay valid
 *   without re-packing.
 * </ul>
 *
 * <p>Isolation contract: {@code target} must be physically isolated from {@code source}'s
 * store (the caller hands over a scratch store). The only write target ever touched is
 * {@code target.beginNew(source.mapId())}; {@code source} is read-only and ownership of both
 * stays with the caller. When nothing needed adapting ({@link Result#changed()} is false) no
 * artifact is published at all — the scratch store carries at most the discarded writer's
 * lock bookkeeping, and the result points back at the source revision.
 *
 * <p>The {@code metadata.nbt} entry is preserved in full; the adapted copy additionally
 * carries a small top-level {@code LegacyCompatibility} audit compound (profile, source
 * revision, application time, change count). User configuration inside metadata —
 * {@code MapConfiguration}, {@code MapVariables}, {@code GameSettings}, world properties —
 * is never interpreted or rewritten here.
 */
public final class SlimeLegacyCompatibility {

    /** Migration profile token stamped into reports and audit tags. */
    public static final String PROFILE = "legacy_tmm_wathe_v1";

    /** Change kinds in the bounded {@code changes} list. */
    public static final String KIND_CANONICALIZE_BLOCK = "canonicalize_block";
    public static final String KIND_CANONICALIZE_ITEM = "canonicalize_item";
    public static final String KIND_CANONICALIZE_ENTITY = "canonicalize_entity";
    public static final String KIND_CANONICALIZE_BLOCK_ENTITY = "canonicalize_block_entity";
    public static final String KIND_DROP_REDUNDANT_PROPERTY = "drop_redundant_property";
    public static final String KIND_DROP_BEHAVIORAL_PROPERTY = "drop_behavioral_property";
    public static final String KIND_KEPT_UNRESOLVABLE = "kept_unresolvable";
    public static final String KIND_KEPT_BLOCKING_PROPERTY = "kept_blocking_property";

    /** Distinct change types ever listed; beyond that only the omission count grows. */
    public static final int MAX_CHANGE_TYPES = 128;
    /** Sample positions retained per change type. */
    public static final int MAX_SAMPLES_PER_CHANGE = 3;
    /** Iterative NBT walk depth cap: hostile nesting can never decide whether the JVM stack survives. */
    private static final int MAX_NBT_DEPTH = 16;

    private static final String METADATA_ENTRY = "metadata.nbt";

    private SlimeLegacyCompatibility() {
    }

    /** Per-inspection conversion session; only detached decoded NBT is changed, never the source archive. */
    static final class Automatic {
        private final ChangeSink sink = new ChangeSink();
        private boolean changed;

        boolean apply(String entry, NbtCompound tag) {
            boolean adapted = isChunkEntry("region", entry) ? adaptRegionChunk(tag, sink, entry)
                    : isChunkEntry("entities", entry) && adaptEntityChunk(tag, sink, entry);
            changed |= adapted;
            return adapted;
        }

        NbtCompound report(String revision) {
            NbtCompound report = sink.toReport(PROFILE, revision, revision, changed, 0, false);
            report.putBoolean("automatic", true);
            return report;
        }
    }

    static boolean adaptForRead(String entry, NbtCompound tag) {
        return new Automatic().apply(entry, tag);
    }

    /**
     * The adaptation verdict. {@code changed} is semantic: it is true exactly when at least one
     * stored fact had to be rewritten for the current content. When false the source archive is
     * already loadable as-is, no artifact exists in the target store, and {@code revision} is the
     * source revision; when true {@code target.templatePath(source.mapId())} holds the complete
     * adapted copy and {@code revision} is its freshly minted revision.
     *
     * @param report the bounded migration report (see class javadoc for the full shape)
     */
    public record Result(boolean changed, String revision, NbtCompound report) {
        public Result {
            java.util.Objects.requireNonNull(revision, "revision");
            java.util.Objects.requireNonNull(report, "report");
        }
    }

    /**
     * Adapts {@code source} into an isolated copy inside {@code target}, or proves no adaptation
     * is needed. Heavy one-pass scan over every entry: run it on a background IO thread, never
     * the server tick path. Does not close either argument.
     *
     * @param source     the legacy archive to inspect; stays open and byte-identical afterwards
     * @param target     a physically isolated scratch store; receives at most one new template
     *                   under the source map id
     * @param registries the server's dynamic registry manager, forwarded to the remaining
     *                   diagnostics for biome palette checks
     */
    public static Result adapt(SlimeTemplateStore.Archive source, SlimeTemplateStore target,
            DynamicRegistryManager registries) throws IOException {
        java.util.Objects.requireNonNull(source, "source");
        java.util.Objects.requireNonNull(target, "target");
        java.util.Objects.requireNonNull(registries, "registries");
        String mapId = source.mapId();

        // Single streaming pass: every entry is read once, adapted in memory when needed and
        // streamed straight into the scratch writer. Entries never accumulate in memory — the
        // writer compresses them out block by block. When the pass proves nothing changed the
        // writer is closed without publish and the scratch store holds no artifact.
        ChangeSink sink = new ChangeSink();
        List<String> entries = new ArrayList<>(source.entries());
        entries.sort(null);
        boolean anyChanged = false;
        // metadata.nbt is deferred to the end of the stream: the audit tag it carries can only
        // be finalized once every other entry has been scanned, and container entry order is
        // physical layout, never semantics. A metadata entry that does not decode is copied
        // verbatim at its natural position instead — corruption is preserved, not hidden.
        NbtCompound decodedMetadata = null;
        boolean metadataDeferred = false;
        SlimeTemplateStore.Writer writer = target.beginNew(mapId);
        boolean publish = false;
        try {
            for (String entry : entries) {
                byte[] original = source.read(entry);
                byte[] out = original;
                boolean entryChanged = false;
                if (METADATA_ENTRY.equals(entry)) {
                    try {
                        decodedMetadata = SlimeNbt.decode(original);
                        metadataDeferred = true;
                        continue;
                    } catch (IOException | RuntimeException corrupt) {
                        sink.noteDecodeFailure(entry);
                    }
                } else if (isChunkEntry("region", entry)) {
                    try {
                        NbtCompound chunk = SlimeNbt.decode(original);
                        entryChanged = adaptRegionChunk(chunk, sink, entry);
                        if (entryChanged) out = SlimeNbt.encode(chunk);
                    } catch (IOException | RuntimeException corrupt) {
                        // A chunk that does not decode cannot be adapted; copying it verbatim is
                        // the honest outcome — the remaining diagnostics surface the damage.
                        sink.noteDecodeFailure(entry);
                    }
                } else if (isChunkEntry("entities", entry)) {
                    try {
                        NbtCompound chunk = SlimeNbt.decode(original);
                        entryChanged = adaptEntityChunk(chunk, sink, entry);
                        if (entryChanged) out = SlimeNbt.encode(chunk);
                    } catch (IOException | RuntimeException corrupt) {
                        sink.noteDecodeFailure(entry);
                    }
                }
                // Everything else — data/, assets/, poi/, unknown entries — is a byte copy.
                anyChanged |= entryChanged;
                writer.put(entry, out);
            }
            if (anyChanged) {
                // The audit tag rides inside the archive it describes. It is added only when the
                // copy exists at all, and a metadata-less source does not gain a synthetic one —
                // a template without metadata has bigger problems than a missing audit trail.
                publish = true;
                if (metadataDeferred && decodedMetadata != null) {
                    NbtCompound audit = new NbtCompound();
                    audit.putString("profile", PROFILE);
                    audit.putString("sourceRevision", source.revision());
                    audit.putLong("appliedAt", System.currentTimeMillis() / 1000L);
                    audit.putLong("changeCount", sink.totalCount());
                    decodedMetadata.put("LegacyCompatibility", audit);
                    writer.put(METADATA_ENTRY, SlimeNbt.encode(decodedMetadata));
                }
            }
            if (publish) {
                writer.publish();
            }
        } finally {
            writer.close();
        }

        SlimeTemplateStore.Archive remainingTarget = null;
        NbtCompound remaining;
        String revision;
        try {
            if (anyChanged) {
                remainingTarget = target.open(mapId);
                remaining = SlimeImportDiagnostics.inspect(remainingTarget, registries);
                revision = remainingTarget.revision();
            } else {
                // No artifact exists: the effective content is the source itself, and the
                // diagnostics of the unchanged bytes are the honest remainder.
                remaining = SlimeImportDiagnostics.inspect(source, registries);
                revision = source.revision();
            }
        } finally {
            if (remainingTarget != null) remainingTarget.close();
        }

        NbtCompound report = sink.toReport(PROFILE, source.revision(), revision, anyChanged,
                sink.decodeFailures(), metadataDeferred);
        report.put("remaining", remaining);
        return new Result(anyChanged, revision, report);
    }

    // =============================================================================================
    // region channel: palette ids and legacy properties
    // =============================================================================================

    private static boolean adaptRegionChunk(NbtCompound chunk, ChangeSink sink, String entry) {
        boolean changed = false;
        int chunkX = chunk.getInt("xPos");
        int chunkZ = chunk.getInt("zPos");
        NbtList sections = chunk.getList("sections", NbtElement.COMPOUND_TYPE);
        for (int s = 0; s < sections.size(); s++) {
            NbtCompound section = sections.getCompound(s);
            int sectionY = section.getByte("Y");
            if (!section.contains("block_states", NbtElement.COMPOUND_TYPE)) continue;
            NbtCompound blockStates = section.getCompound("block_states");
            NbtList palette = blockStates.getList("palette", NbtElement.COMPOUND_TYPE);
            for (int p = 0; p < palette.size(); p++) {
                NbtCompound entryTag = palette.getCompound(p);
                changed |= adaptPaletteEntry(entryTag, sink, entry, chunkX, chunkZ, sectionY);
            }
        }
        changed |= adaptBlockEntities(chunk, sink, entry);
        return changed;
    }

    /** Migrates one palette entry: canonical id first, then confirmed legacy properties. */
    private static boolean adaptPaletteEntry(NbtCompound entryTag, ChangeSink sink,
            String entry, int chunkX, int chunkZ, int sectionY) {
        boolean changed = false;
        String rawName = entryTag.getString("Name");
        CanonicalResolution<Block> block = canonicalize(Registries.BLOCK, rawName);
        String sample = entry + " palette";
        if (block == null) {
            sink.change(KIND_KEPT_UNRESOLVABLE, rawName, null, null, null, 1, sample);
        } else {
            if (!block.canonicalId().equals(normalizeId(rawName))) {
                entryTag.putString("Name", block.canonicalId());
                sink.change(KIND_CANONICALIZE_BLOCK, rawName, block.canonicalId(), null, null, 1, sample);
                changed = true;
            }
            if (entryTag.contains("Properties", NbtElement.COMPOUND_TYPE)) {
                changed |= adaptProperties(entryTag, block.value(), sink, entry, chunkX, chunkZ, sectionY);
            }
        }
        return changed;
    }

    /**
     * The legacy property whitelist. A property is dropped only when every fact is proven
     * against the live content: the block resolves, the property is genuinely absent from its
     * current state manager, and the (block family, property, value) triple is a confirmed
     * redundant legacy leftover. Anything else stays — including values whose meaning is real
     * behavioral data the current content cannot express.
     */
    private static boolean adaptProperties(NbtCompound entryTag, Block block, ChangeSink sink,
            String entry, int chunkX, int chunkZ, int sectionY) {
        boolean changed = false;
        StateManager<Block, net.minecraft.block.BlockState> manager = block.getStateManager();
        NbtCompound properties = entryTag.getCompound("Properties");
        // Copy the keys first: entries may be removed during the walk.
        List<String> keys = new ArrayList<>(properties.getKeys());
        for (String key : keys) {
            if (manager.getProperty(key) != null) continue; // a live property: never migration business
            String value = properties.getString(key);
            String position = "palette " + (chunkX * 16) + "," + (sectionY * 16) + "," + (chunkZ * 16) + " of " + entry;
            String blockId = Registries.BLOCK.getId(block).toString();
            if ("powered".equals(key) && block instanceof DoorPartBlock) {
                if ("false".equals(value)) {
                    properties.remove(key);
                    sink.change(KIND_DROP_REDUNDANT_PROPERTY, blockId, null, key, value, 1, position);
                    changed = true;
                } else {
                    // powered=true is a real fact of the old save the current door cannot
                    // express. It stays in place and keeps the archive honestly blocking.
                    sink.change(KIND_KEPT_BLOCKING_PROPERTY, blockId, null, key, value, 1, position);
                }
                continue;
            }
            if ("facing".equals(key) && block instanceof FoodPlatterBlock) {
                // The current platter has no orientation at all: dropping this changes how the
                // block renders, so it is audited as a behavioral change, not a redundancy.
                properties.remove(key);
                sink.change(KIND_DROP_BEHAVIORAL_PROPERTY, blockId, null, key, value, 1, position);
                changed = true;
            }
            // Every other unknown property stays untouched, migration or not.
        }
        if (properties.isEmpty()) {
            // An emptied Properties compound is re-serialized either way; keeping it is the
            // byte-faithful choice, and vanilla's lenient reader treats it as absent.
        }
        return changed;
    }

    // =============================================================================================
    // region channel: block entities — canonical type id plus container contents
    // =============================================================================================

    private static boolean adaptBlockEntities(NbtCompound chunk, ChangeSink sink, String entry) {
        boolean changed = false;
        NbtList blockEntities = chunk.getList("block_entities", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < blockEntities.size(); i++) {
            NbtCompound tag = blockEntities.getCompound(i);
            String sample = tag.getInt("x") + "," + tag.getInt("y") + "," + tag.getInt("z");
            changed |= adaptEntityId(tag, Registries.BLOCK_ENTITY_TYPE, KIND_CANONICALIZE_BLOCK_ENTITY, sink, sample);
            changed |= adaptItemShapes(tag, sink, sample);
        }
        return changed;
    }

    // =============================================================================================
    // entities channel: entity ids and their passenger trees
    // =============================================================================================

    private static boolean adaptEntityChunk(NbtCompound chunk, ChangeSink sink, String entry) {
        boolean changed = false;
        NbtList entities = chunk.getList("Entities", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < entities.size(); i++) {
            changed |= adaptEntityTree(entities.getCompound(i), sink, entry);
        }
        return changed;
    }

    /**
     * One entity subtree: its own id, the known item-carrying shapes of its NBT (mob
     * inventories, item frames, item entities, armor stand equipment, villager offers), then
     * the passenger tree. The walk is iterative with a depth cap, never recursive into the
     * unknown — keys outside the known shapes pass through untouched.
     */
    private static boolean adaptEntityTree(NbtCompound root, ChangeSink sink, String entry) {
        boolean changed = false;
        Deque<NbtCompound> pending = new ArrayDeque<>();
        Deque<Integer> depths = new ArrayDeque<>();
        pending.push(root);
        depths.push(0);
        while (!pending.isEmpty()) {
            NbtCompound entity = pending.pop();
            int depth = depths.pop();
            String sample = entityPosition(entity, entry);
            changed |= adaptEntityId(entity, Registries.ENTITY_TYPE, KIND_CANONICALIZE_ENTITY, sink, sample);
            changed |= adaptItemShapes(entity, sink, sample);
            if (depth < MAX_NBT_DEPTH) {
                NbtList passengers = entity.getList("Passengers", NbtElement.COMPOUND_TYPE);
                for (int i = 0; i < passengers.size(); i++) {
                    pending.push(passengers.getCompound(i));
                    depths.push(depth + 1);
                }
            }
        }
        return changed;
    }

    // =============================================================================================
    // Shared canonicalization helpers
    // =============================================================================================

    /**
     * Rewrites a registry id inside {@code tag}'s {@code id} key when — and only when — the
     * stored id resolves through a real registry alias to the same object the canonical id
     * names. Unresolvable ids are kept verbatim and counted, so a missing piece of content can
     * never silently become air or a missing entity.
     */
    private static <T> boolean adaptEntityId(NbtCompound tag, Registry<T> registry,
            String kind, ChangeSink sink, String sample) {
        if (!tag.contains("id", NbtElement.STRING_TYPE)) return false;
        String raw = tag.getString("id");
        CanonicalResolution<T> resolution = canonicalize(registry, raw);
        if (resolution == null) {
            // Absent or unresolvable: diagnostics jurisdiction. Only count ids that were
            // actually present — a missing id key is malformed NBT, not migration business.
            if (!raw.isEmpty()) {
                sink.change(KIND_KEPT_UNRESOLVABLE, raw, null, null, null, 1, sample);
            }
            return false;
        }
        if (resolution.canonicalId().equals(normalizeId(raw))) {
            return false;
        }
        tag.putString("id", resolution.canonicalId());
        sink.change(kind, raw, resolution.canonicalId(), null, null, 1, sample);
        return true;
    }

    /**
     * Known vanilla item-stack shapes only: {@code Items}/{@code Inventory} lists of stack
     * compounds, the singleton {@code Item} compound (item frames, item entities, snowman
     * equipment…), {@code ArmorItems}/{@code HandItems} equipment lists, the merchant
     * {@code Offers.Recipes} trade compounds, and — inside any already confirmed stack —
     * the component payloads that nest further stacks ({@code minecraft:container},
     * {@code minecraft:bundle_contents}, {@code minecraft:charged_projectiles}). No other
     * {@code id} key in the archive is migration business: unknown structures belong to
     * private protocols this migration must not guess at.
     */
    private static boolean adaptItemShapes(NbtCompound tag, ChangeSink sink, String sample) {
        boolean changed = false;
        Deque<NbtCompound> stacks = new ArrayDeque<>();
        Deque<Integer> depths = new ArrayDeque<>();
        collectStackList(tag, "Items", stacks, depths);
        collectStackList(tag, "Inventory", stacks, depths);
        collectStackList(tag, "ArmorItems", stacks, depths);
        collectStackList(tag, "HandItems", stacks, depths);
        collectStackCompound(tag, "Item", stacks, depths);
        if (tag.contains("Offers", NbtElement.COMPOUND_TYPE)) {
            NbtList recipes = tag.getCompound("Offers").getList("Recipes", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < recipes.size(); i++) {
                NbtCompound recipe = recipes.getCompound(i);
                collectStackCompound(recipe, "buy", stacks, depths);
                collectStackCompound(recipe, "buyB", stacks, depths);
                collectStackCompound(recipe, "sell", stacks, depths);
            }
        }
        while (!stacks.isEmpty()) {
            NbtCompound stack = stacks.pop();
            int depth = depths.pop();
            if (depth >= MAX_NBT_DEPTH) continue;
            changed |= adaptEntityId(stack, Registries.ITEM, KIND_CANONICALIZE_ITEM, sink, sample);
            if (stack.contains("components", NbtElement.COMPOUND_TYPE)) {
                NbtCompound components = stack.getCompound("components");
                for (String nestedKey : List.of("minecraft:container", "minecraft:bundle_contents",
                        "minecraft:charged_projectiles")) {
                    if (!components.contains(nestedKey, NbtElement.LIST_TYPE)) continue;
                    NbtList nested = components.getList(nestedKey, NbtElement.COMPOUND_TYPE);
                    for (int i = 0; i < nested.size(); i++) {
                        NbtCompound element = nested.getCompound(i);
                        // minecraft:container entries wrap the stack in an "item" compound.
                        if (element.contains("item", NbtElement.COMPOUND_TYPE)) {
                            stacks.push(element.getCompound("item"));
                            depths.push(depth + 1);
                        } else if (element.contains("id", NbtElement.STRING_TYPE)) {
                            stacks.push(element);
                            depths.push(depth + 1);
                        }
                    }
                }
            }
        }
        return changed;
    }

    private static void collectStackList(NbtCompound tag, String key,
            Deque<NbtCompound> stacks, Deque<Integer> depths) {
        if (!tag.contains(key, NbtElement.LIST_TYPE)) return;
        NbtList list = tag.getList(key, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            stacks.push(list.getCompound(i));
            depths.push(0);
        }
    }

    private static void collectStackCompound(NbtCompound tag, String key,
            Deque<NbtCompound> stacks, Deque<Integer> depths) {
        if (!tag.contains(key, NbtElement.COMPOUND_TYPE)) return;
        stacks.push(tag.getCompound(key));
        depths.push(0);
    }

    /**
     * Resolution triple check: the raw id must resolve to an object, the canonical id of that
     * object must resolve back to the identical instance, and the two must genuinely differ for
     * a rewrite to matter. The back-check is what makes a rewrite proof instead of hope: an
     * alias is honored exactly because the registry itself vouches the object is the same.
     *
     * <p>One confirmed legacy id needs a bridge before the registry aliases can take over:
     * {@code trainmurdermystery:small_train_door} does not resolve in the current registry.
     * Wathe's generic {@code trainmurdermystery:*} loop only mirrors entries it registers,
     * including {@code navy_steel_door}. Wathe separately registers
     * {@code wathe:small_train_door} as an alias of {@code wathe:navy_steel_door} in the block,
     * item and block-entity registries — the bridge therefore only rewrites the id text to
     * {@code wathe:small_train_door} and then lets the ordinary registry resolution prove the
     * rest. If that resolution ever stops yielding the navy door, the rewrite silently does
     * not happen and the id stays an honest unresolvable leftover instead.
     */
    private static final String LEGACY_TRAIN_DOOR_ID = "trainmurdermystery:small_train_door";
    private static final String WATHE_TRAIN_DOOR_ID = "wathe:small_train_door";

    private static <T> @Nullable CanonicalResolution<T> canonicalize(
            Registry<T> registry, String rawId) {
        CanonicalResolution<T> direct = resolveVerified(registry, rawId);
        if (direct != null) return direct;
        // The attached SRE lantern extension stores the same attachment/facing/light/water schema as Amendments.
        if (registry == Registries.BLOCK && "amendments:starrailexpress/wall_train_lantern".equals(normalizeId(rawId)))
            return resolveVerified(registry, "amendments:wall_lantern");
        // The bridge applies only to the registries Wathe actually aliases: block, item and
        // block entity. It is never a namespace rewrite — one exact legacy id, one exact hop.
        // SRE stores these entities under its historical TMM namespace; their SRE blocks remain SRE IDs.
        if (registry == Registries.BLOCK_ENTITY_TYPE) {
            String path = switch (normalizeId(rawId)) {
                case "trainmurdermystery:minigame_quest" -> "minigame_quest";
                case "trainmurdermystery:plane_wood_door" -> "plane_wood_door";
                case "trainmurdermystery:up_glass_door" -> "up_glass_door";
                case "trainmurdermystery:up_wood_door" -> "up_wood_door";
                default -> null;
            };
            if (path != null) return resolveVerified(registry, "starrailexpress:" + path);
        }
        if (LEGACY_TRAIN_DOOR_ID.equals(normalizeId(rawId))
                && (registry == Registries.BLOCK || registry == Registries.ITEM
                || registry == Registries.BLOCK_ENTITY_TYPE)) {
            return resolveVerified(registry, WATHE_TRAIN_DOOR_ID);
        }
        return null;
    }

    /** Resolves {@code rawId} and verifies the canonical id names the identical object. */
    private static <T> @Nullable CanonicalResolution<T> resolveVerified(
            Registry<T> registry, String rawId) {
        Identifier parsed = Identifier.tryParse(normalizeId(rawId));
        if (parsed == null) return null;
        T value = registry.getOrEmpty(parsed).orElse(null);
        if (value == null) return null;
        Identifier canonical = registry.getId(value);
        if (canonical == null) return null;
        // Strict identity verification: the canonical id must name the very same object.
        if (registry.getOrEmpty(canonical).map(found -> found != value).orElse(true)) {
            return null;
        }
        return new CanonicalResolution<>(value, canonical.toString());
    }

    private record CanonicalResolution<T>(T value, String canonicalId) {
    }

    /** Bare names are vanilla identifiers, like every vanilla registry lookup treats them. */
    private static String normalizeId(String id) {
        return id.indexOf(':') >= 0 ? id : "minecraft:" + id;
    }

    /** Chunk entries are {@code <channel>/<x>.<z>.nbt}; anything else is not a chunk payload. */
    private static boolean isChunkEntry(String channel, String entryName) {
        String prefix = channel + "/";
        if (!entryName.startsWith(prefix) || !entryName.endsWith(".nbt")) return false;
        String body = entryName.substring(prefix.length(), entryName.length() - ".nbt".length());
        int dot = body.indexOf('.');
        if (dot <= 0 || dot == body.length() - 1) return false;
        try {
            Integer.parseInt(body.substring(0, dot));
            Integer.parseInt(body.substring(dot + 1));
            return true;
        } catch (NumberFormatException notChunk) {
            return false;
        }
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

    // =============================================================================================
    // Bounded change aggregation
    // =============================================================================================

    /**
     * Aggregates occurrences per (kind, from, to, property, value) with the same bounding
     * discipline as the import diagnostics: at most {@link #MAX_CHANGE_TYPES} distinct types
     * are spelled out, each carrying at most {@link #MAX_SAMPLES_PER_CHANGE} samples, and
     * truncation can never make the report lie — {@code omitted} counts what fell off.
     */
    private static final class ChangeSink {
        private final Map<String, ChangeAggregate> changes = new LinkedHashMap<>();
        private long omitted;
        private long decodeFailures;
        private final List<String> decodeFailureEntries = new ArrayList<>();

        void change(String kind, String from, @Nullable String to,
                @Nullable String property, @Nullable String value, long count, String sample) {
            String key = kind + "|" + from + "|" + to + "|" + property + "|" + value;
            ChangeAggregate aggregate = changes.get(key);
            if (aggregate == null) {
                if (changes.size() >= MAX_CHANGE_TYPES) {
                    omitted++;
                    return;
                }
                aggregate = new ChangeAggregate(kind, from, to, property, value);
                changes.put(key, aggregate);
            }
            aggregate.count += count;
            if (aggregate.samples.size() < MAX_SAMPLES_PER_CHANGE) {
                aggregate.samples.add(sample);
            }
        }

        void noteDecodeFailure(String entry) {
            decodeFailures++;
            if (decodeFailureEntries.size() < MAX_SAMPLES_PER_CHANGE) {
                decodeFailureEntries.add(entry);
            }
        }

        long totalCount() {
            long total = 0;
            for (ChangeAggregate aggregate : changes.values()) total += aggregate.count;
            return total;
        }

        long decodeFailures() {
            return decodeFailures;
        }

        NbtCompound toReport(String profile, String sourceRevision, String revision,
                boolean changed, long undecodable, boolean metadataPresent) {
            NbtList list = new NbtList();
            List<ChangeAggregate> ordered = new ArrayList<>(changes.values());
            ordered.sort((a, b) -> {
                int byKind = a.kind.compareTo(b.kind);
                if (byKind != 0) return byKind;
                int byFrom = a.from.compareTo(b.from);
                if (byFrom != 0) return byFrom;
                String aTo = a.to == null ? "" : a.to;
                String bTo = b.to == null ? "" : b.to;
                return aTo.compareTo(bTo);
            });
            long totalCount = 0;
            for (ChangeAggregate aggregate : ordered) {
                totalCount += aggregate.count;
                NbtCompound change = new NbtCompound();
                change.putString("kind", aggregate.kind);
                change.putString("from", aggregate.from);
                if (aggregate.to != null) change.putString("to", aggregate.to);
                if (aggregate.property != null) change.putString("property", aggregate.property);
                if (aggregate.value != null) change.putString("value", aggregate.value);
                change.putLong("count", aggregate.count);
                NbtList samples = new NbtList();
                for (String sample : aggregate.samples) samples.add(NbtString.of(sample));
                change.put("samples", samples);
                list.add(change);
            }
            NbtCompound report = new NbtCompound();
            report.putString("profile", profile);
            report.putString("sourceRevision", sourceRevision);
            report.putString("revision", revision);
            report.putBoolean("changed", changed);
            report.put("changes", list);
            report.putLong("changeCount", totalCount);
            report.putLong("omitted", omitted);
            if (undecodable > 0) {
                report.putLong("decodeFailures", undecodable);
                NbtList entries = new NbtList();
                for (String entry : decodeFailureEntries) entries.add(NbtString.of(entry));
                report.put("decodeFailureSamples", entries);
            }
            report.putBoolean("metadataPresent", metadataPresent);
            return report;
        }
    }

    private static final class ChangeAggregate {
        final String kind;
        final String from;
        final @Nullable String to;
        final @Nullable String property;
        final @Nullable String value;
        long count;
        final List<String> samples = new ArrayList<>();

        ChangeAggregate(String kind, String from, @Nullable String to,
                @Nullable String property, @Nullable String value) {
            this.kind = kind;
            this.from = from;
            this.to = to;
            this.property = property;
            this.value = value;
        }
    }
}
