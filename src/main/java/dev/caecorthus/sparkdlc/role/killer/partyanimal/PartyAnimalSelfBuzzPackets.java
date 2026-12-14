package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * The two payloads of the Party Animal's self voice change confirm (owner 2026-12-14): {@code
 * sparkdlc:party_animal_self_buzz_ask} (S2C, empty: open the "use the skill on yourself?" screen) and {@code
 * sparkdlc:confirm_party_animal_self_buzz} (C2S: the answer, 是 or 否/Escape). The answer is trusted only through
 * {@link PartyAnimalSelfBuzz#answer}: it must match a live pending request of that player, and 是 checks every gate
 * of the skill again. Registered once, from {@link dev.caecorthus.sparkdlc.net.SparkDlcPackets}.
 * 派对狂对自己变声确认的两个数据包（所有者 2026-12-14）：{@code sparkdlc:party_animal_self_buzz_ask}（S2C，空：打开
 * “确认对自己使用技能吗？”界面）与 {@code sparkdlc:confirm_party_animal_self_buzz}（C2S：答复，“是”或“否”/Esc）。答复只经
 * {@link PartyAnimalSelfBuzz#answer} 生效：必须对应该玩家仍有效的待确认请求，选“是”时还会重新检查技能的全部门槛。
 * 由 {@link dev.caecorthus.sparkdlc.net.SparkDlcPackets} 注册一次。
 */
public final class PartyAnimalSelfBuzzPackets {
    /**
     * How long a prompt can be answered: the server's pending request and the client's dialog both last this long.
     * 询问可答复的时长：服务端的待确认请求与客户端的对话框都持续这么久。
     */
    public static final int ANSWER_WINDOW_TICKS = 30 * 20;

    private PartyAnimalSelfBuzzPackets() {
    }

    /** Server to client: ask the Party Animal to confirm. / 服务端到客户端：请派对狂确认。 */
    public record Ask() implements CustomPayload {
        public static final Identifier PAYLOAD_ID = SparkDLC.id("party_animal_self_buzz_ask");
        public static final Id<Ask> ID = new Id<>(PAYLOAD_ID);
        static final PacketCodec<RegistryByteBuf, Ask> CODEC = PacketCodec.unit(new Ask());

        @Override
        public Id<Ask> getId() {
            return ID;
        }
    }

    /** Client to server: the Party Animal's answer, 是 ({@code true}) or 否. / 客户端到服务端：派对狂的答复，“是”或“否”。 */
    public record Confirm(boolean accepted) implements CustomPayload {
        public static final Identifier PAYLOAD_ID = SparkDLC.id("confirm_party_animal_self_buzz");
        public static final Id<Confirm> ID = new Id<>(PAYLOAD_ID);
        static final PacketCodec<RegistryByteBuf, Confirm> CODEC =
                PacketCodec.tuple(PacketCodecs.BOOL, Confirm::accepted, Confirm::new);

        @Override
        public Id<Confirm> getId() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Ask.ID, Ask.CODEC);
        PayloadTypeRegistry.playC2S().register(Confirm.ID, Confirm.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Confirm.ID,
                (payload, context) -> PartyAnimalSelfBuzz.answer(context.player(), payload.accepted()));
    }
}
