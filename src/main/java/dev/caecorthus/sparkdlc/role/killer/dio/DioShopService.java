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
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * Dio's shop (owner 2026-12-09: "商店可购买飞刀、停电、撬锁器"), StarRailExpress's order: the Throwing Knife, a crossover
 * item, at StarRailExpress's 120 (owner 2026-12-11) for the first of a round and at 150 for every later one (owner
 * 2026-12-16, two rows: the 120 row with a stock of one, then the 150 row), and the lockpick at Wathe's 50, the price every
 * killer pays (owner 2026-12-11: an item the mod already had keeps its price in a crossover shop). The Throwing Knife is
 * the existing any-holder item, sold as it is. The blackout ("停电", 175 in StarRailExpress) is not sold (owner 2026-12-11): the lights sabotage was
 * reworked into the sabotage page of the killer tablet, no shop sells Wathe's old blackout any more
 * ({@code SabotageShopFilter}), and Dio, a killer, turns the lights off on that page like every killer. Until then a
 * row with an id of its own bought Wathe's raw blackout past the sabotage system. Nothing of Wathe's killer shop is
 * kept, and the static rope deployer that follows every killer shop is excluded; rows a trait added (the Impostor's
 * revolver) stay. Role alone decides, never running state: Wathe builds the list on both sides and resolves a purchase
 * by row index.
 * 迪奥的商店（所有者 2026-12-09：“商店可购买飞刀、停电、撬锁器”），沿用 StarRailExpress 的顺序：飞刀是联动物品，每局第一把沿用
 * 原价 120（所有者 2026-12-11），之后每把 150（所有者 2026-12-16，共两行：库存为一的 120 行，随后是 150 行）；
 * 撬锁器按 Wathe 的 50，与每名杀手相同（所有者 2026-12-11：本模组原本就有的物品在
 * 联动商店中沿用其价格）。飞刀就是现有的“谁拿谁能用”物品，原样出售。停电（StarRailExpress 中为 175）不出售（所有者 2026-12-11）：灯光破坏已重做为杀手
 * 平板的破坏页，任何商店都不再出售 Wathe 的旧停电（{@code SabotageShopFilter}）；迪奥是杀手，与每名杀手一样在该页关灯。在此之前
 * 有一行使用自己 id 的条目，绕过破坏系统购买 Wathe 的原始停电。Wathe 杀手商店的条目一概不保留，每个杀手商店之后追加的静力绳
 * 部署器也被排除；词条添加的条目（冒名顶替者的左轮）保留。只由职业决定，从不读取运行时状态：Wathe 在两端构建列表，并按行号结算
 * 购买。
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
        // 45 s opening cooldown on both knife rows (owner 2026-12-12): no stab and no throw in the first 45 s.
        // 两行飞刀条目的 45 秒开局冷却（所有者 2026-12-12）：开局 45 秒内既不能刺击也不能投掷。
        add(player, context, item(DioRules.THROWING_KNIFE_ENTRY_ID, SparkDlcItems.throwingKnife(),
                DioRules.THROWING_KNIFE_PRICE)
                .initialCooldown(DioRules.THROWING_KNIFE_OPENING_COOLDOWN_TICKS)
                .stock(DioRules.THROWING_KNIFE_FIRST_STOCK).build());
        add(player, context, item(DioRules.THROWING_KNIFE_LATER_ENTRY_ID, SparkDlcItems.throwingKnife(),
                DioRules.THROWING_KNIFE_LATER_PRICE)
                .initialCooldown(DioRules.THROWING_KNIFE_OPENING_COOLDOWN_TICKS).build());
        add(player, context, item(DioRules.LOCKPICK_ENTRY_ID, WatheItems.LOCKPICK, DioRules.LOCKPICK_PRICE).build());
        TraitShopEntries.restore(context, traitEntries);
    }

    private static void add(PlayerEntity player, BuildShopEntries.ShopContext context, ShopEntry entry) {
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, entry));
    }

    private static ShopEntry.Builder item(String id, Item item, int price) {
        return new ShopEntry.Builder(id, new ItemStack(item), price, ShopEntry.Type.TOOL);
    }
}
