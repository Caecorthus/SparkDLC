package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeChunkLoadingManagerInvoker;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeRegionStorageInvoker;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerAccessor;
import dev.caecorthus.sparkdlc.mixin.round.mapreset.SlimeServerWorldAccessor;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.caecorthus.sparkdlc.SparkDLC;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerEntityManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.level.ServerWorldProperties;
import net.minecraft.world.level.storage.LevelStorage;
import net.minecraft.world.storage.RegionBasedStorage;
import net.minecraft.world.storage.StorageKey;
import org.jetbrains.annotations.Nullable;

/**
 * Captures the complete live scene of one native {@link ServerWorld} into the read-only
 * {@link SlimeTemplateStore}.
 *
 * <p>Three steps, two threads:
 *
 * <ul>
 *   <li>{@link #capture(ServerWorld)} runs on the server thread in one uninterrupted stretch:
 *   the entity manager is flushed, the world is saved natively, and the region files are frozen
 *   through {@link SlimeChunkIo#lockSource} before any other tick may interleave. Small metadata
 *   (level properties, game rules, wathe world components), every {@code data/**} file and the
 *   live entity snapshot are copied into memory while the lock is held.</li>
 *   <li>{@link Capture#write(SlimeTemplateStore)} then runs on a background thread. It first
 *   copies the region, entities and POI files into a private spool folder, hashing them on the
 *   way, and releases the snapshot lock the moment the copy ends: the source world's saving is
 *   held for a file copy, not for the compression of the whole map.</li>
 *   <li>Still on the background thread, the chunk records are streamed out of the spool through
 *   a native {@link RegionBasedStorage} reader into the store writer, and the spool is deleted.
 *   {@link Capture#close()} cancels a write still in flight (the server-shutdown path).</li>
 * </ul>
 *
 * <p>三个步骤、两条线程：服务器线程上 flush、保存并加锁，把小元数据、{@code data/**} 和实体快照读进内存；
 * 后台线程先把 region / entities / poi 文件复制到私有暂存目录并同时求哈希，复制一结束就释放快照锁
 * ——源世界的保存只被一次文件复制挡住，而不是整张地图的压缩；随后仍在后台线程从暂存目录流式读出区块写入模板，
 * 最后删除暂存目录。
 *
 * <p>Nothing is re-serialized from scratch: chunk NBT bytes are the exact native region-file
 * records (sections, block entities, scheduled ticks, POI, heightmaps and unknown mod fields
 * included), so a capture/restore round trip loses no data the original world had.
 */
public final class SlimeMapSnapshot {

    private static final Pattern REGION_FILE = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private static final Pattern EXTERNAL_FILE = Pattern.compile("c\\.(-?\\d+)\\.(-?\\d+)\\.mcc");
    /** Where captures park their private copy of the source region files, under the save root. */
    static final String SPOOL_DIRECTORY = "sparkdlc/slime-capture-spool";
    private static final String METADATA_ENTRY = "metadata.nbt";
    private static final String ASSET_PREFIX = "assets/";
    private static final String ASSET_ENCODED_PREFIX = "assets/enc/";

    private SlimeMapSnapshot() {
    }

