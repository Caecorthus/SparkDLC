package dev.caecorthus.sparkdlc.client.role.civilian.conductor;

import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityRegistry;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.conductor.ConductorDoorControlC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;

/**
 * Client side of the Conductor's door control (owner 2026-12-09), on the Maid Sakuya pattern: the owner-only corner
 * line, from one confirmed-server-gated HUD callback, and the two keys. The shared ability key (dispatched here by
 * {@code SparkDLCClient} for the real role) asks to force every door open; Role Skill 2 (dispatched by raw role id
 * through {@link SecondaryAbilityRegistry}) asks to force them shut. Server authority: the client only sends
 * {@code sparkdlc:conductor_door_control} and never checks the cooldown or liveness. The door lock itself needs no
 * client code: its {@code UseBlockCallback} is registered by the common service and reads the synced world component.
 * 列车长车门控制（所有者 2026-12-09）的客户端部分，沿用女仆长咲夜的写法：仅本人可见的角落行（使用一个仅在已确认服务器上生效的
 * HUD 回调）与两个按键。共享技能键（由 {@code SparkDLCClient} 按真实职业分发到这里）请求强行打开所有门；职业技能 2（由
 * {@link SecondaryAbilityRegistry} 按原始职业 id 分发）请求强行关上。服务端权威：客户端只发送
 * {@code sparkdlc:conductor_door_control}，从不检查冷却或存活状态。门锁本身不需要客户端代码：它的 {@code UseBlockCallback} 由
 * 通用服务注册，读取同步过来的世界组件。
 */
public final class ConductorClientModule {
    private static boolean initialized;

    private ConductorClientModule() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (SparkDlcServerConnection.isConfirmedServer()) {
                ConductorDoorControlHud.render(context);
            }
        });
        // The registry dispatches by the raw Wathe role id. / 注册表按原始 Wathe 职业 id 分发。
        SecondaryAbilityRegistry.register(NoellesRoleIds.CONDUCTOR, client -> request(client, false));
    }

    /** The shared ability key: force every door open. / 共享技能键：强行打开所有门。 */
    public static void onAbilityKey(MinecraftClient client) {
        request(client, true);
    }

    // Skips the send only when the server has no receiver (fail closed). / 仅在服务端没有接收器时跳过发送（失败即关闭）。
    private static void request(MinecraftClient client, boolean open) {
        if (client != null && client.player != null && ClientPlayNetworking.canSend(ConductorDoorControlC2SPacket.ID)) {
            ClientPlayNetworking.send(new ConductorDoorControlC2SPacket(open));
        }
    }
}
