package dev.caecorthus.sparkdlc.role.neutral.koko.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * C2S {@code sparkdlc:koko_live_input}: the streamer's minigame keys, sent by her live screen whenever the held mask
 * changes or a key is pressed. {@code held} is the set of keys down now, {@code pressed} the keys pressed since her
 * last packet (edges); both are {@code KokoLiveInput} masks. The server accepts it only from the session's own
 * streamer with the matching {@code sessionId}, masks both to {@code KokoLiveInput.ALL}, keeps the latest held mask,
 * ORs the edges together and applies them once per server tick. Allowed in every payload-policy profile: the session
 * itself is gated when it starts and ends on death or a role change.
 * C2S {@code sparkdlc:koko_live_input}：主播的小游戏按键，由她的直播界面在按住的按键集合变化或有按键按下时发送。
 * {@code held} 为当前按住的按键，{@code pressed} 为自上一个数据包以来按下的按键（边沿）；两者都是 {@code KokoLiveInput}
 * 掩码。服务端只接受会话本人且 {@code sessionId} 匹配的数据包，把两者截断到 {@code KokoLiveInput.ALL}，保留最新的按住掩码、
 * 把边沿按位或累积，并在每个服务端刻应用一次。在数据包策略的所有配置中均放行：会话本身在开始时校验，并在死亡或换职业时结束。
 */
public record KokoLiveInputC2SPayload(int sessionId, byte held, byte pressed) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("koko_live_input");
    public static final Id<KokoLiveInputC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, KokoLiveInputC2SPayload> CODEC =
            PacketCodec.of(KokoLiveInputC2SPayload::write, KokoLiveInputC2SPayload::read);

    private void write(PacketByteBuf buf) {
        buf.writeVarInt(sessionId);
        buf.writeByte(held);
        buf.writeByte(pressed);
    }

    private static KokoLiveInputC2SPayload read(PacketByteBuf buf) {
        return new KokoLiveInputC2SPayload(buf.readVarInt(), buf.readByte(), buf.readByte());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
