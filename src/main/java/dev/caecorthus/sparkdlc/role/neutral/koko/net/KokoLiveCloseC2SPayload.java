package dev.caecorthus.sparkdlc.role.neutral.koko.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * C2S {@code sparkdlc:koko_live_close}: the streamer closed her live screen (Esc, the close button or any screen
 * change). The server ends the matching session as CLOSED: no traffic, the 30 s cooldown starts. Allowed in every
 * payload-policy profile: closing must always work.
 * C2S {@code sparkdlc:koko_live_close}：主播关闭了直播界面（Esc、关闭按钮或任何界面切换）。服务端以 CLOSED 结束匹配的会话：
 * 没有流量，开始 30 秒冷却。在数据包策略的所有配置中均放行：关闭必须始终有效。
 */
public record KokoLiveCloseC2SPayload(int sessionId) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("koko_live_close");
    public static final Id<KokoLiveCloseC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, KokoLiveCloseC2SPayload> CODEC =
            PacketCodec.of(KokoLiveCloseC2SPayload::write, KokoLiveCloseC2SPayload::read);

    private void write(PacketByteBuf buf) {
        buf.writeVarInt(sessionId);
    }

    private static KokoLiveCloseC2SPayload read(PacketByteBuf buf) {
        return new KokoLiveCloseC2SPayload(buf.readVarInt());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
