package dev.caecorthus.sparkdlc.mapedit;

import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMapEdits;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/** Server-thread journal of uncommitted edits. Saving establishes a new shared undo boundary. */
public final class MapEditChangeLedger {
    private static final String SEP = "\u001f";
    private static long sequence;
    public record Counts(int mine, int others) { }
    public record DiscardResult(int reverted, int skipped, NbtCompound restored) { }
    /**
     * A configuration discard worked out but not yet applied: the result, and the entries that stay once it is
     * committed. Planning changes nothing, so a refused write leaves the personal undo list intact.
     * 已算出但尚未应用的配置丢弃：结果，以及提交后留下的条目。规划不改动任何东西，写入被拒绝时个人撤销列表完好无损。
     */
    public static final class ConfigDiscard {
        private final DiscardResult result;
        private final List<FieldChange> remaining;
        private final int entries;
        private ConfigDiscard(DiscardResult result, List<FieldChange> remaining, int entries) {
            this.result = result; this.remaining = remaining; this.entries = entries;
        }
        public DiscardResult result() { return result; }
    }
    private record FieldChange(long id, UUID editor, String path, @Nullable NbtElement before,
                               @Nullable NbtElement after) { }
    private record BlockValue(BlockState state, @Nullable NbtCompound entity) { }
    private record BlockChange(long id, UUID editor, BlockPos pos, BlockValue before, BlockValue after) { }
    private static final Map<Identifier, List<FieldChange>> FIELDS = new LinkedHashMap<>();
    private static final Map<Identifier, List<BlockChange>> BLOCKS = new LinkedHashMap<>();
    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> REPLAY = ThreadLocal.withInitial(() -> false);

    private MapEditChangeLedger() { }

