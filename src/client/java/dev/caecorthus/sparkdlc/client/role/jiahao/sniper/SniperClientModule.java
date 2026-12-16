package dev.caecorthus.sparkdlc.client.role.jiahao.sniper;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.jiahao.sniper.UseSniperProneC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;

/**
 * Client side of the Sniper's prone skill (owner 2026-12-16), on the Barbarian's pattern: the owner-only corner line
 * from one confirmed-server-gated HUD callback, and the key itself, dispatched here by {@code SparkDLCClient}.
 * Server authority: the client only sends the empty {@code sparkdlc:use_sniper_prone} request and predicts nothing;
 * it crawls once its own {@code SniperComponent} sync arrives ({@code PlayerEntitySniperProneMixin}). The rifle's
 * client half is {@code M1903A4Client} and knows nothing of this.
 * 狙击手趴下技能（所有者 2026-12-16）的客户端部分，沿用野人的写法：仅本人可见的角落行（使用一个仅在已确认服务器上生效的 HUD
 * 回调），以及由 {@code SparkDLCClient} 分发到这里的按键本身。服务端权威：客户端只发送空的 {@code sparkdlc:use_sniper_prone}
 * 请求，不做任何预测；自己的 {@code SniperComponent} 同步到达后才开始匍匐（{@code PlayerEntitySniperProneMixin}）。步枪的客户端
 * 部分是 {@code M1903A4Client}，与此无关。
 */
public final class SniperClientModule {
    private static boolean initialized;

    private SniperClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                SniperProneHud.render(context);
            }
        });
    }

    /**
     * Called by the shared ability-key dispatcher in {@code SparkDLCClient} when the local player's real role is the
     * Sniper. Skips the send only when the server has no receiver for the request (fail closed).
     * 当本地玩家的真实职业为狙击手时，由 {@code SparkDLCClient} 的共享技能键分发调用。仅在服务端没有该请求的接收器时跳过发送（失败
     * 即关闭）。
     */
    public static void onAbilityKey(MinecraftClient client) {
        if (client != null && client.player != null && ClientPlayNetworking.canSend(UseSniperProneC2SPacket.ID)) {
            ClientPlayNetworking.send(new UseSniperProneC2SPacket());
        }
    }
}
