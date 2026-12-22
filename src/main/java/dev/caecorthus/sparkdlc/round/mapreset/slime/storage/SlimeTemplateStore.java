package dev.caecorthus.sparkdlc.round.mapreset.slime.storage;

import com.github.luben.zstd.ZstdIOException;
import com.github.luben.zstd.ZstdInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

/**
 * Compressed, memory-resident, read-only archive store for native Slime map templates.
 *
 * <p>A template is an immutable, self-describing {@code spkm} v2 container (zstd frames) of opaque
 * native NBT bytes. The store never interprets entry contents: bytes are stored and returned
 * exactly as given, so unknown NBT fields survive a save/restore round trip untouched.
 *
 * <p>Templates keep their full map ID inside the container. New files use the map path without
 * a namespace prefix; if another map already owns that filename, a stable ID-derived suffix
 * keeps both maps independent. The previous prefixed flat names and nested trees still load.
 * Each lookup probes a bounded list of candidate paths and never scans a directory.
 * Publishing streams entries through a zstd
 * block encoder into a temporary file, verifies the result end-to-end (every entry is re-read
 * from the finished container and compared against the stashed SHA-256 of its input bytes),
 * fsyncs and atomically replaces the live file. Open archives pin their in-memory baseline, so
 * replacement or deletion of the file never affects them.
 *
 * <p>Memory model: opening a template loads the compressed container into memory once and closes
 * the file; all reads are served from RAM. Payload stays compressed at rest; compression blocks
 * (2 MiB uncompressed target) decompress on demand into a bounded, reclaimable JVM-wide LRU
 * cache keyed by the physical container hash — never by the logical revision, so two physically
 * different containers of one logical revision can never cross-hit a wrong block.
 * At most two baselines per store are protected at once ("current + next"), counting both the
 * store cache and pinned archives together; unpinned excess baselines are dropped and reload
 * from disk on demand.
 *
 * <p>Container v2 ({@code spkm}) is the only format this build reads or writes: 48-byte
 * little-endian header, back-to-back one-shot zstd frames of at most 2 MiB uncompressed bytes
 * each (level 22 by default, a faster level for first captures, frame checksums; entries smaller
 * than a block never straddle one, larger entries flow across consecutive blocks), one
 * zstd-compressed dense index (front-coded UTF-8
 * names, varint lengths, CRC-32; positions are derived from insertion order, so no per-entry
 * geometry or SHA-256 is stored), and a trailing 32-byte SHA-256 over the whole preceding file —
 * the first thing a reader verifies. The superseded {@code szst} v1 containers, the pre-v2 ZIP
 * revision layout and any other header or version are rejected explicitly and never migrated:
 * files of superseded generations are foreign data the store does not touch.
 *
 * <p>A container may carry a source revision lineage token in its hash-protected index, which
 * then stands as its logical revision; fresh publishes leave it empty and mint a content-derived
 * revision instead.
 */
public final class SlimeTemplateStore {

    /** Size cap for one entry in bytes (1 GiB): covers the largest legitimate {@code data/*.dat}
     *  or chunk NBT payload while bounding allocation on read and rejecting abusive entries. */
    public static final long MAX_ENTRY_BYTES = 1024L * 1024L * 1024L;

    // ---- spkm v2 container constants ------------------------------------------------------------

    /** Magic bytes of the v2 zstd container: ASCII {@code spkm}. */
    static final byte[] CONTAINER_MAGIC = new byte[]{'s', 'p', 'k', 'm'};
    static final int CONTAINER_VERSION = 2;
    /** Magic bytes of the superseded v1 container ({@code szst}), recognized only to reject it. */
    static final byte[] V1_MAGIC = new byte[]{'s', 'z', 's', 't'};
    static final int HEADER_BYTES = 48;
    /** Trailing whole-container SHA-256 appended after the index in v2. */
    static final int TRAILER_BYTES = 32;
    /** Target uncompressed size of one compression block in v2. */
    static final int BLOCK_TARGET_BYTES = 2 * 1024 * 1024;
    /** zstd compression level for publishing: once per save, read many times. */
    static final int ZSTD_LEVEL = 22;
    /**
     * zstd level of a first capture of a source world. Level 22 packs roughly 3 MiB of chunk NBT per
     * second, so a large map took minutes on the one template IO thread, behind which every match
     * preparation waits; level 12 is about ten times faster for a few percent more bytes. Any level
     * is the same container format.
     * 源世界首次捕获使用的 zstd 等级。22 级每秒只能压约 3 MiB 区块 NBT，大地图要在唯一的模板 IO 线程上压数分钟，
     * 而所有比赛准备都排在它后面；12 级快约十倍，体积只大几个百分点。任何等级都是同一种容器格式。
     */
    static final int CAPTURE_ZSTD_LEVEL = 12;
    /**
     * Most entries one container may hold. A reader builds one index row per entry, and an empty
     * entry costs a hostile file seven index bytes, so the count needs a bound of its own; a
     * million entries is over 300,000 chunks in each of the three channels.
     * 单个容器最多的条目数。读取方为每个条目建一行索引，而空条目只花恶意文件 7 个索引字节，所以条目数必须
     * 单独设限；一百万条目相当于三个通道各 30 多万区块。
     */
    static final int MAX_ENTRIES = 1 << 20;
    /** Smallest possible zstd frame (magic, frame header, one block header): bounds the block count by file size. */
    static final int MIN_FRAME_BYTES = 9;
    /** Smallest index row of one block (two varints) and of one entry (three varints and a CRC-32). */
    static final int MIN_INDEX_BLOCK_BYTES = 2;
    static final int MIN_INDEX_ENTRY_BYTES = 7;
    /** System property holding the import bound of {@link #importMaxUncompressedBytes()}. */
    public static final String IMPORT_MAX_BYTES_PROPERTY = "sparkdlc.slimeImportMaxBytes";
    static final long IMPORT_MAX_BYTES_DEFAULT = 4L * 1024L * 1024L * 1024L;
    /** Compression window bound: one block of input, so memory stays proportional to 2 MiB. */
    static final int ZSTD_WINDOW_LOG = 21;

    // ---- memory policy constants ----------------------------------------------------------------

    /** Hard cap for the decompression cache: min(64 MiB, maxHeap/16), evaluated once per JVM. */
    static final long DECOMPRESS_CACHE_BYTES =
            Math.min(64L * 1024L * 1024L, Math.max(16L * 1024L * 1024L, Runtime.getRuntime().maxMemory() / 16));
    /** Blocks larger than this are decompressed per-use, never admitted into the cache. */
    static final long DECOMPRESS_CACHE_ADMISSION = 32L * 1024L * 1024L;
    /** Protected baselines per store ("current + next"), store cache plus pinned archives combined. */
    static final int BASELINE_PROTECTED = 2;

    // ---- file naming constants ------------------------------------------------------------------

    /** Live template files: the v2 container suffix. */
    static final String CONTAINER_SUFFIX = ".sparkmap";
    /**
     * Separator between the namespace and each path segment inside one flat template file
     * name: {@code wathe:bay/pier} writes {@code wathe~bay~pier.sparkmap}. It is outside every
     * legal segment alphabet and is never produced by {@link #escapeSegment}, so the encoded
     * form splits back into the exact original segments — the mapping is injective.
     * 单个扁平模板文件名内分隔命名空间与各路径段的字符：{@code wathe:bay/pier} 写成
     * {@code wathe~bay~pier.sparkmap}。它不属于任何合法段字母表，转义也永远不会产生它，
     * 编码后的文件名能精确拆回原来的段——映射是单射。
     */
    public static final char SEGMENT_SEPARATOR = '~';
    /**
     * Directory name of the superseded nested template tree beside this store's root
     * ({@code sparkdlc/slime-templates}). Its files remain valid templates: reads fall back to
     * it so an existing save keeps loading, while nothing is ever written into it.
     * 本仓库根目录旁已被取代的嵌套模板树目录名（{@code sparkdlc/slime-templates}）。其中的文件仍是
     * 有效模板：读取会回退到它，使既有存档继续可用，但绝不向它写入。
     */
    public static final String LEGACY_ROOT_NAME = "slime-templates";
    static final String HEADER_ENTRY = "sparkdlc/archive-header";
    private static final long MAX_HEADER_BYTES = 64L * 1024L * 1024L;

