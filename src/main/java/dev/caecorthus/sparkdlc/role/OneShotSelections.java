package dev.caecorthus.sparkdlc.role;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * One outstanding target selection per actor. Each role owns its table, clock, candidate checks and cleanup schedule.
 * 每个发起者只保留一次待确认的目标选择。各职业独立持有会话表，决定时钟、候选资格与清理时机。
 */
public final class OneShotSelections<S extends OneShotSelections.Window> {
    /** Minimum gap between successful opens, not a skill cooldown. / 两次成功开窗的最小间隔，不是技能冷却。 */
    public static final int OPEN_INTERVAL_TICKS = 5;

    /** Only the issuing role knows what the player was offered. / 具体展示了哪些选项由发起职业保存。 */
    public interface Window {
        UUID nonce();
        UUID match();
        long expiresAt();
    }

    private final Map<UUID, S> pending = new HashMap<>();
    private final Map<UUID, Long> lastOpened = new HashMap<>();

    /** Build the snapshot only after the open is allowed. / 只有允许打开时才构造快照。 */
    public Optional<S> open(UUID actor, long now, Function<UUID, S> snapshot) {
        Long previous = lastOpened.get(actor);
        if (previous != null && now - previous < OPEN_INTERVAL_TICKS) {
            return Optional.empty();
        }
        S session = snapshot.apply(UUID.randomUUID());
        pending.put(actor, session);
        lastOpened.put(actor, now);
        return Optional.of(session);
    }

    /**
     * A late click cannot spend a replacement. A matching click spends its window even if the round or time is wrong.
     * 旧点击不能消费新窗口。标识匹配就消耗该窗口，即使对局已变或已经超时。
     */
    public Optional<S> consume(@Nullable UUID actor, @Nullable UUID nonce, @Nullable UUID match, long now) {
        S session = pending.get(actor);
        if (session == null || !session.nonce().equals(nonce)) {
            return Optional.empty();
        }
        pending.remove(actor);
        return session.match().equals(match) && now < session.expiresAt() ? Optional.of(session) : Optional.empty();
    }

    /** Unlike confirmation, losing the role also releases the open throttle. / 与提交不同，失去职业时也解除开窗节流。 */
    public void invalidate(UUID actor) {
        pending.remove(actor);
        lastOpened.remove(actor);
    }

    public void expire(long now, int historyTicks) {
        pending.values().removeIf(session -> now >= session.expiresAt());
        lastOpened.values().removeIf(opened -> now - opened >= historyTicks);
    }

    /** A snapshot so the caller can invalidate actors during the sweep. / 快照允许调用者在遍历时撤销会话。 */
    public Set<UUID> actors() {
        return pending.isEmpty() ? Set.of() : Set.copyOf(pending.keySet());
    }

    public boolean isEmpty() {
        return pending.isEmpty() && lastOpened.isEmpty();
    }

    public void clear() {
        pending.clear();
        lastOpened.clear();
    }
}
