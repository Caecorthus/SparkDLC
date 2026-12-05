package dev.caecorthus.sparkdlc.navigation;

import java.util.Objects;

/**
 * Hysteresis for switching to a nearer unfinished task or point: a candidate replaces a still-valid target only when its
 * remaining route is meaningfully shorter — at least 3 blocks, or at most 80 % of the current one — and the same
 * candidate keeps offering that saving for {@link #STABLE_TICKS} ticks, so two near-equal points never make the route
 * flicker between them. / 切换到更近未完成任务或任务点的滞后判定：候选只有在剩余路线明显更短——至少短 3 格，或不超过当前路线的
 * 80%——且同一候选在 STABLE_TICKS 个 tick 内持续提供该节省时，才会替换仍有效的目标，因此两个几乎等距的点绝不会让路线
 * 来回闪烁。
 */
public final class NavigationTargetChoice<T> {
    /** Ticks the same candidate must keep its saving before it wins. / 同一候选在胜出前必须保持其节省的 tick 数。 */
    public static final int STABLE_TICKS = 10;
    private T candidate;
    private long since;

    /**
     * Feeds one comparison and answers whether {@code target} should replace the current target now. Any observation
     * without a meaningful saving (or with a non-finite distance) forgets the candidate, and a different candidate
     * restarts the clock. / 输入一次比较并回答 target 现在是否应替换当前目标。任何没有明显节省（或距离非有限）的观察都会
     * 忘掉候选，换成另一个候选则重新计时。
     */
    public boolean observe(T target, double currentDistance, double candidateDistance, long tick) {
        if (target == null || !meaningful(currentDistance, candidateDistance)) {
            clear();
            return false;
        }
        if (!Objects.equals(candidate, target)) {
            candidate = target;
            since = tick;
        }
        return tick - since >= STABLE_TICKS;
    }

    /**
     * The saving rule alone, without the clock: the candidate is at least 3 blocks shorter, or at most 80 % of the
     * current distance. Also asked before a candidate route is built at all, so a saving that could never be
     * accepted costs no route. / 仅节省规则本身，不含计时：候选至少短 3 格，或不超过当前距离的 80%。在构建候选路线之前
     * 也会先问它，使永远不会被接受的节省不必付出构建路线的代价。
     */
    public static boolean meaningful(double currentDistance, double candidateDistance) {
        double saving = currentDistance - candidateDistance;
        return Double.isFinite(currentDistance) && Double.isFinite(candidateDistance) && candidateDistance >= 0
                && saving > 1.0e-6
                && (saving + 1.0e-6 >= 3.0 || candidateDistance <= currentDistance * 0.8 + 1.0e-6);
    }

    /** Whether a candidate is being timed. / 是否有候选正在计时。 */
    public boolean pending() {
        return candidate != null;
    }

    public void clear() {
        candidate = null;
        since = 0;
    }
}
