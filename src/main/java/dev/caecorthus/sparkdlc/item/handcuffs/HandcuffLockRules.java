package dev.caecorthus.sparkdlc.item.handcuffs;

/**
 * The numbers and pure decisions of the lock-picking game a cuffed player plays to break the Handcuffs (owner
 * 2026-12-16: "被铐住的玩家可以 shift + 右键游玩开锁小游戏解锁手铐"). Both sides: the server judges with them, the
 * wearer's screen animates the pick with the same wave between two state packets. The mechanic is the map tasks'
 * tumbler lock ({@code compat.mapcontent.task.games.LockpickGame}): a pick sweeps 0..100 and back, a click sets the
 * pin while the pick is inside the pin's notch, three misses in a row fail the attempt.
 * 被铐玩家为挣脱手铐而玩的开锁小游戏的数值与纯判定（所有者 2026-12-16）。两端通用：服务端据此裁决，佩戴者的界面在两次状态包之间
 * 用同一条波形推算拨片位置。玩法即地图任务的弹子锁：拨片在 0..100 间往返，拨片落在弹子缺口内时点击即定下该弹子，连续三次失误则
 * 本次尝试失败。
 */
public final class HandcuffLockRules {
    /** Pins to set before the cuffs break. / 手铐崩开前要定下的弹子数。 */
    public static final int PINS = 5;
    /** Misses in a row that fail an attempt; the cuffs stay on and the wearer may try again. / 连续失误达到此数则本次失败；手铐仍在，可重试。 */
    public static final int MAX_STRIKES = 3;
    /** The pick's track, 0..{@value}. / 拨片行程 0..{@value}。 */
    public static final int TRACK = 100;
    /** A pin's wave period is {@value} ticks times its speed, so a higher speed is a slower pick. / 弹子的波形周期为速度乘以 {@value} 刻，速度越大拨片越慢。 */
    public static final int CYCLE_TICKS_PER_SPEED = 24;
    public static final int MIN_SPEED = 3;
    public static final int MAX_SPEED = 7;
    public static final int MIN_TARGET = 14;
    public static final int MAX_TARGET = 83;
    public static final int MIN_WIDTH = 10;
    public static final int MAX_WIDTH = 15;
    /**
     * How far behind the server's clock a click may claim to have been made, in ticks (half a second): the wearer
     * clicks on what the screen showed, which is older than the server's tick by the connection's delay.
     * 一次点击可声称的、落后于服务端时钟的最大刻数（半秒）：佩戴者按界面所示点击，而界面比服务端时钟晚一个网络延迟。
     */
    public static final int MAX_CLAIMED_LAG_TICKS = 10;

    private HandcuffLockRules() {
    }

    /** The pick's position, 0..{@link #TRACK}, at {@code elapsed} ticks of the attempt for a pin of {@code speed}. / 尝试进行到 {@code elapsed} 刻时，速度为 {@code speed} 的弹子的拨片位置。 */
    public static int position(int elapsed, int speed) {
        int cycle = CYCLE_TICKS_PER_SPEED * speed;
        int half = cycle / 2;
        int phase = Math.floorMod(elapsed, cycle);
        int triangle = phase < half ? phase : cycle - phase;
        return triangle * TRACK / half;
    }

    /** Whether a pick at {@code position} sets a pin whose notch is {@code width} wide around {@code target}. / 位于 {@code position} 的拨片能否定下缺口以 {@code target} 为中心、宽 {@code width} 的弹子。 */
    public static boolean sets(int position, int target, int width) {
        return Math.abs(position - target) <= width / 2;
    }

    /** The tick a click is judged at: the claimed one, kept within the allowed lag behind the server's clock. / 点击的裁决刻：客户端声称的刻，限制在服务端时钟之后允许的延迟内。 */
    public static int judgedTick(int claimedTick, int serverElapsed) {
        return Math.max(serverElapsed - MAX_CLAIMED_LAG_TICKS, Math.min(serverElapsed, claimedTick));
    }
}
