package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.network.packet.s2c.play.WorldBorderInitializeS2CPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.minecraft.world.border.WorldBorder;

import java.util.HashMap;
import java.util.Map;

/**
 * The closing zone of a team fight round (owner 2026-12-05: "当对局进行到 5min 时开始缩圈"). Once the round has
 * run {@link TeamFightRules#ZONE_START_TICKS} a square around the map's zone centre (the administrator's, else the
 * middle of Wathe's play area) closes from the play area's size to {@link TeamFightRules#ZONE_FINAL_SIZE} and
 * then holds; a living Operator outside it takes {@link TeamFightRules#ZONE_DAMAGE} of vanilla border damage every
 * second, which the body-health pool takes over like any other vanilla damage (whole body, credited to nobody).
 * <p>
 * The zone is shown with the vanilla world border, but only on the clients: the players of the round's world are
 * sent a border of their own, and the world's real border is neither moved nor asked, so nothing outside the round
 * is affected and the server never pushes anybody. A client stops its player at the wall from inside, which is all
 * the border does there. The border is sent again every few seconds (a client interpolates it in real time, the
 * server in ticks) and the world's real one once the round is over. State is per world, in memory only: a round that
 * comes back from a restart after the zone opened opens it again at full size and closes it in the time left.
 * <p>
 * 团队战对局的缩圈（所有者 2026-12-05：“当对局进行到 5min 时开始缩圈”）。对局进行 {@link TeamFightRules#ZONE_START_TICKS} 后，
 * 以地图缩圈圆心（管理员设定的，否则取 Wathe 游玩区域的中心）为中心的方形区域从游玩区域大小缩到
 * {@link TeamFightRules#ZONE_FINAL_SIZE}，之后保持不变；圈外存活的干员每秒受到 {@link TeamFightRules#ZONE_DAMAGE} 点原版边界
 * 伤害，由部位血量池像接管其他原版伤害一样接管（全身分摊，不记在任何人名下）。
 * <p>
 * 圈用原版世界边界显示，但只存在于客户端：对局所在世界的玩家收到的是专属于他们的边界，世界真正的边界既不移动也不被询问，因此对局之外
 * 不受任何影响，服务端也不会推挤任何人。客户端会把玩家从内侧拦在边界墙前，这就是边界在客户端的全部作用。边界每隔数秒重发一次
 * （客户端按真实时间插值，服务端按刻计算），对局结束后改发世界真正的边界。状态按世界保存，仅存于内存：缩圈开始后经历重启的对局会以
 * 完整大小重新开圈，并在剩余时间内缩完。
 */
public final class TeamFightZone {
    private static final int RESEND_INTERVAL = 100;
    private static final int WARNING_BLOCKS = 4;

    private record Zone(double centerX, double centerZ, double startSize, int startTick, int shrinkTicks) {
        double sizeAt(int roundTick) {
            return TeamFightRules.zoneSize(startSize, roundTick - startTick, shrinkTicks);
        }

        boolean contains(double x, double z, int roundTick) {
            double half = sizeAt(roundTick) / 2.0;
            return Math.abs(x - centerX) <= half && Math.abs(z - centerZ) <= half;
        }
    }

    private static final Map<RegistryKey<World>, Zone> ZONES = new HashMap<>();

    private TeamFightZone() {
    }

    /** One round tick: {@code roundTick} ticks into the round, {@code ticksLeft} on Wathe's clock. / 对局的一刻：对局已进行 {@code roundTick} 刻，Wathe 计时还剩 {@code ticksLeft} 刻。 */
    static void tick(ServerWorld world, int roundTick, int ticksLeft) {
        Zone zone = ZONES.get(world.getRegistryKey());
        if (zone == null) {
            if (roundTick == TeamFightRules.ZONE_START_TICKS - TeamFightRules.ZONE_WARNING_TICKS) {
                TeamFightService.announce(world, Text.translatable("message.sparkdlc.team_fight.zone_warning",
                        TeamFightRules.ZONE_WARNING_TICKS / 20).formatted(Formatting.YELLOW));
            }
            if (roundTick < TeamFightRules.ZONE_START_TICKS) {
                return;
            }
            zone = open(world, roundTick, ticksLeft);
            ZONES.put(world.getRegistryKey(), zone);
            TeamFightService.announce(world, Text.translatable("message.sparkdlc.team_fight.zone_closing")
                    .formatted(Formatting.RED));
            send(world, zone, roundTick);
        } else if ((roundTick - zone.startTick()) % RESEND_INTERVAL == 0) {
            send(world, zone, roundTick);
        }
        if (roundTick % TeamFightRules.ZONE_DAMAGE_INTERVAL == 0) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator()
                        && !zone.contains(player.getX(), player.getZ(), roundTick)) {
                    player.damage(world.getDamageSources().outsideBorder(), TeamFightRules.ZONE_DAMAGE);
                }
            }
        }
    }

    /** Ends the zone of {@code world} and gives its players the real border back. / 结束 {@code world} 的圈，并把真正的边界还给其中的玩家。 */
    static void end(ServerWorld world) {
        if (ZONES.remove(world.getRegistryKey()) == null) {
            return;
        }
        WorldBorderInitializeS2CPacket packet = new WorldBorderInitializeS2CPacket(world.getWorldBorder());
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.networkHandler.sendPacket(packet);
        }
    }

    /** Server stopped: no zone outlives it. / 服务器已停止：任何圈都不会留到之后。 */
    static void forgetAll() {
        ZONES.clear();
    }

    private static Zone open(ServerWorld world, int roundTick, int ticksLeft) {
        Box area = MapVariablesWorldComponent.KEY.get(world).getPlayArea();
        TeamFightMapComponent.ZoneCenter center = TeamFightMapComponent.KEY.get(world).zoneCenter();
        double centerX = center != null ? center.x() : area == null ? 0.0 : (area.minX + area.maxX) / 2.0;
        double centerZ = center != null ? center.z() : area == null ? 0.0 : (area.minZ + area.maxZ) / 2.0;
        // Wide enough to hold the whole play area from wherever the centre is. / 无论圆心在哪里，都足以容纳整个游玩区域。
        double reach = area == null ? TeamFightRules.ZONE_FINAL_SIZE : Math.max(
                Math.max(centerX - area.minX, area.maxX - centerX),
                Math.max(centerZ - area.minZ, area.maxZ - centerZ));
        double startSize = Math.max(TeamFightRules.ZONE_FINAL_SIZE, 2.0 * (reach + TeamFightRules.ZONE_MARGIN));
        return new Zone(centerX, centerZ, startSize, roundTick, TeamFightRules.zoneShrinkTicks(ticksLeft));
    }

    private static void send(ServerWorld world, Zone zone, int roundTick) {
        WorldBorder border = new WorldBorder();
        border.setCenter(zone.centerX(), zone.centerZ());
        border.setWarningBlocks(WARNING_BLOCKS);
        border.setWarningTime(0);
        double size = zone.sizeAt(roundTick);
        int ticksToGo = zone.startTick() + zone.shrinkTicks() - roundTick;
        double finalSize = Math.min(zone.startSize(), TeamFightRules.ZONE_FINAL_SIZE);
        if (ticksToGo > 0 && size > finalSize) {
            border.interpolateSize(size, finalSize, ticksToGo * 50L);
        } else {
            border.setSize(finalSize);
        }
        WorldBorderInitializeS2CPacket packet = new WorldBorderInitializeS2CPacket(border);
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.networkHandler.sendPacket(packet);
        }
    }
}
