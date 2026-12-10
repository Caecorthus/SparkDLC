package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;

import java.util.List;
import java.util.UUID;

/**
 * Server to client: opens the Dissection Bag screen on the corpse entity {@code bodyUuid} with what the corpse holds
 * right now (never empty: an empty corpse is answered on the action bar). Sent only to the player who used the bag.
 * 服务端到客户端：对尸体实体 {@code bodyUuid} 打开解剖袋界面，并带上尸体此刻持有的物品（绝不为空：空尸体在动作栏作答）。
 * 只发给使用解剖袋的玩家本人。
 */
public record OpenDissectionBagS2CPacket(UUID bodyUuid, List<ItemStack> stacks) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("open_dissection_bag");
    public static final Id<OpenDissectionBagS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, OpenDissectionBagS2CPacket> CODEC = PacketCodec.tuple(
            Uuids.PACKET_CODEC, OpenDissectionBagS2CPacket::bodyUuid,
            ItemStack.PACKET_CODEC.collect(PacketCodecs.toList()), OpenDissectionBagS2CPacket::stacks,
            OpenDissectionBagS2CPacket::new
    );

    public OpenDissectionBagS2CPacket {
        stacks = List.copyOf(stacks);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
