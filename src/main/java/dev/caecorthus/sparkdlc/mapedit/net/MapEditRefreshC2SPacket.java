package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server, empty: send the map list again (and the editing state of the sender's open session, when one
 * exists). The editor screen asks once when it opens and the server pushes unprompted whenever membership changes,
 * so this is only a recovery path.
 * 客户端到服务端的空包：重新发送地图列表（以及发送者已打开会话的编辑状态，如果存在）。编辑界面打开时询问一次，
 * 此后成员变化时服务端会主动推送，因此这只是恢复手段。
 */
public record MapEditRefreshC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_refresh");
    public static final Id<MapEditRefreshC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditRefreshC2SPacket> CODEC =
            PacketCodec.unit(new MapEditRefreshC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
