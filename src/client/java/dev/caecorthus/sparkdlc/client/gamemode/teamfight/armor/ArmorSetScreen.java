package dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout.Rect;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetModel.NameProblem;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetModel.Origin;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetPaint.ButtonState;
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
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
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
 * team fight blueprint look: the list of sets on the left, the selected set on the right (name, five places: head,
 * chest, legs, boots, headset), and for a place a picker of what the administrator may upload there: the stored piece,
 * nothing, or any stack of their own inventory (worn pieces, hotbar, main inventory, off hand, worn headset) that
 * fits the place. Save sends the whole list once as {@link SaveArmorSetsC2SPayload} ({@link ArmorSetEdit}s that name
 * inventory slots, never items) and closes; the server copies the stacks, so the administrator keeps their items.
 * Cancel and Esc close without sending (Esc in the picker returns to the set first). The server validates again and
 * answers in chat. State is {@link ArmorSetModel}, geometry {@link ArmorSetLayout}, shapes {@link ArmorSetPaint}; all
 * text uses {@code gui.sparkdlc.team_fight.armor_sets.*}.
 * 仅客户端。管理员的护甲套编辑界面（{@code /sparkdlc:teamFight armorSet}），团队战蓝图风格的「军械登记簿」：左侧为套装列表，
 * 右侧为所选套装（名称与五个位置：头部、胸部、腿部、靴子、耳机），点开某个位置后是可上传到该处的选项：已保存的部件、无，或管理员
 * 自己背包中（穿戴中、快捷栏、主背包、副手、佩戴的耳机）任何合适该位置的物品堆。保存时把整份列表一次性作为
 * {@link SaveArmorSetsC2SPayload} 发送（{@link ArmorSetEdit} 只指明背包栏位，从不发送物品）并关闭；服务端复制物品堆，管理员的
 * 物品不会被消耗。取消与 Esc 关闭且不发送（选择器中的 Esc 先返回套装）。服务端会再次校验并在聊天栏回应。状态见
 * {@link ArmorSetModel}，几何见 {@link ArmorSetLayout}，图形见 {@link ArmorSetPaint}；所有文字使用
 * {@code gui.sparkdlc.team_fight.armor_sets.*}。
 *
 * <p>The name box is a vanilla {@link TextFieldWidget}, so input-method mods still recognise it (a set name may well
 * be Chinese). It is not added as a child: it lives in panel-local coordinates, is drawn inside the panel's scale
 * transform, and receives clicks already mapped to panel-local coordinates; keys and characters reach it as the
 * screen's focused element. Item tooltips are vanilla's, drawn after the panel transform at full scale.
 * 名称框是原版 {@link TextFieldWidget}，因此输入法模组仍能识别它（套装名称很可能是中文）。它不作为子元素加入：位于面板局部坐标中，
 * 在面板的缩放变换内绘制，收到的点击已换算为面板局部坐标；按键与字符则作为界面的焦点元素送达。物品提示框使用原版样式，在面板变换
 * 之外按原始比例绘制。</p>
 */
public final class ArmorSetScreen extends Screen {
    static final String KEY = "gui.sparkdlc.team_fight.armor_sets.";
    private static final String ELLIPSIS = "…";
    private static final int TOOLTIP_Z = 400;
    /** Above item icons, which vanilla draws at z 150 and more. 位于物品图标之上（原版物品绘制在 z 150 及以上）。 */
    private static final int OVER_ITEM_Z = 250;
    private static final float MINI_SCALE = MINI / 16.0F;
    private static final int FIELD_H = 9;
    /** Line pitch of wrapped hint text. 换行提示文字的行距。 */
    private static final int LINE_PITCH = 10;

    private enum Drag {
        NONE,
        LIST,
        PICKER
    }

    /** One tooltip line and its colour. 提示框的一行及其颜色。 */
    private record Line(Text text, int color) {
    }

