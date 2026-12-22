package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import org.jetbrains.annotations.Nullable;

/**
 * What a legacy Wathe map needs once, when it becomes a template.
 *
 * <p><b>Entry point of a map without rooms.</b> Wathe kept such a map's {@code spawnPos} at its lobby and moved each
 * ready player into the play area by {@code playAreaOffset} from where they stood in the ready area (plus one block
 * up). A match copy has neither a ready area nor that offset: players spread around one absolute spawn inside the play
 * area. {@link #migrate} derives that spawn from the legacy data — where a player standing at the legacy spawn, or
 * else in the ready area, would have landed — and stores it as the map's {@code spawnPos}. A map that already has
 * rooms, or whose spawn is already inside the play area, is left alone. When no landing point lies inside the play
 * area nothing is written and {@link #problems} reports the map as needing configuration.
 *
 * <p><b>Clean source.</b> Wathe restored the play area at round START by pasting {@code resetTemplateArea} to
 * {@code resetPasteOffset}, so between rounds the play area still holds the last round's damage. {@link SourceReset}
 * runs that very paste once on the legacy source world before its first capture.
 *
 * <p>旧版 Wathe 地图在成为模板时需要做一次的事。
 * <b>无房间地图的入场点。</b>Wathe 把这类地图的 {@code spawnPos} 留在大厅，开局时按 {@code playAreaOffset} 把准备区里的
 * 每名玩家从其站立位置平移进游玩区（再抬高一格）。比赛副本既没有准备区也没有该偏移：玩家在游玩区内的绝对出生点附近分散入场。
 * {@link #migrate} 用旧数据推出这个出生点——站在旧出生点（否则站在准备区内）的玩家原本会落到的位置——并写成地图的
 * {@code spawnPos}。已有房间或出生点已在游玩区内的地图保持不变。没有任何落点位于游玩区内时不写入，
 * {@link #problems} 会把地图报告为待配置。
 * <b>干净的原图。</b>Wathe 在开局时把 {@code resetTemplateArea} 粘贴到 {@code resetPasteOffset} 来恢复游玩区，因此两局之间
 * 游玩区仍留着上一局的破坏。{@link SourceReset} 在旧原图首次捕获前执行一次这同一个粘贴。
 */
public final class LegacyMapMigration {
    private static final String VARIABLES = MapEditConfig.KEY_MAP_VARIABLES;
    /** Wall-clock limit for loading the reset chunks of a legacy source. / 加载旧原图重置区块的现实时间上限。 */
    private static final long RESET_LOAD_TIMEOUT_NANOS = 60_000_000_000L;
    /** Wathe retries a paste that copied nothing; so does the migration, this many times. / Wathe 会重试没有复制到方块的粘贴；迁移同样重试这么多次。 */
    private static final int RESET_ATTEMPTS = 3;
    private static final ChunkTicketType<ChunkPos> RESET_TICKET =
            ChunkTicketType.create("sparkdlc_legacy_map_reset", Comparator.comparingLong(ChunkPos::toLong));

    private LegacyMapMigration() {
    }

