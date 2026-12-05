package dev.caecorthus.sparkdlc.client.settings.screen;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.input.combo.KeyCombos;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.ControlsListWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * The small window the Controls screen opens to change one key binding ({@code ControlsKeyBindingEntryMixin}); it
 * replaces vanilla's "press a key while the row is highlighted". The Controls screen stays visible behind it.
 *
 * <p>What it takes: a key or mouse button, bound together with the Ctrl / Alt / Shift held at that moment
 * ("Alt + V"). A modifier key pressed and released by itself is bound as a plain key, so sneak can still be Left
 * Shift. Esc cancels, the Unbind button clears the binding (vanilla used Esc for that), a click on a button of this
 * window is never taken as a mouse binding.</p>
 *
 * <p>Every key press is consumed here, Tab and the arrows included, so those can be bound; the buttons are for the
 * mouse.</p>
 *
 * “按键设置”界面为更改某个按键绑定而打开的小窗口（{@code ControlsKeyBindingEntryMixin}）；它取代了原版“高亮该行后按下按键”的
 * 做法。按键设置界面在它后面保持可见。
 *
 * <p>它接受：一个按键或鼠标键，连同那一刻按住的 Ctrl / Alt / Shift 一起绑定（“Alt + V”）。单独按下并松开的修饰键会作为普通
 * 按键绑定，因此潜行仍然可以是左 Shift。Esc 取消；“解除绑定”按钮清除绑定（原版用 Esc 做这件事）；点在本窗口按钮上的点击不会被
 * 当成鼠标绑定。</p>
 *
 * <p>所有按键都在这里被消耗，包括 Tab 和方向键，这样它们也能被绑定；按钮只用鼠标操作。</p>
 */
public final class KeyCaptureScreen extends Screen {
    private static final Text TITLE = Text.translatable("screen.sparkdlc.key_capture.title");
    private static final Text PROMPT = Text.translatable("screen.sparkdlc.key_capture.prompt");
    private static final Text COMBO_HINT = Text.translatable("screen.sparkdlc.key_capture.combo_hint");
    private static final Text ESC_HINT = Text.translatable("screen.sparkdlc.key_capture.esc_hint");
    private static final Text UNBIND = Text.translatable("screen.sparkdlc.key_capture.unbind");
    private static final Text PENDING = Text.literal("…");

    private static final int PANEL_WIDTH = 264;
    private static final int PANEL_HEIGHT = 118;
    private static final int PAD = 10;
    private static final int BUTTON_GAP = 6;

    private final Screen parent;
    private final KeyBinding binding;
    private final Text bindingName;
    /** The modifier key pressed last with no other key since; bound by itself when released. / 最后按下且此后没有其他按键的修饰键；松开时单独绑定。 */
    @Nullable
    private InputUtil.Key loneModifier;

    public KeyCaptureScreen(Screen parent, KeyBinding binding) {
        super(TITLE);
        this.parent = parent;
        this.binding = binding;
        this.bindingName = Text.translatable(binding.getTranslationKey());
    }

