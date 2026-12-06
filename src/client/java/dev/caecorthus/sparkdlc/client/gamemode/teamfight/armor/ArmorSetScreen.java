package dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout.Rect;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetModel.NameProblem;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetModel.Origin;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetPaint.ButtonState;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetPaint.TileState;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetPaint.Tone;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSetEdit;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenArmorSetsS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.SaveArmorSetsC2SPayload;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Language;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout.*;
import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui.TacticalPalette.*;

/**
 * Client only. The administrator's armor-set editor ({@code /sparkdlc:teamFight armorSet}), an "armory ledger" in the
 * team fight blueprint look: the list of sets on the left; on the right the selected set (name, and its five places
 * head, chest, legs, boots, headset as drop tiles) above the administrator's own inventory (worn armor, worn headset,
 * off hand, main inventory, hotbar), read live. Any item may go in any place: the administrator drags a stack from an
 * inventory cell onto a place, or clicks a cell to hold its stack and clicks a place to drop it (a click anywhere
 * else, a right click or Esc lets go). The inventory is only a source and is never changed: a place just records the
 * slot ({@link ArmorSetEdit}), and on Save the server copies that slot's stack, so the administrator keeps the item.
 * Right-click empties a place. Save sends the whole list once as {@link SaveArmorSetsC2SPayload} and closes; Cancel
 * and Esc close without sending. The server validates again and answers in chat. State is {@link ArmorSetModel},
 * geometry {@link ArmorSetLayout}, shapes {@link ArmorSetPaint}; all text uses {@code gui.sparkdlc.team_fight.armor_sets.*}.
 * 仅客户端。管理员的护甲套编辑界面（{@code /sparkdlc:teamFight armorSet}），团队战蓝图风格的「军械登记簿」：左侧为套装列表；
 * 右侧上方为所选套装（名称，以及头部、胸部、腿部、靴子、耳机五个可放置的位置格），下方为实时读取的管理员自己的背包（穿戴的护甲、
 * 佩戴的耳机、副手、主背包、快捷栏）。任何物品都可以放在任何位置：管理员把物品堆从背包格拖到某个位置上，或单击格子拿起其物品堆、
 * 再单击某个位置放下（单击其他地方、右键或 Esc 会放开）。背包只是来源，从不被改动：位置只记录栏位（{@link ArmorSetEdit}），保存时
 * 由服务端复制该栏位的物品堆，因此管理员保留自己的物品。右键清空某个位置。保存时把整份列表一次性作为
 * {@link SaveArmorSetsC2SPayload} 发送并关闭；取消与 Esc 关闭且不发送。服务端会再次校验并在聊天栏回应。状态见
 * {@link ArmorSetModel}，几何见 {@link ArmorSetLayout}，图形见 {@link ArmorSetPaint}；所有文字使用
 * {@code gui.sparkdlc.team_fight.armor_sets.*}。
 *
 * <p>The name box is a vanilla {@link TextFieldWidget}, so input-method mods still recognise it (a set name may well
 * be Chinese). It is not added as a child: it lives in panel-local coordinates, is drawn inside the panel's scale
 * transform, and receives clicks already mapped to panel-local coordinates; keys and characters reach it as the
 * screen's focused element. Item tooltips and the held stack are drawn after the panel transform, at full scale.
 * 名称框是原版 {@link TextFieldWidget}，因此输入法模组仍能识别它（套装名称很可能是中文）。它不作为子元素加入：位于面板局部坐标中，
 * 在面板的缩放变换内绘制，收到的点击已换算为面板局部坐标；按键与字符则作为界面的焦点元素送达。物品提示框与光标上拿着的物品在面板
 * 变换之外按原始比例绘制。</p>
 */
public final class ArmorSetScreen extends Screen {
    static final String KEY = "gui.sparkdlc.team_fight.armor_sets.";
    private static final String ELLIPSIS = "…";
    private static final int TOOLTIP_Z = 400;
    /** Above item icons, which vanilla draws at z 150 and more. 位于物品图标之上（原版物品绘制在 z 150 及以上）。 */
    private static final int OVER_ITEM_Z = 250;
    /** The held stack, as vanilla draws the cursor stack of a handled screen. 光标上拿着的物品，与原版容器界面的光标物品同层。 */
    private static final int HELD_Z = 232;
    private static final float MINI_SCALE = MINI / 16.0F;
    private static final int FIELD_H = 9;

    /** One tooltip line and its colour. 提示框的一行及其颜色。 */
    private record Line(Text text, int color) {
    }

