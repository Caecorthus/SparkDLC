package dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;
import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenRules;
import dev.caecorthus.sparkdlc.util.GiveCommandDropScope;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntPredicate;

/**
 * Keeps exactly one Wither Gohei on a living Witch Maiden who has unlocked the Mini Wither. A full inventory at unlock
 * is retried by the periodic sweep. Owner 2026-12-01 ("凡是单独作为物品永远不绑定角色"): the Gohei is bound to its holder's
 * life, never to the role, so a living participant of another role who holds one keeps it; the sweep strips only a
 * match participant who is not playing and alive ({@link #sweepAction}).
 * 让已解锁小凋灵的存活巫女身上恰好有一把凋灵御币。解锁时背包已满的情况由定期清扫重试。所有者 2026-12-01
 * （“凡是单独作为物品永远不绑定角色”）：御币只绑定持有者的生命，从不绑定职业，因此持有御币的其他职业存活参与者继续持有；
 * 清扫只收走不在局或已死亡的对局参与者（{@link #sweepAction}）。
 */
public final class WitherGoheiLoadoutService {
    static final int NO_SLOT = -1;

    private WitherGoheiLoadoutService() {
    }

    /**
     * What one sweep does to a match participant: RECONCILE keeps exactly one Gohei, LEAVE touches nothing, STRIP
     * removes every copy.
     * 一次清扫对一名对局参与者的处理：RECONCILE 保持恰好一把御币，LEAVE 完全不动，STRIP 移除每一份。
     */
    enum SweepAction {
        RECONCILE,
        LEAVE,
        STRIP
    }

    /**
     * Pure: a participant who is not playing and alive is stripped whatever the role; the living Witch Maiden with the
     * Wither unlocked ({@code entitled}, {@link #mayHold}) is reconciled to her one Gohei; any other living holder is
     * left alone.
     * 纯函数：不在局或已死亡的参与者无论职业都被收走；已解锁小凋灵的存活巫女（{@code entitled}，{@link #mayHold}）被校正为
     * 恰好一把御币；其他存活持有者完全不动。
     */
    static SweepAction sweepAction(boolean playingAndAlive, boolean entitled) {
        if (!playingAndAlive) {
            return SweepAction.STRIP;
        }
        return entitled ? SweepAction.RECONCILE : SweepAction.LEAVE;
    }

    /** Runs {@link #sweepAction} for a match participant. / 对一名对局参与者执行 {@link #sweepAction}。 */
    public static void sweep(ServerPlayerEntity player) {
        switch (sweepAction(GameFunctions.isPlayerPlayingAndAlive(player), mayHold(player))) {
            case RECONCILE -> ensureGohei(player);
            case STRIP -> stripAll(player);
            case LEAVE -> {
            }
        }
    }

