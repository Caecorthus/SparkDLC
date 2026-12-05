package dev.caecorthus.sparkdlc.client.gui.shop;

import dev.caecorthus.sparkdlc.role.killer.bandit.BanditRevolverRules;
import dev.doctor4t.wathe.util.ShopEntry;

/**
 * Client-only split of a Wathe shop into two semantic pages: the Bandit's parts and rounds (seven more entries) go on
 * a second page, reached with the 商店 panel's header arrows ({@code InventoryShopPanel}, which also adds display pages
 * when a page's entries do not fit the rows above the 背包 panel). Purely presentational: the entry list and the purchase indexes are
 * untouched. The page survives closing and reopening the inventory.
 * 仅客户端把 Wathe 商店分成两个语义页：强盗的配件与子弹（多出的七个商品）放到第二页，通过“商店”面板标题栏的箭头翻到
 * （{@code InventoryShopPanel}；某页的商品放不进背包面板上方的各行时，它还会再分出显示页）。纯展示：商品列表与购买下标都不变。关闭再打开背包时保持在
 * 刚才那一页。
 */
public final class ShopPages {
    private static int page;

    private ShopPages() {
    }

    /** 0 for the regular shop, 1 for the workbench page. / 0 为常规商店，1 为改装页。 */
    public static int pageOf(ShopEntry entry) {
        return entry.id().startsWith(BanditRevolverRules.SHOP_ENTRY_PREFIX) ? 1 : 0;
    }

    public static int current() {
        return page;
    }

    public static void toggle() {
        page = page == 0 ? 1 : 0;
    }
}
