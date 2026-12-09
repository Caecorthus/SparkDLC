package dev.caecorthus.sparkdlc.client.inventory.armor;

import com.mojang.datafixers.util.Pair;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.texture.Sprite;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Identifier;

/**
 * The equipment panel ({@link LimitedInventoryArmorLayout#panel}) as a visible but inactive widget on Wathe's inventory
 * screen. Other overlays on that screen (the info cards, the docked guidebook) treat every visible
 * {@code ClickableWidget} child as an obstacle and route around it; being inactive, it never takes a press, focus or
 * narration, so Wathe's own slot handling (extended by {@code LimitedInventoryArmorSlotsMixin}) still receives every
 * click and drag. It paints through the screen ({@link Painter}) so the slots reuse Wathe's {@code drawSlot}. The
 * screen mixin adds a second one left of it, which draws the body health figure there (owner 2026-12-07; not in the
 * HUD corner while the inventory is open) and keeps the same overlays off it. The plain
 * look (owner 2026-12-05; no brass): a borderless translucent dark backdrop with its corners cut, and
 * each slot a dark square in a 1 px grey outline with the slot's own vanilla empty icon ({@link #paintSlot}).
 * 装备面板（{@link LimitedInventoryArmorLayout#panel}）在 Wathe 背包上是可见但不可交互的控件。该界面上的其他覆盖层（信息卡、停靠的
 * 指南）把所有可见的 {@code ClickableWidget} 子元素视为障碍并绕开；它不可交互，从不接收按下、焦点或旁白，因此 Wathe 自己的槽位处理
 * （由 {@code LimitedInventoryArmorSlotsMixin} 扩展）仍接收每次点击与拖动。绘制交给界面完成（{@link Painter}），以复用 Wathe 的
 * {@code drawSlot}。界面 mixin 另在其左侧加入一个，用于在那里绘制身体血量示意图（所有者 2026-12-07；背包打开时不在 HUD 左上角）并让上述覆盖层绕开它。朴素外观（所有者 2026-12-05；不用黄铜）：无边框、切去四角的半透明暗色底，每个槽位为 1 像素灰色轮廓的暗色方格，空槽显示该槽自己的原版空槽图标
 * （{@link #paintSlot}）。
 */
public final class LimitedInventoryArmorPanel extends ClickableWidget {
    /** Panel backdrop, borderless with its corners cut. / 面板底色，无边框、切去四角。 */
    public static final int BACKDROP = 0xA0000000;
    /** Slot square inside and outline. / 槽位方格的内部与轮廓。 */
    public static final int SLOT_FILL = 0xC0000000, SLOT_OUTLINE = 0xFF6E6E6E;

    @FunctionalInterface
    public interface Painter {
        void paint(DrawContext context, int mouseX, int mouseY);
    }

    private final Painter painter;

    public LimitedInventoryArmorPanel(LimitedInventoryArmorLayout.Rect bounds, Painter painter) {
        super(bounds.x(), bounds.y(), bounds.width(), bounds.height(), ScreenTexts.EMPTY);
        this.painter = painter;
        this.active = false;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        painter.paint(context, mouseX, mouseY);
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
    }

    /** The panel's backdrop: no border, one pixel cut from each corner. / 面板底色：无边框，四角各切去 1 像素。 */
    public static void paintBackdrop(DrawContext context, LimitedInventoryArmorLayout.Rect bounds) {
        InventoryCardPaint.batch(context, () -> {
            context.fill(bounds.x() + 1, bounds.y(), bounds.right() - 1, bounds.bottom(), BACKDROP);
            context.fill(bounds.x(), bounds.y() + 1, bounds.x() + 1, bounds.bottom() - 1, BACKDROP);
            context.fill(bounds.right() - 1, bounds.y() + 1, bounds.right(), bounds.bottom() - 1, BACKDROP);
        });
    }

    /**
     * One slot square and, when {@code empty} (no item and no drag preview in it), the slot's background sprite at the
     * item position, drawn as vanilla's {@code HandledScreen.drawSlot} draws it (vanilla's empty helmet, chestplate,
     * leggings and boots sprites, the headset slot's {@code HeadsetSlot.EMPTY_SPRITE}); Wathe's {@code drawSlot} only
     * draws these for hotbar slots.
     * 一个槽位方格；{@code empty}（其中既无物品也无拖动预览）时在物品位置绘制该槽的背景精灵，画法与原版
     * {@code HandledScreen.drawSlot} 相同（原版空头盔、胸甲、护腿、靴子精灵，耳机槽为 {@code HeadsetSlot.EMPTY_SPRITE}）；Wathe 的
     * {@code drawSlot} 只为快捷栏槽绘制这些图标。
     */
    public static void paintSlot(DrawContext context, LimitedInventoryArmorLayout.Rect square, Slot slot, boolean empty) {
        InventoryCardPaint.batch(context, () -> {
            context.fill(square.x() + 1, square.y() + 1, square.right() - 1, square.bottom() - 1, SLOT_FILL);
            context.drawBorder(square.x(), square.y(), square.width(), square.height(), SLOT_OUTLINE);
        });
        Pair<Identifier, Identifier> icon = empty ? slot.getBackgroundSprite() : null;
        if (icon != null) {
            Sprite sprite = MinecraftClient.getInstance().getSpriteAtlas(icon.getFirst()).apply(icon.getSecond());
            context.drawSprite(square.x() + 1, square.y() + 1, 0, 16, 16, sprite);
        }
    }
}
