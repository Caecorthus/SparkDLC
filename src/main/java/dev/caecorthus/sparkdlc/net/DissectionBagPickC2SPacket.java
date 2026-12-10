package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;

import java.util.UUID;

/**
 * Client to server: take {@code wanted} from the corpse entity {@code bodyUuid} with the held Dissection Bag.
 * {@code wanted} is the stack the player clicked; the server only uses it to find an equal stack still on the corpse
 * and hands out the corpse's own stack, never this one.
 * 客户端到服务端：用手持的解剖袋从尸体实体 {@code bodyUuid} 上拿走 {@code wanted}。{@code wanted} 是玩家点击的那组物品；
 * 服务端只用它在尸体上找一组仍然相同的物品，给出的是尸体自己的那一组，绝不是这一份。
 */
public record DissectionBagPickC2SPacket(UUID bodyUuid, ItemStack wanted) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("dissection_bag_pick");
    public static final Id<DissectionBagPickC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, DissectionBagPickC2SPacket> CODEC = PacketCodec.tuple(
            Uuids.PACKET_CODEC, DissectionBagPickC2SPacket::bodyUuid,
            ItemStack.PACKET_CODEC, DissectionBagPickC2SPacket::wanted,
            DissectionBagPickC2SPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