    /**
     * Entity uses and attacks by an editor (an armor stand dressed, a painting knocked off, a mob removed) change the
     * copy without a block write; they count as unsaved work. / 编辑者对实体的使用与攻击（给盔甲架换装、打掉画、移除生物）
     * 不经方块写入即改动副本；它们计为未保存工作。
     */
    public static void registerActivityHooks() {
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayerEntity editor) SlimeMapEdits.markPlayerEdit(editor);
            return net.minecraft.util.ActionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayerEntity editor) SlimeMapEdits.markPlayerEdit(editor);
            return net.minecraft.util.ActionResult.PASS;
        });
    }

    /**
     * Scope is nested and exception-safe; the root interaction captures multi-block writes as one batch.
     * Callers on hot paths ask {@link SlimeMapEdits#isEditingCopy} first: a player outside every editing copy
     * needs no scope at all.
     * 作用域可嵌套且异常安全；根交互把多方块写入记为一批。热路径上的调用方先问 {@link SlimeMapEdits#isEditingCopy}：
     * 不在任何编辑副本内的玩家根本不需要作用域。
     */
    public static Scope begin(ServerPlayerEntity player) {
        Scope previous = ACTIVE.get();
        var session = SlimeMapEdits.current(player);
        ServerWorld world = player.getServerWorld();
        boolean enabled = !REPLAY.get() && session != null && session.ready() && session.world() == world;
        Scope scope = new Scope(previous, enabled ? player : null, world);
        ACTIVE.set(scope);
        return scope;
    }

    public static final class Scope implements AutoCloseable {
        private final @Nullable Scope previous;
        private final @Nullable ServerPlayerEntity player;
        private final ServerWorld world;
        private final Map<BlockPos, BlockValue> before = new LinkedHashMap<>();
        private final Set<BlockPos> changedPositions = new HashSet<>();
        private boolean closed;
        private Scope(@Nullable Scope previous, @Nullable ServerPlayerEntity player, ServerWorld world) {
            this.previous = previous; this.player = player; this.world = world;
        }
        @Override public void close() {
            if (closed) return;
            closed = true;
            if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous);
            if (player == null) return;
            Identifier mapId = NativeSlimeWorld.sourceKey(world).getValue();
            boolean changed = false;
            for (var entry : before.entrySet()) {
                BlockValue after = value(world, entry.getKey());
                if (entry.getValue().equals(after) && !changedPositions.contains(entry.getKey())) continue;
                BLOCKS.computeIfAbsent(mapId, ignored -> new ArrayList<>()).add(new BlockChange(
                        ++sequence, player.getUuid(), entry.getKey(), entry.getValue(), after));
                changed = true;
            }
            if (changed) SlimeMapEdits.markWorldChanged(world);
        }
    }

    /**
     * Whether a write in {@code world} right now belongs to an editor's own action (a player scope is open on this
     * thread for that world). / 此刻 {@code world} 中的写入是否属于编辑者自己的操作（本线程为该世界开着玩家作用域）。
     */
    public static boolean attributes(ServerWorld world) {
        if (REPLAY.get()) return false;
        Scope scope = ACTIVE.get();
        return scope != null && scope.player != null && scope.world == world;
    }

    /** Captures before data while it still exists. No allocation in ordinary worlds or replay. */
    public static void beforeBlockWrite(ServerWorld world, BlockPos pos) {
        if (REPLAY.get()) return;
        Scope scope = ACTIVE.get();
        if (scope == null || scope.player == null || scope.world != world) return;
        // An enclosing scope owns nested writes too, avoiding duplicate records of one operation.
        Scope root = scope;
        while (root.previous != null && root.previous.player == scope.player && root.previous.world == world)
            root = root.previous;
        root.before.computeIfAbsent(pos.toImmutable(), p -> value(world, p));
    }

    public static void afterBlockWrite(ServerWorld world, BlockPos pos, boolean changed) {
        if (!changed || REPLAY.get()) return;
        Scope scope = ACTIVE.get();
        if (scope == null || scope.player == null || scope.world != world) return;
        while (scope.previous != null && scope.previous.player == scope.player && scope.previous.world == world)
            scope = scope.previous;
        scope.changedPositions.add(pos.toImmutable());
    }

    private static BlockValue value(ServerWorld world, BlockPos pos) {
        BlockEntity entity = world.getBlockEntity(pos);
        return new BlockValue(world.getBlockState(pos), entity == null ? null
                : entity.createNbtWithIdentifyingData(world.getRegistryManager()));
    }

    public static Counts counts(Identifier mapId, UUID editor) {
        int mine = 0, others = 0;
        for (var c : FIELDS.getOrDefault(mapId, List.of())) {
            if (c.editor().equals(editor)) mine++; else others++;
        }
        for (var c : BLOCKS.getOrDefault(mapId, List.of())) {
            if (c.editor().equals(editor)) mine++; else others++;
        }
        return new Counts(mine, others);
    }

    public static long checkpoint() { return sequence; }
    public static void committed(Identifier mapId, long checkpoint) {
        var fields = FIELDS.get(mapId);
        if (fields != null) fields.removeIf(c -> c.id() <= checkpoint);
        var blocks = BLOCKS.get(mapId);
        if (blocks != null) blocks.removeIf(c -> c.id() <= checkpoint);
    }
    public static void clear() { FIELDS.clear(); BLOCKS.clear(); }
    public static void clear(Identifier mapId) { FIELDS.remove(mapId); BLOCKS.remove(mapId); }

    public static void recordConfig(Identifier mapId, UUID editor, NbtCompound before, NbtCompound after) {
        Map<String, NbtElement> a = flatten(before), b = flatten(after);
        Set<String> keys = new LinkedHashSet<>(a.keySet()); keys.addAll(b.keySet());
        for (String key : keys) if (!Objects.equals(a.get(key), b.get(key))) {
            FIELDS.computeIfAbsent(mapId, ignored -> new ArrayList<>()).add(
                    new FieldChange(++sequence, editor, key, copy(a.get(key)), copy(b.get(key))));
        }
    }

    /**
     * Works out what discarding the editor's configuration changes would restore, without touching the ledger.
     * {@link #commitDiscardMine} consumes the entries once the restored configuration was written.
     * 算出丢弃该编辑者的配置改动会恢复成什么，不改动账本。恢复后的配置写入成功后由 {@link #commitDiscardMine} 消耗条目。
     */
    public static ConfigDiscard planDiscardMine(Identifier mapId, UUID editor, NbtCompound current) {
        List<FieldChange> changes = FIELDS.getOrDefault(mapId, List.of());
        NbtCompound working = current.copy();
        int reverted = 0, skipped = 0;
        Set<String> protectedPaths = new HashSet<>();
        List<FieldChange> remaining = new ArrayList<>();
        for (int i = changes.size() - 1; i >= 0; i--) {
            FieldChange c = changes.get(i);
            if (!c.editor().equals(editor)) {
                protectedPaths.add(c.path()); remaining.add(c); continue;
            }
            if (protectedPaths.contains(c.path()) || !Objects.equals(flatten(working).get(c.path()), c.after())) {
                skipped++;
                // Discard consumes this request's conflict entry: another editor owns the current value.
                continue;
            }
            setField(working, c.path(), c.before()); reverted++;
        }
        java.util.Collections.reverse(remaining);
        return new ConfigDiscard(new DiscardResult(reverted, skipped, working), remaining, changes.size());
    }

    /**
     * Consumes the entries a plan discarded. Entries recorded after the plan was made (same server-thread stretch,
     * so normally none) are kept.
     * 消耗一次规划所丢弃的条目。规划之后才记录的条目（同一段服务端线程内，通常没有）予以保留。
     */
    public static void commitDiscardMine(Identifier mapId, ConfigDiscard plan) {
        List<FieldChange> now = FIELDS.getOrDefault(mapId, List.of());
        List<FieldChange> remaining = new ArrayList<>(plan.remaining);
        if (now.size() > plan.entries) remaining.addAll(now.subList(plan.entries, now.size()));
        if (remaining.isEmpty()) FIELDS.remove(mapId); else FIELDS.put(mapId, remaining);
    }

    /** Plan and commit in one step, for callers with nothing to write in between. / 规划并提交一步完成，供中间无需写入的调用方使用。 */
    public static DiscardResult discardMine(Identifier mapId, UUID editor, NbtCompound current) {
        ConfigDiscard plan = planDiscardMine(mapId, editor, current);
        commitDiscardMine(mapId, plan);
        return plan.result();
    }

    public static DiscardResult discardBlocks(Identifier mapId, UUID editor, ServerWorld world) {
        NativeSlimeWorld instance = NativeSlimeWorld.find(world);
        if (instance == null || !instance.editor() || !NativeSlimeWorld.sourceKey(world).getValue().equals(mapId))
            throw new IllegalStateException("Discard must target this session's editing world");
        List<BlockChange> changes = BLOCKS.getOrDefault(mapId, List.of());
        List<BlockChange> remaining = new ArrayList<>();
        Set<BlockPos> protectedPositions = new HashSet<>();
        Map<BlockPos, BlockValue> restore = new LinkedHashMap<>();
        int reverted = 0, skipped = 0;
        for (int i = changes.size() - 1; i >= 0; i--) {
            BlockChange c = changes.get(i);
            if (!c.editor().equals(editor)) {
                protectedPositions.add(c.pos()); remaining.add(c); continue;
            }
            BlockValue actual = restore.getOrDefault(c.pos(), value(world, c.pos()));
            if (protectedPositions.contains(c.pos()) || !actual.equals(c.after())) { skipped++; continue; }
            restore.put(c.pos(), c.before()); reverted++;
        }
        REPLAY.set(true);
        try {
            // Restore all states first, then all block entities. FORCE_STATE preserves paired doors etc.
            for (var entry : restore.entrySet()) {
                BlockState expected = entry.getValue().state();
                if (!world.getBlockState(entry.getKey()).equals(expected)) {
                    boolean applied = world.setBlockState(entry.getKey(), expected,
                            Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS);
                    if (!applied && !world.getBlockState(entry.getKey()).equals(expected))
                        throw new IllegalStateException("Could not restore block " + entry.getKey());
                }
            }
            for (var entry : restore.entrySet()) if (entry.getValue().entity() != null) {
                BlockEntity entity = world.getBlockEntity(entry.getKey());
                if (entity == null) throw new IllegalStateException("Missing restored block entity " + entry.getKey());
                entity.read(entry.getValue().entity(), world.getRegistryManager());
                entity.markDirty();
                BlockState state = world.getBlockState(entry.getKey());
                world.updateListeners(entry.getKey(), state, state, Block.NOTIFY_LISTENERS);
            }
        } finally { REPLAY.remove(); }
        java.util.Collections.reverse(remaining);
        if (remaining.isEmpty()) BLOCKS.remove(mapId); else BLOCKS.put(mapId, remaining);
        if (reverted > 0) SlimeMapEdits.markWorldChanged(world);
        return new DiscardResult(reverted, skipped, new NbtCompound());
    }

    private static @Nullable NbtElement copy(@Nullable NbtElement value) { return value == null ? null : value.copy(); }
    private static Map<String, NbtElement> flatten(NbtCompound root) {
        Map<String, NbtElement> result = new LinkedHashMap<>(); flattenInto(root, "", result); return result;
    }
    private static void flattenInto(NbtCompound node, String prefix, Map<String, NbtElement> out) {
        for (String key : node.getKeys()) {
            NbtElement element = node.get(key);
            String path = prefix.isEmpty() ? key : prefix + SEP + key;
            if (element instanceof NbtCompound nested && !nested.isEmpty()) flattenInto(nested, path, out);
            else out.put(path, element);
        }
    }
    private static void setField(NbtCompound root, String path, @Nullable NbtElement value) {
        String[] keys = path.split(Pattern.quote(SEP), -1);
        NbtCompound cursor = root;
        for (int i = 0; i < keys.length - 1; i++) {
            if (!(cursor.get(keys[i]) instanceof NbtCompound)) cursor.put(keys[i], new NbtCompound());
            cursor = cursor.getCompound(keys[i]);
        }
        if (value == null) cursor.remove(keys[keys.length - 1]); else cursor.put(keys[keys.length - 1], value.copy());
    }

    /** A reset owns detached journal topology and copies one immutable record at a time on the server thread. */
    public static RecoveryCapture beginRecoveryCapture(Identifier mapId) {
        return new RecoveryCapture(List.copyOf(FIELDS.getOrDefault(mapId, List.of())),
                List.copyOf(BLOCKS.getOrDefault(mapId, List.of())));
    }

    public static final class RecoveryCapture {
        private final List<FieldChange> fields;
        private final List<BlockChange> blocks;
        private final NbtList fieldTags = new NbtList(), blockTags = new NbtList();
        private int fieldIndex, blockIndex;
        private RecoveryCapture(List<FieldChange> fields, List<BlockChange> blocks) {
            this.fields = fields; this.blocks = blocks;
        }
        public int completed() { return fieldIndex + blockIndex; }
        public int total() { return fields.size() + blocks.size(); }
        public boolean step(long budgetNanos) {
            long until = System.nanoTime() + Math.max(1, budgetNanos);
            boolean first = true;
            while (completed() < total() && (first || System.nanoTime() < until)) {
                first = false;
                if (fieldIndex < fields.size()) {
                    var change = fields.get(fieldIndex++);
                    NbtCompound tag = common(change.id(), change.editor()); tag.putString("Path", change.path());
                    if (change.before() != null) tag.put("Before", change.before().copy());
                    if (change.after() != null) tag.put("After", change.after().copy());
                    fieldTags.add(tag);
                } else {
                    var change = blocks.get(blockIndex++);
                    NbtCompound tag = common(change.id(), change.editor()); tag.putLong("Pos", change.pos().asLong());
                    tag.put("Before", NbtHelper.fromBlockState(change.before().state()));
                    tag.put("After", NbtHelper.fromBlockState(change.after().state()));
                    if (change.before().entity() != null) tag.put("BeforeEntity", change.before().entity().copy());
                    if (change.after().entity() != null) tag.put("AfterEntity", change.after().entity().copy());
                    blockTags.add(tag);
                }
            }
            return completed() == total();
        }
        /** Ownership transfers to the reset only after step reports complete. */
        public NbtCompound document() {
            if (completed() != total()) throw new IllegalStateException("Recovery journal capture is incomplete");
            NbtCompound out = new NbtCompound(); out.put("Fields", fieldTags); out.put("Blocks", blockTags); return out;
        }
    }

    /** Recovery snapshots preserve ownership so a reconnect does not turn personal discard into shared rollback. */
    public static NbtCompound snapshot(Identifier mapId) {
        NbtCompound out = new NbtCompound(); NbtList fields = new NbtList(), blocks = new NbtList();
        for (var c : FIELDS.getOrDefault(mapId, List.of())) {
            NbtCompound t = common(c.id(), c.editor()); t.putString("Path", c.path());
            if (c.before() != null) t.put("Before", c.before().copy());
            if (c.after() != null) t.put("After", c.after().copy()); fields.add(t);
        }
        for (var c : BLOCKS.getOrDefault(mapId, List.of())) {
            NbtCompound t = common(c.id(), c.editor()); t.putLong("Pos", c.pos().asLong());
            t.put("Before", NbtHelper.fromBlockState(c.before().state()));
            t.put("After", NbtHelper.fromBlockState(c.after().state()));
            if (c.before().entity() != null) t.put("BeforeEntity", c.before().entity().copy());
            if (c.after().entity() != null) t.put("AfterEntity", c.after().entity().copy()); blocks.add(t);
        }
        out.put("Fields", fields); out.put("Blocks", blocks); return out;
    }
    private static NbtCompound common(long id, UUID editor) {
        NbtCompound t = new NbtCompound(); t.putLong("Id", id); t.putUuid("Editor", editor); return t;
    }
    public static void restore(Identifier mapId, NbtCompound root) {
        clear(mapId);
        NbtList fields = root.getList("Fields", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < fields.size(); i++) {
            NbtCompound t = fields.getCompound(i); long id = t.getLong("Id"); sequence = Math.max(sequence, id);
            FIELDS.computeIfAbsent(mapId, ignored -> new ArrayList<>()).add(new FieldChange(id, t.getUuid("Editor"),
                    t.getString("Path"), copy(t.get("Before")), copy(t.get("After"))));
        }
        NbtList blocks = root.getList("Blocks", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < blocks.size(); i++) {
            NbtCompound t = blocks.getCompound(i); long id = t.getLong("Id"); sequence = Math.max(sequence, id);
            BLOCKS.computeIfAbsent(mapId, ignored -> new ArrayList<>()).add(new BlockChange(id, t.getUuid("Editor"),
                    BlockPos.fromLong(t.getLong("Pos")), blockValue(t, "Before"), blockValue(t, "After")));
        }
    }
    private static BlockValue blockValue(NbtCompound t, String key) {
        BlockState state = NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), t.getCompound(key));
        return new BlockValue(state, t.contains(key + "Entity", NbtElement.COMPOUND_TYPE)
                ? t.getCompound(key + "Entity").copy() : null);
    }
}
