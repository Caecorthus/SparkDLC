/*
 * Derived from StarRailExpress RoleShopHandler (Jotaro's shop) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.jotaro;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitShopEntries;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.ShopPurchase;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Stable contract: Jotaro's shop (owner 2026-12-09: "商店可花费50金币购买波纹之力。背包里已有时无法购买，购买冷却1分30秒").
 * Wathe builds the list on both sides and buys by index, so the shape depends on the role alone: the one Ripple row,
 * through the Charisma trait's discount; trait entries are kept across the rebuild. The row sells the real item, which
 * works for whoever holds it. What belongs to the role is the row and its two purchase rules, asked on the server before
 * the purchase ({@code ShopPurchase.BEFORE}, the Blind's ComTac precedent): refused while a Ripple is carried, and while
 * a previous use is cooling down. Wathe tracks the 90 s repurchase timer on the row, leaving the item ready.
 * 承太郎的商店在两端按职业构建，按下标购买。只保留词条条目和支持魅力折扣的波纹之力。
 * 已持有或上次使用仍在冷却时拒绝购买。90 秒购买冷却由 Wathe 的商店条目计时，买到即可使用。
 */
public final class JotaroShopService {
    private static boolean registered;

    private JotaroShopService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(JotaroShopService::buildEntries);
        ShopPurchase.BEFORE.register(JotaroShopService::beforePurchase);
    }

    /**
     * Role alone decides, never running state: Wathe builds the list on both sides, also while STARTING.
     * 只按职业判定，绝不依赖运行状态：Wathe 在两端构建列表，对局仍处于 STARTING 时也一样。
     */
    private static void buildEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (!JotaroRules.isJotaro(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        List<ShopEntry> preservedTraitEntries = TraitShopEntries.capture(context);
        context.clearEntries();
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, new ShopEntry.Builder(
                JotaroRules.RIPPLE_ENTRY_ID, new ItemStack(SparkDlcItems.ripple()), JotaroRules.RIPPLE_PRICE,
                ShopEntry.Type.TOOL).cooldown(JotaroRules.RIPPLE_PURCHASE_COOLDOWN_TICKS)
                .onBuy(JotaroShopService::buyRipple).build()));
        TraitShopEntries.restore(context, preservedTraitEntries);
    }

    /** Keyed on the row id, so no other shop's purchase is asked anything. / 按条目 id 判定，其他商店的购买不受询问。 */
    private static @Nullable ShopPurchase.PurchaseResult beforePurchase(ServerPlayerEntity buyer, ShopEntry entry,
                                                                        int index) {
        if (!JotaroRules.RIPPLE_ENTRY_ID.equals(entry.id())) {
            return null;
        }
        String refusal = JotaroRules.ripplePurchaseRefusal(carriesRipple(buyer),
                buyer.getItemCooldownManager().isCoolingDown(SparkDlcItems.ripple()));
        return refusal == null ? null : ShopPurchase.PurchaseResult.deny(refusal);
    }

    static boolean carriesRipple(PlayerEntity player) {
        return player.getInventory().contains(stack -> stack.isOf(SparkDlcItems.ripple()))
                || player.currentScreenHandler.getCursorStack().isOf(SparkDlcItems.ripple());
    }

    /**
     * Server-side buy handler ({@code PlayerShopComponent.tryBuy}); false charges nothing. A shown slot (hotbar, then
     * the limited inventory's second row). Wathe starts the row cooldown only on success.
     * 放入显示栏位（快捷栏，再受限物品栏第二行）。发放成功后 Wathe 才扣费并开始购买冷却。
     */
    private static boolean buyRipple(PlayerEntity buyer) {
        if (!(buyer instanceof ServerPlayerEntity serverBuyer)
                || !LimitedInventoryDelivery.insertInShownSlot(serverBuyer, new ItemStack(SparkDlcItems.ripple()))) {
            return false;
        }
        serverBuyer.getInventory().markDirty();
        serverBuyer.currentScreenHandler.sendContentUpdates();
        return true;
    }
}
