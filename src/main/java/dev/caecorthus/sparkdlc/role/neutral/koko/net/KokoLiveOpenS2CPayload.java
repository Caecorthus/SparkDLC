package dev.caecorthus.sparkdlc.role.neutral.koko.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveFrame;
import java.util.Objects;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * S2C {@code sparkdlc:koko_live_open}, to the streamer only: her session started; her client opens the live screen
 * on {@code frame} (the first state of the game) and tags every input and close packet with {@code sessionId}.
 * S2C {@code sparkdlc:koko_live_open}，只发给主播：她的会话已开始；她的客户端以 {@code frame}（游戏的初始状态）打开直播界面，
 * 之后每个输入与关闭数据包都带上 {@code sessionId}。
 */
public record KokoLiveOpenS2CPayload(int sessionId, KokoLiveFrame frame) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("koko_live_open");
    public static final Id<KokoLiveOpenS2CPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, KokoLiveOpenS2CPayload> CODEC =
            PacketCodec.of(KokoLiveOpenS2CPayload::write, KokoLiveOpenS2CPayload::read);

    public KokoLiveOpenS2CPayload {
        Objects.requireNonNull(frame, "frame");
    }

    private void write(PacketByteBuf buf) {
        buf.writeVarInt(sessionId);
        KokoLiveFrame.write(buf, frame);
    }

    private static KokoLiveOpenS2CPayload read(PacketByteBuf buf) {
        return new KokoLiveOpenS2CPayload(buf.readVarInt(), KokoLiveFrame.read(buf));
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
