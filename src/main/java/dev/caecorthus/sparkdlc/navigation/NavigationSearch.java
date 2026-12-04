package dev.caecorthus.sparkdlc.navigation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.PriorityQueue;

/** A resumable nearest-goal search. No world or rendering types cross this interface. */
public final class NavigationSearch {
    public enum State { SEARCHING, FOUND, UNREACHABLE, WAITING_FOR_TERRAIN }

    @FunctionalInterface
    public interface EdgeVisitor {
        void accept(long destination, double distance);
    }

    public interface Graph {
        boolean isGoal(long node);

        /** Discards an infeasible or dominated resource label before it can become a goal. */
        default boolean settle(long node, double distance) { return true; }

        /** Returns false when a potential exit requires terrain that has not loaded yet. */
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

    /** Advances at most workBudget queue entries, retaining all work for the next call. */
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

    public State state() { return state; }
    public OptionalLong goal() { return goal; }
    public List<Long> path() { return path; }
    public double distance() { return distance; }
}
