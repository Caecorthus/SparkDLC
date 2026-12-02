package dev.caecorthus.sparkdlc.client.health.condition;

import dev.caecorthus.sparkdlc.health.BodyPart;

/**
 * Pure rules of the blood that drips from bleeding players (owner 2026-12-01, with the Blood - Wathe particle): who
 * drips, how often by bleeding tier, how many drops and where they start. Bleeding is per part, so each bleeding part
 * is its own drip source at that part's tier and position on the body: several bleeding parts drip from several
 * places, each on its own phase. The tier is the one {@code BodyConditions.bleedingTier(player, part)} reads on any
 * client (synced to every client), so everyone sees the same trail.
 * 流血玩家滴落血滴的纯规则（所有者 2026-12-01，使用 Blood - Wathe 的粒子）：谁会滴血、按出血等级多久滴一次、每次几滴以及从哪里
 * 开始。出血按部位计，因此每个出血部位都是一个独立的滴血源，按该部位的等级、从该部位在身体上的位置滴落：多个出血部位从多处
 * 滴血，各有自己的相位。等级取自 {@code BodyConditions.bleedingTier(player, part)} 在任意客户端上读到的值（同步给所有客户端），
 * 因此每个人看到的血迹一致。
 */
public final class BleedingDripRules {
    /** Players farther than this from the camera do not drip. / 距镜头超过此距离的玩家不滴血。 */
    public static final double RANGE_BLOCKS = 32.0;
    /**
     * Ticks between two drips by tier (index = tier 0..4; 0 = no drips): about every 2 s, 1 s, 0.5 s and 0.25 s.
     * Each divides {@link #PHASE_PERIOD_TICKS}, so one phase per player works for every tier.
     * 按等级的两次滴血间隔（下标 = 等级 0..4；0 = 不滴）：约每 2 秒、1 秒、0.5 秒与 0.25 秒。每个值都整除
     * {@link #PHASE_PERIOD_TICKS}，因此每名玩家一个相位即可适用于所有等级。
     */
    static final int[] INTERVAL_TICKS = {0, 40, 20, 10, 5};
    /** The phase of a player is in [0, this). / 玩家的相位取值 [0, 此值)。 */
    public static final int PHASE_PERIOD_TICKS = 40;
    /**
     * Each part's phase is the player's plus this many ticks per {@link BodyPart#ordinal()} (coprime with every
     * interval's period), so the parts of one player drip out of step.
     * 每个部位的相位为玩家相位加上每个 {@link BodyPart#ordinal()} 这么多刻（与各间隔互质），使同一玩家的各部位不同步滴血。
     */
    public static final int PART_PHASE_STEP_TICKS = 13;
    /** Catastrophic bleeding (tier 4) drops one or two per drip, half the time each. / 灾难性出血（等级 4）每次滴一或两滴，各占一半。 */
    public static final int MAX_TIER_EXTRA_DROP_CHANCE_PERCENT = 50;
    /**
     * The local player seen in first person drips only from this tier on, low and away from the view, so no drop
     * starts at the camera and covers the screen; the trail on the floor still shows when they look down.
     * 第一人称下的本地玩家从此等级起才滴血，且位置低、远离视线，因此不会有血滴从镜头处生成而盖住屏幕；低头时仍能看到地上的血迹。
     */
    public static final int FIRST_PERSON_MIN_TIER = 3;

