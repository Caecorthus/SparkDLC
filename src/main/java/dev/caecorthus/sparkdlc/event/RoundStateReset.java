package dev.caecorthus.sparkdlc.event;

import dev.doctor4t.wathe.api.event.GameEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/**
 * Cleanup for transient state shared across players. Register each feature directly to keep its listener order.
 * 清理跨玩家共享的临时状态。各功能直接注册自己的监听器，保留原有顺序。
 */
public final class RoundStateReset {
    private RoundStateReset() {
    }

    public static void registerEndAndStop(Runnable clear) {
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> clear.run());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clear.run());
    }

    public static void registerBothEdgesAndStop(Runnable clear) {
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> clear.run());
        registerEndAndStop(clear);
    }
}
