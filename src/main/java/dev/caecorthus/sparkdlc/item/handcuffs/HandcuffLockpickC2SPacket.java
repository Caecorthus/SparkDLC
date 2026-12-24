package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Keep the published layout. Only HOLD and CLOSE affect the sender's cuffs; the old OPEN (0), PICK (1), session
 * and client clock cannot advance an escape.
 * 保留已发布的格式。只有按住和松开能影响发送者的手铐；旧的打开（0）、拨锁（1）、会话号与客户端计时均不能推进挣脱。
 */
public record HandcuffLockpickC2SPacket(byte action, int session, int tick) implements CustomPayload {
    public static final byte CLOSE = 2;
    public static final byte HOLD = 3;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("handcuff_lockpick");
    public static final Id<HandcuffLockpickC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, HandcuffLockpickC2SPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.BYTE, HandcuffLockpickC2SPacket::action,
            PacketCodecs.VAR_INT, HandcuffLockpickC2SPacket::session,
            PacketCodecs.VAR_INT, HandcuffLockpickC2SPacket::tick,
            HandcuffLockpickC2SPacket::new
    );

    public static HandcuffLockpickC2SPacket holding(boolean held) {
        return new HandcuffLockpickC2SPacket(held ? HOLD : CLOSE, 0, 0);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
