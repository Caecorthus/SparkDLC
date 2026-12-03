package dev.caecorthus.sparkdlc.attack.api;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * What a {@link ProtectionRule} says about one {@link Attack}. Six answers:
 * <ul>
 *     <li>{@link #pass()}: not mine. The rule changed nothing.</li>
 *     <li>{@link #voided()}: an immunity. The attack does nothing at all and the asking ends
 *     ({@link AttackOutcome#VOIDED}); no later rule is asked and no shield is spent on it.</li>
 *     <li>{@link #absorbed()}: a layer took the attack and is consumed. The rule has already spent that layer when it
 *     answers. Whether the attack stops there is the dispatcher's call: with no pierce left it ends
 *     ({@link AttackOutcome#ABSORBED}); while it still pierces the layer is gone all the same, one pierce is used up
 *     and the same rule is asked again, for its next layer, until it passes. A rule therefore never looks at the pierce
 *     budget itself, and answers {@code absorbed} once per layer.</li>
 *     <li>{@link #blocked()}: a barrier took the attack. Like {@code absorbed}, but no pierce budget gets through it:
 *     the attack always ends ({@link AttackOutcome#ABSORBED}).</li>
 *     <li>{@link #spent()}: a layer is consumed and the attack goes on regardless, without using its pierce budget.</li>
 *     <li>{@link #scaled}: the attack goes on, reduced on some parts of the body-health pool before armour: one factor in
 *     {@code 0..1} per part, in the pool's own part order (the health feature's {@code BodyPart} helpers build and
 *     read them). Factors of several rules multiply. Nothing is consumed by the answer itself. For a classic attack,
 *     which has no parts, it means {@code pass}.</li>
 * </ul>
 * Immutable; the factors are copied in and never handed out.
 *
 * {@link ProtectionRule} 对一次 {@link Attack} 的答复。共六种：{@link #pass()}（与我无关）；{@link #voided()}（免疫：攻击完全
 * 无效，询问结束，不再问之后的规则、不消耗护盾）；{@link #absorbed()}（一层承受了攻击并已被扣除；是否就此停下由分发器决定：没有
 * 剩余穿透时结束，仍有穿透时用掉一次穿透并就下一层再问同一条规则，因此规则从不查看穿透额度，每层答复一次）；
 * {@link #blocked()}（屏障挡下，任何穿透都穿不过）；{@link #spent()}（消耗一层、攻击照常继续，不占穿透额度）；{@link #scaled}
 * （攻击继续，但在护甲之前于部位血量池的某些部位被削弱：每部位一个 {@code 0..1} 的系数，按血量池自己的部位顺序，由血量功能的
 * {@code BodyPart} 辅助方法构造与读取；多条规则的系数相乘；对没有部位的原模式攻击即 {@code pass}）。不可变；系数复制传入、
 * 从不对外暴露。
 */
public final class ProtectionAnswer {
    /** See {@link ProtectionAnswer}. / 见 {@link ProtectionAnswer}。 */
    public enum Kind {
        PASS,
        VOIDED,
        ABSORBED,
        BLOCKED,
        SPENT,
        SCALED
    }

    private static final ProtectionAnswer PASS = new ProtectionAnswer(Kind.PASS, null);
    private static final ProtectionAnswer VOIDED = new ProtectionAnswer(Kind.VOIDED, null);
    private static final ProtectionAnswer ABSORBED = new ProtectionAnswer(Kind.ABSORBED, null);
    private static final ProtectionAnswer BLOCKED = new ProtectionAnswer(Kind.BLOCKED, null);
    private static final ProtectionAnswer SPENT = new ProtectionAnswer(Kind.SPENT, null);

    private final Kind kind;
    private final float @Nullable [] factors;

    private ProtectionAnswer(Kind kind, float @Nullable [] factors) {
        this.kind = kind;
        this.factors = factors;
    }

    /** Not mine. / 与我无关。 */
    public static ProtectionAnswer pass() {
        return PASS;
    }

    /** An immunity: the attack does nothing, nothing is consumed. / 免疫：攻击无效，不消耗任何东西。 */
    public static ProtectionAnswer voided() {
        return VOIDED;
    }

    /**
     * A layer took the attack and the rule has spent it; a piercing attack goes on through it. / 一层承受了攻击且规则已将其
     * 扣除；带穿透的攻击会穿过它继续。
     */
    public static ProtectionAnswer absorbed() {
        return ABSORBED;
    }

    /** A barrier took the attack; nothing pierces it. / 一道屏障挡下了攻击；任何穿透都无效。 */
    public static ProtectionAnswer blocked() {
        return BLOCKED;
    }

    /** A layer is consumed and the attack goes on, whatever its pierce budget. / 消耗一层，攻击继续，与穿透额度无关。 */
    public static ProtectionAnswer spent() {
        return SPENT;
    }

    /**
     * The attack goes on with the amount on each part of the pool multiplied by {@code factors[part]} before armour. A
     * factor is limited to {@code 0..1}; NaN counts as 1. One entry per part of the pool, in its order (the pool checks
     * the length when it applies them).
     * 攻击继续，但血量池各部位上的数值在护甲之前乘以 {@code factors[部位]}。系数限制在 {@code 0..1}；NaN 视为 1。按血量池的部位
     * 顺序每个部位一项（血量池在应用时检查长度）。
     */
    public static ProtectionAnswer scaled(float[] factors) {
        if (factors.length == 0) {
            throw new IllegalArgumentException("a scaled answer needs at least one factor");
        }
        float[] copy = new float[factors.length];
        for (int part = 0; part < factors.length; part++) {
            copy[part] = limit(factors[part]);
        }
        return new ProtectionAnswer(Kind.SCALED, copy);
    }

    public Kind kind() {
        return kind;
    }

    /**
     * The factor of the part at {@code index}: what a {@link #scaled} answer gave it, 1 for every other answer and for
     * an index it has no entry for. / 下标 {@code index} 处部位的系数：{@link #scaled} 答复给出的值，其余答复以及没有该项时为 1。
     */
    public float factor(int index) {
        return factors == null || index < 0 || index >= factors.length ? 1.0F : factors[index];
    }

    /** How many factors a {@link #scaled} answer carries, 0 for any other. / {@link #scaled} 答复携带的系数个数，其余为 0。 */
    public int factorCount() {
        return factors == null ? 0 : factors.length;
    }

    private static float limit(float factor) {
        return Float.isNaN(factor) ? 1.0F : Math.clamp(factor, 0.0F, 1.0F);
    }

    @Override
    public String toString() {
        return factors == null ? kind.name() : kind.name() + Arrays.toString(factors);
    }
}
