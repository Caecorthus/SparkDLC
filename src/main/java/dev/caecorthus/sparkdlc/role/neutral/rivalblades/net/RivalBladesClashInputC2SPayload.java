/*
 * Derived from StarRailExpress RivalBladeClashInputC2SPacket at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:rival_blades_clash_input}: one press during a blade clash, {@code input}
 * {@link RivalBladesRules#CLASH_INPUT_A} (left click) or {@link RivalBladesRules#CLASH_INPUT_B} (right click). The
 * client sends it instead of the vanilla attack / use while its owner is in a clash; the server rate-limits it and judges
 * it against the clash it holds. Registered by {@link RivalBladesNetworking}.
 * 稳定 C2S 契约 {@code sparkdlc:rival_blades_clash_input}：拼刀中的一次按键，{@code input} 为 A（左键）或 B（右键）。本人处于
 * 拼刀时客户端以它代替原版攻击 / 使用；服务端限速，并按其持有的拼刀判定。由 {@link RivalBladesNetworking} 注册。
 */
public record RivalBladesClashInputC2SPayload(int input) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("rival_blades_clash_input");
    public static final Id<RivalBladesClashInputC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, RivalBladesClashInputC2SPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, RivalBladesClashInputC2SPayload::input,
            RivalBladesClashInputC2SPayload::new);

    public boolean valid() {
        return input == RivalBladesRules.CLASH_INPUT_A || input == RivalBladesRules.CLASH_INPUT_B;
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
