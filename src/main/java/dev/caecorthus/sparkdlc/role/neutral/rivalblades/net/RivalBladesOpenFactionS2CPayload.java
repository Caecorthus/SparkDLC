/*
 * Derived from StarRailExpress RivalBladesOpenFactionS2CPacket at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable S2C contract {@code sparkdlc:rival_blades_open_faction}: opens ({@code openScreen}) or refreshes the pending
 * winner's faction screen with the living counts per side. Registered by {@link RivalBladesNetworking}.
 * 稳定 S2C 契约 {@code sparkdlc:rival_blades_open_faction}：打开（{@code openScreen}）或刷新待选择胜者的阵营界面，附各方存活
 * 人数。由 {@link RivalBladesNetworking} 注册。
 */
public record RivalBladesOpenFactionS2CPayload(int civilianCount, int killerCount, int neutralCount, boolean openScreen)
        implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("rival_blades_open_faction");
    public static final Id<RivalBladesOpenFactionS2CPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, RivalBladesOpenFactionS2CPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, RivalBladesOpenFactionS2CPayload::civilianCount,
            PacketCodecs.VAR_INT, RivalBladesOpenFactionS2CPayload::killerCount,
            PacketCodecs.VAR_INT, RivalBladesOpenFactionS2CPayload::neutralCount,
            PacketCodecs.BOOL, RivalBladesOpenFactionS2CPayload::openScreen,
            RivalBladesOpenFactionS2CPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
