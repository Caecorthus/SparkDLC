package dev.caecorthus.sparkdlc.client.gamemode.teamfight.refit;

import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.RefitCode;
import dev.caecorthus.sparkdlc.gamemode.teamfight.net.RefitApplyC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.caecorthus.sparkdlc.client.gamemode.teamfight.ui.TeamFightPalette.*;

/**
 * Refit presets and refit codes in TACZ's refit screen (owner 2026-12-09: "在 TaCZ 改枪的中间顶部可以建立方案", and
 * share a refit as a code). While the gun in hand is the preview gun of a team fight refit, a "Refit presets" button
 * sits at the top centre of the screen and opens a panel under it: a name field to save the current refit as a
 * preset ({@link RefitPresetStore}), the presets of this place (primary or secondary: the current gun's first, then
 * the other guns', each applied by a click, its code copied or itself deleted from its row), a field to import a
 * refit code, and a button that copies the code of the refit on the gun now. Applying sends
 * {@link RefitApplyC2SPayload}; a code is read here against the catalog the server sent ({@link RefitCode}), and only
 * the gun and attachments travel.
 *
 * <p>The panel is an overlay, not a widget of TACZ's screen: it is drawn after the whole screen
 * ({@link ScreenEvents#afterRender}, above TACZ's property diagrams and items), takes its clicks, scrolls and key
 * presses before the screen sees them (Fabric's {@code allow…} events) and lets every other input through, so TACZ's
 * widgets and layout are untouched. A focused text field is made the screen's focused element, which is how typed
 * characters reach it; while one is focused, TACZ's refit key does not close the screen
 * ({@code TaczGunInputHandlerMixin}, {@link #isTyping}). The button keeps clear of TACZ's top bar where the screen is
 * wide enough ({@link #TACZ_LEFT_EDGE}, {@link #TACZ_SLOTS_SPAN}) and drops just below it otherwise. Open state,
 * scroll and field text survive TACZ's rebuilds and a resize. Client thread.</p>
 *
 * TACZ 改枪界面中的改枪方案与改枪码（所有者 2026-12-09：「在 TaCZ 改枪的中间顶部可以建立方案」，并以改枪码分享改装）。手持团队战改装的
 * 预览枪时，界面顶部中间有一个“改枪方案”按钮，点开后在其下方展开面板：用名称输入框把当前改装存为方案（{@link RefitPresetStore}）；
 * 本位置（主武器或副武器）的方案列表（当前这把枪的在前，其他枪的在后；点一行即应用，行内可复制其改枪码或删除）；导入改枪码的输入框；
 * 以及复制当前枪上改装的改枪码的按钮。应用即发送 {@link RefitApplyC2SPayload}；改枪码在这里依据服务端发来的目录解读（{@link RefitCode}），
 * 传输的只有枪与配件。
 *
 * <p>面板是叠加层，而不是 TACZ 界面里的控件：它在整个界面之后绘制（{@link ScreenEvents#afterRender}，位于 TACZ 的属性图与物品之上），
 * 在界面之前接收自己的点击、滚动与按键（Fabric 的 {@code allow…} 事件），其余输入一律放行，因此 TACZ 的控件与布局保持不变。获得焦点的
 * 输入框会被设为界面的焦点元素，键入的字符由此到达它；输入框有焦点时，TACZ 的改枪键不会关闭界面（{@code TaczGunInputHandlerMixin}，
 * {@link #isTyping}）。界面足够宽时按钮避开 TACZ 的顶栏（{@link #TACZ_LEFT_EDGE}、{@link #TACZ_SLOTS_SPAN}），否则移到顶栏正下方。
 * 展开状态、滚动位置与输入框文字在 TACZ 重建界面及窗口缩放后保留。客户端线程。</p>
 */
public final class RefitPresetPanel {
    private static final String KEY = "gui.sparkdlc.team_fight.refit_preset.";
    private static final String SLOT_KEY = "gui.sparkdlc.team_fight.loadout.slot.";

