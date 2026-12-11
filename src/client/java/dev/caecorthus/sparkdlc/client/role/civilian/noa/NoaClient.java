package dev.caecorthus.sparkdlc.client.role.civilian.noa;

import dev.caecorthus.sparkdlc.client.hud.topleft.TopLeftHud;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

/**
 * Registers only Noa-owned client presentation: Noa's own painting line, from one confirmed-server-gated HUD callback.
 * The painting key is dispatched by {@code SparkDLCClient} to {@link NoaPaintClient}; her cyan mood icon is the
 * {@code noa.NoaMoodRendererMixin} client mixin. Never touches the {@code gui.sparkdlc.skills} panel and never shows
 * her sanity value: it also registers {@link NoaMoodIcon#isNoa} as the top-left corner's mood percentage veto, so the
 * corner draws her flag without the percentage beside it.
 * 只注册诺亚自有的客户端展示：诺亚自己的作画行，使用一个仅在已确认服务器上生效的 HUD 回调。作画按键由
 * {@code SparkDLCClient} 分发到 {@link NoaPaintClient}；她的青色心情图标由客户端 mixin
 * {@code noa.NoaMoodRendererMixin} 负责。从不触及 {@code gui.sparkdlc.skills} 面板，也从不显示她的理智值：本类还把
 * {@link NoaMoodIcon#isNoa} 注册为左上角的理智百分比否决规则，因此该角落只绘制她的旗帜，旁边没有百分比。
 */
public final class NoaClient {
    private static boolean initialized;

    private NoaClient() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        TopLeftHud.registerMoodPercentVeto(NoaMoodIcon::isNoa);
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                NoaPaintHud.render(context);
            }
        });
    }
}
