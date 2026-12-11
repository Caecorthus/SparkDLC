package dev.caecorthus.sparkdlc.timestop.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * S2C {@code sparkdlc:time_stop_sync}, sent to every player when a time stop starts, when a mover loses its freedom,
 * when it ends, and to a player who joins while one runs. {@code active} false means "no time stop" (the other fields
 * are then empty / zero). {@code movers} are the players who move during the stop; every other living round
 * participant (not a spectator, not in creative) is frozen, which each client decides from its own view of the round,
 * as the server does. {@code remainingTicks} counts down on the client; {@code totalTicks} is the stop's full length.
 * S2C {@code sparkdlc:time_stop_sync}：时停开始、可行动者失去行动能力、时停结束时发给所有玩家，时停进行中加入的玩家也会收到。
 * {@code active} 为 false 表示“没有时停”（其余字段为空或 0）。{@code movers} 是时停中可以行动的玩家；其余每名存活的对局参与者
 * （非旁观、非创造）都被冻结，客户端与服务端一样按自己看到的对局状态判定。{@code remainingTicks} 由客户端自行倒数；
 * {@code totalTicks} 是本次时停的总时长。
 */
public record TimeStopSyncS2CPayload(boolean active, List<UUID> movers, int remainingTicks, int totalTicks)
        implements CustomPayload {
    /** More movers than this is a malformed packet. / 可行动者多于此数视为畸形数据包。 */
    public static final int MAX_MOVERS = 256;
    public static final Id<TimeStopSyncS2CPayload> ID = new Id<>(SparkDLC.id("time_stop_sync"));
    public static final PacketCodec<RegistryByteBuf, TimeStopSyncS2CPayload> CODEC =
            PacketCodec.of(TimeStopSyncS2CPayload::write, TimeStopSyncS2CPayload::read);
    /** The "no time stop" message. / “没有时停”的消息。 */
    public static final TimeStopSyncS2CPayload INACTIVE = new TimeStopSyncS2CPayload(false, List.of(), 0, 0);

    public TimeStopSyncS2CPayload {
        movers = List.copyOf(movers);
        if (movers.size() > MAX_MOVERS || remainingTicks < 0 || totalTicks < 0) {
            throw new IllegalArgumentException("Invalid time stop sync");
        }
    }

    private void write(RegistryByteBuf buffer) {
        buffer.writeBoolean(active);
        buffer.writeVarInt(movers.size());
        for (UUID mover : movers) {
            buffer.writeUuid(mover);
        }
        buffer.writeVarInt(remainingTicks);
        buffer.writeVarInt(totalTicks);
    }

    private static TimeStopSyncS2CPayload read(RegistryByteBuf buffer) {
        boolean active = buffer.readBoolean();
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_MOVERS) {
            throw new IllegalArgumentException("Invalid time stop mover count");
        }
        List<UUID> movers = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            movers.add(buffer.readUuid());
        }
        return new TimeStopSyncS2CPayload(active, movers, buffer.readVarInt(), buffer.readVarInt());
    }

    @Override
    public Id<TimeStopSyncS2CPayload> getId() {
        return ID;
    }
}