    /**
     * Derives the absolute match spawn of a legacy map without rooms inside {@code metadata} (the template metadata
     * tree: {@code MapVariables} + {@code MapConfiguration}). Idempotent: a migrated tree is left alone. Returns
     * whether a spawn was written. {@code standable} may prefer landing points with room for a player; a point
     * inside the play area is still used when none is standable.
     * 在 {@code metadata}（模板元数据树）内为无房间的旧地图推出绝对比赛出生点。幂等：已迁移的树保持不变。返回是否写入了出生点。
     * {@code standable} 用于优先选择站得下玩家的落点；都站不下时仍使用位于游玩区内的落点。
     */
    public static boolean migrate(NbtCompound metadata, @Nullable Predicate<Vec3d> standable) {
        if (!metadata.contains(VARIABLES, NbtElement.COMPOUND_TYPE) || hasRooms(metadata)) return false;
        Box playArea = MapEditConfig.playArea(metadata);
        if (!MapEditValidation.hasVolume(playArea)) return false;
        MapEditConfig.OrientedPos spawn = MapEditConfig.spawnPos(metadata);
        if (MapEditValidation.isConfigured(spawn) && playArea.contains(spawn.x(), spawn.y(), spawn.z())) return false;
        NbtCompound variables = metadata.getCompound(VARIABLES);
        if (!variables.contains("playAreaOffsetX", NbtElement.NUMBER_TYPE)) return false;
        Vec3i offset = MapVariablesWorldComponent.getVec3iFromNbt(variables, "playAreaOffset");
        if (offset.equals(Vec3i.ZERO)) return false;
        Vec3d landing = null;
        for (Vec3d stand : standingPoints(spawn, MapEditConfig.readBox(metadata, "readyArea"))) {
            // Wathe: position + playAreaOffset, then one block up. / Wathe：位置加 playAreaOffset，再抬高一格。
            Vec3d candidate = stand.add(offset.getX(), offset.getY() + 1.0, offset.getZ());
            if (!playArea.contains(candidate)) continue;
            if (standable == null || standable.test(candidate)) {
                landing = candidate;
                break;
            }
            if (landing == null) landing = candidate;
        }
        if (landing == null) return false;
        float yaw = spawn != null && Float.isFinite(spawn.yaw()) ? spawn.yaw() : 0.0F;
        float pitch = spawn != null && Float.isFinite(spawn.pitch()) ? spawn.pitch() : 0.0F;
        MapEditConfig.writeOrientedPos(metadata, "spawnPos",
                new MapEditConfig.OrientedPos(landing.x, landing.y, landing.z, yaw, pitch));
        return true;
    }

    /**
     * The two configuration subtrees of a live legacy source, in the shape {@link #migrate} reads. Derive the spawn
     * on this before the capture locks the region files (the standing check reads chunks), then hand it over with
     * {@link #adoptSpawn}.
     * 在线旧原图的两棵配置子树，形态即 {@link #migrate} 读取的形态。在捕获锁住区域文件之前先在它上面推出出生点（站立检查要读区块），
     * 再用 {@link #adoptSpawn} 交给捕获。
     */
    static NbtCompound probe(ServerWorld source) {
        NbtCompound probe = new NbtCompound();
        NbtCompound variables = new NbtCompound();
        MapVariablesWorldComponent.KEY.get(source).writeToNbt(variables, source.getRegistryManager());
        probe.put(VARIABLES, variables);
        probe.put(MapEditConfig.KEY_MAP_CONFIGURATION, SlimeMapConfiguration.capture(source));
        return probe;
    }

    /** Copies the spawn {@link #migrate} wrote into {@code migrated} over to {@code metadata}. / 把 {@link #migrate} 写进 {@code migrated} 的出生点复制到 {@code metadata}。 */
    static void adoptSpawn(NbtCompound metadata, NbtCompound migrated) {
        MapEditConfig.OrientedPos spawn = MapEditConfig.spawnPos(migrated);
        if (spawn != null) MapEditConfig.writeOrientedPos(metadata, "spawnPos", spawn);
    }

    /** A migrated copy of {@code metadata}; the argument is not changed. / {@code metadata} 迁移后的副本；参数本身不变。 */
    public static NbtCompound migrated(NbtCompound metadata) {
        NbtCompound copy = metadata.copy();
        migrate(copy, null);
        return copy;
    }

    /**
     * The editor's own validation ({@link MapEditValidation}) of a template metadata tree, as distinct problem keys;
     * empty when the map can host a round. Does not change {@code metadata}.
     * 用编辑器自己的校验（{@link MapEditValidation}）检查模板元数据树，返回去重后的问题键；地图可以开局时为空。不改动
     * {@code metadata}。
     */
    public static List<String> problems(NbtCompound metadata) {
        Set<String> keys = new LinkedHashSet<>();
        for (MapEditValidation.Problem problem : MapEditValidation.validate(SlimeMapEdits.configOf(metadata))) {
            keys.add(problem.key());
        }
        return List.copyOf(keys);
    }

    /** Whether a player can stand at {@code feet} in {@code world}; loads that one chunk. / 玩家能否站在 {@code world} 的 {@code feet} 处；会加载那一个区块。 */
    public static boolean standable(ServerWorld world, Vec3d feet) {
        world.getChunk(BlockPos.ofFloored(feet));
        return world.isSpaceEmpty(EntityType.PLAYER.getDimensions().getBoxAt(feet).contract(1.0E-3));
    }

