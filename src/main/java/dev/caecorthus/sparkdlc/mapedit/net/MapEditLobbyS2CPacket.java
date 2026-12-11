package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the shared overworld's {@code MapVariables} in its flat form, on its own. The lobby editor is
 * independent of any map session — a server without a single match map configures its public ready area with this —
 * so the lobby state does not ride the per-map editing state. Sent on refresh and after every lobby change.
 * 服务端到客户端：独立的共享主世界 {@code MapVariables} 扁平形态。大厅编辑器独立于任何地图会话——一张比赛地图都没有的服务器
 * 用它配置公共准备区——因此大厅状态不搭载在按地图的编辑状态上。刷新时与每次大厅变更后发送。
 */
public record MapEditLobbyS2CPacket(NbtCompound lobbyVariables) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_lobby");
    public static final Id<MapEditLobbyS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditLobbyS2CPacket> CODEC =
            PacketCodec.of(MapEditLobbyS2CPacket::write, MapEditLobbyS2CPacket::read);

    public MapEditLobbyS2CPacket {
        lobbyVariables = lobbyVariables.copy();
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        MapEditNbtCodec.writeNbt(buf, lobbyVariables);
    }

    private static MapEditLobbyS2CPacket read(PacketByteBuf buf) {
        return new MapEditLobbyS2CPacket(MapEditNbtCodec.readNbt(buf));
    }
}
