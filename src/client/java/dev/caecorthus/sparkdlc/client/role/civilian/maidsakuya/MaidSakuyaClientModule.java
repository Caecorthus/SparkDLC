package dev.caecorthus.sparkdlc.client.role.civilian.maidsakuya;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.maidsakuya.UseMaidSakuyaTimeStopC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;

/**
 * Client side of the Maid Sakuya's time stop (2026-12-08), on the Discoverer's Night Vision pattern: the owner-only
 * cooldown line, from one confirmed-server-gated HUD callback, and the key itself, dispatched here by
 * {@code SparkDLCClient}. Server authority: the client only sends the empty {@code sparkdlc:use_maid_sakuya_time_stop}
 * request and never checks the cooldown, a running time stop or liveness. Role-owned; never the
 * {@code gui.sparkdlc.skills} panel. The time stop's own client half (frozen view, shader, title) is the core's.
 * 女仆长咲夜时停（2026-12-08）的客户端部分，沿用探索者夜视的写法：仅本人可见的冷却行（使用一个仅在已确认服务器上生效的 HUD
 * 回调），以及由 {@code SparkDLCClient} 分发到这里的按键本身。服务端权威：客户端只发送空的
 * {@code sparkdlc:use_maid_sakuya_time_stop} 请求，从不检查冷却、是否已在时停或存活状态。属于职业自有功能，从不进入
 * {@code gui.sparkdlc.skills} 面板。时停本身的客户端部分（冻结画面、着色器、标题）归核心所有。
 */
public final class MaidSakuyaClientModule {
    private static boolean initialized;

    private MaidSakuyaClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                MaidSakuyaTimeStopHud.render(context);
            }
        });
    }

    /**
     * Called by the shared ability-key dispatcher in {@code SparkDLCClient} when the local player's real role is the
     * Maid Sakuya. Skips the send only when the server has no receiver for the request (fail closed).
     * 当本地玩家的真实职业为女仆长咲夜时，由 {@code SparkDLCClient} 的共享技能键分发调用。仅在服务端没有该请求的接收器时跳过发送
     * （失败即关闭）。
     */
    public static void onAbilityKey(MinecraftClient client) {
        if (client != null && client.player != null
                && ClientPlayNetworking.canSend(UseMaidSakuyaTimeStopC2SPacket.ID)) {
            ClientPlayNetworking.send(new UseMaidSakuyaTimeStopC2SPacket());
        }
    }
}
