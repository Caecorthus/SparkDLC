package dev.caecorthus.sparkdlc.round.mapreset.slime;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryOps;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.level.WorldGenSettings;
import net.minecraft.world.storage.RegionBasedStorage;
import net.minecraft.world.storage.StorageKey;
import org.jetbrains.annotations.Nullable;

/**
 * Registry-dependent import IO: resolving {@link DimensionOptions} without ever guessing,
 * materializing a template into a plain Anvil dimension directory, and the catalog codec.
 * Coordinates are never invented — when neither the template metadata nor a carried level.dat
 * can supply the dimension type and chunk generator, resolution reports {@link Status#ABSENT}
 * and the import stays a persisted draft. The configuration-less inbox is the single deliberate
 * exception: it falls back to an empty overworld placeholder (see
 * {@link #resolveInboxDimensionOptions}) because stalling as a draft would keep a plain world
 * copy out of the library forever, and the placeholder can never regenerate existing terrain.
 * 依赖注册表的导入 IO：绝不凭空猜测的 DimensionOptions 解析、把模板物化为普通 Anvil 维度目录、编目编解码。
 * 模板元数据与随附 level.dat 都无法提供维度类型/生成器时返回 ABSENT，导入保持持久草稿状态。
 * 无配置收件箱是唯一刻意的例外：它回退到空的主世界占位（见 {@link #resolveInboxDimensionOptions}），
 * 因为停滞为草稿会让普通世界副本永远进不了地图库，而占位绝不可能重新生成既有地形。
 */
public final class SlimeSourceWorldIO {

    /** Metadata key holding the {@code DimensionOptions.CODEC}-encoded compound (written by the snapshot). */
    public static final String DIMENSION_OPTIONS_KEY = "DimensionOptions";
    public static final String METADATA_ENTRY = "metadata.nbt";
    /** Key in the persisted catalog for the same codec payload. */
    static final String CATALOG_FORMAT = "sparkdlc-slime-import-catalog";
    static final int CATALOG_VERSION = 1;

    public enum Status { RESOLVED, ABSENT, BROKEN }

    public record Resolution(Status status, @Nullable DimensionOptions options, @Nullable String detail) {
        static Resolution resolved(DimensionOptions options) {
            return new Resolution(Status.RESOLVED, options, null);
        }

        static Resolution absent() {
            return new Resolution(Status.ABSENT, null, null);
        }

        static Resolution broken(String detail) {
            return new Resolution(Status.BROKEN, null, detail);
        }
    }

    private SlimeSourceWorldIO() {
    }

    // ---------------------------------------------------------------------------------------------
    // DimensionOptions resolution (server thread: needs live registries)
    // ---------------------------------------------------------------------------------------------

