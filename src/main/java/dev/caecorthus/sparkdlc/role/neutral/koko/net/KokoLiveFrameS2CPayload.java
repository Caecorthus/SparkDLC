package dev.caecorthus.sparkdlc.role.neutral.koko.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.koko.live.KokoLiveFrame;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * S2C {@code sparkdlc:koko_live_frame}: one snapshot of a running stream, every server tick, to the streamer and to
 * every viewer (each living split-screen holder and every spectator, never the streamer twice). It names
 * the session only, never the streamer: a living holder must not learn from the wire who Koko is (her own client knows
 * its session id from {@code koko_live_open}). A window with no frame for 1 s closes on its own.
 * S2C {@code sparkdlc:koko_live_frame}：进行中直播的一帧快照，每个服务端刻发给主播与每名观众（每名存活的小分屏持有者与每名
 * 旁观者，主播不会重复收到）。只带会话 id、从不带主播：存活的持有者不能从网络包得知谁是可可（她自己的客户端从
 * {@code koko_live_open} 得知会话 id）。1 秒没有收到帧的窗口会自行关闭。
 */
public record KokoLiveFrameS2CPayload(int sessionId, KokoLiveFrame frame) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("koko_live_frame");
    public static final Id<KokoLiveFrameS2CPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, KokoLiveFrameS2CPayload> CODEC =
            PacketCodec.of(KokoLiveFrameS2CPayload::write, KokoLiveFrameS2CPayload::read);

    public KokoLiveFrameS2CPayload {
        Objects.requireNonNull(frame, "frame");
    }

    private void write(PacketByteBuf buf) {
        buf.writeVarInt(sessionId);
        KokoLiveFrame.write(buf, frame);
    }

    private static KokoLiveFrameS2CPayload read(PacketByteBuf buf) {
        return new KokoLiveFrameS2CPayload(buf.readVarInt(), KokoLiveFrame.read(buf));
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
