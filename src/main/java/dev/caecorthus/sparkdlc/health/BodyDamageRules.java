package dev.caecorthus.sparkdlc.health;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Set;

/**
 * Pure arithmetic of damage to the body-health pool: no Minecraft state, usable from both sides and from plain unit
 * tests. A pool is an {@code int[]} indexed by {@link BodyPart#ordinal()}.
 *
 * <p>Damage lands on a set of parts and is shared among those that still have health in proportion to their maximum
 * (two legs share evenly, the whole body shares 35 : 85 : 70 : 60 : 60 : 65 : 65 : 20 : 20). What a part cannot absorb
 * because it reached zero overflows to every part that still has health, again in proportion to its maximum, until
 * the damage is used up or the whole pool is empty. So a destroyed limb never shields the rest of the body. A foot
 * is the exception in size, not in kind (owner 2026-12-01): what it cannot absorb spreads at only
 * {@link #DESTROYED_FOOT_OVERFLOW} of itself ({@link #overflowFactor}), both what lands on a foot already at zero
 * and what is left past the health of a foot the hit destroys. A hit whose targets all have no health left is shared
 * among them by their maxima first, so each target's share spreads at its own factor. Damage that is already
 * overflow (spread over the pool) is not reduced again. A pool is lethal once a {@linkplain BodyPart#vital() vital}
 * part is at zero.</p>
 *
 * <p>Armour is per part. Each target's share of a hit is multiplied by that part's pass-through factor before the
 * part absorbs it ({@link #apply(int[], Set, int, float[])}); the factor is vanilla's armour formula on the vanilla
 * amount of the hit ({@link #armorReduction}), fed with the base values of the worn piece that covers the part,
 * scaled by its durability left and by its slot's coefficients ({@link #passThrough}). Overflow is not reduced a
 * second time. A piece that reduced a share wears by {@link #armorWear}.</p>
 *
 * <p>A hit may also name an amount for each part instead of one amount for a set ({@link #applyEach}): a blast adds
 * up what struck each part and lands all of it as one hit. Overflow and lethality are the same.</p>
 *
 * <p>"Maximum" is the player's current maximum of each part ({@link BodyHealthComponent#maxHealth(BodyPart)}), given
 * as an array {@code max} indexed by {@link BodyPart#ordinal()}; the overloads without it take every part at its
 * base maximum ({@link BodyPart#maxHealth()}), which is what every player has until a maximum is lowered.</p>
 *
 * 部位血量池受伤的纯算术：不涉及 Minecraft 状态，两端与普通单元测试均可使用。血量池是以 {@link BodyPart#ordinal()} 为下标的
 * {@code int[]}。
 *
 * <p>伤害落在一组部位上，由其中仍有血量的部位按各自上限的比例分担（双腿平分，全身按
 * 35 : 85 : 70 : 60 : 60 : 65 : 65 : 20 : 20 分担）。某部位因归零而吸收不了的部分，会溢出到所有仍有血量的部位，同样按上限
 * 比例分担，直到伤害用尽或整个血量池清空。因此被打废的肢体不会成为其余部位的挡箭牌。脚只在倍率上例外（所有者 2026-12-01）：
 * 它吸收不了的部分只按自身的 {@link #DESTROYED_FOOT_OVERFLOW} 扩散（{@link #overflowFactor}），无论是落在已归零的脚上的伤害，
 * 还是这一击打废某只脚后超出其血量的剩余部分。目标部位全部归零的一击先按上限在这些目标之间分担，每份再按各自部位的倍率扩散。
 * 已经属于溢出（摊到全身）的伤害不再缩减。只要有一个{@linkplain BodyPart#vital() 要害}部位归零，血量池即为致死状态。</p>
 *
 * <p>护甲按部位计算。一次受击中每个目标部位分到的份额，在该部位吸收之前先乘以它的穿透系数
 * （{@link #apply(int[], Set, int, float[])}）；该系数是把原版护甲公式用在这次受击的原版伤害量上得到的
 * （{@link #armorReduction}），代入的是覆盖该部位的穿戴物的基础值，并按其剩余耐久与所在槽位的系数缩放（{@link #passThrough}）。
 * 溢出的伤害不会再次减免。减免过份额的穿戴物按 {@link #armorWear} 损耗耐久。</p>
 *
 * <p>一次受击也可以为每个部位各给一个数值，而不是为一组部位给一个数值（{@link #applyEach}）：爆炸把落在各部位上的量分别累加，
 * 再作为一击整体落下。溢出与致死规则相同。</p>
 *
 * <p>“上限”指玩家每个部位的当前上限（{@link BodyHealthComponent#maxHealth(BodyPart)}），以 {@link BodyPart#ordinal()}
 * 为下标的数组 {@code max} 传入；不带该参数的重载把每个部位都按基础上限（{@link BodyPart#maxHealth()}）计算，在上限被降低
 * 之前每名玩家都是如此。</p>
 */
