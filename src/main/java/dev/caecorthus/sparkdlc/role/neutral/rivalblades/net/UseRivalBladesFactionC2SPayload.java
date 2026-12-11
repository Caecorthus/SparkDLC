/*
 * Derived from StarRailExpress RivalBladesRole (the rival_blades_choose_faction skill) at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_rival_blades_faction}: a pending winner reopens the faction screen with Role Skill 2. An empty request; the server reads the sender's duel state,
 * every lock and the cooldown itself. Registered by {@link RivalBladesNetworking}; classified in
 * {@code config/payload-policy/actions.tsv}.
 * 稳定 C2S 契约 {@code sparkdlc:use_rival_blades_faction}：待选择的胜者用职业技能 2 重新打开阵营界面。空请求；决斗状态、各种锁与冷却都由服务端自己读取。由
 * {@link RivalBladesNetworking} 注册；在 {@code config/payload-policy/actions.tsv} 中归类。
 */
public record UseRivalBladesFactionC2SPayload() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("use_rival_blades_faction");
    public static final Id<UseRivalBladesFactionC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseRivalBladesFactionC2SPayload> CODEC = PacketCodec.unit(new UseRivalBladesFactionC2SPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
