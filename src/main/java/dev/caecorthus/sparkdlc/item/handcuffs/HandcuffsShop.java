package dev.caecorthus.sparkdlc.item.handcuffs;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ShopStacks;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * The shop row of the Handcuffs (owner 2026-12-16: "嘉豪/警职商店新增手铐"). The row belongs to the roles,
 * not to the item: every Team Jiahao and police role is sold the cuffs ({@link HandcuffsRules#isLawRole}), whoever
 * holds a pair may use it.
 * 手铐的商店条目（所有者 2026-12-16）。条目属于职业而非物品：手铐卖给所有嘉豪阵营与警职职业（{@link HandcuffsRules#isLawRole}），
 * 而任何持有者都能使用。
 */
public final class HandcuffsShop {
    private HandcuffsShop() {
    }

    /**
     * Appends the cuffs to the final shop list of a law role, after every other step, so no earlier index moves. A law
     * role with no shop of its own gets a shop with this one row. The shop timers are independent of the use cooldown.
     * Asked on both sides, because purchases resolve by index; the role and the dead list are synced. A dead player gets no row:
     * Wathe shows the coins of whoever has a shop, and the dead of these roles had none before.
     * 把手铐追加到嘉豪或警职职业最终商店列表的末尾，排在其他所有步骤之后，此前的下标都不变。自己没有商店的此类职业会得到只有这
     * 一个条目的商店。购买冷却与使用冷却相互独立。两端都会询问，因为购买按下标解析；职业与死亡名单都已同步。
     * 死亡玩家不会得到该条目：Wathe 会向有商店的人显示金币，而这些职业的死者此前没有商店。
     */
    public static List<ShopEntry> appendToFinalEntries(PlayerEntity player, List<ShopEntry> entries) {
        if (player == null || entries == null) {
            return entries;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        if (!HandcuffsRules.isLawRole(game.getRole(player)) || game.isPlayerDead(player.getUuid())) {
            return entries;
        }
        for (ShopEntry entry : entries) {
            if (HandcuffsRules.SHOP_ENTRY_ID.equals(entry.id())) {
                return entries;
            }
        }
        // Display components stay off the purchased stack. / 展示用组件不进入实际购买的物品堆。
        ShopEntry cuffs = new ShopEntry.Builder(HandcuffsRules.SHOP_ENTRY_ID,
                ShopStacks.display(SparkDlcItems.handcuffs().getDefaultStack(), "shop.sparkdlc.handcuffs"),
                HandcuffsRules.SHOP_PRICE, ShopEntry.Type.TOOL)
                .actualStack(SparkDlcItems.handcuffs().getDefaultStack())
                .initialCooldown(HandcuffsRules.OPENING_COOLDOWN_TICKS)
                .cooldown(HandcuffsRules.PURCHASE_COOLDOWN_TICKS)
                .build();
        List<ShopEntry> result = new ArrayList<>(entries);
        result.add(SparkTraitsApi.discountShopEntryForCharisma(player, cuffs));
        return result;
    }
}
