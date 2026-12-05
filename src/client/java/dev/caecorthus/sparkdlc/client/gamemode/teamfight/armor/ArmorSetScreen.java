package dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor;

import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout.Rect;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetModel.Candidate;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetModel.NameProblem;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetPaint.ButtonState;
import dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetPaint.Tone;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightLoadouts;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.OpenArmorSetsS2CPayload;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.SaveArmorSetsC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.armor.ArmorSetLayout.*;
import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui.TacticalPalette.*;

/**
 * Client only. The administrator's armor-set editor ({@code /sparkdlc:teamFight armorSet}), an "armory ledger" in the
 * team fight blueprint look: the list of sets on the left, the selected set on the right (name, five places: head,
 * chest, legs, boots, headset), and for a place a picker of the items {@link TeamFightLoadouts#candidates} allows, with
 * a search over name and id. Save sends the whole list once as {@link SaveArmorSetsC2SPayload} and closes; Cancel and
 * Esc close without sending (Esc in the picker returns to the set first). The server validates again and answers in
 * chat. State is {@link ArmorSetModel}, geometry {@link ArmorSetLayout}, shapes {@link ArmorSetPaint}; all text uses
 * {@code gui.sparkdlc.team_fight.armor_sets.*}.
 * 仅客户端。管理员的护甲套编辑界面（{@code /sparkdlc:teamFight armorSet}），团队战蓝图风格的「军械登记簿」：左侧为套装列表，
 * 右侧为所选套装（名称与五个位置：头部、胸部、腿部、靴子、耳机），点开某个位置后是 {@link TeamFightLoadouts#candidates} 允许的
 * 物品选择器，可按名称与 id 搜索。保存时把整份列表一次性作为 {@link SaveArmorSetsC2SPayload} 发送并关闭；取消与 Esc 关闭且不发送
 * （选择器中的 Esc 先返回套装）。服务端会再次校验并在聊天栏回应。状态见 {@link ArmorSetModel}，几何见 {@link ArmorSetLayout}，
 * 图形见 {@link ArmorSetPaint}；所有文字使用 {@code gui.sparkdlc.team_fight.armor_sets.*}。
 *
 * <p>The two text boxes are vanilla {@link TextFieldWidget}s, so input-method mods still recognise them (a set name may
 * well be Chinese). They are not added as children: they live in panel-local coordinates, are drawn inside the panel's
 * scale transform, and receive clicks already mapped to panel-local coordinates; keys and characters reach them as the
 * screen's focused element.
 * 两个文本框是原版 {@link TextFieldWidget}，因此输入法模组仍能识别它们（套装名称很可能是中文）。它们不作为子元素加入：位于面板
 * 局部坐标中，在面板的缩放变换内绘制，收到的点击已换算为面板局部坐标；按键与字符则作为界面的焦点元素送达。</p>
 */
public final class ArmorSetScreen extends Screen {
    static final String KEY = "gui.sparkdlc.team_fight.armor_sets.";
    private static final String ELLIPSIS = "…";
    private static final int TOOLTIP_Z = 400;
    /** Above item icons, which vanilla draws at z 150 and more. 位于物品图标之上（原版物品绘制在 z 150 及以上）。 */
    private static final int OVER_ITEM_Z = 250;
    private static final float MINI_SCALE = MINI / 16.0F;
    private static final int SEARCH_MAX = 64;
    private static final int FIELD_H = 9;

    private enum Drag {
        NONE,
        LIST,
        GRID
    }

    /** One tooltip line and its colour. 提示框的一行及其颜色。 */
    private record Line(Text text, int color) {
    }

    private final ArmorSetModel model;
    private ArmorSetLayout layout = ArmorSetLayout.of(PANEL_W, PANEL_H);
    private @Nullable TextFieldWidget nameField;
    private @Nullable TextFieldWidget searchField;
    private final Map<ArmorPiece, List<Candidate>> candidates = new EnumMap<>(ArmorPiece.class);
    private final Map<Identifier, ItemStack> stacks = new HashMap<>();
    private @Nullable ArmorPiece filteredPiece;
    private String filteredQuery = "";
    private List<Candidate> filtered = List.of();
    private Drag drag = Drag.NONE;
    private double dragGrab;
    private List<Line> tip = List.of();