    private static DataResult<WorldGenSettings> decodeWorldGenSettings(DynamicRegistryManager registries, NbtCompound settings) {
        try {
            return WorldGenSettings.CODEC.parse(RegistryOps.of(NbtOps.INSTANCE, registries), settings);
        } catch (RuntimeException malformed) {
            // The native holder constructor throws for a missing overworld instead of returning DataResult.error.
            // 原生维度容器在缺少主世界时会直接抛异常；坏输入必须作为解码失败隔离，避免中断整批扫描。
            return DataResult.error(() -> "invalid dimension settings: " + malformed.getMessage());
        }
    }
    /**
     * Resolves the dimension options of one imported map in strict priority order:
     * template metadata {@code DimensionOptions} first, then the {@code WorldGenSettings.dimensions}
     * entry of a carried level.dat. Both are decoded with the server's live registry manager, so
     * references to missing dimension types or generators fail decoding instead of guessing.
     *
     * @param metadata  template metadata compound, or null for vanilla inputs
     * @param levelData raw {@code Data} compound of a carried level.dat, or null when absent
     */
    public static Resolution resolveDimensionOptions(DynamicRegistryManager registries,
            net.minecraft.util.Identifier dimension, @Nullable NbtCompound metadata, @Nullable NbtCompound levelData) {
        if (metadata != null && metadata.contains(DIMENSION_OPTIONS_KEY, NbtElement.COMPOUND_TYPE)) {
            NbtCompound encoded = metadata.getCompound(DIMENSION_OPTIONS_KEY);
            DataResult<DimensionOptions> parsed = DimensionOptions.CODEC.parse(
                    RegistryOps.of(NbtOps.INSTANCE, registries), encoded);
            if (parsed.result().isPresent()) {
                return finalized(registries, parsed.result().get());
            }
            // The panel reads this detail verbatim: a dangling dimension-type reference must name
            // its exact dependency id, because that is the one piece of information that tells the
            // administrator which datapack the source pack was paired with.
            // 面板原样展示这条细节：悬空的维度类型引用必须点名精确的依赖 ID，
            // 因为这是告诉管理员源包配套哪个数据包的唯一信息。
            String missing = missingDimensionTypeDetail(registries, encoded);
            String codecError = parsed.error().map(DataResult.Error::message).orElse("unknown error");
            return Resolution.broken("metadata DimensionOptions does not decode: "
                    + (missing != null ? missing + " (codec: " + codecError + ")" : codecError));
        }
        if (levelData != null && levelData.contains("WorldGenSettings", NbtElement.COMPOUND_TYPE)) {
            DataResult<WorldGenSettings> parsed = decodeWorldGenSettings(registries, levelData.getCompound("WorldGenSettings"));
            if (parsed.result().isEmpty()) {
                return Resolution.broken("carried level.dat WorldGenSettings does not decode: "
                        + parsed.error().map(DataResult.Error::message).orElse("unknown error"));
            }
            RegistryKey<DimensionOptions> key = RegistryKey.of(RegistryKeys.DIMENSION, dimension);
            return parsed.result().get().dimensionOptionsRegistryHolder().getOrEmpty(key)
                    .map(options -> finalized(registries, options))
                    .orElseGet(Resolution::absent);
        }
        return Resolution.absent();
    }

