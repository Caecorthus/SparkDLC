package dev.caecorthus.sparkdlc.inventory;

import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;

import java.util.function.IntPredicate;

/**
 * Where a shop purchase that delivers its own item puts it: the slots the buyer can see. That is Wathe's hotbar
 * (Wathe's static {@code ShopEntry.insertStackInFreeSlot}, which stays hotbar-only for the psycho bat), then, while the
 * limited inventory applies ({@link LimitedInventoryScope}), the shown second row 27-35; never the hidden main slots
 * 9-26. Wathe's default {@code onBuy} gets the same fallback through {@code ShopEntrySecondRowMixin}, which calls
 * {@link #insertInSecondRow}. Uses {@code setStack} like Wathe, so insertStack guards (e.g. the Impostor trait) keep
 * their scope. Server side.
 * 自行交付物品的商店购买把物品放在哪里：买家看得见的栏位。先是 Wathe 的快捷栏（Wathe 静态方法
 * {@code ShopEntry.insertStackInFreeSlot}，为了狂暴球棒它仍只用快捷栏），然后在受限物品栏生效时
 * （{@link LimitedInventoryScope}）放进显示中的第二行 27-35；从不放进隐藏的主背包 9-26。Wathe 默认的 {@code onBuy} 经由
 * {@code ShopEntrySecondRowMixin} 调用 {@link #insertInSecondRow} 获得同样的回退。与 Wathe 一样使用 {@code setStack}，不改变
 * insertStack 拦截（如冒牌货词条）的范围。仅服务端。
 */
public final class LimitedInventoryDelivery {
    private static final int[] HOTBAR = slots(false);
    private static final int[] HOTBAR_AND_SECOND_ROW = slots(true);

    private LimitedInventoryDelivery() {
    }

    /**
     * Puts {@code stack} into the first empty hotbar slot, else into the first empty second-row slot while the limited
     * inventory applies; false when it fits nowhere (a shop handler then charges nothing).
     * 把 {@code stack} 放进第一个空快捷栏位；否则在受限物品栏生效时放进第二行第一个空栏位；都放不下时返回 false（商店处理随之
     * 不扣费）。
     */
    public static boolean insertInShownSlot(PlayerEntity player, ItemStack stack) {
        return ShopEntry.insertStackInFreeSlot(player, stack) || insertInSecondRow(player, stack);
    }

    /**
     * The second-row half of {@link #insertInShownSlot}: only while the limited inventory applies, into the first
     * empty slot of 27-35.
     * {@link #insertInShownSlot} 的第二行部分：仅在受限物品栏生效时，放进 27-35 中第一个空栏位。
     */
    public static boolean insertInSecondRow(PlayerEntity player, ItemStack stack) {
        if (!LimitedInventoryScope.appliesTo(player)) {
            return false;
        }
        PlayerInventory inventory = player.getInventory();
        int slot = LimitedInventoryRows.firstEmptySecondRowSlot(index -> inventory.getStack(index).isEmpty());
        if (slot < 0) {
            return false;
        }
        inventory.setStack(slot, stack);
        return true;
    }

    /**
     * The shown slots in delivery order: the hotbar 0-8, then the second row 27-35 while the limited inventory
     * applies. A fresh array the caller may keep.
     * 按交付顺序排列的显示栏位：快捷栏 0-8，受限物品栏生效时再加第二行 27-35。返回调用方可保留的新数组。
     */
    public static int[] shownSlots(PlayerEntity player) {
        return (LimitedInventoryScope.appliesTo(player) ? HOTBAR_AND_SECOND_ROW : HOTBAR).clone();
    }

    /**
     * The first of {@link #shownSlots} that passes {@code test}, or {@code -1}.
     * {@link #shownSlots} 中第一个满足 {@code test} 的栏位；没有则为 {@code -1}。
     */
    public static int firstShownSlot(PlayerEntity player, IntPredicate test) {
        for (int slot : shownSlots(player)) {
            if (test.test(slot)) {
                return slot;
            }
        }
        return -1;
    }

    /**
     * Whether {@link #insertInShownSlot} would find an empty slot.
     * {@link #insertInShownSlot} 是否能找到空栏位。
     */
    public static boolean hasFreeShownSlot(PlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        return firstShownSlot(player, slot -> inventory.getStack(slot).isEmpty()) >= 0;
    }

    private static int[] slots(boolean secondRow) {
        int[] slots = new int[secondRow ? 2 * LimitedInventoryRows.ROW_SIZE : LimitedInventoryRows.ROW_SIZE];
        int next = 0;
        for (int slot = 0; slot < LimitedInventoryRows.ROW_SIZE; slot++) {
            slots[next++] = slot;
        }
        if (secondRow) {
            for (int slot = LimitedInventoryRows.SECOND_ROW_START; slot < LimitedInventoryRows.SECOND_ROW_END; slot++) {
                slots[next++] = slot;
            }
        }
        return slots;
    }
}
