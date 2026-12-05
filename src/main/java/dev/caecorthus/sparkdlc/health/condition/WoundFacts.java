package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * What was true when a wound was dealt, for a death that comes later than its attack (a bleed-out): a feature that
 * judges a kill by state read at the attack (the Ninja's light, the Showman's witnesses, the weapon the hand held, a
 * Dancer's non-lethal weapon) registers a judge once at start-up; the judge is asked, on the server thread, for every
 * hit that wounded on the pool and that a player other than the victim answers for (a {@code BodyWoundListener}: never
 * for a voided, absorbed or lethal hit, never for a condition's damage), and what it answers is kept for the latest
 * wound that attacker dealt that victim with that death reason. A death whose cause came later than its attack
 * ({@link DeathCause#ofCondition()}) then reads it back with {@link #atAttack}: the cause's attacker and weapon are the
 * wound's own (the bleeding part's credit and cause), so the answer is the one judged when that wound was dealt.
 *
 * <p>Runtime only, never saved, never synced. Keyed by the victim entity, weakly, so a player who leaves takes his
 * entries with him; a judge that answers null for a later wound removes the entry it would have overwritten, so an
 * entry never outlives a newer wound by the same attacker with the same weapon. Several wounds by one attacker with
 * one weapon on one victim keep the latest one's answer.</p>
 *
 * 伤口落下时成立的事实，供晚于其攻击的死亡（流血致死）使用：按攻击时读取的状态评判一次击杀的功能（忍者的光照、作秀的目击者、
 * 手中所持的武器、独舞者的非致死武器）在启动时登记一个评判器；对每一次在血量池上造成伤口、且由受害者以外的玩家负责的受击，
 * 评判器都会在服务端线程上被询问（作为 {@code BodyWoundListener}：被判无效、被吸收或致死的受击绝不询问，伤病状态造成的伤害也
 * 绝不询问），其答复按“该攻击者以该死因对该受害者造成的最近一处伤口”保存。死因晚于其攻击的死亡（{@link DeathCause#ofCondition()}）
 * 随后用 {@link #atAttack} 读回：死因的攻击者与武器就是伤口自己的（出血部位的归属与起因），因此读到的是那处伤口落下时的评判。
 *
 * <p>仅运行时存在，从不保存，也不同步。以受害者实体为弱引用键，玩家离开时其条目随之消失；评判器对之后的伤口答复 null 时，会移除
 * 本将被覆盖的条目，因此条目绝不会比同一攻击者以同一武器造成的更新伤口活得更久。同一攻击者以同一武器对同一受害者造成多处伤口时，
 * 保留最近一处的答复。</p>
 *
 * @param <T> what the judge answers / 评判器的答复类型
 */
public final class WoundFacts<T> {
    private final Function<BodyHit, T> judge;
    private final Map<ServerPlayerEntity, Map<Key, T>> byVictim = new WeakHashMap<>();

    private WoundFacts(Function<BodyHit, T> judge) {
        this.judge = judge;
    }

    /**
     * Registers {@code judge} as a wound listener and returns the facts it keeps. Called once, at start-up, by the
     * feature that reads them; its place among the wound listeners does not matter (it only records).
     * 把 {@code judge} 登记为伤口监听器并返回它保存的事实。由读取这些事实的功能在启动时调用一次；它在伤口监听器中的位置无关紧要
     * （它只做记录）。
     */
    public static <T> WoundFacts<T> register(Function<BodyHit, T> judge) {
        WoundFacts<T> facts = new WoundFacts<>(Objects.requireNonNull(judge, "judge"));
        BodyDamageService.registerWoundListener((hit, lost) -> facts.judge(hit));
        return facts;
    }

    /**
     * What the judge answered at the latest wound {@code cause}'s attacker dealt {@code victim} with {@code cause}'s
     * weapon, for a death that came later than its attack; null for a death at once, without an attacker, or with no
     * such wound (health mode off, a wound loaded from a save).
     * 对晚于其攻击的死亡，评判器在 {@code cause} 的攻击者以 {@code cause} 的武器对 {@code victim} 造成的最近一处伤口上的答复；
     * 当场死亡、没有攻击者或没有这样的伤口（血量模式关闭、从存档读入的伤口）时为 null。
     */
    public @Nullable T atAttack(ServerPlayerEntity victim, DeathCause cause) {
        ServerPlayerEntity attacker = cause.attacker();
        if (!cause.ofCondition() || attacker == null) {
            return null;
        }
        Map<Key, T> facts = byVictim.get(victim);
        return facts == null ? null : facts.get(new Key(attacker.getUuid(), cause.weapon()));
    }

    private void judge(BodyHit hit) {
        ServerPlayerEntity victim = hit.victim();
        ServerPlayerEntity attacker = hit.killer();
        if (hit.condition() || attacker == null || attacker == victim) {
            return;
        }
        Key key = new Key(attacker.getUuid(), hit.deathReason());
        T answer = judge.apply(hit);
        if (answer != null) {
            byVictim.computeIfAbsent(victim, player -> new HashMap<>()).put(key, answer);
            return;
        }
        Map<Key, T> facts = byVictim.get(victim);
        if (facts != null) {
            facts.remove(key);
        }
    }

    private record Key(UUID attacker, Identifier weapon) {
    }
}
