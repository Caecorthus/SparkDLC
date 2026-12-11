/*
 * Derived from StarRailExpress RoleShopHandler (the ma_chen_xu shop) at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.role.CrossoverKillerShopDiscount;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerShopService;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The Sack Ghost's shop (StarRailExpress: one entry, the lockpick, 75 coins): Wathe's lockpick row alone at
 * {@link SackGhostRules#LOCKPICK_PRICE}, built exactly as the Cat Necromancer's
 * ({@link CatNecromancerShopService#lockpickOnly}: Wathe's own row with its stock and callbacks, repriced under an id
 * of its own, and only when Wathe built the killer shop at all); the static rope deployer, which the final list
 * appends to every killer shop, is kept out through its hook. No knife, no gun, nothing else: the ghost kills through
 * sanity. The price is the role's own, so it is 30% off as a 【联动-残月】 killer's (53 coins;
 * {@link CrossoverKillerShopDiscount}, owner 2026-12-11). The Charisma trait's discount, a later phase, still applies.
 * Runs on both sides, as Wathe builds shops on both; the role is synced, so both answer the same.
 * 布袋鬼的商店（StarRailExpress：只有一个条目，开锁器，75 金币）：只有 Wathe 的开锁器条目，价格为
 * {@link SackGhostRules#LOCKPICK_PRICE}，构建方式与猫娘召唤师的完全相同（{@link CatNecromancerShopService#lockpickOnly}：保留库存与
 * 回调的 Wathe 原条目，改价并使用自己的 id，且只在 Wathe 本就构建了杀手商店时出现）；最终列表为每个杀手商店追加的包芯静力绳放置器
 * 经其钩子排除。没有刀，没有枪，别无他物：布袋鬼靠心情值杀人。该价格是职业自己定的，因此作为【联动-残月】杀手的价格打 7 折
 * （53 金币；{@link CrossoverKillerShopDiscount}，所有者 2026-12-11）。魅力词条的折扣位于更晚的阶段，照常生效。Wathe 在双端构建商店，
 * 因此在双端执行；职业已同步，两端回答一致。
 */
public final class SackGhostShopService {
    /** Bare shop-entry id of its lockpick row. / 其开锁器条目的商店 id（不带命名空间）。 */
    public static final String LOCKPICK_ENTRY_ID = "sparkdlc_sack_ghost_lockpick";

    private static boolean registered;

    private SackGhostShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        StaticRopeService.registerExclusion(SackGhostShopService::isSackGhost);
        BuildShopEntries.EVENT.register((player, context) -> {
            if (isSackGhost(player)) {
                CatNecromancerShopService.lockpickOnly(context, LOCKPICK_ENTRY_ID,
                        wathePrice -> CrossoverKillerShopDiscount.discountedPrice(SackGhostRules.LOCKPICK_PRICE));
            }
        });
    }

    private static boolean isSackGhost(PlayerEntity player) {
        return SackGhostRules.isSackGhost(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }
}
