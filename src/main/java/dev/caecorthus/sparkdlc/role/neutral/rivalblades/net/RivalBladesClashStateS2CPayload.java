/*
 * Derived from StarRailExpress RivalBladeClashStateS2CPacket at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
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
 * Stable S2C contract {@code sparkdlc:rival_blades_clash_state}: the clash HUD of one duellist, sent every tick of a
 * clash and once inactive when it ends. {@code gauge} is from the receiver's view (positive favours the receiver),
 * {@code expectedInput} is the receiver's next correct press ({@code RivalBladesRules.CLASH_INPUT_A/B}),
 * {@code mySide} the receiver's side. Registered by {@link RivalBladesNetworking}.
 * 稳定 S2C 契约 {@code sparkdlc:rival_blades_clash_state}：一名决斗者的拼刀 HUD，拼刀期间每刻发送，结束时发送一次非激活状态。
 * {@code gauge} 以接收者视角（正值有利于接收者），{@code expectedInput} 为接收者下一次正确按键，{@code mySide} 为接收者的阵营方。
 * 由 {@link RivalBladesNetworking} 注册。
 */
public record RivalBladesClashStateS2CPayload(boolean active, int gauge, int remainingTicks, int maxTicks,
                                              int expectedInput, int streak, String opponentName, int mySide)
        implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("rival_blades_clash_state");
    public static final Id<RivalBladesClashStateS2CPayload> ID = new Id<>(PAYLOAD_ID);
    /** Opponent names are player names (at most 16 characters); a little slack. / 对手名为玩家名，留少量余量。 */
    private static final int MAX_NAME_LENGTH = 64;
    public static final PacketCodec<RegistryByteBuf, RivalBladesClashStateS2CPayload> CODEC = PacketCodec.of(
            RivalBladesClashStateS2CPayload::write, RivalBladesClashStateS2CPayload::read);

    /** The inactive packet that ends the clash HUD. / 结束拼刀 HUD 的非激活数据包。 */
    public static RivalBladesClashStateS2CPayload inactive() {
        return new RivalBladesClashStateS2CPayload(false, 0, 0, 0, 0, 0, "", 0);
    }

    private void write(RegistryByteBuf buf) {
        buf.writeBoolean(active);
        buf.writeVarInt(gauge);
        buf.writeVarInt(remainingTicks);
        buf.writeVarInt(maxTicks);
        buf.writeVarInt(expectedInput);
        buf.writeVarInt(streak);
        buf.writeString(opponentName, MAX_NAME_LENGTH);
        buf.writeVarInt(mySide);
    }

    private static RivalBladesClashStateS2CPayload read(RegistryByteBuf buf) {
        return new RivalBladesClashStateS2CPayload(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readString(MAX_NAME_LENGTH), buf.readVarInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
