package dev.caecorthus.sparkdlc.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.item.SerialPistolItem;
import net.minecraft.block.BlockState;
import net.minecraft.block.DecoratedPotBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.jetbrains.annotations.Nullable;

/**
 * Binding rules for the two serial pistols, used by the guard mixins in {@code mixin/serialkiller/} and by
 * {@link SerialPistolGuardService}. The Serial Killer's psycho hands out a pair at its start and takes that pair back
 * at its end. They never become item entities, never drop on death, never move out of the slot they are in, and
 * are never handed to a world container (item frame, armor stand, allay, decorated pot). Identified by class, so the
 * checks stay safe before registry lookups. Mirrors, never shares, other roles' bound-item guards.
 * 两把连环手枪的绑定规则，供 {@code mixin/serialkiller/} 中的防护 mixin 与 {@link SerialPistolGuardService} 使用。
 * 连环杀手的疯魔在开始时发放一对手枪，结束时收回这一对。手枪永不变成掉落物、死亡不掉落、不能离开所在栏位、
 * 不能交给世界容器（物品展示框、盔甲架、悦灵、饰纹陶罐）。按物品类识别，不依赖注册表。
 * 仿照（但不共享）其他职业的绑定物品防护。
 *
 * <p>Owner 2026-11-30 (the USEC rule): nobody loses a pistol for not being the Serial Killer, and whoever holds one
 * fires it. A pistol in another role's inventory (a role change during psycho, an admin's {@code /give}) is bound to
 * that holder's life only; the guards above read the item, never the role. Since 2026-12-02 the same holds for the
 * Serial Killer: outside psycho it keeps and fires any pistol it holds (one bought, looted or given), and the end of
 * its psycho takes back only the pair that psycho seated ({@link #psychoPairSlots}).</p>
 * <p>负责人 2026-11-30（同 USEC 规则）：不会因为不是连环杀手而被收走手枪，谁持有谁能开火。其他身份背包里的手枪
 * （疯魔期间转职、管理员 {@code /give}）只与该持有者的生命绑定；上述防护只看物品，从不看身份。2026-12-02 起连环杀手也一样：
 * 不在疯魔中时，它保留并可以使用手里的任何手枪（买来的、搜到的或别人给的），疯魔结束时只收回这次疯魔发放并就位的那一对
 * （{@link #psychoPairSlots}）。</p>
 */
public final class SerialPistolInventoryRules {
    private SerialPistolInventoryRules() {
    }

    public static boolean isPistol(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof SerialPistolItem;
    }

    /** Refuses every drop of a pistol into an item entity (Q, Ctrl+Q, any server drop path). / 拒绝把手枪丢成掉落物。 */
    public static boolean blocksDrop(@Nullable ItemStack stack) {
        return isPistol(stack);
    }

    /** Excludes the pistols from Wathe's death-drop loop. / 将手枪排除出 Wathe 死亡掉落流程。 */
    public static boolean blocksDeathDrop(@Nullable ItemStack stack) {
        return isPistol(stack);
    }

    /**
     * Sweep scope: creative players are left alone (they can clone any item anyway); everyone else who is not playing
     * and alive loses every pistol copy. Never a living holder, whatever the role and whether or not in psycho (owner
     * 2026-12-02; until then a Serial Killer outside psycho was swept too).
     * 清扫范围：创造模式玩家不处理（本就可复制任意物品）；其余不在对局中或已死亡的持有者会失去所有手枪副本。存活的持有者永远不会
     * 被清扫，不论身份、不论是否处于疯魔（负责人 2026-12-02；此前不在疯魔中的连环杀手也会被清扫）。
     */
    public static boolean sweeps(boolean creative, boolean playingAndAlive) {
        return !creative && !playingAndAlive;
    }

    /**
     * The slots of the pair a Serial Killer's psycho seated, for its end to take back: the off hand when it holds the
     * left pistol, and the hotbar slot the psycho lock holds the main pistol in ({@code lockedHotbarSlot}, -1 for
     * none). The off-hand left pistol is what tells that a pair is out: psycho only starts with an empty off hand, the
     * grant puts the left pistol there, and the slot guards never let a pistol change slots, so no other copy (one
     * bought, looted or given) can lie there. Without it nothing is taken. Any other copy stays with its holder.
     * 连环杀手的疯魔发放并就位的那一对手枪所在的栏位，供疯魔结束时收回：副手持有左持枪时即副手栏，以及疯魔选槽锁让主手枪所在的
     * 快捷栏位（{@code lockedHotbarSlot}，没有则为 -1）。副手里的左持枪就是「这一对已发放」的标志：疯魔只在副手为空时才能开始，
     * 发放时把左持枪放进副手，而栏位防护不允许手枪换栏位，所以其他副本（买来的、搜到的或别人给的）不可能躺在那里。副手没有左持枪
     * 时什么也不收。其余副本留在持有者身上。
     *
     * @return the slots to empty, none when no pair is out / 需要清空的栏位；没有已发放的一对时为空
     */
    public static int[] psychoPairSlots(boolean leftPistolInOffHand, int lockedHotbarSlot) {
        if (!leftPistolInOffHand) {
            return new int[0];
        }
        return lockedHotbarSlot >= 0
                ? new int[] {PlayerInventory.OFF_HAND_SLOT, lockedHotbarSlot}
                : new int[] {PlayerInventory.OFF_HAND_SLOT};
    }

