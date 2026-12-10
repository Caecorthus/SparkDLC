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
 * the Ripple item cools down (StarRailExpress: the 90 s of a purchase and the 60 s of a use are the same item cooldown).
 * A purchase puts the item on its 90 s cooldown.
 * 稳定契约：承太郎的商店（所有者 2026-12-09：“商店可花费50金币购买波纹之力。背包里已有时无法购买，购买冷却1分30秒”）。Wathe 在
 * 两端各自构建列表并按下标购买，因此列表形状只取决于职业：唯一的波纹之力条目，经过魅力词条折扣；重建时保留词条条目。条目出售
 * 真实物品，谁持有谁能用。属于职业的是这一条目及其两条购买规则，在服务端购买之前询问（{@code ShopPurchase.BEFORE}，盲人 ComTac
 * 先例）：身上已有波纹之力时拒绝，波纹之力物品冷却中也拒绝（StarRailExpress：购买的 90 秒与使用的 60 秒是同一个物品冷却）。
 * 购买使该物品进入 90 秒冷却。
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
                ShopEntry.Type.TOOL).onBuy(JotaroShopService::buyRipple).build()));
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
     * the limited inventory's second row), then the purchase cooldown on the item.
     * 服务端购买处理（{@code PlayerShopComponent.tryBuy}）；返回 false 不扣费。放入显示栏位（快捷栏，再受限物品栏第二行），然后
     * 物品进入购买冷却。
     */
    private static boolean buyRipple(PlayerEntity buyer) {
        if (!(buyer instanceof ServerPlayerEntity serverBuyer)
                || !LimitedInventoryDelivery.insertInShownSlot(serverBuyer, new ItemStack(SparkDlcItems.ripple()))) {
            return false;
        }
        serverBuyer.getItemCooldownManager().set(SparkDlcItems.ripple(), JotaroRules.RIPPLE_PURCHASE_COOLDOWN_TICKS);
        serverBuyer.getInventory().markDirty();
        serverBuyer.currentScreenHandler.sendContentUpdates();
        return true;
    }
}
