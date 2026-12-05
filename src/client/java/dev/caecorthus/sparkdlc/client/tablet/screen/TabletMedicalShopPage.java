package dev.caecorthus.sparkdlc.client.tablet.screen;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.economy.KillerTeamEconomyClientHooks;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletMedicalShopPainter.BuyState;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.EmptyIcon;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.Grid;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import dev.caecorthus.sparkdlc.tablet.TabletFeature;
import dev.caecorthus.sparkdlc.tablet.TabletLayout.Rect;
import dev.caecorthus.sparkdlc.tablet.TabletMedicalShopRules;
import dev.caecorthus.sparkdlc.tablet.TabletMeetingScrollRules;
import dev.caecorthus.sparkdlc.tablet.net.BuyTabletMedicalC2SPacket;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.KEY;

/**
 * Medical shop section (owner 2026-12-05: "平板给所有人开一个医疗商城（仅血量模式）"): one card per item of
 * {@link TabletMedicalShopRules#CATALOGUE} with its coin price and a Buy button, for every living round player while
 * health mode is on (the server grants {@link TabletFeature#MEDICAL}). The button only sends
 * {@link BuyTabletMedicalC2SPacket} with the item's published id; whether the shop is open, the price, the payment and
 * the delivery are all the server's, which answers on the action bar.
 * 医疗商城分区（所有者 2026-12-05：“平板给所有人开一个医疗商城（仅血量模式）”）：{@link TabletMedicalShopRules#CATALOGUE}
 * 中每件物品一张带金币价格与“购买”按钮的卡片，血量模式开启时面向每名存活的局内玩家（服务端授予 MEDICAL 功能）。按钮只发送带
 * 物品已发布 id 的 BuyTabletMedicalC2SPacket；商城是否开放、价格、扣款与发货全部由服务端决定，结果显示在动作栏。
 *
 * <p>The spendable coins: only when Wathe's {@link CanSeeMoney} allows it, the personal balance plus the shown killer
 * team purse ({@link KillerTeamEconomyClientHooks#shownTeamBalance}; a purchase may draw its shortfall from it). Wathe's
 * own inventory shop marks no price short: it draws plain price tags, which {@code ShopCurrencyPriceMixin} relabels for
 * the non-coin currencies and {@code EngineShopPriceTintMixin} turns green under the engine discount. A player who does
 * not see money gets no balance chip and never a "need coins" button: every Buy button stays usable and the server
 * decides. The balance can change while the page is open, so the buttons read it every tick instead of rebuilding on a
 * snapshot.
 * 可用金币：仅当 Wathe 的 CanSeeMoney 允许时，为个人余额加显示中的杀手团队钱包（KillerTeamEconomyClientHooks#shownTeamBalance；
 * 购买可从中补足差额）。Wathe 自己的背包商店不标记付不起的价格：它只画普通价签，由 ShopCurrencyPriceMixin 为非金币货币改写标签、
 * 由 EngineShopPriceTintMixin 在动力折扣时染成绿色。
 * 看不到金币的玩家没有余额胶囊，也不会看到“金币不足”按钮：每个“购买”按钮都可用，由服务端判定。页面打开期间余额可能变化，
 * 因此按钮每个 tick 读取余额，而不是随快照重建。</p>
 */
final class TabletMedicalShopPage implements TabletPage {
    // How long a sent purchase keeps every Buy button waiting (double clicks send once). 购买请求发出后所有按钮等待的时长（双击只发送一次）。
    private static final int PENDING_BUY_TICKS = 10;

    private final TabletScreen screen;
    // Item icons, made once per screen. 物品图标，每个界面只创建一次。
    private final Map<MedicalKind, ItemStack> stacks = new EnumMap<>(MedicalKind.class);
    // Buy buttons of the current build, in row order. 当前构建的“购买”按钮，按行顺序。
    private final List<BuyButton> buttons = new ArrayList<>();
    private int firstRow;
    private int pendingTicks;
    private @Nullable MedicalKind pendingKind;

