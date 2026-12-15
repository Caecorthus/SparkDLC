package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPlayerComponent;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtInt;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.level.ServerWorldProperties;
import org.jetbrains.annotations.Nullable;

/**
 * Round behavior of the commerce scene devices, measured against the parameters extracted from
 * the source world export: the sewer's ticket office sells 神秘信物 at 350 money with at most two
 * purchases per player, its gate opens only for the matching pass and swings shut on its own,
 * six of the eight zipline anchors resolve to their relative partner while two stay honestly
 * unconnected, and the lottery machines draw weighted registered prizes for minigame tokens
 * without ever consulting or writing archived playthrough state.
 * 交易类场景设备的局内行为，预期全部取自源世界导出参数：下水道售票处以 350 money 出售神秘信物、
 * 每位玩家限购两张；闸机只为匹配的通行票开门并自行关闭；八条滑索锚点中六条解析到相对端点、两条
 * 如实保持未接；抽奖机以小游戏代币按权重抽取已注册奖品，从不查阅或写回任何归档游玩状态。
 */
public final class SceneCommerceGameTest implements FabricGameTest {
    private static final String TICKET_ID = "737dcfbb-70ee-4853-9d95-a31c7e46e047";

    private static NbtCompound marker(String originalName, NbtCompound entity) {
        NbtCompound tag = new NbtCompound();
        NbtCompound state = new NbtCompound();
        state.putString("Name", originalName);
        tag.put("state", state);
        tag.put("originalEntity", entity);
        return tag;
    }

    private static NbtCompound halfMarker(String originalName, String half, NbtCompound entity) {
        NbtCompound tag = marker(originalName, entity);
        NbtCompound properties = new NbtCompound();
        properties.putString("half", half);
        tag.getCompound("state").put("Properties", properties);
        return tag;
    }

    private static NbtCompound officeEntity() {
        NbtCompound entity = new NbtCompound();
        entity.putInt("Price", 350);
        entity.putString("Currency", "money");
        entity.putInt("MaxPurchases", 2);
        entity.putInt("Uses", 3);
        entity.putString("TicketId", TICKET_ID);
        entity.putString("TicketName", "神秘信物");
        entity.putString("id", "trainmurdermystery:ticket_office");
        return entity;
    }

    private static NbtCompound gateEntity() {
        NbtCompound entity = new NbtCompound();
        entity.putString("TicketId", TICKET_ID);
        entity.putString("TicketName", "神秘信物");
        entity.putString("id", "trainmurdermystery:ticket_gate");
        return entity;
    }

    private static NbtCompound ziplineEntity(int dx, int dy, int dz) {
        NbtCompound entity = new NbtCompound();
        NbtList connections = new NbtList();
        NbtList offset = new NbtList();
        offset.add(NbtInt.of(dx));
        offset.add(NbtInt.of(dy));
        offset.add(NbtInt.of(dz));
        connections.add(offset);
        entity.put("Connections", connections);
        entity.putString("id", "trainmurdermystery:zipline");
        return entity;
    }

    private static NbtCompound lotteryEntity(int drawCost) {
        NbtCompound entity = new NbtCompound();
        entity.putInt("drawCost", drawCost);
        entity.putString("drawCurrency", "minigame_token");
        NbtList shop = new NbtList();
        NbtCompound valid = new NbtCompound();
        NbtCompound apple = new NbtCompound();
        apple.putString("id", "minecraft:apple");
        apple.putInt("count", 1);
        valid.put("item", apple);
        valid.putInt("weight", 1);
        valid.putInt("price", 4);
        valid.putString("currency", "minigame_token");
        shop.add(valid);
        NbtCompound missing = new NbtCompound();
        NbtCompound ghost = new NbtCompound();
        ghost.putString("id", "sparkdlc_test:missing_prize");
        ghost.putInt("count", 1);
        missing.put("item", ghost);
        missing.putInt("weight", 99);
        missing.putInt("price", 4);
        missing.putString("currency", "minigame_token");
        shop.add(missing);
        entity.put("shop", shop);
        entity.putString("id", "noellesroles:lottery_machine");
        return entity;
    }

