package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.world.storage.ChunkCompressionFormat;
import org.jetbrains.annotations.Nullable;

/**
 * What the files of a source world were when its template was captured, stored inside the
 * template as the entry {@value #ENTRY}: one row per region file, oversized-chunk file and
 * {@code data/**} file, with its size, its SHA-256 and — for region files and NBT data files —
 * a digest of the decoded content.
 *
 * <p>Source retirement deletes the original world once a template covers it. "Covers" only says
 * the template has some copy of every chunk; it does not say the source was left alone after the
 * capture. The rows here are that second half: a file the retirement is about to delete either
 * still is what the template was made from, or it is counted as changed and the administrator
 * has to acknowledge that number. A template without this entry (an older capture, or one that
 * arrived as a template file) cannot answer the question, and every file counts as unverifiable.
 *
 * <p>Two digests, because a loaded world rewrites files without changing them: every save writes
 * the entity region files again with new header timestamps, and the saved-data files of a
 * ticking world carry clocks. A file whose bytes differ is therefore decoded and compared by
 * content, with the known clocks left out ({@link #CHUNK_CLOCKS}, {@link #dataClocks}); only a
 * difference that survives that is a change.
 *
 * <p>The content of a chunk is what somebody could have built: its blocks, block entities, biomes
 * and pending ticks. Two things a server writes on its own are not part of it. Light
 * ({@link #CHUNK_LIGHT_FLAG}, {@link #SECTION_LIGHT}) is computed from the blocks on another
 * thread, so a chunk saved right after its blocks changed is written again, with the finished
 * light, when it unloads; the first capture of a legacy map does exactly that, because Wathe's
 * reset paste runs just before it. And a chunk whose generation never finished
 * ({@link #unfinished}) holds generator output only; chunk tickets start such chunks around the
 * ones they load, and they reach the disk when they unload, after the capture has read the files.
 *
 * <p>源世界的文件在其模板被捕获时的样子，作为条目 {@value #ENTRY} 存在模板内：每个区域文件、超大区块文件和
 * {@code data/**} 文件一行，记录大小、SHA-256，以及（区域文件和 NBT 数据文件）解码后内容的摘要。
 *
 * <p>模板覆盖了源世界之后，源世界退役会删除原始世界。"覆盖"只说明模板里有每个区块的某一份副本，并不说明捕获之后
 * 源世界没被动过。这里的行补上后一半：退役要删的文件，要么仍是模板取材时的样子，要么计为"已改动"，管理员必须确认
 * 这个数字。没有该条目的模板（旧版捕获，或以模板文件形式导入的）回答不了这个问题，所有文件都计为"无法核对"。
 *
 * <p>之所以有两种摘要，是因为已加载的世界会在不改内容的情况下重写文件：每次保存都会重写实体区域文件并更新文件头
 * 时间戳，运行中的世界的存档数据文件里还带着时钟。因此字节不同的文件会被解码并按内容比较，并略去已知的时钟
 * （{@link #CHUNK_CLOCKS}、{@link #dataClocks}）；只有这样比较后仍不同才算改动。
 *
 * <p>区块的内容指的是有人可能建造过的东西：方块、方块实体、生物群系和待执行的计划刻。服务器自己写入的两样东西不算在内。
 * 光照（{@link #CHUNK_LIGHT_FLAG}、{@link #SECTION_LIGHT}）是在另一条线程上由方块算出来的，所以方块刚改完就保存的区块，
 * 会在卸载时带着算完的光照再写一次；旧地图的首次捕获正是如此，因为 Wathe 的重置粘贴就在它之前执行。生成从未完成的区块
 * （{@link #unfinished}）里只有生成器的产物；区块票会在它加载的区块周围启动这样的区块，而它们要到卸载时——也就是捕获
 * 读完文件之后——才写入磁盘。
 */
public final class SlimeSourceManifest {
    /** The template entry holding the manifest. Readers that do not know it ignore it. */
    public static final String ENTRY = "source-manifest.nbt";
    private static final String FORMAT = "sparkdlc-source-manifest";
    private static final int VERSION = 1;

    /**
     * Root keys of a chunk record that only count time: when the chunk was last written and how
     * long players stood in it. Neither is terrain.
     * 区块记录根部只用来计时的键：上次写入时间和玩家停留时长，都不是地形。
     */
    static final Set<String> CHUNK_CLOCKS = Set.of("LastUpdate", "InhabitedTime");

