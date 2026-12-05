package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendRules.Hit;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Pure per-attack de-duplication: one reaction per (Fiend, attacker, hit kind) per server tick, so several kill calls
 * of one blow in the same tick do not pay twice (it was made for Heavy Artillery's old second {@code killPlayer}; since
 * 2026-12-03 that is the attack core's repeat, which follows only a shield, never this immunity). Later ticks are new
 * attacks (D6: no limit).
 * 纯粹的单次攻击去重：每个服务端刻内同一（魔人、攻击者、攻击类型）只反应一次，使同一击在同一刻内的多次击杀调用不会重复发放
 * （它原为重炮词条旧的第二次 {@code killPlayer} 而设；自 2026-12-03 起那是攻击核心的重复，只跟在护盾之后，从不跟在本免疫之后）。
 * 之后的刻视为新的攻击（D6：不设上限）。
 */
final class FiendHitLedger {
    private long tick = Long.MIN_VALUE;
    private final Set<Key> claimed = new HashSet<>();

    boolean claim(UUID fiend, UUID attacker, Hit hit, long now) {
        if (now != tick) {
            tick = now;
            claimed.clear();
        }
        return claimed.add(new Key(Objects.requireNonNull(fiend), Objects.requireNonNull(attacker),
                Objects.requireNonNull(hit)));
    }

    void clear() {
        tick = Long.MIN_VALUE;
        claimed.clear();
    }

    private record Key(UUID fiend, UUID attacker, Hit hit) {
    }
}