    private static final Pattern MAP_ID_PATTERN = Pattern.compile("[A-Za-z0-9_.:/-]{1,256}");
    private static final Pattern DRIVE_PATH = Pattern.compile("^[A-Za-z]:.*");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}]");
    private static final Set<String> WINDOWS_RESERVED = Set.of(
            "CON", "PRN", "AUX", "NUL", "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7",
            "COM8", "COM9", "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private final Path root;
    private record TemplateIdentity(long size, java.nio.file.attribute.FileTime modified, Object key, String id) { }
    private final Map<Path, TemplateIdentity> templateIdentities = new ConcurrentHashMap<>();
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    /**
     * Serializes the publish-time verification, which holds one whole compressed container in heap,
     * so concurrent publishes cannot stack two of them. Entries themselves are compressed as they
     * arrive, each writer holding one block, and need no lock.
     * 发布时的校验会把整个压缩容器读进堆，这把锁让并发发布不会同时叠两份。条目本身随到随压，每个写入器
     * 只持有一个块，不需要锁。
     */
    private final Object verificationLock = new Object();
    /** Baselines keyed by mapId and revision, including old pinned versions; insertion-ordered for eviction. */
    private final LinkedHashMap<String, Baseline> baselines = new LinkedHashMap<>();

    /** Creates a store rooted at {@code root}; the directory is created lazily on first write. */
    public SlimeTemplateStore(Path root) {
        this(root, Clock.systemUTC());
    }

    /** Test hook: injectable clock. */
    SlimeTemplateStore(Path root, Clock clock) {
        this.root = Objects.requireNonNull(root, "root");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    private static final Map<Path, SlimeTemplateStore> SHARED = new ConcurrentHashMap<>();

    /**
     * The one store of {@code root} that everything running against the same save uses: the
     * round flow, the editor, imports and source retirement. A store keeps up to
     * {@link #BASELINE_PROTECTED} compressed templates resident, so a second store on the same
     * root is a second copy of the same maps in memory and a second budget. Tests and one-off
     * tools may still construct their own.
     * {@code root} 对应的唯一仓库，同一存档上的所有功能共用：对局流程、编辑器、导入和源世界退役。每个仓库会常驻
     * 最多 {@link #BASELINE_PROTECTED} 份压缩模板，同一根目录再开一个仓库就是同一批地图在内存里的第二份、
     * 第二份预算。测试和一次性工具仍可自行构造。
     */
    public static SlimeTemplateStore shared(Path root) {
        return SHARED.computeIfAbsent(root.toAbsolutePath().normalize(), SlimeTemplateStore::new);
    }

    /** Forgets the shared store of {@code root} when its server has stopped, releasing its resident templates. */
    public static void releaseShared(Path root) {
        SHARED.remove(root.toAbsolutePath().normalize());
    }

    // =============================================================================================
    // Public API
    // =============================================================================================

    /**
     * Small read-only probe: is there a template for {@code mapId}? Designed for the server
     * thread during map registration — it never decompresses and never hashes file content;
     * it validates only the fixed header and basic geometry of the live v2 file. A
     * present-but-corrupt container throws instead of being silently treated as "no template" —
     * silently re-capturing would destroy the existing data. Superseded-generation files are
     * foreign data: they never count as a template and are never probed.
     *
     * <p>Full integrity verification happens in {@link #open(String)} and
     * {@link Writer#publish()}, which are the paths background jobs use.
     *
     * @throws IOException if the template file exists but is visibly invalid
     */
    public boolean exists(String mapId) throws IOException {
        validateMapId(mapId);
        Path file = resolveExistingContainer(mapId, CONTAINER_SUFFIX);
        if (!Files.isRegularFile(file)) {
            return false;
        }
        probeContainerHeader(file);
        return true;
    }

    /** Read and cache only the index identity; normal open still verifies the complete container. */
    public String templateIdentity(Path path) throws IOException {
        BasicFileAttributes before = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (!before.isRegularFile()) throw new IOException("Not a regular map template: " + path);
        TemplateIdentity cached = templateIdentities.get(path);
        if (cached != null && sameTemplateFile(before, cached)) return cached.id();
        requireZstd();
        String id;
        try (var file = FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            byte[] fixed = readAt(file, 0, HEADER_BYTES);
            for (int i = 0; i < CONTAINER_MAGIC.length; i++) {
                if (fixed[i] != CONTAINER_MAGIC[i]) throw new IOException("Invalid map template magic: " + path);
            }
            HeaderInfo header = parseContainerHeader(fixed, CONTAINER_VERSION, file.size());
            if (header.indexCompLen > MAX_HEADER_BYTES || file.size() - TRAILER_BYTES - header.indexOffset != header.indexCompLen) {
                throw new IOException("Invalid map template index geometry: " + path);
            }
            byte[] index = decompressDirect(readAt(file, header.indexOffset, (int) header.indexCompLen), header.indexUncLen, "index");
            if (index.length < 36) throw new IOException("Invalid map template index: " + path);
            MessageDigest digest = sha256();
            digest.update(index, 32, index.length - 32);
            if (!MessageDigest.isEqual(digest.digest(), java.util.Arrays.copyOf(index, 32))) {
                throw new IOException("Map template index checksum failed: " + path);
            }
            id = new ByteReader(java.util.Arrays.copyOfRange(index, 32, index.length)).readVarintUtf8("mapId");
            if (!MAP_ID_PATTERN.matcher(id).matches()) throw new IOException("Invalid embedded map identifier: " + path);
        }
        var identity = new TemplateIdentity(before.size(), before.lastModifiedTime(), before.fileKey(), id);
        if (!sameTemplateFile(Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS), identity)) {
            throw new IOException("Map template changed while reading its identity: " + path);
        }
        if (templateIdentities.size() >= 4096) templateIdentities.clear();
        templateIdentities.put(path, identity);
        return id;
    }

    private static boolean sameTemplateFile(BasicFileAttributes attributes, TemplateIdentity identity) {
        return attributes.isRegularFile() && attributes.size() == identity.size()
                && attributes.lastModifiedTime().equals(identity.modified()) && Objects.equals(attributes.fileKey(), identity.key());
    }

    private static byte[] readAt(FileChannel file, long offset, int length) throws IOException {
        var buffer = ByteBuffer.allocate(length);
        file.position(offset);
        while (buffer.hasRemaining()) if (file.read(buffer) < 0) throw new IOException("Truncated map template index");
        return buffer.array();
    }
    /** Check the fixed header and file size; open and publish verify the complete container. */
    private static void probeContainerHeader(Path file) throws IOException {
        long size = Files.size(file);
        byte[] head = readPrefix(file, HEADER_BYTES);
        if (head.length < HEADER_BYTES || size < HEADER_BYTES + TRAILER_BYTES) {
            throw new IOException("template file is too small to be valid: " + file.getFileName());
        }
        if (isV1Magic(head)) {
            throw new IOException("superseded szst v1 template containers are no longer readable: "
                    + file.getFileName());
        }
        for (int i = 0; i < CONTAINER_MAGIC.length; i++) {
            if (head[i] != CONTAINER_MAGIC[i]) {
                throw new IOException("template file is not a spkm v2 container (bad magic): "
                        + file.getFileName());
            }
        }
        int version = head[4] & 0xFF;
        if (version != CONTAINER_VERSION) {
            throw new IOException("unsupported container version " + version
                    + " (this build reads " + CONTAINER_VERSION + ")");
        }
        ByteBuffer header = ByteBuffer.wrap(head, 0, HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        header.position(6);
        long indexOffset = header.getLong(8);
        long indexCompLen = header.getLong(16);
        long indexUncLen = header.getLong(24);
        int blockCount = header.getInt(32);
        int entryCount = header.getInt(36);
        if (blockCount < 0 || entryCount < 0 || entryCount > 16 * 1024 * 1024) {
            throw new IOException("container declares impossible block/entry counts");
        }
        long indexEnd = indexOffset + indexCompLen;
        if (indexOffset < HEADER_BYTES || indexEnd + TRAILER_BYTES != size
                || indexCompLen <= 0 || indexUncLen <= 0 || indexUncLen > MAX_HEADER_BYTES) {
            throw new IOException("container index geometry does not match the file size");
        }
    }

    /**
     * Resolves the live revision of {@code mapId}, or empty when no template exists.
     *
     * <p><b>Heavy:</b> hashes the container file — call it from background work only, never from
     * the server tick path; use {@link #exists} there instead.
     *
     * @throws IOException if the container exists but is corrupt or unreadable
     */
    public Optional<Published> published(String mapId) throws IOException {
        validateMapId(mapId);
        Path file = resolveExistingContainer(mapId, CONTAINER_SUFFIX);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        // The logical revision lives in the hash-protected index (the embedded source lineage
        // token when one is present), so resolving it means parsing the container. The parse result
        // is retained as an unpinned baseline: the almost always following open() then reuses it.
        Baseline baseline = Baseline.parse(readFileBytes(file), mapId);
        retainBaseline(mapId, baseline);
        return Optional.of(new Published(baseline.revision, file));
    }

    /**
     * Opens a streaming writer for a new revision of {@code mapId}, replacing the live template
     * on {@link Writer#publish()}. At most one writer per map may be open (enforced with a lock
     * file); writers for different maps are independent. The writer never touches the currently
     * published file until the atomic replace: failure, or closing without publish, only removes
     * the writer's own temporary file.
     *
     * @throws IOException if another writer for this map is open or the workspace cannot be set up
     */
    public Writer begin(String mapId) throws IOException {
        return beginInternal(mapId, false, ZSTD_LEVEL);
    }

    /**
     * Like {@link #begin(String)} for the first capture of a source world: the same container at
     * {@link #CAPTURE_ZSTD_LEVEL}, so migrating a server's maps does not hold the template IO
     * thread for minutes per map.
     * 与 {@link #begin(String)} 相同，用于源世界的首次捕获：同一种容器，改用 {@link #CAPTURE_ZSTD_LEVEL}，
     * 迁移服务器上的地图时不再让模板 IO 线程每张图卡上数分钟。
     */
    public Writer beginCapture(String mapId) throws IOException {
        return beginInternal(mapId, false, CAPTURE_ZSTD_LEVEL);
    }

    /**
     * Like {@link #begin(String)} but for first-time publication only: if a live template file
     * already exists for {@code mapId} — both when the writer opens and again inside the write
     * lock immediately before the atomic replace — the operation fails with
     * {@link FileAlreadyExistsException} and never overwrites it.
     */
    public Writer beginNew(String mapId) throws IOException {
        return beginInternal(mapId, true, ZSTD_LEVEL);
    }

    /** First source capture at capture compression level, with the same no-overwrite checks as beginNew. */
    public Writer beginNewCapture(String mapId) throws IOException {
        return beginInternal(mapId, true, CAPTURE_ZSTD_LEVEL);
    }

    /**
     * Opens the live template of {@code mapId} as a memory-resident read-only archive. The
     * compressed container is loaded once and the file closed before the archive is handed out;
     * entry bytes are decompressed on demand and verified against their indexed SHA-256.
     *
     * @throws NoSuchFileException if no template exists for the map
     * @throws IOException         if the container is corrupt, mismatched or unreadable
     */
    public Archive open(String mapId) throws IOException {
        validateMapId(mapId);
        Path file = resolveExistingContainer(mapId, CONTAINER_SUFFIX);
        if (!Files.isRegularFile(file)) {
            throw new NoSuchFileException("no slime template for map " + mapId);
        }
        Baseline baseline = baselineFor(mapId, file);
        return new ArchiveImpl(baseline, this);
    }

    /**
     * Opens a {@code spkm} v2 container file as a memory-resident read-only archive, independent
     * of any store layout. Structure is validated eagerly (magic, whole-container/index hashes,
     * block geometry); entry payloads are verified against their indexed checksums as they are
     * read. Superseded generations ({@code szst} v1, pre-v2 ZIP revisions) and any other content
     * are rejected explicitly. The archive is not registered in any store cache: closing it
     * releases everything it holds.
     */
    /** Acquire an already verified expected revision without any filesystem access.
     * The lifecycle invalidates its expected revision after a successful publish/import.
     */
    public Optional<Archive> acquireLoaded(String mapId, String expectedRevision) {
        validateMapId(mapId);
        if (expectedRevision == null) return Optional.empty();
        synchronized (baselines) {
            String key = baselineKey(mapId, expectedRevision);
            Baseline cached = baselines.remove(key);
            if (cached == null) return Optional.empty();
            baselines.put(key, cached);
            cached.pins.incrementAndGet();
            return Optional.of(new ArchiveImpl(cached, this));
        }
    }

    public static Archive openExternal(Path file) throws IOException {
        Baseline baseline = parseExternal(file);
        baseline.pins.incrementAndGet();
        return new ArchiveImpl(baseline, null);
    }

    /**
     * The most uncompressed bytes an external container may declare: {@value #IMPORT_MAX_BYTES_PROPERTY}
     * (bytes), 4 GiB when unset. A few hundred bytes of zstd can declare a 2 MiB block of zeros, so
     * without a bound a megabyte of input declares hundreds of gigabytes for the server to
     * decompress, hash and recompress.
     * 外部容器最多可声明的未压缩字节数：系统属性 {@value #IMPORT_MAX_BYTES_PROPERTY}（字节），未设置时为 4 GiB。
     * 几百字节的 zstd 就能声明一个 2 MiB 的全零块，不设上限的话 1 MB 输入可声明数百 GB，要服务器解压、校验再重压。
     */
    public static long importMaxUncompressedBytes() {
        long configured;
        try {
            configured = Long.getLong(IMPORT_MAX_BYTES_PROPERTY, IMPORT_MAX_BYTES_DEFAULT);
        } catch (SecurityException denied) {
            configured = IMPORT_MAX_BYTES_DEFAULT;
        }
        return configured <= 0 ? IMPORT_MAX_BYTES_DEFAULT : configured;
    }

    /** Parses one external container and applies the import size bound before anything is decompressed. */
    private static Baseline parseExternal(Path file) throws IOException {
        Objects.requireNonNull(file, "file");
        if (!Files.isRegularFile(file)) {
            throw new NoSuchFileException("no template container: " + file);
        }
        Baseline baseline = Baseline.parse(readFileBytes(file), null);
        long limit = importMaxUncompressedBytes();
        if (baseline.uncompressedBytes > limit) {
            throw new IOException("template input declares " + baseline.uncompressedBytes
                    + " uncompressed bytes, over the import limit of " + limit + " bytes (raise -D"
                    + IMPORT_MAX_BYTES_PROPERTY + " if this map really is that large)");
        }
        return baseline;
    }

    /**
     * Imports an external {@code spkm} v2 container as the formal template of {@code mapId}.
     * Every entry is hash-verified through the full integrity chain before anything is written,
     * and the target is atomically created; superseded-generation files ({@code szst} v1,
     * pre-v2 ZIP revisions) are rejected.
     *
     * <p>When the container's embedded identity already is {@code mapId}, it is installed as its
     * verified original bytes — the format is current, so recompression would be pure waste.
     * A container embedded with a different identity must be re-encoded (its hash-protected index
     * carries that identity); the rewrite preserves every entry byte-exactly at first-capture
     * compression speed.
     *
     * @throws FileAlreadyExistsException if a live template already exists for {@code mapId} —
     *         the existing file is never overwritten by an import
     * @throws IOException if the source container is corrupt, superseded or fails verification
     */
    public Published importExternal(Path source, String mapId) throws IOException {
        Objects.requireNonNull(source, "source");
        validateMapId(mapId);
        Baseline external = parseExternal(source);
        if (mapId.equals(external.mapId)) {
            // The container already is a valid template of exactly this map: installing it is a
            // byte-for-byte atomic move of the verified input, never a decompress/recompress
            // round trip — level-22 recompression of a large map costs minutes on the one
            // template IO thread while producing bytes that can only ever drift from the input.
            // 容器本身就是这张图的合法模板：安装它就是已验证输入的逐字节原子落位，绝不走解压重压——
            // 大地图按 22 级重压要在唯一的模板 IO 线程上耗几分钟，而产出的字节只会偏离输入。
            return installVerifiedBytes(source, external, mapId);
        }
        // The input stays compressed in memory and is copied block by block: one decompressed
        // block and one block being compressed at a time, whatever the entries' sizes. The
        // rewrite runs at capture level: it must re-encode only because the embedded identity
        // changed, so the speed of a first capture applies, not the archival level.
        // 输入保持压缩态留在内存，按块复制：任何时刻只有一个解压块和一个正在压缩的块，与条目大小无关。
        // 重写按捕获级压缩：它要重编码只因内嵌身份变化，所以适用首次捕获的速度而非归档级。
        try (WriterImpl writer = beginInternal(mapId, true, CAPTURE_ZSTD_LEVEL)) {
            for (String name : external.entryNames) {
                writer.putFrom(external, external.entries.get(name));
            }
            return writer.publish();
        }
    }

    /** Move an already verified private staging file under the same lock as other create-only writes. */
    public void installStaged(Path staged, String mapId) throws IOException {
        validateMapId(mapId);
        if (!mapId.equals(templateIdentity(staged))) throw new IOException("Staged template identity changed");
        WriteSlot slot = acquireWriteSlot(mapId, true);
        try {
            Files.move(staged, slot.target());
            forceDirectory(slot.target().getParent());
        } finally {
            releaseQuietly(slot.lock());
            closeQuietly(slot.lockChannel());
        }
    }

    /**
     * Same-identity import: full verification, then the verified input bytes atomically moved
     * into place. Verification is complete before anything is written — whole-file SHA-256 and
     * structure inside {@link Baseline#parse}, plus every entry's indexed CRC-32 streamed here —
     * and the copy re-verifies its SHA-256 against the parsed container's own token while it
     * streams, so a corrupted copy can never reach the atomic move. The overwrite refusal is
     * checked twice, exactly like a publishing writer: at slot acquisition and inside the write
     * lock immediately before the move.
     */
    private Published installVerifiedBytes(Path source, Baseline external, String mapId) throws IOException {
        // Stream every entry back out of the compressed blocks: this is the only proof the
        // indexed CRC-32 chain matches real payload bytes, and it needs no materialization.
        for (EntryMeta meta : external.entries.values()) {
            external.validateEntryCrc(meta);
        }
        WriteSlot slot = acquireWriteSlot(mapId, true);
        Path tempPath = slot.target().getParent().resolve(".zwrite-" + randomToken(16) + ".tmp");
        boolean done = false;
        try {
            // Hash every physical byte, including the integrity trailer, against the
            // snapshot already verified by parse. This also catches changes to the trailer
            // between validation and copying without another read of the source.
            MessageDigest copyDigest = sha256();
            try (FileChannel in = FileChannel.open(source, StandardOpenOption.READ);
                    FileChannel out = FileChannel.open(tempPath,
                            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                long total = in.size();
                if (total < TRAILER_BYTES + HEADER_BYTES) {
                    throw new IOException("template input is too small to be a verified container");
                }
                long position = 0;
                byte[] chunk = new byte[1024 * 1024];
                java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(chunk);
                while (true) {
                    buffer.clear();
                    int read = in.read(buffer);
                    if (read < 0) break;
                    copyDigest.update(chunk, 0, read);
                    position += read;
                    buffer.flip();
                    while (buffer.hasRemaining()) {
                        out.write(buffer);
                    }
                }
                if (position != total) {
                    throw new IOException("template input changed size while it was being copied");
                }
                if (!hex(copyDigest.digest()).equals(external.contentToken)) {
                    throw new IOException("the copied container does not match the verified source bytes");
                }
                out.force(true);
            }
            // A different map may have appeared under this short name while we copied the bytes.
            // Resolving the ID again alone would now pick the unoccupied disambiguated name.
            if (Files.exists(slot.target(), LinkOption.NOFOLLOW_LINKS)
                    || Files.isRegularFile(resolveExistingContainer(mapId, CONTAINER_SUFFIX))) {
                throw new FileAlreadyExistsException("template already exists for map " + mapId);
            }
            try {
                Files.move(tempPath, slot.target(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException notAtomic) {
                throw new AtomicMoveNotSupportedException(tempPath.toString(), slot.target().toString(),
                        "filesystem cannot publish templates atomically; refusing to risk a torn file");
            }
            // The rename is only durable once the directory entry is, exactly like publishing.
            forceDirectory(slot.target().getParent());
            done = true;
        } finally {
            if (!done) {
                deleteQuietly(tempPath);
            }
            releaseQuietly(slot.lock());
            closeQuietly(slot.lockChannel());
        }
        try {
            retainBaseline(mapId, external);
        } catch (RuntimeException e) {
            throw new IOException(e);
        }
        return new Published(external.revision, slot.target());
    }

    /**
     * Pure path mapping for {@code mapId}: where the live template file lives (or would live).
     * Performs no IO; the file may or may not exist.
     */
    public Path templatePath(String mapId) {
        validateMapId(mapId);
        return containerPath(mapId, CONTAINER_SUFFIX);
    }

    /**
     * The live file {@code mapId} currently resolves to: the flat file when present, otherwise
     * the first existing legacy candidate, otherwise the flat write target. Pure probes, never
     * a directory scan — use this instead of {@link #templatePath} when the question is where
     * the template's bytes actually are (duplicate checks, byte comparisons), while
     * {@link #templatePath} always answers the flat write target.
     */
    public Path existingTemplatePath(String mapId) throws IOException {
        validateMapId(mapId);
        return resolveExistingContainer(mapId, CONTAINER_SUFFIX);
    }

    // ---- memory introspection for acceptance tests ----------------------------------------------

    /** Snapshot of the JVM-wide decompression cache. */
    public record CacheStats(int blocks, long bytes, long capacity) {
    }

    /** Current decompression-cache occupancy: blocks held, bytes held and the hard capacity. */
    public static CacheStats decompressCacheStats() {
        synchronized (BlockCache.CACHE) {
            return new CacheStats(BlockCache.CACHE.size(), BlockCache.cacheBytes, DECOMPRESS_CACHE_BYTES);
        }
    }

    /**
     * Drops every cached decompressed block. The cache is a pure optimization: readers recompute
     * blocks from the memory-resident compressed bytes, so this never affects correctness.
     */
    public static void clearDecompressCache() {
        synchronized (BlockCache.CACHE) {
            BlockCache.CACHE.clear();
            BlockCache.cacheBytes = 0;
        }
    }

    // =============================================================================================
    // Baseline cache maintenance (memory pressure relief and QA introspection)
    // =============================================================================================

    /**
     * Drops every unpinned baseline from the store cache, releasing their compressed template
     * bytes. Pinned baselines — the correctness guarantee of open archives — are never touched.
     * Dropping is purely a memory measure: a baseline needed again reloads and re-verifies from
     * the live file transparently.
     *
     * @return an estimate of the released memory: the summed compressed block bytes of every
     *         dropped baseline (JVM object overhead intentionally excluded)
     */
    public long trimUnpinnedBaselines() {
        long released = 0;
        synchronized (baselines) {
            var iterator = baselines.entrySet().iterator();
            while (iterator.hasNext()) {
                Baseline baseline = iterator.next().getValue();
                if (baseline.pins.get() == 0) {
                    iterator.remove();
                    released += baseline.compressedBytes();
                }
            }
        }
        return released;
    }

    /** Snapshot of this store's memory-resident baseline cache. */
    public record BaselineCacheStats(int baselines, int pinnedBaselines, int totalPins,
            long compressedBytes) {
        /** Baselines protected by open archives; {@code baselines - pinnedBaselines} are idle cache. */
        public int unpinnedBaselines() {
            return baselines - pinnedBaselines;
        }
    }

    /** Current baseline-cache occupancy: counts and the summed compressed bytes per state. */
    public BaselineCacheStats baselineCacheStats() {
        synchronized (baselines) {
            int pinnedBaselines = 0;
            int totalPins = 0;
            long compressedBytes = 0;
            for (Baseline baseline : baselines.values()) {
                int pins = baseline.pins.get();
                totalPins += pins;
                if (pins > 0) {
                    pinnedBaselines++;
                }
                compressedBytes += baseline.compressedBytes();
            }
            return new BaselineCacheStats(baselines.size(), pinnedBaselines, totalPins, compressedBytes);
        }
    }

    /** Strict shape of the module's own writer temporaries: {@code .zwrite-<16 lowercase hex>.tmp}. */
    private static final Pattern WRITER_TEMP_PATTERN = Pattern.compile("\\.zwrite-[0-9a-f]{16}\\.tmp");

    /**
     * Startup-only maintenance: removes {@code .zwrite-*.tmp} leftovers of writers that died
     * mid-publish anywhere under the store root. Only files exactly matching the module's own
     * temporary naming ({@code .zwrite-<16 lowercase hex>.tmp}) are candidates, and a directory
     * is skipped entirely whenever any write lock inside it cannot be acquired — an active
     * writer's temp file is never touched. Operator files such as {@code .importing} markers,
     * valid templates or anything outside the strict pattern are never removed.
     *
     * @return how many abandoned temporary files were deleted
     */
    public int cleanupAbandonedTemporaryFiles() throws IOException {
        if (!Files.isDirectory(root)) {
            return 0;
        }
        int removed = 0;
        try (var stream = Files.walk(root)) {
            for (Path dir : stream.filter(Files::isDirectory).toList()) {
                removed += cleanupAbandonedTemporaryFilesIn(dir);
            }
        }
        return removed;
    }

    private static int cleanupAbandonedTemporaryFilesIn(Path dir) throws IOException {
        List<Path> temps = new ArrayList<>();
        List<Path> locks = new ArrayList<>();
        try (var stream = Files.list(dir)) {
            for (Path file : stream.toList()) {
                String name = file.getFileName().toString();
                if (WRITER_TEMP_PATTERN.matcher(name).matches() && Files.isRegularFile(file)) {
                    temps.add(file);
                } else if (name.endsWith(".write.lock")) {
                    locks.add(file);
                }
            }
        }
        if (temps.isEmpty()) {
            return 0;
        }
        // Every lock in the directory must be acquirable before a single temp file is touched.
        // Acquisition succeeds only when no writer — in this JVM or any other process — is live;
        // an orphaned lock file is abandoned state itself, so cleaning beside it is correct.
        // The temp files are deleted while the locks are still held, so a writer that starts
        // meanwhile for one of these maps cannot have created its file yet.
        // 删除临时文件时仍持有这些锁，其间才启动的同图写入器还来不及创建自己的文件。
        List<FileLock> held = new ArrayList<>();
        List<FileChannel> channels = new ArrayList<>();
        try {
            for (Path lockPath : locks) {
                FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.WRITE);
                channels.add(channel);
                FileLock lock;
                try {
                    lock = channel.tryLock();
                } catch (java.nio.channels.OverlappingFileLockException overlapping) {
                    return 0; // a writer in this JVM is live: skip the whole directory
                }
                if (lock == null) {
                    return 0; // a writer in another process is live
                }
                held.add(lock);
            }
            int removed = 0;
            for (Path temp : temps) {
                if (deleteQuietly(temp)) {
                    removed++;
                }
            }
            return removed;
        } finally {
            for (FileLock lock : held) {
                releaseQuietly(lock);
            }
            for (FileChannel channel : channels) {
                closeQuietly(channel);
            }
        }
    }

    // =============================================================================================
    // Paths, id mapping, escaping
    // =============================================================================================

    /**
     * Map ids follow the namespaced-identifier alphabet ({@code [A-Za-z0-9_.:/-]}). Ids with
     * exactly one colon map onto human-readable directories; everything else uses the
     * deterministic fallback directory so no id can ever escape or collide silently.
     */
    static void validateMapId(String mapId) {
        Objects.requireNonNull(mapId, "mapId");
        if (!MAP_ID_PATTERN.matcher(mapId).matches()) {
            throw new IllegalArgumentException("map id must be 1-256 chars of [A-Za-z0-9_.:/-]: "
                    + abbreviate(mapId));
        }
    }

    private Path shortContainerPath(String mapId, boolean disambiguate) {
        String path = mapId.substring(mapId.lastIndexOf(':') + 1);
        String stem = java.util.Arrays.stream(path.split("/", -1)).map(SlimeTemplateStore::escapeSegment)
                .collect(java.util.stream.Collectors.joining("-"));
        if (stem.length() > 180) {
            stem = stem.substring(0, 180);
            disambiguate = true;
        }
        if (disambiguate) stem += "." + sha256Hex(mapId).substring(0, 16);
        return root.resolve(stem + CONTAINER_SUFFIX);
    }

    /** A namespaced map can use a short filename; irregular internal keys keep the legacy fallback. */
    private boolean usesShortFileName(String mapId) {
        return containerFileName(mapId, CONTAINER_SUFFIX).charAt(0) != SEGMENT_SEPARATOR;
    }

    /** Whether a root input uses one of this store's formal short names for its embedded ID. */
    public boolean isShortTemplatePath(Path path, String mapId) {
        validateMapId(mapId);
        if (!usesShortFileName(mapId)) return false;
        Path normalized = path.toAbsolutePath().normalize();
        return normalized.equals(shortContainerPath(mapId, false).toAbsolutePath().normalize())
                || normalized.equals(shortContainerPath(mapId, true).toAbsolutePath().normalize());
    }

    /** Short primary name or the older deterministic fallback for irregular internal ids. */
    private Path containerPath(String mapId, String suffix) {
        return usesShortFileName(mapId) ? shortContainerPath(mapId, false)
                : root.resolve(containerFileName(mapId, suffix));
    }

    /** The old namespace-prefixed flat name. Kept for read compatibility. */
    static String containerFileName(String mapId, String suffix) {
        int colon = mapId.indexOf(':');
        if (colon > 0 && colon == mapId.lastIndexOf(':') && colon < mapId.length() - 1) {
            String namespace = mapId.substring(0, colon);
            String path = mapId.substring(colon + 1);
            String[] segments = path.split("/", -1);
            boolean usable = true;
            for (String segment : segments) {
                if (segment.isEmpty()) {
                    usable = false;
                    break;
                }
            }
            if (usable) {
                StringBuilder name = new StringBuilder(escapeSegment(namespace));
                for (String segment : segments) {
                    name.append(SEGMENT_SEPARATOR).append(escapeSegment(segment));
                }
                return name.append(suffix).toString();
            }
        }
        return SEGMENT_SEPARATOR + "h" + sha256Hex(mapId).substring(0, 32) + suffix;
    }

    /** The superseded nested path of {@code mapId} under {@code base}. */
    private static Path nestedContainerPath(Path base, String mapId, String suffix) {
        int colon = mapId.indexOf(':');
        if (colon > 0 && colon == mapId.lastIndexOf(':') && colon < mapId.length() - 1) {
            String namespace = mapId.substring(0, colon);
            String path = mapId.substring(colon + 1);
            String[] segments = path.split("/", -1);
            boolean usable = true;
            for (String segment : segments) {
                if (segment.isEmpty()) {
                    usable = false;
                    break;
                }
            }
            if (usable) {
                Path dir = base.resolve(escapeSegment(namespace));
                for (int i = 0; i < segments.length - 1; i++) {
                    dir = dir.resolve(escapeSegment(segments[i]));
                }
                return dir.resolve(escapeSegment(segments[segments.length - 1]) + suffix);
            }
        }
        String hash = sha256Hex(mapId).substring(0, 32);
        return base.resolve("~h" + hash).resolve(hash + suffix);
    }

    /** Legacy templates remain readable from both their prefixed flat and nested locations. */
    private List<Path> legacyContainerCandidates(String mapId, String suffix) {
        List<Path> candidates = new ArrayList<>(3);
        candidates.add(root.resolve(containerFileName(mapId, suffix)));
        candidates.add(nestedContainerPath(root, mapId, suffix));
        Path parent = root.getParent();
        if (parent != null) {
            Path legacyRoot = parent.resolve(LEGACY_ROOT_NAME);
            if (!legacyRoot.equals(root)) candidates.add(nestedContainerPath(legacyRoot, mapId, suffix));
        }
        return candidates;
    }

    /** An unoccupied short target, or the existing short target belonging to this exact ID. */
    private Path shortWriteTarget(String mapId) throws IOException {
        Path primary = shortContainerPath(mapId, false);
        Path alternate = shortContainerPath(mapId, true);
        if (matchesTemplate(alternate, mapId)) return alternate;
        if (!primary.equals(alternate) && matchesTemplate(primary, mapId)) return primary;
        if (!Files.exists(primary, LinkOption.NOFOLLOW_LINKS)) return primary;
        if (!Files.exists(alternate, LinkOption.NOFOLLOW_LINKS)) return alternate;
        throw new FileAlreadyExistsException("Both short template names are occupied for " + mapId);
    }

    private boolean matchesTemplate(Path path, String mapId) throws IOException {
        return Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && mapId.equals(templateIdentity(path));
    }

    private Path resolveExistingContainer(String mapId, String suffix) throws IOException {
        boolean shortName = usesShortFileName(mapId);
        if (shortName) {
            Path alternate = shortContainerPath(mapId, true);
            if (matchesTemplate(alternate, mapId)) return alternate;
            Path primary = shortContainerPath(mapId, false);
            if (!primary.equals(alternate) && matchesTemplate(primary, mapId)) return primary;
        }
        for (Path candidate : legacyContainerCandidates(mapId, suffix)) {
            if (Files.isRegularFile(candidate)) return candidate;
        }
        return shortName ? shortWriteTarget(mapId) : containerPath(mapId, suffix);
    }

    /**
     * The superseded nested location of {@code mapId} inside the sibling legacy tree
     * ({@code <root>/../slime-templates/<ns>/<path>/<leaf>.sparkmap}), or the nested form inside
     * this root when there is no parent to resolve the sibling against — where an old save's
     * template and its {@code _drafts} sidecar directory live until something republishes the
     * map. Read-only callers use it to find pre-existing data; this store never writes there.
     * 该 {@code mapId} 在根目录旁旧树（{@code slime-templates}）中的旧嵌套位置——旧存档的模板及其
     * {@code _drafts} 伴随目录在重新发布之前所在之处。只读调用方用它找到既有数据；本仓库绝不在那里写入。
     */
    public Path legacyTemplatePath(String mapId) {
        validateMapId(mapId);
        Path parent = root.getParent();
        Path base = parent != null ? parent.resolve(LEGACY_ROOT_NAME) : root;
        return nestedContainerPath(base, mapId, CONTAINER_SUFFIX);
    }


    /**
     * Deterministic, injective filesystem escaping. The input alphabet never contains {@code =},
     * so a bare {@code =} can never appear in the output except as an escape introducer; output
     * characters are lowercase-only, making collisions impossible even on case-insensitive
     * filesystems: case folding is the identity on this alphabet, so equal-folded paths are
     * byte-identical paths, and decoding is unique.
     *
     * <ul>
     *   <li>{@code [a-z0-9_-]} pass through unchanged, everything else encodes as {@code =xx}
     *       (lowercase hex of the ASCII byte); uppercase letters therefore encode as their byte.
     *   <li>segments whose case-insensitive stem is a Windows device name, that end with a dot
     *       or space, or whose encoded form starts with {@code =} gain one extra {@code =} prefix.
     * </ul>
     */
    static String escapeSegment(String segment) {
        StringBuilder out = new StringBuilder(segment.length() + 4);
        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                out.append(c);
            } else {
                out.append('=');
                out.append(HEX[(c >> 4) & 0xF]);
                out.append(HEX[c & 0xF]);
            }
        }
        String encoded = out.toString();
        boolean prefix = encoded.startsWith("=") || segment.endsWith(".") || segment.endsWith(" ");
        if (!prefix) {
            String upper = segment.toUpperCase(java.util.Locale.ROOT);
            int dot = upper.indexOf('.');
            String stem = dot < 0 ? upper : upper.substring(0, dot);
            prefix = WINDOWS_RESERVED.contains(stem);
        }
        return prefix ? "=" + encoded : encoded;
    }

    private static boolean deleteQuietly(Path file) {
        try {
            return Files.deleteIfExists(file);
        } catch (IOException ignored) {
            return false; // best effort cleanup of module-owned files only
        }
    }

    // =============================================================================================
    // Writer
    // =============================================================================================

    /**
     * Streaming writer for one new revision. Not thread-safe; callers write entries and then call
     * {@link #publish()} exactly once. Always use try-with-resources: closing without publishing
     * discards the writer's temporary file and leaves the previously published template intact.
     *
     * <p>Entries go to the writer's own temporary file as they arrive: {@link #put} compresses
     * every full 2 MiB block and writes it out, so the writer holds one open block and the index
     * rows (name, length, CRC-32, SHA-256), never the map.
     * 条目一到就写进写入器自己的临时文件：{@link #put} 每攒满一个 2 MiB 块就压缩落盘，
     * 写入器只持有一个未满的块和索引行（名字、长度、CRC-32、SHA-256），从不持有整张地图。
     */
    public interface Writer extends AutoCloseable {
        /**
         * Appends one entry of opaque native bytes. {@code entry} must be a forward-slash relative
         * path ({@code region/0.0.nbt}, {@code entities/-1.3.nbt}, {@code data/idcounts.dat},
         * {@code metadata.nbt}); backslashes, {@code ..}, absolute or drive-qualified paths,
         * control characters and Windows-reserved segments are rejected, as are duplicates,
         * entries over {@link SlimeTemplateStore#MAX_ENTRY_BYTES}, more than
         * {@link SlimeTemplateStore#MAX_ENTRIES} entries and the reserved internal header name.
         * The array is not retained: the caller may reuse or drop it as soon as this returns.
         */
        void put(String entry, byte[] nativeData) throws IOException;

        /**
         * Finishes, verifies and atomically publishes the revision. The finished container is
         * re-read and verified (structure, compression blocks and per-entry SHA-256) and fsynced
         * before the atomic replace, and its directory is fsynced after it where the platform
         * allows; if the filesystem cannot replace atomically, publishing fails explicitly
         * without touching the existing template.
         */
        Published publish() throws IOException;

        /** Releases the writer; idempotent. Without a prior publish, discards the new revision. */
        @Override
        void close() throws IOException;
    }

    /**
     * The write-slot of one map: its target file and the held lock that serializes all writers.
     * Callers own {@code lockChannel}/{@code lock} and must release exactly once.
     */
    private record WriteSlot(Path target, FileChannel lockChannel, FileLock lock) {
    }

    private WriteSlot acquireWriteSlot(String mapId, boolean refuseExisting) throws IOException {
        Path primary = containerPath(mapId, CONTAINER_SUFFIX);
        Path dir = primary.getParent();
        Files.createDirectories(dir);
        String stem = primary.getFileName().toString();
        stem = stem.substring(0, stem.length() - CONTAINER_SUFFIX.length());
        Path lockPath = dir.resolve(stem + ".write.lock");
        FileChannel lockChannel = FileChannel.open(lockPath,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock lock;
        try {
            lock = lockChannel.tryLock();
        } catch (java.nio.channels.OverlappingFileLockException overlapping) {
            closeQuietly(lockChannel);
            throw new IOException("another writer is already open for map " + mapId, overlapping);
        } catch (IOException e) {
            closeQuietly(lockChannel);
            throw e;
        }
        if (lock == null) {
            closeQuietly(lockChannel);
            throw new IOException("another writer is already open for map " + mapId);
        }
        try {
            if (refuseExisting && Files.isRegularFile(resolveExistingContainer(mapId, CONTAINER_SUFFIX))) {
                throw new FileAlreadyExistsException("template already exists for map " + mapId);
            }
            Path target = usesShortFileName(mapId) ? shortWriteTarget(mapId) : primary;
            return new WriteSlot(target, lockChannel, lock);
        } catch (IOException | RuntimeException failure) {
            releaseQuietly(lock);
            closeQuietly(lockChannel);
            throw failure;
        }
    }

    private WriterImpl beginInternal(String mapId, boolean refuseExisting, int level) throws IOException {
        validateMapId(mapId);
        requireZstd();
        WriteSlot slot = acquireWriteSlot(mapId, refuseExisting);
        try {
            return new WriterImpl(mapId, slot.target(), slot.lockChannel(), slot.lock(), refuseExisting, level);
        } catch (IOException | RuntimeException e) {
            releaseQuietly(slot.lock());
            closeQuietly(slot.lockChannel());
            throw e;
        }
    }

    private final class WriterImpl implements Writer {
        private final String mapId;
        private final Path target;
        private final Path tempPath;
        private final FileChannel lockChannel;
        private final FileLock lock;
        private final boolean refuseExisting;
        /** Names only, for the duplicate check: payloads are on disk as soon as their block fills. */
        private final Set<String> names = new java.util.HashSet<>();
        private final StreamingEncoder encoder;

        private FileChannel channel;
        private boolean published;
        private boolean closed;
        /** Set when the temporary file can no longer become a valid container. */
        private boolean failed;

        WriterImpl(String mapId, Path target, FileChannel lockChannel, FileLock lock,
                boolean refuseExisting, int level) throws IOException {
            this.mapId = mapId;
            this.target = target;
            this.lockChannel = lockChannel;
            this.lock = lock;
            this.refuseExisting = refuseExisting;
            this.tempPath = target.getParent().resolve(".zwrite-" + randomToken(16) + ".tmp");
            // The writer owns exactly this one file and never looks at another. Maps that share
            // a folder (every map of one namespace does) hold different locks, so deleting other
            // ".zwrite-*.tmp" files here removed the temp of a writer publishing beside this one.
            // Leftovers of crashed writers are removed by cleanupAbandonedTemporaryFiles(), which
            // proves by the locks that nobody is writing.
            // 写入器只拥有这一个文件，绝不碰别的。同一目录下的地图（同命名空间的所有地图）各持各的锁，
            // 在这里删别的 ".zwrite-*.tmp" 会删掉旁边正在发布的写入器的临时文件。崩溃留下的残留由
            // cleanupAbandonedTemporaryFiles() 清理，它靠锁证明当时无人写入。
            FileChannel opened = FileChannel.open(tempPath,
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            try {
                this.encoder = new StreamingEncoder(opened, mapId, tempPath, null, level);
            } catch (IOException | RuntimeException e) {
                closeQuietly(opened);
                deleteQuietly(tempPath);
                throw e;
            }
            this.channel = opened;
        }

        /** Every refusal that leaves the writer usable: nothing was written for {@code entry} yet. */
        private void admit(String entry, long length) throws IOException {
            validateEntryName(entry);
            if (closed) {
                throw new IOException("writer is closed");
            }
            if (published) {
                throw new IOException("writer was already published");
            }
            if (failed) {
                throw new IOException("writer failed earlier and can no longer publish");
            }
            if (HEADER_ENTRY.equals(entry)) {
                throw new IOException("entry name is reserved for internal use: " + entry);
            }
            if (names.contains(entry)) {
                throw new IOException("duplicate entry: " + entry);
            }
            if (length > MAX_ENTRY_BYTES) {
                throw new IOException("entry " + entry + " is " + length
                        + " bytes, over the " + MAX_ENTRY_BYTES + " byte limit");
            }
            if (names.size() >= MAX_ENTRIES) {
                throw new IOException("template would hold more than " + MAX_ENTRIES + " entries");
            }
            names.add(entry);
        }

        @Override
        public synchronized void put(String entry, byte[] nativeData) throws IOException {
            Objects.requireNonNull(nativeData, "nativeData");
            admit(entry, nativeData.length);
            try {
                encoder.begin(entry, nativeData.length);
                encoder.write(nativeData, 0, nativeData.length);
                encoder.end();
            } catch (IOException | RuntimeException e) {
                failed = true;
                throw e;
            }
        }

        /**
         * Copies one entry of another container block by block, verifying its CRC-32 on the way:
         * the entry is never assembled in memory.
         * 按块从另一个容器复制一个条目，途中校验 CRC-32；条目从不在内存里拼成整块。
         */
        synchronized void putFrom(Baseline source, EntryMeta meta) throws IOException {
            admit(meta.name, meta.uncLen);
            try {
                encoder.begin(meta.name, meta.uncLen);
                for (int b = meta.startBlock; b <= meta.endBlock && meta.uncLen > 0; b++) {
                    byte[] block = BlockCache.decompress(source.contentToken, b,
                            source.compressedBlocks[b], source.blockUncLens[b]);
                    int from = b == meta.startBlock ? (int) meta.startOff : 0;
                    int to = b == meta.endBlock ? (int) meta.endOff : block.length;
                    if (to < from) {
                        throw new IOException("entry " + meta.name + " geometry mismatch while copying");
                    }
                    encoder.write(block, from, to - from);
                }
                if (encoder.end() != meta.crc) {
                    throw new IOException("entry " + meta.name + " CRC-32 mismatch");
                }
            } catch (IOException | RuntimeException e) {
                failed = true;
                throw e;
            }
        }

        @Override
        public synchronized Published publish() throws IOException {
            if (closed) {
                throw new IOException("writer is closed");
            }
            if (published) {
                throw new IOException("writer was already published");
            }
            if (failed) {
                throw new IOException("writer failed earlier and can no longer publish");
            }
            Baseline verified;
            try {
                encoder.finish();
                List<byte[]> inputShas = encoder.entryShas();
                channel.force(true);
                channel.close();
                channel = null;
                synchronized (verificationLock) {
                    verified = verifyArtifact(tempPath, inputShas);
                }
            } catch (IOException | RuntimeException e) {
                failed = true;
                cleanup();
                throw e instanceof IOException ? (IOException) e : new IOException(e);
            }
            try {
                if (refuseExisting && Files.isRegularFile(resolveExistingContainer(mapId, CONTAINER_SUFFIX))) {
                    throw new FileAlreadyExistsException("template already exists for map " + mapId);
                }
                if (usesShortFileName(mapId) && Files.exists(target, LinkOption.NOFOLLOW_LINKS) && !matchesTemplate(target, mapId)) {
                    throw new FileAlreadyExistsException("Short template name is occupied: " + target.getFileName());
                }
            } catch (IOException | RuntimeException conflict) {
                failed = true;
                cleanup();
                throw conflict;
            }
            try {
                Files.move(tempPath, target,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException notAtomic) {
                failed = true;
                cleanup();
                throw new AtomicMoveNotSupportedException(tempPath.toString(), target.toString(),
                        "filesystem cannot publish templates atomically; refusing to risk a torn file");
            } catch (IOException e) {
                failed = true;
                cleanup();
                throw e;
            }
            // The rename is only durable once the directory entry is: without this a power loss
            // shortly after publishing can bring back the previous template, or none.
            // 重命名要等目录项落盘才算持久：否则刚发布完就断电，重启后可能还是旧模板，甚至没有模板。
            forceDirectory(target.getParent());
            published = true;
            try {
                retainBaseline(mapId, verified);
            } catch (RuntimeException e) {
                cleanup();
                throw new IOException(e);
            }
            return new Published(verified.revision, target);
        }

        /** Idempotent teardown: drop the writer's own temp file, release the lock. */
        private void cleanup() {
            encoder.closeZstd();
            closeQuietly(channel);
            channel = null;
            deleteQuietly(tempPath);
            releaseQuietly(lock);
            closeQuietly(lockChannel);
        }

        @Override
        public synchronized void close() throws IOException {
            // Under the writer's monitor: the compression context is native memory and must not
            // be freed while another thread is inside put.
            // 持有写入器的监视器：压缩上下文是本地内存，不能在另一线程还在 put 时释放。
            if (closed) {
                return;
            }
            closed = true;
            cleanup();
        }
    }

    /**
     * Re-reads a just-written container and verifies the complete chain before anything may
     * replace the live file: whole-container SHA-256, structure, index hash, zstd frames and
     * per-entry CRC-32 — and, crucially, every entry is streamed back out and its SHA-256
     * compared against {@code inputShas}, the digests of the exact input bytes stashed while
     * encoding. The v2 index stores no per-entry SHA-256, so this publish-time comparison is
     * what proves the round trip truly lossless. Streaming is block by block, so verification
     * never expands the whole template.
     *
     * @return the verified baseline of the artifact
     */
    private static Baseline verifyArtifact(Path temp, List<byte[]> inputShas) throws IOException {
        Baseline verification = Baseline.parse(readFileBytes(temp), null);
        if (inputShas.size() != verification.entries.size()) {
            throw new IOException("artifact entry count " + verification.entries.size()
                    + " does not match the " + inputShas.size() + " encoded inputs");
        }
        int index = 0;
        for (EntryMeta meta : verification.entries.values()) {
            verification.verifyEntrySha256(meta, inputShas.get(index));
            index++;
        }
        return verification;
    }

    // =============================================================================================
    // Archive
    // =============================================================================================

    /** Identity of one published revision: its content-derived revision token and the live file. */
    public record Published(String revision, Path path) {
        public Published {
            Objects.requireNonNull(revision, "revision");
            Objects.requireNonNull(path, "path");
        }
    }

    /**
     * Immutable read-only view of one published revision, fully memory-resident: the compressed
     * container is held in RAM and payload reads never touch the filesystem, so replacing or
     * deleting the live file never affects an open archive. Byte arrays returned by
     * {@link #read} are independent copies — mutating them never affects the stored template.
     */
    public interface Archive extends AutoCloseable {
        /** The content-derived revision token of this archive. Available after close. */
        String revision();

        /** The map id embedded in this container. Available after close. */
        String mapId();

        /**
         * Caller-visible entry names, excluding internal bookkeeping entries.
         * @throws IllegalStateException if the archive is closed
         */
        Set<String> entries();

        /** Whether {@code entry} is present. Same close contract as {@link #entries()}. */
        default boolean has(String entry) {
            return entries().contains(entry);
        }

        /**
         * Reads one entry as an independent, hash-verified copy.
         * @throws NoSuchFileException if the entry is absent or is internal bookkeeping
         * @throws IOException         if the archive is closed, or the entry fails decompression
         *         or SHA-256 verification
         */
        byte[] read(String entry) throws IOException;

        /**
         * The full SHA-256 hex of the physical container bytes backing this archive — the exact
         * identity cached inspection results must pin, since one logical revision token can name
         * two physically different containers. Empty when the implementation cannot vouch for
         * physical bytes (test fakes): callers must treat an empty identity as never reusable.
         * Available after close, like {@link #revision()}.
         */
        default String contentIdentity() {
            return "";
        }

        /**
         * Releases the archive's memory hold on the template baseline: closing drops the strong
         * reference and exactly one pin, idempotently even under concurrency. Only
         * {@link #revision()} and {@link #mapId()} remain answerable afterwards.
         */
        @Override
        void close() throws IOException;
    }

    // =============================================================================================
    // Baseline: the memory-resident compressed template
    // =============================================================================================

    /**
     * Geometry of one entry inside the uncompressed stream.
     * Positions derive from insertion order over the dense stream; the whole-container
     * hash covers corruption and the publish-time re-read comparison covers losslessness.
     */
    private record EntryMeta(String name, long uncLen, long crc,
            int startBlock, int endBlock, long startOff, long endOff) {
    }

    /**
     * One immutable compressed template in memory. Compressed block frames are sliced out of the
     * container bytes; decompressed blocks are produced on demand through the global bounded
     * cache. Entry payloads verify against their indexed CRC-32; container-level integrity
     * is the whole-file SHA-256 verified at parse.
     */
    private static final class Baseline {
        /** Logical revision: the embedded source lineage token when the index carries one, else content-derived. */
        final String revision;
        /** Full SHA-256 hex of the physical container bytes: the identity decompression caching keys on. */
        final String contentToken;
        final String mapId;
        final byte[][] compressedBlocks;
        final long[] blockUncLens;
        final LinkedHashMap<String, EntryMeta> entries;
        final Set<String> entryNames;
        final long compressedBytes;
        /** Sum of the declared block sizes: what reading every entry would decompress. */
        final long uncompressedBytes;
        final AtomicInteger pins = new AtomicInteger();

        private Baseline(String revision, String contentToken, String mapId, byte[][] compressedBlocks,
                long[] blockUncLens, LinkedHashMap<String, EntryMeta> entries) {
            this.revision = revision;
            this.contentToken = contentToken;
            this.mapId = mapId;
            this.compressedBlocks = compressedBlocks;
            this.blockUncLens = blockUncLens;
            this.entries = entries;
            this.entryNames = Collections.unmodifiableSet(new TreeSet<>(entries.keySet()));
            long total = 0;
            for (byte[] block : compressedBlocks) {
                total += block.length;
            }
            this.compressedBytes = total;
            long plain = 0;
            for (long length : blockUncLens) {
                plain += length;
            }
            this.uncompressedBytes = plain;
        }

        /** Total compressed payload bytes: the dominant memory cost of this baseline. */
        long compressedBytes() {
            return compressedBytes;
        }

        /** Parses and structurally validates a full spkm v2 container held in memory.
         *  Superseded szst v1 containers and pre-v2 ZIP archives are rejected explicitly. */
        static Baseline parse(byte[] fileBytes, String expectedMapId) throws IOException {
            requireZstd();
            if (isV1Magic(fileBytes)) {
                throw new IOException("superseded szst v1 template containers are no longer readable"
                        + "; convert them offline before use");
            }
            if (isZipMagic(fileBytes)) {
                throw new IOException("pre-v2 ZIP template archives are no longer readable"
                        + "; convert them offline before use");
            }
            if (fileBytes.length >= CONTAINER_MAGIC.length) {
                boolean v2 = true;
                for (int i = 0; i < CONTAINER_MAGIC.length; i++) {
                    if (fileBytes[i] != CONTAINER_MAGIC[i]) {
                        v2 = false;
                    }
                }
                if (v2) {
                    return parseV2(fileBytes, expectedMapId);
                }
            }
            throw new IOException("not a spkm v2 template container (bad magic)");
        }

        private static Baseline parseV2(byte[] fileBytes, String expectedMapId) throws IOException {
            if (fileBytes.length < HEADER_BYTES + TRAILER_BYTES) {
                throw new IOException("container is too small to be valid: " + fileBytes.length + " bytes");
            }
            MessageDigest wholeFile = sha256();
            wholeFile.update(fileBytes, 0, fileBytes.length - TRAILER_BYTES);
            byte[] expectedHash = wholeFile.digest();
            byte[] trailer = java.util.Arrays.copyOfRange(fileBytes,
                    fileBytes.length - TRAILER_BYTES, fileBytes.length);
            if (!java.util.Arrays.equals(expectedHash, trailer)) {
                throw new IOException("container fails its whole-file SHA-256 (corrupt or truncated)");
            }
            HeaderInfo header = parseContainerHeader(fileBytes, CONTAINER_VERSION, fileBytes.length);
            if (header.indexOffset + header.indexCompLen + TRAILER_BYTES != fileBytes.length) {
                throw new IOException("container index geometry does not match the file size");
            }
            // The index is allocated at its declared size, so that size must be one the declared
            // counts can explain: two short strings, ten bytes a block and one row an entry
            // (a name is at most 512 characters). A file with no entries cannot ask for 64 MiB.
            // 索引按声明的大小分配，所以这个大小必须能由声明的计数解释：两个短字符串、每块 10 字节、
            // 每个条目一行（名字最多 512 个字符）。没有条目的文件不能要求 64 MiB。
            long indexCeiling = 32L + 2L * (5 + 4096) + 10L
                    + 10L * header.blockCount + (19L + 4L * 512) * header.entryCount;
            if (header.indexUncLen > indexCeiling
                    || (long) header.blockCount * MIN_FRAME_BYTES > header.indexOffset - HEADER_BYTES) {
                throw new IOException("container index declares " + header.indexUncLen + " bytes for "
                        + header.blockCount + " blocks and " + header.entryCount
                        + " entries, more than they can describe");
            }
            byte[] indexBlob = decompressDirect(
                    java.util.Arrays.copyOfRange(fileBytes, (int) header.indexOffset,
                            (int) (header.indexOffset + header.indexCompLen)),
                    header.indexUncLen, "index");
            if (indexBlob.length < 36) {
                throw new IOException("container index is implausibly small");
            }
            byte[] embeddedHash = java.util.Arrays.copyOfRange(indexBlob, 0, 32);
            byte[] body = java.util.Arrays.copyOfRange(indexBlob, 32, indexBlob.length);
            if (!java.util.Arrays.equals(embeddedHash, sha256().digest(body))) {
                throw new IOException("container index fails its embedded SHA-256");
            }

            ByteReader reader = new ByteReader(body);
            String mapId = reader.readVarintUtf8("mapId");
            if (expectedMapId != null && !expectedMapId.equals(mapId)) {
                throw new IOException("container is for map " + mapId + ", not " + expectedMapId);
            }
            String sourceRevision = reader.readVarintUtf8("source revision");
            if (sourceRevision.isEmpty()) {
                sourceRevision = null;
            }
            long declaredBlocks = reader.readVarint("blockCount");
            if (declaredBlocks != header.blockCount) {
                throw new IOException("index block count does not match the header");
            }
            int blockCount = header.blockCount;
            // Every count is checked against bytes the file really has before anything is sized
            // by it: a block is at least one zstd frame in the payload and two varints in the
            // index, so a 100-byte file cannot make the reader allocate tables for 16 million.
            // 任何计数在用来分配之前都要和文件里真实存在的字节核对：一个块在负载区至少是一个 zstd 帧、
            // 在索引里至少两个 varint，所以 100 字节的文件无法让读取方为 1600 万个块分配表。
            if ((long) blockCount * MIN_FRAME_BYTES > header.indexOffset - HEADER_BYTES
                    || (long) blockCount * MIN_INDEX_BLOCK_BYTES > reader.remaining()) {
                throw new IOException("container declares " + blockCount
                        + " blocks, more than its " + fileBytes.length + " bytes can hold");
            }
            long[] compLens = new long[blockCount];
            long[] uncLens = new long[blockCount];
            long totalUnc = 0;
            for (int i = 0; i < blockCount; i++) {
                compLens[i] = reader.readVarint("block compLen");
                uncLens[i] = reader.readVarint("block uncLen");
                if (compLens[i] <= 0 || uncLens[i] <= 0 || uncLens[i] > BLOCK_TARGET_BYTES) {
                    throw new IOException("index declares impossible geometry for block " + i);
                }
                totalUnc += uncLens[i];
            }
            long declaredEntries = reader.readVarint("entryCount");
            if (declaredEntries != header.entryCount) {
                throw new IOException("index entry count does not match the header");
            }
            int entryCount = header.entryCount;
            if (entryCount > MAX_ENTRIES) {
                throw new IOException("container declares " + entryCount + " entries, over the limit of "
                        + MAX_ENTRIES);
            }
            if ((long) entryCount * MIN_INDEX_ENTRY_BYTES > reader.remaining()) {
                throw new IOException("container declares " + entryCount
                        + " entries, more than its index of " + body.length + " bytes can hold");
            }

            // Slice the compressed blocks out of the container bytes using index geometry.
            long pos = HEADER_BYTES;
            byte[][] blocks = new byte[blockCount][];
            for (int i = 0; i < blockCount; i++) {
                long end = pos + compLens[i];
                if (end > header.indexOffset) {
                    throw new IOException("container truncated: block " + i + " extends into the index");
                }
                blocks[i] = java.util.Arrays.copyOfRange(fileBytes, (int) pos, (int) end);
                pos = end;
            }
            if (pos != header.indexOffset) {
                throw new IOException("container block geometry does not match the index offset");
            }

            // Entries: front-coded names over UTF-8 bytes (never decoded piecemeal, so a name
            // can never be mangled by a split surrogate or a partial multi-byte sequence),
            // varint lengths, fixed CRC-32. Positions derive from the dense stream order.
            LinkedHashMap<String, EntryMeta> entries = new LinkedHashMap<>();
            byte[] previousName = new byte[0];
            // Entries are dense and in stream order, so the block of the next entry is never
            // before the block of the previous one: one cursor replaces a scan of every block per
            // entry, which let a crafted index cost entries x blocks comparisons.
            // 条目按流顺序密排，下一个条目所在的块不会早于上一个：用一个游标代替"每个条目扫一遍所有块"，
            // 后者能让精心构造的索引耗费 条目数 × 块数 次比较。
            int cursorBlock = 0;
            long[] blockStart = new long[blockCount];
            {
                long cursor = 0;
                for (int i = 0; i < blockCount; i++) {
                    blockStart[i] = cursor;
                    cursor += uncLens[i];
                }
            }
            long streamPos = 0;
            for (int i = 0; i < entryCount; i++) {
                int prefix = (int) reader.readVarint("entry name prefix length");
                int suffixLen = (int) reader.readVarint("entry name suffix length");
                if (prefix > previousName.length || suffixLen > 4096) {
                    throw new IOException("container index declares impossible front coding at entry " + i);
                }
                byte[] suffix = reader.readBytes(suffixLen, "entry name suffix");
                byte[] nameBytes = new byte[prefix + suffixLen];
                System.arraycopy(previousName, 0, nameBytes, 0, prefix);
                System.arraycopy(suffix, 0, nameBytes, prefix, suffixLen);
                String name = decodeUtf8Strictly(nameBytes, "entry name");
                previousName = nameBytes;
                long uncLen = reader.readVarint("entry uncLen");
                long crc = reader.readU32("entry crc");
                try {
                    validateEntryName(name);
                } catch (IllegalArgumentException unsafe) {
                    throw new IOException("container holds an unsafe entry name: " + abbreviate(name), unsafe);
                }
                if (uncLen > MAX_ENTRY_BYTES) {
                    throw new IOException("entry " + name + " exceeds the entry size limit");
                }
                if (entries.containsKey(name)) {
                    throw new IOException("container holds duplicate entry: " + name);
                }
                if (uncLen == 0) {
                    entries.put(name, new EntryMeta(name, 0, crc, 0, 0, 0, 0));
                    continue;
                }
                long endPos = streamPos + uncLen;
                if (endPos > totalUnc) {
                    throw new IOException("entry " + name + " extends past the uncompressed stream");
                }
                while (streamPos >= blockStart[cursorBlock] + uncLens[cursorBlock]) {
                    cursorBlock++;
                }
                int startBlock = cursorBlock;
                while (endPos - 1 >= blockStart[cursorBlock] + uncLens[cursorBlock]) {
                    cursorBlock++;
                }
                int endBlock = cursorBlock;
                long startOff = streamPos - blockStart[startBlock];
                long endOff = endPos - blockStart[endBlock];
                if (uncLen < BLOCK_TARGET_BYTES && startBlock != endBlock) {
                    throw new IOException("entry " + name + " straddles compression blocks"
                            + " although it fits inside one");
                }
                entries.put(name, new EntryMeta(name, uncLen, crc, startBlock, endBlock, startOff, endOff));
                streamPos = endPos;
            }
            if (streamPos != totalUnc) {
                throw new IOException("container entries do not cover the whole uncompressed stream");
            }
            if (reader.remaining() != 0) {
                throw new IOException("container index has trailing garbage");
            }
            String contentToken = hex(sha256().digest(fileBytes));
            String revision = sourceRevision != null ? sourceRevision
                    : "z" + hex(trailer).substring(0, 16);
            return new Baseline(revision, contentToken, mapId, blocks, uncLens, entries);
        }

        /**
         * Streams one entry block by block and proves its indexed CRC-32 against real payload
         * bytes, without ever materializing the entry: the completeness proof a same-identity
         * byte install needs before the original bytes may be trusted in place.
         */
        void validateEntryCrc(EntryMeta meta) throws IOException {
            CRC32 crc = new CRC32();
            for (int b = meta.startBlock; b <= meta.endBlock && meta.uncLen > 0; b++) {
                byte[] decompressed = BlockCache.decompress(contentToken, b, compressedBlocks[b], blockUncLens[b]);
                int from = b == meta.startBlock ? (int) meta.startOff : 0;
                int to = b == meta.endBlock ? (int) meta.endOff : decompressed.length;
                if (to - from < 0) {
                    throw new IOException("entry " + meta.name + " geometry mismatch while verifying");
                }
                crc.update(decompressed, from, to - from);
            }
            if (crc.getValue() != meta.crc) {
                throw new IOException("entry " + meta.name + " CRC-32 mismatch");
            }
        }

        /**
         * Publish-time losslessness proof: streams one entry out of the finished container and
         * compares its SHA-256 against {@code expectedSha256}, the digest of the exact input
         * bytes stashed while encoding. Used for v2 artifacts, whose index stores no per-entry
         * hash; the CRC-32 chain is checked alongside.
         */
        void verifyEntrySha256(EntryMeta meta, byte[] expectedSha256) throws IOException {
            verifyEntry(meta, Objects.requireNonNull(expectedSha256, "expectedSha256"));
        }

        private void verifyEntry(EntryMeta meta, byte[] expectedSha256) throws IOException {
            MessageDigest digest = sha256();
            CRC32 crc = new CRC32();
            if (meta.uncLen == 0) {
                digest.update(new byte[0]);
            }
            for (int b = meta.startBlock; b <= meta.endBlock && meta.uncLen > 0; b++) {
                byte[] decompressed = BlockCache.decompress(contentToken, b, compressedBlocks[b], blockUncLens[b]);
                int from = b == meta.startBlock ? (int) meta.startOff : 0;
                int to = b == meta.endBlock ? (int) meta.endOff : decompressed.length;
                if (to - from < 0) {
                    throw new IOException("entry " + meta.name + " geometry mismatch while verifying");
                }
                digest.update(decompressed, from, to - from);
                crc.update(decompressed, from, to - from);
            }
            if (crc.getValue() != meta.crc) {
                throw new IOException("entry " + meta.name + " CRC-32 mismatch");
            }
            if (!MessageDigest.isEqual(digest.digest(), expectedSha256)) {
                throw new IOException("entry " + meta.name + " SHA-256 mismatch");
            }
        }

        /** Reads one entry verified against its indexed checksums; output is an independent array. */
        byte[] readEntry(EntryMeta meta) throws IOException {
            if (meta.uncLen == 0) {
                byte[] empty = new byte[0];
                return empty;
            }
            if (meta.uncLen > Integer.MAX_VALUE) {
                throw new IOException("entry " + meta.name + " is too large to materialize in memory");
            }
            byte[] out = new byte[(int) meta.uncLen];
            int written = 0;
            for (int b = meta.startBlock; b <= meta.endBlock; b++) {
                byte[] decompressed = BlockCache.decompress(contentToken, b, compressedBlocks[b], blockUncLens[b]);
                int from = b == meta.startBlock ? (int) meta.startOff : 0;
                int to = b == meta.endBlock ? (int) meta.endOff : decompressed.length;
                int len = to - from;
                if (len < 0 || written + len > out.length) {
                    throw new IOException("entry " + meta.name + " geometry mismatch while reading");
                }
                System.arraycopy(decompressed, from, out, written, len);
                written += len;
            }
            if (written != out.length) {
                throw new IOException("entry " + meta.name + " truncated: expected " + out.length
                        + " bytes, assembled " + written);
            }
            CRC32 crc = new CRC32();
            crc.update(out);
            if (crc.getValue() != meta.crc) {
                throw new IOException("entry " + meta.name + " CRC-32 mismatch");
            }
            return out;
        }
    }

    /**
     * JVM-wide bounded LRU cache of decompressed compression blocks. Keys are the physical
     * content hash of the container plus the block index — deliberately never the logical
     * revision, because a lineage-preserving re-encode lets one logical revision name two
     * physically different containers whose blocks must never cross-hit — and never a Baseline
     * object, so a cached block cannot keep an evicted template's compressed bytes or index
     * alive. Eviction is reclaiming: any reader can always recompute a block from its
     * compressed bytes, and
     * {@link SlimeTemplateStore#clearDecompressCache()} drops everything deterministically.
     */
    private static final class BlockCache {
        private static final Map<String, byte[]> CACHE = new LinkedHashMap<>();
        private static final Map<String, CompletableFuture<byte[]>> IN_FLIGHT = new ConcurrentHashMap<>();
        private static long cacheBytes;

        static byte[] decompress(String revision, int blockIndex, byte[] compressed, long uncLen)
                throws IOException {
            if (uncLen > DECOMPRESS_CACHE_ADMISSION) {
                return decompressDirect(compressed, uncLen, "block " + blockIndex);
            }
            String key = revision + ":" + blockIndex;
            synchronized (CACHE) {
                byte[] hit = CACHE.remove(key);
                if (hit != null) {
                    CACHE.put(key, hit); // reinsert at MRU tail
                    return hit;
                }
            }
            CompletableFuture<byte[]> future = new CompletableFuture<>();
            CompletableFuture<byte[]> existing = IN_FLIGHT.putIfAbsent(key, future);
            if (existing != null) {
                try {
                    return existing.get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("interrupted while decompressing block " + blockIndex, e);
                } catch (ExecutionException e) {
                    throw asIo(e.getCause());
                }
            }
        try {
            byte[] data = decompressDirect(compressed, uncLen, "block " + blockIndex);
            synchronized (CACHE) {
                // Re-check inside the lock: another thread may have cached this block while we
                // decompressed. Prefer the cached copy and admit ours only when absent, so
                // duplicate work can never double-count against the budget.
                byte[] existingCopy = CACHE.remove(key);
                if (existingCopy != null) {
                    CACHE.put(key, existingCopy);
                    future.complete(existingCopy);
                    return existingCopy;
                }
                cacheBytes += data.length;
                CACHE.put(key, data);
                var iterator = CACHE.entrySet().iterator();
                while (cacheBytes > DECOMPRESS_CACHE_BYTES && iterator.hasNext()) {
                    Map.Entry<String, byte[]> eldest = iterator.next();
                    iterator.remove();
                    cacheBytes -= eldest.getValue().length;
                }
            }
            future.complete(data);
            return data;
        } catch (Throwable t) {
            future.completeExceptionally(t);
            throw asIo(t);
        } finally {
            IN_FLIGHT.remove(key, future);
        }
        }

        private static IOException asIo(Throwable t) {
            if (t instanceof IOException io) {
                return io;
            }
            return new IOException("compression block failed verification", t);
        }
    }


    private static byte[] decompressDirect(byte[] compressed, long uncLen, String what) throws IOException {
        if (uncLen < 0 || uncLen > Integer.MAX_VALUE) {
            throw new IOException(what + " declares an impossible uncompressed length " + uncLen);
        }
        byte[] out = new byte[(int) uncLen];
        try (ZstdInputStream zin = new ZstdInputStream(new ByteArrayInputStream(compressed))) {
            int total = 0;
            while (total < out.length) {
                int read = zin.read(out, total, out.length - total);
                if (read < 0) {
                    throw new IOException(what + " is truncated: expected " + uncLen + " bytes, got " + total);
                }
                total += read;
            }
            if (zin.read() != -1) {
                throw new IOException(what + " decompresses past its indexed length " + uncLen);
            }
        } catch (ZstdIOException e) {
            throw new IOException(what + " is not a readable zstd frame: " + e.getMessage(), e);
        }
        return out;
    }

    private static final class ArchiveImpl implements Archive {
        /**
         * Strong reference to the whole baseline, dropped by {@link #close()}: a closed archive
         * must never keep the compressed bytes and index of an entire template alive. Reads that
         * already passed the open check hold their own local reference, so they finish correctly
         * even when a concurrent close runs — close only affects operations that start later.
         * Written exactly once (to null) inside the close CAS and volatile for safe publication.
         */
        private volatile Baseline baseline;
        private final SlimeTemplateStore store; // null for external archives
        /** Lightweight identity snapshots: answerable after close without holding the baseline. */
        private final String revision;
        private final String mapId;
        private final String contentIdentity;
        private final java.util.concurrent.atomic.AtomicBoolean closed =
                new java.util.concurrent.atomic.AtomicBoolean();

        /**
         * The caller must already hold exactly one pin on {@code baseline} for this archive;
         * the constructor never pins by itself, so pinning can happen inside the store's
         * baselines lock where eviction cannot interleave.
         */
        ArchiveImpl(Baseline baseline, SlimeTemplateStore store) {
            this.baseline = baseline;
            this.store = store;
            this.revision = baseline.revision;
            this.mapId = baseline.mapId;
            this.contentIdentity = baseline.contentToken;
        }

        @Override
        public String revision() {
            return revision;
        }

        @Override
        public String mapId() {
            return mapId;
        }

        @Override
        public String contentIdentity() {
            return contentIdentity;
        }

        /** Live baseline or failure: the single choke point for all payload access. */
        private Baseline requireOpen() {
            Baseline current = baseline;
            if (current == null) {
                throw new IllegalStateException("archive is closed");
            }
            return current;
        }

        @Override
        public Set<String> entries() {
            return requireOpen().entryNames;
        }

        @Override
        public byte[] read(String entry) throws IOException {
            Objects.requireNonNull(entry, "entry");
            Baseline current = baseline;
            if (current == null) {
                throw new IOException("archive is closed");
            }
            EntryMeta meta = current.entries.get(entry);
            if (meta == null || HEADER_ENTRY.equals(entry)) {
                throw new NoSuchFileException("no entry " + entry + " in revision " + current.revision);
            }
            return current.readEntry(meta);
        }

        /**
         * Idempotent under concurrency: exactly one thread wins the CAS, drops the strong
         * baseline reference and releases exactly one pin. Concurrent duplicate closes can never
         * double-release, which would corrupt the pin accounting of every other open archive.
         */
        @Override
        public void close() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            Baseline released = baseline;
            baseline = null;
            if (released != null && released.pins.decrementAndGet() <= 0 && store != null) {
                store.evictUnpinnedOverflow();
            }
        }
    }

    // =============================================================================================
    // Baseline retention ("current + next" counting pins and cache together)
    // =============================================================================================

    /**
     * Resolves the baseline of {@code file} pinned exactly once for the caller. Lookup, reuse,
     * insertion and pinning all happen inside the baselines lock, so eviction can never slip
     * between "the cache handed out this baseline" and "the caller's pin exists": the returned
     * baseline is protected from the moment the lock is released.
     */
    private static String baselineKey(String mapId, String revision) { return mapId + '\0' + revision; }

    private Baseline baselineFor(String mapId, Path file) throws IOException {
        // Parse first, then key on the logical revision inside it. The file is always replaced
        // atomically, so a read can never tear, and v2's whole-file hash makes a mixed or
        // corrupted read fail closed inside the parse itself. Cache reuse additionally requires
        // the same physical content token: a lineage-preserving re-encode lets one logical
        // revision name two physically different containers, and the live file's incarnation must win.
        Baseline parsed = Baseline.parse(readFileBytes(file), mapId);
        String key = baselineKey(mapId, parsed.revision);
        synchronized (baselines) {
            Baseline cached = baselines.get(key);
            if (cached != null && cached.contentToken.equals(parsed.contentToken)) {
                baselines.remove(key);
                baselines.put(key, cached); // MRU tail
                cached.pins.incrementAndGet();
                return cached;
            }
            // No reusable incarnation: install this parse. A different-content entry under the
            // same key is superseded (the live file is authoritative); pinned archives on it
            // hold their own references and are unaffected by cache replacement.
            baselines.remove(key);
            baselines.put(key, parsed);
            parsed.pins.incrementAndGet();
            evictUnpinnedOverflowLocked();
            return parsed;
        }
    }

    private void retainBaseline(String mapId, Baseline baseline) {
        String key = baselineKey(mapId, baseline.revision);
        synchronized (baselines) {
            baselines.remove(key);
            baselines.put(key, baseline);
            evictUnpinnedOverflowLocked();
        }
    }

    private void evictUnpinnedOverflow() {
        synchronized (baselines) {
            evictUnpinnedOverflowLocked();
        }
    }

    /**
     * Protected residency budget: at most {@link #BASELINE_PROTECTED} baselines counting pinned
     * archives and the unpinned cache together. Pinned baselines can never be dropped (they are
     * the correctness guarantee for open archives), so excess unpinned baselines are evicted
     * first; a baseline dropped here reloads from disk transparently if needed again.
     */
    private void evictUnpinnedOverflowLocked() {
        int pinned = 0;
        for (Baseline baseline : baselines.values()) {
            if (baseline.pins.get() > 0) {
                pinned++;
            }
        }
        int unpinnedBudget = Math.max(0, BASELINE_PROTECTED - pinned);
        int unpinned = 0;
        for (Baseline baseline : baselines.values()) {
            if (baseline.pins.get() == 0) {
                unpinned++;
            }
        }
        var iterator = baselines.entrySet().iterator();
        while (unpinned > unpinnedBudget && iterator.hasNext()) {
            Map.Entry<String, Baseline> eldest = iterator.next();
            if (eldest.getValue().pins.get() == 0) {
                iterator.remove();
                unpinned--;
            }
        }
    }

    // =============================================================================================
    // Streaming container encoder: entries -> spkm v2 file
    // =============================================================================================

    /**
     * Streams entries into the {@code spkm} v2 layout on a FileChannel: 48 zero header bytes
     * (backfilled with the real header at the end), then back-to-back zstd frames — each
     * compressed one-shot from a bounded plaintext buffer of at most {@link #BLOCK_TARGET_BYTES}
     * at level {@value #ZSTD_LEVEL} with a frame checksum — then one zstd-compressed dense
     * index, then the trailing 32-byte whole-file SHA-256.
     *
     * <p>Placement rule: entries smaller than a block never straddle one — an entry that does
     * not fit the remainder of the open block starts a fresh block, leaving the remainder
     * unused — while entries of block size or larger flow across consecutive blocks. The
     * uncompressed stream itself stays dense: entry positions derive purely from insertion
     * order, which is why the index stores no geometry at all.
     *
     * <p>Peak memory is one compression block, one output frame and a compression context bounded
     * by a 2 MiB window, independent of template and entry size: an entry is fed in pieces
     * ({@link #begin}, {@link #write}, {@link #end}) and never held. The SHA-256 of every input
     * entry is stashed in memory for the publish-time re-read comparison ({@link #entryShas()});
     * per-entry hashes never enter the file.
     */
    private static final class StreamingEncoder {
        private final FileChannel channel;
        private final Path path;
        private final String mapId;
        private final @org.jetbrains.annotations.Nullable String sourceRevision;
        private final com.github.luben.zstd.ZstdCompressCtx zstd;
        private final List<String> names = new ArrayList<>();
        private final List<long[]> entryStats = new ArrayList<>(); // [uncLen, crc]
        private final List<byte[]> shas = new ArrayList<>();
        private final List<long[]> blockSizes = new ArrayList<>(); // [compLen, uncLen]

        private final byte[] blockPlain = new byte[BLOCK_TARGET_BYTES];
        private final byte[] frame = new byte[(int) com.github.luben.zstd.Zstd.compressBound(BLOCK_TARGET_BYTES)];
        private int blockFill;
        private long written = HEADER_BYTES;
        private boolean finished;
        private boolean zstdClosed;

        /** The entry being fed, or null between entries. */
        private @org.jetbrains.annotations.Nullable String openName;
        private long openLength;
        private long openWritten;
        private MessageDigest openSha;
        private final CRC32 openCrc = new CRC32();

        StreamingEncoder(FileChannel channel, String mapId, Path path,
                @org.jetbrains.annotations.Nullable String sourceRevision, int level) throws IOException {
            this.channel = channel;
            this.mapId = mapId;
            this.path = path;
            this.sourceRevision = sourceRevision;
            writeFully(ByteBuffer.wrap(new byte[HEADER_BYTES]));
            this.zstd = new com.github.luben.zstd.ZstdCompressCtx()
                    .setLevel(level)
                    .setChecksum(true)
                    .setWindowLog(ZSTD_WINDOW_LOG);
        }

        /** Opens an entry of exactly {@code length} bytes; the length decides its block placement. */
        void begin(String name, long length) throws IOException {
            if (finished) {
                throw new IOException("encoder is closed");
            }
            if (openName != null) {
                throw new IOException("entry " + openName + " is still open");
            }
            if (length > 0 && length < BLOCK_TARGET_BYTES && blockFill + length > BLOCK_TARGET_BYTES) {
                // Small entries never straddle: close the open block and start a fresh one.
                flushBlock();
            }
            openName = name;
            openLength = length;
            openWritten = 0;
            openSha = sha256();
            openCrc.reset();
        }

        /** Feeds the next bytes of the open entry; every block that fills is compressed and written. */
        void write(byte[] data, int offset, int length) throws IOException {
            if (openName == null) {
                throw new IOException("no entry is open");
            }
            if (openWritten + length > openLength) {
                throw new IOException("entry " + openName + " is longer than the " + openLength
                        + " bytes it declared");
            }
            openSha.update(data, offset, length);
            openCrc.update(data, offset, length);
            int done = 0;
            while (done < length) {
                int piece = Math.min(length - done, BLOCK_TARGET_BYTES - blockFill);
                System.arraycopy(data, offset + done, blockPlain, blockFill, piece);
                blockFill += piece;
                done += piece;
                if (blockFill == BLOCK_TARGET_BYTES) {
                    flushBlock();
                }
            }
            openWritten += length;
        }

        /** Closes the open entry and answers its CRC-32. */
        long end() throws IOException {
            if (openName == null) {
                throw new IOException("no entry is open");
            }
            if (openWritten != openLength) {
                throw new IOException("entry " + openName + " ended after " + openWritten
                        + " of its " + openLength + " bytes");
            }
            long crc = openCrc.getValue();
            names.add(openName);
            entryStats.add(new long[]{openLength, crc});
            shas.add(openSha.digest());
            openName = null;
            openSha = null;
            return crc;
        }

        /** Compresses the open plaintext block in one shot and appends its frame to the file. */
        private void flushBlock() throws IOException {
            int unc = blockFill;
            if (unc == 0) {
                return;
            }
            int compressed = zstd.compressByteArray(frame, 0, frame.length, blockPlain, 0, unc);
            blockFill = 0;
            writeFully(ByteBuffer.wrap(frame, 0, compressed));
            written += compressed;
            blockSizes.add(new long[]{compressed, unc});
        }

        private void writeFully(ByteBuffer buffer) throws IOException {
            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }
        }

        /** SHA-256 of every input entry in insertion order, for publish-time verification. */
        List<byte[]> entryShas() {
            return shas;
        }

        void finish() throws IOException {
            if (finished) {
                throw new IOException("encoder is closed");
            }
            if (openName != null) {
                throw new IOException("entry " + openName + " is still open");
            }
            finished = true;
            try {
                flushBlock();

                // Dense index body: mapId and the optional source lineage revision, the block table
                // (compressed and uncompressed lengths, nothing else) and the entry table
                // (front-coded UTF-8 names, varint lengths, CRC-32). Positions are implicit.
                ByteArrayOutputStream bodyOut = new ByteArrayOutputStream(64 * 1024);
                writeVarintUtf8(bodyOut, mapId);
                writeVarintUtf8(bodyOut, sourceRevision == null ? "" : sourceRevision);
                writeVarint(bodyOut, blockSizes.size());
                for (long[] block : blockSizes) {
                    writeVarint(bodyOut, block[0]); // compLen
                    writeVarint(bodyOut, block[1]); // uncLen
                }
                writeVarint(bodyOut, names.size());
                byte[] previousName = new byte[0];
                for (int i = 0; i < names.size(); i++) {
                    byte[] name = names.get(i).getBytes(StandardCharsets.UTF_8);
                    int prefix = commonPrefixBytes(previousName, name);
                    writeVarint(bodyOut, prefix);
                    writeVarint(bodyOut, name.length - prefix);
                    bodyOut.write(name, prefix, name.length - prefix);
                    writeVarint(bodyOut, entryStats.get(i)[0]);
                    writeU32(bodyOut, entryStats.get(i)[1]);
                    previousName = name;
                }
                byte[] body = bodyOut.toByteArray();
                byte[] bodyHash = sha256().digest(body);
                byte[] indexPlain = new byte[32 + body.length];
                System.arraycopy(bodyHash, 0, indexPlain, 0, 32);
                System.arraycopy(body, 0, indexPlain, 32, body.length);
                byte[] indexFrame = zstd.compress(indexPlain);

                if (indexPlain.length > MAX_HEADER_BYTES) {
                    throw new IOException("template index is " + indexPlain.length
                            + " bytes, over the " + MAX_HEADER_BYTES + " byte limit a reader accepts");
                }
                long indexOffset = written;
                writeFully(ByteBuffer.wrap(indexFrame));

                ByteBuffer header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN);
                header.put(CONTAINER_MAGIC);
                header.put((byte) CONTAINER_VERSION);
                header.put((byte) 0);
                header.putShort((short) HEADER_BYTES);
                header.putLong(indexOffset);
                header.putLong(indexFrame.length);
                header.putLong(indexPlain.length);
                header.putInt(blockSizes.size());
                header.putInt(names.size());
                header.flip();
                long headerAt = 0;
                while (header.hasRemaining()) {
                    headerAt += channel.write(header, headerAt);
                }

                // The whole-file SHA-256 covers the just-backfilled header plus payload plus
                // index. It is only computable after the header is final, so the file is
                // re-read once (hot cache, sequential) and the digest appended as the trailer.
                byte[] hash = sha256OfFileBytes(path);
                channel.position(channel.size());
                writeFully(ByteBuffer.wrap(hash));
            } finally {
                closeZstd();
            }
        }

        /** Releases the native compression context; idempotent and safe after a failed finish. */
        void closeZstd() {
            if (!zstdClosed) {
                zstdClosed = true;
                zstd.close();
            }
        }

        private static int commonPrefixBytes(byte[] a, byte[] b) {
            int limit = Math.min(a.length, b.length);
            int i = 0;
            while (i < limit && a[i] == b[i]) {
                i++;
            }
            return i;
        }

        private static void writeVarint(ByteArrayOutputStream out, long value) {
            long v = value;
            while (true) {
                int bits = (int) (v & 0x7F);
                v >>>= 7;
                if (v == 0) {
                    out.write(bits);
                    return;
                }
                out.write(bits | 0x80);
            }
        }

        private static void writeU32(ByteArrayOutputStream out, long value) {
            out.write((int) value & 0xFF);
            out.write((int) (value >>> 8) & 0xFF);
            out.write((int) (value >>> 16) & 0xFF);
            out.write((int) (value >>> 24) & 0xFF);
        }

        private static void writeVarintUtf8(ByteArrayOutputStream out, String text) {
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            writeVarint(out, bytes.length);
            out.write(bytes, 0, bytes.length);
        }
    }

    /** Strict little-endian reader over the index body. */
    private static final class ByteReader {
        private final byte[] data;
        private int pos;

        ByteReader(byte[] data) {
            this.data = data;
        }

        long readU32(String what) throws IOException {
            require(4, what);
            long value = ((long) data[pos] & 0xFF)
                    | (((long) data[pos + 1] & 0xFF) << 8)
                    | (((long) data[pos + 2] & 0xFF) << 16)
                    | (((long) data[pos + 3] & 0xFF) << 24);
            pos += 4;
            return value;
        }

        byte[] readBytes(int len, String what) throws IOException {
            require(len, what);
            byte[] out = java.util.Arrays.copyOfRange(data, pos, pos + len);
            pos += len;
            return out;
        }

        /** LEB128 varint, at most five bytes (32-bit range), strict about truncation and overflow. */
        long readVarint(String what) throws IOException {
            long result = 0;
            for (int shift = 0; shift < 35; shift += 7) {
                require(1, what);
                int bits = data[pos] & 0xFF;
                pos++;
                result |= (long) (bits & 0x7F) << shift;
                if ((bits & 0x80) == 0) {
                    if (result > 0xFFFFFFFFL) {
                        throw new IOException("index " + what + " overflows 32 bits");
                    }
                    return result;
                }
            }
            throw new IOException("index " + what + " is an unterminated varint");
        }

        String readVarintUtf8(String what) throws IOException {
            long len = readVarint(what + " length");
            if (len > 4096) {
                throw new IOException("index " + what + " is implausibly long: " + len);
            }
            byte[] bytes = readBytes((int) len, what);
            return decodeUtf8Strictly(bytes, what);
        }

        int remaining() {
            return data.length - pos;
        }

        private void require(int len, String what) throws IOException {
            if (pos + len > data.length) {
                throw new IOException("container index truncated while reading " + what);
            }
        }
    }

    /**
     * Strict UTF-8 decoding of a complete byte sequence: malformed input (truncated multi-byte
     * sequences, lone surrogates' byte patterns, overlong forms) fails the container rather
     * than silently mangling a name into replacement characters. Front-coded names are always
     * reassembled as bytes first and only then decoded, so no multi-byte sequence is ever split.
     */
    private static String decodeUtf8Strictly(byte[] bytes, String what) throws IOException {
        try {
            return java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            throw new IOException("container index holds malformed UTF-8 in " + what, e);
        }
    }

    private record HeaderInfo(long indexOffset, long indexCompLen, long indexUncLen,
            int blockCount, int entryCount) {
    }

    /**
     * Parses the fixed 48-byte header: version and global geometry. The magic family was already
     * established by the caller's format dispatch. Per-block compressed lengths live in the
     * index, so structural cross-checks complete only after it is parsed.
     */
    private static HeaderInfo parseContainerHeader(byte[] fileBytes, int expectedVersion, long fileSize) throws IOException {
        if (fileBytes.length < HEADER_BYTES) {
            throw new IOException("container is too small to be valid: " + fileBytes.length + " bytes");
        }
        int version = fileBytes[4] & 0xFF;
        if (version != expectedVersion) {
            throw new IOException("unsupported container version " + version
                    + " (this build reads " + expectedVersion + ")");
        }
        ByteBuffer header = ByteBuffer.wrap(fileBytes, 0, HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        header.position(6);
        int headerLen = header.getShort() & 0xFFFF;
        if (headerLen != HEADER_BYTES) {
            throw new IOException("container header length mismatch: " + headerLen);
        }
        long indexOffset = header.getLong();
        long indexCompLen = header.getLong();
        long indexUncLen = header.getLong();
        int blockCount = header.getInt();
        int entryCount = header.getInt();
        if (blockCount < 0 || blockCount > 16 * 1024 * 1024 || entryCount < 0 || entryCount > MAX_ENTRIES) {
            throw new IOException("container declares impossible block/entry counts");
        }
        if (indexOffset < HEADER_BYTES || indexOffset > fileSize || indexCompLen > fileSize - indexOffset
                || indexCompLen <= 0 || indexUncLen <= 0 || indexUncLen > MAX_HEADER_BYTES) {
            throw new IOException("container index geometry is impossible");
        }
        return new HeaderInfo(indexOffset, indexCompLen, indexUncLen, blockCount, entryCount);
    }

    // =============================================================================================
    // =============================================================================================
    // Format identity probes (rejection only)
    // =============================================================================================

    /** Cheap identity probe of a ZIP archive: the {@code PK\3\4} local file header magic. */
    private static boolean isZipMagic(byte[] head) {
        return head.length >= 4 && head[0] == 'P' && head[1] == 'K' && head[2] == 3 && head[3] == 4;
    }

    /** Cheap identity probe of a superseded v1 container: the szst magic plus its format version byte. */
    private static boolean isV1Magic(byte[] head) {
        if (head.length < V1_MAGIC.length + 1) {
            return false;
        }
        for (int i = 0; i < V1_MAGIC.length; i++) {
            if (head[i] != V1_MAGIC[i]) {
                return false;
            }
        }
        return (head[V1_MAGIC.length] & 0xFF) == 1;
    }

    private static byte[] readPrefix(Path file, int len) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] out = new byte[len];
            int total = 0;
            while (total < len) {
                int read = in.read(out, total, len - total);
                if (read < 0) {
                    break;
                }
                total += read;
            }
            return total == len ? out : java.util.Arrays.copyOf(out, total);
        }
    }

    // Entry name validation (unchanged contract)
    // =============================================================================================

    /**
     * Entry names are forward-slash relative paths safe to materialize on any platform: no
     * backslashes, no {@code ..} or empty segments, no absolute or drive-qualified forms, no
     * control characters, no Windows-reserved or trailing-dot/space segments.
     * Validates an entry name exactly as {@link Writer#put} does; exposed for pre-flight checks.
     */
    public static void validateEntryName(String entry) {
        Objects.requireNonNull(entry, "entry");
        if (entry.isEmpty() || entry.length() > 512) {
            throw new IllegalArgumentException("entry name length out of range: " + abbreviate(entry));
        }
        if (entry.indexOf('\\') >= 0) {
            throw new IllegalArgumentException("entry name must use forward slashes: " + abbreviate(entry));
        }
        if (entry.startsWith("/") || DRIVE_PATH.matcher(entry).matches()) {
            throw new IllegalArgumentException("entry name must be relative: " + abbreviate(entry));
        }
        if (CONTROL_CHARS.matcher(entry).find()) {
            throw new IllegalArgumentException("entry name contains control characters: " + abbreviate(entry));
        }
        if (entry.endsWith("/")) {
            throw new IllegalArgumentException("entry name must be a file, not a directory: " + abbreviate(entry));
        }
        for (String segment : entry.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("entry name has an unsafe segment: " + abbreviate(entry));
            }
            for (int i = 0; i < segment.length(); i++) {
                if (Character.isWhitespace(segment.charAt(i))) {
                    throw new IllegalArgumentException("entry name contains whitespace: " + abbreviate(entry));
                }
            }
            if (segment.endsWith(".")) {
                throw new IllegalArgumentException("entry name segment ends with a dot: " + abbreviate(entry));
            }
            String upper = segment.toUpperCase(java.util.Locale.ROOT);
            int dot = upper.indexOf('.');
            String stem = dot < 0 ? upper : upper.substring(0, dot);
            if (WINDOWS_RESERVED.contains(stem)) {
                throw new IllegalArgumentException("entry name segment is a reserved device name: "
                        + abbreviate(entry));
            }
        }
    }

    // =============================================================================================
    // Small IO/crypto helpers
    // =============================================================================================

    private static volatile boolean zstdLoaded;

    /**
     * The one place a failed load of the bundled zstd library is turned into an answer. zstd-jni
     * unpacks its native library into the JVM's temporary folder and loads it from there; on a
     * host whose temporary folder is mounted {@code noexec} (or is not writable) that fails with
     * an {@link UnsatisfiedLinkError}, and every later zstd call fails with a bare
     * {@link NoClassDefFoundError}. Both readers and writers come through here first, so the
     * operator gets one message that says what to change instead of a stack trace from deep in a
     * save.
     * 捆绑的 zstd 库加载失败时，唯一把它变成明确答复的地方。zstd-jni 把本地库解包到 JVM 临时目录再加载；
     * 临时目录以 {@code noexec} 挂载（或不可写）的主机上会抛 {@link UnsatisfiedLinkError}，之后每次 zstd
     * 调用都只剩一个光秃秃的 {@link NoClassDefFoundError}。读和写都先经过这里，服主看到的是一条说明该改什么的
     * 消息，而不是存档深处的堆栈。
     */
    static void requireZstd() throws IOException {
        if (zstdLoaded) {
            return;
        }
        try {
            com.github.luben.zstd.util.Native.load();
            zstdLoaded = true;
        } catch (LinkageError failure) {
            throw new IOException("The zstd native library bundled with SparkDLC could not be loaded,"
                    + " so map templates cannot be read or written. It is unpacked into the Java"
                    + " temporary folder, which must be writable and allow execution: start the"
                    + " server with -DZstdTempFolder=<folder> (or -Djava.io.tmpdir=<folder>) naming"
                    + " a folder that is not mounted noexec. Cause: " + failure, failure);
        }
    }

    /**
     * Fsyncs a directory so that a rename or a new file inside it survives a power loss. Best
     * effort: Windows cannot open a directory for this and some filesystems refuse, and a rename
     * that already happened must not be reported as failed because of it.
     * 对目录执行 fsync，使其中的重命名或新文件在断电后仍然存在。尽力而为：Windows 无法为此打开目录，
     * 个别文件系统也会拒绝，而已经完成的重命名不能因此被报告为失败。
     */
    public static void forceDirectory(Path directory) {
        if (directory == null) {
            return;
        }
        try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
            channel.force(true);
        } catch (IOException | RuntimeException unsupported) {
            // best effort / 尽力而为
        }
    }

    private static byte[] readFileBytes(Path file) throws IOException {
        long size = Files.size(file);
        if (size > Integer.MAX_VALUE) {
            throw new IOException("container is too large to hold in memory: " + size + " bytes");
        }
        return Files.readAllBytes(file);
    }

    private static byte[] sha256OfFileBytes(Path file) throws IOException {
        MessageDigest digest = sha256();
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[256 * 1024];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
        }
        return digest.digest();
    }

    private String randomToken(int hexChars) {
        byte[] bytes = new byte[(hexChars + 1) / 2];
        random.nextBytes(bytes);
        return hex(bytes).substring(0, hexChars);
    }

    private static String sha256Hex(String text) {
        return hex(sha256().digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String hex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            out[i * 2] = HEX[(bytes[i] >> 4) & 0xF];
            out[i * 2 + 1] = HEX[bytes[i] & 0xF];
        }
        return new String(out);
    }

    private static String abbreviate(String text) {
        if (text == null) {
            return "<null>";
        }
        return text.length() <= 80 ? text : text.substring(0, 77) + "...";
    }

    private static void closeQuietly(FileChannel channel) {
        if (channel != null) {
            try {
                channel.close();
            } catch (IOException ignored) {
                // best effort cleanup
            }
        }
    }

    private static void releaseQuietly(FileLock lock) {
        try {
            lock.release();
        } catch (IOException ignored) {
            // best effort cleanup
        }
    }
}
