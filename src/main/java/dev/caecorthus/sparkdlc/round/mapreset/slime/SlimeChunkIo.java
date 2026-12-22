package dev.caecorthus.sparkdlc.round.mapreset.slime;

import com.github.luben.zstd.ZstdCompressCtx;
import com.github.luben.zstd.ZstdDecompressCtx;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.nbt.scanner.NbtScanner;
import net.minecraft.util.math.ChunkPos;
import org.jetbrains.annotations.Nullable;

/** Native region/entity/POI reads use a read-only template and a per-instance copy-on-write layer.
 * 原生区块、实体与 POI 直接读取只读模板；运行修改只写到本副本的隔离层。
 */
public final class SlimeChunkIo {
    public static final List<String> CHANNELS = List.of("region", "entities", "poi");
    private static final Map<Path, ChunkStorage> MOUNTS = new ConcurrentHashMap<>();
    private static final Set<Mount> OPEN = new HashSet<>();
    private static final Map<Path, SnapshotLock> SNAPSHOTS = new ConcurrentHashMap<>();

    private SlimeChunkIo() { }

    public static @Nullable ChunkStorage find(Path directory) {
        return MOUNTS.get(normal(directory));
    }

    /** The caller closes the native ServerWorld before closing this mount, draining queued IO first.
     * 先关闭原生 ServerWorld 并排空 IO，再释放挂载；每次挂载独立拥有归档与修改层。
     */
    public static Mount attach(Path worldDirectory, SlimeTemplateStore.Archive archive) throws IOException {
        return attach(worldDirectory, archive, false);
    }

    static synchronized Mount attach(Path worldDirectory, SlimeTemplateStore.Archive archive, boolean editor) throws IOException {
        List<Path> paths = CHANNELS.stream().map(channel -> normal(worldDirectory.resolve(channel))).toList();
        if (paths.stream().anyMatch(MOUNTS::containsKey)) throw new IOException("Slime runtime path is already mounted");
        Mount mount = new Mount(archive, paths);
        for (int i = 0; i < paths.size(); i++) {
            ChunkStorage channel = new ChunkStorage(mount, CHANNELS.get(i), !editor);
            mount.channels.add(channel);
            MOUNTS.put(paths.get(i), channel);
        }
        OPEN.add(mount);
        return mount;
    }

    /** After a native flush, keep original region files at that save point while streaming the archive.
     * 原生 flush 后冻结区域文件写入，异步归档期间的新修改留在原生 IO 队列，读取仍可正常进行。
     */
    public static synchronized SnapshotLock lockSource(Path worldDirectory) throws IOException {
        List<Path> paths = CHANNELS.stream().map(channel -> normal(worldDirectory.resolve(channel))).toList();
        if (paths.stream().anyMatch(path -> SNAPSHOTS.containsKey(path) || MOUNTS.containsKey(path))) {
            throw new IOException("Map storage already has an active snapshot or runtime mount");
        }
        SnapshotLock lock = new SnapshotLock(paths);
        for (Path path : paths) SNAPSHOTS.put(path, lock);
        return lock;
    }

    /** System property: the longest a native region write waits for a snapshot copy, in milliseconds. */
    public static final String SNAPSHOT_WAIT_PROPERTY = "sparkdlc.slimeSnapshotWaitMillis";
    private static final long SNAPSHOT_WAIT_DEFAULT_MILLIS = 20_000L;

    /**
     * How long a native region write may wait for a capture to finish copying the source files:
     * {@value #SNAPSHOT_WAIT_PROPERTY}, 20 seconds when unset. The writer is the source world's
     * IO thread, and the server thread waits on that thread whenever it loads a chunk there, so
     * the bound has to stay well under the 60-second watchdog.
     * 原生区域写入最多等待捕获复制源文件多久：系统属性 {@value #SNAPSHOT_WAIT_PROPERTY}，未设置时为 20 秒。
     * 写入方是源世界的 IO 线程，而服务器线程在该世界加载区块时会等这条线程，所以上限必须远低于 60 秒看门狗。
     */
    public static long snapshotWaitMillis() {
        long configured;
        try {
            configured = Long.getLong(SNAPSHOT_WAIT_PROPERTY, SNAPSHOT_WAIT_DEFAULT_MILLIS);
        } catch (SecurityException denied) {
            configured = SNAPSHOT_WAIT_DEFAULT_MILLIS;
        }
        return configured <= 0 ? SNAPSHOT_WAIT_DEFAULT_MILLIS : configured;
    }

