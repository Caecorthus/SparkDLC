package dev.caecorthus.sparkdlc.role.neutral.koko.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * S2C {@code sparkdlc:koko_live_end}: a stream ended, to the streamer and to every viewer of that tick. {@code result}
 * is one of {@link #RESULT_SUCCESS}, {@link #RESULT_FAILURE}, {@link #RESULT_CLOSED}, {@link #RESULT_ABORTED} (explicit
 * wire values, never an ordinal); {@code traffic} is what she earned (0 unless success or failure). The streamer's
 * screen closes; a viewer's window closes. The server also sends her an action-bar line with the result.
 * S2C {@code sparkdlc:koko_live_end}：一场直播结束，发给主播与该刻的每名观众。{@code result} 为 {@link #RESULT_SUCCESS}、
 * {@link #RESULT_FAILURE}、{@link #RESULT_CLOSED}、{@link #RESULT_ABORTED} 之一（显式线上取值，从不用序号）；{@code traffic}
 * 为她获得的流量（只有成功或失败时不为 0）。主播的界面关闭，观众的窗口关闭。服务端另外向她发送一条动作栏结果提示。
 */
public record KokoLiveEndS2CPayload(int sessionId, byte result, int traffic) implements CustomPayload {
    public static final byte RESULT_SUCCESS = 0;
    public static final byte RESULT_FAILURE = 1;
    public static final byte RESULT_CLOSED = 2;
    public static final byte RESULT_ABORTED = 3;
    public static final Identifier PAYLOAD_ID = SparkDLC.id("koko_live_end");
    public static final Id<KokoLiveEndS2CPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, KokoLiveEndS2CPayload> CODEC =
            PacketCodec.of(KokoLiveEndS2CPayload::write, KokoLiveEndS2CPayload::read);

    private void write(PacketByteBuf buf) {
        buf.writeVarInt(sessionId);
        buf.writeByte(result);
        buf.writeVarInt(traffic);
    }

    private static KokoLiveEndS2CPayload read(PacketByteBuf buf) {
        return new KokoLiveEndS2CPayload(buf.readVarInt(), buf.readByte(), buf.readVarInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