public final class BodyDamageRules {
    /**
     * Body damage per point of vanilla damage: a vanilla player has 20 health, the pool 480, and a 10-point hit
     * should matter against a 35-point head.
     * 每点原版伤害折算的部位伤害：原版玩家 20 血，血量池 480 点，10 点的一击应当对 35 点的头部有分量。
     */
    public static final int VANILLA_DAMAGE_SCALE = 10;

    /**
     * Slot coefficients ({@link BodyArmorSlot}): a piece's base armour and toughness times these are what the armour
     * formula takes, so that one piece protects the parts it covers about as a full vanilla set protects a body. The
     * head offset is added after the durability scaling, so a worn-out helmet still counts as 1 armour point. The
     * head (×7) and legs (×3.5) armour scales were raised by the owner on 2026-12-04 so that a diamond or netherite
     * helmet (3 → 22) and leggings (6 → 21) reach the formula's 20-point cap as the chestplate (8 → 20) and boots
     * (3 → 21) already did; before that they stopped at 19 and 18.
     * 槽位系数（{@link BodyArmorSlot}）：穿戴物的基础护甲与韧性乘以这些系数后代入护甲公式，使一件穿戴物对其覆盖部位的防护大致
     * 相当于一整套原版护甲对全身的防护。头部的偏移量在耐久缩放之后才加上，因此快报废的头盔仍算 1 点护甲。头部（×7）与腿部
     * （×3.5）的护甲系数由所有者于 2026-12-04 调高，使钻石或下界合金头盔（3 → 22）与护腿（6 → 21）也能达到公式的 20 点上限，
     * 与胸甲（8 → 20）和靴子（3 → 21）一致；此前二者只到 19 与 18。
     */
    public static final float HEAD_ARMOR_SCALE = 7.0F;
    public static final float HEAD_ARMOR_OFFSET = 1.0F;
    public static final float HEAD_TOUGHNESS_SCALE = 4.0F;
    public static final float CHEST_ARMOR_SCALE = 2.5F;
    public static final float CHEST_TOUGHNESS_SCALE = 3.0F;
    public static final float LEGS_ARMOR_SCALE = 3.5F;
    public static final float LEGS_TOUGHNESS_SCALE = 3.0F;
    /**
     * Boots are small next to a vanilla set (iron 2 of 15, diamond 3 of 20, leather 1 of 7), so their armour is
     * scaled about seven times and their toughness (diamond 2 of 8) four times (my call, owner agreed 2026-12-01 that
     * boots protect the feet). / 靴子相对整套原版护甲很小（铁 2/15、钻石 3/20、皮革 1/7），因此护甲约放大七倍、韧性（钻石 2/8）
     * 放大四倍（我的取值；所有者 2026-12-01 同意靴子保护双脚）。
     */
    public static final float FEET_ARMOR_SCALE = 7.0F;
    public static final float FEET_TOUGHNESS_SCALE = 4.0F;

    /**
     * What a destroyed foot passes on (owner 2026-12-01, "损毁后伤害扩散倍率为 0.2x"): the share of what a foot cannot
     * absorb that overflows to the rest of the body ({@link #overflowFactor}).
     * 被打废的脚向外传递的比例（所有者 2026-12-01，“损毁后伤害扩散倍率为 0.2x”）：脚吸收不了的部分中溢出到身体其余部位的比例
     * （{@link #overflowFactor}）。
     */
    public static final double DESTROYED_FOOT_OVERFLOW = 0.2;

    /** The cap of the armour formula: 20 effective armour points, an 80 % reduction. / 护甲公式的上限：20 点有效护甲，即减免 80%。 */
    public static final float MAX_EFFECTIVE_ARMOR = 20.0F;
    private static final float ARMOR_POINTS_PER_FULL_REDUCTION = 25.0F;

    private static final BodyPart[] PARTS = BodyPart.values();
    /** No armour anywhere; never written. / 全身无护甲；从不写入。 */
    private static final float[] UNARMORED = unarmored();
    /** Every part at its base maximum; never written. / 每个部位均为基础上限；从不写入。 */
    private static final int[] BASE_MAX = BodyHealthRules.baseMax();

    private BodyDamageRules() {
    }

