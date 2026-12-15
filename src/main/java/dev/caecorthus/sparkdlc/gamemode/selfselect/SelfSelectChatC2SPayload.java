package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/**
 * Client to server: one line typed into the faction chat of the self-select opening. The server relays it, as a
 * {@link SelfSelectChatS2CPayload}, only to the sender's faction and only from a seat that may talk
 * ({@link SelfSelectComponent.Seat#talks()}) while the opening is on screen; anything else is dropped.
 * 客户端 → 服务端：在自选开局阶段的阵营聊天里输入的一行文字。服务端只在开局阶段展示期间、且只为可交流分组
 * （{@link SelfSelectComponent.Seat#talks()}）的发送者，把它以 {@link SelfSelectChatS2CPayload} 转发给其本阵营；其余一律丢弃。
 */
public record SelfSelectChatC2SPayload(String text) implements CustomPayload {
    /** Longest line, in characters (vanilla chat's limit). / 单行最长字符数（与原版聊天一致）。 */
    public static final int MAX_CHARS = 256;

    public static final Id<SelfSelectChatC2SPayload> ID = new Id<>(SparkDLC.id("self_select_chat"));
    public static final PacketCodec<RegistryByteBuf, SelfSelectChatC2SPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.string(MAX_CHARS), SelfSelectChatC2SPayload::text,
            SelfSelectChatC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
