package dev.caecorthus.sparkdlc.health;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * The decision about one hit before it lands: which {@link BodyHitRule}s are asked, in which order, and what their
 * answers add up to. Pure: it reads the hit, asks the rules it is given and touches no world state itself, so the
 * order and the piercing arithmetic can be tested with lists of their own.
 *
 * <p>Two stages. First every immunity, in list order, for every hit. Then every shield, in list order, but only for
 * a hit {@linkplain BodyHit#offeredToShields() offered to shields} that no immunity stopped. Within a stage, answer
 * by answer:</p>
 * <ul>
 *     <li>{@code pass}: the next rule is asked;</li>
 *     <li>{@code voided}: the hit ends, {@link Verdict#VOIDED};</li>
 *     <li>{@code blocked}: the hit ends, {@link Verdict#ABSORBED};</li>
 *     <li>{@code absorbed}: with no pierce left the hit ends, {@link Verdict#ABSORBED}; otherwise one pierce is used
 *     up, the layer counts as spent and the next rule is asked. The budget starts at {@link BodyHit#pierce()} and is
 *     one for the whole hit, so a hit that pierces N layers spends N of them and is absorbed whole by layer N + 1,
 *     or lands in full when there is none;</li>
 *     <li>{@code spent}: the layer counts as spent, the budget is not touched, the next rule is asked;</li>
 *     <li>{@code scaled}: its factors multiply into the hit's, the next rule is asked.</li>
 * </ul>
 * <p>A hit that no rule ended {@linkplain Verdict#LANDS lands}, with the factors gathered on the way.</p>
 *
 * 一次受击落下之前的裁决：询问哪些 {@link BodyHitRule}、按什么顺序、它们的答复合起来意味着什么。纯逻辑：只读取这一击、询问传入的
 * 规则，自身不触碰任何世界状态，因此顺序与穿透的算术可以用各自独立的列表来测试。
 *
 * <p>两个阶段。先是所有免疫，按列表顺序，针对每一次受击。然后是所有护盾，按列表顺序，但只针对
 * {@linkplain BodyHit#offeredToShields() 交给护盾}、且未被任何免疫挡下的受击。同一阶段内逐个答复处理：</p>
 * <ul>
 *     <li>{@code pass}：询问下一条规则；</li>
 *     <li>{@code voided}：这一击结束，{@link Verdict#VOIDED}；</li>
 *     <li>{@code blocked}：这一击结束，{@link Verdict#ABSORBED}；</li>
 *     <li>{@code absorbed}：没有剩余穿透时这一击结束，{@link Verdict#ABSORBED}；否则用掉一次穿透，该层记为已消耗，并询问下一条
 *     规则。额度从 {@link BodyHit#pierce()} 开始，整次受击共用一份，因此穿透 N 层的受击会消耗其中 N 层，并被第 N + 1 层整个
 *     吸收；没有那一层时则全额落下；</li>
 *     <li>{@code spent}：该层记为已消耗，不动用额度，询问下一条规则；</li>
 *     <li>{@code scaled}：其系数乘入这一击的系数，询问下一条规则。</li>
 * </ul>
 * <p>没有被任何规则结束的受击即{@linkplain Verdict#LANDS 落下}，并带上途中累积的系数。</p>
 */
public final class BodyHitDispatch {
    private static final BodyPart[] PARTS = BodyPart.values();

    private BodyHitDispatch() {
    }

    /** How the asking ended. / 询问的结局。 */
    public enum Verdict {
        /** No rule stopped the hit. / 没有规则挡下这一击。 */
        LANDS,
        /** An immunity: nothing happens. / 免疫：什么都不发生。 */
        VOIDED,
        /** A shield took the whole hit. / 护盾承受了这一整击。 */
        ABSORBED
    }

    /**
     * The decision about one hit. {@code factors} is non-null only for a hit that lands scaled (indexed by
     * {@link BodyPart#ordinal()}, each {@code 0..1}); {@code layersSpent} counts the layers that were consumed
     * without stopping the hit (pierced {@code absorbed} answers and {@code spent} ones), whatever the verdict;
     * {@code shieldsAsked} says whether the shield stage ran, which is what {@link BodyHitScope} goes by.
     * 对一次受击的裁决。只有落下且被缩放的受击才有非空的 {@code factors}（以 {@link BodyPart#ordinal()} 为下标，各为
     * {@code 0..1}）；{@code layersSpent} 统计被消耗却没能挡下这一击的层数（被穿透的 {@code absorbed} 答复与 {@code spent}
     * 答复），与结局无关；{@code shieldsAsked} 表示护盾阶段是否执行过，{@link BodyHitScope} 以它为准。
     */
    public record Decision(Verdict verdict, float @Nullable [] factors, int layersSpent, boolean shieldsAsked) {
        /** The factor of {@code part}, 1 when nothing scaled it. / {@code part} 的系数，未被缩放时为 1。 */
        public float factor(BodyPart part) {
            return factors == null ? 1.0F : factors[part.ordinal()];
        }
    }

    /**
     * Asks {@code immunities}, then {@code shields} where the hit is offered to them, and returns what they decided
     * (class comment). The lists are read in their iteration order and not changed.
     * 先询问 {@code immunities}，在这一击交给护盾时再询问 {@code shields}，并返回它们的裁决（见类注释）。列表按其迭代顺序读取，
     * 不会被修改。
     */
    public static Decision decide(List<? extends BodyHitRule> immunities, List<? extends BodyHitRule> shields,
                                  BodyHit hit) {
        Tally tally = new Tally(hit.pierce());
        Verdict verdict = ask(immunities, hit, tally);
        boolean shieldsAsked = false;
        if (verdict == Verdict.LANDS && hit.offeredToShields()) {
            shieldsAsked = true;
            verdict = ask(shields, hit, tally);
        }
        return new Decision(verdict, verdict == Verdict.LANDS ? tally.factors : null, tally.layersSpent, shieldsAsked);
    }

    private static Verdict ask(List<? extends BodyHitRule> rules, BodyHit hit, Tally tally) {
        for (BodyHitRule rule : rules) {
            BodyHitAnswer answer = rule.answer(hit);
            switch (answer.kind()) {
                case PASS -> {
                }
                case VOIDED -> {
                    return Verdict.VOIDED;
                }
                case BLOCKED -> {
                    return Verdict.ABSORBED;
                }
                case ABSORBED -> {
                    if (tally.pierceLeft <= 0) {
                        return Verdict.ABSORBED;
                    }
                    tally.pierceLeft--;
                    tally.layersSpent++;
                }
                case SPENT -> tally.layersSpent++;
                case SCALED -> tally.scale(answer);
            }
        }
        return Verdict.LANDS;
    }

    /** What one hit has used up and gathered so far. / 一次受击到目前为止用掉与累积的内容。 */
    private static final class Tally {
        int pierceLeft;
        int layersSpent;
        float @Nullable [] factors;

        Tally(int pierce) {
            this.pierceLeft = pierce;
        }

        void scale(BodyHitAnswer answer) {
            if (factors == null) {
                factors = new float[PARTS.length];
                Arrays.fill(factors, 1.0F);
            }
            for (BodyPart part : PARTS) {
                factors[part.ordinal()] *= answer.factor(part);
            }
        }
    }
}
