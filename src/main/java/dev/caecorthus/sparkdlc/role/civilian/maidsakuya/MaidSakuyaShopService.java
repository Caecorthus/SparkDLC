/*
 * Derived from StarRailExpress RoleShopHandler (the Maid Sakuya's shop) at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.maidsakuya;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.throwingknife.ThrowingKnifeItem;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitShopEntries;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * Stable contract: the Maid Sakuya's shop (StarRailExpress sold the Throwing Knife and 十四夜 there; owner 2026-12-08:
 * 150 and 250 coins). Wathe builds the list on both sides and buys by index with no version handshake, so the shape
 * depends on the role alone: the Throwing Knife row, then the 十四夜 row, no stock limit, each through the Charisma
 * trait's discount; trait entries (the Impostor revolver) are kept across the rebuild. Both rows sell the real item with
 * Wathe's default buy handler, so a bought item works for whoever holds it. Her knife row sells the knife with her own
 * look ({@link ThrowingKnifeItem#withSakuyaLook}), as StarRailExpress's did.
 * 稳定契约：女仆长咲夜的商店（StarRailExpress 在此出售飞刀与十四夜；所有者 2026-12-08：150 与 250 金币）。Wathe 在两端各自构建
 * 列表并按下标购买，没有版本握手，因此列表形状只取决于职业：先飞刀、再十四夜，不限库存，每个都经过魅力词条折扣；重建时保留词条
 * 条目（内鬼左轮）。两个条目都用 Wathe 默认的购买处理出售真实物品，因此买到的物品谁持有谁能用。她的飞刀条目出售带她自己外观的
 * 飞刀（{@link ThrowingKnifeItem#withSakuyaLook}），与 StarRailExpress 一致。
 */
public final class MaidSakuyaShopService {
    private static boolean registered;

    private MaidSakuyaShopService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(MaidSakuyaShopService::buildEntries);
    }

    /**
     * Role alone decides, never running state: Wathe builds the list on both sides, also while the round is STARTING.
     * 只按职业判定，绝不依赖运行状态：Wathe 在两端构建列表，对局仍处于 STARTING 时也一样。
     */
    private static void buildEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (!MaidSakuyaRules.isMaidSakuya(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        // Trait shop entries (e.g. the Impostor revolver) may already be present; keep them across the rebuild.
        // 词条商店条目（如内鬼左轮）可能已先加入；重建时保留它们。
        List<ShopEntry> preservedTraitEntries = TraitShopEntries.capture(context);
        context.clearEntries();
        // Her knife carries her own look (StarRailExpress's CustomModelData(1)); Dio's shop sells the plain one.
        // 她的飞刀带有自己的外观（StarRailExpress 的 CustomModelData(1)）；Dio 的商店卖的是普通飞刀。
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, itemEntry(
                MaidSakuyaRules.THROWING_KNIFE_ENTRY_ID,
                ThrowingKnifeItem.withSakuyaLook(new ItemStack(SparkDlcItems.throwingKnife())),
                MaidSakuyaRules.THROWING_KNIFE_PRICE)));
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, itemEntry(
                MaidSakuyaRules.SHISIYE_ENTRY_ID, new ItemStack(SparkDlcItems.shisiye()),
                MaidSakuyaRules.SHISIYE_PRICE)));
        TraitShopEntries.restore(context, preservedTraitEntries);
    }

    private static ShopEntry itemEntry(String id, ItemStack stack, int price) {
        return new ShopEntry.Builder(id, stack, price, ShopEntry.Type.TOOL).build();
    }
}