    /**
     * Where a part's drops start, by {@link BodyPart#ordinal()}: lowest and highest fraction of the body height, the
     * sideways distance of the part from the body axis towards the player's left (negative = right), blocks, and the
     * random spread around that point in x and z, blocks. Head: under the chin; chest and abdomen: the upper and lower
     * torso; arms: the forearm at the side; legs: thigh to shin; feet: the ankle, just above the ground, under their
     * leg.
     * 各部位血滴的起点，下标为 {@link BodyPart#ordinal()}：身高比例的下限与上限、该部位相对身体中轴朝玩家左侧的横向距离（负 =
     * 右侧，格），以及该点周围 x 与 z 方向的随机散布（格）。头部：下巴下方；胸部与腹部：上躯干与下躯干；手臂：体侧的前臂；腿：
     * 大腿到小腿；脚：脚踝，紧贴地面，位于其腿的正下方。
     */
    static final double[] MIN_HEIGHT_FRACTION = {0.76, 0.58, 0.42, 0.40, 0.40, 0.12, 0.12, 0.03, 0.03};
    static final double[] MAX_HEIGHT_FRACTION = {0.85, 0.72, 0.56, 0.62, 0.62, 0.32, 0.32, 0.07, 0.07};
    static final double[] LEFTWARD_BLOCKS = {0.0, 0.0, 0.0, 0.35, -0.35, 0.12, -0.12, 0.12, -0.12};
    static final double[] SPREAD_BLOCKS = {0.12, 0.18, 0.18, 0.06, 0.06, 0.06, 0.06, 0.06, 0.06};
    /** First person: drops start at this fraction of the body height (about the knee). / 第一人称：血滴起点位于身高的此比例（约膝盖处）。 */
    public static final double FIRST_PERSON_HEIGHT_FRACTION = 0.30;
    /**
     * First person: horizontal start offset from the body axis before the push out, blocks: up to this far in x and z.
     * 第一人称：推开之前相对身体中轴的水平起点偏移（格）：x 与 z 各不超过此值。
     */
    public static final double FIRST_PERSON_SPREAD = 0.22;
    /** First person: the drop starts at least this far from the body axis, blocks. / 第一人称：血滴起点距身体中轴至少此距离（格）。 */
    public static final double FIRST_PERSON_MIN_OFFSET = 0.30;
    /** Initial downward speed, blocks per tick; the particle's own gravity does the rest. / 初始下落速度（格/tick）；其余由粒子自身重力完成。 */
    public static final double DOWNWARD_SPEED = 0.04;
    /** Initial sideways speed, at most this in x and z, blocks per tick. / 初始横向速度，x 与 z 各不超过此值（格/tick）。 */
    public static final double SIDEWAYS_SPEED = 0.015;

    private BleedingDripRules() {
    }

    /** Ticks between drips at {@code tier}; 0 = none. / 等级 {@code tier} 下的滴血间隔（tick）；0 = 不滴。 */
    public static int intervalTicks(int tier) {
        return tier <= 0 ? 0 : INTERVAL_TICKS[Math.min(tier, INTERVAL_TICKS.length - 1)];
    }

    /**
     * A player's fixed phase from their UUID bits, so players bleeding at the same tier do not drip in step.
     * 由 UUID 位得到的玩家固定相位，使同等级流血的玩家不会同步滴血。
     */
    public static int phase(long uuidMostBits, long uuidLeastBits) {
        long mixed = uuidMostBits * 0x9E3779B97F4A7C15L ^ uuidLeastBits;
        mixed ^= mixed >>> 31;
        return (int) Math.floorMod(mixed, (long) PHASE_PERIOD_TICKS);
    }

    /**
     * The phase of {@code part} of a player whose phase is {@code playerPhase}. / 相位为 {@code playerPhase} 的玩家的
     * {@code part} 的相位。
     */
    public static int partPhase(int playerPhase, BodyPart part) {
        return Math.floorMod(playerPhase + part.ordinal() * PART_PHASE_STEP_TICKS, PHASE_PERIOD_TICKS);
    }

    /** Whether a drip source drips on client tick {@code clock}. / 滴血源是否在客户端 tick {@code clock} 滴血。 */
    public static boolean dueThisTick(int tier, long clock, int phase) {
        int interval = intervalTicks(tier);
        return interval > 0 && Math.floorMod(clock + phase, (long) interval) == 0;
    }

    /**
     * Drops per drip; {@code percentRoll} is uniform in [0, 100). / 每次滴血的血滴数；{@code percentRoll} 在 [0, 100) 均匀分布。
     */
    public static int dropsPerDrip(int tier, int percentRoll) {
        if (tier <= 0) {
            return 0;
        }
        return tier >= 4 && percentRoll < MAX_TIER_EXTRA_DROP_CHANCE_PERCENT ? 2 : 1;
    }

