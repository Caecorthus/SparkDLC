package dev.caecorthus.sparkdlc.client.inventory.layout;

import dev.caecorthus.sparkdlc.client.gui.shop.ShopPageSwitchWidget;
import dev.caecorthus.sparkdlc.client.inventory.action.InventoryActionPanel;
import dev.caecorthus.sparkdlc.client.inventory.armor.LimitedInventoryArmorSlots;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The live layout of one open inventory screen: gathers the screen's variable blocks
 * ({@link InventoryScreenLayout.Contents}), computes {@link InventoryScreenLayout} for it and keeps the four zone
 * obstacle widgets ({@link InventoryZoneWidget}) on the zones. Attached by {@code LimitedInventoryScreenPanelMixin} at
 * the RETURN of Wathe's {@code init} (both returns, so also when the shop is empty) and refreshed at the head of every
 * {@code render}, before anything is drawn; painters and movers read {@link #layoutOf}.
 * <p>{@link #layoutOf} is valid from the first {@code render} on, not inside {@code init}: the attach runs at the
 * RETURN of {@code init}, but the many {@code init} TAIL handlers (the Bandit shop page and row overflow, Magician,
 * Medium, Witch Maiden, …) are the same return and are applied after it in the mixin config, so they still add, hide
 * or move widgets after the first refresh. The refresh at the head of {@code render} picks all of that up.
 * <p>The action zone comes from the screen's {@link InventoryActionPanel} (the role row's visible buttons, prompt and
 * pages, or the Medium drawer's size), which gets the computed zone back at every refresh. The equipment zone is
 * computed but not published as an obstacle until the equipment painter draws it; until then the armour block's
 * own widget is the obstacle.
 * <p>一个打开中的背包界面的实时布局：收集界面的可变内容（{@link InventoryScreenLayout.Contents}），据此计算
 * {@link InventoryScreenLayout}，并让四个区域障碍控件（{@link InventoryZoneWidget}）停在各区域上。由
 * {@code LimitedInventoryScreenPanelMixin} 在 Wathe {@code init} 的 RETURN 处挂载（两处返回都覆盖，商店为空时也挂载），并在每次
 * {@code render} 开头、任何绘制之前刷新；绘制与移动代码读取 {@link #layoutOf}。
 * <p>{@link #layoutOf} 自第一次 {@code render} 起有效，在 {@code init} 中无效：挂载发生在 {@code init} 的 RETURN，但众多
 * {@code init} TAIL 处理（强盗商店翻页与行溢出、魔术师、通灵师、魔女侍从等）位于同一返回点且在 mixin 配置中排在其后，
 * 它们在首次刷新之后仍会添加、隐藏或移动控件；{@code render} 开头的刷新会把这些变化全部纳入。
 * <p>技能区域来自界面的 {@link InventoryActionPanel}（职业行的可见按钮、提示与页数，或通灵师抽屉的尺寸），每次刷新后它都会拿回
 * 算好的区域。装备区域会参与计算，但在装备面板真正绘制之前不作为障碍发布；在此之前由护甲块自身的控件充当障碍。
 */
public final class InventoryScreenZones {
    /**
     * Implemented by Wathe's {@code LimitedInventoryScreen} through {@code LimitedInventoryScreenPanelMixin}.
     * 由 {@code LimitedInventoryScreenPanelMixin} 为 Wathe 的 {@code LimitedInventoryScreen} 实现。
     */
    public interface Holder {
        @Nullable InventoryScreenZones sparkdlc$zones();
    }

    private final InventoryZoneWidget inventory = new InventoryZoneWidget(InventoryZoneWidget.Kind.INVENTORY);
    private final InventoryZoneWidget equipment = new InventoryZoneWidget(InventoryZoneWidget.Kind.EQUIPMENT);
    private final InventoryZoneWidget shop = new InventoryZoneWidget(InventoryZoneWidget.Kind.SHOP);
    private final InventoryZoneWidget action = new InventoryZoneWidget(InventoryZoneWidget.Kind.ACTION);
    private InventoryScreenLayout.Result layout;

    private InventoryScreenZones() {
    }

    /**
     * New zones for {@code screen} with Wathe's anchor ({@code sx}, {@code sy}); the four widgets are handed to
     * {@code addChild} (the screen's {@code addDrawableChild}). Children that {@code init} TAIL handlers add later in the
     * same return come after them, and the layout computed here may be stale until the first {@code render}.
     * 为 {@code screen} 新建区域；四个控件交给 {@code addChild}（界面的 {@code addDrawableChild}）。同一返回点上稍后执行的
     * {@code init} TAIL 处理所添加的子元素排在它们之后；此处计算的布局在第一次 {@code render} 之前可能已过时。
     */
    public static InventoryScreenZones attach(LimitedInventoryScreen screen, int sx, int sy,
                                              Consumer<ClickableWidget> addChild) {
        InventoryScreenZones zones = new InventoryScreenZones();
        addChild.accept(zones.inventory);
        addChild.accept(zones.equipment);
        addChild.accept(zones.shop);
        addChild.accept(zones.action);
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
        // Not published until the equipment painter draws the 装备 panel: today only the armour block is drawn there,
        // and the larger zone would push the docked guidebook out of its slot. 装备面板真正绘制之前不发布：目前那里只画
        // 护甲块，更大的区域会把停靠的指南挤出原位。
        equipment.place(null);
        shop.place(layout.shop() == null ? null : layout.shop().bounds());
        action.place(layout.action() == null ? null : layout.action().bounds());
        InventoryActionPanel actions = InventoryActionPanel.of(screen);
        if (actions != null) {
            actions.place(layout.action());
        }
        return layout;
    }

    /**
     * The variable blocks of {@code screen} this frame: the visible shop entries (the current page only) and whether
     * the Bandit's page switch is present, the backpack row (always shown), the equipment panel with
     * {@code LimitedInventoryArmorSlots}' gate and its per-frame headset rule, and the action zone
     * ({@link InventoryActionPanel#contribute}).
     * 本帧 {@code screen} 的可变内容：可见的商店商品（仅当前页）与强盗翻页按钮是否存在、背包行（始终显示）、按
     * {@code LimitedInventoryArmorSlots} 的门槛决定的装备面板及其逐帧的耳机格规则，以及技能区域
     * （{@link InventoryActionPanel#contribute}）。
     */
    static InventoryScreenLayout.Contents contentsOf(LimitedInventoryScreen screen) {
        int entries = 0;
        boolean pageSwitch = false;
        for (Element child : screen.children()) {
            if (child instanceof LimitedInventoryScreen.StoreItemWidget store && store.visible) {
                entries++;
            } else if (child instanceof ShopPageSwitchWidget) {
                pageSwitch = true;
            }
        }
        var handler = screen.getScreenHandler();
        boolean equipmentShown = LimitedInventoryArmorSlots.applies(screen, handler);
        boolean headset = equipmentShown && LimitedInventoryArmorSlots.headsetShown(screen, handler, screen.player);
        InventoryScreenLayout.Contents contents = InventoryScreenLayout.Contents.DEFAULT
                .withShop(entries, pageSwitch ? 2 : 1)
                .withBackpackRow(true)
                .withEquipment(equipmentShown, headset);
        InventoryActionPanel actions = InventoryActionPanel.of(screen);
        return actions == null ? contents : actions.contribute(contents);
    }
}
