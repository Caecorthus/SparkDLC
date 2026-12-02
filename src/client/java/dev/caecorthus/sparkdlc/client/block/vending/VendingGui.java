package dev.caecorthus.sparkdlc.client.block.vending;

import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Drawing shared by the vending machine's shop and editor: panels, item wells and price labels. Flat filled shapes
 * only, so the screens need no texture of their own.
 * 售货机商店与编辑界面共用的绘制：面板、物品格与价格标签。只用纯色填充，界面不需要自己的贴图。
 */
final class VendingGui {
    static final String KEY = "screen.sparkdlc.vending_machine.";

    static final int PANEL = 0xF01A1E25;
    static final int PANEL_BORDER = 0xFF5A6270;
    static final int GLASS = 0x6046586A;
    static final int SHELF = 0xFF6B7480;
    static final int TITLE = 0xFFFFFFFF;
    static final int LABEL = 0xFFE0E0E0;
    static final int HINT = 0xFF9A9A9A;
    static final int WARNING = 0xFFFF6B6B;
    static final int FREE = 0xFF7CE07C;
    static final int SELECTED = 0xFFFFD34E;

    private static final int WELL_BORDER = 0xFF4A5260;
    private static final int WELL_HOVER_BORDER = 0xFFFFFFFF;
    private static final int WELL_FILL = 0xFF14171D;
    private static final int WELL_HOVER_FILL = 0xFF323946;
    /** Above the item (z 150) and its count (z 200), so both are darkened. / 高于物品（z 150）与数量（z 200），两者都会变暗。 */
    private static final float OVERLAY_Z = 250.0F;

    private VendingGui() {
    }

    static void drawPanel(DrawContext context, int left, int top, int width, int height) {
        context.fill(left, top, left + width, top + height, PANEL);
        context.drawBorder(left, top, width, height, PANEL_BORDER);
    }

    static void drawWell(DrawContext context, int x, int y, int size, boolean hovered, boolean selected) {
        int border = selected ? SELECTED : hovered ? WELL_HOVER_BORDER : WELL_BORDER;
        context.fill(x, y, x + size, y + size, border);
        context.fill(x + 1, y + 1, x + size - 1, y + size - 1, hovered ? WELL_HOVER_FILL : WELL_FILL);
    }

    /** The stack with its count / durability bar, the way slots draw it. / 物品及其数量 / 耐久条，与物品栏格子的画法一致。 */
    static void drawStack(DrawContext context, TextRenderer textRenderer, ItemStack stack, int x, int y) {
        context.drawItem(stack, x, y);
        context.drawItemInSlot(textRenderer, stack, x, y);
    }

    /** Darkens an area drawn earlier, items included. / 让先前画好的区域变暗，物品也包括在内。 */
    static void dim(DrawContext context, int x, int y, int width, int height) {
        context.getMatrices().push();
        context.getMatrices().translate(0.0F, 0.0F, OVERLAY_Z);
        context.fill(x, y, x + width, y + height, 0xA0000000);
        context.getMatrices().pop();
    }

    /** "30 Coins", or "Free" for price 0. / “30 金币”，价格为 0 时为“免费”。 */
    static Text price(VendingOffer offer) {
        if (offer.price() <= 0) {
            return Text.translatable(KEY + "free");
        }
        return amount(offer.currency(), offer.price());
    }

    static Text amount(VendingCurrency currency, int value) {
        return Text.translatable(KEY + "price." + currency.id(), value);
    }

    /** The price as wide as {@code maxWidth} allows: the bare number when the label does not fit. / 在 {@code maxWidth} 内显示价格：放不下时只显示数字。 */
    static Text priceLabel(TextRenderer textRenderer, VendingOffer offer, int maxWidth) {
        Text full = price(offer);
        return textRenderer.getWidth(full) <= maxWidth ? full : Text.literal(Integer.toString(offer.price()));
    }

    static int priceColor(VendingOffer offer, boolean dimmed) {
        int rgb = offer.price() <= 0 ? FREE : 0xFF000000 | offer.currency().color();
        return dimmed ? darker(rgb) : rgb;
    }

    static int currencyColor(VendingCurrency currency) {
        return 0xFF000000 | currency.color();
    }

    static Text currencyName(VendingCurrency currency) {
        return Text.translatable(currency.nameKey()).withColor(currency.color());
    }

    /** Half brightness, opaque. / 亮度减半，不透明。 */
    static int darker(int argb) {
        return 0xFF000000 | ((argb >> 1) & 0x7F7F7F);
    }

    /** The vanilla tooltip of the stack, as a mutable list to append lines to. / 物品的原版提示，返回可追加行的列表。 */
    static List<Text> itemTooltip(MinecraftClient client, ItemStack stack) {
        return new ArrayList<>(Screen.getTooltipFromItem(client, stack));
    }

    static void drawTooltip(DrawContext context, TextRenderer textRenderer, ItemStack stack, List<Text> lines,
                            int mouseX, int mouseY) {
        context.drawTooltip(textRenderer, lines, stack.getTooltipData(), mouseX, mouseY);
    }

    static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
