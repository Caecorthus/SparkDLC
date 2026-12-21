package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Client to server: what a cuffed player does about the lock of their own Handcuffs. {@link #OPEN} asks for a new
 * attempt (sneak + use key; {@code session} and {@code tick} unused), {@link #PICK} clicks at the attempt's
 * {@code tick} the screen showed, {@link #CLOSE} gives the attempt up (the screen closed). The server reads the sender,
 * knows whether they are cuffed and judges every click itself ({@link HandcuffLockRules#judgedTick}).
 * 客户端到服务端：被铐玩家对自己手铐的锁所做的操作。{@link #OPEN} 请求开始一次新尝试（潜行 + 使用键；不使用 {@code session} 与
 * {@code tick}），{@link #PICK} 在界面所示的第 {@code tick} 刻点击，{@link #CLOSE} 放弃本次尝试（界面已关闭）。服务端读取发送者，
 * 自行确认其是否被铐，并自行裁决每次点击（{@link HandcuffLockRules#judgedTick}）。
 */
public record HandcuffLockpickC2SPacket(byte action, int session, int tick) implements CustomPayload {
    public static final byte OPEN = 0;
    public static final byte PICK = 1;
    public static final byte CLOSE = 2;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("handcuff_lockpick");
    public static final Id<HandcuffLockpickC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, HandcuffLockpickC2SPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.BYTE, HandcuffLockpickC2SPacket::action,
            PacketCodecs.VAR_INT, HandcuffLockpickC2SPacket::session,
            PacketCodecs.VAR_INT, HandcuffLockpickC2SPacket::tick,
            HandcuffLockpickC2SPacket::new
    );

    public static HandcuffLockpickC2SPacket open() {
        return new HandcuffLockpickC2SPacket(OPEN, 0, 0);
    }

    public static HandcuffLockpickC2SPacket pick(int session, int tick) {
        return new HandcuffLockpickC2SPacket(PICK, session, tick);
    }

    public static HandcuffLockpickC2SPacket close(int session) {
        return new HandcuffLockpickC2SPacket(CLOSE, session, 0);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
