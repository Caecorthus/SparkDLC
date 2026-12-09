/*
 * Derived from StarRailExpress SackGhostBlockChanges at commit 0b90bbfdc5e942873045db1d8da532369792826f
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.realm;

import dev.caecorthus.sparkdlc.SparkDLC;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.GrassBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.SnowyBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.Registries;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * The realm's bounded, local, client-only retexturing (StarRailExpress {@code SackGhostBlockChanges}): while a realm
 * is open for the local player, exposed plain vanilla cubes within 12 blocks (4 below to 6 above the feet) turn, in
 * the local {@link ClientWorld} only, into obsidian, black concrete and cracked deepslate tiles with veins of red
 * nether bricks and red terracotta. It spreads outward half a block per tick, owns at most {@value #MAX_SNAPSHOTS}
 * blocks, follows the player, and puts everything back when the realm ends. It sends no packet and never touches the
 * server's world.
 *
 * <p><b>Purely visual.</b> Only a block that is exactly a plain building cube is taken ({@link #safeCube}: vanilla
 * namespace, class {@code Block} / {@code PillarBlock} / {@code GrassBlock} / {@code SnowyBlock}, opaque full cube
 * with a full collision cube, no block entity, no fluid, no light, no redstone, default slipperiness, speed and jump
 * factors, breakable hardness), and every replacement is such a cube too. So collision, movement prediction,
 * opacity, light, ray casts and camera shapes are the same before and after: the client readers of block states that
 * drive gameplay or visibility (the Blind's echo shapes, flashlight ray casts and receiver meshes, sabotage fixtures,
 * task navigation, the Bell Ringer's bell, Wathe's doors and glass) test shapes, opacity or blocks this never takes,
 * and are not fooled. What does differ is cosmetic: the local step sound and block-break particles of a retextured
 * block.</p>
 *
 * <p><b>Ownership.</b> A snapshot owns its block only while the chunk is the same object and the block still is the
 * local look. Any native change wins: before a server block update, a prediction sync or a local
 * {@code setBlockState} ({@code SackGhostBlockUpdateMixin}) the original is put back and the snapshot dropped, then
 * vanilla applies its change; a chunk (re)load or unload forgets that chunk's snapshots. Writes go to the chunk
 * directly, not through {@code ClientWorld.setBlockState}, so a local look never enters vanilla's prediction rollback
 * table. A normal end restores {@value #RESTORE_BUDGET} blocks per tick on its own tick, which a pause or a time stop
 * does not hold up; death, round end, world change, disconnect and resource reload restore everything at once.</p>
 *
 * 里世界有限、局部、仅客户端的换肤（StarRailExpress {@code SackGhostBlockChanges}）：里世界对本地玩家开启期间，12 格内（脚下 4 格到
 * 头上 6 格）外露的普通原版立方体，仅在本地 {@link ClientWorld} 中变为黑曜石、黑色混凝土与裂纹深板岩瓦，并夹杂红色下界砖与红色陶瓦
 * 的细脉。它每刻向外蔓延半格，最多持有 {@value #MAX_SNAPSHOTS} 个方块，跟随玩家移动，里世界结束时全部还原。不发包，从不接触
 * 服务端世界。
 *
 * <p><b>纯视觉。</b>只接管严格意义上的普通建筑立方体（{@link #safeCube}：原版命名空间，类为 {@code Block} / {@code PillarBlock} /
 * {@code GrassBlock} / {@code SnowyBlock}，不透明完整立方体且碰撞箱完整，无方块实体、无流体、不发光、无红石，默认滑度、速度与跳跃系数，
 * 硬度可破坏），替换成的也都是这样的立方体。因此碰撞、移动预测、不透明度、光照、射线检测与镜头形状前后一致：客户端中驱动玩法或可见性
 * 的方块状态读取方（盲人回声形状、手电射线与受光网格、破坏设施、任务导航、敲钟人的钟、Wathe 的门与玻璃）检查的是形状、不透明度或
 * 这里从不接管的方块，不会被骗。真正不同的只有表现：被换肤方块的本地脚步声与破坏粒子。</p>
 *
 * <p><b>所有权。</b>快照只在区块仍是同一对象、方块仍是本地外观时持有该格。任何原生改动优先：在服务端方块更新、预测同步或本地
 * {@code setBlockState} 之前（{@code SackGhostBlockUpdateMixin}）先还原原方块并丢弃快照，再由原版应用改动；区块（重新）加载或卸载时
 * 忘掉该区块的快照。写入直接作用于区块，不经过 {@code ClientWorld.setBlockState}，因此本地外观不会进入原版的预测回滚表。正常结束时
 * 由独立的刻每刻还原 {@value #RESTORE_BUDGET} 个方块，暂停或时停都不会耽搁；死亡、对局结束、换世界、断线与资源重载时一次全部还原。</p>
 */
