package dev.caecorthus.sparkdlc.compat;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapCameraViewEntity;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapSecurityMonitorBlockEntity;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapSecurityMonitorViewing;
import dev.caecorthus.sparkdlc.round.interaction.MapInteractionLock;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.index.WatheBlocks;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.SetCameraEntityS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

/** Public use interactions, the round's map interaction lock, atomic inventory/payment effects and camera-session lifecycle. */
public final class MapContentInteractionGameTest implements FabricGameTest {
    private static Block block(String id) {
        Identifier key = Identifier.of(id);
        if (!Registries.BLOCK.containsId(key)) throw new AssertionError("Missing block " + id);
        return Registries.BLOCK.get(key);
    }

    private static BlockPos place(TestContext context, String id, int x) {
        BlockPos pos = context.getAbsolutePos(new BlockPos(x, 2, 2));
        context.getWorld().setBlockState(pos.down(), Blocks.STONE.getDefaultState());
        var state = block(id).getDefaultState();
        context.getWorld().setBlockState(pos, state);
        if (state.contains(Properties.DOUBLE_BLOCK_HALF))
            context.getWorld().setBlockState(pos.up(), state.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        return pos;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_use_pump")
    public void pumpGivesOneWaterBottleAfterFivePressesAndRespectsCooldown(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = place(context, "noellesroles:water_pump", 1);
        TestPlayer player = new TestPlayer(world, "pump-use");
        try {
            for (int i = 0; i < 4; i++) player.use(pos);
            context.assertTrue(player.getInventory().count(Items.POTION) == 0, "pump dispensed before the fifth press");
            player.use(pos.up());
            context.assertTrue(player.getInventory().count(Items.POTION) == 1, "upper-half fifth press did not dispense one bottle");
            for (int i = 0; i < 10; i++) player.use(pos);
            context.assertTrue(player.getInventory().count(Items.POTION) == 1, "cooldown allowed repeat bottle delivery");
            NbtCompound saved = world.getBlockEntity(pos).createNbt(world.getRegistryManager());
            context.assertTrue(saved.getInt("CooldownTicks") > 0, "pump cooldown did not persist");
        } finally { player.cleanup(); }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_round_interaction_lock")
    public void aRoundLocksTheMapsStorageAndLootProps(TestContext context) {
        ServerWorld world = context.getWorld();
        TestPlayer player = new TestPlayer(world, "round-lock");
        BlockPos chest = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockPos pot = context.getAbsolutePos(new BlockPos(3, 1, 1));
        BlockPos berries = context.getAbsolutePos(new BlockPos(5, 1, 1));
        world.setBlockState(chest, Blocks.CHEST.getDefaultState());
        ((net.minecraft.block.entity.ChestBlockEntity) world.getBlockEntity(chest)).setStack(0, new ItemStack(Items.DIAMOND));
        world.setBlockState(pot, Blocks.POTTED_POPPY.getDefaultState());
        world.setBlockState(berries.down(), Blocks.GRASS_BLOCK.getDefaultState());
        world.setBlockState(berries, Blocks.SWEET_BERRY_BUSH.getDefaultState().with(Properties.AGE_3, 3));
        var frame = new net.minecraft.entity.decoration.ItemFrameEntity(net.minecraft.entity.EntityType.ITEM_FRAME, world);
        frame.setHeldItemStack(new ItemStack(Items.BREAD), false);
        var painting = new net.minecraft.entity.decoration.painting.PaintingEntity(net.minecraft.entity.EntityType.PAINTING, world);
        var stand = new ArmorStandEntity(net.minecraft.entity.EntityType.ARMOR_STAND, world);
        var villager = new net.minecraft.entity.passive.VillagerEntity(net.minecraft.entity.EntityType.VILLAGER, world);
        var pig = new net.minecraft.entity.passive.PigEntity(net.minecraft.entity.EntityType.PIG, world);
        var horse = new net.minecraft.entity.passive.HorseEntity(net.minecraft.entity.EntityType.HORSE, world);
        horse.setTame(true);
        try {
            player.changeGameMode(GameMode.ADVENTURE);
            inRound(player, () -> {
                player.use(chest);
                context.assertTrue(player.currentScreenHandler == player.playerScreenHandler, "a chest opened during the round");
                player.use(pot);
                context.assertTrue(world.getBlockState(pot).isOf(Blocks.POTTED_POPPY) && !player.getInventory().contains(new ItemStack(Items.POPPY)),
                        "the flower came out of its pot");
                player.use(berries);
                context.assertTrue(world.getBlockState(berries).get(Properties.AGE_3) == 3, "the berries were picked");
                for (var block : List.of(Blocks.BARREL, Blocks.FURNACE, Blocks.HOPPER, Blocks.CRAFTING_TABLE, Blocks.ANVIL, Blocks.ENDER_CHEST,
                        Blocks.CHISELED_BOOKSHELF, Blocks.JUKEBOX, Blocks.DECORATED_POT, Blocks.COMPOSTER, Blocks.FLOWER_POT)) {
                    BlockPos pos = context.getAbsolutePos(new BlockPos(1, 1, 3));
                    world.setBlockState(pos, block.getDefaultState());
                    context.assertTrue(locked(player, world, pos), Registries.BLOCK.getId(block) + " stayed usable");
                }
                for (String id : List.of("noellesroles:vending_machines", "sparkdlc:teleport_pad", "minecraft:lectern")) {
                    BlockPos pos = context.getAbsolutePos(new BlockPos(3, 1, 3));
                    world.setBlockState(pos, Registries.BLOCK.get(Identifier.of(id)).getDefaultState());
                    context.assertTrue(!locked(player, world, pos), id + " became locked");
                }
                // A locked block only loses its own use: the click passes on, so the held item still runs, and nothing
                // of the block's use happens on the way. / 被锁的方块只失去自身的使用：点击继续传递，手持物品照常使用，
                // 途中方块自身的使用完全不发生。
                BlockPos jukebox = context.getAbsolutePos(new BlockPos(1, 1, 3));
                world.setBlockState(jukebox, Blocks.JUKEBOX.getDefaultState());
                ItemStack disc = new ItemStack(Items.MUSIC_DISC_13);
                player.setStackInHand(Hand.MAIN_HAND, disc);
                var passed = player.interactionManager.interactBlock(player, world, disc, Hand.MAIN_HAND,
                        new BlockHitResult(Vec3d.ofCenter(jukebox), Direction.UP, jukebox, false));
                context.assertTrue(passed == net.minecraft.util.ActionResult.PASS, "a locked block ended the whole right-click: " + passed);
                context.assertTrue(player.getMainHandStack().isOf(Items.MUSIC_DISC_13)
                        && !world.getBlockState(jukebox).get(Properties.HAS_RECORD), "the jukebox took the held disc");
                player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
                // A Wathe ornament forwards its use to the block it hangs on; the lock follows it there.
                // Wathe 装饰物把使用转发给它所挂的方块；锁会追到那里。
                BlockPos barrel = context.getAbsolutePos(new BlockPos(5, 1, 3));
                BlockPos ornament = barrel.east();
                world.setBlockState(barrel, Blocks.BARREL.getDefaultState());
                world.setBlockState(ornament, block("wathe:gold_ornament").getDefaultState().with(Properties.FACING, Direction.EAST));
                context.assertTrue(locked(player, world, ornament), "an ornament on a barrel stayed usable");
                player.use(ornament);
                context.assertTrue(player.currentScreenHandler == player.playerScreenHandler, "a barrel opened through its ornament");
                world.setBlockState(barrel, Blocks.STONE.getDefaultState());
                context.assertTrue(!locked(player, world, ornament), "an ornament on a plain block became locked");
                for (var entity : List.of(frame, stand, villager)) {
                    context.assertTrue(useEntity(player, world, entity) == net.minecraft.util.ActionResult.FAIL, entity.getType() + " stayed usable");
                }
                for (var entity : List.of(frame, painting, stand)) {
                    context.assertTrue(attackEntity(player, world, entity) == net.minecraft.util.ActionResult.FAIL, entity.getType() + " could be struck");
                }
            context.assertTrue(!MapInteractionLock.isLockedUse(pig) && !MapInteractionLock.isLockedAttack(pig), "an ordinary mob got locked");
            horse.openInventory(player);
            context.assertTrue(player.currentScreenHandler == player.playerScreenHandler, "a horse inventory opened during the round");
            // A camel opens through its own override, never through AbstractHorseEntity's. / 骆驼经由自己的重写打开，不经过 AbstractHorseEntity 的实现。
            var camel = new net.minecraft.entity.passive.CamelEntity(net.minecraft.entity.EntityType.CAMEL, world);
            camel.setTame(true);
            camel.openInventory(player);
            context.assertTrue(player.currentScreenHandler == player.playerScreenHandler, "a camel inventory opened during the round");

            player.changeGameMode(GameMode.CREATIVE);
            player.use(chest);
            context.assertTrue(player.currentScreenHandler != player.playerScreenHandler, "a creative editor could not open the chest");
            player.closeHandledScreen();
            context.assertTrue(!MapInteractionLock.applies(player), "creative editors are locked");
        });

        player.changeGameMode(GameMode.ADVENTURE);
        // A fresh test server may still be STOPPING the round Wathe ends at start-up; that still counts as the round.
        // 刚启动的测试服务器可能仍处于 Wathe 启动时结束对局的 STOPPING 阶段，这仍算对局之中。
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
        try {
            player.use(chest);
            context.assertTrue(player.currentScreenHandler != player.playerScreenHandler, "the lock outlived the round");
            player.closeHandledScreen();
            context.assertTrue(!MapInteractionLock.applies(player), "item frames stayed locked after the round");
        } finally {
            game.setGameStatus(status);
        }
        } finally {
            player.cleanup();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_round_display_lock")
    public void aRoundLocksHangingSignsAndCrockeryButKeepsTaskTraysUsable(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(new BlockPos(3, 2, 3));
        for (BlockPos support : List.of(pos.up(), pos.down(), pos.east(), pos.west())) {
            world.setBlockState(support, Blocks.STONE.getDefaultState());
        }
        var hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.NORTH, pos, false);
        var displays = new ArrayList<Block>(List.of(Blocks.OAK_HANGING_SIGN, Blocks.BAMBOO_WALL_HANGING_SIGN));
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("handcrafted")) {
            for (String material : List.of("terracotta", "wood", "yellow")) {
                displays.add(block("handcrafted:" + material + "_crockery_combo"));
            }
        }
        TestPlayer player = new TestPlayer(world, "display-lock");
        try {
            player.changeGameMode(GameMode.ADVENTURE);
            inRound(player, () -> {
                for (Block display : displays) {
                    var state = display.getDefaultState();
                    world.setBlockState(pos, state);
                    ItemStack item = new ItemStack(Items.DIAMOND);
                    player.setStackInHand(Hand.OFF_HAND, item);
                    var result = state.onUseWithItem(item, world, player, Hand.OFF_HAND, hit);
                    context.assertTrue(result == ItemActionResult.SKIP_DEFAULT_BLOCK_INTERACTION && item.getCount() == 1,
                            display + " accepted an item or blocked its use");

                    // Seed the display through its own interaction when the decoration mod is installed.
                    // 安装装饰模组时，通过正常交互给展示位放入物品。
                    player.changeGameMode(GameMode.CREATIVE);
                    context.assertTrue(!locked(player, world, pos), display + " was locked for an editor");
                    state.onUseWithItem(item, world, player, Hand.OFF_HAND, hit);
                    var stored = world.getBlockEntity(pos).createNbt(world.getRegistryManager());
                    if (Registries.BLOCK.getId(display).getNamespace().equals("handcrafted")) {
                        context.assertTrue(stored.contains("item"), display + " did not store the editor's item");
                    }
                    player.setStackInHand(Hand.OFF_HAND, ItemStack.EMPTY);
                    player.changeGameMode(GameMode.ADVENTURE);
                    player.use(pos);
                    context.assertTrue(state.onUse(world, player, hit) == ActionResult.PASS && player.getMainHandStack().isEmpty()
                                    && stored.equals(world.getBlockEntity(pos).createNbt(world.getRegistryManager())),
                            display + " released its item during the round");
                }
                for (Block usable : List.of(Blocks.OAK_SIGN, WatheBlocks.FOOD_PLATTER, WatheBlocks.DRINK_TRAY)) {
                    world.setBlockState(pos, usable.getDefaultState());
                    context.assertTrue(!locked(player, world, pos), usable + " became locked");
                }
            });
        } finally { player.cleanup(); }
        context.complete();
    }

    private static boolean locked(TestPlayer player, ServerWorld world, BlockPos pos) {
        return MapInteractionLock.locksBlock(player, world, pos);
    }

    private static net.minecraft.util.ActionResult useEntity(TestPlayer player, ServerWorld world, net.minecraft.entity.Entity entity) {
        return net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(player, world, Hand.MAIN_HAND, entity, null);
    }

    private static net.minecraft.util.ActionResult attackEntity(TestPlayer player, ServerWorld world, net.minecraft.entity.Entity entity) {
        return net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.invoker().interact(player, world, Hand.MAIN_HAND, entity, null);
    }

    private static void offer(ServerWorld world, BlockPos pos, ItemStack stack) {
        NbtCompound entry = new NbtCompound();
        entry.put("item", stack.encode(world.getRegistryManager()));
        entry.putString("currency", "money"); entry.putInt("price", 3); entry.putInt("weight", 1);
        NbtList shop = new NbtList(); shop.add(entry);
        NbtCompound data = new NbtCompound(); data.put("shop", shop);
        world.getBlockEntity(pos).read(data, world.getRegistryManager());
    }

    private static void inRound(TestPlayer player, Runnable operation) {
        var game = GameWorldComponent.KEY.get(player.getServerWorld());
        var previous = game.getGameStatus();
        game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        try { operation.run(); }
        finally { game.getRoles().remove(player.getUuid()); game.setGameStatus(previous); }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_use_vending")
    public void vendingDeliversWholeGoodsAndChargesOnce(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = place(context, "noellesroles:vending_machines", 1);
        offer(world, pos, new ItemStack(Items.EMERALD, 2));
        TestPlayer player = new TestPlayer(world, "vending-use");
        try {
            PlayerShopComponent.KEY.get(player).setBalance(10);
            player.setSneaking(true);
            inRound(player, () -> player.use(pos));
            context.assertTrue(player.getInventory().count(Items.EMERALD) == 2, "purchase did not deliver its complete stack");
            context.assertTrue(PlayerShopComponent.KEY.get(player).getBalance() == 7, "purchase did not charge exactly once");
        } finally { player.cleanup(); }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_use_full_inventory")
    public void fullVendingInventoryNeverReceivesPartialFreeGoods(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = place(context, "noellesroles:vending_machines", 1);
        offer(world, pos, new ItemStack(Items.EMERALD, 2));
        TestPlayer player = new TestPlayer(world, "vending-full");
        try {
            for (int slot = 0; slot < player.getInventory().main.size(); slot++)
                player.getInventory().setStack(slot, new ItemStack(Items.DIAMOND, 64));
            player.getInventory().setStack(1, new ItemStack(Items.EMERALD, 63));
            PlayerShopComponent.KEY.get(player).setBalance(10);
            player.setSneaking(true);
            inRound(player, () -> player.use(pos.up()));
            context.assertTrue(player.getInventory().count(Items.EMERALD) == 63, "a failed purchase partially inserted free goods");
            context.assertTrue(PlayerShopComponent.KEY.get(player).getBalance() == 10, "a failed purchase charged currency");
        } finally { player.cleanup(); }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_unknown_offer")
    public void vendingPreservesUnknownItemAndPrivateOfferData(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = place(context, "noellesroles:vending_machines", 1);
        NbtCompound item = new NbtCompound(); item.putString("id", "missing_fixture:private_item"); item.putInt("count", 2);
        item.putString("PrivateItemField", "original-data");
        NbtCompound entry = new NbtCompound(); entry.put("item", item); entry.putString("currency", "minigame_token");
        entry.putInt("price", 3); entry.putInt("weight", 4); entry.putLong("PrivateOfferField", 71623L);
        NbtList shop = new NbtList(); shop.add(entry);
        NbtCompound nbt = new NbtCompound(); nbt.put("shop", shop.copy());
        var machine = world.getBlockEntity(pos);
        machine.read(nbt, world.getRegistryManager());
        var output = machine.createNbt(world.getRegistryManager());
        context.assertTrue(shop.equals(output.getList("shop", 10)), "unknown item or private offer payload was lost during a save");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_monitor_body")
    public void monitorViewKeepsTheBodyAndModeThenReleasesItsAnchor(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos monitorPos = place(context, "trainmurdermystery:security_monitor", 1);
        BlockPos cameraPos = place(context, "trainmurdermystery:camera", 3);
        var monitor = (MapSecurityMonitorBlockEntity) world.getBlockEntity(monitorPos);
        monitor.addCameraPosition(cameraPos);
        TestPlayer player = new TestPlayer(world, "monitor-body");
        try {
            player.changeGameMode(GameMode.CREATIVE);
            Vec3d body = Vec3d.ofCenter(monitorPos).add(0, 0, 1);
            player.refreshPositionAndAngles(body.x, body.y, body.z, 37, 12);
            player.use(monitorPos);
            context.assertTrue(MapSecurityMonitorViewing.isViewing(player), "monitor did not enter a viewing session");
            context.assertTrue(cameraPos.equals(MapSecurityMonitorViewing.currentCamera(player)), "monitor aimed at the wrong camera");
            context.assertTrue(player.getPos().equals(body) && player.getYaw() == 37 && player.getPitch() == 12
                    && player.interactionManager.getGameMode() == GameMode.CREATIVE, "monitor moved the body or changed the game mode");
            MapSecurityMonitorViewing.release(player, true);
            context.assertTrue(!MapSecurityMonitorViewing.isViewing(player), "monitor session survived release");
            context.assertTrue(player.getPos().equals(body), "leaving the view moved the player's body");
            context.assertTrue(world.getEntitiesByClass(MapCameraViewEntity.class, new Box(cameraPos).expand(2), e -> !e.isRemoved()).isEmpty(),
                    "monitor left a camera anchor behind");
            context.assertTrue(player.packets.stream().anyMatch(packet -> packet instanceof SetCameraEntityS2CPacket),
                    "monitor never sent a camera view packet");
        } finally { MapSecurityMonitorViewing.release(player, true); player.cleanup(); }
        context.complete();
    }

    /**
     * Wathe's death (and a Fiend's feign) leaves the vanilla entity alive in spectator mode: spectator mode ends a
     * watch on the next tick, before any delayed camera packet, and the release re-anchors the client onto whatever
     * the server's camera is, so a view another feature holds (a Remilia-marked or feigning player's corpse) is kept.
     * Wathe 的死亡（以及魔人的假死）让原版实体以旁观模式继续存活：旁观模式在下一刻、任何延迟视角包之前结束观看，释放把客户端视角
     * 指回服务端当前的视角实体，因此其他功能固定的视角（被蕾米莉亚标记者或假死者的尸体）得以保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_monitor_spectator")
    public void monitorViewEndsInSpectatorModeAndKeepsTheServerCamera(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos monitorPos = place(context, "trainmurdermystery:security_monitor", 1);
        BlockPos cameraPos = place(context, "trainmurdermystery:camera", 3);
        var monitor = (MapSecurityMonitorBlockEntity) world.getBlockEntity(monitorPos);
        monitor.addCameraPosition(cameraPos);
        TestPlayer player = new TestPlayer(world, "monitor-spectator");
        ArmorStandEntity held = new ArmorStandEntity(world, monitorPos.getX() + 0.5, monitorPos.getY(), monitorPos.getZ() + 1.5);
        try {
            player.refreshPositionAndAngles(monitorPos.getX() + 0.5, monitorPos.getY(), monitorPos.getZ() + 1.5, 0, 0);
            player.use(monitorPos);
            context.assertTrue(MapSecurityMonitorViewing.isViewing(player), "monitor view did not start");
            // Dead the Wathe way, and another feature holds the view on something standing where they are.
            // 以 Wathe 的方式死亡，且另一项功能把视角固定在其所在之处的某个实体上。
            player.changeGameMode(GameMode.SPECTATOR);
            context.assertTrue(world.spawnEntity(held), "the held camera entity spawned");
            player.setCameraEntity(held);
            context.assertTrue(player.getCameraEntity() == held, "the server camera is the held entity");
            player.packets.clear();
            tickSession(player);
            context.assertTrue(!MapSecurityMonitorViewing.isViewing(player), "spectator mode did not end the watch");
            context.assertTrue(world.getEntitiesByClass(MapCameraViewEntity.class, new Box(cameraPos).expand(2), e -> !e.isRemoved()).isEmpty(),
                    "the spectator's release left a camera anchor behind");
            List<SetCameraEntityS2CPacket> cameras = player.packets.stream()
                    .filter(packet -> packet instanceof SetCameraEntityS2CPacket)
                    .map(packet -> (SetCameraEntityS2CPacket) packet).toList();
            context.assertTrue(cameras.size() == 1 && cameras.get(0).getEntity(world) == held,
                    "the release must re-anchor the client onto the server's camera, not the body: " + cameras.size());
        } finally {
            MapSecurityMonitorViewing.release(player, true);
            held.discard();
            player.cleanup();
        }
        context.complete();
    }

    /** One monitor tick of {@code player} (private; the server tick only walks the real player list). / 该玩家的一次监控 tick。 */
    private static void tickSession(ServerPlayerEntity player) {
        try {
            Method method = MapSecurityMonitorViewing.class.getDeclaredMethod("tickSession", ServerPlayerEntity.class);
            method.setAccessible(true);
            method.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("MapSecurityMonitorViewing.tickSession is gone; update this test", e);
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_monitor_world_release")
    public void monitorReleaseAcrossWorldsPreservesExistingForcedChunks(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos monitorPos = place(context, "trainmurdermystery:security_monitor", 1);
        BlockPos cameraPos = place(context, "trainmurdermystery:camera", 3);
        var monitor = (MapSecurityMonitorBlockEntity) world.getBlockEntity(monitorPos);
        monitor.addCameraPosition(cameraPos);
        ChunkPos chunk = new ChunkPos(cameraPos);
        boolean forced = world.getForcedChunks().contains(chunk.toLong());
        world.setChunkForced(chunk.x, chunk.z, true);
        TestPlayer player = new TestPlayer(world, "monitor-world");
        try {
            player.changeGameMode(GameMode.CREATIVE);
            player.refreshPositionAndAngles(monitorPos.getX() + 0.5, monitorPos.getY(), monitorPos.getZ() + 1.5, 0, 0);
            player.use(monitorPos);
            context.assertTrue(MapSecurityMonitorViewing.isViewing(player), "monitor view did not start");
            ServerWorld other = world.getServer().getWorld(net.minecraft.world.World.NETHER);
            context.assertTrue(other != null && other != world, "cross-world fixture must use a distinct destination");
            player.teleport(other, 0.5, 70, 0.5, 0, 0);
            MapSecurityMonitorViewing.release(player, true);
            context.assertTrue(!MapSecurityMonitorViewing.isViewing(player), "cross-world exit leaked its session");
            context.assertTrue(world.getEntitiesByClass(MapCameraViewEntity.class, new Box(cameraPos).expand(2), e -> !e.isRemoved()).isEmpty(),
                    "cross-world exit leaked its original-world camera entity");
            context.assertTrue(world.getForcedChunks().contains(chunk.toLong()), "monitor cleared a preexisting forced chunk");
        } finally {
            MapSecurityMonitorViewing.release(player, true);
            world.setChunkForced(chunk.x, chunk.z, forced);
            player.cleanup();
        }
        context.complete();
    }

    private static final class TestPlayer extends ServerPlayerEntity {
        final List<Packet<?>> packets = new ArrayList<>();
        TestPlayer(ServerWorld world, String name) {
            super(world.getServer(), world, new GameProfile(UUID.randomUUID(), name), SyncedClientOptions.createDefault());
            new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), this,
                    ConnectedClientData.createDefault(getGameProfile(), false)) {
                @Override public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) { packets.add(packet); }
            };
            world.onPlayerConnected(this);
        }
        @Override public void tick() { }
        void use(BlockPos pos) {
            interactionManager.interactBlock(this, getServerWorld(), ItemStack.EMPTY, Hand.MAIN_HAND,
                    new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false));
        }
        void cleanup() { getServerWorld().removePlayer(this, RemovalReason.DISCARDED); }
    }
}
