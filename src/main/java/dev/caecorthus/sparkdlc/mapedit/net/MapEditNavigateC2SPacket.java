package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Requests a move to an authoritative configured point, never to client-provided coordinates. */
public record MapEditNavigateC2SPacket(Identifier mapId, long revision, int kind, int roomIndex, int spawnIndex)
        implements CustomPayload {
    public static final int SPAWN = 0, SPECTATOR = 1, ROOM = 2, STRUCTURE = 3;
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_navigate");
    public static final Id<MapEditNavigateC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditNavigateC2SPacket> CODEC =
            PacketCodec.of(MapEditNavigateC2SPacket::write, MapEditNavigateC2SPacket::read);
    public MapEditNavigateC2SPacket {
        if (kind < SPAWN || kind > STRUCTURE || roomIndex < -1 || roomIndex > 4095 || spawnIndex < -1 || spawnIndex > 4095)
            throw new IllegalArgumentException("Invalid configured map point");
    }
    @Override public Id<? extends CustomPayload> getId() { return ID; }
    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(mapId); buf.writeLong(revision); buf.writeVarInt(kind);
        buf.writeVarInt(roomIndex); buf.writeVarInt(spawnIndex);
    }
    private static MapEditNavigateC2SPacket read(PacketByteBuf buf) {
        return new MapEditNavigateC2SPacket(buf.readIdentifier(), buf.readLong(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt());
    }
}
