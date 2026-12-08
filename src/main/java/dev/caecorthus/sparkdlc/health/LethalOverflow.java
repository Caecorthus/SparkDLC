package dev.caecorthus.sparkdlc.health;

import java.util.Objects;

/**
 * What a hit that left a pool lethal did past zero on a vital part: the {@linkplain BodyPart#vital() vital} {@code part}
 * at zero after the hit and the {@code points} of that hit that struck it beyond the health it had (after armour;
 * what then overflowed to the rest of the body counts here once, on the vital part it went past). Of two vital parts
 * at zero the one with more points past zero is named, the head on a tie. 0 points: the part took exactly what it had,
 * or was already at zero and the hit did not strike it. Recorded by {@link BodyHealthComponent} for the kill that
 * follows the landing ({@link BodyHealthComponent#lastLethalOverflow}); never saved, never synced.
 *
 * 使血量池进入致死状态的一击在要害部位上越过零点的部分：这一击之后归零的{@linkplain BodyPart#vital() 要害}部位 {@code part}，
 * 以及这一击打在它身上、超出其原有血量的点数 {@code points}（护甲之后；随后溢出到身体其余部位的量在这里只计一次，记在它越过的
 * 要害部位上）。两个要害部位都归零时取越过零点更多的那个，相同时取头部。0 点：该部位恰好承受了它原有的血量，或此前已归零且这一击
 * 没有打在它身上。由 {@link BodyHealthComponent} 为落点之后的击杀记录（{@link BodyHealthComponent#lastLethalOverflow}）；
 * 从不保存，也从不同步。
 */
public record LethalOverflow(BodyPart part, int points) {
    public LethalOverflow {
        Objects.requireNonNull(part, "part");
        if (!part.vital()) {
            throw new IllegalArgumentException("a lethal overflow is on a vital part: " + part);
        }
        if (points < 0) {
            throw new IllegalArgumentException("points past zero are not negative: " + points);
        }
    }
}
