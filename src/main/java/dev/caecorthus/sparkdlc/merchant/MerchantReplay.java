package dev.caecorthus.sparkdlc.merchant;

import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Purchases from a merchant in the round's record. One paid in coins is Wathe's own shop purchase, recorded directly:
 * firing {@code ShopPurchase.AFTER} would also wake the traits and roles that answer Wathe's shop. Wathe's record
 * prints every price as coins, so one paid in another currency is an event of its own that names it. A Time Stamp
 * purchase is already recorded where stamps are spent ({@code TimeStealerStampService}).
 * 对局记录中在商人处的购买。用金币支付的就是 Wathe 自己的商店购买，直接写入记录：触发 {@code ShopPurchase.AFTER} 会连带惊动响应
 * Wathe 商店的词条与职业。Wathe 的记录把所有价格都显示为金币，因此用其他货币支付的购买是一个写明货币的独立事件。时光邮票的购买
 * 已在花费邮票处记录（{@code TimeStealerStampService}）。
 */
public final class MerchantReplay {
    public static final String PURCHASE_EVENT_TYPE = "sparkdlc_merchant_purchase";
    private static final String LINE_KEY = "replay.shop_purchase.sparkdlc.merchant";

    private MerchantReplay() {
    }

    static void register() {
        ReplayRegistry.registerFormatter(PURCHASE_EVENT_TYPE, MerchantReplay::format);
    }

    static void record(ServerPlayerEntity buyer, int slot, VendingOffer offer) {
        switch (offer.currency()) {
            case COIN -> GameRecordManager.recordShopPurchase(buyer,
                    new ShopEntry(offer.stack(), offer.price(), ShopEntry.Type.TOOL), slot, offer.price());
            case TIME_STAMP -> {
            }
            case MANA, TRAFFIC, HAO -> GameRecordManager.event(PURCHASE_EVENT_TYPE).actor(buyer)
                    .put("item_name", Text.Serialization.toJsonString(offer.stack().getName(),
                            buyer.getRegistryManager()))
                    .put("currency", offer.currency().id())
                    .putInt("price_paid", offer.price())
                    .record();
        }
    }

    @Nullable
    private static Text format(GameRecordEvent event, GameRecordManager.MatchRecord match, ServerWorld world) {
        NbtCompound data = event.data();
        VendingCurrency currency = VendingCurrency.byId(data.getString("currency"));
        if (currency == null || !data.containsUuid("actor")) {
            return null;
        }
        return Text.translatable(LINE_KEY,
                ReplayGenerator.formatPlayerName(data.getUuid("actor"), ReplayGenerator.getPlayerInfoCache(match)),
                ReplayGenerator.formatItemName(data, world),
                Text.translatable("screen.sparkdlc.vending_machine.price." + currency.id(), data.getInt("price_paid"))
                        .withColor(currency.color()));
    }
}
