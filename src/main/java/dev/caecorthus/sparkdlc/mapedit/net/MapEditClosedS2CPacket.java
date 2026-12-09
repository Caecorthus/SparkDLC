package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/** Terminal result of a close: success releases the client session, failure retains its recoverable work. */
public record MapEditClosedS2CPacket(@Nullable Identifier mapId, boolean success, @Nullable String message) implements CustomPayload {
    public static final Id<MapEditClosedS2CPacket> ID = new Id<>(SparkDLC.id("map_edit_closed"));
    public static final PacketCodec<RegistryByteBuf, MapEditClosedS2CPacket> CODEC =
            PacketCodec.of(MapEditClosedS2CPacket::write, MapEditClosedS2CPacket::read);
    public MapEditClosedS2CPacket {
        if (message != null && message.length() > 1024) message = message.substring(0, 1024);
    }
    @Override public Id<? extends CustomPayload> getId() { return ID; }
    private void write(PacketByteBuf buf) {
        buf.writeBoolean(mapId != null);
        if (mapId != null) buf.writeIdentifier(mapId);
        buf.writeBoolean(success);
        buf.writeBoolean(message != null);
        if (message != null) buf.writeString(message, 1024);
    }
    private static MapEditClosedS2CPacket read(PacketByteBuf buf) {
        Identifier map = buf.readBoolean() ? buf.readIdentifier() : null;
        boolean success = buf.readBoolean();
        return new MapEditClosedS2CPacket(map, success, buf.readBoolean() ? buf.readString(1024) : null);
    }
}
