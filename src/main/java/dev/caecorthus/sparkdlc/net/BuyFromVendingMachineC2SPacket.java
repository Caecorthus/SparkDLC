package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Client to server: buy {@code slot} of the vending machine whose lower half is at {@code pos}. {@code expected} is
 * the offer the buyer saw; the server refuses when the machine now sells something else there, so an edit made while
 * the shop was open never charges an unseen price.
 * 客户端到服务端：购买下半部分位于 {@code pos} 的售货机的 {@code slot} 号货位。{@code expected} 是买家看到的商品；
 * 若该货位现在卖的已不是它，服务端拒绝购买，因此商店打开期间的编辑绝不会按买家没看到的价格扣费。
 */
public record BuyFromVendingMachineC2SPacket(BlockPos pos, int slot, VendingOffer expected) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("vending_machine_buy");
    public static final Id<BuyFromVendingMachineC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, BuyFromVendingMachineC2SPacket> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, BuyFromVendingMachineC2SPacket::pos,
            PacketCodecs.VAR_INT, BuyFromVendingMachineC2SPacket::slot,
            VendingOffer.PACKET_CODEC, BuyFromVendingMachineC2SPacket::expected,
            BuyFromVendingMachineC2SPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