    private final ArmorSetModel model;
    private ArmorSetLayout layout = ArmorSetLayout.of(PANEL_W, PANEL_H);
    private @Nullable TextFieldWidget nameField;
    private boolean listDrag;
    private double dragGrab;
    /** The cell the held stack was pressed on, while its button is down. 按键按下期间所拿物品堆的按下格子。 */
    private int pressedCell = ArmorSetModel.NOTHING;
    /** This frame's blueprint tooltip, or empty. 本帧的蓝图风提示框，没有则为空。 */
    private List<Line> tip = List.of();
    /** This frame's hovered stack for the vanilla tooltip, or EMPTY. 本帧悬停的物品堆（用原版提示框），没有则为 EMPTY。 */
    private ItemStack tipStack = ItemStack.EMPTY;
    /** A line appended to the vanilla tooltip (where a place's piece comes from), or null. 追加在原版提示框后的一行（位置部件的来源），没有则为 null。 */
    private @Nullable Text tipExtra;

    public ArmorSetScreen(OpenArmorSetsS2CPayload payload) {
        super(Text.translatable(KEY + "title"));
        this.model = new ArmorSetModel(payload.armorSets(), ArmorSetScreen::inventoryStack);
    }

    /**
     * The live stack of the local player at an {@link ArmorSetEdit} slot code, resolved the way the server resolves
     * it on save (inventory index, or the worn headset). EMPTY without a player or for an unknown code.
     * 本地玩家在某 {@link ArmorSetEdit} 栏位编码处的实时物品堆，解析方式与服务端保存时一致（背包下标，或佩戴的耳机）。没有玩家或
     * 编码未知时为 EMPTY。
     */
    private static ItemStack inventoryStack(int slot) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return ItemStack.EMPTY;
        }
        if (slot == ArmorSetEdit.WORN_HEADSET) {
            return HeadsetSlots.get(player);
        }
        PlayerInventory inventory = player.getInventory();
        return slot >= 0 && slot < inventory.size() ? inventory.getStack(slot) : ItemStack.EMPTY;
    }

    @Override
    protected void init() {
        layout = ArmorSetLayout.of(width, height);
        if (nameField == null) {
            nameField = new TextFieldWidget(textRenderer, 0, 0, 10, FIELD_H, Text.translatable(KEY + "name"));
            nameField.setDrawsBackground(false);
            nameField.setMaxLength(Loadout.MAX_NAME_LENGTH);
            nameField.setEditableColor(TEXT);
            // Filled only once the field has its width: see showName. / 等名称框有了宽度再填入文字：见 showName。
            placeFields();
            showName();
            nameField.setChangedListener(model::rename);
        }
        placeFields();
    }

    /**
     * Shows the selected set's name from its first character. A vanilla text field scrolls right to keep its cursor
     * in view and scrolls back left only when the cursor reaches the left edge, so a name set after a longer one (or
     * into a field that is still narrow) would show only its tail.
     * 从第一个字符起显示选中护甲套的名称。原版文本框为了让光标可见会向右滚动，只有光标到达左缘时才滚回，因此在较长名称之后
     * （或在仍然很窄的文本框里）设置的名称只会显示末尾。
     */
    private void showName() {
        if (nameField != null) {
            nameField.setText(model.selectedName());
            nameField.setCursorToStart(false);
            nameField.setCursorToEnd(false);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Puts the name field inside its box, in panel-local coordinates. 把名称框放进框内（面板局部坐标）。 */
    private void placeFields() {
        if (nameField != null) {
            Rect box = nameBox();
            nameField.setX(box.x() + BOX_TEXT_DX);
            nameField.setY(box.y() + BOX_TEXT_DY);
            nameField.setWidth(box.w() - 2 * BOX_TEXT_DX);
            nameField.setHeight(FIELD_H);
        }
    }

    // ---- measured geometry / 需测量的几何 ----

    private int deleteLabelWidth() {
        return Math.max(textRenderer.getWidth(Text.translatable(KEY + "delete")),
                textRenderer.getWidth(Text.translatable(KEY + "delete.confirm")));
    }

    private Rect deleteRect() {
        return deleteButton(deleteLabelWidth());
    }

    private Rect nameBox() {
        return ArmorSetLayout.nameBox(textRenderer.getWidth(Text.translatable(KEY + "name")), deleteLabelWidth());
    }

    private Rect saveRect() {
        return saveButton(textRenderer.getWidth(Text.translatable(KEY + "save")),
                textRenderer.getWidth(Text.translatable(KEY + "cancel")));
    }

    private Rect cancelRect() {
        return cancelButton(textRenderer.getWidth(Text.translatable(KEY + "cancel")));
    }

    // ---- items / 物品 ----

    /**
     * Where an inventory slot code lies, as the administrator sees it: "Worn" (armor slots, headset), "Off hand",
     * "Hotbar n" (1-9, as the number keys) or "Inventory row n" (1-3, top to bottom).
     * 背包栏位编码在管理员眼中的位置：「穿戴中」（护甲槽、耳机）、「副手」、「快捷栏 n」（1-9，与数字键一致）或「背包第 n 行」
     * （1-3，自上而下）。
     */
    private static Text slotLabel(int slot) {
        if (slot == ArmorSetEdit.WORN_HEADSET
                || (slot >= ArmorSetModel.ARMOR_FEET && slot <= ArmorSetModel.ARMOR_HEAD)) {
            return Text.translatable(KEY + "slot.worn");
        }
        if (slot == ArmorSetModel.OFF_HAND) {
            return Text.translatable(KEY + "slot.offhand");
        }
        if (slot >= 0 && slot < ArmorSetModel.HOTBAR_SIZE) {
            return Text.translatable(KEY + "slot.hotbar", slot + 1);
        }
        int row = (slot - ArmorSetModel.HOTBAR_SIZE) / ArmorSetModel.HOTBAR_SIZE + 1;
        return Text.translatable(KEY + "slot.inventory", row);
    }

    /** The two lines that explain a chosen slot that is now empty. 说明所选栏位现已为空的两行文字。 */
    private static List<Line> missingLines(int slot) {
        return List.of(new Line(Text.translatable(KEY + "place.missing"), WARN),
                new Line(Text.translatable(KEY + "place.missing.hint", slotLabel(slot)), FAINT));
    }

    /** An item the way inventory slots draw it: count and durability bar included. 按物品栏格子的方式绘制物品，包括数量与耐久条。 */
    private void drawStack(DrawContext context, ItemStack stack, int x, int y) {
        context.drawItem(stack, x, y);
        context.drawItemInSlot(textRenderer, stack, x, y);
    }

    // ---- actions / 动作 ----

    private void click() {
        if (client != null) {
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private static boolean canSend() {
        return ClientPlayNetworking.canSend(SaveArmorSetsC2SPayload.ID);
    }

    /** After the selection moved: the name box shows the new set and the row scrolls into view. 选中项变化后同步名称框并滚动到可见。 */
    private void selectionChanged() {
        showName();
        int index = model.selected();
        if (index < 0) {
            return;
        }
        int top = index * LIST_ROW_H;
        int view = ArmorSetLayout.list().h();
        int scroll = model.listScroll();
        if (top < scroll) {
            scroll = top;
        } else if (top + LIST_ROW_H > scroll + view) {
            scroll = top + LIST_ROW_H - view;
        }
        model.setListScroll(scroll, listMaxScroll(model.size()));
    }

    private void addSet() {
        if (model.add(n -> Text.translatable(KEY + "default_name", n).getString())) {
            click();
            selectionChanged();
            setFocused(nameField);
            if (nameField != null) {
                // The default name starts selected, so typing replaces it. / 默认名称初始为全选，直接输入即可替换。
                nameField.setCursorToEnd(false);
                nameField.setSelectionEnd(0);
            }
        }
    }

    private void drop(ArmorPiece piece) {
        model.drop(piece);
        pressedCell = ArmorSetModel.NOTHING;
        click();
    }

    private void letGo() {
        model.letGo();
        pressedCell = ArmorSetModel.NOTHING;
    }

    private void save() {
        if (!model.namesValid() || !canSend()) {
            return;
        }
        click();
        ClientPlayNetworking.send(new SaveArmorSetsC2SPayload(model.toEdits()));
        close();
    }

    // ---- input / 输入 ----

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = layout.localX(mouseX);
        double y = layout.localY(mouseY);
        if (model.holding()) {
            // Held by a click: a left click on a place drops it there; any other click only lets go.
            // 单击拿起时：左键单击位置即放下；其他任何点击只会放开。
            ArmorPiece piece = button == 0 && model.heldSticky() ? placeAt(x, y) : null;
            if (piece != null) {
                drop(piece);
            } else {
                letGo();
            }
            return true;
        }
        if (!panel().contains(x, y)) {
            setFocused(null);
            return true;
        }
        if (button == 1) {
            ArmorPiece piece = model.hasSelection() ? placeAt(x, y) : null;
            if (piece != null && model.origin(model.selected(), piece) != Origin.EMPTY) {
                model.clear(piece);
                click();
            }
            return true;
        }
        if (button != 0) {
            return true;
        }
        if (clickFooter(x, y) || clickList(x, y)) {
            return true;
        }
        clickEditor(x, y);
        return true;
    }

    private boolean clickFooter(double x, double y) {
        if (saveRect().contains(x, y)) {
            save();
            return true;
        }
        if (cancelRect().contains(x, y)) {
            click();
            close();
            return true;
        }
        return false;
    }

    private boolean clickList(double x, double y) {
        Rect rod = listRod();
        int max = listMaxScroll(model.size());
        if (rod.contains(x, y) && max > 0) {
            dragThumb(rod, max, model.listScroll(), y);
            return true;
        }
        if (newButton().contains(x, y)) {
            addSet();
            return true;
        }
        int row = listRowAt(x, y, model.listScroll(), model.size());
        if (row >= 0) {
            if (row != model.selected()) {
                model.select(row);
                selectionChanged();
                click();
            }
            setFocused(null);
            return true;
        }
        return false;
    }

    private void clickEditor(double x, double y) {
        if (!model.hasSelection()) {
            setFocused(null);
            return;
        }
        if (deleteRect().contains(x, y)) {
            click();
            if (model.pressDelete(Util.getMeasuringTimeMs())) {
                setFocused(null);
                selectionChanged();
            }
            return;
        }
        Rect box = nameBox();
        if (box.contains(x, y) && nameField != null) {
            setFocused(nameField);
            nameField.onClick(Math.max(nameField.getX(), x), y);
            return;
        }
        setFocused(null);
        int slot = inventoryCellAt(x, y);
        if (slot != ArmorSetModel.NOTHING && model.grab(slot)) {
            pressedCell = slot;
        }
    }

    /**
     * Starts a thumb drag on the set list; a press on the rod outside the thumb first centres the thumb on the pointer.
     * 开始拖动套装列表的滑块；在滑块以外按下滚动条时，先让滑块中心对准指针。
     */
    private void dragThumb(Rect rod, int max, int scroll, double y) {
        Rect thumb = thumb(rod, scroll, max);
        if (thumb == null) {
            return;
        }
        if (thumb.contains(rod.x(), y)) {
            dragGrab = y - thumb.y();
        } else {
            dragGrab = thumb.h() / 2.0;
            applyDrag(y);
        }
        listDrag = true;
    }

    private void applyDrag(double y) {
        int max = listMaxScroll(model.size());
        model.setListScroll(scrollForThumb(listRod(), max, y - dragGrab), max);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (listDrag) {
            applyDrag(layout.localY(mouseY));
            return true;
        }
        if (model.holding()) {
            // The held stack follows the cursor; nothing to update until release. / 所拿物品跟随光标；松开前无需更新。
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        listDrag = false;
        if (button == 0 && model.holding() && !model.heldSticky()) {
            double x = layout.localX(mouseX);
            double y = layout.localY(mouseY);
            ArmorPiece piece = placeAt(x, y);
            if (piece != null) {
                drop(piece);
            } else if (inventoryCellAt(x, y) == pressedCell) {
                // Released on the cell it was pressed on: a click, so keep holding. / 在按下的格子上松开：视为单击，继续拿着。
                model.stick();
                pressedCell = ArmorSetModel.NOTHING;
            } else {
                letGo();
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        double x = layout.localX(mouseX);
        double y = layout.localY(mouseY);
        if (ArmorSetLayout.list().contains(x, y)) {
            model.setListScroll(model.listScroll() - (int) Math.round(verticalAmount * LIST_ROW_H),
                    listMaxScroll(model.size()));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (model.holding()) {
                letGo();
            } else {
                close();
            }
            return true;
        }
        boolean enter = keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER;
        if (enter && getFocused() == nameField) {
            setFocused(null);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB && model.hasSelection()) {
            setFocused(getFocused() == nameField ? null : nameField);
            return true;
        }
        // The focused text field gets the key through ParentElement. / 焦点文本框经 ParentElement 收到按键。
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---- render / 绘制 ----

    /** A flat scrim instead of vanilla's blur; Screen.render calls this once. 用平涂遮罩代替原版模糊；Screen.render 只调用一次。 */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        ArmorSetPaint.scrim(context, width, height);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        model.setListScroll(model.listScroll(), listMaxScroll(model.size()));
        if (model.holding() && model.stackAt(model.held()).isEmpty()) {
            // The held slot emptied under the cursor (the inventory is live): nothing left to drop.
            // 所拿栏位在光标下变空（背包为实时）：已无可放下之物。
            letGo();
        }
        double x = layout.localX(mouseX);
        double y = layout.localY(mouseY);
        tip = List.of();
        tipStack = ItemStack.EMPTY;
        tipExtra = null;
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(layout.originX(), layout.originY(), 0.0F);
        matrices.scale((float) layout.scale(), (float) layout.scale(), 1.0F);
        ArmorSetPaint.sheet(context);
        renderTitle(context);
        renderList(context, x, y);
        renderEditor(context, x, y, delta);
        renderFooter(context, x, y);
        boolean quiet = listDrag || model.holding();
        if (!tip.isEmpty() && !quiet) {
            renderTooltip(context, tip, (int) Math.floor(x), (int) Math.floor(y));
        }
        matrices.pop();
        if (model.holding()) {
            // The held stack at the cursor, above everything, at full scale. / 光标处所拿的物品，位于一切之上，按原始比例。
            matrices.push();
            matrices.translate(0.0F, 0.0F, HELD_Z);
            drawStack(context, model.stackAt(model.held()), mouseX - 8, mouseY - 8);
            matrices.pop();
        } else if (!tipStack.isEmpty() && !quiet && client != null) {
            // Vanilla's own item tooltip, at full scale and clamped to the window. / 原版物品提示框，按原始比例并限制在窗口内。
            List<Text> lines = new ArrayList<>(Screen.getTooltipFromItem(client, tipStack));
            if (tipExtra != null) {
                lines.add(Text.empty().append(tipExtra).formatted(Formatting.DARK_AQUA));
            }
            context.drawTooltip(textRenderer, lines, tipStack.getTooltipData(), mouseX, mouseY);
        }
    }

    private void renderTitle(DrawContext context) {
        Text sub = Text.translatable(KEY + "subtitle");
        int subX = TITLE_RIGHT - textRenderer.getWidth(sub);
        text(context, sub, subX, TITLE_Y, FAINT);
        text(context, fit(title, subX - 8 - TITLE_X), TITLE_X, TITLE_Y, TEXT_HI);
    }

    // ---- set list / 套装列表 ----

    private void renderList(DrawContext context, double x, double y) {
        text(context, fit(Text.translatable(KEY + "list"), LIST_RIGHT - LIST_LABEL_X), LIST_LABEL_X, LIST_LABEL_Y,
                MUTED);
        int size = model.size();
        int scroll = model.listScroll();
        Rect view = ArmorSetLayout.list();
        if (size == 0) {
            int mid = view.y() + view.h() / 2;
            centered(context, Text.translatable(KEY + "empty_list"), view.x(), view.right(), mid - 10, MUTED);
            centered(context, Text.translatable(KEY + "empty_list.hint"), view.x(), view.right(), mid + 2, FAINT);
        } else {
            int hovered = !listDrag && !model.holding() ? listRowAt(x, y, scroll, size) : -1;
            context.enableScissor(layout.screenLeft(view.x()), layout.screenTop(view.y()),
                    layout.screenRight(view.right()), layout.screenBottom(view.bottom()));
            for (int index = 0; index < size; index++) {
                Rect row = listRow(index, scroll);
                if (row.bottom() <= view.y() || row.y() >= view.bottom()) {
                    continue;
                }
                renderListRow(context, index, row, index == hovered, x, y);
            }
            context.disableScissor();
        }
        Rect rod = listRod();
        int max = listMaxScroll(size);
        Rect thumb = thumb(rod, scroll, max);
        if (thumb != null) {
            ArmorSetPaint.scrollbar(context, rod, thumb, listDrag || rod.contains(x, y));
        }
        Rect add = newButton();
        boolean canAdd = model.canAdd();
        ButtonState state = !canAdd ? ButtonState.OFF : add.contains(x, y) ? ButtonState.HOT : ButtonState.ON;
        ArmorSetPaint.button(context, add, state, Tone.PLAIN);
        Text label = canAdd ? Text.translatable(KEY + "new") : Text.translatable(KEY + "full", ArmorSet.MAX_SETS);
        centered(context, fit(label, add.w() - 6), add.x(), add.right(), add.y() + BUTTON_TEXT_Y + 1,
                ArmorSetPaint.buttonTextColor(state, Tone.PLAIN));
    }

    private void renderListRow(DrawContext context, int index, Rect row, boolean hovered, double x, double y) {
        boolean selected = index == model.selected();
        boolean invalid = model.problem(index) != NameProblem.NONE;
        ArmorSetPaint.listRow(context, row, selected, hovered, invalid);
        int indexColor = invalid ? ALERT : selected ? CYAN : FAINT;
        text(context, Text.literal(String.format(Locale.ROOT, "%02d", index + 1)), row.x() + ROW_INDEX_X,
                row.y() + ROW_NAME_Y, indexColor);
        String raw = model.name(index).strip();
        Text name = raw.isEmpty() ? Text.translatable(KEY + "unnamed") : Text.literal(raw);
        int nameColor = invalid ? ALERT : selected ? TEXT_HI : TEXT;
        int nameX = row.x() + ROW_NAME_X;
        text(context, fit(name, row.right() - 3 - nameX), nameX, row.y() + ROW_NAME_Y, nameColor);
        for (ArmorPiece piece : ArmorPiece.values()) {
            Rect cell = miniCell(row, piece);
            Origin origin = model.origin(index, piece);
            ItemStack stack = model.display(index, piece);
            ArmorSetPaint.mini(context, cell, !stack.isEmpty(), origin == Origin.MISSING);
            if (!stack.isEmpty()) {
                MatrixStack matrices = context.getMatrices();
                matrices.push();
                matrices.translate(cell.x(), cell.y(), 0.0F);
                matrices.scale(MINI_SCALE, MINI_SCALE, 1.0F);
                context.drawItem(stack, 0, 0);
                matrices.pop();
            }
            if (hovered && cell.contains(x, y)) {
                if (!stack.isEmpty()) {
                    tipStack = stack;
                } else if (origin == Origin.MISSING) {
                    tip = missingLines(model.slot(index, piece));
                }
            }
        }
    }

    // ---- set editor / 套装编辑 ----

    private void renderEditor(DrawContext context, double x, double y, float delta) {
        if (!model.hasSelection()) {
            centered(context, Text.translatable(KEY + "no_selection"), PANE_X, PANE_RIGHT, 108, MUTED);
            centered(context, Text.translatable(KEY + "no_selection.hint"), PANE_X, PANE_RIGHT, 120, FAINT);
            return;
        }
        int selected = model.selected();
        long now = Util.getMeasuringTimeMs();
        text(context, Text.translatable(KEY + "name"), PANE_X, NAME_LABEL_Y, MUTED);
        renderDelete(context, x, y, now);
        NameProblem problem = model.problem(selected);
        Rect box = nameBox();
        boolean focused = nameField != null && getFocused() == nameField;
        ArmorSetPaint.box(context, box, focused, problem != NameProblem.NONE, box.contains(x, y));
        if (nameField != null) {
            nameField.render(context, (int) Math.floor(x), (int) Math.floor(y), delta);
            if (nameField.getText().isEmpty() && !focused) {
                text(context, fit(Text.translatable(KEY + "name.placeholder"), nameField.getWidth()),
                        nameField.getX(), nameField.getY(), FAINT);
            }
        }
        Text length = Text.translatable(KEY + "name.length", model.selectedName().strip().length(),
                Loadout.MAX_NAME_LENGTH);
        int lengthWidth = textRenderer.getWidth(length);
        text(context, length, box.right() - lengthWidth, NAME_STATUS_Y, FAINT);
        if (problem != NameProblem.NONE) {
            Text message = Text.translatable(KEY + (problem == NameProblem.EMPTY ? "name.empty" : "name.duplicate"));
            text(context, fit(message, box.w() - lengthWidth - 6), box.x(), NAME_STATUS_Y, ALERT);
        }
        ArmorSetPaint.rule(context, RULE_X, RULE_RIGHT, PANE_RULE_Y);
        ArmorPiece hovered = listDrag ? null : placeAt(x, y);
        for (ArmorPiece piece : ArmorPiece.values()) {
            renderPlace(context, selected, piece, piece == hovered);
        }
        // The source cell of the hovered place is framed in the inventory. / 悬停位置的来源格在背包中加框。
        int source = ArmorSetModel.NOTHING;
        if (hovered != null && !model.holding()) {
            Origin origin = model.origin(selected, hovered);
            if (origin == Origin.INVENTORY || origin == Origin.MISSING) {
                source = model.slot(selected, hovered);
            }
        }
        renderInventory(context, x, y, source);
        renderHints(context);
    }

    private void renderDelete(DrawContext context, double x, double y, long now) {
        Rect rect = deleteRect();
        boolean armed = model.deleteArmed(now);
        ButtonState state = rect.contains(x, y) ? ButtonState.HOT : ButtonState.ON;
        Tone tone = armed ? Tone.DANGER : Tone.PLAIN;
        ArmorSetPaint.button(context, rect, state, tone);
        Text label = Text.translatable(KEY + (armed ? "delete.confirm" : "delete"));
        centered(context, label, rect.x(), rect.right(), rect.y() + BUTTON_TEXT_Y,
                armed ? (state == ButtonState.HOT ? TEXT_HI : ALERT) : ArmorSetPaint.buttonTextColor(state, tone));
        if (armed) {
            // Shrinks to nothing as the confirmation window closes. / 随确认时限结束缩短至消失。
            ArmorSetPaint.fuse(context, rect, model.deleteLeft(now));
        }
    }

    /**
     * A place tile: the place's label, the well with the piece (or an empty or missing socket), and a tag saying
     * where the piece comes from ("Stored", "Upload", "Missing" or "Nothing"). While something is held the tiles are
     * drop targets. 位置格：位置名称、装有部件的物品井（或空插座、缺失插座），以及说明部件来源的标签（「已保存」「上传」「缺失」或
     * 「无」）。拿着东西时各位置格为放置目标。
     */
    private void renderPlace(DrawContext context, int selected, ArmorPiece piece, boolean hovered) {
        Rect tile = placeTile(piece);
        boolean holding = model.holding();
        TileState state = holding ? (hovered ? TileState.TARGET_HOT : TileState.TARGET)
                : hovered ? TileState.HOVERED : TileState.IDLE;
        ArmorSetPaint.placeTile(context, tile, state);
        boolean lit = state == TileState.HOVERED || state == TileState.TARGET_HOT;
        int from = tile.x() + PLACE_TEXT_PAD;
        int to = tile.right() - PLACE_TEXT_PAD;
        centered(context, Text.translatable(KEY + "place." + piece.id()), from, to, tile.y() + PLACE_LABEL_DY,
                lit ? TEXT_HI : MUTED);
        Rect well = placeWell(piece);
        ArmorSetPaint.well(context, well, lit);
        int tagY = tile.y() + PLACE_TAG_DY;
        Origin origin = model.origin(selected, piece);
        switch (origin) {
            case EMPTY -> {
                ArmorSetPaint.socket(context, well.x() + 2, well.y() + 2);
                centered(context, Text.translatable(KEY + "place.none"), from, to, tagY, FAINT);
                if (hovered && !holding) {
                    tip = List.of(new Line(Text.translatable(KEY + "place." + piece.id()), TEXT),
                            new Line(Text.translatable(KEY + "place.none.hint"), FAINT));
                }
            }
            case MISSING -> {
                ArmorSetPaint.unknown(context, well.x() + 2, well.y() + 2);
                centered(context, Text.translatable(KEY + "place.missing.short"), from, to, tagY, WARN);
                if (hovered && !holding) {
                    tip = missingLines(model.slot(selected, piece));
                }
            }
            case STORED, INVENTORY -> {
                ItemStack stack = model.display(selected, piece);
                drawStack(context, stack, well.x() + 2, well.y() + 2);
                boolean stored = origin == Origin.STORED;
                centered(context, Text.translatable(KEY + (stored ? "place.stored" : "place.upload")), from, to, tagY,
                        stored ? FAINT : CYAN);
                if (hovered && !holding) {
                    tipStack = stack;
                    tipExtra = stored ? Text.translatable(KEY + "place.stored")
                            : Text.translatable(KEY + "place.from", slotLabel(model.slot(selected, piece)));
                }
            }
        }
    }

    /**
     * The administrator's inventory, live: worn group, main inventory and hotbar as vanilla-sized cells. The cell the
     * held stack comes from is tinted, the source of the hovered place framed, and every cell the selected set takes a
     * piece from ticked. 管理员的背包（实时）：穿戴组、主背包与快捷栏，均为原版大小的格子。所拿物品堆的来源格着色，悬停位置的来源格
     * 加框，选中套装取用部件的每个格子打上标记。
     */
    private void renderInventory(DrawContext context, double x, double y, int source) {
        text(context, fit(Text.translatable(KEY + "inventory"), INV_W), WORN_X, INV_LABEL_Y, MUTED);
        boolean holding = model.holding();
        int hovered = listDrag ? ArmorSetModel.NOTHING : inventoryCellAt(x, y);
        List<Rect> used = new ArrayList<>();
        for (int slot : inventorySlots()) {
            Rect cell = inventoryCell(slot);
            if (cell == null) {
                continue;
            }
            ItemStack stack = model.stackAt(slot);
            // While a stack is held only the places are targets. / 手里拿着物品堆时，只有各个位置是目标。
            boolean hot = slot == hovered && !holding && !stack.isEmpty();
            ArmorSetPaint.cell(context, cell, hot, holding && slot == model.held(), slot == source);
            if (!stack.isEmpty()) {
                drawStack(context, stack, cell.x() + 1, cell.y() + 1);
                if (slot == hovered && !holding) {
                    tipStack = stack;
                }
            }
            if (model.selectedUses(slot)) {
                used.add(cell);
            }
        }
        if (!used.isEmpty()) {
            MatrixStack matrices = context.getMatrices();
            matrices.push();
            matrices.translate(0.0F, 0.0F, OVER_ITEM_Z);
            for (Rect cell : used) {
                ArmorSetPaint.usedMark(context, cell);
            }
            matrices.pop();
        }
    }

    /**
     * The hint lines under the inventory: how to drag (or, while holding, how to drop or let go), wrapped, then how to
     * fetch an item that is not in the inventory. 背包下方的提示行：如何拖动（拿着东西时为如何放下或放开），自动换行；然后是如何取来
     * 不在背包中的物品。
     */
    private void renderHints(DrawContext context) {
        int room = PANE_RIGHT - PANE_X;
        Text first = Text.translatable(KEY + (model.holding() ? "hint.holding" : "hint.drag"));
        List<OrderedText> lines = textRenderer.wrapLines(first, room);
        int y = HINT_TOP;
        int shown = 0;
        for (OrderedText line : lines) {
            if (shown == HINT_LINES - 1) {
                break;
            }
            text(context, line, PANE_X, y, model.holding() ? CYAN : MUTED);
            y += HINT_PITCH;
            shown++;
        }
        text(context, fit(Text.translatable(KEY + "hint.fetch"), room), PANE_X, y, FAINT);
    }

    // ---- footer / 页脚 ----

    private void renderFooter(DrawContext context, double x, double y) {
        int size = model.size();
        int countWidth = text(context, Text.translatable(KEY + "count", size, ArmorSet.MAX_SETS), COUNT_X,
                FOOTER_TEXT_Y, model.canAdd() ? TEXT : WARN);
        int labelWidth = text(context, Text.translatable(KEY + "count.label"), COUNT_X + countWidth + 4,
                FOOTER_TEXT_Y, FAINT);
        Rect save = saveRect();
        Rect cancel = cancelRect();
        boolean sendable = canSend();
        boolean valid = model.namesValid();
        int statusX = COUNT_X + countWidth + 4 + labelWidth + 10;
        int missing = model.firstMissing();
        Text status;
        int statusColor;
        if (!sendable) {
            status = Text.translatable(KEY + "status.offline");
            statusColor = ALERT;
        } else if (!valid) {
            int index = model.firstProblem();
            status = model.problem(index) == NameProblem.EMPTY
                    ? Text.translatable(KEY + "status.problem.empty", index + 1)
                    : Text.translatable(KEY + "status.problem.duplicate", model.name(index).strip());
            statusColor = ALERT;
        } else if (missing >= 0) {
            // Saving is still allowed: the server leaves such a place empty. / 仍可保存：服务端会把这样的位置留空。
            status = Text.translatable(KEY + "status.missing", missing + 1);
            statusColor = WARN;
        } else if (model.dirty()) {
            status = Text.translatable(KEY + "status.dirty");
            statusColor = WARN;
        } else {
            status = Text.translatable(KEY + "status.clean");
            statusColor = FAINT;
        }
        text(context, fit(status, save.x() - 6 - statusX), statusX, FOOTER_TEXT_Y, statusColor);
        boolean enabled = sendable && valid;
        boolean idle = !model.holding();
        ButtonState saveState = !enabled ? ButtonState.OFF
                : idle && save.contains(x, y) ? ButtonState.HOT : ButtonState.ON;
        ArmorSetPaint.button(context, save, saveState, Tone.PRIMARY);
        centered(context, Text.translatable(KEY + "save"), save.x(), save.right(), save.y() + BUTTON_TEXT_Y + 1,
                ArmorSetPaint.buttonTextColor(saveState, Tone.PRIMARY));
        ButtonState cancelState = idle && cancel.contains(x, y) ? ButtonState.HOT : ButtonState.ON;
        ArmorSetPaint.button(context, cancel, cancelState, Tone.PLAIN);
        centered(context, Text.translatable(KEY + "cancel"), cancel.x(), cancel.right(),
                cancel.y() + BUTTON_TEXT_Y + 1, ArmorSetPaint.buttonTextColor(cancelState, Tone.PLAIN));
    }

    // ---- tooltip / 提示框 ----

    private void renderTooltip(DrawContext context, List<Line> lines, int mouseX, int mouseY) {
        int width = 0;
        for (Line line : lines) {
            width = Math.max(width, textRenderer.getWidth(line.text()));
        }
        int height = lines.size() == 1 ? 8 : 12 + (lines.size() - 1) * 10 - 2;
        int x = Math.max(8, Math.min(PANEL_W - 8 - width, mouseX + 12));
        int y = Math.max(8, Math.min(PANEL_H - 8 - height, mouseY - 12));
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(0.0F, 0.0F, TOOLTIP_Z);
        ArmorSetPaint.tooltip(context, x, y, width, height, lines.size() > 1);
        for (int index = 0; index < lines.size(); index++) {
            int lineY = index == 0 ? y : y + 12 + (index - 1) * 10;
            text(context, lines.get(index).text(), x, lineY, lines.get(index).color());
        }
        matrices.pop();
    }

    // ---- text / 文字 ----

    private void centered(DrawContext context, Text text, int from, int to, int y, int color) {
        centered(context, fit(text, to - from), from, to, y, color);
    }

    private void centered(DrawContext context, OrderedText text, int from, int to, int y, int color) {
        int width = textRenderer.getWidth(text);
        context.drawText(textRenderer, text, from + (to - from - width + 1) / 2, y, color, false);
    }

    private int text(DrawContext context, Text text, int x, int y, int color) {
        context.drawText(textRenderer, text, x, y, color, false);
        return textRenderer.getWidth(text);
    }

    private int text(DrawContext context, OrderedText text, int x, int y, int color) {
        context.drawText(textRenderer, text, x, y, color, false);
        return textRenderer.getWidth(text);
    }

    /** Trims styled text to {@code width}, ending in an ellipsis when cut. 把带样式文字裁到 width，被截断时以省略号结尾。 */
    private OrderedText fit(Text text, int width) {
        if (width <= 0) {
            return OrderedText.EMPTY;
        }
        if (textRenderer.getWidth(text) <= width) {
            return text.asOrderedText();
        }
        int ellipsis = textRenderer.getWidth(ELLIPSIS);
        if (ellipsis > width) {
            return OrderedText.EMPTY;
        }
        StringVisitable head = textRenderer.trimToWidth(text, width - ellipsis);
        return Language.getInstance().reorder(StringVisitable.concat(head, StringVisitable.plain(ELLIPSIS)));
    }
}
