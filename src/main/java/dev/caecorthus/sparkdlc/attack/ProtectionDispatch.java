package dev.caecorthus.sparkdlc.attack;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.ProtectionDecision;
import dev.caecorthus.sparkdlc.attack.api.ProtectionRule;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * The arithmetic of the protections, one for both damage modes: which {@link ProtectionRule}s are asked, in which
 * order, and what their answers add up to. Pure: it reads the attack, asks the rules it is given and touches no world
 * state itself, so the order and the piercing arithmetic can be tested with lists of their own. Internal to the core:
 * the pool asks it through {@code Protections.decide}, a classic kill hook through {@code ClassicProtection}.
 *
 * <p>Two stages. First every immunity, in list order, for every attack. Then every shield, in list order, but only for
 * an attack {@linkplain Attack#offeredToShields() offered to shields} that no immunity stopped. Rule by rule
 * ({@link #askOne}, which a classic kill hook runs for its own rule alone on the attack's shared budget):</p>
 * <ul>
 *     <li>{@code pass}: the next rule is asked;</li>
 *     <li>{@code voided}: the attack ends, VOIDED;</li>
 *     <li>{@code blocked}: the attack ends, ABSORBED;</li>
 *     <li>{@code absorbed}: with no pierce left the attack ends, ABSORBED; otherwise one pierce is used up, the layer
 *     counts as spent and the SAME rule is asked again, for its next layer (owner 2026-11-30: a protection of several
 *     layers is several layers to a piercing attack), until it passes, blocks, or absorbs once more with no pierce
 *     left. The budget is one for the whole attack, so an attack that pierces N layers spends N of them and is absorbed
 *     whole by layer N + 1, whichever rule's it is;</li>
 *     <li>{@code spent}: the layer counts as spent, the budget is not touched, the next rule is asked;</li>
 *     <li>{@code scaled}: its factors multiply into the attack's, the next rule is asked.</li>
 * </ul>
 *
 * 各项保护的算术，两种伤害模式共用一份：询问哪些 {@link ProtectionRule}、按什么顺序、答复合起来意味着什么。纯逻辑：只读取攻击、
 * 询问传入的规则，自身不触碰世界状态，因此顺序与穿透算术可以用独立的列表测试。属于核心内部：血量池经 {@code Protections.decide}
 * 询问它，原模式击杀钩子经 {@code ClassicProtection} 询问它。
 *
 * <p>两个阶段：先是所有免疫，针对每次攻击；再是所有护盾，只针对交给护盾且未被免疫挡下的攻击。逐条规则（{@link #askOne}，原模式
 * 击杀钩子只就自己那一条、在攻击共用的额度上执行它）：{@code pass} 问下一条；{@code voided} 结束为 VOIDED；{@code blocked} 结束为
 * ABSORBED；{@code absorbed} 没有剩余穿透时结束为 ABSORBED，否则用掉一次穿透、该层记为已消耗并就其下一层<b>再次</b>询问同一条
 * 规则（所有者 2026-11-30），额度整次攻击共用一份；{@code spent} 记为已消耗、不动额度、问下一条；{@code scaled} 系数相乘、问下一条。</p>
 */
public final class ProtectionDispatch {
    private ProtectionDispatch() {
    }

    /** One attack's pierce budget. / 一次攻击的穿透额度。 */
    @FunctionalInterface
    public interface PierceBudget {
        /** Spends one pierce; true if one was left. / 花一次穿透；有剩余时为 true。 */
        boolean trySpend();
    }

    /** How one rule's turn ended. / 一条规则的作答如何结束。 */
    public enum Stop {
        /** The attack goes on to the next rule. / 攻击继续，问下一条规则。 */
        NONE,
        /** An immunity voided it. / 被免疫判为无效。 */
        VOIDED,
        /** A layer absorbed it with no pierce left. / 一层在没有剩余穿透时吸收了它。 */
        ABSORBED,
        /** A barrier blocked it. / 被屏障挡下。 */
        BLOCKED
    }

    /** What one attack has used up and gathered so far. / 一次攻击到目前为止用掉与累积的内容。 */
    public static final class Tally {
        private final PierceBudget budget;
        private int layersSpent;
        private float @Nullable [] factors;

        public Tally(PierceBudget budget) {
            this.budget = budget;
        }

        /** A tally whose budget is a plain count. / 额度为普通计数的累计。 */
        public static Tally counting(int pierce) {
            int[] left = {Math.max(0, pierce)};
            return new Tally(() -> {
                if (left[0] <= 0) {
                    return false;
                }
                left[0]--;
                return true;
            });
        }

        public int layersSpent() {
            return layersSpent;
        }

        public float @Nullable [] factors() {
            return factors == null ? null : factors.clone();
        }

        private void scale(ProtectionAnswer answer) {
            if (factors == null) {
                factors = new float[answer.factorCount()];
                Arrays.fill(factors, 1.0F);
            }
            if (answer.factorCount() != factors.length) {
                throw new IllegalArgumentException("scaled answers of different lengths: " + factors.length + " and "
                        + answer.factorCount());
            }
            for (int part = 0; part < factors.length; part++) {
                factors[part] *= answer.factor(part);
            }
        }
    }

    /**
     * Asks {@code immunities}, then {@code shields} where the attack is offered to them, with its own
     * {@link Attack#pierce()} as budget. / 先问 {@code immunities}，攻击交给护盾时再问 {@code shields}，额度取其自身的
     * {@link Attack#pierce()}。
     */
    public static ProtectionDecision decide(List<? extends ProtectionRule> immunities,
                                            List<? extends ProtectionRule> shields, Attack attack) {
        return decide(immunities, shields, attack, attack.pierce());
    }

    /**
     * {@link #decide(List, List, Attack)} with the budget given: the attack's own pierce raised by the pierce floors,
     * which {@code Protections.decide} works out. The lists are read in their iteration order and not changed.
     * 给定额度的 {@link #decide(List, List, Attack)}：即攻击自身的穿透经穿透下限提升后的值，由 {@code Protections.decide} 算出。
     * 列表按其迭代顺序读取，不会被修改。
     */
    public static ProtectionDecision decide(List<? extends ProtectionRule> immunities,
                                            List<? extends ProtectionRule> shields, Attack attack, int pierce) {
        return decide(immunities, shields, attack, pierce, null);
    }

    /**
     * {@link #decide(List, List, Attack, int)}, telling {@code voidedBy} the rule whose {@code voided} answer ended the
     * attack, if one did ({@code Protections.decide} turns it into the protection's id for {@link Attack#voidedBy}).
     * {@link #decide(List, List, Attack, int)}，并在某条规则以 {@code voided} 结束攻击时把该规则告知 {@code voidedBy}
     * （{@code Protections.decide} 将其换成保护的 id，交给 {@link Attack#voidedBy}）。
     */
    public static ProtectionDecision decide(List<? extends ProtectionRule> immunities,
                                            List<? extends ProtectionRule> shields, Attack attack, int pierce,
                                            @Nullable Consumer<? super ProtectionRule> voidedBy) {
        Tally tally = Tally.counting(pierce);
        ProtectionDecision.Verdict verdict = ask(immunities, attack, tally, voidedBy);
        boolean shieldsAsked = false;
        if (verdict == ProtectionDecision.Verdict.LANDS && attack.offeredToShields()) {
            shieldsAsked = true;
            verdict = ask(shields, attack, tally, voidedBy);
        }
        return new ProtectionDecision(verdict, verdict == ProtectionDecision.Verdict.LANDS ? tally.factors() : null,
                tally.layersSpent, shieldsAsked);
    }

    private static ProtectionDecision.Verdict ask(List<? extends ProtectionRule> rules, Attack attack, Tally tally,
                                                  @Nullable Consumer<? super ProtectionRule> voidedBy) {
        for (ProtectionRule rule : rules) {
            switch (askOne(rule, attack, tally)) {
                case NONE -> {
                }
                case VOIDED -> {
                    if (voidedBy != null) {
                        voidedBy.accept(rule);
                    }
                    return ProtectionDecision.Verdict.VOIDED;
                }
                case ABSORBED, BLOCKED -> {
                    return ProtectionDecision.Verdict.ABSORBED;
                }
            }
        }
        return ProtectionDecision.Verdict.LANDS;
    }

    /**
     * One rule's turn (class comment): asks {@code rule} about {@code attack}, again after each layer a pierce gets
     * through, spending from {@code tally}'s budget, and says how it ended. The one arithmetic of both modes.
     * 一条规则的作答（见类注释）：就 {@code attack} 询问 {@code rule}，每被击穿一层就再问一次，从 {@code tally} 的额度中花费，
     * 并说明如何结束。两种模式共用的唯一算术。
     */
    public static Stop askOne(ProtectionRule rule, Attack attack, Tally tally) {
        while (true) {
            ProtectionAnswer answer = rule.answer(attack);
            switch (answer.kind()) {
                case PASS -> {
                    return Stop.NONE;
                }
                case VOIDED -> {
                    return Stop.VOIDED;
                }
                case BLOCKED -> {
                    return Stop.BLOCKED;
                }
                case ABSORBED -> {
                    // A pierced absorbing layer asks the same rule again, for its next layer.
                    // 被击穿的吸收层会就其下一层再次询问同一条规则。
                    if (!tally.budget.trySpend()) {
                        return Stop.ABSORBED;
                    }
                    tally.layersSpent++;
                }
                case SPENT -> {
                    tally.layersSpent++;
                    return Stop.NONE;
                }
                case SCALED -> {
                    tally.scale(answer);
                    return Stop.NONE;
                }
            }
        }
    }
}
