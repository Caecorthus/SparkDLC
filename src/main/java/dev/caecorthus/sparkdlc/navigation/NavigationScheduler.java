package dev.caecorthus.sparkdlc.navigation;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/** One round-robin work and time budget shared by all navigation owners, on the server thread. */
public final class NavigationScheduler<K> {
    @FunctionalInterface
    public interface Job {
        /** Performs one bounded work unit; true releases the completed job. */
        boolean advance();
    }

    private final LongSupplier clock;
    private final Map<K, Job> jobs = new HashMap<>();
    private final ArrayDeque<K> ready = new ArrayDeque<>();
    private final ArrayDeque<K> backgroundReady = new ArrayDeque<>();
    private final Set<K> backgroundOwners = new HashSet<>();
    private final Set<K> queued = new HashSet<>();

    public NavigationScheduler(LongSupplier clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public void submit(K owner, Job job) {
        submit(owner, job, false);
    }

    /** Optional work waits while a primary route has queued work. Both priorities share one budget. */
    public void submit(K owner, Job job, boolean background) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(job, "job");
        boolean wasBackground = backgroundOwners.contains(owner);
        Job previous = jobs.put(owner, job);
        if (background) backgroundOwners.add(owner); else backgroundOwners.remove(owner);
        if (previous == null) {
            enqueue(owner);
        } else if (wasBackground != background) {
            queued.remove(owner);
            ready.remove(owner);
            backgroundReady.remove(owner);
            enqueue(owner);
        }
    }

    public int run(int workBudget, long deadlineNanos) {
        int work = 0;
        while (work < workBudget && (!ready.isEmpty() || !backgroundReady.isEmpty()) && clock.getAsLong() < deadlineNanos) {
            K owner = (ready.isEmpty() ? backgroundReady : ready).removeFirst();
            queued.remove(owner);
            Job job = jobs.get(owner);
            if (job == null) continue;
            work++;
            if (job.advance() && jobs.remove(owner, job)) backgroundOwners.remove(owner);
            if (jobs.containsKey(owner)) enqueue(owner);
        }
        return work;
    }

    public void cancel(K owner) {
        jobs.remove(owner);
        backgroundOwners.remove(owner);
        queued.remove(owner);
        ready.remove(owner);
        backgroundReady.remove(owner);
    }

    public void clear() {
        jobs.clear();
        ready.clear();
        backgroundReady.clear();
        backgroundOwners.clear();
        queued.clear();
    }

    private void enqueue(K owner) {
        if (queued.add(owner)) (backgroundOwners.contains(owner) ? backgroundReady : ready).addLast(owner);
    }
    public int size() { return jobs.size(); }
}