    /**
     * The body damage of a vanilla damage amount: {@code amount ×} {@link #VANILLA_DAMAGE_SCALE}, rounded, never
     * less than 1 for a positive amount and never more than the whole pool; 0 for zero, a negative amount or NaN.
     * 原版伤害量对应的部位伤害：{@code amount ×} {@link #VANILLA_DAMAGE_SCALE} 后四舍五入，正数至少为 1，且不超过整个
     * 血量池；零、负数或 NaN 得 0。
     */
    public static int fromVanilla(float amount) {
        return fromVanilla(amount, BodyHealthRules.TOTAL_MAX);
    }

    /**
     * {@link #fromVanilla(float)} capped at {@code totalMax}, the whole pool of the player it lands on (the sum of
     * their current maxima, {@link BodyHealthComponent#totalMaxHealth()}); {@code totalMax} is at least 1.
     * 以 {@code totalMax} 封顶的 {@link #fromVanilla(float)}：{@code totalMax} 是受击玩家的整个血量池（其当前上限之和，
     * {@link BodyHealthComponent#totalMaxHealth()}），至少为 1。
     */
    public static int fromVanilla(float amount, int totalMax) {
        if (!(amount > 0.0F)) {
            return 0;
        }
        int cap = Math.max(1, totalMax);
        double scaled = (double) amount * VANILLA_DAMAGE_SCALE;
        if (scaled >= cap) {
            return cap;
        }
        return Math.max(1, (int) Math.round(scaled));
    }

    /**
     * Deals {@code damage} to {@code targets} of {@code health} in place (see the class comment), with no armour, and
     * returns the damage the pool absorbed, which is less than {@code damage} only when the pool ran empty or a foot
     * passed on less than it could not absorb ({@link #overflowFactor}). A target set with no health left passes the
     * damage on as overflow, each target's share (by its maximum) at its own factor; an empty one passes all of it.
     * 就地对 {@code health} 的 {@code targets} 造成 {@code damage} 点伤害（见类注释），不计护甲，返回血量池实际吸收的伤害；
     * 只有血量池被清空、或某只脚传出的少于它吸收不了的量（{@link #overflowFactor}）时它才小于 {@code damage}。目标部位全部归零
     * 时，伤害按溢出处理，每个目标（按其上限）分到的份额按各自的倍率扩散；目标为空时全部伤害按溢出处理。
     */
    public static int apply(int[] health, Set<BodyPart> targets, int damage) {
        return apply(health, BASE_MAX, targets, damage, UNARMORED);
    }

    /**
     * {@link #apply(int[], Set, int)} through armour: {@code damage} is shared among the targets that still have
     * health exactly as without armour ({@link #targetShares}), each share is then multiplied by that part's
     * {@code passThrough} factor (indexed by {@link BodyPart#ordinal()}, 1 = no armour) and rounded, and the part
     * absorbs what it can of it. What it cannot absorb overflows to every part that still has health as usual and is
     * not reduced again: it already went through the armour of the part it landed on. A hit whose targets have no
     * health left is overflow from the start and meets no armour at all. With every factor 1 this is exactly
     * {@link #apply(int[], Set, int)}. Returns the damage the pool absorbed, which armour makes less than
     * {@code damage}.
     * 带护甲的 {@link #apply(int[], Set, int)}：{@code damage} 先与无护甲时完全一样地在仍有血量的目标部位间分担
     * （{@link #targetShares}），每份再乘以该部位的 {@code passThrough} 穿透系数（以 {@link BodyPart#ordinal()} 为下标，1 表示
     * 无护甲）并四舍五入，由该部位尽量吸收。吸收不了的部分照常溢出到所有仍有血量的部位，且不再减免：它已经穿过了所落部位的护甲。
     * 目标部位全部归零的一击从一开始就是溢出，完全不经过护甲。所有系数均为 1 时与 {@link #apply(int[], Set, int)} 完全一致。
     * 返回血量池实际吸收的伤害；有护甲时它小于 {@code damage}。
     */
    public static int apply(int[] health, Set<BodyPart> targets, int damage, float[] passThrough) {
        return apply(health, BASE_MAX, targets, damage, passThrough);
    }

    /**
     * {@link #apply(int[], Set, int, float[])} on a pool whose current maxima are {@code max} (the sharing weights,
     * see the class comment). / 当前上限为 {@code max} 的血量池上的 {@link #apply(int[], Set, int, float[])}（分担权重，见类注释）。
     */
    public static int apply(int[] health, int[] max, Set<BodyPart> targets, int damage, float[] passThrough) {
        return apply(health, max, targets, damage, passThrough, null);
    }

