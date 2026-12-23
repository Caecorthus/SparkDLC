package dev.caecorthus.sparkdlc.role.civilian.judge;

import dev.caecorthus.sparkdlc.role.OneShotSelections;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** A stale confirmation cannot consume a replacement session or authorize another round.
 * 旧确认不能消费替换后的会话，也不能跨回合取得判决权限。 */
public final class JudgeSelectionSessions {
    private final OneShotSelections<Session> sessions = new OneShotSelections<>();

    public Optional<Session> open(@Nullable UUID actor, @Nullable UUID match,
                                   Collection<UUID> targets, long now) {
        if (actor == null || match == null || targets.isEmpty()
                || targets.size() > JudgeRules.MAX_SELECTION_TARGETS) {
            return Optional.empty();
        }
        return sessions.open(actor, now,
                nonce -> new Session(nonce, match, Set.copyOf(targets), now + JudgeRules.SELECTION_TICKS));
    }

    public Optional<Session> consume(@Nullable UUID actor, @Nullable UUID nonce,
                                      @Nullable UUID match, long now) {
        return sessions.consume(actor, nonce, match, now);
    }

    public void invalidate(UUID actor) {
        sessions.invalidate(actor);
    }

    public void expire(long now) {
        sessions.expire(now, JudgeRules.SELECTION_TICKS);
    }

    public Set<UUID> actors() {
        return sessions.actors();
    }

    public void clear() {
        sessions.clear();
    }

    public record Session(UUID nonce, UUID match, Set<UUID> targets, long expiresAt) implements OneShotSelections.Window {
        public Session {
            targets = Set.copyOf(targets);
        }
    }
}
