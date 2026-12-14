package dev.caecorthus.sparkdlc.role.killer.timestealer;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.function.IntPredicate;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Gift Watch loadout (owner decision 2026-10-05), driven by {@link TimeStealerLoadoutService}. The watch is granted
 * from the living holder's tick, not at role assignment (it was lazy because the Conscience trait, which alone used to
 * earn it, settles after Wathe's RoleAssigned; since 2026-12-14 every Time Stealer gets it, owner "现在正常窃时也会拥有
 * 赠时怀表", and the tick grant stays): a Time Stealer keeps exactly one Gift Watch in the hotbar next to the Clock, and
 * its first grant of the round writes the 45 s round-start cooldown. Nobody loses a copy for his role or faction (owner
 * 2026-12-01). Like the Clock it never creates item entities, and every placement is an explicit slot write.
 * 赠时怀表装备（所有者决定 2026-10-05），由 {@link TimeStealerLoadoutService} 驱动。赠时怀表由存活持有者的 tick 发放，
 * 而不是在职业分配时发放（此前只有善良词条能得到它，而善良在 Wathe 的 RoleAssigned 之后才确定，所以延迟发放；2026-12-14 起
 * 每名窃时者都有，所有者“现在正常窃时也会拥有赠时怀表”，tick 发放保留）：窃时者在快捷栏里于时钟之外恰好保留一块赠时怀表，
 * 本局首次发放时写入 45 秒开局冷却。没有人会因职业或阵营失去副本（所有者 2026-12-01）。与时钟一样从不生成物品实体，每次
 * 放置都是显式的栏位写入。
 */
final class TimeGiftWatchLoadout {
    private static final int NO_SLOT = -1;

    private TimeGiftWatchLoadout() {
    }

    /** Living exact Time Stealer's tick. / 存活精确窃时者的 tick。 */
    static void tickHolder(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (!TimeStealerRules.holdsGiftWatch(TimeStealerRules.isTimeStealer(game.getRole(player)))) {
            return;
        }
        ensureGiftWatchInHotbar(player);
        TimeStealerPlayerComponent state = TimeStealerPlayerComponent.KEY.get(player);
        if (state.giftReadyAt() <= 0L) {
            // First grant this round (the round reset zeroes it): the round-start cooldown, like the Clock's.
            // 本局首次发放（回合重置会将其归零）：与时钟相同的开局冷却。
            int ticks = TimeStealerRules.GIFT_INITIAL_COOLDOWN_TICKS;
            state.setGiftReadyAt(player.getServerWorld().getTime() + ticks);
            TimeGiftWatchService.showCooldown(player, SparkDlcItems.timeStealerGiftWatch(), ticks);
            return;
        }
        TimeGiftWatchService.keepDisplayedCooldown(player);
    }

    /**
     * With a full hotbar, the slot whose item is moved out for the Gift Watch: the rightmost hotbar slot that is neither
     * selected nor holding the Clock, so neither the held item nor the Clock is ever displaced; -1 when none.
     * 快捷栏已满时为赠时怀表腾出的栏位：最右侧既非选中、也不放着时钟的快捷栏位，因此从不移走手持物品或时钟；没有时为 -1。
     */
    static int displacedHotbarSlot(int selectedSlot, IntPredicate holdsClock) {
        for (int slot = PlayerInventory.getHotbarSize() - 1; slot >= 0; slot--) {
            if (slot != selectedSlot && !holdsClock.test(slot)) {
                return slot;
            }
        }
        return NO_SLOT;
    }

    /**
     * Keeps exactly one Gift Watch, in the hotbar: the leftmost hotbar copy is kept, every other copy (main slots 9-35,
     * armor, offhand, crafting grid or open container) is removed, and a missing one is recreated in the hotbar. A copy
     * on the cursor counts as the kept one while the hotbar has none, so a left-click pickup holds.
     * 保持恰好一块赠时怀表并使其位于快捷栏：保留最左侧的快捷栏副本，移除其他所有副本（主背包 9-35、盔甲、副手、
     * 合成格或已打开的容器），缺失时在快捷栏重新创建。快捷栏没有时，光标上的副本视为保留的那一块，因此左键拿起能保持住。
     */
    private static void ensureGiftWatchInHotbar(ServerPlayerEntity player) {
        TimeStealerLoadoutService.ensureOneInHotbar(player, TimeStealerInventoryRules::isGiftWatch,
                TimeGiftWatchLoadout::placeGiftWatchInHotbar);
    }

    /**
     * Puts a fresh Gift Watch into the hotbar; with a full hotbar the displaced item moves where the Clock's would
     * ({@link TimeStealerLoadoutService#displacementSlot}). With no room nothing is moved and the next tick retries.
     * 把新的赠时怀表放入快捷栏；快捷栏已满时被移出的物品去往与时钟相同的位置（{@link TimeStealerLoadoutService#displacementSlot}）。
     * 没有空间时不移动任何物品，由下一 tick 重试。
     */
    private static boolean placeGiftWatchInHotbar(PlayerInventory inventory, int vacated) {
        int target = TimeStealerLoadoutService.hotbarTarget(inventory.selectedSlot,
                slot -> inventory.getStack(slot).isEmpty());
        if (target == NO_SLOT) {
            target = displacedHotbarSlot(inventory.selectedSlot,
                    slot -> TimeStealerInventoryRules.isClock(inventory.getStack(slot)));
            if (target == NO_SLOT) {
                return false;
            }
            int destination = TimeStealerLoadoutService.displacementSlot(vacated,
                    slot -> inventory.getStack(slot).isEmpty());
            if (destination == NO_SLOT) {
                return false;
            }
            inventory.setStack(destination, inventory.getStack(target));
        }
        inventory.setStack(target, new ItemStack(SparkDlcItems.timeStealerGiftWatch()));
        return true;
    }

    /** Removes every Gift Watch from inventory 0..40, the cursor and open handler slots. / 从背包 0..40、光标与已打开界面栏位移除所有赠时怀表。 */
    static void removeGiftWatches(ServerPlayerEntity player) {
        TimeStealerLoadoutService.removeAll(player, TimeStealerInventoryRules::isGiftWatch);
    }
}
