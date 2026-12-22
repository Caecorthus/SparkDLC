package dev.caecorthus.sparkdlc.compat;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapContentBlocks;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskGuidance;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPlayerComponent;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import dev.caecorthus.sparkdlc.economy.RoleEconomyRules;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

public final class MapSceneTaskGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_transport")
    public void transportRequiresAssignmentAndPaysExactlyOnce(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var originalStatus = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        NbtCompound settings = new NbtCompound();
        MapTaskConfiguration.setEnabled(settings, MapTaskConfiguration.Feature.TRANSPORT, true);
        MapTaskService.configureWorld(world, settings);
        BlockPos start = context.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos end = start.east(2);
        var block = Registries.BLOCK.get(Identifier.of("noellesroles", "transport_point"));
        var endProperty = block.getStateManager().getProperty("end");
        world.setBlockState(start.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(end.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(start, block.getDefaultState());
        world.setBlockState(end, block.getDefaultState().with(dev.caecorthus.sparkdlc.compat.mapcontent.MapTransportPointBlock.END, true));
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            player.use(start);
            context.assertTrue(player.getInventory().count(MapContentBlocks.transportPackageItem()) == 0,
                    "an unassigned player received task goods");
            context.assertTrue(MapTaskService.assign(player, "transport"), "enabled transport task could not be assigned");
            var task = MapTaskPlayerComponent.KEY.get(player).taskId();
            PlayerMoodComponent.KEY.get(player).setMood(0);
            int balance = PlayerShopComponent.KEY.get(player).getBalance();
            player.use(start);
            player.use(start);
            context.assertTrue(player.getInventory().count(MapContentBlocks.transportPackageItem()) == 1, "pickup was not exactly once");
            var parcel = player.getInventory().main.stream().filter(s -> s.isOf(MapContentBlocks.transportPackageItem())).findFirst().orElseThrow();
            player.setStackInHand(Hand.MAIN_HAND, parcel.copy());
            player.use(end);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).taskId() == null, "delivery left the assigned task pending");
            context.assertTrue(PlayerMoodComponent.KEY.get(player).getMood() == 0.5F, "delivery did not award the native sanity amount");
            int paid = PlayerShopComponent.KEY.get(player).getBalance();
            context.assertTrue(paid >= balance, "delivery charged the player instead of rewarding them");
            player.use(end);
            context.assertTrue(PlayerShopComponent.KEY.get(player).getBalance() == paid && PlayerMoodComponent.KEY.get(player).getMood() == 0.5F,
                    "duplicate delivery rewarded the task twice");
            context.assertTrue(player.getInventory().count(MapContentBlocks.transportPackageItem()) == 0, "completed task left parcels behind");
        } finally {
            MapTaskService.clear(player);
            game.getRoles().remove(player.getUuid()); game.setGameStatus(originalStatus);
            player.cleanup(); MapTaskService.forgetWorld(world);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_pray")
    public void prayerNeedsOneHundredContinuousVisibleTicksAndResetsWhenLookingAway(TestContext context) {
        var world = context.getWorld(); var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus(); TestPlayer player = new TestPlayer(world);
        NbtCompound settings = new NbtCompound();
        MapTaskConfiguration.setEnabled(settings, MapTaskConfiguration.Feature.PRAY, true);
        MapTaskService.configureWorld(world, settings);
        BlockPos statue = context.getAbsolutePos(new BlockPos(2, 3, 4));
        world.setBlockState(statue, Registries.BLOCK.get(Identifier.of("noellesroles", "scene_statue")).getDefaultState());
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN); game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            player.refreshPositionAndAngles(statue.getX() + 0.5, statue.getY() - player.getStandingEyeHeight() + 0.5,
                    statue.getZ() - 3, 0, 0);
            context.assertTrue(MapTaskService.assign(player, "pray"), "prayer could not be assigned");
            for (int i = 0; i < 60; i++) MapTaskService.tick(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).progress() == 60, "visible prayer ticks were not accumulated");
            player.setYaw(180); player.setHeadYaw(180); MapTaskService.tick(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).progress() == 0, "looking away did not reset prayer");
            player.setYaw(0); player.setHeadYaw(0); PlayerMoodComponent.KEY.get(player).setMood(0);
            for (int i = 0; i < 99; i++) MapTaskService.tick(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).taskId() != null, "prayer finished before 100 continuous ticks");
            MapTaskService.tick(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).taskId() == null, "prayer never completed");
            context.assertTrue(PlayerMoodComponent.KEY.get(player).getMood() == 0.5F, "prayer reward was missing or duplicated");
        } finally { MapTaskService.clear(player); game.getRoles().remove(player.getUuid()); game.setGameStatus(status); player.cleanup(); MapTaskService.forgetWorld(world); }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "minigame_math_session")
    public void solvedServerChallengeAwardsTokensOnceAndRejectsWrongSessionAndDistance(TestContext context) {
        var world=context.getWorld(); var game=GameWorldComponent.KEY.get(world); var status=game.getGameStatus(); long time=world.getTime();
        TestPlayer player=new TestPlayer(world);
        NbtCompound config=new NbtCompound();
        MapTaskConfiguration.setEnabled(config,MapTaskConfiguration.Feature.MINIGAMES,true);
        MapTaskService.configureWorld(world,config);
        BlockPos pos=context.getAbsolutePos(new BlockPos(2,2,2));
        world.setBlockState(pos,Registries.BLOCK.get(Identifier.of("starrailexpress","minigame_quest_block")).getDefaultState());
        try {
            game.addRole(player.getUuid(),WatheRoles.CIVILIAN); game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            player.refreshPositionAndAngles(pos.getX()+0.5,pos.getY(),pos.getZ()+2.5,180,0);
            context.assertTrue(!MapTaskService.assign(player, "minigames"), "a feature name created an unfinishable task");
            context.assertTrue(MapTaskService.assign(player,"minigame:math"),"enabled minigame task was not assigned");
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.open(player,pos),"assigned quest could not open");
            var first=dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player);
            context.assertTrue(!dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.act(player,
                    new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameActionC2SPacket(UUID.randomUUID(),pos,0,"choose",0,0)),"another session token was accepted");
            for (int i=0;i<5;i++) {
                var view=dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player);
                var data=view.state(); int answer=data.getBoolean("subtract")?data.getInt("left")-data.getInt("right"):data.getInt("left")+data.getInt("right");
                int[] choices=data.getIntArray("choices"); int selected=0; while(choices[selected]!=answer)selected++;
                ((net.minecraft.world.level.ServerWorldProperties) world.getLevelProperties()).setTime(time+i+1);
                context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.act(player,
                        new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameActionC2SPacket(view.session(),pos,view.sequence(),"choose",selected,0)),"valid mathematical answer was rejected");
            }
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==2,"completed minigame did not award exactly two tokens");
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player)==null,"completed session remained reusable");
            context.assertTrue(!dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.act(player,
                    new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameActionC2SPacket(first.session(),pos,0,"choose",0,0)),"completed challenge replay was accepted");
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==2,"replay changed the token balance");
            BlockPos machine=pos.east(2);
            var vending=Registries.BLOCK.get(Identifier.of("noellesroles","vending_machines"));
            world.setBlockState(machine,vending.getDefaultState());
            world.setBlockState(machine.up(),vending.getDefaultState().with(net.minecraft.state.property.Properties.DOUBLE_BLOCK_HALF,net.minecraft.block.enums.DoubleBlockHalf.UPPER));
            NbtCompound goods=new NbtCompound(); goods.put("item",new net.minecraft.item.ItemStack(net.minecraft.item.Items.EMERALD).encode(world.getRegistryManager()));
            goods.putInt("price",2); goods.putInt("weight",1); goods.putString("currency","minigame_token");
            var offers=new NbtList(); offers.add(goods); var shop=new NbtCompound(); shop.put("shop",offers);
            world.getBlockEntity(machine).read(shop,world.getRegistryManager());
            player.setSneaking(true); player.use(machine);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==0 && player.getInventory().count(net.minecraft.item.Items.EMERALD)==1,"real vending did not charge the awarded task tokens atomically");
            player.use(machine);
            context.assertTrue(player.getInventory().count(net.minecraft.item.Items.EMERALD)==1,"vending delivered goods after the task balance was empty");
        } finally { MapTaskService.clear(player); game.getRoles().remove(player.getUuid()); game.setGameStatus(status); ((net.minecraft.world.level.ServerWorldProperties) world.getLevelProperties()).setTime(time); player.cleanup(); MapTaskService.forgetWorld(world); }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE,batchId="water_draw_progress")
    public void pumpRecordsOnlySuccessfulDrawsAndKeepsTheLifetimeCountThroughRoundClear(TestContext context) {
        var world=context.getWorld(); TestPlayer player=new TestPlayer(world);
        BlockPos pos=context.getAbsolutePos(new BlockPos(1,2,1));
        var block=Registries.BLOCK.get(Identifier.of("noellesroles","water_pump"));
        world.setBlockState(pos,block.getDefaultState());
        world.setBlockState(pos.up(),block.getDefaultState().with(net.minecraft.state.property.Properties.DOUBLE_BLOCK_HALF,net.minecraft.block.enums.DoubleBlockHalf.UPPER));
        try {
            long before=MapTaskPlayerComponent.KEY.get(player).waterDraws();
            for(int i=0;i<4;i++)player.use(pos);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).waterDraws()==before,"partial pump clicks awarded progress");
            player.use(pos); for(int i=0;i<6;i++)player.use(pos);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).waterDraws()==before+1,"cooldown or one draw counted more than once");
            MapTaskService.clear(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).waterDraws()==before+1,"round cleanup erased lifetime water progress");
        } finally {player.cleanup();}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="minigame_refusal")
    public void minigameRejectsRemoteMovesReplacedTargetsAndForgedConfiguration(TestContext context) {
        var world=context.getWorld(); var game=GameWorldComponent.KEY.get(world); var previous=game.getGameStatus();
        var player=new TestPlayer(world); BlockPos pos=context.getAbsolutePos(new BlockPos(2,2,2));
        NbtCompound settings=new NbtCompound(); MapTaskConfiguration.setEnabled(settings,MapTaskConfiguration.Feature.MINIGAMES,true);
        MapTaskConfiguration.setNumber(settings,MapTaskConfiguration.NumberField.COOLDOWN_SECONDS,0); MapTaskService.configureWorld(world,settings);
        var quest=Registries.BLOCK.get(Identifier.of("starrailexpress","minigame_quest_block")); world.setBlockState(pos,quest.getDefaultState());
        try {
            game.addRole(player.getUuid(),WatheRoles.CIVILIAN); game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            player.refreshPositionAndAngles(pos.getX()+0.5,pos.getY(),pos.getZ()+2.5,180,0);
            context.assertTrue(!dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.open(player,pos),"an unassigned participant opened a rewarded puzzle");
            MapTaskService.assign(player,"minigame:math");
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.open(player,pos),"assigned fixture could not open a puzzle");
            var view=dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player);
            context.assertTrue(!dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.act(player,new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameActionC2SPacket(view.session(),pos,view.sequence(),"configure",2,1)),"a participant changed the quest configuration");
            // The refused move above used up its sequence number, so the next input carries the current one; a stale
            // number is dropped before the distance check ever runs. / 上面被拒绝的操作已消耗其序号，因此下一次输入带当前序号；
            // 过期序号在距离检查之前就被丢弃。
            int remoteSequence=dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player).sequence();
            player.refreshPositionAndAngles(pos.getX()+20,pos.getY(),pos.getZ(),0,0);
            context.assertTrue(!dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.act(player,new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameActionC2SPacket(view.session(),pos,remoteSequence,"choose",0,0)),"remote puzzle input was accepted");
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player)==null,"remote departure retained an actionable puzzle");
            player.refreshPositionAndAngles(pos.getX()+0.5,pos.getY(),pos.getZ()+2.5,180,0);
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.open(player,pos),"zero-cooldown retry failed");
            view=dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player);
            world.setBlockState(pos,Blocks.STONE.getDefaultState());
            context.assertTrue(!dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.act(player,new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameActionC2SPacket(view.session(),pos,view.sequence(),"choose",0,0)),"a replaced task point accepted old input");
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==0,"rejected input awarded task tokens");
        } finally {MapTaskService.clear(player);game.getRoles().remove(player.getUuid());game.setGameStatus(previous);player.cleanup();MapTaskService.forgetWorld(world);}
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_transport_forgery")
    public void forgedOrCrossOwnerParcelsAreRejectedWithoutRewardOrConsumption(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer carrier = new TestPlayer(world);
        TestPlayer thief = new TestPlayer(world);
        NbtCompound settings = new NbtCompound();
        MapTaskConfiguration.setEnabled(settings, MapTaskConfiguration.Feature.TRANSPORT, true);
        MapTaskService.configureWorld(world, settings);
        BlockPos start = context.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos end = start.east(2);
        var block = Registries.BLOCK.get(Identifier.of("noellesroles", "transport_point"));
        world.setBlockState(start.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(end.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(start, block.getDefaultState());
        world.setBlockState(end, block.getDefaultState().with(dev.caecorthus.sparkdlc.compat.mapcontent.MapTransportPointBlock.END, true));
        try {
            game.addRole(carrier.getUuid(), WatheRoles.CIVILIAN);
            game.addRole(thief.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            context.assertTrue(MapTaskService.assign(carrier, "transport") && MapTaskService.assign(thief, "transport"),
                    "the fixture could not assign both transport tasks");
            carrier.use(start);
            context.assertTrue(parcels(carrier) == 1, "the carrier never received a genuine parcel");
            PlayerMoodComponent.KEY.get(carrier).setMood(0);
            PlayerMoodComponent.KEY.get(thief).setMood(0);
            int carrierBalance = PlayerShopComponent.KEY.get(carrier).getBalance();
            int thiefBalance = PlayerShopComponent.KEY.get(thief).getBalance();
            var genuine = carrier.getMainHandStack().copy();
            var identity = genuine.get(DataComponentTypes.CUSTOM_DATA).copyNbt().copy();

            var wrongTask = new NbtCompound();
            wrongTask.putUuid("MapTask", UUID.randomUUID());
            wrongTask.putUuid("MapTaskRound", identity.getUuid("MapTaskRound"));
            wrongTask.putString("MapTaskWorld", identity.getString("MapTaskWorld"));
            wrongTask.putUuid("MapTaskOwner", carrier.getUuid());
            ItemStack wrongTaskParcel = new ItemStack(MapContentBlocks.transportPackageItem());
            wrongTaskParcel.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(wrongTask));
            carrier.setStackInHand(Hand.MAIN_HAND, wrongTaskParcel);
            carrier.use(end);
            context.assertTrue(parcels(carrier) == 1 && MapTaskPlayerComponent.KEY.get(carrier).taskId() != null
                            && PlayerShopComponent.KEY.get(carrier).getBalance() == carrierBalance
                            && PlayerMoodComponent.KEY.get(carrier).getMood() == 0,
                    "a wrong-task parcel delivered or was consumed");

            carrier.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            carrier.getInventory().setStack(9, wrongTaskParcel.copy());
            carrier.setStackInHand(Hand.MAIN_HAND, new ItemStack(MapContentBlocks.transportPackageItem()));
            carrier.use(end);
            context.assertTrue(parcels(carrier) == 2 && MapTaskPlayerComponent.KEY.get(carrier).taskId() != null,
                    "a dataless parcel delivered or was consumed");

            thief.use(start);
            context.assertTrue(parcels(thief) == 1, "the thief never received his own parcel");
            var stolenIdentity = thief.getMainHandStack().get(DataComponentTypes.CUSTOM_DATA).copyNbt().copy();
            stolenIdentity.putUuid("MapTaskOwner", carrier.getUuid());
            ItemStack stolenParcel = new ItemStack(MapContentBlocks.transportPackageItem());
            stolenParcel.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(stolenIdentity));
            thief.setStackInHand(Hand.MAIN_HAND, stolenParcel);
            thief.use(end);
            context.assertTrue(parcels(thief) == 1 && MapTaskPlayerComponent.KEY.get(thief).taskId() != null
                            && PlayerShopComponent.KEY.get(thief).getBalance() == thiefBalance
                            && PlayerMoodComponent.KEY.get(thief).getMood() == 0,
                    "another owner's parcel delivered or was consumed");

            carrier.getInventory().setStack(9, ItemStack.EMPTY);
            carrier.setStackInHand(Hand.MAIN_HAND, genuine);
            carrier.use(end);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(carrier).taskId() == null
                            && PlayerMoodComponent.KEY.get(carrier).getMood() == 0.5F
                            && parcels(carrier) == 0,
                    "the genuine parcel no longer completes its own task");
        } finally {
            MapTaskService.clear(carrier);
            MapTaskService.clear(thief);
            game.getRoles().remove(carrier.getUuid()); game.getRoles().remove(thief.getUuid());
            game.setGameStatus(status);
            carrier.cleanup(); thief.cleanup(); MapTaskService.forgetWorld(world);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_transport_death")
    public void deathClearsTheInFlightTaskAndParcels(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        NbtCompound settings = new NbtCompound();
        MapTaskConfiguration.setEnabled(settings, MapTaskConfiguration.Feature.TRANSPORT, true);
        MapTaskService.configureWorld(world, settings);
        BlockPos start = context.getAbsolutePos(new BlockPos(1, 2, 1));
        var block = Registries.BLOCK.get(Identifier.of("noellesroles", "transport_point"));
        world.setBlockState(start.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(start, block.getDefaultState());
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            context.assertTrue(MapTaskService.assign(player, "transport"), "death fixture task was not assigned");
            player.use(start);
            context.assertTrue(parcels(player) == 1 && MapTaskPlayerComponent.KEY.get(player).taskId() != null,
                    "death fixture never carried a parcel");
            GameFunctions.killPlayer(player, false, null, GameConstants.DeathReasons.GUN);
            context.assertTrue(!GameFunctions.isPlayerPlayingAndAlive(player), "the fixture player never died");
            MapTaskService.tick(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).taskId() == null, "death kept the in-flight task");
            context.assertTrue(parcels(player) == 0, "death kept task parcels in the inventory");
        } finally {
            MapTaskService.clear(player);
            game.getRoles().remove(player.getUuid());
            ((dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            game.setGameStatus(status);
            player.cleanup(); MapTaskService.forgetWorld(world);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_role_task_lock")
    public void roleTaskLocksRepossessTheInFlightTaskAndParcels(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        NbtCompound settings = new NbtCompound();
        MapTaskConfiguration.setEnabled(settings, MapTaskConfiguration.Feature.TRANSPORT, true);
        MapTaskService.configureWorld(world, settings);
        BlockPos start = context.getAbsolutePos(new BlockPos(1, 2, 1));
        var block = Registries.BLOCK.get(Identifier.of("noellesroles", "transport_point"));
        world.setBlockState(start.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(start, block.getDefaultState());
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            context.assertTrue(MapTaskService.assign(player, "transport"), "lock fixture task was not assigned");
            player.use(start);
            context.assertTrue(parcels(player) == 1 && MapTaskPlayerComponent.KEY.get(player).taskId() != null,
                    "lock fixture never carried a parcel");

            dev.caecorthus.sparkdlc.role.killer.natsume.NatsumePurpleTasks.assign(player);
            context.assertTrue(dev.caecorthus.sparkdlc.role.killer.natsume.NatsumePurpleTasks.hasPurple(player),
                    "the fixture purple lock never engaged");
            MapTaskService.tick(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).taskId() == null && parcels(player) == 0,
                    "the purple task lock kept the in-flight task or its parcels");
            dev.caecorthus.sparkdlc.role.killer.natsume.NatsumePurpleTasks.clear(player);

            context.assertTrue(MapTaskService.assign(player, "transport"), "the unlocked player could not take a task again");
            player.use(start);
            context.assertTrue(parcels(player) == 1, "the unlocked player never carried again");
            var echo = dev.caecorthus.sparkdlc.role.killer.bellringer.BellEchoPlayerComponent.KEY.get(player);
            echo.startEcho(PlayerMoodComponent.Task.EAT, world.getTime() + 200L, null);
            context.assertTrue(dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerEchoRuntime.holdsNormalTasks(player),
                    "the fixture echo lock never engaged");
            MapTaskService.tick(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).taskId() == null && parcels(player) == 0,
                    "the echo task lock kept the in-flight task or its parcels");
        } finally {
            var echo = dev.caecorthus.sparkdlc.role.killer.bellringer.BellEchoPlayerComponent.KEY.get(player);
            echo.clearEcho();
            dev.caecorthus.sparkdlc.role.killer.natsume.NatsumePurpleTasks.clear(player);
            MapTaskService.clear(player);
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(status);
            player.cleanup(); MapTaskService.forgetWorld(world);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_round_exit_cleanup")
    public void leavingActiveClearsTheInFlightTaskAndParcels(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        NbtCompound settings = new NbtCompound();
        MapTaskConfiguration.setEnabled(settings, MapTaskConfiguration.Feature.TRANSPORT, true);
        MapTaskService.configureWorld(world, settings);
        BlockPos start = context.getAbsolutePos(new BlockPos(1, 2, 1));
        var block = Registries.BLOCK.get(Identifier.of("noellesroles", "transport_point"));
        world.setBlockState(start.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(start, block.getDefaultState());
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            context.assertTrue(MapTaskService.assign(player, "transport"), "round-exit fixture task was not assigned");
            player.use(start);
            context.assertTrue(parcels(player) == 1 && MapTaskPlayerComponent.KEY.get(player).taskId() != null,
                    "round-exit fixture never carried a parcel");
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            MapTaskService.tick(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).taskId() == null && parcels(player) == 0,
                    "leaving ACTIVE kept the in-flight task or its parcels");
        } finally {
            game.setGameStatus(status);
            MapTaskService.clear(player);
            game.getRoles().remove(player.getUuid());
            player.cleanup(); MapTaskService.forgetWorld(world);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_task_nbt")
    public void componentNbtRoundTripsSameRoundStateAndLifetimePumpProgress(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        NbtCompound settings = new NbtCompound();
        MapTaskConfiguration.setEnabled(settings, MapTaskConfiguration.Feature.TRANSPORT, true);
        MapTaskConfiguration.setEnabled(settings, MapTaskConfiguration.Feature.MINIGAMES, true);
        MapTaskService.configureWorld(world, settings);
        BlockPos start = context.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos pump = context.getAbsolutePos(new BlockPos(1, 2, 4));
        var transport = Registries.BLOCK.get(Identifier.of("noellesroles", "transport_point"));
        var pumpBlock = Registries.BLOCK.get(Identifier.of("noellesroles", "water_pump"));
        world.setBlockState(start.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(start, transport.getDefaultState());
        world.setBlockState(pump, pumpBlock.getDefaultState());
        world.setBlockState(pump.up(), pumpBlock.getDefaultState().with(net.minecraft.state.property.Properties.DOUBLE_BLOCK_HALF,
                net.minecraft.block.enums.DoubleBlockHalf.UPPER));
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            long waterBefore = MapTaskPlayerComponent.KEY.get(player).waterDraws();
            context.assertTrue(MapTaskService.assign(player, "minigame:math"), "round-trip fixture minigame was not assigned");
            context.assertTrue(MapTaskService.finishMinigame(player, "math"), "round-trip fixture minigame was not finished");
            int tokens = MapTaskPlayerComponent.KEY.get(player).tokens();
            int completed = MapTaskPlayerComponent.KEY.get(player).completed();
            context.assertTrue(tokens > 0 && completed == 1, "the fixture earned no tokens");
            context.assertTrue(MapTaskService.assign(player, "transport"), "round-trip fixture transport was not assigned");
            player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            player.use(start);
            context.assertTrue(parcels(player) == 1, "the round-trip fixture never carried a parcel");
            for (int i = 0; i < 5; i++) player.use(pump);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).waterDraws() == waterBefore + 1,
                    "the fixture pump never paid out its fifth click");
            UUID round = MapTaskService.roundId(player);

            var component = MapTaskPlayerComponent.KEY.get(player);
            NbtCompound saved = new NbtCompound();
            component.writeToNbt(saved, world.getRegistryManager());
            var copy = new MapTaskPlayerComponent(player);
            copy.readFromNbt(saved.copy(), world.getRegistryManager());
            NbtCompound rewritten = new NbtCompound();
            copy.writeToNbt(rewritten, world.getRegistryManager());
            context.assertTrue(rewritten.equals(saved), "the component NBT is not a fixed point: " + rewritten + " vs " + saved);
            context.assertTrue(copy.taskId() != null && copy.taskId().equals(component.taskId()),
                    "the reloaded component lost the in-flight task identity");
            context.assertTrue(copy.tokens() == tokens && copy.completed() == completed
                            && copy.waterDraws() == waterBefore + 1 && copy.progress() == component.progress(),
                    "the reloaded component lost earned or lifetime counters");

            component.readFromNbt(saved.copy(), world.getRegistryManager());
            context.assertTrue(MapTaskService.roundId(player).equals(round) && component.taskId() != null,
                    "a same-round reload dropped the live in-flight task");

            NbtCompound foreign = saved.copy();
            foreign.putUuid("Round", UUID.randomUUID());
            component.readFromNbt(foreign, world.getRegistryManager());
            context.assertTrue(component.taskId() != null, "the foreign-round fixture never held its task");
            MapTaskService.roundId(player);
            context.assertTrue(component.taskId() == null && parcels(player) == 0,
                    "a foreign round in reloaded data kept the in-flight task or its parcels");
        } finally {
            MapTaskService.clear(player);
            game.getRoles().remove(player.getUuid());
            game.setGameStatus(status);
            player.cleanup(); MapTaskService.forgetWorld(world);
        }
        context.complete();
    }

    private static int parcels(TestPlayer player) {
        return player.getInventory().count(MapContentBlocks.transportPackageItem());
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="minigame_unrewarded_preview")
    public void outOfRoundPreviewSurvivesTaskTicksAndNeverAwardsTokens(TestContext context) {
        var world=context.getWorld(); var game=GameWorldComponent.KEY.get(world); var before=game.getGameStatus(); long time=world.getTime();
        var player=new TestPlayer(world); BlockPos pos=context.getAbsolutePos(new BlockPos(2,2,2));
        world.setBlockState(pos,Registries.BLOCK.get(Identifier.of("starrailexpress","minigame_quest_block")).getDefaultState());
        try {
            game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            player.refreshPositionAndAngles(pos.getX()+0.5,pos.getY(),pos.getZ()+2.5,180,0);
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.open(player,pos),"out-of-round preview did not open");
            MapTaskService.tick(player);
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player)!=null,"inactive task cleanup cancelled an unrewarded preview");
            for(int question=0;question<5;question++) {
                var view=dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player); var data=view.state();
                int answer=data.getBoolean("subtract")?data.getInt("left")-data.getInt("right"):data.getInt("left")+data.getInt("right");
                int[] choices=data.getIntArray("choices"); int selected=0; while(choices[selected]!=answer)selected++;
                ((net.minecraft.world.level.ServerWorldProperties)world.getLevelProperties()).setTime(time+question+1);
                context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.act(player,
                        new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameActionC2SPacket(view.session(),pos,view.sequence(),"choose",selected,0)),"valid preview answer was rejected");
                MapTaskService.tick(player);
            }
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==0 && MapTaskPlayerComponent.KEY.get(player).completed()==0,"unrewarded preview changed match rewards or task completion");
        } finally {MapTaskService.clear(player);game.setGameStatus(before);((net.minecraft.world.level.ServerWorldProperties)world.getLevelProperties()).setTime(time);player.cleanup();MapTaskService.forgetWorld(world);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="native_task_switches")
    public void nativeTaskGenerationHonoursPerMapSelectionAndClearsDisabledAssignments(TestContext context) {
        var world=context.getWorld(); var player=new TestPlayer(world); var settings=new NbtCompound();
        var game=GameWorldComponent.KEY.get(world); var status=game.getGameStatus();
        try {
            for(var type:MapTaskConfiguration.TaskType.values()) if(type.nativeTask()) MapTaskConfiguration.setTaskEnabled(settings,type,type==MapTaskConfiguration.TaskType.SLEEP);
            MapTaskService.configureWorld(world,settings);
            var mood=PlayerMoodComponent.KEY.get(player); var access=(dev.caecorthus.sparkdlc.mixin.wathe.PlayerMoodComponentAccessor)mood;
            for(int i=0;i<12;i++) context.assertTrue(access.sparkdlc$generateTask().getType()==PlayerMoodComponent.Task.SLEEP,"disabled native task was generated");
            MapTaskConfiguration.setTaskEnabled(settings,MapTaskConfiguration.TaskType.SLEEP,false); MapTaskService.configureWorld(world,settings);
            context.assertTrue(access.sparkdlc$generateTask()==null,"all-disabled native pool still generated a task");
            mood.tasks.put(PlayerMoodComponent.Task.SLEEP,new PlayerMoodComponent.SleepTask(100));
            mood.serverTick(); context.assertTrue(mood.tasks.isEmpty(),"a disabled native task remained assigned");
        } finally {MapTaskService.clear(player);game.setGameStatus(status);player.cleanup();MapTaskService.forgetWorld(world);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="native_task_rewards")
    public void nativeCustomBaseRewardKeepsCompletionEventAndPaysOnce(TestContext context) {
        var world=context.getWorld(); var player=new TestPlayer(world); var settings=new NbtCompound();
        var game=GameWorldComponent.KEY.get(world); var status=game.getGameStatus();
        var events=new java.util.concurrent.atomic.AtomicInteger(); var owner=player.getUuid();
        dev.doctor4t.wathe.api.event.TaskComplete.EVENT.register((who,type)->{if(who.getUuid().equals(owner))events.incrementAndGet();});
        try {
            MapTaskConfiguration.setReward(settings,MapTaskConfiguration.TaskType.EAT,new MapTaskConfiguration.Reward(MapTaskConfiguration.RewardMode.CUSTOM,37,3,25));
            MapTaskService.configureWorld(world,settings); game.addRole(player.getUuid(),WatheRoles.CIVILIAN);game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            var mood=PlayerMoodComponent.KEY.get(player);mood.setMood(0);int before=PlayerShopComponent.KEY.get(player).getBalance();
            mood.tasks.put(PlayerMoodComponent.Task.EAT,new PlayerMoodComponent.TrainTask(){
                public boolean isFulfilled(net.minecraft.entity.player.PlayerEntity ignored){return true;}
                public String getName(){return "fixture";}
                public PlayerMoodComponent.Task getType(){return PlayerMoodComponent.Task.EAT;}
                public NbtCompound toNbt(){return new NbtCompound();}
            });
            mood.serverTick();
            int expectedBalance = before + 37 + RoleEconomyRules.TASK_MONEY_REWARD;
            context.assertEquals(PlayerShopComponent.KEY.get(player).getBalance(), expectedBalance,
                    "native task should pay the custom base and civilian reward once");
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==3,"custom native task tokens were not applied");
            context.assertTrue(Math.abs(mood.getMood()-0.25F)<0.01F,"custom native task sanity did not replace the base gain");
            context.assertTrue(events.get()==1,"native task completion listener chain was lost");
            mood.serverTick();
            context.assertTrue(events.get() == 1 && PlayerShopComponent.KEY.get(player).getBalance() == expectedBalance,
                    "native reward was repeated");
        } finally {MapTaskService.clear(player);game.getRoles().remove(player.getUuid());game.setGameStatus(status);player.cleanup();MapTaskService.forgetWorld(world);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="custom_scene_rewards")
    public void sceneAndMinigameCustomRewardsReplaceTheirDefaultsExactlyOnce(TestContext context) {
        var world=context.getWorld();var game=GameWorldComponent.KEY.get(world);var status=game.getGameStatus();long time=world.getTime();
        var player=new TestPlayer(world);var config=new NbtCompound();
        MapTaskConfiguration.setEnabled(config,MapTaskConfiguration.Feature.PRAY,true);
        MapTaskConfiguration.setEnabled(config,MapTaskConfiguration.Feature.MINIGAMES,true);
        MapTaskConfiguration.setReward(config,MapTaskConfiguration.TaskType.PRAY,new MapTaskConfiguration.Reward(MapTaskConfiguration.RewardMode.CUSTOM,7,2,25));
        MapTaskConfiguration.setReward(config,MapTaskConfiguration.TaskType.MATH,new MapTaskConfiguration.Reward(MapTaskConfiguration.RewardMode.CUSTOM,11,5,20));
        MapTaskService.configureWorld(world,config);
        var statue=context.getAbsolutePos(new BlockPos(2,3,4));var quest=statue.east(3);
        world.setBlockState(statue,Registries.BLOCK.get(Identifier.of("noellesroles:scene_statue")).getDefaultState());
        world.setBlockState(quest,Registries.BLOCK.get(Identifier.of("starrailexpress:minigame_quest_block")).getDefaultState());
        try {
            game.addRole(player.getUuid(),WatheRoles.CIVILIAN);game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            player.refreshPositionAndAngles(statue.getX()+0.5,statue.getY()-player.getStandingEyeHeight()+0.5,statue.getZ()-3,0,0);
            PlayerMoodComponent.KEY.get(player).setMood(0);int coins=PlayerShopComponent.KEY.get(player).getBalance();
            context.assertTrue(MapTaskService.assign(player,"pray"),"custom prayer was not assigned");
            for(int i=0;i<100;i++)MapTaskService.tick(player);
            int expectedAfterPrayer = coins + 7 + RoleEconomyRules.TASK_MONEY_REWARD;
            context.assertEquals(PlayerShopComponent.KEY.get(player).getBalance(), expectedAfterPrayer,
                    "prayer should pay the custom base and civilian reward once");
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).taskId() == null
                    && MapTaskPlayerComponent.KEY.get(player).tokens() == 2
                    && Math.abs(PlayerMoodComponent.KEY.get(player).getMood() - 0.25F) < 0.01F,
                    "prayer did not finish with the configured tokens and sanity");
            player.refreshPositionAndAngles(quest.getX()+0.5,quest.getY(),quest.getZ()+2.5,180,0);
            context.assertTrue(MapTaskService.assign(player,"minigame:math"),"custom minigame was not assigned");
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.open(player,quest),"custom minigame did not open");
            var first=dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player);
            for(int i=0;i<5;i++){
                var view=dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.snapshot(player);var data=view.state();
                int answer=data.getBoolean("subtract")?data.getInt("left")-data.getInt("right"):data.getInt("left")+data.getInt("right");
                int[] choices=data.getIntArray("choices");int selected=0;while(choices[selected]!=answer)selected++;
                ((net.minecraft.world.level.ServerWorldProperties)world.getLevelProperties()).setTime(time+i+1);
                context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.act(player,new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameActionC2SPacket(view.session(),quest,view.sequence(),"choose",selected,0)),"custom minigame rejected a correct answer");
            }
            int expectedAfterMath = expectedAfterPrayer + 11;
            context.assertEquals(PlayerShopComponent.KEY.get(player).getBalance(), expectedAfterMath,
                    "minigame should add only its configured coins");
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens() == 7
                    && Math.abs(PlayerMoodComponent.KEY.get(player).getMood() - 0.45F) < 0.01F,
                    "minigame retained its default token reward or lost its configured sanity");
            context.assertTrue(!dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameService.act(player,
                    new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameActionC2SPacket(
                            first.session(), quest, 0, "choose", 0, 0))
                    && MapTaskPlayerComponent.KEY.get(player).tokens() == 7
                    && PlayerShopComponent.KEY.get(player).getBalance() == expectedAfterMath,
                    "custom reward replay was paid");
        } finally {MapTaskService.clear(player);game.getRoles().remove(player.getUuid());game.setGameStatus(status);((net.minecraft.world.level.ServerWorldProperties)world.getLevelProperties()).setTime(time);player.cleanup();MapTaskService.forgetWorld(world);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="task_point_index")
    public void pointCatalogueUsesLoadedTerrainAndRejectsNonEditorActors(TestContext context) throws ReflectiveOperationException {
        var world=context.getWorld();var player=new TestPlayer(world);var pos=context.getAbsolutePos(new BlockPos(2,2,2));
        world.setBlockState(pos,Registries.BLOCK.get(Identifier.of("noellesroles:scene_statue")).getDefaultState());
        try {
            context.assertTrue(!dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPointEditor.authorized(player),"non-editor received point editing authority");
            int forced=world.getForcedChunks().size();
            for(int i=0;i<25*world.countVerticalSections();i++)dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPoints.scanLoaded(world,pos,8);
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPoints.snapshot(world).stream().anyMatch(p->p.pos().equals(pos)&&p.kind().equals("pray")),"loaded statue was absent from the point catalogue");
            context.assertTrue(world.getForcedChunks().size()==forced,"point scanning forced terrain");
            var snapshot = MapTaskGuidance.class.getDeclaredMethod("snapshot", ServerWorld.class,
                    net.minecraft.server.MinecraftServer.class);
            snapshot.setAccessible(true);
            var statue = new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPoints.Point("pray", pos);
            context.assertTrue(((java.util.List<?>) snapshot.invoke(null, world, world.getServer())).contains(statue),
                    "guidance missed the statue");
            world.setBlockState(pos,Blocks.STONE.getDefaultState());
            context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPoints.snapshot(world).stream().noneMatch(p->p.pos().equals(pos)),"replaced block retained a stale point");
            MapTaskService.forgetWorld(world);
            context.assertTrue(!((java.util.List<?>) snapshot.invoke(null, world, world.getServer())).contains(statue),
                    "guidance retained a forgotten world's snapshot until the next tick");
        } finally {player.cleanup();MapTaskService.forgetWorld(world);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="minigame_catalogue_assignment")
    public void everyCataloguedMinigameAssignsFinishesAndPaysTokensOnce(TestContext context) {
        var world=context.getWorld();var game=GameWorldComponent.KEY.get(world);var status=game.getGameStatus();
        var player=new TestPlayer(world);
        NbtCompound config=new NbtCompound();
        MapTaskConfiguration.setEnabled(config,MapTaskConfiguration.Feature.MINIGAMES,true);
        MapTaskService.configureWorld(world,config);
        try {
            game.addRole(player.getUuid(),WatheRoles.CIVILIAN); game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            int tokens=0;
            for(String type:MapTaskConfiguration.MINIGAMES) {
                context.assertTrue(MapTaskConfiguration.taskEnabled(config,MapTaskConfiguration.TaskType.fromId("minigame:"+type)),"catalogue entry "+type+" is not enabled by default");
                context.assertTrue(dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigameGames.create(type,42L,0L)!=null,"catalogue entry "+type+" has no round logic");
                context.assertTrue(MapTaskService.assign(player,"minigame:"+type),"assigning "+type+" failed");
                context.assertTrue(MapTaskService.finishMinigame(player,type),"finishing "+type+" failed");
                tokens+=2;
                context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==tokens,"finishing "+type+" did not pay the base token reward exactly once");
                context.assertTrue(!MapTaskService.finishMinigame(player,type),"replaying "+type+" paid again");
            }
        } finally {MapTaskService.clear(player);game.getRoles().remove(player.getUuid());game.setGameStatus(status);player.cleanup();MapTaskService.forgetWorld(world);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="minigame_round_logic_validation")
    public void serverRoundsCompleteOnLegalInputsAndRejectIllegalOnes(TestContext context) {
        var world=context.getWorld();
        try {
            for(String type:MapTaskConfiguration.MINIGAMES) {
                var game=new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigame(type,7L,0L);
                context.assertTrue(!game.complete()&&!game.failed(),"a fresh "+type+" round started decided");
                context.assertTrue(!game.act("configure",0,0,1L),type+" accepted an alien action");
                context.assertTrue(!game.act("cancel",0,0,1L),type+" accepted the session-level cancel verb");
            }
            for (int seed = 0; seed < 32; seed++) {
                for (int phase = 1; phase <= 2; phase++) {
                    var game = new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigame("lockpick", seed, 0L);
                    int clicks = 0;
                    for (long time = phase; time < 2400 && !game.complete() && !game.failed(); time += 2) {
                        game.advance(time);
                        var state = game.snapshot();
                        if (Math.abs(state.getInt("pos") - state.getInt("target")) <= state.getInt("width") / 2) {
                            context.assertTrue(game.act("click", 0, 0, time), "valid click rejected");
                            clicks++;
                        }
                    }
                    context.assertTrue(game.complete() && clicks == 5, "unreachable target: " + seed + "/" + phase);
                    var result = game.snapshot();
                    context.assertTrue(result.getBoolean("complete") && result.getInt("pin") == 5, "bad final snapshot");
                }
            }
            var lights=new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigame("lights_out",7L,0L);
            context.assertTrue(lights.snapshot().getIntArray("lit").length==25,"lights_out does not drive a 5x5 panel");
            boolean anyLit=false;
            for(int cell:lights.snapshot().getIntArray("lit"))if(cell==1)anyLit=true;
            context.assertTrue(anyLit,"lights_out generated an already-solved panel");
            var maze=new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigame("maze",7L,0L);
            context.assertTrue(!maze.act("move",4,0,1L),"maze accepted an out-of-range direction");
            var memory=new dev.caecorthus.sparkdlc.compat.mapcontent.task.MapMinigame("memory_match",7L,0L);
            context.assertTrue(!memory.act("flip",16,0,1L),"memory_match accepted a card outside the grid");
            memory.advance(2);
            context.assertTrue(memory.act("flip",0,0,2L),"memory_match rejected the first legal flip");
            var hidden=memory.snapshot().getIntArray("cards");
            int hiddenCount=0;
            for(int face:hidden)if(face<0)hiddenCount++;
            context.assertTrue(hiddenCount==15,"memory_match leaked face values of unflipped cards");
        } finally {MapTaskService.forgetWorld(world);}
        context.complete();
    }

    @GameTest(templateName=EMPTY_STRUCTURE,batchId="cleanup_reward_guard")
    public void cleanupRewardPaysTaskRewardOncePerCooldownAndNeverForIneligiblePlayers(TestContext context) {
        var world=context.getWorld();var game=GameWorldComponent.KEY.get(world);var status=game.getGameStatus();long time=world.getTime();
        var player=new TestPlayer(world);
        NbtCompound config=new NbtCompound();
        MapTaskConfiguration.setEnabled(config,MapTaskConfiguration.Feature.MINIGAMES,true);
        MapTaskConfiguration.setNumber(config,MapTaskConfiguration.NumberField.REFRESH_SECONDS,20);
        MapTaskService.configureWorld(world,config);
        try {
            MapTaskService.rewardCleanup(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==0,"an inactive round paid cleanup rewards");
            game.addRole(player.getUuid(),WatheRoles.CIVILIAN); game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            MapTaskService.rewardCleanup(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==2,"cleanup did not pay the base minigame tokens");
            MapTaskService.rewardCleanup(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==2,"cleanup rewarded again inside the same cooldown");
            ((net.minecraft.world.level.ServerWorldProperties)world.getLevelProperties()).setTime(time+20*20L+1);
            MapTaskService.rewardCleanup(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==4,"cleanup reward never refreshed after the cooldown");
            NbtCompound custom=new NbtCompound();
            MapTaskConfiguration.setEnabled(custom,MapTaskConfiguration.Feature.MINIGAMES,true);
            MapTaskConfiguration.setReward(custom,MapTaskConfiguration.TaskType.CLEAN_DEBRIS,new MapTaskConfiguration.Reward(MapTaskConfiguration.RewardMode.CUSTOM,9,4,0));
            MapTaskService.configureWorld(world,custom);
            int coins=dev.doctor4t.wathe.cca.PlayerShopComponent.KEY.get(player).getBalance();
            ((net.minecraft.world.level.ServerWorldProperties)world.getLevelProperties()).setTime(time+40*20L+2);
            MapTaskService.rewardCleanup(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==8,"cleanup ignored the configured custom token reward");
            context.assertEquals(PlayerShopComponent.KEY.get(player).getBalance(),
                    coins + 9 + RoleEconomyRules.TASK_MONEY_REWARD,
                    "cleanup should pay the custom base and civilian reward once");
            game.getRoles().remove(player.getUuid());
            int tokens=MapTaskPlayerComponent.KEY.get(player).tokens();
            ((net.minecraft.world.level.ServerWorldProperties)world.getLevelProperties()).setTime(time+60*20L+3);
            MapTaskService.rewardCleanup(player);
            context.assertTrue(MapTaskPlayerComponent.KEY.get(player).tokens()==tokens,"a roleless player received cleanup rewards");
        } finally {game.addRole(player.getUuid(),WatheRoles.CIVILIAN);game.getRoles().remove(player.getUuid());game.setGameStatus(status);((net.minecraft.world.level.ServerWorldProperties)world.getLevelProperties()).setTime(time);MapTaskService.clear(player);player.cleanup();MapTaskService.forgetWorld(world);}
        context.complete();
    }

    private static final class TestPlayer extends ServerPlayerEntity {
        TestPlayer(ServerWorld world) {
            super(world.getServer(), world, new GameProfile(UUID.randomUUID(), "scene-task"), SyncedClientOptions.createDefault());
            new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), this,
                    ConnectedClientData.createDefault(getGameProfile(), false)) {
                @Override public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) { }
            };
            world.onPlayerConnected(this);
        }
        @Override public void tick() { }
        void use(BlockPos pos) {
            interactionManager.interactBlock(this, getServerWorld(), getMainHandStack(), Hand.MAIN_HAND,
                    new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false));
        }
        void cleanup() { getServerWorld().removePlayer(this, RemovalReason.DISCARDED); }
    }
}
