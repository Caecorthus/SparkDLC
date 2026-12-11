/*
 * Derived from StarRailExpress RoleShopHandler (the cat_necromancer shop) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catnecromancer;

import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.role.CrossoverKillerShopDiscount;
import dev.caecorthus.sparkdlc.mixin.wathe.ShopEntryAccessor;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntUnaryOperator;

/**
 * The Cat Necromancer's shop (owner 2026-12-09: "无法购买除了开锁器以外的杀手物品"): Wathe's lockpick row alone, at Wathe's
 * price + 20 (StarRailExpress). The row is Wathe's own entry with the price changed (its stock of one and its callbacks
 * stay) under its own id. It appears only when Wathe built the killer shop at all (the native lockpick row exists), so
 * every access rule of the killer shop still decides whether there is a shop. The static rope deployer, which the final list
 * appends to every killer shop after every listener, is kept out through its hook (the M67 follows only a grenade row,
 * which this shop never has). That price is the role's own, so it is 30% off as a 【联动-残月】 killer's
 * ({@link CrossoverKillerShopDiscount}, owner 2026-12-11: 49 for Wathe's 50). The Charisma trait's discount, a later
 * phase, still applies. Runs on both sides, as Wathe builds shops on both; the role is synced, so both answer the same.
 * 猫娘召唤师的商店（所有者 2026-12-09：“无法购买除了开锁器以外的杀手物品”）：只有 Wathe 的开锁器条目，价格为 Wathe 价格 + 20
 * （StarRailExpress）。该条目是改了价格的 Wathe 原条目（保留一件库存与回调），使用自己的 id。只有 Wathe 本就构建了杀手商店（原生
 * 开锁器条目存在）时才出现，因此杀手商店的每条准入规则仍决定有没有商店。最终列表在所有监听器之后为每个杀手商店追加的包芯静力绳放置器经其
 * 钩子排除（M67 只跟随手雷条目，而本商店从不会有）。该价格是职业自己定的，因此作为【联动-残月】杀手的价格打 7 折
 * （{@link CrossoverKillerShopDiscount}，所有者 2026-12-11：Wathe 价 50 时为 49）。魅力词条的折扣位于更晚的阶段，照常生效。
 * Wathe 在双端构建商店，因此在双端执行；职业已同步，两端回答一致。
 */
public final class CatNecromancerShopService {
    /** Wathe's own id of its lockpick row ({@code KillerShopBuilder}). / Wathe 开锁器条目自己的 id。 */
    public static final String WATHE_LOCKPICK_ENTRY_ID = "lockpick";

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
                lockpickOnly(context, CatNecromancerRules.LOCKPICK_ENTRY_ID, wathePrice ->
                        CrossoverKillerShopDiscount.discountedPrice(CatNecromancerRules.lockpickPrice(wathePrice)));
            }
        });
    }

    private static boolean isCatNecromancer(PlayerEntity player) {
        return CatNecromancerRules.isCatNecromancer(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /**
     * Shared with the Cat Killer's shop: empties the shop and puts back Wathe's lockpick row, repriced by {@code price}
     * from Wathe's price and renamed {@code entryId}; empty when there was no lockpick row.
     * 与猫娘杀手的商店共用：清空商店，再放回 Wathe 的开锁器条目，价格由 {@code price} 从 Wathe 价格算出，id 改为 {@code entryId}；
     * 原本没有开锁器条目时保持为空。
     */
    public static void lockpickOnly(BuildShopEntries.ShopContext context, String entryId, IntUnaryOperator price) {
        ShopEntry lockpick = nativeLockpick(context);
        context.clearEntries();
        if (lockpick != null) {
            // Wathe's listed price, from its field: price() may already carry the broken-engine discount
            // (sabotage.EngineEconomy), which the new row gets again through the same method.
            // Wathe 的上架价，取自其字段：price() 可能已带上动力损毁折扣（sabotage.EngineEconomy），而新条目会经同一方法再得到一次。
            int wathePrice = ((ShopEntryAccessor) lockpick).sparkdlc$listedPrice();
            context.addEntry(new ShopEntry.Builder(entryId, lockpick.displayStack(),
                    price.applyAsInt(wathePrice), lockpick.type())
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
