package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/**
 * C2S intent {@code sparkdlc:fire_m1903a4} (owner 2026-12-05: the M1903A4 fires on left click, right click only
 * raises its scope): {@code yaw, pitch:float}, the crosshair at press time (the attack key is handled before that
 * tick's rotation packet). The server uses it only as the shot direction and re-validates everything else
 * ({@code M1903A4FireService}). Decoding is tolerant, like {@code FireUsecRifleC2SPacket}: a payload without aim
 * decodes to NaN and the server fires along its own rotation instead of disconnecting.
 * C2S 意图 {@code sparkdlc:fire_m1903a4}（所有者 2026-12-05：M1903A4 改为左键开火，右键只负责举镜）：按下瞬间的准星朝向
 * {@code yaw, pitch:float}（攻击键先于该刻的朝向数据包处理）。服务端只将其用作射击方向，其余全部复核
 * （{@code M1903A4FireService}）。解码是宽容的，与 {@code FireUsecRifleC2SPacket} 相同：不带朝向的载荷解码为 NaN，
 * 服务端沿自身朝向开火而不断开连接。
 */
public record M1903A4FireC2SPayload(float yaw, float pitch) implements CustomPayload {
    public static final Id<M1903A4FireC2SPayload> ID = new Id<>(SparkDLC.id("fire_m1903a4"));
    public static final PacketCodec<RegistryByteBuf, M1903A4FireC2SPayload> CODEC =
            PacketCodec.of(M1903A4FireC2SPayload::write, M1903A4FireC2SPayload::read);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    /** Both angles are finite, so the payload carries an aim. / 两个角度均为有限值，即载荷带有朝向。 */
    public boolean hasAim() {
        return Float.isFinite(yaw) && Float.isFinite(pitch);
    }

    public void write(PacketByteBuf buf) {
        buf.writeFloat(yaw);
        buf.writeFloat(pitch);
    }

    public static M1903A4FireC2SPayload read(PacketByteBuf buf) {
        if (buf.readableBytes() >= 2 * Float.BYTES) {
            return new M1903A4FireC2SPayload(buf.readFloat(), buf.readFloat());
        }
        // Drain a malformed tail so the outer decoder does not reject leftover bytes.
        // 丢弃残缺尾部，避免外层解码器因剩余字节而断开连接。
        buf.skipBytes(buf.readableBytes());
        return new M1903A4FireC2SPayload(Float.NaN, Float.NaN);
    }
}