    TabletMedicalShopPage(TabletScreen screen) {
        this.screen = screen;
    }

    @Override
    public void prepare(TabletSnapshot snapshot) {
        // The previous build's buttons are gone (init() clears the screen's children). 上次构建的按钮已被移除。
        buttons.clear();
        firstRow = TabletMeetingScrollRules.clampFirstRow(firstRow, rows(snapshot).size(), grid().visibleRows());
    }

    @Override
    public void tick(boolean open) {
        if (pendingTicks > 0 && --pendingTicks == 0) {
            pendingKind = null;
        }
        if (open) {
            Funds funds = funds();
            for (BuyButton button : buttons) {
                button.widget().active = mayBuy(button.kind(), funds);
            }
        }
    }

    /**
     * One Buy button per visible card; its look and whether it is active follow the coins every tick.
     * 每张可见卡片一个“购买”按钮；其外观与是否可用每个 tick 随金币变化。
     */
    @Override
    public void init(TabletSnapshot snapshot) {
        TextRenderer textRenderer = screen.textRenderer();
        Grid grid = grid();
        List<MedicalKind> rows = rows(snapshot);
        Funds funds = funds();
        for (int row = 0; row < grid.visibleRows() && firstRow + row < rows.size(); row++) {
            MedicalKind kind = rows.get(firstRow + row);
            Rect rect = TabletMedicalShopPainter.buttonRect(textRenderer, grid.area().x(), grid.rowY(row),
                    grid.area().width());
            TabletPressable widget = new TabletPressable(rect.x(), rect.y(), rect.width(), rect.height(),
                    Text.translatable(KEY + "medical.buy"), () -> buy(kind),
                    (context, button, hovered, delta) -> TabletMedicalShopPainter.buyButton(screen.canvas(),
                            screen.textRenderer(), button, hovered, buyState(kind, funds())));
            widget.active = mayBuy(kind, funds);
            buttons.add(new BuyButton(kind, screen.keyed("medical:" + kind.id(), screen.addChild(widget))));
        }
    }

    private boolean mayBuy(MedicalKind kind, Funds funds) {
        return pendingTicks == 0 && !funds.lacks(TabletMedicalShopRules.price(kind));
    }

    private BuyState buyState(MedicalKind kind, Funds funds) {
        if (pendingTicks > 0 && kind == pendingKind) {
            return BuyState.PENDING;
        }
        return funds.lacks(TabletMedicalShopRules.price(kind)) ? BuyState.SHORT : BuyState.READY;
    }

    private void buy(MedicalKind kind) {
        // No-op while a purchase is pending, when short of coins, or when the server has no receiver.
        // 购买请求未决、金币不足或服务端无接收器时不发送。
        if (!mayBuy(kind, funds()) || !ClientPlayNetworking.canSend(BuyTabletMedicalC2SPacket.ID)) {
            return;
        }
        ClientPlayNetworking.send(new BuyTabletMedicalC2SPacket(kind.id()));
        pendingTicks = PENDING_BUY_TICKS;
        pendingKind = kind;
        for (BuyButton button : buttons) {
            button.widget().active = false;
        }
    }

    @Override
    public boolean mouseScrolled(TabletSnapshot snapshot, double x, double y, double verticalAmount) {
        Grid grid = grid();
        if (grid.area().contains(x, y)) {
            // Each visible card owns a button, so a moved window rebuilds like the drone list. 每张可见卡片带按钮，滚动后与无人机列表一样重建。
            int previous = firstRow;
            firstRow = TabletMeetingScrollRules.scrollFirstRow(firstRow, verticalAmount, rows(snapshot).size(),
                    grid.visibleRows());
            if (firstRow != previous) {
                screen.refresh();
            }
            return true;
        }
        return false;
    }