    /**
     * {@link #apply(int[], int[], Set, int, float[])} that also adds to {@code landed} (indexed by
     * {@link BodyPart#ordinal()}; null for nothing) the points that struck each part: its share after armour, or the
     * share of a target already at zero, and every overflow share it was allotted while it still had health. What a
     * part took past its health is then {@code landed - (before - after)} ({@link #lethalOverflow}).
     * 同时把打在每个部位上的点数累加到 {@code landed}（以 {@link BodyPart#ordinal()} 为下标；null 表示不记录）的
     * {@link #apply(int[], int[], Set, int, float[])}：它在护甲之后的份额，或已归零目标的份额，以及它仍有血量时分到的每一份溢出。
     * 部位承受的超出其血量的部分即为 {@code landed - (before - after)}（{@link #lethalOverflow}）。
     */
    public static int apply(int[] health, int[] max, Set<BodyPart> targets, int damage, float[] passThrough,
                            int[] landed) {
        int absorbedInAll = 0;
        int remaining = Math.max(0, damage);
        boolean[] candidates = new boolean[PARTS.length];
        if (remaining > 0 && liveTargets(health, targets, candidates)) {
            int[] shares = share(remaining, candidates, max);
            remaining = 0;
            for (BodyPart part : PARTS) {
                int index = part.ordinal();
                int passed = passed(shares[index], passThrough[index]);
                int absorbed = Math.min(passed, health[index]);
                health[index] -= absorbed;
                absorbedInAll += absorbed;
                remaining += spilled(part, passed - absorbed);
                land(landed, index, passed);
            }
        } else if (remaining > 0 && !targets.isEmpty()) {
            // Every target is at zero: the hit lands on them as it would on whole ones (by their maxima) and each
            // share spreads at its own factor, so a fall on two dead feet passes on a fifth of itself.
            // 目标部位全部归零：这一击按满血时的方式（按上限）落在它们身上，每份按各自的倍率扩散，因此落在两只已打废的脚上的
            // 摔落只传出五分之一。
            boolean[] all = new boolean[PARTS.length];
            for (BodyPart part : targets) {
                all[part.ordinal()] = true;
            }
            int[] shares = share(remaining, all, max);
            remaining = 0;
            for (BodyPart part : PARTS) {
                remaining += spilled(part, shares[part.ordinal()]);
                land(landed, part.ordinal(), shares[part.ordinal()]);
            }
        }
        return absorbedInAll + overflow(health, max, remaining, landed);
    }

    /**
     * A hit that lands its own amount on each part instead of one amount shared over a set: {@code damage} (indexed
     * by {@link BodyPart#ordinal()}, body points) names what struck each part. A part that still has health takes
     * its amount behind its own {@code passThrough} factor (1 = no armour), rounded, and absorbs what it can of it;
     * what it cannot absorb, and the whole amount of a part that was already at zero (which meets no armour, as a
     * hit on such a part never does), overflows to every part that still has health exactly as in
     * {@link #apply(int[], Set, int, float[])} (a foot's at its {@link #overflowFactor}) and is not reduced again.
     * Which parts have health is read before the hit, for all of them at once. Returns the damage the pool absorbed.
     * 每个部位各自承受一个数值、而不是把一个数值分摊到一组部位上的一击：{@code damage}（以 {@link BodyPart#ordinal()} 为下标，
     * 单位为部位伤害点）给出落在各部位上的量。仍有血量的部位隔着自己的 {@code passThrough} 穿透系数（1 表示无护甲）承受该量，
     * 四舍五入后尽量吸收；吸收不了的部分，以及落在已归零部位上的全部数值（它不经过护甲，落在这类部位上的受击一向如此），
     * 与 {@link #apply(int[], Set, int, float[])} 完全一样地溢出到所有仍有血量的部位（脚按其 {@link #overflowFactor}），且不再减免。哪些部位仍有血量按受击之前
     * 的状态一次性读取。返回血量池实际吸收的伤害。
     */
    public static int applyEach(int[] health, int[] damage, float[] passThrough) {
        return applyEach(health, BASE_MAX, damage, passThrough);
    }

    /**
     * {@link #applyEach(int[], int[], float[])} on a pool whose current maxima are {@code max} (the overflow weights).
     * 当前上限为 {@code max} 的血量池上的 {@link #applyEach(int[], int[], float[])}（溢出权重）。
     */
    public static int applyEach(int[] health, int[] max, int[] damage, float[] passThrough) {
        return applyEach(health, max, damage, passThrough, null);
    }

