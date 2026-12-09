package dev.caecorthus.sparkdlc.client.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.UseBarbarianSmokeBreathC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;

/**
 * Client side of the Barbarian's Smoke Breath (2026-12-09), on the Maid Sakuya's time-stop pattern: the smoke ball's
 * renderer, the owner-only cooldown line from one confirmed-server-gated HUD callback, and the key itself, dispatched
 * here by {@code SparkDLCClient}. Server authority: the client only sends the empty
 * {@code sparkdlc:use_barbarian_smoke_breath} request and never checks the cooldown, the coins or liveness. The "no
 * instinct inside the smoke" gate is {@link BarbarianSmokeClientHooks} behind a WatheClient mixin and adds no listener.
 * Role-owned; never the {@code gui.sparkdlc.skills} panel.
 * 野人烟雾吐息（2026-12-09）的客户端部分，沿用女仆长咲夜时停的写法：烟雾球的渲染器、仅本人可见的冷却行（使用一个仅在已确认服务器
 * 上生效的 HUD 回调），以及由 {@code SparkDLCClient} 分发到这里的按键本身。服务端权威：客户端只发送空的
 * {@code sparkdlc:use_barbarian_smoke_breath} 请求，从不检查冷却、金币或存活状态。“烟雾内无本能”的拦截是 WatheClient mixin
 * 背后的 {@link BarbarianSmokeClientHooks}，不新增监听器。属于职业自有功能，从不进入 {@code gui.sparkdlc.skills} 面板。
 */
public final class BarbarianClientModule {
    private static boolean initialized;

    private BarbarianClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        EntityRendererRegistry.register(SparkDlcEntities.barbarianSmoke(), BarbarianSmokeRenderer::new);
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                BarbarianSmokeHud.render(context);
            }
        });
    }

    /**
     * Called by the shared ability-key dispatcher in {@code SparkDLCClient} when the local player's real role is the
     * Barbarian. Skips the send only when the server has no receiver for the request (fail closed).
     * 当本地玩家的真实职业为野人时，由 {@code SparkDLCClient} 的共享技能键分发调用。仅在服务端没有该请求的接收器时跳过发送（失败即
     * 关闭）。
     */
    public static void onAbilityKey(MinecraftClient client) {
        if (client != null && client.player != null
                && ClientPlayNetworking.canSend(UseBarbarianSmokeBreathC2SPacket.ID)) {
            ClientPlayNetworking.send(new UseBarbarianSmokeBreathC2SPacket());
        }
    }
}