    /**
     * Opens a native region-file reader for one channel. In production this is the mixin
     * constructor invoker; tests running without the mixin runtime install a reflective delegate
     * instead. Never null outside of class initialization.
     */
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
        return SlimeRegionStorageInvoker.sparkdlc$open(key, directory, false);
    }

    /** Server-thread barrier shared by initial capture and editor publication. / 首次捕获和编辑器发布共用的服务端保存屏障。 */
    static void flushWorld(ServerWorld source) {
        // Settle entity IO first so the chunk save below sees complete entity state.
        ServerEntityManager<Entity> entityManager =
                ((SlimeServerWorldAccessor) source).sparkdlc$getEntityManager();
        entityManager.flush();
        // C2ME can defer this snapshot until the next tick. A same-tick edit must be in the save list now.
        // C2ME 可能把区块列表的刷新延后到下一刻。本刻刚加载并编辑的区块必须立即进入保存列表。
        ((SlimeChunkLoadingManagerInvoker) source.getChunkManager().chunkLoadingManager).sparkdlc$updateHolderMap();
        source.save(null, true, false);
    }

    /**
     * Captures the current scene of {@code source}. <b>Server thread only.</b>
     *
     * <p>Sequence inside one server-thread task: entity manager flush, native world save,
     * snapshot lock on the dimension's region storage, then the small-metadata copies. The lock
     * guarantees the on-disk chunk records cannot change while {@link Capture#write} streams
     * them on another thread; any failure before this method returns releases the lock again.
     *
     * @throws IOException if flushing, saving, locking or metadata capture fails
     */
    public static Capture capture(ServerWorld source) throws IOException {
        MinecraftServer server = source.getServer();
        if (server == null || !server.isOnThread()) {
            throw new IllegalStateException("SlimeMapSnapshot.capture must run on the server thread");
        }

        flushWorld(source);

        RegistryKey<World> worldKey = source.getRegistryKey();
        LevelStorage.Session session = ((SlimeServerAccessor) server).sparkdlc$getSession();
        Path worldRoot = session.getWorldDirectory(worldKey);
        SlimeChunkIo.SnapshotLock lock = SlimeChunkIo.lockSource(worldRoot);
        try {
            int dataVersion = SharedConstants.getGameVersion().getSaveVersion().getId();
            NbtCompound metadata = captureMetadata(server, source, dataVersion);
            Map<String, byte[]> assets = copyDataAssets(worldRoot);
            // The manifest rows describe the files on disk, so they are taken before the shared
            // world data is folded into the asset map. / 清单行描述的是磁盘上的文件，所以在把共享世界数据
            // 并入资源表之前生成。
            SlimeSourceManifest.Builder manifest = new SlimeSourceManifest.Builder();
            for (Map.Entry<String, byte[]> asset : assets.entrySet()) {
                SlimeSourceManifest.addDataFile(manifest, asset.getKey(), asset.getValue());
            }
            SlimeSharedWorldData.capture(source, assets);
            Map<ChunkPos, List<NbtCompound>> entities = captureEntities(source);
            Path spoolRoot = server.getSavePath(WorldSavePath.ROOT).resolve(SPOOL_DIRECTORY);
            return new Capture(worldKey, worldRoot, session.getDirectoryName(), dataVersion,
                    metadata, assets, entities, lock, manifest, spoolRoot, null);
        } catch (IOException | RuntimeException e) {
            lock.close();
            throw e;
        }
    }

    /** Captures an unloaded source's saved files without constructing or saving a world. Worker thread. */
    static Capture captureSavedDirectory(RegistryKey<World> key, Path directory, String levelName,
            NbtCompound metadata, Path spoolRoot, SlimeImportValidator.DirectoryStamp stamp) throws IOException {
        SlimeImportValidator.refuseSymlinks(directory);
        SlimeImportValidator.requireWorldNotInUse(directory);
        SlimeChunkIo.SnapshotLock lock = SlimeChunkIo.lockSource(directory);
        try {
            Map<String, byte[]> assets = copyDataAssets(directory);
            SlimeSourceManifest.Builder manifest = new SlimeSourceManifest.Builder();
            for (var asset : assets.entrySet()) SlimeSourceManifest.addDataFile(manifest, asset.getKey(), asset.getValue());
            if (!stamp.equals(SlimeImportValidator.directoryStamp(directory))) throw new IOException("The source directory changed while being read; retry when copying has finished");
            return new Capture(key, directory, levelName, metadata.getInt("DataVersion"), metadata,
                    assets, Map.of(), lock, manifest, spoolRoot, stamp);
        } catch (IOException | RuntimeException failure) {
            lock.close();
            throw failure;
        }
    }

    /** The frozen scene of one capture: immutable input for one background write. */
    public static final class Capture implements AutoCloseable {
        private final RegistryKey<World> worldKey;
        private final Path worldRoot;
        private final String levelName;
        private final int dataVersion;
        private final NbtCompound metadata;
        private final Map<String, byte[]> assets;
        private final Map<ChunkPos, List<NbtCompound>> entities;
        private final SlimeChunkIo.SnapshotLock lock;
        private final SlimeSourceManifest.Builder manifest;
        private final Path spoolRoot;
        private final @Nullable SlimeImportValidator.DirectoryStamp savedStamp;
        private final SlimeDataUpgrades.Session upgrades;

        private boolean written;
        private boolean closed;

        private Capture(RegistryKey<World> worldKey, Path worldRoot, String levelName, int dataVersion,
                NbtCompound metadata, Map<String, byte[]> assets, Map<ChunkPos, List<NbtCompound>> entities,
                SlimeChunkIo.SnapshotLock lock, SlimeSourceManifest.Builder manifest, Path spoolRoot,
                @Nullable SlimeImportValidator.DirectoryStamp savedStamp) throws IOException {
            this.worldKey = worldKey;
            this.worldRoot = worldRoot;
            this.levelName = levelName;
            this.dataVersion = dataVersion;
            this.metadata = metadata;
            this.assets = assets;
            this.entities = entities;
            this.lock = lock;
            this.manifest = manifest;
            this.spoolRoot = spoolRoot;
            this.savedStamp = savedStamp;
            int sourceVersion = SlimeImportValidator.extractDataVersion(metadata.getCompound("Properties"));
            this.upgrades = SlimeDataUpgrades.session(worldKey.getValue(),
                    sourceVersion > 0 ? sourceVersion : dataVersion);
        }

        /**
         * The live metadata tree of this capture. The first-capture migration of a legacy map adjusts it on the
         * server thread before {@link #write} is handed to another thread; nothing may touch it afterwards.
         * 本次捕获的元数据树（非副本）。旧地图的首次捕获迁移在服务端线程上、{@link #write} 交给其他线程之前调整它；之后不得再改动。
         */
        NbtCompound metadata() {
            return metadata;
        }

        /**
         * Streams the captured scene into the store. Safe to run on a background thread; must be
         * called at most once. The store identity is the source dimension's namespaced id (for
         * example {@code minecraft:overworld}), matching the {@code MapId} inside the metadata.
         * The snapshot lock is released as soon as the source files are copied, long before this
         * returns; when it returns — normally or exceptionally — the lock is released for certain
         * and the spool is gone.
         *
         * @throws IOException if the capture was cancelled/closed first, the scan fails, or the
         *         store rejects the write; the previously published template is never affected
         */
        public SlimeTemplateStore.Published write(SlimeTemplateStore store) throws IOException {
            synchronized (this) {
                if (written) {
                    throw new IOException("capture was already written");
                }
                written = true;
                if (closed) {
                    throw new IOException("capture was closed before writing");
                }
            }
            String mapId = worldKey.getValue().toString();
            try {
                return writeEntries(store, mapId);
            } finally {
                close();
            }
        }

        private SlimeTemplateStore.Published writeEntries(SlimeTemplateStore store, String mapId)
                throws IOException {
            ensureOpen();
            Path spool = spoolRoot.resolve(java.util.UUID.randomUUID().toString().replace("-", ""));
            // A first capture compresses at the faster capture level: see
            // SlimeTemplateStore.CAPTURE_ZSTD_LEVEL. / 首次捕获使用较快的捕获压缩等级。
            SlimeTemplateStore.Writer writer = savedStamp == null ? store.beginCapture(mapId) : store.beginNewCapture(mapId);
            try {
                // Step one, under the snapshot lock: copy the region files aside. Nothing is
                // decoded or compressed while the source world's saving waits.
                // 第一步，持有快照锁：把区域文件复制到一旁。源世界的保存在等待期间，这里不解码也不压缩。
                List<String> channels = copySourceToSpool(spool);
                requireSavedSourceUnchanged();
                if (!lock.releaseIntact()) {
                    throw new IOException("the source world of " + mapId + " wrote to its region files while"
                            + " they were being copied for the capture (a save waited longer than "
                            + SlimeChunkIo.snapshotWaitMillis() + " ms, or the server is stopping);"
                            + " nothing was published");
                }

                // Step two, lock released: everything below reads the spool only.
                // 第二步，锁已释放：以下只读暂存目录。
                Map<String, String> assetPaths = writeAssets(writer);

                Map<ChunkPos, List<NbtCompound>> pendingEntities =
                        new HashMap<>(copyCapture(entities));
                for (String channel : channels) {
                    writeChannel(writer, channel, spool.resolve(channel), pendingEntities);
                }
                // Entity-only chunks outside every existing entities region file still need records.
                for (Map.Entry<ChunkPos, List<NbtCompound>> remaining : sortedChunks(pendingEntities)) {
                    if (remaining.getValue().isEmpty()) {
                        continue;
                    }
                    ChunkPos pos = remaining.getKey();
                    NbtCompound synthesized = SlimeEntityCapture.mergeEntitiesChunk(
                            null, remaining.getValue(), dataVersion, pos.x, pos.z);
                    writer.put(SlimeChunkIo.entry("entities", pos), SlimeNbt.encode(synthesized));
                }

                writer.put(SlimeSourceManifest.ENTRY, manifest.encode(mapId));
                metadata.put("AssetPaths", assetPathsNbt(assetPaths));
                NbtCompound upgradedMetadata = upgrades.metadata(metadata);
                if (upgrades.changed()) upgradedMetadata.put("DataUpgrades", upgrades.report());
                writer.put(METADATA_ENTRY, SlimeNbt.encode(upgradedMetadata));

                ensureOpen();
                requireSavedSourceUnchanged();
                return writer.publish();
            } finally {
                try {
                    writer.close();
                } finally {
                    deleteSpool(spool);
                }
            }
        }

        /**
         * Copies every region and oversized-chunk file of the three channels into the spool,
         * recording size and SHA-256 of each as it passes. Runs under the snapshot lock, so the
         * bytes copied are exactly the save point the server thread flushed.
         * 把三个通道的所有区域文件和超大区块文件复制进暂存目录，途中记录各自的大小和 SHA-256。在快照锁下进行，
         * 所以复制到的字节正是服务器线程 flush 出的那个存档点。
         *
         * @return the channels that exist in the source world
         */
        private List<String> copySourceToSpool(Path spool) throws IOException {
            List<String> channels = new ArrayList<>();
            byte[] buffer = new byte[1 << 20];
            for (String channel : SlimeChunkIo.CHANNELS) {
                Path channelDir = worldRoot.resolve(channel);
                if (!Files.isDirectory(channelDir)) {
                    continue;
                }
                channels.add(channel);
                Path target = spool.resolve(channel);
                Files.createDirectories(target);
                List<Path> files;
                try (Stream<Path> stream = Files.list(channelDir)) {
                    files = stream.sorted(Comparator.comparing(path -> path.getFileName().toString())).toList();
                }
                for (Path file : files) {
                    String name = file.getFileName().toString();
                    if (!REGION_FILE.matcher(name).matches() && !EXTERNAL_FILE.matcher(name).matches()) {
                        continue; // not a native record; captures never read it and retirement never deletes it
                    }
                    if (!Files.isRegularFile(file)) {
                        continue;
                    }
                    ensureOpen();
                    if (lock.broken()) {
                        throw new IOException("the snapshot lock of " + worldKey.getValue()
                                + " was taken away while the source files were being copied; nothing was published");
                    }
                    MessageDigest digest = SlimeSourceManifest.sha256();
                    long size = 0;
                    try (InputStream input = Files.newInputStream(file);
                            OutputStream output = Files.newOutputStream(target.resolve(name),
                                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                        int read;
                        while ((read = input.read(buffer)) >= 0) {
                            digest.update(buffer, 0, read);
                            output.write(buffer, 0, read);
                            size += read;
                        }
                    }
                    manifest.file(channel + "/" + name, size, SlimeSourceManifest.hex(digest.digest()), null);
                }
            }
            return channels;
        }

        /** Streams one channel directory region file by region file, chunk by chunk. */
        private void writeChannel(SlimeTemplateStore.Writer writer, String channel, Path channelDir,
                Map<ChunkPos, List<NbtCompound>> pendingEntities) throws IOException {
            if (!Files.isDirectory(channelDir)) {
                return;
            }
            StorageKey key = new StorageKey(levelName, worldKey, channel);
            RegionBasedStorage storage = openRegionStorage(key, channelDir);
            try {
                List<Path> regionFiles;
                try (Stream<Path> stream = Files.list(channelDir)) {
                    regionFiles = stream
                            .filter(path -> REGION_FILE.matcher(path.getFileName().toString()).matches())
                            .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                            .toList();
                }
                for (Path regionFile : regionFiles) {
                    int[] regionCoords = parseRegionFileName(regionFile.getFileName().toString());
                    if (regionCoords == null) {
                        continue;
                    }
                    ensureOpen();
                    // The decoded content of this region file as it was on disk, for the source
                    // manifest: the records are decoded here anyway.
                    // 该区域文件在磁盘上的解码内容，供源清单使用：记录本来就在这里解码。
                    SlimeSourceManifest.RegionContent content = new SlimeSourceManifest.RegionContent();
                    String manifestPath = channel + "/" + regionFile.getFileName();
                    boolean[] expected = readExpectedSlots(regionFile);
                    if (expected == null) {
                        manifest.content(manifestPath, content.finish());
                        continue; // untouched zero-length region file: no records exist at all
                    }
                    int regionX = regionCoords[0];
                    int regionZ = regionCoords[1];
                    for (int localX = 0; localX < 32; localX++) {
                        for (int localZ = 0; localZ < 32; localZ++) {
                            int index = localX + localZ * 32;
                            boolean expectData = expected[index];
                            if (!expectData) {
                                // No sector reserved: nothing was ever written for this slot.
                                ChunkPos emptyPos = new ChunkPos(regionX * 32 + localX, regionZ * 32 + localZ);
                                if (channel.equals("entities")) {
                                    // Live entities can still exist in an otherwise unrecorded chunk.
                                    List<NbtCompound> capturedOnly = pendingEntities.remove(emptyPos);
                                    if (capturedOnly != null && !capturedOnly.isEmpty()) {
                                        NbtCompound merged = SlimeEntityCapture.mergeEntitiesChunk(
                                                null, capturedOnly, dataVersion, emptyPos.x, emptyPos.z);
                                        writer.put(SlimeChunkIo.entry(channel, emptyPos),
                                                SlimeNbt.encode(merged));
                                    }
                                }
                                continue;
                            }
                            ChunkPos pos = new ChunkPos(regionX * 32 + localX, regionZ * 32 + localZ);
                            NbtCompound disk = storage.getTagAt(pos);
                            if (disk == null) {
                                // The location header promises a record here: a null read means the
                                // data is corrupt or truncated. Never publish a template missing it.
                                throw new IOException("region file " + regionFile.getFileName()
                                        + " slot (" + localX + "," + localZ + ") reserves sectors but"
                                        + " the chunk record at " + pos.x + "," + pos.z
                                        + " is unreadable or corrupt in channel " + channel);
                            }
                            content.chunk(index, disk);
                            disk = upgrades.record(channel, disk, "saved " + channel + " chunk " + pos.x + "," + pos.z);
                            List<NbtCompound> captured =
                                    channel.equals("entities") ? pendingEntities.remove(pos) : null;
                            byte[] bytes;
                            if (captured == null || captured.isEmpty()) {
                                bytes = SlimeNbt.encode(disk);
                            } else {
                                NbtCompound merged = SlimeEntityCapture.mergeEntitiesChunk(
                                        disk, captured, dataVersion, pos.x, pos.z);
                                bytes = SlimeNbt.encode(merged);
                            }
                            writer.put(SlimeChunkIo.entry(channel, pos), bytes);
                        }
                    }
                    manifest.content(manifestPath, content.finish());
                }
            } finally {
                try {
                    storage.close();
                } catch (IOException ignored) {
                    // Closing a read-only native reader must not mask the capture's own failure.
                }
            }
        }

        /**
         * Copies the pre-read {@code data/**} bytes into the archive. Every file gets an entry in
         * the {@code AssetPaths} map — restore relies on this map instead of guessing — using the
         * plain {@code assets/data/...} name when the store accepts it and a base64url-encoded
         * fallback otherwise.
         */
        private Map<String, String> writeAssets(SlimeTemplateStore.Writer writer) throws IOException {
            Map<String, String> assetPaths = new LinkedHashMap<>();
            for (Map.Entry<String, byte[]> asset : new java.util.TreeMap<>(assets).entrySet()) {
                String relative = asset.getKey();
                byte[] upgradedBytes = upgrades.asset(relative, asset.getValue());
                String direct = ASSET_PREFIX + relative;
                String entry;
                try {
                    writer.put(direct, upgradedBytes);
                    entry = direct;
                } catch (IllegalArgumentException rejected) {
                    // The store refuses whitespace/control/reserved-segment names; those files keep
                    // their bytes under a base64url identity and the original path in AssetPaths.
                    entry = encodeAssetEntryName(relative);
                    writer.put(entry, upgradedBytes);
                }
                assetPaths.put(entry, relative);
            }
            return assetPaths;
        }

        private void requireSavedSourceUnchanged() throws IOException {
            if (savedStamp != null) {
                SlimeImportValidator.requireWorldNotInUse(worldRoot);
                if (!savedStamp.equals(SlimeImportValidator.directoryStamp(worldRoot)))
                    throw new IOException("The source directory changed during capture; nothing was published");
            }
        }

        private void ensureOpen() throws IOException {
            synchronized (this) {
                if (closed) {
                    throw new IOException("capture was closed; the snapshot is no longer consistent");
                }
            }
        }

        /**
         * Releases the snapshot lock immediately. Idempotent and safe from any thread; the
         * server-shutdown path calls this so native saving is never blocked by a stray capture.
         * A write still in flight will fail instead of publishing a torn snapshot.
         */
        @Override
        public void close() {
            synchronized (this) {
                if (closed) {
                    return;
                }
                closed = true;
            }
            lock.close();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Server-thread capture helpers
    // ---------------------------------------------------------------------------------------------

    /**
     * Builds {@code metadata.nbt}: the full native level-data clone with the source dimension's
     * live values overlaid, plus the wathe world components. Nothing is parsed down or rebuilt —
     * every key the original save had survives in {@code Properties}.
     */
    private static NbtCompound captureMetadata(MinecraftServer server, ServerWorld source, int dataVersion) {
        NbtCompound metadata = new NbtCompound();
        metadata.putString("MapId", source.getRegistryKey().getValue().toString());
        metadata.putInt("DataVersion", dataVersion);
        metadata.putInt("TemplateSchema", 2);
        metadata.putLong("Seed", source.getSeed());
        metadata.put("DimensionOptions", SlimeMapConfiguration.dimensionOptions(source));
        metadata.put("MapConfiguration", SlimeMapConfiguration.capture(source));
        NbtCompound definition = mapDefinition(source);
        if (!definition.isEmpty()) metadata.put("MapDefinition", definition);

        NbtCompound properties = server.getSaveProperties().cloneWorldNbt(source.getRegistryManager(), null);
        ServerWorldProperties worldProperties = (ServerWorldProperties) source.getLevelProperties();
        properties.putLong("Time", worldProperties.getTime());
        properties.putLong("DayTime", worldProperties.getTimeOfDay());
        properties.putBoolean("raining", worldProperties.isRaining());
        properties.putBoolean("thundering", worldProperties.isThundering());
        properties.putInt("rainTime", worldProperties.getRainTime());
        properties.putInt("thunderTime", worldProperties.getThunderTime());
        properties.putInt("clearWeatherTime", worldProperties.getClearWeatherTime());
        properties.putInt("SpawnX", worldProperties.getSpawnPos().getX());
        properties.putInt("SpawnY", worldProperties.getSpawnPos().getY());
        properties.putInt("SpawnZ", worldProperties.getSpawnPos().getZ());
        properties.putFloat("SpawnAngle", worldProperties.getSpawnAngle());
        GameRules rules = source.getGameRules();
        properties.put("GameRules", rules.toNbt());
        source.getWorldBorder().write().writeNbt(properties);
        metadata.put("Properties", properties);

        NbtCompound mapVariables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(source).writeToNbt(mapVariables, source.getRegistryManager());
        metadata.put("MapVariables", mapVariables);
        NbtCompound mapEnhancements = new NbtCompound();
        MapEnhancementsWorldComponent.KEY.get(source).writeToNbt(mapEnhancements, source.getRegistryManager());
        metadata.put("MapEnhancements", mapEnhancements);
        NbtCompound gameSettings = new NbtCompound();
        GameWorldComponent.KEY.get(source).writeToNbt(gameSettings, source.getRegistryManager());
        metadata.put("GameSettings", gameSettings);
        metadata.put("TraitSettings", dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings.traitSnapshot(source));
        dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings.adoptLegacy(metadata, metadata);
        return metadata;
    }

    /**
     * Copies every regular file under the dimension's {@code data/} directory into memory while
     * the snapshot lock is held. Keys are forward-slash relative paths prefixed with {@code data/}
     * (for example {@code data/idcounts.dat}); symlinks are never followed, so an escaped link
     * cannot pull foreign files into the archive.
     */
    public static NbtCompound mapDefinition(ServerWorld source) {
        for (var entry : MapRegistry.getInstance().getMaps().entrySet()) {
            var map = entry.getValue();
            if (!map.dimensionId().equals(source.getRegistryKey().getValue())) continue;
            NbtCompound definition = new NbtCompound();
            definition.putString("MapId", entry.getKey().toString());
            definition.putString("DimensionId", map.dimensionId().toString());
            definition.putString("DisplayName", map.displayName());
            definition.putString("Description", map.description().orElse(""));
            definition.putInt("MinPlayers", map.minPlayers());
            definition.putInt("MaxPlayers", map.maxPlayers());
            return definition;
        }
        return new NbtCompound();
    }

    private static void deleteSpool(Path spool) {
        try {
            SlimeSourceWorldIO.deleteTree(spool);
        } catch (IOException | RuntimeException error) {
            SparkDLC.LOGGER.warn("Could not delete the capture spool {}; it is removed at the next server start",
                    spool, error);
        }
    }

    /**
     * Removes spools a crash left behind. Called once while the server starts, before anything
     * can capture; the spool folder never holds anything but private copies of source files.
     * 清除崩溃留下的暂存目录。服务器启动时调用一次，此时还不可能有捕获；暂存目录里只会有源文件的私有副本。
     */
    public static void sweepSpools(MinecraftServer server) {
        Path root = server.getSavePath(WorldSavePath.ROOT).resolve(SPOOL_DIRECTORY);
        if (Files.isSymbolicLink(root) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        deleteSpool(root);
    }

    static Map<String, byte[]> copyDataAssets(Path worldRoot) throws IOException {
        Map<String, byte[]> assets = new LinkedHashMap<>();
        Path dataDir = worldRoot.resolve("data");
        if (Files.isSymbolicLink(dataDir)) {
            throw new IOException("refusing to capture: " + dataDir + " is a symbolic link; "
                    + "the snapshot must never silently omit or follow redirected world data");
        }
        if (!Files.isDirectory(dataDir, LinkOption.NOFOLLOW_LINKS)) {
            return assets;
        }
        List<Path> files;
        try (Stream<Path> stream = Files.walk(dataDir)) {
            files = stream.sorted().toList();
        }
        for (Path file : files) {
            if (Files.isSymbolicLink(file)) {
                throw new IOException("refusing to capture: " + file + " is a symbolic link; "
                        + "the snapshot must never silently omit or follow redirected world data");
            }
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                continue; // plain directories only organize the tree
            }
            String relative = dataDir.relativize(file).toString().replace('\\', '/');
            assets.put("data/" + relative, Files.readAllBytes(file));
        }
        return assets;
    }

    /**
     * Snapshots every loaded non-player root entity. Roots are entities nobody else will carry:
     * a non-player entity riding another non-player is captured inside its root vehicle instead.
     * Entities riding players are roots of their own because players themselves are never stored.
     */
    private static Map<ChunkPos, List<NbtCompound>> captureEntities(ServerWorld source) {
        Map<ChunkPos, List<NbtCompound>> entities = new HashMap<>();
        for (Entity entity : source.iterateEntities()) {
            if (!SlimeEntityCapture.isCaptureRoot(entity)) {
                continue;
            }
            NbtCompound nbt = SlimeEntityCapture.writeEntity(entity);
            entities.computeIfAbsent(entity.getChunkPos(), pos -> new ArrayList<>()).add(nbt);
        }
        return entities;
    }

    // ---------------------------------------------------------------------------------------------
    // Small pure helpers (unit-tested)
    // ---------------------------------------------------------------------------------------------

    /**
     * Reads the 4096-byte location header of one Anvil region file and marks every slot whose
     * offset/count entry is non-zero as expecting data. The header is read before and independent
     * of the native reader, so a corrupt record cannot hide behind a lenient null return.
     *
     * @return one boolean per slot (index {@code x + z * 32}), or null when the file is a
     *         zero-length untouched placeholder with no records at all
     * @throws IOException when the file is truncated below one full header or unreadable
     */
    static boolean @Nullable [] readExpectedSlots(Path regionFile) throws IOException {
        long length = Files.size(regionFile);
        if (length == 0) {
            return null;
        }
        if (length < 4096) {
            throw new IOException("region file " + regionFile.getFileName()
                    + " is truncated: " + length + " bytes cannot hold even one location header");
        }
        byte[] header = new byte[4096];
        try (java.io.InputStream in = Files.newInputStream(regionFile)) {
            int total = 0;
            while (total < header.length) {
                int read = in.read(header, total, header.length - total);
                if (read < 0) {
                    throw new IOException("region file " + regionFile.getFileName()
                            + " ended after " + total + " header bytes");
                }
                total += read;
            }
        }
        boolean[] expected = new boolean[1024];
        for (int i = 0; i < 1024; i++) {
            int raw = ((header[i * 4] & 0xFF) << 24) | ((header[i * 4 + 1] & 0xFF) << 16)
                    | ((header[i * 4 + 2] & 0xFF) << 8) | (header[i * 4 + 3] & 0xFF);
            expected[i] = raw != 0;
        }
        return expected;
    }

    /** Chunk coordinates of every record inside {@code r.X.Z.mca}; null when the name does not match. */
    static int @Nullable [] parseRegionFileName(String fileName) {
        Matcher matcher = REGION_FILE.matcher(fileName);
        if (!matcher.matches()) {
            return null;
        }
        return new int[]{Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2))};
    }

    /** The base64url entry name used when the store refuses the plain asset path. */
    static String encodeAssetEntryName(String relativePath) {
        return ASSET_ENCODED_PREFIX + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(relativePath.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static NbtCompound assetPathsNbt(Map<String, String> assetPaths) {
        NbtCompound nbt = new NbtCompound();
        for (Map.Entry<String, String> mapping : assetPaths.entrySet()) {
            nbt.putString(mapping.getKey(), mapping.getValue());
        }
        return nbt;
    }

    private static Map<ChunkPos, List<NbtCompound>> copyCapture(Map<ChunkPos, List<NbtCompound>> source) {
        Map<ChunkPos, List<NbtCompound>> copy = new HashMap<>();
        for (Map.Entry<ChunkPos, List<NbtCompound>> entry : source.entrySet()) {
            copy.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return copy;
    }

    private static List<Map.Entry<ChunkPos, List<NbtCompound>>> sortedChunks(
            Map<ChunkPos, List<NbtCompound>> chunks) {
        List<Map.Entry<ChunkPos, List<NbtCompound>>> entries = new ArrayList<>(chunks.entrySet());
        entries.sort(Comparator.comparingLong(entry -> entry.getKey().toLong()));
        return entries;
    }
}
