package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitShopEntries;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.ShopPurchase;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import java.util.List;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Koko's shop (owner 2026-12-04), built on both sides from the exact synced role only, trait entries that were added
 * first kept across the rebuild:
 * <ul>
 *   <li>小分屏 Split Screen: a normal Wathe coin entry, 25 coins (through the Charisma trait's discount like every role
 *   coin row), {@code TOOL}, no stock limit; Wathe's default purchase puts it in a free hotbar slot, else the limited
 *   inventory's shown second row.</li>
 *   <li>应援棒 Lightstick: paid in traffic, which Wathe's shop does not know, so it follows the Riftwalker Rift Gate
 *   pattern: a 0-coin entry whose {@code onBuy} charges 200 traffic on the server, atomically with the insert into a
 *   shown slot ({@link LimitedInventoryDelivery#insertInShownSlot}),
 *   and a deny-only {@code ShopPurchase.BEFORE} that explains a refusal (already cheered, already holding one, full
 *   inventory, not enough traffic) and never allows, so later listeners still run. The client labels the price through
 *   {@code ShopCurrencyTexts}.</li>
 * </ul>
 * She earns coins from tasks ({@link KokoEconomyService}), so {@code CanSeeMoney} answers ALLOW for a living Koko; a
 * dead one, or one outside a running round, gets DENY instead of no answer, because her shop would otherwise make
 * Wathe's fallback show coins (the Saint, Noa and Hanna precedent).
 * 可可的商店（所有者 2026-12-04），两端只按已同步的精确职业构建，此前已加入的词条商店条目在重建时保留：小分屏是 Wathe 普通的
 * 金币条目，25 金币（与所有职业金币商品一样经过魅力词条的折扣），{@code TOOL}，不限购；Wathe 的默认购买会把它放进快捷栏空位，否则放进受限物品栏显示的第二行。
 * 应援棒以流量支付，而 Wathe 的商店不认识流量，因此沿用隙行者裂隙门的做法：0 金币条目，在服务端的 {@code onBuy} 中扣除 200
 * 流量，并与放入显示栏位（{@link LimitedInventoryDelivery#insertInShownSlot}）原子执行；{@code ShopPurchase.BEFORE} 只负责说明
 * 拒绝原因（已应援、已持有、背包已满、流量不足），从不
 * 返回允许，后续监听器仍会运行。客户端通过 {@code ShopCurrencyTexts} 显示价格。她通过任务赚取金币（{@link KokoEconomyService}），
 * 因此 {@code CanSeeMoney} 对存活的可可返回 ALLOW；已死亡或不在进行中的对局时返回 DENY 而不是不作答，否则她的商店会让 Wathe
 * 的回退显示金币（沿用圣徒、诺亚与汉娜的先例）。
 */
public final class KokoShopService {
    private static boolean registered;

    private KokoShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(KokoShopService::buildEntries);
        ShopPurchase.BEFORE.register(KokoShopService::beforePurchase);
        CanSeeMoney.EVENT.register(KokoShopService::canSeeMoney);
    }

    private static void buildEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (!KokoParticipation.isKoko(player)) {
            return;
        }
        List<ShopEntry> preservedTraitEntries = TraitShopEntries.capture(context);
        context.clearEntries();
        context.addEntry(splitScreenEntry(player));
        context.addEntry(lightstickEntry());
        TraitShopEntries.restore(context, preservedTraitEntries);
    }

    static ShopEntry splitScreenEntry(PlayerEntity player) {
        ShopEntry entry = new ShopEntry.Builder(
                KokoRules.SPLIT_SCREEN_SHOP_ENTRY_ID,
                SparkDlcItems.kokoSplitScreen().getDefaultStack(),
                KokoRules.SPLIT_SCREEN_PRICE,
                ShopEntry.Type.TOOL
        ).build();
        return SparkTraitsApi.discountShopEntryForCharisma(player, entry);
    }

    static ShopEntry lightstickEntry() {
        return new ShopEntry.Builder(
                KokoRules.LIGHTSTICK_SHOP_ENTRY_ID,
                SparkDlcItems.kokoLightstick().getDefaultStack(),
                0,
                ShopEntry.Type.TOOL
        ).onBuy(buyer -> buyer instanceof ServerPlayerEntity serverBuyer && buyLightstick(serverBuyer))
                .build();
    }

    /**
     * Deny-only: her lightstick entry and her exact role first (everything else returns null untouched), then the
     * readable refusal; never allow. {@code onBuy} stays the authoritative backstop.
     * 只拒绝：先判应援棒条目与精确职业（其余一律原样返回 null），再给出可读的拒绝原因；从不允许。{@code onBuy} 仍是权威的
     * 最后防线。
     */
    private static @Nullable ShopPurchase.PurchaseResult beforePurchase(ServerPlayerEntity player, ShopEntry entry,
                                                                        int index) {
        if (!KokoRules.LIGHTSTICK_SHOP_ENTRY_ID.equals(entry.id()) || !KokoParticipation.isKoko(player)) {
            return null;
        }
        String denial = lightstickDenial(player);
        return denial == null ? null : ShopPurchase.PurchaseResult.deny(denial);
    }

    /**
     * Server purchase on the server thread: role and liveness, the cheered mark, a lightstick already held, a free
     * shown slot ({@link LimitedInventoryDelivery#hasFreeShownSlot}), then the traffic; the traffic is refunded if the
     * insert fails after all.
     * 服务端线程上的购买：职业与存活、应援标记、是否已持有应援棒、空的显示栏位（{@link LimitedInventoryDelivery#hasFreeShownSlot}）、
     * 然后扣流量；放入最终失败时退还流量。
     */
    static boolean buyLightstick(ServerPlayerEntity buyer) {
        if (!KokoParticipation.isKoko(buyer)) {
            return false;
        }
        String denial = lightstickDenial(buyer);
        if (denial != null) {
            buyer.sendMessage(Text.translatable(denial), true);
            return false;
        }
        KokoComponent state = KokoComponent.KEY.get(buyer);
        if (!state.spendTraffic(KokoRules.LIGHTSTICK_PRICE)) {
            return false;
        }
        if (!LimitedInventoryDelivery.insertInShownSlot(buyer, new ItemStack(SparkDlcItems.kokoLightstick()))) {
            state.addTraffic(KokoRules.LIGHTSTICK_PRICE);
            return false;
        }
        return true;
    }

    private static @Nullable String lightstickDenial(ServerPlayerEntity buyer) {
        KokoComponent state = KokoComponent.KEY.get(buyer);
        return KokoRules.lightstickDenial(
                GameFunctions.isPlayerPlayingAndAlive(buyer) && !buyer.isSpectator(),
                state.cheered(),
                KokoSplitScreenService.holds(buyer, SparkDlcItems.kokoLightstick()),
                LimitedInventoryDelivery.hasFreeShownSlot(buyer),
                state.traffic());
    }

    /**
     * ALLOW for a living Koko, DENY for any other Koko (dead, or outside a running round), no answer for everyone
     * else.
     * 存活的可可返回 ALLOW，其他可可（已死亡或不在进行中的对局）返回 DENY，其他人不作答。
     */
    static @Nullable CanSeeMoney.Result moneyVisibility(@Nullable Role role, boolean playingAndAlive) {
        if (!KokoRules.isKoko(role)) {
            return null;
        }
        return playingAndAlive ? CanSeeMoney.Result.ALLOW : CanSeeMoney.Result.DENY;
    }

    private static @Nullable CanSeeMoney.Result canSeeMoney(PlayerEntity player) {
        if (player == null) {
            return null;
        }
        return moneyVisibility(GameWorldComponent.KEY.get(player.getWorld()).getRole(player),
                GameFunctions.isPlayerPlayingAndAlive(player));
    }
}
