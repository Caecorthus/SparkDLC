package dev.caecorthus.sparkdlc.client.sabotage;

import dev.caecorthus.sparkdlc.sabotage.EngineEconomy;
import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.client.MinecraftClient;

/**
 * Wathe's shop while the engine is broken. The discounted number itself comes from {@code ShopEntry.price()} on the
 * client thread; the 商店 panel draws a discounted coin price in {@code READY_TEXT} green ({@link #discounted}; no
 * strikethrough of the old price), and this rebuilds an open shop when the bonus starts or ends, since the Charisma
 * trait's entries store the price they were built with. (The green used to be a tint of Wathe's price tag through a
 * mixin; the panel's own price label replaced that tag.)
 * 动力损毁期间的 Wathe 商店。折后的数字本身来自客户端线程上的 ShopEntry.price()；商店面板把打折的金币价格画成 READY_TEXT 绿色
 * （{@link #discounted}；不给原价划线），这里则在加成开始或结束时重建打开着的商店，因为魅力词条的条目保存的是构建时的价格。
 * （绿色过去通过 mixin 染在 Wathe 价签上；面板自己的价格标签取代了那个价签。）
 */
public final class EngineShopDisplay {
    private EngineShopDisplay() {
    }

    /**
     * Whether {@code entry}'s price is shown discounted by the engine bonus right now.
     * {@code entry} 的价格此刻是否显示为动力加成后的折扣价。
     */
    public static boolean discounted(ShopEntry entry) {
        return entry != null && EngineEconomy.shownDiscounted(entry);
    }

    /**
     * The bonus just started or ended: an open shop rebuilds its entries, exactly like a window resize does.
     * 加成刚开始或刚结束：打开着的商店重建条目，和调整窗口大小时完全一样。
     */
    static void refreshOpenShop(MinecraftClient client) {
        if (client.currentScreen instanceof LimitedInventoryScreen screen) {
            screen.resize(client, screen.width, screen.height);
        }
    }
}
