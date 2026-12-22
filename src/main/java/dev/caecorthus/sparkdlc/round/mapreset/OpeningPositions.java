package dev.caecorthus.sparkdlc.round.mapreset;

import dev.doctor4t.wathe.cca.MapEnhancementsWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.config.datapack.RoomConfig;
import dev.doctor4t.wathe.config.datapack.RoomConfig.SpawnPoint;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Dismounting;
import net.minecraft.entity.EntityType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/** Reserve standing player boxes before the opening locks positions or transfers anyone.
 * 在开场锁定位置或传送前，按玩家站立时的碰撞箱预留空位。
 */
public final class OpeningPositions {
    private static final int SEARCH_RADIUS_BLOCKS = 16;
    private final ServerWorld world;
    private final Box area;
    private final List<Box> occupied = new ArrayList<>();

    private OpeningPositions(ServerWorld world, Box area) {
        this.world = world;
        this.area = area;
    }

    /** Leave players already standing apart where they are. Only the waiting world owns the ready area.
     * 站位分散的玩家不动。准备区属于玩家等候的世界，不一定是预抽用的世界。
     */
    public static boolean separateWaiting(ServerWorld world, List<ServerPlayerEntity> players) {
        OpeningPositions positions = new OpeningPositions(world, MapVariablesWorldComponent.KEY.get(world).getReadyArea());
        List<ServerPlayerEntity> crowded = new ArrayList<>();
        for (ServerPlayerEntity player : players) {
            if (!positions.reserve(player.getPos())) crowded.add(player);
        }
        List<Vec3d> targets = new ArrayList<>();
        for (ServerPlayerEntity player : crowded) {
            Vec3d feet = positions.nearby(player.getPos());
            if (feet == null) return false;
            targets.add(feet);
        }
        for (int i = 0; i < crowded.size(); i++) {
            ServerPlayerEntity player = crowded.get(i);
            Vec3d feet = targets.get(i);
            player.requestTeleport(feet.x, feet.y, feet.z);
            player.setVelocity(Vec3d.ZERO);
            player.velocityModified = true;
        }
        return true;
    }

    /** Wathe assigns rooms after transfer. On roomless maps these are the final positions.
     * Only an absent map entrance means a configuration error, not a shortage of standing space.
     * Wathe 在传送后分房；无房间地图上这些就是最终出生位置。只有缺少入口才算配置错误，空位不够不禁用地图。
     */
    public static @Nullable List<SpawnPoint> arenaEntries(ServerWorld world, int count) {
        MapVariablesWorldComponent variables = MapVariablesWorldComponent.KEY.get(world);
        OpeningPositions positions = new OpeningPositions(world, variables.getPlayArea());
        MapEnhancementsWorldComponent rooms = MapEnhancementsWorldComponent.KEY.get(world);
        List<SpawnPoint> origins = new ArrayList<>();
        for (int room = 1; room <= rooms.getRoomCount(); room++) {
            rooms.getRoomConfig(room).map(RoomConfig::spawnPoints).ifPresent(origins::addAll);
        }
        if (origins.isEmpty()) {
            var spawn = variables.getSpawnPos();
            if (spawn == null || !positions.area.contains(spawn.pos)) return null;
            origins.add(new SpawnPoint(spawn.pos.x, spawn.pos.y, spawn.pos.z, spawn.yaw, spawn.pitch));
        }
        List<SpawnPoint> entries = new ArrayList<>();
        for (SpawnPoint point : origins) {
            Vec3d feet = point.toVec3d();
            if (positions.area.contains(feet) && world.isSpaceEmpty(EntityType.PLAYER.getDimensions().getBoxAt(feet))
                    && positions.reserve(feet)) {
                entries.add(point);
                if (entries.size() == count) return entries;
            }
        }
        for (SpawnPoint origin : origins) {
            for (BlockPos block : around(origin.toVec3d())) {
                Vec3d feet = positions.tryFloor(block);
                if (feet == null) continue;
                entries.add(new SpawnPoint(feet.x, feet.y, feet.z, origin.yaw(), origin.pitch()));
                if (entries.size() == count) return entries;
            }
        }
        return entries;
    }

    private boolean reserve(Vec3d feet) {
        Box box = EntityType.PLAYER.getDimensions().getBoxAt(feet);
        for (Box other : occupied) {
            if (box.intersects(other)) return false;
        }
        occupied.add(box);
        return true;
    }

    private static Iterable<BlockPos> around(Vec3d origin) {
        return BlockPos.iterateOutwards(BlockPos.ofFloored(origin), SEARCH_RADIUS_BLOCKS, 1, SEARCH_RADIUS_BLOCKS);
    }

    private @Nullable Vec3d nearby(Vec3d origin) {
        for (BlockPos block : around(origin)) {
            Vec3d feet = tryFloor(block);
            if (feet != null) return feet;
        }
        return null;
    }

    private @Nullable Vec3d tryFloor(BlockPos block) {
        if (!area.intersects(new Box(block))) return null;
        Vec3d feet = Dismounting.findRespawnPos(EntityType.PLAYER, world, block, true);
        return feet != null && area.contains(feet) && reserve(feet) ? feet : null;
    }
}
