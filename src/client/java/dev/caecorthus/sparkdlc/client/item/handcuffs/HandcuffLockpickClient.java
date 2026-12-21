package dev.caecorthus.sparkdlc.client.item.handcuffs;

import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickC2SPacket;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffLockpickS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * Client half of the Handcuffs' lock-picking attempt: asks the server to open one, and receives its state.
 * 手铐开锁尝试的客户端部分：向服务端请求开始一次尝试，并接收其状态。
 */
public final class HandcuffLockpickClient {
    private HandcuffLockpickClient() {
    }

    /**
     * A screen opens only for a fresh attempt (the first pin, no strike, the clock at 0). An answer to a click the
     * screen sent before it was closed finds no screen and opens none: the server has dropped that attempt.
     * 只有全新的尝试（第一个弹子、没有失误、时钟为 0）才会打开界面。界面关闭之前发出的点击，其答复找不到界面，也不会打开新界面：
     * 服务端已丢弃那次尝试。
     */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HandcuffLockpickS2CPacket.ID, (packet, context) ->
                context.client().execute(() -> {
                    if (context.client().currentScreen instanceof HandcuffLockpickScreen screen
                            && screen.session() == packet.session()) {
                        screen.accept(packet);
                    } else if (opensAttempt(packet)) {
                        context.client().setScreen(new HandcuffLockpickScreen(packet));
                    }
                }));
    }

    private static boolean opensAttempt(HandcuffLockpickS2CPacket packet) {
        return packet.status() == HandcuffLockpickS2CPacket.PLAYING
                && packet.pin() == 0 && packet.strikes() == 0 && packet.elapsed() == 0;
    }

    /** The cuffed local player pressed sneak + use: ask the server for an attempt. / 被铐的本地玩家按下潜行 + 使用键：向服务端请求一次尝试。 */
    public static void requestOpen() {
        ClientPlayNetworking.send(HandcuffLockpickC2SPacket.open());
    }
}
