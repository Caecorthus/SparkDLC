/*
 * Derived from StarRailExpress THRemiliaServantRole (getShopEntries) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.remiliaservant;

import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;

/**
 * The servant's shop (owner 2026-12-09: "仅能购买刀和关灯"; StarRailExpress's revolver and grenade rows are not
 * ported): of the killer shop Wathe built, only its own {@code knife} and {@code blackout} rows stay, untouched here
 * (their ids, prices, stock, cooldowns and callbacks), as the Bell Ringer's shop keeps Wathe's rows; the final list
 * then takes the 【联动-残月】 killers' 30% off the knife's price ({@code role.CrossoverKillerShopDiscount}, owner
 * 2026-12-11). Nothing is added, so
 * there is a shop only when Wathe built the killer shop at all. The static rope deployer, which the final list appends
 * to every killer shop after every listener, is kept out through its hook (the M67 follows only a grenade row, which
 * this shop never has). The mod then takes the {@code blackout} row out of every final shop list, the lights-off
 * being the tablet's sabotage now ({@code sabotage.SabotageShopFilter}); see {@link RemiliaServantRules#sells}. Runs on
 * both sides, as Wathe builds shops on both; the role is synced, so both answer the same.
 * 仆从的商店（所有者 2026-12-09：“仅能购买刀和关灯”；StarRailExpress 的左轮与手雷条目没有移植）：在 Wathe 构建的杀手商店中，只保留
 * 其自身的 {@code knife} 与 {@code blackout} 条目，在此原样不动（id、价格、库存、冷却与回调），与敲钟人的商店保留 Wathe 条目的做法
 * 相同；最终列表随后为刀的价格打【联动-残月】杀手的 7 折（{@code role.CrossoverKillerShopDiscount}，所有者 2026-12-11）。
 * 不新增任何条目，因此只有 Wathe 本就构建了杀手商店时才有商店。最终列表在所有监听器之后为每个杀手商店追加的包芯静力绳放置器经其钩子
 * 排除（M67 只跟随手雷条目，而本商店从不会有）。随后本模组会把 {@code blackout} 条目从所有最终商店列表中移除，因为关灯如今是平板的
 * 破坏（{@code sabotage.SabotageShopFilter}）；见 {@link RemiliaServantRules#sells}。Wathe 在双端构建商店，因此在双端执行；职业已
 * 同步，两端回答一致。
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
