package dev.caecorthus.sparkdlc.client.mixin.inventory;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHud;
import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.health.ward.WardHudPainter;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorLayout;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorPanel;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorSlots;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedHandledScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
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

import java.util.List;
import java.util.Set;

/**
 * Shows the vanilla armor slots 5..8 on Wathe's player inventory for every player (D10), in the equipment panel
 * ({@link LimitedInventoryArmorLayout#panel}: a column of the five slots left of the inventory block; owner
 * 2026-12-05). Wathe's screen draws and
 * hit-tests only hotbar slots 36..44 and never sends a shift-click; these seams add the panel as an inactive widget
 * ({@link LimitedInventoryArmorPanel}: the obstacle the info cards and the guidebook route around, painting the
 * backdrop, the slot squares with vanilla's empty icons, the items through Wathe's
 * own {@code drawSlot} and vanilla's white slot highlight), let Wathe's own click, drag, release and hover code find the
 * armor slots, turn an eligible shift-click into one vanilla {@code SWAP} (or, to and from the second row, into
 * {@code PICKUP} clicks on source and destination), and put a cursor armor piece back into its empty armor slot before
 * a close would offer it to the hidden main inventory. Drawing and hit-testing read the same panel
 * ({@link #sparkdlc$equipmentPanel}, from the screen's size and Wathe's strip anchor), so they cannot drift apart. The
 * same gate also moves the HUD body figure from the top-left corner to the left of the slot column, with no backdrop
 * of its own (owner 2026-12-07; {@link LimitedInventoryArmorLayout.Panel#figure}), and lets it answer the mouse there:
 * the part under it is outlined and, with an empty cursor, shows its tooltip. Client presentation only: every move is a vanilla slot click the server validates with the vanilla
 * armor-slot rules; no packet, NBT or server rule changes. The slots are live exactly while the gate
 * {@link LimitedInventoryArmorSlots#applies}, cached at {@code init} ({@link LimitedInventoryArmorSlots.Gate}), is open.
 * BEAR WP4 (E1) adds the headset slot (handler slot 46, present in every {@code PlayerScreenHandler}) at the bottom of
 * the panel's slot column through the same seams, for every player whenever the panel shows: drawn, hit-tested,
 * focused, shift-clicked (one {@code SWAP}) and returned on close like an armor slot; the server validates with
 * {@code HeadsetSlot.canInsert}, so showing it changes no rule.
 * 为所有玩家在 Wathe 玩家背包的装备面板中显示原版护甲槽 5..8（D10）（{@link LimitedInventoryArmorLayout#panel}：物品栏块左侧
 * 五个槽位组成的一列；所有者 2026-12-05）。Wathe 界面只绘制并命中
 * 检测快捷栏槽 36..44，且从不发送 Shift 点击；这些接缝把面板作为不可交互的控件加入（{@link LimitedInventoryArmorPanel}：信息卡与指南
 * 绕开的障碍，并绘制底色、带原版空槽图标的槽位方格、经 Wathe 自己的 {@code drawSlot} 绘制的物品与
 * 原版白色槽位高亮），让 Wathe 自己的点击、拖动、松开与悬停代码能找到护甲槽，把符合条件的 Shift 点击转为一次原版 {@code SWAP}
 * （进出第二行时则转为对来源与目标的 {@code PICKUP} 点击），并在关闭界面会把光标上的护甲放进隐藏主背包之前，将其放回自身的空护甲槽。
 * 绘制与命中检测读取同一个面板（{@link #sparkdlc$equipmentPanel}，由界面尺寸与 Wathe 热栏锚点得出），二者不会错位。同一开关也把
 * HUD 身体示意图从左上角移到槽位列左侧，不带自己的底色（所有者 2026-12-07；{@link LimitedInventoryArmorLayout.Panel#figure}），并让它在那里
 * 响应鼠标：为鼠标下的部位描出轮廓，光标为空时显示其提示框。
 * 仅为客户端展示：每次移动都是服务器按原版护甲槽规则校验的原版槽位点击；不改数据包、NBT 或服务器规则。护甲槽仅在开关
 * {@link LimitedInventoryArmorSlots#applies}（在 {@code init} 时缓存，{@link LimitedInventoryArmorSlots.Gate}）打开时生效。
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
    @Shadow
    protected int x;
    @Shadow
    protected int y;
    @Unique
    private boolean sparkdlc$equipmentGate;
    /**
     * The body figure beside the slot column ({@link LimitedInventoryArmorLayout.Panel#figure}) as an inactive widget,
     * shown while the figure is ({@link BodyHealthHudRules#visible}); null while the gate is closed.
     * 槽位列旁的身体示意图（{@link LimitedInventoryArmorLayout.Panel#figure}）作为不可交互控件，示意图显示时可见；开关关闭时为 null。
     */
    @Unique
    @Nullable
    private LimitedInventoryArmorPanel sparkdlc$figureWidget;

    protected LimitedInventoryArmorSlotsMixin(Text title) {
        super(title);
    }

    @Override
    public boolean sparkdlc$equipmentGate() {
        return sparkdlc$equipmentGate;
    }

    /**
     * The panel for the current size and Wathe's strip anchor ({@code x}, {@code y}: {@code (W - 176) / 2},
     * {@code (H - 32) / 2}, set by {@code init}); null while the gate is closed.
     * 按当前尺寸与 Wathe 热栏锚点（{@code x}、{@code y}：由 {@code init} 设为 {@code (W - 176) / 2}、{@code (H - 32) / 2}）
     * 得到的面板；开关关闭时为 null。
     */
    @Override
    public LimitedInventoryArmorLayout.@Nullable Panel sparkdlc$equipmentPanel() {
        if (!sparkdlc$equipmentGate) {
            return null;
        }
        return LimitedInventoryArmorLayout.panel(width, height, x, y);
    }

    @Shadow
    protected abstract void drawSlot(DrawContext context, Slot slot);

    @Shadow
    protected abstract void onMouseClick(Slot slot, int slotId, int button, SlotActionType actionType);

    // Keep Yarn: intermediary selectors crash runClient; remapJar emits the intermediary form verifyClientMixinSelectors checks.
    // 保持 Yarn：intermediary 选择器会使 runClient 崩溃；remapJar 生成的 intermediary 形式由 verifyClientMixinSelectors 校验。
    @Inject(method = "init()V", at = @At("TAIL"))
    private void sparkdlc$addEquipmentPanel(CallbackInfo ci) {
        // init re-runs on every resize after clearChildren(), so the panel widget and its gate are rebuilt together.
        // A child, placed at once: the info cards and the guidebook read the children as obstacles from init on.
        // 每次缩放都会在 clearChildren() 后重新 init，面板控件与其开关一起重建。它是子元素并立即就位：信息卡与指南自 init 起就把
        // 子元素当作障碍读取。
        sparkdlc$equipmentGate = LimitedInventoryArmorSlots.applies(this, handler);
        LimitedInventoryArmorLayout.Panel panel = sparkdlc$equipmentPanel();
        sparkdlc$figureWidget = null;
        if (panel != null) {
            addDrawableChild(new LimitedInventoryArmorPanel(panel.bounds(), this::sparkdlc$paintEquipment));
            // The body figure, drawn here instead of the HUD corner (BodyHealthHud.render skips the corner while this
            // gate is open), on no backdrop, as on the HUD (owner 2026-12-07). As a child it is an obstacle the
            // guidebook drawer and the info cards route around.
            // 身体示意图画在这里而不是 HUD 左上角（此开关打开时 BodyHealthHud.render 跳过左上角），与 HUD 上一样不带底色（所有者
            // 2026-12-07）。作为子元素，它是指南抽屉与信息卡绕开的障碍。
            LimitedInventoryArmorLayout.Rect figure = panel.figure();
            sparkdlc$figureWidget = addDrawableChild(new LimitedInventoryArmorPanel(figure,
                    (context, mouseX, mouseY) -> BodyHealthHud.render(context, figure.x(), figure.y())));
            sparkdlc$updateFigureObstacle(figure);
        }
    }

    /** The guide and info cards avoid the whole drawing. Medical clicks still use the original nine cells.
     * 指南和信息卡为整幅图让位，医疗点击仍按原来的九个部位判定。 */
    @Unique
    private void sparkdlc$updateFigureObstacle(LimitedInventoryArmorLayout.Rect figure) {
        sparkdlc$figureWidget.visible = BodyHealthHudRules.visible(client);
        if (sparkdlc$figureWidget.visible) {
            BodyHealthHudRules.Cell bounds = WardHudPainter.inventoryBounds(textRenderer, WardHudPainter.frame(client.player),
                    figure.x(), figure.y());
            sparkdlc$figureWidget.setDimensionsAndPosition(bounds.width(), bounds.height(), bounds.x(), bounds.y());
        }
    }

    /**
     * Wathe resets {@code focusedSlot} each frame and sets it only for hotbar slots; a hovered armor or headset slot
     * takes it here, before {@code LimitedInventoryScreen.render} draws the item tooltip and number-key swaps read it.
     * With no slot hovered and the body figure shown beside the slots ({@link BodyHealthHudRules#visible}), the figure
     * part under the mouse is outlined ({@link BodyHealthHud#paintHovered}) and, with an empty cursor (like vanilla's
     * hover tooltips), shows its tooltip ({@link BodyHealthHud#partTooltip}) right of the figure, following the mouse up
     * and down ({@link BodyHealthHudRules#tooltipMouseX}).
     * Wathe 每帧重置 {@code focusedSlot}，且只为快捷栏槽设置；悬停的护甲或耳机槽在此接管，早于物品提示与数字键交换读取。没有悬停
     * 槽位且槽位旁的身体示意图显示（{@link BodyHealthHudRules#visible}）时，为鼠标下的示意图部位描出轮廓
     * （{@link BodyHealthHud#paintHovered}）；光标为空时（与原版悬停提示相同）在示意图右侧显示其提示框
     * （{@link BodyHealthHud#partTooltip}），垂直方向跟随鼠标（{@link BodyHealthHudRules#tooltipMouseX}）。
     */
    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("TAIL"))
    private void sparkdlc$focusArmorSlot(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        LimitedInventoryArmorLayout.Panel panel = sparkdlc$equipmentPanel();
        if (panel == null) {
            return;
        }
        if (focusedSlot == null) {
            focusedSlot = sparkdlc$equipmentSlotAt(panel, mouseX, mouseY);
        }
        if (sparkdlc$figureWidget != null) {
            // The figure comes and goes with the round state and the health mode while the screen is open. Beside the
            // slots it stays put: Simple Voice Chat's group heads only move the HUD corner, which is empty here.
            // 界面打开期间，示意图随回合状态与健康模式出现或消失。它在槽位旁位置固定：Simple Voice Chat 群组头像只会推动 HUD 左上角，
            // 而背包打开时那里是空的。
            sparkdlc$updateFigureObstacle(panel.figure());
        }
        if (focusedSlot == null && client != null && client.player != null && BodyHealthHudRules.visible(client)) {
            LimitedInventoryArmorLayout.Rect figure = panel.figure();
            BodyPart part = BodyHealthHudRules.partAt(mouseX, mouseY, figure.x(), figure.y());
            if (part != null) {
                BodyHealthHud.paintHovered(context, part, figure.x(), figure.y());
                if (handler.getCursorStack().isEmpty()) {
                    List<Text> lines = BodyHealthHud.partTooltip(client.player, BodyHealthComponent.KEY.get(client.player),
                            part);
                    context.drawTooltip(textRenderer, lines, BodyHealthHudRules.tooltipMouseX(figure.x()), mouseY);
                }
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
        LimitedInventoryArmorLayout.Panel panel = original == null ? sparkdlc$equipmentPanel() : null;
        return panel == null ? original : sparkdlc$equipmentSlotAt(panel, mouseX, mouseY);
    }

    /**
     * With the Touchscreen option, Wathe closes the screen on a tap outside its 176x32 strip; a tap anywhere on the
     * equipment panel (slots, border) or on the body figure while it shows is inside the inventory.
     * 开启触屏选项时，Wathe 会在点到 176x32 热栏外时关闭界面；点到装备面板任意位置（槽位、边框）或显示中的身体示意图应视为界面内部。
     */
    @ModifyReturnValue(method = "isClickOutsideBounds(DDIII)Z", at = @At("RETURN"))
    private boolean sparkdlc$armorBlockIsInside(boolean outside, double mouseX, double mouseY, int left, int top,
                                                 int button) {
        LimitedInventoryArmorLayout.Panel panel = outside ? sparkdlc$equipmentPanel() : null;
        return outside && (panel == null || !panel.covers(mouseX, mouseY, sparkdlc$figureShown()));
    }

    /** The body figure shows beside the slots. / 槽位旁的身体示意图正在显示。 */
    @Unique
    private boolean sparkdlc$figureShown() {
        return sparkdlc$figureWidget != null && BodyHealthHudRules.visible(client);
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
     * The armor or headset slot whose square holds the mouse, or null. A square is the item cell plus Wathe's
     * {@code isPointWithinBounds} slack of one pixel on each side, far edge exclusive: exactly the 18x18 square.
     * 鼠标所在方格对应的护甲槽或耳机槽；没有则为 null。方格即物品格加上 Wathe {@code isPointWithinBounds} 四边各 1 像素
     * 的余量（远边不含），恰好是 18x18 的方格。
     */
    @Unique
    private @Nullable Slot sparkdlc$equipmentSlotAt(LimitedInventoryArmorLayout.Panel panel, double mouseX,
                                                    double mouseY) {
        int index = panel.slotIndexAt(mouseX, mouseY);
        if (index < 0) {
            return null;
        }
        return index < LimitedInventoryArmorLayout.ARMOR_SLOT_COUNT ? LimitedInventoryArmorSlots.armorSlot(handler, index)
                : LimitedInventoryArmorSlots.headsetSlot(handler);
    }

    /**
     * Paints the panel through its widget, under the screen's hotbar slots and tooltips: the backdrop, the five slot
     * squares with their empty icons, the items through Wathe's own {@code drawSlot} and, on the hovered slot,
     * vanilla's white highlight.
     * 经由面板控件绘制面板，位于界面快捷栏槽与提示框之下：底色、带空槽图标的五个槽位方格、经 Wathe 自己的 {@code drawSlot} 绘制的物品，
     * 以及悬停槽位上原版的白色高亮。
     */
    @Unique
    private void sparkdlc$paintEquipment(DrawContext context, int mouseX, int mouseY) {
        LimitedInventoryArmorLayout.Panel panel = sparkdlc$equipmentPanel();
        if (panel == null) {
            return;
        }
        LimitedInventoryArmorPanel.paintBackdrop(context, panel.bounds());
        Slot hoveredSlot = sparkdlc$equipmentSlotAt(panel, mouseX, mouseY);
        ItemStack cursor = handler.getCursorStack();
        for (int index = 0; index < LimitedInventoryArmorLayout.SLOT_COUNT; index++) {
            Slot slot = index < LimitedInventoryArmorLayout.ARMOR_SLOT_COUNT
                    ? LimitedInventoryArmorSlots.armorSlot(handler, index) : LimitedInventoryArmorSlots.headsetSlot(handler);
            LimitedInventoryArmorLayout.Rect square = index < LimitedInventoryArmorLayout.ARMOR_SLOT_COUNT
                    ? panel.armourSlots().get(index) : panel.headsetSlot();
            LimitedInventoryArmorPanel.paintSlot(context, square, slot, sparkdlc$showsEmpty(slot, cursor));
            sparkdlc$drawSlotInSquare(context, slot, square, hoveredSlot);
        }
    }

    /** No item and no drag preview in it. / 没有物品也没有拖动预览。 */
    @Unique
    private boolean sparkdlc$showsEmpty(Slot slot, ItemStack cursor) {
        boolean previewed = cursorDragging && !cursor.isEmpty() && cursorDragSlots.contains(slot);
        return !slot.hasStack() && !previewed;
    }

    @Unique
    private void sparkdlc$drawSlotInSquare(DrawContext context, Slot slot, LimitedInventoryArmorLayout.Rect square,
                                           @Nullable Slot hovered) {
        int itemX = square.x() + 1;
        int itemY = square.y() + 1;
        // Slot x/y are final vanilla coordinates; shift the matrix so Wathe's drawSlot lands in our square (durability
        // bar and cooldown sweep included). / Slot 的 x/y 是原版的 final 坐标；平移矩阵让 Wathe 的 drawSlot 画在我们的方格里
        // （含耐久条与冷却扫光）。
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(itemX - slot.x, itemY - slot.y, 0.0F);
        drawSlot(context, slot);
        matrices.pop();
        if (slot == hovered && slot.canBeHighlighted()) {
            // Vanilla's white slot highlight, in the GUI overlay layer over the item. / 原版白色槽位高亮，在物品之上的 GUI 覆盖层。
            HandledScreen.drawSlotHighlight(context, itemX, itemY, 0);
        }
    }
}
