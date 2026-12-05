package dev.caecorthus.sparkdlc.client.mixin.inventory;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.health.BodyPortraitPainter;
import dev.caecorthus.sparkdlc.client.inventory.EquipmentPanelPainter;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorSlots;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenZones;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Shows the vanilla armor slots 5..8 on Wathe's player inventory for every player (D10), in the 装备 panel. Wathe's
 * screen draws and hit-tests only hotbar slots 36..44 and never sends a shift-click; these seams paint the 装备 panel
 * ({@link EquipmentPanelPainter}: portrait, brass wells, vanilla empty-slot icons) as a drawable, draw the slots into its
 * wells with the screen's own {@code ExpressUi.hover}, let
 * Wathe's own click, drag, release and hover code find the armor slots, turn an eligible shift-click into one vanilla
 * {@code SWAP} (or, to and from the second row, into {@code PICKUP} clicks on source and destination), and put a cursor armor piece back into its empty armor slot before a close would offer it to the hidden
 * main inventory. Drawing and hit-testing read the same wells: {@code InventoryScreenLayout}'s 装备 panel, from
 * {@link InventoryScreenZones#layoutOf} (refreshed at the head of every {@code render}), so they cannot drift apart.
 * Client presentation only: every move is a vanilla slot click the server validates with the vanilla armor-slot rules;
 * no packet, NBT or server rule changes. The slots are live exactly while the layout has a 装备 panel, whose gate is
 * {@link LimitedInventoryArmorSlots#applies}, cached at {@code init} and handed to the layout through
 * {@link LimitedInventoryArmorSlots.Gate}.
 * BEAR WP4 (E1) adds the headset well (handler slot 46, present in every {@code PlayerScreenHandler}) at the bottom of
 * the panel's slot column through the same seams, for every player whenever the panel shows: drawn, hit-tested,
 * focused, shift-clicked (one {@code SWAP}) and returned on close like an armor slot; the server validates with
 * {@code HeadsetSlot.canInsert}, so showing it changes no rule.
 * 为所有玩家在 Wathe 玩家背包的“装备”面板中显示原版护甲槽 5..8（D10）。Wathe 界面只绘制并命中检测快捷栏槽 36..44，且从不发送
 * Shift 点击；这些接缝把“装备”面板（{@link EquipmentPanelPainter}：正面像、黄铜凹槽、原版空槽图标）作为可绘制元素加入并把槽位连同
 * 界面自己的 {@code ExpressUi.hover} 悬停画进凹槽，让
 * Wathe 自己的点击、拖动、松开与悬停代码能找到护甲槽，把符合条件的 Shift 点击转为一次原版 {@code SWAP}（进出第二行时则转为对来源
 * 与目标的 {@code PICKUP} 点击），并在关闭界面会把光标上的
 * 护甲放进隐藏主背包之前，将其放回自身的空护甲槽。绘制与命中检测读取同一组凹槽：{@link InventoryScreenZones#layoutOf} 给出的
 * {@code InventoryScreenLayout}“装备”面板（每次 {@code render} 开头刷新），二者不会错位。仅为客户端展示：每次移动都是服务器按原版
 * 护甲槽规则校验的原版槽位点击；不改数据包、NBT 或服务器规则。护甲槽仅在布局含“装备”面板时生效，其开关为
 * {@link LimitedInventoryArmorSlots#applies}，在 {@code init} 时缓存，并经 {@link LimitedInventoryArmorSlots.Gate} 交给布局。
 * BEAR WP4（E1）经由相同接缝在面板槽位列底部加入耳机格（46 号界面栏位，存在于每个 {@code PlayerScreenHandler}），面板显示时对
 * 所有玩家生效：像护甲槽一样绘制、命中检测、获得焦点、Shift 点击（一次 {@code SWAP}）并在关闭时放回；服务器以
 * {@code HeadsetSlot.canInsert} 校验，因此显示它不改变任何规则。
 */
@Mixin(LimitedHandledScreen.class)
public abstract class LimitedInventoryArmorSlotsMixin extends Screen implements LimitedInventoryArmorSlots.Gate {
    @Shadow
    @Final
    protected ScreenHandler handler;
    @Shadow
    @Nullable
    protected Slot focusedSlot;
    @Shadow
    @Final
    protected Set<Slot> cursorDragSlots;
    @Shadow
    protected boolean cursorDragging;
    @Unique
    private boolean sparkdlc$equipmentGate;

    protected LimitedInventoryArmorSlotsMixin(Text title) {
        super(title);
    }

    @Override
    public boolean sparkdlc$equipmentGate() {
        return sparkdlc$equipmentGate;
    }

    @Shadow
    protected abstract void drawSlot(DrawContext context, Slot slot);

    @Shadow
    protected abstract void onMouseClick(Slot slot, int slotId, int button, SlotActionType actionType);

    // Keep Yarn: intermediary selectors crash runClient; remapJar emits the intermediary form verifyClientMixinSelectors checks.
    // 保持 Yarn：intermediary 选择器会使 runClient 崩溃；remapJar 生成的 intermediary 形式由 verifyClientMixinSelectors 校验。
    @Inject(method = "init()V", at = @At("TAIL"))
    private void sparkdlc$addEquipmentPanel(CallbackInfo ci) {
        // init re-runs on every resize after clearChildren(), so the drawable and its gate are rebuilt together. A
        // drawable, not a child: the zone widget InventoryScreenZones publishes is the panel's obstacle.
        // 每次缩放都会在 clearChildren() 后重新 init，可绘制元素与其开关一起重建。它不是子元素：InventoryScreenZones 发布的区域控件
        // 才是面板的障碍。
        sparkdlc$equipmentGate = LimitedInventoryArmorSlots.applies(this, handler);
        if (sparkdlc$equipmentGate) {
            addDrawable(this::sparkdlc$paintEquipment);
        }
    }

    /**
     * Wathe resets {@code focusedSlot} each frame and sets it only for hotbar slots; a hovered armor or headset slot
     * takes it here, before {@code LimitedInventoryScreen.render} draws the item tooltip and number-key swaps read it.
     * With no slot hovered, an empty cursor (like vanilla's hover tooltips) and the health mode on, a hovered portrait
     * part shows its tooltip at the merged tooltip spot under the column, where item and armour tooltips go, so it
     * never covers the part it describes.
     * Wathe 每帧重置 {@code focusedSlot}，且只为快捷栏槽设置；悬停的护甲或耳机槽在此接管，早于物品提示与数字键交换读取。没有悬停
     * 槽位、光标为空（与原版悬停提示相同）且健康模式开启时，悬停的正面像部位在列下方的合并提示位置（物品与护甲提示也在此处）显示其
     * 提示框，因此不会遮住它所描述的部位。
     */
    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("TAIL"))
    private void sparkdlc$focusArmorSlot(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        InventoryScreenLayout.EquipmentPanel panel = sparkdlc$equipment();
        if (panel == null) {
            return;
        }
        if (focusedSlot == null) {
            focusedSlot = sparkdlc$equipmentSlotAt(panel, mouseX, mouseY);
        }
        if (focusedSlot == null && handler.getCursorStack().isEmpty() && client != null && client.player != null
                && client.world != null && HealthModeComponent.isEnabled(client.world)) {
            BodyPortraitPainter.Portrait portrait = BodyPortraitPainter.Portrait.of(client.player, true);
            BodyPart part = EquipmentPanelPainter.partAt(panel, portrait.slim(), mouseX, mouseY);
            InventoryScreenLayout.Result layout = sparkdlc$layout();
            if (part != null && portrait.health() != null && layout != null) {
                List<Text> lines = EquipmentPanelPainter.partTooltip(client.player, portrait.health(), part);
                int width = 0;
                for (Text line : lines) {
                    width = Math.max(width, textRenderer.getWidth(line));
                }
                InventoryScreenLayout.Point anchor = layout.tooltipMouse(width);
                context.drawTooltip(textRenderer, lines, anchor.x(), anchor.y());
            }
        }
    }

    /**
     * Wathe's click, drag, release and double-click paths all resolve the slot here; armor and headset slots answer
     * only where no hotbar slot did.
     * Wathe 的点击、拖动、松开与双击都在此解析槽位；只有没有快捷栏槽命中时才返回护甲槽或耳机槽。
     */
    @ModifyReturnValue(method = "getSlotAt(DD)Lnet/minecraft/screen/slot/Slot;", at = @At("RETURN"))
    private @Nullable Slot sparkdlc$armorSlotAt(@Nullable Slot original, double mouseX, double mouseY) {
        InventoryScreenLayout.EquipmentPanel panel = original == null ? sparkdlc$equipment() : null;
        return panel == null ? original : sparkdlc$equipmentSlotAt(panel, mouseX, mouseY);
    }

    /**
     * With the Touchscreen option, Wathe closes the screen on a tap outside its 176x32 strip; a tap anywhere on the 装备
     * panel (wells, portrait, frame) is inside the inventory.
     * 开启触屏选项时，Wathe 会在点到 176x32 热栏外时关闭界面；点到“装备”面板任意位置（凹槽、正面像、边框）应视为界面内部。
     */
    @ModifyReturnValue(method = "isClickOutsideBounds(DDIII)Z", at = @At("RETURN"))
    private boolean sparkdlc$armorBlockIsInside(boolean outside, double mouseX, double mouseY, int left, int top,
                                                 int button) {
        InventoryScreenLayout.EquipmentPanel panel = outside ? sparkdlc$equipment() : null;
        return outside && (panel == null || !panel.bounds().contains(mouseX, mouseY));
    }

    /**
     * Wathe's press always sends PICKUP. A shift + left press that vanilla would quick-move between the hotbar and an
     * armor slot becomes one {@code SWAP} with that hotbar index instead; one that starts or ends in the second row
     * (an item lying there into its empty 装备 slot, a worn piece into that row when the hotbar is full) becomes
     * {@code PICKUP} clicks on the source and the destination ({@link #sparkdlc$moveByPickUp}). Any other second-row
     * item goes into the first empty hotbar slot by one {@code SWAP} (vanilla's quick-move into the hotbar; the same
     * packet as that slot's number key). Taking a worn piece onto an empty cursor
     * needs a free shown slot (the hotbar plus the second row): otherwise closing the screen
     * would return it into the main inventory Wathe hides (number-key swaps still exchange it). Any other press is
     * untouched.
     * Wathe 的按下总是发送 PICKUP。原版会在快捷栏与护甲槽之间快速移动的 Shift + 左键改为一次带快捷栏序号的
     * {@code SWAP}；起点或终点在第二行的（放在那里的物品进入其空着的“装备”槽，快捷栏已满时已穿戴的物品进入该行）改为对来源
     * 与目标的 {@code PICKUP} 点击（{@link #sparkdlc$moveByPickUp}）。其他第二行物品以一次 {@code SWAP} 移到第一个空快捷栏格
     * （原版移入快捷栏的快速移动；与该格数字键发送的数据包相同）。用空光标取下已穿的护甲需要有空的显示栏位（快捷栏与第二行），
     * 否则关闭界面时它会被放回 Wathe 隐藏的主背包（数字键交换仍可调换）。其他按下保持不变。
     */
    @WrapOperation(
            method = "mouseClicked(DDI)Z",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/doctor4t/wathe/client/gui/screen/ingame/LimitedHandledScreen;onMouseClick(Lnet/minecraft/screen/slot/Slot;IILnet/minecraft/screen/slot/SlotActionType;)V"
            )
    )
    private void sparkdlc$shiftClickArmor(LimitedHandledScreen<?> screen, Slot slot, int slotId, int button,
                                            SlotActionType action, Operation<Void> original) {
        if (action == SlotActionType.PICKUP && slot != null && sparkdlc$equipmentGate
                && client != null && client.player != null) {
            if (button == 0 && hasShiftDown()) {
                LimitedInventoryArmorLayout.Swap swap = LimitedInventoryArmorSlots.planShiftClick(client.player, handler, slot);
                if (swap == null) {
                    swap = LimitedInventoryArmorSlots.planHeadsetShiftClick(handler, slot);
                }
                if (swap != null) {
                    original.call(screen, handler.getSlot(swap.slotId()), swap.slotId(), swap.button(), SlotActionType.SWAP);
                    return;
                }
                LimitedInventoryArmorLayout.Move move = LimitedInventoryArmorSlots.planShiftMove(client.player, handler, slot);
                if (move != null) {
                    sparkdlc$moveByPickUp(screen, move, original);
                    return;
                }
                LimitedInventoryArmorLayout.Swap toHotbar = LimitedInventoryArmorSlots.planSecondRowToHotbar(handler, slot);
                if (toHotbar != null) {
                    original.call(screen, handler.getSlot(toHotbar.slotId()), toHotbar.slotId(), toHotbar.button(),
                            SlotActionType.SWAP);
                    return;
                }
            }
            // BEAR WP2: a right press on the worn Rys-T toggles its visor and never picks it up, so the gate below
            // does not apply. / BEAR WP2：右键已戴的 Rys-T 只开合面罩、从不拿起，因此不受下方门槛限制。
            if (dev.caecorthus.sparkdlc.client.role.civilian.bear.helmet.RysTVisorClicks.exemptsPickUpGate(client.player, handler,
                    slot, button)) {
                original.call(screen, slot, slotId, button, action);
                return;
            }
            if (!LimitedInventoryArmorSlots.mayPickUp(handler, slot)) {
                return;
            }
            // BEAR WP4: same rule for the worn headset item. / BEAR WP4：已戴耳机物品同一规则。
            if (!LimitedInventoryArmorSlots.mayPickUpHeadset(handler, slot)) {
                return;
            }
        }
        original.call(screen, slot, slotId, button, action);
    }

    /**
     * A shift-click move that starts or ends in the second row, as plain {@code PICKUP} clicks (a {@code SWAP} names a
     * hotbar slot only): the source, then the destination. Each click is predicted here and validated by the server
     * like any other press of this screen, so every slot guard applies to it unchanged. If the source does not come up
     * (the Psycho freeze of the second row, a slot that may not be taken from) nothing else is clicked; if the
     * destination does not take all of it, the rest is clicked back into the source, so nothing is left on the cursor.
     * A click the server alone refuses is answered by vanilla's slot and cursor corrections for that click.
     * 起点或终点在第二行的 Shift 点击移动，以普通 {@code PICKUP} 点击完成（{@code SWAP} 只能指定快捷栏格）：先点来源，再点目标。
     * 每次点击都在此处预测，并像本界面的其他按下一样由服务器校验，因此所有栏位限制对它原样生效。来源没有被拿起时（狂暴模式
     * 冻结第二行、不允许取出的栏位）不再点击别的；目标没有全部收下时，剩余部分点回来源，因此光标上不会留下任何东西。只有服务器
     * 拒绝的点击，由原版针对该次点击的栏位与光标纠正作答。
     */
    @Unique
    private void sparkdlc$moveByPickUp(LimitedHandledScreen<?> screen, LimitedInventoryArmorLayout.Move move,
                                       Operation<Void> click) {
        Slot from = handler.getSlot(move.fromSlotId());
        click.call(screen, from, from.id, 0, SlotActionType.PICKUP);
        if (handler.getCursorStack().isEmpty()) {
            return;
        }
        Slot to = handler.getSlot(move.toSlotId());
        click.call(screen, to, to.id, 0, SlotActionType.PICKUP);
        if (!handler.getCursorStack().isEmpty()) {
            click.call(screen, from, from.id, 0, SlotActionType.PICKUP);
        }
    }

    /**
     * Esc, the inventory key and a Touchscreen tap outside all close through {@code close()}, which sends the close
     * packet first; on that packet the server offers the cursor stack to the first free inventory slot. With no shown
     * slot free (hotbar plus the second row) that slot is in the hidden main inventory, so a
     * cursor armor piece is clicked back into its own empty armor slot before the close packet leaves.
     * Esc、物品栏键与触屏点到外部都经由 {@code close()} 关闭，它会先发送关闭数据包；服务器收到后把光标物品放进第一个空
     * 背包格。没有空的显示栏位（快捷栏与第二行）时那会是隐藏的主背包，因此在关闭
     * 数据包发出前先把光标上的护甲点回其自身的空护甲槽。
     */
    @Inject(method = "close()V", at = @At("HEAD"))
    private void sparkdlc$returnCursorArmorOnClose(CallbackInfo ci) {
        sparkdlc$returnCursorArmor();
    }

    /**
     * Wathe's {@code tick} also closes the screen during a fade or once the player is dead; same return as
     * {@link #sparkdlc$returnCursorArmorOnClose} (the server refuses the click from a dead spectator).
     * Wathe 的 {@code tick} 在淡入淡出期间或玩家死亡后也会关闭界面；处理同上（服务器会拒绝已死亡旁观者的点击）。
     */
    @Inject(
            method = "tick()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;closeHandledScreen()V")
    )
    private void sparkdlc$returnCursorArmorOnForcedClose(CallbackInfo ci) {
        sparkdlc$returnCursorArmor();
    }

    @Unique
    private void sparkdlc$returnCursorArmor() {
        if (!sparkdlc$equipmentGate || client == null || client.player == null) {
            return;
        }
        int slotId = LimitedInventoryArmorSlots.cursorReturnSlotId(client.player, handler);
        if (slotId >= 0) {
            // The click is predicted locally, so a second close path in the same frame sees an empty cursor.
            // 点击会在本地预测执行，因此同一帧内的第二条关闭路径看到的光标为空。
            onMouseClick(handler.getSlot(slotId), slotId, 0, SlotActionType.PICKUP);
        }
    }

    /**
     * The 装备 panel of the current layout, or null (not this screen, gate closed, or before the first refresh).
     * 当前布局的“装备”面板；不是本界面、开关关闭或首次刷新之前为 null。
     */
    @Unique
    private InventoryScreenLayout.@Nullable EquipmentPanel sparkdlc$equipment() {
        if (!sparkdlc$equipmentGate) {
            return null;
        }
        InventoryScreenLayout.Result layout = sparkdlc$layout();
        return layout == null ? null : layout.equipment();
    }

    /** The screen's layout, the one source of every well and tooltip spot here. / 本界面的布局，此处所有凹槽与提示位置的唯一来源。 */
    @Unique
    private InventoryScreenLayout.@Nullable Result sparkdlc$layout() {
        return InventoryScreenZones.layoutOf(this);
    }

    /**
     * The armor or headset slot whose well holds the mouse, or null. A well is the item cell plus Wathe's
     * {@code isPointWithinBounds} slack of one pixel on each side, far edge exclusive: exactly the 18x18 well.
     * 鼠标所在凹槽对应的护甲槽或耳机槽；没有则为 null。凹槽即物品格加上 Wathe {@code isPointWithinBounds} 四边各 1 像素
     * 的余量（远边不含），恰好是 18x18 的凹槽。
     */
    @Unique
    private @Nullable Slot sparkdlc$equipmentSlotAt(InventoryScreenLayout.EquipmentPanel panel, double mouseX,
                                                    double mouseY) {
        for (int index = 0; index < panel.armourWells().size(); index++) {
            if (sparkdlc$inWell(panel.armourWells().get(index), mouseX, mouseY)) {
                return LimitedInventoryArmorSlots.armorSlot(handler, index);
            }
        }
        return sparkdlc$inWell(panel.headsetWell(), mouseX, mouseY) ? LimitedInventoryArmorSlots.headsetSlot(handler)
                : null;
    }

    @Unique
    private static boolean sparkdlc$inWell(InventoryScreenLayout.Point well, double mouseX, double mouseY) {
        return mouseX >= well.x() && mouseX < well.x() + ExpressUi.WELL_SIZE
                && mouseY >= well.y() && mouseY < well.y() + ExpressUi.WELL_SIZE;
    }

    @Unique
    private void sparkdlc$paintEquipment(DrawContext context, int mouseX, int mouseY, float delta) {
        InventoryScreenLayout.EquipmentPanel panel = sparkdlc$equipment();
        if (panel == null || client == null || client.player == null || client.world == null) {
            return;
        }
        ItemStack cursor = handler.getCursorStack();
        List<Slot> armour = new ArrayList<>(LimitedInventoryArmorLayout.ARMOR_SLOT_COUNT);
        boolean[] empty = new boolean[LimitedInventoryArmorLayout.ARMOR_SLOT_COUNT + 1];
        for (int index = 0; index < LimitedInventoryArmorLayout.ARMOR_SLOT_COUNT; index++) {
            Slot slot = LimitedInventoryArmorSlots.armorSlot(handler, index);
            armour.add(slot);
            empty[index] = sparkdlc$showsEmpty(slot, cursor);
        }
        Slot headset = LimitedInventoryArmorSlots.headsetSlot(handler);
        empty[LimitedInventoryArmorLayout.ARMOR_SLOT_COUNT] = sparkdlc$showsEmpty(headset, cursor);
        boolean healthMode = HealthModeComponent.isEnabled(client.world);
        BodyPortraitPainter.Portrait portrait = BodyPortraitPainter.Portrait.of(client.player, healthMode);
        Slot hoveredSlot = sparkdlc$equipmentSlotAt(panel, mouseX, mouseY);
        BodyPart hoveredPart = healthMode && hoveredSlot == null
                ? EquipmentPanelPainter.partAt(panel, portrait.slim(), mouseX, mouseY) : null;
        EquipmentPanelPainter.paint(context, textRenderer, panel, armour, headset, empty, portrait, hoveredPart);
        for (int index = 0; index < LimitedInventoryArmorLayout.ARMOR_SLOT_COUNT; index++) {
            sparkdlc$drawSlotInWell(context, LimitedInventoryArmorSlots.armorSlot(handler, index),
                    panel.armourWells().get(index), hoveredSlot);
        }
        sparkdlc$drawSlotInWell(context, headset, panel.headsetWell(), hoveredSlot);
    }

    /** No item and no drag preview in it. / 没有物品也没有拖动预览。 */
    @Unique
    private boolean sparkdlc$showsEmpty(Slot slot, ItemStack cursor) {
        boolean previewed = cursorDragging && !cursor.isEmpty() && cursorDragSlots.contains(slot);
        return !slot.hasStack() && !previewed;
    }

    @Unique
    private void sparkdlc$drawSlotInWell(DrawContext context, Slot slot, InventoryScreenLayout.Point well,
                                         @Nullable Slot hovered) {
        int itemX = well.x() + 1;
        int itemY = well.y() + 1;
        // Slot x/y are final vanilla coordinates; shift the matrix so Wathe's drawSlot lands in our well (durability
        // bar and cooldown sweep included). / Slot 的 x/y 是原版的 final 坐标；平移矩阵让 Wathe 的 drawSlot 画在我们的凹槽里
        // （含耐久条与冷却扫光）。
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(itemX - slot.x, itemY - slot.y, 0.0F);
        drawSlot(context, slot);
        matrices.pop();
        if (slot == hovered && slot.canBeHighlighted()) {
            ExpressUi.hover(context, well.x(), well.y(), ExpressUi.WELL_SIZE);
        }
    }
}
