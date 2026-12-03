package dev.caecorthus.sparkdlc.health;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * What a {@link BodyHitRule} says about one {@link BodyHit}. Six answers:
 * <ul>
 *     <li>{@link #pass()}: not mine. The rule changed nothing.</li>
 *     <li>{@link #voided()}: an immunity. The hit does nothing at all and the asking ends
 *     ({@link BodyHitOutcome#VOIDED}); no later rule is asked and no shield is spent on it.</li>
 *     <li>{@link #absorbed()}: a layer took the hit and is consumed. The rule has already spent that layer when it
 *     answers. Whether the hit stops there is the dispatcher's call: with no pierce left on the hit it ends
 *     ({@link BodyHitOutcome#ABSORBED}); while the hit still pierces ({@link BodyHit#pierce()}) the layer is gone
 *     all the same, one pierce is used up and the same rule is asked again, for its next layer, until it passes. A
 *     rule therefore never looks at the pierce budget itself, and answers {@code absorbed} once per layer.</li>
 *     <li>{@link #blocked()}: a barrier took the hit. Like {@code absorbed}, but no pierce budget gets through it:
 *     the hit always ends ({@link BodyHitOutcome#ABSORBED}). For a protection that is not a countable layer
 *     (a raised shield that pays in stamina, a parry), or a layer that a given weapon's hit never breaks through
 *     (spent or not, as the protection decides).</li>
 *     <li>{@link #spent()}: a layer is consumed and the hit goes on regardless, without using the hit's pierce
 *     budget. For a layer that knows by itself that this hit breaks through it.</li>
 *     <li>{@link #scaled}: the hit goes on, reduced on some parts before armour: one factor in {@code 0..1} per
 *     part. Factors of several rules multiply. Nothing is consumed by the answer itself.</li>
 * </ul>
 * Immutable; the factors are copied in and never handed out.
 *
 * {@link BodyHitRule} 对一次 {@link BodyHit} 的答复。共六种：
 * <ul>
 *     <li>{@link #pass()}：与我无关。规则没有改变任何东西。</li>
 *     <li>{@link #voided()}：免疫。这一击完全无效，询问到此结束（{@link BodyHitOutcome#VOIDED}）；不再询问之后的规则，也不会
 *     为它消耗任何护盾。</li>
 *     <li>{@link #absorbed()}：一层护盾承受了这一击并被消耗。规则在作答时已经扣掉了这一层。这一击是否就此停下由分发器决定：
 *     这一击没有剩余穿透时到此结束（{@link BodyHitOutcome#ABSORBED}）；仍有穿透（{@link BodyHit#pierce()}）时，这一层照样
 *     没了，用掉一次穿透，并就其下一层再次询问同一条规则，直到它放行。因此规则自己从不查看穿透额度，每一层答复一次
 *     {@code absorbed}。</li>
 *     <li>{@link #blocked()}：一道屏障挡下了这一击。与 {@code absorbed} 相同，但任何穿透额度都穿不过它：这一击必定结束
 *     （{@link BodyHitOutcome#ABSORBED}）。用于不是“可计数的一层”的保护（以体力为代价的举盾、格挡），或某件武器的受击从不击穿的
 *     一层（是否消耗由该保护决定）。</li>
 *     <li>{@link #spent()}：一层护盾被消耗，而这一击无论如何继续，且不占用这一击的穿透额度。用于自己就知道这一击会击穿它的
 *     护盾层。</li>
 *     <li>{@link #scaled}：这一击继续，但在计算护甲之前于某些部位被削弱：每个部位一个 {@code 0..1} 的系数。多条规则的系数
 *     相乘。答复本身不消耗任何东西。</li>
 * </ul>
 * 不可变；系数在传入时复制，且从不对外暴露原数组。
 */
public final class BodyHitAnswer {
    /** See {@link BodyHitAnswer}. / 见 {@link BodyHitAnswer}。 */
    public enum Kind {
        PASS,
        VOIDED,
        ABSORBED,
        BLOCKED,
        SPENT,
        SCALED
    }

    private static final int PART_COUNT = BodyPart.values().length;
    private static final BodyHitAnswer PASS = new BodyHitAnswer(Kind.PASS, null);
    private static final BodyHitAnswer VOIDED = new BodyHitAnswer(Kind.VOIDED, null);
    private static final BodyHitAnswer ABSORBED = new BodyHitAnswer(Kind.ABSORBED, null);
    private static final BodyHitAnswer BLOCKED = new BodyHitAnswer(Kind.BLOCKED, null);
    private static final BodyHitAnswer SPENT = new BodyHitAnswer(Kind.SPENT, null);

    private final Kind kind;
    private final float @Nullable [] factors;

    private BodyHitAnswer(Kind kind, float @Nullable [] factors) {
        this.kind = kind;
        this.factors = factors;
    }

    /** Not mine. / 与我无关。 */
    public static BodyHitAnswer pass() {
        return PASS;
    }

    /** An immunity: the hit does nothing, nothing is consumed. / 免疫：这一击无效，不消耗任何东西。 */
    public static BodyHitAnswer voided() {
        return VOIDED;
    }

    /**
     * A layer took the hit and the rule has spent it; a piercing hit goes on through it. / 一层护盾承受了这一击且规则已将其
     * 扣除；带穿透的一击会穿过它继续。
     */
    public static BodyHitAnswer absorbed() {
        return ABSORBED;
    }

    /** A barrier took the hit; nothing pierces it. / 一道屏障挡下了这一击；任何穿透都无效。 */
    public static BodyHitAnswer blocked() {
        return BLOCKED;
    }

    /**
     * A layer is consumed and the hit goes on, whatever its pierce budget. / 一层护盾被消耗，这一击继续，与其穿透额度无关。
     */
    public static BodyHitAnswer spent() {
        return SPENT;
    }

    /**
     * The hit goes on with the amount on each part multiplied by {@code factors[part.ordinal()]} before armour. A
     * factor is limited to {@code 0..1}; NaN counts as 1. The array must have one entry per {@link BodyPart}.
     * 这一击继续，但各部位上的数值在计算护甲之前乘以 {@code factors[part.ordinal()]}。系数被限制在 {@code 0..1}；NaN 视为 1。
     * 数组必须为每个 {@link BodyPart} 各有一项。
     */
    public static BodyHitAnswer scaled(float[] factors) {
        if (factors.length != PART_COUNT) {
            throw new IllegalArgumentException("one factor per body part: " + factors.length);
        }
        float[] copy = new float[PART_COUNT];
        for (int part = 0; part < PART_COUNT; part++) {
            copy[part] = limit(factors[part]);
        }
        return new BodyHitAnswer(Kind.SCALED, copy);
    }

    /**
     * {@link #scaled(float[])} for one part: every other part keeps its amount. / 只针对一个部位的 {@link #scaled(float[])}：
     * 其余部位的数值不变。
     */
    public static BodyHitAnswer scaled(BodyPart part, float factor) {
        float[] factors = new float[PART_COUNT];
        Arrays.fill(factors, 1.0F);
        factors[part.ordinal()] = limit(factor);
        return new BodyHitAnswer(Kind.SCALED, factors);
    }

    public Kind kind() {
        return kind;
    }

    /**
     * The factor of {@code part}: what a {@link #scaled} answer gave it, 1 for every other answer. / {@code part} 的系数：
     * {@link #scaled} 答复给出的值，其余答复为 1。
     */
    public float factor(BodyPart part) {
        return factors == null ? 1.0F : factors[part.ordinal()];
    }

    private static float limit(float factor) {
        return Float.isNaN(factor) ? 1.0F : Math.clamp(factor, 0.0F, 1.0F);
    }

    @Override
    public String toString() {
        return factors == null ? kind.name() : kind.name() + Arrays.toString(factors);
    }
}
