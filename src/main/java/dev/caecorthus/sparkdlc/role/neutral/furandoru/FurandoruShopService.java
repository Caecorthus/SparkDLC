/*
 * Derived from StarRailExpress RoleShopHandler (the Furandoru shop) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.item.gun.DestructionDerringer;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitShopEntries;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.List;

/**
 * The Devil's Sister's shop (owner text: "可购买刀、假枪、裹尸袋、德林加手枪、关灯、风弹"), her own rows at StarRailExpress's
 * prices: Wathe's knife 130, Wathe's body bag at Wathe's 100, Wathe's derringer 400, a blackout at Wathe's price
 * ({@code GameConstants.getBlackoutPrice}) with Wathe's five-minute row cooldown, and a vanilla wind charge 50. The
 * role alone decides, on both sides (the Maid Sakuya's pattern): trait rows are kept, the Charisma discount applies.
 * The fake revolver ("假枪") is not sold: no such item exists in Spark-era Wathe, NoellesRoles or this mod
 * ({@link FurandoruRules#FAKE_REVOLVER_PRICE}).
 *
 * <p>The blackout row has its own id: every row whose id is exactly {@code blackout} is removed from every final shop
 * list ({@code SabotageShopFilter}: the killers' lights sabotage lives on their tablet). She is no killer and has no
 * tablet, so her row buys Wathe's own blackout ({@code PlayerShopComponent.useBlackout}), not the sabotage outage.</p>
 *
 * 恶魔之妹的商店（所有者原文：“可购买刀、假枪、裹尸袋、德林加手枪、关灯、风弹”），使用自己的条目与 StarRailExpress 的价格：Wathe 的
 * 刀 130、Wathe 的裹尸袋（Wathe 的 100）、Wathe 的德林加 400、按 Wathe 价格（{@code GameConstants.getBlackoutPrice}）并带 Wathe
 * 五分钟条目冷却的停电、原版风弹 50。只按职业判定，两端一致（女仆长咲夜的写法）：保留词条条目，魅力折扣生效。假左轮（“假枪”）不出售：
 * Spark 版 Wathe、NoellesRoles 与本模组都没有这件物品（{@link FurandoruRules#FAKE_REVOLVER_PRICE}）。
 *
 * <p>停电一行使用自己的 id：id 恰为 {@code blackout} 的行会被从所有最终商店列表移除（{@code SabotageShopFilter}：杀手的灯光破坏在
 * 他们的平板上）。她不是杀手，也没有平板，因此她的这一行购买的是 Wathe 自己的停电（{@code PlayerShopComponent.useBlackout}），
 * 而不是破坏系统的熄灯。</p>
 */
public final class FurandoruShopService {
    private static boolean registered;

    private FurandoruShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(FurandoruShopService::buildEntries);
    }

    /**
     * Role alone decides, never running state: Wathe builds the list on both sides, also while the round is STARTING.
     * 只按职业判定，绝不依赖运行状态：Wathe 在两端构建列表，对局仍处于 STARTING 时也一样。
     */
    private static void buildEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (!FurandoruRules.isFurandoru(game.getRole(player))) {
            return;
        }
        // Trait shop entries (e.g. the Impostor revolver) may already be present; keep them across the rebuild.
        // 词条商店条目（如内鬼左轮）可能已先加入；重建时保留它们。
        List<ShopEntry> preservedTraitEntries = TraitShopEntries.capture(context);
        context.clearEntries();
        add(player, context, item(FurandoruRules.KNIFE_ENTRY_ID, WatheItems.KNIFE, FurandoruRules.KNIFE_PRICE,
                ShopEntry.Type.WEAPON).build());
        add(player, context, item(FurandoruRules.BODY_BAG_ENTRY_ID, WatheItems.BODY_BAG, FurandoruRules.BODY_BAG_PRICE,
                ShopEntry.Type.TOOL).build());
        // Her derringer is StarRailExpress's: the marked stack reaches 20 blocks and reloads on a hit, for any holder.
        // 她的德林加沿用残月的：带标记的物品堆射程 20 格、命中即装填，谁持有谁生效。
        add(player, context, new ShopEntry.Builder(FurandoruRules.DERRINGER_ENTRY_ID, DestructionDerringer.stack(),
                FurandoruRules.DERRINGER_PRICE, ShopEntry.Type.WEAPON).build());
        add(player, context, item(FurandoruRules.BLACKOUT_ENTRY_ID, WatheItems.BLACKOUT,
                GameConstants.getBlackoutPrice(game.getStartingKillerCount()), ShopEntry.Type.TOOL)
                .cooldown(FurandoruRules.BLACKOUT_ROW_COOLDOWN_TICKS)
                .onBuy(PlayerShopComponent::useBlackout)
                .build());
        add(player, context, item(FurandoruRules.WIND_CHARGE_ENTRY_ID, Items.WIND_CHARGE,
                FurandoruRules.WIND_CHARGE_PRICE, ShopEntry.Type.WEAPON).build());
        TraitShopEntries.restore(context, preservedTraitEntries);
    }

    private static void add(PlayerEntity player, BuildShopEntries.ShopContext context, ShopEntry entry) {
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, entry));
    }

    private static ShopEntry.Builder item(String id, Item item, int price, ShopEntry.Type type) {
        return new ShopEntry.Builder(id, new ItemStack(item), price, type);
    }
}