    private static boolean hasRooms(NbtCompound metadata) {
        return metadata.contains(MapEditConfig.KEY_MAP_CONFIGURATION, NbtElement.COMPOUND_TYPE)
                && !MapEditConfig.rooms(metadata).isEmpty();
    }

    /**
     * Where a ready player may have stood, most likely first: the legacy spawn, the middle of the ready area, then a
     * few more points along its floor. Heights follow the spawn when it lies within the ready area.
     * 准备好的玩家可能站立的位置，按可能性排序：旧出生点、准备区中心，然后是沿其地面的另外几个点。出生点高度在准备区内时沿用它。
     */
    private static List<Vec3d> standingPoints(@Nullable MapEditConfig.OrientedPos spawn, @Nullable Box readyArea) {
        List<Vec3d> points = new ArrayList<>();
        boolean spawnKnown = MapEditValidation.isConfigured(spawn);
        if (spawnKnown) points.add(spawn.pos());
        if (MapEditValidation.hasVolume(readyArea)) {
            double y = spawnKnown && spawn.y() >= readyArea.minY && spawn.y() <= readyArea.maxY
                    ? spawn.y() : readyArea.minY;
            for (double fx : new double[]{0.5, 0.25, 0.75}) {
                for (double fz : new double[]{0.5, 0.25, 0.75}) {
                    points.add(new Vec3d(readyArea.minX + (readyArea.maxX - readyArea.minX) * fx, y,
                            readyArea.minZ + (readyArea.maxZ - readyArea.minZ) * fz));
                }
            }
        }
        return points;
    }

    /**
     * Wathe's round-start paste, run once on a legacy source before its first capture. {@link #advance} is called
     * every tick until it returns true: it holds the template and paste chunks loaded, waits for them, pastes through
     * Wathe's own {@code GameFunctions.tryResetTrain}, waits until the light of the pasted blocks is computed and
     * releases the chunks. A source that cannot be reset in time is captured as it is, with a warning.
     *
     * <p>The wait for the light matters to the template: the server computes light on another thread, and a chunk
     * saved right after the paste carries the light of the blocks that were there before it. The capture would freeze
     * that into the template, and every match copy would show it.
     * Wathe 的开局粘贴，在旧原图首次捕获前执行一次。{@link #advance} 每 tick 调用直到返回 true：保持模板与粘贴区块加载、等待它们、
     * 通过 Wathe 自己的 {@code GameFunctions.tryResetTrain} 粘贴，等到粘贴方块的光照算完，然后释放区块。来不及重置的原图按原样
     * 捕获并给出警告。
     *
     * <p>等光照对模板很重要：服务器在另一条线程上计算光照，粘贴后立刻保存的区块带的是粘贴之前那些方块的光照。捕获会把它
     * 冻结进模板，之后每个对局副本都会显示出来。
     */
    public static final class SourceReset {
        private final ServerWorld world;
        private final List<ChunkPos> chunks;
        private final BlockPos templateMin;
        private final BlockPos templateMax;
        private final BlockPos pasteMin;
        private final BlockPos pasteMax;
        private final long startedNanos = System.nanoTime();
        private int attempts;
        private boolean released;
        private boolean pasted;
        /** Completes on the light thread once every light update the paste queued has run. / 粘贴排入的光照更新全部执行完后，在光照线程上完成。 */
        private @Nullable CompletableFuture<?> lit;

        private SourceReset(ServerWorld world, BlockBox template, BlockPos pasteMin) {
            this.world = world;
            this.templateMin = new BlockPos(template.getMinX(), template.getMinY(), template.getMinZ());
            this.templateMax = new BlockPos(template.getMaxX(), template.getMaxY(), template.getMaxZ());
            this.pasteMin = pasteMin;
            this.pasteMax = pasteMin.add(template.getDimensions());
            Set<ChunkPos> needed = new LinkedHashSet<>();
            addChunks(needed, templateMin, templateMax);
            addChunks(needed, pasteMin, pasteMax);
            this.chunks = List.copyOf(needed);
            for (ChunkPos chunk : chunks) world.getChunkManager().addTicket(RESET_TICKET, chunk, 0, chunk);
        }

