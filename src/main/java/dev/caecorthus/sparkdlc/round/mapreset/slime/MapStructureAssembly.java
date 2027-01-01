package dev.caecorthus.sparkdlc.round.mapreset.slime;

import dev.caecorthus.sparkdlc.mapedit.MapEditConfig;
import dev.caecorthus.sparkdlc.mapedit.MapEditSpawnPoint;
import dev.caecorthus.sparkdlc.mapedit.MapEditValidation;
import dev.caecorthus.sparkdlc.mapedit.MapStructures;
import dev.caecorthus.sparkdlc.mapedit.MapStructures.Slot;
import dev.caecorthus.sparkdlc.mapedit.MapStructures.Variant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.BlockAttachedEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtDouble;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureLiquidSettings;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import org.jetbrains.annotations.Nullable;

/** One frozen match copy or explicit editor preview. The same draw determines blocks, fixtures and room landings.
 * 仅用于冻结的比赛副本或手动编辑预览。建筑、设施与客房落点共用一次抽取。
 */
public final class MapStructureAssembly implements AutoCloseable {
    private static final ChunkTicketType<ChunkPos> TICKET =
            ChunkTicketType.create("sparkdlc_structures", java.util.Comparator.comparingLong(ChunkPos::toLong));
    private static final long TIMEOUT_NANOS = 60_000_000_000L;
    private static final long TICK_BUDGET_NANOS = 4_000_000L;
    private static final int MAX_CHUNKS = 128;
    private final NativeSlimeWorld instance;
    private final ServerWorld world;
    private final Set<ChunkPos> chunks = new LinkedHashSet<>();
    private final List<Placement> draw = new ArrayList<>();
    private final long started = System.nanoTime();
    private int placed;
    private @Nullable CompletableFuture<?> light;

    private record Placement(Slot slot, BlockPos source) { }

    public MapStructureAssembly(NativeSlimeWorld instance, boolean first) {
        this.instance = instance;
        world = instance.world();
        NbtCompound config = instance.configDocument();
        if (!MapStructures.configured(config) || MapEditValidation.hasProblems(config)) {
            throw new IllegalArgumentException("Invalid structure map");
        }
        for (Slot slot : MapStructures.slots(config)) {
            Variant variant = first ? slot.variants().getFirst() : slot.draw(world.random);
            draw.add(new Placement(slot, variant.source()));
            include(variant.source(), slot.size());
            include(slot.target(), slot.size());
        }
        for (ChunkPos chunk : chunks) {
            world.getChunkManager().addTicket(TICKET, chunk, 0, chunk);
        }
    }

    private void include(BlockPos start, BlockPos size) {
        BlockPos end = start.add(size).add(-1, -1, -1);
        if (!world.isInBuildLimit(start) || !world.isInBuildLimit(end)
                || !world.getWorldBorder().contains(start) || !world.getWorldBorder().contains(end)) {
            throw new IllegalArgumentException("Structure outside world: " + start);
        }
        ChunkPos.stream(new ChunkPos(start), new ChunkPos(end)).forEach(chunks::add);
        if (chunks.size() > MAX_CHUNKS) {
            throw new IllegalArgumentException("Structure draw exceeds chunk limit");
        }
    }

    /** Wait for entity storage as well as terrain: otherwise a late item frame can survive a previous preview.
     * 地形与实体都要加载完毕，避免上次预览的展示框在清场后才加载。
     */
    public boolean advance() {
        long now = System.nanoTime();
        if (now - started > TIMEOUT_NANOS) {
            throw new IllegalStateException("Timed out assembling map structures");
        }
        if (light != null) {
            if (!light.isDone()) {
                return false;
            }
            light.join();
            if (!instance.editor()) {
                resolveRooms();
            }
            return true;
        }
        if (placed == 0) {
            for (ChunkPos chunk : chunks) {
                if (world.getChunkManager().getWorldChunk(chunk.x, chunk.z) == null || !world.isChunkLoaded(chunk.toLong())) {
                    return false;
                }
            }
        }
        try (var ignored = SlimeWorldContext.enter(world)) {
            do {
                place(draw.get(placed++));
            } while (placed < draw.size() && System.nanoTime() - now < TICK_BUDGET_NANOS);
        }
        if (placed == draw.size()) {
            ChunkPos last = new ChunkPos(draw.getLast().slot().target());
            light = world.getChunkManager().getLightingProvider().enqueue(last.x, last.z);
        }
        return false;
    }

