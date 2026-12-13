package dev.caecorthus.sparkdlc.compat;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapCameraViewEntity;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapSecurityMonitorBlockEntity;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapSecurityMonitorViewing;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.api.WatheRoles;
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
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

/** Public use interactions, atomic inventory/payment effects and camera-session lifecycle. */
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

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "mapcontent_round_storage")
    public void roundStorageRejectsDepositsButAllowsTakingAndWorking(TestContext context) {
        ServerWorld world = context.getWorld();
        TestPlayer player = new TestPlayer(world, "round-storage");
        var chest = new net.minecraft.block.entity.ChestBlockEntity(BlockPos.ORIGIN, Blocks.CHEST.getDefaultState());
        var otherHalf = new net.minecraft.block.entity.ChestBlockEntity(BlockPos.ORIGIN.east(), Blocks.CHEST.getDefaultState());
        chest.setWorld(world);
        otherHalf.setWorld(world);
        var storage = new net.minecraft.inventory.DoubleInventory(chest, otherHalf);
        var handler = new net.minecraft.screen.GenericContainerScreenHandler(
                net.minecraft.screen.ScreenHandlerType.GENERIC_9X6, 1, player.getInventory(), storage, 6);
        var pickup = net.minecraft.screen.slot.SlotActionType.PICKUP;
        var quickMove = net.minecraft.screen.slot.SlotActionType.QUICK_MOVE;
        var swap = net.minecraft.screen.slot.SlotActionType.SWAP;
        var drag = net.minecraft.screen.slot.SlotActionType.QUICK_CRAFT;
        int hotbar = handler.slots.size() - 9;
        try {
            player.changeGameMode(GameMode.ADVENTURE);
            inRound(player, () -> {
                handler.setCursorStack(new ItemStack(Items.STONE, 4));
                handler.onSlotClick(0, 0, pickup, player);
                handler.onSlotClick(-999, net.minecraft.screen.ScreenHandler.packQuickCraftData(0, 0), drag, player);
                handler.onSlotClick(0, net.minecraft.screen.ScreenHandler.packQuickCraftData(1, 0), drag, player);
                handler.onSlotClick(-999, net.minecraft.screen.ScreenHandler.packQuickCraftData(2, 0), drag, player);
                context.assertTrue(chest.isEmpty() && handler.getCursorStack().getCount() == 4,
                        "cursor click or drag deposited into round storage");

                handler.setCursorStack(ItemStack.EMPTY);
                player.getInventory().setStack(0, new ItemStack(Items.STONE, 4));
                handler.onSlotClick(0, 0, swap, player);
                handler.onSlotClick(hotbar, 0, quickMove, player);
                context.assertTrue(chest.isEmpty() && player.getInventory().getStack(0).getCount() == 4,
                        "hotbar swap or shift-click deposited into an empty slot");

                chest.setStack(0, new ItemStack(Items.STONE, 2));
                handler.onSlotClick(hotbar, 0, quickMove, player);
                context.assertTrue(chest.getStack(0).getCount() == 2 && player.getInventory().getStack(0).getCount() == 4,
                        "shift-click merged into a filled container slot");
                handler.onSlotClick(0, 0, quickMove, player);
                context.assertTrue(chest.isEmpty() && player.getInventory().count(Items.STONE) == 6,
                        "shift-click withdrawal stopped working");

                otherHalf.setStack(0, new ItemStack(Items.STONE));
                handler.onSlotClick(27, 0, pickup, player);
                context.assertTrue(otherHalf.isEmpty() && handler.getCursorStack().isOf(Items.STONE),
                        "ordinary withdrawal stopped working");
                handler.onSlotClick(54, 0, pickup, player);
                context.assertTrue(handler.getSlot(54).getStack().isOf(Items.STONE), "player inventory stopped accepting items");

                var furnace = new net.minecraft.block.entity.FurnaceBlockEntity(BlockPos.ORIGIN, Blocks.FURNACE.getDefaultState());
                furnace.setWorld(world);
                var furnaceHandler = new net.minecraft.screen.FurnaceScreenHandler(
                        2, player.getInventory(), furnace, new net.minecraft.screen.ArrayPropertyDelegate(4));
                furnaceHandler.setCursorStack(new ItemStack(Items.IRON_ORE));
                furnaceHandler.onSlotClick(0, 0, pickup, player);
                context.assertTrue(furnace.getStack(0).isOf(Items.IRON_ORE), "furnace stopped accepting input");

                player.changeGameMode(GameMode.CREATIVE);
                handler.setCursorStack(new ItemStack(Items.EMERALD));
                handler.onSlotClick(0, 0, pickup, player);
                context.assertTrue(chest.getStack(0).isOf(Items.EMERALD), "creative editor could not stock the chest");
            });

            player.changeGameMode(GameMode.ADVENTURE);
            handler.setCursorStack(new ItemStack(Items.DIAMOND));
            handler.onSlotClick(1, 0, pickup, player);
            context.assertTrue(chest.getStack(1).isOf(Items.DIAMOND), "round restriction persisted after the round");
        } finally {
            player.cleanup();
        }
        context.complete();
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
