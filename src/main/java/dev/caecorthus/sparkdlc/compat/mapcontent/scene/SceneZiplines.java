/*
 * The zipline network of one round, re-created on the chain blocks that replace the historical
 * trainmurdermystery:zipline anchors. Each anchor's archived block entity lists its Connections
 * as relative [dx, dy, dz] endpoints; the sewer carries eight anchors of which six resolve to a
 * partner and two — kept exactly as the archive stores them — connect to nothing, so they are
 * honest dead ends a player is told about instead of silently riding nowhere.
 *
 * 一局的滑索网络，在替代历史 trainmurdermystery:zipline 锚点的 chain 方块上重建。每个锚点的归档
 * 方块实体以相对 [dx, dy, dz] 端点列出其 Connections；下水道有八个锚点，其中六个能解析到对端，
 * 两个——完全按归档原样保留——不连接任何东西，因此它们是诚实的死端：玩家会得到提示，而不会
 * 被悄悄送去无处。
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * All zipline anchors of one round and the rides in flight on them. A ride is a guided glide:
 * the rider is carried from their anchor's center to the partner anchor's center at a steady
 * speed, one small teleport step per tick, with velocity and fall distance pinned so arrival
 * never hurts. Rides belong to the instance — dying, leaving the player list or the round's end
 * simply drops the rider where they are, and nothing of a ride survives into another round.
 * <p>
 * 一局中的全部滑索锚点与其上进行中的乘坐。乘坐是受导滑行：乘者以自己锚点中心为起点、对端锚点中心
 * 为终点匀速前进，每 tick 一小步传送，速度与坠落距离被钉住，因此到达绝不致伤。乘坐属于实例——死亡、
 * 离开玩家列表或局结束都会让乘者原地脱手，任何乘坐状态都不会带进另一局。
 */
final class SceneZiplines {
    /** Travel speed along the wire, in blocks per tick. / 沿索滑行速度（方块每 tick）。 */
    static final double SPEED = 0.5D;

    private final ServerWorld world;
    /** Anchors and their resolved partner position; a null value is an archived dead end. / 锚点及其解析出的对端位置；null 值是归档的死端。 */
    private final Map<BlockPos, BlockPos> anchors = new HashMap<>();
    private final Map<UUID, Ride> rides = new HashMap<>();

    private record Ride(Vec3d origin, Vec3d target, double distance, double progress) {
        Ride advanced() {
            return new Ride(origin, target, distance, progress + SPEED);
        }

        Vec3d position() {
            double fraction = Math.min(1.0D, progress / distance);
            return origin.add(target.subtract(origin).multiply(fraction));
        }

        boolean arrived() {
            return progress >= distance;
        }
    }

    SceneZiplines(ServerWorld world) {
        this.world = world;
    }

    /**
     * Registers one anchor marker. The first Connections entry wins — the archive never carries
     * more than one — and offsets are relative to the anchor as the export documents ("6 个有
     * 相对端点，空连线保持未接"). 登记一个锚点标记。取 Connections 的第一条——归档中从不多于一条——
     * 偏移相对锚点本身，与导出文档一致（"6 个有相对端点，空连线保持未接"）。
     */
    void addAnchor(BlockPos pos, NbtCompound marker) {
        anchors.put(pos, partnerOf(pos, marker.getCompound("originalEntity")));
    }

    private static BlockPos partnerOf(BlockPos pos, NbtCompound entity) {
        // Archives store each offset as a nested list; MapZiplineBlockEntity writes int arrays. Read both.
        // 归档以嵌套列表存偏移；MapZiplineBlockEntity 写的是 int 数组。两种都读。
        if (!(entity.get("Connections") instanceof NbtList connections) || connections.isEmpty()) {
            return null;
        }
        NbtElement first = connections.get(0);
        int dx, dy, dz;
        if (first instanceof net.minecraft.nbt.NbtIntArray array && array.size() >= 3) {
            dx = array.get(0).intValue();
            dy = array.get(1).intValue();
            dz = array.get(2).intValue();
        } else if (first instanceof NbtList offset && offset.size() >= 3) {
            dx = intAt(offset, 0);
            dy = intAt(offset, 1);
            dz = intAt(offset, 2);
        } else {
            return null;
        }
        if (dx == 0 && dy == 0 && dz == 0) {
            return null;
        }
        return pos.add(dx, dy, dz);
    }

