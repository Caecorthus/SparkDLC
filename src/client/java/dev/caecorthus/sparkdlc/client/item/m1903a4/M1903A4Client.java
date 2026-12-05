package dev.caecorthus.sparkdlc.client.item.m1903a4;

import dev.caecorthus.sparkdlc.client.scope.ScopeClient;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;

/**
 * Client half of the M1903A4's controls (owner 2026-12-05: right click raises the rifle and opens a 1x-4x scope, left
 * click fires). Called once from {@code SparkDLCClient}, right after the M16A4's registrar. It registers, in this
 * order: the scope profile provider on the shared {@code client/scope} module ({@code ScopeClient.register()} is
 * idempotent, so the order against the launcher, the M32A1 and the AXMC does not matter, and neither does the provider
 * order: each profile answers only for its own item in use), and one end-of-tick hook that re-arms the fire input
 * ({@link M1903A4FireInput}, driven by {@code M1903A4InputMixin}), resets the magnification when a Wathe round begins
 * and lets it settle while the scope is not up. Everything is reset off a confirmed SparkDLC server and whenever the
 * connection changes. Presentation and intent only: the server decides every shot and never learns of the scope.
 * M1903A4 操作的客户端部分（所有者 2026-12-05：右键举枪并打开 1-4 倍瞄准镜，左键开火）。由 {@code SparkDLCClient} 调用一次，
 * 紧接在 M16A4 的注册之后。按以下顺序注册：共享 {@code client/scope} 模块上的开镜配置提供者（{@code ScopeClient.register()}
 * 是幂等的，因此与炮筒、M32A1、AXMC 的初始化顺序无关，提供者顺序也无关：每个配置只对自己正在使用的物品作答），以及一个刻末
 * 钩子：为开火输入重新上闸（{@link M1903A4FireInput}，由 {@code M1903A4InputMixin} 驱动）、在 Wathe 对局开始时重置倍率、并在
 * 未开镜时让倍率落定。不在已确认的 SparkDLC 服务器上以及连接变化时全部重置。仅为表现与意图：每一枪都由服务端决定，服务端
 * 也从不知道是否开镜。
 */
public final class M1903A4Client {
    private static boolean registered;

    private M1903A4Client() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ScopeClient.register();
        ScopeClient.registerProvider(M1903A4ScopeProfile::provide);
        ClientTickEvents.END_CLIENT_TICK.register(M1903A4Client::endTick);
        // Fabric may fire DISCONNECT on the Netty thread, so the reset is handed to the client thread like every
        // other session reset. / Fabric 可能在 Netty 线程触发 DISCONNECT，因此与其他会话重置一样把重置移交给客户端线程。
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(M1903A4Client::reset));
        // Also on JOIN: a proxy backend switch re-joins without a disconnect. / JOIN 时同样重置：代理切换后端时不会断线而是重新加入。
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
    }

    private static void endTick(MinecraftClient client) {
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            reset();
            return;
        }
        M1903A4FireInput.tick(client);
        M1903A4ZoomState.observeRound(client.world == null
                || GameWorldComponent.KEY.get(client.world).getGameStatus() == GameWorldComponent.GameStatus.INACTIVE);
        // "Scoped" is the shared view gate with this profile active, not the raw isUsingItem: in third person or with
        // a screen open nothing is zoomed, so an unfinished ease has nothing to show and lands on its target.
        // “开镜”指共享视角条件成立且本配置生效，而不是原始的 isUsingItem：第三人称或打开界面时画面没有放大，未完成的缓动无从
        // 呈现，直接落到目标。
        if (!M1903A4ScopeProfile.isActive()) {
            M1903A4ZoomState.settle();
        }
    }

    /** Disconnect, join or a non-SparkDLC server. / 断线、加入或非 SparkDLC 服务器。 */
    private static void reset() {
        M1903A4FireInput.reset();
        M1903A4ZoomState.reset();
    }
}
