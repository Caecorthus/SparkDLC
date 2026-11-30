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
 * {@link SerialPistolGuardService}. For the Serial Killer the pistols exist only in psycho mode: they come with it and
 * leave with it. They never become item entities, never drop on death, never move out of the slot they are in, and
 * are never handed to a world container (item frame, armor stand, allay, decorated pot). Identified by class, so the
 * checks stay safe before registry lookups. Mirrors, never shares, other roles' bound-item guards.
 * 两把连环手枪的绑定规则，供 {@code mixin/serialkiller/} 中的防护 mixin 与 {@link SerialPistolGuardService} 使用。
 * 对连环杀手而言手枪只在疯魔期间存在：随疯魔而来、随疯魔而去。手枪永不变成掉落物、死亡不掉落、不能离开所在栏位、
 * 不能交给世界容器（物品展示框、盔甲架、悦灵、饰纹陶罐）。按物品类识别，不依赖注册表。
 * 仿照（但不共享）其他职业的绑定物品防护。
 *
 * <p>Owner 2026-11-30 (the USEC rule): nobody loses a pistol for not being the Serial Killer, and whoever holds one
 * fires it. A pistol in another role's inventory (a role change during psycho, an admin's {@code /give}) is bound to
 * that holder's life only; the guards above read the item, never the role.</p>
 * <p>负责人 2026-11-30（同 USEC 规则）：不会因为不是连环杀手而被收走手枪，谁持有谁能开火。其他身份背包里的手枪
 * （疯魔期间转职、管理员 {@code /give}）只与该持有者的生命绑定；上述防护只看物品，从不看身份。</p>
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
     * Holder entitlement, one rule for keeping a pistol and for firing it: playing (round running, has a role) and
     * alive. The psycho requirement is the Serial Killer's own lifecycle, so it binds the Serial Killer alone; any
     * other holder is entitled without it (owner 2026-11-30).
     * 持有资格，保留手枪与开火共用同一条规则：正在对局（回合进行、有身份）且存活。疯魔要求是连环杀手自己的生命周期，
     * 只约束连环杀手；其他持有者不需要疯魔（负责人 2026-11-30）。
     */
    public static boolean isEntitled(boolean playingAndAlive, boolean serialKiller, int psychoTicks) {
        return playingAndAlive && (!serialKiller || psychoTicks > 0);
    }

    /**
     * Sweep scope: creative players are left alone (they can clone any item anyway); everyone else who is not
     * entitled loses every pistol copy: a dead or non-playing holder, and a Serial Killer outside psycho. Never a
     * living holder of another role.
     * 清扫范围：创造模式玩家不处理（本就可复制任意物品）；其余无资格者会失去所有手枪副本：已死亡或不在对局中的持有者，
     * 以及不在疯魔中的连环杀手。存活的其他身份持有者永远不会被清扫。
     */
    public static boolean sweeps(boolean creative, boolean entitled) {
        return !creative && !entitled;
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
