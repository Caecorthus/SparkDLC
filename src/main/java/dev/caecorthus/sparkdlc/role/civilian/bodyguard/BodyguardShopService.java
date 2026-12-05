package dev.caecorthus.sparkdlc.role.civilian.bodyguard;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardGearComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ShopStacks;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;

/**
 * The Bodyguard's shop: the vest (200, chest armour) and the Democracy Shield (100), each once per round.
 * Wathe opens a shop for any role that gets entries, and buys by index, so the list only depends on the synced role.
 * Not gated on being alive: Wathe caches stock(1) from this list before the round turns ACTIVE.
 * 保镖商店：防弹衣（200，买下即穿）与民主盾牌（100），每局各限购一次。Wathe 只要构建出条目就开放商店，并按下标购买，
 * 所以列表只取决于已同步的身份。不检查存活：Wathe 在对局变为 ACTIVE 前就从此列表缓存 stock(1)。
 */
public final class BodyguardShopService {
    private static boolean registered;

    private BodyguardShopService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(BodyguardShopService::buildShopEntries);
    }

    private static void buildShopEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (!BodyguardRules.isBodyguard(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        Item vest = SparkDlcItems.bodyguardVest();
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, new ShopEntry.Builder(
                BodyguardRules.VEST_ENTRY_ID,
                ShopStacks.display(vest.getDefaultStack(), "shop.sparkdlc.bodyguard_vest"),
                BodyguardRules.VEST_PRICE,
                ShopEntry.Type.TOOL
        ).actualStack(vest.getDefaultStack()).stock(BodyguardRules.ENTRY_STOCK)
                .onBuy(BodyguardShopService::buyVest).build()));
        Item shield = SparkDlcItems.democracyShield();
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, new ShopEntry.Builder(
                BodyguardRules.SHIELD_ENTRY_ID,
                ShopStacks.display(shield.getDefaultStack(), "shop.sparkdlc.democracy_shield"),
                BodyguardRules.SHIELD_PRICE,
                ShopEntry.Type.TOOL
        ).actualStack(shield.getDefaultStack()).stock(BodyguardRules.ENTRY_STOCK)
                .onBuy(BodyguardShopService::buyShield).build()));
    }

    /**
     * Server purchase handlers (PlayerShopComponent.tryBuy): true charges the price, false charges nothing. The
     * component caps hold even for a mid-round Bodyguard, whose stock was never cached.
     * 服务端购买处理（PlayerShopComponent.tryBuy）：返回 true 扣费，false 不扣费。组件上限对局中才成为保镖、
     * 未缓存库存的玩家同样有效。
     */
    private static boolean buyVest(PlayerEntity buyer) {
        // A real chest piece: it lands in the hotbar (else the shown second row) and only protects once put on (owner
        // rule 2026-10-08). 真正的胸甲：放进快捷栏（否则放进显示的第二行），穿上后才生效（所有者规则 2026-10-08）。
        BodyguardGearComponent gear = BodyguardGearComponent.KEY.get(buyer);
        Item vest = SparkDlcItems.bodyguardVest();
        if (gear.isVestBought() || buyer.getInventory().contains(stack -> stack.isOf(vest))) {
            return false;
        }
        if (!LimitedInventoryDelivery.insertInShownSlot(buyer, vest.getDefaultStack())) {
            return false;
        }
        gear.markVestBought();
        return true;
    }

    private static boolean buyShield(PlayerEntity buyer) {
        BodyguardGearComponent gear = BodyguardGearComponent.KEY.get(buyer);
        Item shield = SparkDlcItems.democracyShield();
        if (gear.isShieldBought() || buyer.getInventory().contains(stack -> stack.isOf(shield))) {
            return false;
        }
        if (!LimitedInventoryDelivery.insertInShownSlot(buyer, shield.getDefaultStack())) {
            return false;
        }
        gear.markShieldBought();
        return true;
    }
}
