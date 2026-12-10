package dev.caecorthus.sparkdlc.client.role.killer.dio;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.killer.dio.UseDioTimeStopC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;

/**
 * Client side of Dio (2026-12-09). {@code SparkDLCClient} calls {@link #init} once at start-up, after the Jotaro
 * module, and dispatches the shared ability key (Role Skill 1, G) to {@link #onAbilityKey} while the local player's
 * real role is Dio. Server authority: the client only asks. The time stop's own client half (frozen view, shader,
 * title) is the core's.
 * 迪奥的客户端部分（2026-12-09）。{@code SparkDLCClient} 在启动时调用一次 {@link #init}（排在承太郎的模块之后），并在本地玩家
 * 的真实职业是迪奥时把共享技能键（职业技能一，G）分发到 {@link #onAbilityKey}。服务端权威：客户端只发请求。时停本身的客户端
 * 部分（冻结画面、着色器、标题）归核心所有。
 */
public final class DioClientModule {
    private static boolean initialized;

    private DioClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                DioHud.render(context);
            }
        });
    }

    /**
     * Called by the shared ability-key dispatcher in {@code SparkDLCClient} when the local player's real role is Dio.
     * 本地玩家的真实职业是迪奥时，由 {@code SparkDLCClient} 的共享技能键分发器调用。
     */
    public static void onAbilityKey(MinecraftClient client) {
        // Skips the send only when the server has no receiver for the request (fail closed).
        // 仅在服务端没有该请求的接收器时跳过发送（故障时关闭）。
        if (client != null && client.player != null && ClientPlayNetworking.canSend(UseDioTimeStopC2SPacket.ID)) {
            ClientPlayNetworking.send(new UseDioTimeStopC2SPacket());
        }
    }
}
