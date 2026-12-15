package dev.caecorthus.sparkdlc.health.vitality;

/**
 * The numbers and the arithmetic of a vitality ({@link VitalityComponent}), pure. The unit is the body point of the
 * body-health pool.
 * 单条生命（{@link VitalityComponent}）的数值与算术，纯函数。单位是部位血量池的部位伤害点。
 */
public final class VitalityRules {
    /** Without a hit for this long the shield starts to come back. / 这么久没有受击后，护盾开始恢复。 */
    public static final int SHIELD_DELAY_TICKS = 10 * 20;
    /** From empty to full, once it has started. / 开始恢复后从空到满所需的时间。 */
    public static final int SHIELD_REFILL_TICKS = 10 * 20;
    /** The shield comes back in steps this far apart, so it does not send a packet per tick. / 护盾按此间隔分步恢复，避免每 tick 发包。 */
    public static final int SHIELD_STEP_TICKS = 5;

    private VitalityRules() {
    }

    /** What the shield takes of a hit of {@code points}: all of it while it lasts. / 护盾从 {@code points} 点受击中承受的量：尚存时全部承受。 */
    public static int soaked(int shield, int points) {
        return Math.max(0, Math.min(shield, points));
    }

    /** The shield points of one recovery step, at least 1. / 一次恢复步的护盾点数，至少为 1。 */
    public static int shieldStep(int maxShield) {
        return Math.max(1, Math.ceilDiv(maxShield * SHIELD_STEP_TICKS, SHIELD_REFILL_TICKS));
    }

    /** Whether the shield recovers on the tick that is {@code quietTicks} after the last hit. / 距上次受击 {@code quietTicks} 的这一 tick 护盾是否恢复。 */
    public static boolean recovers(int quietTicks) {
        return quietTicks >= SHIELD_DELAY_TICKS && (quietTicks - SHIELD_DELAY_TICKS) % SHIELD_STEP_TICKS == 0;
    }
}
