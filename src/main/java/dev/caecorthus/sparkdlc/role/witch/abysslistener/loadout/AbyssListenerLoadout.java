package dev.caecorthus.sparkdlc.role.witch.abysslistener.loadout;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssListenerRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Abyss Listener bound kit: grants the Shriek Gun after a committed Bewitched promotion and at round start for a forced
 * Abyss Listener, and keeps it reconciled every {@link AbyssListenerGunSweep#INTERVAL_TICKS} ticks for match
 * participants (restore the living Abyss Listener's missing gun without touching its cooldown, remove its duplicates,
 * strip a participant who is not alive). The gun is bound to its holder's life, never to the role (owner 2026-11-30,
 * the USEC rule): the sweep leaves a gun held by any other living participant alone, a role change strips nothing,
 * and whoever holds the gun can fire it. Free holders ({@link OffMatchUse}) are never swept; they and those other
 * living participants get a refused drop back ({@link #keepRefusedDrop}).
 * Server-only except the world-use veto, which also answers on the client; the gun never becomes an item entity. The
 * gun is never granted from {@code RoleAssigned}: the promotion hook runs once the role, skills and shop are settled.
 * 聆渊者绑定装备：魔化使晋升提交后、以及被强制指定的聆渊者开局时发放啸音铳，并每 {@link AbyssListenerGunSweep#INTERVAL_TICKS}
 * tick 为对局参与者校正一次（为存活的聆渊者补发缺失的枪但不改动冷却、移除其重复副本、收走未存活参与者的枪）。枪只绑定
 * 持有者的生命，从不绑定职业（所有者 2026-11-30，USEC 规则）：清扫不动其他存活参与者持有的枪，换职业不收走任何东西，
 * 谁持有谁就能开火。自由持有者（{@link OffMatchUse}）从不被清扫；他们与上述其他存活参与者被拒绝的丢弃会还给他们
 * （{@link #keepRefusedDrop}）。除世界交互否决在双端生效外
 * 仅服务端；枪从不变成物品实体。永不在 {@code RoleAssigned} 中发枪：晋升回调在身份、技能与商店确定后才运行。
 */
public final class AbyssListenerLoadout {
    /**
     * ON_FINISH_INITIALIZE phase ordered after the default phase, so the traits' default-phase assignment and
     * Conscience compensation have settled final roles and traits (Fast Hands then shortens the first cooldown).
     * 排在默认阶段之后的 ON_FINISH_INITIALIZE 阶段，确保默认阶段的词条分配与良知补偿已确定最终身份与词条
     * （「快手」随后会缩短首次冷却）。
     */
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("abyss_listener_finish_initialize");

    private static boolean registered;

    private AbyssListenerLoadout() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                grantRoundStart(serverWorld, game);
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            long time = world.getTime();
            for (ServerPlayerEntity player : world.getPlayers()) {
                // Match participants only: a free holder's copy is never stripped, granted or deduplicated.
                // 只校正对局参与者：自由持有者的枪从不被收走、补发或去重。
                if (AbyssListenerGunSweep.sweeps(time, player.getId(), player, OffMatchUse::isMatchParticipant)) {
                    sweep(player);
                }
            }
        });
        // The gun cannot be handed to item frames, armor stands or allays. Both sides: the client stops before
        // sending, the server refuses a forged packet. Decorated pots are handled by
        // mixin/abysslistener/DecoratedPotBlockAbyssListenerGunMixin instead, so the gun still fires there.
        // 枪无法交给物品展示框、盔甲架或悦灵。双端生效：客户端在发包前拦截，服务端拒绝伪造的数据包。
        // 饰纹陶罐改由 DecoratedPotBlockAbyssListenerGunMixin 处理，因此在陶罐前枪照常开火。
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
                AbyssListenerInventoryRules.blocksEntityUse(player.getStackInHand(hand), entity)
                        ? ActionResult.FAIL : ActionResult.PASS);
        // A trait-intercepted death (Last Stand etc.) leaves the player in play, so the gun stays.
        // 被词条拦截的死亡（背水一战等）使玩家仍留在对局中，因此保留枪。
        KillPlayer.AFTER.register((victim, killer, deathReason) -> {
            if (victim != null && !SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
                removeAll(victim);
            }
        });
        ResetPlayer.EVENT.register(AbyssListenerLoadout::removeAll);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                    removeAll(player);
                }
            }
        });
    }

    /**
     * Called by the accomplice-variant hook once a Bewitched promotion committed (the inventory is kept; a duplicate
     * gun is deduplicated by the reconcile).
     * 魔化使晋升提交后由共犯变体回调调用（背包保持不变；重复的枪会被校正去重）。
     */
    public static void grantAfterPromotion(ServerPlayerEntity player) {
        if (player == null || !mayHold(player)) {
            return;
        }
        grantWithInitialCooldown(player);
    }

    /**
     * Playing, alive and exactly the Abyss Listener: the one holder the grants and the reconcile serve. Not a use or
     * holding gate (owner 2026-11-30): a gun in any other living player's inventory stays and fires.
     * 正在对局、存活且恰好是聆渊者：发放与校正只服务于这样的持有者。它不是使用或持有的门槛（所有者 2026-11-30）：
     * 其他存活玩家背包里的枪会保留，也能开火。
     */
    public static boolean mayHold(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return AbyssListenerInventoryRules.isEntitled(GameFunctions.isPlayerPlayingAndAlive(player), game.getRole(player));
    }

    /**
     * {@link AbyssListenerGunSweep#action} for one match participant, from live Wathe state.
     * 依据当前 Wathe 状态，对一名对局参与者求 {@link AbyssListenerGunSweep#action}。
     */
    private static AbyssListenerGunSweep.Action sweepAction(ServerPlayerEntity player) {
        return AbyssListenerGunSweep.action(GameFunctions.isPlayerPlayingAndAlive(player), mayHold(player));
    }

    /**
     * One sweep of a match participant: the living Abyss Listener is reconciled to one gun, a participant who is not
     * alive is stripped, and any other living holder is not touched (owner 2026-11-30: no strip by role, no second
     * copy, no dedupe).
     * 对一名对局参与者的一次清扫：存活的聆渊者被校正为一把枪，未存活的参与者被收走，其他存活持有者完全不动
     * （所有者 2026-11-30：不按职业收走、不补发第二把、不去重）。
     */
    private static void sweep(ServerPlayerEntity player) {
        switch (sweepAction(player)) {
            case RECONCILE -> reconcile(player, true);
            case STRIP -> removeAll(player);
            case LEAVE -> {
            }
        }
    }

    /**
     * Whether a sweep decides this holder's copy: a match participant whose action is not
     * {@link AbyssListenerGunSweep.Action#LEAVE}. False for a free holder and for a living participant who is not the
     * Abyss Listener; a drop refused for them is handed back, because no sweep would restore it.
     * 该持有者的枪是否由清扫决定：处理方式不是 {@link AbyssListenerGunSweep.Action#LEAVE} 的对局参与者。对自由持有者以及
     * 不是聆渊者的存活参与者为 false；他们被拒绝的丢弃会被放回，因为没有清扫会补回。
     */
    private static boolean sweepDecides(ServerPlayerEntity holder) {
        return OffMatchUse.isMatchParticipant(holder) && sweepAction(holder) != AbyssListenerGunSweep.Action.LEAVE;
    }

    /**
     * Forced round-start Abyss Listeners (/wathe forceRole): the role is assigned before this phase, never through a
     * promotion, so each living one lacking the gun is granted it with the initial cooldown here.
     * 开局被强制指定的聆渊者（/wathe forceRole）：身份在此阶段之前分配，不经过晋升，因此在此为每名缺枪的存活聆渊者发枪并写入首次冷却。
     */
    private static void grantRoundStart(ServerWorld world, GameWorldComponent game) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (AbyssListenerInventoryRules.receivesRoundStartGun(
                    game.hasAnyRole(player), game.isPlayerDead(player.getUuid()), game.getRole(player))
                    && !holdsGun(player)) {
                grantWithInitialCooldown(player);
            }
        }
    }

    /**
     * Places exactly one gun, then writes the initial cooldown with the VANILLA {@code set} (owner spec: the trait
     * Fast Hands applies to it). Item cooldowns are per Item, so later re-grants by the sweep keep whatever is left.
     * 放入恰好一把枪，然后用原版 {@code set} 写入首次冷却（所有者要求：「快手」词条对其生效）。
     * 物品冷却按物品类型记录，因此之后清理补发的枪会保留剩余冷却。
     */
    private static void grantWithInitialCooldown(ServerPlayerEntity player) {
        reconcile(player, true);
        player.getItemCooldownManager().set(SparkDlcItems.shriekGun(), AbyssListenerRules.GUN_INITIAL_COOLDOWN_TICKS);
    }

    /**
     * Terminal death, ResetPlayer, round finalize, and the sweep of a participant who is not alive.
     * 终结死亡、重置玩家、局末，以及对未存活参与者的清扫。
     */
    static void removeAll(ServerPlayerEntity player) {
        reconcile(player, false);
    }

    /**
     * Applies {@link AbyssListenerGunSweep#decide} to every copy in inventory 0..40, the cursor and the open handler's
     * foreign slots (crafting grid, containers). Never touches the item cooldown. Cheap when nothing is wrong: a slot
     * scan with no writes.
     * 对背包 0..40、光标及已打开界面的外部栏位（合成格、容器）中的每一份枪应用 {@link AbyssListenerGunSweep#decide}。
     * 从不改动物品冷却。一切正常时开销很低：只扫描栏位而不写入。
     */
    static void reconcile(ServerPlayerEntity player, boolean entitled) {
        PlayerInventory inventory = player.getInventory();
        ScreenHandler handler = player.currentScreenHandler;
        // Created on the first copy found, so a clean sweep allocates nothing. / 找到第一份副本时才创建，干净的清扫不产生分配。
        GunCopies copies = null;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (AbyssListenerInventoryRules.isGun(stack)) {
                int index = slot;
                copies = GunCopies.add(copies, PlayerInventory.isValidHotbarIndex(slot)
                                ? AbyssListenerGunSweep.Location.HOTBAR
                                : AbyssListenerGunSweep.Location.STRAY,
                        () -> inventory.setStack(index, ItemStack.EMPTY), stack, slot);
            }
        }
        ItemStack cursor = handler.getCursorStack();
        if (AbyssListenerInventoryRules.isGun(cursor)) {
            copies = GunCopies.add(copies, AbyssListenerGunSweep.Location.CURSOR,
                    () -> handler.setCursorStack(ItemStack.EMPTY), cursor, AbyssListenerGunSweep.NO_SLOT);
        }
        for (Slot slot : handler.slots) {
            if (slot.inventory != inventory && AbyssListenerInventoryRules.isGun(slot.getStack())) {
                copies = GunCopies.add(copies, AbyssListenerGunSweep.Location.STRAY,
                        () -> slot.setStack(ItemStack.EMPTY), slot.getStack(), AbyssListenerGunSweep.NO_SLOT);
            }
        }
        if (copies == null && !entitled) {
            return;
        }
        List<AbyssListenerGunSweep.Location> locations = copies == null ? List.of() : copies.locations;
        AbyssListenerGunSweep.Decision decision = AbyssListenerGunSweep.decide(entitled, locations);
        boolean changed = false;
        int vacated = AbyssListenerGunSweep.NO_SLOT;
        for (int copy = 0; copy < locations.size(); copy++) {
            if (copy == decision.keep()) {
                ItemStack kept = copies.stacks.get(copy);
                if (kept.getCount() > 1) {
                    kept.setCount(1);
                    changed = true;
                }
                continue;
            }
            copies.removers.get(copy).run();
            int slot = copies.inventorySlots.get(copy);
            if (vacated == AbyssListenerGunSweep.NO_SLOT && AbyssListenerGunSweep.isStorageSlot(slot)) {
                vacated = slot;
            }
            changed = true;
        }
        if (decision.grant()) {
            changed |= placeGun(player, new ItemStack(SparkDlcItems.shriekGun()), vacated);
        }
        if (changed) {
            inventory.markDirty();
            handler.sendContentUpdates();
        }
    }

    /**
     * Drop-guard follow-up, called by {@code PlayerEntityAbyssListenerGunMixin} after it refused a gun drop. Vanilla
     * {@code ScreenHandler.onClosed} hands the cursor stack to {@code offerOrDrop} (or {@code dropItem}) and clears the
     * cursor afterwards, so with a full inventory a refused drop would delete the gun. No sweep restores the copy of a
     * free holder or of a living participant who is not the Abyss Listener ({@link #sweepDecides}), so such a living
     * holder gets that cursor gun straight back
     * ({@link AbyssListenerInventoryRules#keepsRefusedDrop}), placed like a sweep grant; with every slot full the
     * displaced hotbar item drops instead, so no other item is destroyed (if that slot holds another gun, the holder
     * keeps that one and the returned copy is not kept). Any other refused drop is left alone: its stack
     * either never left the inventory or is a copy the caller already inserted (vanilla {@code /give} drops one for the
     * pickup animation), so handing it back would duplicate the gun. The living Abyss Listener's copy stays the
     * sweep's job.
     * 掉落防护的后续处理，由 {@code PlayerEntityAbyssListenerGunMixin} 在拒绝丢枪后调用。原版 {@code ScreenHandler.onClosed}
     * 把光标物品交给 {@code offerOrDrop}（或 {@code dropItem}）之后才清空光标，因此背包已满时被拒绝的丢弃会删除这把枪。
     * 没有清扫会补回自由持有者或不是聆渊者的存活参与者的枪（{@link #sweepDecides}），因此这样的存活持有者会立即拿回该光标上的枪
     * （{@link AbyssListenerInventoryRules#keepsRefusedDrop}），放置方式与清扫补发相同；所有栏位都满时改为丢出被移出的
     * 快捷栏物品，因此不会销毁其他物品（若该栏位已是另一把枪，持有者保留那把，退回的这把不保留）。其他被拒绝的丢弃不作处理：其物品堆要么从未离开背包，要么是调用方已放入背包后的
     * 副本（原版 {@code /give} 为拾取动画丢出一份），放回会复制出第二把枪。存活聆渊者的枪仍由清扫处理。
     */
    public static void keepRefusedDrop(PlayerEntity player, ItemStack refused) {
        if (!(player instanceof ServerPlayerEntity holder)
                || !AbyssListenerInventoryRules.keepsRefusedDrop(holder.isAlive(),
                sweepDecides(holder), holder.currentScreenHandler.getCursorStack() == refused)) {
            return;
        }
        // Empties the cursor stack itself, so the gun exists exactly once whatever the caller does next.
        // 直接清空光标物品堆本身，使调用方之后无论如何处理，这把枪都只存在一份。
        ItemStack gun = refused.copyAndEmpty();
        PlayerInventory inventory = holder.getInventory();
        if (!placeGun(holder, gun, AbyssListenerGunSweep.NO_SLOT)) {
            int target = AbyssListenerGunSweep.displacedHotbarSlot(inventory.selectedSlot);
            ItemStack displaced = inventory.getStack(target);
            if (AbyssListenerInventoryRules.isGun(displaced)) {
                // The holder keeps the gun already there (dropping it would only be refused again), not this copy.
                // 持有者保留该栏位已有的枪（丢出它只会再次被拒绝），不保留这份副本。
                return;
            }
            inventory.setStack(target, gun);
            holder.dropItem(displaced, false);
        }
        inventory.markDirty();
    }

    /**
     * Puts {@code gun} into the first empty hotbar slot (Wathe's shop insert). With a full hotbar the rightmost
     * non-selected hotbar item moves to {@link AbyssListenerGunSweep#displacementSlot}: the slot a stray gun just
     * vacated (Time Stealer rule), kept visible in the shown second row when possible; with no room at all nothing is
     * moved or destroyed and it returns false (the Abyss Listener's sweep retries next time; {@link #keepRefusedDrop}
     * evicts).
     * Reusing the vacated slot matters because a player can park the gun in the visible row
     * 27-35: the displaced item takes the gun's place there instead of disappearing into hidden storage.
     * 把 {@code gun} 放入第一个空快捷栏位（Wathe 商店的插入方式）。快捷栏已满时，最右侧非选中快捷栏物品移到
     * {@link AbyssListenerGunSweep#displacementSlot}：错放的枪刚腾出的栏位（窃时者规则），并尽可能留在显示中的第二行
     * 使其可见；完全没有空间时不移动也不销毁任何物品并返回 false（聆渊者的清扫下次重试；{@link #keepRefusedDrop} 则挤出物品）。
     * 玩家可把枪放进可见的 27-35 行，复用腾出的栏位能让被移出的物品留在那里，而不是消失进隐藏栏位。
     */
    private static boolean placeGun(ServerPlayerEntity player, ItemStack gun, int vacated) {
        if (ShopEntry.insertStackInFreeSlot(player, gun)) {
            return true;
        }
        PlayerInventory inventory = player.getInventory();
        int destination = AbyssListenerGunSweep.displacementSlot(vacated,
                slot -> inventory.getStack(slot).isEmpty());
        if (destination == AbyssListenerGunSweep.NO_SLOT) {
            return false;
        }
        int target = AbyssListenerGunSweep.displacedHotbarSlot(inventory.selectedSlot);
        inventory.setStack(destination, inventory.getStack(target));
        inventory.setStack(target, gun);
        return true;
    }

    private static boolean holdsGun(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (AbyssListenerInventoryRules.isGun(inventory.getStack(slot))) {
                return true;
            }
        }
        return AbyssListenerInventoryRules.isGun(player.currentScreenHandler.getCursorStack());
    }
    /**
     * The gun copies one reconcile found, in scan order (inventory 0..40, cursor, foreign handler slots).
     * 一次校正找到的枪副本，按扫描顺序排列（背包 0..40、光标、外部界面栏位）。
     */
    private static final class GunCopies {
        private final List<AbyssListenerGunSweep.Location> locations = new ArrayList<>(2);
        private final List<Runnable> removers = new ArrayList<>(2);
        private final List<ItemStack> stacks = new ArrayList<>(2);
        /** Inventory index of each copy; NO_SLOT for the cursor and foreign handler slots. / 每份副本所在的背包下标；光标与外部界面栏位为 NO_SLOT。 */
        private final List<Integer> inventorySlots = new ArrayList<>(2);

        private static GunCopies add(@Nullable GunCopies copies, AbyssListenerGunSweep.Location location,
                                     Runnable remover, ItemStack stack, int inventorySlot) {
            GunCopies target = copies == null ? new GunCopies() : copies;
            target.locations.add(location);
            target.removers.add(remover);
            target.stacks.add(stack);
            target.inventorySlots.add(inventorySlot);
            return target;
        }
    }
}
