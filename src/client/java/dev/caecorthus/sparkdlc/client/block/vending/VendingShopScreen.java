package dev.caecorthus.sparkdlc.client.block.vending;

import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlockEntity;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.net.BuyFromVendingMachineC2SPacket;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The shop of one vending machine, in pages of fifteen slots laid out three by five as in the machine's window (page 1
 * is the window itself; row 0 is the top shelf, column 0 the viewer's left; gaps stay empty wells), each with its
 * price in the currency's colour. Arrows and the mouse wheel turn pages when there is more than one. Offers the player
 * cannot pay for are drawn darker; the server still decides every purchase and answers with a refresh that carries the
 * new balances and a notice, and the refresh keeps the page. While open, the shown goods follow the machine's block
 * entity, so an edit made meanwhile shows up instead of failing as "changed". The screen closes itself when the player
 * walks out of reach or the machine is gone. It does not pause the game.
 * <p>
 * 一台售货机的商店，每页十五个货位，按售货机橱窗的样子排成三列五层（第 1 页就是橱窗本身；第 0 行是最上层，第 0 列是观看者的
 * 左边；中间的空位显示为空格），每个货位以货币颜色显示价格。多于一页时可用箭头与鼠标滚轮翻页。玩家付不起的商品画得更暗；每次
 * 购买仍由服务端决定，并以携带新余额和提示的刷新作答，刷新后停留在当前页。打开期间显示的货品跟随售货机的方块实体，因此期间的
 * 编辑会直接显示出来，而不是以“货品有变动”失败。玩家走出交互距离或售货机消失时界面自动关闭。不暂停游戏。
 */
public final class VendingShopScreen extends Screen {
    private static final String KEY = VendingGui.KEY;
    /**
     * Wide enough for a seven-digit price with a two-character currency name ("9999999 金币", 64 px in the default
     * font) and {@link #LABEL_GAP} between the labels of neighbouring columns.
     * 宽度足以放下七位数价格加两个字的货币名（“9999999 金币”，默认字体下 64 像素），并在相邻两列的标签之间留出
     * {@link #LABEL_GAP}。
     */
    private static final int CELL_WIDTH = 72;
    /** Kept free between two price labels side by side; a longer label falls back to the bare number. / 并排的两个价格标签之间留出的空隙；更长的标签退回为只显示数字。 */
    private static final int LABEL_GAP = 8;
    private static final int CELL_HEIGHT = 34;
    private static final int WELL = 20;
    private static final int GRID_WIDTH = CELL_WIDTH * VendingOffer.COLUMNS;
    private static final int GRID_HEIGHT = CELL_HEIGHT * VendingOffer.ROWS;
    private static final int PANEL_WIDTH = GRID_WIDTH + 16;
    private static final int GRID_TOP = 20;
    /** Row under the grid for the page arrows, kept even with one page so the layout never jumps. / 网格下方的翻页行，只有一页时也保留，布局不会跳动。 */
    private static final int NAV_HEIGHT = 20;
    private static final int PANEL_HEIGHT = GRID_TOP + GRID_HEIGHT + NAV_HEIGHT + 30;

    /** Why an offer can or cannot be bought, as far as the client can tell. / 就客户端所知，一件商品能否购买及原因。 */
    private enum Payable { YES, FREE_IN_CREATIVE, NO_CURRENCY, NOT_ENOUGH }

    private final BlockPos pos;
    private List<VendingOffer> offers = List.of();
    private int page;
    private final int[] balances = new int[VendingCurrency.values().length];
    @Nullable
    private Text notice;
    private ButtonWidget previousButton;
    private ButtonWidget nextButton;

    public VendingShopScreen(VendingMachineViewS2CPacket payload) {
        super(SparkDlcBlocks.vendingMachine().getName());
        this.pos = payload.pos();
        update(payload);
    }

    /** Whether this shop shows the machine whose lower half is at {@code pos}. / 此商店是否显示下半部分位于 {@code pos} 的售货机。 */
    boolean showsMachine(BlockPos pos) {
        return this.pos.equals(pos);
    }

    /**
     * Takes the goods, balances and notice of a view packet. A packet without a notice keeps the last one.
     * 接收视图数据包中的货品、余额与提示。不带提示的数据包保留上一条提示。
     */
    void update(VendingMachineViewS2CPacket payload) {
        setOffers(payload.offers());
        for (VendingCurrency currency : VendingCurrency.values()) {
            balances[currency.ordinal()] = payload.balance(currency);
        }
        payload.notice().ifPresent(text -> this.notice = text);
    }

    @Override
    public void tick() {
        if (client == null || !VendingMachineClient.isUsable(client, pos)) {
            close();
            return;
        }
        if (client.world != null && client.world.getBlockEntity(pos) instanceof VendingMachineBlockEntity machine
                && !sameGoods(machine.offers(), offers)) {
            setOffers(machine.offers());
        }
    }

    /** New goods keep the page, clamped when the machine now has fewer pages. / 新货品保留当前页；售货机页数变少时夹紧。 */
    private void setOffers(List<VendingOffer> offers) {
        this.offers = offers;
        setPage(page);
    }