    public ArmorSetScreen(OpenArmorSetsS2CPayload payload) {
        super(Text.translatable(KEY + "title"));
        this.model = new ArmorSetModel(payload.armorSets());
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
        if (searchField == null) {
            searchField = new TextFieldWidget(textRenderer, 0, 0, 10, FIELD_H, Text.translatable(KEY + "picker.search"));
            searchField.setDrawsBackground(false);
            searchField.setMaxLength(SEARCH_MAX);
            searchField.setEditableColor(TEXT);
            searchField.setChangedListener(model::setSearch);
        }
        placeFields();
        if (model.picking() != null) {
            setFocused(searchField);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Puts the text fields inside their boxes, in panel-local coordinates. 把文本框放进各自的框内（面板局部坐标）。 */
    private void placeFields() {
        if (nameField != null) {
            Rect box = nameBox();
            nameField.setX(box.x() + BOX_TEXT_DX);
            nameField.setY(box.y() + BOX_TEXT_DY);
            nameField.setWidth(box.w() - 2 * BOX_TEXT_DX);
            nameField.setHeight(FIELD_H);
        }
        if (searchField != null) {
            Rect box = searchBox();
            searchField.setX(box.x() + BOX_TEXT_DX);
            searchField.setY(box.y() + BOX_TEXT_DY);
            // The lens takes the box's right end. / 放大镜占据框的右端。
            searchField.setWidth(box.w() - 2 * BOX_TEXT_DX - 8);
            searchField.setHeight(FIELD_H);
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

    /** The candidates of a place, with their names, built once. 某位置的候选物品及其名称，只构建一次。 */
    private List<Candidate> candidates(ArmorPiece piece) {
        return candidates.computeIfAbsent(piece, key -> {
            List<Candidate> list = new ArrayList<>();
            for (Item item : TeamFightLoadouts.candidates(key)) {
                Identifier id = Registries.ITEM.getId(item);
                ItemStack stack = stacks.computeIfAbsent(id, unused -> item.getDefaultStack());
                list.add(new Candidate(id, stack.getName().getString()));
            }
            return List.copyOf(list);
        });
    }

    private List<Candidate> filtered() {
        ArmorPiece piece = model.picking();
        if (piece == null) {
            return List.of();
        }
        if (piece != filteredPiece || !model.search().equals(filteredQuery)) {
            filteredPiece = piece;
            filteredQuery = model.search();
            filtered = model.filter(candidates(piece));
        }
        return filtered;
    }

    /** A display stack for an id; empty when no registered item has it. 某 id 的显示物品；未注册时为空。 */
    private ItemStack stackFor(Identifier id) {
        return stacks.computeIfAbsent(id, key -> Registries.ITEM.containsId(key)
                ? Registries.ITEM.get(key).getDefaultStack() : ItemStack.EMPTY);
    }

    /** Armor, toughness and durability where the item has them, else null. 物品具备时的护甲、韧性与耐久，否则为 null。 */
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
            parts.add(Text.translatable(KEY + "stat.durability", stack.getMaxDamage()));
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

    private List<Line> itemLines(Identifier id, ItemStack stack) {
        List<Line> lines = new ArrayList<>(3);
        lines.add(new Line(stack.isEmpty() ? Text.translatable(KEY + "place.unknown") : stack.getName(),
                stack.isEmpty() ? WARN : TEXT));
        lines.add(new Line(Text.literal(id.toString()), FAINT));
        Text stats = stack.isEmpty() ? null : stats(stack);
        if (stats != null) {
            lines.add(new Line(stats, MUTED));
        }
        return lines;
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
        if (searchField != null) {
            searchField.setText("");
        }
        setFocused(searchField);
        click();
    }

    private void closePicker() {
        model.closePicker();
        setFocused(null);
    }

    private void pick(@Nullable Identifier id) {
        model.pick(id);
        setFocused(null);
        click();
    }

    private void save() {
        if (!model.namesValid() || !canSend()) {
            return;
        }
        click();
        ClientPlayNetworking.send(new SaveArmorSetsC2SPayload(model.toSets()));
        close();
    }

    // ---- input / 输入 ----

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = layout.localX(mouseX);
        double y = layout.localY(mouseY);
        if (!panel().contains(x, y)) {
            if (model.picking() == null) {
                setFocused(null);
            }
            return true;
        }
        if (button == 1) {
            ArmorPiece piece = model.picking() == null && model.hasSelection() ? placeAt(x, y) : null;
            if (piece != null && model.selectedPiece(piece) != null) {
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
            clickPicker(x, y);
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

    private void clickPicker(double x, double y) {
        if (backRect().contains(x, y)) {
            click();
            closePicker();
            return;
        }
        // The search box keeps the focus while the picker is open. / 选择器打开期间搜索框始终保有焦点。
        setFocused(searchField);
        if (searchBox().contains(x, y) && searchField != null) {
            searchField.onClick(Math.max(searchField.getX(), x), y);
            return;
        }
        List<Candidate> shown = filtered();
        Rect rod = gridRod();
        int max = gridMaxScroll(1 + shown.size());
        if (rod.contains(x, y) && max > 0) {
            dragThumb(Drag.GRID, rod, max, model.gridScroll(), y);
            return;
        }
        int cell = cellAt(x, y, model.gridScroll(), 1 + shown.size());
        if (cell >= 0) {
            pick(cell == 0 ? null : shown.get(cell - 1).id());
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
        } else if (kind == Drag.GRID) {
            int max = gridMaxScroll(1 + filtered().size());
            model.setGridScroll(scrollForThumb(gridRod(), max, y - dragGrab), max);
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
        if (model.picking() != null && grid().contains(x, y)) {
            model.setGridScroll(model.gridScroll() - (int) Math.round(verticalAmount * CELL_PITCH),
                    gridMaxScroll(1 + filtered().size()));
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
        if (enter && model.picking() != null && getFocused() == searchField) {
            // Enter takes the first match, so "netherite helm" + Enter is enough. / 回车选取第一个匹配项。
            List<Candidate> shown = filtered();
            if (!shown.isEmpty()) {
                pick(shown.getFirst().id());
            }
            return true;
        }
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
        if (model.picking() != null) {
            model.setGridScroll(model.gridScroll(), gridMaxScroll(1 + filtered().size()));
        }
        double x = layout.localX(mouseX);
        double y = layout.localY(mouseY);
        tip = List.of();
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(layout.originX(), layout.originY(), 0.0F);
        matrices.scale((float) layout.scale(), (float) layout.scale(), 1.0F);
        ArmorSetPaint.sheet(context);
        renderTitle(context);
        renderList(context, x, y);
        if (model.picking() != null) {
            renderPicker(context, model.picking(), x, y, delta);
        } else {
            renderEditor(context, x, y, delta);
        }
        renderFooter(context, x, y);
        if (!tip.isEmpty() && drag == Drag.NONE) {
            renderTooltip(context, tip, (int) Math.floor(x), (int) Math.floor(y));
        }
        matrices.pop();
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
            Identifier id = model.piece(index, piece);
            ArmorSetPaint.mini(context, cell, id != null);
            if (id == null) {
                continue;
            }
            ItemStack stack = stackFor(id);
            if (!stack.isEmpty()) {
                MatrixStack matrices = context.getMatrices();
                matrices.push();
                matrices.translate(cell.x(), cell.y(), 0.0F);
                matrices.scale(MINI_SCALE, MINI_SCALE, 1.0F);
                context.drawItem(stack, 0, 0);
                matrices.pop();
            }
            if (hovered && cell.contains(x, y)) {
                tip = itemLines(id, stack);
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
            renderPlace(context, piece, piece == hovered, x, y);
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

    private void renderPlace(DrawContext context, ArmorPiece piece, boolean hovered, double x, double y) {
        Rect row = placeRow(piece);
        ArmorSetPaint.placeRow(context, row, hovered);
        Text label = Text.translatable(KEY + "place." + piece.id());
        text(context, fit(label, PLACE_LABEL_W - 8), row.x() + PLACE_LABEL_DX, row.y() + (row.h() - 8) / 2,
                hovered ? TEXT_HI : MUTED);
        Rect well = placeWell(piece);
        ArmorSetPaint.well(context, well, hovered);
        Identifier id = model.selectedPiece(piece);
        int tx = placeTextX(piece);
        int room = placeTextRight(piece) - tx;
        int line1 = row.y() + PLACE_LINE1_Y;
        int line2 = row.y() + PLACE_LINE2_Y;
        if (id == null) {
            ArmorSetPaint.socket(context, well.x() + 2, well.y() + 2);
            text(context, fit(Text.translatable(KEY + "place.none"), room), tx, line1, MUTED);
            text(context, fit(Text.translatable(KEY + "place.none.hint"), room), tx, line2, FAINT);
            return;
        }
        ItemStack stack = stackFor(id);
        if (stack.isEmpty()) {
            ArmorSetPaint.unknown(context, well.x() + 2, well.y() + 2);
            text(context, fit(Text.translatable(KEY + "place.unknown"), room), tx, line1, WARN);
            text(context, fit(Text.literal(id.toString()), room), tx, line2, FAINT);
            return;
        }
        context.drawItem(stack, well.x() + 2, well.y() + 2);
        text(context, fit(stack.getName(), room), tx, line1, TEXT);
        Text stats = stats(stack);
        int used = 0;
        if (stats != null) {
            used = text(context, fit(stats, room), tx, line2, MUTED) + 8;
        }
        // The id follows the stats when at least a readable part of it fits. / 至少能读出一部分时，id 接在数值之后。
        if (room - used >= 40) {
            text(context, fit(Text.literal(id.toString()), room - used), tx + used, line2, FAINT);
        }
        if (well.contains(x, y)) {
            tip = itemLines(id, stack);
        }
    }

    // ---- picker / 选择器 ----

    private void renderPicker(DrawContext context, ArmorPiece piece, double x, double y, float delta) {
        Rect back = backRect();
        ButtonState backState = back.contains(x, y) ? ButtonState.HOT : ButtonState.ON;
        ArmorSetPaint.button(context, back, backState, Tone.PLAIN);
        Text backLabel = Text.translatable(KEY + "picker.back");
        int backColor = ArmorSetPaint.buttonTextColor(backState, Tone.PLAIN);
        int content = 7 + textRenderer.getWidth(backLabel);
        int bx = back.x() + (back.w() - content + 1) / 2;
        ArmorSetPaint.backArrow(context, bx, back.y() + 3, backColor);
        text(context, backLabel, bx + 7, back.y() + BUTTON_TEXT_Y, backColor);

        Rect search = searchBox();
        int titleX = back.right() + 6;
        Text title = Text.translatable(KEY + "picker.title", Text.translatable(KEY + "place." + piece.id()));
        text(context, fit(title, search.x() - 6 - titleX), titleX, NAME_LABEL_Y, TEXT_HI);
        boolean focused = searchField != null && getFocused() == searchField;
        ArmorSetPaint.box(context, search, focused, false, search.contains(x, y));
        ArmorSetPaint.lens(context, search.right() - 9, search.y() + 4, focused ? CYAN : LINE_DIM);
        if (searchField != null) {
            searchField.render(context, (int) Math.floor(x), (int) Math.floor(y), delta);
            if (searchField.getText().isEmpty()) {
                // Inset while focused so the caret does not sit on the first glyph. / 聚焦时右移，避免光标压住首字。
                int inset = focused ? 2 : 0;
                text(context, fit(Text.translatable(KEY + "picker.search"), searchField.getWidth() - inset),
                        searchField.getX() + inset, searchField.getY(), FAINT);
            }
        }

        Identifier current = model.selectedPiece(piece);
        List<Candidate> shown = filtered();
        Text count = shown.isEmpty() && !model.search().isBlank()
                ? Text.translatable(KEY + "picker.no_match")
                : Text.translatable(KEY + "picker.count", shown.size());
        int countWidth = textRenderer.getWidth(count);
        text(context, count, PANE_RIGHT - countWidth, PICKER_INFO_Y,
                shown.isEmpty() && !model.search().isBlank() ? WARN : FAINT);
        Text now = current == null ? Text.translatable(KEY + "picker.none")
                : stackFor(current).isEmpty() ? Text.literal(current.toString()) : stackFor(current).getName();
        text(context, fit(Text.translatable(KEY + "picker.current", now), PANE_RIGHT - countWidth - 8 - PANE_X),
                PANE_X, PICKER_INFO_Y, MUTED);
        ArmorSetPaint.rule(context, PLACE_X, PLACE_RIGHT, PANE_RULE_Y);

        int cells = 1 + shown.size();
        int scroll = model.gridScroll();
        Rect view = grid();
        int hovered = drag == Drag.NONE ? cellAt(x, y, scroll, cells) : -1;
        context.enableScissor(layout.screenLeft(view.x()), layout.screenTop(view.y()),
                layout.screenRight(view.right()), layout.screenBottom(view.bottom()));
        Rect currentCell = null;
        for (int index = 0; index < cells; index++) {
            Rect cell = cell(index, scroll);
            if (cell.bottom() <= view.y() || cell.y() >= view.bottom()) {
                continue;
            }
            Identifier id = index == 0 ? null : shown.get(index - 1).id();
            boolean isCurrent = index == 0 ? current == null : id.equals(current);
            ArmorSetPaint.cell(context, cell, index == hovered, isCurrent);
            if (index == 0) {
                ArmorSetPaint.none(context, cell.x() + 2, cell.y() + 2);
            } else {
                context.drawItem(stackFor(id), cell.x() + 2, cell.y() + 2);
            }
            if (isCurrent) {
                currentCell = cell;
            }
        }
        if (currentCell != null) {
            MatrixStack matrices = context.getMatrices();
            matrices.push();
            matrices.translate(0.0F, 0.0F, OVER_ITEM_Z);
            ArmorSetPaint.currentMark(context, currentCell);
            matrices.pop();
        }
        context.disableScissor();
        if (candidates(piece).isEmpty()) {
            centered(context, Text.translatable(KEY + "picker.no_candidates"), view.x(), view.right(),
                    view.y() + CELL_PITCH + 10, FAINT);
        }
        Rect rod = gridRod();
        int max = gridMaxScroll(cells);
        Rect thumb = thumb(rod, scroll, max);
        if (thumb != null) {
            ArmorSetPaint.scrollbar(context, rod, thumb, drag == Drag.GRID || rod.contains(x, y));
        }
        renderPickerInfo(context, hovered, shown);
    }

    /** The line under the grid: the hovered item, or how to use the picker. 网格下方一行：悬停的物品，或选择器用法。 */
    private void renderPickerInfo(DrawContext context, int hovered, List<Candidate> shown) {
        int room = PANE_RIGHT - PANE_X;
        if (hovered < 0) {
            text(context, fit(Text.translatable(KEY + "picker.hint"), room), PANE_X, PICKER_HINT_Y, FAINT);
            return;
        }
        if (hovered == 0) {
            int used = text(context, Text.translatable(KEY + "picker.none"), PANE_X, PICKER_HINT_Y, TEXT) + 6;
            text(context, fit(Text.translatable(KEY + "picker.none.hint"), room - used), PANE_X + used,
                    PICKER_HINT_Y, FAINT);
            tip = List.of(new Line(Text.translatable(KEY + "picker.none"), TEXT),
                    new Line(Text.translatable(KEY + "picker.none.hint"), FAINT));
            return;
        }
        Identifier id = shown.get(hovered - 1).id();
        ItemStack stack = stackFor(id);
        Text stats = stats(stack);
        int statsWidth = stats == null ? 0 : textRenderer.getWidth(stats);
        if (stats != null) {
            text(context, stats, PANE_RIGHT - statsWidth, PICKER_HINT_Y, MUTED);
        }
        int left = room - (stats == null ? 0 : statsWidth + 8);
        int used = text(context, fit(stack.getName(), left), PANE_X, PICKER_HINT_Y, TEXT) + 6;
        if (left - used >= 30) {
            text(context, fit(Text.literal(id.toString()), left - used), PANE_X + used, PICKER_HINT_Y, FAINT);
        }
        tip = itemLines(id, stack);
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
