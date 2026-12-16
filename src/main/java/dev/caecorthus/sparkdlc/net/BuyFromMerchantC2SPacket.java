package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: buy {@code slot} of the merchant with the network id {@code entityId}; {@code expected} is the
 * offer the buyer saw (see {@link BuyFromVendingMachineC2SPacket}).
 * 客户端到服务端：购买网络 id 为 {@code entityId} 的商人的 {@code slot} 号货位；{@code expected} 是买家看到的商品
 * （见 {@link BuyFromVendingMachineC2SPacket}）。
 */
public record BuyFromMerchantC2SPacket(int entityId, int slot, VendingOffer expected) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("merchant_buy");
    public static final Id<BuyFromMerchantC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, BuyFromMerchantC2SPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, BuyFromMerchantC2SPacket::entityId,
            PacketCodecs.VAR_INT, BuyFromMerchantC2SPacket::slot,
            VendingOffer.PACKET_CODEC, BuyFromMerchantC2SPacket::expected,
            BuyFromMerchantC2SPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