    /**
     * What a chunk record says about light: the root flag "light is computed" and the two light
     * arrays of each section. Light follows from the blocks, which are compared; see the class
     * comment for why a save can change it without anybody touching the chunk.
     * 区块记录中关于光照的内容：根部的“光照已计算”标记，以及每个区段的两个光照数组。光照由方块决定，而方块是要比较的；
     * 为什么没人动过区块、保存却会改变光照，见类注释。
     */
    static final String CHUNK_LIGHT_FLAG = "isLightOn";
    static final Set<String> SECTION_LIGHT = Set.of("SkyLight", "BlockLight");
    private static final String CHUNK_SECTIONS = "sections";

    /** The content digest of a region file with no finished chunk in it. / 不含任何已完成区块的区域文件的内容摘要。 */
    private static final String EMPTY_REGION = new RegionContent().finish();

    public enum State { VERIFIED, CHANGED, UNVERIFIABLE }

    /** One source file as it was at capture; {@code content} is null when the file is not decodable NBT. */
    public record FileIdentity(String path, long size, String sha256, @Nullable String content) {
    }

    /**
     * The verdict over the files a retirement would delete. {@code files} is the number the
     * administrator has to acknowledge: the changed files, or — when nothing can be compared —
     * all of them. {@code examples} names a few of them for the log and the screen.
     * 对退役将要删除的文件的结论。{@code files} 是管理员必须确认的数字：已改动的文件数；无从比较时则是全部文件数。
     * {@code examples} 列出其中几个，供日志和界面显示。
     */
    public record Check(State state, int files, List<String> examples) {
        public static final Check NOTHING_TO_DELETE = new Check(State.VERIFIED, 0, List.of());
    }

    private final Map<String, FileIdentity> files;

    private SlimeSourceManifest(Map<String, FileIdentity> files) {
        this.files = files;
    }

    public @Nullable FileIdentity file(String relativePath) {
        return files.get(relativePath);
    }

    public int size() {
        return files.size();
    }

    // ---------------------------------------------------------------------------------------------
    // Writing (capture)
    // ---------------------------------------------------------------------------------------------

    /** Collects the rows of one capture. Not thread-safe. */
    public static final class Builder {
        private final Map<String, FileIdentity> files = new TreeMap<>();

        public void file(String relativePath, long size, String sha256, @Nullable String content) {
            files.put(relativePath, new FileIdentity(relativePath, size, sha256, content));
        }

        /** Sets the content digest of a file added earlier (a region file is hashed first and decoded later). */
        public void content(String relativePath, String content) {
            FileIdentity row = files.get(relativePath);
            if (row != null) {
                files.put(relativePath, new FileIdentity(row.path, row.size, row.sha256, content));
            }
        }

        public void addAll(Builder other) {
            files.putAll(other.files);
        }

        public SlimeSourceManifest build() {
            return new SlimeSourceManifest(new TreeMap<>(files));
        }

        public byte[] encode(String mapId) throws IOException {
            NbtCompound root = new NbtCompound();
            root.putString("Format", FORMAT);
            root.putInt("Version", VERSION);
            root.putString("MapId", mapId);
            NbtList rows = new NbtList();
            for (FileIdentity file : files.values()) {
                NbtCompound row = new NbtCompound();
                row.putString("Path", file.path);
                row.putLong("Size", file.size);
                row.putString("Sha256", file.sha256);
                if (file.content != null) {
                    row.putString("Content", file.content);
                }
                rows.add(row);
            }
            root.put("Files", rows);
            return SlimeNbt.encode(root);
        }
    }

    /** The row of one {@code data/**} file from the bytes the capture read. */
    public static void addDataFile(Builder builder, String relativePath, byte[] bytes) {
        builder.file(relativePath, bytes.length, hex(sha256().digest(bytes)), dataContent(relativePath, bytes));
    }

    // ---------------------------------------------------------------------------------------------
    // Reading (retirement)
    // ---------------------------------------------------------------------------------------------