    private static int intAt(NbtList list, int index) {
        NbtElement element = list.get(index);
        return element instanceof net.minecraft.nbt.AbstractNbtNumber number ? number.intValue() : 0;
    }

    /**
     * Right-click on an anchor: a connected one starts the glide and consumes the use; a dead
     * end also consumes it and says why, so the player learns the wire leads nowhere instead of
     * assuming a bug. Anything not an anchor passes the interaction through.
     * 右键锚点：连通的开始滑行并消耗交互；死端同样消耗并说明原因，让玩家知道这条索道不通，而不会
     * 以为是故障。不是锚点的位置放行交互。
     */
    boolean use(ServerPlayerEntity player, BlockPos pos) {
        if (!anchors.containsKey(pos)) {
            return false;
        }
        BlockPos partner = anchors.get(pos);
        // The far end must lie within the wire reach the block itself allows, so a stale or oversized
        // link can never fling a rider across the map. / 远端必须在方块本身允许的索长之内，失效或超长的
        // 连线绝不会把乘者甩过整张地图。
        if (partner != null && (!world.isInBuildLimit(partner)
                || !pos.isWithinDistance(partner, dev.caecorthus.sparkdlc.compat.mapcontent.MapZiplineBlock.MAX_LINK_DISTANCE))) {
            partner = null;
        }
        if (partner == null) {
            player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.zipline_unconnected")
                    .formatted(Formatting.YELLOW), true);
            return true;
        }
        UUID id = player.getUuid();
        if (rides.containsKey(id)) {
            return true;
        }
        Vec3d origin = Vec3d.ofBottomCenter(pos);
        Vec3d target = Vec3d.ofBottomCenter(partner);
        double distance = origin.distanceTo(target);
        if (distance < 1.0D) {
            return true;
        }
        rides.put(id, new Ride(origin, target, distance, 0.0D));
        player.playSoundToPlayer(SoundEvents.BLOCK_CHAIN_PLACE, SoundCategory.BLOCKS, 1.0F, 1.2F);
        return true;
    }

    /**
     * Advances every ride whose rider is still one of the round's living players; anyone else —
     * dead, disconnected, spectating — drops out where the ride left them. 推进乘者仍在局内存活
     * 玩家之列的所有乘坐；其他人——死亡、断线、旁观——在乘坐离开他们的位置脱手。
     */
    void tick(List<ServerPlayerEntity> players) {
        if (rides.isEmpty()) {
            return;
        }
        Map<UUID, ServerPlayerEntity> online = new HashMap<>();
        for (ServerPlayerEntity player : players) {
            online.put(player.getUuid(), player);
        }
        rides.entrySet().removeIf(entry -> {
            ServerPlayerEntity rider = online.get(entry.getKey());
            if (rider == null) {
                return true;
            }
            Ride ride = entry.getValue().advanced();
            Vec3d position = ride.position();
            rider.setVelocity(Vec3d.ZERO);
            rider.fallDistance = 0.0F;
            rider.teleport(world, position.x, position.y, position.z,
                    java.util.Set.of(), rider.getYaw(), rider.getPitch());
            entry.setValue(ride);
            return ride.arrived();
        });
    }

    /** Whether this player is currently gliding. / 该玩家是否正在滑行。 */
    boolean riding(UUID player) {
        return rides.containsKey(player);
    }

    /** Ends every ride in place; riders keep their footing wherever the wire left them. / 原地结束所有乘坐；乘者在索道离开他们的位置站稳。 */
    void close() {
        rides.clear();
    }
}