    @Override
    protected void init() {
        // Keeps the screen behind the right size when the window is resized. / 窗口改变大小时让后面的界面保持正确尺寸。
        this.parent.init(this.client, this.width, this.height);
        SettingsFlatButton unbind = new SettingsFlatButton(UNBIND, button -> finish(InputUtil.UNKNOWN_KEY, 0));
        SettingsFlatButton cancel = new SettingsFlatButton(ScreenTexts.CANCEL, button -> close());
        int buttonsWidth = unbind.getWidth() + BUTTON_GAP + cancel.getWidth();
        int x = (this.width - buttonsWidth) / 2;
        int y = panelTop() + PANEL_HEIGHT - PAD - SettingsLayout.FOOTER_HEIGHT;
        unbind.setPosition(x, y);
        cancel.setPosition(x + unbind.getWidth() + BUTTON_GAP, y);
        addDrawableChild(unbind);
        addDrawableChild(cancel);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        InputUtil.Key key = InputUtil.fromKeyCode(keyCode, scanCode);
        if (KeyCombos.modifierOfKey(keyCode) != 0) {
            this.loneModifier = key;
            return true;
        }
        finish(key, KeyCombos.held());
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        InputUtil.Key lone = this.loneModifier;
        if (lone != null && lone.getCode() == keyCode) {
            // Its own kind is no longer held unless the key of the other side is; never "Alt + Left Alt".
            // 除非另一侧的同类按键还按着，否则它自己这一类已不算按住；绝不会出现“Alt + 左 Alt”。
            finish(lone, KeyCombos.held() & ~KeyCombos.modifierOfKey(keyCode));
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        // A button of this window only acts on the left button; any other one on it is not a binding either.
        // 本窗口的按钮只响应左键；落在按钮上的其他鼠标键同样不算绑定。
        for (Element child : children()) {
            if (child.isMouseOver(mouseX, mouseY)) {
                return true;
            }
        }
        finish(InputUtil.Type.MOUSE.createFromCode(button), KeyCombos.held());
        return true;
    }

    /** Binds {@code key} with {@code modifiers}, saves and goes back. / 以 {@code modifiers} 绑定 {@code key}，保存并返回。 */
    private void finish(InputUtil.Key key, int modifiers) {
        MinecraftClient client = this.client;
        if (client == null) {
            return;
        }
        // setBoundKey first gives the modifiers the key implies; the chosen ones replace them. Then vanilla's own
        // steps after a rebind: rebuild the key table, write the options (which also writes the combinations).
        // setBoundKey 先给出该按键隐含的修饰键，再由所选的修饰键替换。之后是原版改绑后的步骤：重建按键表、写入选项
        // （同时写入组合键）。
        this.binding.setBoundKey(key);
        KeyCombos.set(this.binding, InputUtil.UNKNOWN_KEY.equals(key) ? 0 : modifiers);
        KeyBinding.updateKeysByCode();
        client.options.write();
        close();
    }

    @Override
    public void close() {
        MinecraftClient client = this.client;
        if (client == null) {
            return;
        }
        // The rows of the Controls screen cache their button text and conflict mark. / 按键设置界面的各行缓存了按钮文字和冲突标记。
        for (Element child : this.parent.children()) {
            if (child instanceof ControlsListWidget list) {
                list.update();
            }
        }
        client.setScreen(this.parent);
    }

    @Override
    public void onDisplayed() {
        super.onDisplayed();
        // As vanilla's PopupScreen: nothing behind stays focused. / 与原版 PopupScreen 相同：后面的界面不保留焦点。
        this.parent.blur();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // As vanilla's PopupScreen: the screen behind without a hovered widget, then this one on top of it.
        // 与原版 PopupScreen 相同：先画后面的界面（不带悬停状态），再把本界面盖在上面。
        this.parent.render(context, -1, -1, delta);
        context.draw();
        RenderSystem.clear(GlConst.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
        renderInGameBackground(context);
        int left = panelLeft();
        int top = panelTop();
        context.fill(left - 1, top - 1, left + PANEL_WIDTH + 1, top + PANEL_HEIGHT + 1, SettingsPalette.BUTTON_EDGE);
        context.fill(left, top, left + PANEL_WIDTH, top + PANEL_HEIGHT, 0xF0181818);
        context.fill(left, top, left + PANEL_WIDTH, top + 1, SettingsPalette.ACCENT_FILL);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int centre = this.width / 2;
        int y = panelTop() + PAD;
        int textWidth = PANEL_WIDTH - 2 * PAD;
        context.drawCenteredTextWithShadow(this.textRenderer,
                SettingsText.ellipsize(this.textRenderer, this.bindingName, textWidth), centre, y,
                SettingsPalette.ACCENT);
        y += 16;

        // While modifiers are held: what the next key will make. Otherwise: what the binding is now.
        // 按住修饰键时：显示下一个按键将组成的组合。否则：显示当前的绑定。
        int held = KeyCombos.held();
        Text preview = held != 0 ? KeyCombos.label(held, PENDING) : this.binding.getBoundKeyLocalizedText();
        context.drawCenteredTextWithShadow(this.textRenderer,
                SettingsText.ellipsize(this.textRenderer, preview, textWidth), centre, y,
                held != 0 ? SettingsPalette.TEXT : SettingsPalette.TEXT_MUTED);
        y += 18;

        context.drawCenteredTextWithShadow(this.textRenderer, PROMPT, centre, y, SettingsPalette.TEXT_BODY);
        y += 11;
        context.drawCenteredTextWithShadow(this.textRenderer, COMBO_HINT, centre, y, SettingsPalette.TEXT_FAINT);
        y += 11;
        context.drawCenteredTextWithShadow(this.textRenderer, ESC_HINT, centre, y, SettingsPalette.TEXT_FAINT);
    }

    @Override
    public Text getNarratedTitle() {
        return Text.translatable("screen.sparkdlc.key_capture.narration", this.bindingName, PROMPT);
    }

    private int panelLeft() {
        return (this.width - PANEL_WIDTH) / 2;
    }

    private int panelTop() {
        return (this.height - PANEL_HEIGHT) / 2;
    }
}
