package dev.caecorthus.sparkdlc.role.jiahao.sphinxhao;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.trait.api.TraitShopEntries;
import dev.doctor4t.wathe.api.event.BuildShopEntries;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.ShopPurchase;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import java.util.List;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * Sphinx Hao's shop and coin counter. Wathe's shop only knows coins, so this follows 泽渡可可's lightstick (Riftwalker
 * Rift Gate pattern): one 0-coin entry, 拳头子弹, whose {@code onBuy} charges {@link SphinxHaoRules#FIST_AMMO_PRICE}
 * hao on the server atomically with the insert into a shown slot (the hotbar, or the limited inventory's second
 * row; refunded if the insert fails), with unlimited stock, and a
 * deny-only {@code ShopPurchase.BEFORE} that explains a refusal and never allows. The list is rebuilt on both sides
 * from the exact synced role only, keeping trait shop entries. The ammo item is
 * {@code SparkDlcItems.sphinxHaoFistAmmo()}. The client labels the price in hao through {@code ShopCurrencyTexts}.
 * <p>Its coins are the shared good-role money ({@code RoleEconomyRules}, owner 2026-12-16 "狮身豪也给金币"): +50 per
 * task, counter shown while it lives. {@code CanSeeMoney} answers DENY only for a dead one, the Insider's and the
 * Sniper's contract: with no answer Wathe falls back to shop access, which this role-built shop keeps after death.
 * Hao is separate from coins and drawn by its own HUD in the bottom-right corner.
 * 狮身豪的商店与金币计数。Wathe 商店只认金币，因此沿用泽渡可可应援棒（隙行者裂隙门模式）：唯一的 0 金币条目“拳头子弹”，在
 * 服务端的 {@code onBuy} 中扣除 {@link SphinxHaoRules#FIST_AMMO_PRICE} 豪度值，并与放入显示栏位（快捷栏，或受限物品栏的第二行）原子执行（放入失败则退还），
 * 库存不限；{@code ShopPurchase.BEFORE} 只负责说明拒绝原因、从不允许。列表在两端只按已同步的精确职业重建，并保留词条商店
 * 条目。子弹物品即 {@code SparkDlcItems.sphinxHaoFistAmmo()}。客户端通过 {@code ShopCurrencyTexts} 以豪度值显示价格。
 * <p>它的金币就是通用的好人职业金币（{@code RoleEconomyRules}，所有者 2026-12-16“狮身豪也给金币”）：每个任务 +50，存活时
 * 显示计数。{@code CanSeeMoney} 只对已死亡的狮身豪返回 DENY，与内应、狙击手的约定相同：不作答时 Wathe 退回商店访问规则，而这个
 * 按职业构建的商店在死亡后仍然存在。豪度值与金币互不相干，由它自己的 HUD 画在右下角。
 */
public final class SphinxHaoShopService {
    private static final int DESCRIPTION_COLOR = 0x808080;
    private static boolean registered;

    private SphinxHaoShopService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BuildShopEntries.EVENT.register(SphinxHaoShopService::buildEntries);
        ShopPurchase.BEFORE.register(SphinxHaoShopService::beforePurchase);
        CanSeeMoney.EVENT.register(player -> SphinxHaoParticipation.isSphinxHao(player)
                && GameWorldComponent.KEY.get(player.getWorld()).isPlayerDead(player.getUuid())
                ? CanSeeMoney.Result.DENY : null);
    }

    private static void buildEntries(PlayerEntity player, BuildShopEntries.ShopContext context) {
        if (!SphinxHaoParticipation.isSphinxHao(player)) {
            return;
        }
        List<ShopEntry> preservedTraitEntries = TraitShopEntries.capture(context);
        context.clearEntries();
        context.addEntry(fistAmmoEntry(SparkDlcItems.sphinxHaoFistAmmo()));
        TraitShopEntries.restore(context, preservedTraitEntries);
    }

    static ShopEntry fistAmmoEntry(Item ammo) {
        return new ShopEntry.Builder(
                SphinxHaoRules.FIST_AMMO_SHOP_ENTRY_ID,
                displayStack(ammo),
                0,
                ShopEntry.Type.WEAPON
        ).onBuy(buyer -> buyer instanceof ServerPlayerEntity serverBuyer && buyFistAmmo(serverBuyer))
                .build();
    }

    /** Blind/Fiend shop precedent: a plain name and one grey, non-italic lore line. / 沿用盲人/魔人商店：普通名称与一行灰色非斜体说明。 */
    private static ItemStack displayStack(Item ammo) {
        ItemStack display = new ItemStack(ammo);
        display.set(DataComponentTypes.ITEM_NAME, Text.translatable(SphinxHaoShopRules.NAME_KEY));
        display.set(DataComponentTypes.LORE, new LoreComponent(List.of(
                Text.translatable(SphinxHaoShopRules.DESCRIPTION_KEY)
                        .styled(style -> style.withItalic(false).withColor(DESCRIPTION_COLOR)))));
        return display;
    }

    /**
     * Deny-only: the fist-ammo entry and the exact role first (everything else returns null untouched), then the
     * readable refusal; never allow. {@code onBuy} stays the authoritative backstop.
     * 只拒绝：先判拳头子弹条目与精确职业（其余一律原样返回 null），再给出可读的拒绝原因；从不允许。{@code onBuy} 仍是权威的
     * 最后防线。
     */
    private static @Nullable ShopPurchase.PurchaseResult beforePurchase(ServerPlayerEntity player, ShopEntry entry,
                                                                        int index) {
        if (!SphinxHaoRules.FIST_AMMO_SHOP_ENTRY_ID.equals(entry.id()) || !SphinxHaoParticipation.isSphinxHao(player)) {
            return null;
        }
        String denial = SphinxHaoShopRules.fistAmmoDenial(mayBuy(player), hasRoom(player),
                SphinxHaoPlayerComponent.KEY.get(player).hao());
        return denial == null ? null : ShopPurchase.PurchaseResult.deny(denial);
    }

    /**
     * Server purchase on the server thread: role and liveness, room in a shown slot (an ammo stack it joins or an empty
     * slot; {@link LimitedInventoryDelivery#hasRoomFor}), then the hao; the hao is refunded if the insert fails after
     * all.
     * 服务端线程上的购买：职业与存活、显示栏位有空间（可并入的弹药堆或空栏位；{@link LimitedInventoryDelivery#hasRoomFor}）、然后扣豪度值；放入
     * 最终失败时退还豪度值。
     */
    static boolean buyFistAmmo(ServerPlayerEntity buyer) {
        if (!SphinxHaoParticipation.isSphinxHao(buyer)) {
            return false;
        }
        SphinxHaoPlayerComponent state = SphinxHaoPlayerComponent.KEY.get(buyer);
        String denial = SphinxHaoShopRules.fistAmmoDenial(mayBuy(buyer), hasRoom(buyer), state.hao());
        if (denial != null) {
            buyer.sendMessage(Text.translatable(denial), true);
            return false;
        }
        if (!state.spendHao(SphinxHaoRules.FIST_AMMO_PRICE)) {
            return false;
        }
        if (!LimitedInventoryDelivery.insertInShownSlot(buyer, new ItemStack(SparkDlcItems.sphinxHaoFistAmmo()))) {
            state.addHao(SphinxHaoRules.FIST_AMMO_PRICE);
            return false;
        }
        return true;
    }

    private static boolean mayBuy(ServerPlayerEntity buyer) {
        return GameFunctions.isPlayerPlayingAndAlive(buyer) && !buyer.isSpectator();
    }

    private static boolean hasRoom(PlayerEntity player) {
        return LimitedInventoryDelivery.hasRoomFor(player, new ItemStack(SparkDlcItems.sphinxHaoFistAmmo()));
    }
}
