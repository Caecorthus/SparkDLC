package dev.caecorthus.sparkdlc.client.inventory.layout;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.screen.ScreenTexts;
import org.jetbrains.annotations.Nullable;

/**
 * One zone of {@link InventoryScreenLayout} published on the inventory screen as an inactive widget that draws
 * nothing. The info card ({@code InventoryInfoCard.prepare}) and the docked guidebook treat every visible
 * {@code ClickableWidget} child as an obstacle and route around it; this is how they learn the new panels without
 * changes on their side. Inactive: it never takes a click, focus, hover or narration, so Wathe's slot handling and
 * every real widget under it still receive their input. Hidden ({@code visible = false}) while its zone is absent.
 * {@link InventoryScreenLayout} 的一个区域，作为不可交互、不绘制任何内容的控件发布到背包界面上。信息卡
 * （{@code InventoryInfoCard.prepare}）与停靠的指南把所有可见的 {@code ClickableWidget} 子元素视为障碍并绕开，它们由此得知新面板，
 * 自身无需改动。不可交互：从不接收点击、焦点、悬停或旁白，Wathe 的槽位处理及其下方的真实控件照常接收输入。区域不存在时隐藏
 * （{@code visible = false}）。
 */
public final class InventoryZoneWidget extends ClickableWidget {
    /**
     * Which zone the widget stands for; {@code HUD_FIGURE} is the top-left HUD's reserved body health figure
     * rectangle, not a panel of the screen, published only so the docked guidebook keeps out of that corner.
     * 控件代表的区域；{@code HUD_FIGURE} 是左上角 HUD 为身体健康示意图保留的矩形，并非界面面板，发布它只是为了让停靠的指南不进入
     * 该角落。
     */
    public enum Kind { INVENTORY, EQUIPMENT, SHOP, ACTION, HUD_FIGURE }

    private final Kind kind;

    public InventoryZoneWidget(Kind kind) {
        super(0, 0, 0, 0, ScreenTexts.EMPTY);
        this.kind = kind;
        this.active = false;
        this.visible = false;
    }

    public Kind kind() {
        return kind;
    }

    /** Moves the widget onto {@code zone}, or hides it when null. / 移到 {@code zone} 上；为 null 时隐藏。 */
    void place(@Nullable InventoryScreenLayout.Rect zone) {
        if (zone == null) {
            visible = false;
            return;
        }
        setX(zone.x());
        setY(zone.y());
        setWidth(zone.width());
        setHeight(zone.height());
        visible = true;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
    }
}