    /**
     * The dimension options of a configuration-less inbox input — a dimension-TYPE resolution in
     * strict priority order:
     *
     * <ol>
     *   <li>the input's own exact dimension entry of a carried level.dat — the map's terrain was
     *   written for this configuration, so it wins over every fallback;</li>
     *   <li>the overworld entry of the same level.dat — the overwhelmingly common drop is a plain
     *   singleplayer world whose terrain lives in the overworld configuration;</li>
     *   <li>the server's live dynamic registry, when a datapack declares the dimension;</li>
     *   <li>a safe placeholder: overworld dimension type over an empty flat generator.</li>
     * </ol>
     *
     * <p>The generator inside the returned options is only the resolution's evidence — the import
     * pipeline replaces it with the empty flat generator for every inbox import, because an
     * imported source world exists to edit authored terrain, never to continue worldgen: chunk
     * generation only ever applies where no record exists, and even that must stay blank.
     *
     * <p>An explicit but undecodable or wrongly-typed {@code WorldGenSettings} is BROKEN, never
     * papered over: the input is rejected with its original preserved, because silent fallback
     * would import a world under the wrong dimension semantics.
     * 无配置收件箱输入的维度选项解析——本质是维度类型解析：优先随附 level.dat 中本图条目与主世界条目，
     * 其次服务器动态注册表，最后安全占位（主世界类型+空平坦生成器）。返回选项内的生成器只是解析证据——
     * 导入流水线对每个收件箱导入都会换成空平坦生成器，因为导入的源世界存在是为了编辑既有地形，
     * 绝非继续世界生成：生成只作用于没有记录的位置，即便如此也必须保持空白。
     * 显式但无法解码或类型错误的 WorldGenSettings 视为损坏拒绝，绝不用回退掩盖。
     */
    public static Resolution resolveInboxDimensionOptions(DynamicRegistryManager registries,
            net.minecraft.util.Identifier dimension, @Nullable NbtCompound levelData) {
        if (levelData != null && levelData.contains("WorldGenSettings")) {
            if (!levelData.contains("WorldGenSettings", NbtElement.COMPOUND_TYPE)) {
                // An explicit WorldGenSettings of the wrong type is damaged configuration, never
                // missing configuration: falling back here would import a world under dimension
                // semantics its author never intended. 显式但类型错误的 WorldGenSettings 是损坏的
                // 配置而非缺失的配置：在这里回退会以作者从未想要的维度语义导入世界。
                return Resolution.broken("carried level.dat WorldGenSettings is not a compound");
            }
            DataResult<WorldGenSettings> parsed = decodeWorldGenSettings(registries, levelData.getCompound("WorldGenSettings"));
            if (parsed.result().isEmpty()) {
                return Resolution.broken("carried level.dat WorldGenSettings does not decode: "
                        + parsed.error().map(DataResult.Error::message).orElse("unknown error"));
            }
            var holder = parsed.result().get().dimensionOptionsRegistryHolder();
            RegistryKey<DimensionOptions> exact = RegistryKey.of(RegistryKeys.DIMENSION, dimension);
            if (holder.getOrEmpty(exact).isPresent()) {
                return finalized(registries, holder.getOrEmpty(exact).get());
            }
            if (holder.getOrEmpty(DimensionOptions.OVERWORLD).isPresent()) {
                return finalized(registries, holder.getOrEmpty(DimensionOptions.OVERWORLD).get());
            }
            // Decodable settings without any usable entry: treat as no explicit configuration
            // and fall through to the registry/placeholder fallbacks.
        }
        // A registry manager without the dimensions registry at all degrades to ABSENT, exactly
        // like an empty placeholder universe: absence is honest, a crash here would kill the
        // whole import batch. 连维度注册表本身都缺失的注册表管理器按 ABSENT 诚实降级——
        // 缺失是诚实的，在这里崩溃会摧毁整个导入批次。
        DimensionOptions registered = registries.getOptional(RegistryKeys.DIMENSION)
                .flatMap(registry -> registry.getOrEmpty(RegistryKey.of(RegistryKeys.DIMENSION, dimension)))
                .orElse(null);
        if (registered != null) {
            return Resolution.resolved(registered);
        }
        DimensionOptions placeholder = placeholderOptions(registries);
        return placeholder != null ? Resolution.resolved(placeholder) : Resolution.absent();
    }

    /**
     * The safe placeholder of a configuration-less inbox import: overworld dimension type over an
     * empty flat generator with zero layers. Null only when the session lacks the overworld
     * dimension type or the plains biome — a genuinely broken registry, where the draft
     * semantics remain the honest outcome. 无配置收件箱导入的安全占位：主世界维度类型叠加
     * 零层的空平坦生成器。仅在会话连主世界维度类型或平原生物群系都缺失时返回 null——
     * 真正损坏的注册表下，草稿语义才是诚实结局。
     */
    public static @Nullable DimensionOptions placeholderOptions(DynamicRegistryManager registries) {
        var type = registries.getOptional(RegistryKeys.DIMENSION_TYPE)
                .flatMap(registry -> registry.getEntry(net.minecraft.world.dimension.DimensionTypes.OVERWORLD))
                .orElse(null);
        var generator = emptyFlatGenerator(registries);
        return type == null || generator == null ? null : new DimensionOptions(type, generator);
    }

