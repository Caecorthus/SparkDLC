/*
 * Derived from StarRailExpress RoleShopHandler (the cat_necromancer shop) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.mixin.wathe.ShopEntryAccessor;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.util.ShopStacks;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The Cat Necromancer's shop (owner 2026-12-09: "无法购买除了开锁器以外的杀手物品"): Wathe's lockpick row alone, at Wathe's
 * price (owner 2026-12-11: an item the mod already had keeps its price in a crossover shop; StarRailExpress sold it
 * for Wathe's + 20). The row is Wathe's own entry (its price, its stock of one and its callbacks) under its own id. It
 * appears only when Wathe built the killer shop at all (the native lockpick row exists), so every access rule of the
 * killer shop still decides whether there is a shop. The static rope deployer, which the final list appends to every
 * killer shop after every listener, is kept out through its hook (the M67 follows only a grenade row, which this shop
 * never has). A Necromancer holding Conscience also finds a row that buys one revival for exactly 75 coins, never
 * discounted (owner 2026-12-11: "固定 75"). The Charisma trait's discount, a later phase, still applies. Runs on both sides, as Wathe builds shops
 * on both; the role is synced, so both answer the same.
 * 猫娘召唤师的商店（所有者 2026-12-09：“无法购买除了开锁器以外的杀手物品”）：只有 Wathe 的开锁器条目，价格为 Wathe 价格（所有者
 * 2026-12-11：本模组原本就有的物品在联动商店中沿用其价格；StarRailExpress 卖 Wathe 价格 + 20）。该条目是 Wathe 原条目（保留价格、
 * 一件库存与回调），使用自己的 id。只有 Wathe 本就构建了杀手商店（原生开锁器条目存在）时才出现，因此杀手商店的每条准入规则仍决定
 * 有没有商店。最终列表在所有监听器之后为每个杀手商店追加的包芯静力绳放置器经其钩子排除（M67 只跟随手雷条目，而本商店从不会有）。
 * 持有善良的召唤师还会看到一个固定 75 金币、从不打折的购买一次复活的条目（所有者 2026-12-11：“固定 75”）。
 * 魅力词条的折扣位于更晚的阶段，照常生效。Wathe 在双端构建商店，因此在双端执行；职业已同步，两端回答一致。
 */
public final class CatNecromancerShopService {
    /** Wathe's own id of its lockpick row ({@code KillerShopBuilder}). / Wathe 开锁器条目自己的 id。 */
    public static final String WATHE_LOCKPICK_ENTRY_ID = "lockpick";
    /** Name of the Conscience revival row; its lore is the {@code .description} key. / 善良复活条目的名称；说明为 {@code .description} 键。 */
    static final String REVIVE_NAME_KEY = "shop.sparkdlc.cat_necromancer_revive";

    private static boolean registered;

    private CatNecromancerShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        StaticRopeService.registerExclusion(CatNecromancerShopService::isCatNecromancer);
        BuildShopEntries.EVENT.register((player, context) -> {
            if (isCatNecromancer(player)) {
                lockpickOnly(context, CatNecromancerRules.LOCKPICK_ENTRY_ID);
                // Owner 2026-12-11: a Conscience Necromancer buys each revival here, at exactly 75 coins (not the
                // crossover 30% off). Only into a shop she has (an empty list means no shop access, never granted by
                // adding); Conscience is synced to its owner, so both sides build the same list.
                // 所有者 2026-12-11：善良猫娘召唤师在这里购买每一次复活，固定 75 金币（不打联动 7 折）。只加进她已有的商店
                // （空列表表示没有商店权限，追加不得授予权限）；善良会同步给本人，因此两端构建的列表一致。
                if (!context.getEntries().isEmpty() && SparkTraitsApi.hasActiveTrait(player, TraitIds.CONSCIENCE)) {
                    context.addEntry(new ShopEntry.Builder(CatNecromancerRules.CONSCIENCE_REVIVE_ENTRY_ID,
                            ShopStacks.display(new ItemStack(Items.TOTEM_OF_UNDYING), REVIVE_NAME_KEY),
                            CatNecromancerRules.CONSCIENCE_REVIVE_PRICE, ShopEntry.Type.TOOL)
                            .onBuy(CatNecromancerShopService::buyRevive).build());
                }
            }
        });
    }

    /** True charges the price: one revival added for a Conscience Necromancer. / 返回 true 则扣费：为善良猫娘召唤师加一次复活。 */
    private static boolean buyRevive(PlayerEntity buyer) {
        if (!(buyer instanceof ServerPlayerEntity player) || !isCatNecromancer(player)
                || !SparkTraitsApi.hasActiveTrait(player, TraitIds.CONSCIENCE)) {
            return false;
        }
        CatNecromancerComponent.KEY.get(player).addBoughtRevive();
        return true;
    }

    private static boolean isCatNecromancer(PlayerEntity player) {
        return CatNecromancerRules.isCatNecromancer(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /**
     * Shared with the Cat Killer's and the Sack Ghost's shops: empties the shop and puts back Wathe's lockpick row at
     * Wathe's price, renamed {@code entryId}; empty when there was no lockpick row.
     * 与猫娘杀手和布袋鬼的商店共用：清空商店，再按 Wathe 价格放回 Wathe 的开锁器条目，id 改为 {@code entryId}；原本没有开锁器条目时
     * 保持为空。
     */
    public static void lockpickOnly(BuildShopEntries.ShopContext context, String entryId) {
        ShopEntry lockpick = nativeLockpick(context);
        context.clearEntries();
        if (lockpick != null) {
            // Wathe's listed price, from its field: price() may already carry the broken-engine discount
            // (sabotage.EngineEconomy), which the new row gets again through the same method.
            // Wathe 的上架价，取自其字段：price() 可能已带上动力损毁折扣（sabotage.EngineEconomy），而新条目会经同一方法再得到一次。
            int wathePrice = ((ShopEntryAccessor) lockpick).sparkdlc$listedPrice();
            context.addEntry(new ShopEntry.Builder(entryId, lockpick.displayStack(), wathePrice, lockpick.type())
                    .actualStack(lockpick.getActualStack()).stock(lockpick.maxStock()).cooldown(lockpick.cooldownTicks())
                    .initialCooldown(lockpick.initialCooldownTicks()).onBuy(lockpick::onBuy).build());
        }
    }

    private static @Nullable ShopEntry nativeLockpick(BuildShopEntries.ShopContext context) {
        for (ShopEntry entry : context.getEntries()) {
            if (WATHE_LOCKPICK_ENTRY_ID.equals(entry.id())) {
                return entry;
            }
        }
        return null;
    }
}
