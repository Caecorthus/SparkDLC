package dev.caecorthus.sparkdlc.client.item.dissectionbag;

import dev.caecorthus.sparkdlc.net.OpenDissectionBagS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * Client half of the 解剖袋 Dissection Bag: the receiver of the corpse view, which opens {@link DissectionBagScreen}
 * (or replaces one that is open, when the server shows the corpse again after a stale pick). Receivers are kept per
 * payload id, so where the start-up calls this has no order to keep. Never reads the holder's role.
 * 解剖袋的客户端部分：尸体视图的接收器，打开 {@link DissectionBagScreen}（服务端在一次过期的拿取后重新展示尸体时，替换已打开
 * 的界面）。接收器按数据包 id 保存，因此启动流程在何处调用它没有需要保持的顺序。从不读取持有者的职业。
 */
public final class DissectionBagClient {
    private DissectionBagClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(OpenDissectionBagS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new DissectionBagScreen(payload))));
    }
}
