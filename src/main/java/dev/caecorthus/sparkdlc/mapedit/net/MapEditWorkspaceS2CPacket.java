package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Map-specific shared-save, recovery and cached statistics snapshot. */
public record MapEditWorkspaceS2CPacket(Identifier mapId, NbtCompound info) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_workspace");
    public static final Id<MapEditWorkspaceS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditWorkspaceS2CPacket> CODEC =
            PacketCodec.of(MapEditWorkspaceS2CPacket::write, MapEditWorkspaceS2CPacket::read);

    public MapEditWorkspaceS2CPacket { info = info.copy(); }
    @Override public Id<? extends CustomPayload> getId() { return ID; }
    private void write(PacketByteBuf buf) { buf.writeIdentifier(mapId); buf.writeNbt(info); }
    private static MapEditWorkspaceS2CPacket read(PacketByteBuf buf) {
        Identifier mapId = buf.readIdentifier();
        if (!(buf.readNbt(net.minecraft.nbt.NbtSizeTracker.of(512 * 1024L)) instanceof NbtCompound info))
            throw new IllegalArgumentException("map editor workspace payload missing");
        return new MapEditWorkspaceS2CPacket(mapId, info);
    }
}