    /**
     * Whose Gohei the role reconciles (granted, kept at one): a living, playing Witch Maiden with the Wither unlocked.
     * It no longer decides who may keep or fire one.
     * 职业为谁校正御币（发放、保持一把）：已解锁小凋灵、存活且在局的巫女。它不再决定谁能保留或使用御币。
     */
    public static boolean mayHold(@Nullable PlayerEntity player) {
        return player != null
                && WitchMaidenRules.isWitchMaiden(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && MiniWitherPlayerComponent.KEY.get(player).isUnlocked();
    }

    /**
     * Keeps the first Gohei found (hotbar, then the rest of the inventory, then the cursor), moves it into a shown slot
     * when it sits hidden, creates one when missing, and removes every other copy.
     * 保留找到的第一把御币（先快捷栏，再背包其余位置，最后光标），位于隐藏栏位时移入显示栏位，缺失时创建，并移除其他所有副本。
     */
    public static void ensureGohei(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        ScreenHandler handler = player.currentScreenHandler;
        boolean changed = false;
        int keeper = NO_SLOT;
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (WitherGoheiInventoryRules.isGohei(inventory.getStack(slot))) {
                keeper = slot;
                break;
            }
        }
        boolean cursorKept = keeper == NO_SLOT && WitherGoheiInventoryRules.isGohei(handler.getCursorStack());
        if (keeper != NO_SLOT && !isShown(keeper)) {
            int moved = placementSlot(slot -> inventory.getStack(slot).isEmpty());
            if (moved != NO_SLOT && isShown(moved)) {
                inventory.setStack(moved, inventory.getStack(keeper));
                inventory.setStack(keeper, ItemStack.EMPTY);
                keeper = moved;
                changed = true;
            }
        } else if (keeper == NO_SLOT && !cursorKept) {
            int target = placementSlot(slot -> inventory.getStack(slot).isEmpty());
            if (target != NO_SLOT) {
                inventory.setStack(target, new ItemStack(SparkDlcItems.witherGohei()));
                keeper = target;
                changed = true;
            }
        }
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (slot != keeper && WitherGoheiInventoryRules.isGohei(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (!cursorKept && WitherGoheiInventoryRules.isGohei(handler.getCursorStack())) {
            handler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        for (Slot slot : handler.slots) {
            if (slot.inventory != inventory && WitherGoheiInventoryRules.isGohei(slot.getStack())) {
                slot.setStack(ItemStack.EMPTY);
                changed = true;
            }
        }
        finish(player, changed);
    }

    /** Removes every Gohei: inventory, cursor and open handler slots. / 移除所有御币：背包、光标与已打开界面的栏位。 */
    public static void stripAll(ServerPlayerEntity player) {
        boolean changed = false;
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (WitherGoheiInventoryRules.isGohei(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        ScreenHandler handler = player.currentScreenHandler;
        if (WitherGoheiInventoryRules.isGohei(handler.getCursorStack())) {
            handler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        for (Slot slot : handler.slots) {
            if (WitherGoheiInventoryRules.isGohei(slot.getStack())) {
                slot.setStack(ItemStack.EMPTY);
                changed = true;
            }
        }
        finish(player, changed);
    }

    /**
     * Player drop HEAD on both sides; true cancels the drop. On the server the stack goes back into the inventory of a
     * living free holder (not a match participant) or a playing, living participant of any role
     * ({@link BoundItemRules#keepsRefusedDrop}), and is destroyed for a participant who is not playing and alive.
     * 双端玩家丢弃方法 HEAD；返回 true 即取消丢弃。服务端为存活的自由持有者（非对局参与者）或任何职业的在局存活参与者放回背包
     * （{@link BoundItemRules#keepsRefusedDrop}），不在局或已死亡的参与者的副本直接销毁。
     */
    public static boolean interceptDrop(PlayerEntity player, ItemStack stack) {
        if (!WitherGoheiInventoryRules.isGohei(stack)) {
            return false;
        }
        if (player instanceof ServerPlayerEntity serverPlayer) {
            if (GiveCommandDropScope.isCosmeticCopy(stack)) {
                return true;
            }
            ItemStack copy = stack.copy();
            stack.setCount(0);
            if (BoundItemRules.keepsRefusedDrop(serverPlayer.isAlive(), OffMatchUse.isMatchParticipant(serverPlayer),
                    GameFunctions.isPlayerPlayingAndAlive(serverPlayer))) {
                PlayerInventory inventory = serverPlayer.getInventory();
                int slot = placementSlot(index -> inventory.getStack(index).isEmpty());
                if (slot != NO_SLOT) {
                    inventory.setStack(slot, copy);
                } else {
                    stack.setCount(copy.getCount());
                }
                inventory.markDirty();
            }
        }
        return true;
    }

    /**
     * The leftmost empty hotbar slot, else the first empty second-row slot, else the first empty hidden main slot;
     * never the offhand or armor.
     * 最左侧空快捷栏位，否则第二行第一个空栏位，否则第一个空的隐藏主背包栏位；从不放入副手或盔甲栏。
     */
    static int placementSlot(IntPredicate emptySlot) {
        for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
            if (emptySlot.test(slot)) {
                return slot;
            }
        }
        for (int slot = LimitedInventoryRows.SECOND_ROW_START;
             slot < LimitedInventoryRows.SECOND_ROW_END; slot++) {
            if (emptySlot.test(slot)) {
                return slot;
            }
        }
        for (int slot = PlayerInventory.getHotbarSize(); slot < PlayerInventory.MAIN_SIZE; slot++) {
            if (emptySlot.test(slot)) {
                return slot;
            }
        }
        return NO_SLOT;
    }

    private static boolean isShown(int slot) {
        return PlayerInventory.isValidHotbarIndex(slot)
                || LimitedInventoryRows.isSecondRowIndex(slot);
    }

    private static void finish(ServerPlayerEntity player, boolean changed) {
        if (changed) {
            player.getInventory().markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }
}
