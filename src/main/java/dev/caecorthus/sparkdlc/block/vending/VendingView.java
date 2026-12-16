package dev.caecorthus.sparkdlc.block.vending;

import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Optional;

/**
 * What the shop and the editor screen are shown, whichever packet brought it: a vending machine's
 * ({@link VendingMachineViewS2CPacket}) or a merchant's ({@code net.MerchantViewS2CPacket}).
 * 商店与编辑界面所显示的内容，不论由哪个数据包带来：售货机的（{@link VendingMachineViewS2CPacket}）或商人的
 * （{@code net.MerchantViewS2CPacket}）。
 */
public interface VendingView {
    VendingMachineViewS2CPacket.Mode mode();

    List<VendingOffer> offers();

    /** The player's balance per {@link VendingCurrency}, in enum order. / 玩家各货币的余额，按 {@link VendingCurrency} 的枚举顺序。 */
    List<Integer> balances();

    Optional<Text> notice();

    /** Balance in {@code currency}, -1 when not held. / 该货币的余额，不持有时为 -1。 */
    default int balance(VendingCurrency currency) {
        int index = currency.ordinal();
        return index < balances().size() ? balances().get(index) : -1;
    }
}
