package dev.caecorthus.sparkdlc.client.skill;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * One local request, then one choice from the roster the server returned. A retry may unlock before late replies
 * stop being accepted. Only the server can authorize the choice or charge for it.
 * 本地先发一次请求，再从服务端回复的名单中选择一次。允许重试时仍可能接受迟到的回复。只有服务端能裁决选择或扣费。
 */
public abstract class TargetSelectionState {
    /** Five seconds to receive the server's roster. / 等待服务端名单的窗口为五秒。 */
    protected static final int REPLY_WINDOW_TICKS = 5 * 20;
    private final int retryDelayTicks;
    private int retryTicks;
    private int replyTicks;
    private @Nullable UUID sessionId;
    private Set<UUID> targets = Set.of();
    private int sessionTicks;

    protected TargetSelectionState(int retryDelayTicks) {
        this.retryDelayTicks = retryDelayTicks;
    }

    public final boolean beginRequest() {
        if (retryTicks > 0 || sessionId != null) {
            return false;
        }
        retryTicks = retryDelayTicks;
        replyTicks = REPLY_WINDOW_TICKS;
        return true;
    }

    /** Zero leaves expiry entirely to the server. / 零表示只由服务端判定超时。 */
    protected final boolean acceptReply(UUID id, Collection<UUID> candidates, int lifetimeTicks) {
        if (replyTicks <= 0 || sessionId != null) {
            return false;
        }
        sessionId = Objects.requireNonNull(id);
        targets = Set.copyOf(candidates);
        sessionTicks = lifetimeTicks;
        retryTicks = 0;
        replyTicks = 0;
        return true;
    }

    public final boolean isPending(UUID id) {
        return sessionId != null && sessionId.equals(id);
    }

    public final boolean consume(UUID id, UUID target) {
        if (!isPending(id) || !targets.contains(target)) {
            return false;
        }
        clear();
        return true;
    }

    /** Closing an older screen must not cancel its replacement. / 旧界面关闭时不能取消新会话。 */
    public final void cancel(UUID id) {
        if (isPending(id)) {
            clear();
        }
    }

    protected final int sessionTicks() {
        return sessionTicks;
    }

    /** True once when an open selection expires, never on a missing reply. / 仅窗口过期时返回一次 true，等不到回复不算。 */
    protected final boolean advanceTimers() {
        if (retryTicks > 0) {
            retryTicks--;
        }
        if (replyTicks > 0) {
            replyTicks--;
        }
        if (sessionTicks > 0 && --sessionTicks == 0) {
            clear();
            return true;
        }
        return false;
    }

    public final void clear() {
        retryTicks = 0;
        replyTicks = 0;
        sessionTicks = 0;
        sessionId = null;
        targets = Set.of();
    }
}
