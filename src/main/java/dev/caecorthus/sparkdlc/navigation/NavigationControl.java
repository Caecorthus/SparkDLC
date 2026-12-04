package dev.caecorthus.sparkdlc.navigation;

/**
 * One player's navigation lifecycle: the enabled intent, the status shown to them, and the generation that stamps
 * in-flight work. Every change that makes running work stale bumps the generation, and finished work may publish only
 * into the generation it was started for ({@link #publish}). Toggle requests from the client are numbered within an
 * epoch ({@link #round}); a replacement player entity or a reset starts a new epoch, so a late packet from the old
 * one is refused. / 一名玩家的导航生命周期：启用意图、向其显示的状态，以及给进行中工作盖戳的代数。任何使进行中工作
 * 过期的变化都会提升代数，完成的工作只能发布到它启动时的那一代（publish）。客户端的开关请求在一个纪元（round）内编号；
 * 替换的玩家实体或重置会开启新纪元，因此旧纪元迟到的数据包会被拒绝。
 */
public final class NavigationControl {
    private boolean enabled;
    private NavigationStatus status = NavigationStatus.OFF;
    private long generation;

    private long round = 1;
    private int acceptedRequest;

    /**
     * Accepts a client toggle only when it belongs to the current epoch and is newer than the last accepted one. A
     * repeated "on" still restarts the search with a new generation. / 只有属于当前纪元且比上次接受的更新的客户端开关
     * 才被接受。重复的"开启"仍会以新的代数重启搜索。
     */
    public boolean accept(long round, int request, boolean enabled) {
        if (this.round != round || request - acceptedRequest <= 0) return false;
        acceptedRequest = request;
        if (!request(enabled)) {
            generation++;
            if (enabled && status != NavigationStatus.PAUSED) status = NavigationStatus.SEARCHING;
        }
        return true;
    }
    /** Sets the intent; true when it changed (then the status restarts at SEARCHING or OFF). / 设置意图；变化时返回 true（此时状态从 SEARCHING 或 OFF 重新开始）。 */
    public boolean request(boolean enabled) {
        if (this.enabled == enabled) return false;
        this.enabled = enabled;
        generation++;
        status = enabled ? NavigationStatus.SEARCHING : NavigationStatus.OFF;
        return true;
    }

    /**
     * Pauses guidance while it cannot be given (dead, asleep, blinded, remote-controlled…) and resumes it afterwards,
     * keeping the intent; true when the status flipped. / 无法引导时（死亡、睡眠、失明、被远程控制……）暂停引导，之后恢复，
     * 并保留意图；状态翻转时返回 true。
     */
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

    /** Makes running work stale and, unless paused, shows SEARCHING again. / 使进行中的工作过期，未暂停时重新显示 SEARCHING。 */
    public void invalidate() {
        generation++;
        if (enabled && status != NavigationStatus.PAUSED) status = NavigationStatus.SEARCHING;
    }

    /**
     * A replacement player entity keeps the connection's intent and receives a newer authoritative epoch.
     * 替换的玩家实体保留该连接的意图，并获得一个更新的权威纪元。
     */
    public void rebind() {
        generation++;
        round++;
        acceptedRequest = 0;
        status = enabled ? NavigationStatus.SEARCHING : NavigationStatus.OFF;
    }

    /** Turns navigation off and starts a new epoch. / 关闭导航并开启新纪元。 */
    public void reset() {
        enabled = false;
        status = NavigationStatus.OFF;
        generation++;
        round++;
        acceptedRequest = 0;
    }

    /**
     * Publishes a result status from work started at generation {@code request}; refused when navigation is off,
     * paused or the work is stale. OFF and PAUSED belong to the lifecycle methods, never to work results.
     * 发布在代数 request 启动的工作的结果状态；导航关闭、暂停或工作过期时拒绝。OFF 与 PAUSED 只属于生命周期方法，绝不是
     * 工作结果。
     */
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
