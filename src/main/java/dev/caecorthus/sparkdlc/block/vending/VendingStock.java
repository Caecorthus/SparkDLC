package dev.caecorthus.sparkdlc.block.vending;

import java.util.List;

/**
 * Where a shop's goods are kept: the lower half of a vending machine, or the mob of a merchant
 * ({@code merchant.MerchantComponent}). Editing and buying are the same for both ({@link VendingMachineService}); each
 * owner only finds its stock and checks that the player may reach it.
 * 商店货品的存放处：售货机的下半部分，或商人的生物（{@code merchant.MerchantComponent}）。两者的编辑与购买完全相同
 * （{@link VendingMachineService}）；各自只负责找到自己的货品并校验玩家能否够到它。
 */
public interface VendingStock {
    /** Every slot up to the last filled one, gaps included. / 直到最后一个有货货位的全部货位，含中间的空位。 */
    List<VendingOffer> offers();

    /** Server: replaces every slot. / 服务端：替换全部货位。 */
    void setOffers(List<VendingOffer> offers);

    default VendingOffer offer(int slot) {
        return slot >= 0 && slot < offers().size() ? offers().get(slot) : VendingOffer.EMPTY;
    }
}
