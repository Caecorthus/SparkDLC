package dev.caecorthus.sparkdlc.role.killer.sackghost;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.Arrays;

/**
 * Stable S2C contract {@code sparkdlc:sack_ghost_effect}: one world effect of the Sack Ghost or a ghost art
 * ({@link SackGhostEffect}; StarRailExpress's {@code CustomParticleS2CPayload} for this role). Wire: varint ordinal
 * of the effect, three doubles (origin), varint duration in ticks where 0 cancels a running effect, one byte count of
 * parameters (at most {@link #MAX_PARAMS}), then that many floats. Sent by {@link SackGhostEffects}; the client draws
 * it in {@code client.role.killer.sackghost.fx}.
 * 稳定 S2C 契约 {@code sparkdlc:sack_ghost_effect}：布袋鬼或诡物的一次世界特效（{@link SackGhostEffect}；即 StarRailExpress 为该职业
 * 使用的 {@code CustomParticleS2CPayload}）。线路格式：特效序数（varint）、三个 double（原点）、持续刻数（varint，0 表示取消进行中的
 * 特效）、一个字节的参数个数（至多 {@link #MAX_PARAMS}）以及相应数量的 float。由 {@link SackGhostEffects} 发送；客户端在
 * {@code client.role.killer.sackghost.fx} 中绘制。
 */
public record SackGhostEffectS2CPayload(SackGhostEffect effect, Vec3d origin, int duration, float[] params)
        implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SackGhostRules.EFFECT_PAYLOAD_ID;
    public static final Id<SackGhostEffectS2CPayload> ID = new Id<>(PAYLOAD_ID);
    /** At most this many float parameters travel; more are cut off. / 至多传输这么多个 float 参数；多出的被截断。 */
    public static final int MAX_PARAMS = 8;
    public static final PacketCodec<RegistryByteBuf, SackGhostEffectS2CPayload> CODEC =
            PacketCodec.of(SackGhostEffectS2CPayload::write, SackGhostEffectS2CPayload::read);

    public SackGhostEffectS2CPayload {
        duration = Math.max(0, duration);
        params = params == null ? new float[0] : Arrays.copyOf(params, Math.min(params.length, MAX_PARAMS));
    }

    /** Whether this packet cancels a running effect. / 该数据包是否取消进行中的特效。 */
    public boolean cancels() {
        return duration == 0;
    }

    /** Parameter {@code index}, or {@code fallback} when the sender gave fewer. / 第 index 个参数；不足时返回 fallback。 */
    public float param(int index, float fallback) {
        return index >= 0 && index < params.length ? params[index] : fallback;
    }

    /** Parameter {@code index} read as an entity id, or -1. / 把第 index 个参数读作实体 id；没有则为 -1。 */
    public int entityId(int index) {
        return Math.round(param(index, -1.0F));
    }

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(effect.ordinal());
        buf.writeDouble(origin.x);
        buf.writeDouble(origin.y);
        buf.writeDouble(origin.z);
        buf.writeVarInt(duration);
        buf.writeByte(params.length);
        for (float param : params) {
            buf.writeFloat(param);
        }
    }

    private static SackGhostEffectS2CPayload read(RegistryByteBuf buf) {
        int ordinal = buf.readVarInt();
        SackGhostEffect effect = SackGhostEffect.byOrdinal(ordinal);
        if (effect == null) {
            throw new DecoderException("Unknown Sack Ghost effect ordinal " + ordinal);
        }
        Vec3d origin = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
        int duration = buf.readVarInt();
        int count = buf.readUnsignedByte();
        if (count > MAX_PARAMS) {
            throw new DecoderException("Sack Ghost effect with " + count + " parameters");
        }
        float[] params = new float[count];
        for (int i = 0; i < count; i++) {
            params[i] = buf.readFloat();
        }
        return new SackGhostEffectS2CPayload(effect, origin, duration, params);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    // A record's generated equals compares the array by identity. / record 自动生成的 equals 按引用比较数组。
    @Override
    public boolean equals(Object other) {
        return other instanceof SackGhostEffectS2CPayload that && effect == that.effect && duration == that.duration
                && origin.equals(that.origin) && Arrays.equals(params, that.params);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * (31 * effect.hashCode() + origin.hashCode()) + duration) + Arrays.hashCode(params);
    }
}
