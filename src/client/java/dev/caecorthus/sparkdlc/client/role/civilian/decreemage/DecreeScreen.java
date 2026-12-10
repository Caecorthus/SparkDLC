/*
 * Derived from StarRailExpress DecreeScreen at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeCastC2SPayload;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageComponent;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMageRules;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The Decree Mage's word list ("此地禁止______"): a text field, the sixteen words as buttons with their price, a status
 * line, the coins held and the confirm button. A word is chosen by clicking it or by typing it exactly
 * ({@link DecreeWords}); confirming (the button or Enter) sends ONE {@code sparkdlc:decree_cast} with the decree's id
 * and closes. Opening it asks the server nothing and costs nothing; the price, the once-per-round rule, the cooldown
 * and every lock are the server's, and what is greyed out here is only a courtesy. It is no inventory, so 禁止打开背包
 * leaves it open; under 禁止释放技能 the confirm button is off and the status line says why. Not a pause screen. The
 * look is StarRailExpress's dark panel with the role's gold.
 * 律令法师的词库（“此地禁止______”）：一个输入框、带价格的十六个词语按钮、状态行、持有金币与确认按钮。点击词语或完整输入它
 * （{@link DecreeWords}）即可选中；确认（按钮或回车）只发送一个带律令 id 的 {@code sparkdlc:decree_cast} 并关闭界面。打开它不询问
 * 服务端，也不消耗任何东西；价格、每局一次、冷却与所有锁都由服务端判定，这里置灰只是提示。它不是背包界面，因此“禁止打开背包”不会关闭
 * 它；“禁止释放技能”下确认按钮不可用，状态行会说明原因。不是暂停界面。外观为 StarRailExpress 的深色面板加职业金色。
 */
public final class DecreeScreen extends Screen {
    private static final int SCRIM = 0x66000000;
    private static final int PANEL_TOP = 0xF0141722;
    private static final int PANEL_BOTTOM = 0xF00C0E16;
    private static final int PANEL_BORDER = 0xFF5A4E2C;
    private static final int CARD = 0xFF1B1F2C;
    private static final int CARD_HOVER = 0xFF3A3524;
    private static final int CARD_BORDER = 0xFF3C4154;
    private static final int GOLD = 0xFF000000 | DecreeMageRules.ROLE_COLOR;
    private static final int TEXT = 0xFFFFF8E7;
    private static final int MUTED = 0xFF7D8494;
    /** The separator of the word and its price inside {@code word_price} / {@code word_used}. / {@code word_price} / {@code word_used} 中词语与价格之间的分隔符。 */
    private static final String SEPARATOR = " · ";

    private final List<WordButton> words = new ArrayList<>();
    private final List<String> wordTexts = new ArrayList<>();
    private TextFieldWidget input;
    private WordButton confirm;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int columns;
    private int visibleRows;
    private int firstRow;
    private boolean sent;

    public DecreeScreen() {
        super(Text.translatable(DecreeScreenRules.TITLE_KEY));
    }

    @Override
    protected void init() {
        // init runs again on every resize: keep what was typed. / 每次窗口尺寸变化都会重新 init：保留已输入的内容。
        String previous = input == null ? "" : input.getText();
        words.clear();
        wordTexts.clear();
        panelWidth = DecreeScreenRules.panelWidth(width);
        panelHeight = DecreeScreenRules.panelHeight(height);
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        columns = DecreeScreenRules.columns(panelWidth);
        visibleRows = DecreeScreenRules.visibleRows(panelHeight, columns);
        int inner = panelWidth - DecreeScreenRules.PANEL_PADDING * 2;
        int left = panelX + DecreeScreenRules.PANEL_PADDING;
        Text hint = Text.translatable(DecreeScreenRules.HINT_KEY);
        input = addDrawableChild(new TextFieldWidget(textRenderer, left, panelY + 34, inner, 20, hint));
        input.setMaxLength(DecreeScreenRules.MAX_INPUT_LENGTH);
        input.setPlaceholder(hint.copy().withColor(MUTED & 0xFFFFFF));
        input.setText(previous);
        int cellWidth = DecreeScreenRules.cellWidth(panelWidth, columns);
        for (Decree decree : Decree.values()) {
            String word = Text.translatable(decree.translationKey()).getString();
            wordTexts.add(word);
            words.add(addDrawableChild(new WordButton(cellWidth, DecreeScreenRules.WORD_HEIGHT,
                    button -> input.setText(word))));
        }
        confirm = addDrawableChild(new WordButton(inner, 20, button -> submit()));
        confirm.setMessage(Text.translatable(DecreeScreenRules.CONFIRM_KEY));
        confirm.setPosition(left, panelY + panelHeight - 30);
        input.setChangedListener(value -> refresh());
        setInitialFocus(input);
        refresh();
    }

    private @Nullable ClientPlayerEntity player() {
        return client == null ? null : client.player;
    }

    private int balance() {
        ClientPlayerEntity player = player();
        return player == null ? 0 : PlayerShopComponent.KEY.get(player).getBalance();
    }

    private boolean used(Decree decree) {
        ClientPlayerEntity player = player();
        return player != null && DecreeMageComponent.KEY.get(player).isUsed(decree);
    }

    private @Nullable Decree selected() {
        return input == null ? null : DecreeWords.match(input.getText(), wordTexts);
    }

    private DecreeScreenRules.Status status() {
        Decree decree = selected();
        return DecreeScreenRules.status(DecreeMageClientModule.mayCast(player()),
                input == null || input.getText().isEmpty(), decree, decree != null && used(decree), balance());
    }

