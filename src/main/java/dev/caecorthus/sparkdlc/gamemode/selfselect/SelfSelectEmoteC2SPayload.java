package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/**
 * Client to server: one emote of the self-select opening ({@link SelfSelectEmote#id()}). {@code option} is the role
 * the emote names, as an index into the sender's own offered options, -1 for none; only
 * {@link SelfSelectEmote#LET_ME_PICK} may name one. The server relays the emote, as a
 * {@link SelfSelectEmoteS2CPayload}, only to the sender's seat group and only from a member of the killers, the Witch
 * faction or Team Jiahao while the opening is on screen; anything else is dropped ({@link SelfSelectService#emote}).
 * 客户端 → 服务端：自选开局阶段的一个表情（{@link SelfSelectEmote#id()}）。{@code option} 是表情点名的身份，为发送者自己可选名单
 * 的下标，-1 表示不点名；只有 {@link SelfSelectEmote#LET_ME_PICK} 可以点名。服务端只在开局阶段展示期间、且只为杀手、魔女阵营或
 * 嘉豪阵营的成员，把它以 {@link SelfSelectEmoteS2CPayload} 转发给其所在的阵营分组；其余一律丢弃（{@link SelfSelectService#emote}）。
 */
public record SelfSelectEmoteC2SPayload(int emote, int option) implements CustomPayload {
    /** {@code option} of an emote that names no role. / 不点名身份的表情所用的 {@code option}。 */
    public static final int NO_OPTION = -1;

    public static final Id<SelfSelectEmoteC2SPayload> ID = new Id<>(SparkDLC.id("self_select_emote"));
    public static final PacketCodec<RegistryByteBuf, SelfSelectEmoteC2SPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, SelfSelectEmoteC2SPayload::emote,
            PacketCodecs.VAR_INT, SelfSelectEmoteC2SPayload::option,
            SelfSelectEmoteC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
