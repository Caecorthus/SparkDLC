package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Repair requests address server-owned groups and positions, never arbitrary client coordinates. */
public record MapEditRepairC2SPacket(Identifier mapId, String baseRevision, int action, int group, int index,
                                    String blockId, boolean confirmed, long requestId) implements CustomPayload {
    public static final int QUERY = 0, LOCATE = 1, REPLACE_ONE = 2, REPLACE_ALL = 3, IGNORE_ONE = 4, IGNORE_ALL = 5;
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_repair");
    public static final Id<MapEditRepairC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditRepairC2SPacket> CODEC =
            PacketCodec.of(MapEditRepairC2SPacket::write, MapEditRepairC2SPacket::read);

    public MapEditRepairC2SPacket {
        if (baseRevision == null || baseRevision.length() > 128 || blockId == null || blockId.length() > 256
                || action < QUERY || action > IGNORE_ALL || group < -1 || group >= 4096
                || index < -1 || index >= 1_048_576 || requestId < 0) {
            throw new IllegalArgumentException("Invalid map repair request");
        }
    }

    @Override public Id<? extends CustomPayload> getId() { return ID; }

    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(mapId); buf.writeString(baseRevision, 128); buf.writeVarInt(action);
        buf.writeVarInt(group); buf.writeVarInt(index); buf.writeString(blockId, 256);
        buf.writeBoolean(confirmed); buf.writeVarLong(requestId);
    }

    private static MapEditRepairC2SPacket read(PacketByteBuf buf) {
        return new MapEditRepairC2SPacket(buf.readIdentifier(), buf.readString(128), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readString(256), buf.readBoolean(), buf.readVarLong());
    }
}
