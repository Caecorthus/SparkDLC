package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.ShopEntryAccessor;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The shop discount of the 【联动-残月】 killers (owner 2026-12-11: "残月-联动所有杀手商店里物品价格 -30%（除了静力绳）"):
 * every row in the shop of a killer role listed in {@link RoleListCategories#CROSSOVER_STARRAIL} is 30% cheaper, the
 * static rope deployer alone keeps its price. The roles are not named here: a role is in when its own feature service
 * listed it in that section and its base faction may use killer features (the killer shop's own access rule), so a
 * crossover killer added later gets the discount with its listRoles line; crossover civilians and neutrals with a shop
 * of their own (Jotaro, the Magic Apprentice, the Devil's Sister) are outside. Role alone decides, never a trait or
 * running state.
 * 【联动-残月】杀手的商店折扣（所有者 2026-12-11：“残月-联动所有杀手商店里物品价格 -30%（除了静力绳）”）：列在
 * {@link RoleListCategories#CROSSOVER_STARRAIL} 中的杀手职业，其商店的每个条目便宜 30%，只有包芯静力绳放置器保持原价。这里不点名
 * 任何职业：职业自己的功能服务把它列入该分区、且其基础阵营可以使用杀手功能（杀手商店自身的准入规则）即享有折扣，因此之后新增的
 * 联动杀手随其 listRoles 一行自动获得；自带商店的联动平民与中立（承太郎、魔法学徒、恶魔之妹）不在其内。只由职业决定，从不看词条
 * 或运行时状态。
 *
 * <p>The discount is a step of the final shop list ({@code FinalShopEntriesMixin}), after the M67 and before the static
 * rope deployer, so it covers whatever a shop ended up selling (a role's own rows, Wathe's killer rows, a trait's row,
 * the M67) and never moves a row: Wathe buys by index, and the step answers the same on both sides because the role is
 * synced. It changes the listed price, the number under every other discount: the broken-engine 20% off
 * ({@code sabotage.EngineEconomy}) is read through {@code ShopEntry.price()} from the new listed price, and a
 * Charisma-wrapped row is wrapped again around the repriced row, so the order is 30% off, then the engine's 20%, then
 * Charisma.
 * 折扣是最终商店列表（{@code FinalShopEntriesMixin}）中的一步，位于 M67 之后、包芯静力绳放置器之前，因此覆盖商店最终出售的一切
 * （职业自己的条目、Wathe 杀手条目、词条追加的条目、M67），且不挪动任何条目：Wathe 按下标购买，而职业已同步，两端回答一致。它改的
 * 是上架价，即其他折扣之下的那个数：动力损毁的 8 折（{@code sabotage.EngineEconomy}）经 {@code ShopEntry.price()} 从新的上架价
 * 读取，被魅力包装的条目则围绕改价后的条目重新包装，所以顺序是先 7 折，再动力 8 折，最后魅力。</p>
 */
public final class CrossoverKillerShopDiscount {
    /** Percent taken off every listed price. / 每个上架价减去的百分比。 */
    public static final int DISCOUNT_PERCENT = 30;

    private CrossoverKillerShopDiscount() {
    }

    /**
     * The listed price after the discount: {@code p - p * 30 / 100}, which is 0.7p rounded up, the broken-engine
     * discount's own rounding (75 → 53, 95 → 67, 100 → 70, 175 → 123); 0 stays 0 and prices under 4 do not change.
     * 折扣后的上架价：{@code p - p * 30 / 100}，即 0.7p 向上取整，与动力损毁折扣的取整方式相同（75 → 53、95 → 67、100 → 70、
     * 175 → 123）；0 仍是 0，低于 4 的价格不变。
     */
    public static int discountedPrice(int price) {
        return price <= 0 ? price : price - price * DISCOUNT_PERCENT / 100;
    }

    /**
     * Whether the shop of a player with {@code role} is discounted: a 【联动-残月】 role whose base faction may use
     * killer features. The real role, never a disguise or an alignment flip.
     * 持有 {@code role} 的玩家的商店是否打折：基础阵营可以使用杀手功能的【联动-残月】职业。只认真实职业，不认伪装或阵营翻转。
     */
    public static boolean applies(@Nullable Role role) {
        return role != null
                && RoleListCategories.isListedIn(role.identifier(), RoleListCategories.CROSSOVER_STARRAIL)
                && SparkFactionApi.capabilities(SparkFactionApi.resolveBaseFaction(role)).canUseKillerFeatures();
    }

    /**
     * The final shop list of {@code player} with every row but the static rope deployer repriced; {@code entries}
     * itself for anyone else. Rows keep their index, id, stock, cooldowns and purchase handler. Asked on both sides.
     * {@code player} 的最终商店列表，除包芯静力绳放置器外的每个条目都已改价；其他玩家原样返回 {@code entries}。条目的下标、id、
     * 库存、冷却与购买处理都不变。两端都会询问。
     */
    public static List<ShopEntry> applyToFinalEntries(PlayerEntity player, List<ShopEntry> entries) {
        if (player == null || entries == null || entries.isEmpty()
                || !applies(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return entries;
        }
        List<ShopEntry> result = new ArrayList<>(entries.size());
        for (ShopEntry entry : entries) {
            // The owner's one exception. The final list appends the deployer after this step; the id check also
            // covers a shop that lists the row itself. / 所有者指定的唯一例外。最终列表在这一步之后才追加放置器；按 id 判断
            // 同时覆盖自行上架该条目的商店。
            result.add(StaticRopeRules.SHOP_ENTRY_ID.equals(entry.id())
                    ? entry
                    : SparkTraitsApi.mapListedShopEntry(entry, CrossoverKillerShopDiscount::repriced));
        }
        return result;
    }

    /**
     * {@code listed} rebuilt at the discounted price, or itself when the discount changes nothing. The price is read
     * from Wathe's field, not {@code price()}: {@code price()} may already carry the broken-engine discount, which the
     * rebuilt row gets again through the same method.
     * 以折扣价重建的 {@code listed}；折扣不改变价格时原样返回。价格读取自 Wathe 的字段而不是 {@code price()}：{@code price()}
     * 可能已带上动力损毁折扣，而重建后的条目会经同一方法再得到一次。
     */
    private static ShopEntry repriced(ShopEntry listed) {
        int price = ((ShopEntryAccessor) listed).sparkdlc$listedPrice();
        int discounted = discountedPrice(price);
        if (discounted == price) {
            return listed;
        }
        return new ShopEntry.Builder(listed.id(), listed.displayStack(), discounted, listed.type())
                .actualStack(listed.getActualStack()).stock(listed.maxStock()).cooldown(listed.cooldownTicks())
                .initialCooldown(listed.initialCooldownTicks()).onBuy(listed::onBuy).build();
    }
}