    /**
     * The office sells exactly MaxPurchases passes per player and round: full purse first,
     * then the honest refusal of a third buy — and the passes carry the gate identity, the
     * credit and the archived display name. 售票处按每人每局 MaxPurchases 恰好售票：余额充足先售，
     * 第三张如实拒绝——票上携带来自归档的闸机身份、次数额度与显示名。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_commerce_office")
    public void officeSellsAtMostMaxPurchasesTicketsPerRound(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        BlockPos office = context.getAbsolutePos(new BlockPos(2, 2, 2));
        world.setBlockState(office, Blocks.CUT_COPPER.getDefaultState());
        var devices = new SceneCommerce(world, new NbtCompound(),
                Map.of(office, marker("starrailexpress:ticket_office", officeEntity())));
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            PlayerShopComponent.KEY.get(player).setBalance(1000);
            context.assertTrue(devices.use(player, office), "the office use was not consumed");
            context.assertTrue(PlayerShopComponent.KEY.get(player).getBalance() == 650,
                    "the first pass did not cost exactly its archived 350");
            context.assertTrue(devices.use(player, office), "the second buy was not consumed");
            context.assertTrue(PlayerShopComponent.KEY.get(player).getBalance() == 300,
                    "the second pass did not cost exactly its archived 350");
            context.assertTrue(countTickets(player) == 2, "two purchases delivered a wrong number of passes");
            ItemStack pass = firstTicket(player);
            context.assertTrue(pass != null, "no pass landed in the shown slots");
            var data = pass.get(DataComponentTypes.CUSTOM_DATA).copyNbt();
            context.assertTrue(TICKET_ID.equals(data.getString(SceneTicket.ID_KEY)),
                    "the pass lost its gate identity");
            context.assertTrue(data.getInt(SceneTicket.USES_KEY) == 3, "the pass lost its opening credit");
            context.assertTrue("神秘信物".equals(pass.getName().getString()), "the pass lost its archived name");
            context.assertTrue(devices.use(player, office), "the refused third buy was not consumed");
            context.assertTrue(countTickets(player) == 2 && PlayerShopComponent.KEY.get(player).getBalance() == 300,
                    "the purchase limit sold or charged a third pass");
        } finally {
            devices.close();
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(status);
            player.cleanup();
        }
        context.complete();
    }

    /**
     * The gate never answers a bare hand — either half — while a matching pass opens it exactly
     * once per credit and the door closes itself when the opening expires. 闸机对空手——无论哪个
     * 半身——永不响应；匹配的票按额度恰好支付开门，开闸到期后门自行关闭。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_commerce_gate")
    public void gateOpensOnlyForMatchingTicketAndClosesItself(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        long time = world.getTime();
        TestPlayer player = new TestPlayer(world);
        BlockPos lower = context.getAbsolutePos(new BlockPos(2, 2, 2));
        placeDoor(world, lower);
        var devices = new SceneCommerce(world, new NbtCompound(), Map.of(
                lower, halfMarker("starrailexpress:ticket_gate", "lower", gateEntity()),
                lower.up(), halfMarker("starrailexpress:ticket_gate", "upper", new NbtCompound())));
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            context.assertTrue(devices.use(player, lower), "a bare hand use was not consumed");
            context.assertTrue(!isOpen(world, lower), "a bare hand swung the gate open");
            context.assertTrue(devices.use(player, lower.up()), "the upper half use was not consumed");
            context.assertTrue(!isOpen(world, lower), "the upper half answered a bare hand");

            ItemStack forged = SceneTicket.create(UUID.randomUUID().toString(), 3, "神秘信物");
            player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, forged);
            context.assertTrue(devices.use(player, lower), "a forged pass use was not consumed");
            context.assertTrue(!isOpen(world, lower), "a foreign pass opened the gate");

            ItemStack pass = SceneTicket.create(TICKET_ID, 2, "神秘信物");
            player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, pass);
            context.assertTrue(devices.use(player, lower), "a genuine pass use was not consumed");
            context.assertTrue(isOpen(world, lower), "a genuine pass never opened the gate");
            context.assertTrue(isOpen(world, lower.up()), "the upper half stayed shut");
            context.assertTrue(pass.get(DataComponentTypes.CUSTOM_DATA).copyNbt().getInt(SceneTicket.USES_KEY) == 1,
                    "the opening did not spend exactly one credit");
            context.assertTrue(devices.use(player, lower), "the second pass use was not consumed");
            context.assertTrue(pass.get(DataComponentTypes.CUSTOM_DATA).copyNbt().getInt(SceneTicket.USES_KEY) == 1,
                    "a repeated tap charged the same opening twice");
            ((ServerWorldProperties) world.getLevelProperties()).setTime(time + SceneTicketGate.OPEN_TICKS + 1);
            devices.tick(List.of(player));
            context.assertTrue(!isOpen(world, lower), "the gate never closed itself");
            context.assertTrue(devices.use(player, lower.up()) && isOpen(world, lower), "second opening failed");
            context.assertTrue(pass.isEmpty() && countTickets(player) == 0, "the last credit left a dead pass behind");
        } finally {
            devices.close();
            ((ServerWorldProperties) world.getLevelProperties()).setTime(time);
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(status);
            player.cleanup();
        }
        context.complete();
    }

    /**
     * A connected anchor glides its rider to the partner endpoint within distance/SPEED ticks;
     * an archived dead end announces itself and sends nobody anywhere. 连通的锚点在距离/速度对应
     * 的 tick 内把乘者送到对端；归档的死端如实提示，不把任何人送去任何地方。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_commerce_zipline")
    public void ziplineRidesToThePartnerAndDeadEndsSaySo(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        BlockPos anchor = context.getAbsolutePos(new BlockPos(2, 4, 2));
        BlockPos deadEnd = context.getAbsolutePos(new BlockPos(2, 4, 8));
        BlockPos partner = anchor.add(0, 1, 3);
        world.setBlockState(anchor, Blocks.CHAIN.getDefaultState());
        world.setBlockState(partner, Blocks.CHAIN.getDefaultState());
        world.setBlockState(deadEnd, Blocks.CHAIN.getDefaultState());
        var devices = new SceneCommerce(world, new NbtCompound(), Map.of(
                anchor, marker("trainmurdermystery:zipline", ziplineEntity(0, 1, 3)),
                deadEnd, marker("trainmurdermystery:zipline", ziplineEntity(0, 0, 0))));
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            player.refreshPositionAndAngles(deadEnd.getX() + 0.5, deadEnd.getY(), deadEnd.getZ() + 0.5, 0, 0);
            context.assertTrue(devices.use(player, deadEnd), "the dead end use was not consumed");
            double[] before = {player.getX(), player.getY(), player.getZ()};
            for (int i = 0; i < 20; i++) {
                devices.tick(List.of(player));
            }
            context.assertTrue(player.getX() == before[0] && player.getY() == before[1] && player.getZ() == before[2],
                    "an unconnected anchor moved its rider");

            player.refreshPositionAndAngles(anchor.getX() + 0.5, anchor.getY(), anchor.getZ() + 0.5, 0, 0);
            context.assertTrue(devices.use(player, anchor), "the connected anchor use was not consumed");
            for (int i = 0; i < 40; i++) {
                devices.tick(List.of(player));
            }
            Vec3d target = Vec3d.ofBottomCenter(partner);
            context.assertTrue(player.getPos().squaredDistanceTo(target) < 0.5,
                    "the ride never reached the partner endpoint: " + player.getPos() + " vs " + target);
            context.assertTrue(player.fallDistance == 0.0F, "the ride accumulated fall damage");
        } finally {
            devices.close();
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(status);
            player.cleanup();
        }
        context.complete();
    }

    /**
     * The machine draws only registered prizes, charges its drawCost in minigame tokens only
     * when the prize lands, throttles repeats on its cooldown and honestly refuses an empty
     * purse. 机器只抽已注册奖品，奖品落袋时才按 drawCost 扣除小游戏代币，按冷却节流连抽，并在
     * 余额耗尽时如实拒绝。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_commerce_lottery")
    public void lotteryDrawsRegisteredPrizesForTokensAtomically(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        long time = world.getTime();
        TestPlayer player = new TestPlayer(world);
        NbtCompound config = new NbtCompound();
        MapTaskConfiguration.setEnabled(config, MapTaskConfiguration.Feature.MINIGAMES, true);
        MapTaskConfiguration.setReward(config, MapTaskConfiguration.TaskType.MATH,
                new MapTaskConfiguration.Reward(MapTaskConfiguration.RewardMode.CUSTOM, 0, 2, 0));
        MapTaskService.configureWorld(world, config);
        BlockPos lower = context.getAbsolutePos(new BlockPos(2, 2, 2));
        world.setBlockState(lower, Blocks.CUT_COPPER.getDefaultState());
        world.setBlockState(lower.up(), Blocks.CHISELED_COPPER.getDefaultState());
        var pool = lotteryEntity(2);
        pool.getList("shop",10).getCompound(0).getCompound("item").putString("id", "watheextraitems:flow_dust");
        var dust = net.minecraft.registry.Registries.ITEM.get(net.minecraft.util.Identifier.of("watheextraitems:flow_dust"));
        context.assertTrue(dust != Items.AIR, "missing linked prize");
        var devices = new SceneCommerce(world, new NbtCompound(), Map.of(
                lower, halfMarker("noellesroles:lottery_machine", "lower", pool),
                lower.up(), halfMarker("noellesroles:lottery_machine", "upper", new NbtCompound())));
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            context.assertTrue(MapTaskService.assign(player, "minigame:math"), "the token fixture was not assigned");
            context.assertTrue(MapTaskService.finishMinigame(player, "math"), "the token fixture was not finished");
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens() == 2,
                    "the fixture did not award its configured two tokens");

            context.assertTrue(devices.use(player, lower), "the first draw was not consumed");
            context.assertTrue(player.getInventory().count(dust) == 1,
                    "the draw never delivered its prize");
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens() == 0,
                    "the draw did not charge exactly its archived drawCost");

            context.assertTrue(MapTaskService.assign(player, "minigame:math"), "the second fixture was not assigned");
            context.assertTrue(MapTaskService.finishMinigame(player, "math"), "the second fixture was not finished");
            context.assertTrue(devices.use(player, lower.up()), "the cooled-down draw was not consumed");
            context.assertTrue(player.getInventory().count(dust) == 1
                            && MapTaskPlayerComponent.KEY.get(player).tokens() == 2,
                    "the machine drew again inside its cooldown");

            ((ServerWorldProperties) world.getLevelProperties()).setTime(time + SceneLotteryMachine.COOLDOWN_TICKS + 1);
            context.assertTrue(devices.use(player, lower), "the expired-cooldown draw was not consumed");
            context.assertTrue(player.getInventory().count(dust) == 2
                            && MapTaskPlayerComponent.KEY.get(player).tokens() == 0,
                    "the cooled machine did not draw or did not charge again");

            ((ServerWorldProperties) world.getLevelProperties()).setTime(time + 2 * SceneLotteryMachine.COOLDOWN_TICKS + 2);
            context.assertTrue(devices.use(player, lower), "the broke draw was not consumed");
            context.assertTrue(player.getInventory().count(dust) == 2
                            && MapTaskPlayerComponent.KEY.get(player).tokens() == 0,
                    "an empty purse still drew a prize");
        } finally {
            devices.close();
            MapTaskService.clear(player);
            ((ServerWorldProperties) world.getLevelProperties()).setTime(time);
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(status);
            player.cleanup();
            MapTaskService.forgetWorld(world);
        }
        context.complete();
    }

    /** Missing test prizes are excluded without altering either source compound. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_commerce_preservation")
    public void unregisteredPrizesAreSkippedAndMarkersStayUntouched(TestContext context) {
        ServerWorld world = context.getWorld();
        NbtCompound entity = lotteryEntity(0);
        NbtCompound before = entity.copy();
        NbtCompound marker = halfMarker("noellesroles:lottery_machine", "lower", entity);
        NbtCompound markerBefore = marker.copy();
        var devices = new SceneCommerce(world, new NbtCompound(),
                Map.of(context.getAbsolutePos(new BlockPos(2, 2, 2)), marker));
        devices.close();
        context.assertTrue(entity.equals(before), "the device mutated the archived block entity");
        context.assertTrue(marker.equals(markerBefore), "the device mutated its scene marker");
        context.complete();
    }

    private static void placeDoor(ServerWorld world, BlockPos lower) {
        var state = Blocks.DARK_OAK_DOOR.getDefaultState();
        world.setBlockState(lower, state.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        world.setBlockState(lower.up(), state.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    private static boolean isOpen(ServerWorld world, BlockPos pos) {
        var state = world.getBlockState(pos);
        return state.contains(Properties.OPEN) && state.get(Properties.OPEN);
    }

    private static int countTickets(TestPlayer player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (SceneTicket.matches(stack, TICKET_ID)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static @Nullable ItemStack firstTicket(TestPlayer player) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (SceneTicket.matches(stack, TICKET_ID)) {
                return stack;
            }
        }
        return null;
    }

    private static final class TestPlayer extends ServerPlayerEntity {
        TestPlayer(ServerWorld world) {
            super(world.getServer(), world, new GameProfile(UUID.randomUUID(), "scene-commerce"),
                    SyncedClientOptions.createDefault());
            new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), this,
                    ConnectedClientData.createDefault(getGameProfile(), false)) {
                @Override public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) { }
            };
            world.onPlayerConnected(this);
        }

        @Override public void tick() { }

        void cleanup() {
            getServerWorld().removePlayer(this, RemovalReason.DISCARDED);
        }
    }
}
