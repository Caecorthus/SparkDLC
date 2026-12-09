package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: open (or join) the shared editing session of {@code mapId}. The server checks the sender again
 * — administrator permission, the map known to the registry — and answers with the full state; on success it also
 * moves the editor into the editing copy once the copy reports ready.
 * 客户端到服务端：打开（或加入）{@code mapId} 的共享编辑会话。服务端重新校验发送者——管理员权限、地图在注册表中——
 * 并以完整状态应答；成功后还会在副本报告就绪时把编辑者送入编辑副本。
 */
public record MapEditOpenC2SPacket(Identifier mapId) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_open");
    public static final Id<MapEditOpenC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditOpenC2SPacket> CODEC = PacketCodec.tuple(
            Identifier.PACKET_CODEC, MapEditOpenC2SPacket::mapId,
            MapEditOpenC2SPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
