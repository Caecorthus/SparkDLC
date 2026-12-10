package dev.caecorthus.sparkdlc.role.civilian.junker;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * 拾荒者 shop (owner 2026-12-09): "search cooldown −30 s" for {@link JunkerRules#COOLDOWN_CUT_PRICE} coins and the
 * 解剖袋 Dissection Bag for {@link JunkerRules#DISSECTION_BAG_PRICE}. The coins come from trading loot in
 * ({@link JunkerLootSpend}). Added on both sides for the exact role (Wathe builds the list on both sides and buys by
 * index, so the gate ignores the running state) and passed through the Charisma trait's discount like the other
 * civilian shops. Having an entry is also what lets the Ragpicker open the shop and see the money HUD.
 * 拾荒者商店（所有者 2026-12-09）：“搜刮冷却 −30 秒”（{@link JunkerRules#COOLDOWN_CUT_PRICE} 金币）与解剖袋
 * （{@link JunkerRules#DISSECTION_BAG_PRICE} 金币）。金币来自把战利品换成钱（{@link JunkerLootSpend}）。在两端按确切
 * 职业加入（Wathe 在两端构建列表并按下标购买，因此门槛不看运行状态），并像其他平民商店一样经过魅力词条的折扣。有条目
 * 本身就让拾荒者能打开商店并看到金币 HUD。
 */
final class JunkerShopService {
    private static boolean registered;

    private JunkerShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(JunkerShopService::buildEntries);
    }

    private static void buildEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (player == null || !JunkerRules.isRagpicker(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, cooldownCut()));
    }

    /**
     * Takes {@link JunkerRules#COOLDOWN_CUT_TICKS} off the running search cooldown at once. Wathe runs {@code onBuy}
     * before taking the coins, so returning false (no cooldown left, not a living ragpicker) refuses the purchase for
     * free.
     * 立即从当前搜刮冷却中减去 {@link JunkerRules#COOLDOWN_CUT_TICKS} 刻。Wathe 在扣钱之前执行 {@code onBuy}，因此返回
     * false（已无冷却、不是存活的拾荒者）即免费拒绝购买。
     */
    private static ShopEntry cooldownCut() {
        ItemStack display = new ItemStack(Items.CLOCK);
        display.set(DataComponentTypes.CUSTOM_NAME, Text.translatable("shop.sparkdlc.ragpicker.cooldown_cut"));
        return new ShopEntry.Builder(JunkerRules.COOLDOWN_CUT_ENTRY_ID, display, JunkerRules.COOLDOWN_CUT_PRICE,
                ShopEntry.Type.TOOL)
                .onBuy(buyer -> {
                    if (!(buyer instanceof ServerPlayerEntity ragpicker)
                            || !JunkerRules.isRagpicker(GameWorldComponent.KEY.get(ragpicker.getWorld()).getRole(ragpicker))
                            || !GameFunctions.isPlayerPlayingAndAlive(ragpicker)) {
                        return false;
                    }
                    JunkerPlayerComponent component = JunkerPlayerComponent.KEY.get(ragpicker);
                    Long ready = JunkerRules.readyTickAfterCut(component.getSearchReadyTick(),
                            ragpicker.getServerWorld().getTime());
                    if (ready == null) {
                        return false;
                    }
                    component.setSearchReadyTick(ready);
                    return true;
                })
                .build();
    }
}
