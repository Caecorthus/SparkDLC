/*
 * Derived from StarRailExpress RivalBladeCombatFxS2CPacket at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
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
 * Stable S2C contract {@code sparkdlc:rival_blades_combat_fx}: one combat effect of a duellist ({@code actor}) for the
 * players near {@code origin}: slash particles, the actor's swing / roll animation and a camera shake of
 * {@code shake} (0 = none). {@code fxType} is one of the {@code FX_*} codes, {@code color} an RGB tint, {@code dir} the
 * swing / roll direction. Registered by {@link RivalBladesNetworking}.
 * 稳定 S2C 契约 {@code sparkdlc:rival_blades_combat_fx}：发给 {@code origin} 附近玩家的一名决斗者（{@code actor}）的一次战斗
 * 特效：刀光粒子、该决斗者的挥刀 / 翻滚动画，以及强度为 {@code shake} 的镜头震动（0 为无）。{@code fxType} 为 {@code FX_*} 编码之一，
 * {@code color} 为 RGB 色调，{@code dir} 为挥刀 / 翻滚方向。由 {@link RivalBladesNetworking} 注册。
 */
public record RivalBladesCombatFxS2CPayload(UUID actor, int fxType, int color, Vec3d origin, Vec3d dir, float shake)
        implements CustomPayload {
    public static final int FX_SWEEP = 0;
    public static final int FX_UP_SLASH = 1;
    public static final int FX_THRUST = 2;
    public static final int FX_CLEAVE = 3;
    public static final int FX_HEAVY = 4;
    public static final int FX_DODGE = 5;
    public static final int FX_PARRY = 6;
    public static final int FX_CLASH_SPARK = 7;
    public static final int FX_CLASH_FINISH = 8;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("rival_blades_combat_fx");
    public static final Id<RivalBladesCombatFxS2CPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, RivalBladesCombatFxS2CPayload> CODEC = PacketCodec.of(
            RivalBladesCombatFxS2CPayload::write, RivalBladesCombatFxS2CPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeUuid(actor);
        buf.writeVarInt(fxType);
        buf.writeInt(color);
        writeVec(buf, origin);
        writeVec(buf, dir);
        buf.writeFloat(shake);
    }

    private static RivalBladesCombatFxS2CPayload read(RegistryByteBuf buf) {
        return new RivalBladesCombatFxS2CPayload(buf.readUuid(), buf.readVarInt(), buf.readInt(), readVec(buf),
                readVec(buf), buf.readFloat());
    }

    static void writeVec(RegistryByteBuf buf, Vec3d vec) {
        buf.writeDouble(vec.x);
        buf.writeDouble(vec.y);
        buf.writeDouble(vec.z);
    }

    static Vec3d readVec(RegistryByteBuf buf) {
        return new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
