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
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.List;

/**
 * The Devil's Sister's shop (owner text: "可购买刀、假枪、裹尸袋、德林加手枪、关灯、风弹"), her own rows at StarRailExpress's
 * prices, the knife and the derringer cut by the owner (2026-12-12): Wathe's knife 50, Wathe's body bag at Wathe's
 * 100, Wathe's derringer 300 and a vanilla wind charge 50. The
 * role alone decides, on both sides (the Maid Sakuya's pattern): trait rows are kept, the Charisma discount applies.
 * The fake revolver ("假枪") is not sold: no such item exists in Spark-era Wathe, NoellesRoles or this mod
 * ({@link FurandoruRules#FAKE_REVOLVER_PRICE}).
 *
 * <p>The blackout ("关灯") is not sold either (owner 2026-12-11): the lights sabotage was reworked into the sabotage
 * page of the killer tablet, and no shop sells Wathe's old blackout any more ({@code SabotageShopFilter} takes
 * Wathe's row out of every final shop list). Until then she had a row of her own that bought Wathe's raw blackout
 * past the sabotage system. She is no killer, so she has no sabotage page: she turns no lights off.</p>
 *
 * 恶魔之妹的商店（所有者原文：“可购买刀、假枪、裹尸袋、德林加手枪、关灯、风弹”），使用自己的条目与 StarRailExpress 的价格：Wathe 的
 * 刀 50、Wathe 的裹尸袋（Wathe 的 100）、Wathe 的德林加 300、原版风弹 50（刀与德林加由所有者于 2026-12-12 下调）。只按职业判定，两端一致（女仆长咲夜的写法）：保留词条
 * 条目，魅力折扣生效。假左轮（“假枪”）不出售：Spark 版 Wathe、NoellesRoles 与本模组都没有这件物品
 * （{@link FurandoruRules#FAKE_REVOLVER_PRICE}）。
 *
 * <p>停电（“关灯”）同样不出售（所有者 2026-12-11）：灯光破坏已重做为杀手平板的破坏页，任何商店都不再出售 Wathe 的旧停电
 * （{@code SabotageShopFilter} 把 Wathe 的那一行从所有最终商店列表移除）。在此之前她有一行自己的条目，绕过破坏系统购买 Wathe 的
 * 原始停电。她不是杀手，因此没有破坏页：她无法关灯。</p>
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