    private int pageCount() {
        return VendingOffer.pageCount(offers.size());
    }

    private void setPage(int page) {
        this.page = Math.clamp(page, 0, pageCount() - 1);
        updateNavigation();
    }

    private void updateNavigation() {
        if (previousButton == null) {
            return;
        }
        boolean paged = pageCount() > 1;
        previousButton.visible = paged;
        nextButton.visible = paged;
        previousButton.active = page > 0;
        nextButton.active = page < pageCount() - 1;
    }

    /** Absolute slot of the cell {@code cell} (0..14) of the shown page. / 当前页第 {@code cell} 格（0..14）的绝对货位号。 */
    private int slotOf(int cell) {
        return page * VendingOffer.PAGE_SIZE + cell;
    }

    private VendingOffer offer(int slot) {
        return slot >= 0 && slot < offers.size() ? offers.get(slot) : VendingOffer.EMPTY;
    }

    private boolean hasGoods() {
        for (VendingOffer offer : offers) {
            if (!offer.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void init() {
        int navY = top() + GRID_TOP + GRID_HEIGHT + 1;
        previousButton = addDrawableChild(ButtonWidget.builder(Text.literal("\u25C0"), button -> setPage(page - 1))
                .dimensions(left() + 8, navY, 20, 18).build());
        nextButton = addDrawableChild(ButtonWidget.builder(Text.literal("\u25B6"), button -> setPage(page + 1))
                .dimensions(left() + PANEL_WIDTH - 28, navY, 20, 18).build());
        updateNavigation();
    }

    private static boolean sameGoods(List<VendingOffer> a, List<VendingOffer> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).sameAs(b.get(i))) {
                return false;
            }
        }
        return true;
    }

    private int left() {
        return (this.width - PANEL_WIDTH) / 2;
    }

    private int top() {
        return (this.height - PANEL_HEIGHT) / 2;
    }

    private int cellX(int cell) {
        return left() + 8 + (cell % VendingOffer.COLUMNS) * CELL_WIDTH;
    }

    private int cellY(int cell) {
        return top() + GRID_TOP + (cell / VendingOffer.COLUMNS) * CELL_HEIGHT;
    }

    /** Absolute slot under the mouse on the shown page, or -1. / 当前页鼠标下的绝对货位号，没有则为 -1。 */
    private int slotAt(double mouseX, double mouseY) {
        for (int cell = 0; cell < VendingOffer.PAGE_SIZE; cell++) {
            if (VendingGui.inside(mouseX, mouseY, cellX(cell), cellY(cell), CELL_WIDTH, CELL_HEIGHT)) {
                return slotOf(cell);
            }
        }
        return -1;
    }

    private Payable payable(VendingOffer offer) {
        if (client != null && client.player != null && client.player.isCreative()) {
            return Payable.FREE_IN_CREATIVE;
        }
        if (offer.price() <= 0) {
            return Payable.YES;
        }
        int balance = balances[offer.currency().ordinal()];
        if (balance < 0) {
            return Payable.NO_CURRENCY;
        }
        return balance < offer.price() ? Payable.NOT_ENOUGH : Payable.YES;
    }

    /** The panel and the shelves go under the widgets; {@code super.render} calls this first. / 面板与货架画在控件之下；{@code super.render} 会先调用这里。 */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        int left = left();
        int top = top();
        VendingGui.drawPanel(context, left, top, PANEL_WIDTH, PANEL_HEIGHT);
        int gridLeft = left + 8;
        int gridTop = top + GRID_TOP;
        context.fill(gridLeft - 2, gridTop - 2, gridLeft + GRID_WIDTH + 2, gridTop + GRID_HEIGHT + 1, VendingGui.GLASS);
        for (int row = 0; row < VendingOffer.ROWS; row++) {
            int shelfY = gridTop + (row + 1) * CELL_HEIGHT - 2;
            context.fill(gridLeft - 2, shelfY, gridLeft + GRID_WIDTH + 2, shelfY + 2, VendingGui.SHELF);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int top = top();
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top + 7, VendingGui.TITLE);

        int hovered = slotAt(mouseX, mouseY);
        boolean anyGoods = hasGoods();
        for (int cell = 0; anyGoods && cell < VendingOffer.PAGE_SIZE; cell++) {
            int slot = slotOf(cell);
            VendingOffer offer = offer(slot);
            int x = cellX(cell);
            int y = cellY(cell);
            int wellX = x + (CELL_WIDTH - WELL) / 2;
            int wellY = y + 2;
            boolean empty = offer.isEmpty();
            VendingGui.drawWell(context, wellX, wellY, WELL, !empty && slot == hovered, false);
            if (empty) {
                continue;
            }
            Payable payable = payable(offer);
            boolean dimmed = payable == Payable.NO_CURRENCY || payable == Payable.NOT_ENOUGH;
            VendingGui.drawStack(context, textRenderer, offer.stack(), wellX + 2, wellY + 2);
            if (dimmed) {
                VendingGui.dim(context, wellX + 1, wellY + 1, WELL - 2, WELL - 2);
            }
            Text price = VendingGui.priceLabel(textRenderer, offer, CELL_WIDTH - LABEL_GAP);
            context.drawCenteredTextWithShadow(textRenderer, price, x + CELL_WIDTH / 2, y + WELL + 4,
                    VendingGui.priceColor(offer, dimmed));
        }
        if (!anyGoods) {
            context.drawCenteredTextWithShadow(textRenderer, Text.translatable(KEY + "empty"), width / 2,
                    top + GRID_TOP + GRID_HEIGHT / 2 - 4, VendingGui.HINT);
        }

