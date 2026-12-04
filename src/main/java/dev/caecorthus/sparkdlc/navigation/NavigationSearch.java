package dev.caecorthus.sparkdlc.navigation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.PriorityQueue;

/**
 * A resumable nearest-goal search (Dijkstra over opaque long node keys): {@link #advance} settles a bounded number of
 * queue entries per call and keeps everything for the next one, so a search can be spread over many ticks. No world or
 * rendering types cross this interface. A goal is only reported when no node nearer than it was left half-explored
 * for missing terrain; otherwise the answer could be wrong and the search reports WAITING_FOR_TERRAIN instead.
 * 可恢复的最近目标搜索（在不透明 long 节点键上做 Dijkstra）：advance 每次调用定居有限数量的队列项，并为下一次保留一切，
 * 因此一次搜索可以分摊到多个 tick。没有任何世界或渲染类型穿过这个接口。只有当没有比目标更近的节点因地形缺失而只探索
 * 了一半时才报告目标；否则答案可能是错的，搜索改为报告 WAITING_FOR_TERRAIN。
 */
public final class NavigationSearch {
    /**
     * SEARCHING: more work is needed. FOUND: the nearest goal and its path are known. UNREACHABLE: every reachable
     * node was settled without a goal. WAITING_FOR_TERRAIN: the answer depends on terrain that has not loaded yet.
     * SEARCHING：还需要更多工作。FOUND：已知最近目标及其路径。UNREACHABLE：所有可达节点都已定居但没有目标。
     * WAITING_FOR_TERRAIN：答案取决于尚未加载的地形。
     */
    public enum State { SEARCHING, FOUND, UNREACHABLE, WAITING_FOR_TERRAIN }

    /** Receives one outgoing edge: destination node and a positive, finite step cost. / 接收一条出边：目标节点与正的有限步进代价。 */
    @FunctionalInterface
    public interface EdgeVisitor {
        void accept(long destination, double distance);
    }

    /** The graph being searched; node keys are whatever the graph mints. / 被搜索的图；节点键由图自行铸造。 */
    public interface Graph {
        /** Whether a settled node is a goal; asked once per settled node. / 已定居节点是否为目标；每个定居节点问一次。 */
        boolean isGoal(long node);

        /**
         * Discards an infeasible or dominated resource label before it can become a goal.
         * 在资源标签成为目标之前丢弃不可行或被支配的标签。
         */
        default boolean settle(long node, double distance) { return true; }

        /**
         * Reports every edge out of the node; returns false when a potential exit requires terrain that has not
         * loaded yet. / 报告该节点的每条出边；某个潜在出口需要尚未加载的地形时返回 false。
         */
        boolean expand(long node, EdgeVisitor edges);
    }

    private record Entry(long node, double distance, long order) implements Comparable<Entry> {
        @Override
        public int compareTo(Entry other) {
            int distanceOrder = Double.compare(distance, other.distance);
            return distanceOrder != 0 ? distanceOrder : Long.compare(order, other.order);
        }
    }

    private record Visit(double distance, long parent) {}

    private final Graph graph;
    private final long start;
    private final PriorityQueue<Entry> open = new PriorityQueue<>();
    private final Map<Long, Visit> best = new HashMap<>();
    private State state = State.SEARCHING;
    private OptionalLong goal = OptionalLong.empty();
    private List<Long> path = List.of();
    private double distance;
    private long order;
    private double nearestMissingDistance = Double.POSITIVE_INFINITY;

    public NavigationSearch(Graph graph, long start) {
        this.graph = graph;
        this.start = start;
        best.put(start, new Visit(0, start));
        open.add(new Entry(start, 0, order++));
    }

    /**
     * Advances at most workBudget queue entries, retaining all work for the next call. Bookkeeping is released as soon
     * as the search ends. / 至多推进 workBudget 个队列项，为下一次调用保留全部工作。搜索结束后立即释放记账数据。
     */
    public State advance(int workBudget) {
        for (int work = 0; work < workBudget && state == State.SEARCHING; work++) {
            Entry entry = open.poll();
            if (entry == null) {
                state = Double.isFinite(nearestMissingDistance) ? State.WAITING_FOR_TERRAIN : State.UNREACHABLE;
                best.clear();
                break;
            }
            Visit visit = best.get(entry.node());
            if (visit == null || entry.distance() > visit.distance()) continue;
            if (!graph.settle(entry.node(), entry.distance())) continue;
            if (graph.isGoal(entry.node())) {
                if (nearestMissingDistance < entry.distance()) {
                    state = State.WAITING_FOR_TERRAIN;
                } else {
                    goal = OptionalLong.of(entry.node());
                    distance = entry.distance();
                    path = rebuild(entry.node());
                    state = State.FOUND;
                }
                open.clear();
                best.clear();
                break;
            }
            boolean complete = graph.expand(entry.node(), (next, step) -> {
                if (!Double.isFinite(step) || step <= 0) throw new IllegalArgumentException("Invalid route distance");
                double candidate = entry.distance() + step;
                Visit previous = best.get(next);
                if (Double.isFinite(candidate) && (previous == null || candidate < previous.distance())) {
                    best.put(next, new Visit(candidate, entry.node()));
                    open.add(new Entry(next, candidate, order++));
                }
            });
            if (!complete) nearestMissingDistance = Math.min(nearestMissingDistance, entry.distance());
        }
        return state;
    }

    private List<Long> rebuild(long end) {
        List<Long> result = new ArrayList<>();
        long node = end;
        while (node != start) {
            result.add(node);
            node = best.get(node).parent();
        }
        result.add(start);
        Collections.reverse(result);
        return List.copyOf(result);
    }

    /** The current state; goal, path and distance are meaningful only once FOUND. / 当前状态；目标、路径与距离仅在 FOUND 后有意义。 */
    public State state() { return state; }
    public OptionalLong goal() { return goal; }
    public List<Long> path() { return path; }
    public double distance() { return distance; }
}
