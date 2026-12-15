package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Uuids;

import java.util.UUID;

/**
 * Server to client: one line of the faction chat of the self-select opening, sent only to the sender's faction (the
 * sender included). {@code name} is the sender's name as the server knows it; {@code text} is plain text, never
 * formatted or translated on the client.
 * 服务端 → 客户端：自选开局阶段阵营聊天的一行，只发给发送者的本阵营（含发送者本人）。{@code name} 为服务端所知的发送者名字；
 * {@code text} 为纯文本，客户端不做格式化或翻译。
 */
public record SelfSelectChatS2CPayload(UUID sender, String name, String text) implements CustomPayload {
    public static final Id<SelfSelectChatS2CPayload> ID = new Id<>(SparkDLC.id("self_select_chat_line"));
    public static final PacketCodec<RegistryByteBuf, SelfSelectChatS2CPayload> CODEC = PacketCodec.tuple(
            Uuids.PACKET_CODEC, SelfSelectChatS2CPayload::sender,
            PacketCodecs.string(64), SelfSelectChatS2CPayload::name,
            PacketCodecs.string(SelfSelectChatC2SPayload.MAX_CHARS), SelfSelectChatS2CPayload::text,
            SelfSelectChatS2CPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
