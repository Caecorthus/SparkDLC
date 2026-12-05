package dev.caecorthus.sparkdlc.client.tablet.screen;

import dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.ButtonIcon;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.ButtonStyle;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import dev.caecorthus.sparkdlc.tablet.TabletLayout.Rect;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.BUTTON_ICON;
import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.BUTTON_ICON_GAP;
import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.CARD_R;

/**
 * Stateless painters for the medical shop section: one card per medical item (item icon, name, one-line effect, coin
 * price; its Buy button is a widget, see TabletMedicalShopPage) and the look of that button.
 * 医疗商城分区的无状态绘制器：每件医疗物品一张卡片（物品图标、名称、单行效果、金币价格；“购买”按钮是控件，见
 * TabletMedicalShopPage），以及该按钮的外观。
 */
final class TabletMedicalShopPainter {
    static final int CARD_H = 40;
    static final int CARD_STEP = 46;
    private static final String KEY = TabletSectionPainter.KEY + "medical.";
    private static final int TILE = 28;
    private static final int TILE_INSET = 6;
    private static final int ITEM = 16;
    private static final int TEXT_GAP = 9;
    private static final int BUTTON_MIN_W = 56;
    private static final int BUTTON_H = 20;
    private static final int BUTTON_INSET = 8;
    private static final int BUTTON_PAD = 8;
    private static final int PRICE_GAP = 10;
    private static final int COIN_GLYPH = 9;
    private static final int COIN_GLYPH_GAP = 3;
    /** Widest price the catalogue shows, for a column that lines every card's price up. / 目录中最宽的价格，用于对齐各卡片的价格列。 */
    private static final String WIDEST_PRICE = "000";
    private static final int TOOLTIP_W = 200;
    /**
     * Coin colours of Wathe's inventory shop (its {@code COIN} gold, and the darker shade of a price the player cannot
     * pay), so a price reads the same in the tablet as in the shop panel.
     * 与 Wathe 背包商店相同的金币颜色（金色，以及付不起时的暗色），使价格在平板与商店面板中看起来一致。
     */
    static final int COIN = 0xFFFFBF49;
    static final int COIN_SHORT = 0xFF94702B;

    private TabletMedicalShopPainter() {
    }

    /** Look of a Buy button. / “购买”按钮的外观。 */
    enum BuyState {
        /** Sends a purchase. / 发送购买请求。 */
        READY,
        /** The player sees money and cannot pay; inactive. / 玩家可见金币且付不起；不可用。 */
        SHORT,
        /** This item's purchase was just sent; inactive. / 刚发送了这件物品的购买请求；不可用。 */
        PENDING
    }

    static Rect buttonRect(TextRenderer tr, int x, int y, int w) {
        int labelW = 0;
        for (String key : new String[]{"buy", "short", "buying"}) {
            labelW = Math.max(labelW, tr.getWidth(Text.translatable(KEY + key)));
        }
        // Room for the pending spinner beside the label. 为标签旁的等待旋转图标留出空间。
        int bw = Math.max(BUTTON_MIN_W, labelW + 2 * BUTTON_PAD + BUTTON_ICON + BUTTON_ICON_GAP);
        bw = Math.min(bw, Math.max(BUTTON_MIN_W, w / 3));
        bw = Math.min(bw, Math.max(0, w - 2 * BUTTON_INSET));
        return new Rect(x + w - BUTTON_INSET - bw, y + (CARD_H - BUTTON_H) / 2, bw, BUTTON_H);
    }

    static void buyButton(TabletCanvas c, TextRenderer tr, TabletPressable button, boolean hovered, BuyState state) {
        ButtonStyle style = switch (state) {
            case READY -> ButtonStyle.PRIMARY;
            case SHORT -> ButtonStyle.LOCKED;
            case PENDING -> ButtonStyle.SECONDARY;
        };
        ButtonIcon icon = state == BuyState.PENDING ? ButtonIcon.SPINNER : ButtonIcon.NONE;
        String key = switch (state) {
            case READY -> "buy";
            case SHORT -> "short";
            case PENDING -> "buying";
        };
        TabletSectionPainter.button(c, tr, button, style, icon, Text.translatable(KEY + key), hovered,
                TabletTheme.MEDICAL);
    }

