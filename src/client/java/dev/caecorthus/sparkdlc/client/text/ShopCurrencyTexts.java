package dev.caecorthus.sparkdlc.client.text;

import dev.caecorthus.sparkdlc.client.role.killer.timestealer.TimeStealerShopTexts;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoRules;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoRules;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRules;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.RiftwalkerRules;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Client-only shop labels for the non-coin currencies: mana-priced entries (Grand Witch spells and the Riftwalker's
 * Rift Gate), Time-Stamp-priced Time Stealer entries (delegated to the role-owned {@link TimeStealerShopTexts}) and
 * 泽渡可可's traffic-priced lightstick and 狮身豪's hao-priced fist ammo, so none shows as 0 coins, and which currency
 * an entry is paid in ({@link #currency}, {@link #manaCost}). The 商店 panel tells coins and mana by colour and draws
 * a mana price as a plain number from {@link #manaCost}; {@link #price} still gives the full label of every currency.
 * Presentation only: the server alone validates and charges every purchase.
 * 非金币货币的客户端商店文本：魔力定价商品（大魔女法术与隙行者的裂隙门）、窃时者的时光邮票商品（委托给职业自有的
 * {@link TimeStealerShopTexts}），以及泽渡可可以流量定价的应援棒与狮身豪以豪度值定价的拳头子弹，避免显示成 0 金币；并判断商品以何种货币支付（{@link #currency}、
 * {@link #manaCost}）。“商店”面板以颜色区分金币与魔力，魔力价按 {@link #manaCost} 画成纯数字；{@link #price} 仍给出每种货币的完整
 * 标签。仅用于展示：每次购买的校验与扣费只由服务端完成。
 */
public final class ShopCurrencyTexts {
    private ShopCurrencyTexts() {
    }

    public static MutableText price(ShopEntry entry, String fallback) {
        Text stampPrice = TimeStealerShopTexts.price(entry);
        if (stampPrice != null) {
            return stampPrice.copy();
        }
        // Riftwalker Rift Gate: a 0-coin entry charged 50 mana in its onBuy; its id is unique to that shop.
        // 隙行者裂隙门：0 金币商品，在 onBuy 中扣除 50 魔力；该 id 只出现在隙行者商店。
        if (RiftwalkerRules.GATE_SHOP_ENTRY_ID.equals(entry.id())) {
            return Text.translatable("gui.sparkdlc.shop.mana_price", RiftwalkerRules.GATE_MANA_COST)
                    .formatted(Formatting.LIGHT_PURPLE);
        }
        // 泽渡可可's lightstick: a 0-coin entry charged its traffic price (200) in its onBuy; its id is unique to her
        // shop. Her Split Screen is an ordinary coin entry (25 coins) under another id, so Wathe labels it itself.
        // 泽渡可可的应援棒：0 金币商品，在 onBuy 中扣除其流量价格（200）；该 id 只出现在她的商店。她的小分屏是普通的金币
        // 商品（25 金币），id 不同，由 Wathe 自行显示价格。
        if (KokoRules.LIGHTSTICK_SHOP_ENTRY_ID.equals(entry.id())) {
            return Text.translatable("gui.sparkdlc.shop.traffic_price", KokoRules.LIGHTSTICK_PRICE)
                    .withColor(KokoRules.COLOR);
        }
        // 狮身豪's fist ammo: a 0-coin entry charged 10 hao in its onBuy; its id is unique to its shop.
        // 狮身豪的拳头子弹：0 金币商品，在 onBuy 中扣除 10 豪度值；该 id 只出现在它的商店。
        if (SphinxHaoRules.FIST_AMMO_SHOP_ENTRY_ID.equals(entry.id())) {
            return Text.translatable("gui.sparkdlc.shop.hao_price", SphinxHaoRules.FIST_AMMO_PRICE)
                    .withColor(SphinxHaoRules.COLOR);
        }
        GrandWitchRules.GrandWitchSpell spell = GrandWitchRules.GrandWitchSpell.fromEntryId(entry.id());
        if (spell == null) {
            return Text.literal(fallback);
        }
        return Text.translatable("gui.sparkdlc.shop.mana_price", spell.manaCost())
                .formatted(Formatting.LIGHT_PURPLE);
    }

    /**
     * What an entry is paid in, as the 商店 panel colours it: coins, mana, or another currency that keeps the label
     * {@link #price} gives it. / 商品以何种货币支付（商店面板据此着色）：金币、魔力，或保留 {@link #price} 标签的其他货币。
     */
    public enum Currency { COIN, MANA, OTHER }

    /** The currency of {@code entry}, by the same ids as {@link #price}. / 按与 {@link #price} 相同的 id 判断货币。 */
    public static Currency currency(ShopEntry entry) {
        if (TimeStealerShopTexts.price(entry) != null) {
            return Currency.OTHER;
        }
        if (manaCost(entry) >= 0) {
            return Currency.MANA;
        }
        if (KokoRules.LIGHTSTICK_SHOP_ENTRY_ID.equals(entry.id())
                || SphinxHaoRules.FIST_AMMO_SHOP_ENTRY_ID.equals(entry.id())) {
            return Currency.OTHER;
        }
        return Currency.COIN;
    }

    /**
     * The mana cost of a mana-priced entry (a Grand Witch spell or the Riftwalker's Rift Gate), else -1.
     * 魔力定价商品（大魔女法术或隙行者裂隙门）的魔力花费；其他商品为 -1。
     */
    public static int manaCost(ShopEntry entry) {
        if (RiftwalkerRules.GATE_SHOP_ENTRY_ID.equals(entry.id())) {
            return RiftwalkerRules.GATE_MANA_COST;
        }
        GrandWitchRules.GrandWitchSpell spell = GrandWitchRules.GrandWitchSpell.fromEntryId(entry.id());
        return spell == null ? -1 : spell.manaCost();
    }
}
