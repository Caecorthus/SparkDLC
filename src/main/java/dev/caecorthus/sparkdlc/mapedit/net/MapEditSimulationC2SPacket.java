package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Administrator request for the shared editing world's temporary simulation profile. */
public record MapEditSimulationC2SPacket(boolean simulating) implements CustomPayload {
    public static final Id<MapEditSimulationC2SPacket> ID = new Id<>(SparkDLC.id("map_edit_simulation"));
    public static final PacketCodec<RegistryByteBuf, MapEditSimulationC2SPacket> CODEC = PacketCodec.of(
            (packet, buf) -> buf.writeBoolean(packet.simulating()), buf -> new MapEditSimulationC2SPacket(buf.readBoolean()));
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
