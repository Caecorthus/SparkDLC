package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.navigation.TaskNavigationService;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/**
 * Owner-only glow targets of the scene tasks (transport, pray, minigame), following the same B-key navigation
 * switch as the native task trail. The switch the client pressed is never trusted: {@link TaskNavigationService#isEnabled}
 * reads the control state that survived the round/request validation, and only while it reports enabled does this
 * service compute or refresh a target. Everything else — which task, how far along it is — is read from the
 * server-authoritative {@link MapTaskPlayerComponent}: a transport task in progress 0 points at the nearest start
 * crate, after pickup (progress ≥ 1) at the nearest end crate; a pray task at the nearest statue; a minigame task at
 * the nearest quest block of its exact kind. Nothing is searched or adjudicated on the client.
 * 场景任务（运输、祷告、小游戏）的仅本人 glow 目标，与原生任务路线跟随同一个 B 键导航开关。客户端按下过开关
 * 本身绝不作为依据：{@link TaskNavigationService#isEnabled} 读取的是通过回合/请求校验的控制状态，只有它报告
 * 开启时本服务才计算或刷新目标。其余一切——任务是哪个、进行到哪一步——都读服务端权威的
 * {@link MapTaskPlayerComponent}：运输任务进度 0 指向最近的起点箱，取件后（进度 ≥ 1）指向最近的终点箱；
 * 祷告任务指向最近的神像；小游戏任务指向与其类型精确一致的最近任务方块。客户端绝不参与搜索或裁决。
 *
 * <p>Bounded work: players are processed round-robin, each one re-evaluated every {@link #INTERVAL_TICKS} ticks, and
 * each evaluation scans at most one fresh section through {@link MapTaskPoints#scanLoaded} (its own 1.5 ms budget)
 * plus one validated snapshot memoised per world per tick. A packet goes out only when the answer changes, only to
 * the owner, and a monotonically increasing sequence inside the connection keeps a stale or duplicated packet from
 * overwriting a newer answer. There is no heartbeat: a dropped or outdated update is corrected by the next scheduled
 * evaluation, and every removal path (task finished, death, world change, disconnect, the switch turned off, the
 * round ending) reverts to the same "no target" answer the next evaluation converges on — the client's own session
 * reset covers the wire cases (disconnect, dimension change).</p>
 * 有界工作：玩家按轮询处理，每名玩家每 {@link #INTERVAL_TICKS} 刻重新评估一次，每次评估最多经
 * {@link MapTaskPoints#scanLoaded} 扫描一个新区段（其自带 1.5 ms 预算）外加一份按世界每刻记忆化的校验快照。
 * 数据包只在答案变化时发出、只发给本人，连接内单调递增的序号使过期或重复的包无法覆盖更新的答案。没有心跳：
 * 丢失或过时的更新由下一次例行评估纠正，而每一条移除路径（任务完成、死亡、换世界、断线、关闭开关、回合结束）
 * 都会在下一次评估收敛到同一个"无目标"答案——线路上的情况（断线、切换维度）由客户端自己的会话重置覆盖。
 *
 * <p>A failure inside one player's evaluation is logged once and stops guidance for that player until they leave or
 * the round restarts them as a new entity; it never escapes into the server tick and never touches anyone else.
 * 一名玩家评估内部的失败只记录一次日志并停止该玩家的引导，直到其离开或回合以新实体重新开始；失败绝不抛进服务端
 * tick，也不波及其他人。</p>
 */
public final class MapTaskGuidance {
    /** Ticks between two evaluations of the same player. / 同一玩家两次评估的间隔刻数。 */
    private static final int INTERVAL_TICKS = 10;
    private static final Map<UUID, Sent> SENT = new HashMap<>();
    private static final Map<UUID, Boolean> FAILED = new HashMap<>();
    /** Validated point snapshots, memoised for one server tick across all processed players. / 校验过的点位快照，在一个服务端刻内跨玩家记忆化。 */
    private static final Map<ServerWorld, List<MapTaskPoints.Point>> SNAPSHOTS = new HashMap<>();
    private static long snapshotTick = Long.MIN_VALUE;
    private static int cursor;
    private static boolean registered;

    /**
     * One immutable answer as it went onto the wire: whether a target exists, its stable kind string and position,
     * and the sequence the packet carried. / 上线时的答案快照：目标是否存在、其稳定类型字符串与位置，以及数据包
     * 携带的序号。
     */
    public record Sent(boolean present, String kind, BlockPos pos, int sequence) {
    }

