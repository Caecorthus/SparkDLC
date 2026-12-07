package dev.caecorthus.sparkdlc.client.inventory.armor;

import dev.caecorthus.sparkdlc.headset.HeadsetSlot;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import org.jetbrains.annotations.Nullable;

import static dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout.FIRST_ARMOR_SLOT_ID;
import static dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout.HEADSET_SLOT_ID;
import static dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout.HOTBAR_END;
import static dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout.HOTBAR_START;
import static dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout.SECOND_ROW_END;
import static dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout.SECOND_ROW_START;

/**
 * Client rules for the armor and headset slots of the equipment panel on Wathe's in-round inventory for every player
 * (D10): the gate, the panel the screen shows ({@link #panelOf}), the slots and the shift-click / pick-up /
 * close-return adapters. All five slots are shown whenever the gate is open (the headset slot exists in every
 * {@code PlayerScreenHandler}, see {@code HeadsetSlot}). Every move is an ordinary vanilla slot click that the server
 * validates with the vanilla armor-slot rules, so the client never decides what may be worn. Where the slots are drawn
 * and hit-tested is {@link LimitedInventoryArmorLayout#panel}.
 * Wathe 局内背包装备面板上护甲槽与耳机槽面向所有玩家（D10）的客户端规则：开关、界面显示的面板（{@link #panelOf}）、槽位，以及
 * Shift 点击 / 拾取 / 关闭放回的适配。开关打开时五个槽位全部显示（耳机槽存在于每个 {@code PlayerScreenHandler} 中，见
 * {@code HeadsetSlot}）。每次移动都是普通的原版槽位点击，由服务器按原版护甲槽规则校验，客户端从不决定能穿什么。槽位的绘制与命中位置
 * 由 {@link LimitedInventoryArmorLayout#panel} 决定。
 */
public final class LimitedInventoryArmorSlots {
    private LimitedInventoryArmorSlots() {
    }

    /**
     * True only for Wathe's player inventory screen on a confirmed SparkDLC server; other Wathe screens and
     * non-SparkDLC servers keep Wathe's hotbar-only screen.
     * 仅在已确认的 SparkDLC 服务器上的 Wathe 玩家背包界面为真；其他界面与非 SparkDLC 服务器保持 Wathe 原样。
     */
    public static boolean applies(Screen screen, @Nullable ScreenHandler handler) {
        return screen instanceof LimitedInventoryScreen
                && handler instanceof PlayerScreenHandler
                && SparkDlcServerConnection.isConfirmedServer();
    }

    /**
     * Implemented by Wathe's {@code LimitedHandledScreen} through {@code LimitedInventoryArmorSlotsMixin}: the
     * {@link #applies} result it cached at the last {@code init}, which every equipment seam (drawing, hit-tests,
     * shift-click, close-return, the inventory medical use) reads, so they never disagree; and the panel the screen
     * shows now.
     * 由 {@code LimitedInventoryArmorSlotsMixin} 为 Wathe 的 {@code LimitedHandledScreen} 实现：上次 {@code init} 时缓存的
     * {@link #applies} 结果，所有装备接缝（绘制、命中检测、Shift 点击、关闭放回、背包医疗使用）都读取它，因此彼此不会不一致；以及界面
     * 当前显示的面板。
     */
    public interface Gate {
        boolean sparkdlc$equipmentGate();

        /**
         * The equipment panel for the screen's current size and strip anchor, or null while the gate is closed.
         * Computed on each call, so it is valid from {@code init} on.
         * 按界面当前尺寸与热栏锚点得到的装备面板；开关关闭时为 null。每次调用都重新计算，因此自 {@code init} 起有效。
         */
        LimitedInventoryArmorLayout.@Nullable Panel sparkdlc$equipmentPanel();
    }

    /** The cached gate of {@code screen} ({@link Gate}); false on any other screen. / 缓存的门槛；其他界面为 false。 */
    public static boolean gateOf(Screen screen) {
        return screen instanceof Gate gate && gate.sparkdlc$equipmentGate();
    }

    /**
     * Implemented by a screen that draws the in-round inventory it was opened from underneath itself (the AXMC
     * attachment sheet), so what that inventory draws (the body figure beside its slots) is on screen too.
     * 由把打开自己的局内背包画在自身下方的界面实现（AXMC 配件图纸），因此该背包所画的内容（槽位旁的身体示意图）也在屏幕上。
     */
    public interface DrawsInventoryBelow {
        /** The screen drawn underneath, or null. / 画在下方的界面；没有则为 null。 */
        @Nullable Screen inventoryBelow();
    }

