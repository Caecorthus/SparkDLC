package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** A room door edit against one saved room configuration revision and one editing copy. */
public record MapEditRoomDoorC2SPacket(Identifier mapId, Identifier worldId, long revision, int roomIndex,
                                      BlockPos hit, boolean bind) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_room_door");
    public static final Id<MapEditRoomDoorC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditRoomDoorC2SPacket> CODEC = PacketCodec.of(
            (packet, buf) -> {
                buf.writeIdentifier(packet.mapId());
                buf.writeIdentifier(packet.worldId());
                buf.writeLong(packet.revision());
                buf.writeVarInt(packet.roomIndex());
                buf.writeBlockPos(packet.hit());
                buf.writeBoolean(packet.bind());
            }, buf -> new MapEditRoomDoorC2SPacket(buf.readIdentifier(), buf.readIdentifier(), buf.readLong(),
                    buf.readVarInt(), buf.readBlockPos(), buf.readBoolean()));

    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
