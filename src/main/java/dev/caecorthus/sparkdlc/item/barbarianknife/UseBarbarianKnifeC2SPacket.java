package dev.caecorthus.sparkdlc.item.barbarianknife;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/**
 * The Barbarian Blade's stab: only the aimed entity id; the server validates everything else
 * ({@link BarbarianKnifeService#use}). / 野人利刃的刺击：只携带瞄准的实体 id；其余一切由服务端校验
 * （{@link BarbarianKnifeService#use}）。
 */
public record UseBarbarianKnifeC2SPacket(int targetEntityId) implements CustomPayload {
    public static final Id<UseBarbarianKnifeC2SPacket> ID = new Id<>(SparkDLC.id("barbarian_knife_stab"));
    public static final PacketCodec<RegistryByteBuf, UseBarbarianKnifeC2SPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.INTEGER,
            UseBarbarianKnifeC2SPacket::targetEntityId,
            UseBarbarianKnifeC2SPacket::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
