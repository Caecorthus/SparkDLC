package dev.caecorthus.sparkdlc.client.sabotage;

import dev.doctor4t.wathe.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.MinecraftClient;

/**
 * Wathe's shop while the engine is broken. The discounted number itself comes from {@code ShopEntry.price()} on the
 * client thread and is drawn in the same gold as every coin price (owner, 2026-12-01: the currency is told by colour,
 * so the discount no longer has a green of its own); this rebuilds an open shop when the bonus starts or ends, since
 * the Charisma trait's entries store the price they were built with.
 * 动力损毁期间的 Wathe 商店。折后的数字本身来自客户端线程上的 ShopEntry.price()，与所有金币价同为金色（所有者 2026-12-01：
 * 货币由颜色区分，折扣不再有自己的绿色）；这里在加成开始或结束时重建打开着的商店，因为魅力词条的条目保存的是构建时的价格。
 */
public final class EngineShopDisplay {
    private EngineShopDisplay() {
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
