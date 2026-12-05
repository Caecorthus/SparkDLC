package dev.caecorthus.sparkdlc.item.m67;

import java.util.UUID;

/** Server elapsed-time clock, independent of the mutable round timer. / 服务端计时不受回合剩余时间修改影响。 */
final class M67RoundClock {
    private final UUID id = UUID.randomUUID();
    private final long startTick;
    private final int openingTicks;

    M67RoundClock(long startTick, int openingTicks) {
        this.startTick = startTick;
        this.openingTicks = openingTicks;
    }

    /** The length of this round's opening lock. / 本回合开局锁的时长。 */
    int openingTicks() {
        return openingTicks;
    }

    UUID id() {
        return id;
    }

    int openingRemaining(long now) {
        long elapsed = Math.max(0L, now - startTick);
        return (int) Math.max(0L, openingTicks - elapsed);
    }
}
