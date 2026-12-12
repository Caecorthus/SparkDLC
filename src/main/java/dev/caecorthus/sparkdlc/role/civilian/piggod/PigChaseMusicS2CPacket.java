package dev.caecorthus.sparkdlc.role.civilian.piggod;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Zero stops only this caster's music. / 余时为零时只停掉这名追杀者的音乐。 */
public record PigChaseMusicS2CPacket(int casterId, int remainingTicks) implements CustomPayload {
    public static final Id<PigChaseMusicS2CPacket> ID = new Id<>(SparkDLC.id("pig_chase_music"));
    public static final PacketCodec<RegistryByteBuf, PigChaseMusicS2CPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, PigChaseMusicS2CPacket::casterId,
            PacketCodecs.VAR_INT, PigChaseMusicS2CPacket::remainingTicks,
            PigChaseMusicS2CPacket::new);

    public static void register() {
        PayloadTypeRegistry.playS2C().register(ID, CODEC);
    }

    @Override
    public Id<PigChaseMusicS2CPacket> getId() {
        return ID;
    }
}
