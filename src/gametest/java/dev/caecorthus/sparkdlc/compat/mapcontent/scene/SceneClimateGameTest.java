package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.mapcontent.OriginalDustBlock;
import dev.caecorthus.sparkdlc.compat.mapcontent.OriginalWaterValveBlock;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

/** Round-level tests of valves, dust, thirst and fog on linked maps. */
public final class SceneClimateGameTest implements FabricGameTest {
    private static ServerPlayerEntity player(TestContext ctx, String name) {
        ServerWorld world = ctx.getWorld();
        var player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(UUID.randomUUID(), name),
                SyncedClientOptions.createDefault());
        new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                ConnectedClientData.createDefault(player.getGameProfile(), false)) {
            @Override public void send(Packet<?> packet, PacketCallbacks cb) { }
        };
        world.onPlayerConnected(player);
        return player;
    }

    private static NbtCompound marker(String name) {
        var tag = new NbtCompound();
        var state = new NbtCompound();
        state.putString("Name", name);
        tag.put("state", state);
        tag.put("originalEntity", new NbtCompound());
        return tag;
    }

    private static NbtCompound settings(String statusBar, String... sceneTasks) {
        var settings = new NbtCompound();
        settings.putString("mapStatusBar", statusBar);
        var tasks = new NbtList();
        for (String task : sceneTasks) tasks.add(NbtString.of(task));
        if (sceneTasks.length > 0) settings.put("enableSceneTask", tasks);
        return settings;
    }

    private static void activateGame(ServerWorld world, ServerPlayerEntity player) {
        var game = GameWorldComponent.KEY.get(world);
        game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
        game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
    }

    private static void cleanup(ServerWorld world, ServerPlayerEntity player, SceneClimate climate) {
        climate.close();
        var game = GameWorldComponent.KEY.get(world);
        game.getRoles().remove(player.getUuid());
        world.removePlayer(player, Entity.RemovalReason.DISCARDED);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_climate")
    public void valveLeakAndRepair(TestContext ctx) {
        var world = ctx.getWorld();
        BlockPos valve = ctx.getAbsolutePos(new BlockPos(2, 2, 2));
        var originalValve = Registries.BLOCK.get(Identifier.of("noellesroles:water_valve"));
        world.setBlockState(valve, originalValve.getDefaultState());
        var player = player(ctx, "valve-user");
        activateGame(world, player);
        var climate = new SceneClimate(world, settings("NONE"), Map.of(valve, marker("noellesroles:water_valve")));
        try {
            SceneSabotage.activate(world);
            for (int i = 0; i < 12; i++) climate.tick(List.of(player));
            ctx.assertTrue(world.getBlockState(valve).isOf(originalValve) && world.getBlockState(valve).get(OriginalWaterValveBlock.ACTIVE), "original valve never started leaking");
            ctx.assertTrue(climate.use(player, valve), "first rotation rejected");
            ctx.assertTrue(world.getBlockState(valve).isOf(originalValve) && world.getBlockState(valve).get(OriginalWaterValveBlock.ACTIVE), "one rotation sealed the valve");
            climate.use(player, valve);
            climate.use(player, valve);
            ctx.assertTrue(world.getBlockState(valve).isOf(originalValve) && world.getBlockState(valve).get(OriginalWaterValveBlock.CLOSED)
                    && !world.getBlockState(valve).get(OriginalWaterValveBlock.ACTIVE), "three rotations never sealed the original valve");
            ctx.assertTrue(!SceneSabotage.isActive(world), "independent sabotage survived the full repair");
            climate.tick(List.of(player));
            ctx.assertTrue(world.getBlockState(valve).isOf(originalValve) && !world.getBlockState(valve).get(OriginalWaterValveBlock.ACTIVE), "repaired valve leaked again");
        } finally {
            cleanup(world, player, climate);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_climate")
    public void dustCleaningPreservesOriginalBlock(TestContext ctx) {
        var world = ctx.getWorld();
        BlockPos dust = ctx.getAbsolutePos(new BlockPos(2, 2, 2));
        world.setBlockState(dust.down(), Blocks.STONE.getDefaultState());
        var originalDust = Registries.BLOCK.get(Identifier.of("noellesroles:scene_dust"));
        world.setBlockState(dust, originalDust.getDefaultState());
        var player = player(ctx, "dust-cleaner");
        activateGame(world, player);
        var climate = new SceneClimate(world, settings("NONE", "CLEAN_DUST"), Map.of(dust, marker("noellesroles:scene_dust")));
        try {
            ctx.assertTrue(climate.use(player, dust), "first stroke rejected");
            ctx.assertTrue(world.getBlockState(dust).isOf(originalDust) && world.getBlockState(dust).get(OriginalDustBlock.DUST) == 2, "one stroke did not remove exactly one dust layer");
            climate.use(player, dust);
            climate.use(player, dust);
            ctx.assertTrue(world.getBlockState(dust).isOf(originalDust) && world.getBlockState(dust).get(OriginalDustBlock.DUST) == 0, "original dust block did not reach its clean state");
            ctx.assertTrue(!climate.use(player, dust), "finished spot still consumed clicks");
        } finally {
            cleanup(world, player, climate);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_climate")
    public void dustCleaningRequiresSceneTask(TestContext ctx) {
        var world = ctx.getWorld();
        BlockPos dust = ctx.getAbsolutePos(new BlockPos(2, 2, 2));
        world.setBlockState(dust, Registries.BLOCK.get(Identifier.of("noellesroles:scene_dust")).getDefaultState());
        var player = player(ctx, "dust-bystander");
        activateGame(world, player);
        var climate = new SceneClimate(world, settings("NONE"), Map.of(dust, marker("noellesroles:scene_dust")));
        try {
            ctx.assertTrue(!climate.use(player, dust), "dust responded without the CLEAN_DUST task enabled");
        } finally {
            cleanup(world, player, climate);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_climate")
    public void thirstDrainsOnlyUnderSkyAndDrinksRestore(TestContext ctx) {
        var world = ctx.getWorld();
        var player = player(ctx, "thirsty");
        activateGame(world, player);
        var climate = new SceneClimate(world, settings("THIRST"), Map.of());
        try {
            // Indoors (roofed) thirst must never drain, however long the sky timer runs. / 有顶棚时口渴绝不下降。
            player.setPosition(ctx.getAbsolutePos(new BlockPos(2, 2, 2)).toCenterPos());
            world.setBlockState(player.getBlockPos().up(3), Blocks.STONE.getDefaultState());
            for (int i = 0; i < 3; i++) climate.tick(List.of(player));
            climate.preloadSkyTimer(player, 25 * 20 - 1);
            for (int i = 0; i < 10; i++) climate.tick(List.of(player));
            ctx.assertTrue(climate.statusValue(player) == 20, "indoor thirst drained");
            world.setBlockState(player.getBlockPos().up(3), Blocks.AIR.getDefaultState());
            // Stand above the GameTest enclosure, outside its own roof.
            int surface = world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING,
                    player.getBlockX(), player.getBlockZ());
            player.setPosition(player.getX(), surface + 1.0, player.getZ());
            ctx.assertTrue(world.isAir(player.getBlockPos()) && world.isAir(player.getBlockPos().up()),
                    "outdoor fixture is obstructed");
            // One outdoor interval is exactly one point. / 露天一个周期恰好一点。
            climate.preloadSkyTimer(player, 25 * 20 - 1);
            for (int i = 0; i < 5; i++) climate.tick(List.of(player));
            int drained = climate.statusValue(player);
            ctx.assertTrue(drained == 19, "one sky interval did not cost exactly one thirst, got " + drained);
            // The bottle-of-water hook restores ten, capped at twenty. / 水瓶钩子恢复十点，封顶二十。
            climate.drink(player);
            ctx.assertTrue(climate.statusValue(player) == 20, "water bottle restoration misapplied");
            // A generic drink restores four from a non-full value. / 普通饮品在非满值时恢复四点。
            climate.preloadSkyTimer(player, 25 * 20 - 1);
            for (int i = 0; i < 5; i++) climate.tick(List.of(player));
            for (int repeat = 0; repeat < 3; repeat++) {
                climate.preloadSkyTimer(player, 25 * 20 - 1);
                for (int i = 0; i < 5; i++) climate.tick(List.of(player));
            }
            int before = climate.statusValue(player);
            climate.drinkOther(player);
            ctx.assertTrue(climate.statusValue(player) == Math.min(20, before + 4),
                    "generic drink restoration misapplied: " + before + " -> " + climate.statusValue(player));
        } finally {
            cleanup(world, player, climate);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_climate")
    public void fogPushesOutCivilians(TestContext ctx) {
        var world = ctx.getWorld();
        BlockPos fog = ctx.getAbsolutePos(new BlockPos(2, 2, 2));
        var player = player(ctx, "fog-civilian");
        activateGame(world, player);
        var climate = new SceneClimate(world, settings("NONE"), Map.of(fog, marker("noellesroles:fog_zone")));
        try {
            player.setPosition(fog.toCenterPos());
            for (int i = 0; i < 3; i++) climate.tick(List.of(player));
            double speed = player.getVelocity().horizontalLength();
            boolean blindness = player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.BLINDNESS);
            ctx.assertTrue(speed > 0.3 && !blindness, "civilian neither expelled nor kept blindless inside the fog");
        } finally {
            cleanup(world, player, climate);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_climate")
    public void swimBanSuppressesWaterSprinting(TestContext ctx) {
        var world = ctx.getWorld();
        var settings = settings("NONE");
        settings.putBoolean("canSwim", false);
        var player = player(ctx, "swimmer");
        activateGame(world, player);
        var climate = new SceneClimate(world, settings, Map.of());
        try {
            BlockPos water = player.getBlockPos();
            world.setBlockState(water, Blocks.WATER.getDefaultState());
            player.setPosition(water.toCenterPos());
            player.setSprinting(true);
            climate.tick(List.of(player));
            if (player.isInsideWaterOrBubbleColumn()) {
                ctx.assertTrue(!player.isSprinting(), "water sprint survived the swim ban");
            }
            world.setBlockState(water, Blocks.AIR.getDefaultState());
        } finally {
            cleanup(world, player, climate);
        }
        ctx.complete();
    }
}
