package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;

import java.util.Optional;
import java.util.UUID;

/**
 * Server to client: one emote of the self-select opening, sent only to the sender's seat group (the sender included).
 * From a member of the Witch faction or Team Jiahao it carries the sender's UUID and name, like a chat line, and
 * {@code number} 0. From a killer it carries the killer's number on the roster and nothing else of the sender:
 * {@code sender} is the synthetic {@link SelfSelectComponent.Mate#numberedId} and {@code name} is empty, so no client
 * learns who a number is. {@code emote} is a {@link SelfSelectEmote#id()}. {@code role} is the role the emote names
 * ("请让我选<身份>！"), already resolved by the server from the sender's offer: a role id rather than an index, because
 * a member of the group who keeps the dealt role has no option list to read an index against.
 * 服务端 → 客户端：自选开局阶段的一个表情，只发给发送者所在的阵营分组（含发送者本人）。魔女阵营或嘉豪阵营成员发出的表情与聊天行
 * 一样带发送者的 UUID 与名字，{@code number} 为 0。杀手发出的表情只带其在名单上的编号，不带发送者的任何其他信息：{@code sender}
 * 为合成的 {@link SelfSelectComponent.Mate#numberedId}，{@code name} 为空，因此没有客户端能得知某个编号是谁。{@code emote} 为
 * {@link SelfSelectEmote#id()}。{@code role} 是表情点名的身份（“请让我选<身份>！”），已由服务端从发送者的可选名单中解析：给的是
 * 身份 id 而不是下标，因为保留发到身份的分组成员没有可选名单，无从对照下标。
 */
public record SelfSelectEmoteS2CPayload(UUID sender, String name, int number, int emote,
                                        Optional<Identifier> role) implements CustomPayload {
    public static final Id<SelfSelectEmoteS2CPayload> ID = new Id<>(SparkDLC.id("self_select_emote_line"));
    public static final PacketCodec<RegistryByteBuf, SelfSelectEmoteS2CPayload> CODEC = PacketCodec.tuple(
            Uuids.PACKET_CODEC, SelfSelectEmoteS2CPayload::sender,
            PacketCodecs.string(64), SelfSelectEmoteS2CPayload::name,
            PacketCodecs.VAR_INT, SelfSelectEmoteS2CPayload::number,
            PacketCodecs.VAR_INT, SelfSelectEmoteS2CPayload::emote,
            PacketCodecs.optional(Identifier.PACKET_CODEC), SelfSelectEmoteS2CPayload::role,
            SelfSelectEmoteS2CPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
