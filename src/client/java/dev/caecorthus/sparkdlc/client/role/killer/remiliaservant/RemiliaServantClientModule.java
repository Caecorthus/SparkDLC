package dev.caecorthus.sparkdlc.client.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

/**
 * Client side of Remilia's Servant (2026-12-09): its two owner-only lines (remaining life; the killed player's wait),
 * from one confirmed-server-gated HUD callback (the Cat Necromancer pattern), and the "cohort" half of what it may
 * learn about the other players ({@link RemiliaServantInstinct}; the instinct half is
 * {@code RemiliaServantInstinctMixin} and adds no listener). The servant's life, its fears and its shop are the
 * server's; the client sends nothing. Role-owned; never the {@code gui.sparkdlc.skills} panel.
 * 大小姐的仆从（2026-12-09）的客户端部分：两条仅本人可见的行（剩余寿命；被杀玩家的等待），使用一个仅在已确认服务器上生效的 HUD
 * 回调（猫娘召唤师的写法）；以及它能得知的其他玩家信息中“同伙”的那一半（{@link RemiliaServantInstinct}；本能的那一半是
 * {@code RemiliaServantInstinctMixin}，不新增监听器）。仆从的寿命、畏惧与商店都由服务端处理；客户端不发送任何数据。属于职业自有
 * 功能，从不进入 {@code gui.sparkdlc.skills} 面板。
 */
public final class RemiliaServantClientModule {
    private static boolean initialized;

    private RemiliaServantClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                RemiliaServantHud.render(context);
            }
        });
        RemiliaServantInstinct.register();
    }
}
