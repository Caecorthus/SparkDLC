package dev.caecorthus.sparkdlc.client.inventory.action;

import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

/**
 * One 9x9 page arrow in the 技能 panel's header tail ({@link ExpressUi#pageButton}); it replaces the purple / lime dye
 * page buttons the role rows had. Shown only while the row has more than one page; inactive (FAINT) on the first or
 * last page, so a click there falls through like a click on empty screen did before.
 * “技能”面板标题尾部的一个 9x9 翻页箭头（{@link ExpressUi#pageButton}），取代各职业行原来的紫色 / 黄绿色染料翻页按钮。仅在行
 * 多于一页时显示；位于首页或末页时不可用（FAINT），此时点击与以前点在空白处一样穿透。
 */
final class ActionPageArrow extends ClickableWidget {
    private final ExpressUi.Direction direction;
    private final Runnable onPress;

    ActionPageArrow(ExpressUi.Direction direction, Runnable onPress) {
        super(0, 0, ExpressUi.PAGE_BUTTON_SIZE, ExpressUi.PAGE_BUTTON_SIZE, Text.translatable(
                direction == ExpressUi.Direction.PREVIOUS
                        ? "ui.sparkdlc.pagination.previous" : "ui.sparkdlc.pagination.next"));
        this.direction = direction;
        this.onPress = onPress;
        this.visible = false;
        this.active = false;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        onPress.run();
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean hovered = this.active && isHovered();
        ExpressUi.pageButton(context, getX(), getY(), direction, this.active, hovered);
        if (hovered && MinecraftClient.getInstance().currentScreen != null) {
            MinecraftClient.getInstance().currentScreen.setTooltip(getMessage());
        }
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        this.appendDefaultNarrations(builder);
    }
}
