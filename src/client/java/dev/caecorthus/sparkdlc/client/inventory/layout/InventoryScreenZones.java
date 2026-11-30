package dev.caecorthus.sparkdlc.client.inventory.layout;

import dev.caecorthus.sparkdlc.client.health.BodyHealthHudRules;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorSlots;
import dev.caecorthus.sparkdlc.client.inventory.shop.InventoryShopPanel;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * The live layout of one open inventory screen: gathers the screen's variable blocks
 * ({@link InventoryScreenLayout.Contents}), computes {@link InventoryScreenLayout} for it and keeps the zone
 * obstacle widgets ({@link InventoryZoneWidget}: one per zone, plus the top-left HUD's reserved figure rectangle) on
 * them. Attached by {@code LimitedInventoryScreenPanelMixin} at
 * the RETURN of Wathe's {@code init} (both returns, so also when the shop is empty) and refreshed at the head of every
 * {@code render}, before anything is drawn; painters and movers read {@link #layoutOf}.
 * <p>{@link #layoutOf} is valid from the first {@code render} on, not inside {@code init}: the attach runs at the
 * RETURN of {@code init}, but other features' {@code init} RETURN / TAIL handlers (Magician, Medium, Witch Maiden,
 * the shop page arrows, …) inject at the same returns and are applied after it in the mixin config, so they still add,
 * hide or move widgets after the first refresh. The refresh at the head of {@code render} picks all of that up.
 * <p>The action zone comes from the screen's {@link InventoryActionPanel} (the role row's visible buttons, prompt and
 * pages, or the Medium drawer's size), which gets the computed zone back at every refresh. The equipment zone is
 * published like the others (the 装备 panel's drawable is not a child, so this widget is its only obstacle).
 * <p>一个打开中的背包界面的实时布局：收集界面的可变内容（{@link InventoryScreenLayout.Contents}），据此计算
 * {@link InventoryScreenLayout}，并让区域障碍控件（{@link InventoryZoneWidget}：每个区域一个，另加左上角 HUD 为示意图保留的
 * 矩形）停在其上。由
 * {@code LimitedInventoryScreenPanelMixin} 在 Wathe {@code init} 的 RETURN 处挂载（两处返回都覆盖，商店为空时也挂载），并在每次
 * {@code render} 开头、任何绘制之前刷新；绘制与移动代码读取 {@link #layoutOf}。
 * <p>{@link #layoutOf} 自第一次 {@code render} 起有效，在 {@code init} 中无效：挂载发生在 {@code init} 的 RETURN，但其他功能的
 * {@code init} RETURN / TAIL 处理（魔术师、通灵师、魔女侍从、商店翻页箭头等）注入在同样的返回点且在 mixin 配置中排在其后，
 * 它们在首次刷新之后仍会添加、隐藏或移动控件；{@code render} 开头的刷新会把这些变化全部纳入。
 * <p>技能区域来自界面的 {@link InventoryActionPanel}（职业行的可见按钮、提示与页数，或通灵师抽屉的尺寸），每次刷新后它都会拿回
 * 算好的区域。装备区域与其他区域一样发布（“装备”面板的可绘制元素不是子元素，因此该控件是它唯一的障碍）。
 */
public final class InventoryScreenZones {
    /**
     * Implemented by Wathe's {@code LimitedInventoryScreen} through {@code LimitedInventoryScreenPanelMixin}.
     * 由 {@code LimitedInventoryScreenPanelMixin} 为 Wathe 的 {@code LimitedInventoryScreen} 实现。
     */
    public interface Holder {
        @Nullable InventoryScreenZones sparkdlc$zones();
    }

    /**
     * A screen drawn over an inventory screen that keeps painting it behind itself (by calling its {@code render}),
     * such as the Usec attachment sheet. While such a screen is the current one, {@link #drawsEquipment} answers for
     * the screen behind it, whose 装备 block is still on screen.
     * 盖在背包界面上、并在自身后方继续绘制该界面（调用其 {@code render}）的界面，例如 Usec 改装图纸。它为当前界面时，
     * {@link #drawsEquipment} 按其后方的界面作答，因为那个界面的“装备”块仍显示在屏幕上。
     */
    public interface Backdrop {
        /** The screen painted behind this one, or null. / 在本界面后方绘制的界面；没有则为 null。 */
        @Nullable Screen backdrop();
    }

    /**
     * The top-left HUD's body health figure rectangle ({@link BodyHealthHudRules}), reserved while
     * {@link BodyHealthHudRules#visible} holds: the HUD's flag row and task rows stay right of it. The figure is not
     * drawn while this screen draws its 装备 block, but the rectangle is still published as an obstacle (it is no
     * zone of the screen and the layout ignores it) so the docked guidebook keeps out of that corner and off the task
     * rows beside it, as it did while the figure was drawn there.
     * 左上角 HUD 身体健康示意图的矩形（{@link BodyHealthHudRules}），{@link BodyHealthHudRules#visible} 成立时为其保留：HUD 的
     * 旗帜行与任务行位于其右侧。本界面绘制“装备”块时示意图不绘制，但该矩形仍作为障碍发布（它不是界面的区域，布局也不考虑它），
     * 使停靠的指南与示意图绘制时一样不进入该角落、不遮住其旁边的任务行。
     */
    private static final InventoryScreenLayout.Rect HUD_FIGURE = new InventoryScreenLayout.Rect(
            BodyHealthHudRules.FIGURE_X, BodyHealthHudRules.FIGURE_Y,
            BodyHealthHudRules.FIGURE_WIDTH, BodyHealthHudRules.FIGURE_HEIGHT);

    private final InventoryZoneWidget inventory = new InventoryZoneWidget(InventoryZoneWidget.Kind.INVENTORY);
    private final InventoryZoneWidget equipment = new InventoryZoneWidget(InventoryZoneWidget.Kind.EQUIPMENT);
    private final InventoryZoneWidget shop = new InventoryZoneWidget(InventoryZoneWidget.Kind.SHOP);
    private final InventoryZoneWidget action = new InventoryZoneWidget(InventoryZoneWidget.Kind.ACTION);
    private final InventoryZoneWidget hudFigure = new InventoryZoneWidget(InventoryZoneWidget.Kind.HUD_FIGURE);
    private InventoryScreenLayout.Result layout;

    private InventoryScreenZones() {
    }

    /**
     * New zones for {@code screen} with Wathe's anchor ({@code sx}, {@code sy}); the zone widgets are handed to
     * {@code addChild} (the screen's {@code addDrawableChild}). Children that later {@code init} RETURN / TAIL handlers
     * add in the same return come after them, and the layout computed here may be stale until the first
     * {@code render}.
     * 为 {@code screen} 新建区域；区域控件交给 {@code addChild}（界面的 {@code addDrawableChild}）。同一返回点上稍后执行的
     * {@code init} RETURN / TAIL 处理所添加的子元素排在它们之后；此处计算的布局在第一次 {@code render} 之前可能已过时。
     */
    public static InventoryScreenZones attach(LimitedInventoryScreen screen, int sx, int sy,
                                              Consumer<ClickableWidget> addChild) {
        InventoryScreenZones zones = new InventoryScreenZones();
        addChild.accept(zones.inventory);
        addChild.accept(zones.equipment);
        addChild.accept(zones.shop);
        addChild.accept(zones.action);
        addChild.accept(zones.hudFigure);
        zones.refresh(screen, sx, sy);
        return zones;
    }

    /** The zones of {@code screen}, or null on any other screen. / {@code screen} 的区域；其他界面为 null。 */
    public static @Nullable InventoryScreenZones of(Screen screen) {
        return screen instanceof Holder holder ? holder.sparkdlc$zones() : null;
    }

    /**
     * The current layout of {@code screen}, or null on any other screen. Valid from the first {@code render}; read
     * inside an {@code init} handler it may miss widgets other handlers add or hide afterwards.
     * 当前布局；其他界面为 null。自第一次 {@code render} 起有效；在 {@code init} 处理中读取可能遗漏之后其他处理添加或隐藏的控件。
     */
    public static @Nullable InventoryScreenLayout.Result layoutOf(Screen screen) {
        InventoryScreenZones zones = of(screen);
        return zones == null ? null : zones.layout;
    }

    /**
     * True while {@code screen} draws the 装备 block, and with it the player's body portrait: its layout has the block
     * (the gate {@code LimitedInventoryArmorSlotsMixin} cached at {@code init}, the one its drawable paints by). A
     * {@link Backdrop} answers for the screen it paints behind itself. The top-left HUD skips its body health figure
     * then ({@code RoleHudDispatcher.renderBodyHealth}): the portrait shows the same per-part health. The HUD is drawn
     * before the screen in a frame, so it reads the layout of the last refresh; the attach already computes one inside
     * {@code init}, so the first frame after opening agrees too.
     * {@code screen} 正在绘制“装备”块（及其中的玩家身体正面像）时为真：其布局含该块（即 {@code LimitedInventoryArmorSlotsMixin}
     * 在 {@code init} 时缓存、其可绘制元素据以绘制的门槛）。{@link Backdrop} 按其后方绘制的界面作答。此时左上角 HUD 不绘制身体
     * 健康示意图（{@code RoleHudDispatcher.renderBodyHealth}）：正面像显示同样的各部位血量。每帧 HUD 先于界面绘制，因此读取的是
     * 上次刷新的布局；挂载时已在 {@code init} 中算出一次，打开后的第一帧同样一致。
     */
    public static boolean drawsEquipment(@Nullable Screen screen) {
        Screen drawn = screen instanceof Backdrop backdrop ? backdrop.backdrop() : screen;
        InventoryScreenLayout.Result layout = drawn == null ? null : layoutOf(drawn);
        return layout != null && layout.equipment() != null;
    }

    /** The layout computed by the last {@link #refresh}. / 最近一次刷新得到的布局。 */
    public InventoryScreenLayout.Result layout() {
        return layout;
    }

    /**
     * Recomputes the layout from the screen's current contents and moves the zone widgets onto it.
     * 按界面当前内容重算布局，并把区域控件移到新位置。
     */
    public InventoryScreenLayout.Result refresh(LimitedInventoryScreen screen, int sx, int sy) {
        layout = InventoryScreenLayout.compute(screen.width, screen.height, sx, sy, contentsOf(screen));
        inventory.place(layout.inventory().bounds());
        equipment.place(layout.equipment() == null ? null : layout.equipment().bounds());
        shop.place(layout.shop() == null ? null : layout.shop().bounds());
        // The shop entries and their page arrows follow the 商店 panel at once. 商品与其翻页箭头立即跟随商店面板。
        InventoryShopPanel.place(screen, layout);
        action.place(layout.action() == null ? null : layout.action().bounds());
        Objects.requireNonNull(InventoryActionPanel.of(screen), "inventory action panel").place(layout.action());
        hudFigure.place(BodyHealthHudRules.visible(MinecraftClient.getInstance()) ? HUD_FIGURE : null);
        return layout;
    }

    /**
     * The variable blocks of {@code screen} this frame: the shop entries of the current semantic page (all its display
     * pages) and whether the shop has the Bandit's two semantic pages ({@link InventoryShopPanel#entries}), the
     * backpack row (always shown), the equipment panel with the gate {@code LimitedInventoryArmorSlotsMixin} cached at
     * {@code init} (the same one its drawing, hit-tests, shift-click and close-return use, so a server confirmation
     * arriving while the screen is open cannot reserve an unpainted 装备 zone) and its per-frame headset rule, the
     * action zone ({@link InventoryActionPanel#contribute}).
     * 本帧 {@code screen} 的可变内容：当前语义页的商品（含其全部显示页）与商店是否有强盗的两个语义页
     * （{@link InventoryShopPanel#entries}）、背包行（始终显示）、按 {@code LimitedInventoryArmorSlotsMixin} 在 {@code init} 时缓存的
     * 门槛决定的装备面板（与其绘制、命中检测、Shift 点击及关闭放回所用的门槛相同，因此界面打开期间才到达的服务器确认不会预留一个
     * 未绘制的“装备”区域）及其逐帧的耳机格规则，以及技能区域（{@link InventoryActionPanel#contribute}）。
     */
    static InventoryScreenLayout.Contents contentsOf(LimitedInventoryScreen screen) {
        InventoryShopPanel.Entries shopEntries = InventoryShopPanel.entries(screen);
        var handler = screen.getScreenHandler();
        boolean equipmentShown = LimitedInventoryArmorSlots.gateOf(screen);
        boolean headset = equipmentShown && LimitedInventoryArmorSlots.headsetShown(screen, handler, screen.player);
        InventoryScreenLayout.Contents contents = InventoryScreenLayout.Contents.DEFAULT
                .withShop(shopEntries.panelEntries(), shopEntries.semanticPages())
                .withBackpackRow(true)
                .withEquipment(equipmentShown, headset);
        return Objects.requireNonNull(InventoryActionPanel.of(screen), "inventory action panel").contribute(contents);
    }
}