    /**
     * The manifest of one template, or null when it has none or one this build does not
     * understand — both mean "unverifiable", never "unchanged".
     * 某个模板的清单；没有清单或清单是本版本不认识的格式时返回 null——两者都表示"无法核对"，绝不表示"未改动"。
     */
    public static @Nullable SlimeSourceManifest read(SlimeTemplateStore.Archive archive) throws IOException {
        if (!archive.has(ENTRY)) {
            return null;
        }
        NbtCompound root = SlimeNbt.decode(archive.read(ENTRY));
        if (!FORMAT.equals(root.getString("Format")) || root.getInt("Version") != VERSION) {
            return null;
        }
        Map<String, FileIdentity> files = new TreeMap<>();
        for (NbtElement element : root.getList("Files", NbtElement.COMPOUND_TYPE)) {
            NbtCompound row = (NbtCompound) element;
            String path = row.getString("Path");
            String sha = row.getString("Sha256");
            if (path.isEmpty() || sha.isEmpty()) {
                return null;
            }
            files.put(path, new FileIdentity(path, row.getLong("Size"), sha,
                    row.contains("Content", NbtElement.STRING_TYPE) ? row.getString("Content") : null));
        }
        return new SlimeSourceManifest(files);
    }

    /**
     * Compares the files a retirement would delete with what the template was captured from.
     * Reads only; a file that cannot be read or decoded counts as changed.
     * 把退役将要删除的文件与模板取材时的状态比较。只读；读不出或解不开的文件计为已改动。
     */
    public static Check check(@Nullable SlimeSourceManifest manifest, Path worldDir, List<Path> deletable) {
        if (deletable.isEmpty()) {
            return Check.NOTHING_TO_DELETE;
        }
        if (manifest == null) {
            return new Check(State.UNVERIFIABLE, deletable.size(), List.of());
        }
        Map<Path, Boolean> regionVerdicts = new HashMap<>();
        List<String> changed = new ArrayList<>();
        for (Path file : deletable) {
            String relative = relativize(worldDir, file);
            if (!manifest.matches(worldDir, relative, file, regionVerdicts)) {
                changed.add(relative);
            }
        }
        if (changed.isEmpty()) {
            return new Check(State.VERIFIED, 0, List.of());
        }
        Collections.sort(changed);
        return new Check(State.CHANGED, changed.size(), List.copyOf(changed.subList(0, Math.min(5, changed.size()))));
    }

    private boolean matches(Path worldDir, String relative, Path file, Map<Path, Boolean> regionVerdicts) {
        FileIdentity row = files.get(relative);
        try {
            if (row != null && Files.size(file) == row.size && hex(sha256Of(file)).equals(row.sha256)) {
                return true;
            }
            String name = file.getFileName().toString();
            if (name.endsWith(".mca")) {
                return regionMatches(expectedRegion(row), file, regionVerdicts);
            }
            if (name.endsWith(".mcc")) {
                // An oversized chunk lives outside its region file but is decoded through it, so
                // the region file's content digest already covers these bytes.
                // 超大区块存在区域文件之外，但经由区域文件解码，所以区域文件的内容摘要已覆盖这些字节。
                Path region = regionOfExternal(file);
                if (region == null || !Files.isRegularFile(region, LinkOption.NOFOLLOW_LINKS)) {
                    return false;
                }
                return regionMatches(expectedRegion(files.get(relativize(worldDir, region))), region, regionVerdicts);
            }
            if (row == null || row.content == null) {
                return false; // a data file that appeared after the capture, or one nobody can decode / 捕获之后才出现的数据文件，或无法解码的文件
            }
            return row.content.equals(dataContent(relative, Files.readAllBytes(file)));
        } catch (IOException | RuntimeException unreadable) {
            return false;
        }
    }

    /**
     * The content digest a region file has to have. A region file the capture never saw appeared
     * afterwards: it is no change only while it holds no finished chunk at all, which is what the
     * unfinished chunks around a loaded area leave behind.
     * 区域文件应有的内容摘要。捕获时不存在的区域文件是之后才出现的：只有当它完全不含已完成的区块时才不算改动——
     * 已加载区域周围那些未完成的区块留下的正是这样的文件。
     */
    private static @Nullable String expectedRegion(@Nullable FileIdentity row) {
        return row == null ? EMPTY_REGION : row.content;
    }

    private static boolean regionMatches(@Nullable String expected, Path region, Map<Path, Boolean> verdicts) {
        Boolean known = verdicts.get(region);
        if (known == null) {
            boolean same;
            try {
                same = expected != null && expected.equals(regionContent(region));
            } catch (IOException | RuntimeException unreadable) {
                same = false;
            }
            verdicts.put(region, same);
            return same;
        }
        return known;
    }

