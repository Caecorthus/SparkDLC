package dev.caecorthus.sparkdlc.client.hotbar;

import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.caecorthus.sparkdlc.client.guidebook.ui.ExpressPalette;
import dev.caecorthus.sparkdlc.client.settings.screen.SettingsFlatButton;
import dev.caecorthus.sparkdlc.config.SparkDlcClientConfig;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Language;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * Where the player chooses which hotbar slot each wheel position picks (owner 2026-12-07: "进入轮盘 UI，然后让他们自己
 * 绑定对应的快捷格"). The editing wheel always shows all nine positions; under it sits the hotbar, slot by slot, and an
 * "empty" cell. Click a position (or move with the arrow keys), then click a hotbar slot or press its hotbar key; a key
 * also moves on to the next position, so "1 3 5" fills three in a row. Right click, Delete or the empty cell clears a
 * position: it is left off the wheel in play, whose remaining segments grow. A slot already at another position swaps
 * with it ({@link HotbarWheelBindings#bind}). Changes apply at once and are written when the screen closes; the settings
 * row that opens this screen takes them into its Undo. Reached from Settings, General, Controls. A
 * {@link GameOptionsScreen}, like the settings screen, so the role sessions that close gameplay screens leave it open.
 * 玩家在此选择轮盘每个位置对应哪个快捷栏槽位（所有者 2026-12-07：“进入轮盘 UI，然后让他们自己绑定对应的快捷格”）。编辑用的
 * 轮盘始终显示全部九个位置；下方是逐格的快捷栏和一个“空”格。点一个位置（或用方向键移动），再点一个快捷栏格子或按它的数字键；
 * 按键还会跳到下一个位置，所以依次按“1 3 5”就能连续填三格。右键、Delete 或“空”格会清空一个位置：游戏中的轮盘不再显示它，
 * 剩下的格随之变大。已在其他位置的槽位会与之互换（HotbarWheelBindings#bind）。改动立即生效，关闭界面时写盘；打开本界面的设置行
 * 会把它们纳入撤销。入口在 设置 → 常规 → 操作。与设置界面一样继承 GameOptionsScreen，因此各职业那些会关闭游戏界面的流程会让它
 * 保持打开。
 */
public final class HotbarWheelEditScreen extends GameOptionsScreen {
    private static final Text TITLE = Text.translatable("screen.sparkdlc.hotbar_wheel.title");
    private static final Text HINT = Text.translatable("screen.sparkdlc.hotbar_wheel.hint");
    private static final Text EMPTY = Text.translatable("screen.sparkdlc.hotbar_wheel.none");
    private static final String SLOT_KEY = "screen.sparkdlc.hotbar_wheel.slot";
    private static final int POSITIONS = PlayerInventory.getHotbarSize();
    private static final int MARGIN = 8;
    private static final int TITLE_Y = 6;
    private static final int LINE_HEIGHT = 10;
    private static final int HINT_MAX_WIDTH = 320;
    private static final int MAX_OUTER = 92;
    private static final int MIN_OUTER = 40;
    private static final int CELL = 20;
    private static final int CELL_GAP = 2;
    /** Extra room before the "empty" cell, apart from the hotbar. “空”格前多留的距离，与快捷栏分开。 */
    private static final int EMPTY_GAP = 6;
    private static final int CELL_LABEL_HEIGHT = 11;
    private static final int FOOTER_HEIGHT = 20;
    private static final int NONE = -1;

    private int[] slots;
    private int selected;
    private boolean unsaved;
    private List<OrderedText> hintLines = List.of();
    private float centreX;
    private float centreY;
    private int outer;
    private int inner;
    private int cellsLeft;
    private int cellsTop;
    /** The "empty" cell, as wide as its word needs. “空”格，宽度随文字而定。 */
    private int emptyCellWidth = CELL;
    /** The hotbar key held down, whose repeats are ignored. 按住的数字键，其连发被忽略。 */
    private int heldKey = GLFW.GLFW_KEY_UNKNOWN;
    @Nullable
    private SettingsFlatButton resetButton;

    public HotbarWheelEditScreen(@Nullable Screen parent) {
        super(parent, MinecraftClient.getInstance().options, TITLE);
        this.slots = SparkDlcClientSettings.hotbarWheelSlots();
    }

    /** Everything is laid out by {@link #init()}. 全部由 init() 排布。 */
    @Override
    protected void addOptions() {
    }

    @Override
    protected void init() {
        hintLines = this.textRenderer.wrapLines(HINT, Math.min(HINT_MAX_WIDTH, this.width - 2 * MARGIN));
        int footerY = this.height - MARGIN - FOOTER_HEIGHT;
        cellsTop = footerY - 6 - CELL_LABEL_HEIGHT - CELL;
        int wheelTop = TITLE_Y + LINE_HEIGHT + 2 + hintLines.size() * LINE_HEIGHT + 4;
        int wheelBottom = cellsTop - 6;
        outer = Math.max(MIN_OUTER, Math.min(MAX_OUTER,
                Math.min((wheelBottom - wheelTop) / 2, this.width / 2 - MARGIN)));
        inner = HotbarWheelRing.innerRadius(outer);
        centreX = this.width / 2.0f;
        centreY = wheelTop + Math.max(outer, (wheelBottom - wheelTop) / 2.0f);
        emptyCellWidth = Math.max(CELL, this.textRenderer.getWidth(EMPTY) + 6);
        int cellsWidth = POSITIONS * CELL + emptyCellWidth + POSITIONS * CELL_GAP + EMPTY_GAP;
        cellsLeft = (this.width - cellsWidth) / 2;

        resetButton = new SettingsFlatButton(Text.translatable("screen.sparkdlc.hotbar_wheel.reset"),
                button -> apply(SparkDlcClientConfig.defaultHotbarWheelSlots()));
        resetButton.active = !HotbarWheelBindings.isDefault(slots);
        SettingsFlatButton done = new SettingsFlatButton(ScreenTexts.DONE, button -> this.close());
        int buttonsWidth = resetButton.getWidth() + 4 + done.getWidth();
        int x = (this.width - buttonsWidth) / 2;
        resetButton.setPosition(x, footerY);
        done.setPosition(x + resetButton.getWidth() + 4, footerY);
        this.addDrawableChild(resetButton);
        this.addDrawableChild(done);
    }

    /** Resizing lays everything out again; the choices are kept. 缩放窗口时重新排布，保留已做的选择。 */
    @Override
    protected void initTabNavigation() {
        this.clearAndInit();
    }

    /**
     * Nothing is focused at first, so the Enter that opened this screen from the settings (or its key repeat) never
     * lands on "Reset"; Tab reaches the buttons.
     * 一开始不聚焦任何控件，从设置界面打开本界面的回车（或其连发）不会落到「恢复默认」上；按 Tab 可到达按钮。
     */
    @Override
    protected void setInitialFocus() {
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button > GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            // A hotbar key bound to a side button binds like a keyboard one. 绑定到侧键的数字键与键盘数字键一样可用于绑定。
            int slot = hotbarKeyFor(key -> key.matchesMouse(button));
            if (slot != NONE) {
                bindAndMoveOn(slot);
                return true;
            }
        }
        int position = positionAt(mouseX, mouseY);
        if (position != NONE) {
            selected = position;
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                bind(position, HotbarWheelBindings.EMPTY);
            } else {
                click();
            }
            return true;
        }
        int cell = cellAt(mouseX, mouseY);
        if (cell != NONE && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            bind(selected, cell == POSITIONS ? HotbarWheelBindings.EMPTY : cell);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        int slot = hotbarKeyFor(key -> key.matchesKey(keyCode, scanCode));
        if (slot != NONE) {
            // Key repeats are dropped: a held key would otherwise walk its slot round the wheel by swapping.
            // 忽略按键连发：否则按住的数字键会通过互换让它的槽位绕着轮盘一路走下去。
            if (keyCode != heldKey) {
                heldKey = keyCode;
                bindAndMoveOn(slot);
            }
            return true;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_BACKSPACE -> {
                bind(selected, HotbarWheelBindings.EMPTY);
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                selected = Math.floorMod(selected - 1, POSITIONS);
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                selected = (selected + 1) % POSITIONS;
                return true;
            }
            default -> {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
        }
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == heldKey) {
            heldKey = GLFW.GLFW_KEY_UNKNOWN;
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    /** The hotbar slot whose key {@code matches}, or {@link #NONE}. 与输入匹配的数字键对应的槽位，或 NONE。 */
    private int hotbarKeyFor(Predicate<KeyBinding> matches) {
        KeyBinding[] hotbarKeys = this.client.options.hotbarKeys;
        for (int slot = 0; slot < Math.min(POSITIONS, hotbarKeys.length); slot++) {
            if (matches.test(hotbarKeys[slot])) {
                return slot;
            }
        }
        return NONE;
    }

    /** A hotbar key: binds the selected position, then selects the next. 数字键：绑定选中的位置，然后选中下一个。 */
    private void bindAndMoveOn(int slot) {
        bind(selected, slot);
        selected = (selected + 1) % POSITIONS;
    }

    private void bind(int position, int slot) {
        click();
        apply(HotbarWheelBindings.bind(slots, position, slot));
    }

    /** Puts a new set of positions into effect at once; written when the screen closes. 立即生效，关闭界面时写盘。 */
    private void apply(int[] next) {
        if (Arrays.equals(next, slots)) {
            return;
        }
        SparkDlcClientSettings.setHotbarWheelSlots(next);
        slots = SparkDlcClientSettings.hotbarWheelSlots();
        unsaved = true;
    }

    private void click() {
        this.client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    /** The position under the mouse, or {@link #NONE} off the ring. 鼠标下的位置，不在圆环上时为 NONE。 */
    private int positionAt(double mouseX, double mouseY) {
        double dx = mouseX - centreX;
        double dy = mouseY - centreY;
        double distance = Math.sqrt(dx * dx + dy * dy);
        if (distance < inner - 3 || distance > outer + 2) {
            return NONE;
        }
        return HotbarWheelSession.segmentAt(HotbarWheelSession.clockwiseAngle(dx, dy), POSITIONS);
    }

    /** The cell under the mouse: a hotbar slot, {@code POSITIONS} for "empty", or {@link #NONE}. 鼠标下的格子。 */
    private int cellAt(double mouseX, double mouseY) {
        if (mouseY < cellsTop || mouseY >= cellsTop + CELL) {
            return NONE;
        }
        for (int cell = 0; cell <= POSITIONS; cell++) {
            int x = cellX(cell);
            if (mouseX >= x && mouseX < x + cellWidth(cell)) {
                return cell;
            }
        }
        return NONE;
    }

    private int cellX(int cell) {
        return cellsLeft + cell * (CELL + CELL_GAP) + (cell == POSITIONS ? EMPTY_GAP : 0);
    }

    private int cellWidth(int cell) {
        return cell == POSITIONS ? emptyCellWidth : CELL;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (resetButton != null) {
            resetButton.active = !HotbarWheelBindings.isDefault(slots);
        }
        super.render(context, mouseX, mouseY, delta);
        TextRenderer font = this.textRenderer;
        context.drawCenteredTextWithShadow(font, TITLE, this.width / 2, TITLE_Y, ExpressPalette.TITLE);
        int lineY = TITLE_Y + LINE_HEIGHT + 2;
        for (OrderedText line : hintLines) {
            context.drawCenteredTextWithShadow(font, line, this.width / 2, lineY, ExpressPalette.MUTED);
            lineY += LINE_HEIGHT;
        }
        PlayerEntity player = this.client.player;
        renderWheel(context, font, player, positionAt(mouseX, mouseY));
        renderCells(context, font, player, cellAt(mouseX, mouseY));
    }

    private void renderWheel(DrawContext context, TextRenderer font, @Nullable PlayerEntity player, int hovered) {
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        VertexConsumer buffer = context.getVertexConsumers().getBuffer(RenderLayer.getGui());
        for (int position = 0; position < POSITIONS; position++) {
            boolean isSelected = position == selected;
            boolean isHovered = position == hovered;
            boolean empty = slots[position] == HotbarWheelBindings.EMPTY;
            int fill = isSelected ? HotbarWheelRing.FILL_HOVER : isHovered ? HotbarWheelRing.FILL_IN_HAND
                    : empty ? HotbarWheelRing.FILL_EMPTY : HotbarWheelRing.FILL;
            int rim = isSelected ? HotbarWheelRing.RIM_HOVER : isHovered ? HotbarWheelRing.RIM_IN_HAND
                    : HotbarWheelRing.RIM;
            HotbarWheelRing.segment(buffer, matrix, centreX, centreY, inner, outer, position, POSITIONS, fill, rim,
                    isSelected || isHovered ? 2.0f : 1.0f);
        }
        HotbarWheelRing.hub(buffer, matrix, centreX, centreY, inner);
        context.draw();

        float itemRadius = HotbarWheelRing.itemRadius(inner, outer);
        float keyRadius = HotbarWheelRing.keyRadius(outer);
        float step = HotbarWheelRing.FULL_TURN / POSITIONS;
        for (int position = 0; position < POSITIONS; position++) {
            float sin = (float) Math.sin(position * step);
            float cos = (float) Math.cos(position * step);
            int slot = slots[position];
            boolean bright = position == selected || position == hovered;
            if (slot == HotbarWheelBindings.EMPTY) {
                drawCentred(context, font, EMPTY, centreX + itemRadius * sin, centreY - itemRadius * cos,
                        HotbarWheelRing.EMPTY_TEXT);
                continue;
            }
            ItemStack stack = stackIn(player, slot);
            Text label = keyLabel(slot);
            if (stack.isEmpty()) {
                // No item to show (or no world): the key itself, in the middle of the segment. 没有物品（或不在世界中）：
                // 把数字键本身画在格的中间。
                drawCentred(context, font, label, centreX + itemRadius * sin, centreY - itemRadius * cos,
                        bright ? HotbarWheelRing.KEY_TEXT_HOVER : HotbarWheelRing.NAME_TEXT);
            } else {
                HotbarWheelRing.drawItem(context, font, stack, centreX + itemRadius * sin,
                        centreY - itemRadius * cos, 1.0f);
                drawCentred(context, font, label, centreX + keyRadius * sin, centreY - keyRadius * cos,
                        bright ? HotbarWheelRing.KEY_TEXT_HOVER : HotbarWheelRing.KEY_TEXT);
            }
        }

        // The hub names what the selected position picks. 中心写出选中位置所选的内容。
        int slot = slots[selected];
        int width = Math.max(24, inner * 2 - 10);
        if (slot == HotbarWheelBindings.EMPTY) {
            HotbarWheelRing.drawCentredLines(context, font, EMPTY, centreX, centreY, width,
                    HotbarWheelRing.EMPTY_TEXT);
            return;
        }
        Text slotName = Text.translatable(SLOT_KEY, slot + 1);
        ItemStack stack = stackIn(player, slot);
        if (stack.isEmpty()) {
            HotbarWheelRing.drawCentredLines(context, font, slotName, centreX, centreY, width,
                    HotbarWheelRing.NAME_TEXT);
            return;
        }
        drawCentred(context, font, slotName, centreX, centreY - 5.0f, HotbarWheelRing.KEY_TEXT);
        Text name = HotbarWheelRing.itemName(stack);
        OrderedText shown = font.getWidth(name) <= width ? name.asOrderedText()
                : Language.getInstance().reorder(StringVisitable.concat(
                        font.trimToWidth(name, Math.max(0, width - font.getWidth("…"))), StringVisitable.plain("…")));
        context.drawTextWithShadow(font, shown, Math.round(centreX - font.getWidth(shown) / 2.0f),
                Math.round(centreY + 1.0f), HotbarWheelRing.NAME_TEXT);
    }

    /** The hotbar under the wheel, then the "empty" cell; each with its key below. 轮盘下方的快捷栏与“空”格，键名在下。 */
    private void renderCells(DrawContext context, TextRenderer font, @Nullable PlayerEntity player, int hovered) {
        int current = slots[selected];
        for (int cell = 0; cell <= POSITIONS; cell++) {
            int x = cellX(cell);
            boolean isEmptyCell = cell == POSITIONS;
            boolean chosen = isEmptyCell ? current == HotbarWheelBindings.EMPTY : current == cell;
            boolean onWheel = isEmptyCell || HotbarWheelBindings.indexOf(slots, cell) >= 0;
            int edge = chosen ? HotbarWheelRing.RIM_HOVER : cell == hovered ? HotbarWheelRing.RIM_IN_HAND
                    : ExpressPalette.RIM_HI;
            int width = cellWidth(cell);
            context.fill(x, cellsTop, x + width, cellsTop + CELL, edge);
            context.fill(x + 1, cellsTop + 1, x + width - 1, cellsTop + CELL - 1,
                    chosen ? HotbarWheelRing.FILL_HOVER : ExpressPalette.WELL);
            float midX = x + width / 2.0f;
            float midY = cellsTop + CELL / 2.0f;
            if (isEmptyCell) {
                drawCentred(context, font, EMPTY, midX, midY, HotbarWheelRing.EMPTY_TEXT);
                continue;
            }
            ItemStack stack = stackIn(player, cell);
            if (stack.isEmpty()) {
                drawCentred(context, font, Text.literal(Integer.toString(cell + 1)), midX, midY,
                        onWheel ? ExpressPalette.TEXT : ExpressPalette.FAINT);
            } else {
                HotbarWheelRing.drawItem(context, font, stack, midX, midY, 1.0f);
            }
            if (!onWheel) {
                // A slot left off the wheel is dimmed. 不在轮盘上的槽位变暗。
                context.getMatrices().push();
                context.getMatrices().translate(0.0f, 0.0f, 300.0f);
                context.fill(x + 1, cellsTop + 1, x + CELL - 1, cellsTop + CELL - 1, 0xA0000000);
                context.getMatrices().pop();
            }
            drawCentred(context, font, keyLabel(cell), midX, cellsTop + CELL + 2 + font.fontHeight / 2.0f,
                    onWheel ? ExpressPalette.MUTED : ExpressPalette.FAINT);
        }
    }

    /** The bound key of a hotbar slot, or its number when the key is unbound. 槽位的数字键；未绑定时为编号。 */
    private Text keyLabel(int slot) {
        KeyBinding key = this.client.options.hotbarKeys[slot];
        if (key.isUnbound()) {
            return Text.literal(Integer.toString(slot + 1));
        }
        return Text.literal(this.textRenderer.trimToWidth(key.getBoundKeyLocalizedText().getString(), 14));
    }

    private static ItemStack stackIn(@Nullable PlayerEntity player, int slot) {
        return player == null ? ItemStack.EMPTY : player.getInventory().getStack(slot);
    }

    private static void drawCentred(DrawContext context, TextRenderer font, Text text, float x, float y, int color) {
        context.drawTextWithShadow(font, text, Math.round(x - font.getWidth(text) / 2.0f),
                Math.round(y - 4.0f), color);
    }

    @Override
    public void removed() {
        if (unsaved) {
            unsaved = false;
            SparkDlcClientSettings.save();
        }
        super.removed();
    }
}