    /**
     * An empty flat generator: zero layers, no structures. Any chunk it would ever generate is
     * trivially cheap and void; existing region data is untouched because generators only apply
     * where no record exists. 零层无结构的空平坦生成器：任何由它生成的区块都廉价且为空；
     * 既有区域数据不受影响，因为生成器只作用于没有记录的位置。
     */
    public static net.minecraft.world.gen.chunk.@Nullable FlatChunkGenerator emptyFlatGenerator(
            DynamicRegistryManager registries) {
        var biome = registries.getOptional(RegistryKeys.BIOME)
                .flatMap(registry -> registry.getEntry(net.minecraft.world.biome.BiomeKeys.PLAINS))
                .orElse(null);
        if (biome == null) {
            return null;
        }
        var flat = new net.minecraft.world.gen.chunk.FlatChunkGeneratorConfig(
                java.util.Optional.of(net.minecraft.registry.entry.RegistryEntryList
                        .<net.minecraft.structure.StructureSet>of()),
                biome, List.of());
        flat.getLayers().clear();
        flat.updateLayerBlocks();
        return new net.minecraft.world.gen.chunk.FlatChunkGenerator(flat);
    }

    /**
     * The world seed inside a carried level.dat's {@code WorldGenSettings}: null when the key is
     * absent. Pure NBT extraction, safe on any thread; codec decoding happens on the server
     * thread during resolution. 随附 level.dat 中 WorldGenSettings 的世界种子：键缺失时为 null。
     * 纯 NBT 提取，任何线程安全；编解码在服务器线程解析时进行。
     */
    public static @Nullable Long extractWorldGenSeed(@Nullable NbtCompound levelData) {
        if (levelData == null || !levelData.contains("WorldGenSettings", NbtElement.COMPOUND_TYPE)) {
            return null;
        }
        NbtCompound settings = levelData.getCompound("WorldGenSettings");
        return settings.contains("seed", NbtElement.LONG_TYPE) ? settings.getLong("seed") : null;
    }

    /**
     * Encodes dimension options for the module-private catalog; server thread.
     *
     * <p>The dimension type is written as its own inline definition, never as a bare registry
     * reference: a reference only resolves on a server whose dimension-type registry already
     * carries the id, which is exactly what a map captured on a foreign server cannot assume —
     * the space-station generation's {@code wathe:fake_end} failure. Vanilla's own registry
     * element codec inlines any entry that does not belong to the live registry owner, so
     * re-encoding the same options with a direct entry produces the self-contained form a
     * datapack dimension file uses. The inline form is storage, never live state: resolution
     * ({@link #normalizeDimensionType}) matches the definition exactly against the server's
     * dimension-type registry before the options may create a world, because the client spawn
     * protocol physically cannot serialize a direct holder.
     * 维度类型写成自己的内联定义而不是裸注册表引用：引用只在维度类型注册表已带该 ID 的服务器上可解析，
     * 而这恰恰是异服捕获的地图无法假设的——空间站一代 wathe:fake_end 的失败正源于此。
     * vanilla 注册表元素编解码器对不属于当前注册表 owner 的条目本就内联编码，
     * 因此用直接条目重编码同一组选项得到的就是数据包维度文件的自包含形态。
     * 内联形态只是存储格式，绝不是运行形态：解析（{@link #normalizeDimensionType}）先把定义与服务器
     * 维度类型注册表逐项精确匹配，才允许用它创建世界，因为客户端重生协议物理上无法序列化 direct holder。
     */
    public static NbtCompound encodeDimensionOptions(DynamicRegistryManager registries, DimensionOptions options)
            throws IOException {
        DimensionOptions selfContained = new DimensionOptions(
                net.minecraft.registry.entry.RegistryEntry.of(options.dimensionTypeEntry().value()),
                options.chunkGenerator());
        DataResult<NbtElement> encoded = DimensionOptions.CODEC.encodeStart(
                RegistryOps.of(NbtOps.INSTANCE, registries), selfContained);
        return encoded.result().filter(NbtCompound.class::isInstance).map(NbtCompound.class::cast)
                .orElseThrow(() -> new IOException("cannot encode DimensionOptions for the import catalog: "
                        + encoded.error().map(DataResult.Error::message).orElse("unknown error")));
    }

