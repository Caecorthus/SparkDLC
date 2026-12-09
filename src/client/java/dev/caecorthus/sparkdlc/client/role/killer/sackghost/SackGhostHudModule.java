package dev.caecorthus.sparkdlc.client.role.killer.sackghost;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/**
 * The client (UI) part of the Sack Ghost, started by one line of {@link SackGhostClientModule#init()}: the low-sanity
 * instinct listener ({@link SackGhostInstinct}) and the reset of the HUD's per-connection memo. Everything else it owns
 * needs no listener of its own: the HUD ({@link SackGhostHud}: corner rows, status panel, gun warning, Veil cover) is a
 * layer of {@code RoleHudDispatcher.renderTail}; the forms ({@link SackGhostFormRenderer}), the hidden arts in hand
 * ({@link GhostArtHandVisibility}) and the realm instinct are mixins under {@code client.mixin.role.killer.sackghost}.
 * 布袋鬼的客户端（界面）部分，由 {@link SackGhostClientModule#init()} 中的一行启动：低心情值本能监听器（{@link SackGhostInstinct}）
 * 以及 HUD 按连接缓存的重置。它负责的其余内容都不需要自己的监听器：HUD（{@link SackGhostHud}：角落两行、状态面板、枪械警示、
 * 鬼遮眼遮挡）是 {@code RoleHudDispatcher.renderTail} 的一层；形态渲染（{@link SackGhostFormRenderer}）、手持诡物的隐藏
 * （{@link GhostArtHandVisibility}）与里世界本能是 {@code client.mixin.role.killer.sackghost} 下的 mixin。
 */
public final class SackGhostHudModule {
    private static boolean initialized;

    private SackGhostHudModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        SackGhostInstinct.init();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SackGhostHud.reset());
    }
}