    private void place(Placement placement) {
        Slot slot = placement.slot();
        BlockPos target = slot.target();
        Box bounds = slot.bounds(target);
        StructureTemplate template = new StructureTemplate();
        template.saveFromWorld(world, placement.source(), slot.size(), false, null);
        // Keep authored multipart states across the seam until the adjacent pieces are present.
        // 相邻分段尚未就位时，不让形状更新拆掉跨边界的多格方块。
        StructurePlacementData data = new StructurePlacementData().setUpdateNeighbors(true)
                .setLiquidSettings(StructureLiquidSettings.IGNORE_WATERLOGGING)
                .setBoundingBox(BlockBox.create(target, target.add(slot.size()).add(-1, -1, -1)));
        if (!template.place(world, target, target, data, world.random, Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS)) {
            throw new IllegalStateException("Could not place structure: " + slot.name());
        }
        // Replacing a lectern can itself eject a book. / 覆盖讲台本身也可能弹出书本。
        world.getOtherEntities(null, bounds, e -> !(e instanceof PlayerEntity) && bounds.contains(e.getPos()))
                .forEach(Entity::discard);
        copyEntities(slot.bounds(placement.source()), target.subtract(placement.source()));
    }

    // Vanilla template placement translates Pos but not the Tile anchor, rejected at distances over 16 blocks.
    // 原版结构只平移 Pos，不平移挂点 Tile；超过 16 格后画和展示框会拒绝该挂点。
    private void copyEntities(Box source, BlockPos offset) {
        for (Entity entity : world.getOtherEntities(null, source, e -> !(e instanceof PlayerEntity) && source.contains(e.getPos()))) {
            NbtCompound tag = new NbtCompound();
            if (!entity.saveNbt(tag)) {
                continue;
            }
            tag.remove("UUID");
            tag.remove("Passengers");
            NbtList pos = new NbtList();
            pos.add(NbtDouble.of(entity.getX() + offset.getX()));
            pos.add(NbtDouble.of(entity.getY() + offset.getY()));
            pos.add(NbtDouble.of(entity.getZ() + offset.getZ()));
            tag.put("Pos", pos);
            if (entity instanceof BlockAttachedEntity attached) {
                BlockPos anchor = attached.getAttachedBlockPos().add(offset);
                tag.putInt("TileX", anchor.getX());
                tag.putInt("TileY", anchor.getY());
                tag.putInt("TileZ", anchor.getZ());
            }
            EntityType.getEntityFromNbt(tag, world).ifPresent(world::spawnEntity);
        }
    }

    private void resolveRooms() {
        NbtCompound config = instance.configDocument();
        Box area = MapEditConfig.playArea(config);
        List<MapEditConfig.Room> rooms = new ArrayList<>();
        for (MapEditConfig.Room room : MapEditConfig.rooms(config)) {
            List<MapEditSpawnPoint> points = new ArrayList<>();
            for (MapEditSpawnPoint point : room.spawnPoints()) {
                if (area.contains(point.pos())) {
                    points.add(point);
                    continue;
                }
                for (Placement placement : draw) {
                    if (placement.slot().bounds(placement.source()).contains(point.pos())) {
                        BlockPos offset = placement.slot().target().subtract(placement.source());
                        MapEditSpawnPoint moved = new MapEditSpawnPoint(point.x() + offset.getX(), point.y() + offset.getY(),
                                point.z() + offset.getZ(), point.yaw(), point.pitch());
                        Box body = EntityType.PLAYER.getDimensions().getBoxAt(moved.pos());
                        if (!world.isSpaceEmpty(body) || world.isSpaceEmpty(body.offset(0, -0.01, 0))) {
                            throw new IllegalStateException("Unsafe room landing: " + room.name() + " at " + moved.pos());
                        }
                        points.add(moved);
                    }
                }
            }
            rooms.add(new MapEditConfig.Room(points, room.maxPlayers(), room.name()));
        }
        MapEditConfig.writeRooms(config, rooms);
        instance.updateConfiguration(config, SlimeMapConfiguration.read(world.getRegistryManager(), config));
    }

    @Override
    public void close() {
        for (ChunkPos chunk : chunks) {
            world.getChunkManager().removeTicket(TICKET, chunk, 0, chunk);
        }
        chunks.clear();
    }
}