        /**
         * The reset a legacy source needs, or null when it has no reset template (no area, no offset, or a paste onto
         * itself). Same corner arithmetic as Wathe's {@code tryResetTrain}.
         * 旧原图需要的重置；没有重置模板（没有区域、没有偏移，或粘贴到自身）时为 null。角点计算与 Wathe 的 {@code tryResetTrain} 相同。
         */
        public static @Nullable SourceReset begin(ServerWorld source) {
            MapVariablesWorldComponent areas = MapVariablesWorldComponent.KEY.get(source);
            Box template = areas.getResetTemplateArea();
            Vec3i offset = areas.getResetPasteOffset();
            if (!MapEditValidation.hasVolume(template) || offset == null || offset.equals(Vec3i.ZERO)) return null;
            BlockBox blocks = BlockBox.create(BlockPos.ofFloored(template.getMinPos()), BlockPos.ofFloored(template.getMaxPos()));
            return new SourceReset(source, blocks, BlockPos.ofFloored(template.offset(Vec3d.of(offset)).getMinPos()));
        }

        public ServerWorld world() {
            return world;
        }

        /** True once the play area equals the reset template. / 游玩区已与重置模板一致时为 true。 */
        public boolean pasted() {
            return pasted;
        }

        /** Server thread, once per tick. True when the capture may go on. / 服务端线程，每 tick 一次。可以继续捕获时返回 true。 */
        public boolean advance() {
            if (released) return true;
            boolean timedOut = System.nanoTime() - startedNanos > RESET_LOAD_TIMEOUT_NANOS;
            if (lit != null) {
                if (!lit.isDone() && !timedOut) return false;
                if (!lit.isDone()) {
                    SparkDLC.LOGGER.warn("Legacy map {} is captured before the light of its reset paste was computed; "
                            + "its template may show wrong light where the last round changed blocks.",
                            world.getRegistryKey().getValue());
                }
                release();
                return true;
            }
            if (!loaded()) {
                if (!timedOut) return false;
                return giveUp("its reset chunks did not load in time");
            }
            if (!SlimeMaps.runLegacyReset(world)) {
                pasted = true;
                SparkDLC.LOGGER.info("Legacy map {} was reset from its Wathe template before its first capture",
                        world.getRegistryKey().getValue());
                // The light thread runs its tasks in order, and the world's own tick drives it: a task queued now
                // runs after the light updates of every block the paste just set. The chunks stay loaded meanwhile.
                // 光照线程按顺序执行任务，并由世界自身的 tick 驱动：现在排入的任务会在粘贴刚放下的每个方块的光照更新之后执行。
                // 这期间区块保持加载。
                ChunkPos any = chunks.get(0);
                lit = world.getChunkManager().getLightingProvider().enqueue(any.x, any.z);
                return false;
            }
            // Wathe reports "retry" for a template of nothing but barriers too. / 模板全是屏障时 Wathe 同样要求重试。
            if (++attempts < RESET_ATTEMPTS && !timedOut) return false;
            return giveUp("Wathe's reset copied no block");
        }

        /** Releases the chunks without pasting; safe to call twice. / 不粘贴直接释放区块；可重复调用。 */
        public void release() {
            if (released) return;
            released = true;
            for (ChunkPos chunk : chunks) world.getChunkManager().removeTicket(RESET_TICKET, chunk, 0, chunk);
        }

        private boolean giveUp(String reason) {
            SparkDLC.LOGGER.warn("Legacy map {} is captured as it stands: {}. Check its play area in the map editor.",
                    world.getRegistryKey().getValue(), reason);
            release();
            return true;
        }

        private boolean loaded() {
            for (ChunkPos chunk : chunks) {
                // getWorldChunk never blocks: a chunk still loading simply is not there yet.
                // getWorldChunk 不会阻塞：仍在加载的区块只是暂时取不到。
                if (world.getChunkManager().getWorldChunk(chunk.x, chunk.z) == null) return false;
            }
            return world.isRegionLoaded(templateMin, templateMax) && world.isRegionLoaded(pasteMin, pasteMax);
        }

        private static void addChunks(Set<ChunkPos> chunks, BlockPos min, BlockPos max) {
            for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++) {
                for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++) {
                    chunks.add(new ChunkPos(x, z));
                }
            }
        }
    }
}