    /**
     * Called before every native region write of an unmounted (source) world: waits while a
     * capture is still copying that world's region files, but never longer than
     * {@link #snapshotWaitMillis()}. When the bound passes, the write goes ahead and the snapshot
     * lock is broken instead: the capture then fails rather than publish a copy that mixes two
     * save points, and the world's saving is not held hostage by a slow disk.
     * 未挂载（源）世界每次原生区域写入之前调用：捕获还在复制该世界的区域文件时等待，但最多等
     * {@link #snapshotWaitMillis()}。超时后写入照常进行，改为打破快照锁：那次捕获会失败，而不会发布一份混了两个
     * 存档点的副本，世界的保存也不会被慢磁盘拖住。
     */
    public static void awaitSourceWrite(Path directory) throws IOException {
        SnapshotLock lock = SNAPSHOTS.get(normal(directory));
        if (lock == null) return;
        long waitMillis = snapshotWaitMillis();
        try {
            if (lock.released.await(waitMillis, TimeUnit.MILLISECONDS)) return;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while waiting for a map snapshot", interrupted);
        }
        if (lock.breakLock()) {
            SparkDLC.LOGGER.error("A save of {} waited {} ms for a map template capture that was still copying"
                    + " the source files. The save now proceeds and that capture is abandoned (nothing is"
                    + " published from it); capture the map again when the disk is less busy, or raise -D{}.",
                    directory, waitMillis, SNAPSHOT_WAIT_PROPERTY);
        }
    }

    /**
     * Takes every capture lock away before server shutdown flushes its native worlds. A capture
     * that was still copying fails; one that had finished copying is unaffected.
     * 停服保存原生世界之前收回所有快照锁。仍在复制的捕获会失败，已复制完的不受影响。
     */
    public static synchronized void releaseSnapshots() {
        for (SnapshotLock lock : new HashSet<>(SNAPSHOTS.values())) lock.breakLock();
    }

    public static synchronized void closeAll() throws IOException {
        releaseSnapshots();
        IOException failure = null;
        for (Mount mount : new ArrayList<>(OPEN)) {
            try { mount.close(); }
            catch (IOException error) {
                if (failure == null) failure = error;
                else failure.addSuppressed(error);
            }
        }
        if (failure != null) throw failure;
    }

    private static Path normal(Path path) { return path.toAbsolutePath().normalize(); }

    public static final class Mount implements AutoCloseable {
        private volatile @Nullable SlimeTemplateStore.Archive archive;
        private final List<Path> paths;
        private final List<ChunkStorage> channels = new ArrayList<>();
        private volatile boolean closed;

        private Mount(SlimeTemplateStore.Archive archive, List<Path> paths) {
            this.archive = archive;
            this.paths = paths;
        }

        @Override
        public void close() throws IOException {
            synchronized (SlimeChunkIo.class) {
                if (closed) return;
                closed = true;
                for (int i = 0; i < paths.size(); i++) MOUNTS.remove(paths.get(i), channels.get(i));
                channels.forEach(ChunkStorage::release);
                OPEN.remove(this);
                SlimeTemplateStore.Archive held = archive;
                archive = null;
                if (held != null) held.close();
            }
        }

