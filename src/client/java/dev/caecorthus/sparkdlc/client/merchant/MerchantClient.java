package dev.caecorthus.sparkdlc.client.merchant;

import dev.caecorthus.sparkdlc.client.block.vending.VendingMachineClient;
import dev.caecorthus.sparkdlc.net.MerchantViewS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Client half of the merchants: their views open the vending machine's screens. / 商人的客户端部分：其视图打开售货机的界面。 */
public final class MerchantClient {
    private MerchantClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MerchantViewS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> VendingMachineClient.receive(
                        context.client(), payload, new MerchantTarget(payload.entityId()))));
    }
}
