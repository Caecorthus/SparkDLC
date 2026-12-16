package dev.caecorthus.sparkdlc.block.vending;

import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyService;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoParticipation;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStampInventory;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerStampService;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoComponent;
import dev.caecorthus.sparkdlc.role.neutral.koko.KokoParticipation;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Reads and charges the currencies of {@link VendingCurrency} on the server. Each charge is atomic with the delivery:
 * the currency is taken, the delivery runs, and the currency comes back if the delivery fails. Coins follow Wathe's
 * shop exactly: a killer may spend the killer team purse after their own coins (through
 * {@link KillerTeamEconomyService}, with its wallet rules). Time Stamps are real items, so they go through the Time
 * Stealer's own purchase, which reserves them and puts them back on failure.
 * <p>
 * 在服务端读取并扣除 {@link VendingCurrency} 中的各种货币。每次扣费与发货是原子的：先扣货币，再发货，发货失败时退还货币。
 * 金币完全按 Wathe 商店的规则：杀手在自己的金币之后可以花杀手团队钱包（经由 {@link KillerTeamEconomyService} 及其钱包规则）。
 * 时光邮票是实体物品，因此走窃时者自己的购买流程，由它预留邮票并在失败时放回。
 */
public final class VendingPayment {
    /** Balance of a currency the player does not hold at all. / 玩家完全不持有某种货币时的余额。 */
    public static final int NOT_HELD = -1;

    private static final String STAMP_ENTRY_ID = "sparkdlc:vending_machine";

    private VendingPayment() {
    }

    /** What the player could spend in {@code currency} right now, or {@link #NOT_HELD}. / 玩家此刻能以该货币花费的数额，或 {@link #NOT_HELD}。 */
    public static int balance(ServerPlayerEntity player, VendingCurrency currency) {
        return switch (currency) {
            case COIN -> KillerTeamEconomyService.availableForPurchase(
                    player, PlayerShopComponent.KEY.get(player).getBalance());
            case MANA -> {
                WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
                yield witch.hasManaSystem() ? witch.getMana() : NOT_HELD;
            }
            case TIME_STAMP -> TimeStealerStampService.mayHold(player) ? TimeStampInventory.balance(player) : NOT_HELD;
            case TRAFFIC -> KokoParticipation.isKoko(player) ? KokoComponent.KEY.get(player).traffic() : NOT_HELD;
            case HAO -> SphinxHaoParticipation.isSphinxHao(player)
                    ? SphinxHaoPlayerComponent.KEY.get(player).hao() : NOT_HELD;
        };
    }

    /** The {@link #balance} of every currency, in enum order, as a shop view carries them. / 每种货币的 {@link #balance}，按枚举顺序，供商店视图携带。 */
    public static List<Integer> balances(ServerPlayerEntity player) {
        List<Integer> balances = new ArrayList<>();
        for (VendingCurrency currency : VendingCurrency.values()) {
            balances.add(balance(player, currency));
        }
        return balances;
    }

    /**
     * Charges {@code price} and runs {@code delivery}; true only when both happened. A price of 0 only delivers.
     * 扣除 {@code price} 并执行 {@code delivery}；两者都完成时才返回 true。价格为 0 时只发货。
     */
    public static boolean pay(ServerPlayerEntity player, VendingCurrency currency, int price, BooleanSupplier delivery) {
        return pay(player, currency, price, null, delivery);
    }

    /** Charges the price of {@code offer} likewise; a record of the payment names its goods. / 同样扣除 {@code offer} 的价格；付款记录会写明其货品。 */
    static boolean pay(ServerPlayerEntity player, VendingOffer offer, BooleanSupplier delivery) {
        return pay(player, offer.currency(), offer.price(), offer.stack().getName(), delivery);
    }

    private static boolean pay(ServerPlayerEntity player, VendingCurrency currency, int price, @Nullable Text goods,
                               BooleanSupplier delivery) {
        if (price <= 0) {
            return delivery.getAsBoolean();
        }
        int balance = balance(player, currency);
        if (balance < price) {
            return false;
        }
        return switch (currency) {
            case COIN -> {
                if (!delivery.getAsBoolean()) {
                    yield false;
                }
                // The same split as Wathe's shop debit: personal coins first, then the team purse.
                // 与 Wathe 商店扣款相同的拆分：先个人金币，再团队钱包。
                PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
                shop.setBalance(KillerTeamEconomyService.personalBalanceAfterPurchase(player, shop.getBalance(), price));
                yield true;
            }
            case MANA -> {
                WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
                if (!witch.spendMana(price)) {
                    yield false;
                }
                if (!delivery.getAsBoolean()) {
                    witch.addMana(price);
                    yield false;
                }
                yield true;
            }
            case TIME_STAMP -> TimeStealerStampService.purchase(player, STAMP_ENTRY_ID, goods, price,
                    buyer -> delivery.getAsBoolean());
            case TRAFFIC -> {
                KokoComponent koko = KokoComponent.KEY.get(player);
                if (!koko.spendTraffic(price)) {
                    yield false;
                }
                if (!delivery.getAsBoolean()) {
                    koko.addTraffic(price);
                    yield false;
                }
                yield true;
            }
            case HAO -> {
                SphinxHaoPlayerComponent hao = SphinxHaoPlayerComponent.KEY.get(player);
                if (!hao.spendHao(price)) {
                    yield false;
                }
                if (!delivery.getAsBoolean()) {
                    hao.addHao(price);
                    yield false;
                }
                yield true;
            }
        };
    }
}
