package dev.caecorthus.sparkdlc.navigation;

import dev.caecorthus.sparkdlc.block.SparkBedBlock;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapMountableBlock;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapToiletBlock;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTaskKind;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.moodtask.ExtraTrainTask;
import dev.caecorthus.sparkdlc.item.BlueBelladonnaItem;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.TrainNavGrid;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.WorldNavBlocks;
import dev.doctor4t.wathe.block.DoorPartBlock;
import dev.doctor4t.wathe.block.FoodPlatterBlock;
import dev.doctor4t.wathe.block.MountableBlock;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.item.CocktailItem;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.LecternBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.enums.BedPart;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The server-side world slice of task navigation: one shared index of the task points inside the play area, plus the
 * walking geometry players share, with every door decision made per player at query time. Created when the feature is
 * first used and kept for the round; all world access happens on the server thread, chunks are only ever read when
 * already loaded ({@code getChunk(cx, cz, ChunkStatus.FULL, false)}), and every public method bounds its work so a
 * round-robin budget can serve many players from one instance.
 * 任务导航的服务端世界切片：游玩区内任务点的共享索引，以及玩家共享的步行几何；所有门判定在查询时按玩家独立完成。
 * 功能首次启用时创建并保留整局；所有世界访问都在服务端线程，已加载的区块才会被读取
 * （{@code getChunk(cx, cz, ChunkStatus.FULL, false)}），每个公开方法的工作量都有界，便于全局轮转预算让一个实例
 * 服务多名玩家。
 *
 * <p>Movement rules are the ordinary walk the product allows: flat ground, slabs and stairs through the body's own
 * step height, ladders, and single-block drops; rises beyond step height need stairs. Jumps never appear in any
 * route, whatever the map's jump configuration says (the permission is still part of the context key so a flip
 * invalidates sessions); parkour, damaging falls and role or skill shortcuts never appear either. The grid cells come
 * from {@link TrainNavGrid}, parameterized by the player's real body (scaled width, height, eye height and step
 * attribute); the Partygoer's original grid semantics are untouched.
 * 移动规则是产品允许的普通步行：平地、台阶半砖与楼梯（在自身台阶高度内）、梯子与单格下落；超出台阶高度的上升需要
 * 楼梯。无论地图跳跃配置如何，路线中绝不出现跳跃（该许可仍计入上下文键，配置翻转会让会话失效）；跑酷、受伤性坠落
 * 与职业技能捷径也绝不出现。网格单元来自 TrainNavGrid，按玩家真实体型（缩放后的宽高、眼高与台阶属性）参数化；
 * 派对客原有网格语义不变。</p>
 *
 * <p>Navigation knows only what the player could know: their own tasks, items and door access, and fixed map facts.
 * Live state of a task point — someone lying in a bed, what a plate holds now — counts only within
 * {@link #OBSERVATION_RADIUS} of the player, where they would see it; farther away a point is judged by its kind and
 * stock (a clean bed sleeps, a plate offers what it was stocked with), or by what this player last saw there. A
 * player whose target bed was taken walks up, sees it, and is retargeted like anyone would be; nobody learns from
 * across the train that a bed was just taken.
 * 导航只知道玩家本可知道的东西：自己的任务、物品与门权限，以及固定的地图事实。任务点的实时状态——有人躺在床上、
 * 餐盘此刻放着什么——只在玩家 OBSERVATION_RADIUS 以内（他看得见的地方）才计入；更远处的任务点按其类别与备货判断
 * （干净的床能睡，餐盘提供它备好的东西），或按这名玩家上次在那里看到的情况判断。目标床被占的玩家走近、看到，然后像
 * 任何人一样被重新指引；没有人能隔着整列火车得知某张床刚被占用。</p>
 */
public final class NavigationWorld {
    /**
     * One navigation goal: the task, the task point in the world (a bed head, a platter, or the sky-visible position
     * itself), and the standing position (feet) the route leads to. / 一个导航目标：任务、世界中的任务点（床头、
     * 餐盘，或天空可见位置本身），以及路线通向的站立位置（脚部）。
     */
    public record Goal(PlayerMoodComponent.Task task, BlockPos point, Vec3d standing) {
    }

    /**
     * What an indexed point is. Beds, platters and the fixtures of the StarRailExpress mood tasks: a lectern holding a
     * book (reading), a note block (playing), a toilet (the toilet task, and a seat for the chair task) and every other
     * seat (the chair task). Every fixture is a single block the player uses by right-clicking it from interaction
     * reach, exactly like a platter. / 索引点的种类：床、餐盘，以及残月理智任务的设施——放着书的讲台（读书）、音符盒
     * （弹奏）、马桶（上厕所，也是坐下休息的座位）与其他所有座位（坐下休息）。每种设施都是玩家在交互距离内右键使用的
     * 单个方块，与餐盘完全一样。
     */
    private enum PointKind {
        BED,
        PLATTER,
        LECTERN,
        NOTE_BLOCK,
        TOILET,
        SEAT
    }

    /**
     * An indexed interactable task point. The footprint covers every block position whose loss should drop the
     * record; the content signature is the public, usability-relevant part of its live state (never poisoners,
     * scorpions or other hidden data), used only to notice a change nearby observers could see; the stock is the set
     * of task bits ({@link #taskBit}) the point serves by fixed map facts, which is all a player farther than
     * {@link #OBSERVATION_RADIUS} away is judged against. / 索引中的可交互任务点。足迹覆盖其消失应当移除记录的所有方块
     * 位置；内容签名是其实时状态中公开且影响可用性的部分（绝不包含投毒者、蝎子等隐藏数据），只用于察觉附近观察者可见的
     * 变化；备货是该点凭固定地图事实所服务任务的位集（taskBit），离得比 OBSERVATION_RADIUS 更远的玩家只按它判断。
     */
    private record TaskPoint(PointKind kind, BlockPos pos, List<BlockPos> footprint, long contentSignature, int stock) {
    }

    /**
     * Live task-point state one player has seen with their own eyes: per task, the points they last saw unable to
     * serve it, with the server tick of that sighting. Kept per player in the shared cache, never shared between
     * players, and forgotten after {@link #SIGHTING_MEMORY_TICKS} or as soon as the player sees the point usable again.
     * 一名玩家亲眼看到的任务点实时状态：按任务记录他上次看到无法提供该任务的点，以及那次目击的服务端 tick。按玩家保存在
     * 共享缓存中，玩家之间绝不共享；超过 SIGHTING_MEMORY_TICKS 或玩家再次看到该点可用时即遗忘。
     */
    private static final class Sightings {
        private final Long2LongOpenHashMap[] unusable = new Long2LongOpenHashMap[PlayerMoodComponent.Task.values().length];

        private Long2LongOpenHashMap of(PlayerMoodComponent.Task task) {
            Long2LongOpenHashMap seen = unusable[task.ordinal()];
            if (seen == null) {
                seen = new Long2LongOpenHashMap();
                unusable[task.ordinal()] = seen;
            }
            return seen;
        }
    }

    /** One player's walking body: the grid body plus the standing eye height used for interaction rays. / 一名玩家的行走体型：网格体型加上交互射线所用的站立眼高。 */
    private record Profile(TrainNavGrid.Body body, double eyeHeight) {
    }

    /** Scan cost of one prepare() batch; small enough for the shared round-robin budget. / 一次 prepare() 批次的扫描量；足够小，适合共享轮转预算。 */
    private static final int SECTIONS_PER_BATCH = 6;
    /** Local task-point rescans per prepare() batch. / 每个 prepare() 批次的局部任务点重扫数。 */
    private static final int BLOCK_UPDATES_PER_BATCH = 48;
    /**
     * Interaction reach left after conservative slack, eye to target centre (vanilla block reach is 4.5).
     * 保留保守余量后的交互距离，眼睛到目标中心（原版方块触及距离为 4.5）。
     */
    private static final double REACH = 4.0;
    /**
     * How close (eye to the nearest block of a task point) a player must be to see its live state: who lies in a bed,
     * what a plate holds right now. Beyond it navigation uses only the point's kind and stock and the player's own
     * sightings, so it never reveals remote state the player could not observe.
     * 玩家要看到任务点实时状态（谁躺在床上、餐盘此刻放着什么）所需的距离（眼睛到任务点最近方块）。超出该距离，导航只
     * 使用该点的类别与备货以及玩家自己的目击记录，因此绝不泄露玩家无法观察到的远处状态。
     */
    public static final double OBSERVATION_RADIUS = 8.0;
    /**
     * How long a player remembers seeing a task point unusable (a taken bed) once they walk away: long enough to cover
     * the walk to another point, so the route does not swing back to the taken one as soon as it drops out of sight;
     * short enough that a bed freed after a sleep (Wathe's sleep task lasts 8 s) is suggested again.
     * 玩家走开后记得任务点不可用（床被占）的时长：足以覆盖走向另一个点的路程，使路线不会在被占的点一离开视野就折返；
     * 又足够短，使睡完后空出的床（Wathe 的睡觉任务持续 8 秒）会再次被推荐。
     */
    private static final long SIGHTING_MEMORY_TICKS = 30L * 20L;
    /** Distinct body grids kept at once; the least recently used is dropped first. / 同时保留的不同体型网格数；最久未用的先丢弃。 */
    private static final int MAX_BODIES = 8;
    /** Nearest standable cells tried as the start, each with one straight sweep (see Query#findStart). / 作为起点尝试的最近可站立格数，每个只做一次直线扫掠（见 Query#findStart）。 */
    private static final int START_CANDIDATES = 4;
    /** Widest navigation body: the swept column must stay inside one block (see {@link #profile}). / 最宽的导航体型：扫掠柱体必须留在一格之内（见 profile）。 */
    private static final double MAX_HALF_WIDTH = 0.499;
    /** Ground sampling step along a published segment, and the depth scanned below the walking line. / 已发布路线上的地面采样步长，以及行走线以下扫描的深度。 */
    private static final double SEGMENT_STEP = 0.25;
    private static final int GROUND_SCAN_DEPTH = 3;
    /**
     * How far beyond the area a block or chunk event can still matter: sideways one column of neighbour reads plus a
     * bed foot sticking out; vertically the block under the lowest cell and the standard body's headroom over the
     * highest. / 游玩区之外的方块或区块事件仍可能有影响的距离：横向为一列邻格读取再加伸出的床脚；纵向为最低格下方的
     * 方块与最高格上方标准体型的净空。
     */
    private static final int XZ_EVENT_MARGIN = 2;
    private static final int Y_EVENT_MARGIN = 3;

    private final ServerWorld world;
    private final Box area;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;

    private final Map<Long, TaskPoint> points = new HashMap<>();
    /** Footprint position → point key, so losing either half of a bed finds the record. / 足迹位置 → 任务点键，床的任一半丢失都能找到记录。 */
    private final Map<Long, Long> footprintIndex = new HashMap<>();
    /** 4-block column bucket → point keys, so a query only ever gathers the points near the cell it walks into. / 4 格列桶 → 任务点键，查询只聚集所走入格子附近的点。 */
    private final Map<Long, List<Long>> pointBuckets = new HashMap<>();

    /** The spatial bucket of a block column: four blocks wide, so the interaction reach never crosses two buckets. / 方块列的空间桶：宽 4 格，交互距离绝不会跨过两个桶。 */
    private static long bucketKey(int bx, int bz) {
        return ((long) bx & 0x3FFFFFFFL) << 32 | ((long) bz & 0x3FFFFFFFL);
    }

    /** Lazily built walking grids, one per distinct player body. / 按玩家体型懒构建的步行网格。 */
    private final LinkedHashMap<TrainNavGrid.Body, TrainNavGrid> grids = new LinkedHashMap<>(16, 0.75F, true);

    /**
     * Plate position → the task bits it served the first time this round's cache saw it. Wathe hands out a copy of a
     * plate's item and never removes it, so what a plate was stocked with is a fixed map fact for the round; the stock
     * survives rescans and chunk reloads so nothing that changes it later can leak to far players.
     * 餐盘位置 → 本局缓存第一次见到它时它所服务任务的位集。Wathe 发出的是餐盘物品的副本且从不移除，因此餐盘的备货在
     * 本局是固定的地图事实；备货在重扫与区块重载后保留，之后任何改变它的东西都不会泄露给远处的玩家。
     */
    private final Long2IntOpenHashMap plateStock = new Long2IntOpenHashMap();
    /** Player → what they saw of live task-point state. / 玩家 → 他所看到的任务点实时状态。 */
    private final Map<UUID, Sightings> sightings = new HashMap<>();

    private final ArrayDeque<Long> scanQueue = new ArrayDeque<>();
    /**
     * Pending local task-point rescans (packed block positions) and whole-chunk rescans (packed chunk positions), in
     * arrival order. Sets, so a block flipping a thousand times while nobody navigates is still one entry, and only
     * events near the area ever land here ({@link #affects}). / 待处理的局部任务点重扫（打包方块坐标）与整区块重扫
     * （打包区块坐标），按到达顺序。用集合，即使无人导航时某个方块翻转上千次也只占一项；只有游玩区附近的事件才会进入
     * （affects）。
     */
    private final LongLinkedOpenHashSet blockUpdates = new LongLinkedOpenHashSet();
    private final LongLinkedOpenHashSet chunkUpdates = new LongLinkedOpenHashSet();
    private boolean initialScanDone;
    private int geometryRevision;

    public NavigationWorld(ServerWorld world, Box area) {
        this.world = world;
        this.area = area;
        this.minX = (int) Math.floor(area.minX);
        this.minY = Math.max(world.getBottomY(), (int) Math.floor(area.minY));
        this.minZ = (int) Math.floor(area.minZ);
        this.maxX = (int) Math.ceil(area.maxX) - 1;
        this.maxY = Math.min(world.getTopY() - 1, (int) Math.ceil(area.maxY) - 1);
        this.maxZ = (int) Math.ceil(area.maxZ) - 1;
        for (int cx = ChunkSectionPos.getSectionCoord(minX); cx <= ChunkSectionPos.getSectionCoord(maxX); cx++) {
            for (int cz = ChunkSectionPos.getSectionCoord(minZ); cz <= ChunkSectionPos.getSectionCoord(maxZ); cz++) {
                scanQueue.addLast(ChunkPos.toLong(cx, cz));
            }
        }
    }

    /** The play area this cache was built for; a different area needs a new cache. / 本缓存所针对的游玩区；游玩区变化需要新缓存。 */
    public Box area() {
        return area;
    }

    /**
     * Terrain and loading index revision: it never changes while both stay stable. Door swings are not terrain —
     * the shared grids always treat door blocks as open space, and a swing only flips per-player access, which the
     * doorway proofs of the affected routes revalidate cheaply instead of dropping any geometry.
     * 地形与加载索引版本：两者稳定时不变。门的开关不算地形——共享网格始终把门方块当作开放空间，开关只翻转按玩家的
     * 通行权限，受影响路线的门口证明会廉价重核，而不是丢弃任何几何。
     */
    public int revision() {
        return geometryRevision;
    }

    /** Whether the initial scan finished and every queued update is applied. / 初始扫描完成且所有排队更新都已应用。 */
    public boolean ready() {
        return initialScanDone && scanQueue.isEmpty() && blockUpdates.isEmpty() && chunkUpdates.isEmpty();
    }

    /**
     * One bounded batch of indexing work; true when nothing is left to do right now. Only loaded chunks are scanned;
     * a chunk that was not loaded yet is retried through {@link #invalidateChunk} when it appears.
     * 一个有界的索引工作批次；当前没有剩余工作时返回 true。只扫描已加载区块；尚未加载的区块在它出现时通过
     * {@link #invalidateChunk} 重扫。
     */
    public boolean prepare() {
        int sections = SECTIONS_PER_BATCH;
        while (sections > 0 && !scanQueue.isEmpty()) {
            long packed = scanQueue.removeFirst();
            Chunk chunk = world.getChunk(ChunkPos.getPackedX(packed), ChunkPos.getPackedZ(packed),
                    ChunkStatus.FULL, false);
            if (chunk != null) {
                sections -= scanChunk(chunk);
            }
        }
        if (scanQueue.isEmpty()) {
            initialScanDone = true;
        }
        int updates = BLOCK_UPDATES_PER_BATCH;
        while (updates > 0 && !blockUpdates.isEmpty()) {
            rescanAround(BlockPos.fromLong(blockUpdates.removeFirstLong()));
            updates--;
        }
        while (!chunkUpdates.isEmpty() && sections > 0) {
            long packed = chunkUpdates.removeFirstLong();
            Chunk chunk = world.getChunk(ChunkPos.getPackedX(packed), ChunkPos.getPackedZ(packed),
                    ChunkStatus.FULL, false);
            if (chunk != null) {
                sections -= scanChunk(chunk);
            }
        }
        return ready();
    }

    /**
     * Whether a block change at {@code pos} can touch anything this cache holds: the area grown by
     * {@link #XZ_EVENT_MARGIN} sideways (a cell's moves read the neighbouring columns; a bed's foot may stick out of
     * the area) and by {@link #yEventMargin} vertically (a cell reads the block below it and the body's height above
     * it). Events farther away — a spectator loading terrain outside the train, builders elsewhere in the world —
     * must not bump the revision, mark the cache unready or restart anybody's search.
     * pos 处的方块变化能否触及本缓存持有的任何东西：游玩区横向扩大 XZ_EVENT_MARGIN（一格的移动读取相邻列；床脚可能
     * 伸出游玩区），纵向扩大 yEventMargin（一格读取其下方方块与其上方体型高度）。更远的事件——旁观者在列车外加载地形、
     * 世界别处的建造——不得提升版本、让缓存变为未就绪或重启任何人的搜索。
     */
    public boolean affects(BlockPos pos) {
        int margin = yEventMargin();
        return pos.getX() >= minX - XZ_EVENT_MARGIN && pos.getX() <= maxX + XZ_EVENT_MARGIN
                && pos.getZ() >= minZ - XZ_EVENT_MARGIN && pos.getZ() <= maxZ + XZ_EVENT_MARGIN
                && pos.getY() >= minY - margin && pos.getY() <= maxY + margin;
    }

    /**
     * Whether a chunk's columns overlap the area grown by {@link #XZ_EVENT_MARGIN}; chunks span every height, so only
     * the horizontal extent matters. / 区块的各列是否与横向扩大 XZ_EVENT_MARGIN 的游玩区重叠；区块覆盖全部高度，因此只
     * 比较水平范围。
     */
    public boolean affectsChunk(ChunkPos pos) {
        return pos.getEndX() >= minX - XZ_EVENT_MARGIN && pos.getStartX() <= maxX + XZ_EVENT_MARGIN
                && pos.getEndZ() >= minZ - XZ_EVENT_MARGIN && pos.getStartZ() <= maxZ + XZ_EVENT_MARGIN;
    }

    /**
     * Rows above or below the area whose blocks a cell can read: three for the standard body, more when a taller
     * (scaled) body's grid is live. / 一格可能读取的、位于游玩区上下方的行数：标准体型为三，若有更高（缩放）体型的网格
     * 存活则更多。
     */
    private int yEventMargin() {
        int margin = Y_EVENT_MARGIN;
        for (TrainNavGrid.Body body : grids.keySet()) {
            margin = Math.max(margin, (int) Math.ceil(body.height()) + 1);
        }
        return margin;
    }

    /**
     * Blocks around {@code pos} changed: drop the affected geometry and queue the local task-point rescan. Merged
     * with chunk rescans when a whole chunk is pending; never rebuilds the whole map. Changes the cache cannot be
     * touched by ({@link #affects}) are ignored outright.
     * pos 附近的方块已变化：丢弃受影响的几何并排队局部任务点重扫。整个区块已在排队时会合并；绝不全图重建。本缓存不可能
     * 受其影响的变化（affects）直接忽略。
     */
    public void invalidate(BlockPos pos) {
        if (!affects(pos)) {
            return;
        }
        for (TrainNavGrid grid : grids.values()) {
            grid.invalidate(pos.getX(), pos.getY(), pos.getZ());
        }
        geometryRevision++;
        if (chunkUpdates.contains(ChunkPos.toLong(ChunkSectionPos.getSectionCoord(pos.getX()),
                ChunkSectionPos.getSectionCoord(pos.getZ())))) {
            return;
        }
        blockUpdates.add(pos.asLong());
    }

    /**
     * A chunk near the area arrived or its content was replaced: forget cached moves reading it and queue a full
     * rescan. Chunks away from the area ({@link #affectsChunk}) are ignored outright.
     * 游玩区附近的区块到达或其内容被替换：忘掉读取它的缓存移动并排队整体重扫。远离游玩区的区块（affectsChunk）直接忽略。
     */
    public void invalidateChunk(ChunkPos pos) {
        if (!affectsChunk(pos)) {
            return;
        }
        int x0 = pos.getStartX();
        int z0 = pos.getStartZ();
        for (TrainNavGrid grid : grids.values()) {
            grid.forgetMovesAround(x0, z0, x0 + 15, z0 + 15);
        }
        chunkUpdates.add(pos.toLong());
        dropPointsInChunk(pos);
        geometryRevision++;
    }

    /**
     * Re-reads the public, usability-relevant content of the task point at {@code pos} (what the platter publicly
     * offers, whether the bed is occupied) and answers whether it changed. Hidden fields — the poisoner, a scorpion
     * under a bed — never count, so poisoning a platter never re-picks anybody's target. No geometry and no stock is
     * touched: a change only matters to players within {@link #OBSERVATION_RADIUS}, which {@link #valid} and
     * {@link #observes} decide per player.
     * 重新读取 pos 处任务点公开且影响可用性的内容（餐盘公开提供什么、床是否被占用），并回答它是否变化。隐藏字段——
     * 投毒者、床下的蝎子——永远不算，因此给餐盘下毒从不会让任何人重选目标。不涉及几何，也不改备货：变化只对
     * OBSERVATION_RADIUS 以内的玩家有意义，由 valid 与 observes 按玩家判定。
     */
    public boolean refreshContents(BlockPos pos) {
        Long key = footprintIndex.get(pos.asLong());
        if (key == null) {
            return false;
        }
        TaskPoint point = points.get(key);
        if (point == null) {
            return false;
        }
        long signature = contentSignature(point.kind(), point.pos());
        if (signature == point.contentSignature()) {
            return false;
        }
        points.put(key, new TaskPoint(point.kind(), point.pos(), point.footprint(), signature, point.stock()));
        return true;
    }

    // ------------------------------------------------------------------ indexing

    /** Scans one loaded chunk section by section; returns the sections read, for budgeting. / 逐区段扫描一个已加载区块；返回读取的区段数，用于预算控制。 */
    private int scanChunk(Chunk chunk) {
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        int x0 = chunk.getPos().getStartX();
        int z0 = chunk.getPos().getStartZ();
        int read = 0;
        ChunkSection[] sections = chunk.getSectionArray();
        for (int index = 0; index < sections.length; index++) {
            int sy = chunk.sectionIndexToCoord(index);
            int y0 = ChunkSectionPos.getBlockCoord(sy);
            if (y0 > maxY || y0 + 15 < minY) {
                continue;
            }
            ChunkSection section = sections[index];
            if (section == null || section.isEmpty() || !section.hasAny(NavigationWorld::isTaskPointBlock)) {
                continue;
            }
            read++;
            for (int y = Math.max(minY, y0); y <= Math.min(maxY, y0 + 15); y++) {
                for (int z = Math.max(minZ, z0); z <= Math.min(maxZ, z0 + 15); z++) {
                    for (int x = Math.max(minX, x0); x <= Math.min(maxX, x0 + 15); x++) {
                        indexBlockAt(cursor.set(x, y, z), section.getBlockState(x & 15, y & 15, z & 15));
                    }
                }
            }
        }
        return Math.max(read, 1);
    }

    private static boolean isTaskPointBlock(BlockState state) {
        return state.isIn(BlockTags.BEDS) || singleBlockKind(state) != null;
    }

    /** The kind of a one-block task point, or null for a bed or a block that is no task point. / 单方块任务点的种类；床或非任务点为 null。 */
    private static @Nullable PointKind singleBlockKind(BlockState state) {
        if (state.getBlock() instanceof FoodPlatterBlock) {
            return PointKind.PLATTER;
        }
        if (state.getBlock() instanceof LecternBlock) {
            return PointKind.LECTERN;
        }
        if (state.getBlock() instanceof NoteBlock) {
            return PointKind.NOTE_BLOCK;
        }
        if (state.getBlock() instanceof MapToiletBlock) {
            return PointKind.TOILET;
        }
        if (state.getBlock() instanceof MountableBlock || state.getBlock() instanceof MapMountableBlock) {
            return PointKind.SEAT;
        }
        return null;
    }

    /** Indexes the block if it is a task point, normalizing beds to their head half. / 是任务点就索引该方块，床一律归一到床头半。 */
    private void indexBlockAt(BlockPos pos, BlockState state) {
        if (state.isIn(BlockTags.BEDS) && state.getBlock() instanceof BedBlock) {
            Direction facing = state.get(BedBlock.FACING);
            BlockPos head = state.get(BedBlock.PART) == BedPart.HEAD ? pos.toImmutable() : pos.offset(facing);
            BlockPos foot = state.get(BedBlock.PART) == BedPart.HEAD
                    ? pos.offset(facing.getOpposite()) : pos.toImmutable();
            long key = head.asLong();
            if (!points.containsKey(key)) {
                addPoint(new TaskPoint(PointKind.BED, head, List.of(head, foot),
                        contentSignature(PointKind.BED, head), stockOf(PointKind.BED, head)));
            }
            return;
        }
        PointKind kind = singleBlockKind(state);
        if (kind != null) {
            long key = pos.asLong();
            if (!points.containsKey(key)) {
                addPoint(new TaskPoint(kind, pos.toImmutable(), List.of(pos.toImmutable()),
                        contentSignature(kind, pos), stockOf(kind, pos)));
            }
        }
    }

    private void addPoint(TaskPoint point) {
        long key = point.pos().asLong();
        points.put(key, point);
        for (BlockPos footprint : point.footprint()) {
            footprintIndex.put(footprint.asLong(), key);
        }
        long bucket = bucketKey(point.pos().getX() >> 2, point.pos().getZ() >> 2);
        List<Long> keys = pointBuckets.computeIfAbsent(bucket, k -> new ArrayList<>());
        if (!keys.contains(key)) {
            keys.add(key);
        }
    }

    private void removePoint(long key) {
        TaskPoint point = points.remove(key);
        if (point != null) {
            for (Sightings seen : sightings.values()) {
                for (Long2LongOpenHashMap byTask : seen.unusable) {
                    if (byTask != null) {
                        byTask.remove(key);
                    }
                }
            }
            for (BlockPos footprint : point.footprint()) {
                footprintIndex.remove(footprint.asLong(), key);
            }
            long bucket = bucketKey(point.pos().getX() >> 2, point.pos().getZ() >> 2);
            List<Long> keys = pointBuckets.get(bucket);
            if (keys != null) {
                keys.remove(key);
                if (keys.isEmpty()) {
                    pointBuckets.remove(bucket);
                }
            }
        }
    }

    private void dropPointsInChunk(ChunkPos pos) {
        List<Long> doomed = new ArrayList<>();
        for (TaskPoint point : points.values()) {
            if (ChunkSectionPos.getSectionCoord(point.pos().getX()) == pos.x
                    && ChunkSectionPos.getSectionCoord(point.pos().getZ()) == pos.z) {
                doomed.add(point.pos().asLong());
            }
        }
        for (long key : doomed) {
            removePoint(key);
        }
    }

    /**
     * Rescans the 3×3×3 neighbourhood of a changed position: beds are two blocks long, so every footprint the change
     * can affect intersects it. Points whose footprint no longer exists are dropped; points still present keep their
     * record, with the content refreshed. / 重扫变化位置的 3×3×3 邻域：床有两格长，因此变化能影响的足迹都与它相交。
     * 足迹已不存在的点被移除；仍存在的点保留记录并刷新内容。
     */
    private void rescanAround(BlockPos pos) {
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        Map<Long, TaskPoint> found = new HashMap<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    if (cursor.getX() < minX || cursor.getX() > maxX || cursor.getY() < minY || cursor.getY() > maxY
                            || cursor.getZ() < minZ || cursor.getZ() > maxZ) {
                        continue;
                    }
                    if (!isColumnLoaded(cursor.getX(), cursor.getZ())) {
                        continue;
                    }
                    BlockState state = world.getBlockState(cursor);
                    if (!isTaskPointBlock(state)) {
                        continue;
                    }
                    BlockPos immutable = cursor.toImmutable();
                    if (state.isIn(BlockTags.BEDS) && state.getBlock() instanceof BedBlock) {
                        Direction facing = state.get(BedBlock.FACING);
                        BlockPos head = state.get(BedBlock.PART) == BedPart.HEAD
                                ? immutable : immutable.offset(facing);
                        long key = head.asLong();
                        if (!found.containsKey(key)) {
                            BlockPos foot = state.get(BedBlock.PART) == BedPart.HEAD
                                    ? immutable.offset(facing.getOpposite()) : immutable;
                            found.put(key, new TaskPoint(PointKind.BED, head, List.of(head, foot), 0L, 0));
                        }
                    } else {
                        PointKind kind = singleBlockKind(state);
                        if (kind != null) {
                            found.putIfAbsent(immutable.asLong(),
                                    new TaskPoint(kind, immutable, List.of(immutable), 0L, 0));
                        }
                    }
                }
            }
        }
        // Drop indexed points whose footprint intersects the scanned area but which are no longer present.
        // 移除足迹与扫描区域相交但已不存在的索引点。
        List<Long> doomed = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    long packed = BlockPos.asLong(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    Long key = footprintIndex.get(packed);
                    if (key != null && !found.containsKey(key)) {
                        doomed.add(key);
                    }
                }
            }
        }
        for (long key : doomed) {
            removePoint(key);
        }
        for (TaskPoint point : found.values()) {
            addPoint(new TaskPoint(point.kind(), point.pos(), point.footprint(),
                    contentSignature(point.kind(), point.pos()), stockOf(point.kind(), point.pos())));
        }
    }

    /**
     * The public usability signature of a task point's live state: for a bed, only whether anyone may sleep in it
     * right now (not occupied, not the grey stained variant); for a platter, which kinds of publicly visible content
     * it offers right now. The poisoner, a hidden scorpion and counts beyond usability never appear here. Live state:
     * read only for players within {@link #OBSERVATION_RADIUS} and for change detection, never for far players.
     * 任务点实时状态的公开可用性签名：床只看此刻是否有人能睡（未被占用、不是灰色污渍变体）；餐盘看它此刻公开提供
     * 哪类内容。投毒者、隐藏的蝎子以及超出可用性的数量从不出现在这里。属于实时状态：只为 OBSERVATION_RADIUS 以内的
     * 玩家与变化检测读取，绝不用于远处的玩家。
     */
    private long contentSignature(PointKind kind, BlockPos pos) {
        if (kind == PointKind.BED) {
            BlockState state = world.getBlockState(pos);
            boolean excluded = !bedServesSleep(state)
                    || state.contains(BedBlock.OCCUPIED) && state.get(BedBlock.OCCUPIED);
            return excluded ? 0L : 1L;
        }
        if (kind != PointKind.PLATTER) {
            return fixtureServes(kind, pos) ? 1L : 0L;
        }
        long signature = 0L;
        if (world.getBlockEntity(pos) instanceof BeveragePlateBlockEntity plate) {
            boolean eatable = false;
            boolean drinkable = false;
            long types = 0L;
            for (ItemStack stored : plate.getStoredItems()) {
                if (stored.isEmpty()) {
                    continue;
                }
                types ^= stored.getItem().hashCode() * 0x9E3779B97F4A7C15L;
                if (stored.getItem() instanceof CocktailItem) {
                    drinkable = true;
                } else if (completesEatTask(stored)) {
                    eatable = true;
                }
            }
            signature = types ^ (eatable ? 1L : 0L) ^ (drinkable ? 2L : 0L);
        }
        return signature;
    }

    /**
     * The task bits a point serves by fixed map facts: a bed of a sleepable kind serves SLEEP whoever lies in it; a
     * plate serves what it was stocked with the first time this round's cache saw it ({@link #plateStock}).
     * 任务点凭固定地图事实所服务任务的位集：可睡类别的床无论谁躺着都服务睡觉任务；餐盘服务本局缓存第一次见到它时的
     * 备货（plateStock）。
     */
    private int stockOf(PointKind kind, BlockPos pos) {
        if (kind == PointKind.BED) {
            return bedServesSleep(world.getBlockState(pos)) ? taskBit(PlayerMoodComponent.Task.SLEEP) : 0;
        }
        if (kind != PointKind.PLATTER) {
            // Only fixed map facts: the map's interaction blacklist and a note block's free top (map geometry, which
            // routes treat as fixed too). A lectern's book is live state: a player who never saw the lectern assumes
            // it has one. / 只用固定地图事实：地图交互黑名单与音符盒上方是否空出（地图几何，路线同样视为固定）。讲台上的书是
            // 实时状态：没见过该讲台的玩家假定它有书。
            return fixtureFixed(kind, pos) ? fixtureTasks(kind) : 0;
        }
        long key = pos.asLong();
        if (plateStock.containsKey(key)) {
            return plateStock.get(key);
        }
        int stock = 0;
        if (world.getBlockEntity(pos) instanceof BeveragePlateBlockEntity plate) {
            for (ItemStack stored : plate.getStoredItems()) {
                if (stored.getItem() instanceof CocktailItem) {
                    stock |= taskBit(PlayerMoodComponent.Task.DRINK);
                } else if (completesEatTask(stored)) {
                    stock |= taskBit(PlayerMoodComponent.Task.EAT);
                }
            }
        }
        plateStock.put(key, stock);
        return stock;
    }

    /** A bed block of a kind anyone may sleep in: every bed but the grey stained one. / 任何人都能睡的床：除灰色污渍床外的所有床。 */
    private static boolean bedServesSleep(BlockState state) {
        return state.getBlock() instanceof BedBlock
                && !(state.getBlock() instanceof SparkBedBlock bed && bed.variant() == SparkBedBlock.Variant.GREY_DIRTY);
    }

    private static int taskBit(PlayerMoodComponent.Task task) {
        return 1 << task.ordinal();
    }

    /**
     * The StarRailExpress mood tasks a fixture serves: a lectern reading, a note block playing, a toilet the toilet
     * and the chair task (it is a seat), any other seat the chair task. / 设施服务的残月理智任务：讲台读书、音符盒弹奏、
     * 马桶上厕所与坐下休息（它也是座位）、其他座位坐下休息。
     */
    private static int fixtureTasks(PointKind kind) {
        return switch (kind) {
            case LECTERN -> taskBit(ExtraMoodTasks.task(ExtraMoodTaskKind.READ_BOOK));
            case NOTE_BLOCK -> taskBit(ExtraMoodTasks.task(ExtraMoodTaskKind.NOTE_BLOCK));
            case TOILET -> taskBit(ExtraMoodTasks.task(ExtraMoodTaskKind.TOILET))
                    | taskBit(ExtraMoodTasks.task(ExtraMoodTaskKind.CHAIR));
            case SEAT -> taskBit(ExtraMoodTasks.task(ExtraMoodTaskKind.CHAIR));
            case BED, PLATTER -> 0;
        };
    }

    /**
     * The fixed part of a fixture's usability: the map's interaction blacklist does not refuse it (Wathe answers FAIL
     * to a right-click on a blacklisted block), and a note block has air above it unless its instrument needs no
     * base (vanilla's rule for sounding). / 设施可用性中固定的部分：地图交互黑名单不拒绝它（Wathe 对黑名单方块的右键回答
     * FAIL），且音符盒上方是空气，除非其乐器不依赖底座（原版的发声规则）。
     */
    private boolean fixtureFixed(PointKind kind, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        MapEnhancementsWorldComponent enhancements = MapEnhancementsWorldComponent.KEY.get(world);
        if (enhancements != null && enhancements.getInteractionBlacklistConfig() != null
                && enhancements.getInteractionBlacklistConfig().isBlacklisted(state.getBlock())) {
            return false;
        }
        return kind != PointKind.NOTE_BLOCK || state.getBlock() instanceof NoteBlock
                && (state.get(NoteBlock.INSTRUMENT).isNotBaseBlock() || world.getBlockState(pos.up()).isAir());
    }

    /**
     * Whether a fixture can be used right now, by its public block state: its fixed part, and a lectern holding a book
     * (it does not open without one). Seat occupancy is deliberately not read: sitting down and standing up change no
     * block and would wake no search, so a taken seat stays a target the player can see is taken.
     * 设施此刻按公开方块状态是否可用：固定部分，加上讲台放着书（没有书就打不开）。刻意不读座位是否有人：坐下与起身不改变
     * 任何方块，也不会唤醒搜索，因此有人的座位仍是目标，玩家能亲眼看到它被占着。
     */
    private boolean fixtureServes(PointKind kind, BlockPos pos) {
        if (!fixtureFixed(kind, pos)) {
            return false;
        }
        BlockState state = world.getBlockState(pos);
        return kind != PointKind.LECTERN || state.getBlock() instanceof LecternBlock && state.get(LecternBlock.HAS_BOOK);
    }

    /**
     * Whether feet at {@code feet} are close enough to mount a seat point the way its block checks it: Wathe's seats
     * within 1.5 blocks of the block centre, the map-content seats (toilets included) within 1.4 from the feet or one
     * block above them. Every other point needs only the interaction ray. / 位于 {@code feet} 的脚是否足够近，能按方块
     * 自身的判定坐上座位点：Wathe 座位距方块中心 1.5 格以内，地图内容座位（含马桶）从脚或脚上方一格起 1.4 格以内。其他
     * 点只需要交互射线。
     */
    private boolean mountReach(TaskPoint point, Vec3d feet) {
        if (point.kind() != PointKind.SEAT && point.kind() != PointKind.TOILET) {
            return true;
        }
        Vec3d centre = Vec3d.ofCenter(point.pos());
        BlockState state = world.getBlockState(point.pos());
        if (state.getBlock() instanceof MapMountableBlock) {
            return feet.distanceTo(centre) <= 1.4F || feet.add(0.0, 1.0, 0.0).distanceTo(centre) <= 1.4F;
        }
        return feet.distanceTo(centre) <= 1.5;
    }

    /** A standing target marks the feet cell, not a block to click. / 站位目标标记脚下位置，不是可点击的方块。 */
    public static boolean standingTask(PlayerMoodComponent.Task task) {
        ExtraMoodTaskKind kind = ExtraMoodTasks.kind(task);
        return task == PlayerMoodComponent.Task.OUTSIDE || kind == ExtraMoodTaskKind.EXERCISE
                || kind == ExtraMoodTaskKind.BATHE;
    }

    public static boolean navigable(PlayerMoodComponent.Task task) {
        ExtraMoodTaskKind kind = ExtraMoodTasks.kind(task);
        return task != PlayerMoodComponent.Task.OUTSIDE && (kind == null || kind.usesBlock || standingTask(task));
    }

    /** Test only cells the search reaches, never index every water or floor block on the map.
     * 仅检查搜索走到的格子，不为全图的水和地板建索引。 */
    private boolean standingSpot(PlayerMoodComponent.Task task, Profile profile, Vec3d standing) {
        BlockPos feet = BlockPos.ofFloored(standing);
        if (!world.isChunkLoaded(feet)) {
            return false;
        }
        if (task == PlayerMoodComponent.Task.OUTSIDE) {
            return outsideVisible(profile, standing);
        }
        if (ExtraMoodTasks.kind(task) == ExtraMoodTaskKind.EXERCISE) {
            return ExtraTrainTask.onExerciseFloor(world, feet);
        }
        var fluid = world.getFluidState(feet);
        return fluid.isIn(FluidTags.WATER) && feet.getY() + fluid.getHeight() > standing.y
                || ExtraTrainTask.underSprinkler(world, feet);
    }

    /**
     * Whether eating this stack completes Wathe's EAT task: it must be food and actually run
     * {@code PlayerEntity#eatFood} when finished — cocktails only ever complete DRINK, and the blue belladonna
     * deliberately bypasses {@code eatFood} entirely. Potions and arbitrary drinkables never count.
     * 吃下该物品是否完成 Wathe 的进食任务：必须是食物且在用完时确实执行 {@code PlayerEntity#eatFood}——鸡尾酒只完成
     * 饮用任务，蓝颠茄刻意完全绕过 eatFood。药水与任意可饮用物一律不算。
     */
    private static boolean completesEatTask(ItemStack stack) {
        if (stack.getItem() instanceof CocktailItem || stack.getItem() instanceof BlueBelladonnaItem) {
            return false;
        }
        return stack.get(DataComponentTypes.FOOD) != null;
    }

    private boolean isColumnLoaded(int x, int z) {
        return world.getChunkManager().isChunkLoaded(ChunkSectionPos.getSectionCoord(x),
                ChunkSectionPos.getSectionCoord(z));
    }

    // ------------------------------------------------------------------ players and tasks

    /**
     * The player's current unfinished navigation tasks. Food and drink stay visible until their tasks finish,
     * including while the player carries supplies. / 玩家当前未完成的导航任务；进食与饮用任务在完成前持续显示，
     * 包括玩家已携带对应物品的情况。
     */
    public static EnumSet<PlayerMoodComponent.Task> tasks(ServerPlayerEntity player) {
        EnumSet<PlayerMoodComponent.Task> result = EnumSet.noneOf(PlayerMoodComponent.Task.class);
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        if (mood == null) {
            return result;
        }
        for (Map.Entry<PlayerMoodComponent.Task, PlayerMoodComponent.TrainTask> entry : mood.tasks.entrySet()) {
            // Breathing guidance is paused. Meditation and solitude have no fixed destination.
            // 暂停室外呼吸导航；冥想和独处没有固定地点。
            if (!navigable(entry.getKey())) continue;
            PlayerMoodComponent.TrainTask task = entry.getValue();
            if (task != null && !task.isFulfilled(player)) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

    /**
     * Everything about the player that can change routes or targets: body shape and step height, the map's jump
     * permission and door access. Hidden states (poisoners, scorpions) never participate.
     * The jump permission is read so a config flip invalidates every session even though it currently changes no
     * route: player navigation never generates jump edges on any map, and the no-jump rule holds trivially.
     * 玩家身上一切可能改变路线或目标的因素：体型与台阶高度、地图跳跃许可与门权限。隐藏状态（投毒者、
     * 蝎子）从不参与。读取跳跃许可是为了让配置翻转时所有会话失效——尽管它目前不改变任何路线：玩家导航在任何地图上
     * 都不生成跳跃边，禁跳硬约束因此恒成立。
     */
    public long contextKey(ServerPlayerEntity player) {
        long bits = geometryContextKey(player);
        bits ^= NavigationDoorAccess.accessFingerprint(player, world);
        return bits;
    }

    /**
     * Only the walking-geometry part of {@link #contextKey}: body shape, step height, eye height and the map's
     * jump permission. Door access is checked separately: spending a key changes which doors the player may open
     * while the shared collision geometry stays the same. / contextKey 中仅步行几何的部分：体型、台阶高度、眼高
     * 与地图跳跃许可。门权限单独核对；花掉钥匙会改变可开的门，共享碰撞几何保持原样。
     */
    public long geometryContextKey(ServerPlayerEntity player) {
        Profile profile = profile(player);
        return Double.doubleToLongBits(profile.body().halfWidth())
                ^ Double.doubleToLongBits(profile.body().height()) * 31L
                ^ Double.doubleToLongBits(profile.body().step()) * 2971L
                ^ Double.doubleToLongBits(profile.eyeHeight()) * 7919L
                ^ (jumpAllowed() ? 0x9E3779B97F4A7C15L : 0L);
    }

    /**
     * The player's real walking body: scaled standing dimensions and the step-height attribute. The half-width is
     * clamped to {@link #MAX_HALF_WIDTH}: {@link TrainNavGrid} forgets and loads exactly one column either side of a
     * cell, which covers every move only while the swept column stays inside one block. Only a scale attribute makes a
     * player wider than a block; such a body is routed as if it were just under one block wide.
     * 玩家的真实行走体型：缩放后的站立尺寸与台阶高度属性。半宽被限制在 MAX_HALF_WIDTH 以内：TrainNavGrid 的缓存失效与
     * 加载检查恰好覆盖一格左右各一列，只有扫掠柱体不超出一格时才能涵盖所有移动。只有缩放属性会让玩家宽于一格；这样的
     * 体型按略窄于一格的宽度规划路线。
     */
    private Profile profile(ServerPlayerEntity player) {
        EntityDimensions dimensions = player.getDimensions(EntityPose.STANDING);
        double width = Math.min(Math.max(0.2, dimensions.width()), MAX_HALF_WIDTH * 2.0);
        double height = Math.max(0.2, dimensions.height());
        double step = 0.6;
        EntityAttributeInstance stepAttribute = player.getAttributeInstance(EntityAttributes.GENERIC_STEP_HEIGHT);
        if (stepAttribute != null) {
            step = Math.max(0.0, stepAttribute.getValue());
        }
        return new Profile(new TrainNavGrid.Body(width / 2.0, height, step), dimensions.eyeHeight());
    }

    private boolean jumpAllowed() {
        MapEnhancementsWorldComponent enhancements = MapEnhancementsWorldComponent.KEY.get(world);
        return enhancements == null || enhancements.getJumpConfig() == null || enhancements.getJumpConfig().allowed();
    }

    private TrainNavGrid grid(TrainNavGrid.Body body) {
        TrainNavGrid grid = grids.get(body);
        if (grid == null) {
            if (grids.size() >= MAX_BODIES) {
                var eldest = grids.entrySet().iterator();
                if (eldest.hasNext()) {
                    eldest.next();
                    eldest.remove();
                }
            }
            grid = new TrainNavGrid(new WorldNavBlocks(world), minX, minY, minZ, maxX, maxY, maxZ, body);
            grids.put(body, grid);
        }
        return grid;
    }

    // ------------------------------------------------------------------ queries and reachability

    /**
     * A graph query for one player in their current context. When {@code preferred} is non-null only that task point
     * is eligible; otherwise any valid point of the given tasks. / 一名玩家当前上下文下的图查询。preferred 非 null 时
     * 只有该任务点可选；否则为给定任务的任意有效点。
     */
    public Query query(ServerPlayerEntity player, EnumSet<PlayerMoodComponent.Task> tasks, @Nullable Goal preferred) {
        return new Query(player, tasks, preferred);
    }

    /**
     * Whether the goal is still honestly usable by this player, with no interaction ever performed: the task is
     * still open, the point still exists and still serves the task as far as this player can know (live state within
     * {@link #OBSERVATION_RADIUS}, stock and own sightings beyond it; see {@link #usableFor}), and the standing spot is
     * still a standable cell of the player's body with a clear interaction ray. A far player's goal therefore stays
     * valid when someone takes it, until they come close enough to see. / 该目标对该玩家是否仍然诚实可用（绝不试调用
     * 交互）：任务仍未完成、任务点仍存在且就这名玩家所能知道的而言仍提供该任务（OBSERVATION_RADIUS 以内看实时状态，以外看
     * 备货与自己的目击记录；见 usableFor）、站位仍是该玩家体型可站立且交互射线畅通的格子。因此远处玩家的目标被别人占用时
     * 仍然有效，直到他走近到能看见为止。
     */
    public boolean valid(ServerPlayerEntity player, Goal goal) {
        if (goal == null || !tasks(player).contains(goal.task())) {
            return false;
        }
        Profile profile = profile(player);
        TrainNavGrid grid = grid(profile.body());
        if (standingTask(goal.task())) {
            return standingSpot(goal.task(), profile, goal.standing())
                    && grid.isStandable(goal.point().getX(), goal.point().getY(), goal.point().getZ());
        }
        Long key = footprintIndex.get(goal.point().asLong());
        TaskPoint point = key == null ? null : points.get(key);
        if (point == null || !usableFor(point, goal.task(), player)) {
            return false;
        }
        if (!standableNear(grid, goal.standing()) || !mountReach(point, goal.standing())) {
            return false;
        }
        Vec3d eye = new Vec3d(goal.standing().x, goal.standing().y + profile.eyeHeight(), goal.standing().z);
        return interactionClear(player, eye, point);
    }

    /**
     * Whether the player can operate the goal right now from where they actually stand: for OUTSIDE, Wathe's sky test
     * at their real position; for a bed or platter, the point is still usable for them, their real eye is within
     * interaction reach of it and the interaction ray is clear. This replaces any pure distance threshold for the
     * final arrival state. / 玩家在当前真实位置是否已经能操作该目标：OUTSIDE 用真实位置的 Wathe 天空判定；床或餐盘
     * 要求任务点仍可用、真实眼睛在交互距离内且射线畅通。它替代最终到达状态的一切纯距离阈值。
     */
    public boolean arrived(ServerPlayerEntity player, Goal goal) {
        if (goal == null) {
            return false;
        }
        if (standingTask(goal.task())) {
            return ExtraMoodTasks.kind(goal.task()) == ExtraMoodTaskKind.BATHE
                    ? ExtraTrainTask.bathing(player)
                    : standingSpot(goal.task(), profile(player), player.getPos());
        }
        Long key = footprintIndex.get(goal.point().asLong());
        TaskPoint point = key == null ? null : points.get(key);
        if (point == null || !usableFor(point, goal.task(), player) || !mountReach(point, player.getPos())) {
            return false;
        }
        return interactionClear(player, player.getEyePos(), point);
    }

    /**
     * Whether the player's real feet position connects to a point near the published route through ordinary movement:
     * the point snaps to a standable cell, and the body can sweep there without crossing anything solid — a parallel
     * corridor one thin wall away answers false even at half a block of Euclidean distance.
     * 玩家真实脚部位置能否通过常规移动连通到发布路线附近的一点：该点先贴到可站立格，再验证身体可以不穿过任何实心
     * 扫掠过去——仅隔一道薄墙的并行走廊即使欧氏距离只有半格也回答 false。
     */
    public boolean connects(ServerPlayerEntity player, Vec3d point) {
        Profile profile = profile(player);
        TrainNavGrid grid = grid(profile.body());
        long cell = nearestStandable(grid, point);
        if (cell == Long.MIN_VALUE) {
            return false;
        }
        Long2BooleanOpenHashMap doorMemo = new Long2BooleanOpenHashMap();
        return connectsToCell(player, profile, grid, doorMemo, player.getPos(), cell);
    }

    /** The nearest standable cell to a continuous position, searching the same neighbourhood the grid's snap does. / 离连续位置最近的可站立格，搜索范围与网格 snap 相同。 */
    private long nearestStandable(TrainNavGrid grid, Vec3d pos) {
        int bx = (int) Math.floor(pos.x);
        int by = (int) Math.floor(pos.y + 0.01);
        int bz = (int) Math.floor(pos.z);
        long best = Long.MIN_VALUE;
        double bestDistance = Double.MAX_VALUE;
        int[] dys = {0, 1, -1};
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy : dys) {
                    int cx = bx + dx;
                    int cy = by + dy;
                    int cz = bz + dz;
                    if (!grid.isStandable(cx, cy, cz)) {
                        continue;
                    }
                    double ex = cx + 0.5 - pos.x;
                    double ey = grid.floor(cx, cy, cz) - pos.y;
                    double ez = cz + 0.5 - pos.z;
                    double distance = ex * ex + ey * ey + ez * ez;
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = TrainNavGrid.key(cx, cy, cz);
                    }
                }
            }
        }
        return best;
    }

    /**
     * Sweeps the player's body from their real feet position to the cell's standing point in small steps; anything
     * solid in the way (a closed door this player cannot open counts as solid, an openable one does not) breaks the
     * connection. A one-hop detour through a grid neighbour is accepted as a fallback, since a straight sweep can
     * clip a corner the player would naturally walk around in half a step.
     * 把玩家身体从真实脚部位置以小步扫掠到格子的站立点；途中任何实心（玩家打不开的门算实心，能打开的不算）都会
     * 断开连接。经过网格邻格的一跳绕行作为兜底被接受，因为直线扫掠可能蹭到玩家自然半步绕开的拐角。
     */
    private boolean connectsToCell(ServerPlayerEntity player, Profile profile, TrainNavGrid grid,
                                   Long2BooleanOpenHashMap doorMemo, Vec3d feet, long cell) {
        double floor = grid.floor(cell);
        Vec3d target = new Vec3d(TrainNavGrid.x(cell) + 0.5, floor, TrainNavGrid.z(cell) + 0.5);
        if (sweepClear(player, profile, doorMemo, feet, target)) {
            return true;
        }
        final boolean[] connected = {false};
        grid.neighbors(cell, (neighbor, cost) -> {
            if (connected[0]) {
                return;
            }
            Vec3d mid = new Vec3d(TrainNavGrid.x(neighbor) + 0.5, grid.floor(neighbor),
                    TrainNavGrid.z(neighbor) + 0.5);
            if (sweepClear(player, profile, doorMemo, feet, mid) && sweepClear(player, profile, doorMemo, mid, target)) {
                connected[0] = true;
            }
        });
        return connected[0];
    }

    /**
     * Small-step body sweep with vanilla-style step-up emulation: when the body only fits higher, it is lifted by one
     * step height like the auto-step of real walking, never more — connection is walking only, with no jumps.
     * Anything solid the lifted body still intersects breaks the connection. / 小步身体扫掠并模拟原版自动上台阶：
     * 身体只在更高处放得下时按一级台阶高度抬起，绝不更多——连通判定只有步行，没有跳跃。抬起后仍相交的任何实心都会断开连接。
     */
    private boolean sweepClear(ServerPlayerEntity player, Profile profile, Long2BooleanOpenHashMap doorMemo,
                               Vec3d from, Vec3d to) {
        double distance = from.distanceTo(to);
        int steps = Math.max(1, (int) Math.ceil(distance / 0.05));
        double stepHeight = Math.max(0.05, profile.body().step());
        double liftCap = stepHeight;
        double lift = 0.0;
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            double x = from.x + (to.x - from.x) * t;
            double y = from.y + (to.y - from.y) * t;
            double z = from.z + (to.z - from.z) * t;
            if (!bodyCollides(player, profile, doorMemo, x, y + lift, z)) {
                continue;
            }
            boolean fits = false;
            for (double raised = lift + stepHeight; raised <= liftCap + 1.0E-4; raised += stepHeight) {
                if (!bodyCollides(player, profile, doorMemo, x, y + raised, z)) {
                    lift = raised;
                    fits = true;
                    break;
                }
            }
            if (!fits) {
                return false;
            }
        }
        return true;
    }

    /** Whether the player's body box at these feet intersects anything that blocks them. / 玩家身体盒在该脚部位置是否与任何阻挡物相交。 */
    private boolean bodyCollides(ServerPlayerEntity player, Profile profile, Long2BooleanOpenHashMap doorMemo,
                                 double x, double y, double z) {
        double hw = profile.body().halfWidth();
        double minX = x - hw;
        double maxX = x + hw;
        double minY = y + 0.02;
        double maxY = y + profile.body().height();
        double minZ = z - hw;
        double maxZ = z + hw;
        int x0 = (int) Math.floor(minX);
        int x1 = (int) Math.floor(maxX - 1.0E-4);
        int y0 = (int) Math.floor(minY);
        int y1 = (int) Math.floor(maxY - 1.0E-4);
        int z0 = (int) Math.floor(minZ);
        int z1 = (int) Math.floor(maxZ - 1.0E-4);
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int bx = x0; bx <= x1; bx++) {
            for (int by = y0; by <= y1; by++) {
                for (int bz = z0; bz <= z1; bz++) {
                    if (!isColumnLoaded(bx, bz)) {
                        return true;
                    }
                    cursor.set(bx, by, bz);
                    BlockState state = world.getBlockState(cursor);
                    if (NavigationDoorAccess.isDoorAt(world, cursor, state)) {
                        if (doorSolid(player, cursor, doorMemo)) {
                            return true;
                        }
                        continue;
                    }
                    if (collides(state, cursor, minX, minY, minZ, maxX, maxY, maxZ)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** A door is solid for this player exactly when they cannot pass it. / 对这名玩家而言，门在无法穿过时即为实心。 */
    private boolean doorSolid(ServerPlayerEntity player, BlockPos pos, Long2BooleanOpenHashMap doorMemo) {
        long packed = pos.asLong();
        if (!doorMemo.containsKey(packed)) {
            doorMemo.put(packed, !NavigationDoorAccess.canPass(player, world, pos));
        }
        return doorMemo.get(packed);
    }

    private boolean collides(BlockState state, BlockPos pos, double minX, double minY, double minZ,
                             double maxX, double maxY, double maxZ) {
        VoxelShape shape = state.getCollisionShape(world, pos);
        if (shape.isEmpty()) {
            return false;
        }
        for (Box box : shape.getBoundingBoxes()) {
            if (box.minX + pos.getX() < maxX - 1.0E-4 && box.maxX + pos.getX() > minX + 1.0E-4
                    && box.minY + pos.getY() < maxY - 1.0E-4 && box.maxY + pos.getY() > minY + 1.0E-4
                    && box.minZ + pos.getZ() < maxZ - 1.0E-4 && box.maxZ + pos.getZ() > minZ + 1.0E-4) {
                return true;
            }
        }
        return false;
    }

    /** Whether the standing position lies in or beside a standable cell of this grid (half-cell corner slack). / 站立位置是否位于本网格可站立格内或紧邻（边角半格余量）。 */
    private boolean standableNear(TrainNavGrid grid, Vec3d standing) {
        int cx = (int) Math.floor(standing.x);
        int cy = (int) Math.floor(standing.y + 0.01);
        int cz = (int) Math.floor(standing.z);
        if (grid.isStandable(cx, cy, cz)) {
            return true;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (grid.isStandable(cx + dx, cy, cz + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Whether a player standing here would see the live state of a task point at {@code pos}: their eye lies within
     * {@link #OBSERVATION_RADIUS} of the block. For callers that react to a live change, so only players who could
     * see it react. / 站在此处的玩家能否看到 pos 处任务点的实时状态：其眼睛在该方块 OBSERVATION_RADIUS 以内。供对实时
     * 变化作出反应的调用方使用，使只有看得见的玩家才会反应。
     */
    public static boolean observes(ServerPlayerEntity player, BlockPos pos) {
        return player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) <= OBSERVATION_RADIUS * OBSERVATION_RADIUS;
    }

    /** {@link #observes} against any block of the point's footprint. / 对任务点足迹中任一方块做 observes 判定。 */
    private static boolean observes(ServerPlayerEntity player, TaskPoint point) {
        for (BlockPos footprint : point.footprint()) {
            if (observes(player, footprint)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a goal point offers this task to this player, judged only by what the player can know. Within
     * {@link #OBSERVATION_RADIUS} the live state decides, and what the player saw is remembered; farther away the
     * point's stock decides, unless the player saw it unusable within the last {@link #SIGHTING_MEMORY_TICKS}. Used by
     * every choice and revalidation of a target ({@link #valid}, {@link #arrived}, the query's goal test), so no path
     * reads a far bed's occupant or a far plate's current contents.
     * 任务点是否向这名玩家提供该任务，只按玩家能知道的判断。在 OBSERVATION_RADIUS 以内由实时状态决定，并记住玩家看到的
     * 情况；更远处由该点的备货决定，除非玩家在最近 SIGHTING_MEMORY_TICKS 内看到它不可用。目标的每次选择与重核（valid、
     * arrived、查询的目标判定）都经过这里，因此没有任何路径会读取远处床上的人或远处餐盘的当前内容。
     */
    private boolean usableFor(TaskPoint point, PlayerMoodComponent.Task task, ServerPlayerEntity player) {
        long key = point.pos().asLong();
        long now = world.getServer().getTicks();
        Sightings seen = sightings.get(player.getUuid());
        if (observes(player, point)) {
            boolean usable = usableNow(point, task);
            if (!usable) {
                if (seen == null) {
                    seen = new Sightings();
                    sightings.put(player.getUuid(), seen);
                }
                seen.of(task).put(key, now);
            } else if (seen != null) {
                seen.of(task).remove(key);
            }
            return usable;
        }
        if ((point.stock() & taskBit(task)) == 0) {
            return false;
        }
        if (seen != null) {
            Long2LongOpenHashMap byTask = seen.of(task);
            if (byTask.containsKey(key)) {
                if (now - byTask.get(key) < SIGHTING_MEMORY_TICKS) {
                    return false;
                }
                byTask.remove(key);
            }
        }
        return true;
    }

    /**
     * The live answer, for a player who can see the point: the bed is a sleepable kind and nobody lies in it; the
     * plate holds something completing the unfinished task, including a kind the player already carries.
     * 实时答案，供看得见该点的玩家使用：床是可睡类别且无人躺着；餐盘放着可完成未完成任务的物品，
     * 包括玩家已经携带的同类物品。
     */
    private boolean usableNow(TaskPoint point, PlayerMoodComponent.Task task) {
        if (point.kind() == PointKind.BED) {
            return task == PlayerMoodComponent.Task.SLEEP && contentSignature(point.kind(), point.pos()) != 0L;
        }
        if (point.kind() != PointKind.PLATTER) {
            return (fixtureTasks(point.kind()) & taskBit(task)) != 0 && fixtureServes(point.kind(), point.pos());
        }
        if (world.getBlockEntity(point.pos()) instanceof BeveragePlateBlockEntity plate) {
            for (ItemStack stored : plate.getStoredItems()) {
                if (stored.isEmpty()) {
                    continue;
                }
                if (task == PlayerMoodComponent.Task.DRINK && stored.getItem() instanceof CocktailItem) {
                    return true;
                }
                if (task == PlayerMoodComponent.Task.EAT && completesEatTask(stored)) {
                    return true;
                }
            }
        }
        return false;
    }

    // NaN passes a rejection-only distance check and can leave vanilla ray traversal advancing along Z forever.
    // NaN 会绕过仅排除超距的判断，可能导致原版射线沿 Z 轴无限步进。
    static boolean withinInteractionReach(Vec3d eye, Vec3d target) {
        double squared = eye.squaredDistanceTo(target);
        return Double.isFinite(squared) && squared <= REACH * REACH;
    }

    /**
     * Whether the interaction ray from an eye position to the task point is clear: within the use reach, hitting the
     * point's own blocks or nothing at all. / 眼睛位置到任务点的交互射线是否畅通：在触及距离内，命中任务点自身的方块
     * 或什么都没有命中。
     */
    private boolean interactionClear(ServerPlayerEntity player, Vec3d eye, TaskPoint point) {
        Vec3d target = Vec3d.ofCenter(point.pos());
        if (!withinInteractionReach(eye, target)) {
            return false;
        }
        BlockHitResult hit = world.raycast(new RaycastContext(eye, target,
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, ShapeContext.of(player)));
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        for (BlockPos footprint : point.footprint()) {
            if (footprint.equals(hit.getBlockPos())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Wathe's exact sky test ({@code Wathe#isSkyVisibleAdjacent}) replicated for a standing position: the four
     * diagonal neighbours of the eye block, and a doorway at the eye position itself never counts.
     * 按站立位置复刻 Wathe 的天空判定（Wathe.isSkyVisibleAdjacent）：眼部方块的四个对角邻格，且眼部本身处于
     * 门口时不算。
     */
    private boolean outsideVisible(Profile profile, Vec3d feet) {
        BlockPos eyePos = BlockPos.ofFloored(feet.x, feet.y + profile.eyeHeight(), feet.z);
        if (world.getBlockState(eyePos).getBlock() instanceof DoorPartBlock) {
            return false;
        }
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 1; dz += 2) {
                cursor.set(eyePos.getX() + dx, eyePos.getY(), eyePos.getZ() + dz);
                if (world.isSkyVisible(cursor)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ the graph query

    /**
     * One player's search graph: the shared walkable geometry gated by this player's door access, with the eligible
     * goals checked lazily at visited cells and the limited door openings counted against the player's key budget.
     * A query is cheap and short-lived; callers release it once the route is sampled.
     * 一名玩家的搜索图：共享可行走几何加上按该玩家判定的门，目标随访问格惰性判定，受限开门计入该玩家的钥匙预算。
     * 查询廉价且短命；路线采样完成后调用方即释放。
     *
     * <p>Node keys are opaque synthetic ids for the search states (physical cell, room entries spent, train entries
     * spent): identical states share one id so Dijkstra's bookkeeping stays exact, and Pareto-dominated labels are
     * discarded in {@link #settle} before they can become a goal. A one-point spare key therefore never plans a route
     * through two locked room doors, and one key fish never opens a whole corridor. Entering a canonical doorway —
     * a double door counts once, however the path crosses its leaves — charges once; moving inside it or leaving it
     * charges nothing, and re-entering pays again exactly like the real openings would.
     * 节点键是搜索状态（物理格、已花房门次数、已花列车门次数）的不透明合成 id：相同状态共享一个 id，Dijkstra 记账保持
     * 精确；被 Pareto 支配的标签在 {@link #settle} 中于成为目标之前被丢弃。因此只剩 1 点的备用钥匙绝不会规划穿过两扇
     * 上锁房门的路线，一条钥匙鱼也绝不会打开整条走廊。进入一个规范门口——双开门只算一道，无论路径跨过哪扇门扇——计费
     * 一次；在门口内移动或离开不计费，再次进入则按真实开门一样重新付费。</p>
     */
    public final class Query implements NavigationSearch.Graph {
        /** A settled label of one cell, for Pareto dominance: strictly worse distance at no smaller cost is dead. / 一格的已定居标签，用于 Pareto 支配：距离不更短且花费不更少的标签即死。 */
        private record Label(double distance, int rooms, int trains) {
        }

        /** One search state: where the body stands and what the route so far would have to pay. / 一个搜索状态：身体站在哪一格，以及路线至此必须支付什么。 */
        private record NodeState(long cell, int rooms, int trains) {
        }

        /** What crossing one move costs in limited openings; zero-cost moves are the common case. / 穿越一次移动在受限开门上的花费；零花费是常见情形。 */
        private record DoorCost(int rooms, int trains) {
        }

        /** Memo marker of a move a door blocks; never returned. / 被门阻挡的移动在记忆表中的标记；从不返回。 */
        private static final DoorCost BLOCKED = new DoorCost(-1, -1);
        /** Moves reach at most one block on each axis: 3 × 3 × 3 offsets. / 移动在每个轴上最多跨一格：3 × 3 × 3 种偏移。 */
        private static final int MOVE_SLOTS = 27;

        private final ServerPlayerEntity player;
        private final Profile profile;
        private final TrainNavGrid grid;
        private final EnumSet<PlayerMoodComponent.Task> standingTasks;
        private final NavigationKeyBudget budget;
        /** Tasks requiring an interaction point; standing tasks are resolved at the cell itself.
         * 需要交互点的任务；站位任务直接在格子上判定。 */
        private final EnumSet<PlayerMoodComponent.Task> wanted;
        /** The pinned point and task in fixed-target mode, nulls in nearest-goal mode. / 定点模式下钉住的点与任务；最近目标模式下为 null。 */
        private final @Nullable BlockPos preferredPoint;
        private final @Nullable PlayerMoodComponent.Task preferredTask;
        /** Cell → lazily resolved goal or null, shared across every resource state of the cell. / 格子 → 惰性解析的目标或 null，在该格的所有资源状态间共享。 */
        private final Long2ObjectOpenHashMap<Goal> goalCache = new Long2ObjectOpenHashMap<>();
        private final Long2BooleanOpenHashMap doorMemo = new Long2BooleanOpenHashMap();
        private final Long2ObjectOpenHashMap<List<Vec3d>> segmentMemo = new Long2ObjectOpenHashMap<>();
        /** State → opaque node id; identical states share one id so the search dedupes them itself. / 状态 → 不透明节点 id；相同状态共享一个 id，搜索自身完成去重。 */
        private final Map<NodeState, Long> stateIds = new HashMap<>();
        /** Node id → state, so position/segment/isGoal can resolve the opaque keys the controller holds. / 节点 id → 状态，供 position/segment/isGoal 解析控制器持有的不透明键。 */
        private final Long2ObjectOpenHashMap<NodeState> states = new Long2ObjectOpenHashMap<>();
        /** Leaf position → Passage ordinal + 1; 0 means unqueried. / 门扇位置 → 通行等级序号 + 1；0 表示尚未查询。 */
        private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap passageMemo =
                new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        /** Leaf position → canonical doorway id. / 门扇位置 → 规范门口 id。 */
        private final it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap doorwayMemo =
                new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap();
        /** Cell → doorway id of the doorway the cell stands in; containsKey distinguishes unqueried from none. / 格子 → 该格站立所处门口的 id；containsKey 区分未查询与不在门口。 */
        private final it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap insideMemo =
                new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap();
        /** Cell → settled labels, for dominance pruning. / 格子 → 已定居标签，用于支配剪枝。 */
        private final Long2ObjectOpenHashMap<List<Label>> settledLabels = new Long2ObjectOpenHashMap<>();
        /**
         * Source cell → the limited-opening cost of each move out of it, indexed by {@link #moveSlot} (null: not yet
         * computed; {@link #BLOCKED}: a door the player cannot pass), valid within one query's consistent world.
         * Keyed exactly: a move is a source cell plus a one-block offset, so no two edges can ever share an entry.
         * 源格 → 从它出发的每次移动的受限开门花费，按 moveSlot 索引（null：尚未计算；BLOCKED：玩家无法穿过的门），在一个
         * 查询的一致世界内有效。键是精确的：一次移动就是源格加一格以内的偏移，任何两条边都不可能共用一项。
         */
        private final Long2ObjectOpenHashMap<DoorCost[]> edgeCosts = new Long2ObjectOpenHashMap<>();
        /** Directed node edge → canonical doorway representatives its body sweep overlaps. / 有向节点边 → 其身体扫掠重叠的规范门口代表位置。 */
        private final Long2ObjectOpenHashMap<List<BlockPos>> edgeDoorways = new Long2ObjectOpenHashMap<>();
        /** Directed node edge → exact leaf positions its body sweep overlaps. / 有向节点边 → 其身体扫掠重叠的真实门扇位置。 */
        private final Long2ObjectOpenHashMap<List<BlockPos>> edgeLeaves = new Long2ObjectOpenHashMap<>();
        private long nextNodeId = 1L;
        private final long start;
        private Goal matched;

        Query(ServerPlayerEntity player, EnumSet<PlayerMoodComponent.Task> tasks, @Nullable Goal preferred) {
            this.player = player;
            this.profile = NavigationWorld.this.profile(player);
            this.grid = NavigationWorld.this.grid(profile.body());
            this.budget = NavigationKeyBudget.of(player);
            this.wanted = preferred == null ? tasks.clone() : EnumSet.of(preferred.task());
            this.standingTasks = wanted.clone();
            standingTasks.removeIf(task -> !standingTask(task));
            wanted.removeAll(standingTasks);
            this.preferredPoint = preferred == null ? null : preferred.point();
            this.preferredTask = preferred == null ? null : preferred.task();
            long startCell = findStart(player);
            this.start = startCell == Long.MIN_VALUE ? Long.MIN_VALUE
                    : nodeId(new NodeState(startCell, 0, 0));
            // Standing cells, interaction rays and per-point usability deliberately stay unresolved here: they are
            // answered lazily in isGoal, only for cells the search actually pops. A constructor that pre-resolved
            // every point on the map would blow the shared tick budget for a crowd of parallel queries.
            // 站立格、交互射线与逐点可用性刻意不在此解析：它们在 isGoal 中惰性求值，只对搜索真正弹出的格子。若构造器
            // 预解析全图每个点，大量并发查询会瞬间击穿共享 tick 预算。
        }

        /**
         * The opaque id of a state, minting it on first sight. Ids are sequential from 1 and stay below 2^32, which
         * makes {@link #nodeEdgeKey} exact. / 状态的不透明 id，首次见到时铸造。id 从 1 起顺序递增且保持在 2^32 以下，
         * 这使 nodeEdgeKey 是精确的。
         */
        private long nodeId(NodeState state) {
            Long existing = stateIds.get(state);
            if (existing != null) {
                return existing;
            }
            if (nextNodeId > 0xFFFFFFFFL) {
                throw new IllegalStateException("Navigation query minted too many states");
            }
            long id = nextNodeId++;
            stateIds.put(state, id);
            states.put(id, state);
            return id;
        }

        /** The state behind an opaque node id; keys minted by this query always resolve. / 不透明节点 id 背后的状态；本查询铸造的键总能解析。 */
        private @Nullable NodeState stateOf(long node) {
            return states.get(node);
        }

        /**
         * The honest goal of one physical cell, resolved lazily and cached per cell for every later resource state:
         * a usable fixture within reach or a task done by standing here. / 同一格的各资源状态共用结果：触手可及的设施或
         * 在此站立即可进行的任务。每个格子只在搜索真正走到时检查一次。
         */
        private @Nullable Goal goalAt(long cell) {
            if (goalCache.containsKey(cell)) {
                return goalCache.get(cell);
            }
            Goal found = null;
            if (!wanted.isEmpty()) {
                for (TaskPoint point : pointsNear(cell)) {
                    found = resolvePointGoal(point, cell);
                    if (found != null) {
                        break;
                    }
                }
            }
            if (found == null && !standingTasks.isEmpty()) {
                BlockPos pos = new BlockPos(TrainNavGrid.x(cell), TrainNavGrid.y(cell), TrainNavGrid.z(cell));
                if (preferredPoint == null || preferredPoint.equals(pos)) {
                    Vec3d standing = positionOfCell(cell);
                    for (PlayerMoodComponent.Task task : standingTasks) {
                        if (standingSpot(task, profile, standing)) {
                            found = new Goal(task, pos, standing);
                            break;
                        }
                    }
                }
            }
            goalCache.put(cell, found);
            return found;
        }

        /**
         * Wanted task points whose interaction reach can include this cell: everything in the shared 4-block spatial
         * buckets the 8-block neighbourhood touches. When a point is pinned, only that one counts.
         * 交互距离可能覆盖本格的被需要任务点：8 格邻域触及的共享 4 格空间桶中的全部。定点查询时只有那一个点算数。
         */
        private List<TaskPoint> pointsNear(long cell) {
            List<TaskPoint> near = new ArrayList<>();
            int cx = TrainNavGrid.x(cell);
            int cz = TrainNavGrid.z(cell);
            if (preferredPoint != null) {
                TaskPoint point = pointAt(preferredPoint);
                if (point != null) {
                    near.add(point);
                }
                return near;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    long bucket = bucketKey((cx >> 2) + dx, (cz >> 2) + dz);
                    List<Long> keys = pointBuckets.get(bucket);
                    if (keys == null) {
                        continue;
                    }
                    for (long key : keys) {
                        TaskPoint point = points.get(key);
                        if (point != null && wantedFor(point.kind()) != null) {
                            near.add(point);
                        }
                    }
                }
            }
            return near;
        }

        /** The wanted task this point kind can serve, or null when the player needs nothing of it. / 该类任务点能服务的被需要任务；玩家不需要它提供的一切时为 null。 */
        private @Nullable PlayerMoodComponent.Task wantedFor(PointKind kind) {
            if (kind == PointKind.BED) {
                return wanted.contains(PlayerMoodComponent.Task.SLEEP) ? PlayerMoodComponent.Task.SLEEP : null;
            }
            if (kind != PointKind.PLATTER) {
                int served = fixtureTasks(kind);
                for (PlayerMoodComponent.Task task : wanted) {
                    if ((served & taskBit(task)) != 0) {
                        return task;
                    }
                }
                return null;
            }
            return wanted.contains(PlayerMoodComponent.Task.EAT) || wanted.contains(PlayerMoodComponent.Task.DRINK)
                    ? PlayerMoodComponent.Task.EAT : null;
        }

        /** The indexed point behind a footprint position. / 足迹位置背后的索引点。 */
        private @Nullable TaskPoint pointAt(BlockPos pos) {
            Long key = footprintIndex.get(pos.asLong());
            return key == null ? null : points.get(key);
        }

        /**
         * Whether this exact cell is an honest interaction spot of the point for a wanted task: the point offers the
         * task to this player, and standing in this cell the interaction ray reaches the point. Only the cell the
         * search actually popped is ever tested — one ray per cell per point at most — so goal judgement can never
         * blow the tick budget no matter how large the map is. The pure distance test runs first: most points the
         * buckets gather are out of reach of this cell, and rejecting them must not cost a block-entity read and an
         * inventory scan each. / 本格是否为该点对某个被需要任务的诚实交互点：该点确实向这名玩家提供此任务，且站在
         * 这格时交互射线能够到该点。只有搜索真正弹出的格子才会被测试——每格每点最多一条射线——因此无论地图多大，目标
         * 判定绝不会击穿 tick 预算。纯距离测试最先执行：空间桶聚集的大多数点都在本格触及范围之外，拒绝它们不应各自
         * 付出一次方块实体读取与一次背包扫描。
         */
        private @Nullable Goal resolvePointGoal(TaskPoint point, long cell) {
            Vec3d standing = positionOfCell(cell);
            Vec3d eye = new Vec3d(standing.x, standing.y + profile.eyeHeight(), standing.z);
            if (!withinInteractionReach(eye, Vec3d.ofCenter(point.pos())) || !mountReach(point, standing)) {
                return null;
            }
            PlayerMoodComponent.Task task;
            if (preferredPoint != null) {
                task = preferredTask;
            } else if (point.kind() == PointKind.BED) {
                task = wanted.contains(PlayerMoodComponent.Task.SLEEP) ? PlayerMoodComponent.Task.SLEEP : null;
            } else if (point.kind() == PointKind.PLATTER) {
                task = resolvePlatterTask(point);
            } else {
                task = resolveFixtureTask(point);
            }
            if (task == null || !usableFor(point, task, player)) {
                return null;
            }
            if (!interactionClear(player, eye, point)) {
                return null;
            }
            return new Goal(task, point.pos(), standing);
        }

        /**
         * The first wanted task a fixture honestly offers this player, in Wathe's enum order (a toilet answers the
         * toilet task before the chair task). / 设施向这名玩家诚实提供的第一个被需要任务，按 Wathe 枚举顺序（马桶先答
         * 上厕所，再答坐下休息）。
         */
        private @Nullable PlayerMoodComponent.Task resolveFixtureTask(TaskPoint point) {
            int served = fixtureTasks(point.kind());
            for (PlayerMoodComponent.Task task : wanted) {
                if ((served & taskBit(task)) != 0 && usableFor(point, task, player)) {
                    return task;
                }
            }
            return null;
        }

        /** The first wanted task a platter honestly offers this player: EAT wins ties because hunger drains first. / 餐盘向这名玩家诚实提供的第一个被需要任务：平局时进食优先，因为饥饿先消耗。 */
        private @Nullable PlayerMoodComponent.Task resolvePlatterTask(TaskPoint point) {
            if (wanted.contains(PlayerMoodComponent.Task.EAT) && usableFor(point, PlayerMoodComponent.Task.EAT, player)) {
                return PlayerMoodComponent.Task.EAT;
            }
            if (wanted.contains(PlayerMoodComponent.Task.DRINK)
                    && usableFor(point, PlayerMoodComponent.Task.DRINK, player)) {
                return PlayerMoodComponent.Task.DRINK;
            }
            return null;
        }

        /**
         * The start cell: the nearest standable cell the player's real feet position can actually slide into without
         * crossing anything solid — never through a thin wall the snap happened to reach across. When no candidate
         * connects there is no legal start, and the search simply never begins.
         * 起点格：玩家真实脚部位置无需穿过任何实心就能滑入的最近可站立格——绝不穿过 snap 恰好够到的薄墙。没有任何
         * 候选能连通时就没有合法起点，搜索也就不会开始。
         *
         * <p>This runs inside one scheduler work unit and again on every re-queue, so it is bounded: only the
         * {@link #START_CANDIDATES} nearest standable cells are tried, each with one straight body sweep and no
         * neighbour detour. The feet almost always stand in or right beside the nearest cell, where a straight slide
         * is clear. With no clear slide the query reports no start, and the service tries again once the player has
         * moved or the world changed.
         * 它在一个调度工作单元内执行，且每次重新排队都会再执行，因此有界：只尝试最近的 START_CANDIDATES 个可站立格，
         * 每个只做一次直线身体扫掠，不绕经邻格。脚几乎总是站在最近格之内或紧邻处，直线滑入畅通。没有畅通的滑入时查询
         * 报告无起点，服务会在玩家移动或世界变化后再试。</p>
         */
        private long findStart(ServerPlayerEntity player) {
            Vec3d feet = player.getPos();
            int bx = (int) Math.floor(feet.x);
            int by = (int) Math.floor(feet.y + 0.01);
            int bz = (int) Math.floor(feet.z);
            List<Long> candidates = new ArrayList<>();
            Map<Long, Double> distances = new HashMap<>();
            int[] dys = {0, 1, -1};
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy : dys) {
                        int cx = bx + dx;
                        int cy = by + dy;
                        int cz = bz + dz;
                        if (!grid.isStandable(cx, cy, cz)) {
                            continue;
                        }
                        long cell = TrainNavGrid.key(cx, cy, cz);
                        double ex = cx + 0.5 - feet.x;
                        double ey = grid.floor(cx, cy, cz) - feet.y;
                        double ez = cz + 0.5 - feet.z;
                        candidates.add(cell);
                        distances.put(cell, ex * ex + ey * ey + ez * ez);
                    }
                }
            }
            candidates.sort((a, b) -> Double.compare(distances.get(a), distances.get(b)));
            for (int i = 0; i < Math.min(START_CANDIDATES, candidates.size()); i++) {
                long cell = candidates.get(i);
                Vec3d target = new Vec3d(TrainNavGrid.x(cell) + 0.5, grid.floor(cell), TrainNavGrid.z(cell) + 0.5);
                if (sweepClear(player, profile, doorMemo, feet, target)) {
                    return cell;
                }
            }
            return Long.MIN_VALUE;
        }

        // ------------------------------------------------------------ NavigationSearch.Graph

        /** The opaque id of the start state, or {@link Long#MIN_VALUE} when no legal start exists. / 起点状态的不透明 id，没有合法起点时为 Long.MIN_VALUE。 */
        public long start() {
            return start;
        }



        /** The matched goal, only meaningful after {@link #isGoal} answered true for the current node. / 匹配到的目标，仅在 isGoal 对当前节点回答 true 后有意义。 */
        public Goal goal() {
            return matched;
        }

        /** The standing position of the cell a node stands in: centre at real foot height. / 节点所在格的站立位置：中心点、真实脚高。 */
        public Vec3d position(long node) {
            NodeState state = stateOf(node);
            return positionOfCell(state == null ? node : state.cell());
        }

        /** The standing position of a physical cell. / 物理格的站立位置。 */
        private Vec3d positionOfCell(long cell) {
            return new Vec3d(TrainNavGrid.x(cell) + 0.5, grid.floor(cell), TrainNavGrid.z(cell) + 0.5);
        }

        @Override
        public boolean isGoal(long node) {
            NodeState state = stateOf(node);
            if (state == null) {
                return false;
            }
            // A queued cell can lose its floor between ticks, even if it already has a cached goal.
            // 排队中的格子即使已有缓存目标，也可能在两刻之间失去支撑。
            long cell = state.cell();
            matched = Double.isFinite(grid.floor(cell)) ? goalAt(cell) : null;
            return matched != null;
        }

        /**
         * Pareto dominance pruning over the settled labels of this node's cell: a label that reached the same cell
         * no slower while spending no more of either limited opening makes this one useless — everything the dominated
         * label could still do, the dominating one does cheaper and no poorer. Dominance compares the physical cell
         * only, because which doorway a cell stands in is a function of the cell itself. Returning false discards the
         * label before it can become a goal or spread its cost further; a start node whose own cell no other label
         * ever settled survives trivially.
         * 对该节点所在格的已定居标签做 Pareto 支配剪枝：某个标签以不更慢的速度到达同一格、且两种受限开门花费都不更多，
         * 则本标签无用——被支配标签还能做的一切，支配标签都更便宜且花费不更高。支配只比较物理格，因为一格站在哪个门口
         * 内是格子自身的函数。返回 false 在标签成为目标或扩散其花费之前丢弃它；起点这种从未有同格标签定居过的节点平凡存活。
         */
        @Override
        public boolean settle(long node, double distance) {
            NodeState state = stateOf(node);
            if (state == null) {
                return false;
            }
            if (!budget.canAfford(state.rooms(), state.trains())) {
                return false;
            }
            List<Label> labels = settledLabels.get(state.cell());
            if (labels != null) {
                for (Label label : labels) {
                    if (label.distance() <= distance && label.rooms() <= state.rooms()
                            && label.trains() <= state.trains()) {

                        return false;
                    }
                }
            }
            if (labels == null) {
                labels = new ArrayList<>();
                settledLabels.put(state.cell(), labels);
            }
            labels.add(new Label(distance, state.rooms(), state.trains()));
            return true;
        }

        /** A change outside every explored step cannot break a secondary route. The goal is checked separately.
         * 已探索步幅以外的变化不会破坏次要路线，目标本身另行复核。 */
        boolean exploredNear(BlockPos pos) {
            int vertical = yEventMargin();
            for (int x = pos.getX() - XZ_EVENT_MARGIN; x <= pos.getX() + XZ_EVENT_MARGIN; x++) {
                for (int z = pos.getZ() - XZ_EVENT_MARGIN; z <= pos.getZ() + XZ_EVENT_MARGIN; z++) {
                    for (int y = pos.getY() - vertical; y <= pos.getY() + vertical; y++) {
                        if (settledLabels.containsKey(TrainNavGrid.key(x, y, z))) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        @Override
        public boolean expand(long node, NavigationSearch.EdgeVisitor sink) {
            NodeState state = stateOf(node);
            if (state == null) {
                return true;
            }
            long cell = state.cell();
            boolean complete = aroundLoadedInArea(cell);

            grid.neighbors(cell, (destination, cost) -> {
                DoorCost doorCost = doorCost(cell, destination);
                if (doorCost == null) {
                    // A door this player cannot open intersects the swept body; the move does not exist.
                    // 玩家打不开的门与扫掠体相交；这次移动不存在。

                    return;
                }


                int rooms = state.rooms() + doorCost.rooms();
                int trains = state.trains() + doorCost.trains();
                if (!budget.canAfford(rooms, trains)) {
                    // The keys and fish honestly cannot pay for this many limited openings; walking there would end
                    // at a locked door no matter what. / 钥匙与鱼确实付不起这么多次受限开门；无论怎样走都会止步于一扇
                    // 上锁的门前。
                    return;
                }

                sink.accept(nodeId(new NodeState(destination, rooms, trains)), cost);
            });
            return complete;
        }

        /**
         * Whether every column this cell's moves can read is loaded, counting only columns inside the area: cells
         * outside it are never standable and no move inside reads them, so an unloaded chunk just past the edge must
         * not hold a goal back as "waiting for terrain" forever. The grid's own {@link TrainNavGrid#allAroundLoaded}
         * also counts those outer columns and stays as it is, since it only decides what the grid may cache.
         * 本格的移动可能读取的各列是否都已加载，只计游玩区内的列：区外的格子永远不可站立，区内的移动也从不读取它们，
         * 因此紧贴边缘之外的未加载区块不得让目标永远停在"等待地形"。网格自身的 allAroundLoaded 也计入这些外侧列且保持
         * 不变，因为它只决定网格可以缓存什么。
         */
        private boolean aroundLoadedInArea(long cell) {
            int cx = TrainNavGrid.x(cell);
            int cz = TrainNavGrid.z(cell);
            for (int x = Math.max(minX, cx - 1); x <= Math.min(maxX, cx + 1); x++) {
                for (int z = Math.max(minZ, cz - 1); z <= Math.min(maxZ, cz + 1); z++) {
                    if (!isColumnLoaded(x, z)) {
                        return false;
                    }
                }
            }
            return true;
        }

        /**
         * The limited-opening cost of one move, or null when a door the player cannot pass intersects the swept
         * body. The door positions are the exact blocks the move's sweep volume overlaps — the same volume the
         * grid's collision test uses — so a door merely adjacent to the corridor never blocks it. Entering a
         * canonical doorway charges once (a double door is one doorway wherever the path crosses it); moving inside
         * the doorway or leaving it charges nothing. / 一次移动的受限开门花费；玩家无法穿过的门与扫掠体相交时为 null。
         * 门位置取移动扫掠体实际覆盖的方块——与网格碰撞测试使用的是同一个体——因此仅仅挨着过道的门从不会挡住它。进入一个
         * 规范门口计费一次（双开门是一道门，无论路径跨过哪扇门扇）；在门口内移动或离开门口不计费。
         */
        private @Nullable DoorCost doorCost(long from, long to) {
            int slot = moveSlot(from, to);
            if (slot < 0) {
                return computeDoorCost(from, to);
            }
            DoorCost[] costs = edgeCosts.get(from);
            if (costs == null) {
                costs = new DoorCost[MOVE_SLOTS];
                edgeCosts.put(from, costs);
            }
            DoorCost cost = costs[slot];
            if (cost == null) {
                DoorCost computed = computeDoorCost(from, to);
                cost = computed == null ? BLOCKED : computed;
                costs[slot] = cost;
            }
            return cost == BLOCKED ? null : cost;
        }

        /**
         * The index of the offset from {@code from} to {@code to} among the 27 one-block moves, or -1 when the cells
         * are farther apart (never produced by the grid; computed without a memo then). / from 到 to 的偏移在 27 种
         * 一格移动中的序号；两格相距更远时为 -1（网格从不产生；此时不经记忆直接计算）。
         */
        private static int moveSlot(long from, long to) {
            int dx = TrainNavGrid.x(to) - TrainNavGrid.x(from);
            int dy = TrainNavGrid.y(to) - TrainNavGrid.y(from);
            int dz = TrainNavGrid.z(to) - TrainNavGrid.z(from);
            if (Math.abs(dx) > 1 || Math.abs(dy) > 1 || Math.abs(dz) > 1) {
                return -1;
            }
            return (dx + 1) * 9 + (dy + 1) * 3 + dz + 1;
        }

        /**
         * Exact key of a directed node edge: node ids are minted sequentially below 2^32 ({@link #nodeId}), so the
         * two halves never overlap. / 有向节点边的精确键：节点 id 顺序铸造且小于 2^32（nodeId），两半永不重叠。
         */
        private static long nodeEdgeKey(long fromNode, long toNode) {
            return fromNode << 32 | toNode & 0xFFFFFFFFL;
        }

        /** The directed-edge cost computation behind the memo. / 记忆化背后的有向边代价计算。 */
        private @Nullable DoorCost computeDoorCost(long from, long to) {
            long inside = insideDoorway(from);
            it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap charges = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
            boolean[] blocked = {false};
            sweepDoorLeaves(from, to, (cursor, leafState) -> {
                NavigationDoorAccess.Passage tier = passage(cursor, leafState);
                if (tier == NavigationDoorAccess.Passage.IMPASSABLE) {
                    blocked[0] = true;
                    return false;
                }
                if (tier == NavigationDoorAccess.Passage.FREE) {
                    return true;
                }
                long doorway = doorwayId(cursor, leafState);
                if (doorway == inside) {
                    // Moving out of a doorway the route already entered: paid for at the entry.
                    // 离开已经进入的门口：进入时已经付过费。
                    return true;
                }
                // Train openings are the scarce ones; a doorway never costs both kinds. / 列车开门更稀缺；
                // 一道门绝不会两种都计。
                int rank = tier == NavigationDoorAccess.Passage.TRAIN ? 2 : 1;
                charges.merge(doorway, rank, Math::max);
                return true;
            });
            if (blocked[0]) {
                return null;
            }
            int rooms = 0;
            int trains = 0;
            for (int rank : charges.values()) {
                if (rank == 2) {
                    trains++;
                } else {
                    rooms++;
                }
            }
            return new DoorCost(rooms, trains);
        }

        /**
         * Visits every door leaf the directed move's swept body volume overlaps: the exact blocks of the same
         * volume the grid's collision test uses, so a door merely adjacent to the corridor never blocks it. The
         * cursor is mutable and only valid inside the callback; returning false aborts the sweep early. Ladder
         * moves share their column and a door's thin panel never intersects them; unresolved floors sweep nothing.
         * 访问有向移动扫掠身体体积重叠的每一扇门扇：与网格碰撞测试相同的体积所覆盖的真实方块，因此仅仅挨着过道的门
         * 从不会挡住它。cursor 可变且仅在回调内有效；返回 false 提前中止扫掠。梯子移动同列，门的薄板从不与它们相交；
         * 地面未解析时不扫掠任何东西。
         */
        private void sweepDoorLeaves(long from, long to, DoorLeafVisitor sink) {
            int ax = TrainNavGrid.x(from);
            int az = TrainNavGrid.z(from);
            int bx = TrainNavGrid.x(to);
            int bz = TrainNavGrid.z(to);
            if (ax == bx && az == bz) {
                return;
            }
            double fa = grid.floor(from);
            double fb = grid.floor(to);
            if (Double.isNaN(fa) || Double.isNaN(fb)) {
                return;
            }
            double hw = profile.body().halfWidth();
            int x0 = (int) Math.floor(Math.min(ax, bx) + 0.5 - hw);
            int x1 = (int) Math.floor(Math.max(ax, bx) + 0.5 + hw - 1.0E-4);
            // The same vertical volume the grid's collision sweep uses: from just above the higher floor.
            // 与网格碰撞扫掠相同的垂直体积：从较高地面稍上方起。
            double bottom = Math.max(fa, fb) + 0.05;
            int y0 = (int) Math.floor(bottom);
            int y1 = (int) Math.floor(bottom + profile.body().height() - 0.05 - 1.0E-4);
            int z0 = (int) Math.floor(Math.min(az, bz) + 0.5 - hw);
            int z1 = (int) Math.floor(Math.max(az, bz) + 0.5 + hw - 1.0E-4);
            BlockPos.Mutable cursor = new BlockPos.Mutable();
            for (int x = x0; x <= x1; x++) {
                for (int y = y0; y <= y1; y++) {
                    for (int z = z0; z <= z1; z++) {
                        if (!isColumnLoaded(x, z)) {
                            continue;
                        }
                        cursor.set(x, y, z);
                        BlockState leafState = world.getBlockState(cursor);
                        if (!NavigationDoorAccess.isDoorAt(world, cursor, leafState)) {
                            continue;
                        }
                        if (!sink.accept(cursor, leafState)) {
                            return;
                        }
                    }
                }
            }
        }

        /** One overlapped door leaf of a sweep, false aborting the visit early. / 扫掠重叠的一扇门扇，返回 false 提前中止访问。 */
        private interface DoorLeafVisitor {
            boolean accept(BlockPos leaf, BlockState state);
        }

        /**
         * The canonical representative position of every doorway this directed edge's body sweep overlaps, in
         * encounter order: upper and lower halves of one leaf merge, and both leaves of a paired double door merge
         * into their shared doorway. Free and currently open doors are listed too — a borrowed open door is exactly
         * the access a later revalidation must recheck. Bounded per edge and memoized per query, so building a
         * route proof in per-edge batches never rescans the world. / 这条有向边身体扫掠重叠的每道门口的规范代表位置，
         * 按遭遇顺序：同一门扇的上下两半合并，配对双开门的两扇并入它们共享的门口。免费与当前开着的门也列出——借用的
         * 已开门正是后续重核必须复查的通行权限。每条边有界且按查询记忆，因此分批构建路线证明绝不重扫世界。
         */
        public List<BlockPos> doorways(long fromNode, long toNode) {
            long packed = nodeEdgeKey(fromNode, toNode);
            if (edgeDoorways.containsKey(packed)) {
                return edgeDoorways.get(packed);
            }
            NodeState fromState = stateOf(fromNode);
            NodeState toState = stateOf(toNode);
            if (fromState == null || toState == null) {
                return List.of();
            }
            it.unimi.dsi.fastutil.longs.LongOpenHashSet seen = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            List<BlockPos> result = new ArrayList<>();
            sweepDoorLeaves(fromState.cell(), toState.cell(), (cursor, leafState) -> {
                long doorway = doorwayId(cursor, leafState);
                if (seen.add(doorway)) {
                    result.add(BlockPos.fromLong(doorway));
                }
                return true;
            });
            List<BlockPos> immutable = List.copyOf(result);
            edgeDoorways.put(packed, immutable);
            return immutable;
        }

        /**
         * The exact leaf block positions this directed edge's body sweep overlaps, upper and lower halves both
         * listed: the doorway-level answer of {@link #doorways} deliberately forgets which leaf of a paired double
         * door the walk actually crosses, and a proof revalidating only the canonical leaf could permit a route
         * whose real crossing leaf is closed and jammed. Same memoization and bounds as the doorway list.
         * 这条有向边身体扫掠重叠的真实门扇方块位置，上下两半都列出：doorways 的门口级答案刻意丢失步行实际跨过配对双开门
         * 的哪一扇，而只重核规范门扇的证明可能错误许可一条真实跨扇门扇关闭卡死的路线。与门口列表同样的记忆化与有界性。
         */
        public List<BlockPos> doorLeafPositions(long fromNode, long toNode) {
            long packed = nodeEdgeKey(fromNode, toNode);
            if (edgeLeaves.containsKey(packed)) {
                return edgeLeaves.get(packed);
            }
            NodeState fromState = stateOf(fromNode);
            NodeState toState = stateOf(toNode);
            if (fromState == null || toState == null) {
                return List.of();
            }
            it.unimi.dsi.fastutil.longs.LongOpenHashSet seen = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            List<BlockPos> result = new ArrayList<>();
            sweepDoorLeaves(fromState.cell(), toState.cell(), (cursor, leafState) -> {
                if (seen.add(cursor.asLong())) {
                    result.add(cursor.toImmutable());
                }
                return true;
            });
            List<BlockPos> immutable = List.copyOf(result);
            edgeLeaves.put(packed, immutable);
            return immutable;
        }

        /** The passage tier of a leaf, memoized per query so a route is planned against one consistent world. / 门扇的通行等级，按查询记忆，使路线基于同一个一致的世界规划。 */
        private NavigationDoorAccess.Passage passage(BlockPos pos, BlockState state) {
            long packed = pos.asLong();
            int memo = passageMemo.get(packed);
            if (memo == 0) {
                memo = NavigationDoorAccess.passage(player, world, pos).ordinal() + 1;
                passageMemo.put(packed, memo);
            }
            return NavigationDoorAccess.Passage.values()[memo - 1];
        }

        /** The canonical doorway a leaf belongs to, memoized. / 门扇所属的规范门口，记忆化。 */
        private long doorwayId(BlockPos pos, BlockState state) {
            long packed = pos.asLong();
            if (!doorwayMemo.containsKey(packed)) {
                doorwayMemo.put(packed, NavigationDoorAccess.doorwayId(world, pos, state));
            }
            return doorwayMemo.get(packed);
        }

        /**
         * The doorway the cell stands in, or 0: a leaf block in the two rows above the floor, exactly where a door's
         * lower and upper halves sit. Missing a doorway here only ever double-charges; it never invents free entries.
         * 格子站立所处的门口，没有则为 0：地面以上两排中的门扇方块，正是门的上下两半所在处。这里漏判只会重复计费，
         * 绝不会凭空产生免费进入。
         */
        private long insideDoorway(long cell) {
            if (insideMemo.containsKey(cell)) {
                return insideMemo.get(cell);
            }
            long inside = 0L;
            double floor = grid.floor(cell);
            if (!Double.isNaN(floor)) {
                int x = TrainNavGrid.x(cell);
                int z = TrainNavGrid.z(cell);
                int row = (int) Math.floor(floor + 0.01);
                BlockPos.Mutable cursor = new BlockPos.Mutable();
                for (int y = row; y <= row + 1 && inside == 0L; y++) {
                    if (!isColumnLoaded(x, z)) {
                        break;
                    }
                    cursor.set(x, y, z);
                    BlockState state = world.getBlockState(cursor);
                    if (NavigationDoorAccess.isDoorAt(world, cursor, state)) {
                        inside = doorwayId(cursor, state);
                    }
                }
            }
            insideMemo.put(cell, inside);
            return inside;
        }

        /**
         * Ground-following samples along one move for the published route: endpoints exact, intermediate heights read
         * from the real collision shapes below the straight line (never a flat interpolation cutting through stairs),
         * with linear interpolation as the fallback wherever no honest ground fits the step rule. Bounded per query:
         * sampled once per edge and memoized, so publishing a route never turns into per-frame world queries.
         * 供发布路线使用的、沿一次移动的贴地采样：端点精确，中间高度读取直线下方真实碰撞形状的地面（绝不用穿进阶梯的
         * 平直插值），凡是没有符合台阶规则的诚实地面处退回线性插值。每个查询有界：每条边只采样一次并缓存，发布路线
         * 绝不会变成逐帧世界查询。
         */
        public List<Vec3d> segment(long fromNode, long toNode) {
            long packed = nodeEdgeKey(fromNode, toNode);
            List<Vec3d> memo = segmentMemo.get(packed);
            if (memo != null) {
                return memo;
            }
            NodeState fromState = stateOf(fromNode);
            NodeState toState = stateOf(toNode);
            if (fromState == null || toState == null) {
                return List.of();
            }
            long from = fromState.cell();
            long to = toState.cell();
            Vec3d a = positionOfCell(from);
            Vec3d b = positionOfCell(to);
            List<Vec3d> points = new ArrayList<>();
            points.add(a);
            double horizontal = Math.hypot(b.x - a.x, b.z - a.z);
            boolean ladder = TrainNavGrid.x(from) == TrainNavGrid.x(to) && TrainNavGrid.z(from) == TrainNavGrid.z(to);
            if (!ladder && horizontal > 1.0E-4) {
                int steps = (int) Math.ceil(Math.max(horizontal, Math.abs(b.y - a.y)) / SEGMENT_STEP);
                for (int i = 1; i < steps; i++) {
                    double t = (double) i / steps;
                    double x = a.x + (b.x - a.x) * t;
                    double z = a.z + (b.z - a.z) * t;
                    double linear = a.y + (b.y - a.y) * t;
                    points.add(new Vec3d(x, sampleGround(x, z, linear, Math.max(a.y, b.y)), z));
                }
            }
            points.add(b);
            List<Vec3d> result = List.copyOf(points);
            segmentMemo.put(packed, result);
            return result;
        }

        /**
         * The highest honest ground at (x, z) at or below the walking line: a collision surface no more than one step
         * above the interpolated height, with clear headroom for the body; the interpolated height itself when none
         * qualifies. / (x, z) 处不高于行走线的最高诚实地面：不高于插值高度一个台阶、且身体净空充足的碰撞表面；
         * 没有合格表面时取插值高度本身。
         */
        private double sampleGround(double x, double z, double linear, double referenceTop) {
            double best = Double.NEGATIVE_INFINITY;
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            int topRow = (int) Math.floor(Math.max(linear + 1.0, referenceTop));
            BlockPos.Mutable cursor = new BlockPos.Mutable();
            if (!isColumnLoaded(bx, bz)) {
                return linear;
            }
            for (int by = topRow; by >= topRow - GROUND_SCAN_DEPTH; by--) {
                cursor.set(bx, by, bz);
                BlockState state = world.getBlockState(cursor);
                if (NavigationDoorAccess.isDoorBlock(state)) {
                    continue;
                }
                VoxelShape shape = state.getCollisionShape(world, cursor);
                if (shape.isEmpty()) {
                    continue;
                }
                for (Box box : shape.getBoundingBoxes()) {
                    double hw = profile.body().halfWidth() * 0.5;
                    if (x - hw < bx + box.maxX && x + hw > bx + box.minX
                            && z - hw < bz + box.maxZ && z + hw > bz + box.minZ) {
                        best = Math.max(best, by + box.maxY);
                    }
                }
            }
            if (Double.isInfinite(best) || best > linear + profile.body().step() + 1.0E-3 || best < linear - 1.25) {
                return linear;
            }
            // The ground only counts if the body actually fits on it here. / 只有身体确实能站上去的地面才算数。
            double hw = profile.body().halfWidth();
            int x0 = (int) Math.floor(x - hw);
            int x1 = (int) Math.floor(x + hw - 1.0E-4);
            int y0 = (int) Math.floor(best + 0.02);
            int y1 = (int) Math.floor(best + profile.body().height() - 1.0E-4);
            int z0 = (int) Math.floor(z - hw);
            int z1 = (int) Math.floor(z + hw - 1.0E-4);
            for (int cx = x0; cx <= x1; cx++) {
                for (int cy = y0; cy <= y1; cy++) {
                    for (int cz = z0; cz <= z1; cz++) {
                        if (!isColumnLoaded(cx, cz)) {
                            return linear;
                        }
                        cursor.set(cx, cy, cz);
                        BlockState state = world.getBlockState(cursor);
                        if (NavigationDoorAccess.isDoorBlock(state)) {
                            continue;
                        }
                        if (collides(state, cursor, x - hw, best + 0.02, z - hw, x + hw,
                                best + profile.body().height(), z + hw)) {
                            return linear;
                        }
                    }
                }
            }
            return best;
        }
    }
}
