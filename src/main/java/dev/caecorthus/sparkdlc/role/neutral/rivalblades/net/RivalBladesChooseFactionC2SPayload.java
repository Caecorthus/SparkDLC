/*
 * Derived from StarRailExpress RivalBladesChooseFactionC2SPacket at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:rival_blades_choose_faction}: a pending winner's pick on the faction screen, as
 * the {@link Choice} ordinal (1 civilian, 2 killer, 3 neutral; StarRailExpress's codes). {@link Choice#NONE} and unknown
 * codes are refused by the server. Registered by {@link RivalBladesNetworking}.
 * 稳定 C2S 契约 {@code sparkdlc:rival_blades_choose_faction}：待选择的胜者在阵营界面上的选择，即 {@link Choice} 的序号（1 平民、
 * 2 杀手、3 中立；沿用 StarRailExpress 的编码）。{@link Choice#NONE} 与未知编码会被服务端拒绝。由 {@link RivalBladesNetworking}
 * 注册。
 */
public record RivalBladesChooseFactionC2SPayload(Choice choice) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("rival_blades_choose_faction");
    public static final Id<RivalBladesChooseFactionC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, RivalBladesChooseFactionC2SPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT.xmap(Choice::byOrdinal, Choice::ordinal), RivalBladesChooseFactionC2SPayload::choice,
            RivalBladesChooseFactionC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