    /**
     * World-interaction veto for the stack in the used hand: vanilla 1.21.1 item frames (glow included), armor stands
     * and allays take the held stack, and a decorated pot inserts any held item.
     * 针对所用手中物品的世界交互否决：原版 1.21.1 中物品展示框（含荧光）、盔甲架与悦灵会拿走手持物品，饰纹陶罐会放入任意手持物品。
     */
    public static boolean blocksEntityUse(@Nullable ItemStack held, @Nullable Entity target) {
        return isPistol(held) && target != null && takesHeldStack(target.getClass());
    }

    /** Block counterpart of {@link #blocksEntityUse}. / {@link #blocksEntityUse} 的方块版本。 */
    public static boolean blocksBlockUse(@Nullable ItemStack held, @Nullable BlockState target) {
        return isPistol(held) && target != null && takesHeldStack(target.getBlock().getClass());
    }

    /** Pure class check, testable without a bootstrapped registry. / 纯类判断，无需引导注册表即可测试。 */
    static boolean takesHeldStack(@Nullable Class<?> targetType) {
        return targetType != null
                && (ItemFrameEntity.class.isAssignableFrom(targetType)
                || ArmorStandEntity.class.isAssignableFrom(targetType)
                || AllayEntity.class.isAssignableFrom(targetType)
                || DecoratedPotBlock.class.isAssignableFrom(targetType));
    }

    /**
     * Server-side slot-click veto. Gathers side-effect-free facts from the live handler and decides through the pure
     * {@link #blocksSlotClick(boolean, boolean, boolean)} core.
     * 服务端栏位点击否决：从当前界面收集无副作用的事实，再交由纯函数判定。
     */
    public static boolean blocksSlotClick(@Nullable PlayerEntity player, int slotIndex, int button,
                                          @Nullable SlotActionType actionType) {
        if (player == null || actionType == null) {
            return false;
        }
        ScreenHandler handler = player.currentScreenHandler;
        PlayerInventory inventory = player.getInventory();
        Slot clicked = slotIndex >= 0 && slotIndex < handler.slots.size() ? handler.slots.get(slotIndex) : null;
        // For SWAP the button is the PlayerInventory index of the other side: hotbar 0..8, or 40 for the offhand.
        // SWAP 时 button 为另一侧的 PlayerInventory 下标：快捷栏 0..8，副手为 40。
        boolean swapSourcePistol = actionType == SlotActionType.SWAP
                && button >= 0 && button < inventory.size()
                && isPistol(inventory.getStack(button));
        return blocksSlotClick(isPistol(handler.getCursorStack()),
                clicked != null && isPistol(clicked.getStack()), swapSourcePistol);
    }

    /**
     * Pure decision: the pistols are fixed in place for as long as they exist, so any click that would pick up, place,
     * swap, throw, shift-move, drag or clone a pistol is refused. The hotbar lock and the off-hand fire path both rely
     * on the main pistol staying in its hotbar slot and the left pistol in the off hand.
     * 纯函数判定：手枪存在期间固定不动，任何会拿起、放下、交换、抛出、Shift 移动、拖拽或复制手枪的点击一律拒绝。
     * 快捷栏锁定与副手开火都依赖主手枪留在快捷栏、左持枪留在副手。
     */
    static boolean blocksSlotClick(boolean cursorPistol, boolean slotPistol, boolean swapSourcePistol) {
        return cursorPistol || slotPistol || swapSourcePistol;
    }

    /** The F-key hand swap would move both pistols; refused while either hand holds one. / 任一手持枪时拒绝 F 键换手。 */
    public static boolean blocksHandSwap(@Nullable ItemStack mainHand, @Nullable ItemStack offHand) {
        return isPistol(mainHand) || isPistol(offHand);
    }
}
