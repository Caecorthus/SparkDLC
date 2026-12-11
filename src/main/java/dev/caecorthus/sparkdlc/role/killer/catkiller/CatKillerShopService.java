/*
 * Derived from StarRailExpress RoleShopHandler (the cat_killer shop) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catkiller;

import dev.caecorthus.sparkdlc.role.CrossoverKillerShopDiscount;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerShopService;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The Cat Killer's shop (owner 2026-12-09: "无法购买除了开锁器以外的杀手物品"): Wathe's lockpick row alone, at Wathe's price
 * × 1.25, rounded (StarRailExpress), built exactly as the Cat Necromancer's ({@code CatNecromancerShopService}); the
 * static rope deployer is kept out through its hook. That price is the role's own, so it is 30% off as a 【联动-残月】
 * killer's ({@link CrossoverKillerShopDiscount}, owner 2026-12-11: 45 for Wathe's 50). Runs on both sides.
 * 猫娘杀手的商店（所有者 2026-12-09：“无法购买除了开锁器以外的杀手物品”）：只有 Wathe 的开锁器条目，价格为 Wathe 价格 × 1.25 四舍
 * 五入（StarRailExpress），构建方式与猫娘召唤师的完全相同（{@code CatNecromancerShopService}）；包芯静力绳放置器经其钩子排除。
 * 该价格是职业自己定的，因此作为【联动-残月】杀手的价格打 7 折（{@link CrossoverKillerShopDiscount}，所有者 2026-12-11：Wathe
 * 价 50 时为 45）。在双端执行。
 */
public final class CatKillerShopService {
    private static boolean registered;

    private CatKillerShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        StaticRopeService.registerExclusion(CatKillerShopService::isCatKiller);
        BuildShopEntries.EVENT.register((player, context) -> {
            if (isCatKiller(player)) {
                CatNecromancerShopService.lockpickOnly(context, CatKillerRules.LOCKPICK_ENTRY_ID, wathePrice ->
                        CrossoverKillerShopDiscount.discountedPrice(CatKillerRules.lockpickPrice(wathePrice)));
            }
        });
    }

    private static boolean isCatKiller(PlayerEntity player) {
        return CatKillerRules.isCatKiller(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }
}
