package dev.caecorthus.sparkdlc.inventory;

import dev.doctor4t.wathe.cca.PlayerPsychoComponent;

/**
 * Wathe asks for psycho ticks before validating a selected-slot packet. Skip that first read for a batless psycho
 * so the vanilla packet and its other listeners still run with the actual timer.
 * Wathe 在校验切槽包前读取疯魔计时。无球棒疯魔只跳过这一次读取，原版切槽及其他监听器仍按真实计时运行。
 */
public final class PsychoHotbarSelection {
    private static final ThreadLocal<PlayerPsychoComponent> BYPASS = new ThreadLocal<>();

    private PsychoHotbarSelection() {}

    public static void runWithoutBatLock(PlayerPsychoComponent owner, Runnable select) {
        PlayerPsychoComponent previous = BYPASS.get();
        BYPASS.set(owner);
        try {
            select.run();
        } finally {
            if (previous == null) BYPASS.remove();
            else BYPASS.set(previous);
        }
    }

    public static boolean skipBatLock(PlayerPsychoComponent owner) {
        if (BYPASS.get() != owner) return false;
        BYPASS.remove();
        return true;
    }
}
