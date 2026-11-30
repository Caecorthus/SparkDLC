package dev.caecorthus.sparkdlc.client.inventory.armor;

import dev.caecorthus.sparkdlc.headset.HeadsetSlot;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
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
 * Client rules for the armor and headset slots of the 装备 panel on Wathe's in-round inventory for every player (D10):
 * the gate, the slots, the per-frame headset rule and the shift-click / pick-up / close-return adapters. Every move is
 * an ordinary vanilla slot click that the server validates with the vanilla armor-slot rules, so the client never
 * decides what may be worn. Where the slots are drawn and hit-tested is {@code InventoryScreenLayout}'s 装备 panel.
 * Wathe 局内背包“装备”面板上护甲槽与耳机槽面向所有玩家（D10）的客户端规则：开关、槽位、逐帧耳机规则，以及 Shift 点击 / 拾取 /
 * 关闭放回的适配。每次移动都是普通的原版槽位点击，由服务器按原版护甲槽规则校验，客户端从不决定能穿什么。槽位的绘制与命中位置
 * 属于 {@code InventoryScreenLayout} 的“装备”面板。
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
     * {@link #applies} result it cached at the last {@code init}, which every 装备 seam (drawing, hit-tests,
     * shift-click, close-return) and the screen layout read, so they never disagree.
     * 由 {@code LimitedInventoryArmorSlotsMixin} 为 Wathe 的 {@code LimitedHandledScreen} 实现：上次 {@code init} 时缓存的
     * {@link #applies} 结果；所有“装备”接缝（绘制、命中检测、Shift 点击、关闭放回）与界面布局都读取它，因此彼此不会不一致。
     */
    public interface Gate {
        boolean sparkdlc$equipmentGate();
    }

    /** The cached gate of {@code screen} ({@link Gate}); false on any other screen. / 缓存的门槛；其他界面为 false。 */
    public static boolean gateOf(Screen screen) {
        return screen instanceof Gate gate && gate.sparkdlc$equipmentGate();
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
        // BEAR WP4: an accepted cursor item (the headset cell is shown then) goes back into the empty headset slot.
        // BEAR WP4：光标上的可接受物品（此时耳机格必然显示）放回空的耳机栏位。
        Slot headset = headsetSlot(handler);
        return headset == null ? -1 : LimitedInventoryArmorLayout.cursorReturnHeadsetSlotId(
                HeadsetSlots.accepts(cursor), !headset.hasStack(), shownSlotFree(handler));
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

    // ---- Headset well (BEAR WP4, E1): the real handler slot 46, at the bottom of the 装备 panel's armour column.
    // 耳机格：“装备”面板护甲列底部的真实 46 号栏位。

    /** The handler's headset slot, or null (the handler has none). / 界面中的耳机栏位，没有则为 null。 */
    public static @Nullable Slot headsetSlot(ScreenHandler handler) {
        return handler.slots.size() > HEADSET_SLOT_ID && handler.slots.get(HEADSET_SLOT_ID) instanceof HeadsetSlot slot
                ? slot : null;
    }

    /**
     * Whether the headset well is shown this frame ({@link LimitedInventoryArmorLayout#headsetShown}): the slot holds an
     * item, the cursor or inventory 0..40 holds an item it accepts, or one of Wathe's shop entries on this screen sells
     * one. Cheap enough for every frame (41 stacks and the screen's children).
     * 本帧是否显示耳机格（{@link LimitedInventoryArmorLayout#headsetShown}）：栏位中有物品、光标或背包 0..40 中有其可接受的物品、或本界面
     * 的 Wathe 商店条目出售此类物品。开销足够低，可每帧计算（41 个物品堆与界面子元素）。
     */
    public static boolean headsetShown(Screen screen, ScreenHandler handler, PlayerEntity player) {
        Slot headset = headsetSlot(handler);
        if (headset == null || !headset.isEnabled()) {
            return false;
        }
        boolean owns = false;
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size() && !owns; slot++) {
            owns = HeadsetSlots.accepts(inventory.getStack(slot));
        }
        boolean shopSells = false;
        for (Element child : screen.children()) {
            if (child instanceof LimitedInventoryScreen.StoreItemWidget store && HeadsetSlots.accepts(store.entry.stack())) {
                shopSells = true;
                break;
            }
        }
        return LimitedInventoryArmorLayout.headsetShown(headset.hasStack(), HeadsetSlots.accepts(handler.getCursorStack()),
                owns, shopSells);
    }

    /**
     * Shift-click plan for the headset cell ({@link LimitedInventoryArmorLayout#planHeadsetShiftClick}), or null.
     * 耳机格的 Shift 点击规划，没有则为 null。
     */
    public static LimitedInventoryArmorLayout.@Nullable Swap planHeadsetShiftClick(ScreenHandler handler, Slot slot) {
        Slot headset = headsetSlot(handler);
        if (headset == null) {
            return null;
        }
        ItemStack stack = slot.getStack();
        return LimitedInventoryArmorLayout.planHeadsetShiftClick(slot.id, !stack.isEmpty(), HeadsetSlots.accepts(stack),
                !headset.hasStack(), firstEmptyHotbarButton(handler));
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
        if (firstEmptyHotbarButton(handler) >= 0) {
            return true;
        }
        for (int id = SECOND_ROW_START; id < SECOND_ROW_END; id++) {
            if (!handler.getSlot(id).hasStack()) {
                return true;
            }
        }
        return false;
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
