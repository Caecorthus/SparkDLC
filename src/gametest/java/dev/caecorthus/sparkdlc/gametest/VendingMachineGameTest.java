package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.block.vending.VendingCurrency;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlock;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineBlockEntity;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineService;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.block.vending.VendingPayment;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;
import dev.caecorthus.sparkdlc.net.BuyFromVendingMachineC2SPacket;
import dev.caecorthus.sparkdlc.net.SaveVendingMachineC2SPacket;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStampInventory;
import dev.caecorthus.sparkdlc.role.killer.timestealer.TimeStealerPlayerComponent;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.CreativeInventoryActionC2SPacket;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The vending machine on a real server: placing makes both halves and only the lower one keeps the goods, either
 * half takes the other along, the goods survive the saved chunk and are clamped on the way in, a machine item copied
 * with Ctrl + pick block stocks a placed machine for a creative-mode operator only, only a creative-mode operator
 * within reach edits them, and a purchase charges exactly the price only when the goods arrive in the hotbar.
 * 在真实服务器上检查售货机：放置时生成上下两半且只有下半部分保存货品；任一半被移除时另一半随之消失；货品随区块保存并在读入时
 * 被夹紧；用 Ctrl + 鼠标中键复制的售货机物品只在创造模式管理员放下时带上货品；只有在交互距离内的创造模式管理员能编辑货品；
 * 一次购买只有在物品进入快捷栏时才恰好扣除标价。
 */
public final class VendingMachineGameTest implements FabricGameTest {
    /** Where the machine of the editing and buying tests stands. / 编辑与购买测试所用售货机的位置。 */
    private static final BlockPos MACHINE = new BlockPos(2, 1, 2);
    /** In front of the machine, within every player's reach. / 售货机前方，在任何玩家的交互距离之内。 */
    private static final Vec3d NEAR = new Vec3d(2.5, 1.0, 4.5);
    /** Far outside the structure, out of reach. / 远在结构之外，超出交互距离。 */
    private static final Vec3d FAR = new Vec3d(2.5, 1.0, 40.5);

