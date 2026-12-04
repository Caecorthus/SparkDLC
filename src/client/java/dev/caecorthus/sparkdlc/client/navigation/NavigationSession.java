package dev.caecorthus.sparkdlc.client.navigation;

import dev.caecorthus.sparkdlc.navigation.NavigationStatus;
import dev.caecorthus.sparkdlc.navigation.TaskNavigationPackets;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * The one mutable session store of the client task navigation: the latest accepted server snapshot, the projection
 * cache derived from it and the small local bookkeeping around the toggle key. Everything in here is written and read
 * on the client thread only; receivers hand their payload over to that thread before touching it. A fresh session
 * (JOIN, DISCONNECT, another dimension) goes through {@link #resetConnection()}, a new server round through the round
 * edge inside {@link #accept}.
 * 客户端任务导航唯一的可变会话存储：最近接受的服务端快照、由它推导的投影缓存，以及开关按键附近少量本地簿记。
 * 其中一切都在客户端线程上读写；接收器先把负载交给该线程才触碰它。新会话（JOIN、DISCONNECT、切换维度）一律经过
 * {@link #resetConnection()}，新的服务端回合经过 {@link #accept} 内的回合边缘。
 *
 * <p>Three tokens guard staleness. {@code round} is the server's per-connection lifecycle token: a snapshot carrying a
 * different round clears the intent, the sequence and the request counter of the previous round before it is applied.
 * {@code sequence} orders snapshots inside one round. {@code request} is the client's own incrementing press counter,
 * echoed back by the server: a snapshot echoing an older request than the local one is the answer to a stale toggle
 * (typically an enabling ACK that only now arrives after the player already switched off again) and is dropped.
 * 三个令牌负责识别过期。{@code round} 是服务端的连接内生命周期令牌：携带不同 round 的快照在应用前先清除上一个回合的
 * 意图、序号与请求计数。{@code sequence} 在单个回合内为快照排序。{@code request} 是客户端自己的递增按键计数，由服务端
 * 回显：回显的请求号早于本地请求号的快照是对过期开关的应答（典型情形是开启的 ACK 在玩家已经再次关闭之后才到达），
 * 直接丢弃。</p>
 */
final class NavigationSession {
    private NavigationSession() {
    }

    /** The round token of the current server round, and whether any round has been adopted yet. / 当前服务端回合令牌。 */
    static long round;
    static boolean roundKnown;

    /**
     * The client's own press counter within the current round: incremented before every Toggle send, reset to 0 when
     * a new round is adopted. {@code lastRequest == 0} means nothing was asked this round.
     * 客户端在当前回合内的按键计数：每次发送 Toggle 前递增，采用新回合时归零。{@code lastRequest == 0} 表示本回合尚未请求。
     */
    static int lastRequest;

    /**
     * The newest sequence this round has ever accepted, kept independently of the routed view: clearing the view for a
     * key press must not make an older or equal sequence acceptable again. -1 while nothing arrived this round.
     * 本回合接受过的最新 sequence，独立于路线表现保存：按键清理表现后，更旧的 sequence 绝不能重新变得可接受。
     * 本回合尚无任何快照时为 -1。
     */
    static int newestSequence = -1;

    /** Snapshot fields, valid only while {@link #hasSnapshot} is true. / 快照字段，仅在 {@link #hasSnapshot} 为 true 时有效。 */
    static boolean hasSnapshot;
    static Identifier snapshotWorld;
    static boolean snapshotEnabled;
    static NavigationStatus snapshotStatus = NavigationStatus.IDLE;
    static int snapshotTask = -1;
    static BlockPos snapshotGoal = BlockPos.ORIGIN;
    static float snapshotDistance;
    static List<Vec3d> snapshotPath = List.of();

    /** Derived per-snapshot cache; rebuilt when a snapshot is accepted, dropped with the session. / 由快照派生的缓存。 */
    static double[] pathCumulative = new double[0];

    /** Per-tick projection cache, refreshed from the local position; invalid while {@link #projectionFresh} is false. / 每刻投影缓存。 */
    static boolean projectionFresh;
    private static Vec3d projectionPosition;
    /** Changes only with the tracked target or navigation lifecycle, never with a route window. */
    static long trailGeneration;
    static double projectionArc;
    static Vec3d projectionPoint = Vec3d.ZERO;
    static double projectionDeviation;
    static double remainingDistance;

    /** The arrow's per-tick look-ahead target, cached with the projection so the render frame never walks the path. / 箭头前瞻点缓存。 */
    static Vec3d arrowTarget = Vec3d.ZERO;

    /**
     * The toggle the player last asked for with the key, or the server's last known answer once it arrives. Drives
     * what the next press sends: the key always transmits the explicit opposite of this value, so two presses can
     * never flip the same switch twice by accident.
     * 玩家按键最后要求的开关状态，或服务端最近给出的答案到达后改为该答案。它决定下一次按键发送什么：按键总是发送此值的
     * 显式取反，因此两次按下绝不会意外地把同一个开关翻转两次。
     */
    static boolean toggleOn;

    /**
     * Full connection reset: JOIN, DISCONNECT and a dimension change land here. The round token is dropped too —
     * the new session re-earns it from the server's OFF handshake before the first ACTIVE tick.
     * 完整连接重置：JOIN、DISCONNECT 与切换维度落到这里。round 令牌一并丢弃——新会话在第一个 ACTIVE tick 之前通过
     * 服务端的 OFF 握手重新取得它。
     */
    static void resetConnection() {
        round = 0L;
        roundKnown = false;
        lastRequest = 0;
        clearRoundState();
        toggleOn = false;
    }

    /** The per-round part of the session state, shared by the connection reset and the round edge. / 回合级状态。 */
    private static void clearRoundState() {
        newestSequence = -1;
        hasSnapshot = false;
        snapshotWorld = null;
        snapshotEnabled = false;
        snapshotStatus = NavigationStatus.IDLE;
        snapshotTask = -1;
        snapshotGoal = BlockPos.ORIGIN;
        snapshotDistance = 0.0F;
        snapshotPath = List.of();
        pathCumulative = new double[0];
        projectionFresh = false;
        projectionPosition = null;
        trailGeneration++;
        projectionArc = 0.0;
        projectionPoint = Vec3d.ZERO;
        projectionDeviation = 0.0;
        remainingDistance = 0.0;
        arrowTarget = Vec3d.ZERO;
    }

    /**
     * Accepts a snapshot packet on the client thread. The round edge runs first: a different round clears the intent
     * and both counters of the round it replaces. Then the staleness rules drop what the round edge alone cannot
     * catch — an older sequence inside the same round, or an echo of a request older than the local press counter —
     * and finally the dimension test drops a late snapshot of a world the player already left. Returns false when the
     * packet was dropped.
     * 在客户端线程上接受一份快照包。回合边缘最先执行：不同的 round 先清除被替换回合的意图与两个计数。然后过期规则
     * 丢弃回合边缘抓不到的内容——同回合中更旧的 sequence，或回显早于本地按键计数的 request——最后维度校验丢弃玩家
     * 已离开世界的迟到快照。数据包被丢弃时返回 false。
     */
    static boolean accept(TaskNavigationPackets.Snapshot packet, Identifier currentDimension) {
        if (packet == null || packet.status() == null || packet.world() == null) {
            return false;
        }
        // The round token is monotone inside one connection, so anything older than the adopted round is a stale
        // packet of a finished round: dropping it before the round edge keeps it from wiping the new round's intent.
        // round 令牌在同一连接内单调递增，因此任何早于已采用 round 的包都是已结束回合的过期包：在回合边缘之前丢弃，
        // 使其无法清掉新回合的意图。
        if (roundKnown && packet.round() < round) {
            return false;
        }
        if (!roundKnown || packet.round() != round) {
            adoptRound(packet.round());
        }
        if (packet.request() < lastRequest) {
            return false;
        }
        if (packet.sequence() < newestSequence) {
            return false;
        }
        if (!packet.world().equals(currentDimension)) {
            return false;
        }
        boolean sameTarget = hasSnapshot && snapshotEnabled && packet.enabled()
                && snapshotWorld.equals(packet.world()) && snapshotTask == packet.task()
                && snapshotGoal.equals(packet.goal());
        boolean retainRoute = sameTarget && packet.status() == NavigationStatus.SEARCHING
                && packet.path().isEmpty() && !snapshotPath.isEmpty();
        boolean hadProjection = projectionFresh;
        Vec3d position = projectionPosition;
        if (!sameTarget) trailGeneration++;
        newestSequence = packet.sequence();
        hasSnapshot = true;
        snapshotWorld = packet.world();
        snapshotEnabled = packet.enabled();
        snapshotStatus = packet.status();
        snapshotTask = packet.task();
        snapshotGoal = packet.goal() == null ? BlockPos.ORIGIN : packet.goal().toImmutable();
        if (!retainRoute) {
            snapshotDistance = packet.distance();
            List<Vec3d> path = packet.path() == null ? List.of() : List.copyOf(packet.path());
            if (!snapshotPath.equals(path)) {
                snapshotPath = path;
                pathCumulative = NavigationPath.cumulativeLengths(snapshotPath);
            }
        }
        projectionFresh = false;
        if (hadProjection && position != null && packet.enabled() && !snapshotPath.isEmpty()
                && (packet.status() == NavigationStatus.FOLLOWING || packet.status() == NavigationStatus.ARRIVED || retainRoute)) {
            refreshProjection(position);
        }
        toggleOn = packet.enabled();
        return true;
    }

    /**
     * Round edge: the intent, the request counter and every routed view of the previous round are cleared before the
     * new round's first snapshot applies. {@code toggleOn} returns to off because each round starts navigated off.
     * 回合边缘：被替换回合的意图、请求计数与全部路线表现在新回合的第一个快照应用前清除。{@code toggleOn} 回到关闭，
     * 因为每个回合都从导航关闭开始。
     */
    private static void adoptRound(long newRound) {
        round = newRound;
        roundKnown = true;
        lastRequest = 0;
        clearRoundState();
        toggleOn = false;
    }

    /**
     * Clears only the routed view (the path, the projection, the status display), keeping the round token, the
     * request counter and the toggle bookkeeping: both pressing on and pressing off land here, and the acknowledgement
     * of either must not be mistaken for a stale one.
     * 只清理路线表现（路径、投影、状态显示），保留 round 令牌、请求计数与开关簿记：按下开启与按下关闭都会经过这里，
     * 二者的应答都必须能被识别。
     */
    static void clearRouteView() {
        hasSnapshot = false;
        snapshotStatus = NavigationStatus.IDLE;
        snapshotTask = -1;
        snapshotPath = List.of();
        pathCumulative = new double[0];
        snapshotDistance = 0.0F;
        projectionFresh = false;
        projectionPosition = null;
        trailGeneration++;
        remainingDistance = 0.0;
        arrowTarget = Vec3d.ZERO;
    }

    /**
     * Recomputes the projection cache from the current position. Called once per client tick while a route exists;
     * the render frame then only reads these fields and never walks the path itself. The remaining length subtracts
     * the walked arc from the server's {@code distance}, which is the full remainder from the sent path's start to the
     * final goal — not merely the length of the sent window — so a windowed long route still counts down to the goal.
     * The arrow's look-ahead target is refreshed here for the same reason.
     * 依据当前位置重算投影缓存。存在路线时每个客户端刻调用一次；渲染帧随后只读取这些字段，绝不自行遍历路线。剩余路程
     * 从服务端的 {@code distance}（从下发路径起点到最终目标的完整剩余路程，而非下发窗口本身的长度）减去已走弧长，
     * 因此分窗口下发的长路线仍会朝着目标递减。箭头的前瞻目标点也在这里刷新。
     */
    static void refreshProjection(Vec3d position) {
        projectionPosition = position;
        NavigationPath.Projection projection = NavigationPath.project(snapshotPath, pathCumulative, position);
        projectionArc = projection.arcLength();
        projectionPoint = projection.point();
        projectionDeviation = projection.deviation();
        remainingDistance = Math.max(0.0, snapshotDistance - projectionArc) + projection.deviation();
        arrowTarget = computeArrowTarget(position);
        projectionFresh = true;
    }

    /** The next point on the current leg, capped at the next unpassed corner and the legal route endpoint. */
    private static Vec3d computeArrowTarget(Vec3d position) {
        if (snapshotPath.isEmpty()) return Vec3d.ofCenter(snapshotGoal);
        double total = pathCumulative[pathCumulative.length - 1];
        double aheadArc = Math.min(total, projectionArc + 4.0);
        double turnArc = NavigationPath.nextTurnArc(snapshotPath, pathCumulative, projectionArc);
        if (turnArc >= 0.0) aheadArc = Math.min(aheadArc, turnArc);
        Vec3d ahead = NavigationPath.at(snapshotPath, pathCumulative, aheadArc);
        return ahead == null ? snapshotPath.getLast() : ahead;
    }
}