    private final ArmorSetModel model;
    private ArmorSetLayout layout = ArmorSetLayout.of(PANEL_W, PANEL_H);
    private @Nullable TextFieldWidget nameField;
    private Drag drag = Drag.NONE;
    private double dragGrab;
    /** This frame's blueprint tooltip, or empty. 本帧的蓝图风提示框，没有则为空。 */
    private List<Line> tip = List.of();
    /** This frame's hovered stack for the vanilla tooltip, or EMPTY. 本帧悬停的物品堆（用原版提示框），没有则为 EMPTY。 */
    private ItemStack tipStack = ItemStack.EMPTY;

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
            nameField.setText(model.selectedName());
            nameField.setChangedListener(model::rename);
        }
        placeFields();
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

    private Rect backRect() {
        return backButton(textRenderer.getWidth(Text.translatable(KEY + "picker.back")));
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

    /**
     * Armor, toughness and durability (left / max when worn) where the item has them, else null.
     * 物品具备时的护甲、韧性与耐久（有磨损时为剩余 / 上限），否则为 null。
     */
    private static @Nullable Text stats(ItemStack stack) {
        List<Text> parts = new ArrayList<>(3);
        if (stack.getItem() instanceof ArmorItem armor) {
            parts.add(Text.translatable(KEY + "stat.armor", armor.getProtection()));
            float toughness = armor.getToughness();
            if (toughness > 0.0F) {
                parts.add(Text.translatable(KEY + "stat.toughness", number(toughness)));
            }
        }
        if (stack.isDamageable()) {
            int max = stack.getMaxDamage();
            int left = max - stack.getDamage();
            parts.add(Text.translatable(KEY + "stat.durability", left < max ? left + "/" + max : Integer.toString(max)));
        }
        if (parts.isEmpty()) {
            return null;
        }
        MutableText out = Text.empty();
        for (int index = 0; index < parts.size(); index++) {
            if (index > 0) {
                out.append(Text.literal(" · "));
            }
            out.append(parts.get(index));
        }
        return out;
    }

    private static String number(float value) {
        return value == Math.rint(value) ? Integer.toString(Math.round(value))
                : String.format(Locale.ROOT, "%.1f", value);
    }

    /** The two lines that explain a chosen piece that left the inventory. 说明所选部件已离开背包的两行文字。 */
    private static List<Line> missingLines(int slot) {
        return List.of(new Line(Text.translatable(KEY + "place.missing"), WARN),
                new Line(Text.translatable(KEY + "place.missing.hint", slotLabel(slot)), FAINT));
    }

    /** An item icon the way inventory slots draw it, durability bar included. 按物品栏格子的方式绘制物品图标，包括耐久条。 */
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
        if (nameField != null) {
            nameField.setText(model.selectedName());
        }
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

    private void openPicker(ArmorPiece piece) {
        model.openPicker(piece);
        setFocused(null);
        click();
    }

    private void closePicker() {
        model.closePicker();
        setFocused(null);
    }

    private void pick(int slot) {
        model.pick(slot);
        setFocused(null);
        click();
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
        if (!panel().contains(x, y)) {
            setFocused(null);
            return true;
        }
        if (button == 1) {
            ArmorPiece piece = model.picking() == null && model.hasSelection() ? placeAt(x, y) : null;
            if (piece != null && model.current(piece) != ArmorSetEdit.EMPTY) {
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
        if (model.picking() != null) {
            clickPicker(model.picking(), x, y);
        } else {
            clickEditor(x, y);
        }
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
            dragThumb(Drag.LIST, rod, max, model.listScroll(), y);
            return true;
        }
        if (newButton().contains(x, y)) {
            addSet();
            return true;
        }
        int row = listRowAt(x, y, model.listScroll(), model.size());
        if (row >= 0) {
            if (row != model.selected() || model.picking() != null) {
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
        ArmorPiece piece = placeAt(x, y);
        if (piece != null) {
            openPicker(piece);
        }
    }

    private void clickPicker(ArmorPiece piece, double x, double y) {
        setFocused(null);
        if (backRect().contains(x, y)) {
            click();
            closePicker();
            return;
        }
        List<Integer> choices = model.choices(piece);
        Rect rod = choiceRod();
        int max = choiceMaxScroll(choices.size());
        if (rod.contains(x, y) && max > 0) {
            dragThumb(Drag.PICKER, rod, max, model.pickerScroll(), y);
            return;
        }
        int row = choiceAt(x, y, model.pickerScroll(), choices.size());
        if (row >= 0) {
            pick(choices.get(row));
        }
    }

    /**
     * Starts a thumb drag; a press on the rod outside the thumb first centres the thumb on the pointer.
     * 开始拖动滑块；在滑块以外按下滚动条时，先让滑块中心对准指针。
     */
    private void dragThumb(Drag kind, Rect rod, int max, int scroll, double y) {
        Rect thumb = thumb(rod, scroll, max);
        if (thumb == null) {
            return;
        }
        if (thumb.contains(rod.x(), y)) {
            dragGrab = y - thumb.y();
        } else {
            dragGrab = thumb.h() / 2.0;
            applyDrag(kind, y);
        }
        drag = kind;
    }

    private void applyDrag(Drag kind, double y) {
        if (kind == Drag.LIST) {
            int max = listMaxScroll(model.size());
            model.setListScroll(scrollForThumb(listRod(), max, y - dragGrab), max);
        } else if (kind == Drag.PICKER && model.picking() != null) {
            int max = choiceMaxScroll(model.choices(model.picking()).size());
            model.setPickerScroll(scrollForThumb(choiceRod(), max, y - dragGrab), max);
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (drag != Drag.NONE) {
            applyDrag(drag, layout.localY(mouseY));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        drag = Drag.NONE;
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
        if (model.picking() != null && choices().contains(x, y)) {
            model.setPickerScroll(model.pickerScroll() - (int) Math.round(verticalAmount * CHOICE_ROW_H),
                    choiceMaxScroll(model.choices(model.picking()).size()));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (model.picking() != null) {
                closePicker();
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
        if (keyCode == GLFW.GLFW_KEY_TAB && model.picking() == null && model.hasSelection()) {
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
        ArmorPiece picking = model.picking();
        // The inventory is read live, so the choices are rebuilt every frame (at most 44 cheap checks).
        // 背包为实时读取，因此每帧重建选项（至多 44 次廉价检查）。
        List<Integer> choices = picking == null ? List.of() : model.choices(picking);
        if (picking != null) {
            model.setPickerScroll(model.pickerScroll(), choiceMaxScroll(choices.size()));
        }
        double x = layout.localX(mouseX);
        double y = layout.localY(mouseY);
        tip = List.of();
        tipStack = ItemStack.EMPTY;
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(layout.originX(), layout.originY(), 0.0F);
        matrices.scale((float) layout.scale(), (float) layout.scale(), 1.0F);
        ArmorSetPaint.sheet(context);
        renderTitle(context);
        renderList(context, x, y);
        if (picking != null) {
            renderPicker(context, picking, choices, x, y);
        } else {
            renderEditor(context, x, y, delta);
        }
        renderFooter(context, x, y);
        if (!tip.isEmpty() && drag == Drag.NONE) {
            renderTooltip(context, tip, (int) Math.floor(x), (int) Math.floor(y));
        }
        matrices.pop();
        if (!tipStack.isEmpty() && drag == Drag.NONE && client != null) {
            // Vanilla's own item tooltip, at full scale and clamped to the window. / 原版物品提示框，按原始比例并限制在窗口内。
            context.drawTooltip(textRenderer, Screen.getTooltipFromItem(client, tipStack), tipStack.getTooltipData(),
                    mouseX, mouseY);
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
            int hovered = drag == Drag.NONE ? listRowAt(x, y, scroll, size) : -1;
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
            ArmorSetPaint.scrollbar(context, rod, thumb, drag == Drag.LIST || rod.contains(x, y));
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
        ArmorSetPaint.rule(context, PLACE_X, PLACE_RIGHT, PANE_RULE_Y);
        ArmorPiece hovered = drag == Drag.NONE ? placeAt(x, y) : null;
        for (ArmorPiece piece : ArmorPiece.values()) {
            renderPlace(context, selected, piece, piece == hovered, x, y);
        }
        boolean empty = model.isEmpty(selected);
        Text hint = Text.translatable(KEY + (empty ? "hint.empty_set" : "hint"));
        text(context, fit(hint, PANE_RIGHT - PANE_X), PANE_X, HINT_Y, empty ? MUTED : FAINT);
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
     * A place row: label, well, the piece's name on the first line with where it comes from right-aligned ("Stored"
     * or the inventory slot it is uploaded from), its stats on the second.
     * 位置行：标签、物品井，第一行为部件名称并右对齐标出来源（「已保存」或上传自哪个背包栏位），第二行为数值。
     */
    private void renderPlace(DrawContext context, int selected, ArmorPiece piece, boolean hovered, double x,
            double y) {
        Rect row = placeRow(piece);
        ArmorSetPaint.placeRow(context, row, hovered);
        Text label = Text.translatable(KEY + "place." + piece.id());
        text(context, fit(label, PLACE_LABEL_W - 8), row.x() + PLACE_LABEL_DX, row.y() + (row.h() - 8) / 2,
                hovered ? TEXT_HI : MUTED);
        Rect well = placeWell(piece);
        ArmorSetPaint.well(context, well, hovered);
        int tx = placeTextX(piece);
        int room = placeTextRight(piece) - tx;
        int line1 = row.y() + PLACE_LINE1_Y;
        int line2 = row.y() + PLACE_LINE2_Y;
        Origin origin = model.origin(selected, piece);
        if (origin == Origin.EMPTY) {
            ArmorSetPaint.socket(context, well.x() + 2, well.y() + 2);
            text(context, fit(Text.translatable(KEY + "place.none"), room), tx, line1, MUTED);
            text(context, fit(Text.translatable(KEY + "place.none.hint"), room), tx, line2, FAINT);
            return;
        }
        int slot = model.slot(selected, piece);
        if (origin == Origin.MISSING) {
            ArmorSetPaint.unknown(context, well.x() + 2, well.y() + 2);
            List<Line> lines = missingLines(slot);
            text(context, fit(lines.get(0).text(), room), tx, line1, WARN);
            text(context, fit(lines.get(1).text(), room), tx, line2, FAINT);
            if (well.contains(x, y)) {
                tip = lines;
            }
            return;
        }
        ItemStack stack = model.display(selected, piece);
        drawStack(context, stack, well.x() + 2, well.y() + 2);
        // Cyan: uploaded from that slot on save; faint: the stored piece stays. The tag takes at most half the line.
        // 青色：保存时从该栏位上传；淡色：沿用已保存的部件。标签至多占半行。
        Text from = origin == Origin.STORED ? Text.translatable(KEY + "place.stored") : slotLabel(slot);
        OrderedText fromText = fit(from, room / 2);
        int fromWidth = textRenderer.getWidth(fromText);
        text(context, fromText, tx + room - fromWidth, line1, origin == Origin.STORED ? FAINT : CYAN);
        text(context, fit(stack.getName(), room - fromWidth - 8), tx, line1, TEXT);
        Text stats = stats(stack);
        if (stats != null) {
            text(context, fit(stats, room), tx, line2, MUTED);
        }
        if (well.contains(x, y)) {
            tipStack = stack;
        }
    }

    // ---- picker / 选择器 ----

    private void renderPicker(DrawContext context, ArmorPiece piece, List<Integer> choices, double x, double y) {
        Rect back = backRect();
        ButtonState backState = back.contains(x, y) ? ButtonState.HOT : ButtonState.ON;
        ArmorSetPaint.button(context, back, backState, Tone.PLAIN);
        Text backLabel = Text.translatable(KEY + "picker.back");
        int backColor = ArmorSetPaint.buttonTextColor(backState, Tone.PLAIN);
        int content = 7 + textRenderer.getWidth(backLabel);
        int bx = back.x() + (back.w() - content + 1) / 2;
        ArmorSetPaint.backArrow(context, bx, back.y() + 3, backColor);
        text(context, backLabel, bx + 7, back.y() + BUTTON_TEXT_Y, backColor);
        int titleX = back.right() + 6;
        Text title = Text.translatable(KEY + "picker.title", Text.translatable(KEY + "place." + piece.id()));
        text(context, fit(title, PANE_RIGHT - titleX), titleX, NAME_LABEL_Y, TEXT_HI);

        int selected = model.selected();
        int fixed = model.fixedChoices(piece);
        int found = choices.size() - fixed;
        Text count = found == 0 ? Text.translatable(KEY + "picker.count.none")
                : Text.translatable(KEY + "picker.count", found);
        OrderedText countText = fit(count, (PANE_RIGHT - PANE_X) / 2);
        int countWidth = textRenderer.getWidth(countText);
        text(context, countText, PANE_RIGHT - countWidth, PICKER_INFO_Y, found == 0 ? WARN : FAINT);
        Origin origin = model.origin(selected, piece);
        Text now = switch (origin) {
            case EMPTY -> Text.translatable(KEY + "picker.none");
            case MISSING -> Text.translatable(KEY + "place.missing");
            case STORED, INVENTORY -> model.display(selected, piece).getName();
        };
        text(context, fit(Text.translatable(KEY + "picker.current", now), PANE_RIGHT - countWidth - 8 - PANE_X),
                PANE_X, PICKER_INFO_Y, MUTED);
        ArmorSetPaint.rule(context, PLACE_X, PLACE_RIGHT, PANE_RULE_Y);

        int current = model.current(piece);
        int scroll = model.pickerScroll();
        Rect view = choices();
        int hovered = drag == Drag.NONE ? choiceAt(x, y, scroll, choices.size()) : -1;
        context.enableScissor(layout.screenLeft(view.x()), layout.screenTop(view.y()),
                layout.screenRight(view.right()), layout.screenBottom(view.bottom()));
        Rect currentWell = null;
        for (int index = 0; index < choices.size(); index++) {
            Rect row = choiceRow(index, scroll);
            if (row.bottom() <= view.y() || row.y() >= view.bottom()) {
                continue;
            }
            int code = choices.get(index);
            renderChoice(context, piece, code, row, index == hovered, code == current);
            if (code == current) {
                currentWell = choiceWell(row);
            }
        }
        if (currentWell != null) {
            MatrixStack matrices = context.getMatrices();
            matrices.push();
            matrices.translate(0.0F, 0.0F, OVER_ITEM_Z);
            ArmorSetPaint.currentMark(context, currentWell);
            matrices.pop();
        }
        context.disableScissor();
        if (found == 0) {
            renderNothingFits(context, view, fixed);
        }
        Rect rod = choiceRod();
        int max = choiceMaxScroll(choices.size());
        Rect thumb = thumb(rod, scroll, max);
        if (thumb != null) {
            ArmorSetPaint.scrollbar(context, rod, thumb, drag == Drag.PICKER || rod.contains(x, y));
        }
        // Uploading copies: the administrator's own items are not used up. / 上传即复制：管理员自己的物品不会被消耗。
        text(context, fit(Text.translatable(KEY + "picker.copy_hint"), PANE_RIGHT - PANE_X), PANE_X, PICKER_HINT_Y,
                FAINT);
    }

    /**
     * One choice row: well with the stack (or the "none" glyph), the name on the first line with where it lies
     * right-aligned, the stats (or what the choice means) on the second.
     * 一个选项行：物品井中为物品堆（或「无」图形），第一行为名称并右对齐标出所在位置，第二行为数值（或该选项的含义）。
     */
    private void renderChoice(DrawContext context, ArmorPiece piece, int code, Rect row, boolean hovered,
            boolean current) {
        ArmorSetPaint.choiceRow(context, row, hovered, current);
        Rect well = choiceWell(row);
        ArmorSetPaint.well(context, well, hovered || current);
        int tx = choiceTextX(row);
        int room = choiceTextRight(row) - tx;
        int line1 = row.y() + CHOICE_LINE1_Y;
        int line2 = row.y() + CHOICE_LINE2_Y;
        int nameColor = hovered || current ? TEXT_HI : TEXT;
        if (code == ArmorSetEdit.EMPTY) {
            ArmorSetPaint.none(context, well.x() + 2, well.y() + 2);
            text(context, fit(Text.translatable(KEY + "picker.none"), room), tx, line1, nameColor);
            text(context, fit(Text.translatable(KEY + "picker.none.hint"), room), tx, line2, FAINT);
            return;
        }
        boolean keep = code == ArmorSetEdit.KEEP;
        ItemStack stack = keep ? model.stored(model.selected(), piece) : model.stackAt(code);
        drawStack(context, stack, well.x() + 2, well.y() + 2);
        Text where = keep ? Text.translatable(KEY + "picker.keep") : slotLabel(code);
        OrderedText whereText = fit(where, room / 2);
        int whereWidth = textRenderer.getWidth(whereText);
        text(context, whereText, tx + room - whereWidth, line1, keep ? CYAN : MUTED);
        text(context, fit(stack.getName(), room - whereWidth - 8), tx, line1, nameColor);
        Text stats = stats(stack);
        if (stats != null) {
            text(context, fit(stats, room), tx, line2, MUTED);
        }
        if (hovered) {
            tipStack = stack;
        }
    }

    /**
     * Under the fixed choices, when nothing in the inventory fits: what to do, wrapped to the pane.
     * 背包中没有合适的物品时，在固定选项下方说明该怎么做（按窗格宽度换行）。
     */
    private void renderNothingFits(DrawContext context, Rect view, int fixed) {
        int top = view.y() + fixed * CHOICE_ROW_H + 12;
        int inset = 16;
        centered(context, Text.translatable(KEY + "picker.empty"), view.x() + inset, view.right() - inset, top, WARN);
        List<OrderedText> lines = textRenderer.wrapLines(Text.translatable(KEY + "picker.empty.hint"),
                view.w() - 2 * inset);
        int lineY = top + LINE_PITCH + 4;
        for (OrderedText line : lines) {
            if (lineY + 8 > view.bottom()) {
                break;
            }
            centered(context, line, view.x() + inset, view.right() - inset, lineY, FAINT);
            lineY += LINE_PITCH;
        }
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
        ButtonState saveState = !enabled ? ButtonState.OFF : save.contains(x, y) ? ButtonState.HOT : ButtonState.ON;
        ArmorSetPaint.button(context, save, saveState, Tone.PRIMARY);
        centered(context, Text.translatable(KEY + "save"), save.x(), save.right(), save.y() + BUTTON_TEXT_Y + 1,
                ArmorSetPaint.buttonTextColor(saveState, Tone.PRIMARY));
        ButtonState cancelState = cancel.contains(x, y) ? ButtonState.HOT : ButtonState.ON;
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
