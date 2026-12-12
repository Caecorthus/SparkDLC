package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import java.util.UUID;
import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/** A move in a server-owned session; no success flag or reward amount is accepted. */
public record MapMinigameActionC2SPacket(UUID session, BlockPos pos, int sequence, String action, int first, int second) implements CustomPayload {
    public static final Id<MapMinigameActionC2SPacket> ID = new Id<>(SparkDLC.id("map_minigame_action"));
    public static final PacketCodec<RegistryByteBuf, MapMinigameActionC2SPacket> CODEC = PacketCodec.of(
            (value, buf) -> { buf.writeUuid(value.session); buf.writeBlockPos(value.pos); buf.writeVarInt(value.sequence);
                buf.writeString(value.action, 16); buf.writeVarInt(value.first); buf.writeVarInt(value.second); },
            buf -> new MapMinigameActionC2SPacket(buf.readUuid(), buf.readBlockPos(), buf.readVarInt(), buf.readString(16), buf.readVarInt(), buf.readVarInt()));
    public MapMinigameActionC2SPacket {
        if (sequence < 0 || sequence > 100_000 || action == null || action.length() > 16 || first < -1 || first > 1000 || second < -1 || second > 1000)
            throw new IllegalArgumentException("Invalid task interaction");
        pos = pos.toImmutable();
    }
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
