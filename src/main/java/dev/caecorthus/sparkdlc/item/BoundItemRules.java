package dev.caecorthus.sparkdlc.item;

import dev.caecorthus.sparkdlc.util.GiveCommandDropScope;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.function.Predicate;
import net.minecraft.block.DecoratedPotBlock;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Transfer checks shared by role-bound items. Each role keeps its own item predicate (by class, so the checks stay safe
 * before registry lookups) and its own entity, block, drop and death-drop wrappers. {@link #takesHeldStack} is the
 * world-target check; the strict slot-click policy is only for items that may never leave the holder's own slots by any
 * route (Time Stealer, Potion Gunner, Abyss Listener, Wither Gohei). The Bell Ringer and the Black Raven keep their own,
 * more permissive click rules. There is no creative exemption.
 * 角色绑定物品共用的转移判定。各职业保留自己的物品谓词（按物品类识别，因此不依赖注册表获取）以及实体、方块、丢弃与死亡掉落
 * 包装。{@link #takesHeldStack} 是世界目标判断；严格栏位点击策略只用于任何途径都不得离开持有者自身栏位的物品（窃时者、
 * 药炮手、聆渊者、凋灵御币）。敲钟人与黑羽鸦保留各自更宽松的点击规则。没有创造模式豁免。
 */
public final class BoundItemRules {
    private BoundItemRules() {
    }

    /**
     * World targets that take the stack in the used hand: vanilla 1.21.1 item frames (glow included), armor stands and
     * allays take the held stack, and a decorated pot inserts any held item. Pure class check, testable without a
     * bootstrapped registry.
     * 会拿走所用手中物品的世界目标：原版 1.21.1 中物品展示框（含荧光）、盔甲架与悦灵会拿走手持物品，饰纹陶罐会放入任意
     * 手持物品。纯类判断，无需引导注册表即可测试。
     */
    public static boolean takesHeldStack(@Nullable Class<?> targetType) {
        return targetType != null
                && (ItemFrameEntity.class.isAssignableFrom(targetType)
                || ArmorStandEntity.class.isAssignableFrom(targetType)
                || AllayEntity.class.isAssignableFrom(targetType)
                || DecoratedPotBlock.class.isAssignableFrom(targetType));
    }

    /**
     * Pure: whether a refused drop of a bound item that any holder may keep goes back into the holder's inventory
     * (owner 2026-12-01: a standalone item is never bound to a role, so no role's reconcile can be relied on to
     * restore it). A living free holder ({@code matchParticipant} false, {@link OffMatchUse#isMatchParticipant}) and a
     * playing, living participant of any role keep it; the copy of a participant who is not playing and alive is
     * destroyed, as the sweeps would strip it anyway.
     * 纯函数：任何持有者都可保留的绑定物品被拒绝丢弃后是否放回持有者背包（所有者 2026-12-01：单独作为物品的东西永远不绑定
     * 角色，因此不能指望某个职业的校正来补回）。存活的自由持有者（{@code matchParticipant} 为 false，
     * {@link OffMatchUse#isMatchParticipant}）与任何职业的在局存活参与者都保留；不在局或已死亡的参与者的副本被销毁，
     * 清扫本来也会收走。
     */
    public static boolean keepsRefusedDrop(boolean alive, boolean matchParticipant, boolean playingAndAlive) {
        return alive && (!matchParticipant || playingAndAlive);
    }

    /**
     * Server follow-up of a refused drop, called by the drop guards of the any-holder bound items before they cancel.
     * Some callers already took the stack out of its slot (the hotbar drop key, a closing screen's cursor), so a plain
     * refusal would delete it. Move semantics, as the Potion Gunner's guard: the passed stack is emptied and a copy
     * goes back into the emptied selected slot or the first free slot; what does not fit returns to the passed stack.
     * Vanilla {@code /give}'s cosmetic copy ({@link GiveCommandDropScope}) is left alone. No-op on the client.
     * 丢弃被拒后的服务端处理，由任何持有者可用的绑定物品的丢弃防护在取消之前调用。有些调用方已先把物品堆移出栏位（快捷栏
     * 丢弃键、关闭界面时的光标），单纯拒绝会把它删除。与药炮手的防护一样采用移动语义：清空传入的物品堆，把副本放回已空的
     * 当前选中栏位或第一个空栏位；放不下的部分回到传入的物品堆。原版 {@code /give} 的装饰性副本
     * （{@link GiveCommandDropScope}）不处理。客户端无操作。
     */
    public static void keepRefusedDrop(@Nullable PlayerEntity player, @Nullable ItemStack refused) {
        if (!(player instanceof ServerPlayerEntity holder) || refused == null || refused.isEmpty()
                || GiveCommandDropScope.isCosmeticCopy(refused)
                || !keepsRefusedDrop(holder.isAlive(), OffMatchUse.isMatchParticipant(holder),
                GameFunctions.isPlayerPlayingAndAlive(holder))) {
            return;
        }
        ItemStack kept = refused.copy();
        refused.setCount(0);
        PlayerInventory inventory = holder.getInventory();
        if (inventory.getStack(inventory.selectedSlot).isEmpty()) {
            inventory.setStack(inventory.selectedSlot, kept);
        } else if (!inventory.insertStack(kept) && !kept.isEmpty()) {
            refused.setCount(kept.getCount());
        }
        inventory.markDirty();
    }

    /**
     * Server-side strict slot-click veto for the stacks {@code bound} accepts. Gathers side-effect-free facts from the
     * live handler and decides through the pure {@link #blocksStrictSlotClick(SlotClick)} core.
     * 对 {@code bound} 接受的物品进行服务端严格栏位点击否决。从当前界面收集无副作用的事实，再交由纯函数
     * {@link #blocksStrictSlotClick(SlotClick)} 判定。
     */
    public static boolean blocksStrictSlotClick(@Nullable PlayerEntity player, int slotIndex, int button,
                                                @Nullable SlotActionType actionType, Predicate<ItemStack> bound) {
        if (player == null || actionType == null) {
            return false;
        }
        ScreenHandler handler = player.currentScreenHandler;
        PlayerInventory inventory = player.getInventory();
        boolean validSlot = slotIndex >= 0 && slotIndex < handler.slots.size();
        Slot clicked = validSlot ? handler.slots.get(slotIndex) : null;
        // For SWAP the button is the PlayerInventory index of the other side: hotbar 0..8, or 40 for the offhand.
        // SWAP 时 button 为另一侧的 PlayerInventory 下标：快捷栏 0..8，副手为 40。
        boolean swapSourceBound = actionType == SlotActionType.SWAP
                && button >= 0 && button < inventory.size()
                && bound.test(inventory.getStack(button));
        return blocksStrictSlotClick(new SlotClick(
                actionType,
                button,
                bound.test(handler.getCursorStack()),
                validSlot,
                clicked != null && bound.test(clicked.getStack()),
                clicked != null && clicked.inventory == inventory,
                swapSourceBound,
                // The offhand is also reachable as a handler slot (PlayerScreenHandler index 45 → inventory index 40).
                // 副手也可作为界面栏位被直接点击（PlayerScreenHandler 下标 45 → 背包下标 40）。
                clicked != null && clicked.inventory == inventory
                        && clicked.getIndex() == PlayerInventory.OFF_HAND_SLOT));
    }

    /**
     * Pure strict decision, checked in order. Beyond the Bell Ringer rules it adds two tightenings: QUICK_MOVE of a
     * bound stack is always refused (in the holder's own screen it can only push a hotbar stack into the hidden main
     * slots 9-35, and Wathe's limited screen never sends it), and SWAP with button 40 involving a bound stack is refused
     * (the offhand is invisible in Wathe's UI). The offhand rule covers both routes into the offhand: the button-40 swap
     * and a click on the offhand handler slot itself (a number-key SWAP there, or a PICKUP placing a bound cursor
     * there). Taking a bound stack out of the offhand with PICKUP stays allowed. Still allowed: PICKUP (left, or
     * right-click half-split) within the holder's own slots, PICKUP_ALL on an own slot, and hotbar number-key SWAP
     * between own slots.
     * 纯函数严格判定，按顺序检查。在敲钟人规则之上增加两条收紧：绑定物品的 QUICK_MOVE 一律拒绝（在自身界面中它只会把快捷栏
     * 物品推入隐藏的主背包 9-35 格，而 Wathe 的受限界面从不发送它）；涉及绑定物品的副手 SWAP（button 40）拒绝
     * （副手在 Wathe 界面中不可见）。副手规则覆盖进入副手的两条途径：button 40 交换，以及直接点击副手界面栏位
     * （在该栏位上的数字键 SWAP，或以 PICKUP 把绑定光标放入该栏位）。用 PICKUP 从副手取出绑定物品仍然允许。仍然允许：
     * 在自身栏位内的 PICKUP（左键或右键半分）、在自身栏位上的 PICKUP_ALL，以及自身栏位之间的快捷栏数字键 SWAP。
     */
    public static boolean blocksStrictSlotClick(SlotClick click) {
        SlotActionType action = click.action();
        // (a) Number-key/offhand swap of a bound item into a foreign slot (Bell). / 数字键或副手交换把绑定物品换入外部栏位（敲钟人）。
        if (action == SlotActionType.SWAP && !click.playerSlot() && click.swapSourceBound()) {
            return true;
        }
        // (b) Offhand swap involving a bound item, even between own slots. / 涉及绑定物品的副手交换，即使在自身栏位之间。
        if (action == SlotActionType.SWAP
                && (click.button() == PlayerInventory.OFF_HAND_SLOT || click.offhandSlot())
                && (click.slotBound() || click.swapSourceBound())) {
            return true;
        }
        // (c) Nothing bound is involved. / 未涉及绑定物品。
        if (!click.cursorBound() && !click.slotBound()) {
            return false;
        }
        // (d) Throw and creative clone. / 抛出与创造模式复制。
        if (action == SlotActionType.THROW || action == SlotActionType.CLONE) {
            return true;
        }
        // (e) Shift-click, always (tightening). / Shift 点击，一律拒绝（收紧）。
        if (action == SlotActionType.QUICK_MOVE) {
            return true;
        }
        // (f) Drag distribution with a bound cursor. / 光标持有绑定物品时的拖拽分配。
        if (action == SlotActionType.QUICK_CRAFT && click.cursorBound()) {
            return true;
        }
        // (f2) Placing a bound cursor onto the offhand slot (tightening). / 把绑定光标放入副手栏位（收紧）。
        if (action == SlotActionType.PICKUP && click.cursorBound() && click.offhandSlot()) {
            return true;
        }
        // (g) Anything else must stay inside the holder's own inventory slots (Bell). / 其余操作必须留在持有者自身背包栏位（敲钟人）。
        return !click.validSlot() || !click.playerSlot();
    }

    /**
     * Side-effect-free facts about one slot click; "bound" means a stack the caller's predicate accepts.
     * 单次栏位点击的无副作用事实；“绑定”指调用方谓词接受的物品堆。
     *
     * @param button          the raw click button; for SWAP the other side's PlayerInventory index (40 = offhand)
     * @param cursorBound     the handler's cursor holds a bound stack
     * @param validSlot       the slot index addresses a real handler slot (not -999 or another sentinel)
     * @param slotBound       the clicked slot holds a bound stack
     * @param playerSlot      the clicked slot belongs to the clicker's own PlayerInventory
     * @param swapSourceBound for SWAP, the PlayerInventory stack at {@code button} is bound
     * @param offhandSlot     the clicked slot is the clicker's own offhand (PlayerInventory index 40)
     */
    public record SlotClick(SlotActionType action, int button, boolean cursorBound, boolean validSlot,
                            boolean slotBound, boolean playerSlot, boolean swapSourceBound, boolean offhandSlot) {
    }
}
