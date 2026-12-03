package dev.caecorthus.sparkdlc.block.vending;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import org.jetbrains.annotations.Nullable;

/**
 * What a vending machine offer is paid in. Every currency a player can hold during a round: Wathe's coins (with the
 * killer team purse, as in Wathe's shop), witch mana, the Time Stealer's Time Stamps, 泽渡可可's traffic and 狮身豪's
 * hao. A player who does not hold a currency (a civilian and mana, say) cannot buy offers priced in it. The
 * {@link #id()} is what the block entity saves, so it never changes; the order is the wire order and the order the
 * editor cycles through. How each one is read and charged is {@link VendingPayment}.
 * <p>
 * 售货机商品的支付货币。对局中玩家可能持有的每种货币：Wathe 的金币（与 Wathe 商店一样计入杀手团队钱包）、魔女的魔力、
 * 窃时者的时光邮票、泽渡可可的流量和狮身豪的豪度值。不持有某种货币的玩家（例如平民与魔力）买不了以它定价的商品。
 * {@link #id()} 是方块实体保存的名字，永不改变；枚举顺序即网络顺序，也是编辑界面循环切换的顺序。各货币如何读取与扣除见
 * {@link VendingPayment}。
 */
public enum VendingCurrency {
    COIN("coin", 0xFFD34E),
    MANA("mana", 0xC77DFF),
    TIME_STAMP("time_stamp", 0x7FD8FF),
    TRAFFIC("traffic", 0xFF7EB6),
    HAO("hao", 0xFF9A3C);

    public static final PacketCodec<ByteBuf, VendingCurrency> PACKET_CODEC =
            PacketCodecs.indexed(index -> values()[Math.floorMod(index, values().length)], VendingCurrency::ordinal);

    private final String id;
    private final int color;

    VendingCurrency(String id, int color) {
        this.id = id;
        this.color = color;
    }

    /** Saved name. / 保存用的名字。 */
    public String id() {
        return id;
    }

    /** RGB colour of the price label. / 价格标签的 RGB 颜色。 */
    public int color() {
        return color;
    }

    /** Lang key of the currency's name, e.g. "Coins". / 货币名称的语言键，例如“金币”。 */
    public String nameKey() {
        return "gui.sparkdlc.vending_machine.currency." + id;
    }

    /** The next currency in the editor's cycle. / 编辑界面循环中的下一种货币。 */
    public VendingCurrency next() {
        return values()[(ordinal() + 1) % values().length];
    }

    @Nullable
    public static VendingCurrency byId(String id) {
        for (VendingCurrency currency : values()) {
            if (currency.id.equals(id)) {
                return currency;
            }
        }
        return null;
    }
}
