package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearItems;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecShopPurchase;
import dev.caecorthus.sparkdlc.role.special.operator.OperatorRole;
import dev.caecorthus.sparkdlc.util.ShopStacks;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The Operator's inventory shop (owner 2026-12-05), four entries and nothing else:
 * <ul>
 *     <li>"Refill all weapon ammunition" and "refill own armor", {@link TeamFightRules#REFILL_PRICE} coins each. They
 *     hand out no item: their icons are display-only stacks, and a purchase that would change nothing is refused
 *     before it is charged.</li>
 *     <li>BEAR's M32A1 launcher for {@link TeamFightRules#LAUNCHER_PRICE} coins, empty and one per Operator, and one
 *     40 mm smoke round for {@link TeamFightRules#SMOKE_ROUND_PRICE}. The launcher fires smoke only, so it is not one
 *     of the launchers the loadout forbids. Both are BEAR's own items and behave as they do for BEAR; like every BEAR
 *     item they are taken from a player who dies or is reset.</li>
 * </ul>
 * Built by Wathe's {@code BuildShopEntries} on both sides, in the same order, because a purchase is sent as an index.
 * <p>
 * 干员的背包商店（所有者 2026-12-05），共四项，别无其他：
 * <ul>
 *     <li>“补充所有武器弹药”与“补充自身护甲”，各 {@link TeamFightRules#REFILL_PRICE} 金币。二者都不发放物品：图标只是用于展示的
 *     物品堆，不会带来任何变化的购买会在扣费前被拒绝。</li>
 *     <li>BEAR 的 M32A1 榴弹发射器，{@link TeamFightRules#LAUNCHER_PRICE} 金币，空膛、每名干员限一把；以及一发 40 毫米烟雾弹，
 *     {@link TeamFightRules#SMOKE_ROUND_PRICE} 金币。该发射器只能发射烟雾弹，因此不属于配装禁止的发射器。二者都是 BEAR 自己的
 *     物品，行为与 BEAR 使用时相同；与所有 BEAR 物品一样，玩家死亡或被重置时会被收回。</li>
 * </ul>
 * 由 Wathe 的 {@code BuildShopEntries} 在两端以相同顺序构建，因为购买是按下标发送的。
 */
public final class TeamFightShop {
    public static final String AMMO_ENTRY_ID = "team_fight_ammo";
    public static final String ARMOR_ENTRY_ID = "team_fight_armor";
    public static final String LAUNCHER_ENTRY_ID = "team_fight_m32a1";
    public static final String SMOKE_ROUND_ENTRY_ID = "team_fight_smoke_round_40mm";
    private static final Identifier AMMO_ICON = Identifier.of("tacz", "ammo_box");

    private TeamFightShop() {
    }

    static void register() {
        BuildShopEntries.EVENT.register(TeamFightShop::build);
    }

    private static void build(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (!GameWorldComponent.KEY.get(player.getWorld()).isRole(player, OperatorRole.ROLE)) {
            return;
        }
        context.clearEntries();
        context.addEntry(new ShopEntry.Builder(AMMO_ENTRY_ID, ammoIcon(), TeamFightRules.REFILL_PRICE,
                ShopEntry.Type.WEAPON)
                .onBuy(buyer -> buyer instanceof ServerPlayerEntity operator && refillAmmo(operator))
                .build());
        context.addEntry(new ShopEntry.Builder(ARMOR_ENTRY_ID,
                ShopStacks.display(new ItemStack(Items.IRON_CHESTPLATE), "shop.sparkdlc.team_fight_armor"),
                TeamFightRules.REFILL_PRICE, ShopEntry.Type.TOOL)
                .onBuy(buyer -> buyer instanceof ServerPlayerEntity operator && refillArmor(operator))
                .build());
        ShopEntry launcher = new ShopEntry.Builder(LAUNCHER_ENTRY_ID, BearItems.M32A1.getDefaultStack(),
                TeamFightRules.LAUNCHER_PRICE, ShopEntry.Type.WEAPON).build();
        context.addEntry(new ShopEntry.Builder(LAUNCHER_ENTRY_ID, BearItems.M32A1.getDefaultStack(),
                TeamFightRules.LAUNCHER_PRICE, ShopEntry.Type.WEAPON)
                .onBuy(buyer -> buyer instanceof ServerPlayerEntity operator && buyLauncher(operator, launcher))
                .build());
        ShopEntry round = new ShopEntry.Builder(SMOKE_ROUND_ENTRY_ID, BearItems.SMOKE_ROUND.getDefaultStack(),
                TeamFightRules.SMOKE_ROUND_PRICE, ShopEntry.Type.WEAPON).build();
        // As in BEAR's shop: the round tops up a stack the player already shows, else takes a free slot.
        // 与 BEAR 的商店相同：烟雾弹优先补进玩家已显示的同类物品堆，否则占用一个空位。
        context.addEntry(new ShopEntry.Builder(SMOKE_ROUND_ENTRY_ID, BearItems.SMOKE_ROUND.getDefaultStack(),
                TeamFightRules.SMOKE_ROUND_PRICE, ShopEntry.Type.WEAPON)
                .onBuy(buyer -> buyer instanceof ServerPlayerEntity operator
                        && UsecShopPurchase.buyRound(operator, round))
                .build());
    }

    // TACZ's ammo box where it is installed, a plain item otherwise; both sides run the same mods, so they agree.
    // 装有 TACZ 时用它的弹药箱，否则用一个普通物品；两端运行相同的模组，结果一致。
    private static ItemStack ammoIcon() {
        Item icon = Registries.ITEM.containsId(AMMO_ICON) ? Registries.ITEM.get(AMMO_ICON) : Items.IRON_NUGGET;
        return ShopStacks.display(new ItemStack(icon), "shop.sparkdlc.team_fight_ammo");
    }

    // True charges the price, false charges nothing. / 返回 true 则扣费，false 则不扣费。
    private static boolean refillAmmo(ServerPlayerEntity player) {
        if (TeamFightKit.refillAmmo(player)) {
            return true;
        }
        player.sendMessage(Text.translatable(TeamFightKit.carriesGun(player)
                ? "message.sparkdlc.team_fight.ammo_full" : "message.sparkdlc.team_fight.no_gun")
                .formatted(Formatting.RED), true);
        return false;
    }

    // One launcher per Operator: a second one would only take a slot. / 每名干员限一把发射器：第二把只会占用栏位。
    private static boolean buyLauncher(ServerPlayerEntity player, ShopEntry plain) {
        if (player.getInventory().containsAny(stack -> stack.isOf(BearItems.M32A1))) {
            player.sendMessage(Text.translatable("message.sparkdlc.team_fight.launcher_owned")
                    .formatted(Formatting.RED), true);
            return false;
        }
        return plain.onBuy(player);
    }

    private static boolean refillArmor(ServerPlayerEntity player) {
        // The set handed out this round, not the saved loadout's: one saved after the truce is the next round's.
        // 本局实际发放的护甲套，而不是已保存配装里的：非交战时间之后保存的配装属于下一局。
        String issued = TeamFightRoundComponent.KEY.get(player.getWorld()).issuedArmor(player.getUuid());
        List<ArmorSet> armorSets = TeamFightSettingsComponent.get(player.server).armorSets();
        if (TeamFightKit.refillArmor(player, Loadout.EMPTY.withArmorSet(issued), armorSets)) {
            return true;
        }
        player.sendMessage(Text.translatable(TeamFightLoadouts.find(armorSets, issued) == null
                ? "message.sparkdlc.team_fight.no_armor" : "message.sparkdlc.team_fight.armor_full")
                .formatted(Formatting.RED), true);
        return false;
    }
}
