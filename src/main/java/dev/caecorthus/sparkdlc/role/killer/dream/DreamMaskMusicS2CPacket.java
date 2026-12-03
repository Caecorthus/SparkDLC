package dev.caecorthus.sparkdlc.role.killer.dream;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

public record DreamMaskMusicS2CPacket(boolean playing) implements CustomPayload {
    public static final Id<DreamMaskMusicS2CPacket> ID = new Id<>(SparkDLC.id("dream_mask_music"));
    public static final PacketCodec<RegistryByteBuf, DreamMaskMusicS2CPacket> CODEC =
            PacketCodec.tuple(PacketCodecs.BOOL, DreamMaskMusicS2CPacket::playing, DreamMaskMusicS2CPacket::new);

    public static void register() {
        PayloadTypeRegistry.playS2C().register(ID, CODEC);
    }

    @Override
    public Id<DreamMaskMusicS2CPacket> getId() { return ID; }
}
