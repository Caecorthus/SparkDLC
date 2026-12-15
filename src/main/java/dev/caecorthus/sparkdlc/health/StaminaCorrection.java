package dev.caecorthus.sparkdlc.health;

import dev.doctor4t.wathe.cca.PlayerStaminaComponent;

/**
 * A stamina write that corrects a value rather than spending stamina, so consumption hooks (the Orthopedist's
 * reduction) leave it alone even when it lowers the value, as when slower regeneration takes back part of
 * Wathe's gain. Per thread, because the integrated server and the client tick in parallel.
 * 修正数值而非消耗体力的体力写入：即使数值下降（如较慢的恢复收回 Wathe 本刻部分增量），消耗钩子（正骨医生减免）也不处理它。
 * 按线程隔离，因为内置服务端与客户端并行运行。
 */
public final class StaminaCorrection {
    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> false);

    private StaminaCorrection() {
    }

    public static void set(PlayerStaminaComponent stamina, float value) {
        ACTIVE.set(true);
        try {
            stamina.setSprintingTicks(value);
        } finally {
            ACTIVE.set(false);
        }
    }

    /** Whether the write in progress is a correction. / 正在进行的写入是否为修正。 */
    public static boolean active() {
        return ACTIVE.get();
    }
}
