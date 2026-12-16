package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockRules;

/**
 * One client clock for the sweep, the last judgement and the result hold.
 * 客户端用同一时钟驱动拨片、最近一次裁决的反馈和结果停留。
 */
final class HandcuffLockpickAnimation {
    private static final int CORRECTION_TICKS = 5;
    private static final int REACTION_TICKS = 7;
    private static final int RESULT_TICKS = 1 * 20;

    private int elapsed;
    /** Ticks since the last judgement; the reaction and the result hold count from it. / 距上一次裁决的刻数；反馈与结果停留由此计时。 */
    private int age;
    /** Ticks since the clock was last set from the server. / 距上次按服务端校时的刻数。 */
    private int sinceSync;
    private float correction;

    HandcuffLockpickAnimation(int elapsed) {
        this.elapsed = elapsed;
    }

    /** A judgement: the clock is set and the reaction starts. / 一次裁决：校时并开始反馈。 */
    void sync(int serverElapsed) {
        resync(serverElapsed);
        age = 0;
    }

    /** The clock only. / 仅校时。 */
    void resync(int serverElapsed) {
        float drift = time(0.0F) - serverElapsed;
        // Absorb only small errors so the pick never stalls or reverses to catch up.
        // 只平滑小偏差，避免校时让拨片停住或倒退。
        correction = Math.abs(drift) < CORRECTION_TICKS ? drift : 0.0F;
        elapsed = serverElapsed;
        sinceSync = 0;
    }

    void tick() {
        age++;
        sinceSync++;
    }

    boolean resultOver() {
        return age >= RESULT_TICKS;
    }

    float time(float delta) {
        float ticks = sinceSync + delta;
        return elapsed + ticks + correction * Math.max(0.0F, 1.0F - ticks / CORRECTION_TICKS);
    }

    float reaction(float delta) {
        return Math.max(0.0F, 1.0F - (age + delta) / REACTION_TICKS);
    }

    /** Interpolate adjacent samples of the server wave, including its turns. / 在服务端波形的相邻采样间插值，折返点同理。 */
    static int pickX(float time, int speed) {
        int tick = (int) time;
        int x = HandcuffLockpickLayout.trackX(HandcuffLockRules.position(tick, speed));
        int next = HandcuffLockpickLayout.trackX(HandcuffLockRules.position(tick + 1, speed));
        return x + Math.round((next - x) * (time - tick));
    }
}