    /**
     * Where the name and effect go: from the icon tile to the price column. Hovering it shows the full effect.
     * 名称与效果所在的区域：从图标块到价格列。悬停其上会显示完整效果。
     */
    static Rect infoRect(TextRenderer tr, int x, int y, int w) {
        Rect button = buttonRect(tr, x, y, w);
        int right = Math.max(x, button.x() - PRICE_GAP - priceColumn(tr) - 8);
        return new Rect(x, y, right - x, CARD_H);
    }

    /**
     * One card: icon tile with the item, name and one-line effect, then the price (coin glyph and number, the darker
     * shade when {@code shortOfCoins}) right before the button.
     * 一张卡片：带物品的图标块、名称与单行效果，然后是紧靠按钮左侧的价格（金币图标与数字，付不起时用暗色）。
     */
    static void card(TabletCanvas c, TextRenderer tr, int x, int y, int w, MedicalKind kind, ItemStack stack, int price,
                     boolean shortOfCoins) {
        if (w <= 0) {
            return;
        }
        c.roundRect(x, y, w, CARD_H, CARD_R, TabletTheme.SURFACE);
        int centerY = y + CARD_H / 2;
        int tileX = x + TILE_INSET;
        int tileY = centerY - TILE / 2;
        c.roundRect(tileX, tileY, TILE, TILE, 7f, TabletTheme.withAlpha(TabletTheme.MEDICAL.base(), 0x26));
        // A texture draw: the canvas flushes the queued shapes first. 贴图绘制：画布会先提交排队中的形状。
        c.item(stack, tileX + (TILE - ITEM) / 2, tileY + (TILE - ITEM) / 2, ITEM);

        Rect button = buttonRect(tr, x, y, w);
        int column = priceColumn(tr);
        int priceRight = button.x() - PRICE_GAP;
        int priceLeft = priceRight - column;
        int color = shortOfCoins ? COIN_SHORT : COIN;
        if (priceLeft > tileX + TILE + TEXT_GAP) {
            String number = String.valueOf(price);
            int numberX = priceRight - TabletSectionPainter.visibleWidth(tr, number);
            TabletIcons.coin(c, numberX - COIN_GLYPH_GAP - COIN_GLYPH, centerY - COIN_GLYPH / 2f, COIN_GLYPH, color);
            c.text(tr, number, numberX, centerY - 4, color);
        }

        int textX = tileX + TILE + TEXT_GAP;
        int textW = Math.max(0, priceLeft - 8 - textX);
        c.text(tr, TabletCanvas.trim(tr, Text.translatable(nameKey(kind)).getString(), textW), textX, y + 9,
                TabletTheme.TEXT);
        c.text(tr, TabletCanvas.trim(tr, Text.translatable(effectKey(kind)).getString(), textW), textX, y + 23,
                TabletTheme.TEXT_2);
    }

    /**
     * The hover text of a card: the name, the whole effect wrapped, and the price.
     * 卡片的悬停文字：名称、换行后的完整效果与价格。
     */
    static List<OrderedText> tooltip(TextRenderer tr, MedicalKind kind, int price) {
        List<OrderedText> lines = new ArrayList<>();
        lines.add(Text.translatable(nameKey(kind)).asOrderedText());
        lines.addAll(tr.wrapLines(Text.translatable(effectKey(kind)).withColor(TabletTheme.TEXT_2 & 0xFFFFFF),
                TOOLTIP_W));
        lines.add(Text.translatable(KEY + "tooltip.price", price).withColor(COIN & 0xFFFFFF).asOrderedText());
        return lines;
    }

    /** Coin glyph, gap and the widest price. / 金币图标、间距与最宽的价格。 */
    private static int priceColumn(TextRenderer tr) {
        return COIN_GLYPH + COIN_GLYPH_GAP + TabletSectionPainter.visibleWidth(tr, WIDEST_PRICE);
    }

    private static String nameKey(MedicalKind kind) {
        return "item.sparkdlc." + kind.id();
    }

    private static String effectKey(MedicalKind kind) {
        return "item.sparkdlc." + kind.id() + ".tooltip";
    }
}
