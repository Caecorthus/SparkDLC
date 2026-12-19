package dev.caecorthus.sparkdlc.role.civilian.prophet;

import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetPlayerComponent.ProphecyRecord;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.jetbrains.annotations.Nullable;

/**
 * Pure Prophecy guess evaluation, shared by the server confirm path and tests. Checks run in a fixed order and the
 * first failure wins; only {@link Verdict#isGuess()} verdicts are charged and start the cooldown.
 * 纯预言判定逻辑，供服务端确认流程与测试共用。检查按固定顺序执行，首个失败即为结果；
 * 只有 {@link Verdict#isGuess()} 的结果才会扣费并进入冷却。
 */
public final class ProphetProphecyRules {
    public static final String MESSAGE_PREFIX = "message.sparkdlc.prophecy.";
    static final int ALIVE_PER_SUSPECT = 6;

    private ProphetProphecyRules() {
    }

    public enum Verdict {
        INVALID_TARGET("invalid_target"),
        ALREADY_SOLVED("already_solved"),
        INVALID_CAUSE("invalid_cause"),
        ALREADY_EXCLUDED("already_excluded"),
        NOT_ENOUGH_MONEY("not_enough_money"),
        CORRECT_KILLER("correct_killer"),
        CORRECT_NO_KILLER("correct_no_killer"),
        WRONG("wrong");

        private final String messageKey;

        Verdict(String suffix) {
            this.messageKey = MESSAGE_PREFIX + suffix;
        }

        public String messageKey() {
            return messageKey;
        }

        /** A confirmed guess: charged, recorded and cooled down. / 已确认的猜测：扣费、记录并进入冷却。 */
        public boolean isGuess() {
            return this == CORRECT_KILLER || this == CORRECT_NO_KILLER || this == WRONG;
        }

        public boolean isCorrect() {
            return this == CORRECT_KILLER || this == CORRECT_NO_KILLER;
        }
    }

    /**
     * @param prophet   the guessing Prophet / 进行猜测的先知
     * @param death     the victim's ledger record, or {@code null} when the victim is no longer a dead participant
     *                  / 死者的账本记录；死者不再处于死亡状态时为 {@code null}
     * @param existing  the Prophet's own record for that victim; ignored when it was made against an earlier death
     *                  (see {@link #recordForDeath}) / 先知对该死者已有的预言记录；若针对的是更早的一次死亡则忽略
     * @param guess     the parsed cause group, or {@code null} for an unknown id / 解析出的死因分组，未知 id 为 {@code null}
     * @param balance   the Prophet's current coins / 先知当前金币
     */
    public static Verdict evaluate(
            UUID prophet,
            @Nullable ProphetDeathRecord death,
            @Nullable ProphecyRecord existing,
            @Nullable ProphetDeathCauseGroup guess,
            int balance
    ) {
        if (death == null || death.victim().equals(prophet)) {
            return Verdict.INVALID_TARGET;
        }
        existing = recordForDeath(existing, death);
        if (existing != null && existing.outcome() != ProphecyRecord.Outcome.PENDING) {
            return Verdict.ALREADY_SOLVED;
        }
        if (guess == null) {
            return Verdict.INVALID_CAUSE;
        }
        if (existing != null && existing.excluded().contains(guess)) {
            return Verdict.ALREADY_EXCLUDED;
        }
        if (balance < ProphetRules.PROPHECY_COIN_COST) {
            return Verdict.NOT_ENOUGH_MONEY;
        }
        if (guess != death.group()) {
            return Verdict.WRONG;
        }
        return death.responsible() == null ? Verdict.CORRECT_NO_KILLER : Verdict.CORRECT_KILLER;
    }

    /**
     * The Prophet's record only when it was made against this exact death; a revived-then-killed-again victim has a new
     * ledger serial, so the old exclusions and outcome no longer apply and the record counts as fresh.
     * 仅当先知的记录针对的正是这一次死亡时才返回它；被复活后再次死亡的受害者拥有新的账本序号，
     * 旧的排除项与结果不再适用，记录视为全新。
     */
    public static @Nullable ProphecyRecord recordForDeath(@Nullable ProphecyRecord existing, @Nullable ProphetDeathRecord death) {
        return existing != null && death != null && existing.deathSerial() == death.serial() ? existing : null;
    }

    /**
     * Achievement record W11: the 1-based number of a confirmed guess on this death of the victim, one more than the
     * causes already excluded for it (each wrong guess excludes exactly one); a record made against an earlier death
     * counts as fresh.
     * 成就记录 W11：针对该死者这一次死亡的已确认猜测是第几次（从 1 起），即已排除死因数加一（每次猜错恰好排除一个）；
     * 针对更早一次死亡的记录视为全新。
     */
    public static int attemptNumber(@Nullable ProphecyRecord existing, @Nullable ProphetDeathRecord death) {
        ProphecyRecord current = recordForDeath(existing, death);
        return (current == null ? 0 : current.excluded().size()) + 1;
    }

    /** The Prophet counts towards the size but is never a decoy. A living culprit has no fixed position.
     * 先知计入存活人数，但不充当干扰项。存活的真凶在名单中的位置随机。 */
    static List<UUID> suspects(UUID prophet, UUID culprit, Set<UUID> living, RandomGenerator random) {
        int count = Math.max(1, living.size() / ALIVE_PER_SUSPECT);
        List<UUID> pool = new ArrayList<>(living);
        pool.remove(prophet);
        pool.remove(culprit);
        Collections.shuffle(pool, random);
        if (living.contains(culprit)) {
            pool.add(random.nextInt(count), culprit);
        }
        return pool.subList(0, Math.min(count, pool.size()));
    }
}
