package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * The sender votes to leave the surface world. It carries nothing: the server knows who sent it and whether that
 * player may vote ({@link RainVillagePhaseService#vote}).
 * 发送者投票离开表世界。不携带任何内容：谁发送的、能否投票都由服务端判断（{@link RainVillagePhaseService#vote}）。
 */
public record RainVillageSkipVoteC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("rain_village_skip_vote");
    public static final Id<RainVillageSkipVoteC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, RainVillageSkipVoteC2SPacket> CODEC =
            PacketCodec.unit(new RainVillageSkipVoteC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
