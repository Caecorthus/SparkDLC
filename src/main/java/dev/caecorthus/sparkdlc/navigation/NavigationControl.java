package dev.caecorthus.sparkdlc.navigation;

/** Navigation intent and generation. Finished work may publish only into its own live request. */
public final class NavigationControl {
    private boolean enabled;
    private NavigationStatus status = NavigationStatus.OFF;
    private long generation;

    private long round = 1;
    private int acceptedRequest;

    /** Accepts a fresh owner request only in the lifecycle boundary that issued it. */
    public boolean accept(long round, int request, boolean enabled) {
        if (this.round != round || request - acceptedRequest <= 0) return false;
        acceptedRequest = request;
        if (!request(enabled)) {
            generation++;
            if (enabled && status != NavigationStatus.PAUSED) status = NavigationStatus.SEARCHING;
        }
        return true;
    }
    public boolean request(boolean enabled) {
        if (this.enabled == enabled) return false;
        this.enabled = enabled;
        generation++;
        status = enabled ? NavigationStatus.SEARCHING : NavigationStatus.OFF;
        return true;
    }

    public boolean available(boolean available) {
        if (!enabled) return false;
        if (!available && status != NavigationStatus.PAUSED) {
            generation++;
            status = NavigationStatus.PAUSED;
            return true;
        }
        if (available && status == NavigationStatus.PAUSED) {
            generation++;
            status = NavigationStatus.SEARCHING;
            return true;
        }
        return false;
    }

    public void invalidate() {
        generation++;
        if (enabled && status != NavigationStatus.PAUSED) status = NavigationStatus.SEARCHING;
    }

    /** A replacement player entity keeps the connection's intent and receives a newer authoritative epoch. */
    public void rebind() {
        generation++;
        round++;
        acceptedRequest = 0;
        status = enabled ? NavigationStatus.SEARCHING : NavigationStatus.OFF;
    }

    public void reset() {
        enabled = false;
        status = NavigationStatus.OFF;
        generation++;
        round++;
        acceptedRequest = 0;
    }

    public boolean publish(long request, NavigationStatus status) {
        if (!enabled || this.status == NavigationStatus.PAUSED || generation != request) return false;
        if (status == NavigationStatus.OFF || status == NavigationStatus.PAUSED) {
            throw new IllegalArgumentException("Use the navigation lifecycle for off or paused states");
        }
        this.status = status;
        return true;
    }

    public boolean enabled() { return enabled; }
    public NavigationStatus status() { return status; }
    public long generation() { return generation; }
    public long round() { return round; }
    public int requestId() { return acceptedRequest; }
}
