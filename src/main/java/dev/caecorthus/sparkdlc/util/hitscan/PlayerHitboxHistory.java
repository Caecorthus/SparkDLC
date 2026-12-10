package dev.caecorthus.sparkdlc.util.hitscan;

import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-thread ring buffer of every player's hitbox at the end of each server tick, used only by lag-compensated
 * hitscan weapons and the Potion Gunner shell's in-flight player check. In-memory and transient: no NBT, no sync, no
 * packets; dropped on disconnect and server stop.
 * Client paths (crosshair hints) keep using current volumes ({@link PlayerHitVolumes#current}), because the client
 * already sees the delayed positions. With health mode on the volumes are the body-part boxes (owner 2026-12-03).
 * 仅在服务端线程维护的环形缓冲，记录每名玩家在每个服务端刻结束时的碰撞箱，只供延迟补偿的即时射线武器与药炮手炮弹的
 * 飞行中玩家判定使用。
 * 纯内存、临时：不写 NBT、不同步、不发数据包；断线与服务端停止时清除。客户端路径（准星提示）仍使用当前体积
 * （{@link PlayerHitVolumes#current}），因为客户端看到的本就是延迟后的位置。健康模式开启时，体积为身体部位箱体（所有者
 * 2026-12-03）。
 */
public final class PlayerHitboxHistory {
    private static final Map<UUID, ArrayDeque<Sample>> HISTORY = new HashMap<>();
    private static boolean registered;

    private PlayerHitboxHistory() {
    }

    /**
     * {@code hittable}: neither spectator nor creative nor under the Last Escape trait when recorded. Wathe-dead
     * players, Rift Gate occupants and swallowed players are spectators, so their boxes from that time are never
     * projectile hit volumes.
     * {@code hittable}：记录时既非旁观、也非创造模式、也不处于最后逃脱词条之下。Wathe 判定死亡的玩家、裂隙门内的玩家
     * 与被吞下的玩家都是旁观者，因此他们那段时间的箱体永远不会成为投射物命中体积。
     */
    private record Sample(int tick, RegistryKey<World> world, Box box, boolean hittable) {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(PlayerHitboxHistory::record);
        // Fabric may fire DISCONNECT on the Netty thread; the map is only touched on the server thread.
        // Fabric 可能在 Netty 线程触发 DISCONNECT；该映射只在服务端线程访问。
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID uuid = handler.getPlayer().getUuid();
            server.execute(() -> HISTORY.remove(uuid));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> HISTORY.clear());
    }

    /**
     * Lag-compensated hit volumes of {@code target} as {@code shooter} saw it: the current volumes plus the recorded
     * ones inside the shooter's rewind window, swept between ticks and grown by the weapon's {@code baseExpansion}
     * only. The volumes are the vanilla box, or with health mode on the nine body-part boxes, each part swept on its
     * own from tick to tick ({@link PlayerHitVolumes}).
     * {@code shooter} 所见的 {@code target} 延迟补偿命中体积：当前体积加射手回溯窗口内的历史体积，在相邻刻之间扫掠，
     * 只按武器自身的 {@code baseExpansion} 扩大。体积为原版碰撞箱；健康模式开启时为九个身体部位箱体，每个部位各自在相邻刻之间
     * 扫掠（{@link PlayerHitVolumes}）。
     */
    public static List<Box> hitVolumes(ServerPlayerEntity shooter, PlayerEntity target, double baseExpansion) {
        return volumes(target, recent(shooter.getServer(), target,
                HitscanLagRules.rewindTicks(shooter.networkHandler.getLatency()), false), baseExpansion);
    }

    /**
     * Lag-compensated hit volumes of {@code target} for a projectile that its shooter's client also simulates (the
     * Potion Gunner shell). That client draws the projectile and the other players both about half a round trip late,
     * so the ping cancels out: only the ping-independent view delay
     * ({@link HitscanLagRules#CLIENT_VIEW_DELAY_TICKS}) is rewound, counted back from the tick being checked. The
     * history also stops at the first box the target could not be hit in, and at the first jump
     * ({@link HitscanLagRules#connectedPrefix}), so a projectile never hits a spot the target left by teleport or gate.
     * With health mode on the volumes are the body-part boxes over that same stretch of history.
     * 射手客户端同样会模拟的投射物（药炮手炮弹）对 {@code target} 的延迟补偿命中体积。该客户端绘制投射物与其他玩家时
     * 都约晚半个往返延迟，二者相互抵消：只回溯与延迟无关的视图滞后（{@link HitscanLagRules#CLIENT_VIEW_DELAY_TICKS}），
     * 从正在检测的这一刻往回计算。历史还会在第一个目标不可被命中的箱体处、以及第一次跳变处
     * （{@link HitscanLagRules#connectedPrefix}）停止，因此投射物不会命中目标经传送或裂隙门离开的位置。
     * 健康模式开启时，体积为同一段历史上的身体部位箱体。
     */
    public static List<Box> projectileHitVolumes(PlayerEntity target, double baseExpansion) {
        List<Recent> recent = recent(target.getServer(), target, HitscanLagRules.CLIENT_VIEW_DELAY_TICKS, true);
        int connected = HitscanLagRules.connectedPrefix(boxesOf(recent)).size();
        return volumes(target, recent.subList(0, connected), baseExpansion);
    }

    /**
     * One moment of {@code target}'s history: the tick it was recorded at ({@link #LIVE} for the current one) and its
     * vanilla box then. / {@code target} 历史中的一个时刻：记录时的刻（当前时刻为 {@link #LIVE}）及当时的原版碰撞箱。
     */
    private record Recent(int tick, Box box) {
    }

    private static final int LIVE = Integer.MIN_VALUE;

    /**
     * The swept, grown volumes of {@code recent} (newest first). With health mode off, the vanilla boxes. With it on,
     * one track per body part (the part's box at each moment, the current pose then the poses
     * {@code health.hitbox.BodyPoseHistory} kept at the same ticks), each swept like the vanilla box; a moment without
     * a kept pose ends every track there.
     * {@code recent}（最新在前）经扫掠与扩大后的体积。健康模式关闭时为原版碰撞箱。开启时每个身体部位一条轨迹（该部位在各时刻
     * 的箱体：当前姿态，然后是 {@code health.hitbox.BodyPoseHistory} 在相同刻记录的姿态），每条轨迹与原版碰撞箱一样扫掠；
     * 某一时刻没有记录的姿态时，所有轨迹都在此结束。
     */
    private static List<Box> volumes(PlayerEntity target, List<Recent> recent, double expansion) {
        if (!PlayerHitVolumes.usesBodyParts(target.getWorld())) {
            return HitscanLagRules.sweptVolumes(boxesOf(recent), expansion);
        }
        List<List<Box>> tracks = new ArrayList<>();
        for (Recent moment : recent) {
            List<Box> parts = moment.tick() == LIVE
                    ? PlayerHitVolumes.current(target)
                    : PlayerHitVolumes.recordedParts(target, moment.tick());
            if (parts == null) {
                break;
            }
            // A moment with another number of volumes is another body (a whole-body volume began or ended,
            // BodyHitboxes.registerWholeBody): its boxes are no earlier position of these parts, so the tracks end.
            // 体积数量不同的时刻是另一种身体（整体体积开始或结束，见 BodyHitboxes.registerWholeBody）：它的箱体不是这些部位更早的位置，
            // 因此所有轨迹在此结束。
            if (!tracks.isEmpty() && parts.size() != tracks.size()) {
                break;
            }
            for (int part = 0; part < parts.size(); part++) {
                if (tracks.size() <= part) {
                    tracks.add(new ArrayList<>());
                }
                tracks.get(part).add(parts.get(part));
            }
        }
        List<Box> volumes = new ArrayList<>();
        for (List<Box> track : tracks) {
            volumes.addAll(HitscanLagRules.sweptVolumes(track, expansion));
        }
        return volumes;
    }

    private static List<Box> boxesOf(List<Recent> recent) {
        List<Box> boxes = new ArrayList<>(recent.size());
        for (Recent moment : recent) {
            boxes.add(moment.box());
        }
        return boxes;
    }

    /**
     * Newest first: the current box, then recorded boxes no older than the rewind window, stopping at a dimension
     * change (and, with {@code hittableOnly}, at the first box the target could not be hit in).
     * 最新在前：当前箱体，然后是不早于回溯窗口的历史箱体，遇到维度变化即停止（{@code hittableOnly} 时也在第一个目标不可被
     * 命中的箱体处停止）。
     */
    private static List<Recent> recent(@Nullable MinecraftServer server, PlayerEntity target, int rewindTicks,
                                       boolean hittableOnly) {
        List<Recent> recent = new ArrayList<>();
        recent.add(new Recent(LIVE, target.getBoundingBox()));
        ArrayDeque<Sample> samples = HISTORY.get(target.getUuid());
        if (samples == null || server == null) {
            return recent;
        }
        int oldestTick = server.getTicks() - rewindTicks;
        RegistryKey<World> world = target.getWorld().getRegistryKey();
        for (Sample sample : samples) {
            if (sample.tick() < oldestTick || !sample.world().equals(world) || (hittableOnly && !sample.hittable())) {
                break;
            }
            recent.add(new Recent(sample.tick(), sample.box()));
        }
        return recent;
    }

    private static void record(MinecraftServer server) {
        int tick = server.getTicks();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            ArrayDeque<Sample> samples = HISTORY.computeIfAbsent(player.getUuid(), uuid -> new ArrayDeque<>());
            samples.addFirst(new Sample(tick, player.getWorld().getRegistryKey(), player.getBoundingBox(),
                    !player.isSpectator() && !player.isCreative()
                            && !SparkTraitsApi.isLastEscapeActive(player)));
            while (samples.size() > HitscanLagRules.HISTORY_TICKS) {
                samples.removeLast();
            }
        }
    }
}
