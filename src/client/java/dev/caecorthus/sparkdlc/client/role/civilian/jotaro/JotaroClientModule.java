package dev.caecorthus.sparkdlc.client.role.civilian.jotaro;

import dev.caecorthus.sparkdlc.client.timestop.TimeStopClient;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.jotaro.UseJotaroTimeStopC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;

/**
 * Client side of Jotaro (2026-12-09). {@code SparkDLCClient} calls {@link #init} once at start-up, after the
 * Barbarian's module, and dispatches the shared ability key (Role Skill 1, G) to {@link #onAbilityKey} while the local
 * player's real role is Jotaro. Server authority: the client only asks. The time stop's own client half (frozen view,
 * shader, title) is the core's; the client halves of the Ora Fist and the Ripple belong to the items
 * ({@code client.item.orafist}, {@code client.item.ripple}) and read no role.
 * 承太郎的客户端部分（2026-12-09）。{@code SparkDLCClient} 在启动时调用一次 {@link #init}（排在野人的模块之后），并在本地玩家
 * 的真实职业是承太郎时把共享技能键（职业技能一，G）分发到 {@link #onAbilityKey}。服务端权威：客户端只发请求。时停本身的客户端
 * 部分（冻结画面、着色器、标题）归核心所有；欧拉一拳与波纹之力的客户端部分属于物品（{@code client.item.orafist}、
 * {@code client.item.ripple}），不读取职业。
 */
public final class JotaroClientModule {
    private static boolean initialized;

    private JotaroClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        // The owner-only cooldown line of the time stop, only on a confirmed SparkDLC server (the Maid Sakuya's way).
        // 时停仅本人可见的冷却行，只在已确认的 SparkDLC 服务器上绘制（与女仆长咲夜相同）。
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                JotaroTimeStopHud.render(context);
            }
        });
    }

    /**
     * Called by the shared ability-key dispatcher in {@code SparkDLCClient} when the local player's real role is
     * Jotaro. / 本地玩家的真实职业是承太郎时，由 {@code SparkDLCClient} 的共享技能键分发器调用。
     */
    public static void onAbilityKey(MinecraftClient client) {
        // A press late in a stop could otherwise arrive after it ends and spend the next stop.
        // 时停末尾按下的请求可能在恢复后才到达，误用下一次时停。
        if (client != null && client.player != null && !TimeStopClient.isActive()
                && ClientPlayNetworking.canSend(UseJotaroTimeStopC2SPacket.ID)) {
            ClientPlayNetworking.send(new UseJotaroTimeStopC2SPacket());
        }
    }
}
