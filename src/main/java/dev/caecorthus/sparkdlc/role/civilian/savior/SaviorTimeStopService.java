package dev.caecorthus.sparkdlc.role.civilian.savior;

import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.doctor4t.wathe.cca.GameWorldComponent;

/**
 * The Savior moves in every time stop (owner 2026-12-09: "救世主…在时间停止期间可以移动"), by its real role, through the
 * core's mover rule list. The time stop itself is the core's ({@code timestop}); nothing else of the Savior changes
 * during one.
 * 救世主在任何时停中都能行动（所有者 2026-12-09：“救世主…在时间停止期间可以移动”），按真实职业判定，经由核心的可行动规则列表。
 * 时停本身归核心（{@code timestop}）；救世主的其他部分在时停期间没有变化。
 */
public final class SaviorTimeStopService {
    private static boolean registered;

    private SaviorTimeStopService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        TimeStops.registerMoverRule((player, owner) -> SaviorRules.isSavior(
                GameWorldComponent.KEY.get(player.getWorld()).getRole(player)));
    }
}
