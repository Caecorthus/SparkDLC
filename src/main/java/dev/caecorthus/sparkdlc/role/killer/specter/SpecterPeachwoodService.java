package dev.caecorthus.sparkdlc.role.killer.specter;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Peachwood sword distribution and its only working attack.
 * <ul>
 *   <li>The grant is the Otherworld mechanic's ({@link #earnsSword}): while the world Otherworld window is open,
 *       every alive player who is not effective-killer faction and is
 *       either cowardly or at effective real sanity 35 or below ({@link SpecterRules#isLowSanity}) holds one peachwood
 *       sword; in the kind window (owner 2026-12-15) every alive player but its caster does, killers included. It is
 *       placed only in a visible slot (hotbar, then the shown second row 27-35); with
 *       both full it waits for the next sweep. A copy in the offhand, on the cursor or in the 2×2 crafting grid counts as
 *       held; a copy in a hidden slot cannot be used and is removed.</li>
 *   <li>Holding and using it never read the holder's role, faction or sanity (owner 2026-12-01, "凡是单独作为物品永远
 *       不绑定角色"; {@link SpecterRules#peachwoodSwordWorks}): while the window is open any living participant keeps
 *       the copies it holds (a kept, looted or given sword, and the sword of a holder whose sanity recovered) and may
 *       strike with one. The sword belongs to the window: when it closes everyone loses every copy (inventory, cursor,
 *       crafting grid, open container), and so does a participant who is no longer playing and alive.</li>
 *   <li>Only the Specter can be hit. A full-charge hit resolves four knife stabs, one after another: each stab spends
 *       one Otherworld shield layer, so fewer than four remaining layers means the extra stabs kill the Specter. On
 *       the body-health pool (owner 2026-11-30) each stab is one hit of {@link SpecterRules#PEACHWOOD_CUT_DAMAGE}: a
 *       layer takes it first, and with none left it lands on the part the look strikes, so the extra stabs wound and
 *       kill only once the pool is lethal.</li>
 *   <li>Bound to the sweep: item frames, armor stands and allays refuse it ({@code UseEntityCallback} FAIL) and a
 *       decorated pot never takes it ({@code DecoratedPotBlockPeachwoodSwordMixin}), so parking a copy never mints
 *       another.</li>
 * </ul>
 * 桃木剑的发放与唯一有效的攻击。
 * 发放属于里世界机制（{@link #earnsSword}）：世界里世界窗口开启期间，所有存活、不属于有效杀手阵营，且怯懦或有效真实理智不高于
 * 35（{@link SpecterRules#isLowSanity}）的玩家持有一把桃木剑；善良窗口中（所有者 2026-12-15）除开启者外的所有存活玩家都持有，包括杀手。
 * 剑只放入可见栏位（快捷栏，其次是显示的第二行 27-35）；两者都满时
 * 等待下一轮检查。副手、光标或 2×2 合成格中的剑视为已持有；隐藏栏位中的剑无法使用，会被移除。
 * 持有与使用从不读取持有者的职业、阵营或理智（所有者 2026-12-01，“凡是单独作为物品永远不绑定角色”；
 * {@link SpecterRules#peachwoodSwordWorks}）：窗口开启期间，任何存活的参与者都保留手中的副本（保留、捡到或被给予的剑，以及理智
 * 已回升的持有者的剑），并可以用它出击。桃木剑属于这个窗口：窗口结束时所有人失去所有副本（背包、光标、合成格与已打开的容器），
 * 不再在局中存活的参与者同样如此。
 * 只有幽魂能被命中。满蓄力的一次攻击连续结算 4 次刀刺，每刀消耗 1 层里世界护盾；护盾不足 4 层时剩余刀数会击杀幽魂。
 * 部位血量池上（所有者 2026-11-30）每一刀是一次 {@link SpecterRules#PEACHWOOD_CUT_DAMAGE} 的受击：护盾层先接下，没有护盾层时落在
 * 视线所击部位，因此剩余的刀造成伤害，只有血量池致死时才击杀幽魂。
 * 与检查绑定：物品展示框、盔甲架与悦灵拒收（{@code UseEntityCallback} FAIL），饰纹陶罐不收
 * （{@code DecoratedPotBlockPeachwoodSwordMixin}），因此存放副本不会换来新剑。
 */
public final class SpecterPeachwoodService {
    /** Four knife stabs per full-charge hit. / 每次满蓄力攻击 4 次刀刺。 */
    private static final int STABS_PER_HIT = 4;
    /** Inventory sweep interval; half a second. / 背包检查间隔：半秒。 */
    private static final int MAINTAIN_INTERVAL_TICKS = 10;
    private static final int NO_SLOT = -1;
    private static boolean registered;

    private SpecterPeachwoodService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(SpecterPeachwoodService::tick);
        AttackEntityCallback.EVENT.register(SpecterPeachwoodService::onAttack);
        // Both sides: the client stops before sending the packet, the server refuses a forged one.
        // 双端生效：客户端在发包前拦截，服务端拒绝伪造的数据包。
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
                blocksEntityUse(player.getStackInHand(hand), entity) ? ActionResult.FAIL : ActionResult.PASS);
    }

    public static boolean isPeachwoodSword(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof PeachwoodSwordItem;
    }

    /** Item frames, armor stands and allays would keep the held sword. / 物品展示框、盔甲架与悦灵会收走手持的剑。 */
    static boolean blocksEntityUse(@Nullable ItemStack held, @Nullable Entity target) {
        return isPeachwoodSword(held) && target != null && BoundItemRules.takesHeldStack(target.getClass());
    }

    /** Asked by {@code DecoratedPotBlockPeachwoodSwordMixin}. / 由该 mixin 调用。 */
    public static boolean blocksBlockUse(@Nullable ItemStack held, @Nullable BlockState target) {
        return isPeachwoodSword(held) && target != null && BoundItemRules.takesHeldStack(target.getBlock().getClass());
    }

    /** Immediate pass after a window opens or closes; the periodic sweep covers everything else. / 窗口开关时立即刷新一次。 */
    public static void refresh(ServerWorld world) {
        maintain(world.getPlayers());
    }

    private static void tick(MinecraftServer server) {
        if (server.getTicks() % MAINTAIN_INTERVAL_TICKS != 0) {
            return;
        }
        maintain(server.getPlayerManager().getPlayerList());
    }

    private static void maintain(List<ServerPlayerEntity> players) {
        for (ServerPlayerEntity player : players) {
            maintain(player);
        }
    }

    /**
     * One player's sweep. An earner is kept at one usable sword; a creative or spectating player is left alone; any
     * other living participant keeps what it holds while the window is open and is granted nothing; everybody else
     * loses every copy. / 单名玩家的检查。符合发放条件者保持一把可用的剑；创造或旁观玩家不动；窗口开启期间，其他存活的参与者
     * 保留手中已有的剑，但不会获得新剑；其余所有人失去所有副本。
     */
    static void maintain(ServerPlayerEntity player) {
        boolean otherworldActive = SpecterOtherworldComponent.KEY.get(player.getServerWorld()).isActive();
        boolean changed;
        if (otherworldActive && earnsSword(player)) {
            changed = keepOneUsableSword(player);
        } else if (GameFunctions.isPlayerSpectatingOrCreative(player) || player.isSpectator()) {
            // Leave creative/spectator inventories alone so a manually given sword can be used for testing.
            // 不碰创造/旁观玩家的背包，方便手动给剑测试。
            changed = false;
        } else if (SpecterRules.peachwoodSwordWorks(otherworldActive, GameFunctions.isPlayerPlayingAndAlive(player))) {
            // Owner 2026-12-01: no sweep takes the sword from a living holder for its role, faction or sanity.
            // 所有者 2026-12-01：清扫不会因职业、阵营或理智而从存活的持有者手中收走桃木剑。
            changed = false;
        } else {
            changed = removeSwords(player);
        }
        if (changed) {
            player.getInventory().markDirty();
            player.currentScreenHandler.sendContentUpdates();
            if (player.currentScreenHandler != player.playerScreenHandler) {
                player.playerScreenHandler.sendContentUpdates();
            }
        }
    }

    /**
     * Who the open Otherworld hands a sword to (the grant only; holding and using one are
     * {@link SpecterRules#peachwoodSwordWorks}): alive and playing, not creative/spectating (a Taotie-swallowed
     * player is a spectator), not the Specter itself,
     * not faction-core effective killer faction (an Impostor at low sanity never gets one), and either cowardly or at
     * effective real sanity 35 or below. The kind Otherworld hands one to every one of them but its caster.
     * 开启的里世界把剑发给谁（仅指发放；持有与使用见 {@link SpecterRules#peachwoodSwordWorks}）：
     * 存活且参与对局、非创造/旁观（被饕餮吞下的玩家是旁观者）、不是幽魂本身、不属于阵营核心的有效杀手阵营（低理智的内鬼也不会获得），
     * 且怯懦或有效真实理智不高于 35。善良里世界发给除开启者外的每一个人。
     */
    private static boolean earnsSword(ServerPlayerEntity player) {
        if (player.isSpectator()
                || GameFunctions.isPlayerSpectatingOrCreative(player)
                || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(player.getServerWorld());
        if (otherworld.isKindOpen()) {
            return !otherworld.isKindCaster(player);
        }
        if (SpecterRules.isSpecter(GameWorldComponent.KEY.get(player.getServerWorld()).getRole(player))
                || SpecterRules.isEffectiveKiller(player)) {
            return false;
        }
        return SpecterCowardiceComponent.KEY.get(player).isCoward() || SpecterRules.isLowSanity(player);
    }

    /**
     * Keeps a usable sword: copies in hidden slots (and armor) are removed; when none is in a visible slot, the offhand,
     * on the cursor or in the crafting grid, a new one goes into the first free visible slot, or nowhere when all are
     * full. True when the inventory changed.
     * 保持一把可用的剑：隐藏栏位（及盔甲栏）中的副本被移除；可见栏位、副手、光标与合成格中都没有时，在第一个空的可见栏位放入一把
     * 新剑，全满时不放。背包有变化时返回 true。
     */
    private static boolean keepOneUsableSword(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        boolean usable = false;
        boolean changed = false;
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (!isPeachwoodSword(inventory.getStack(slot))) {
                continue;
            }
            if (isUsableSlot(slot)) {
                usable = true;
            } else {
                inventory.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (usable
                || isPeachwoodSword(player.currentScreenHandler.getCursorStack())
                || holdsSword(player.playerScreenHandler.getCraftingInput())) {
            return changed;
        }
        int target = firstFreeVisibleSlot(inventory);
        if (target == NO_SLOT) {
            return changed;
        }
        inventory.setStack(target, new ItemStack(SparkDlcItems.peachwoodSword()));
        return true;
    }

    /** Hotbar, the shown second row, or the offhand. / 快捷栏、显示中的第二行或副手。 */
    static boolean isUsableSlot(int slot) {
        return PlayerInventory.isValidHotbarIndex(slot)
                || slot == PlayerInventory.OFF_HAND_SLOT
                || LimitedInventoryRows.isSecondRowIndex(slot);
    }

    /** First empty hotbar slot, then the first empty second-row slot; -1 when full. / 第一个空快捷栏位，其次第一个空第二行栏位；全满时为 -1。 */
    private static int firstFreeVisibleSlot(PlayerInventory inventory) {
        for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
            if (inventory.getStack(slot).isEmpty()) {
                return slot;
            }
        }
        for (int slot = LimitedInventoryRows.SECOND_ROW_START;
             slot < LimitedInventoryRows.SECOND_ROW_END; slot++) {
            if (inventory.getStack(slot).isEmpty()) {
                return slot;
            }
        }
        return NO_SLOT;
    }

    private static boolean holdsSword(Inventory inventory) {
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (isPeachwoodSword(inventory.getStack(slot))) {
                return true;
            }
        }
        return false;
    }

    /** Removes every copy: inventory 0..40, the cursor, the crafting grid and open container slots. / 移除所有副本。 */
    private static boolean removeSwords(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        boolean removed = false;
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (isPeachwoodSword(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
                removed = true;
            }
        }
        ScreenHandler handler = player.currentScreenHandler;
        if (isPeachwoodSword(handler.getCursorStack())) {
            handler.setCursorStack(ItemStack.EMPTY);
            removed = true;
        }
        Inventory grid = player.playerScreenHandler.getCraftingInput();
        for (int slot = 0; slot < grid.size(); slot++) {
            if (isPeachwoodSword(grid.getStack(slot))) {
                grid.setStack(slot, ItemStack.EMPTY);
                removed = true;
            }
        }
        for (Slot slot : handler.slots) {
            if (slot.inventory != inventory && isPeachwoodSword(slot.getStack())) {
                slot.setStack(ItemStack.EMPTY);
                removed = true;
            }
        }
        return removed;
    }

    /**
     * Only a peachwood sword in the main hand against the Specter does anything, for any living holder while the
     * Otherworld is open (no role, faction or sanity of the holder is read). Every other target is cancelled so the
     * sword never hurts players or mobs; a non-full charge, a trait weapon block and a trait parry also do
     * nothing. FAIL/SUCCESS skip vanilla {@code attack()}, so the attack charge is reset here on every swing (as Wathe's
     * bat path does): a client spamming attack packets never gets more than one full-charge hit.
     * 只有主手桃木剑攻击幽魂才有效，里世界开启期间任何存活的持有者皆可（不读取持有者的职业、阵营或理智）。
     * 其他目标一律取消，桃木剑不会伤到玩家或生物；蓄力未满、词条武器封锁与词条
     * 格挡同样无效。FAIL/SUCCESS 会跳过原版 {@code attack()}，因此每次挥剑都在此重置攻击蓄力（与 Wathe 球棒路径一致）：
     * 狂发攻击包的客户端也拿不到超过一次满蓄力命中。
     */
    private static ActionResult onAttack(PlayerEntity player, World world, Hand hand, Entity target,
                                         @Nullable EntityHitResult hitResult) {
        if (world.isClient || hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        if (!(player instanceof ServerPlayerEntity attacker)) {
            return ActionResult.PASS;
        }
        ItemStack stack = attacker.getStackInHand(hand);
        if (!isPeachwoodSword(stack)) {
            return ActionResult.PASS;
        }
        float charge = attacker.getAttackCooldownProgress(0.5F);
        attacker.resetLastAttackedTicks();
        if (!(target instanceof ServerPlayerEntity victim) || !isActiveSpecter(victim)) {
            return ActionResult.FAIL;
        }
        // Require a living wielder in an open Otherworld, so a stashed sword cannot be used outside the window; who
        // the wielder is does not matter (owner 2026-12-01). Creative is exempt for in-game testing.
        // 要求持有者存活且里世界开启，避免提前藏起来的剑在窗口外使用；持有者是谁无关紧要（所有者 2026-12-01）。创造模式豁免
        // 以便测试。
        if (!attacker.isCreative() && !SpecterRules.peachwoodSwordWorks(
                SpecterOtherworldComponent.KEY.get(attacker.getServerWorld()).isActive(),
                GameFunctions.isPlayerPlayingAndAlive(attacker) && !attacker.isSpectator())) {
            return ActionResult.FAIL;
        }
        if (charge < 1.0F
                || SparkTraitsApi.blocksWeaponAction(attacker, stack)
                || SparkTraitsApi.shouldCancelMeleeAttack(attacker, victim, stack)) {
            return ActionResult.FAIL;
        }
        GameRecordManager.recordItemUse(attacker, SparkDlcItems.PEACHWOOD_SWORD_ID, victim, null);
        ServerWorld serverWorld = attacker.getServerWorld();
        for (int stab = 0; stab < STABS_PER_HIT && GameFunctions.isPlayerPlayingAndAlive(victim); stab++) {
            // Each cut is its own attack, struck through the attack core (2026-12-03): the kill in classic mode; on the
            // body-health pool (owner 2026-11-30) a hit a left Otherworld layer takes whole, and a cut that lands deals
            // the sword's attack damage (read from the stack, MeleeAttackDamage) to the part the look strikes, this kill
            // when lethal. The sword owes nothing for a kill.
            // 每一刀都是经攻击核心打出的一次单独攻击（2026-12-03）：原模式下即击杀；部位血量池上（所有者 2026-11-30）尚存的里世界
            // 护盾层会把它整个接下，落下的一刀对视线所击部位造成桃木剑的攻击伤害（从物品堆读取，MeleeAttackDamage），致死时以此
            // 击杀。桃木剑不为击杀欠下任何东西。
            Attacks.strike(BodyHit
                    .of(victim, serverWorld.getDamageSources().playerAttack(attacker), attacker,
                            GameConstants.DeathReasons.KNIFE)
                    .onLook(attacker, MeleeAttackDamage.of(stack))
                    .build(), () -> GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE));
        }
        serverWorld.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                WatheSounds.ITEM_KNIFE_STAB, SoundCategory.PLAYERS, 1.0F, 1.0F);
        return ActionResult.SUCCESS;
    }

    private static boolean isActiveSpecter(ServerPlayerEntity player) {
        if (GameFunctions.isPlayerSpectatingOrCreative(player)
                || !GameFunctions.isPlayerPlayingAndAlive(player)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        return SpecterRules.isSpecter(game.getRole(player));
    }
}