    private MapTaskGuidance() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playS2C().register(MapTaskGuidanceS2CPacket.ID, MapTaskGuidanceS2CPacket.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(MapTaskGuidance::tick);
        ServerDisconnectCleanup.register((player, server) -> {
            SENT.remove(player.getUuid());
            FAILED.remove(player.getUuid());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            SENT.clear();
            FAILED.clear();
            SNAPSHOTS.clear();
            snapshotTick = Long.MIN_VALUE;
        });
    }

    static void forget(ServerWorld world) {
        // Another navigation query may never arrive after the last player leaves.
        // 最后一名玩家离开后，可能不会再有导航查询来刷新快照。
        SNAPSHOTS.remove(world);
    }

    private static void tick(MinecraftServer server) {
        List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();
        if (players.isEmpty()) {
            cursor = 0;
            return;
        }
        int count = players.size();
        int batch = Math.max(1, (count + INTERVAL_TICKS - 1) / INTERVAL_TICKS);
        cursor = Math.floorMod(cursor, count);
        for (int index = 0; index < batch; index++) {
            ServerPlayerEntity player = players.get((cursor + index) % count);
            try {
                evaluate(server, player);
            } catch (RuntimeException failure) {
                if (!FAILED.containsKey(player.getUuid())) {
                    FAILED.put(player.getUuid(), Boolean.TRUE);
                    SparkDLC.LOGGER.error("Map task guidance failed for {}; guidance stopped for this player",
                            player.getUuid(), failure);
                }
                SENT.remove(player.getUuid());
            }
        }
        cursor = (cursor + batch) % count;
    }

    /**
     * One evaluation of one player: recompute the desired answer from live authoritative state and send it when it
     * differs from what was last sent. A wrong answer can therefore never persist: whatever happened to the task,
     * the switch or the world, at most {@link #INTERVAL_TICKS} ticks later the evaluation sees it.
     * 对一名玩家的一次评估：从实时权威状态重算期望答案，与上次发送不同才发出。因此错误答案绝不可能存留：
     * 任务、开关或世界无论发生什么，至多 {@link #INTERVAL_TICKS} 刻后评估就会看到。
     */
    private static void evaluate(MinecraftServer server, ServerPlayerEntity player) {
        if (server.getPlayerManager().getPlayer(player.getUuid()) != player || FAILED.containsKey(player.getUuid())) {
            SENT.remove(player.getUuid());
            return;
        }
        String kind = "";
        BlockPos pos = BlockPos.ORIGIN;
        // A client that cannot receive the channel never drives a scan; when it still holds a sent answer (the
        // channel arrived after the first updates) the state machine below still converges. / 收不到该通道的客户端
        // 绝不驱动扫描；当它仍持有已发送的答案（通道在首批更新之后才到达）时，下面的状态机仍会收敛。
        boolean canSend = ServerPlayNetworking.canSend(player, MapTaskGuidanceS2CPacket.ID);
        if (canSend && TaskNavigationService.isEnabled(player)) {
            MapTaskPlayerComponent state = MapTaskPlayerComponent.KEY.get(player);
            ServerWorld world = player.getServerWorld();
            // The task identity must belong to the world the player stands in: the component carries its owning
            // world's id, and anything else is a stale assignment its own service is about to clear — never a
            // target. / 任务身份必须属于玩家所在的世界：组件携带着其所属世界的 id，除此之外都是任务服务自己即将
            // 清除的过期分配——绝不可能成为目标。
            if (state.taskId() != null && !state.scene().isEmpty()
                    && world.getRegistryKey().getValue().toString().equals(state.world)) {
                MapTaskPoints.scanLoaded(world, player.getBlockPos(), 1);
                String wantedKind = targetKind(state.scene(), state.progress());
                BlockPos found = wantedKind.isEmpty() ? null
                        : selectTarget(snapshot(world, server), player.getBlockPos(), wantedKind);
                // A warm-up counts only at the stove the player lit, so that stove stays the target while it stands.
                // 取暖只在玩家点燃的那座炉灶计数，因此只要它还在，目标就保持为它。
                BlockPos anchor = state.stove;
                if ("light_stove".equals(wantedKind) && anchor != null && world.isChunkLoaded(anchor)
                        && "light_stove".equals(MapTaskPoints.pointKind(world.getBlockState(anchor)))) {
                    found = anchor;
                }
                if (found != null) {
                    kind = wantedKind;
                    pos = found;
                }
            }
        }
        Sent previous = SENT.get(player.getUuid());
        boolean present = !kind.isEmpty();
        if (previous != null && previous.present() == present
                && (!present || previous.kind().equals(kind) && previous.pos().equals(pos))) {
            return;
        }
        if (previous == null && !present) {
            // Nothing was ever sent and there is nothing to show: no packet, and the next evaluation re-checks.
            // 从未发送且本就无目标：不发包，下一次评估再检查。
            return;
        }
        int sequence = (previous == null ? 0 : previous.sequence()) + 1;
        if (!canSend) {
            return;
        }
        SENT.put(player.getUuid(), new Sent(present, kind, pos, sequence));
        ServerPlayNetworking.send(player, new MapTaskGuidanceS2CPacket(
                worldId(player), sequence, present, kind, present ? pos : BlockPos.ORIGIN));
    }

