package dev.caecorthus.sparkdlc.block.vending;

import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.net.BuyFromVendingMachineC2SPacket;
import dev.caecorthus.sparkdlc.net.SaveVendingMachineC2SPacket;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import dev.caecorthus.sparkdlc.round.mapreset.api.MapEditScreenEdits;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * The vending machine on the server: who may edit and buy, the screen round trips and the purchase itself. The rules
 * ({@link #mayEdit}, {@link #savePage}, {@link #purchase}) also serve the merchants ({@code merchant.MerchantService}).
 * <ul>
 *   <li>Editing: only a creative-mode operator (permission level 2, the rule of command blocks and of the shining
 *   neon pillar), by sneak-right-clicking with an empty hand. The editor saves page by page.</li>
 *   <li>Buying: a player who is playing and alive in a running round, not a restricted wraith. A creative-mode player
 *   may also buy, for free, so a map maker can try a machine outside a round.</li>
 *   <li>A purchase checks reach, the slot and that the offer is still the one the buyer saw, charges the currency
 *   ({@link VendingPayment}) and puts a copy of the stack into a free hotbar slot as Wathe's shop does, or, in the
 *   limited inventory, into the shown second row ({@link LimitedInventoryDelivery#insertInShownSlot}); without room
 *   nothing is charged. Stock is unlimited.</li>
 * </ul>
 * 服务端的售货机：谁能编辑与购买、界面往返以及购买本身。其中的规则（{@link #mayEdit}、{@link #savePage}、{@link #purchase}）
 * 也供商人使用（{@code merchant.MerchantService}）。
 * <ul>
 *   <li>编辑：只有创造模式管理员（权限等级 2，与命令方块及闪烁霓虹灯柱的规则相同）空手潜行右键。编辑界面逐页保存。</li>
 *   <li>购买：正在进行的对局中参与且存活、且不是受限亡魂的玩家。创造模式玩家也可以免费购买，便于地图作者在对局外试用。</li>
 *   <li>一次购买会校验距离、货位以及商品仍是买家看到的那件，扣除货币（{@link VendingPayment}），并按 Wathe 商店的方式把物品堆
 *   副本放进空快捷栏位，受限物品栏中也可放进显示的第二行（{@link LimitedInventoryDelivery#insertInShownSlot}）；没有空位
 *   时不扣费。库存不限。</li>
 * </ul>
 */
public final class VendingMachineService {
    /** Extra reach allowed past the player's block interaction range, as vanilla's own checks. / 在玩家方块交互距离之外额外允许的距离，与原版检查一致。 */
    private static final double REACH_SLACK = 1.0;
    private static final String NOTICE = "gui.sparkdlc.vending_machine.notice.";

    private VendingMachineService() {
    }

    public static boolean mayEdit(PlayerEntity player) {
        return player.isCreativeLevelTwoOp();
    }

    /** Free purchases outside the rules of a round. / 不受对局规则约束的免费购买。 */
    public static boolean buysForFree(PlayerEntity player) {
        return player.isCreative();
    }

    static boolean mayBuy(ServerPlayerEntity player) {
        return buysForFree(player) || (GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator()
                && !SparkRoleApi.isWraithRestricted(player));
    }

    static void openShop(ServerPlayerEntity player, ServerWorld world, BlockPos lower) {
        VendingMachineBlockEntity machine = machine(world, lower);
        if (machine != null) {
            send(player, lower, VendingMachineViewS2CPacket.Mode.OPEN_SHOP, machine, null);
        }
    }

    static void openEditor(ServerPlayerEntity player, ServerWorld world, BlockPos lower) {
        VendingMachineBlockEntity machine = machine(world, lower);
        if (machine != null && mayEdit(player)) {
            send(player, lower, VendingMachineViewS2CPacket.Mode.OPEN_EDITOR, machine, null);
        }
    }

    /**
     * Saves one page of the editor's goods (see {@link SaveVendingMachineC2SPacket}). Runs on the server thread. The
     * sender, reach, block and page bounds are checked again; the offers are sanitized when the machine stores them.
     * The "saved" line is shown once, for the last page.
     * 保存编辑界面的一页货品（见 {@link SaveVendingMachineC2SPacket}）。在服务端线程运行。重新校验发送者、距离、方块与页的范围；
     * 商品在存入售货机时被夹紧。“已保存”提示只在最后一页时显示一次。
     */
    public static void save(ServerPlayerEntity player, SaveVendingMachineC2SPacket payload) {
        if (!mayEdit(player)) {
            return;
        }
        VendingMachineBlockEntity machine = reachableMachine(player, payload.pos());
        if (machine != null) {
            savePage(player, machine, payload.start(), payload.total(), payload.page());
        }
    }

    /**
     * One page written into {@code stock} from slot {@code start}, the stock resized to {@code total}. The caller has
     * checked that the player may edit it and reaches it.
     * 把一页从 {@code start} 号货位起写入 {@code stock}，并把货品调整为 {@code total} 个货位。调用方已确认玩家有权编辑且够得到。
     */
    public static void savePage(ServerPlayerEntity player, VendingStock stock, int start, int total,
                                List<VendingOffer> page) {
        if (total < 0 || total > VendingOffer.MAX_OFFERS || start < 0 || start > total - page.size()) {
            return;
        }
        if (MapEditScreenEdits.refusedByReset(player)) {
            return;
        }
        List<VendingOffer> next = new ArrayList<>(stock.offers());
        while (next.size() < total) {
            next.add(VendingOffer.EMPTY);
        }
        next.subList(total, next.size()).clear();
        for (int i = 0; i < page.size(); i++) {
            next.set(start + i, page.get(i));
        }
        stock.setOffers(next);
        // The goods change only now, not when the screen was opened: unsaved work of an editing copy.
        // 货品此刻才改变，而不是在打开界面时：计为编辑副本的未保存工作。
        MapEditScreenEdits.count(player);
        if (start + page.size() >= total) {
            player.sendMessage(Text.translatable(NOTICE + "saved"), true);
        }
    }

    /**
     * One purchase, answered with a refreshed shop view that carries the result. Runs on the server thread.
     * 一次购买，以携带结果的刷新商店视图作答。在服务端线程运行。
     */
    public static void buy(ServerPlayerEntity player, BuyFromVendingMachineC2SPacket payload) {
        VendingMachineBlockEntity machine = reachableMachine(player, payload.pos());
        if (machine == null) {
            return;
        }
        Result result = purchase(player, machine, payload.slot(), payload.expected());
        send(player, payload.pos(), VendingMachineViewS2CPacket.Mode.REFRESH_SHOP, machine, result.notice());
    }

    /** Outcome of one purchase and the line the shop shows for it. / 一次购买的结果及商店为其显示的提示。 */
    public record Result(boolean success, Text notice) {
    }

    /**
     * The purchase itself, with the shop's sound for its outcome. The caller has checked that the player reaches
     * {@code stock}. / 购买本身，并按结果播放商店音效。调用方已确认玩家够得到 {@code stock}。
     */
    public static Result purchase(ServerPlayerEntity player, VendingStock stock, int slot, VendingOffer expected) {
        Result result = charge(player, stock.offer(slot), expected);
        player.playSoundToPlayer(result.success() ? WatheSounds.UI_SHOP_BUY : WatheSounds.UI_SHOP_BUY_FAIL,
                SoundCategory.PLAYERS, 1.0F, 1.0F);
        return result;
    }

    private static Result charge(ServerPlayerEntity player, VendingOffer offer, VendingOffer expected) {
        if (offer.isEmpty() || !offer.sameAs(expected)) {
            return fail("changed");
        }
        if (!mayBuy(player)) {
            return fail("not_in_round");
        }
        ItemStack goods = offer.stack().copy();
        // Whether the payment got as far as handing the goods over, and whether they went in. A payment that refused
        // before that (the Time Stealer's stamp purchase outside its bound match, a currency that could not be spent
        // after all) is no "no room": nothing was tried, nothing is charged.
        // 扣费是否已进行到交付货物这一步，以及货物是否放了进去。在此之前就拒绝的扣费（窃时者的邮票购买不在其绑定的对局内、货币
        // 最终没能扣除）不是“没有空位”：什么都没尝试，也什么都没扣。
        boolean[] attempted = {false};
        boolean[] delivered = {false};
        BooleanSupplier delivery = () -> {
            attempted[0] = true;
            return delivered[0] = LimitedInventoryDelivery.insertInShownSlot(player, goods);
        };
        boolean free = buysForFree(player);
        if (!free) {
            int balance = VendingPayment.balance(player, offer.currency());
            Text currencyName = Text.translatable(offer.currency().nameKey());
            if (offer.price() > 0 && balance == VendingPayment.NOT_HELD) {
                return fail("no_currency", currencyName);
            }
            if (offer.price() > 0 && balance < offer.price()) {
                return fail("not_enough", currencyName);
            }
        }
        boolean paid = free ? delivery.getAsBoolean() : VendingPayment.pay(player, offer, delivery);
        if (!paid) {
            return fail(attempted[0] && !delivered[0] ? "no_room" : "failed");
        }
        return new Result(true, Text.translatable(NOTICE + "bought", offer.stack().getName()).formatted(Formatting.GREEN));
    }

    private static Result fail(String key, Object... args) {
        return new Result(false, Text.translatable(NOTICE + key, args).formatted(Formatting.RED));
    }

    private static void send(ServerPlayerEntity player, BlockPos lower, VendingMachineViewS2CPacket.Mode mode,
                             VendingMachineBlockEntity machine, @Nullable Text notice) {
        ServerPlayNetworking.send(player, new VendingMachineViewS2CPacket(
                lower.toImmutable(), mode, machine.offers(), VendingPayment.balances(player), Optional.ofNullable(notice)));
    }

    @Nullable
    private static VendingMachineBlockEntity reachableMachine(ServerPlayerEntity player, BlockPos lower) {
        ServerWorld world = player.getServerWorld();
        if (!world.isChunkLoaded(lower)
                || !(player.canInteractWithBlockAt(lower, REACH_SLACK)
                || player.canInteractWithBlockAt(lower.up(), REACH_SLACK))) {
            return null;
        }
        return machine(world, lower);
    }

    @Nullable
    private static VendingMachineBlockEntity machine(ServerWorld world, BlockPos lower) {
        BlockState state = world.getBlockState(lower);
        if (!state.isOf(SparkDlcBlocks.vendingMachine()) || state.get(VendingMachineBlock.HALF) != DoubleBlockHalf.LOWER) {
            return null;
        }
        return world.getBlockEntity(lower) instanceof VendingMachineBlockEntity machine ? machine : null;
    }
}
