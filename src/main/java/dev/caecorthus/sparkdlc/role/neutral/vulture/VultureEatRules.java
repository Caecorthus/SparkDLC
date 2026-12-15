package dev.caecorthus.sparkdlc.role.neutral.vulture;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;

/**
 * Numbers and verdicts of the Vulture's meal (owner 2026-12-13: "秃鹫吃尸体改为像迪奥一样吃尸体（吃完后尸体依旧消失）",
 * "秃鹫吃尸体不再获得速度III", "秃鹫每吃三具尸体就可以获得100金币"). Pure: no player, no world.
 * 秃鹫进食的数值与判定（所有者 2026-12-13：“秃鹫吃尸体改为像迪奥一样吃尸体（吃完后尸体依旧消失）”“秃鹫吃尸体不再获得速度III”
 * “秃鹫每吃三具尸体就可以获得100金币”）。纯函数：没有玩家，也没有世界。
 */
public final class VultureEatRules {
    /** The eat channel: 3 s, Dio's feed length. / 进食引导：3 秒，与迪奥的吸食相同。 */
    public static final int EAT_TICKS = 60;
    /** A channel starts on a body within 3 blocks (Dio's interaction range). / 引导只能从 3 格内的尸体开始（迪奥的交互距离）。 */
    public static final double START_RANGE = 3.0D;
    /**
     * A running channel is dropped once the body is farther than 5 blocks, the reach of NoellesRoles' own body lookup.
     * 进行中的引导在尸体远于 5 格时中断，即 NoellesRoles 自身尸体查找的范围。
     */
    public static final double KEEP_RANGE = 5.0D;
    /** Movement-speed modifier that roots the eating Vulture (temporary, never saved). / 固定进食中秃鹫的移速修饰符（临时，不存档）。 */
    public static final Identifier ROOT_MODIFIER_ID = SparkDLC.id("vulture_eat_root");
    /** ADD_MULTIPLIED_TOTAL amount: speed x0. / ADD_MULTIPLIED_TOTAL 数值：移速 x0。 */
    public static final double ROOT_SPEED = -1.0D;
    /** Every third eaten body pays the bonus. / 每吃满三具尸体发一次奖励。 */
    public static final int BODIES_PER_BONUS = 3;
    /** The bonus: 100 coins. / 奖励：100 金币。 */
    public static final int BONUS_COINS = 100;

    private VultureEatRules() {
    }

    /** What a start request gets. / 开始请求的结果。 */
    public enum StartVerdict {
        /** The channel starts. / 开始引导。 */
        START,
        /** Not a living, unswallowed Vulture of an ACTIVE round: not his to answer. / 不是 ACTIVE 回合中存活且未被吞噬的秃鹫：与他无关。 */
        NOT_ELIGIBLE,
        /** Already eating. / 已在进食。 */
        BUSY,
        /** NoellesRoles' ability cooldown still runs. / NoellesRoles 的技能冷却仍在进行。 */
        COOLING,
        /** The body is gone or farther than {@link #START_RANGE}. / 尸体已不在或远于 {@link #START_RANGE}。 */
        OUT_OF_REACH
    }

    /**
     * The start verdict, checked in this order: eligibility, a running channel, the ability cooldown, the body's reach.
     * Fake bodies and decoys are the caller's (they carry the receiver's own side effects).
     * 开始判定，依次检查：资格、进行中的引导、技能冷却、尸体距离。假尸体与诱饵由调用方处理（它们带有接收器自身的副作用）。
     */
    public static StartVerdict startVerdict(boolean vulture, boolean active, boolean alive, boolean swallowed,
                                            boolean eating, boolean cooling, boolean bodyPresent, double distance) {
        if (!vulture || !active || !alive || swallowed) {
            return StartVerdict.NOT_ELIGIBLE;
        }
        if (eating) {
            return StartVerdict.BUSY;
        }
        if (cooling) {
            return StartVerdict.COOLING;
        }
        if (!bodyPresent || !(distance <= START_RANGE)) {
            return StartVerdict.OUT_OF_REACH;
        }
        return StartVerdict.START;
    }

    /**
     * Whether a running channel goes on: still a living, unswallowed Vulture of an ACTIVE round, and the body is still
     * there within {@link #KEEP_RANGE}. Anything else drops it (no eat, no cooldown).
     * 进行中的引导是否继续：仍是 ACTIVE 回合中存活且未被吞噬的秃鹫，且尸体仍在 {@link #KEEP_RANGE} 之内。否则中断（不进食，
     * 不进冷却）。
     */
    public static boolean keepsEating(boolean vulture, boolean active, boolean alive, boolean swallowed,
                                      boolean bodyPresent, double distance) {
        return vulture && active && alive && !swallowed && bodyPresent && distance <= KEEP_RANGE;
    }

    /** Bonuses earned by {@code bodiesEaten} bodies: one at 3, 6, 9, ... / {@code bodiesEaten} 具尸体挣得的奖励次数：3、6、9…各一次。 */
    public static int bonusesDue(int bodiesEaten) {
        return Math.max(0, bodiesEaten) / BODIES_PER_BONUS;
    }

    /**
     * Coins owed now: one {@link #BONUS_COINS} per threshold reached and not yet paid. A paid count above the due one
     * (NoellesRoles reset the eaten count) owes nothing.
     * 此刻应付的金币：每个已达到且尚未支付的门槛 {@link #BONUS_COINS}。已付次数高于应付次数（NoellesRoles 重置了进食计数）时
     * 不欠任何金币。
     */
    public static int coinsOwed(int bodiesEaten, int bonusesPaid) {
        return Math.max(0, bonusesDue(bodiesEaten) - Math.max(0, bonusesPaid)) * BONUS_COINS;
    }
}
