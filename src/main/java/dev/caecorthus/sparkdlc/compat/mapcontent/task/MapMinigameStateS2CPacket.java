package dev.caecorthus.sparkdlc.compat.mapcontent.task;

import java.util.UUID;
import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

public record MapMinigameStateS2CPacket(UUID session, BlockPos pos, int sequence, NbtCompound state) implements CustomPayload {
    public static final Id<MapMinigameStateS2CPacket> ID = new Id<>(SparkDLC.id("map_minigame_state"));
    public static final PacketCodec<RegistryByteBuf, MapMinigameStateS2CPacket> CODEC = PacketCodec.of(
            (value, buf) -> { buf.writeUuid(value.session); buf.writeBlockPos(value.pos); buf.writeVarInt(value.sequence); buf.writeNbt(value.state); },
            buf -> new MapMinigameStateS2CPacket(buf.readUuid(), buf.readBlockPos(), buf.readVarInt(), (NbtCompound) buf.readNbt(NbtSizeTracker.of(65536))));
    public MapMinigameStateS2CPacket { if (state == null) throw new IllegalArgumentException("Missing task state"); state = state.copy(); pos = pos.toImmutable(); }
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
