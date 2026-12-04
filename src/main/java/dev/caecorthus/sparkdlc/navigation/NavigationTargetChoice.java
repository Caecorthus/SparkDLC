package dev.caecorthus.sparkdlc.navigation;

import java.util.Objects;

/** A nearer point replaces a still-valid target only after a meaningful, stable route improvement. */
public final class NavigationTargetChoice<T> {
    public static final int STABLE_TICKS = 10;
    private T candidate;
    private long since;

    public boolean observe(T target, double currentDistance, double candidateDistance, long tick) {
        double saving = currentDistance - candidateDistance;
        if (target == null || !Double.isFinite(currentDistance) || !Double.isFinite(candidateDistance)
                || candidateDistance < 0 || saving <= 1.0e-6
                || saving + 1.0e-6 < 3.0 && candidateDistance > currentDistance * 0.8 + 1.0e-6) {
            clear();
            return false;
        }
        if (!Objects.equals(candidate, target)) {
            candidate = target;
            since = tick;
        }
        return tick - since >= STABLE_TICKS;
    }

    public boolean pending() {
        return candidate != null;
    }

    public void clear() {
        candidate = null;
        since = 0;
    }
}
