package dev.caecorthus.sparkdlc.role.witch.potiongunner;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.role.witch.accomplice.shop.AccompliceShopRules;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Potion Gunner shop: the plain Accomplice list without the revolver, then the four shells. Shell display stacks are
 * our own items, never {@code wathe:grenade}, so the M67 is never appended here. The tablet is never sold; it is issued
 * free to the witch faction.
 * 药炮手商店：普通共犯条目去掉左轮，再追加四种炮弹。炮弹展示物品是本模组物品，从不是 {@code wathe:grenade}，因此这里不
 * 会追加 M67。平板从不出售，免费发放给魔女阵营。
 */
public final class PotionGunnerShopRules {
    /** Accomplice entry the Potion Gunner never sells. / 药炮手不出售的共犯条目。 */
    public static final String REMOVED_ACCOMPLICE_ENTRY = "revolver";

    private PotionGunnerShopRules() {
    }

    public static List<ShopEntry> entries() {
        List<ShopEntry> entries = new ArrayList<>(AccompliceShopRules.entriesWithout(REMOVED_ACCOMPLICE_ENTRY));
        for (PotionShellType type : PotionShellType.values()) {
            entries.add(new ShopEntry.Builder(
                    type.shopEntryId(),
                    new ItemStack(SparkDlcItems.potionShell(type)),
                    type.price(),
                    ShopEntry.Type.WEAPON
            ).onBuy(player -> giveShell(player, type)).build());
        }
        return List.copyOf(entries);
    }

    /**
     * Shells stack up to {@link PotionGunnerRules#SHELL_MAX_STACK}: a purchase tops up an existing same-type stack in a
     * shown slot first, then takes an empty shown slot; the shown slots are the hotbar, then the limited inventory's
     * second row ({@link LimitedInventoryDelivery#shownSlots}). Loading works from any shown slot, so a shell in the
     * second row is as usable as one in the hotbar.
     * 炮弹最多叠 {@link PotionGunnerRules#SHELL_MAX_STACK} 发：购买先补到显示栏位里同类未满的一堆，再占一个空的显示栏位；
     * 显示栏位即快捷栏，然后是受限物品栏的第二行（{@link LimitedInventoryDelivery#shownSlots}）。在任何显示栏位都能装填，
     * 因此第二行的炮弹与快捷栏里的一样可用。
     */
    public static boolean giveShell(PlayerEntity player, PotionShellType type) {
        PlayerInventory inventory = player.getInventory();
        int[] shown = LimitedInventoryDelivery.shownSlots(player);
        for (int slot : shown) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.isOf(SparkDlcItems.potionShell(type)) && stack.getCount() < stack.getMaxCount()) {
                stack.increment(1);
                return true;
            }
        }
        for (int slot : shown) {
            if (inventory.getStack(slot).isEmpty()) {
                inventory.setStack(slot, new ItemStack(SparkDlcItems.potionShell(type)));
                return true;
            }
        }
        return false;
    }
}
