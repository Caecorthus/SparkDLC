package dev.caecorthus.sparkdlc.tablet;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingPayment;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.doctor4t.wathe.index.WatheSounds;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.function.BooleanSupplier;

/**
 * The server half of the tablet's medical shop ({@link TabletMedicalShopRules}): one purchase per
 * {@code BuyTabletMedicalC2SPacket}. The client only names the item; everything else is decided here.
 * 平板医疗商城的服务端部分（{@link TabletMedicalShopRules}）：每个 BuyTabletMedicalC2SPacket 一次购买。客户端只指明物品，
 * 其余一切在此判定。
 *
 * <p>A purchase needs a carried tablet (hotbar or second row, the tablet's own access rule), the {@link TabletFeature#MEDICAL} section
 * right now ({@link TabletChannelResolver#features}: health mode on, playing and alive), and a buyer who is neither a
 * spectator nor a restricted Wraith (the vending machine's buyer rule). It is charged like the vending machine's coin
 * offers ({@link VendingPayment}, COIN: personal coins, then the killer team purse, exactly as Wathe's shop debit) and
 * delivered like Wathe's shop, to a free hotbar slot or, in the limited inventory, the shown second row
 * ({@link LimitedInventoryDelivery#insertInShownSlot}); the delivery runs before the debit, so a full
 * inventory costs nothing. A creative-mode buyer pays nothing, as at the vending machine. No Wathe shop-purchase event
 * fires, as for the vending machine.
 * 购买需要携带平板（快捷栏或第二行，平板自身的持有规则）、此刻拥有 {@link TabletFeature#MEDICAL} 分区（{@link TabletChannelResolver#features}：
 * 血量模式开启且局内存活），且买家既不是旁观者也不是受限亡魂（与售货机的买家规则相同）。扣款方式与售货机的金币商品相同
 * （{@link VendingPayment}，COIN：先个人金币，再杀手团队钱包，与 Wathe 商店扣款完全一致），发货方式与 Wathe 商店相同
 * （放进空快捷栏位，受限物品栏中也可放进显示的第二行；{@link LimitedInventoryDelivery#insertInShownSlot}）；发货先于扣款，
 * 因此背包已满时不花一分钱。创造模式买家免费，与售货机相同。与售货机一样，不触发 Wathe 的商店购买事件。</p>
 */
public final class TabletMedicalShopService {
    private static final String MESSAGE = "message.sparkdlc.tablet.medical.";

    private TabletMedicalShopService() {
    }

    /**
     * One purchase of the item whose published {@code MedicalKind} id is {@code kindId}; an unknown id is ignored.
     * Answers with an action-bar line and Wathe's shop sound. Runs on the server thread.
     * 购买一件已发布 MedicalKind id 为 kindId 的物品；未知 id 直接忽略。以动作栏提示与 Wathe 商店音效作答。在服务端线程运行。
     */
    public static void buy(ServerPlayerEntity player, String kindId) {
        MedicalKind kind = TabletMedicalShopRules.byId(kindId);
        if (kind == null) {
            return;
        }
        if (!TabletAccess.carriesTablet(player)) {
            player.sendMessage(Text.translatable("message.sparkdlc.tablet.no_tablet"), true);
            return;
        }
        boolean success = purchase(player, kind);
        player.playSoundToPlayer(success ? WatheSounds.UI_SHOP_BUY : WatheSounds.UI_SHOP_BUY_FAIL,
                SoundCategory.PLAYERS, 1.0F, 1.0F);
    }

    private static boolean purchase(ServerPlayerEntity player, MedicalKind kind) {
        if (player.isSpectator() || SparkRoleApi.isWraithRestricted(player)
                || !TabletChannelResolver.features(player).contains(TabletFeature.MEDICAL)) {
            return fail(player, "closed");
        }
        ItemStack goods = new ItemStack(SparkDlcItems.medicalItem(kind));
        Text name = goods.getName();
        int price = TabletMedicalShopRules.price(kind);
        // Whether the delivery ran and whether the goods went in: a payment that refused before delivering is "not
        // enough coins", one whose delivery found no free slot is "no room" (and charged nothing).
        // 发货是否执行过以及货物是否放入：在发货前就拒绝的扣款是“金币不足”，发货时找不到空位的是“没有空位”（且未扣款）。
        boolean[] attempted = {false};
        BooleanSupplier delivery = () -> {
            attempted[0] = true;
            return LimitedInventoryDelivery.insertInShownSlot(player, goods);
        };
        boolean free = player.isCreative();
        if (!free && VendingPayment.balance(player, VendingCurrency.COIN) < price) {
            return fail(player, "not_enough");
        }
        boolean paid = free ? delivery.getAsBoolean() : VendingPayment.pay(player, VendingCurrency.COIN, price, delivery);
        if (!paid) {
            return fail(player, attempted[0] ? "no_room" : "not_enough");
        }
        player.sendMessage(Text.translatable(MESSAGE + "bought", name).formatted(Formatting.GREEN), true);
        return true;
    }

    private static boolean fail(ServerPlayerEntity player, String key) {
        player.sendMessage(Text.translatable(MESSAGE + key).formatted(Formatting.RED), true);
        return false;
    }
}
