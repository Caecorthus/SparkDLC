package dev.caecorthus.sparkdlc.navigation;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * One round-robin work and time budget shared by all navigation owners (player sessions, their secondary target
 * jobs, map preparation), on the server thread. Each owner holds at most one job; every {@link #run} gives ready owners one bounded unit each in turn
 * until the unit count or the deadline is spent, so one heavy owner cannot starve the others or the tick.
 * 所有导航所有者（玩家会话、其次要目标任务、地图准备）在服务端线程共享的一份轮转工作与时间预算。每个所有者至多持有一个任务；每次 run
 * 轮流给就绪的所有者各一个有界单元，直到单元数或截止时间用尽，因此单个繁重的所有者不会饿死其他所有者或拖垮 tick。
 */
public final class NavigationScheduler<K> {
    /** One owner's resumable work. / 一个所有者的可恢复工作。 */
    @FunctionalInterface
    public interface Job {
        /**
         * Performs one bounded work unit; true releases the completed job. / 执行一个有界的工作单元；返回 true 释放已完成
         * 的任务。
         */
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

    /** Submits primary work; see {@link #submit(Object, Job, boolean)}. / 提交主要工作；见三参数版本。 */
    public void submit(K owner, Job job) {
        submit(owner, job, false);
    }

    /**
     * Gives the owner this job, replacing any previous one in place (its queue position is kept unless the priority
     * changed). Background (optional) work runs only while no primary work is ready; both priorities share one budget.
     * 把该任务交给所有者，原地替换之前的任务（除非优先级改变，否则保留其队列位置）。后台（可选）工作只在没有就绪的主要
     * 工作时运行；两种优先级共享同一份预算。
     */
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

    /**
     * Runs at most {@code workBudget} units, stopping at {@code deadlineNanos} of the clock; returns the units run. A
     * job replaced or cancelled while it advanced is not released by its own true answer.
     * 至多运行 workBudget 个单元，在时钟到达 deadlineNanos 时停止；返回已运行的单元数。在推进过程中被替换或取消的任务
     * 不会因自己返回 true 而释放新任务。
     */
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

    /** Drops the owner's job, if any. / 丢弃该所有者的任务（如有）。 */
    public void cancel(K owner) {
        jobs.remove(owner);
        backgroundOwners.remove(owner);
        queued.remove(owner);
        ready.remove(owner);
        backgroundReady.remove(owner);
    }

    /** Drops every job. / 丢弃所有任务。 */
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