        /** Point-in-time copies of this instance's copy-on-write chunk layers, keyed by template entry.
         * 编辑与发布采集用：值是独立拷贝，empty 表示删除语义；不会随后续写入变化。
         */
        public synchronized Map<String, Optional<byte[]>> chunkMutations() {
            Map<String, Optional<byte[]>> snapshot = new java.util.LinkedHashMap<>();
            for (ChunkStorage channel : channels) channel.collectMutations(snapshot, true);
            return snapshot;
        }

        /** Internal transfer: writes replace encoded arrays; readers outside this package still receive copies. */
        synchronized void foldMutationsInto(Map<String, Optional<byte[]>> target) {
            for (ChunkStorage channel : channels) channel.collectMutations(target, false);
        }
    }

    public static final class SnapshotLock implements AutoCloseable {
        private final List<Path> paths;
        private final CountDownLatch released = new CountDownLatch(1);
        private boolean closed;
        private boolean broken;

        private SnapshotLock(List<Path> paths) { this.paths = paths; }

        @Override
        public void close() {
            synchronized (SlimeChunkIo.class) {
                if (closed) return;
                closed = true;
                for (Path path : paths) SNAPSHOTS.remove(path, this);
                released.countDown();
            }
        }

        /**
         * The owner's release once it has read everything it needs. False when the lock was taken
         * away first (a write waited too long, or the server is stopping): the files may have
         * changed under the reader, so what it read must be thrown away.
         * 持有者读完所需内容后的释放。若锁已先被收回（写入等待超时或服务器正在停止）则返回 false：
         * 文件可能在读取途中变了，读到的内容必须丢弃。
         */
        public boolean releaseIntact() {
            synchronized (SlimeChunkIo.class) {
                if (broken) return false;
                close();
                return true;
            }
        }

        /** Whether the lock was taken away from its owner. / 锁是否已被从持有者手中收回。 */
        public boolean broken() {
            synchronized (SlimeChunkIo.class) { return broken; }
        }

        /** Takes the lock away from its owner; false when it was already released. */
        private boolean breakLock() {
            synchronized (SlimeChunkIo.class) {
                if (closed) return false;
                broken = true;
                close();
                return true;
            }
        }
    }

    public static final class ChunkStorage {
        // Small tags saved almost no space in the arena samples. Editors transfer raw arrays directly to drafts.
        // 实测比赛地图的小标签几乎没有压缩收益。编辑副本要把原始数组直接移交给草稿。
        private static final int MIN_COMPRESS_BYTES = 1024;
        private static final int ZSTD_LEVEL = 1;
        private final Mount owner;
        private final String channel;
        private final boolean compressChanges;
        private final Map<Long, Change> changes = new ConcurrentHashMap<>();
        // All access, including release, holds this channel's monitor. / 读写与释放均持有本通道的锁。
        private @Nullable ZstdCompressCtx encoder;
        private @Nullable ZstdDecompressCtx decoder;

        private ChunkStorage(Mount owner, String channel, boolean compressChanges) {
            this.owner = owner;
            this.channel = channel;
            this.compressChanges = compressChanges;
        }

        private synchronized void release() {
            changes.clear();
            if (encoder != null) encoder.close();
            if (decoder != null) decoder.close();
        }

        // A deletion shadows the template; an absent entry still reads it. / 删除要遮住模板，缺项才回读模板。
        private record Change(@Nullable byte[] payload, int rawLength) {
            private static final Change DELETED = new Change(null, 0);
        }

        private Change pack(byte[] raw) {
            if (!compressChanges || raw.length < MIN_COMPRESS_BYTES) {
                return new Change(raw, raw.length);
            }
            if (encoder == null) {
                encoder = new ZstdCompressCtx().setLevel(ZSTD_LEVEL);
            }
            byte[] packed = encoder.compress(raw);
            return new Change(packed.length < raw.length ? packed : raw, raw.length);
        }

        private @Nullable byte[] unpack(Change change, boolean copyPayload) {
            byte[] payload = change.payload();
            if (payload == null) return null;
            if (payload.length == change.rawLength()) return copyPayload ? payload.clone() : payload;
            if (decoder == null) decoder = new ZstdDecompressCtx();
            return decoder.decompress(payload, change.rawLength());
        }