        if (pageCount() > 1) {
            context.drawCenteredTextWithShadow(textRenderer, Text.translatable(KEY + "page", page + 1, pageCount()),
                    width / 2, top + GRID_TOP + GRID_HEIGHT + 6, VendingGui.LABEL);
        }

        int infoY = top + GRID_TOP + GRID_HEIGHT + NAV_HEIGHT + 5;
        Text balance = balanceLine();
        if (balance != null) {
            context.drawCenteredTextWithShadow(textRenderer, balance, width / 2, infoY, VendingGui.LABEL);
        }
        if (notice != null) {
            context.drawCenteredTextWithShadow(textRenderer, notice, width / 2, infoY + 12, VendingGui.LABEL);
        }

        if (anyGoods && !offer(hovered).isEmpty()) {
            drawOfferTooltip(context, offer(hovered), mouseX, mouseY);
        }
    }

    /**
     * "Balance: 120 Coins  30 Mana" for the currencies the machine's goods cost (on every page, so the line does not
     * change while paging) that the player holds; in creative mode a reminder that buying is free instead. Null when
     * there is nothing to show.
     * 显示售货机货品（所有页，翻页时这一行不变）所用、且玩家持有的货币余额，例如“余额：120 金币  30 魔力”；创造模式下改为提示
     * 购买免费。没有可显示的内容时为 null。
     */
    @Nullable
    private Text balanceLine() {
        if (client != null && client.player != null && client.player.isCreative()) {
            return Text.translatable(KEY + "creative_free").formatted(Formatting.GRAY);
        }
        Set<VendingCurrency> used = EnumSet.noneOf(VendingCurrency.class);
        for (VendingOffer offer : offers) {
            if (!offer.isEmpty() && offer.price() > 0) {
                used.add(offer.currency());
            }
        }
        MutableText amounts = Text.empty();
        boolean any = false;
        for (VendingCurrency currency : used) {
            int value = balances[currency.ordinal()];
            if (value < 0) {
                continue;
            }
            if (any) {
                amounts.append("  ");
            }
            amounts.append(VendingGui.amount(currency, value).copy().withColor(currency.color()));
            any = true;
        }
        return any ? Text.translatable(KEY + "balance", amounts) : null;
    }

    private void drawOfferTooltip(DrawContext context, VendingOffer offer, int mouseX, int mouseY) {
        ItemStack stack = offer.stack();
        List<Text> lines = VendingGui.itemTooltip(client, stack);
        lines.add(Text.empty());
        lines.add(Text.translatable(KEY + "price_line", VendingGui.price(offer).copy()
                .withColor(VendingGui.priceColor(offer, false) & 0xFFFFFF)).formatted(Formatting.GRAY));
        Text currencyName = Text.translatable(offer.currency().nameKey());
        lines.add(switch (payable(offer)) {
            case YES -> Text.translatable(KEY + "click_to_buy").formatted(Formatting.YELLOW);
            case FREE_IN_CREATIVE -> Text.translatable(KEY + "creative_free").formatted(Formatting.GRAY);
            case NO_CURRENCY -> Text.translatable("gui.sparkdlc.vending_machine.notice.no_currency", currencyName)
                    .formatted(Formatting.RED);
            case NOT_ENOUGH -> Text.translatable("gui.sparkdlc.vending_machine.notice.not_enough", currencyName)
                    .formatted(Formatting.RED);
        });
        VendingGui.drawTooltip(context, textRenderer, stack, lines, mouseX, mouseY);
    }

    /**
     * Sends the purchase with the offer as shown; the server refuses it if the machine now sells something else there.
     * 以所显示的商品发送购买；若该货位现在卖的已不是它，服务端会拒绝。
     */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0) {
            int slot = slotAt(mouseX, mouseY);
            if (!offer(slot).isEmpty()) {
                ClientPlayNetworking.send(new BuyFromVendingMachineC2SPacket(pos, slot, offer(slot)));
                return true;
            }
        }
        return false;
    }

    /** The wheel anywhere over the panel turns pages. / 在面板上任意处滚动鼠标滚轮即可翻页。 */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (pageCount() > 1 && verticalAmount != 0.0
                && VendingGui.inside(mouseX, mouseY, left(), top(), PANEL_WIDTH, PANEL_HEIGHT)) {
            setPage(page + (verticalAmount > 0.0 ? -1 : 1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
