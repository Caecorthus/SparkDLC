package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * The two payloads of the Party Animal's self voice change confirm (owner 2026-12-14): {@code
 * sparkdlc:party_animal_self_buzz_ask} (S2C, empty: open the "use the skill on yourself?" screen) and {@code
 * sparkdlc:confirm_party_animal_self_buzz} (C2S, empty: the player chose 是). The reply carries nothing the server
 * trusts: {@link PartyAnimalSelfBuzz#confirm} checks every gate of the skill again. Choosing 否 or closing the screen
 * sends nothing. Registered once, from {@link dev.caecorthus.sparkdlc.net.SparkDlcPackets}.
 * 派对狂对自己变声确认的两个数据包（所有者 2026-12-14）：{@code sparkdlc:party_animal_self_buzz_ask}（S2C，空：打开
 * “确认对自己使用技能吗？”界面）与 {@code sparkdlc:confirm_party_animal_self_buzz}（C2S，空：玩家选了“是”）。答复不携带
 * 任何服务端会信任的内容：{@link PartyAnimalSelfBuzz#confirm} 会重新检查技能的全部门槛。选“否”或关闭界面不发送任何东西。
 * 由 {@link dev.caecorthus.sparkdlc.net.SparkDlcPackets} 注册一次。
 */
public final class PartyAnimalSelfBuzzPackets {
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

    /** Client to server: the Party Animal chose 是. / 客户端到服务端：派对狂选了“是”。 */
    public record Confirm() implements CustomPayload {
        public static final Identifier PAYLOAD_ID = SparkDLC.id("confirm_party_animal_self_buzz");
        public static final Id<Confirm> ID = new Id<>(PAYLOAD_ID);
        static final PacketCodec<RegistryByteBuf, Confirm> CODEC = PacketCodec.unit(new Confirm());

        @Override
        public Id<Confirm> getId() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Ask.ID, Ask.CODEC);
        PayloadTypeRegistry.playC2S().register(Confirm.ID, Confirm.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Confirm.ID,
                (payload, context) -> PartyAnimalSelfBuzz.confirm(context.player()));
    }
}
