package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: leave the editing session. The editor's changes already saved into the shared draft stay there
 * — the draft is persistent and never discarded on exit — and the editor is returned to where they entered from.
 * 客户端到服务端：离开编辑会话。已保存进共享草稿的修改保留——草稿是持久化的，退出绝不丢弃——编辑者被送回进入时的位置。
 */
public record MapEditCloseC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_close");
    public static final Id<MapEditCloseC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditCloseC2SPacket> CODEC =
            PacketCodec.unit(new MapEditCloseC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
