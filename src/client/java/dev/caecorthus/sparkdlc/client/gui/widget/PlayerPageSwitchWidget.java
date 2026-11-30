package dev.caecorthus.sparkdlc.client.gui.widget;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/**
 * 背包“技能”面板中带物品图标的独立按钮（目前是教授选择试剂时的“返回玩家列表”）。
 *
 * <p>它是独立控件，不继承玩家头像按钮，点击时只执行自己的动作，不会误触发头像的请求。翻页改由面板标题尾部的箭头负责。</p>
 * An item-icon button of the inventory's 技能 panel (today the Professor's "back to players"), drawn like every other
 * panel button ({@link InventoryWidgetPaint}). Paging is the panel's header arrows now.
 */
public class PlayerPageSwitchWidget extends ButtonWidget {
    private final ItemStack iconStack;
    private final Text tooltipText;

    public PlayerPageSwitchWidget(int x, int y, ItemStack iconStack, Text tooltipText, PressAction onPress) {
        super(x, y, 16, 16, tooltipText, onPress, DEFAULT_NARRATION_SUPPLIER);
        this.iconStack = iconStack;
        this.tooltipText = tooltipText;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        InventoryWidgetPaint.well(context, getX(), getY());
        context.drawItem(iconStack, getX(), getY());
        InventoryWidgetPaint.states(context, getX(), getY(), isHovered(), false, false, 0);
        if (isHovered()) {
            InventoryWidgetPaint.tooltip(tooltipText);
        }
    }
}
