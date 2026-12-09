package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Server result for a personal shared-draft discard request. */
public record MapEditDiscardResultS2CPacket(Identifier mapId, int reverted, int skipped) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_discard_result");
    public static final Id<MapEditDiscardResultS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditDiscardResultS2CPacket> CODEC =
            PacketCodec.of(MapEditDiscardResultS2CPacket::write, MapEditDiscardResultS2CPacket::read);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(mapId);
        buf.writeVarInt(Math.max(0, reverted));
        buf.writeVarInt(Math.max(0, skipped));
    }

    private static MapEditDiscardResultS2CPacket read(PacketByteBuf buf) {
        return new MapEditDiscardResultS2CPacket(buf.readIdentifier(), buf.readVarInt(), buf.readVarInt());
    }
}
