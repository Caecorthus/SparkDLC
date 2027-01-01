package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Requests shared workspace statistics or resolves a recovery snapshot. */
public record MapEditWorkspaceActionC2SPacket(Identifier mapId, int action) implements CustomPayload {
    public static final int STATS = 0, RECOVER = 1, DELETE_RECOVERY = 2, RESET_PUBLISHED = 3;
    public static final int ROLL_STRUCTURES = 4, RESET_STRUCTURES = 5;
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_workspace_action");
    public static final Id<MapEditWorkspaceActionC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditWorkspaceActionC2SPacket> CODEC = PacketCodec.tuple(
            Identifier.PACKET_CODEC, MapEditWorkspaceActionC2SPacket::mapId,
            net.minecraft.network.codec.PacketCodecs.VAR_INT, MapEditWorkspaceActionC2SPacket::action,
            MapEditWorkspaceActionC2SPacket::new);
    public MapEditWorkspaceActionC2SPacket {
        if (action < STATS || action > RESET_STRUCTURES) throw new IllegalArgumentException("invalid map workspace action");
    }
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