    /**
     * The block item places the lower half where it is aimed and the upper half above it, both facing the player;
     * only the lower half has the block entity. Removing either half removes the other, and a machine without room
     * for its upper half is not placed at all.
     * 方块物品在瞄准处放下下半部分并在其上放下上半部分，两者都朝向玩家；只有下半部分有方块实体。移除任一半都会移除另一半；
     * 上方没有空间时根本不会放下售货机。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void placingMakesBothHalvesAndEitherHalfTakesTheOtherAlong(TestContext context) {
        ServerWorld world = context.getWorld();
        TestPlayer placer = TestPlayer.create(world, "vending-placer", 0, GameMode.SURVIVAL);
        BlockPos first = new BlockPos(1, 1, 1);
        BlockPos second = new BlockPos(4, 1, 1);
        BlockPos blocked = new BlockPos(6, 1, 1);
        for (BlockPos pos : List.of(first, second, blocked)) {
            context.setBlockState(pos.down(), Blocks.STONE);
        }
        context.setBlockState(blocked.up(), Blocks.STONE);

        // Looking west (yaw 90): the machine's front faces east, back at the player.
        // 面朝西（偏航 90）：售货机正面朝东，对着玩家。
        place(context, placer, first, 90.0F);
        place(context, placer, second, 90.0F);
        for (BlockPos lower : List.of(first, second)) {
            BlockState lowerState = context.getBlockState(lower);
            BlockState upperState = context.getBlockState(lower.up());
            check(lowerState.isOf(SparkDlcBlocks.vendingMachine())
                            && lowerState.get(VendingMachineBlock.HALF) == DoubleBlockHalf.LOWER,
                    "the lower half stands where the item was aimed: " + lowerState);
            check(upperState.isOf(SparkDlcBlocks.vendingMachine())
                            && upperState.get(VendingMachineBlock.HALF) == DoubleBlockHalf.UPPER,
                    "the upper half stands above it: " + upperState);
            check(lowerState.get(VendingMachineBlock.FACING) == Direction.EAST
                            && upperState.get(VendingMachineBlock.FACING) == Direction.EAST,
                    "both halves face the player: " + lowerState + " / " + upperState);
            check(world.getBlockEntity(context.getAbsolutePos(lower)) instanceof VendingMachineBlockEntity machine
                            && machine.offers().isEmpty(),
                    "the lower half keeps the goods, and a new machine has no slots yet");
            check(world.getBlockEntity(context.getAbsolutePos(lower.up())) == null,
                    "the upper half has no block entity");
        }
        ActionResult refused = place(context, placer, blocked, 90.0F);
        check(!refused.isAccepted() && context.getBlockState(blocked).isAir(),
                "no machine is placed without room for its upper half: " + refused);

        context.setBlockState(first.up(), Blocks.AIR);
        check(context.getBlockState(first).isAir(), "removing the upper half removes the lower one");
        check(world.getBlockEntity(context.getAbsolutePos(first)) == null, "the removed lower half leaves no block entity");
        context.setBlockState(second, Blocks.AIR);
        check(context.getBlockState(second.up()).isAir(), "removing the lower half removes the upper one");
        context.complete();
    }

    /**
     * The goods are saved with the chunk: a machine of three pages with a gap, every currency, an item with data
     * components and a count above one come back unchanged, slot for slot. Data from a world is clamped on the way in
     * (price 0..{@link VendingOffer#MAX_PRICE}, count up to the stack size), an unknown currency reads as coins, an
     * entry far past the last slot grows the machine with a gap, entries outside 0..{@link VendingOffer#MAX_OFFERS}
     * are ignored, and empty slots at the end are dropped.
     * 货品随区块保存：三页、中间有空位的售货机，每种货币、带数据组件且数量大于一的物品都逐个货位原样读回。来自存档的数据在读入时
     * 被夹紧（价格 0..{@link VendingOffer#MAX_PRICE}，数量不超过堆叠上限），未知货币按金币读取，远在最后一个货位之后的条目让
     * 售货机变大并留出空位，0..{@link VendingOffer#MAX_OFFERS} 之外的条目被忽略，末尾的空货位被去掉。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theGoodsSurviveTheSavedChunkAndAreClampedOnTheWayIn(TestContext context) {
        ServerWorld world = context.getWorld();
        RegistryWrapper.WrapperLookup registries = world.getRegistryManager();
        placeMachine(context);
        List<VendingOffer> stock = slots(40);
        stock.set(0, new VendingOffer(ticket(7), VendingCurrency.COIN, 5));
        stock.set(4, new VendingOffer(new ItemStack(Items.APPLE, 2), VendingCurrency.MANA, 3));
        stock.set(7, new VendingOffer(new ItemStack(Items.BREAD), VendingCurrency.TIME_STAMP, 1));
        stock.set(10, new VendingOffer(new ItemStack(Items.COMPASS), VendingCurrency.TRAFFIC, VendingOffer.MAX_PRICE));
        stock.set(14, new VendingOffer(new ItemStack(Items.CLOCK), VendingCurrency.HAO, 0));
        stock.set(22, new VendingOffer(ticket(3), VendingCurrency.HAO, 12));
        stock.set(39, new VendingOffer(new ItemStack(Items.CAKE), VendingCurrency.COIN, 40));
        stock(context, stock);

        NbtCompound saved = machine(context).createNbt(registries);
        VendingMachineBlockEntity reloaded = new VendingMachineBlockEntity(
                context.getAbsolutePos(MACHINE), context.getBlockState(MACHINE));
        reloaded.read(saved, registries);
        requireOffers(reloaded, stock, "a machine of three pages reloaded");
        check(VendingCurrency.values().length == 5, "every currency is covered here; add the new one");

        // Hand-edited data: the names are the saved format, which must not change.
        // 手工修改的数据：这些名字就是存档格式，不得改变。
        NbtList entries = saved.getList("offers", NbtElement.COMPOUND_TYPE);
        check(entries.size() == 7, "only filled slots are saved: " + entries.size());
        check(entries.getCompound(6).getInt("slot") == 39, "a slot past the first page keeps its index");
        NbtCompound overstocked = entries.getCompound(0);
        overstocked.getCompound("item").putInt("count", 99);
        overstocked.putInt("price", VendingOffer.MAX_PRICE + 1);
        entries.getCompound(1).putInt("price", -5);
        entries.getCompound(2).putString("currency", "sparkdlc:no_such_currency");
        for (int slot : new int[] {VendingOffer.MAX_OFFERS, -1}) {
            NbtCompound outside = overstocked.copy();
            outside.putInt("slot", slot);
            entries.add(outside);
        }
        // An empty item at the end: read, then dropped as a trailing empty slot. / 末尾的空物品：读入后作为末尾空货位被去掉。
        NbtCompound emptyTail = entries.getCompound(3).copy();
        emptyTail.putInt("slot", 60);
        emptyTail.put("item", new NbtCompound());
        entries.add(emptyTail);
        reloaded.read(saved, registries);
        check(reloaded.offers().size() == 40, "entries outside the slots and an empty tail are dropped: "
                + reloaded.offers().size());
        VendingOffer clamped = reloaded.offer(0);
        check(clamped.stack().getCount() == Items.PAPER.getMaxCount() && clamped.price() == VendingOffer.MAX_PRICE,
                "count and price are clamped: " + clamped);
        check(clamped.stack().contains(DataComponentTypes.CUSTOM_NAME), "clamping keeps the components");
        check(reloaded.offer(4).price() == 0, "a negative price reads as 0: " + reloaded.offer(4));
        check(reloaded.offer(7).currency() == VendingCurrency.COIN && reloaded.offer(7).stack().isOf(Items.BREAD),
                "an unknown currency reads as coins and keeps the slot: " + reloaded.offer(7));

        NbtCompound far = entries.getCompound(6).copy();
        far.putInt("slot", 100);
        entries.add(far);
        reloaded.read(saved, registries);
        check(reloaded.offers().size() == 101 && reloaded.offer(100).sameAs(stock.get(39))
                        && reloaded.offers().subList(40, 100).stream().allMatch(VendingOffer::isEmpty),
                "an entry far past the last slot grows the machine with a gap: " + reloaded.offers().size());
        context.complete();
    }

    /**
     * Creative Ctrl + pick block, the vanilla way: the client puts the machine's block entity data, with the lower
     * half's position, on the item ({@code MinecraftClient#addBlockEntityNbt}); the creative slot packet makes the
     * server re-read its own machine from that position, so whatever the client wrote is replaced; the item's tooltip
     * counts the filled slots; placing it stocks the new machine slot for slot, gaps, currencies and components
     * included, for a creative-mode operator, and a creative player without operator rights places an empty machine
     * (they may not edit the goods either). The copy is the machine's goods at copy time, not a link to it.
     * 创造模式 Ctrl + 鼠标中键，按原版方式：客户端把售货机的方块实体数据连同下半部分的坐标放到物品上
     * （{@code MinecraftClient#addBlockEntityNbt}）；创造模式物品栏数据包让服务端按该坐标从自己的售货机重新读取，客户端写的
     * 内容因此被替换；物品提示计数有货的货位；创造模式管理员放下它时新售货机逐个货位带上同样的货品，空位、货币与组件都在；没有
     * 管理员权限的创造模式玩家放下的是空售货机（他们也不能编辑货品）。复制的是复制那一刻的货品，而不是与原售货机的关联。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPickedMachineIsPlacedWithTheSameGoodsByAnOperatorOnly(TestContext context) {
        ServerWorld world = context.getWorld();
        RegistryWrapper.WrapperLookup registries = world.getRegistryManager();
        placeMachine(context);
        List<VendingOffer> stock = slots(20);
        stock.set(0, new VendingOffer(ticket(7), VendingCurrency.COIN, 5));
        stock.set(3, new VendingOffer(new ItemStack(Items.APPLE, 2), VendingCurrency.MANA, 3));
        stock.set(19, new VendingOffer(new ItemStack(Items.CLOCK), VendingCurrency.HAO, 0));
        stock(context, stock);
        VendingMachineBlockEntity original = machine(context);
        check(VendingMachineBlockEntity.stockedSlots(new ItemStack(SparkDlcBlocks.vendingMachine())) == 0,
                "a plain machine item carries no goods");

        // What the client's pick block writes, with the first price forged: the server must not keep it.
        // 客户端选取方块时写入的内容，但第一个价格被篡改：服务端不得保留它。
        ItemStack picked = new ItemStack(SparkDlcBlocks.vendingMachine());
        NbtCompound copied = original.createComponentlessNbtWithIdentifyingData(registries);
        original.removeFromCopiedStackNbt(copied);
        copied.getList("offers", NbtElement.COMPOUND_TYPE).getCompound(0).putInt("price", 0);
        BlockItem.setBlockEntityData(picked, original.getType(), copied);

        TestPlayer operator = TestPlayer.create(world, "vending-copier", 2, GameMode.CREATIVE);
        operator.networkHandler.onCreativeInventoryAction(new CreativeInventoryActionC2SPacket(36, picked));
        ItemStack held = operator.getInventory().getStack(0);
        check(held.isOf(SparkDlcBlocks.vendingMachine().asItem()) && VendingMachineBlockEntity.stockedSlots(held) == 3,
                "the creative slot holds the machine item with its three filled slots: " + held);

        // The original changes afterwards; the copy keeps what it copied. / 原售货机之后改了货；复制品保留复制时的货品。
        stock(context, List.of(new VendingOffer(new ItemStack(Items.CAKE), VendingCurrency.COIN, 1)));

        BlockPos operatorCopy = new BlockPos(5, 1, 1);
        BlockPos playerCopy = new BlockPos(7, 1, 1);
        for (BlockPos pos : List.of(operatorCopy, playerCopy)) {
            context.setBlockState(pos.down(), Blocks.STONE);
        }
        ActionResult placed = place(context, operator, operatorCopy, 90.0F, held.copy());
        check(placed.isAccepted(), "the operator places the copy: " + placed);
        requireOffers(machineAt(context, operatorCopy), stock, "the operator's copy");
        check(world.getBlockEntity(context.getAbsolutePos(operatorCopy.up())) == null,
                "the copy's upper half has no block entity either");

        TestPlayer builder = TestPlayer.create(world, "vending-builder", 0, GameMode.CREATIVE);
        check(!VendingMachineService.mayEdit(builder), "a creative player without operator rights may not edit");
        ActionResult placedByBuilder = place(context, builder, playerCopy, 90.0F, held.copy());
        check(placedByBuilder.isAccepted() && machineAt(context, playerCopy).offers().isEmpty(),
                "a creative player without operator rights places an empty machine: " + placedByBuilder + ", "
                        + machineAt(context, playerCopy).offers().size() + " slots");
        context.complete();
    }

    /**
     * {@link VendingOffer#sanitized()}, {@link VendingOffer#normalize} and the wire forms: what a client sends is
     * clamped like saved data; gaps are kept and trailing empty slots dropped; a page packet carries at most 15 offers
     * both ways, the whole-machine list at most {@link VendingOffer#MAX_OFFERS}, so a hand-made packet cannot grow a
     * machine without end.
     * {@link VendingOffer#sanitized()}、{@link VendingOffer#normalize} 与网络形式：客户端发来的内容与存档数据一样被夹紧；中间的
     * 空位保留，末尾的空位去掉；一页数据包在编码与解码两个方向上至多 15 个商品，整台售货机的列表至多
     * {@link VendingOffer#MAX_OFFERS} 个，因此伪造的数据包无法让售货机无限变大。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOfferIsClampedAndTheWireCarriesAtMostOnePage(TestContext context) {
        VendingOffer huge = new VendingOffer(new ItemStack(Items.PAPER, 200), VendingCurrency.MANA, Integer.MAX_VALUE).sanitized();
        check(huge.stack().getCount() == 64 && huge.price() == VendingOffer.MAX_PRICE && huge.currency() == VendingCurrency.MANA,
                "an over-sized offer is clamped: " + huge);
        VendingOffer cheap = new VendingOffer(new ItemStack(Items.PAPER), VendingCurrency.COIN, -3).sanitized();
        check(cheap.price() == 0, "a negative price is clamped to 0: " + cheap);
        check(new VendingOffer(ItemStack.EMPTY, VendingCurrency.HAO, 50).sanitized() == VendingOffer.EMPTY,
                "an empty stack is the empty slot whatever its price");

        VendingOffer paper = new VendingOffer(new ItemStack(Items.PAPER), VendingCurrency.COIN, 1);
        List<VendingOffer> gappy = new ArrayList<>(List.of(VendingOffer.EMPTY, paper, VendingOffer.EMPTY, paper));
        gappy.add(null);
        gappy.addAll(Collections.nCopies(20, VendingOffer.EMPTY));
        List<VendingOffer> normalized = VendingOffer.normalize(gappy);
        check(normalized.size() == 4 && normalized.get(0).isEmpty() && normalized.get(2).isEmpty()
                        && normalized.get(3).sameAs(paper),
                "gaps are kept and trailing empty slots dropped: " + normalized);
        check(VendingOffer.normalize(Collections.nCopies(VendingOffer.MAX_OFFERS + 5, paper)).size()
                == VendingOffer.MAX_OFFERS, "a machine holds at most MAX_OFFERS slots");
        check(VendingOffer.normalize(slots(30)).isEmpty(), "a machine of empty slots has none");
        check(VendingOffer.pageCount(0) == 1 && VendingOffer.pageCount(15) == 1 && VendingOffer.pageCount(16) == 2
                        && VendingOffer.pageCount(40) == 3 && VendingOffer.pageCount(VendingOffer.MAX_OFFERS) == 60,
                "page counts");

        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(MACHINE);
        SaveVendingMachineC2SPacket sent = new SaveVendingMachineC2SPacket(pos, 15, 40, List.of(
                new VendingOffer(new ItemStack(Items.PAPER, 200), VendingCurrency.TRAFFIC, 50_000_000),
                VendingOffer.EMPTY,
                new VendingOffer(ticket(3), VendingCurrency.COIN, -1)));
        SaveVendingMachineC2SPacket received = roundTrip(world, sent);
        check(received.pos().equals(pos) && received.start() == 15 && received.total() == 40
                        && received.page().size() == 3 && received.page().get(1).isEmpty(),
                "a page arrives as sent, gaps included: " + received);
        check(received.page().get(0).stack().getCount() == 64 && received.page().get(0).price() == VendingOffer.MAX_PRICE,
                "the wire clamps like the saved data: " + received.page().get(0));
        check(received.page().get(2).price() == 0 && received.page().get(2).stack().contains(DataComponentTypes.CUSTOM_NAME),
                "components cross the wire and the price is clamped: " + received.page().get(2));

        List<VendingOffer> sixteen = Collections.nCopies(VendingOffer.PAGE_SIZE + 1, paper);
        try {
            roundTrip(world, new SaveVendingMachineC2SPacket(pos, 0, sixteen.size(), sixteen));
            throw new GameTestException("a page of " + sixteen.size() + " offers was encoded");
        } catch (EncoderException expected) {
            // Refused, as intended. / 按预期被拒绝。
        }
        // A hand-made packet with 16 entries, written field by field. / 逐字段写出的 16 个条目的伪造数据包。
        RegistryByteBuf forged = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        BlockPos.PACKET_CODEC.encode(forged, pos);
        PacketCodecs.VAR_INT.encode(forged, 0);
        PacketCodecs.VAR_INT.encode(forged, sixteen.size());
        PacketCodecs.VAR_INT.encode(forged, sixteen.size());
        for (VendingOffer offer : sixteen) {
            VendingOffer.PACKET_CODEC.encode(forged, offer);
        }
        try {
            SaveVendingMachineC2SPacket.CODEC.decode(forged);
            throw new GameTestException("a page of " + sixteen.size() + " offers was decoded");
        } catch (DecoderException expected) {
            // Refused, as intended. / 按预期被拒绝。
        }

        RegistryByteBuf whole = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        List<VendingOffer> machineList = new ArrayList<>(gappy.subList(0, 4));
        machineList.addAll(slots(5));
        VendingOffer.LIST_PACKET_CODEC.encode(whole, machineList);
        List<VendingOffer> shown = VendingOffer.LIST_PACKET_CODEC.decode(whole);
        check(shown.size() == 4 && shown.get(1).sameAs(paper) && shown.get(2).isEmpty(),
                "the whole-machine list keeps gaps and drops the empty tail: " + shown);
        try {
            VendingOffer.LIST_PACKET_CODEC.encode(new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager()),
                    Collections.nCopies(VendingOffer.MAX_OFFERS + 1, paper));
            throw new GameTestException("a machine list longer than MAX_OFFERS was encoded");
        } catch (EncoderException expected) {
            // Refused, as intended. / 按预期被拒绝。
        }
        context.complete();
    }

    /**
     * Only a creative-mode operator (permission level 2) within reach of the machine's lower half saves goods; a
     * survival operator, a creative non-operator, an operator out of reach and a save aimed at the upper half change
     * nothing.
     * 只有处于售货机下半部分交互距离内的创造模式管理员（权限等级 2）能保存货品；生存模式管理员、创造模式非管理员、超出距离的管理员
     * 以及指向上半部分的保存都不会改变任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyACreativeOperatorInReachEditsTheGoods(TestContext context) {
        ServerWorld world = context.getWorld();
        placeMachine(context);
        BlockPos lower = context.getAbsolutePos(MACHINE);
        List<VendingOffer> goods = List.of(new VendingOffer(ticket(2), VendingCurrency.COIN, 4));

        TestPlayer survivalOperator = TestPlayer.create(world, "vending-sop", 2, GameMode.SURVIVAL);
        TestPlayer creativeGuest = TestPlayer.create(world, "vending-guest", 0, GameMode.CREATIVE);
        TestPlayer creativeOperator = TestPlayer.create(world, "vending-op", 2, GameMode.CREATIVE);
        check(!VendingMachineService.mayEdit(survivalOperator) && !VendingMachineService.mayEdit(creativeGuest)
                        && VendingMachineService.mayEdit(creativeOperator),
                "only the creative operator may edit");
        for (TestPlayer refused : List.of(survivalOperator, creativeGuest)) {
            standAt(context, refused, NEAR);
            VendingMachineService.save(refused, wholePage(lower, goods));
            check(machine(context).offer(0).isEmpty(), refused.getGameProfile().getName() + " changed the goods");
        }
        standAt(context, creativeOperator, FAR);
        VendingMachineService.save(creativeOperator, wholePage(lower, goods));
        check(machine(context).offer(0).isEmpty(), "a save from out of reach changed the goods");
        standAt(context, creativeOperator, NEAR);
        VendingMachineService.save(creativeOperator, wholePage(lower.up(), goods));
        check(machine(context).offer(0).isEmpty(), "a save aimed at the upper half changed the goods");

        VendingMachineService.save(creativeOperator, wholePage(lower, goods));
        check(machine(context).offer(0).sameAs(goods.get(0)), "the operator's save stocks the slot");
        List<VendingOffer> replacement = slots(VendingOffer.PAGE_SIZE);
        replacement.set(3, new VendingOffer(new ItemStack(Items.BREAD), VendingCurrency.MANA, 2));
        VendingMachineService.save(creativeOperator, wholePage(lower, replacement));
        check(machine(context).offers().size() == 4 && machine(context).offer(0).isEmpty()
                        && machine(context).offer(3).sameAs(replacement.get(3)),
                "a save replaces every slot and the empty tail is dropped: " + machine(context).offers().size());
        context.complete();
    }

    /**
     * The editor saves page by page: a machine of 40 slots with a gap, sent as three page packets in order, ends up
     * exactly as edited. A later save with a smaller total drops the tail and keeps the rest, and a total of 0 empties
     * the machine. Page packets out of bounds (negative or too large total, negative start, a page running past the
     * total, a start so large that start + size overflows) change nothing.
     * 编辑界面逐页保存：40 个货位、中间有空位的售货机按顺序以三个分页数据包发送，最终与编辑结果完全一致。之后总数更小的保存会去掉
     * 尾部并保留其余部分，总数为 0 则清空售货机。越界的分页数据包（总数为负或过大、起点为负、页超出总数、起点大到起点加长度溢出）
     * 不改变任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMachineOfManyPagesIsSavedPageByPage(TestContext context) {
        ServerWorld world = context.getWorld();
        placeMachine(context);
        BlockPos lower = context.getAbsolutePos(MACHINE);
        List<VendingOffer> edited = slots(40);
        for (int slot = 0; slot < edited.size(); slot++) {
            if (slot < 18 || slot > 24) {
                edited.set(slot, new VendingOffer(ticket(1 + slot % 16), VendingCurrency.values()[slot % 5], slot * 7));
            }
        }
        stock(context, edited);
        requireOffers(machine(context), edited, "a machine of three pages saved page by page");

        TestPlayer operator = TestPlayer.create(world, "vending-pager", 2, GameMode.CREATIVE);
        standAt(context, operator, NEAR);
        VendingOffer bread = new VendingOffer(new ItemStack(Items.BREAD, 3), VendingCurrency.COIN, 2);
        List<SaveVendingMachineC2SPacket> outOfBounds = List.of(
                new SaveVendingMachineC2SPacket(lower, 0, -1, List.of()),
                new SaveVendingMachineC2SPacket(lower, 0, VendingOffer.MAX_OFFERS + 1, List.of(bread)),
                new SaveVendingMachineC2SPacket(lower, -1, 40, List.of(bread)),
                new SaveVendingMachineC2SPacket(lower, 30, 40, Collections.nCopies(11, bread)),
                new SaveVendingMachineC2SPacket(lower, 41, 40, List.of()));
        for (SaveVendingMachineC2SPacket packet : outOfBounds) {
            VendingMachineService.save(operator, packet);
            requireOffers(machine(context), edited, "an out-of-bounds page changed the machine: start "
                    + packet.start() + ", total " + packet.total() + ", page " + packet.page().size());
        }
        SaveVendingMachineC2SPacket overflow = new SaveVendingMachineC2SPacket(lower, Integer.MAX_VALUE, 40, List.of(bread));
        try {
            VendingMachineService.save(operator, overflow);
        } catch (IndexOutOfBoundsException exception) {
            throw new GameTestException("a page whose start + size overflows passed the bounds check and threw: "
                    + exception);
        }
        requireOffers(machine(context), edited, "a page whose start + size overflows changed the machine");

        // Shrinking: the editor removed the last two pages but one slot and changed it.
        // 缩小：编辑界面删掉了最后两页只剩一个货位，并改了它。
        VendingMachineService.save(operator, new SaveVendingMachineC2SPacket(lower, 15, 16, List.of(bread)));
        List<VendingOffer> shrunk = new ArrayList<>(edited.subList(0, 15));
        shrunk.add(bread);
        requireOffers(machine(context), shrunk, "a smaller total drops the tail");
        VendingMachineService.save(operator, new SaveVendingMachineC2SPacket(lower, 0, 0, List.of()));
        check(machine(context).offers().isEmpty(), "a total of 0 empties the machine");
        context.complete();
    }

    /**
     * Outside a round: a survival player gets nothing and pays nothing, a creative player gets the stack for free,
     * whatever currency it is priced in, and a purchase of an offer that is no longer the one the buyer saw, or from
     * out of reach, delivers nothing.
     * 对局之外：生存模式玩家得不到任何东西也不付钱；创造模式玩家免费得到物品堆，无论以何种货币定价；买家看到的商品已不是当前商品，
     * 或超出交互距离时，购买不交付任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void outsideARoundOnlyCreativeBuysAndOnlyWhatItSaw(TestContext context) {
        ServerWorld world = context.getWorld();
        placeMachine(context);
        VendingOffer coins = new VendingOffer(ticket(7), VendingCurrency.COIN, 5);
        VendingOffer mana = new VendingOffer(new ItemStack(Items.APPLE, 2), VendingCurrency.MANA, 3);
        stock(context, List.of(coins, mana));
        BlockPos lower = context.getAbsolutePos(MACHINE);

        TestPlayer survival = TestPlayer.create(world, "vending-surv", 0, GameMode.SURVIVAL);
        standAt(context, survival, NEAR);
        check(!GameFunctions.isPlayerPlayingAndAlive(survival), "the survival player must not be in a round");
        PlayerShopComponent.KEY.get(survival).setBalance(10);
        VendingMachineService.buy(survival, new BuyFromVendingMachineC2SPacket(lower, 0, coins));
        check(hotbarIsEmpty(survival) && PlayerShopComponent.KEY.get(survival).getBalance() == 10,
                "a survival player outside a round got goods or paid");

        TestPlayer creative = TestPlayer.create(world, "vending-crea", 0, GameMode.CREATIVE);
        standAt(context, creative, NEAR);
        VendingMachineService.buy(creative, new BuyFromVendingMachineC2SPacket(lower, 0,
                new VendingOffer(ticket(7), VendingCurrency.COIN, 4)));
        VendingMachineService.buy(creative, new BuyFromVendingMachineC2SPacket(lower, 1,
                new VendingOffer(new ItemStack(Items.APPLE, 3), VendingCurrency.MANA, 3)));
        VendingMachineService.buy(creative, new BuyFromVendingMachineC2SPacket(lower, 2, VendingOffer.EMPTY));
        check(hotbarIsEmpty(creative), "an offer the buyer did not see was sold");
        standAt(context, creative, FAR);
        VendingMachineService.buy(creative, new BuyFromVendingMachineC2SPacket(lower, 0, coins));
        check(hotbarIsEmpty(creative), "a purchase from out of reach was delivered");

        standAt(context, creative, NEAR);
        VendingMachineService.buy(creative, new BuyFromVendingMachineC2SPacket(lower, 0, coins));
        VendingMachineService.buy(creative, new BuyFromVendingMachineC2SPacket(lower, 1, mana));
        ItemStack first = creative.getInventory().getStack(0);
        ItemStack second = creative.getInventory().getStack(1);
        check(ItemStack.areEqual(first, coins.stack()), "the creative player got the whole stack: " + first);
        check(ItemStack.areEqual(second, mana.stack()), "the creative player got the mana offer for free: " + second);
        check(PlayerShopComponent.KEY.get(creative).getBalance() == 0, "the creative player was charged");
        check(machine(context).offer(0).sameAs(coins) && machine(context).offer(0).stack().getCount() == 7,
                "a purchase never changes the machine's goods");
        first.setCount(1);
        check(machine(context).offer(0).stack().getCount() == 7, "the delivered stack is a copy");
        context.complete();
    }

    /**
     * In a running round (a civilian with a role, playing and alive): a coin purchase charges exactly the price and
     * puts the stack into the first free hotbar slot; without enough coins, or with the hotbar and the second row full,
     * nothing changes; a mana offer is refused to a player without mana, and charges a player with mana, who gets it back
     * when both shown rows are full. The round is switched on and off again inside one server task, so no other test sees it.
     * 在进行中的对局里（有身份、参与且存活的平民）：金币购买恰好扣除标价并把物品堆放进第一个空快捷栏位；金币不足或快捷栏与第二行都满时
     * 什么都不变；没有魔力的玩家买不了魔力商品，有魔力的玩家被扣除魔力，两行都满时魔力退回。对局在同一个服务器任务内开启又关闭，
     * 因此其他测试看不到它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void inARoundAPurchaseChargesExactlyWhenTheGoodsArrive(TestContext context) {
        ServerWorld world = context.getWorld();
        placeMachine(context);
        VendingOffer coins = new VendingOffer(ticket(7), VendingCurrency.COIN, 5);
        VendingOffer dear = new VendingOffer(new ItemStack(Items.DIAMOND), VendingCurrency.COIN, 50);
        VendingOffer mana = new VendingOffer(new ItemStack(Items.APPLE, 2), VendingCurrency.MANA, 3);
        VendingOffer pageThree = new VendingOffer(new ItemStack(Items.COOKIE, 4), VendingCurrency.COIN, 2);
        List<VendingOffer> stock = slots(33);
        stock.set(0, coins);
        stock.set(1, dear);
        stock.set(2, mana);
        // Slot 32 is on the third page (30..44); slots 3..31 are a gap. / 32 号货位在第三页（30..44）；3..31 号是空位。
        stock.set(32, pageThree);
        stock(context, stock);
        BlockPos lower = context.getAbsolutePos(MACHINE);
        TestPlayer buyer = TestPlayer.create(world, "vending-buyer", 0, GameMode.SURVIVAL);
        standAt(context, buyer, NEAR);
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(buyer);
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(buyer);

        inRound(buyer, () -> {
            shop.setBalance(12);
            VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 0, coins));
            check(ItemStack.areEqual(buyer.getInventory().getStack(0), coins.stack()),
                    "the bought stack is in the first hotbar slot: " + buyer.getInventory().getStack(0));
            check(shop.getBalance() == 7, "exactly the price was charged: " + shop.getBalance());

            VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 1, dear));
            check(buyer.getInventory().getStack(1).isEmpty() && shop.getBalance() == 7,
                    "an offer the buyer cannot afford changed something");

            check(VendingPayment.balance(buyer, VendingCurrency.MANA) == VendingPayment.NOT_HELD,
                    "a civilian holds no mana");
            VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 2, mana));
            check(buyer.getInventory().getStack(1).isEmpty(), "a mana offer was sold to a player without mana");

            witch.setMana(10);
            VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 2, mana));
            check(ItemStack.areEqual(buyer.getInventory().getStack(1), mana.stack()) && witch.getMana() == 7,
                    "a mana purchase delivers and charges the price: mana " + witch.getMana());

            fillShownSlots(buyer, 2);
            VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 0, coins));
            check(shop.getBalance() == 7, "a purchase without a free shown slot charged coins: " + shop.getBalance());
            VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 2, mana));
            check(witch.getMana() == 7, "a purchase without a free shown slot kept the mana: " + witch.getMana());
            clearSecondRow(buyer);

            buyer.getInventory().setStack(8, ItemStack.EMPTY);
            VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 17, pageThree));
            check(buyer.getInventory().getStack(8).isEmpty() && shop.getBalance() == 7,
                    "an empty slot sold the offer of another page");
            VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 32, pageThree));
            check(ItemStack.areEqual(buyer.getInventory().getStack(8), pageThree.stack()) && shop.getBalance() == 5,
                    "the offer at absolute slot 32 (page 3) was bought: " + buyer.getInventory().getStack(8)
                            + ", balance " + shop.getBalance());
            for (int slot = 9; slot < buyer.getInventory().main.size(); slot++) {
                check(buyer.getInventory().getStack(slot).isEmpty(), "goods went past the hotbar into slot " + slot);
            }
        });
        witch.clearMana();
        context.complete();
    }

    /**
     * Prices above the old four-digit limit, end to end (owner 2026-12-01: "售货机最多只能设价格为 1000"): offers of
     * 1,234,567 coins and of {@link VendingOffer#MAX_PRICE} mana go through the editor's save packet, the saved chunk,
     * the view packet and the buy packet without losing a digit, and a balance of the same size crosses the view
     * packet too. In a round a buyer one coin short is refused and keeps everything, a buyer with enough pays the
     * whole price, and a mana price that large is charged in full and comes back in full when the hotbar is full.
     * 高于旧四位数上限的价格的完整流程（所有者 2026-12-01：“售货机最多只能设价格为 1000”）：标价 1,234,567 金币和
     * {@link VendingOffer#MAX_PRICE} 魔力的商品经过编辑界面的保存数据包、区块存档、视图数据包和购买数据包，一位数字都不丢；
     * 同样大小的余额也能通过视图数据包。对局中差一枚金币的买家被拒绝且什么都不变，金币足够的买家付出全价；这么大的魔力价格
     * 会被全额扣除，快捷栏已满时全额退回。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSevenDigitPriceIsCarriedAndChargedInFull(TestContext context) {
        ServerWorld world = context.getWorld();
        RegistryWrapper.WrapperLookup registries = world.getRegistryManager();
        placeMachine(context);
        BlockPos lower = context.getAbsolutePos(MACHINE);
        int price = 1_234_567;
        check(price > 9999 && price < VendingOffer.MAX_PRICE,
                "the price of this test must lie above the old limit and inside the new one");
        VendingOffer dear = new VendingOffer(new ItemStack(Items.DIAMOND), VendingCurrency.COIN, price);
        VendingOffer dearest = new VendingOffer(new ItemStack(Items.APPLE, 2), VendingCurrency.MANA, VendingOffer.MAX_PRICE);
        List<VendingOffer> goods = List.of(dear, dearest);

        // Save: the editor's packet through its codec, then the service. / 保存：编辑界面的数据包先过编解码，再交给服务端。
        TestPlayer operator = TestPlayer.create(world, "vending-rich-op", 2, GameMode.CREATIVE);
        standAt(context, operator, NEAR);
        SaveVendingMachineC2SPacket save = roundTrip(world, wholePage(lower, goods));
        check(save.page().get(0).price() == price && save.page().get(1).price() == VendingOffer.MAX_PRICE,
                "the save packet changed a large price: " + save.page());
        VendingMachineService.save(operator, save);
        requireOffers(machine(context), goods, "a machine with seven-digit prices");

        // NBT: saved as an int and read back. / NBT：以 int 保存并读回。
        NbtCompound saved = machine(context).createNbt(registries);
        NbtList entries = saved.getList("offers", NbtElement.COMPOUND_TYPE);
        check(entries.getCompound(0).getInt("price") == price
                        && entries.getCompound(1).getInt("price") == VendingOffer.MAX_PRICE,
                "the saved prices: " + entries);
        VendingMachineBlockEntity reloaded = new VendingMachineBlockEntity(lower, context.getBlockState(MACHINE));
        reloaded.read(saved, registries);
        requireOffers(reloaded, goods, "seven-digit prices reloaded");

        // View: what the shop and the editor are shown, with a balance as large. / 视图：商店与编辑界面看到的内容，以及同样大的余额。
        RegistryByteBuf viewBuf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        VendingMachineViewS2CPacket.CODEC.encode(viewBuf, new VendingMachineViewS2CPacket(lower,
                VendingMachineViewS2CPacket.Mode.OPEN_SHOP, reloaded.offers(),
                List.of(VendingOffer.MAX_PRICE, Integer.MAX_VALUE, VendingPayment.NOT_HELD, 0, 7), Optional.empty()));
        VendingMachineViewS2CPacket view = VendingMachineViewS2CPacket.CODEC.decode(viewBuf);
        check(view.offers().size() == 2 && view.offers().get(0).sameAs(dear) && view.offers().get(1).sameAs(dearest),
                "the view packet changed a large price: " + view.offers());
        check(view.balance(VendingCurrency.COIN) == VendingOffer.MAX_PRICE
                        && view.balance(VendingCurrency.MANA) == Integer.MAX_VALUE
                        && view.balance(VendingCurrency.TIME_STAMP) == VendingPayment.NOT_HELD
                        && view.balance(VendingCurrency.HAO) == 7,
                "the view packet changed a balance: " + view.balances());

        // Buy: the offer the buyer saw, through the buy packet's codec. / 购买：买家看到的商品，经过购买数据包的编解码。
        RegistryByteBuf buyBuf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        BuyFromVendingMachineC2SPacket.CODEC.encode(buyBuf, new BuyFromVendingMachineC2SPacket(lower, 0, view.offers().get(0)));
        BuyFromVendingMachineC2SPacket buyDear = BuyFromVendingMachineC2SPacket.CODEC.decode(buyBuf);
        check(buyDear.expected().price() == price, "the buy packet changed a large price: " + buyDear.expected());
        BuyFromVendingMachineC2SPacket buyDearest = new BuyFromVendingMachineC2SPacket(lower, 1, view.offers().get(1));

        TestPlayer buyer = TestPlayer.create(world, "vending-rich", 0, GameMode.SURVIVAL);
        standAt(context, buyer, NEAR);
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(buyer);
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(buyer);
        inRound(buyer, () -> {
            shop.setBalance(price - 1);
            check(VendingPayment.balance(buyer, VendingCurrency.COIN) == price - 1, "the coin balance is read in full");
            VendingMachineService.buy(buyer, buyDear);
            check(hotbarIsEmpty(buyer) && shop.getBalance() == price - 1,
                    "a buyer one coin short of a seven-digit price got goods or paid: " + shop.getBalance());
            // The low digits alone would be affordable: a price cut to 16 bits is 54,919, to four digits 4,567.
            // 只看低位的话是买得起的：价格截到 16 位是 54,919，截到四位数是 4,567。
            shop.setBalance(60_000);
            VendingMachineService.buy(buyer, buyDear);
            check(hotbarIsEmpty(buyer) && shop.getBalance() == 60_000,
                    "a seven-digit price was compared by its low digits only: " + shop.getBalance());

            shop.setBalance(2_000_000);
            VendingMachineService.buy(buyer, buyDear);
            check(ItemStack.areEqual(buyer.getInventory().getStack(0), dear.stack()),
                    "a buyer with enough coins did not get the goods: " + buyer.getInventory().getStack(0));
            check(shop.getBalance() == 2_000_000 - price, "the whole seven-digit price was not charged: " + shop.getBalance());

            witch.setMana(VendingOffer.MAX_PRICE - 1);
            VendingMachineService.buy(buyer, buyDearest);
            check(buyer.getInventory().getStack(1).isEmpty() && witch.getMana() == VendingOffer.MAX_PRICE - 1,
                    "a buyer one mana short of the largest price got goods or paid: " + witch.getMana());
            witch.setMana(VendingOffer.MAX_PRICE + 5);
            VendingMachineService.buy(buyer, buyDearest);
            check(ItemStack.areEqual(buyer.getInventory().getStack(1), dearest.stack()) && witch.getMana() == 5,
                    "the largest price was not charged in full: mana " + witch.getMana());

            witch.setMana(VendingOffer.MAX_PRICE);
            fillShownSlots(buyer, 2);
            VendingMachineService.buy(buyer, buyDearest);
            check(witch.getMana() == VendingOffer.MAX_PRICE,
                    "the largest price did not come back in full without a free shown slot: mana " + witch.getMana());
        });
        witch.clearMana();
        context.complete();
    }

    /**
     * A free offer (price 0) in a currency the buyer does not hold: {@code VendingMachineService.purchase} skips the
     * "no such currency" refusal for a price of 0 and {@code VendingPayment.pay} only delivers at 0, so a free offer is
     * meant for everyone in the round.
     * 以买家不持有的货币定价的免费商品（价格 0）：{@code VendingMachineService.purchase} 在价格为 0 时跳过“不持有该货币”的拒绝，
     * {@code VendingPayment.pay} 在价格为 0 时只发货，因此免费商品本意是对局中人人可得。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFreeOfferNeedsNoCurrency(TestContext context) {
        ServerWorld world = context.getWorld();
        placeMachine(context);
        VendingOffer freeMana = new VendingOffer(new ItemStack(Items.APPLE), VendingCurrency.MANA, 0);
        stock(context, List.of(freeMana));
        TestPlayer buyer = TestPlayer.create(world, "vending-free", 0, GameMode.SURVIVAL);
        standAt(context, buyer, NEAR);
        inRound(buyer, () -> {
            VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(
                    context.getAbsolutePos(MACHINE), 0, freeMana));
            check(ItemStack.areEqual(buyer.getInventory().getStack(0), freeMana.stack()),
                    "a free mana offer was refused to a civilian (balance NOT_HELD = -1 is below the price 0)");
        });
        context.complete();
    }

    /**
     * The shop says why a purchase failed. A Time Stealer whose stamps are bound to another match cannot spend them:
     * the stamp purchase refuses before the goods are handed over, which the shop used to report as "no free hotbar
     * slot" although the hotbar was empty; it is "the purchase did not go through" now. A purchase that did reach the
     * delivery and found no free hotbar slot still says "no room". Neither charges anything.
     * 商店会说明购买失败的原因。邮票绑定在另一场对局上的窃时者无法花费邮票：邮票购买在交付货物之前就拒绝了，商店以前把它报告为
     * “快捷栏没有空位”，尽管快捷栏是空的；现在是“购买没有成功”。确实进行到交付、却发现快捷栏没有空位的购买仍然提示“没有空位”。
     * 两者都不扣除任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRefusedPaymentIsNotReportedAsNoRoom(TestContext context) {
        ServerWorld world = context.getWorld();
        placeMachine(context);
        VendingOffer stamped = new VendingOffer(new ItemStack(Items.BREAD), VendingCurrency.TIME_STAMP, 2);
        stock(context, List.of(stamped));
        BlockPos lower = context.getAbsolutePos(MACHINE);
        TestPlayer buyer = TestPlayer.create(world, "vending-stamps", 0, GameMode.SURVIVAL);
        NoticeHandler notices = new NoticeHandler(buyer);
        standAt(context, buyer, NEAR);
        TimeStealerPlayerComponent stealer = TimeStealerPlayerComponent.KEY.get(buyer);
        GameWorldComponent game = GameWorldComponent.KEY.get(world);

        inRound(buyer, () -> {
            game.addRole(buyer.getUuid(), SparkDlcRoles.timeStealer());
            buyer.getInventory().setStack(8, new ItemStack(SparkDlcItems.timeStamp(), 5));
            check(VendingPayment.balance(buyer, VendingCurrency.TIME_STAMP) == 5, "the Time Stealer holds 5 stamps: "
                    + VendingPayment.balance(buyer, VendingCurrency.TIME_STAMP));
            try {
                // Stamps of another match: the payment refuses before any delivery. / 另一场对局的邮票：扣费在交付之前就拒绝。
                stealer.bindMatch(UUID.randomUUID());
                VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 0, stamped));
                check("gui.sparkdlc.vending_machine.notice.failed".equals(notices.lastKey()),
                        "a refused payment with a free hotbar says the purchase failed, not no room: "
                                + notices.lastKey());
                check(buyer.getInventory().getStack(0).isEmpty() && TimeStampInventory.balance(buyer) == 5,
                        "nothing was delivered and nothing was charged");

                // The current match, a full hotbar and second row: the delivery was tried.
                // 当前对局、快捷栏与第二行已满：交付确实尝试过。
                stealer.bindMatch(null);
                for (int slot = 0; slot < 8; slot++) {
                    buyer.getInventory().setStack(slot, new ItemStack(Items.STONE));
                }
                fillSecondRow(buyer);
                VendingMachineService.buy(buyer, new BuyFromVendingMachineC2SPacket(lower, 0, stamped));
                check("gui.sparkdlc.vending_machine.notice.no_room".equals(notices.lastKey()),
                        "full shown slots still say no room: " + notices.lastKey());
                check(TimeStampInventory.balance(buyer) == 5, "the stamps came back: "
                        + TimeStampInventory.balance(buyer));
            } finally {
                stealer.clear();
                buyer.getInventory().clear();
            }
        });
        context.complete();
    }

    // -----------------------------------------------------------------------------------------------------------------

    /**
     * Keeps the notice of every shop view the server sends its player, and sends nothing; its superclass makes it the
     * player's handler. / 记下服务端发给该玩家的每个商店视图中的提示，不发送任何数据；其父类使它成为玩家的处理器。
     */
    private static final class NoticeHandler extends ServerPlayNetworkHandler {
        private @Nullable Text last;

        NoticeHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof CustomPayloadS2CPacket custom
                    && custom.payload() instanceof VendingMachineViewS2CPacket view) {
                last = view.notice().orElse(null);
            }
        }

        /** The translation key of the last notice, or null. / 最后一条提示的翻译键；没有则为 null。 */
        @Nullable String lastKey() {
            return last != null && last.getContent() instanceof TranslatableTextContent content
                    ? content.getKey() : null;
        }
    }

    /**
     * A fake server player with a chosen permission level. Fabric's own {@link FakePlayer#get} answers the server's op
     * list, which the game test server (op level 0) cannot grant level 2 through; nothing else differs.
     * 具有指定权限等级的假服务端玩家。Fabric 自带的 {@link FakePlayer#get} 查询服务器的 OP 列表，而游戏测试服务器（OP 等级 0）
     * 无法借此授予等级 2；除此之外别无不同。
     */
    private static final class TestPlayer extends FakePlayer {
        private final int permissionLevel;

        private TestPlayer(ServerWorld world, GameProfile profile, int permissionLevel) {
            super(world, profile);
            this.permissionLevel = permissionLevel;
        }

        static TestPlayer create(ServerWorld world, String name, int permissionLevel, GameMode mode) {
            TestPlayer player = new TestPlayer(world, new GameProfile(UUID.randomUUID(), name), permissionLevel);
            player.changeGameMode(mode);
            return player;
        }

        @Override
        protected int getPermissionLevel() {
            return permissionLevel;
        }
    }

    /**
     * Runs {@code body} with the player a civilian in an active round, then puts the world's round back as it was.
     * Everything happens inside one server task, so no tick and no other test ever sees the round; Wathe's
     * {@code isPlayerPlayingAndAlive} reads only the status, the role and the dead set.
     * 在玩家作为平民参与进行中对局的状态下执行 {@code body}，然后把世界的对局状态恢复原样。全部发生在同一个服务器任务里，因此没有
     * 任何 tick 或其他测试会看到这局对局；Wathe 的 {@code isPlayerPlayingAndAlive} 只读取状态、身份与死亡集合。
     */
    private static void inRound(ServerPlayerEntity player, Runnable body) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        GameWorldComponent.GameStatus before = game.getGameStatus();
        // Wathe stops the round of every world when the server starts, so the first ticks may still be STOPPING
        // (with nobody in it); that is no round, and it is put back as found.
        // Wathe 在服务器启动时会停止每个世界的对局，因此最初几刻可能仍是 STOPPING（且无人参与）；这不算对局，并按原样恢复。
        check(before != GameWorldComponent.GameStatus.ACTIVE && before != GameWorldComponent.GameStatus.STARTING
                        && game.getRoles().isEmpty(),
                "the game test server must not be running a round: " + before + ", roles " + game.getRoles());
        game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        try {
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the fake round is not running");
            body.run();
        } finally {
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(before);
        }
    }

    private static ActionResult place(TestContext context, TestPlayer placer, BlockPos target, float yaw) {
        return place(context, placer, target, yaw, new ItemStack(SparkDlcBlocks.vendingMachine(), 2));
    }

    /** Places {@code stack}, a machine item, on the floor below {@code target}. / 把售货机物品 {@code stack} 放在 {@code target} 下方的地面上。 */
    private static ActionResult place(TestContext context, TestPlayer placer, BlockPos target, float yaw, ItemStack stack) {
        BlockPos floor = context.getAbsolutePos(target.down());
        Vec3d stand = context.getAbsolute(new Vec3d(target.getX() + 0.5, target.getY(), target.getZ() + 3.5));
        placer.refreshPositionAndAngles(stand.x, stand.y, stand.z, yaw, 30.0F);
        placer.setStackInHand(Hand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(floor).add(0.0, 0.5, 0.0), Direction.UP, floor, false);
        return placer.getMainHandStack().useOnBlock(new ItemUsageContext(placer, Hand.MAIN_HAND, hit));
    }

    /** Both halves at {@link #MACHINE}, facing south. / 在 {@link #MACHINE} 放下朝南的上下两半。 */
    private static void placeMachine(TestContext context) {
        BlockState lower = SparkDlcBlocks.vendingMachine().getDefaultState()
                .with(VendingMachineBlock.FACING, Direction.SOUTH);
        context.setBlockState(MACHINE.down(), Blocks.STONE);
        context.setBlockState(MACHINE, lower);
        context.setBlockState(MACHINE.up(), lower.with(VendingMachineBlock.HALF, DoubleBlockHalf.UPPER));
        machine(context);
    }

    /** Stocks the machine through the editor's own path, as a creative operator. / 以创造模式管理员身份经由编辑界面自身的路径进货。 */
    private static void stock(TestContext context, List<VendingOffer> offers) {
        TestPlayer operator = TestPlayer.create(context.getWorld(), "vending-stock", 2, GameMode.CREATIVE);
        standAt(context, operator, NEAR);
        BlockPos lower = context.getAbsolutePos(MACHINE);
        // One packet per page, in order, as the editor sends them. / 与编辑界面相同，按顺序每页一个数据包。
        int start = 0;
        do {
            List<VendingOffer> page = offers.subList(start, Math.min(offers.size(), start + VendingOffer.PAGE_SIZE));
            VendingMachineService.save(operator, new SaveVendingMachineC2SPacket(lower, start, offers.size(), page));
            start += VendingOffer.PAGE_SIZE;
        } while (start < offers.size());
        requireOffers(machine(context), offers, "the stocked machine");
    }

    /** A save of a machine of one page. / 只有一页的售货机的保存。 */
    private static SaveVendingMachineC2SPacket wholePage(BlockPos pos, List<VendingOffer> page) {
        return new SaveVendingMachineC2SPacket(pos, 0, page.size(), page);
    }

    /** {@code count} empty slots, to be filled. / {@code count} 个待填的空货位。 */
    private static List<VendingOffer> slots(int count) {
        return new ArrayList<>(Collections.nCopies(count, VendingOffer.EMPTY));
    }

    /** The machine holds exactly {@code expected} (trailing empty slots dropped), slot for slot. / 售货机逐个货位恰好是 {@code expected}（去掉末尾空货位）。 */
    private static void requireOffers(VendingMachineBlockEntity machine, List<VendingOffer> expected, String what) {
        List<VendingOffer> wanted = VendingOffer.normalize(expected);
        List<VendingOffer> actual = machine.offers();
        check(actual.size() == wanted.size(), what + ": " + actual.size() + " slots, expected " + wanted.size());
        for (int slot = 0; slot < wanted.size(); slot++) {
            VendingOffer offer = actual.get(slot);
            check(offer.sameAs(wanted.get(slot)) && offer.stack().getCount() == wanted.get(slot).stack().getCount(),
                    what + ": slot " + slot + " is " + offer + ", expected " + wanted.get(slot));
        }
    }

    private static SaveVendingMachineC2SPacket roundTrip(ServerWorld world, SaveVendingMachineC2SPacket packet) {
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        SaveVendingMachineC2SPacket.CODEC.encode(buf, packet);
        return SaveVendingMachineC2SPacket.CODEC.decode(buf);
    }

    private static VendingMachineBlockEntity machine(TestContext context) {
        return machineAt(context, MACHINE);
    }

    private static VendingMachineBlockEntity machineAt(TestContext context, BlockPos pos) {
        if (context.getBlockEntity(pos) instanceof VendingMachineBlockEntity machine) {
            return machine;
        }
        throw new GameTestException("no vending machine block entity at " + pos);
    }

    private static void standAt(TestContext context, ServerPlayerEntity player, Vec3d relative) {
        Vec3d pos = context.getAbsolute(relative);
        player.refreshPositionAndAngles(pos.x, pos.y, pos.z, 180.0F, 0.0F);
    }

    /** Paper with a custom name: an item with data components that stacks. / 带自定义名称的纸：带数据组件且可堆叠的物品。 */
    private static ItemStack ticket(int count) {
        ItemStack stack = new ItemStack(Items.PAPER, count);
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Dining car ticket"));
        return stack;
    }

    /**
     * Fills the hotbar from {@code from} and the limited inventory's second row (27-35) with stone: a purchase lands in
     * either shown row (owner 2026-12-05), so "no room" needs both full. The stacks already in the hotbar before
     * {@code from} are filled to their max count, because goods join a stack of their own kind first (owner 2026-12-14).
     * 用石头填满从 {@code from} 起的快捷栏与受限物品栏的第二行（27-35）：购买会落在任一显示行（所有者 2026-12-05），因此“没有空位”
     * 需要两行都满。{@code from} 之前快捷栏里已有的堆叠补到最大数量，因为商品会先并入同类的堆叠（所有者 2026-12-14）。
     */
    private static void fillShownSlots(ServerPlayerEntity player, int from) {
        for (int slot = 0; slot < from; slot++) {
            ItemStack held = player.getInventory().getStack(slot);
            if (!held.isEmpty()) {
                held.setCount(held.getMaxCount());
            }
        }
        for (int slot = from; slot < LimitedInventoryRows.ROW_SIZE; slot++) {
            player.getInventory().setStack(slot, new ItemStack(Items.STONE));
        }
        fillSecondRow(player);
    }

    private static void fillSecondRow(ServerPlayerEntity player) {
        for (int slot = LimitedInventoryRows.SECOND_ROW_START; slot < LimitedInventoryRows.SECOND_ROW_END; slot++) {
            player.getInventory().setStack(slot, new ItemStack(Items.STONE));
        }
    }

    private static void clearSecondRow(ServerPlayerEntity player) {
        for (int slot = LimitedInventoryRows.SECOND_ROW_START; slot < LimitedInventoryRows.SECOND_ROW_END; slot++) {
            player.getInventory().setStack(slot, ItemStack.EMPTY);
        }
    }

    private static boolean hotbarIsEmpty(ServerPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            if (!player.getInventory().getStack(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static void check(boolean condition, String rule) {
        if (!condition) {
            throw new GameTestException(rule);
        }
    }
}
