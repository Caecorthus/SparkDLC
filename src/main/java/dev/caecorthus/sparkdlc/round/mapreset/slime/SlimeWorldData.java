package dev.caecorthus.sparkdlc.round.mapreset.slime;

import com.mojang.datafixers.DataFixer;
import dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.PersistentState;
import org.jetbrains.annotations.Nullable;

/** Per-instance saved-data storage. Template assets stay immutable; all native data writes remain in memory.
 * 每个副本独立的世界 data；底层管理器持有会话绑定，回收后的异步请求不会穿透到新对局或磁盘。
 */
public final class SlimeWorldData {
    private static final Map<Path, Storage> LIVE = new ConcurrentHashMap<>();
    // Tombstones contain paths only, never archives/worlds. They reject late file writes after an instance is released.
    // Every instance has a directory of its own that is never used again, so the set only ever grew: one path per
    // round and editing session for as long as the server ran. Late writes arrive within moments of the release,
    // so only the newest RELEASED_LIMIT tombstones are kept.
    // 墓碑只含路径，不含归档或世界，用来拒绝副本释放后迟到的文件写入。每个副本的目录独一无二且不再复用，所以这个集合
    // 原先只增不减：服务器运行多久，就每局、每次编辑会话多一条路径。迟到的写入在释放后片刻内就会到达，
    // 因此只保留最新的 RELEASED_LIMIT 条。
    public static final int RELEASED_LIMIT = 1024;
    private static final Set<Path> RELEASED = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(
            new java.util.LinkedHashMap<Path, Boolean>() {
                @Override protected boolean removeEldestEntry(Map.Entry<Path, Boolean> eldest) {
                    return size() > RELEASED_LIMIT;
                }
            }));

    /** How many release tombstones are held; never more than {@link #RELEASED_LIMIT}. / 当前持有的释放墓碑数，不超过上限。 */
    public static int releasedTombstones() { return RELEASED.size(); }
    private static final Storage CLOSED = new Storage();

    private SlimeWorldData() { }

    public static Storage attach(Path worldDirectory, SlimeTemplateStore.Archive archive, NbtCompound assetPaths) throws IOException {
        Path root = normal(worldDirectory.resolve("data"));
        Map<String, String> base = new java.util.HashMap<>();
        for (String entry : assetPaths.getKeys()) {
            String relative = assetPaths.getString(entry);
            if (!relative.startsWith("data/") || relative.indexOf('\\') >= 0 || relative.indexOf(':') >= 0) {
                throw new IOException("Invalid world-data asset path: " + relative);
            }
            String name = relative.substring(5);
            checkName(name);
            if (base.put(name, entry) != null || !archive.has(entry)) throw new IOException("Duplicate or missing world-data asset");
        }
        Storage storage = new Storage(root, archive, Map.copyOf(base));
        if (LIVE.putIfAbsent(root, storage) != null) throw new IOException("World data already belongs to an active Slime instance");
        RELEASED.remove(root);
        return storage;
    }

    public static @Nullable Storage forDirectory(File directory) {
        Path path = normal(directory.toPath());
        Storage storage = LIVE.get(path);
        return storage != null ? storage : RELEASED.contains(path) ? CLOSED : null;
    }

    public static Access closedAccess(String name) { return new Access(CLOSED, name); }

    public static @Nullable Access forFile(Path file) {
        Access shared = SlimeSharedWorldData.redirect(file);
        if (shared != null) return shared;
        Path normalized = normal(file);
        for (Path parent = normalized.getParent(); parent != null; parent = parent.getParent()) {
            Storage storage = LIVE.get(parent);
            if (storage != null) return new Access(storage, parent.relativize(normalized).toString().replace(File.separatorChar, '/'));
            if (RELEASED.contains(parent)) return new Access(CLOSED, parent.relativize(normalized).toString().replace(File.separatorChar, '/'));
        }
        return null;
    }

    private static Path normal(Path path) { return path.toAbsolutePath().normalize(); }

    private static void checkName(String name) throws IOException {
        if (name.isEmpty() || name.startsWith("/") || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0 || name.indexOf('\0') >= 0) {
            throw new IOException("Invalid relative world-data name");
        }
        for (String segment : name.split("/", -1)) if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
            throw new IOException("World-data asset escaped its instance");
        }
    }

    public record Access(Storage storage, String name) { }

    public static final class Storage implements AutoCloseable {
        private final @Nullable Path root;
        private @Nullable SlimeTemplateStore.Archive archive;
        private Map<String, String> base;
        private final Map<String, byte[]> changes = new ConcurrentHashMap<>();
        private final AtomicReference<Throwable> failure = new AtomicReference<>();
        private volatile boolean closed;

        private Storage() { root = null; archive = null; base = Map.of(); closed = true; }
        private Storage(Path root, SlimeTemplateStore.Archive archive, Map<String, String> base) {
            this.root = root; this.archive = archive; this.base = base;
        }

        private void ensureOpen() throws IOException {
            if (closed) throw new IOException("Slime world data belongs to a released instance");
        }

        public synchronized boolean has(String name) throws IOException {
            ensureOpen();
            checkName(name);
            return changes.containsKey(name) || base.containsKey(name);
        }

        public synchronized byte[] read(String name) throws IOException {
            ensureOpen();
            checkName(name);
            byte[] changed = changes.get(name);
            if (changed != null) return changed.clone();
            String entry = base.get(name);
            if (entry == null) throw new FileNotFoundException("No instance-local world data: " + name);
            return archive.read(entry);
        }

        public synchronized void write(String name, byte[] data) throws IOException {
            ensureOpen();
            checkName(name);
            changes.put(name, data.clone());
        }

        public NbtCompound readNbt(String name, NbtSizeTracker tracker) throws IOException {
            byte[] raw = read(name);
            try (var bytes = new ByteArrayInputStream(raw)) {
                if (raw.length >= 2 && (raw[0] & 255) == 0x1f && (raw[1] & 255) == 0x8b) {
                    return NbtIo.readCompressed(bytes, tracker);
                }
                try (var input = new DataInputStream(bytes)) { return NbtIo.readCompound(input, tracker); }
            } catch (IOException | RuntimeException error) {
                recordFailure(error);
                throw error;
            }
        }

        public NbtCompound readState(String id, @Nullable DataFixTypes type, int version, DataFixer fixer) throws IOException {
            NbtCompound raw = readNbt(id + ".dat", NbtSizeTracker.ofUnlimitedBytes());
            return type == null ? raw : type.update(fixer, raw, NbtHelper.getDataVersion(raw, 1343), version);
        }

        public void writeNbt(String name, NbtCompound tag, boolean compressed) throws IOException {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (compressed) NbtIo.writeCompressed(tag, output);
            else output.write(SlimeNbt.encode(tag));
            write(name, output.toByteArray());
        }

        public void saveStates(Map<String, PersistentState> states, RegistryWrapper.WrapperLookup lookup) {
            for (var entry : states.entrySet()) {
                PersistentState state = entry.getValue();
                if (state == null || !state.isDirty()) continue;
                try {
                    NbtCompound root = new NbtCompound();
                    root.put("data", state.writeNbt(new NbtCompound(), lookup));
                    NbtHelper.putDataVersion(root);
                    writeNbt(entry.getKey() + ".dat", root, true);
                    state.setDirty(false);
                } catch (IOException | RuntimeException error) { recordFailure(error); }
            }
        }

        /** Point-in-time copies of this instance's data writes, keyed by instance-relative data name.
         * 编辑与发布采集用：值是独立拷贝，不随后续写入变化；原生 data 写入没有删除语义。
         */
        public synchronized Map<String, byte[]> mutations() {
            Map<String, byte[]> snapshot = new java.util.LinkedHashMap<>();
            List<String> names = new java.util.ArrayList<>(changes.keySet());
            java.util.Collections.sort(names);
            for (String name : names) snapshot.put(name, changes.get(name).clone());
            return snapshot;
        }

        /** Package-local snapshot of immutable owned values; write() always clones/replaces incoming arrays. */
        synchronized Map<String, byte[]> sharedMutations() {
            return new java.util.LinkedHashMap<>(changes);
        }

        public void recordFailure(Throwable error) { failure.compareAndSet(null, error); }

        public void checkHealthy() throws IOException {
            Throwable error = failure.get();
            if (error != null) throw new IOException("Instance-local saved data failed to load or save", error);
        }

        /** Native state objects and their IO have already been drained by ServerWorld.close(). */
        @Override public synchronized void close() {
            if (closed) return;
            closed = true;
            LIVE.remove(root, this);
            RELEASED.add(root);
            changes.clear();
            archive = null;
            base = Map.of();
        }
    }
}
