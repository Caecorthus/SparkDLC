package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Client to server: one page of the editor's goods for the merchant with the network id {@code entityId}, paged as
 * {@link SaveVendingMachineC2SPacket} is. Only a creative-mode operator may send it, and the server checks that again.
 * 客户端到服务端：编辑界面为网络 id 为 {@code entityId} 的商人给出的一页货品，分页方式与 {@link SaveVendingMachineC2SPacket}
 * 相同。只有创造模式管理员可以发送，服务端会再次校验。
 */
public record SaveMerchantC2SPacket(int entityId, int start, int total, List<VendingOffer> page)
        implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("merchant_save");
    public static final Id<SaveMerchantC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, SaveMerchantC2SPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, SaveMerchantC2SPacket::entityId,
            PacketCodecs.VAR_INT, SaveMerchantC2SPacket::start,
            PacketCodecs.VAR_INT, SaveMerchantC2SPacket::total,
            VendingOffer.PAGE_PACKET_CODEC, SaveMerchantC2SPacket::page,
            SaveMerchantC2SPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
