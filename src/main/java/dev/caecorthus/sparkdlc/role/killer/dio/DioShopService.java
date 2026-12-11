/*
 * Derived from StarRailExpress RoleShopHandler (the DIO shop) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.dio;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitShopEntries;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * Dio's shop (owner 2026-12-09: "商店可购买飞刀、停电、撬锁器"), StarRailExpress's prices and order: the Throwing
 * Knife 120, the lockpick 95, the blackout 175, which the final list sells 30% off as for every 【联动-残月】 killer
 * (84, 67, 123; {@code role.CrossoverKillerShopDiscount}, owner 2026-12-11). The Throwing Knife is the existing
 * any-holder item, sold as it is.
 * The blackout row has an id of its own, the Devil's Sister's way: the sabotage filter takes a row called
 * {@code blackout} out of every shop; buying it turns the lights off through Wathe's {@code useBlackout} and puts the
 * row on a 3 s cooldown. Nothing of Wathe's killer shop is kept, and the static rope deployer that follows every killer
 * shop is excluded; rows a trait added (the Impostor's revolver) stay. Role alone decides, never running state: Wathe
 * builds the list on both sides and resolves a purchase by row index.
 * 迪奥的商店（所有者 2026-12-09：“商店可购买飞刀、停电、撬锁器”），沿用 StarRailExpress 的价格与顺序：飞刀 120、撬锁器 95、
 * 停电 175，最终列表与所有【联动-残月】杀手一样按 7 折出售（84、67、123；{@code role.CrossoverKillerShopDiscount}，所有者
 * 2026-12-11）。飞刀就是现有的“谁拿谁能用”物品，原样出售。停电条目使用自己的 id（恶魔之妹的做法）：破坏过滤器会把名为
 * {@code blackout} 的条目从所有商店中移除；购买它会经 Wathe 的 {@code useBlackout} 熄灯，并让该条目进入 3 秒冷却。Wathe 杀手商店的条目一概不保留，每个杀手商店之后追加的
 * 静力绳部署器也被排除；词条添加的条目（冒名顶替者的左轮）保留。只由职业决定，从不读取运行时状态：Wathe 在两端构建列表，并按
 * 行号结算购买。
 */
public final class DioShopService {
    private static boolean registered;

    private DioShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        StaticRopeService.registerExclusion(DioShopService::isDio);
        BuildShopEntries.EVENT.register(DioShopService::buildEntries);
    }

    private static boolean isDio(PlayerEntity player) {
        return DioRules.isDio(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    private static void buildEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (!isDio(player)) {
            return;
        }
        List<ShopEntry> traitEntries = TraitShopEntries.capture(context);
        context.clearEntries();
        add(player, context, item(DioRules.THROWING_KNIFE_ENTRY_ID, SparkDlcItems.throwingKnife(),
                DioRules.THROWING_KNIFE_PRICE).build());
        add(player, context, item(DioRules.LOCKPICK_ENTRY_ID, WatheItems.LOCKPICK, DioRules.LOCKPICK_PRICE).build());
        add(player, context, item(DioRules.BLACKOUT_ENTRY_ID, WatheItems.BLACKOUT, DioRules.BLACKOUT_PRICE)
                .cooldown(DioRules.BLACKOUT_ROW_COOLDOWN_TICKS)
                .onBuy(PlayerShopComponent::useBlackout)
                .build());
        TraitShopEntries.restore(context, traitEntries);
    }

    private static void add(PlayerEntity player, BuildShopEntries.ShopContext context, ShopEntry entry) {
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, entry));
    }

    private static ShopEntry.Builder item(String id, Item item, int price) {
        return new ShopEntry.Builder(id, new ItemStack(item), price, ShopEntry.Type.TOOL);
    }
}