    // TACZ's top bar: its property-diagram button spans x 11..299, its six slot buttons the last 120 px before
    // width - 12. / TACZ 的顶栏：属性图按钮占 x 11..299，六个槽位按钮占 width - 12 之前的 120 像素。
    private static final int TACZ_LEFT_EDGE = 302;
    private static final int TACZ_SLOTS_SPAN = 124;
    private static final int TOP_Y = 11;
    private static final int BELOW_BAR_Y = 31;

    private static final int TOGGLE_H = 15;
    private static final int PANEL_MAX_W = 236;
    private static final int MARGIN = 8;
    private static final int PAD = 5;
    private static final int LINE_H = 14;
    private static final int GAP = 4;
    private static final int ROW_H = 14;
    private static final int MAX_ROWS = 8;
    private static final int BUTTON_W = 44;
    private static final int ROW_BUTTON_W = 14;
    private static final int STATUS_H = 11;
    private static final int FIELD_MAX_CODE = 64;
    // Above TACZ's items (rendered around z 150) and tooltips (z 400). / 高于 TACZ 的物品（约 z 150）与提示框（z 400）。
    private static final float Z = 500;

    private static final long STATUS_MS = 4500;
    private static final long CONFIRM_MS = 3000;

    private static boolean expanded;
    private static int scroll;
    private static String nameText = "";
    private static String codeText = "";
    private static @Nullable TextFieldWidget nameField;
    private static @Nullable TextFieldWidget codeField;
    private static @Nullable Text status;
    private static int statusColor = TEXT;
    private static long statusUntil;
    private static @Nullable RefitPresetStore.Preset pendingDelete;
    private static long pendingDeleteUntil;
    private static final Map<Identifier, Text> GUN_NAMES = new HashMap<>();

    private RefitPresetPanel() {
    }

    /** The gun in hand as this panel sees it. / 本面板眼中的手持枪。 */
    private record Current(GunCatalog catalog, GunChoice choice, boolean secondary) {
    }

    private record Rect(int x, int y, int w, int h) {
        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private record Layout(Rect toggle, Rect panel, Rect name, Rect save, Rect list, int rows, Rect code, Rect paste,
                          Rect copy, int statusY) {
        Rect row(int index) {
            return new Rect(list.x(), list.y() + index * ROW_H, list.w(), ROW_H);
        }
    }