    /**
     * Whether a part at {@code tier} drips at all: on the camera player in first person only from
     * {@link #FIRST_PERSON_MIN_TIER}. / 等级为 {@code tier} 的部位是否滴血：第一人称下的镜头玩家只从
     * {@link #FIRST_PERSON_MIN_TIER} 起滴血。
     */
    public static boolean drips(int tier, boolean firstPersonCamera) {
        return tier > 0 && (!firstPersonCamera || tier >= FIRST_PERSON_MIN_TIER);
    }

    /**
     * The start height above the feet of a drop from {@code part}, for a body of {@code height}; {@code unit} is
     * uniform in [0, 1). The camera player in first person drips from the knee whatever the part.
     * 身高为 {@code height} 时，来自 {@code part} 的血滴起点距脚底的高度；{@code unit} 在 [0, 1) 均匀分布。第一人称下的镜头玩家
     * 无论哪个部位都从膝盖处滴落。
     */
    public static double startHeight(BodyPart part, double height, boolean firstPersonCamera, double unit) {
        if (firstPersonCamera) {
            return height * FIRST_PERSON_HEIGHT_FRACTION;
        }
        int index = part.ordinal();
        double low = MIN_HEIGHT_FRACTION[index];
        return height * (low + (MAX_HEIGHT_FRACTION[index] - low) * unit);
    }

    /**
     * Horizontal start offset {x, z} from the body axis of a drop from {@code part}. Third person: the part's sideways
     * point, turned with the body ({@code bodyYawDegrees}, Minecraft's yaw: 0 faces +z), plus a spread of up to the
     * part's {@link #SPREAD_BLOCKS} in x and z. First person (the camera player): whatever the part, a point within
     * {@link #FIRST_PERSON_SPREAD} pushed out to at least {@link #FIRST_PERSON_MIN_OFFSET}. {@code unitX},
     * {@code unitZ} are uniform in [0, 1).
     * 来自 {@code part} 的血滴相对身体中轴的水平起点偏移 {x, z}。第三人称：该部位的横向位置，随身体朝向旋转
     * （{@code bodyYawDegrees}，Minecraft 的 yaw：0 朝向 +z），再加上 x 与 z 各不超过该部位 {@link #SPREAD_BLOCKS} 的散布。第一人称
     * （镜头玩家）：无论哪个部位，都是 {@link #FIRST_PERSON_SPREAD} 范围内的一点，推到至少 {@link #FIRST_PERSON_MIN_OFFSET}。
     * {@code unitX}、{@code unitZ} 在 [0, 1) 均匀分布。
     */
    public static double[] horizontalOffset(BodyPart part, boolean firstPersonCamera, float bodyYawDegrees,
            double unitX, double unitZ) {
        if (firstPersonCamera) {
            double x = (unitX * 2.0 - 1.0) * FIRST_PERSON_SPREAD;
            double z = (unitZ * 2.0 - 1.0) * FIRST_PERSON_SPREAD;
            double length = Math.sqrt(x * x + z * z);
            if (length < 1.0E-6) {
                return new double[]{FIRST_PERSON_MIN_OFFSET, 0.0};
            }
            if (length < FIRST_PERSON_MIN_OFFSET) {
                double scale = FIRST_PERSON_MIN_OFFSET / length;
                x *= scale;
                z *= scale;
            }
            return new double[]{x, z};
        }
        int index = part.ordinal();
        double spread = SPREAD_BLOCKS[index];
        double leftward = LEFTWARD_BLOCKS[index];
        // Facing (-sin yaw, cos yaw), the player's left is (cos yaw, sin yaw). / 朝向为 (-sin yaw, cos yaw) 时，玩家左侧为 (cos yaw, sin yaw)。
        double yaw = Math.toRadians(bodyYawDegrees);
        double x = Math.cos(yaw) * leftward + (unitX * 2.0 - 1.0) * spread;
        double z = Math.sin(yaw) * leftward + (unitZ * 2.0 - 1.0) * spread;
        return new double[]{x, z};
    }
}
