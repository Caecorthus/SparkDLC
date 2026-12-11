package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: explicitly publish the shared draft of {@code mapId} as the map's next template. The server
 * validates the merged configuration one final time and refuses with feedback while any problem stands; publishing
 * is atomic in the storage layer and running rounds are never touched.
 * 客户端到服务端：显式把 {@code mapId} 的共享草稿发布为该地图的下一个模板。服务端最后校验一次合并后的配置，存在任何问题时
 * 拒绝并反馈；发布在存储层是原子的，进行中的对局绝不受影响。
 */
public record MapEditPublishC2SPacket(Identifier mapId) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_publish");
    public static final Id<MapEditPublishC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditPublishC2SPacket> CODEC = PacketCodec.tuple(
            Identifier.PACKET_CODEC, MapEditPublishC2SPacket::mapId,
            MapEditPublishC2SPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
