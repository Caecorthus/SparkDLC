package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * The wearer's server clock. Keep the published packet layout; the old pin fields are unused.
 * 佩戴者的服务端计时。保留已发布的数据包格式，不再使用原来的弹子字段。
 */
public record HandcuffLockpickS2CPacket(int session, byte status, int pin, int strikes, int elapsed, int speed,
                                        int target, int width, boolean lastPickSet) implements CustomPayload {
    public static final byte CLOCK = 4;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("handcuff_lockpick_state");
    public static final Id<HandcuffLockpickS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, HandcuffLockpickS2CPacket> CODEC = PacketCodec.of(
            HandcuffLockpickS2CPacket::write, HandcuffLockpickS2CPacket::read
    );

    static HandcuffLockpickS2CPacket clock(int elapsed) {
        return new HandcuffLockpickS2CPacket(0, CLOCK, 0, 0, elapsed, 0, 0, 0, false);
    }

    private static HandcuffLockpickS2CPacket read(RegistryByteBuf buf) {
        return new HandcuffLockpickS2CPacket(buf.readVarInt(), buf.readByte(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
    }

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(session);
        buf.writeByte(status);
        buf.writeVarInt(pin);
        buf.writeVarInt(strikes);
        buf.writeVarInt(elapsed);
        buf.writeVarInt(speed);
        buf.writeVarInt(target);
        buf.writeVarInt(width);
        buf.writeBoolean(lastPickSet);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
