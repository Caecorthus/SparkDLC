package dev.caecorthus.sparkdlc.client.inventory.shop;

import dev.caecorthus.sparkdlc.client.gui.card.InventoryCardPaint;
import dev.caecorthus.sparkdlc.client.gui.shop.ShopPages;
import dev.caecorthus.sparkdlc.client.gui.style.ExpressUi;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenLayout;
import dev.caecorthus.sparkdlc.client.inventory.layout.InventoryScreenZones;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * The 商店 panel of the in-round inventory: which of Wathe's {@code StoreItemWidget}s are shown, where, and the panel
 * under them. Wathe builds one widget per shop entry (index = purchase index, never changed here); {@link #place}
 * moves every shown one onto a well of {@link InventoryScreenLayout.ShopPanel} (the right column's top panel, 7 wells
 * to a row; icon, hitbox and hover follow {@code getX}/{@code getY}) and hides the rest, {@link #paint} draws the
 * panel, and {@link ShopEntryPainter} draws each entry.
 * <p>Two kinds of pages share the header arrows ({@link ShopPageArrowWidget}). The Bandit's semantic pages
 * ({@link ShopPages}: regular shop / workbench parts and rounds, remembered across reopening) decide which entries
 * belong to the shop at all; within the current one, entries that do not fit the rows above the 背包 panel go on
 * display pages (a client-only index, reset when the entry count or the semantic page changes, kept on the same
 * entries when a resize changes the page size). The arrows walk
 * the display pages of the regular page, then those of the workbench page. Display only: no click packet, purchase
 * index or role gate changes.
 * <p>局内背包的“商店”面板：Wathe 的哪些 {@code StoreItemWidget} 显示、显示在哪里，以及其下的面板。Wathe 为每个商品建一个
 * 控件（下标即购买下标，这里从不改动）；{@link #place} 把每个显示中的控件移到 {@link InventoryScreenLayout.ShopPanel}
 * 的凹槽上（右侧列最上方的面板，每行 7 个凹槽；图标、点击范围与悬停都跟随 {@code getX}/{@code getY}），其余隐藏；
 * {@link #paint} 绘制面板，{@link ShopEntryPainter} 绘制每个商品。
 * <p>两种分页共用标题栏箭头（{@link ShopPageArrowWidget}）。强盗的语义页（{@link ShopPages}：常规商品 / 改装配件与子弹，
 * 关闭重开后保持）决定哪些商品属于当前商店；在当前语义页内，放不进背包面板上方各行的商品进入显示页（仅客户端的序号，
 * 商品数或语义页变化时归零；界面缩放改变页大小时仍停在同一批商品上）。箭头先走常规页的各显示页，再走改装页的各显示页。仅为显示：不改点击数据包、购买下标或职业门槛。
 */
public final class InventoryShopPanel {
    private static final String TITLE_KEY = "screen.sparkdlc.inventory.shop";

    /** Display page within the current semantic page, and what it was counted for. / 当前语义页内的显示页及其对应的计数。 */
    private static int displayPage;
    private static int countedSemanticPage = Integer.MIN_VALUE;
    private static int countedEntries = -1;
    /** Entries a display page held when {@link #displayPage} was set. / 设定显示页时每个显示页的商品数。 */
    private static int countedPageSize = -1;

    private InventoryShopPanel() {
    }

    /**
     * The shop entries of a screen: all of them in purchase-index order, those on the current semantic page, and
     * whether the shop is split into the Bandit's two semantic pages.
     * 界面的商品：全部（按购买下标顺序）、当前语义页上的，以及商店是否分为强盗的两个语义页。
     */
    public record Entries(List<LimitedInventoryScreen.StoreItemWidget> all,
                          List<LimitedInventoryScreen.StoreItemWidget> onPage, boolean split) {
        /** Semantic pages: 2 for the Bandit's split shop, else 1. / 语义页数：强盗分页商店为 2，否则为 1。 */
        public int semanticPages() {
            return split ? 2 : 1;
        }

        /**
         * Entries the 商店 panel is laid out for: those on the current semantic page, but at least one while the shop
         * is split, so an empty semantic page (a Bandit shop of workbench entries only) still shows the panel and its
         * arrows to step back, as the former page switch did. / 商店面板布局所用的商品数：当前语义页上的商品数；但商店分页时
         * 至少为 1，使空的语义页（只有改装页商品的强盗商店）仍显示面板及可翻回的箭头，与原先的翻页按钮一致。
         */
        public int panelEntries() {
            return split ? Math.max(1, onPage.size()) : onPage.size();
        }
    }

    /**
     * Reads the shop entries of {@code screen}. The split follows the entries themselves (any workbench entry), not
     * their visibility, so it is the same before and after {@link #place} hides some.
     * 读取 {@code screen} 的商品。是否分页取决于商品本身（是否有改装页商品），与可见性无关，因此在 {@link #place} 隐藏部分商品
     * 前后结果相同。
     */
    public static Entries entries(Screen screen) {
        List<LimitedInventoryScreen.StoreItemWidget> all = new ArrayList<>();
        boolean split = false;
        for (Element child : screen.children()) {
            if (child instanceof LimitedInventoryScreen.StoreItemWidget entry) {
                all.add(entry);
                split |= ShopPages.pageOf(entry.entry) == 1;
            }
        }
        if (!split) {
            return new Entries(all, all, false);
        }
        List<LimitedInventoryScreen.StoreItemWidget> onPage = new ArrayList<>();
        int page = ShopPages.current();
        for (LimitedInventoryScreen.StoreItemWidget entry : all) {
            if (ShopPages.pageOf(entry.entry) == page) {
                onPage.add(entry);
            }
        }
        return new Entries(all, onPage, true);
    }

    /**
     * Moves the shown entries onto the shop wells and hides the others (other semantic page, other display page), and
     * places the header arrows. Called by {@code InventoryScreenZones.refresh} right after the layout is computed:
     * at the RETURN of {@code init} and at the head of every {@code render}, before anything is drawn or clicked.
     * 把显示中的商品移到商店凹槽上，隐藏其余商品（另一语义页、另一显示页），并放置标题栏箭头。由
     * {@code InventoryScreenZones.refresh} 在算出布局后立即调用：{@code init} 的 RETURN 处与每次 {@code render} 开头，
     * 早于任何绘制与点击。
     */
    public static void place(Screen screen, InventoryScreenLayout.Result layout) {
        InventoryScreenLayout.ShopPanel shop = layout.shop();
        Entries entries = entries(screen);
        Paging paging = shop == null ? null : paging(entries, shop);
        int first = paging == null ? 0 : displayPage * shop.pageSize();
        for (LimitedInventoryScreen.StoreItemWidget entry : entries.all()) {
            int slot = entries.onPage().indexOf(entry) - first;
            boolean shown = shop != null && slot >= 0 && slot < Math.min(shop.pageSize(), shop.wells().size());
            entry.visible = shown;
            entry.active = shown;
            if (shown) {
                // The well's outline is 1 px up-left of the 16 px item. 凹槽外框在 16 像素物品左上方 1 像素处。
                InventoryScreenLayout.Point well = shop.wells().get(slot);
                entry.setX(well.x() + 1);
                entry.setY(well.y() + 1);
            }
        }
        InventoryScreenLayout.Pages pages = shop == null ? null : shop.pages();
        for (Element child : screen.children()) {
            if (child instanceof ShopPageArrowWidget arrow) {
                if (pages == null) {
                    arrow.place(null, false, null);
                } else if (arrow.direction() == ExpressUi.Direction.PREVIOUS) {
                    arrow.place(pages.previous(), paging.index() > 0,
                            paging.previousCrosses() ? "shop.sparkdlc.page.regular" : null);
                } else {
                    arrow.place(pages.next(), paging.index() < paging.count() - 1,
                            paging.nextCrosses() ? "shop.sparkdlc.page.workbench" : null);
                }
            }
        }
    }

    /**
     * Draws the 商店 panel (frame, header, page text between the arrows) under the entries. The header's tail is the
     * currency legend ({@link ShopEntryPainter#balanceTail}: the coin and mana balances in the colours the prices use);
     * Wathe still draws its own money top right.
     * 在商品之下绘制“商店”面板（边框、标题、箭头之间的页码）。标题尾注为货币图例（{@link ShopEntryPainter#balanceTail}：
     * 以价格所用颜色显示金币与魔力余额）；Wathe 仍在右上角绘制自己的金币。
     */
    public static void paint(DrawContext context, TextRenderer font, Screen screen, InventoryScreenLayout.Result layout) {
        InventoryScreenLayout.ShopPanel shop = layout.shop();
        if (shop == null) {
            return;
        }
        InventoryScreenLayout.Rect box = shop.bounds();
        InventoryScreenLayout.Pages pages = shop.pages();
        int tailInset = pages == null ? 0 : InventoryScreenLayout.PAGE_TAIL_WIDTH + InventoryScreenLayout.GAP;
        Text legend = screen instanceof LimitedInventoryScreen inventory
                ? ShopEntryPainter.balanceTail(inventory.player, shown(entries(screen))) : null;
        ExpressUi.panel(context, font, box.x(), box.y(), box.width(), box.height(),
                Text.translatable(TITLE_KEY).getString(), legend, tailInset);
        if (pages != null) {
            Paging paging = paging(entries(screen), shop);
            String text = (paging.index() + 1) + "/" + paging.count();
            context.drawText(font, text, pages.text().x() - font.getWidth(text) / 2, pages.text().y(),
                    InventoryCardPaint.MUTED, false);
        }
    }

    /**
     * The entries on the display page now shown ({@link #place} runs at the head of every render, before the panel is
     * painted), so the header legend names only the currencies one can see. / 当前显示页上的商品（{@link #place} 在每次
     * 渲染开头、绘制面板之前运行），使标题图例只列出看得到的货币。
     */
    private static List<LimitedInventoryScreen.StoreItemWidget> shown(Entries entries) {
        List<LimitedInventoryScreen.StoreItemWidget> shown = new ArrayList<>();
        for (LimitedInventoryScreen.StoreItemWidget entry : entries.onPage()) {
            if (entry.visible) {
                shown.add(entry);
            }
        }
        return shown;
    }

    /**
     * One step of the header arrows on {@code screen}: the next or previous display page, or across to the other
     * semantic page of the Bandit's shop (its first display page going forward, its last going back). The entries move
     * at the next refresh. / 标题栏箭头走一步：下一/上一显示页，或跨到强盗商店的另一语义页（向前到其第一显示页，向后到其最后
     * 一显示页）。商品在下一次刷新时移动。
     */
    static void step(Screen screen, ExpressUi.Direction direction) {
        InventoryScreenLayout.Result layout = InventoryScreenZones.layoutOf(screen);
        if (layout == null || layout.shop() == null) {
            return;
        }
        InventoryScreenLayout.ShopPanel shop = layout.shop();
        Entries entries = entries(screen);
        Paging paging = paging(entries, shop);
        if (direction == ExpressUi.Direction.NEXT) {
            if (displayPage + 1 < shop.pageCount()) {
                displayPage++;
            } else if (paging.nextCrosses()) {
                ShopPages.toggle();
                remember(entries, 0);
            }
        } else if (displayPage > 0) {
            displayPage--;
        } else if (paging.previousCrosses()) {
            ShopPages.toggle();
            remember(entries, Integer.MAX_VALUE);
        }
    }

    /**
     * After a semantic page switch: count the new page and start on display page {@code page} of it (clamped at the
     * next refresh), so the reset on a count change does not undo it. / 语义页切换后：记下新页的计数并从其第
     * {@code page} 个显示页开始（下次刷新时夹紧），避免计数变化的归零把它撤销。
     */
    private static void remember(Entries entries, int page) {
        int semantic = ShopPages.current();
        int count = 0;
        for (LimitedInventoryScreen.StoreItemWidget entry : entries.all()) {
            if (ShopPages.pageOf(entry.entry) == semantic) {
                count++;
            }
        }
        countedSemanticPage = semantic;
        countedEntries = count;
        displayPage = page;
    }

    /**
     * Where the arrows are: {@code index} of {@code count} pages over both semantic pages, and whether the first or
     * last display page of the current semantic page steps across to the other.
     * 箭头所处位置：两语义页合计 {@code count} 页中的第 {@code index} 页，以及当前语义页的首/末显示页是否会跨到另一语义页。
     */
    record Paging(int index, int count, boolean previousCrosses, boolean nextCrosses) {
    }

    /**
     * Clamps the display page (resetting it on a new count or semantic page; on a new page size, a resize, moving to
     * the page that holds the first entry shown before) and locates it.
     * 夹紧显示页（商品数或语义页变化时归零；页大小变化即界面缩放时，改到包含原先第一个显示商品的那一页）并定位。
     */
    private static Paging paging(Entries entries, InventoryScreenLayout.ShopPanel shop) {
        int semantic = entries.split() ? ShopPages.current() : -1;
        int count = entries.onPage().size();
        if (semantic != countedSemanticPage || count != countedEntries) {
            countedSemanticPage = semantic;
            countedEntries = count;
            displayPage = 0;
        } else if (countedPageSize > 0 && countedPageSize != shop.pageSize() && displayPage != Integer.MAX_VALUE) {
            displayPage = displayPage * countedPageSize / shop.pageSize();
        }
        countedPageSize = shop.pageSize();
        displayPage = Math.max(0, Math.min(displayPage, shop.pageCount() - 1));
        if (!entries.split()) {
            return new Paging(displayPage, shop.pageCount(), false, false);
        }
        int other = shop.pagesFor(entries.all().size() - count);
        boolean workbench = semantic == 1;
        int before = workbench ? other : 0;
        return new Paging(before + displayPage, shop.pageCount() + other, workbench && displayPage == 0,
                !workbench && displayPage == shop.pageCount() - 1);
    }
}
