/*
 * Derived from StarRailExpress PriestChantScreen at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.priest;

import dev.caecorthus.sparkdlc.role.civilian.priest.PriestLyrics;
import dev.caecorthus.sparkdlc.role.civilian.priest.PriestRules;
import dev.caecorthus.sparkdlc.role.civilian.priest.SubmitPriestChantC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

/**
 * The Priest's chant: one line at a time (StarRailExpress {@code PriestChantScreen}). The world stays visible behind
 * it (no dark backdrop, no blur, the game is not paused). Enter checks the typed text against the shown line
 * ({@link PriestLyrics#matches}, the server's own rule) and sends it; the server checks again and answers with the
 * next state packet, which moves the screen on. It closes itself as soon as the local player may no longer chant
 * ({@link PriestHeavenClient#opensChantScreen}: not the living Priest, or the lines are done). Every key press is
 * consumed here, so nothing typed reaches a key binding; Escape closes the screen and the ability key reopens it.
 * 神父的咏诵：一次一句（StarRailExpress {@code PriestChantScreen}）。界面后方的世界保持可见（没有暗色背景、没有模糊，游戏不暂停）。
 * 回车按显示的那一句校验输入（{@link PriestLyrics#matches}，即服务端自己的规则）并发送；服务端再次校验，并以下一个状态包应答，界面随之
 * 进入下一句。本地玩家不再能咏诵时（{@link PriestHeavenClient#opensChantScreen}：不是存活的神父，或台词已打完）界面自行关闭。所有按键都
 * 在这里被消耗，因此打出的任何内容都不会触发按键绑定；Esc 关闭界面，技能键可重新打开。
 */
public final class PriestChantScreen extends Screen {
    private static final int PANEL_BG = 0x66141020;
    private static final int PANEL_BORDER = 0xAAE8D48B;
    private static final int GOLD = 0xFFF4E4A6;

    private TextFieldWidget input;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private boolean mismatch;

    public PriestChantScreen() {
        super(Text.translatable("screen.sparkdlc.priest.title"));
    }

    @Override
    protected void init() {
        super.init();
        this.panelWidth = Math.min(420, this.width - 40);
        this.panelHeight = Math.min(196, this.height - 40);
        this.panelX = (this.width - this.panelWidth) / 2;
        this.panelY = (this.height - this.panelHeight) / 2;

        Text hint = Text.translatable("screen.sparkdlc.priest.input_hint");
        this.input = new TextFieldWidget(this.textRenderer, this.panelX + 16, this.panelY + this.panelHeight - 30,
                this.panelWidth - 32, 18, hint);
        this.input.setMaxLength(PriestRules.MAX_CHANT_TEXT_LENGTH);
        this.input.setPlaceholder(hint.copy().formatted(Formatting.DARK_GRAY));
        this.addDrawableChild(this.input);
        this.setInitialFocus(this.input);
    }

    @Override
    public void tick() {
        if (this.client != null && !PriestHeavenClient.opensChantScreen(this.client)) {
            this.close();
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // No dark backdrop and no blur: the world stays visible. / 不画暗色背景，也不模糊：世界保持可见。
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(this.panelX, this.panelY, this.panelX + this.panelWidth, this.panelY + this.panelHeight, PANEL_BG);
        context.fill(this.panelX, this.panelY, this.panelX + this.panelWidth, this.panelY + 2, PANEL_BORDER);
        context.fill(this.panelX, this.panelY + this.panelHeight - 2, this.panelX + this.panelWidth,
                this.panelY + this.panelHeight, PANEL_BORDER);

        int centre = this.width / 2;
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, centre, this.panelY + 12, GOLD);
        int line = PriestHeavenViewRules.shownLine(PriestHeavenClient.lyricIndex(), PriestLyrics.COUNT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("screen.sparkdlc.priest.progress",
                String.valueOf(line + 1), String.valueOf(PriestLyrics.COUNT)), centre, this.panelY + 32, 0xFFC8B88A);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("screen.sparkdlc.priest.prompt"),
                centre, this.panelY + 52, 0xFFE8E0D0);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable(PriestLyrics.translationKey(line)).formatted(Formatting.GOLD),
                centre, this.panelY + 72, GOLD);
        if (this.mismatch) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.translatable("screen.sparkdlc.priest.mismatch").formatted(Formatting.RED),
                    centre, this.panelY + 96, 0xFFFF6666);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            submit();
            return true;
        }
        super.keyPressed(keyCode, scanCode, modifiers);
        // Consumed whatever it was: a typed key never falls through to a key binding. / 一律消耗：打出的按键不会落到按键绑定上。
        return true;
    }

    private void submit() {
        if (this.input == null) {
            return;
        }
        String text = this.input.getText();
        if (!PriestLyrics.matches(PriestHeavenClient.lyricIndex(), text)) {
            this.mismatch = true;
            return;
        }
        this.mismatch = false;
        this.input.setText("");
        if (ClientPlayNetworking.canSend(SubmitPriestChantC2SPacket.ID)) {
            ClientPlayNetworking.send(new SubmitPriestChantC2SPacket(text));
        }
    }

    @Override
    public void resize(MinecraftClient client, int width, int height) {
        String text = this.input == null ? "" : this.input.getText();
        super.resize(client, width, height);
        if (this.input != null) {
            this.input.setText(text);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
