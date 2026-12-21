package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to the cuffed player: the state of their lock-picking attempt {@code session}. Sent when the attempt opens,
 * after every click and when it ends, and as {@link #CLOCK} every {@code HandcuffLockpickService.CLOCK_SYNC_TICKS};
 * in between the screen moves the pick by itself from {@code elapsed} with {@link HandcuffLockRules#position}. While
 * {@link #PLAYING}, {@code speed}, {@code target} and {@code width} are those of pin {@code pin} (0-based, the pin
 * being picked); {@code strikes} are the misses in a row so far and {@code lastPickSet} says whether the click this
 * packet answers set a pin; a {@code PLAYING} answer with the pin and the strikes unchanged judged no click (a second
 * click in one server tick). {@link #CLOCK} only carries {@code elapsed} of the running attempt. A packet with any
 * other status ends the attempt: {@link #SOLVED} (the cuffs broke), {@link #FAILED} (three misses) or {@link #CLOSED}
 * (the cuffs are gone or the attempt was given up).
 * 服务端发给被铐玩家：其第 {@code session} 次开锁尝试的状态。在尝试开始时、每次点击后以及结束时发送，并每隔
 * {@code HandcuffLockpickService.CLOCK_SYNC_TICKS} 刻以 {@link #CLOCK} 发送一次；其间界面依据 {@code elapsed} 用
 * {@link HandcuffLockRules#position} 自行推算拨片位置。{@link #PLAYING} 时，{@code speed}、{@code target}、{@code width} 属于第
 * {@code pin} 个弹子（从 0 起，当前正在拨的那个）；{@code strikes} 是至今连续失误的次数，{@code lastPickSet} 表示本包所回应的那次
 * 点击是否定下了一个弹子；弹子与失误都未变的 {@code PLAYING} 答复没有裁决任何点击（同一服务端刻里的第二次点击）。{@link #CLOCK}
 * 只携带进行中尝试的 {@code elapsed}。其他状态都表示尝试结束：{@link #SOLVED}（手铐崩开）、{@link #FAILED}（三次失误）或
 * {@link #CLOSED}（手铐已不在，或尝试被放弃）。
 */
public record HandcuffLockpickS2CPacket(int session, byte status, int pin, int strikes, int elapsed, int speed,
                                        int target, int width, boolean lastPickSet) implements CustomPayload {
    public static final byte PLAYING = 0;
    public static final byte SOLVED = 1;
    public static final byte FAILED = 2;
    public static final byte CLOSED = 3;
    public static final byte CLOCK = 4;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("handcuff_lockpick_state");
    public static final Id<HandcuffLockpickS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, HandcuffLockpickS2CPacket> CODEC = PacketCodec.of(
            HandcuffLockpickS2CPacket::write, HandcuffLockpickS2CPacket::read
    );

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
