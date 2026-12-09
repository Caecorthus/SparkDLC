package dev.caecorthus.sparkdlc.client.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

/**
 * Client side of the Cat Necromancer (2026-12-09): the owner-only revival line, from one confirmed-server-gated HUD
 * callback (the Maid Sakuya pattern). The revival itself is a right-click on a body that the server alone handles;
 * the client sends nothing of its own. Role-owned; never the {@code gui.sparkdlc.skills} panel.
 * 猫娘召唤师（2026-12-09）的客户端部分：仅本人可见的复活行，使用一个仅在已确认服务器上生效的 HUD 回调（女仆长咲夜的写法）。
 * 复活本身是对尸体的右键，完全由服务端处理；客户端不发送任何自有请求。属于职业自有功能，从不进入 {@code gui.sparkdlc.skills}
 * 面板。
 */
public final class CatNecromancerClientModule {
    private static boolean initialized;

    private CatNecromancerClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                CatNecromancerReviveHud.render(context);
            }
        });
    }
}
