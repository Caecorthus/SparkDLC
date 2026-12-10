package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * Stable S2C contract {@code sparkdlc:decree_impact}: a decree was just issued and the receiver stands in its new
 * domain (the caster included). Sent once per cast and receiver, for the moment itself (flash, sound, the spoken
 * line); the lasting state is {@link DecreeBoundComponent}, never this packet. Registered by
 * {@link DecreeDomainService}.
 * 稳定 S2C 契约 {@code sparkdlc:decree_impact}：一条律令刚被颁布，且接收者身处其新领域内（包括施法者）。每次施放对每名接收者只发送
 * 一次，仅用于那一瞬间（闪光、音效、念白）；持续状态在 {@link DecreeBoundComponent}，从不靠这个包。由 {@link DecreeDomainService} 注册。
 */
public record DecreeImpactS2CPayload(UUID caster, String decreeId) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("decree_impact");
    public static final Id<DecreeImpactS2CPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, DecreeImpactS2CPayload> CODEC = PacketCodec.of(
            (value, buf) -> {
                buf.writeUuid(value.caster);
                buf.writeString(value.decreeId, Decree.MAX_ID_LENGTH);
            },
            buf -> new DecreeImpactS2CPayload(buf.readUuid(), buf.readString(Decree.MAX_ID_LENGTH)));

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
