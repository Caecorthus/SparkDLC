package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Every rule and number of the medical items (owner 2026-12-01), pure and shared by both sides: the server applies
 * them ({@link MedicalTreatments}), the client's inventory shows the same answers before a click. Nothing here reads
 * or writes Minecraft state; a {@link MedicalBodyState} is all it looks at.
 *
 * <p><b>What each kind treats.</b> Band-Aid: minor bleeding (tier 1) of a part. Bandage: tier 1..3 of a part, costing
 * the tier in uses. Tourniquet: tier 3..4 of an arm or a leg; that limb then takes 10 (contained) and the mood drops
 * 0.10. Hemostatic: tier 3..4 of a part. Splint: the fracture of a limb, destroyed or not (owner 2026-12-05: a destroyed limb keeps its fracture, and the
 * splint sets it; the limb stays destroyed). A limb is an arm, a leg
 * or a foot (the feet came 2026-12-01; {@code BodyConditionRules#isLimb}), so the tourniquet, the splint and the
 * surgery kits treat a foot as they treat a leg. Concentrated sedative:
 * 90 s of sedation, refused while 90 s or more are left (Last Stand's infinite sedation included). Tranquilizer: 120 s
 * of sedation and +0.20 mood. Stimulant (Vigor I, 60 s), R-03 serum (vanilla Resistance II, 60 s) and the
 * regenerative injector (vanilla Regeneration III and the hidden regeneration fatigue, 15 s) are never refused: each
 * dose goes through vanilla's {@code addStatusEffect}, which restarts the same level at its full duration and keeps a
 * stronger or longer instance from elsewhere (a weaker dose that outlasts it waits beneath it as a hidden instance;
 * the item is used up all the same); the injector also brings every destroyed abdomen and limb (feet included) to 10 and every maximum back to its base.
 * Experimental hemostatic: every bleeding everywhere, mood −0.50; refused when nothing bleeds. Surgery kits: a destroyed abdomen or limb (the field
 * kit to 1 HP and its current maximum ×0.8 rounded half up, min 1, so a foot's 20 becomes 16; the professional one to
 * 15 HP). Medkits:
 * {@link #medkitStep}. Every instant or timed use costs 1 use except the bandage.</p>
 *
 * <p><b>Target choice without a part</b> (a right-click in hand): bleeding items the highest tier they can treat and
 * pay for, ties in {@link BodyPart} order (head, chest, abdomen, left arm, right arm, left leg, right leg, left foot,
 * right foot); the tourniquet the limb with the highest tier ≥ 3; the splint the first fractured limb that is not destroyed in
 * the Orthopedist's order (legs, then feet, then arms, left before right), else the first fractured destroyed one; surgery kits the first destroyed part among
 * abdomen, left arm, right arm, left leg, right leg, left foot, right foot (head and chest at 0 mean death). Whole-body
 * kinds take no part.</p>
 *
 * 医疗物品的全部规则与数值（所有者 2026-12-01），纯逻辑，两端共用：服务端据此执行（{@link MedicalTreatments}），客户端背包在点击
 * 之前显示同样的答复。这里不读写任何 Minecraft 状态，只看一个 {@link MedicalBodyState}。
 *
 * <p><b>各种类治疗什么。</b>创口贴：一个部位的小流血（1 级）。绷带：一个部位的 1..3 级出血，消耗与等级相同的次数。止血带：手臂或
 * 腿的 3..4 级出血；之后该肢体受到 10 点（受限）伤害，理智降低 0.10。止血剂：一个部位的 3..4 级出血。夹板：肢体的骨折，无论是否损毁（所有者 2026-12-05：损毁的肢体保留骨折，夹板可以接好它；肢体仍然损毁）。
 * 肢体指手臂、腿或脚（双脚于 2026-12-01 加入；{@code BodyConditionRules#isLimb}），因此止血带、夹板与手术包对脚的处理与对腿相同。
 * 浓缩镇静药品：90 秒镇静，剩余镇静已达 90 秒或以上时拒绝（包括背水一战的无限镇静）。镇静剂：120 秒镇静并提升 0.20 理智。
 * 耐力增强剂（活力 I，60 秒）、R-03 试验剂（原版抗性提升 II，60 秒）与再生强效剂（原版生命恢复 III 与隐藏的再生疲劳，15 秒）从不
 * 拒绝：每一剂都经由原版 {@code addStatusEffect}，同等级重新开始完整时长，其他来源更强或更长的实例保留（比它弱但持续更久的一剂作为隐藏
 * 实例在其下等待；物品照样消耗）；再生强效剂还把每个损毁的腹部与肢体（包括脚）恢复到 10 点，并把每个上限恢复为基础值。
 * 试验性止血剂：止住全身所有出血，理智降低 0.50；没有出血时拒绝。手术包：一个损毁的腹部或肢体（临时手术包恢复到 1 点，当前上限 ×0.8
 * 四舍五入、至少为 1，因此脚的 20 变为 16；专业手术包恢复到 15 点）。急救包：见 {@link #medkitStep}。除绷带外，每次即时或计时使用消耗 1 次。</p>
 *
 * <p><b>未指定部位时的目标选择</b>（手持右键）：止血类物品选它能治疗且付得起的最高等级，同级按 {@link BodyPart} 顺序（头、胸、腹、
 * 左臂、右臂、左腿、右腿、左脚、右脚）；止血带选出血等级 ≥ 3 中最高的肢体；夹板按骨科大夫的顺序（先腿、再脚、后臂，先左后右）选
 * 第一个骨折且未损毁的肢体，没有时选第一个骨折的损毁肢体；手术包在腹部、左臂、右臂、左腿、右腿、左脚、右脚中选第一个损毁的部位（头部与胸部归零即死亡）。作用于
 * 全身的种类不取部位。</p>
 */
public final class MedicalRules {
    private static final BodyPart[] PARTS = BodyPart.values();
    /**
     * The splint's order, the same as {@code BodyConditions.healOneFracture}: legs, feet, arms, left before right.
     * 夹板的顺序，与 healOneFracture 相同：腿、脚、手臂，先左后右。
     */
    private static final BodyPart[] FRACTURE_ORDER = {
            BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT, BodyPart.LEFT_ARM,
            BodyPart.RIGHT_ARM
    };
    /**
     * Parts a surgery kit restores, in its order: the feet (2026-12-01) last, after the legs, as in {@link BodyPart}.
     * 手术包可恢复的部位，按其顺序：脚（2026-12-01）排在最后、紧随腿之后，与 {@link BodyPart} 一致。
     */
    private static final BodyPart[] SURGERY_ORDER = {
            BodyPart.ABDOMEN, BodyPart.LEFT_ARM, BodyPart.RIGHT_ARM, BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG,
            BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT
    };

    /** Ticks between two medkit steps. / 两步急救包治疗之间的刻数。 */
    public static final int MEDKIT_STEP_TICKS = 20;
    /** AFAK bleeding step costs, by tier 1..4. / AFAK 每级出血一步的消耗（1..4 级）。 */
    private static final int[] AFAK_BLEED_COSTS = {0, 20, 30, 50, 60};
    /** Professional medkit bleeding step costs, by tier 1..4. / 专业急救包每级出血一步的消耗（1..4 级）。 */
    private static final int[] PRO_MEDKIT_BLEED_COSTS = {0, 5, 10, 30, 40};
    /** The professional medkit's fracture step. / 专业急救包治疗骨折一步的消耗。 */
    public static final int PRO_MEDKIT_FRACTURE_COST = 40;
    public static final int AFAK_HEAL_PER_STEP = 30;
    public static final int PRO_MEDKIT_HEAL_PER_STEP = 15;

    public static final int TOURNIQUET_LIMB_DAMAGE = 10;
    /** Mood changes, 1 point = 0.01 of Wathe's mood. / 理智变化，1 点 = Wathe 理智的 0.01。 */
    public static final float TOURNIQUET_MOOD = -0.10F;
    public static final float TRANQUILIZER_MOOD = 0.20F;
    public static final float EXPERIMENTAL_HEMOSTATIC_MOOD = -0.50F;

    public static final int CONCENTRATED_SEDATION_TICKS = 90 * 20;
    public static final int TRANQUILIZER_SEDATION_TICKS = 120 * 20;
    /** Vigor I from the stimulant (owner 2026-12-01). / 耐力增强剂给予的活力 I（所有者 2026-12-01）。 */
    public static final int VIGOR_TICKS = 60 * 20;
    public static final int VIGOR_AMPLIFIER = 0;
    /**
     * Vanilla Regeneration III from the regenerative injector, and its hidden regeneration fatigue for as long.
     * 再生强效剂给予的原版生命恢复 III，以及同样时长的隐藏再生疲劳。
     */
    public static final int REGENERATION_TICKS = 15 * 20;
    public static final int REGENERATION_AMPLIFIER = 2;
    /** Vanilla Resistance II from the R-03 serum. / R-03 试验剂给予的原版抗性提升 II。 */
    public static final int RESISTANCE_TICKS = 60 * 20;
    public static final int RESISTANCE_AMPLIFIER = 1;

    /** What the injector brings a destroyed abdomen or limb to. / 再生强效剂把损毁的腹部或肢体恢复到的血量。 */
    public static final int REGEN_INJECTOR_RESTORED_HEALTH = 10;
    /**
     * Any Regeneration: points per part at each of vanilla's pulses (1 vanilla point = 10 body points).
     * 任何生命恢复：原版每次脉冲时每个部位恢复的点数（原版 1 点 = 部位 10 点）。
     */
    public static final int REGENERATION_HEAL_PER_PULSE = 10;
    public static final int FIELD_SURGERY_HEALTH = 1;
    public static final int PRO_SURGERY_HEALTH = 15;
    /**
     * How far (blocks, straight line on all three axes) the user of a surgery kit may be from where the surgery
     * started before it counts as moving ({@link #movedDuringSurgery}): one sixteenth of a block.
     * 手术包的使用者距手术开始处多远（格，三个轴上的直线距离）以内不算移动（{@link #movedDuringSurgery}）：十六分之一格。
     */
    public static final double SURGERY_STILL_DISTANCE = 0.0625;
    /**
     * Vanilla's factor on the movement input of a player using an item ({@code ClientPlayerEntity.tickMovement},
     * 1.21.1: {@code 0.2F}). / 原版对正在使用物品的玩家移动输入所乘的系数（{@code ClientPlayerEntity.tickMovement}，
     * 1.21.1：{@code 0.2F}）。
     */
    public static final float USE_MOVEMENT_FACTOR = 0.2F;

    /**
     * Vigor, per level (amplifier + 1): max stamina +0.5 (ADD_MULTIPLIED_TOTAL) and stamina regeneration +0.5 of the
     * base rate. / 活力每级（等级 + 1）：体力上限 +0.5（ADD_MULTIPLIED_TOTAL），体力恢复速度增加基础速度的 0.5。
     */
    public static final double VIGOR_PER_LEVEL = 0.5;
    /** Regeneration fatigue: max stamina −0.5 (summed with vigor). / 再生疲劳：体力上限 −0.5（与活力相加）。 */
    public static final double REGEN_FATIGUE_MAX_STAMINA = -0.5;
    /** Regeneration fatigue: stamina regeneration ×0.5 (multiplied with vigor). / 再生疲劳：体力恢复 ×0.5（与活力相乘）。 */
    public static final double REGEN_FATIGUE_STAMINA_REGEN = 0.5;

    private MedicalRules() {
    }

    // ---- target choice / 目标选择 ----

    /**
     * The part a right-click in hand treats ({@link MedicalRules class comment}); null for whole-body kinds, medkits
     * and when nothing can be treated. / 手持右键治疗的部位（见类注释）；作用于全身的种类、急救包以及无可治疗时为 null。
     */
    public static @Nullable BodyPart pickTarget(MedicalKind kind, MedicalBodyState state) {
        return pickTarget(kind, state, Integer.MAX_VALUE);
    }

    /**
     * {@link #pickTarget(MedicalKind, MedicalBodyState)} that also skips a bleeding the bandage cannot pay for with
     * {@code usesLeft}. / 与 {@link #pickTarget(MedicalKind, MedicalBodyState)} 相同，但跳过绷带剩余 {@code usesLeft} 次付不起的出血。
     */
    public static @Nullable BodyPart pickTarget(MedicalKind kind, MedicalBodyState state, int usesLeft) {
        return switch (kind) {
            case BAND_AID, BANDAGE, HEMOSTATIC, TOURNIQUET -> worstBleeding(kind, state, usesLeft);
            // A working limb first, so a right-click helps where it counts; then a destroyed one (owner 2026-12-05).
            // 先选未损毁的肢体，使右键用在最有用处；其次才是损毁的肢体（所有者 2026-12-05）。
            case SPLINT -> {
                BodyPart working = first(FRACTURE_ORDER, part -> state.fractured(part) && !state.destroyed(part));
                yield working != null ? working : first(FRACTURE_ORDER, state::fractured);
            }
            case FIELD_SURGERY_KIT, PRO_SURGERY_KIT -> first(SURGERY_ORDER, state::destroyed);
            default -> null;
        };
    }

    /** Whether {@code kind} works on one part (and so needs or picks one). / 该种类是否作用于单个部位（因而需要或会挑选部位）。 */
    public static boolean treatsOnePart(MedicalKind kind) {
        return switch (kind) {
            case BAND_AID, BANDAGE, TOURNIQUET, HEMOSTATIC, SPLINT, FIELD_SURGERY_KIT, PRO_SURGERY_KIT -> true;
            default -> false;
        };
    }

    /**
     * Whether applying {@code kind} is interrupted the moment its user moves (owner 2026-12-02: "手术应该是一动就打断"):
     * the two surgery kits. Every other kind may be applied while walking, slowed like any item use
     * ({@link #useMovementFactor}).
     * 使用 {@code kind} 期间使用者一动是否就打断（所有者 2026-12-02：“手术应该是一动就打断”）：两种手术包。其他种类都可以边走边用，
     * 只是像任何物品使用一样被减速（{@link #useMovementFactor}）。
     */
    public static boolean interruptedByMoving(MedicalKind kind) {
        return kind == MedicalKind.FIELD_SURGERY_KIT || kind == MedicalKind.PRO_SURGERY_KIT;
    }

    /**
     * Whether the user of a surgery kit who is now {@code squaredDistance} (blocks squared, all three axes) from where
     * the surgery started has moved: farther than {@link #SURGERY_STILL_DISTANCE}. A player standing still does not
     * change position at all, so the distance only has to forgive the last of a slide to a halt; under the use
     * slowdown a walk at Wathe's round speed crosses it on its fourth tick.
     * 手术包的使用者现在距手术开始处 {@code squaredDistance}（格的平方，三个轴都算）时是否算作移动：超过
     * {@link #SURGERY_STILL_DISTANCE}。站着不动的玩家位置完全不变，因此这段距离只需容忍停步时最后一点滑行；在使用减速下，以 Wathe
     * 对局中的步速行走，第四刻就会越过它。
     */
    public static boolean movedDuringSurgery(double squaredDistance) {
        return squaredDistance > SURGERY_STILL_DISTANCE * SURGERY_STILL_DISTANCE;
    }

    /**
     * The factor on the movement input of a player who holds a medical item in use ({@code held}) or runs one from
     * the inventory ({@code session}); either may be null. Every use that takes time slows like eating or drawing a
     * bow in vanilla (owner 2026-12-02), by vanilla's own factor {@link #USE_MOVEMENT_FACTOR}; with no such use the
     * factor is 1. An instant kind never is in use.
     * 手中正在使用医疗物品（{@code held}）或在背包中进行医疗使用（{@code session}）的玩家的移动输入系数；两者都可为 null。凡是需要
     * 时间的使用都像原版进食或拉弓一样减速（所有者 2026-12-02），系数取原版自己的 {@link #USE_MOVEMENT_FACTOR}；没有这样的使用时
     * 系数为 1。即时种类不会处于使用中。
     */
    public static float useMovementFactor(@Nullable MedicalKind held, @Nullable MedicalKind session) {
        return slowsItsUser(held) || slowsItsUser(session) ? USE_MOVEMENT_FACTOR : 1.0F;
    }

    private static boolean slowsItsUser(@Nullable MedicalKind kind) {
        return kind != null && !kind.instant();
    }

    // ---- checks / 判定 ----

    /**
     * Whether a use of {@code kind} with {@code usesLeft} would do something on {@code part} (null: the right-click
     * target, or the whole body; a whole-body kind ignores the part; a medkit takes it as its focus).
     * 剩余 {@code usesLeft} 次的 {@code kind} 用在 {@code part} 上是否会起作用（null：手持右键的目标，或全身；作用于全身的种类
     * 忽略部位；急救包把它当作优先部位）。
     */
    public static MedicalCheck check(MedicalKind kind, MedicalBodyState state, @Nullable BodyPart part, int usesLeft) {
        if (!state.healthMode()) {
            return MedicalCheck.HEALTH_MODE_OFF;
        }
        if (!state.eligible()) {
            return MedicalCheck.NOT_ELIGIBLE;
        }
        if (usesLeft <= 0) {
            return MedicalCheck.NOT_ENOUGH_USES;
        }
        if (kind.continuous()) {
            MedicalStep step = medkitStep(kind, state, part, null, usesLeft);
            return step.type() == MedicalStep.Type.DONE ? MedicalCheck.NOTHING_TO_TREAT
                    : step.type() == MedicalStep.Type.OUT_OF_USES ? MedicalCheck.NOT_ENOUGH_USES : MedicalCheck.OK;
        }
        if (!treatsOnePart(kind)) {
            return switch (kind) {
                case CONCENTRATED_SEDATIVE -> state.sedationTicks() >= CONCENTRATED_SEDATION_TICKS
                        ? MedicalCheck.NOTHING_TO_TREAT : MedicalCheck.OK;
                case EXPERIMENTAL_HEMOSTATIC -> state.anyBleeding() ? MedicalCheck.OK : MedicalCheck.NOTHING_TO_TREAT;
                default -> MedicalCheck.OK;
            };
        }
        BodyPart target = part != null ? part : pickTarget(kind, state, usesLeft);
        if (target == null) {
            // Nothing to pick: say "not enough uses" when only the cost is in the way.
            // 无可挑选：只差次数时说“次数不足”。
            return pickTarget(kind, state) != null ? MedicalCheck.NOT_ENOUGH_USES : MedicalCheck.NOTHING_TO_TREAT;
        }
        int tier = state.bleeding(target);
        MedicalCheck answer = switch (kind) {
            case BAND_AID -> tier == 0 ? MedicalCheck.NOTHING_TO_TREAT
                    : tier > 1 ? MedicalCheck.BLEEDING_TOO_HEAVY : MedicalCheck.OK;
            case BANDAGE -> tier == 0 ? MedicalCheck.NOTHING_TO_TREAT
                    : tier > 3 ? MedicalCheck.BLEEDING_TOO_HEAVY : MedicalCheck.OK;
            case HEMOSTATIC -> tier == 0 ? MedicalCheck.NOTHING_TO_TREAT
                    : tier < 3 ? MedicalCheck.BLEEDING_TOO_LIGHT : MedicalCheck.OK;
            case TOURNIQUET -> !BodyConditionRules.isLimb(target) ? MedicalCheck.LIMB_ONLY
                    : tier == 0 ? MedicalCheck.NOTHING_TO_TREAT
                    : tier < 3 ? MedicalCheck.BLEEDING_TOO_LIGHT : MedicalCheck.OK;
            case SPLINT -> !BodyConditionRules.isLimb(target) ? MedicalCheck.LIMB_ONLY
                    : !state.fractured(target) ? MedicalCheck.NOTHING_TO_TREAT : MedicalCheck.OK;
            case FIELD_SURGERY_KIT, PRO_SURGERY_KIT -> target.vital() ? MedicalCheck.ABDOMEN_OR_LIMB_ONLY
                    : !state.destroyed(target) ? MedicalCheck.NOT_DESTROYED : MedicalCheck.OK;
            default -> throw new IllegalStateException("not a one-part kind: " + kind);
        };
        if (answer.ok() && instantCost(kind, state, target) > usesLeft) {
            return MedicalCheck.NOT_ENOUGH_USES;
        }
        return answer;
    }

    /**
     * The uses one (instant or timed) use of {@code kind} on {@code part} costs: the bleeding tier for the bandage, 1
     * for every other kind. Medkits pay per step ({@link #medkitStep}).
     * {@code kind} 用在 {@code part} 上的一次（即时或计时）使用消耗的次数：绷带为出血等级，其他种类为 1。急救包按步骤付费
     * （{@link #medkitStep}）。
     */
    public static int instantCost(MedicalKind kind, MedicalBodyState state, @Nullable BodyPart part) {
        if (kind == MedicalKind.BANDAGE && part != null) {
            return Math.max(1, state.bleeding(part));
        }
        return 1;
    }

    /**
     * The field surgery kit's new maximum: 0.8 of {@code currentMax}, rounded half up, at least 1.
     * 临时手术包之后的新上限：{@code currentMax} 的 0.8 倍，四舍五入，至少为 1。
     */
    public static int fieldSurgeryMax(int currentMax) {
        // currentMax * 0.8 in integers, half up: (8x + 5) / 10. / 以整数计算 currentMax * 0.8 并四舍五入。
        return Math.max(1, (currentMax * 8 + 5) / 10);
    }

    // ---- medkits / 急救包 ----

    /** A medkit's bleeding step cost for {@code tier} (1..4). / 急救包对 {@code tier}（1..4）级出血一步的消耗。 */
    public static int medkitBleedCost(MedicalKind kind, int tier) {
        int clamped = BodyConditionRules.clampTier(tier);
        return switch (kind) {
            case AFAK -> AFAK_BLEED_COSTS[clamped];
            case PRO_MEDKIT -> PRO_MEDKIT_BLEED_COSTS[clamped];
            default -> throw new IllegalArgumentException("not a medkit: " + kind);
        };
    }

    /** HP a medkit heals per step (one use per HP). / 急救包每步恢复的血量（每点血量一次）。 */
    public static int medkitHealPerStep(MedicalKind kind) {
        return switch (kind) {
            case AFAK -> AFAK_HEAL_PER_STEP;
            case PRO_MEDKIT -> PRO_MEDKIT_HEAL_PER_STEP;
            default -> throw new IllegalArgumentException("not a medkit: " + kind);
        };
    }

    /** {@link #medkitStep(MedicalKind, MedicalBodyState, BodyPart, BodyPart, int)} with no part in progress. */
    public static MedicalStep medkitStep(MedicalKind kind, MedicalBodyState state, @Nullable BodyPart focus,
                                         int usesLeft) {
        return medkitStep(kind, state, focus, null, usesLeft);
    }

    /**
     * The one step a medkit makes this second (owner 2026-12-01). While a treatable debuff that the kit can pay for
     * exists, one debuff step: on {@code focus} (the clicked part) if it has one, else on {@code current} (the part
     * the treatment was working on, so a part's debuffs are finished before the next part's), else on the part with
     * the worst one (bleeding by tier above any fracture, ties in {@link BodyPart} order). A part's bleeding comes
     * before its fracture; a bleeding step lowers the tier by one for {@link #medkitBleedCost}; only the professional
     * medkit heals a fracture ({@link #PRO_MEDKIT_FRACTURE_COST}). A step the kit cannot pay for is skipped. With no
     * debuff step left, HP: up to {@link #medkitHealPerStep} (and no more than {@code usesLeft}), one use per point,
     * to {@code focus} first, then head and chest (lower health fraction first), then abdomen and limbs, feet included
     * (lower fraction first, ties in {@link BodyPart} order), each to its current maximum, the rest flowing on; a destroyed part is not
     * healed. Nothing left: {@link MedicalStep#DONE}, or {@link MedicalStep#OUT_OF_USES} when a debuff or missing HP
     * remains that the kit cannot pay for.
     * 急救包这一秒所做的一步（所有者 2026-12-01）。只要还有急救包付得起的可治疗减益，就做一步减益治疗：若 {@code focus}（被点击
     * 的部位）有，则在它身上；否则在 {@code current}（治疗正在处理的部位，使一个部位的减益处理完才轮到下一个部位）身上；否则在
     * 减益最严重的部位身上（出血按等级排在任何骨折之前，同级按 {@link BodyPart} 顺序）。一个部位先治出血再治骨折；出血一步把等级
     * 降一级，消耗 {@link #medkitBleedCost}；只有专业急救包治疗骨折（{@link #PRO_MEDKIT_FRACTURE_COST}）。付不起的步骤被跳过。没有
     * 减益步骤时治疗血量：至多 {@link #medkitHealPerStep}（且不超过 {@code usesLeft}），每点一次，先给 {@code focus}，再给头部与
     * 胸部（血量比例低者优先），再给腹部与肢体，包括脚（比例低者优先，同比例按 {@link BodyPart} 顺序），各自至当前上限，余量顺延；损毁的
     * 部位不治疗。无事可做：{@link MedicalStep#DONE}；若仍有付不起的减益或缺失血量，则为 {@link MedicalStep#OUT_OF_USES}。
     */
    public static MedicalStep medkitStep(MedicalKind kind, MedicalBodyState state, @Nullable BodyPart focus,
                                         @Nullable BodyPart current, int usesLeft) {
        if (!kind.continuous()) {
            throw new IllegalArgumentException("not a medkit: " + kind);
        }
        boolean starved = false;
        MedicalStep debuff = null;
        if (focus != null) {
            debuff = debuffStep(kind, state, focus, usesLeft);
        }
        if (debuff == null && current != null) {
            debuff = debuffStep(kind, state, current, usesLeft);
        }
        if (debuff == null) {
            int worst = 0;
            for (BodyPart part : PARTS) {
                MedicalStep step = debuffStep(kind, state, part, usesLeft);
                int severity = severity(step);
                if (severity > worst) {
                    worst = severity;
                    debuff = step;
                }
            }
        }
        if (debuff != null) {
            return debuff;
        }
        for (BodyPart part : PARTS) {
            if (hasDebuff(kind, state, part)) {
                // Every debuff left is one the kit cannot pay for. / 剩下的减益都付不起。
                starved = true;
            }
        }
        int budget = Math.min(medkitHealPerStep(kind), usesLeft);
        int[] heal = new int[PARTS.length];
        int healed = 0;
        boolean missing = false;
        for (BodyPart part : healOrder(state, focus)) {
            if (state.destroyed(part)) {
                continue;
            }
            int lacking = state.max(part) - state.health(part);
            if (lacking <= 0) {
                continue;
            }
            missing = true;
            int give = Math.min(budget, lacking);
            heal[part.ordinal()] = give;
            budget -= give;
            healed += give;
        }
        if (healed > 0) {
            return MedicalStep.heal(heal);
        }
        return starved || missing ? MedicalStep.OUT_OF_USES : MedicalStep.DONE;
    }

    /**
     * The order a medkit's HP goes in: {@code focus} first, then head and chest by lower health fraction, then
     * abdomen and limbs by lower fraction, ties in {@link BodyPart} order. / 急救包血量的分配顺序（见上）。
     */
    public static List<BodyPart> healOrder(MedicalBodyState state, @Nullable BodyPart focus) {
        Comparator<BodyPart> byFraction = (a, b) -> Long.compare(
                (long) state.health(a) * state.max(b), (long) state.health(b) * state.max(a));
        List<BodyPart> vital = new ArrayList<>();
        List<BodyPart> rest = new ArrayList<>();
        for (BodyPart part : PARTS) {
            if (part == focus) {
                continue;
            }
            (part.vital() ? vital : rest).add(part);
        }
        // List.sort is stable, so equal fractions keep the declaration order. / List.sort 稳定，同比例保持声明顺序。
        vital.sort(byFraction);
        rest.sort(byFraction);
        List<BodyPart> order = new ArrayList<>(PARTS.length);
        if (focus != null) {
            order.add(focus);
        }
        order.addAll(vital);
        order.addAll(rest);
        return order;
    }

    /** The next debuff step a kit can pay for on {@code part}, or null. / 急救包在 {@code part} 上付得起的下一步减益治疗，或 null。 */
    private static @Nullable MedicalStep debuffStep(MedicalKind kind, MedicalBodyState state, BodyPart part,
                                                    int usesLeft) {
        if (state.destroyed(part)) {
            return null;
        }
        int tier = state.bleeding(part);
        if (tier > 0) {
            int cost = medkitBleedCost(kind, tier);
            if (cost <= usesLeft) {
                return MedicalStep.stopBleeding(part, tier, cost);
            }
        }
        if (kind == MedicalKind.PRO_MEDKIT && state.fractured(part) && PRO_MEDKIT_FRACTURE_COST <= usesLeft) {
            return MedicalStep.healFracture(part, PRO_MEDKIT_FRACTURE_COST);
        }
        return null;
    }

    /** Whether {@code part} has a debuff the kit treats, paid for or not. / 部位是否有急救包能治的减益（不论付不付得起）。 */
    private static boolean hasDebuff(MedicalKind kind, MedicalBodyState state, BodyPart part) {
        return !state.destroyed(part)
                && (state.bleeding(part) > 0 || kind == MedicalKind.PRO_MEDKIT && state.fractured(part));
    }

    private static int severity(@Nullable MedicalStep step) {
        if (step == null) {
            return 0;
        }
        return step.type() == MedicalStep.Type.STOP_BLEEDING ? 10 + step.tier() : 1;
    }

    // ---- vanilla Resistance on the pool / 原版抗性提升作用于血量池 ----

    /**
     * The factor a body hit is scaled by on every part under vanilla Resistance of {@code amplifier}: vanilla's own
     * formula, {@code max(0, 1 − 0.2 × (amplifier + 1))} (I ×0.8, II ×0.6, V and above ×0, a hit wholly prevented),
     * reckoned as vanilla does in fifths so the levels are exact. A negative amplifier counts as none (×1).
     * 在等级为 {@code amplifier} 的原版抗性提升下，一次部位受击在每个部位上的缩放系数：原版自己的公式
     * {@code max(0, 1 − 0.2 × (amplifier + 1))}（I ×0.8、II ×0.6、V 及以上 ×0，即整击无效），与原版一样按五分之几计算，使各级精确。
     * 负的等级视为没有（×1）。
     */
    public static float resistanceFactor(int amplifier) {
        if (amplifier < 0) {
            return 1.0F;
        }
        long fifthsLeft = 5L - ((long) amplifier + 1L);
        return fifthsLeft <= 0L ? 0.0F : fifthsLeft / 5.0F;
    }

    // ---- stamina / 体力 ----

    /**
     * The summed {@code ADD_MULTIPLIED_TOTAL} value on Wathe's max stamina (0: none): vigor's
     * {@code +0.5 × vigorLevel} plus regeneration fatigue's −0.5. {@code vigorLevel} is the vigor amplifier + 1, 0
     * without vigor.
     * 对 Wathe 体力上限的 {@code ADD_MULTIPLIED_TOTAL} 合计值（0：无）：活力的 {@code +0.5 × vigorLevel} 加上再生疲劳的 −0.5。
     * {@code vigorLevel} 为活力等级 + 1，没有活力时为 0。
     */
    public static double maxStaminaModifier(int vigorLevel, boolean regenFatigue) {
        return Math.max(0, vigorLevel) * VIGOR_PER_LEVEL + (regenFatigue ? REGEN_FATIGUE_MAX_STAMINA : 0.0);
    }

    /**
     * The stamina regeneration factor (1: none): vigor's {@code 1 + 0.5 × vigorLevel}, times 0.5 with regeneration
     * fatigue. / 体力恢复倍率（1：无）：活力的 {@code 1 + 0.5 × vigorLevel}，有再生疲劳时再乘以 0.5。
     */
    public static double staminaRegenMultiplier(int vigorLevel, boolean regenFatigue) {
        return (1.0 + Math.max(0, vigorLevel) * VIGOR_PER_LEVEL) * (regenFatigue ? REGEN_FATIGUE_STAMINA_REGEN : 1.0);
    }

    /**
     * The stamina after this tick's gain {@code previous -> current} is scaled by {@code multiplier}, never above
     * {@code max}; a tick that gained nothing is left alone.
     * 本刻的增量 {@code previous -> current} 按 {@code multiplier} 缩放后的体力，不超过 {@code max}；没有增加的刻保持原样。
     */
    public static float scaledStamina(float previous, float current, int max, double multiplier) {
        if (!Float.isFinite(previous) || current <= previous || multiplier == 1.0) {
            return current;
        }
        float scaled = previous + (float) ((current - previous) * multiplier);
        return Math.min(scaled, Math.max(current, (float) max));
    }

    // ---- helpers / 辅助 ----

    private static @Nullable BodyPart worstBleeding(MedicalKind kind, MedicalBodyState state, int usesLeft) {
        BodyPart best = null;
        int bestTier = 0;
        for (BodyPart part : PARTS) {
            int tier = state.bleeding(part);
            if (tier <= bestTier || !treatsTier(kind, tier) || kind == MedicalKind.TOURNIQUET
                    && !BodyConditionRules.isLimb(part)
                    || kind == MedicalKind.BANDAGE && tier > usesLeft) {
                continue;
            }
            best = part;
            bestTier = tier;
        }
        return best;
    }

    private static boolean treatsTier(MedicalKind kind, int tier) {
        return switch (kind) {
            case BAND_AID -> tier == 1;
            case BANDAGE -> tier >= 1 && tier <= 3;
            case HEMOSTATIC, TOURNIQUET -> tier >= 3;
            default -> false;
        };
    }

    private static @Nullable BodyPart first(BodyPart[] order, java.util.function.Predicate<BodyPart> test) {
        for (BodyPart part : order) {
            if (test.test(part)) {
                return part;
            }
        }
        return null;
    }
}
