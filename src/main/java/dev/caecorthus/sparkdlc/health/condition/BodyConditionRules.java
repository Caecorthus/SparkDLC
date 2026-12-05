package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.health.BodyPart;

/**
 * The owner's numbers and formulas of the body conditions (owner 2026-12-01), every constant in one place so it can
 * be tuned. Pure: no Minecraft world access, usable from both sides and from plain unit tests. Every random number is
 * passed in as {@code u}, uniform in {@code [0, 1)}.
 *
 * <p>Bleeding is per part (owner 2026-12-01): each part has its own tier, 0 (none) to 4 ({@link #MAX_BLEEDING_TIER}):
 * minor, moderate, heavy, catastrophic. Each bleeding part is a source on its own timer: every
 * {@link #bleedInterval(int)} ticks of its tier, every part that is not destroyed loses {@link #bleedPoints(int)} body
 * points of that tier, so several bleeding parts add up; a part at 0 does not bleed. A wound of {@code d} body points
 * of a kind on a part rolls {@code r = floor(k * d / 35 + u)} clamped to {@code 0..4} ({@link #bleedRoll}): a part
 * that was not bleeding takes the tier {@code r}, a part already bleeding rises by {@code r} ({@link #tierAfter}).
 * Minor and moderate bleeding of a part stop by themselves after {@link #bleedSelfStopTicks(int)} from that part's
 * last bleeding wound or the last lowering of its tier. A limb that is neither fractured nor destroyed fractures with probability
 * {@code 1 - exp(-k * max(0, d - 5) / 30)} ({@link #fractureChance}). A limb is an arm, a leg or a foot
 * ({@link #isLimb}; the feet came 2026-12-01 and fracture, strain, hurt and heal like the other limbs). The leg, foot,
 * arm and stomach numbers at the end are read by the features that apply those penalties.</p>
 *
 * 伤病状态的所有者数值与公式（所有者 2026-12-01），全部常量集中于此以便调整。纯逻辑：不访问 Minecraft 世界，两端与普通单元
 * 测试均可使用。所有随机数都以 {@code u} 传入，在 {@code [0, 1)} 上均匀分布。
 *
 * <p>出血按部位计（所有者 2026-12-01）：每个部位有自己的等级，0（无）到 4（{@link #MAX_BLEEDING_TIER}）：小流血、中等出血、
 * 大出血、灾难性出血。每个出血部位都是一个独立计时的来源：每隔其等级的 {@link #bleedInterval(int)} 刻，每个未损毁的部位失去
 * 该等级的 {@link #bleedPoints(int)} 点部位血量，因此多个出血部位会叠加；为 0 的部位不出血。某类 {@code d} 点部位伤害的伤口在
 * 一个部位上掷出 {@code r = floor(k * d / 35 + u)}，限制在 {@code 0..4}（{@link #bleedRoll}）：原本未出血的部位取等级
 * {@code r}，已在出血的部位则增加 {@code r}（{@link #tierAfter}）。某部位的小流血与中等出血自该部位最近一次出血伤口或最近一次
 * 降级起 {@link #bleedSelfStopTicks(int)} 刻后自行止住。既未骨折也未损毁的四肢以 {@code 1 - exp(-k * max(0, d - 5) / 30)} 的概率
 * 骨折（{@link #fractureChance}）。肢体指手臂、腿或脚（{@link #isLimb}；双脚于 2026-12-01 加入，与其他肢体一样会骨折、劳损、
 * 疼痛与被治疗）。末尾的腿、脚、手臂与胃部数值由施加这些惩罚的功能读取。</p>
 */
public final class BodyConditionRules {
    /** The highest bleeding tier, catastrophic. / 最高出血等级：灾难性出血。 */
    public static final int MAX_BLEEDING_TIER = 4;
    /**
     * Ticks between two bleed ticks of one bleeding part, per tier 1..4 (index 0 unused): 6 s, 5 s, 4 s, 3 s.
     * 一个出血部位两次出血跳伤之间的刻数，按等级 1..4（下标 0 不用）。
     */
    private static final int[] BLEED_INTERVAL_TICKS = {0, 120, 100, 80, 60};
    /** Body points each non-destroyed part loses per bleed tick, per tier 1..4. / 各等级每次出血跳伤每个未损毁部位失去的点数。 */
    private static final int[] BLEED_POINTS = {0, 1, 2, 3, 4};
    /**
     * Ticks after which a bleeding stops by itself, per tier 1..4, 0 for never (owner 2026-12-01: minor stops after
     * 15 s, moderate after 60 s; heavy and catastrophic do not stop). Counted from the last wound that bled
     * ({@link BodyConditionComponent}'s bleed age of that part); per part.
     * 出血自行止住所需的刻数，按等级 1..4，0 表示不会止住（所有者 2026-12-01：小流血 15 秒后止住，中等出血 60 秒后止住；大出血
     * 与灾难性出血不会止住）。从该部位最近一次造成出血的伤口算起（{@link BodyConditionComponent} 中该部位的出血时长）；按部位计。
     */
    private static final int[] BLEED_SELF_STOP_TICKS = {0, 300, 1200, 0, 0};

