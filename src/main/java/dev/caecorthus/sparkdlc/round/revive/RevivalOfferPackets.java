package dev.caecorthus.sparkdlc.round.revive;

import dev.caecorthus.sparkdlc.SparkDLC;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Uuids;

/**
 * The revival offer's two payloads: {@code sparkdlc:revival_offer} (S2C, opens or closes the confirm screen; it says
 * nothing about who offers) and {@code sparkdlc:revival_reply} (C2S, the answer, trusted only through
 * {@link RevivalOffers}' token and state checks; allowed in every locked-player profile, since only the dead answer).
 * 复活邀请的两个数据包：{@code sparkdlc:revival_offer}（S2C，打开或关闭确认界面；不透露是谁发起）与
 * {@code sparkdlc:revival_reply}（C2S，答复，只有通过 {@link RevivalOffers} 的令牌与状态检查才生效；所有锁定玩家配置均放行，
 * 因为只有死者会答复）。
 */
public final class RevivalOfferPackets {
    private RevivalOfferPackets() {}

    public record Offer(UUID token, boolean open) implements CustomPayload {
        public static final Id<Offer> ID = new Id<>(SparkDLC.id("revival_offer"));
        static final PacketCodec<RegistryByteBuf, Offer> CODEC = PacketCodec.tuple(
                Uuids.PACKET_CODEC, Offer::token, PacketCodecs.BOOL, Offer::open, Offer::new);

        @Override
        public Id<Offer> getId() { return ID; }
    }

    public record Reply(UUID token, boolean accepted) implements CustomPayload {
        public static final Id<Reply> ID = new Id<>(SparkDLC.id("revival_reply"));
        static final PacketCodec<RegistryByteBuf, Reply> CODEC = PacketCodec.tuple(
                Uuids.PACKET_CODEC, Reply::token, PacketCodecs.BOOL, Reply::accepted, Reply::new);

        @Override
        public Id<Reply> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Offer.ID, Offer.CODEC);
        PayloadTypeRegistry.playC2S().register(Reply.ID, Reply.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Reply.ID, (reply, context) ->
                RevivalOffers.answer(context.player(), reply.token(), reply.accepted()));
    }
}