    /**
     * The exact missing dependency of a dangling dimension-type reference, or null when the
     * payload carries no string reference the server's registry cannot supply. Inline compound
     * definitions need no registry at all, so they never produce this detail.
     */
    private static @Nullable String missingDimensionTypeDetail(DynamicRegistryManager registries, NbtCompound encoded) {
        if (!encoded.contains("type", NbtElement.STRING_TYPE)) {
            return null;
        }
        String typeId = encoded.getString("type");
        if (net.minecraft.util.Identifier.tryParse(typeId) == null) {
            return null; // a malformed id is the codec's own precise error
        }
        boolean available = registries.getOptional(RegistryKeys.DIMENSION_TYPE)
                .map(registry -> registry.containsId(net.minecraft.util.Identifier.of(typeId)))
                .orElse(false);
        if (available) {
            return null;
        }
        return "dimension type " + typeId + " is not available in this server's dimension type registry"
                + "; pair the definition datapack of the source pack, or use a capture whose dimension type is inlined";
    }

    /**
     * Normalizes decoded dimension options for live use: an inline-decoded dimension type is a
     * direct entry, and the client protocol (CommonPlayerSpawnInfo's registered-holder packet
     * codec) physically cannot serialize one. Every value here is therefore matched exactly —
     * field for field through the canonical codec encoding — against the server's dimension-type
     * registry and replaced by that registry's own reference. There is no fallback to a default
     * type and no ID guessing: an unmatched definition means this server cannot provide the
     * dimension semantics the map was authored for, so resolution is honestly BROKEN and the
     * definition itself stays in the detail for the panel.
     * 解码后的维度选项为实际使用归一化：内联解码出的维度类型是 direct 条目，
     * 而客户端协议（CommonPlayerSpawnInfo 的已注册 holder packet codec）物理上无法序列化它。
     * 因此这里把每个值与服务器维度类型注册表逐项精确匹配——按规范编码逐字段——换成注册表自己的引用。
     * 不回退默认类型、不按 ID 猜测：匹配不上的定义意味着此服务器无法提供地图创作时的维度语义，
     * 解析诚实地报 BROKEN，定义本身留在 detail 里供面板展示。
     */
    public static Resolution normalizeDimensionType(DynamicRegistryManager registries, DimensionOptions options) {
        var entry = options.dimensionTypeEntry();
        if (entry.getKeyOrValue().left().isPresent()) {
            return Resolution.resolved(options);
        }
        net.minecraft.world.dimension.DimensionType value = entry.value();
        DataResult<NbtElement> canonical = net.minecraft.world.dimension.DimensionType.CODEC.encodeStart(
                NbtOps.INSTANCE, value);
        if (canonical.result().isEmpty()) {
            return Resolution.broken("the inlined dimension type cannot even re-encode: "
                    + canonical.error().map(DataResult.Error::message).orElse("unknown error"));
        }
        NbtElement wanted = canonical.result().get();
        var registry = registries.getOptional(RegistryKeys.DIMENSION_TYPE).orElse(null);
        if (registry != null) {
            for (var key : registry.getKeys()) {
                var candidate = registry.getEntry(key).orElse(null);
                if (candidate == null) continue;
                DataResult<NbtElement> encoded = net.minecraft.world.dimension.DimensionType.CODEC.encodeStart(
                        NbtOps.INSTANCE, candidate.value());
                if (encoded.result().isPresent() && encoded.result().get().equals(wanted)) {
                    return Resolution.resolved(new DimensionOptions(candidate, options.chunkGenerator()));
                }
            }
        }
        return Resolution.broken("the inlined dimension type (min_y=" + value.minY() + ", height="
                + value.height() + ", effects=" + value.effects()
                + ") matches no dimension type registered on this server; it travels with the archive as its"
                + " own definition, so pairing the source pack's dimension_type definition makes it resolve exactly");
    }

    /**
     * Resolution finalization shared by every path: codec-resolved options pass through the
     * registered-holder normalization before they are handed to world creation or the network.
     */
    private static Resolution finalized(DynamicRegistryManager registries, DimensionOptions options) {
        return normalizeDimensionType(registries, options);
    }

