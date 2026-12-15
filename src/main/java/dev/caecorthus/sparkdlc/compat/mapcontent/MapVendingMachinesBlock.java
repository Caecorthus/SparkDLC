/*
 * Behavioral port of StarRailExpress's org.agmas.noellesroles.content.block.VendingMachinesBlock,
 * licensed GPL-3.0 by its authors; original: https://github.com/catmoon-train/StarRailExpress
 * Ported into the Fabric/Yarn workspace of SparkDLC. The original opens a shop screen fed by its
 * own economy components; here purchases run through the DLC's vending payment seam
 * (VendingPayment) over a text interaction: use cycles the offers, use-with-empty-hand while
 * sneaking buys the selected offer. Prices, currencies and weights ride on the exact historical
 * shop NBT the attachments store.
 */

package dev.caecorthus.sparkdlc.compat.mapcontent;

import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.block.vending.VendingPayment;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * NoellesRoles vending machine: horizontal {@code facing} plus the double-block {@code half},
 * full cube. The lower half owns the shop entity with its {@code shop} list of offers
 * ({@code price}/{@code currency}/{@code weight}/{@code item} per entry). Plain use reports the
 * offer under the cursor and steps to the next; sneak-use buys it through the DLC vending
 * payment seam — coins for {@code money}, the other currencies mapped to their DLC counterparts
 * where one exists, honestly refused where none does ({@code minigame_token}).
 * <p>
 * NoellesRoles 售货机：水平 facing 加双格 half，完整立方。下半格持有商店实体与 shop 商品列表
 * （每条 price/currency/weight/item）。普通右键报告当前商品并步进下一条；潜行右键经 DLC 售货支付
 * seam 购买——money 对应金币，其余货币有 DLC 对应物则映射，没有则如实拒绝（minigame_token）。
 */