public final class SackGhostBlockChanges {
    private static final int RADIUS = 12;
    private static final int BELOW = 4;
    private static final int ABOVE = 6;
    private static final int MAX_SNAPSHOTS = 3072;
    private static final int SCAN_BUDGET = 512;
    private static final int WRITE_BUDGET = 48;
    private static final int MAINTENANCE_BUDGET = 96;
    private static final int RESTORE_BUDGET = 192;
    private static final int COORDINATE_LIMIT = 29_999_984;
    private static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
    private static final Identifier RELOAD_ID = SparkDLC.id("sack_ghost_blocks");
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final Offset[] OFFSETS = makeOffsets();
    // All full cubes without block entity, fluid or light: no weeping-obsidian style light updates.
    // 均为无方块实体、无流体、不发光的完整立方体，不引入哭泣黑曜石那样的额外光照更新。
    private static final BlockState[] PALETTE = {
            Blocks.OBSIDIAN.getDefaultState(),
            Blocks.BLACK_CONCRETE.getDefaultState(),
            Blocks.CRACKED_DEEPSLATE_TILES.getDefaultState(),
            Blocks.RED_NETHER_BRICKS.getDefaultState(),
            Blocks.RED_TERRACOTTA.getDefaultState()
    };

    private static final Long2ObjectLinkedOpenHashMap<Snapshot> SNAPSHOTS = new Long2ObjectLinkedOpenHashMap<>();
    private static final BlockPos.Mutable CURSOR = new BlockPos.Mutable();
    private static final BlockPos.Mutable NEIGHBOR = new BlockPos.Mutable();
    private static boolean registered;
    private static @Nullable ClientWorld world;
    private static boolean running;
    private static int age;
    private static int scanIndex;
    private static int localWrites;

    private SackGhostBlockChanges() {
    }