    /** The spendable coins when the player sees money; nothing otherwise. / 玩家可见金币时显示可用金币；否则不显示。 */
    @Override
    public int paintHeaderChip(TabletSnapshot snapshot, int right, int centerY, int maxWidth, long now) {
        Funds funds = funds();
        if (!funds.shown()) {
            return right;
        }
        return screen.chrome().paintPill(right, centerY, maxWidth, String.valueOf(funds.coins()),
                TabletMedicalShopPainter.COIN, TabletTheme.SURFACE, 0, TabletIcons::coin, TabletMedicalShopPainter.COIN);
    }

    /** One card per item; hovering a card's name or effect shows the whole effect. 每件物品一张卡片；悬停名称或效果显示完整效果。 */
    @Override
    public void paintBody(TabletSnapshot snapshot, int hoverX, int hoverY, long now) {
        TabletCanvas c = screen.canvas();
        TextRenderer textRenderer = screen.textRenderer();
        List<MedicalKind> rows = rows(snapshot);
        if (rows.isEmpty()) {
            TabletSectionPainter.emptyState(c, textRenderer, screen.layout().bodyNoFooter(), EmptyIcon.MEDICAL,
                    Text.translatable(KEY + "medical.empty"), Text.translatable(KEY + "medical.empty_hint"));
            return;
        }
        Grid grid = grid();
        Funds funds = funds();
        int x = grid.area().x();
        int width = grid.area().width();
        for (int row = 0; row < grid.visibleRows() && firstRow + row < rows.size(); row++) {
            MedicalKind kind = rows.get(firstRow + row);
            int y = grid.rowY(row);
            int price = TabletMedicalShopRules.price(kind);
            TabletMedicalShopPainter.card(c, textRenderer, x, y, width, kind, stack(kind), price, funds.lacks(price));
            if (TabletMedicalShopPainter.infoRect(textRenderer, x, y, width).contains(hoverX, hoverY)) {
                // Vanilla's deferred tooltip: drawn after the frame at the real mouse, above everything.
                // 原版的延迟提示框：在整帧之后于实际鼠标处绘制，位于一切之上。
                screen.setTooltip(TabletMedicalShopPainter.tooltip(textRenderer, kind, price));
            }
        }
        TabletSectionPainter.scrollThumb(c, screen.chrome().scrollTrack(grid.area()), firstRow, grid.visibleRows(),
                rows.size());
    }

    private Grid grid() {
        return Grid.of(screen.layout().bodyNoFooter(), 1, TabletMedicalShopPainter.CARD_H,
                TabletMedicalShopPainter.CARD_STEP);
    }

    private ItemStack stack(MedicalKind kind) {
        return stacks.computeIfAbsent(kind, k -> new ItemStack(SparkDlcItems.medicalItem(k)));
    }

    /** The catalogue while the feature is granted; empty otherwise. / 授予功能时为整个目录；否则为空。 */
    private static List<MedicalKind> rows(TabletSnapshot snapshot) {
        return snapshot.hasFeature(TabletFeature.MEDICAL) ? TabletMedicalShopRules.CATALOGUE : List.of();
    }

    /**
     * The spendable coins: the personal balance plus the shown team purse, only when the player sees money.
     * 可用金币：仅当玩家可见金币时，为个人余额加显示中的团队钱包。
     */
    private static Funds funds() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null || CanSeeMoney.EVENT.invoker().canSee(player) != CanSeeMoney.Result.ALLOW) {
            return Funds.HIDDEN;
        }
        return new Funds(true, PlayerShopComponent.KEY.get(player).getBalance()
                + KillerTeamEconomyClientHooks.shownTeamBalance(player));
    }

    /** Spendable coins; {@code shown} false hides them and never marks a price short. / 可用金币；shown 为 false 时隐藏且从不判定付不起。 */
    private record Funds(boolean shown, int coins) {
        static final Funds HIDDEN = new Funds(false, 0);

        boolean lacks(int price) {
            return shown && coins < price;
        }
    }

    private record BuyButton(MedicalKind kind, TabletPressable widget) {
    }
}
