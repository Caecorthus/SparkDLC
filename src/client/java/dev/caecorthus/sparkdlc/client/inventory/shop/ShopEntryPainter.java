package dev.caecorthus.sparkdlc.client.inventory.shop;

import dev.caecorthus.sparkdlc.client.economy.KillerTeamEconomyClientHooks;
import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.client.text.ShopCurrencyTexts;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Draws one shop entry (Wathe's {@code StoreItemWidget}) in the 商店 panel, in place of Wathe's own
 * {@code renderWidget}: an {@link ExpressUi#well} with the entry's {@link ExpressUi#categoryTab} instead of the 30x30
 * {@code shop_slot_*} sprite, the item, the remaining stock at the vanilla count position, {@link ExpressUi#veil} while
 * the entry is cooling down (with its seconds) or out of stock, {@link ExpressUi#hover} on an available hovered entry
 * (plus Wathe's own item tooltip, as before), and the price as an {@link ExpressUi#label} under the well instead of
 * Wathe's tooltip box above it. The currency is told by colour alone (owner, 2026-12-01: a glyph after a three-digit
 * price does not fit the 24 px pitch), with {@link #balanceTail} in the panel header as the legend: a coin price is
 * the number in {@code COIN} gold, a mana price (Grand Witch spells, the Rift Gate) the number in {@code MANA} purple;
 * a price the player cannot pay is the darker shade of its own colour ({@link #COIN_SHORT}, {@link #MANA_SHORT};
 * still clickable, the server decides). A coin price discounted by the engine bonus is gold like any other (owner,
 * 2026-12-01; it used to be green): only its lower number shows the discount. A coin price is short when the player sees money and the personal plus the shown team balance is below it,
 * a mana price when the player's mana is. The other currencies (Time Stamps, traffic, hao) keep the glyph and colour
 * {@link ShopCurrencyTexts} gives them, narrowed by {@link #fit} when wider than the well pitch. Nothing here changes
 * what a click buys.
 * 在“商店”面板中绘制一个商品（Wathe 的 {@code StoreItemWidget}），取代 Wathe 自己的 {@code renderWidget}：以凹槽加分类角标代替
 * 30x30 的 {@code shop_slot_*} 贴图，画物品、原版数量位置上的剩余库存，冷却中（显示秒数）或缺货时加遮罩，可用商品悬停时加悬停样式
 * （以及与以前相同的 Wathe 物品提示），价格作为凹槽下方的文字标签，不再是其上方的提示框。货币只靠颜色区分（所有者 2026-12-01：
 * 三位数价格后加图标放不进 24 像素间距），面板标题的 {@link #balanceTail} 作为图例：金币价为 {@code COIN} 金色数字，魔力价
 * （大魔女法术、裂隙门）为 {@code MANA} 紫色数字；付不起的价格用其本色的暗色（{@link #COIN_SHORT}、{@link #MANA_SHORT}；仍可点击，
 * 以服务端为准）。动力加成打折的金币价与其他金币价同为金色（所有者 2026-12-01；以前是绿色），只由更低的数字体现折扣。玩家可见金币且个人余额加显示中的团队余额低于金币价时算付不起，
 * 魔力低于魔力价时同理。其他货币（时光邮票、流量、豪度值）保留 {@link ShopCurrencyTexts} 给出的图标与颜色，宽于凹槽间距时由
 * {@link #fit} 收窄。这里不改变点击购买的内容。
 */
public final class ShopEntryPainter {
    /** Vanilla's stack count: right-aligned at x + 17, y + 9, white. / 原版物品数量位置：右对齐于 x + 17、y + 9。 */
    private static final int COUNT_RIGHT = 17;
    private static final int COUNT_TOP = 9;
    private static final int COUNT_COLOR = 0xFFFFFFFF;
    /**
     * Widest price label: the well pitch less 2 px of air. The info card mirrors this label and well geometry for its
     * tooltip ({@code InventoryInfoCard.prepare}). / 价格标签最大宽度：凹槽间距减 2 像素留白。信息卡为其提示框镜像了此标签与
     * 凹槽的几何（{@code InventoryInfoCard.prepare}）。
     */
    private static final int LABEL_MAX_WIDTH = InventoryScreenLayout.SHOP_PITCH - 2;
    /** A coin / mana price the player cannot pay: its colour darkened. / 付不起的金币价、魔力价：本色的暗色。 */
    static final int COIN_SHORT = 0xFF94702B;
    static final int MANA_SHORT = 0xFF7D6796;
    private static final String COIN_GLYPH = "\uE781";
    private static final String MANA_GLYPH = "\uE782";

    private ShopEntryPainter() {
    }

    /** Draws {@code widget}; its item sits at ({@code getX()}, {@code getY()}). / 绘制商品；物品位于控件坐标处。 */
    public static void paint(DrawContext context, LimitedInventoryScreen.StoreItemWidget widget, boolean hovered) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        ClientPlayerEntity player = widget.screen.player;
        ShopEntry entry = widget.entry;
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        boolean onCooldown = shop.isOnCooldown(entry.id());
        boolean unavailable = onCooldown || !shop.isInStock(entry.id());
        int x = widget.getX();
        int y = widget.getY();
        int wellX = x - 1;
        int wellY = y - 1;

        ExpressUi.well(context, wellX, wellY);
        ExpressUi.categoryTab(context, wellX, wellY, category(entry.type()));
        context.drawItem(entry.stack(), x, y);
        if (unavailable) {
            ExpressUi.veil(context, font, wellX, wellY, ExpressUi.WELL_SIZE,
                    onCooldown ? shop.getRemainingCooldown(entry.id()) : 0);
        }
        if (shop.getMaxStock(entry.id()) > 0) {
            int remaining = shop.getRemainingStock(entry.id());
            String stock = String.valueOf(remaining);
            context.getMatrices().push();
            context.getMatrices().translate(0.0F, 0.0F, ExpressUi.OVER_ITEMS_Z);
            context.drawText(font, stock, x + COUNT_RIGHT - font.getWidth(stock), y + COUNT_TOP,
                    remaining > 0 ? COUNT_COLOR : InventoryCardPaint.ALERT_TEXT, true);
            context.getMatrices().pop();
        }
        if (!unavailable && hovered) {
            // After the stock count, so the one hover covers the item and its count like every other well (the
            // overlay layer ignores depth; ExpressUi.hover flushes the count first). 在库存数之后绘制，使悬停样式像其他
            // 凹槽一样同时盖住物品与数量（叠加层不做深度测试；ExpressUi.hover 会先提交数量文字）。
            ExpressUi.hover(context, wellX, wellY, ExpressUi.WELL_SIZE);
        }
        if (hovered) {
            widget.screen.renderLimitedInventoryTooltip(context, entry.stack());
        }
        String coins = String.valueOf(entry.price());
        StringVisitable label;
        int color;
        switch (currency(entry)) {
            case MANA -> {
                int cost = ShopCurrencyTexts.manaCost(entry);
                label = StringVisitable.plain(String.valueOf(cost));
                color = WitchPlayerComponent.KEY.get(player).getMana() < cost ? MANA_SHORT : InventoryCardPaint.MANA;
            }
            case OTHER -> {
                label = fit(font, ShopCurrencyTexts.price(entry, coins), LABEL_MAX_WIDTH);
                color = InventoryCardPaint.TEXT;
            }
            default -> {
                label = StringVisitable.plain(coins);
                color = unaffordable(player, entry) ? COIN_SHORT : InventoryCardPaint.COIN;
            }
        }
        ExpressUi.label(context, font, x + ExpressUi.WELL_SIZE / 2 - 1, y + ExpressUi.WELL_SIZE, label, color);
    }

    /**
     * The 商店 header's legend: for each of coins and mana that a shown entry is paid in, the balance in that colour
     * and the currency's glyph ("120 ¤  50 ✦"); the coin number (personal plus the shown team balance) only when the
     * player sees money, else the glyph alone. Null when no entry is paid in either. / “商店”标题栏图例：对显示中商品用到的
     * 金币与魔力，各显示该颜色的余额加货币图标；金币数字（个人加显示中的团队余额）仅在玩家可见金币时显示，否则只有图标。两种都没用到时为 null。
     */
    static @Nullable Text balanceTail(ClientPlayerEntity player, List<LimitedInventoryScreen.StoreItemWidget> entries) {
        boolean coin = false;
        boolean mana = false;
        for (LimitedInventoryScreen.StoreItemWidget widget : entries) {
            switch (currency(widget.entry)) {
                case COIN -> coin = true;
                case MANA -> mana = true;
                default -> {
                }
            }
        }
        if (!coin && !mana) {
            return null;
        }
        MutableText tail = Text.empty();
        if (coin) {
            if (CanSeeMoney.EVENT.invoker().canSee(player) == CanSeeMoney.Result.ALLOW) {
                int funds = PlayerShopComponent.KEY.get(player).getBalance()
                        + KillerTeamEconomyClientHooks.shownTeamBalance(player);
                tail.append(Text.literal(funds + " ").withColor(InventoryCardPaint.COIN & 0xFFFFFF));
            }
            tail.append(Text.literal(COIN_GLYPH));
        }
        if (mana) {
            if (coin) {
                tail.append(Text.literal("  "));
            }
            tail.append(Text.literal(WitchPlayerComponent.KEY.get(player).getMana() + " ")
                    .withColor(InventoryCardPaint.MANA & 0xFFFFFF));
            tail.append(Text.literal(MANA_GLYPH));
        }
        return tail;
    }

    /**
     * The currency an entry is coloured as: coins on a server not confirmed as SparkDLC (as the label was before),
     * else {@link ShopCurrencyTexts#currency}. / 商品按何种货币着色：未确认为 SparkDLC 的服务器上一律按金币（与以前的标签
     * 一致），否则取 {@link ShopCurrencyTexts#currency}。
     */
    private static ShopCurrencyTexts.Currency currency(ShopEntry entry) {
        return SparkDlcServerConnection.isConfirmedServer() ? ShopCurrencyTexts.currency(entry)
                : ShopCurrencyTexts.Currency.COIN;
    }

    /**
     * {@code price} narrowed to {@code max} px so neighbouring labels never touch: as it is, else without spaces
     * ("80 ✦" → "80✦"), else only its leading number in its own style (the currency's colour still tells it apart;
     * the item tooltip names it). / 把价格收窄到 {@code max} 像素以内，使相邻标签不相碰：原样；否则去掉空格；再否则只保留开头的
     * 数字及其样式（货币颜色仍可区分，物品提示会写明）。
     */
    static StringVisitable fit(TextRenderer font, Text price, int max) {
        if (font.getWidth(price) <= max) {
            return price;
        }
        MutableText compact = Text.empty();
        MutableText number = Text.empty();
        boolean[] numberDone = {false};
        price.visit((style, string) -> {
            String kept = string.replace(" ", "");
            if (!kept.isEmpty()) {
                compact.append(Text.literal(kept).setStyle(style));
            }
            if (!numberDone[0]) {
                int end = 0;
                while (end < string.length() && Character.isDigit(string.charAt(end))) {
                    end++;
                }
                if (end > 0) {
                    number.append(Text.literal(string.substring(0, end)).setStyle(style));
                }
                numberDone[0] = end < string.length() || (end == 0 && !string.isEmpty());
            }
            return Optional.empty();
        }, Style.EMPTY);
        if (font.getWidth(compact) <= max || number.getString().isEmpty()) {
            return compact;
        }
        return number;
    }

    /** Category tab colour of an entry type. / 商品类型对应的分类角标颜色。 */
    static int category(ShopEntry.Type type) {
        return switch (type) {
            case WEAPON -> ExpressUi.CATEGORY_WEAPON;
            case POISON -> ExpressUi.CATEGORY_POISON;
            case TOOL -> ExpressUi.CATEGORY_TOOL;
        };
    }

    /**
     * A coin price the player sees money for and cannot pay from the personal balance plus the shown team balance.
     * 玩家可见金币、且个人余额加显示中的团队余额付不起的金币价。
     */
    private static boolean unaffordable(ClientPlayerEntity player, ShopEntry entry) {
        if (CanSeeMoney.EVENT.invoker().canSee(player) != CanSeeMoney.Result.ALLOW) {
            return false;
        }
        int funds = PlayerShopComponent.KEY.get(player).getBalance()
                + KillerTeamEconomyClientHooks.shownTeamBalance(player);
        return entry.price() > funds;
    }
}
