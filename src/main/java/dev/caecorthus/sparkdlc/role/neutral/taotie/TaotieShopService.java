package dev.caecorthus.sparkdlc.role.neutral.taotie;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ShopStacks;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * The Taotie's shop (owner 2026-12-13): one row, 本能透视, {@link TaotieRules#INSTINCT_PRICE} coins through the Charisma
 * discount like every role coin row, no stock limit. Buying it adds {@link TaotieRules#INSTINCT_EXTENSION_TICKS} to the
 * Taotie's instinct window ({@link TaotieHeadPlayerComponent#extendInstinct}); while it is open, holding the instinct
 * key outlines every living player within 20 blocks (client {@code TaotieInstinctHooks}). Built on both sides from the
 * synced role alone, because Wathe buys by index; not gated on round state (Wathe caches stock while STARTING).
 * Appended, never cleared, so trait entries stay. A non-empty list is also what opens Wathe's shop for this neutral
 * ({@code ShopUtils.canAccessShop}); the money counter is {@link TaotieEconomyService}'s.
 * 饕餮的商店（所有者 2026-12-13）：只有一行「本能透视」，{@link TaotieRules#INSTINCT_PRICE} 金币（与所有职业金币商品一样经过
 * 魅力词条的折扣），不限购。购买后饕餮的透视时段增加 {@link TaotieRules#INSTINCT_EXTENSION_TICKS}
 * （{@link TaotieHeadPlayerComponent#extendInstinct}）；时段内按住本能键会描边 20 格内所有存活玩家（客户端
 * {@code TaotieInstinctHooks}）。两端只按已同步的身份构建，因为 Wathe 按下标购买；不依赖对局状态（Wathe 在 STARTING 阶段就
 * 缓存库存）。只追加不清空，词条商店条目得以保留。列表非空也正是 Wathe 为这个中立开放商店的条件
 * （{@code ShopUtils.canAccessShop}）；金币显示由 {@link TaotieEconomyService} 负责。
 */
public final class TaotieShopService {
    private static boolean registered;

    private TaotieShopService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(TaotieShopService::buildShopEntries);
    }

    private static void buildShopEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (player == null || !isTaotie(player)) {
            return;
        }
        context.addEntry(SparkTraitsApi.discountShopEntryForCharisma(player, instinctEntry()));
    }

    private static ShopEntry instinctEntry() {
        return new ShopEntry.Builder(
                TaotieRules.INSTINCT_ENTRY_ID,
                ShopStacks.display(Items.ENDER_EYE.getDefaultStack(), TaotieRules.INSTINCT_NAME_KEY),
                TaotieRules.INSTINCT_PRICE,
                ShopEntry.Type.TOOL
        ).onBuy(TaotieShopService::buyInstinct).build();
    }

    /**
     * Server purchase: a living Taotie that is not itself swallowed gets 10 s more; true charges the price, false
     * charges nothing. The action bar states the seconds now left.
     * 服务端购买：存活且自己未被吞下的饕餮获得额外 10 秒；返回 true 扣费，false 不扣费。动作栏显示当前剩余秒数。
     */
    private static boolean buyInstinct(PlayerEntity buyer) {
        if (!(buyer instanceof ServerPlayerEntity player) || !isTaotie(player)
                || !GameFunctions.isPlayerPlayingAndAlive(player) || NoellesTaotieSeekerBridge.isSwallowed(player)) {
            return false;
        }
        int seconds = TaotieHeadPlayerComponent.KEY.get(player).extendInstinct(player.getWorld().getTime());
        player.sendMessage(Text.translatable("message.sparkdlc.taotie_instinct.extended", seconds), true);
        return true;
    }

    private static boolean isTaotie(PlayerEntity player) {
        return TaotieRules.isTaotie(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }
}
