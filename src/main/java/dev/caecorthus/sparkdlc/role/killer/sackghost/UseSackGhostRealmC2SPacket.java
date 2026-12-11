package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_sack_ghost_realm}: an empty request sent by the Sack Ghost's Role Skill 2
 * key to open the realm; the server reads the role, the stage, the cooldown and every lock itself
 * ({@link SackGhostRealmService#tryOpen}). Registered by {@link SackGhostFeatureService}. A role skill in
 * {@code config/payload-policy/actions.tsv}.
 * 稳定 C2S 契约 {@code sparkdlc:use_sack_ghost_realm}：布袋鬼按职业技能 2 键发送的空请求，用于开启里世界；职业、阶段、冷却与所有锁
 * 都由服务端自己读取（{@link SackGhostRealmService#tryOpen}）。由 {@link SackGhostFeatureService} 注册。在
 * {@code config/payload-policy/actions.tsv} 中归类为职业技能。
 */
public record UseSackGhostRealmC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SackGhostRules.USE_REALM_PAYLOAD_ID;
    public static final Id<UseSackGhostRealmC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseSackGhostRealmC2SPacket> CODEC =
            PacketCodec.unit(new UseSackGhostRealmC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
