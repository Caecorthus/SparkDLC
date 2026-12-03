package dev.caecorthus.sparkdlc.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

public record StowawaySkillC2SPacket(boolean whistle) implements CustomPayload {
    public static final Id<StowawaySkillC2SPacket> ID = new Id<>(SparkDLC.id("use_stowaway_skill"));
    public static final PacketCodec<RegistryByteBuf, StowawaySkillC2SPacket> CODEC =
            PacketCodec.tuple(PacketCodecs.BOOL, StowawaySkillC2SPacket::whistle, StowawaySkillC2SPacket::new);

    public static void register() {
        PayloadTypeRegistry.playC2S().register(ID, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ID, (packet, context) -> StowawaySkills.use(context.player(), packet.whistle));
    }

    @Override
    public Id<StowawaySkillC2SPacket> getId() { return ID; }
}
