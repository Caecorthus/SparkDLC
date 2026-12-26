package dev.caecorthus.sparkdlc.role.killer.timestealer;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.caecorthus.sparkdlc.util.StaggeredSweep;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.Objects;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Clock loadout: grant on role assignment, per-tick restore into the hotbar for a living Time Stealer (plus that
 * role's stamp upkeep), and removal on death or reset. Server-authoritative; it never creates item entities and never
 * routes a Clock through the vanilla give/offer paths (which can spill into hidden slots or the floor), so every
 * placement is an explicit slot write. Owner 2026-12-01 ("凡是单独作为物品永远不绑定角色"): the Clock, the Gift Watch and
 * the stamps are bound to the holder's life, never to the role. A living participant of another role keeps the copies
 * he holds (a kept inventory after a role change, a given or bought copy) with their cooldowns; the staggered sweep
 * strips only a match participant who is not playing and alive, and a free holder is not swept at all.
 * 时钟装备：职业分配时发放；存活窃时者每 tick 恢复到快捷栏（并维护该职业的邮票）；死亡或重置时移除。由服务端裁定；
 * 从不生成物品实体，也从不经由原版给予/放入路径（可能落入隐藏栏位或地面）放置时钟，每次放置都是显式的栏位写入。
 * 所有者 2026-12-01（“凡是单独作为物品永远不绑定角色”）：时钟、赠时怀表与邮票只绑定持有者的生命，从不绑定职业。
 * 其他职业的存活参与者保留手中的副本（换职业后保留的背包、被给予或买到的副本）及其冷却；错峰清扫只收走不在局或已死亡
 * 的对局参与者，自由持有者完全不被清扫。
 */
public final class TimeStealerLoadoutService {
    /** Cadence of the stray sweep for participants who are not alive. / 未存活参与者残留清理的间隔。 */
    static final int STRAY_SWEEP_INTERVAL_TICKS = 20;
    private static final int NO_SLOT = -1;

    private TimeStealerLoadoutService() {
    }

    /**
     * Every RoleAssigned (round start, trait compensation, a mid-round role change). An exact Time Stealer ends
     * with exactly one Clock in the hotbar; the round-start cooldown (N1) is written only when the role is newly
     * acquired or the round state belongs to another match, so a repeated assignment keeps the cooldown and stamps.
     * Any other role keeps what it holds, and the Clock and Gift Watch cooldowns of its own component keep running
     * (no role-change strip): a player who used a Clock this round and then becomes the Time Stealer continues with
     * that cooldown instead of the round-start one.
     * 每次 RoleAssigned（开局、词条补偿、局中职业变化）。精确窃时者最终在快捷栏恰好持有一个时钟；开局冷却（N1）
     * 只在新获得该职业或回合状态属于其他对局时写入，因此重复分配保留冷却与邮票。其他职业保留手中的物品，其自身组件中的
     * 时钟与赠时怀表冷却继续计时（换职业不收走）：本局用过时钟后才成为窃时者的玩家沿用该冷却，而不是开局冷却。
     */
    public static void onRoleAssigned(ServerPlayerEntity player, @Nullable Role role) {
        TimeStealerPlayerComponent state = TimeStealerPlayerComponent.KEY.get(player);
        if (!TimeStealerRules.isTimeStealer(role)) {
            return;
        }
        boolean continuing = continuesRound(state.clockReadyAt(), state.matchId(), TimeStealerMatch.currentId());
        ensureClockInHotbar(player);
        if (!continuing) {
            writeInitialCooldown(player, state);
        }
    }

    /**
     * Called every server tick for every player from {@link TimeStealerPlayerComponent}. A living Time Stealer gets
     * the role's reconcile (one Clock in the hotbar, the Gift Watch granted from the tick, the stamp upkeep). Any other
     * living participant is never stripped: only his own cooldown displays and a pending stamp re-delivery are kept
     * honest ({@link #tickOtherHolder}). The staggered sweep takes the items only of a match participant who is not
     * playing and alive ({@link #stripsStray}).
     * 由组件对每名玩家每 tick 调用。存活窃时者得到职业的校正（快捷栏一个时钟、由 tick 发放的赠时怀表、邮票维护）。其他存活
     * 参与者从不被收走：只维护其自身的冷却显示与待补发的邮票（{@link #tickOtherHolder}）。错峰清扫只收走不在局或已死亡的
     * 对局参与者的物品（{@link #stripsStray}）。
     */
    public static void tick(ServerPlayerEntity player) {
        if (TimeStealerStampService.mayHold(player)) {
            ensureClockInHotbar(player);
            TimeStealerClockService.keepDisplayedCooldown(player);
            // Every Time Stealer's second watch, granted from this tick. / 每名窃时者的第二块怀表，由此 tick 发放。
            TimeGiftWatchLoadout.tickHolder(player);
            TimeStealerStampService.tickOwner(player);
            return;
        }
        boolean playingAndAlive = GameFunctions.isPlayerPlayingAndAlive(player);
        if (playingAndAlive) {
            tickOtherHolder(player);
            return;
        }
        if (StaggeredSweep.isDue(player.getServerWorld().getTime(), player.getId(), STRAY_SWEEP_INTERVAL_TICKS)
                && stripsStray(OffMatchUse.isMatchParticipant(player), playingAndAlive)) {
            removeClocks(player);
            TimeGiftWatchLoadout.removeGiftWatches(player);
            TimeStampInventory.stripAll(player);
        }
    }

    /**
     * Pure: the sweep strips only a participant (alive or dead) of a running match who is not playing and alive; the
     * holder's role is never read.
     * 纯函数：清扫只收走进行中对局里不在局或已死亡的参与者；从不读取持有者的职业。
     */
    static boolean stripsStray(boolean matchParticipant, boolean playingAndAlive) {
        return matchParticipant && !playingAndAlive;
    }

    /**
     * A living participant who is not the Time Stealer: while one of his own authoritative deadlines is still ahead,
     * the slot shows no less than it (the same upkeep the role gets), and stamps a refused drop could not place are
     * retried. Two long compares when nothing is pending; no strip, no grant, no dedupe.
     * 不是窃时者的存活参与者：其自身的权威截止尚未到期时，栏位显示不少于它（与职业相同的维护），并重试被拒丢弃后放不下的
     * 邮票。没有待处理内容时只做两次长整型比较；不收走、不补发、不去重。
     */
    private static void tickOtherHolder(ServerPlayerEntity player) {
        TimeStealerPlayerComponent state = TimeStealerPlayerComponent.KEY.get(player);
        long now = player.getServerWorld().getTime();
        if (state.clockReadyAt() > now) {
            TimeStealerClockService.keepDisplayedCooldown(player);
        }
        if (state.giftReadyAt() > now) {
            TimeGiftWatchService.keepDisplayedCooldown(player);
        }
        if (state.undeliveredStamps() > 0) {
            TimeStealerStampService.retryUndelivered(player);
        }
    }

    /**
     * The Moment restores both deadlines, but vanilla checks a separate live cooldown before calling Item.use.
     * 孤行者时刻回溯了两块表的就绪刻，但原版在调用 Item.use 之前还会检查不随组件回溯的物品冷却。
     */
    public static void reconcileAfterRewind(ServerPlayerEntity player) {
        TimeStealerPlayerComponent state = TimeStealerPlayerComponent.KEY.get(player);
        long now = player.getServerWorld().getTime();
        reconcileWatch(player, SparkDlcItems.timeStealerClock(),
                RoleSkillCooldownStore.remainingUntil(state.clockReadyAt(), now));
        reconcileWatch(player, SparkDlcItems.timeStealerGiftWatch(),
                RoleSkillCooldownStore.remainingUntil(state.giftReadyAt(), now));
    }

    private static void reconcileWatch(ServerPlayerEntity player, Item watch, int remaining) {
        if (ForcedCooldowns.shortenItemKeepingForced(player, watch, remaining) < remaining) {
            ExactItemCooldowns.raiseInPlace(player, watch, remaining);
        }
    }

    /** Terminal death: removes the Clock, the Gift Watch and every stamp. / 终结死亡：移除时钟、赠时怀表与所有邮票。 */
    public static void onDeath(ServerPlayerEntity player) {
        removeClocks(player);
        TimeGiftWatchLoadout.removeGiftWatches(player);
        TimeStealerStampService.reset(player);
    }

    /** ResetPlayer and round finalize: removes the Clock, the Gift Watch and every stamp. / 重置玩家与局末：移除时钟、赠时怀表与所有邮票。 */
    public static void reset(ServerPlayerEntity player) {
        removeClocks(player);
        TimeGiftWatchLoadout.removeGiftWatches(player);
        TimeStealerStampService.reset(player);
    }

    /**
     * Same-match re-assignment detection (N1). RoleAssigned carries no previous role and fires before Wathe binds the
     * match id at ON_FINISH_INITIALIZE, so a round-start assignment sees a null match on both sides. The round flag is
     * therefore {@code ClockReadyAt > 0}: ResetPlayer clears it before round-start assignment, and every Time Stealer
     * grant and every Clock use by any holder writes a positive tick (a non-Time-Stealer assignment no longer clears
     * it, owner 2026-12-01: the Clock's cooldown follows the player, not the role). The match ids must also agree,
     * which rejects state left over from another match (e.g. a player who missed the previous finalize).
     * 同局重复分配检测（N1）。RoleAssigned 不携带先前职业，且早于 Wathe 在 ON_FINISH_INITIALIZE 绑定对局 id，
     * 因此开局分配时两侧对局均为 null。于是以 {@code ClockReadyAt > 0} 作为回合标记：开局分配前 ResetPlayer 会清除它，
     * 而每次窃时者发放以及任何持有者每次使用时钟都会写入正的 tick（非窃时者分配不再清除它，所有者 2026-12-01：时钟的冷却
     * 跟随玩家而不是职业）。另外双方对局 id 必须一致，以拒绝其他对局遗留的状态（例如错过上一局收尾的玩家）。
     */
    static boolean continuesRound(long clockReadyAt, @Nullable UUID boundMatch, @Nullable UUID currentMatch) {
        return clockReadyAt > 0L && Objects.equals(boundMatch, currentMatch);
    }

    /**
     * Hotbar index for a new Clock: the selected slot when empty (so a refused selected-slot drop puts it back where it
     * was), else the leftmost empty hotbar slot, else -1.
     * 新时钟的快捷栏下标：选中栏位为空时优先（使被拒绝的选中栏位丢弃把时钟放回原位），否则为最左侧空快捷栏位，否则为 -1。
     */
    static int hotbarTarget(int selectedSlot, IntPredicate emptyHotbarSlot) {
        if (PlayerInventory.isValidHotbarIndex(selectedSlot) && emptyHotbarSlot.test(selectedSlot)) {
            return selectedSlot;
        }
        for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
            if (emptyHotbarSlot.test(slot)) {
                return slot;
            }
        }
        return NO_SLOT;
    }

    /**
     * With a full hotbar, the slot whose item is moved out for the Clock: the rightmost hotbar slot that is not selected,
     * so the held item (for example Wathe's psycho bat, which must stay selected) is never displaced.
     * 快捷栏已满时为时钟腾出的栏位：最右侧且非选中的快捷栏位，因此从不移走手持物品（例如必须保持选中的 Wathe 疯魔球棒）。
     */
    static int displacedHotbarSlot(int selectedSlot) {
        int last = PlayerInventory.getHotbarSize() - 1;
        return selectedSlot == last ? last - 1 : last;
    }

    /**
     * Where the displaced hotbar item goes, given the slot a removed misplaced Clock {@code vacated} (or
     * {@link #NO_SLOT}): the vacated slot when it is in the shown second row, else that row's first empty slot, so the
     * item stays visible; then the vacated slot; then main slots 9-35; then an empty offhand; {@link #NO_SLOT} with no
     * room.
     * 被移出的快捷栏物品的去处（{@code vacated} 为被移除的错放时钟腾出的栏位，或 {@link #NO_SLOT}）：
     * 若腾出的栏位在显示的第二行则用它，否则用该行第一个空栏位，使物品仍可见；然后是腾出的栏位；然后是主背包 9-35；
     * 然后是空副手；没有空间时为 {@link #NO_SLOT}。
     */
    static int displacementSlot(int vacated, IntPredicate emptySlot) {
        if (LimitedInventoryRows.isSecondRowIndex(vacated)) {
            return vacated;
        }
        for (int slot = LimitedInventoryRows.SECOND_ROW_START;
             slot < LimitedInventoryRows.SECOND_ROW_END; slot++) {
            if (emptySlot.test(slot)) {
                return slot;
            }
        }
        if (vacated != NO_SLOT) {
            return vacated;
        }
        for (int slot = PlayerInventory.getHotbarSize(); slot < PlayerInventory.MAIN_SIZE; slot++) {
            if (emptySlot.test(slot)) {
                return slot;
            }
        }
        return emptySlot.test(PlayerInventory.OFF_HAND_SLOT) ? PlayerInventory.OFF_HAND_SLOT : NO_SLOT;
    }

    /**
     * Keeps exactly one Clock and forces it into the hotbar: the leftmost hotbar Clock is kept, every other copy (main
     * slots 9-35, including the second row 27-35 that the limited inventory shows, armor, offhand, crafting grid or
     * open container) is removed, and a missing hotbar Clock is recreated in the hotbar. A Clock on the cursor counts as
     * the kept copy while the hotbar has none, so a left-click pickup holds; it is removed only beside a hotbar Clock.
     * Cheap when nothing is wrong: a slot scan with no writes.
     * 保持恰好一个时钟并强制其位于快捷栏：保留最左侧的快捷栏时钟，移除其他所有副本（主背包 9-35，包括受限物品栏
     * 显示的第二行 27-35、盔甲、副手、合成格或已打开的容器），并在快捷栏缺失时重新创建。快捷栏没有时钟时，
     * 光标上的时钟视为保留的那一份，因此左键拿起能保持住；只有快捷栏已有时钟时才移除它。一切正常时开销很低：只扫描栏位而不写入。
     */
    private static void ensureClockInHotbar(ServerPlayerEntity player) {
        ensureOneInHotbar(player, TimeStealerInventoryRules::isClock, TimeStealerLoadoutService::placeClockInHotbar);
    }

    /**
     * Places a fresh copy into the hotbar, given the storage slot a misplaced copy just vacated ({@code -1} when none);
     * true when it wrote a slot. The Clock and the Gift Watch keep their own placement (the Gift Watch never displaces
     * the Clock and may find no slot).
     * 把新副本放入快捷栏，参数为刚被错放副本腾出的储物栏位（没有时为 {@code -1}）；写入了栏位时返回 true。时钟与赠时怀表
     * 各自保留放置方式（赠时怀表从不挤走时钟，且可能找不到栏位）。
     */
    @FunctionalInterface
    interface HotbarPlacement {
        boolean place(PlayerInventory inventory, int vacated);
    }

    /**
     * Shared by the Clock and the Gift Watch: keeps exactly one copy accepted by {@code item}, in the hotbar. The
     * leftmost hotbar copy is kept with its count clamped to one, every other copy (inventory 0..40 outside that slot,
     * crafting grid or open container) is removed, and a missing one is recreated through {@code place}. A copy on the
     * cursor counts as the kept one while the hotbar has none; it is removed only beside a hotbar copy. Cheap when
     * nothing is wrong: a slot scan with no writes, and the handler is synced only on a change.
     * 时钟与赠时怀表共用：保持恰好一份 {@code item} 接受的副本并使其位于快捷栏。保留最左侧的快捷栏副本并把数量压为 1，
     * 移除其他所有副本（该栏位以外的背包 0..40、合成格或已打开的容器），缺失时经 {@code place} 重新创建。快捷栏没有副本时，
     * 光标上的副本视为保留的那一份；只有快捷栏已有副本时才移除它。一切正常时开销很低：只扫描栏位而不写入，且只在有变化时同步界面。
     */
    static void ensureOneInHotbar(ServerPlayerEntity player, Predicate<ItemStack> item, HotbarPlacement place) {
        PlayerInventory inventory = player.getInventory();
        ScreenHandler handler = player.currentScreenHandler;
        int kept = NO_SLOT;
        int vacated = NO_SLOT;
        boolean changed = false;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (!item.test(stack)) {
                continue;
            }
            if (kept == NO_SLOT && PlayerInventory.isValidHotbarIndex(slot)) {
                kept = slot;
                if (stack.getCount() > 1) {
                    stack.setCount(1);
                    changed = true;
                }
                continue;
            }
            inventory.setStack(slot, ItemStack.EMPTY);
            if (vacated == NO_SLOT && isStorageSlot(slot)) {
                vacated = slot;
            }
            changed = true;
        }
        // A copy on the cursor is being carried (a left-click pickup in the holder's own screen): it is the kept copy
        // unless the hotbar already has one. Removing it here undid every pickup on the next tick.
        // 光标上的副本正被携带（在自身界面中左键拿起）：除非快捷栏已有一个，否则它就是保留的那一份。
        // 若在此删除，每次拿起都会在下一 tick 被撤销。
        boolean carried = false;
        ItemStack cursor = handler.getCursorStack();
        if (item.test(cursor)) {
            if (kept == NO_SLOT) {
                carried = true;
                if (cursor.getCount() > 1) {
                    cursor.setCount(1);
                    changed = true;
                }
            } else {
                handler.setCursorStack(ItemStack.EMPTY);
                changed = true;
            }
        }
        for (Slot slot : handler.slots) {
            if (slot.inventory != inventory && item.test(slot.getStack())) {
                slot.setStack(ItemStack.EMPTY);
                changed = true;
            }
        }
        if (kept == NO_SLOT && !carried) {
            changed |= place.place(inventory, vacated);
        }
        if (changed) {
            inventory.markDirty();
            handler.sendContentUpdates();
        }
    }

    /**
     * Puts a fresh Clock into the hotbar. With a full hotbar the displaced item moves to {@link #displacementSlot}: the
     * slot a misplaced Clock just vacated, kept visible in the shown second row when possible; with no room at all
     * nothing is moved or destroyed and the next tick retries.
     * 把新的时钟放入快捷栏。快捷栏已满时，被移出的物品移到 {@link #displacementSlot}：刚被错放时钟腾出的栏位，并尽可能
     * 留在显示中的第二行使其可见；完全没有空间时不移动也不销毁任何物品，由下一 tick 重试。
     */
    private static boolean placeClockInHotbar(PlayerInventory inventory, int vacated) {
        Item clock = SparkDlcItems.timeStealerClock();
        int target = hotbarTarget(inventory.selectedSlot, slot -> inventory.getStack(slot).isEmpty());
        if (target == NO_SLOT) {
            target = displacedHotbarSlot(inventory.selectedSlot);
            int destination = displacementSlot(vacated,
                    slot -> inventory.getStack(slot).isEmpty());
            if (destination == NO_SLOT) {
                return false;
            }
            inventory.setStack(destination, inventory.getStack(target));
        }
        inventory.setStack(target, new ItemStack(clock));
        return true;
    }

    /** Main slots 9-35 or the offhand; armor slots never receive a displaced item. / 主背包 9-35 或副手；盔甲栏不接收被移出的物品。 */
    private static boolean isStorageSlot(int slot) {
        return (slot >= PlayerInventory.getHotbarSize() && slot < PlayerInventory.MAIN_SIZE)
                || slot == PlayerInventory.OFF_HAND_SLOT;
    }

    /**
     * Round-start cooldown: the authoritative {@code ClockReadyAt} plus the matching display cooldown, written exactly
     * through the trait API (past the trait cooldown modifiers), which performs the vanilla set itself, so only one
     * cooldown packet is sent.
     * 开局冷却：写入权威的 {@code ClockReadyAt} 及对应的显示冷却；显示冷却经词条 API 精确写入（越过词条冷却倍率），
     * 由它自行完成原版写入，因此只发送一次冷却数据包。
     */
    private static void writeInitialCooldown(ServerPlayerEntity player, TimeStealerPlayerComponent state) {
        int ticks = TimeStealerRules.CLOCK_INITIAL_COOLDOWN_TICKS;
        state.setClockReadyAt(player.getServerWorld().getTime() + ticks);
        Item clock = SparkDlcItems.timeStealerClock();
        SparkTraitsApi.setExactItemCooldownRemaining(player, clock, ticks);
    }

    /** Removes every Clock from inventory 0..40, the cursor and open handler slots. / 从背包 0..40、光标与已打开界面栏位移除所有时钟。 */
    private static void removeClocks(ServerPlayerEntity player) {
        removeAll(player, TimeStealerInventoryRules::isClock);
    }

    /**
     * Shared by the Clock and the Gift Watch: removes every copy accepted by {@code item} from inventory 0..40, the
     * cursor and open handler slots, syncing only on a change.
     * 时钟与赠时怀表共用：从背包 0..40、光标与已打开界面栏位移除 {@code item} 接受的所有副本，只在有变化时同步。
     */
    static void removeAll(ServerPlayerEntity player, Predicate<ItemStack> item) {
        boolean changed = false;
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (item.test(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        ScreenHandler handler = player.currentScreenHandler;
        if (item.test(handler.getCursorStack())) {
            handler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        // Also covers the crafting grid and any open foreign container. / 同时覆盖合成格与已打开的外部容器。
        for (Slot slot : handler.slots) {
            if (item.test(slot.getStack())) {
                slot.setStack(ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            inventory.markDirty();
            handler.sendContentUpdates();
        }
    }
}
