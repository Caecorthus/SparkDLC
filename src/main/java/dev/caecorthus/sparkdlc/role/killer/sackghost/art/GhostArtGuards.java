package dev.caecorthus.sparkdlc.role.killer.sackghost.art;

import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArtItem;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

/**
 * Where a ghost art may be, decided by the ITEM alone (never by who holds it): an art lives in a player's own
 * inventory and nowhere else. Dropping one destroys it (drop key, a throw out of the inventory, a death); it cannot be
 * moved into a container, a bundle or shulker box ({@code GhostArtItem.canBeNested}), a decorated pot, an item frame,
 * an armour stand or an allay; a dead player's arts are deleted instead of dropped; every art is deleted when the
 * round ends. Nothing takes an art from a living holder. Recognised by class, so the checks are safe before registry
 * lookups; no creative exemption. Used by the guard mixins in {@code mixin.role.killer.sackghost} and
 * {@link GhostArtFeature}.
 * 诡物可以在哪里，只由物品本身决定（从不看谁持有）：诡物只存在于玩家自己的背包中。丢弃即销毁（丢弃键、从背包抛出、死亡）；不能移入
 * 容器、收纳袋或潜影盒（{@code GhostArtItem.canBeNested}）、饰纹陶罐、物品展示框、盔甲架或悦灵；死者的诡物被删除而不是掉落；回合结束
 * 时删除所有诡物。没有任何东西会从存活的持有者手里收走诡物。按物品类识别，因此不依赖注册表获取；没有创造模式豁免。供
 * {@code mixin.role.killer.sackghost} 中的防护 mixin 与 {@link GhostArtFeature} 使用。
 */
public final class GhostArtGuards {
    private GhostArtGuards() {
    }

    public static boolean isArt(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof GhostArtItem;
    }

    /** The art of a stack, or null. / 物品堆对应的诡物；不是诡物则为 null。 */
    public static @Nullable GhostArt artOf(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof GhostArtItem item ? item.art() : null;
    }

    /** Excludes the arts from Wathe's death-drop loop. / 将诡物排除出 Wathe 死亡掉落流程。 */
    public static boolean blocksDeathDrop(@Nullable ItemStack stack) {
        return isArt(stack);
    }

    /** Item frames, armour stands and allays would keep the held stack. / 物品展示框、盔甲架与悦灵会收走手持物品。 */
    public static boolean blocksEntityUse(@Nullable ItemStack held, @Nullable Entity target) {
        return isArt(held) && target != null && BoundItemRules.takesHeldStack(target.getClass());
    }

    /** Decorated pot counterpart, asked by {@code DecoratedPotBlockGhostArtMixin}. / 饰纹陶罐版本。 */
    public static boolean blocksBlockUse(@Nullable ItemStack held, @Nullable BlockState target) {
        return isArt(held) && target != null && BoundItemRules.takesHeldStack(target.getBlock().getClass());
    }

    /**
     * Server slot-click veto. Gathers side-effect-free facts from the live handler and decides through the pure
     * {@link #blocksSlotClick(boolean, SlotActionType, boolean)}.
     * 服务端栏位点击否决。从当前界面收集无副作用的事实，再交由纯函数判定。
     */
    public static boolean blocksSlotClick(@Nullable PlayerEntity player, int slotIndex, int button,
                                          @Nullable SlotActionType actionType) {
        if (player == null || actionType == null) {
            return false;
        }
        ScreenHandler handler = player.currentScreenHandler;
        PlayerInventory inventory = player.getInventory();
        boolean involved = isArt(handler.getCursorStack());
        if (!involved && slotIndex >= 0 && slotIndex < handler.slots.size()) {
            involved = isArt(handler.slots.get(slotIndex).getStack());
        }
        // For SWAP the button is the PlayerInventory index of the other side: hotbar 0..8, or 40 for the offhand.
        // SWAP 时 button 为另一侧的 PlayerInventory 下标：快捷栏 0..8，副手为 40。
        if (!involved && actionType == SlotActionType.SWAP && button >= 0 && button < inventory.size()) {
            involved = isArt(inventory.getStack(button));
        }
        return blocksSlotClick(handler == player.playerScreenHandler, actionType, involved);
    }

    /**
     * Pure: a click that involves an art (on the cursor, in the clicked slot, or as the other side of a swap) is
     * refused when it is a creative clone, or when the open screen is anything but the player's own inventory: there
     * every route (click, shift-click, swap, drag) could leave the art in the container. In the player's own
     * inventory every click is allowed; a throw there destroys the art ({@code PlayerEntityGhostArtDropMixin}).
     * 纯函数：涉及诡物的点击（在光标上、在被点击的栏位里，或作为交换的另一侧）在以下情况被拒绝：创造模式复制；或打开的界面不是玩家自己的
     * 背包，因为那里的每条途径（点击、Shift 点击、交换、拖拽）都可能把诡物留在容器里。在玩家自己的背包里所有点击都允许；在那里抛出会销毁
     * 诡物（{@code PlayerEntityGhostArtDropMixin}）。
     */
    public static boolean blocksSlotClick(boolean ownInventoryScreen, SlotActionType action, boolean artInvolved) {
        return artInvolved && (action == SlotActionType.CLONE || !ownInventoryScreen);
    }

    /** How many arts {@code player} holds: the whole inventory and the cursor. / 玩家持有的诡物数：整个背包与光标。 */
    public static int count(PlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        int count = isArt(player.currentScreenHandler.getCursorStack()) ? 1 : 0;
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (isArt(inventory.getStack(slot))) {
                count++;
            }
        }
        return count;
    }

    /**
     * Deletes every art a player holds: inventory, cursor, open screen slots and the 2x2 crafting grid. Only for a
     * player who is not playing and alive (a death, the round's end); true when something was deleted.
     * 删除玩家身上所有诡物：背包、光标、已打开界面的栏位与 2x2 合成格。只用于不在局或已死亡的玩家（死亡、回合结束）；确有删除时为 true。
     */
    public static boolean strip(ServerPlayerEntity player) {
        boolean changed = clear(player.getInventory());
        ScreenHandler open = player.currentScreenHandler;
        if (isArt(open.getCursorStack())) {
            open.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        for (Slot slot : open.slots) {
            if (!(slot.inventory instanceof PlayerInventory) && isArt(slot.getStack())) {
                slot.setStack(ItemStack.EMPTY);
                changed = true;
            }
        }
        changed |= clear(player.playerScreenHandler.getCraftingInput());
        if (changed) {
            player.getInventory().markDirty();
            open.syncState();
        }
        return changed;
    }

    private static boolean clear(Inventory inventory) {
        boolean changed = false;
        for (int index = 0; index < inventory.size(); index++) {
            if (isArt(inventory.getStack(index))) {
                inventory.setStack(index, ItemStack.EMPTY);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Discards every item entity of {@code world} that holds an art (none comes from a player's drop; a command or a
     * dispenser could still make one). / 丢弃 {@code world} 中所有装着诡物的物品实体（玩家丢弃不会产生；命令或发射器仍可能产生）。
     */
    public static int discardItemEntities(ServerWorld world) {
        int discarded = 0;
        for (ItemEntity entity : world.getEntitiesByType(EntityType.ITEM, item -> isArt(item.getStack()))) {
            entity.discard();
            discarded++;
        }
        return discarded;
    }
}
