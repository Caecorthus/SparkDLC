package dev.caecorthus.sparkdlc.role.killer.sackghost;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_sack_ghost_draw}: an empty request sent by the Sack Ghost's ability key to
 * draw a ghost art; the server reads the role, the cooldown and every lock itself ({@link SackGhostService#tryDraw}).
 * Registered by {@link SackGhostFeatureService}. A role skill in {@code config/payload-policy/actions.tsv}, with the
 * row of the other ability-key skills.
 * 稳定 C2S 契约 {@code sparkdlc:use_sack_ghost_draw}：布袋鬼按技能键发送的空请求，用于抽取诡物；职业、冷却与所有锁都由服务端
 * 自己读取（{@link SackGhostService#tryDraw}）。由 {@link SackGhostFeatureService} 注册。在
 * {@code config/payload-policy/actions.tsv} 中归类为职业技能，取值与其他技能键技能相同。
 */
public record UseSackGhostDrawC2SPacket() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SackGhostRules.USE_DRAW_PAYLOAD_ID;
    public static final Id<UseSackGhostDrawC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseSackGhostDrawC2SPacket> CODEC =
            PacketCodec.unit(new UseSackGhostDrawC2SPacket());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