    /** Decodes catalog dimension options; invalid or incompatible payloads report BROKEN, never guess. */
    public static Resolution decodeDimensionOptions(DynamicRegistryManager registries, NbtCompound encoded) {
        DataResult<DimensionOptions> parsed = DimensionOptions.CODEC.parse(
                RegistryOps.of(NbtOps.INSTANCE, registries), encoded);
        if (parsed.result().isPresent()) {
            return finalized(registries, parsed.result().get());
        }
        String missing = missingDimensionTypeDetail(registries, encoded);
        String codecError = parsed.error().map(DataResult.Error::message).orElse("unknown error");
        return Resolution.broken("catalog DimensionOptions does not decode: "
                + (missing != null ? missing + " (codec: " + codecError + ")" : codecError));
    }

    // ---------------------------------------------------------------------------------------------
    // Template materialization into a plain Anvil dimension directory (worker thread)
    // ---------------------------------------------------------------------------------------------

    /** Write seam mirroring the snapshot opener: the mixin invoker in production, reflection in tests. */
    interface RegionStorageAccess {
        RegionBasedStorage open(StorageKey key, Path directory) throws IOException;

        void write(RegionBasedStorage storage, ChunkPos position, NbtCompound tag) throws IOException;
    }

    private static volatile RegionStorageAccess regionStorageAccess;

    static void regionStorageAccessForTests(RegionStorageAccess access) {
        regionStorageAccess = access;
    }

    private static RegionStorageAccess access() {
        RegionStorageAccess override = regionStorageAccess;
        if (override != null) {
            return override;
        }
        return new RegionStorageAccess() {
            @Override
            public RegionBasedStorage open(StorageKey key, Path directory) throws IOException {
                return SlimeRegionStorageInvoker.sparkdlc$open(key, directory, false);
            }

            @Override
            public void write(RegionBasedStorage storage, ChunkPos position, NbtCompound tag) throws IOException {
                ((SlimeRegionStorageInvoker) (Object) storage).sparkdlc$write(position, tag);
            }
        };
    }

    /**
     * Materializes every entry of one template archive into {@code targetDir} as a plain vanilla
     * Anvil dimension directory: chunk records are written through the native region storage (never
     * re-serialized), entity records pass through the player filter, and {@code data/**} assets
     * land at the paths recorded in the metadata's {@code AssetPaths} map. The directory must not
     * exist yet — the caller owns rollback (it deletes the partial directory on failure).
     */
    public static void materializeTemplate(SlimeTemplateStore.Archive archive, NbtCompound metadata,
            String levelName, RegistryKey<net.minecraft.world.World> worldKey, Path targetDir,
            String mapId) throws IOException {
        if (Files.exists(targetDir)) {
            throw new IOException("materialization target already exists: " + targetDir);
        }
        Files.createDirectories(targetDir);
        Files.writeString(targetDir.resolve(SlimeImportLayout.MATERIALIZED_MARKER), mapId,
                java.nio.charset.StandardCharsets.UTF_8);

        RegionStorageAccess io = access();
        for (String channel : SlimeChunkIo.CHANNELS) {
            Path channelDir = targetDir.resolve(channel);
            boolean channelOpen = false;
            RegionBasedStorage storage = null;
            try {
                for (String entryName : archive.entries()) {
                    ChunkPos pos = parseEntryChunkPos(channel, entryName);
                    if (pos == null) {
                        continue;
                    }
                    if (!channelOpen) {
                        Files.createDirectories(channelDir);
                        storage = io.open(new StorageKey(levelName, worldKey, channel), channelDir);
                        channelOpen = true;
                    }
                    NbtCompound tag = SlimeNbt.decode(archive.read(entryName));
                    if (channel.equals("entities")) {
                        tag = SlimeImportValidator.stripPlayers(tag);
                    }
                    io.write(storage, pos, tag);
                }
            } finally {
                if (storage != null) {
                    try {
                        storage.close();
                    } catch (IOException closeFailure) {
                        // Closing flushes the native writer; a flush failure must surface.
                        throw closeFailure;
                    }
                }
            }
        }

        writeDataAssets(archive, metadata, targetDir);
    }

