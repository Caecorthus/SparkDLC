package dev.caecorthus.sparkdlc.client.inventory.shop;

import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * One page arrow (◀ or ▶) in the 商店 panel's header tail, an {@link ExpressUi#pageButton}. It steps the shop's
 * display pages and, at their ends, the Bandit's semantic pages ({@link InventoryShopPanel#step}); disabled at the first
 * and last page. Placed every refresh by {@link InventoryShopPanel#place}; hidden while the shop has a single page.
 * A step that switches the Bandit's page names where it leads in a tooltip (the former switch button's text).
 * 商店面板标题栏尾部的一个翻页箭头（◀ 或 ▶），即 {@link ExpressUi#pageButton}。翻动商店的显示页，并在两端翻动强盗的语义页
 * （{@link InventoryShopPanel#step}）；第一页与最后一页时禁用。每次刷新由 {@link InventoryShopPanel#place} 放置；商店只有一页时
 * 隐藏。会切换强盗语义页的一步在提示中写明去向（原切换按钮的文字）。
 */
public final class ShopPageArrowWidget extends ClickableWidget {
    private final Screen screen;
    private final ExpressUi.Direction direction;
    private @Nullable String tooltipKey;

    public ShopPageArrowWidget(Screen screen, ExpressUi.Direction direction) {
        super(0, 0, ExpressUi.PAGE_BUTTON_SIZE, ExpressUi.PAGE_BUTTON_SIZE,
                Text.literal(direction == ExpressUi.Direction.NEXT ? "▶" : "◀"));
        this.screen = screen;
        this.direction = direction;
        this.visible = false;
        this.active = false;
    }

    public ExpressUi.Direction direction() {
        return direction;
    }

    /** Moves the arrow onto {@code rect} (hidden when null). / 移到 {@code rect} 上（为 null 时隐藏）。 */
    void place(@Nullable InventoryScreenLayout.Rect rect, boolean enabled, @Nullable String crossesTo) {
        if (rect == null) {
            visible = false;
            active = false;
            return;
        }
        setX(rect.x());
        setY(rect.y());
        visible = true;
        active = enabled;
        String key = enabled ? crossesTo : null;
        if (!Objects.equals(key, tooltipKey)) {
            tooltipKey = key;
            setTooltip(key == null ? null : Tooltip.of(Text.translatable(key)));
        }
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        InventoryShopPanel.step(screen, direction);
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        ExpressUi.pageButton(context, getX(), getY(), direction, active, isHovered());
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        appendDefaultNarrations(builder);
    }
}
