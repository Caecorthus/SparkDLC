package dev.caecorthus.sparkdlc.client.inventory.layout;

import dev.caecorthus.sparkdlc.client.gui.shop.ShopPageSwitchWidget;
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
 * <p>What the action panel and the Medium drawer report is not gathered here yet: both are absent from
 * {@link #contentsOf} until their painters feed their sizes in.
 * <p>一个打开中的背包界面的实时布局：收集界面的可变内容（{@link InventoryScreenLayout.Contents}），据此计算
 * {@link InventoryScreenLayout}，并让四个区域障碍控件（{@link InventoryZoneWidget}）停在各区域上。由
 * {@code LimitedInventoryScreenPanelMixin} 在 Wathe {@code init} 的 RETURN 处挂载（两处返回都覆盖，商店为空时也挂载），并在每次
 * {@code render} 开头、任何绘制之前刷新；绘制与移动代码读取 {@link #layoutOf}。
 * <p>技能面板与通灵师抽屉的内容尚未在此收集：在它们的绘制代码提供尺寸之前，{@link #contentsOf} 中两者都不存在。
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
     * {@code addChild} (the screen's {@code addDrawableChild}) after every other child init added.
     * 为 {@code screen} 新建区域；四个控件交给 {@code addChild}（界面的 {@code addDrawableChild}），排在 init 添加的其他子元素之后。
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

    /** The current layout of {@code screen}, or null on any other screen. / 当前布局；其他界面为 null。 */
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
        equipment.place(layout.equipment() == null ? null : layout.equipment().bounds());
        shop.place(layout.shop() == null ? null : layout.shop().bounds());
        action.place(layout.action() == null ? null : layout.action().bounds());
        return layout;
    }

    /**
     * The variable blocks of {@code screen} this frame: the visible shop entries (the current page only) and whether
     * the Bandit's page switch is present, the backpack row (always shown), the equipment panel with
     * {@code LimitedInventoryArmorSlots}' gate and its per-frame headset rule.
     * 本帧 {@code screen} 的可变内容：可见的商店商品（仅当前页）与强盗翻页按钮是否存在、背包行（始终显示）、按
     * {@code LimitedInventoryArmorSlots} 的门槛决定的装备面板及其逐帧的耳机格规则。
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
        return InventoryScreenLayout.Contents.DEFAULT
                .withShop(entries, pageSwitch ? 2 : 1)
                .withBackpackRow(true)
                .withEquipment(equipmentShown, headset);
    }
}
