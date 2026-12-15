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
 * 9-26. Before any empty slot, a stackable item tops up the shown stacks it joins ({@link #topUpShownStacks}, asked at
 * the HEAD of Wathe's static). Wathe's default {@code onBuy} gets the same fallback through
 * {@code ShopEntrySecondRowMixin}, which calls
 * {@link #insertInSecondRow}. Uses {@code setStack} like Wathe, so insertStack guards (e.g. the Impostor trait) keep
 * their scope. Server side.
 * 自行交付物品的商店购买把物品放在哪里：买家看得见的栏位。先是 Wathe 的快捷栏（Wathe 静态方法
 * {@code ShopEntry.insertStackInFreeSlot}，为了狂暴球棒它仍只用快捷栏），然后在受限物品栏生效时
 * （{@link LimitedInventoryScope}）放进显示中的第二行 27-35；从不放进隐藏的主背包 9-26。占用任何空栏位之前，可堆叠物品先补充可合并的
 * 显示栏位堆叠（{@link #topUpShownStacks}，在 Wathe 静态方法的 HEAD 询问）。Wathe 默认的 {@code onBuy} 经由
 * {@code ShopEntrySecondRowMixin} 调用 {@link #insertInSecondRow} 获得同样的回退。与 Wathe 一样使用 {@code setStack}，不改变
 * insertStack 拦截（如冒牌货词条）的范围。仅服务端。
 */
public final class LimitedInventoryDelivery {
    private static final int[] HOTBAR = slots(false);
    private static final int[] HOTBAR_AND_SECOND_ROW = slots(true);

    private LimitedInventoryDelivery() {
    }

    /**
     * Tops up the shown stacks it joins ({@link #topUpShownStacks}, through Wathe's static), else puts {@code stack}
     * into the first empty hotbar slot, else into the first empty second-row slot while the limited inventory applies;
     * false when it fits nowhere (a shop handler then charges nothing).
     * 先补充可合并的显示栏位堆叠（{@link #topUpShownStacks}，经由 Wathe 的静态方法），否则放进第一个空快捷栏位；再否则在受限
     * 物品栏生效时放进第二行第一个空栏位；都放不下时返回 false（商店处理随之不扣费）。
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
     * Tops up the shown stacks that already hold {@code stack}'s item with the same components, in {@link #shownSlots}
     * order, with the whole of {@code stack}, so a stackable item a player gets joins the pile they already have before
     * it takes a slot of its own (owner 2026-12-14, "新获得的可堆叠的物品优先堆叠"). Wathe's
     * {@code ShopEntry.insertStackInFreeSlot} asks this first ({@code ShopEntryStackFirstMixin}), so every delivery
     * through it or {@link #insertInShownSlot} stacks. All or nothing: false, and nothing changed, unless every item of
     * {@code stack} fits. {@code stack} itself is left as it was, as when Wathe placed it, so a caller that reads it after
     * the delivery still sees the item it gave. Server side.
     * 用 {@code stack} 的全部数量补充显示栏位中已装着同一物品、同样组件的堆叠（按 {@link #shownSlots} 的顺序），让玩家新获得的
     * 可堆叠物品先并入已有的那一堆，再去占新的栏位（所有者 2026-12-14：“新获得的可堆叠的物品优先堆叠”）。Wathe 的
     * {@code ShopEntry.insertStackInFreeSlot} 先询问这里（{@code ShopEntryStackFirstMixin}），因此经由它或
     * {@link #insertInShownSlot} 的交付都会先堆叠。全有或全无：除非 {@code stack} 的每一件都放得下，否则返回 false 且不作改动。
     * {@code stack} 本身保持原样（与 Wathe 直接放入时一样），交付后仍读取它的调用方看到的仍是所给的物品。仅服务端。
     */
    public static boolean topUpShownStacks(PlayerEntity player, ItemStack stack) {
        if (stack.isEmpty() || !stack.isStackable() || roomInShownStacks(player, stack) < stack.getCount()) {
            return false;
        }
        PlayerInventory inventory = player.getInventory();
        int left = stack.getCount();
        for (int slot : shownSlots(player)) {
            ItemStack held = inventory.getStack(slot);
            if (left > 0 && joins(held, stack)) {
                int moved = Math.min(left, held.getMaxCount() - held.getCount());
                held.increment(moved);
                left -= moved;
            }
        }
        inventory.markDirty();
        return true;
    }

    /**
     * Whether {@code stack} can be delivered to a shown slot: whole into the stacks it joins
     * ({@link #topUpShownStacks}), or into an empty one ({@link #hasFreeShownSlot}).
     * {@code stack} 能否交付到显示栏位：整份并入可合并的堆叠（{@link #topUpShownStacks}），或放进一个空栏位
     * （{@link #hasFreeShownSlot}）。
     */
    public static boolean hasRoomFor(PlayerEntity player, ItemStack stack) {
        return hasFreeShownSlot(player)
                || stack.isStackable() && roomInShownStacks(player, stack) >= stack.getCount();
    }

    private static int roomInShownStacks(PlayerEntity player, ItemStack stack) {
        PlayerInventory inventory = player.getInventory();
        int room = 0;
        for (int slot : shownSlots(player)) {
            ItemStack held = inventory.getStack(slot);
            if (joins(held, stack)) {
                room += held.getMaxCount() - held.getCount();
            }
        }
        return room;
    }

    private static boolean joins(ItemStack held, ItemStack stack) {
        return !held.isEmpty() && held.getCount() < held.getMaxCount()
                && ItemStack.areItemsAndComponentsEqual(held, stack);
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
