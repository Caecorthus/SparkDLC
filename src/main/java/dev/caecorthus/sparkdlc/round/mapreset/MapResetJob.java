package dev.caecorthus.sparkdlc.round.mapreset;

import dev.doctor4t.wathe.entity.FirecrackerEntity;
import dev.doctor4t.wathe.entity.NoteEntity;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.index.WatheEntities;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.ComponentMap;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Clearable;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * One gradual reset of a world's play area to its reset template, spending at most
 * {@link LobbyMapResetRules#TICK_BUDGET_NANOS} per tick. It ends where Wathe's {@code GameFunctions.tryResetTrain}
 * ends (the play area equals the template, block entities are fresh copies, scheduled ticks are copied, bodies,
 * items, firecrackers and notes are gone), but it only rewrites what differs: it first compares every template block
 * with the play area, then rewrites the differing positions and every block entity (all of them to barriers in
 * reverse order, then all of them to their template state), then sends the neighbor updates around them.
 * 一次将世界游玩区域渐进重置为其重置模板的过程，每 tick 最多占用 {@link LobbyMapResetRules#TICK_BUDGET_NANOS}。结果与 Wathe
 * {@code GameFunctions.tryResetTrain} 相同（游玩区域等于模板、方块实体为全新副本、计划刻已复制，尸体、掉落物、鞭炮与纸条
 * 已清除），但只重写有差异的部分：先把模板的每个方块与游玩区域比较，再重写不同的位置与所有方块实体
 * （先倒序全部设为屏障，再全部设为模板状态），最后发送它们周围的邻居更新。
 *
 * <p>Wathe rewrites every block of the template, air included, four times over (snapshot, barrier, place, neighbor
 * update). On a large map that is tens of millions of block writes, light updates and client block updates for a
 * play area that a round changes in a few hundred places, which is why this job compares first.
 * Wathe 会把模板的每个方块（包括空气）处理四遍（快照、屏障、放置、邻居更新）。大地图上这意味着数千万次方块写入、光照更新与
 * 客户端方块更新，而一局对游玩区域的改动通常只有几百处，因此这里先比较。
 *
 * <p>The rewritten positions all become barriers before any of them is placed, like in Wathe: the old block's
 * removal and the new block's placement callbacks run as they do there, a block entity is always a new one, and a
 * block is never placed next to what the round left behind (a lever still on beside template TNT). Both writes carry
 * {@link Block#FORCE_STATE}: no shape update is sent, so a position the reset does not touch keeps its exact state
 * (it already equals the template) and nothing attached to a rewritten block can pop off while it is a barrier.
 * 与 Wathe 一样，被重写的位置在任何一个被放置之前全部先变为屏障：旧方块的移除回调与新方块的放置回调照常运行，
 * 方块实体总是新建的，方块也不会被放在上一局遗留的东西旁边（例如模板 TNT 旁仍处于开启状态的拉杆）。两次写入都带
 * {@link Block#FORCE_STATE}：不发送形状更新，因此重置未触及的位置保持原有状态（它本就等于模板），
 * 依附在被重写方块上的东西也不会在它是屏障时掉落。
 *
 * <p>Unlike Wathe, a block entity's data is loaded right after its block is placed, in the same tick. Wathe loads it
 * after all blocks are placed, which is the same tick there; spread over ticks, a ticking hopper or furnace could
 * otherwise run between the two steps.
 * 与 Wathe 不同，方块实体数据在放置其方块后立即于同一 tick 内载入。Wathe 在所有方块放置完后才载入，在那里仍是同一 tick；
 * 分散到多个 tick 后，否则漏斗或熔炉等会在两步之间运行。
 */
final class MapResetJob {
    enum Phase {
        LOADING,
        SCAN,
        CLEAR,
        PLACE,
        BLOCK_ENTITY_STATES,
        NEIGHBORS,
        DONE,
        FAILED
    }

    private static final int PROBE_ANY = 1;
    private static final int PROBE_AIR = 2;
    private static final int PROBE_ISOLATED_AIR = 3;
    /** Wathe's flag plus "no shape updates". / Wathe 的标志加上"不发送形状更新"。 */
    private static final int REWRITE_FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final Direction[] DIRECTIONS = Direction.values();

    private record Entry(BlockPos target, BlockState state, @Nullable NbtCompound nbt,
                         @Nullable ComponentMap components) {
    }

    private final ServerWorld world;
    private final BlockBox source;
    private final BlockBox target;
    private final BlockPos offset;
    private final List<ChunkPos> chunks;
    private final Box template;
    private final Vec3i pasteOffset;
    private final long volume;

    private final List<Entry> fullCubes = new ArrayList<>();
    private final List<Entry> blockEntities = new ArrayList<>();
    private final List<Entry> others = new ArrayList<>();
    private List<Entry> order = List.of();
    /** Play-area positions in {@link #order}, as {@link BlockPos#asLong()}. / {@link #order} 中的游玩区域坐标。 */
    private LongSet rewritten = new LongOpenHashSet();
    private int blockEntityStart;
    private int blockEntityEnd;

    private Phase phase = Phase.LOADING;
    private int loadingTicks;
    private int loadedChunks;
    private int cursor;
    private int placed;
    private int shownPercent;
    private @Nullable BlockPos probe;
    private int probeRank;
    private boolean templateHasBlocks;
    private @Nullable String failure;

    // Scan position (template coordinates) and the chunks it last read.
    // 扫描位置（模板坐标）及其上次读取的区块。
    private int scanX;
    private int scanY;
    private int scanZ;
    private long scanned;
    private final ChunkRow sourceChunks;
    private final ChunkRow targetChunks;
    private final BlockPos.Mutable sourcePos = new BlockPos.Mutable();
    private final BlockPos.Mutable targetPos = new BlockPos.Mutable();
    private final BlockPos.Mutable neighborPos = new BlockPos.Mutable();

    MapResetJob(ServerWorld world, BlockBox source, BlockPos offset, List<ChunkPos> chunks, Box template,
                Vec3i pasteOffset) {
        this.world = world;
        this.source = source;
        this.target = source.offset(offset.getX(), offset.getY(), offset.getZ());
        this.offset = offset;
        this.chunks = List.copyOf(chunks);
        this.template = template;
        this.pasteOffset = pasteOffset;
        this.volume = (long) source.getBlockCountX() * source.getBlockCountY() * source.getBlockCountZ();
        this.scanX = source.getMinX();
        this.scanY = source.getMinY();
        this.scanZ = source.getMinZ();
        this.sourceChunks = new ChunkRow(source.getMinX(), source.getMaxX());
        this.targetChunks = new ChunkRow(target.getMinX(), target.getMaxX());
    }

    ServerWorld world() {
        return world;
    }

    List<ChunkPos> chunks() {
        return chunks;
    }

    Box template() {
        return template;
    }

    Vec3i pasteOffset() {
        return pasteOffset;
    }

    Phase phase() {
        return phase;
    }

    /** Blocks in the template. / 模板中的方块数。 */
    long volume() {
        return volume;
    }

    /** Play-area positions whose block the reset changed. / 重置改变了方块的游玩区域位置数。 */
    int placed() {
        return placed;
    }

    @Nullable String failure() {
        return failure;
    }

    /**
     * A template block that is not a barrier, as a source position. Wathe's start-of-round copy is narrowed to this
     * one block so it still runs, counts one changed block and reports success. Null when every block is a barrier.
     * 一个不是屏障的模板方块（源坐标）。Wathe 开局时的复制会被缩小到这一个方块，使其照常运行、计入一个改变的方块并报告成功。
     * 模板全是屏障时为 null。
     */
    @Nullable BlockPos probe() {
        return probe;
    }

    /** Never goes back while the job runs, although the amount of rewriting is only known after the scan. / 运行期间不会倒退，尽管重写量在扫描结束后才确定。 */
    int percent() {
        return switch (phase) {
            case LOADING -> 0;
            case SCAN -> show(fullCubes.size() + blockEntities.size() + others.size(), 0, 0);
            case CLEAR -> show(order.size(), cursor, 0);
            case PLACE -> show(order.size(), order.size() + cursor, 0);
            case BLOCK_ENTITY_STATES -> show(order.size(), 2 * order.size(), 0);
            case NEIGHBORS -> show(order.size(), 2 * order.size(), cursor);
            case DONE -> LobbyMapResetRules.COMPLETE;
            case FAILED -> LobbyMapResetRules.INACTIVE;
        };
    }

    /** {@code writes} counts both writes of a rewrite: the barrier and the template state. / {@code writes} 计入一次重写的两次写入：屏障与模板状态。 */
    private int show(int differing, int writes, int notified) {
        shownPercent = Math.max(
                shownPercent,
                LobbyMapResetRules.percent(scanned, volume, differing, writes / 2, notified)
        );
        return shownPercent;
    }

    boolean isFinished() {
        return phase == Phase.DONE || phase == Phase.FAILED;
    }

    void fail(String reason) {
        if (!isFinished()) {
            this.failure = reason;
            this.phase = Phase.FAILED;
        }
    }

    /** Runs one tick's share of the reset. / 执行本 tick 分到的重置工作。 */
    void tick() {
        if (isFinished()) {
            return;
        }
        if (phase == Phase.LOADING) {
            tickLoading();
            return;
        }
        // Chunk references are not kept across ticks. / 区块引用不跨 tick 保留。
        sourceChunks.clear();
        targetChunks.clear();
        long deadline = System.nanoTime() + LobbyMapResetRules.TICK_BUDGET_NANOS;
        int sinceClockCheck = 0;
        while (!isFinished()) {
            step();
            if (++sinceClockCheck >= LobbyMapResetRules.CLOCK_CHECK_INTERVAL) {
                sinceClockCheck = 0;
                if (System.nanoTime() >= deadline) {
                    return;
                }
            }
        }
    }

    private void tickLoading() {
        // The tickets keep a loaded chunk loaded, so the wait resumes where it stopped.
        // 票据让已加载的区块保持加载，因此等待从上次停下的位置继续。
        while (loadedChunks < chunks.size()) {
            ChunkPos chunk = chunks.get(loadedChunks);
            if (world.getChunkManager().getWorldChunk(chunk.x, chunk.z) == null) {
                if (++loadingTicks > LobbyMapResetRules.CHUNK_LOAD_TIMEOUT_TICKS) {
                    fail("template or play area chunks did not load");
                }
                return;
            }
            loadedChunks++;
        }
        phase = Phase.SCAN;
    }

    private void step() {
        switch (phase) {
            case SCAN -> scan();
            case CLEAR -> clear();
            case PLACE -> place();
            case BLOCK_ENTITY_STATES -> blockEntityStates();
            case NEIGHBORS -> neighbors();
            default -> {
            }
        }
    }

    /**
     * Compares one run of a template row with the play area: the blocks up to the next chunk border of either side,
     * so both chunks are looked up once per run. Rows follow Wathe's z, y, x nesting, so the positions of one
     * category keep its order.
     * 把模板一行中的一段与游玩区域比较：到任一侧下一个区块边界为止的方块，因此每段只查找一次两侧的区块。
     * 行的顺序沿用 Wathe 的 z、y、x 嵌套，保证同类位置保持其顺序。
     */
    private void scan() {
        if (scanZ > source.getMaxZ()) {
            finishScan();
            return;
        }
        int x = scanX;
        int y = scanY;
        int z = scanZ;
        int targetX = x + offset.getX();
        int targetY = y + offset.getY();
        int targetZ = z + offset.getZ();
        int run = Math.min(source.getMaxX() - x + 1, Math.min(16 - (x & 15), 16 - (targetX & 15)));
        WorldChunk from = sourceChunks.get(world, x >> 4, z >> 4);
        WorldChunk to = targetChunks.get(world, targetX >> 4, targetZ >> 4);
        // Two all-air chunk sections hold nothing to compare. Until the probe is settled every block is still looked
        // at, since the probe is picked among the template's air blocks.
        // 两个全为空气的区块段没有可比较的内容。探针确定之前仍逐块查看，因为探针选自模板中的空气方块。
        if (probeRank < PROBE_ISOLATED_AIR || !isEmptySection(from, y) || !isEmptySection(to, targetY)) {
            for (int i = 0; i < run; i++) {
                sourcePos.set(x + i, y, z);
                targetPos.set(targetX + i, targetY, targetZ);
                compare(from.getBlockState(sourcePos), to.getBlockState(targetPos));
            }
        }
        scanned += run;
        scanX += run;
        if (scanX > source.getMaxX()) {
            scanX = source.getMinX();
            if (++scanY > source.getMaxY()) {
                scanY = source.getMinY();
                scanZ++;
            }
        }
    }

    /**
     * The chunks under one row of chunks of a box. The scan walks x innermost, so it returns to the same chunks for
     * every row and layer until z leaves them; asking the chunk manager for each run would cost more than the
     * comparison itself.
     * 一个盒子某一排区块下的区块。扫描以 x 为最内层，因此在 z 离开这些区块之前，每一行、每一层都会回到同一批区块；
     * 每段都向区块管理器查询的开销会超过比较本身。
     */
    private static final class ChunkRow {
        private final int minChunkX;
        private final WorldChunk[] chunks;
        private int chunkZ;

        ChunkRow(int minX, int maxX) {
            this.minChunkX = minX >> 4;
            this.chunks = new WorldChunk[(maxX >> 4) - minChunkX + 1];
        }

        WorldChunk get(ServerWorld world, int chunkX, int chunkZ) {
            if (chunkZ != this.chunkZ) {
                clear();
                this.chunkZ = chunkZ;
            }
            WorldChunk chunk = chunks[chunkX - minChunkX];
            if (chunk == null) {
                chunk = world.getChunk(chunkX, chunkZ);
                chunks[chunkX - minChunkX] = chunk;
            }
            return chunk;
        }

        void clear() {
            Arrays.fill(chunks, null);
        }
    }

    private static boolean isEmptySection(WorldChunk chunk, int y) {
        int index = chunk.getSectionIndex(y);
        return index < 0 || index >= chunk.countVerticalSections() || chunk.getSection(index).isEmpty();
    }

    /** Queues the position at {@link #sourcePos} / {@link #targetPos} when the reset has to rewrite it. / 当重置需要重写 {@link #sourcePos} / {@link #targetPos} 处的位置时将其加入队列。 */
    private void compare(BlockState state, BlockState current) {
        if (state.hasBlockEntity()) {
            BlockEntity blockEntity = world.getBlockEntity(sourcePos.toImmutable());
            if (blockEntity != null) {
                // Always rewritten: its data, and state it keeps outside its data, must start from the template.
                // 总是重写：它的数据以及数据之外保存的状态都必须从模板开始。
                templateHasBlocks = true;
                blockEntities.add(new Entry(
                        targetPos.toImmutable(),
                        state,
                        blockEntity.createComponentlessNbt(world.getRegistryManager()),
                        blockEntity.getComponents()
                ));
                return;
            }
        }
        if (!state.isOf(Blocks.BARRIER)) {
            templateHasBlocks = true;
            if (probeRank < PROBE_ISOLATED_AIR) {
                considerProbe(state);
            }
        }
        if (state == current) {
            return;
        }
        Entry entry = new Entry(targetPos.toImmutable(), state, null, null);
        if (!state.isOpaqueFullCube(world, sourcePos) && !state.isFullCube(world, sourcePos)) {
            others.add(entry);
        } else {
            fullCubes.add(entry);
        }
    }

    /**
     * Prefers air inside the template whose six neighbors are air too: flipping it to a barrier and back then sends no
     * shape update to anything real, so no flower, torch or door half can pop off around it.
     * 优先选择模板内部、六个邻居也都是空气的空气方块：把它变成屏障再变回来时，不会向任何实际方块发送形状更新，
     * 周围的花、火把或门都不会掉落。
     */
    private void considerProbe(BlockState state) {
        int rank = PROBE_ANY;
        if (state.isAir()) {
            rank = isInterior(sourcePos) && neighborsAreAir(sourcePos) ? PROBE_ISOLATED_AIR : PROBE_AIR;
        }
        if (rank > probeRank) {
            probe = sourcePos.toImmutable();
            probeRank = rank;
        }
    }

    private boolean isInterior(BlockPos pos) {
        return pos.getX() > source.getMinX() && pos.getX() < source.getMaxX()
                && pos.getY() > source.getMinY() && pos.getY() < source.getMaxY()
                && pos.getZ() > source.getMinZ() && pos.getZ() < source.getMaxZ();
    }

    private boolean neighborsAreAir(BlockPos pos) {
        for (Direction direction : DIRECTIONS) {
            if (!world.getBlockState(neighborPos.set(pos, direction)).isAir()) {
                return false;
            }
        }
        return true;
    }

    private void finishScan() {
        if (!templateHasBlocks) {
            // Wathe treats "nothing copied" as a failed attempt, and it copies nothing exactly when the template
            // holds only barriers.
            // Wathe 把"未复制任何方块"视为失败，而只有模板全是屏障时它才什么都不复制。
            fail("no blocks were copied");
            return;
        }
        // Wathe's order: full cubes, then block entities, then the rest. / Wathe 的顺序：完整方块、方块实体、其余方块。
        List<Entry> entries = new ArrayList<>(fullCubes.size() + blockEntities.size() + others.size());
        entries.addAll(fullCubes);
        blockEntityStart = entries.size();
        entries.addAll(blockEntities);
        blockEntityEnd = entries.size();
        entries.addAll(others);
        fullCubes.clear();
        blockEntities.clear();
        others.clear();
        LongSet positions = new LongOpenHashSet(entries.size());
        for (Entry entry : entries) {
            positions.add(entry.target().asLong());
        }
        order = entries;
        rewritten = positions;
        phase = Phase.CLEAR;
        cursor = 0;
    }

    private void clear() {
        if (cursor >= order.size()) {
            phase = Phase.PLACE;
            cursor = 0;
            return;
        }
        Entry entry = order.get(order.size() - 1 - cursor++);
        // Cleared first, as in Wathe, so a container the round filled drops nothing when it is replaced.
        // 与 Wathe 一样先清空，使本局被装入物品的容器在被替换时不掉落任何东西。
        Clearable.clear(world.getBlockEntity(entry.target()));
        world.setBlockState(entry.target(), Blocks.BARRIER.getDefaultState(), REWRITE_FLAGS);
    }

    private void place() {
        if (cursor >= order.size()) {
            phase = Phase.BLOCK_ENTITY_STATES;
            cursor = blockEntityStart;
            return;
        }
        Entry entry = order.get(cursor++);
        if (world.setBlockState(entry.target(), entry.state(), REWRITE_FLAGS)) {
            placed++;
        }
        if (entry.nbt() == null) {
            return;
        }
        BlockEntity blockEntity = world.getBlockEntity(entry.target());
        if (blockEntity != null) {
            blockEntity.readComponentlessNbt(entry.nbt(), world.getRegistryManager());
            blockEntity.setComponents(entry.components());
            blockEntity.markDirty();
        }
    }

    /**
     * Wathe sets every block-entity state once more after all blocks are placed, which restores a hand-set state
     * (connections, attachment, waterlogging) that a later block's placement rewrote.
     * Wathe 在所有方块放置完后再次设置每个方块实体的状态，恢复被之后方块的放置改写的手动状态（连接、附着、含水）。
     */
    private void blockEntityStates() {
        if (cursor >= blockEntityEnd) {
            phase = Phase.NEIGHBORS;
            cursor = 0;
            return;
        }
        Entry entry = order.get(cursor++);
        world.setBlockState(entry.target(), entry.state(), REWRITE_FLAGS);
    }

    /**
     * Wathe has every block of the play area update its six neighbors. Here every such update that reaches or leaves
     * a rewritten position is sent, and the ones between two untouched blocks are not: the position itself updates
     * its neighbors, and each untouched neighbor inside the play area updates it in turn (a rewritten neighbor does
     * so on its own turn).
     * Wathe 让游玩区域的每个方块更新其六个邻居。这里发送所有到达或离开被重写位置的此类更新，两个未触及方块之间的则不发送：
     * 该位置自己更新其邻居，游玩区域内每个未触及的邻居再反过来更新它（被重写的邻居会在轮到自己时这样做）。
     */
    private void neighbors() {
        if (cursor >= order.size()) {
            finish();
            return;
        }
        Entry entry = order.get(order.size() - 1 - cursor++);
        BlockPos pos = entry.target();
        world.updateNeighbors(pos, entry.state().getBlock());
        for (Direction direction : DIRECTIONS) {
            neighborPos.set(pos, direction);
            if (target.contains(neighborPos) && !rewritten.contains(neighborPos.asLong())) {
                BlockPos neighbor = neighborPos.toImmutable();
                world.updateNeighbor(pos, world.getBlockState(neighbor).getBlock(), neighbor);
            }
        }
    }

    private void finish() {
        order = List.of();
        rewritten = new LongOpenHashSet();
        world.getBlockTickScheduler().scheduleTicks(world.getBlockTickScheduler(), source, offset);
        for (PlayerBodyEntity body : world.getEntitiesByType(WatheEntities.PLAYER_BODY, entity -> true)) {
            body.discard();
        }
        for (ItemEntity item : world.getEntitiesByType(EntityType.ITEM, entity -> true)) {
            item.discard();
        }
        for (FirecrackerEntity firecracker : world.getEntitiesByType(WatheEntities.FIRECRACKER, entity -> true)) {
            firecracker.discard();
        }
        for (NoteEntity note : world.getEntitiesByType(WatheEntities.NOTE, entity -> true)) {
            note.discard();
        }
        phase = Phase.DONE;
    }
}
