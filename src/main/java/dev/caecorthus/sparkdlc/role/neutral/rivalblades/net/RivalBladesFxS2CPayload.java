/*
 * Derived from StarRailExpress RivalBladeFxS2CPacket at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;

/**
 * Stable S2C contract {@code sparkdlc:rival_blades_fx}: screen-level feedback of the duel ({@code event} one of the
 * {@code EVENT_*} codes): hit / hurt / parry / shield-break shake and flash, the victory overlay and fireworks, the
 * opening cue. {@code strength} scales the effect; {@code arg} carries a colour (VICTORY: the winner's side colour) or a
 * length in ticks (INTRO_CUE). Registered by {@link RivalBladesNetworking}.
 * 稳定 S2C 契约 {@code sparkdlc:rival_blades_fx}：决斗的屏幕级反馈（{@code event} 为 {@code EVENT_*} 编码之一）：命中 / 受伤 /
 * 格挡 / 破盾的震动与闪屏、胜利画面与礼花、开场提示。{@code strength} 决定强度；{@code arg} 携带颜色（VICTORY：胜者阵营方颜色）
 * 或刻数（INTRO_CUE）。由 {@link RivalBladesNetworking} 注册。
 */
public record RivalBladesFxS2CPayload(int event, UUID actor, Vec3d origin, Vec3d dir, float strength, int arg)
        implements CustomPayload {
    public static final int EVENT_HIT = 0;
    public static final int EVENT_HURT = 1;
    public static final int EVENT_PARRY = 2;
    public static final int EVENT_SHIELD_BREAK = 3;
    public static final int EVENT_VICTORY = 4;
    public static final int EVENT_WINNER_FIREWORK = 5;
    public static final int EVENT_INTRO_CUE = 6;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("rival_blades_fx");
    public static final Id<RivalBladesFxS2CPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, RivalBladesFxS2CPayload> CODEC = PacketCodec.of(
            RivalBladesFxS2CPayload::write, RivalBladesFxS2CPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(event);
        buf.writeUuid(actor);
        RivalBladesCombatFxS2CPayload.writeVec(buf, origin);
        RivalBladesCombatFxS2CPayload.writeVec(buf, dir);
        buf.writeFloat(strength);
        buf.writeInt(arg);
    }

    private static RivalBladesFxS2CPayload read(RegistryByteBuf buf) {
        return new RivalBladesFxS2CPayload(buf.readVarInt(), buf.readUuid(), RivalBladesCombatFxS2CPayload.readVec(buf),
                RivalBladesCombatFxS2CPayload.readVec(buf), buf.readFloat(), buf.readInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
