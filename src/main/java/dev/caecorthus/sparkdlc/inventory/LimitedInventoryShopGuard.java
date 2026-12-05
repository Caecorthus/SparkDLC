package dev.caecorthus.sparkdlc.inventory;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.event.ShopPurchase;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * No shop purchase while the buyer holds a stack on the cursor of the limited inventory
 * ({@link LimitedInventoryRows#refusesPurchase}). The stack on the cursor left a shown slot free, and a purchase may
 * take exactly that slot. When the screen then closes, vanilla returns the cursor stack to the first free inventory
 * slot, which with every shown slot full is one of the hidden main slots 9-26: the item is gone from the player's
 * sight for the rest of the round, and nothing brings it back. It cannot be dropped instead, because Wathe forbids
 * every drop of a living player in the train (the drop key, in-screen throws, the cursor on close). So the purchase is
 * refused, on the server and from its own cursor state, whatever the client shows.
 *
 * <p>The refusal is a {@code ShopPurchase.BEFORE} listener in a phase of its own ahead of the default one, so that no
 * role's earlier "allow" (a price change is one) lets the purchase through, and so that no existing listener changes
 * place. It reads no role, item or shop entry.</p>
 *
 * 买家在受限物品栏的光标上拿着物品堆时不能购物（{@link LimitedInventoryRows#refusesPurchase}）。光标上的物品堆腾出了一个显示
 * 栏位，而一次购买可能正好占用它。随后关闭界面时，原版会把光标物品堆放回第一个空背包栏位——显示栏位全满时就是隐藏的主背包
 * 9-26：物品在本局余下的时间里从玩家眼前消失，也没有任何东西会把它带回来。它也不能改为丢出，因为 Wathe 禁止列车中存活玩家的
 * 一切丢弃（丢弃键、界面内丢出、关闭时的光标物品）。因此由服务端依据自己的光标状态拒绝这次购买，与客户端显示什么无关。
 *
 * <p>这次拒绝是 {@code ShopPurchase.BEFORE} 的一个监听器，位于先于默认阶段的独立阶段，因此任何职业更早的“允许”（改价即是一种）
 * 都无法放行这次购买，现有监听器的位置也都不变。它不读取任何职业、物品或商店条目。</p>
 */
public final class LimitedInventoryShopGuard {
    /** The action-bar message of a refused purchase. / 购买被拒绝时的动作栏提示。 */
    public static final String HELD_STACK_KEY = "shop.error.sparkdlc.held_stack";
    static final Identifier PHASE = SparkDLC.id("limited_inventory_cursor");
    private static boolean registered;

    private LimitedInventoryShopGuard() {
    }

    /** Registered once from {@code SparkDLC#onInitialize}. / 由 {@code SparkDLC#onInitialize} 注册一次。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ShopPurchase.BEFORE.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        ShopPurchase.BEFORE.register(PHASE, (player, entry, index) -> refuses(player)
                ? ShopPurchase.PurchaseResult.deny(HELD_STACK_KEY) : null);
    }

    /** Whether a purchase of {@code buyer} is refused right now. / {@code buyer} 此刻的购买是否被拒绝。 */
    public static boolean refuses(ServerPlayerEntity buyer) {
        return LimitedInventoryRows.refusesPurchase(LimitedInventoryScope.appliesTo(buyer),
                !buyer.currentScreenHandler.getCursorStack().isEmpty());
    }
}
