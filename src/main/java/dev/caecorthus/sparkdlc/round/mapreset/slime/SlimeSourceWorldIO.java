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
            DataResult<DimensionOptions> parsed = DimensionOptions.CODEC.parse(
                    RegistryOps.of(NbtOps.INSTANCE, registries), metadata.getCompound(DIMENSION_OPTIONS_KEY));
            if (parsed.result().isPresent()) {
                return Resolution.resolved(parsed.result().get());
            }
            return Resolution.broken("metadata DimensionOptions does not decode: "
                    + parsed.error().map(DataResult.Error::message).orElse("unknown error"));
        }
        if (levelData != null && levelData.contains("WorldGenSettings", NbtElement.COMPOUND_TYPE)) {
            DataResult<WorldGenSettings> parsed = decodeWorldGenSettings(registries, levelData.getCompound("WorldGenSettings"));
            if (parsed.result().isEmpty()) {
                return Resolution.broken("carried level.dat WorldGenSettings does not decode: "
                        + parsed.error().map(DataResult.Error::message).orElse("unknown error"));
            }
            RegistryKey<DimensionOptions> key = RegistryKey.of(RegistryKeys.DIMENSION, dimension);
            return parsed.result().get().dimensionOptionsRegistryHolder().getOrEmpty(key)
                    .map(Resolution::resolved)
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
                return Resolution.resolved(holder.getOrEmpty(exact).get());
            }
            if (holder.getOrEmpty(DimensionOptions.OVERWORLD).isPresent()) {
                return Resolution.resolved(holder.getOrEmpty(DimensionOptions.OVERWORLD).get());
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

    /** Encodes dimension options for the module-private catalog; server thread. */
    public static NbtCompound encodeDimensionOptions(DynamicRegistryManager registries, DimensionOptions options)
            throws IOException {
        DataResult<NbtElement> encoded = DimensionOptions.CODEC.encodeStart(
                RegistryOps.of(NbtOps.INSTANCE, registries), options);
        return encoded.result().filter(NbtCompound.class::isInstance).map(NbtCompound.class::cast)
                .orElseThrow(() -> new IOException("cannot encode DimensionOptions for the import catalog: "
                        + encoded.error().map(DataResult.Error::message).orElse("unknown error")));
    }

    /** Decodes catalog dimension options; invalid or incompatible payloads report BROKEN, never guess. */
    public static Resolution decodeDimensionOptions(DynamicRegistryManager registries, NbtCompound encoded) {
        DataResult<DimensionOptions> parsed = DimensionOptions.CODEC.parse(
                RegistryOps.of(NbtOps.INSTANCE, registries), encoded);
        if (parsed.result().isPresent()) {
            return Resolution.resolved(parsed.result().get());
        }
        return Resolution.broken("catalog DimensionOptions does not decode: "
                + parsed.error().map(DataResult.Error::message).orElse("unknown error"));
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