    /**
     * Whether {@code screen} shows a gated inventory ({@link #gateOf}), itself or underneath it
     * ({@link DrawsInventoryBelow}): the body figure is then drawn beside the equipment slots, not in the HUD corner.
     * {@code screen} 是否显示开关打开的背包（{@link #gateOf}），无论是它自己还是画在它下方的（{@link DrawsInventoryBelow}）：此时身体
     * 示意图画在装备槽位旁，而不是 HUD 左上角。
     */
    public static boolean showsGatedInventory(@Nullable Screen screen) {
        if (screen instanceof DrawsInventoryBelow overlay) {
            screen = overlay.inventoryBelow();
        }
        return screen != null && gateOf(screen);
    }

    /**
     * The equipment panel {@code screen} shows ({@link Gate#sparkdlc$equipmentPanel}), or null: another screen, or the
     * gate closed. / {@code screen} 显示的装备面板；其他界面或开关关闭时为 null。
     */
    public static LimitedInventoryArmorLayout.@Nullable Panel panelOf(@Nullable Screen screen) {
        return screen instanceof Gate gate ? gate.sparkdlc$equipmentPanel() : null;
    }

    /** The handler slot shown at armor index {@code index} (0 = head .. 3 = feet). / 护甲序号对应的槽位。 */
    public static Slot armorSlot(ScreenHandler handler, int index) {
        return handler.getSlot(FIRST_ARMOR_SLOT_ID + index);
    }

    /**
     * Shift-click plan for {@code slot} (see {@link LimitedInventoryArmorLayout#planShiftClick}); the preferred armor
     * slot is vanilla's {@code getPreferredEquipmentSlot}, the same test {@code ArmorSlot.canInsert} uses.
     * Shift 点击规划；首选护甲槽取原版 {@code getPreferredEquipmentSlot}，与 {@code ArmorSlot.canInsert} 相同。
     */
    public static LimitedInventoryArmorLayout.@Nullable Swap planShiftClick(PlayerEntity player, ScreenHandler handler,
                                                                           Slot slot) {
        ItemStack stack = slot.getStack();
        int preferred = preferredArmorSlotId(player, stack);
        boolean preferredEmpty = preferred >= 0 && !handler.getSlot(preferred).hasStack();
        return LimitedInventoryArmorLayout.planShiftClick(
                slot.id, !stack.isEmpty(), preferred, preferredEmpty, firstEmptyHotbarButton(handler));
    }

    /**
     * Shift-click plan for the moves that start or end in the second row
     * ({@link LimitedInventoryArmorLayout#planShiftMove}), or null: the slot of the 装备 panel an item goes into is its
     * empty preferred armor slot, else the empty headset slot that accepts it, the order the {@code SWAP} plans try.
     * 起点或终点在第二行的 Shift 点击规划（{@link LimitedInventoryArmorLayout#planShiftMove}），没有则为 null：物品进入的“装备”
     * 面板槽位是其空着的首选护甲槽，否则是接受它的空耳机栏位，与 {@code SWAP} 规划尝试的顺序相同。
     */
    public static LimitedInventoryArmorLayout.@Nullable Move planShiftMove(PlayerEntity player, ScreenHandler handler,
                                                                         Slot slot) {
        ItemStack stack = slot.getStack();
        int equip = preferredArmorSlotId(player, stack);
        if (equip < 0 || handler.getSlot(equip).hasStack()) {
            equip = HeadsetSlots.accepts(stack) && !headsetSlot(handler).hasStack() ? HEADSET_SLOT_ID : -1;
        }
        return LimitedInventoryArmorLayout.planShiftMove(slot.id, !stack.isEmpty(), handler.getCursorStack().isEmpty(),
                equip, firstEmptyHotbarButton(handler), firstEmptySecondRowSlotId(handler));
    }

    /**
     * Shift-click plan from the second row into the first empty hotbar slot
     * ({@link LimitedInventoryArmorLayout#planSecondRowToHotbar}), or null; tried after {@link #planShiftMove}, so an item
     * that belongs in an empty 装备 slot still goes there first, as with vanilla's quick-move.
     * 从第二行移到第一个空快捷栏格的 Shift 点击规划，没有则为 null；在 {@link #planShiftMove} 之后尝试，因此属于某个空“装备”
     * 槽位的物品仍先进入该槽位，与原版快速移动相同。
     */
    public static LimitedInventoryArmorLayout.@Nullable Swap planSecondRowToHotbar(ScreenHandler handler, Slot slot) {
        return LimitedInventoryArmorLayout.planSecondRowToHotbar(slot.id, slot.hasStack(),
                handler.getCursorStack().isEmpty(), firstEmptyHotbarButton(handler));
    }

