package dev.caecorthus.sparkdlc.client.health.condition;

/**
 * Pure rules of the blood that drips from bleeding players (owner 2026-12-01, with the Blood - Wathe particle): who
 * drips, how often by bleeding tier, how many drops and where they start. The tier is the one
 * {@code BodyConditions.bleedingTier} reads on any client (synced to every client), so everyone sees the same trail.
 * 流血玩家滴落血滴的纯规则（所有者 2026-12-01，使用 Blood - Wathe 的粒子）：谁会滴血、按出血等级多久滴一次、每次几滴以及从哪里
 * 开始。等级取自 {@code BodyConditions.bleedingTier} 在任意客户端上读到的值（同步给所有客户端），因此每个人看到的血迹一致。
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
    /** Catastrophic bleeding (tier 4) drops one or two per drip, half the time each. / 灾难性出血（等级 4）每次滴一或两滴，各占一半。 */
    public static final int MAX_TIER_EXTRA_DROP_CHANCE_PERCENT = 50;
    /**
     * The local player seen in first person drips only from this tier on, low and away from the view, so no drop
     * starts at the camera and covers the screen; the trail on the floor still shows when they look down.
     * 第一人称下的本地玩家从此等级起才滴血，且位置低、远离视线，因此不会有血滴从镜头处生成而盖住屏幕；低头时仍能看到地上的血迹。
     */
    public static final int FIRST_PERSON_MIN_TIER = 3;

    /** Drops start between these fractions of the body height (hip to lower chest). / 血滴起点位于身高的这两个比例之间（臀部到下胸）。 */
    public static final double TORSO_MIN_HEIGHT_FRACTION = 0.45, TORSO_MAX_HEIGHT_FRACTION = 0.62;
    /** First person: drops start at this fraction of the body height (about the knee). / 第一人称：血滴起点位于身高的此比例（约膝盖处）。 */
    public static final double FIRST_PERSON_HEIGHT_FRACTION = 0.30;
    /** Horizontal start offset from the body axis, blocks: up to this far in x and z. / 相对身体中轴的水平起点偏移（格）：x 与 z 各不超过此值。 */
    public static final double HORIZONTAL_SPREAD = 0.22;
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

    /** Whether a player drips on client tick {@code clock}. / 玩家是否在客户端 tick {@code clock} 滴血。 */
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
     * Whether a player drips at all: the camera player in first person only from {@link #FIRST_PERSON_MIN_TIER}.
     * 玩家是否滴血：第一人称下的镜头玩家只从 {@link #FIRST_PERSON_MIN_TIER} 起滴血。
     */
    public static boolean drips(int tier, boolean firstPersonCamera) {
        return tier > 0 && (!firstPersonCamera || tier >= FIRST_PERSON_MIN_TIER);
    }

    /**
     * The start height above the feet for a body of {@code height}; {@code unit} is uniform in [0, 1).
     * 身高为 {@code height} 时血滴起点距脚底的高度；{@code unit} 在 [0, 1) 均匀分布。
     */
    public static double startHeight(double height, boolean firstPersonCamera, double unit) {
        if (firstPersonCamera) {
            return height * FIRST_PERSON_HEIGHT_FRACTION;
        }
        return height * (TORSO_MIN_HEIGHT_FRACTION + (TORSO_MAX_HEIGHT_FRACTION - TORSO_MIN_HEIGHT_FRACTION) * unit);
    }

    /**
     * Horizontal start offset {x, z} from the body axis. Third person: each in [-spread, spread]. First person: the
     * same direction pushed out to at least {@link #FIRST_PERSON_MIN_OFFSET}. {@code unitX}, {@code unitZ} are
     * uniform in [0, 1).
     * 相对身体中轴的水平起点偏移 {x, z}。第三人称：各在 [-spread, spread] 内。第一人称：同一方向推到至少
     * {@link #FIRST_PERSON_MIN_OFFSET}。{@code unitX}、{@code unitZ} 在 [0, 1) 均匀分布。
     */
    public static double[] horizontalOffset(boolean firstPersonCamera, double unitX, double unitZ) {
        double x = (unitX * 2.0 - 1.0) * HORIZONTAL_SPREAD;
        double z = (unitZ * 2.0 - 1.0) * HORIZONTAL_SPREAD;
        if (firstPersonCamera) {
            double length = Math.sqrt(x * x + z * z);
            if (length < 1.0E-6) {
                return new double[]{FIRST_PERSON_MIN_OFFSET, 0.0};
            }
            if (length < FIRST_PERSON_MIN_OFFSET) {
                double scale = FIRST_PERSON_MIN_OFFSET / length;
                x *= scale;
                z *= scale;
            }
        }
        return new double[]{x, z};
    }
}
