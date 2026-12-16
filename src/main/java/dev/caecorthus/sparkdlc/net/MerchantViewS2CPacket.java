package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.block.vending.VendingView;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Optional;

/**
 * Server to client: what the merchant with the network id {@code entityId} sells. Everything else is as in
 * {@link VendingMachineViewS2CPacket}; a merchant's goods reach the client only through this packet.
 * 服务端到客户端：网络 id 为 {@code entityId} 的商人出售什么。其余与 {@link VendingMachineViewS2CPacket} 相同；商人的货品只通过
 * 这个数据包到达客户端。
 */
public record MerchantViewS2CPacket(int entityId, VendingMachineViewS2CPacket.Mode mode, List<VendingOffer> offers,
                                    List<Integer> balances, Optional<Text> notice)
        implements CustomPayload, VendingView {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("merchant_view");
    public static final Id<MerchantViewS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MerchantViewS2CPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, MerchantViewS2CPacket::entityId,
            VendingMachineViewS2CPacket.Mode.PACKET_CODEC, MerchantViewS2CPacket::mode,
            VendingOffer.LIST_PACKET_CODEC, MerchantViewS2CPacket::offers,
            PacketCodecs.VAR_INT.collect(PacketCodecs.toList(VendingCurrency.values().length)),
            MerchantViewS2CPacket::balances,
            TextCodecs.OPTIONAL_PACKET_CODEC, MerchantViewS2CPacket::notice,
            MerchantViewS2CPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