    /** Registered once at client start, never per realm. / 客户端启动时注册一次，不随进出里世界动态注册。 */
    static synchronized void registerLifecycle() {
        if (registered) {
            return;
        }
        registered = true;
        ClientChunkEvents.CHUNK_UNLOAD.register(SackGhostBlockChanges::forgetChunk);
        // A full chunk packet may rewrite the same WorldChunk in place; comparing chunk objects is not enough.
        // 完整区块包也可能原地重写同一个 WorldChunk，不能只比较区块对象。
        ClientChunkEvents.CHUNK_LOAD.register(SackGhostBlockChanges::forgetChunk);
        ClientTickEvents.END_CLIENT_TICK.register(SackGhostBlockChanges::lifecycleTick);
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES)
                .registerReloadListener(new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public Identifier getFabricId() {
                        return RELOAD_ID;
                    }

                    @Override
                    public void reload(ResourceManager manager) {
                        MinecraftClient client = MinecraftClient.getInstance();
                        client.execute(SackGhostRealmGlyphs::reset);
                    }
                });
    }

    static void activate(ClientWorld next) {
        forceRestore();
        world = next;
        running = true;
        age = scanIndex = 0;
    }

    /** Normal end: {@link #lifecycleTick} restores in batches. / 正常结束：由 {@link #lifecycleTick} 分批还原。 */
    static void deactivate() {
        running = false;
        age = scanIndex = 0;
    }

    /**
     * Outside the animation clock: the cleanup after a realm, a round end, a death or a world change must not be held
     * up by a pause or a time stop.
     * 不参与动画时钟：里世界结束、局末、死亡和换世界的清理不能被暂停或时停挡住。
     */
    private static void lifecycleTick(MinecraftClient client) {
        if (world == null) {
            return;
        }
        if (world != client.world || client.player == null) {
            SackGhostRealmGlyphs.reset();
            return;
        }
        if (running && !SackGhostRealmFx.inRealm(client)) {
            SackGhostRealmGlyphs.deactivate();
        }
        if (!running) {
            restoreBatch(RESTORE_BUDGET);
        }
    }

    /** One step of the spread, on the realm's clock ({@code SackGhostRealmGlyphs.tick}). / 蔓延的一步，走里世界时钟。 */
    static void tick(MinecraftClient client) {
        if (!running || world != client.world || client.player == null) {
            return;
        }
        int x = MathHelper.floor(client.player.getX());
        int y = MathHelper.floor(client.player.getY());
        int z = MathHelper.floor(client.player.getZ());
        age = Math.min(age + 1, RADIUS * 2);
        maintain(x, y, z);
        if (SNAPSHOTS.size() >= MAX_SNAPSHOTS) {
            return;
        }
        double spread = Math.min(RADIUS, 1.0D + age * 0.5D);
        int writes = 0;
        for (int scanned = 0; scanned < SCAN_BUDGET && writes < WRITE_BUDGET; scanned++) {
            Offset offset = OFFSETS[scanIndex++];
            if (scanIndex == OFFSETS.length) {
                scanIndex = 0;
            }
            if (offset.radiusSquared > spread * spread) {
                scanIndex = 0;
                break;
            }
            CURSOR.set(x + offset.x, y + offset.y, z + offset.z);
            if (!inBounds(CURSOR) || SNAPSHOTS.containsKey(CURSOR.asLong())) {
                continue;
            }
            WorldChunk chunk = loadedChunk(CURSOR);
            if (chunk == null) {
                continue;
            }
            BlockState original = chunk.getBlockState(CURSOR);
            if (!safeCube(original, chunk) || !exposed()) {
                continue;
            }
            BlockState visual = replacement(CURSOR);
            if (visual == original) {
                continue;
            }
            BlockPos pos = CURSOR.toImmutable();
            if (writeLocal(pos, visual)) {
                SNAPSHOTS.put(pos.asLong(), new Snapshot(pos, original, visual, chunk));
                writes++;
                if (SNAPSHOTS.size() == MAX_SNAPSHOTS) {
                    break;
                }
            }
        }
    }

    /**
     * Checks a rotating slice of the bounded snapshots, never the map; after the player moved, the old range is
     * released batch by batch to make room for the new one.
     * 轮转检查有限快照，不遍历地图；移动后逐批释放旧范围，为新范围留出空间。
     */
    private static void maintain(int x, int y, int z) {
        int count = Math.min(MAINTENANCE_BUDGET, SNAPSHOTS.size());
        for (int i = 0; i < count; i++) {
            Snapshot snapshot = SNAPSHOTS.removeFirst();
            WorldChunk chunk = loadedChunk(snapshot.pos);
            if (chunk != snapshot.chunk || chunk.getBlockState(snapshot.pos) != snapshot.visual) {
                continue;
            }
            long dx = (long) snapshot.pos.getX() - x;
            long dz = (long) snapshot.pos.getZ() - z;
            long dy = (long) snapshot.pos.getY() - y;
            if (dx * dx + dz * dz > (RADIUS + 2) * (RADIUS + 2) || dy < -BELOW - 2 || dy > ABOVE + 2) {
                restoreOwned(snapshot, snapshot.original);
            } else {
                SNAPSHOTS.put(snapshot.pos.asLong(), snapshot);
            }
        }
    }

    /**
     * Plain building material only: no task or interactive block, nothing with behaviour of its own. Decided by the
     * exact class, not by "looks like a cube". Reads {@link #CURSOR}.
     * 仅普通建筑材料，排除任务/交互方块与所有自定义行为方块；按确切的类判断，不靠“看起来是方块”猜测。读取 {@link #CURSOR}。
     */
    private static boolean safeCube(BlockState state, WorldChunk chunk) {
        if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || chunk.getBlockEntities().containsKey(CURSOR) || state.getLuminance() != 0
                || state.emitsRedstonePower() || state.hasComparatorOutput()) {
            return false;
        }
        Block block = state.getBlock();
        if (!Registries.BLOCK.getId(block).getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) {
            return false;
        }
        Class<?> type = block.getClass();
        if (type != Block.class && type != PillarBlock.class
                && type != GrassBlock.class && type != SnowyBlock.class) {
            return false;
        }
        return block.getSlipperiness() == 0.6F && block.getVelocityMultiplier() == 1.0F
                && block.getJumpVelocityMultiplier() == 1.0F
                && state.getHardness(world, CURSOR) >= 0.0F
                && state.isOpaqueFullCube(world, CURSOR) && state.isFullCube(world, CURSOR);
    }

    /** A face of {@link #CURSOR} can be seen: some neighbour is no opaque full cube. / 至少有一面可见。 */
    private static boolean exposed() {
        for (Direction direction : DIRECTIONS) {
            NEIGHBOR.set(CURSOR, direction);
            if (!inBounds(NEIGHBOR)) {
                continue;
            }
            WorldChunk chunk = loadedChunk(NEIGHBOR);
            if (chunk != null && !chunk.getBlockState(NEIGHBOR).isOpaqueFullCube(world, NEIGHBOR)) {
                return true;
            }
        }
        return false;
    }

    private static BlockState replacement(BlockPos pos) {
        // A coherent dark base with thin blood-red veins and cracked tiles in between; no random numbers, no
        // per-frame flicker. / 连贯的暗色底与血红细脉，裂砖穿插其间；不使用随机数，也不随帧闪动。
        int vein = Math.floorMod(pos.getX() * 3 + pos.getZ() * 5 + pos.getY() * 2, 17);
        if (vein == 0 || vein == 1) {
            return PALETTE[3];
        }
        if (vein == 2) {
            return PALETTE[4];
        }
        return PALETTE[(int) Math.floorMod(MathHelper.hashCode(pos), 3L)];
    }

    private static boolean inBounds(BlockPos pos) {
        return Math.abs((long) pos.getX()) <= COORDINATE_LIMIT && Math.abs((long) pos.getZ()) <= COORDINATE_LIMIT
                && !world.isOutOfHeightLimit(pos);
    }

    private static @Nullable WorldChunk loadedChunk(BlockPos pos) {
        return world.getChunkManager().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
    }

    private static boolean writeLocal(BlockPos pos, BlockState state) {
        if (world == null || world != MinecraftClient.getInstance().world) {
            return false;
        }
        WorldChunk chunk = loadedChunk(pos);
        if (chunk == null) {
            return false;
        }
        localWrites++;
        try {
            // Not ClientWorld.setBlockState: a local look must never enter vanilla's prediction rollback table, not
            // even during a predicted interaction. / 不走 ClientWorld.setBlockState：预测交互期间也不能把本地外观记入
            // 原版的预测回滚表。
            BlockState previous = chunk.setBlockState(pos, state, false);
            if (previous == null) {
                return false;
            }
            world.scheduleBlockRerenderIfNeeded(pos, previous, state);
            world.updateListeners(pos, previous, state, FLAGS);
            return true;
        } finally {
            localWrites--;
        }
    }

    private static void restoreOwned(Snapshot snapshot, BlockState state) {
        WorldChunk chunk = loadedChunk(snapshot.pos);
        if (chunk != null && chunk == snapshot.chunk && chunk.getBlockState(snapshot.pos) == snapshot.visual) {
            writeLocal(snapshot.pos, state);
        }
    }

    private static void restoreBatch(int budget) {
        if (world != MinecraftClient.getInstance().world) {
            SNAPSHOTS.clear();
        } else {
            for (int i = 0; i < budget && !SNAPSHOTS.isEmpty(); i++) {
                Snapshot snapshot = SNAPSHOTS.removeFirst();
                restoreOwned(snapshot, snapshot.original);
            }
        }
        if (SNAPSHOTS.isEmpty()) {
            world = null;
        }
    }

    /**
     * Forced end of the lifecycle: puts back all of the at most {@value #MAX_SNAPSHOTS} blocks in this call; never
     * writes an old world's snapshot into a new world. Client thread.
     * 强制生命周期结束时同步清完至多 {@value #MAX_SNAPSHOTS} 项；绝不把旧世界快照写入新世界。客户端线程。
     */
    static void forceRestore() {
        running = false;
        if (world != null) {
            restoreBatch(MAX_SNAPSHOTS);
        }
        SNAPSHOTS.clear();
        world = null;
        age = scanIndex = 0;
    }

    private static void forgetChunk(ClientWorld chunkWorld, WorldChunk chunk) {
        if (chunkWorld != world || chunk == null) {
            return;
        }
        int x = chunk.getPos().x;
        int z = chunk.getPos().z;
        SNAPSHOTS.values().removeIf(snapshot ->
                (snapshot.pos.getX() >> 4) == x && (snapshot.pos.getZ() >> 4) == z);
    }

    /**
     * Before a native block update: hand the original back and drop the snapshot, then vanilla stores and applies the
     * newest server state itself. The incoming state is not written here, so vanilla's prediction delay, neighbour
     * updates and collision correction keep their meaning; and even when the new state happens to equal the local
     * look, the end of the realm will not overwrite it with an old snapshot. A no-op for a block this does not own.
     * 原生更新前归还原方块并让快照失效，随后由原版方法自行保存、应用最新的服务端状态。这里不抢先写入传入的新状态，保留原版的预测延迟、
     * 邻居更新与碰撞纠正语义；即使新状态恰好等于本地外观，里世界结束时也不会再拿旧快照覆盖它。对不归本类持有的方块不做任何事。
     */
    public static void beforeNativeUpdate(ClientWorld updated, BlockPos pos) {
        if (world == null || localWrites != 0 || updated != world) {
            return;
        }
        Snapshot snapshot = SNAPSHOTS.remove(pos.asLong());
        if (snapshot != null) {
            restoreOwned(snapshot, snapshot.original);
        }
    }

    private static Offset[] makeOffsets() {
        ArrayList<Offset> offsets = new ArrayList<>();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                int distance = x * x + z * z;
                if (distance > RADIUS * RADIUS) {
                    continue;
                }
                for (int y = -BELOW; y <= ABOVE; y++) {
                    offsets.add(new Offset(x, y, z, distance));
                }
            }
        }
        offsets.sort(Comparator.comparingInt(Offset::radiusSquared).thenComparingInt(offset -> Math.abs(offset.y)));
        return offsets.toArray(Offset[]::new);
    }

    private record Offset(int x, int y, int z, int radiusSquared) {
    }

    private record Snapshot(BlockPos pos, BlockState original, BlockState visual, WorldChunk chunk) {
    }
}