    /**
     * The body points of a wound that make one bleeding tier on average (owner 2026-12-01: 35, was 15).
     * 平均造成一级出血的伤口部位伤害点数（所有者 2026-12-01：35，原为 15）。
     */
    public static final double BLEED_POINTS_PER_TIER = 35.0;
    public static final double BLEED_K_SHARP = 1.0;
    public static final double BLEED_K_BALLISTIC = 1.0;
    public static final double BLEED_K_BLAST = 0.8;
    public static final double BLEED_K_BLUNT = 0.0;
    public static final double BLEED_K_FALL = 0.0;
    public static final double BLEED_K_OTHER = 0.0;

    /** Body points of a wound that never fracture. / 绝不会造成骨折的伤口部位伤害点数。 */
    public static final int FRACTURE_THRESHOLD_POINTS = 5;
    /** Scale of the fracture curve in body points. / 骨折曲线的部位伤害点数尺度。 */
    public static final double FRACTURE_SCALE_POINTS = 30.0;
    public static final double FRACTURE_K_FALL = 1.5;
    public static final double FRACTURE_K_BLUNT = 1.2;
    public static final double FRACTURE_K_BLAST = 1.0;
    public static final double FRACTURE_K_BALLISTIC = 0.6;
    public static final double FRACTURE_K_SHARP = 0.3;
    public static final double FRACTURE_K_OTHER = 0.5;

    /** Ticks of continuous pain that bring Tremor (10 s). / 持续疼痛多少刻后带来战栗（10 秒）。 */
    public static final int PAIN_TICKS_FOR_TREMOR = 200;

    // ---- For the features that apply the penalties (not applied here) / 供施加惩罚的功能使用（此处不施加） ----

    /**
     * Speed multiplier with one impaired leg (no sprint, no jump either); it multiplies with the foot multiplier.
     * 一条腿受损时的速度倍率（同时不能疾跑、不能跳跃）；与脚的倍率相乘。
     */
    public static final double ONE_LEG_SPEED_MULTIPLIER = 0.4;
    /** Speed multiplier with two impaired legs. / 两条腿受损时的速度倍率。 */
    public static final double TWO_LEGS_SPEED_MULTIPLIER = 0.15;
    /** While sedated, sprinting deals this many body points to each fractured leg ... / 镇静时疾跑对每条骨折的腿造成的点数…… */
    public static final int SEDATED_SPRINT_LEG_STRAIN_POINTS = 2;
    /** ... every this many ticks (3 s). / ……每隔这么多刻（3 秒）。 */
    public static final int SEDATED_SPRINT_LEG_STRAIN_INTERVAL_TICKS = 60;
    /**
     * Speed multiplier with one impaired foot (owner 2026-12-01; no sprint, no jump either), multiplied with the leg
     * multiplier: one leg and one foot are 0.4 × 0.6.
     * 一只脚受损时的速度倍率（所有者 2026-12-01；同时不能疾跑、不能跳跃），与腿的倍率相乘：一条腿加一只脚为 0.4 × 0.6。
     */
    public static final double ONE_FOOT_SPEED_MULTIPLIER = 0.6;
    /** Speed multiplier with two impaired feet. / 两只脚受损时的速度倍率。 */
    public static final double TWO_FEET_SPEED_MULTIPLIER = 0.4;
    /** While sedated, sprinting deals this many body points to each fractured foot ... / 镇静时疾跑对每只骨折的脚造成的点数…… */
    public static final int SEDATED_SPRINT_FOOT_STRAIN_POINTS = 1;
    /** ... every this many ticks (3 s), counted on its own. / ……每隔这么多刻（3 秒），单独计数。 */
    public static final int SEDATED_SPRINT_FOOT_STRAIN_INTERVAL_TICKS = 60;
    /**
     * While sedated (the only state in which a broken leg or foot can jump), each jump deals this many body points to
     * each fractured leg and each fractured foot (owner 2026-12-01), contained.
     * 镇静时（骨折的腿或脚只有此时能跳），每次跳跃对每条骨折的腿与每只骨折的脚造成这么多点部位伤害（所有者 2026-12-01），受限写入。
     */
    public static final int SEDATED_JUMP_STRAIN_POINTS = 3;
    /** Chance that a hand action strains the arm, with one impaired arm. / 一条手臂受损时，手部动作造成劳损的概率。 */
    public static final double ONE_ARM_STRAIN_CHANCE = 0.4;
    /** Body points of that strain on the fractured arm. / 该劳损对骨折手臂造成的点数。 */
    public static final int ONE_ARM_STRAIN_POINTS = 3;
    /** Chance with two impaired arms. / 两条手臂受损时的概率。 */
    public static final double TWO_ARMS_STRAIN_CHANCE = 0.8;
    /** Body points with two impaired arms. / 两条手臂受损时的点数。 */
    public static final int TWO_ARMS_STRAIN_POINTS = 6;
    /** Max stamina multiplier with a destroyed stomach (-40 %), ignored while sedated. / 胃部损毁时的最大体力倍率（-40%），镇静时忽略。 */
    public static final double DESTROYED_STOMACH_MAX_STAMINA_MULTIPLIER = 0.6;
    /** Stamina regeneration multiplier with a destroyed stomach (-40 %), ignored while sedated. / 胃部损毁时的体力恢复倍率。 */
    public static final double DESTROYED_STOMACH_STAMINA_REGEN_MULTIPLIER = 0.6;

