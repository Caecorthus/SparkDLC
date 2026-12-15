/*
 * The sewer ticket office, re-created on its cut_copper substitute. The archived block entity is
 * the whole shop: Price and Currency of one pass, MaxPurchases per player, Uses of credit a pass
 * is sold with, and the TicketId/TicketName pair the matching gates demand. The sample this
 * adaptation was measured against (the xiashuidao template, export of the source world) reads
 * Price 350, Currency money, MaxPurchases 2, Uses 325, TicketName 神秘信物.
 *
 * 下水道售票处，在其 cut_copper 替代方块上重建。归档方块实体就是整个商店：一张票的 Price 与
 * Currency、每位玩家的 MaxPurchases 上限、票售出时携带的 Uses 额度，以及配套闸机要求的
 * TicketId/TicketName 对。本适配层测量的样本（xiashuidao 模板，源世界的导出）为 Price 350、
 * Currency money、MaxPurchases 2、Uses 325、TicketName 神秘信物。
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.block.vending.VendingPayment;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import java.util.HashMap;
import java.util.UUID;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

/**
 * One ticket office of one round. {@code MaxPurchases} limits what each player may buy in this
 * round (the count is per-instance memory on purpose: a fresh copy of the map starts every
 * player at zero again, and no archived counter is ever consulted or written). {@code Uses} is
 * stamped onto each pass as its opening credit — the archived 325 reads as the uses one pass is
 * good for, not as office stock, since the office stores it where the ticket's own data would
 * live and the per-player cap makes stock semantics unreachable in practice.
 * <p>
 * 一局中的一台售票处。{@code MaxPurchases} 限制每位玩家在本局内的购买量（计数刻意放在实例内存中：
 * 地图的新副本让每位玩家从零开始，归档计数从不被读取或写回）。{@code Uses} 作为开闸额度压印到每张
 * 票上——归档值 325 应读作一张票可用的次数而非售票处库存，因为它存放在票据自身数据所在的位置，
 * 且按人购买上限使库存语义在实践中无法到达。
 */
final class SceneTicketOffice {
    private final ServerWorld world;
    private final BlockPos pos;
    private final int price;
    private final String currencyName;
    private final VendingCurrency currency;
    private final int maxPurchases;
    private final int usesPerTicket;
    private final String ticketId;
    private final String ticketName;
    private final Map<UUID, Integer> purchases = new HashMap<>();

    private SceneTicketOffice(ServerWorld world, BlockPos pos, NbtCompound entity) {
        this.world = world;
        this.pos = pos;
        this.price = MathHelper.clamp(entity.getInt("Price"), 0, VendingOffer.MAX_PRICE);
        this.currencyName = entity.getString("Currency");
        this.currency = SceneCommerce.mapCurrency(this.currencyName);
        // Absent or negative means unlimited, as in OriginalTicketOfficeBlock. / 缺省或负数即不限购，与 OriginalTicketOfficeBlock 一致。
        this.maxPurchases = entity.contains("MaxPurchases") ? entity.getInt("MaxPurchases") : -1;
        this.usesPerTicket = entity.getInt("Uses");
        this.ticketId = entity.getString("TicketId");
        this.ticketName = entity.getString("TicketName");
    }

    static SceneTicketOffice parse(ServerWorld world, BlockPos pos, NbtCompound marker) {
        return new SceneTicketOffice(world, pos, marker.getCompound("originalEntity"));
    }

    /**
     * Sells one pass: refuses the unconfigured (no ticket identity), the over-limit, the
     * unsupported currency and the short purse honestly; the charge and the delivery stay atomic
     * through the vending payment seam, exactly like the vending machine adaptation.
     * 售出一张票：如实拒绝未配置（无票据身份）、超限、货币不支持与余额不足；扣费与交付经由售货支付
     * seam 保持原子，与售货机适配层完全一致。
     */
    boolean use(ServerPlayerEntity player) {
        if (ticketId.isEmpty()) {
            player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.ticket_office_unconfigured")
                    .formatted(Formatting.RED), true);
            return true;
        }
        int bought = purchases.getOrDefault(player.getUuid(), 0);
        if (maxPurchases >= 0 && bought >= maxPurchases) {
            player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.ticket_office_limit", maxPurchases)
                    .formatted(Formatting.RED), true);
            return true;
        }
        if (currency == null) {
            player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.ticket_office_unsupported", currencyName)
                    .formatted(Formatting.RED), true);
            return true;
        }
        boolean sold = VendingPayment.pay(player, currency, price,
                () -> LimitedInventoryDelivery.insertInShownSlot(player,
                        SceneTicket.create(ticketId, usesPerTicket, ticketName)));
        if (!sold) {
            player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.cannot_buy")
                    .formatted(Formatting.RED), true);
            return true;
        }
        purchases.put(player.getUuid(), bought + 1);
        player.playSoundToPlayer(SoundEvents.BLOCK_DISPENSER_DISPENSE, SoundCategory.BLOCKS, 0.8F, 1.2F);
        player.sendMessage(Text.translatable("message.sparkdlc.scene_devices.ticket_office_bought",
                ticketName.isEmpty() ? ticketId : ticketName, bought + 1, maxPurchases >= 0 ? String.valueOf(maxPurchases) : "∞").formatted(Formatting.GREEN), true);
        return true;
    }

}
