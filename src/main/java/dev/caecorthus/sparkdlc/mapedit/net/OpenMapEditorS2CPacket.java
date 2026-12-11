package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client, empty: the authorization to open the map editor. Sent only to a player who passed the
 * administrator check of {@code /sparkdlc map edit}; the client treats any other source as noise.
 * 服务端到客户端的空包：打开地图编辑器的授权。只发给通过 {@code /sparkdlc map edit} 管理员检查的玩家；客户端把任何其他来源当作噪声。
 */
public record OpenMapEditorS2CPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("open_map_editor");
    public static final Id<OpenMapEditorS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, OpenMapEditorS2CPacket> CODEC =
            PacketCodec.unit(new OpenMapEditorS2CPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