        private synchronized void collectMutations(Map<String, Optional<byte[]>> target, boolean copyPayload) {
            List<Long> positions = new ArrayList<>(changes.keySet());
            positions.sort(null);
            for (long packed : positions) {
                int x = (int) packed;
                int z = (int) (packed >> 32);
                byte[] raw = unpack(changes.get(packed), copyPayload);
                target.put(entry(channel, new ChunkPos(x, z)), Optional.ofNullable(raw));
            }
        }

        private synchronized @Nullable byte[] bytes(ChunkPos position) throws IOException {
            // One read of the archive reference: Mount.close clears it under another monitor
            // (SlimeChunkIo.class), so checking "closed" and then reading the field twice could
            // see it vanish in between. A read that got its reference before the close finishes
            // normally, because an archive stays readable to calls that started before it closed.
            // 只读一次归档引用：Mount.close 在另一把监视器（SlimeChunkIo.class）下清空它，先查 closed 再读两次
            // 字段可能中途变空。关闭前已拿到引用的读取照常完成，因为归档对关闭前开始的调用保持可读。
            SlimeTemplateStore.Archive archive = owner.archive;
            if (owner.closed || archive == null) throw new IOException("The Slime instance was already released");
            Change changed = changes.get(position.toLong());
            if (changed != null) return unpack(changed, true);
            String entry = entry(channel, position);
            try {
                return archive.has(entry) ? archive.read(entry) : null;
            } catch (IllegalStateException closedMeanwhile) {
                throw new IOException("The Slime instance was already released", closedMeanwhile);
            }
        }

        public @Nullable NbtCompound read(ChunkPos position) throws IOException {
            byte[] raw = bytes(position);
            if (raw == null) return null;
            NbtCompound tag = SlimeNbt.decode(raw);
            SlimeLegacyCompatibility.adaptForRead(entry(channel, position), tag);
            return tag;
        }

        public synchronized void write(ChunkPos position, @Nullable NbtCompound tag) throws IOException {
            if (owner.closed) throw new IOException("A stale Slime instance cannot write into another round");
            changes.put(position.toLong(), tag == null ? Change.DELETED : pack(SlimeNbt.encode(tag)));
        }

        /** Uncompressed NBT for a worker that decodes off-thread. Null includes a deleted chunk.
         * 供工作线程异步解码的未压缩 NBT，已删除的区块也返回 null。 */
        public @Nullable DataInputStream openInput(ChunkPos position) throws IOException {
            byte[] raw = bytes(position);
            if (raw == null) return null;
            NbtCompound decoded = SlimeNbt.decode(raw);
            if (SlimeLegacyCompatibility.adaptForRead(entry(channel, position), decoded)) raw = SlimeNbt.encode(decoded);
            return new DataInputStream(new ByteArrayInputStream(raw));
        }

        /** Take a private copy of the worker's already serialized NBT, excluding any region framing.
         * 仅复制工作线程已序列化的 NBT 正文，副本不持有工作线程的缓冲区或区域文件头。 */
        public synchronized void writeSerialized(ChunkPos position, ByteBuffer nbt) throws IOException {
            if (owner.closed) throw new IOException("A stale Slime instance cannot write into another round");
            byte[] raw = new byte[nbt.remaining()];
            nbt.get(nbt.position(), raw);
            changes.put(position.toLong(), pack(raw));
        }

        public void scan(ChunkPos position, NbtScanner scanner) throws IOException {
            try (DataInputStream input = openInput(position)) {
                if (input != null) NbtIo.scan(input, scanner, NbtSizeTracker.ofUnlimitedBytes());
            }
        }
    }

    public static String entry(String channel, ChunkPos position) {
        if (!CHANNELS.contains(channel)) throw new IllegalArgumentException("Unknown native Slime storage channel");
        return channel + "/" + position.x + "." + position.z + ".nbt";
    }
}