    private BodyConditionRules() {
    }

    /**
     * Whether {@code part} is a limb: an arm, a leg or a foot. Everything a limb has, a foot has too (fracture rolls,
     * fracture, strain, pain, the splint, the tourniquet); what only arms or only legs have asks {@link #isArm} or
     * {@link #isLeg}. / {@code part} 是否为肢体：手臂、腿或脚。肢体有的，脚也都有（骨折骰、骨折、劳损、疼痛、夹板、止血带）；
     * 只属于手臂或只属于腿的规则询问 {@link #isArm} 或 {@link #isLeg}。
     */
    public static boolean isLimb(BodyPart part) {
        return isArm(part) || isLeg(part) || isFoot(part);
    }

    public static boolean isArm(BodyPart part) {
        return part == BodyPart.LEFT_ARM || part == BodyPart.RIGHT_ARM;
    }

    public static boolean isLeg(BodyPart part) {
        return part == BodyPart.LEFT_LEG || part == BodyPart.RIGHT_LEG;
    }

    public static boolean isFoot(BodyPart part) {
        return part == BodyPart.LEFT_FOOT || part == BodyPart.RIGHT_FOOT;
    }

    /** {@code tier} limited to {@code 0..4}. / 把 {@code tier} 限制在 {@code 0..4}。 */
    public static int clampTier(int tier) {
        return Math.clamp(tier, 0, MAX_BLEEDING_TIER);
    }

    /** Ticks between two bleed ticks at {@code tier} (1..4); 0 for no bleeding. / {@code tier} 下两次出血跳伤之间的刻数；无出血为 0。 */
    public static int bleedInterval(int tier) {
        return BLEED_INTERVAL_TICKS[clampTier(tier)];
    }

    /** Ticks after which a bleeding of {@code tier} stops by itself; 0 for never. / {@code tier} 的出血自行止住所需刻数；0 表示不会止住。 */
    public static int bleedSelfStopTicks(int tier) {
        return BLEED_SELF_STOP_TICKS[clampTier(tier)];
    }

    /**
     * Whether a bleeding of {@code tier} that has run {@code bleedAge} ticks since its last bleeding wound stops now.
     * 自最近一次出血伤口起已持续 {@code bleedAge} 刻、等级为 {@code tier} 的出血此刻是否止住。
     */
    public static boolean stopsBleeding(int tier, int bleedAge) {
        int stop = bleedSelfStopTicks(tier);
        return stop > 0 && bleedAge >= stop;
    }

    /** Body points each non-destroyed part loses per bleed tick at {@code tier}. / {@code tier} 下每次出血跳伤每个未损毁部位失去的点数。 */
    public static int bleedPoints(int tier) {
        return BLEED_POINTS[clampTier(tier)];
    }

