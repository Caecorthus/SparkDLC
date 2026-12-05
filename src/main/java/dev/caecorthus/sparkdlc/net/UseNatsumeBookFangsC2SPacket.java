package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * 夏目安安's Book Fangs (second skill key); empty: the server takes the line from her own position and facing.
 * 夏目安安的书页尖牙（第二技能键）；空负载：服务端按她自身的位置与朝向决定直线。
 */
public record UseNatsumeBookFangsC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("use_natsume_book_fangs");
    public static final Id<UseNatsumeBookFangsC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseNatsumeBookFangsC2SPacket> CODEC =
            PacketCodec.unit(new UseNatsumeBookFangsC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