    /**
     * {@link #applyEach(int[], int[], int[], float[])} that also adds to {@code landed} (null for nothing) the points
     * that struck each part, as {@link #apply(int[], int[], Set, int, float[], int[])} does: its own amount after
     * armour (all of it for a part already at zero) and every overflow share it was allotted.
     * 同时把打在每个部位上的点数累加到 {@code landed}（null 表示不记录）的 {@link #applyEach(int[], int[], int[], float[])}，
     * 与 {@link #apply(int[], int[], Set, int, float[], int[])} 相同：它自己的数值在护甲之后的部分（已归零的部位为全部），以及它
     * 分到的每一份溢出。
     */
    public static int applyEach(int[] health, int[] max, int[] damage, float[] passThrough,
                                 int[] landed) {
        int absorbedInAll = 0;
        int remaining = 0;
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            int landing = Math.max(0, damage[index]);
            if (landing == 0) {
                continue;
            }
            if (health[index] <= 0) {
                remaining = saturatedSum(remaining, spilled(part, landing));
                land(landed, index, landing);
                continue;
            }
            int passed = passed(landing, passThrough[index]);
            int absorbed = Math.min(passed, health[index]);
            health[index] -= absorbed;
            absorbedInAll += absorbed;
            remaining = saturatedSum(remaining, spilled(part, passed - absorbed));
            land(landed, index, passed);
        }
        return absorbedInAll + overflow(health, max, remaining, landed);
    }

    /**
     * Contained damage: each part loses its own {@code damage} (indexed by {@link BodyPart#ordinal()}) down to zero
     * and no further. Nothing overflows: what a part cannot absorb is lost, a part already at zero takes nothing, and
     * no other part is touched. No armour. What a condition deals (a bleed tick, the strain of a broken limb, see
     * {@link BodyHit.Builder#asCondition}). Changes {@code health} in place and returns the points really taken.
     * 受限伤害：每个部位各自承受 {@code damage} 中自己的数值（以 {@link BodyPart#ordinal()} 为下标），扣到零为止，绝不更多。
     * 没有任何溢出：部位吸收不了的部分直接作废，已归零的部位不承受任何伤害，其他部位不受影响。不计护甲。这是伤病状态造成的伤害
     * （出血跳伤、骨折肢体的劳损，见 {@link BodyHit.Builder#asCondition}）。原地修改 {@code health}，返回实际扣除的点数。
     */
    public static int applyContained(int[] health, int[] damage) {
        int absorbedInAll = 0;
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            int absorbed = Math.min(Math.max(0, damage[index]), health[index]);
            if (absorbed > 0) {
                health[index] -= absorbed;
                absorbedInAll += absorbed;
            }
        }
        return absorbedInAll;
    }

    /** {@link #applyEach(int[], int[], float[])} with no armour. / 不计护甲的 {@link #applyEach(int[], int[], float[])}。 */
    public static int applyEach(int[] health, int[] damage) {
        return applyEach(health, BASE_MAX, damage, UNARMORED);
    }

    /**
     * Spreads {@code remaining} points over every part that still has health, in proportion to its maximum
     * ({@code max}), round after round until they are used up or the pool is empty; returns what the pool absorbed.
     * 把 {@code remaining} 点按上限（{@code max}）比例摊到所有仍有血量的部位上，逐轮进行，直到用尽或血量池清空；返回血量池
     * 吸收的量。
     */
    private static int overflow(int[] health, int[] max, int remaining, int[] landed) {
        int absorbedInAll = 0;
        boolean[] candidates = new boolean[PARTS.length];
        while (remaining > 0) {
            boolean any = false;
            for (BodyPart part : PARTS) {
                candidates[part.ordinal()] = health[part.ordinal()] > 0;
                any |= candidates[part.ordinal()];
            }
            if (!any) {
                break;
            }
            int[] shares = share(remaining, candidates, max);
            for (BodyPart part : PARTS) {
                int index = part.ordinal();
                land(landed, index, shares[index]);
                int absorbed = Math.min(shares[index], health[index]);
                health[index] -= absorbed;
                absorbedInAll += absorbed;
                remaining -= absorbed;
            }
            // Every round either uses the damage up or empties at least one candidate, so this ends.
            // 每一轮要么用尽伤害，要么至少清空一个候选部位，因此必然结束。
        }
        return absorbedInAll;
    }

    /**
     * The share of what {@code part} cannot absorb that overflows to the rest of the body: {@link #DESTROYED_FOOT_OVERFLOW}
     * for a foot, 1 for every other part. Applies to what lands on the part itself (on its share of a hit, or its own
     * amount), not to overflow from elsewhere that the part was allotted.
     * {@code part} 吸收不了的部分中溢出到身体其余部位的比例：脚为 {@link #DESTROYED_FOOT_OVERFLOW}，其余部位均为 1。只作用于
     * 落在该部位自身上的伤害（它在一击中的份额或它自己的数值），不作用于从别处溢出、恰好分到该部位的伤害。
     */
    public static double overflowFactor(BodyPart part) {
        return switch (part) {
            case LEFT_FOOT, RIGHT_FOOT -> DESTROYED_FOOT_OVERFLOW;
            default -> 1.0;
        };
    }

    /**
     * {@code points} that {@code part} could not absorb, times its {@link #overflowFactor}, rounded to the nearest
     * point (0 allowed); 0 for none. / {@code part} 吸收不了的 {@code points} 乘以其 {@link #overflowFactor} 并四舍五入
     * （可为 0）；没有时为 0。
     */
    static int spilled(BodyPart part, int points) {
        if (points <= 0) {
            return 0;
        }
        double factor = overflowFactor(part);
        return factor == 1.0 ? points : (int) Math.round(points * factor);
    }

    /** {@code a + b} for non-negative values, capped at the largest int. / 非负数的 {@code a + b}，以 int 上限封顶。 */
    private static int saturatedSum(int a, int b) {
        long sum = (long) a + b;
        return sum >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    /**
     * The share of {@code damage} that lands on each target of {@code health} that still has health, before armour
     * (indexed by {@link BodyPart#ordinal()}, summing to {@code damage}); all zeros when no target has health left,
     * where the hit is overflow and meets no armour. Does not change {@code health}.
     * {@code damage} 落在 {@code health} 中每个仍有血量的目标部位上的份额，尚未计护甲（以 {@link BodyPart#ordinal()} 为下标，
     * 总和为 {@code damage}）；没有目标部位仍有血量时全为零，此时这一击属于溢出，不经过护甲。不修改 {@code health}。
     */
    public static int[] targetShares(int[] health, Set<BodyPart> targets, int damage) {
        return targetShares(health, BASE_MAX, targets, damage);
    }

    /**
     * {@link #targetShares(int[], Set, int)} on a pool whose current maxima are {@code max} (the sharing weights).
     * 当前上限为 {@code max} 的血量池上的 {@link #targetShares(int[], Set, int)}（分担权重）。
     */
    public static int[] targetShares(int[] health, int[] max, Set<BodyPart> targets, int damage) {
        boolean[] candidates = new boolean[PARTS.length];
        if (damage <= 0 || !liveTargets(health, targets, candidates)) {
            return new int[PARTS.length];
        }
        return share(damage, candidates, max);
    }

    /**
     * The fraction of a hit that armour takes away, {@code 0..0.8}: vanilla's armour formula,
     * {@code min(20, max(armor / 5, armor − 4 × damage / (toughness + 8))) / 25}, on the vanilla {@code damage}
     * amount of the hit (before {@link #VANILLA_DAMAGE_SCALE}). This is {@code DamageUtil.getDamageLeft} of 1.21.1
     * with the same float arithmetic, without its enchantment "armor effectiveness" step (the breach enchantment of
     * the attacking weapon).
     * 护甲从一次受击中减去的比例，{@code 0..0.8}：把原版护甲公式
     * {@code min(20, max(armor / 5, armor − 4 × damage / (toughness + 8))) / 25} 用在这次受击的原版伤害量 {@code damage}
     * 上（乘 {@link #VANILLA_DAMAGE_SCALE} 之前）。它就是 1.21.1 的 {@code DamageUtil.getDamageLeft}，浮点运算方式相同，但不含
     * 其中附魔“护甲有效性”那一步（攻击武器的破甲附魔）。
     */
    public static float armorReduction(float damage, float armor, float toughness) {
        float softening = 2.0F + toughness / 4.0F;
        float floor = armor * 0.2F;
        float effective = armor - damage / softening;
        // MathHelper.clamp(effective, floor, 20): the floor wins when the two bounds cross.
        // 即 MathHelper.clamp(effective, floor, 20)：上下界交叉时以下界为准。
        effective = effective < floor ? floor : Math.min(effective, MAX_EFFECTIVE_ARMOR);
        return effective / ARMOR_POINTS_PER_FULL_REDUCTION;
    }

    /**
     * The vanilla damage left of {@code damage} behind this armour: {@code damage × (1 −} {@link #armorReduction}
     * {@code )}. / 原版伤害 {@code damage} 穿过该护甲后剩下的量：{@code damage × (1 −} {@link #armorReduction}{@code )}。
     */
    public static float damageLeft(float damage, float armor, float toughness) {
        return damage * (1.0F - armorReduction(damage, armor, toughness));
    }

    /**
     * How much of its durability a piece has left, {@code 0..1}: {@code (maxDurability − durabilityLost) /
     * maxDurability}, and 1 for a piece without durability ({@code maxDurability <= 0}).
     * 穿戴物剩余耐久的比例，{@code 0..1}：{@code (maxDurability − durabilityLost) / maxDurability}；没有耐久的穿戴物
     * （{@code maxDurability <= 0}）为 1。
     */
    public static float durabilityRatio(int maxDurability, int durabilityLost) {
        if (maxDurability <= 0) {
            return 1.0F;
        }
        return Math.clamp(maxDurability - durabilityLost, 0, maxDurability) / (float) maxDurability;
    }

    /**
     * The pass-through factor ({@code 1 −} {@link #armorReduction}) of a hit of the vanilla amount {@code damage} on
     * a part covered by a piece worn in {@code slot} with these base values and this {@link #durabilityRatio}: the
     * ratio scales both base values linearly, then the slot's coefficients apply ({@link BodyArmorSlot#armor},
     * {@link BodyArmorSlot#toughness}).
     * 原版伤害量为 {@code damage} 的一击落在某部位上的穿透系数（{@code 1 −} {@link #armorReduction}），该部位由穿在
     * {@code slot} 的穿戴物覆盖，其基础值与 {@link #durabilityRatio} 如参数所示：比例先对两个基础值做线性缩放，再套用槽位系数
     * （{@link BodyArmorSlot#armor}、{@link BodyArmorSlot#toughness}）。
     */
    public static float passThrough(BodyArmorSlot slot, float baseArmor, float baseToughness, float durabilityRatio,
                                    float damage) {
        return 1.0F - armorReduction(damage, slot.armor(baseArmor, durabilityRatio),
                slot.toughness(baseToughness, durabilityRatio));
    }

    /**
     * The durability a piece loses to a hit of the vanilla amount {@code amount} worth {@code damage} body points of
     * which {@code covered} were shared, before armour, onto the parts it covers:
     * {@code max(1, round(amount × covered ÷ damage))}, one point per vanilla damage point that landed on what it
     * covers. 0 when nothing landed there ({@code covered <= 0}).
     * 原版伤害量为 {@code amount}、折合 {@code damage} 点部位伤害的一击中，有 {@code covered} 点（未计护甲）分到了某穿戴物覆盖的
     * 部位上时，该穿戴物损耗的耐久：{@code max(1, round(amount × covered ÷ damage))}，即落在其覆盖部位上的每点原版伤害损耗一点。
     * 没有伤害落在那里（{@code covered <= 0}）时为 0。
     */
    public static int armorWear(float amount, int covered, int damage) {
        if (covered <= 0 || damage <= 0 || !(amount > 0.0F)) {
            return 0;
        }
        double wear = (double) amount * covered / damage;
        return wear >= Integer.MAX_VALUE ? Integer.MAX_VALUE : Math.max(1, (int) Math.round(wear));
    }

    /** Whether a vital part of {@code health} is at zero. / {@code health} 中是否有要害部位归零。 */
    public static boolean isLethal(int[] health) {
        for (BodyPart part : PARTS) {
            if (part.vital() && health[part.ordinal()] <= 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * What a hit did past zero on a vital part (see {@link LethalOverflow}), from the pool {@code before} and
     * {@code after} it and the points that struck each part ({@code landed}, as the overloads of {@link #apply} and
     * {@link #applyEach} that take it count them); null when {@code after} is not lethal. Of the vital parts at zero
     * after the hit the one with the most points past zero, the first in {@link BodyPart} order (the head) on a tie;
     * points past zero are {@code max(0, landed - (before - after))}.
     * 根据一击之前的血量池 {@code before}、之后的 {@code after} 以及打在每个部位上的点数 {@code landed}（由接收它的
     * {@link #apply}、{@link #applyEach} 重载统计），得出这一击在要害部位上越过零点的部分（见 {@link LethalOverflow}）；
     * {@code after} 不处于致死状态时为 null。在这一击之后归零的要害部位中取越过零点点数最多的，相同时取 {@link BodyPart} 顺序
     * 中靠前的（头部）；越过零点的点数为 {@code max(0, landed - (before - after))}。
     */
    public static @Nullable LethalOverflow lethalOverflow(int[] before, int[] after, int[] landed) {
        LethalOverflow worst = null;
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            if (!part.vital() || after[index] > 0) {
                continue;
            }
            int past = Math.max(0, landed[index] - Math.max(0, before[index] - after[index]));
            if (worst == null || past > worst.points()) {
                worst = new LethalOverflow(part, past);
            }
        }
        return worst;
    }

    /**
     * The pool a hit is rolled back to when its kill was taken back: {@code before}, the pool as it stood before
     * that hit, with every vital part at least 1. A blow that was cancelled did not happen; and should the pool
     * already have been lethal before the blow, it must not stay so, or every later scratch would kill again.
     * Returns a new array.
     * 击杀被取消时受击回滚到的血量池：即这一击之前的 {@code before}，且每个要害部位至少为 1。被取消的一击等于没有发生；而假如
     * 血量池在这一击之前就已处于致死状态，也不能让它继续如此，否则之后任何轻微伤害都会再次击杀。返回新数组。
     */
    public static int[] rolledBack(int[] before) {
        return rolledBack(before, BASE_MAX);
    }

    /**
     * {@link #rolledBack(int[])} for a pool whose current maxima are {@code max}: each part is also kept within
     * {@code 0..max}, so a maximum lowered since {@code before} was taken holds. A maximum is at least 1, so a vital
     * part still comes back at 1 or more.
     * 当前上限为 {@code max} 的血量池的 {@link #rolledBack(int[])}：每个部位同时保持在 {@code 0..max} 之内，使
     * {@code before} 记录之后被降低的上限仍然有效。上限至少为 1，因此要害部位仍回到至少 1。
     */
    public static int[] rolledBack(int[] before, int[] max) {
        int[] pool = before.clone();
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            pool[index] = BodyHealthRules.clampTo(max[index], pool[index]);
            if (part.vital() && pool[index] < 1) {
                pool[index] = 1;
            }
        }
        return pool;
    }

    /** Adds {@code points} to {@code landed[index]} when counting. / 统计时把 {@code points} 累加到 {@code landed[index]}。 */
    private static void land(int[] landed, int index, int points) {
        if (landed != null && points > 0) {
            landed[index] = saturatedSum(landed[index], points);
        }
    }

    /** Marks the targets that still have health; false when there is none. / 标出仍有血量的目标部位；一个都没有时返回 false。 */
    private static boolean liveTargets(int[] health, Set<BodyPart> targets, boolean[] candidates) {
        boolean any = false;
        for (BodyPart part : targets) {
            if (health[part.ordinal()] > 0) {
                candidates[part.ordinal()] = true;
                any = true;
            }
        }
        return any;
    }

    /**
     * A share behind a pass-through factor, rounded. A factor of 1 or more (or NaN) leaves the share as it is, so an
     * unarmoured part takes exactly its share.
     * 份额乘以穿透系数并四舍五入。系数不小于 1（或为 NaN）时份额原样保留，因此无护甲的部位恰好承受自己的份额。
     */
    private static int passed(int share, float factor) {
        if (!(factor < 1.0F)) {
            return share;
        }
        return factor > 0.0F ? (int) Math.round((double) share * factor) : 0;
    }

    private static float[] unarmored() {
        float[] factors = new float[PARTS.length];
        Arrays.fill(factors, 1.0F);
        return factors;
    }

    /**
     * {@code amount} split among the candidate parts in proportion to their maximum health ({@code max}), summing
     * exactly to {@code amount}: each part gets the rounded-down share, and the points left go one each to the largest
     * remainders, an earlier part winning a tie.
     * 把 {@code amount} 按各候选部位的血量上限（{@code max}）比例拆分，总和恰为 {@code amount}：每个部位先得向下取整的份额，
     * 余下的点数按余数从大到小各分一点，余数相同时靠前的部位优先。
     */
    static int[] share(int amount, boolean[] candidates, int[] max) {
        int[] shares = new int[PARTS.length];
        long weight = 0;
        for (BodyPart part : PARTS) {
            if (candidates[part.ordinal()]) {
                weight += max[part.ordinal()];
            }
        }
        if (weight == 0 || amount <= 0) {
            return shares;
        }
        long[] remainders = new long[PARTS.length];
        int given = 0;
        for (BodyPart part : PARTS) {
            int index = part.ordinal();
            if (candidates[index]) {
                long scaled = (long) amount * max[index];
                shares[index] = (int) (scaled / weight);
                remainders[index] = scaled % weight;
                given += shares[index];
            }
        }
        for (int left = amount - given; left > 0; left--) {
            int best = -1;
            for (BodyPart part : PARTS) {
                int index = part.ordinal();
                if (candidates[index] && remainders[index] >= 0 && (best < 0 || remainders[index] > remainders[best])) {
                    best = index;
                }
            }
            shares[best]++;
            remainders[best] = -1;
        }
        return shares;
    }
}
