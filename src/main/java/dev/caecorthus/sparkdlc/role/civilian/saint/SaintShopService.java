package dev.caecorthus.sparkdlc.role.civilian.saint;

import dev.caecorthus.sparkdlc.role.civilian.saint.flash.HolyFlashInventoryRules;
import dev.doctor4t.wathe.api.event.ShopPurchase;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The Saint has no shop of her own; the carry limit still applies to other sources of Holy Flashes.
 * 圣徒没有专属商店；其他商店发放圣光弹仍受携带上限约束。
 */
public final class SaintShopService {
    /** Shown when the buyer already carries the limit. / 购买者已达携带上限时显示。 */
    public static final String CARRY_LIMIT_KEY = "message.sparkdlc.holy_flash.carry_limit";
    private static boolean registered;

    private SaintShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ShopPurchase.BEFORE.register(SaintShopService::beforePurchase);
    }

    /**
     * Deny-only carry limit for any shop entry that hands out a Holy Flash; never allows, so other listeners and
     * the default checks still run. Another listener answering first could skip it; the limit is then a soft cap.
     * 对任何发放圣光弹的商店条目执行只拒绝的携带上限；从不允许，因此其他监听器与默认检查照常运行。
     * 若其他监听器先返回结果则可能跳过本检查，此时上限只是软上限。
     */
    private static @Nullable ShopPurchase.PurchaseResult beforePurchase(ServerPlayerEntity player, ShopEntry entry,
                                                                        int index) {
        if (!HolyFlashInventoryRules.isHolyFlash(entry.getActualStack())) {
            return null;
        }
        return HolyFlashInventoryRules.atCarryLimit(HolyFlashInventoryRules.carried(player))
                ? ShopPurchase.PurchaseResult.deny(CARRY_LIMIT_KEY)
                : null;
    }
}
