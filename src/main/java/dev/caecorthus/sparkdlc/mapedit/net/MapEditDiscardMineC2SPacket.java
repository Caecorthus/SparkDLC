package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Client request to discard only this editor's recorded shared-draft changes. */
public record MapEditDiscardMineC2SPacket(Identifier mapId) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_discard");
    public static final Id<MapEditDiscardMineC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditDiscardMineC2SPacket> CODEC = PacketCodec.tuple(
            Identifier.PACKET_CODEC, MapEditDiscardMineC2SPacket::mapId,
            MapEditDiscardMineC2SPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
