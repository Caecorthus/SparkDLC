/*
 * Derived from StarRailExpress RivalBladesRole (the rival_blades_dodge skill) at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_rival_blades_dodge}: the dodge (闪避, tier I) on the shared ability key G while DUELING. An empty request; the server reads the sender's duel state,
 * every lock and the cooldown itself. Registered by {@link RivalBladesNetworking}; classified in
 * {@code config/payload-policy/actions.tsv}.
 * 稳定 C2S 契约 {@code sparkdlc:use_rival_blades_dodge}：决斗中共享技能键 G 上的闪避（阶位 I）。空请求；决斗状态、各种锁与冷却都由服务端自己读取。由
 * {@link RivalBladesNetworking} 注册；在 {@code config/payload-policy/actions.tsv} 中归类。
 */
public record UseRivalBladesDodgeC2SPayload() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("use_rival_blades_dodge");
    public static final Id<UseRivalBladesDodgeC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseRivalBladesDodgeC2SPayload> CODEC = PacketCodec.unit(new UseRivalBladesDodgeC2SPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
