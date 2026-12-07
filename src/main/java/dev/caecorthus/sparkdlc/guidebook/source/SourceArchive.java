package dev.caecorthus.sparkdlc.guidebook.source;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import org.jetbrains.annotations.Nullable;

/**
 * Random access to the bundled source zip held in memory (still compressed): the central directory is read once, one
 * file is inflated per request. {@code java.util.zip} only offers this for a file on disk, and a resource is a stream;
 * walking a {@code ZipInputStream} would inflate every file before the wanted one. Reads the plain zips the build
 * writes (stored or deflated entries, no zip64, no encryption).
 * 对内存中（保持压缩的）随包源码 zip 的随机访问：中央目录只读一次，每次请求只解压一个文件。{@code java.util.zip} 只对磁盘文件
 * 提供这种访问，而资源是流；用 {@code ZipInputStream} 顺序读会先解压目标之前的所有文件。只读构建写出的普通 zip
 * （存储或 deflate 条目，无 zip64，无加密）。
 */
public final class SourceArchive {
    public static final String INDEX = "index.json";
    private static final String FILES = "files/";
    /** No source file is anywhere near this; a larger size means a damaged directory. 源文件远小于此；更大说明目录损坏。 */
    private static final int MAX_FILE_BYTES = 16 << 20;
    private static final int END_SIGNATURE = 0x06054b50;
    private static final int CENTRAL_SIGNATURE = 0x02014b50;
    private static final int LOCAL_SIGNATURE = 0x04034b50;

    private final byte[] zip;
    private final Map<String, int[]> directory;

    private SourceArchive(byte[] zip, Map<String, int[]> directory) {
        this.zip = zip;
        this.directory = directory;
    }

    /** Throws {@link IllegalArgumentException} when the bytes are not such a zip. 不是这样的 zip 时抛出异常。 */
    public static SourceArchive open(byte[] zip) {
        try {
            int end = zip.length - 22;
            while (end >= 0 && intAt(zip, end) != END_SIGNATURE) {
                end--;
            }
            if (end < 0) {
                throw new IllegalArgumentException("no end-of-central-directory record");
            }
            int count = shortAt(zip, end + 10);
            int offset = intAt(zip, end + 16);
            Map<String, int[]> directory = new HashMap<>();
            for (int i = 0; i < count; i++) {
                if (intAt(zip, offset) != CENTRAL_SIGNATURE) {
                    throw new IllegalArgumentException("broken central directory");
                }
                int method = shortAt(zip, offset + 10);
                int compressed = intAt(zip, offset + 20);
                int size = intAt(zip, offset + 24);
                int nameLength = shortAt(zip, offset + 28);
                int local = intAt(zip, offset + 42);
                String name = new String(zip, offset + 46, nameLength, StandardCharsets.UTF_8);
                if (compressed < 0 || size < 0 || local < 0 || (method != 0 && method != 8)) {
                    throw new IllegalArgumentException("unsupported entry " + name);
                }
                directory.put(name, new int[] {method, compressed, size, local});
                offset += 46 + nameLength + shortAt(zip, offset + 30) + shortAt(zip, offset + 32);
            }
            return new SourceArchive(zip, directory);
        } catch (IndexOutOfBoundsException exception) {
            throw new IllegalArgumentException("truncated zip", exception);
        }
    }

    /** Name inside the zip of a file the index names. 索引所指文件在 zip 中的名称。 */
    public static String entryName(SourceFile file) {
        return FILES + file.origin() + "/" + file.path();
    }

    public boolean contains(String name) {
        return directory.containsKey(name);
    }

    /** The entry as UTF-8 text; null when it is absent or cannot be read. 条目的 UTF-8 文本；不存在或读不出时为 null。 */
    public @Nullable String text(String name) {
        int[] entry = directory.get(name);
        if (entry == null) {
            return null;
        }
        try {
            int local = entry[3];
            if (intAt(zip, local) != LOCAL_SIGNATURE) {
                return null;
            }
            int data = local + 30 + shortAt(zip, local + 26) + shortAt(zip, local + 28);
            if (data < 0 || entry[1] > zip.length - data) {
                return null;
            }
            if (entry[0] == 0) {
                return new String(zip, data, entry[1], StandardCharsets.UTF_8);
            }
            if (entry[2] > MAX_FILE_BYTES) {
                return null;
            }
            byte[] out = new byte[entry[2]];
            Inflater inflater = new Inflater(true);
            try {
                inflater.setInput(zip, data, entry[1]);
                int filled = 0;
                while (filled < out.length) {
                    int read = inflater.inflate(out, filled, out.length - filled);
                    if (read == 0) {
                        // Finished early or starved: the entry is not what the directory says.
                        // 提前结束或数据不足：条目与目录记载不符。
                        return null;
                    }
                    filled += read;
                }
            } finally {
                inflater.end();
            }
            return new String(out, StandardCharsets.UTF_8);
        } catch (DataFormatException | IndexOutOfBoundsException exception) {
            return null;
        }
    }

    private static int shortAt(byte[] bytes, int at) {
        return (bytes[at] & 0xFF) | ((bytes[at + 1] & 0xFF) << 8);
    }

    private static int intAt(byte[] bytes, int at) {
        return shortAt(bytes, at) | (shortAt(bytes, at + 2) << 16);
    }
}