    private static @Nullable Path regionOfExternal(Path external) {
        String name = external.getFileName().toString(); // c.<chunkX>.<chunkZ>.mcc
        String[] parts = name.split("\\.");
        if (parts.length != 4) {
            return null;
        }
        try {
            int chunkX = Integer.parseInt(parts[1]);
            int chunkZ = Integer.parseInt(parts[2]);
            return external.resolveSibling("r." + (chunkX >> 5) + "." + (chunkZ >> 5) + ".mca");
        } catch (NumberFormatException notChunk) {
            return null;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Content digests
    // ---------------------------------------------------------------------------------------------

    /**
     * The content digest of one region file, fed chunk by chunk in any order: the capture decodes
     * every record anyway, and the retirement reads them through {@link #regionContent(Path)}.
     * Sector layout, header timestamps, light and chunks whose generation never finished are not
     * part of it.
     * 单个区域文件的内容摘要，可按任意顺序逐区块喂入：捕获本来就要解码每条记录，退役则通过
     * {@link #regionContent(Path)} 读取。扇区布局、文件头时间戳、光照以及生成从未完成的区块都不计入。
     */
    public static final class RegionContent {
        private final byte[][] slots = new byte[1024][];

        /** {@code slot} is the region-local index {@code x + z * 32}. */
        public void chunk(int slot, NbtCompound record) {
            slots[slot] = unfinished(record) ? null : chunkDigest(record);
        }

        public String finish() {
            MessageDigest digest = sha256();
            for (int slot = 0; slot < slots.length; slot++) {
                if (slots[slot] != null) {
                    digest.update((byte) (slot >>> 8));
                    digest.update((byte) slot);
                    digest.update(slots[slot]);
                }
            }
            return hex(digest.digest());
        }
    }

    /**
     * Decodes every chunk record of one Anvil region file and digests it. Opens the file for
     * reading only: the native reader opens region files read-write and pads them on close, and
     * an inspection must leave the source exactly as it found it.
     * 解码一个 Anvil 区域文件的每条区块记录并求摘要。只以只读方式打开：原生读取器会以读写方式打开区域文件并在
     * 关闭时补齐，而检查必须让源文件保持原样。
     */
    public static String regionContent(Path regionFile) throws IOException {
        RegionContent content = new RegionContent();
        int[] region = SlimeMapSnapshot.parseRegionFileName(regionFile.getFileName().toString());
        try (FileChannel channel = FileChannel.open(regionFile, StandardOpenOption.READ)) {
            long size = channel.size();
            if (size == 0) {
                return content.finish();
            }
            if (size < 4096) {
                throw new IOException("region file " + regionFile.getFileName() + " is truncated");
            }
            ByteBuffer header = ByteBuffer.allocate(4096);
            readFully(channel, header, 0);
            for (int slot = 0; slot < 1024; slot++) {
                int location = header.getInt(slot * 4);
                if (location == 0) {
                    continue;
                }
                content.chunk(slot, readRecord(channel, location, slot, region, regionFile));
            }
        }
        return content.finish();
    }

    /**
     * Whether the record in {@code slot} of a region file is a chunk whose generation never
     * finished ({@link #unfinished}); false for an empty slot. Opens the file for reading only.
     * 区域文件 {@code slot} 槽位里的记录是否为生成从未完成的区块（{@link #unfinished}）；空槽位返回 false。只以只读方式打开文件。
     */
    public static boolean unfinishedRecord(Path regionFile, int slot) throws IOException {
        int[] region = SlimeMapSnapshot.parseRegionFileName(regionFile.getFileName().toString());
        try (FileChannel channel = FileChannel.open(regionFile, StandardOpenOption.READ)) {
            if (channel.size() < 4096) {
                return false;
            }
            ByteBuffer location = ByteBuffer.allocate(4);
            readFully(channel, location, slot * 4L);
            return location.getInt(0) != 0 && unfinished(readRecord(channel, location.getInt(0), slot, region, regionFile));
        }
    }

    /** Decodes the chunk record a region header's location word points at. / 解码区域文件头的位置字所指向的区块记录。 */
    private static NbtCompound readRecord(FileChannel channel, int location, int slot, int @Nullable [] region,
                                          Path regionFile) throws IOException {
        long offset = (location >>> 8) * 4096L;
        int sectors = location & 0xFF;
        ByteBuffer prefix = ByteBuffer.allocate(5);
        readFully(channel, prefix, offset);
        int length = prefix.getInt(0);
        int format = prefix.get(4) & 0xFF;
        InputStream raw;
        if ((format & 0x80) != 0) {
            if (region == null) {
                throw new IOException("region file name does not give chunk coordinates");
            }
            format &= 0x7F;
            int chunkX = region[0] * 32 + (slot & 31);
            int chunkZ = region[1] * 32 + (slot >> 5);
            raw = new BufferedInputStream(Files.newInputStream(
                    regionFile.resolveSibling("c." + chunkX + "." + chunkZ + ".mcc")));
        } else {
            // The length is checked against the sectors the header reserves before it
            // sizes a buffer. / 长度先与文件头保留的扇区数核对，再用来分配缓冲区。
            if (length <= 0 || length - 1 > sectors * 4096L - 5) {
                throw new IOException("chunk record in slot " + slot + " declares an impossible length");
            }
            ByteBuffer payload = ByteBuffer.allocate(length - 1);
            readFully(channel, payload, offset + 5);
            raw = new ByteArrayInputStream(payload.array());
        }
        ChunkCompressionFormat compression = ChunkCompressionFormat.get(format);
        if (compression == null) {
            raw.close();
            throw new IOException("chunk record in slot " + slot + " uses unknown compression " + format);
        }
        try (DataInputStream input = new DataInputStream(compression.wrap(raw))) {
            return NbtIo.readCompound(input, NbtSizeTracker.ofUnlimitedBytes());
        }
    }

    private static void readFully(FileChannel channel, ByteBuffer buffer, long position) throws IOException {
        long at = position;
        while (buffer.hasRemaining()) {
            int read = channel.read(buffer, at);
            if (read < 0) {
                throw new IOException("region file ended inside a chunk record");
            }
            at += read;
        }
        buffer.flip();
    }

    /**
     * Clocks inside saved-data files, as key paths from the root: values that advance in every
     * loaded world whether or not anything happened in it. Vanilla's raid manager counts ticks,
     * and Wathe's train component counts them while the scenery scrolls.
     * 存档数据文件里的时钟，以从根开始的键路径表示：只要世界处于加载状态就会前进的值，与世界里是否发生了什么无关。
     * 原版袭击管理器按刻计数，Wathe 的列车组件在景物滚动时也按刻计数。
     */
    static List<String[]> dataClocks(String relativePath) {
        if (relativePath.equals("data/cardinal_world_components.dat")) {
            return List.<String[]>of(new String[]{"data", "cardinal_components", "wathe:train", "Time"});
        }
        if (relativePath.startsWith("data/raids") && relativePath.endsWith(".dat")
                && relativePath.indexOf('/', "data/".length()) < 0) {
            return List.<String[]>of(new String[]{"data", "Tick"});
        }
        return List.of();
    }

    /** The content digest of one saved-data file, or null when it is not gzip NBT. */
    static @Nullable String dataContent(String relativePath, byte[] bytes) {
        if (!relativePath.endsWith(".dat")) {
            return null;
        }
        NbtCompound root;
        try (InputStream input = new ByteArrayInputStream(bytes)) {
            root = NbtIo.readCompressed(input, NbtSizeTracker.ofUnlimitedBytes());
        } catch (IOException | RuntimeException notNbt) {
            return null;
        }
        if (root == null) {
            return null;
        }
        for (String[] clock : dataClocks(relativePath)) {
            NbtCompound holder = root;
            for (int depth = 0; depth < clock.length - 1 && holder != null; depth++) {
                holder = holder.contains(clock[depth], NbtElement.COMPOUND_TYPE) ? holder.getCompound(clock[depth]) : null;
            }
            if (holder != null) {
                holder.remove(clock[clock.length - 1]);
            }
        }
        return hex(contentDigest(root, Set.of()));
    }

    /**
     * SHA-256 of one compound in a canonical form: keys sorted, so two compounds with the same
     * content digest the same however their maps happen to iterate.
     * 复合标签在规范形式下的 SHA-256：键已排序，所以内容相同的两个复合标签无论其映射如何迭代，摘要都相同。
     */
    static byte[] contentDigest(NbtCompound tag, Set<String> ignoredRootKeys) {
        MessageDigest digest = sha256();
        try (DataOutputStream output = new DataOutputStream(new BufferedOutputStream(
                new DigestOutputStream(OutputStream.nullOutputStream(), digest), 1 << 16))) {
            List<String> keys = new ArrayList<>(tag.getKeys());
            keys.removeAll(ignoredRootKeys);
            Collections.sort(keys);
            output.writeInt(keys.size());
            for (String key : keys) {
                output.writeUTF(key);
                writeCanonical(tag.get(key), output);
            }
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
        return digest.digest();
    }

    /**
     * Whether a chunk record is a chunk whose generation never finished: it says so itself, with a
     * status other than "full". Nobody can have built in it, and a server writes such records on
     * its own around every area it loads. A record without a status (the entity and POI channels,
     * chunk layouts from before the status moved to the root) is never taken for one.
     * 区块记录是否为生成从未完成的区块：它自己会这么写——状态不是“full”。没有人能在里面建造，服务器还会在它加载的每片
     * 区域周围自行写出这样的记录。不带状态的记录（实体与兴趣点通道、状态移到根部之前的区块格式）绝不会被当成这种区块。
     */
    static boolean unfinished(NbtCompound record) {
        if (!record.contains("Status", NbtElement.STRING_TYPE)) {
            return false;
        }
        String status = record.getString("Status");
        return !status.isEmpty() && !status.equals("minecraft:full") && !status.equals("full");
    }

    /**
     * {@link #contentDigest} of one chunk record without its clocks and without its light: the
     * root flag, the light arrays of each section, and the sections that hold nothing but light
     * (the padding sections below and above the world exist only while they are lit).
     * 单条区块记录的 {@link #contentDigest}，不含时钟也不含光照：根部标记、每个区段的光照数组，以及除光照外一无所有的区段
     * （世界上下两端的填充区段只在有光照数据时才存在）。
     */
    static byte[] chunkDigest(NbtCompound record) {
        MessageDigest digest = sha256();
        try (DataOutputStream output = new DataOutputStream(new BufferedOutputStream(
                new DigestOutputStream(OutputStream.nullOutputStream(), digest), 1 << 16))) {
            List<String> keys = new ArrayList<>(record.getKeys());
            keys.removeAll(CHUNK_CLOCKS);
            keys.remove(CHUNK_LIGHT_FLAG);
            Collections.sort(keys);
            output.writeInt(keys.size());
            for (String key : keys) {
                output.writeUTF(key);
                NbtElement value = record.get(key);
                if (key.equals(CHUNK_SECTIONS) && value instanceof NbtList sections) {
                    writeSectionsWithoutLight(sections, output);
                } else {
                    writeCanonical(value, output);
                }
            }
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
        return digest.digest();
    }

    private static void writeSectionsWithoutLight(NbtList sections, DataOutput output) throws IOException {
        List<NbtElement> kept = new ArrayList<>(sections.size());
        for (NbtElement element : sections) {
            if (element instanceof NbtCompound section) {
                boolean content = false;
                for (String key : section.getKeys()) {
                    content |= !key.equals("Y") && !SECTION_LIGHT.contains(key);
                }
                if (!content) {
                    continue;
                }
            }
            kept.add(element);
        }
        output.writeByte(sections.getType());
        output.writeInt(kept.size());
        for (NbtElement element : kept) {
            if (!(element instanceof NbtCompound section)) {
                writeCanonical(element, output);
                continue;
            }
            List<String> keys = new ArrayList<>(section.getKeys());
            keys.removeAll(SECTION_LIGHT);
            Collections.sort(keys);
            output.writeByte(section.getType());
            output.writeInt(keys.size());
            for (String key : keys) {
                output.writeUTF(key);
                writeCanonical(section.get(key), output);
            }
        }
    }

    private static void writeCanonical(NbtElement element, DataOutput output) throws IOException {
        output.writeByte(element.getType());
        if (element instanceof NbtCompound compound) {
            List<String> keys = new ArrayList<>(compound.getKeys());
            Collections.sort(keys);
            output.writeInt(keys.size());
            for (String key : keys) {
                output.writeUTF(key);
                writeCanonical(compound.get(key), output);
            }
        } else if (element instanceof NbtList list) {
            output.writeInt(list.size());
            for (NbtElement child : list) {
                writeCanonical(child, output);
            }
        } else {
            element.write(output);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Small helpers
    // ---------------------------------------------------------------------------------------------

    static String relativize(Path worldDir, Path file) {
        return worldDir.relativize(file).toString().replace('\\', '/');
    }

    static byte[] sha256Of(Path file) throws IOException {
        MessageDigest digest = sha256();
        try (InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
        }
        return digest.digest();
    }

    static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }
}
