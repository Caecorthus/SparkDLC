/*
 * Derived from StarRailExpress THRemiliaServantRole (getShopEntries) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.item.m67.M67ShopService;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The servant's shop, StarRailExpress's {@code THRemiliaServantRole.getShopEntries} (owner 2026-12-11: "仆从的商店不全。
 * 与残月核对"): of the killer shop Wathe built, only its own {@code knife}, {@code revolver}, {@code grenade} and
 * {@code blackout} rows stay, in Wathe's order and untouched (their ids, prices, stock, cooldowns and callbacks), as
 * the Bell Ringer's shop keeps Wathe's rows; an item the mod already had keeps its price (owner 2026-12-11). Nothing
 * is added, so there is a shop only when Wathe built the killer shop at all. Two rows the final list appends after every
 * listener are kept out through their hooks, as StarRailExpress's servant sells neither: the static rope deployer
 * (every killer shop) and the M67 (every shop with a grenade row). The mod then takes the {@code blackout} row out of
 * every final shop list, the lights-off being the tablet's sabotage now ({@code sabotage.SabotageShopFilter}); see
 * {@link RemiliaServantRules#sells}. Runs on both sides, as Wathe builds shops on both; the role is synced, so both
 * answer the same.
 * 仆从的商店，即残月 {@code THRemiliaServantRole.getShopEntries}（所有者 2026-12-11：“仆从的商店不全。与残月核对”）：在 Wathe
 * 构建的杀手商店中，只保留其自身的 {@code knife}、{@code revolver}、{@code grenade} 与 {@code blackout} 条目，按 Wathe 的顺序原样
 * 不动（id、价格、库存、冷却与回调），与敲钟人的商店保留 Wathe 条目的做法相同；本模组原本就有的物品沿用其价格（所有者
 * 2026-12-11）。不新增任何条目，因此只有 Wathe 本就构建了杀手商店时才有商店。最终列表在所有监听器之后追加的两个条目经其钩子排除，因为残月的仆从两者都
 * 不卖：包芯静力绳放置器（每个杀手商店）与 M67（每个有手雷条目的商店）。随后本模组会把 {@code blackout} 条目从所有最终商店列表中
 * 移除，因为关灯如今是平板的破坏（{@code sabotage.SabotageShopFilter}）；见 {@link RemiliaServantRules#sells}。Wathe 在双端构建
 * 商店，因此在双端执行；职业已同步，两端回答一致。
 */
public final class RemiliaServantShopService {
    private static boolean registered;

    private RemiliaServantShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        StaticRopeService.registerExclusion(RemiliaServantShopService::isServant);
        M67ShopService.registerExclusion(RemiliaServantShopService::isServant);
        BuildShopEntries.EVENT.register((player, context) -> {
            if (isServant(player)) {
                context.getEntries().removeIf(entry -> !RemiliaServantRules.sells(entry.id()));
            }
        });
    }

    private static boolean isServant(PlayerEntity player) {
        return RemiliaServantRules.isServant(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }
}