    private static net.minecraft.util.Identifier worldId(ServerPlayerEntity player) {
        return player.getServerWorld().getRegistryKey().getValue();
    }

    /** The point snapshot of one world, computed once per server tick and shared by the players evaluated in it. / 一个世界的点位快照，每个服务端刻计算一次。 */
    private static List<MapTaskPoints.Point> snapshot(ServerWorld world, MinecraftServer server) {
        if (snapshotTick != server.getTicks()) {
            snapshotTick = server.getTicks();
            SNAPSHOTS.clear();
        }
        return SNAPSHOTS.computeIfAbsent(world, MapTaskPoints::snapshot);
    }

    /**
     * The kind of point the current step of a scene task needs: the transport task points at its start crate until
     * the package is picked up (progress 0), then at its end crate; pray and minigame kinds never change within a
     * task. Anything unrecognised yields no target at all. / 场景任务当前步骤需要的点位类型：运输任务在取件前
     * （进度 0）指向起点箱，之后指向终点箱；祷告与小游戏类型在任务内不变。无法识别的场景不产生任何目标。
     */
    public static String targetKind(String scene, int progress) {
        if ("transport".equals(scene)) {
            return progress <= 0 ? "transport_start" : "transport_end";
        }
        if (scene != null && MapTaskPoints.SINGLE_POINT_SCENES.containsKey(scene)) {
            return scene;
        }
        if (scene != null && scene.startsWith("minigame:")) {
            return scene;
        }
        return "";
    }

    /**
     * The nearest cached point of the wanted kind to {@code center}, or null when the cache holds none. Pure: no
     * world access, no scanning — the caller feeds the validated snapshot. / 距 {@code center} 最近的所需类型缓存
     * 点位，缓存中没有时为 null。纯函数：不访问世界、不做扫描——由调用方提供校验过的快照。
     */
    public static BlockPos selectTarget(List<MapTaskPoints.Point> points, BlockPos center, String kind) {
        if (kind == null || kind.isEmpty()) {
            return null;
        }
        BlockPos nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (MapTaskPoints.Point point : points) {
            if (!kind.equals(point.kind())) {
                continue;
            }
            double distance = point.pos().getSquaredDistance(center);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = point.pos();
            }
        }
        return nearest == null ? null : nearest.toImmutable();
    }

    /**
     * The update last sent to this player, for tests and audits; null while nothing was sent (or after the entry was
     * dropped with the player). The record is immutable and shared by reference on purpose — it must be exactly what
     * went onto the wire. / 最近一次发给该玩家的更新，供测试与审计使用；从未发送（或条目随玩家移除）时为 null。
     * 该记录不可变且有意按引用共享——它必须正是当时上线的那一份。
     */
    public static Sent lastSent(UUID player) {
        return SENT.get(player);
    }

    /**
     * Runs the round-robin tick once, exposed for GameTest drivers that need deterministic timing instead of waiting
     * for the server's own tick chain. Identical bounds and ordering apply. / 手动运行一次轮询 tick，供需要确定性
     时序而不是等待服务端自身 tick 链的 GameTest 驱动使用。边界与顺序完全相同。
     */
    public static void tickForTesting(MinecraftServer server) {
        tick(server);
    }

    /** Drops every remembered answer and failure mark; for tests. / 丢弃所有已记忆的答案与失败标记；供测试使用。 */
    public static void resetForTesting() {
        SENT.clear();
        FAILED.clear();
        SNAPSHOTS.clear();
        snapshotTick = Long.MIN_VALUE;
        cursor = 0;
    }
}
