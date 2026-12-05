package dev.caecorthus.sparkdlc.client.role.civilian.blind;

import dev.caecorthus.sparkdlc.client.role.civilian.blind.gate.BlindClientGateWiring;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.kit.BlindKitClientWiring;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.render.BlindRenderWiring;
import dev.caecorthus.sparkdlc.role.civilian.blind.net.BlindPulseS2CPayload;
import dev.doctor4t.wathe.client.WatheClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

/**
 * Blind client module: receives {@code sparkdlc:blind_pulse} into {@link BlindPerceptionClientState}, forgets that
 * state whenever {@link BlindView#isActive} flips (role change, death, round end) or the world changes, and calls each
 * work package's client wiring. Role-owned presentation; never part of the witch skill inventory panel.
 * Owner 2026-12-01: a White Cane tap works for whoever holds the cane, so a CANE pulse is also kept for a sighted
 * local player who is playing and alive; the server sends him no other kind. His echo view stays off, and
 * {@link BlindCaneOutlineClientHooks} outlines the players the pulse lists.
 * 盲人客户端模块：把 {@code sparkdlc:blind_pulse} 写入 {@link BlindPerceptionClientState}；当 {@link BlindView#isActive}
 * 翻转（换职业、死亡、回合结束）或世界变化时清空该状态；并调用各工作包的客户端接线。属于职业自有展示，从不属于魔女技能背包面板。
 * 所有者 2026-12-01：谁持有盲杖谁就能敲击，因此对视力正常、在局存活的本地玩家也保留 CANE 脉冲；服务端不会向他发送其他
 * 类型。他的回声画面保持关闭，由 {@link BlindCaneOutlineClientHooks} 为脉冲列出的玩家描边。
 */
public final class BlindClient {
    private static boolean registered;
    private static boolean wasActive;
    private static @Nullable ClientWorld lastWorld;

    private BlindClient() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(BlindPulseS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> receive(context.client(), payload)));
        ClientTickEvents.END_CLIENT_TICK.register(BlindClient::tick);
        BlindRenderWiring.register();
        BlindClientGateWiring.register();
        BlindKitClientWiring.register();
        BlindCaneOutlineClientHooks.register();
    }

    /** Connection edges (login, disconnect). / 连接生命周期节点（登录、断开）。 */
    public static void reset() {
        BlindPerceptionClientState.get().reset();
        wasActive = false;
        lastWorld = null;
    }

    private static void receive(MinecraftClient client, BlindPulseS2CPayload payload) {
        if (client.player == null || !keepsPulse(BlindView.isActive(client),
                payload.kind() == BlindPulseS2CPayload.CANE, WatheClient.isPlayerPlayingAndAlive())) {
            return;
        }
        BlindPerceptionClientState.get().accept(payload, Util.getMeasuringTimeNano(), client.player.getId());
    }

    /**
     * Pure: the local Blind keeps every pulse; a sighted local player keeps only a CANE pulse (his own tap) while he
     * is playing and alive. No role is read for the cane.
     * 纯函数：本地盲人保留所有脉冲；视力正常的本地玩家只在在局存活时保留 CANE 脉冲（他自己的敲击）。盲杖不读取职业。
     */
    static boolean keepsPulse(boolean blindView, boolean canePulse, boolean playingAndAlive) {
        return blindView || (canePulse && playingAndAlive);
    }

    private static void tick(MinecraftClient client) {
        boolean active = BlindView.isActive(client);
        ClientWorld world = client.world;
        if (active != wasActive || world != lastWorld) {
            BlindPerceptionClientState.get().reset();
        }
        wasActive = active;
        lastWorld = world;
        // Pruned for a sighted cane user too; an empty state costs one empty map scan.
        // 对视力正常的盲杖使用者同样清理；空状态只需扫描一次空映射。
        BlindPerceptionClientState.get().prune(Util.getMeasuringTimeNano());
    }
}