    /** Entry names are {@code <channel>/<x>.<z>.nbt}; returns the chunk position for one channel or null. */
    static @Nullable ChunkPos parseEntryChunkPos(String channel, String entryName) {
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
            return new ChunkPos(Integer.parseInt(body.substring(0, dot)), Integer.parseInt(body.substring(dot + 1)));
        } catch (NumberFormatException notChunk) {
            return null;
        }
    }

    /**
     * Restores {@code data/**} files exactly where {@code AssetPaths} maps them, with the same
     * containment checks the runtime restore uses. Assets without a mapping are skipped — the map
     * is the single source of truth — except plain {@code assets/data/...} entries which map to
     * themselves by construction.
     */
    /**
     * Pure validation of the AssetPaths table against the archive, shared by materialization
     * and by the template-import preparation: every mapped path must live strictly inside
     * {@code data/}, carry no separators or drive syntax that could relocate it, and point at
     * an entry the archive actually carries. The escape verdict uses the normalized form, so
     * {@code data/../evil.dat} is refused by the same containment proof the writer performs.
     */
    public static void validateDataAssetPaths(SlimeTemplateStore.Archive archive, NbtCompound metadata)
            throws IOException {
        NbtCompound paths = metadata.getCompound("AssetPaths");
        for (String entryName : paths.getKeys()) {
            String relative = paths.getString(entryName);
            if (!relative.startsWith("data/") || relative.indexOf('\\') >= 0 || relative.indexOf(':') >= 0
                    || !archive.has(entryName)) {
                throw new IOException("invalid or unmapped map data path in Slime template: " + relative);
            }
            Path normalized = java.nio.file.Path.of(relative).normalize();
            if (!normalized.startsWith("data")) {
                throw new IOException("Slime map data escaped the world directory: " + relative);
            }
        }
    }

    private static void writeDataAssets(SlimeTemplateStore.Archive archive, NbtCompound metadata, Path targetDir)
            throws IOException {
        NbtCompound paths = metadata.getCompound("AssetPaths");
        for (String entryName : paths.getKeys()) {
            String relative = paths.getString(entryName);
            if (!relative.startsWith("data/") || relative.indexOf('\\') >= 0 || relative.indexOf(':') >= 0
                    || !archive.has(entryName)) {
                throw new IOException("invalid or unmapped map data path in Slime template: " + relative);
            }
            Path target = targetDir.resolve(relative).normalize();
            // Both sides normalize: a target dir handed in with dot segments (the runtime passes
            // save-root-relative paths around) must not defeat the containment check by string
            // shape. The escape rejection itself is unchanged: a normalized path outside data/
            // never starts with the normalized data root.
            Path dataRoot = targetDir.resolve("data").normalize();
            if (!target.startsWith(dataRoot)) {
                throw new IOException("Slime map data escaped the world directory");
            }
            Files.createDirectories(target.getParent());
            Files.write(target, archive.read(entryName));
        }
    }


    // ---------------------------------------------------------------------------------------------
    // Directory hygiene
    // ---------------------------------------------------------------------------------------------

    /** Deletes one directory tree; never follows symbolic links (they are refused at scan time). */
    public static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        // Links are removed, never followed: a link standing where the folder should be is unlinked and
        // what it points at is left alone, and the walk below does not descend through links either.
        // 链接只会被移除，绝不跟随：占据目录位置的链接只解除链接，其指向的内容原样保留；下面的遍历同样不会穿过链接。
        if (Files.isSymbolicLink(root)) {
            Files.delete(root);
            return;
        }
        List<Path> entries;
        try (var walk = Files.walk(root)) {
            entries = walk.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path entry : entries) {
            Files.deleteIfExists(entry);
        }
    }
}