    public static double bleedFactor(BodyWoundKind kind) {
        return switch (kind) {
            case SHARP -> BLEED_K_SHARP;
            case BALLISTIC -> BLEED_K_BALLISTIC;
            case BLAST -> BLEED_K_BLAST;
            case BLUNT -> BLEED_K_BLUNT;
            case FALL -> BLEED_K_FALL;
            case OTHER -> BLEED_K_OTHER;
        };
    }

    public static double fractureFactor(BodyWoundKind kind) {
        return switch (kind) {
            case FALL -> FRACTURE_K_FALL;
            case BLUNT -> FRACTURE_K_BLUNT;
            case BLAST -> FRACTURE_K_BLAST;
            case BALLISTIC -> FRACTURE_K_BALLISTIC;
            case SHARP -> FRACTURE_K_SHARP;
            case OTHER -> FRACTURE_K_OTHER;
        };
    }

    /** Whether a wound of this kind can bleed at all, i.e. needs a bleed roll. / 这类伤口是否可能出血，即是否需要掷出血骰。 */
    public static boolean canBleed(BodyWoundKind kind) {
        return bleedFactor(kind) > 0.0;
    }

    /**
     * The bleed roll {@code r = floor(k * lost / 35 + u)}, clamped to {@code 0..4}, of a wound of {@code lost} body
     * points of {@code kind}; {@code u} uniform in {@code [0, 1)}. The expected value of an unclamped roll is
     * {@code k * lost / 35}.
     * {@code kind} 类、{@code lost} 点部位伤害的伤口的出血骰 {@code r = floor(k * lost / 35 + u)}，限制在 {@code 0..4}；
     * {@code u} 在 {@code [0, 1)} 上均匀分布。未限幅时的期望值为 {@code k * lost / 35}。
     */
    public static int bleedRoll(BodyWoundKind kind, int lost, double u) {
        if (lost <= 0) {
            return 0;
        }
        double value = bleedFactor(kind) * lost / BLEED_POINTS_PER_TIER + u;
        return clampTier((int) Math.floor(value));
    }

    /**
     * A part's tier after a roll of {@code roll} on it: a part that was not bleeding ({@code partTier} 0) takes the
     * roll, a part already bleeding adds it; at most 4. A roll of 0 changes nothing.
     * 部位掷出 {@code roll} 之后的等级：原本未出血的部位（{@code partTier} 为 0）取骰值，已在出血的部位加上骰值；最多为 4。
     * 骰值为 0 时不变。
     */
    public static int tierAfter(int partTier, int roll) {
        if (roll <= 0) {
            return clampTier(partTier);
        }
        return partTier > 0 ? clampTier(partTier + roll) : clampTier(roll);
    }

    /**
     * The chance {@code 1 - exp(-k * max(0, lost - 5) / 30)} that a wound of {@code lost} body points of
     * {@code kind} fractures the limb it struck.
     * {@code kind} 类、{@code lost} 点部位伤害的伤口令所击中的肢体骨折的概率 {@code 1 - exp(-k * max(0, lost - 5) / 30)}。
     */
    public static double fractureChance(BodyWoundKind kind, int lost) {
        int over = Math.max(0, lost - FRACTURE_THRESHOLD_POINTS);
        if (over == 0) {
            return 0.0;
        }
        return 1.0 - Math.exp(-fractureFactor(kind) * over / FRACTURE_SCALE_POINTS);
    }

    /** Whether a wound fractures, for {@code u} uniform in {@code [0, 1)}. / 伤口是否造成骨折，{@code u} 在 {@code [0, 1)} 上均匀分布。 */
    public static boolean fractures(BodyWoundKind kind, int lost, double u) {
        return u < fractureChance(kind, lost);
    }

    /**
     * Pain: an impaired limb (an arm, a leg or a foot, fractured or destroyed) or a destroyed stomach, and not sedated.
     * 疼痛：有受损的肢体（手臂、腿或脚，骨折或损毁）或胃部损毁，且未处于镇静。
     */
    public static boolean inPain(int impairedLimbs, boolean stomachDestroyed, boolean sedated) {
        return !sedated && (impairedLimbs > 0 || stomachDestroyed);
    }

