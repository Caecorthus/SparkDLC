package dev.caecorthus.sparkdlc.role.civilian.judge;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Round-owned identities survive role changes, death and reconnects.
 * 回合身份按 UUID 保留，不因转职、死亡或重连清零。 */
public final class JudgeRoundState {
    private UUID match;
    private final Set<UUID> participants = new HashSet<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    /** Tick at which everyone stops seeing the player through walls. / 全场不再透视该玩家的刻。 */
    private final Map<UUID, Long> reveals = new HashMap<>();
    /** Tick at which the player may kill again. / 该玩家恢复击杀能力的刻。 */
    private final Map<UUID, Long> bans = new HashMap<>();
    /** Condemned players (死囚): revealed to everyone until the round ends. / 死囚：本局剩余时间全场透视。 */
    private final Set<UUID> condemned = new HashSet<>();

    public void begin(UUID match, Collection<UUID> openingRoster) {
        clear();
        this.match = Objects.requireNonNull(match);
        participants.addAll(openingRoster);
    }

    public void clear() {
        match = null;
        participants.clear();
        kills.clear();
        reveals.clear();
        bans.clear();
        condemned.clear();
    }

    public UUID match() {
        return match;
    }

    public boolean active() {
        return match != null;
    }

    public boolean hasParticipant(UUID player) {
        return player != null && participants.contains(player);
    }

    public void admit(UUID player) {
        if (active() && player != null) {
            participants.add(player);
        }
    }

    /** The caller must observe a committed death, not an attack or a cancelled attempt.
     * 调用方必须观察到真实死亡提交，不能把攻击或被取消的尝试传入。 */
    public boolean recordKill(UUID actor, UUID victim) {
        if (!active() || !hasParticipant(actor) || !hasParticipant(victim) || actor.equals(victim)) {
            return false;
        }
        kills.compute(actor, (ignored, count) -> count == null ? 1 : count == Integer.MAX_VALUE ? count : count + 1);
        return true;
    }

    public int kills(UUID player) {
        return player == null ? 0 : kills.getOrDefault(player, 0);
    }

    /** Whether the player may not kill now (the kill ban of a sentence). / 该玩家此刻是否被禁止击杀（刑罚中的禁杀）。 */
    public boolean isBanned(UUID player, long now) {
        return remaining(bans, player, now) > 0;
    }

    public int remainingBanTicks(UUID player, long now) {
        return remaining(bans, player, now);
    }

    /** Whether everyone sees the player through walls now: a timed reveal or a death sentence. / 此刻是否全场透视该玩家：限时透视或死刑。 */
    public boolean isRevealed(UUID player, long now) {
        return isCondemned(player) || remaining(reveals, player, now) > 0;
    }

    public int remainingRevealTicks(UUID player, long now) {
        return remaining(reveals, player, now);
    }

    public boolean isCondemned(UUID player) {
        return active() && player != null && condemned.contains(player);
    }

    /** Whether a sentence still runs on the player, so a new judgment is refused. / 该玩家身上是否仍有刑罚在执行，从而拒绝新的审判。 */
    public boolean isUnderSentence(UUID player, long now) {
        return isRevealed(player, now) || isBanned(player, now);
    }

    private int remaining(Map<UUID, Long> expiries, UUID player, long now) {
        if (!active() || player == null) {
            return 0;
        }
        long expiry = expiries.getOrDefault(player, 0L);
        return expiry <= now ? 0 : (int) Math.min(JudgeRules.MAX_TIMED_TICKS, expiry - now);
    }

    /**
     * One judgment: refused (not charged) for an unknown target, a target still under a sentence, or a balance below
     * the cost; otherwise charged, and the sentence of the target's kills ({@link JudgeRules#sentenceFor}) is applied.
     * 一次审判：目标未知、目标仍在刑期中、或余额不足时拒绝（不扣费）；否则扣费，并执行按目标击杀数得出的刑罚
     * （{@link JudgeRules#sentenceFor}）。
     */
    public Judgment judge(UUID target, long now, int balance) {
        if (!active() || !hasParticipant(target)) {
            return new Judgment(Verdict.INVALID, JudgeRules.Sentence.ACQUITTED);
        }
        if (isUnderSentence(target, now)) {
            return new Judgment(Verdict.ALREADY_SENTENCED, JudgeRules.Sentence.ACQUITTED);
        }
        if (balance < JudgeRules.JUDGMENT_COST) {
            return new Judgment(Verdict.INSUFFICIENT_MONEY, JudgeRules.Sentence.ACQUITTED);
        }
        JudgeRules.Sentence sentence = JudgeRules.sentenceFor(kills(target));
        if (!sentence.guilty()) {
            return new Judgment(Verdict.ACQUITTED, sentence);
        }
        if (sentence.condemns()) {
            condemned.add(target);
        }
        if (sentence.revealTicks() > 0) {
            reveals.put(target, now + sentence.revealTicks());
        }
        if (sentence.banTicks() > 0) {
            bans.put(target, now + sentence.banTicks());
        }
        return new Judgment(Verdict.SENTENCED, sentence);
    }

    /** Drops ended reveals and bans; true when a reveal ended (what clients see changed). / 移除已结束的透视与禁杀；透视结束（客户端所见改变）时返回 true。 */
    public boolean expire(long now) {
        bans.entrySet().removeIf(entry -> entry.getValue() <= now);
        return reveals.entrySet().removeIf(entry -> entry.getValue() <= now);
    }

    public Set<UUID> participants() {
        return Set.copyOf(participants);
    }

    public Map<UUID, Integer> kills() {
        return Map.copyOf(kills);
    }

    public Map<UUID, Long> reveals() {
        return Map.copyOf(reveals);
    }

    public Map<UUID, Long> bans() {
        return Map.copyOf(bans);
    }

    public Set<UUID> condemned() {
        return Set.copyOf(condemned);
    }

    public void restore(UUID match, Collection<UUID> participants, Map<UUID, Integer> kills,
                        Map<UUID, Long> reveals, Map<UUID, Long> bans, Collection<UUID> condemned) {
        clear();
        if (match == null) {
            return;
        }
        this.match = match;
        this.participants.addAll(participants);
        kills.forEach((player, count) -> {
            if (hasParticipant(player) && count > 0) {
                this.kills.put(player, count);
            }
        });
        reveals.forEach((player, expiry) -> {
            if (hasParticipant(player) && expiry > 0) {
                this.reveals.put(player, expiry);
            }
        });
        bans.forEach((player, expiry) -> {
            if (hasParticipant(player) && expiry > 0) {
                this.bans.put(player, expiry);
            }
        });
        for (UUID player : condemned) {
            if (hasParticipant(player)) {
                this.condemned.add(player);
            }
        }
    }

    /** The outcome of one judgment and the sentence it applied. / 一次审判的结果及其执行的刑罚。 */
    public record Judgment(Verdict verdict, JudgeRules.Sentence sentence) {
        public int cost() {
            return verdict.cost();
        }
    }

    public enum Verdict {
        INVALID(false), ALREADY_SENTENCED(false), INSUFFICIENT_MONEY(false),
        ACQUITTED(true), SENTENCED(true);

        private final boolean charged;

        Verdict(boolean charged) {
            this.charged = charged;
        }

        public int cost() {
            return charged ? JudgeRules.JUDGMENT_COST : 0;
        }
    }
}