    /**
     * Attaches the panel to every TACZ refit screen; called once from {@code TeamFightRefitClient.register}.
     * 把面板挂到每个 TACZ 改枪界面上；由 {@code TeamFightRefitClient.register} 调用一次。
     */
    static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (TaczRefitScreen.isShown(screen)) {
                attach(screen);
            }
        });
    }

    /**
     * Whether a text field of the panel has the keyboard in the open refit screen: TACZ's refit key must then type,
     * not close the screen.
     * 面板的输入框是否在打开的改枪界面中占有键盘：此时 TACZ 的改枪键应当用于输入，而不是关闭界面。
     */
    public static boolean isTyping() {
        return TaczRefitScreen.isShown(MinecraftClient.getInstance().currentScreen) && focusedField() != null;
    }

    /** Forgets everything; on disconnect. / 忘掉一切；断开连接时调用。 */
    static void reset() {
        expanded = false;
        scroll = 0;
        nameText = "";
        codeText = "";
        nameField = null;
        codeField = null;
        status = null;
        pendingDelete = null;
        GUN_NAMES.clear();
    }

    private static void attach(Screen screen) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        // Fabric runs AFTER_INIT on every (re)initialisation of the screen and drops the old listeners first.
        // Fabric 在界面每次（重新）初始化时都会触发 AFTER_INIT，并先丢弃旧的监听器。
        nameField = field(font, RefitPresetStore.MAX_NAME_LENGTH, nameText, KEY + "name.hint", text -> nameText = text);
        codeField = field(font, FIELD_MAX_CODE, codeText, KEY + "code.hint", text -> codeText = text);
        ScreenEvents.afterRender(screen).register(RefitPresetPanel::render);
        ScreenMouseEvents.allowMouseClick(screen).register(RefitPresetPanel::allowClick);
        ScreenMouseEvents.allowMouseScroll(screen).register(RefitPresetPanel::allowScroll);
        ScreenKeyboardEvents.allowKeyPress(screen).register(RefitPresetPanel::allowKey);
        ScreenEvents.remove(screen).register(removed -> {
            nameField = null;
            codeField = null;
            pendingDelete = null;
        });
    }

    private static TextFieldWidget field(TextRenderer font, int maxLength, String text, String hintKey,
                                         java.util.function.Consumer<String> onChange) {
        TextFieldWidget field = new TextFieldWidget(font, 0, 0, 10, LINE_H, Text.empty());
        field.setMaxLength(maxLength);
        field.setText(text);
        field.setPlaceholder(Text.translatable(hintKey).withColor(FAINT));
        field.setChangedListener(onChange);
        return field;
    }

    // ---- state ----

    private static @Nullable Current current() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return null;
        }
        ItemStack gun = player.getMainHandStack();
        if (!TaczGuns.isRefitPreview(gun)) {
            return null;
        }
        Identifier gunId = TaczGuns.gunIdOf(gun);
        GunCatalog catalog = TeamFightRefitClient.catalog();
        GunCatalog.GunEntry entry = gunId == null ? null : catalog.gun(gunId);
        if (entry == null) {
            return null;
        }
        // What the catalog grants only, as the loadout keeps it when the refit ends: a code copied from here always
        // reads back. / 只取目录准许的部分，与改装结束时配装保留的一致：从这里复制的改枪码总能读回。
        Map<GunSlot, Identifier> attachments = new EnumMap<>(GunSlot.class);
        TaczGuns.attachmentsOf(gun).forEach((name, id) -> {
            GunSlot slot = GunSlot.byName(name);
            if (slot != null && catalog.allows(entry, slot, id)) {
                attachments.put(slot, id);
            }
        });
        return new Current(catalog, new GunChoice(entry.id(), attachments), entry.secondary());
    }

    /**
     * The presets of the current place that this server's catalog has the gun of: the current gun's first, then the
     * rest, each group in saved order.
     * 当前位置、且本服务器目录中有其枪的方案：当前这把枪的在前，其余在后，各组内按保存顺序。
     */
    private static List<RefitPresetStore.Preset> rows(Current current) {
        List<RefitPresetStore.Preset> same = new ArrayList<>();
        List<RefitPresetStore.Preset> other = new ArrayList<>();
        for (RefitPresetStore.Preset preset : RefitPresetStore.all()) {
            GunCatalog.GunEntry entry = current.catalog().gun(preset.choice().gunId());
            if (entry == null || entry.secondary() != current.secondary()) {
                continue;
            }
            (entry.id().equals(current.choice().gunId()) ? same : other).add(preset);
        }
        same.addAll(other);
        return same;
    }

    private static @Nullable TextFieldWidget focusedField() {
        if (nameField != null && nameField.isFocused()) {
            return nameField;
        }
        if (codeField != null && codeField.isFocused()) {
            return codeField;
        }
        return null;
    }

    private static void focus(Screen screen, @Nullable TextFieldWidget field) {
        if (field == null) {
            if (focusedField() != null) {
                if (nameField != null) {
                    nameField.setFocused(false);
                }
                if (codeField != null) {
                    codeField.setFocused(false);
                }
                if (screen.getFocused() == nameField || screen.getFocused() == codeField) {
                    screen.setFocused(null);
                }
            }
            return;
        }
        // Typed characters go to the screen's focused element. / 键入的字符会交给界面的焦点元素。
        screen.setFocused(field);
        if (field != nameField && nameField != null) {
            nameField.setFocused(false);
        }
        if (field != codeField && codeField != null) {
            codeField.setFocused(false);
        }
    }

    private static Layout layout(int width, int height, TextRenderer font, int presetCount) {
        int toggleW = Math.max(64, font.getWidth(Text.translatable(KEY + "toggle")) + 22);
        int left = TACZ_LEFT_EDGE;
        int right = width - TACZ_SLOTS_SPAN;
        Rect toggle = right - left >= toggleW + 8
                ? new Rect((left + right - toggleW) / 2, TOP_Y, toggleW, TOGGLE_H)
                : new Rect((width - toggleW) / 2, BELOW_BAR_Y, toggleW, TOGGLE_H);

        int panelW = Math.min(PANEL_MAX_W, width - 2 * MARGIN);
        int panelX = Math.max(MARGIN, Math.min(toggle.x() + toggle.w() / 2 - panelW / 2, width - MARGIN - panelW));
        int top = toggle.y() + toggle.h() + 2;
        int innerX = panelX + PAD;
        int innerW = panelW - 2 * PAD;
        // name row, gap, list, gap, code row, gap, copy row, status. / 名称行、间隔、列表、间隔、改枪码行、间隔、复制行、状态行。
        int fixed = PAD + LINE_H + GAP + GAP + LINE_H + GAP + LINE_H + STATUS_H + PAD;
        int roomRows = Math.max(1, (height - MARGIN - top - fixed) / ROW_H);
        int rows = Math.max(1, Math.min(Math.min(MAX_ROWS, roomRows), presetCount));

        int y = top + PAD;
        Rect name = new Rect(innerX, y, innerW - BUTTON_W - GAP, LINE_H);
        Rect save = new Rect(innerX + innerW - BUTTON_W, y, BUTTON_W, LINE_H);
        y += LINE_H + GAP;
        Rect list = new Rect(innerX, y, innerW, rows * ROW_H);
        y += rows * ROW_H + GAP;
        Rect code = new Rect(innerX, y, innerW - BUTTON_W - GAP, LINE_H);
        Rect paste = new Rect(innerX + innerW - BUTTON_W, y, BUTTON_W, LINE_H);
        y += LINE_H + GAP;
        Rect copy = new Rect(innerX, y, innerW, LINE_H);
        y += LINE_H;
        int statusY = y + 2;
        y += STATUS_H + PAD;
        return new Layout(toggle, new Rect(panelX, top, panelW, y - top), name, save, list, rows, code, paste, copy,
                statusY);
    }

    // ---- drawing ----

    private static void render(Screen screen, DrawContext context, int mouseX, int mouseY, float delta) {
        Current current = current();
        if (current == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer font = client.textRenderer;
        List<RefitPresetStore.Preset> rows = rows(current);
        Layout layout = layout(screen.width, screen.height, font, rows.size());
        scroll = Math.max(0, Math.min(scroll, rows.size() - layout.rows()));

        context.getMatrices().push();
        context.getMatrices().translate(0, 0, Z);
        Rect toggle = layout.toggle();
        boolean toggleHot = toggle.contains(mouseX, mouseY);
        context.fill(toggle.x(), toggle.y(), toggle.x() + toggle.w(), toggle.y() + toggle.h(),
                expanded ? CHOSEN_FILL : toggleHot ? RAISED_HOT : RAISED);
        outline(context, toggle, expanded ? ACCENT : LINE);
        Text toggleLabel = Text.translatable(KEY + "toggle").append(expanded ? " ▴" : " ▾");
        centered(context, font, toggleLabel, toggle, expanded || toggleHot ? TEXT_HI : TEXT);

        if (expanded) {
            drawPanel(context, font, layout, current, rows, mouseX, mouseY, delta);
        }
        context.getMatrices().pop();
    }

    private static void drawPanel(DrawContext context, TextRenderer font, Layout layout, Current current,
                                  List<RefitPresetStore.Preset> rows, int mouseX, int mouseY, float delta) {
        Rect panel = layout.panel();
        context.fill(panel.x(), panel.y(), panel.x() + panel.w(), panel.y() + panel.h(), BODY);
        outline(context, panel, LINE);

        place(nameField, layout.name());
        if (nameField != null) {
            nameField.render(context, mouseX, mouseY, delta);
        }
        button(context, font, layout.save(), Text.translatable(KEY + "save"), mouseX, mouseY, true);

        Rect list = layout.list();
        context.fill(list.x(), list.y(), list.x() + list.w(), list.y() + list.h(), BODY_DK);
        if (rows.isEmpty()) {
            context.drawText(font, Text.translatable(KEY + "empty"), list.x() + 4, list.y() + 3, FAINT, false);
        }
        long now = System.currentTimeMillis();
        int shown = Math.min(layout.rows(), rows.size() - scroll);
        for (int i = 0; i < shown; i++) {
            RefitPresetStore.Preset preset = rows.get(scroll + i);
            Rect row = layout.row(i);
            boolean hot = row.contains(mouseX, mouseY);
            boolean onGun = preset.choice().equals(current.choice());
            if (onGun) {
                context.fill(row.x(), row.y(), row.x() + row.w(), row.y() + row.h(), CHOSEN_FILL);
                context.fill(row.x(), row.y(), row.x() + 2, row.y() + row.h(), ACCENT);
            } else if (hot) {
                context.fill(row.x(), row.y(), row.x() + row.w(), row.y() + row.h(), HOVER);
            }
            Rect copy = rowCopy(row);
            Rect delete = rowDelete(row);
            int textX = row.x() + 5;
            int textW = copy.x() - 3 - textX;
            Text label = Text.literal(preset.name());
            if (!preset.choice().gunId().equals(current.choice().gunId())) {
                label = label.copy().append(Text.literal(" · ").withColor(FAINT))
                        .append(gunName(preset.choice().gunId()).copy().withColor(MUTED));
            }
            context.drawText(font, fit(font, label, textW), textX, row.y() + 3,
                    onGun || hot ? TEXT_HI : TEXT, false);
            if (hot) {
                smallButton(context, font, copy, Text.translatable(KEY + "row.copy"), mouseX, mouseY, TEXT);
                boolean confirming = preset.equals(pendingDelete) && now < pendingDeleteUntil;
                smallButton(context, font, delete, Text.literal(confirming ? "!" : "×"), mouseX, mouseY,
                        confirming ? ALERT : TEXT);
            }
        }
        if (rows.size() > layout.rows()) {
            // A scroll bar along the right edge of the list. / 列表右缘的滚动条。
            int barH = Math.max(6, list.h() * layout.rows() / rows.size());
            int barY = list.y() + (list.h() - barH) * scroll / Math.max(1, rows.size() - layout.rows());
            context.fill(list.x() + list.w() - 2, barY, list.x() + list.w(), barY + barH, MUTED);
        }

        place(codeField, layout.code());
        if (codeField != null) {
            codeField.render(context, mouseX, mouseY, delta);
        }
        button(context, font, layout.paste(), Text.translatable(KEY + "import"), mouseX, mouseY, false);
        button(context, font, layout.copy(), Text.translatable(KEY + "copy_current"), mouseX, mouseY, false);

        if (status != null && now < statusUntil) {
            context.drawText(font, fit(font, status, panel.w() - 2 * PAD), panel.x() + PAD, layout.statusY(),
                    statusColor, false);
        }
    }

    private static void place(@Nullable TextFieldWidget field, Rect rect) {
        if (field != null) {
            field.setX(rect.x());
            field.setY(rect.y());
            field.setWidth(rect.w());
            field.setHeight(rect.h());
        }
    }

    private static Rect rowDelete(Rect row) {
        return new Rect(row.x() + row.w() - ROW_BUTTON_W - 3, row.y() + 1, ROW_BUTTON_W, row.h() - 2);
    }

    private static Rect rowCopy(Rect row) {
        Rect delete = rowDelete(row);
        return new Rect(delete.x() - ROW_BUTTON_W - 2, delete.y(), ROW_BUTTON_W, delete.h());
    }

    private static void button(DrawContext context, TextRenderer font, Rect rect, Text label, int mouseX, int mouseY,
                               boolean primary) {
        boolean hot = rect.contains(mouseX, mouseY);
        int fill = primary ? (hot ? PRIMARY_HOT : PRIMARY) : (hot ? RAISED_HOT : RAISED);
        context.fill(rect.x(), rect.y(), rect.x() + rect.w(), rect.y() + rect.h(), fill);
        if (!primary) {
            outline(context, rect, LINE);
        }
        centered(context, font, label, rect, primary ? INK : hot ? TEXT_HI : TEXT);
    }

    private static void smallButton(DrawContext context, TextRenderer font, Rect rect, Text label, int mouseX,
                                    int mouseY, int color) {
        boolean hot = rect.contains(mouseX, mouseY);
        context.fill(rect.x(), rect.y(), rect.x() + rect.w(), rect.y() + rect.h(), hot ? RAISED_HOT : RAISED);
        centered(context, font, label, rect, hot ? TEXT_HI : color);
    }

    private static void outline(DrawContext context, Rect rect, int color) {
        context.drawBorder(rect.x(), rect.y(), rect.w(), rect.h(), color);
    }

    private static void centered(DrawContext context, TextRenderer font, Text text, Rect rect, int color) {
        OrderedText fitted = fit(font, text, rect.w() - 4);
        context.drawText(font, fitted, rect.x() + (rect.w() - font.getWidth(fitted)) / 2,
                rect.y() + (rect.h() - 8) / 2 + 1, color, false);
    }

    private static OrderedText fit(TextRenderer font, Text text, int width) {
        if (font.getWidth(text) <= width) {
            return text.asOrderedText();
        }
        StringVisitable trimmed = font.trimToWidth(text, Math.max(0, width - font.getWidth("…")));
        return Language.getInstance().reorder(StringVisitable.concat(trimmed, Text.literal("…")));
    }

    private static Text gunName(Identifier gunId) {
        return GUN_NAMES.computeIfAbsent(gunId, id -> {
            MinecraftClient client = MinecraftClient.getInstance();
            ItemStack stack = client.world == null ? ItemStack.EMPTY
                    : TaczGuns.gunStack(id, Map.of(), client.world.getRegistryManager());
            return stack.isEmpty() ? Text.literal(id.getPath()) : stack.getName();
        });
    }

    // ---- input ----

    private static boolean allowClick(Screen screen, double mouseX, double mouseY, int button) {
        Current current = current();
        if (current == null) {
            return true;
        }
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        List<RefitPresetStore.Preset> rows = rows(current);
        Layout layout = layout(screen.width, screen.height, font, rows.size());
        if (layout.toggle().contains(mouseX, mouseY)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                expanded = !expanded;
                focus(screen, null);
                clickSound();
            }
            return false;
        }
        if (!expanded || !layout.panel().contains(mouseX, mouseY)) {
            focus(screen, null);
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (nameField != null && layout.name().contains(mouseX, mouseY)) {
            focus(screen, nameField);
            nameField.mouseClicked(mouseX, mouseY, button);
            return false;
        }
        if (codeField != null && layout.code().contains(mouseX, mouseY)) {
            focus(screen, codeField);
            codeField.mouseClicked(mouseX, mouseY, button);
            return false;
        }
        focus(screen, null);
        if (layout.save().contains(mouseX, mouseY)) {
            clickSound();
            save(current);
        } else if (layout.paste().contains(mouseX, mouseY)) {
            clickSound();
            importCode(current);
        } else if (layout.copy().contains(mouseX, mouseY)) {
            clickSound();
            copyCode(current.choice());
        } else if (layout.list().contains(mouseX, mouseY)) {
            int index = (int) ((mouseY - layout.list().y()) / ROW_H);
            if (index >= 0 && index < layout.rows() && scroll + index < rows.size()) {
                RefitPresetStore.Preset preset = rows.get(scroll + index);
                Rect row = layout.row(index);
                clickSound();
                if (rowCopy(row).contains(mouseX, mouseY)) {
                    copyCode(granted(current.catalog(), preset.choice()));
                } else if (rowDelete(row).contains(mouseX, mouseY)) {
                    delete(preset);
                } else {
                    apply(current, preset);
                }
            }
        }
        return false;
    }

    private static boolean allowScroll(Screen screen, double mouseX, double mouseY, double horizontal,
                                       double vertical) {
        Current current = current();
        if (current == null || !expanded) {
            return true;
        }
        List<RefitPresetStore.Preset> rows = rows(current);
        Layout layout = layout(screen.width, screen.height, MinecraftClient.getInstance().textRenderer, rows.size());
        if (!layout.panel().contains(mouseX, mouseY)) {
            return true;
        }
        if (vertical != 0) {
            scroll = Math.max(0, Math.min(scroll - (int) Math.signum(vertical), rows.size() - layout.rows()));
        }
        return false;
    }

    private static boolean allowKey(Screen screen, int key, int scancode, int modifiers) {
        TextFieldWidget field = focusedField();
        if (field == null || current() == null) {
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            focus(screen, null);
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            Current current = current();
            if (field == nameField) {
                save(current);
            } else {
                importCode(current);
            }
        } else {
            field.keyPressed(key, scancode, modifiers);
        }
        // Everything typed is the field's: nothing reaches the screen, so no key closes it or turns a page.
        // 键入的一切都归输入框：不交给界面，因此没有按键会关闭界面或翻页。
        return false;
    }

    // ---- actions ----

    private static void save(Current current) {
        String name = RefitPresetStore.clampName(nameText);
        if (name.isEmpty()) {
            // The first "Preset N" this gun has no preset of, so an unnamed save never replaces one.
            // 取这把枪尚未使用的第一个“方案 N”，因此不起名的保存永远不会替换已有方案。
            java.util.Set<String> taken = new java.util.HashSet<>();
            for (RefitPresetStore.Preset preset : RefitPresetStore.all()) {
                if (preset.choice().gunId().equals(current.choice().gunId())) {
                    taken.add(preset.name());
                }
            }
            int number = 1;
            do {
                name = RefitPresetStore.clampName(Text.translatable(KEY + "default_name", number++).getString());
            } while (taken.contains(name));
        }
        switch (RefitPresetStore.save(name, current.choice())) {
            case ADDED -> tell(Text.translatable(KEY + "saved", name), READY);
            case REPLACED -> tell(Text.translatable(KEY + "replaced", name), READY);
            case FULL -> tell(Text.translatable(KEY + "full", RefitPresetStore.MAX_PRESETS), ALERT);
        }
        if (nameField != null) {
            nameField.setText("");
        }
    }

    private static void apply(Current current, RefitPresetStore.Preset preset) {
        GunCatalog.GunEntry entry = current.catalog().gun(preset.choice().gunId());
        if (entry == null || !send(preset.choice())) {
            return;
        }
        int missing = 0;
        for (Map.Entry<GunSlot, Identifier> attachment : preset.choice().attachments().entrySet()) {
            if (!current.catalog().allows(entry, attachment.getKey(), attachment.getValue())) {
                missing++;
            }
        }
        if (missing == 0) {
            tell(Text.translatable(KEY + "applied", preset.name()), READY);
        } else {
            tell(Text.translatable(KEY + "applied_partial", preset.name(), missing), WARN);
        }
    }

    private static void importCode(Current current) {
        if (codeText.isBlank()) {
            tell(Text.translatable(KEY + "code.empty"), WARN);
            return;
        }
        switch (RefitCode.decode(codeText, current.catalog())) {
            case RefitCode.Outcome.Decoded decoded -> {
                GunCatalog.GunEntry entry = current.catalog().gun(decoded.choice().gunId());
                if (entry == null) {
                    return;
                }
                if (entry.secondary() != current.secondary()) {
                    tell(Text.translatable(KEY + (entry.secondary() ? "code.wrong_place.secondary"
                            : "code.wrong_place.primary")), ALERT);
                } else if (send(decoded.choice())) {
                    tell(Text.translatable(KEY + "code.imported", gunName(entry.id())), READY);
                }
            }
            case RefitCode.Outcome.Failure failure -> tell(failureText(failure), ALERT);
        }
    }

    private static Text failureText(RefitCode.Outcome.Failure failure) {
        return switch (failure.reason()) {
            case MALFORMED -> Text.translatable(KEY + "code.malformed");
            case UNKNOWN_VERSION -> Text.translatable(KEY + "code.unknown_version");
            case UNKNOWN_GUN -> Text.translatable(KEY + "code.unknown_gun");
            case UNKNOWN_ATTACHMENT -> Text.translatable(KEY + "code.unknown_attachment",
                    failure.slot() == null ? Text.empty() : Text.translatable(SLOT_KEY + failure.slot().id()));
            case AMBIGUOUS -> Text.translatable(KEY + "code.ambiguous");
        };
    }

    /**
     * {@code choice} with only what {@code catalog} grants: a preset saved on another server may hold attachments
     * this one does not offer, and a code naming them would not read back here.
     * 只保留 {@code catalog} 准许部分的 {@code choice}：在别的服务器保存的方案可能含有本服务器不提供的配件，写进改枪码就无法在这里读回。
     */
    private static GunChoice granted(GunCatalog catalog, GunChoice choice) {
        GunCatalog.GunEntry entry = catalog.gun(choice.gunId());
        if (entry == null) {
            return choice;
        }
        Map<GunSlot, Identifier> kept = new EnumMap<>(GunSlot.class);
        choice.attachments().forEach((slot, id) -> {
            if (catalog.allows(entry, slot, id)) {
                kept.put(slot, id);
            }
        });
        return new GunChoice(choice.gunId(), kept);
    }

    private static void copyCode(GunChoice choice) {
        String code = RefitCode.encode(choice);
        MinecraftClient.getInstance().keyboard.setClipboard(code);
        tell(Text.translatable(KEY + "copied", code), READY);
    }

    private static void delete(RefitPresetStore.Preset preset) {
        long now = System.currentTimeMillis();
        if (preset.equals(pendingDelete) && now < pendingDeleteUntil) {
            pendingDelete = null;
            RefitPresetStore.remove(preset);
            tell(Text.translatable(KEY + "deleted", preset.name()), TEXT);
        } else {
            pendingDelete = preset;
            pendingDeleteUntil = now + CONFIRM_MS;
            tell(Text.translatable(KEY + "delete_confirm", preset.name()), WARN);
        }
    }

    private static boolean send(GunChoice choice) {
        if (!ClientPlayNetworking.canSend(RefitApplyC2SPayload.ID)) {
            tell(Text.translatable(KEY + "unavailable"), ALERT);
            return false;
        }
        ClientPlayNetworking.send(new RefitApplyC2SPayload(choice));
        return true;
    }

    private static void tell(Text text, int color) {
        status = text;
        statusColor = color;
        statusUntil = System.currentTimeMillis() + STATUS_MS;
    }

    private static void clickSound() {
        MinecraftClient.getInstance().getSoundManager()
                .play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