    /**
     * Pain with a timed source as well: {@link #inPain(int, boolean, boolean)}, or a timed pain still owed
     * ({@code BodyConditions.causePain}, 2026-12-04); never while sedated.
     * 同时计入定时来源的疼痛：{@link #inPain(int, boolean, boolean)}，或尚欠的定时疼痛（{@code BodyConditions.causePain}，
     * 2026-12-04）；镇静时绝不出现。
     */
    public static boolean inPain(int impairedLimbs, boolean stomachDestroyed, boolean timedPain, boolean sedated) {
        return !sedated && (impairedLimbs > 0 || stomachDestroyed || timedPain);
    }

    /** The continuous pain counter after one more tick. / 再过一刻之后的持续疼痛计数。 */
    public static int painTicksAfter(int painTicks, boolean inPain) {
        return inPain ? Math.min(painTicks + 1, PAIN_TICKS_FOR_TREMOR) : 0;
    }

    /**
     * Tremor: {@link #PAIN_TICKS_FOR_TREMOR} ticks of continuous pain, or Fear; never while sedated.
     * 战栗：持续疼痛 {@link #PAIN_TICKS_FOR_TREMOR} 刻，或处于恐惧；镇静时绝不出现。
     */
    public static boolean trembles(int painTicks, boolean afraid, boolean sedated) {
        return !sedated && (painTicks >= PAIN_TICKS_FOR_TREMOR || afraid);
    }

    /** Speed multiplier for {@code impairedLegs} legs (1 for none). / {@code impairedLegs} 条腿受损时的速度倍率（无则为 1）。 */
    public static double legSpeedMultiplier(int impairedLegs) {
        return impairedLegs <= 0 ? 1.0 : impairedLegs == 1 ? ONE_LEG_SPEED_MULTIPLIER : TWO_LEGS_SPEED_MULTIPLIER;
    }

    /** Speed multiplier for {@code impairedFeet} feet (1 for none). / {@code impairedFeet} 只脚受损时的速度倍率（无则为 1）。 */
    public static double footSpeedMultiplier(int impairedFeet) {
        return impairedFeet <= 0 ? 1.0 : impairedFeet == 1 ? ONE_FOOT_SPEED_MULTIPLIER : TWO_FEET_SPEED_MULTIPLIER;
    }

    /**
     * The whole speed multiplier of impaired legs and feet: the two multiply (two legs and two feet: 0.15 × 0.4).
     * 腿与脚受损时的总速度倍率：两者相乘（两条腿加两只脚：0.15 × 0.4）。
     */
    public static double speedMultiplier(int impairedLegs, int impairedFeet) {
        return legSpeedMultiplier(impairedLegs) * footSpeedMultiplier(impairedFeet);
    }

    /**
     * Whether impaired legs or feet keep a player from sprinting and jumping: any of them, unless sedated.
     * 受损的腿或脚是否让玩家不能疾跑与跳跃：只要有一处受损即是，镇静时除外。
     */
    public static boolean grounded(int impairedLegs, int impairedFeet, boolean sedated) {
        return !sedated && (impairedLegs > 0 || impairedFeet > 0);
    }

    /** Chance that a hand action strains an arm, for {@code impairedArms} arms. / {@code impairedArms} 条手臂受损时手部动作造成劳损的概率。 */
    public static double armStrainChance(int impairedArms) {
        return impairedArms <= 0 ? 0.0 : impairedArms == 1 ? ONE_ARM_STRAIN_CHANCE : TWO_ARMS_STRAIN_CHANCE;
    }

    /**
     * Stamina after a tick that went from {@code previous} to {@code proposed} with a destroyed stomach: a gain is
     * scaled by {@link #DESTROYED_STOMACH_STAMINA_REGEN_MULTIPLIER}, a loss is left as it is.
     * 胃部损毁时，一刻内体力从 {@code previous} 变为 {@code proposed} 之后的体力：增量按
     * {@link #DESTROYED_STOMACH_STAMINA_REGEN_MULTIPLIER} 缩放，减少则保持不变。
     */
    public static float regeneratedStamina(float previous, float proposed) {
        if (proposed <= previous) {
            return proposed;
        }
        return previous + (proposed - previous) * (float) DESTROYED_STOMACH_STAMINA_REGEN_MULTIPLIER;
    }

    /** Body points of an arm strain, for {@code impairedArms} arms. / {@code impairedArms} 条手臂受损时一次劳损的点数。 */
    public static int armStrainPoints(int impairedArms) {
        return impairedArms <= 0 ? 0 : impairedArms == 1 ? ONE_ARM_STRAIN_POINTS : TWO_ARMS_STRAIN_POINTS;
    }
}