    /** Brings every button in line with the synced state; also run every tick. / 让所有按钮与同步状态保持一致；每刻也会运行。 */
    private void refresh() {
        if (confirm == null) {
            return;
        }
        firstRow = DecreeScreenRules.clampScroll(firstRow, columns, visibleRows);
        int balance = balance();
        Decree[] all = Decree.values();
        for (int i = 0; i < words.size(); i++) {
            Decree decree = all[i];
            WordButton button = words.get(i);
            boolean used = used(decree);
            button.setMessage(used
                    ? Text.translatable(DecreeScreenRules.WORD_USED_KEY, wordTexts.get(i))
                    : Text.translatable(DecreeScreenRules.WORD_PRICE_KEY, wordTexts.get(i), decree.cost()));
            button.active = DecreeScreenRules.wordActive(used, balance, decree);
            int row = i / columns - firstRow;
            button.visible = row >= 0 && row < visibleRows;
            button.setPosition(
                    panelX + DecreeScreenRules.PANEL_PADDING + i % columns * (button.getWidth() + DecreeScreenRules.WORD_GAP),
                    panelY + DecreeScreenRules.GRID_TOP + row * DecreeScreenRules.ROW_PITCH);
        }
        confirm.active = status().confirmable();
    }

    @Override
    public void tick() {
        // The round ended, the mage died or changed role: nothing left to confirm.
        // 对局结束、法师死亡或换了职业：已无可确认的内容。
        if (!DecreeMageClientModule.isLivingMage(player())) {
            close();
            return;
        }
        refresh();
    }

    /** One confirm, one packet: nothing is charged or started on this side. / 一次确认只发一个包：本端不扣钱，也不开始冷却。 */
    private void submit() {
        Decree decree = selected();
        if (sent || decree == null || !status().confirmable()
                || !ClientPlayNetworking.canSend(DecreeCastC2SPayload.ID)) {
            return;
        }
        sent = true;
        ClientPlayNetworking.send(new DecreeCastC2SPayload(decree.id()));
        close();
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, SCRIM);
        context.fillGradient(panelX, panelY, panelX + panelWidth, panelY + panelHeight, PANEL_TOP, PANEL_BOTTOM);
        context.drawBorder(panelX, panelY, panelWidth, panelHeight, PANEL_BORDER);
        context.fill(panelX + DecreeScreenRules.PANEL_PADDING, panelY + 26,
                panelX + panelWidth - DecreeScreenRules.PANEL_PADDING, panelY + 27, PANEL_BORDER);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int left = panelX + DecreeScreenRules.PANEL_PADDING;
        int inner = panelWidth - DecreeScreenRules.PANEL_PADDING * 2;
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, panelY + 12, GOLD);
        DecreeScreenRules.Status status = status();
        context.drawText(textRenderer,
                textRenderer.trimToWidth(Text.translatable(status.key()).getString(), inner),
                left, panelY + panelHeight - 59, status.confirmable() ? TEXT : MUTED, false);
        context.drawText(textRenderer, Text.translatable(DecreeScreenRules.BALANCE_KEY, balance()), left,
                panelY + panelHeight - 45, GOLD, false);
        int maxScroll = DecreeScreenRules.maxScroll(columns, visibleRows);
        if (maxScroll > 0) {
            int top = panelY + DecreeScreenRules.GRID_TOP;
            int track = visibleRows * DecreeScreenRules.ROW_PITCH - DecreeScreenRules.WORD_GAP;
            int thumb = Math.max(12, track * visibleRows / (visibleRows + maxScroll));
            int thumbTop = top + (track - thumb) * firstRow / maxScroll;
            int right = panelX + panelWidth - 3;
            context.fill(right - 3, top, right, top + track, CARD_BORDER);
            context.fill(right - 3, thumbTop, right, thumbTop + thumb, GOLD);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int top = panelY + DecreeScreenRules.GRID_TOP;
        if (mouseX >= panelX && mouseX < panelX + panelWidth && mouseY >= top
                && mouseY < top + visibleRows * DecreeScreenRules.ROW_PITCH) {
            firstRow -= (int) Math.signum(verticalAmount);
            refresh();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            submit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** A flat card button: the word over its price, gold when hovered. / 扁平卡片按钮：词语在上、价格在下，悬停时为金色。 */
    private static final class WordButton extends ButtonWidget {
        private WordButton(int width, int height, PressAction action) {
            super(0, 0, width, height, Text.empty(), action, DEFAULT_NARRATION_SUPPLIER);
        }

        @Override
        protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            boolean lit = active && isSelected();
            context.fill(getX(), getY(), getX() + width, getY() + height, lit ? CARD_HOVER : CARD);
            context.drawBorder(getX(), getY(), width, height, lit ? GOLD : CARD_BORDER);
            TextRenderer font = MinecraftClient.getInstance().textRenderer;
            String text = getMessage().getString();
            int separator = text.indexOf(SEPARATOR);
            if (height >= DecreeScreenRules.WORD_HEIGHT && separator >= 0) {
                String word = font.trimToWidth(text.substring(0, separator), width - 6);
                String price = font.trimToWidth(text.substring(separator + SEPARATOR.length()), width - 6);
                context.drawText(font, word, getX() + (width - font.getWidth(word)) / 2, getY() + 3,
                        active ? TEXT : MUTED, false);
                context.drawText(font, price, getX() + (width - font.getWidth(price)) / 2, getY() + 13,
                        active ? GOLD : MUTED, false);
            } else {
                String line = font.trimToWidth(text, width - 6);
                context.drawText(font, line, getX() + (width - font.getWidth(line)) / 2,
                        getY() + (height - font.fontHeight) / 2 + 1, active ? TEXT : MUTED, false);
            }
        }
    }
}