public class MapVendingMachinesBlock extends Block implements BlockEntityProvider {
    public MapVendingMachinesBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState()
                .with(Properties.HORIZONTAL_FACING, Direction.NORTH)
                .with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.HORIZONTAL_FACING, Properties.DOUBLE_BLOCK_HALF);
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        BlockPos pos = ctx.getBlockPos();
        return pos.getY() < ctx.getWorld().getTopY() - 1 && ctx.getWorld().getBlockState(pos.up()).canReplace(ctx)
                ? getDefaultState().with(Properties.HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing().getOpposite())
                : null;
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
        world.setBlockState(pos.up(), state.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
            WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        DoubleBlockHalf half = state.get(Properties.DOUBLE_BLOCK_HALF);
        if (direction == (half == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN)
                && (!neighborState.isOf(this)
                        || neighborState.get(Properties.HORIZONTAL_FACING) != state.get(Properties.HORIZONTAL_FACING)
                        || neighborState.get(Properties.DOUBLE_BLOCK_HALF) == half)) {
            return Blocks.AIR.getDefaultState();
        }
        return state;
    }

    @Override
    protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock()) && state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            BlockPos upper = pos.up();
            if (world.getBlockState(upper).isOf(this)) {
                world.setBlockState(upper, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL | Block.SKIP_DROPS);
            }
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        BlockPos lower = state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos : pos.down();
        if (!(world.getBlockEntity(lower) instanceof MapVendingMachinesBlockEntity machine)
                || !(player instanceof ServerPlayerEntity serverPlayer)) {
            return ActionResult.PASS;
        }
        List<MapVendingMachinesBlockEntity.Offer> offers = machine.offers();
        if (offers.isEmpty()) {
            serverPlayer.sendMessage(Text.translatable("block.noellesroles.vending_machines.empty")
                    .formatted(Formatting.YELLOW), true);
            return ActionResult.CONSUME;
        }
        if (serverPlayer.isSneaking()) {
            buy(serverPlayer, machine);
            return ActionResult.CONSUME;
        }
        int index = machine.nextOfferIndex(offers.size());
        MapVendingMachinesBlockEntity.Offer offer = offers.get(index);
        serverPlayer.sendMessage(Text.translatable("block.noellesroles.vending_machines.offer",
                index + 1, offers.size(), goodsText(offer), offer.price(), currencyText(offer.currency()))
                .formatted(Formatting.AQUA), true);
        return ActionResult.CONSUME;
    }

    /**
     * The goods line as a nested text: count × the item's own name, kept as translatable content so
     * the client renders it in its own language instead of the server's flattened string.
     * 商品行的嵌套文本：数量 × 物品自身的名字，保留可翻译内容，由客户端按自己的语言渲染，
     * 不用服务端展平后的字符串。
     */
    private static Text goodsText(MapVendingMachinesBlockEntity.Offer offer) {
        return Text.literal(offer.stack().getCount() + "×").append(offer.stack().getName());
    }

    /**
     * The price's currency as a nested text: known historical names resolve through the exact same
     * lang keys the DLC vending machine uses ({@link VendingCurrency#nameKey()}), the map minigame
     * token through its own noellesroles key, and anything the stock never heard of honestly shows
     * its raw NBT name. 价格货币的嵌套文本：已知历史货币名经 DLC 售货机完全相同的语言键解析
     * （{@link VendingCurrency#nameKey()}），地图小游戏代币走自己的 noellesroles 键，库存中闻所未闻的
     * 货币如实地展示其原始 NBT 名。
     */
    private static Text currencyText(String currency) {
        VendingCurrency mapped = mapCurrency(currency);
        if (mapped != null) {
            return Text.translatable(mapped.nameKey());
        }
        if ("minigame_token".equals(currency)) {
            return Text.translatable("block.noellesroles.vending_machines.currency.minigame_token");
        }
        return Text.literal(currency);
    }

    private static void buy(ServerPlayerEntity player, MapVendingMachinesBlockEntity machine) {
        List<MapVendingMachinesBlockEntity.Offer> offers = machine.offers();
        int index = machine.currentOfferIndex(offers.size());
        MapVendingMachinesBlockEntity.Offer offer = offers.get(index);
        // Purchase-time sanitizing follows the DLC vending offer exactly: the stored NBT round-trips
        // verbatim, but nothing negative or over-sized is ever sold. The count is clamped into the
        // stack's own maximum and the price into the same bounds the editor enforces.
        // 购买时夹紧与 DLC 售货货位一致：存储的 NBT 原样往返，但负价格或超量堆绝不卖出。数量夹进
        // 物品堆自身上限，价格夹进编辑界面同样的范围。
        VendingCurrency currency = mapCurrency(offer.currency());
        boolean tokenCurrency = "minigame_token".equals(offer.currency());
        if (currency == null && !tokenCurrency || offer.stack().isEmpty()) {
            player.sendMessage(Text.translatable("block.noellesroles.vending_machines.unsupported_currency",
                    offer.currency()).formatted(Formatting.RED), true);
            return;
        }
        ItemStack goods = offer.stack().copy();
        if (!player.isCreative() && !SceneItems.canBuy(player, goods)) {
            player.sendMessage(Text.translatable("block.noellesroles.vending_machines.cannot_buy").formatted(Formatting.RED), true);
            return;
        }
        goods.setCount(net.minecraft.util.math.MathHelper.clamp(goods.getCount(), 1, goods.getMaxCount()));
        int price = net.minecraft.util.math.MathHelper.clamp(offer.price(), 0, VendingOffer.MAX_PRICE);
        boolean free = player.isCreative()
                && !(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator());
        boolean delivered;
        if (free) {
            delivered = deliver(player, goods);
        } else if (tokenCurrency) {
            delivered = dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService.payTokens(player, price, () -> deliver(player, goods));
        } else {
            delivered = VendingPayment.pay(player, currency, price, () -> deliver(player, goods));
        }
        if (delivered) {
            player.playSoundToPlayer(SoundEvents.BLOCK_DISPENSER_DISPENSE, SoundCategory.BLOCKS, 0.8F, 1.2F);
            player.sendMessage(Text.translatable("block.noellesroles.vending_machines.bought",
                    offer.stack().getName()).formatted(Formatting.GREEN), true);
        } else {
            player.sendMessage(Text.translatable("block.noellesroles.vending_machines.cannot_buy")
                    .formatted(Formatting.RED), true);
        }
    }

    /**
     * Hands the goods over through the shown slots only: the whole stack goes into one free
     * hotbar/second-row slot or nothing moves at all — vanilla {@code insertStack} is deliberately
     * not used, since its partial merges would hand over part of the goods while the payment
     * seam rightly refuses the charge. 只经显示栏位交付：整堆要么进入空快捷栏/第二行栏位，
     * 要么什么都不动——刻意不用原版 insertStack，因为它的部分合并会让玩家拿到部分货物而支付
     * seam 正当地拒绝扣费。
     */
    private static boolean deliver(ServerPlayerEntity player, ItemStack goods) {
        return LimitedInventoryDelivery.insertInShownSlot(player, goods);
    }

    /** Maps the historical currency names onto the DLC vending currencies, honestly. / 将历史货币名如实地映射到 DLC 售货货币。 */
    private static @Nullable VendingCurrency mapCurrency(String currency) {
        return switch (currency) {
            case "money" -> VendingCurrency.COIN;
            case "mana" -> VendingCurrency.MANA;
            case "time_stamp", "timestamp" -> VendingCurrency.TIME_STAMP;
            case "traffic" -> VendingCurrency.TRAFFIC;
            case "hao" -> VendingCurrency.HAO;
            default -> null;
        };
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                ? new MapVendingMachinesBlockEntity(pos, state) : null;
    }
}
