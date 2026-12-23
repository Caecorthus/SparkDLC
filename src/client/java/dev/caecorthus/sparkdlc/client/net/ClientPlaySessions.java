package dev.caecorthus.sparkdlc.client.net;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;

/**
 * A proxy backend switch fires JOIN without DISCONNECT. Register both at the feature's place in each Fabric event;
 * a shared listener list would move resets past other listeners.
 * 代理切换后端只触发 JOIN，不触发 DISCONNECT。在各功能原来的位置向两个 Fabric 事件注册，避免集中分发改变监听顺序。
 */
public final class ClientPlaySessions {
    private ClientPlaySessions() {
    }

    /** DISCONNECT can run on Netty; the reset owns its thread safety. / 断线可能在 Netty 线程触发，重置逻辑自行保证线程安全。 */
    public static void registerInlineReset(Consumer<MinecraftClient> reset) {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset.accept(client));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset.accept(client));
    }

    /** Both edges use the client executor, even if another session joins. / 两个节点都交给客户端线程，不因新会话加入而取消。 */
    public static void registerClientThreadReset(Runnable reset) {
        registerInlineReset(client -> client.execute(reset));
    }

    /** JOIN replaces any pending cleanup from a previous handler. / JOIN 的重置代替旧连接尚未执行的清理。 */
    public static void registerGuardedReset(Runnable reset) {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset.run());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> runSessionCleanup(client, handler, reset));
    }

    /** Check the handler on the client thread, not when queued. / 在客户端线程执行时判断连接，不能在入队时判断。 */
    public static void runSessionCleanup(MinecraftClient client, ClientPlayNetworkHandler disconnected, Runnable cleanup) {
        client.execute(() -> {
            if (shouldRunSessionCleanup(client.getNetworkHandler(), disconnected)) {
                cleanup.run();
            }
        });
    }

    public static boolean shouldRunSessionCleanup(Object currentHandler, Object disconnectedHandler) {
        return currentHandler == null || currentHandler == disconnectedHandler;
    }
}
