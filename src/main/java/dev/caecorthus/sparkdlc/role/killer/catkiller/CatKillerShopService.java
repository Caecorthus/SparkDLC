/*
 * Derived from StarRailExpress RoleShopHandler (the cat_killer shop) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.catkiller;

import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerShopService;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The Cat Killer's shop (owner 2026-12-09: "无法购买除了开锁器以外的杀手物品"): Wathe's lockpick row alone, at Wathe's price
 * × 1.25, rounded (StarRailExpress), built exactly as the Cat Necromancer's ({@code CatNecromancerShopService}); the
 * static rope deployer is kept out through its hook, and the final list takes the 【联动-残月】 killers' 30% off the
 * row ({@code role.CrossoverKillerShopDiscount}, owner 2026-12-11). Runs on both sides.
 * 猫娘杀手的商店（所有者 2026-12-09：“无法购买除了开锁器以外的杀手物品”）：只有 Wathe 的开锁器条目，价格为 Wathe 价格 × 1.25 四舍
 * 五入（StarRailExpress），构建方式与猫娘召唤师的完全相同（{@code CatNecromancerShopService}）；包芯静力绳放置器经其钩子排除，
 * 最终列表再为该条目打【联动-残月】杀手的 7 折（{@code role.CrossoverKillerShopDiscount}，所有者 2026-12-11）。在双端执行。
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
                CatNecromancerShopService.lockpickOnly(context, CatKillerRules.LOCKPICK_ENTRY_ID,
                        CatKillerRules::lockpickPrice);
            }
        });
    }

    private static boolean isCatKiller(PlayerEntity player) {
        return CatKillerRules.isCatKiller(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }
}