    /**
     * The armor slot the cursor piece is put back into before the screen closes (see
     * {@link LimitedInventoryArmorLayout#cursorReturnArmorSlotId}), or -1.
     * 关闭界面前光标上的护甲应放回的护甲槽，没有则为 -1。
     */
    public static int cursorReturnSlotId(PlayerEntity player, ScreenHandler handler) {
        ItemStack cursor = handler.getCursorStack();
        int preferred = preferredArmorSlotId(player, cursor);
        boolean preferredEmpty = preferred >= 0 && !handler.getSlot(preferred).hasStack();
        int armor = LimitedInventoryArmorLayout.cursorReturnArmorSlotId(
                !cursor.isEmpty(), preferred, preferredEmpty, shownSlotFree(handler));
        if (armor >= 0) {
            return armor;
        }
        // BEAR WP4: an accepted cursor item goes back into the empty headset slot (always shown with the equipment panel).
        // BEAR WP4：光标上的可接受物品放回空的耳机栏位（耳机格随装备面板始终显示）。
        return LimitedInventoryArmorLayout.cursorReturnHeadsetSlotId(HeadsetSlots.accepts(cursor),
                !headsetSlot(handler).hasStack(), shownSlotFree(handler));
    }

    private static int preferredArmorSlotId(PlayerEntity player, ItemStack stack) {
        if (stack.isEmpty()) {
            return -1;
        }
        EquipmentSlot equipment = player.getPreferredEquipmentSlot(stack);
        return LimitedInventoryArmorLayout.armorSlotIdForEntitySlot(
                equipment.getType() == EquipmentSlot.Type.HUMANOID_ARMOR, equipment.getEntitySlotId());
    }

    /**
     * A plain press on a worn piece with an empty cursor is allowed only while a shown slot is free (see
     * {@link LimitedInventoryArmorLayout#mayPickUpArmor}); every other press is Wathe's.
     * 空光标点击已穿护甲仅在有空的显示栏位时允许；其他按下交给 Wathe。
     */
    public static boolean mayPickUp(ScreenHandler handler, Slot slot) {
        return LimitedInventoryArmorLayout.mayPickUpArmor(slot.id, slot.hasStack(), handler.getCursorStack().isEmpty(),
                shownSlotFree(handler));
    }

    // ---- Headset slot (BEAR WP4, E1): the real handler slot 46, at the bottom of the equipment panel's slot column,
    // shown for every player. 耳机格：装备面板槽位列底部的真实 46 号栏位，对所有玩家显示。

    /**
     * The handler's headset slot. Every {@code PlayerScreenHandler} has it at index 46 on both sides
     * ({@code HeadsetPlayerScreenHandlerMixin} appends it in the constructor), and the 装备 gate requires that handler.
     * 界面中的耳机栏位。每个 {@code PlayerScreenHandler} 在两端都在下标 46 处拥有它（{@code HeadsetPlayerScreenHandlerMixin}
     * 在构造器中追加），而装备开关要求的正是这种界面。
     */
    public static HeadsetSlot headsetSlot(ScreenHandler handler) {
        return (HeadsetSlot) handler.getSlot(HEADSET_SLOT_ID);
    }

    /**
     * Shift-click plan for the headset cell ({@link LimitedInventoryArmorLayout#planHeadsetShiftClick}), or null.
     * 耳机格的 Shift 点击规划，没有则为 null。
     */
    public static LimitedInventoryArmorLayout.@Nullable Swap planHeadsetShiftClick(ScreenHandler handler, Slot slot) {
        ItemStack stack = slot.getStack();
        return LimitedInventoryArmorLayout.planHeadsetShiftClick(slot.id, !stack.isEmpty(), HeadsetSlots.accepts(stack),
                !headsetSlot(handler).hasStack(), firstEmptyHotbarButton(handler));
    }

    /**
     * The worn headset item leaves on an empty cursor only while a shown slot is free (same reason as
     * {@link #mayPickUp}); every other press is Wathe's. / 已戴的耳机物品仅在有空的显示栏位时才能用空光标取下（理由同
     * {@link #mayPickUp}）；其他按下交给 Wathe。
     */
    public static boolean mayPickUpHeadset(ScreenHandler handler, Slot slot) {
        return LimitedInventoryArmorLayout.mayPickUpHeadset(slot.id, slot.hasStack(),
                handler.getCursorStack().isEmpty(), shownSlotFree(handler));
    }

    /**
     * A hotbar slot is free, or a second-row slot: where the server's close offer of a cursor stack lands before any
     * hidden slot.
     * 有空快捷栏格，或有空的第二行格：服务器在关闭界面时放回光标物品会先落在这些位置，而不是隐藏栏位。
     */
    private static boolean shownSlotFree(ScreenHandler handler) {
        return firstEmptyHotbarButton(handler) >= 0 || firstEmptySecondRowSlotId(handler) >= 0;
    }

    private static int firstEmptySecondRowSlotId(ScreenHandler handler) {
        for (int id = SECOND_ROW_START; id < SECOND_ROW_END; id++) {
            if (!handler.getSlot(id).hasStack()) {
                return id;
            }
        }
        return -1;
    }

    private static int firstEmptyHotbarButton(ScreenHandler handler) {
        for (int id = HOTBAR_START; id < HOTBAR_END; id++) {
            if (!handler.getSlot(id).hasStack()) {
                return id - HOTBAR_START;
            }
        }
        return -1;
    }
}
