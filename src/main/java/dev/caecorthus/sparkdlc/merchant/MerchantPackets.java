package dev.caecorthus.sparkdlc.merchant;

import dev.caecorthus.sparkdlc.net.BuyFromMerchantC2SPacket;
import dev.caecorthus.sparkdlc.net.MerchantViewS2CPacket;
import dev.caecorthus.sparkdlc.net.SaveMerchantC2SPacket;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/**
 * The merchants' payloads, registered from {@code net.SparkDlcPackets}: the shop / editor view, a purchase and the
 * editor's save. / 商人的数据包，由 {@code net.SparkDlcPackets} 调用注册：商店 / 编辑视图、购买与编辑保存。
 */
public final class MerchantPackets {
    private MerchantPackets() {
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(MerchantViewS2CPacket.ID, MerchantViewS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BuyFromMerchantC2SPacket.ID, BuyFromMerchantC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveMerchantC2SPacket.ID, SaveMerchantC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BuyFromMerchantC2SPacket.ID,
                (payload, context) -> MerchantService.buy(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(SaveMerchantC2SPacket.ID,
                (payload, context) -> MerchantService.save(context.player(), payload));
    }
}
