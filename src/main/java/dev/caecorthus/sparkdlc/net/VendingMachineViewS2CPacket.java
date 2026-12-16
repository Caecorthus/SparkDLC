package dev.caecorthus.sparkdlc.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.block.vending.VendingView;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.List;
import java.util.Optional;

/**
 * Server to client: what the vending machine whose lower half is at {@code pos} sells. {@code mode} says whether to
 * open the shop, refresh an open shop after a purchase (never reopens a closed one) or open the editor (sent only to
 * a creative-mode operator). {@code balances} holds the player's balance per {@link VendingCurrency}, in enum order,
 * with -1 for a currency the player does not hold; {@code notice} is the result of the last purchase. The client
 * only displays: the server checks and charges every purchase again.
 * <p>
 * 服务端到客户端：下半部分位于 {@code pos} 的售货机出售什么。{@code mode} 表示打开商店、在购买后刷新已打开的商店（已关闭的
 * 不会重新打开），或打开编辑界面（只发给创造模式管理员）。{@code balances} 按 {@link VendingCurrency} 的枚举顺序给出玩家各
 * 货币的余额，不持有的货币为 -1；{@code notice} 是上一次购买的结果。客户端只负责展示：每次购买都由服务端重新校验并扣费。
 */
public record VendingMachineViewS2CPacket(BlockPos pos, Mode mode, List<VendingOffer> offers, List<Integer> balances,
                                          Optional<Text> notice) implements CustomPayload, VendingView {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("vending_machine_view");
    public static final Id<VendingMachineViewS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, VendingMachineViewS2CPacket> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, VendingMachineViewS2CPacket::pos,
            Mode.PACKET_CODEC, VendingMachineViewS2CPacket::mode,
            VendingOffer.LIST_PACKET_CODEC, VendingMachineViewS2CPacket::offers,
            PacketCodecs.VAR_INT.collect(PacketCodecs.toList(VendingCurrency.values().length)),
            VendingMachineViewS2CPacket::balances,
            TextCodecs.OPTIONAL_PACKET_CODEC, VendingMachineViewS2CPacket::notice,
            VendingMachineViewS2CPacket::new
    );

    public enum Mode {
        OPEN_SHOP, REFRESH_SHOP, OPEN_EDITOR;

        static final PacketCodec<ByteBuf, Mode> PACKET_CODEC =
                PacketCodecs.indexed(index -> values()[Math.floorMod(index, values().length)], Mode::ordinal);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
