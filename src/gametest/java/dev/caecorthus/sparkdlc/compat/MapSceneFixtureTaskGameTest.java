package dev.caecorthus.sparkdlc.compat;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.mapcontent.SceneTaskBlocks;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskGuidance;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskPlayerComponent;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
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

/** The point-bound StarRailExpress scene tasks: stove, bush, hay mat and the Jiangnan folk fixtures. */
public final class MapSceneFixtureTaskGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_fixture_config")
    public void sceneTasksFollowTheirSwitchesAndSourceImports(TestContext context) {
        NbtCompound root = new NbtCompound();
        context.assertTrue(!MapTaskConfiguration.sceneTasksEnabled(root), "a fresh map enabled a scene task");
        MapTaskConfiguration.setTaskEnabled(root, MapTaskConfiguration.TaskType.STRIKE_GONG, true);
        context.assertTrue(MapTaskConfiguration.enabled(root, MapTaskConfiguration.Feature.STRIKE_GONG)
                && MapTaskConfiguration.sceneTasksEnabled(root), "the gong switch did not enable its scene task");
        context.assertTrue(!MapTaskConfiguration.taskEnabled(root, MapTaskConfiguration.TaskType.BREW_TEA),
                "one scene switch enabled another");
        context.assertTrue(MapTaskConfiguration.validate(root).isEmpty(), "a switched scene task failed validation");

        NbtCompound metadata = new NbtCompound();
        NbtCompound settings = new NbtCompound();
        NbtList enabled = new NbtList();
        for (String name : new String[]{"LIGHT_STOVE", "BREW_TEA", "HARVEST_CROP"}) enabled.add(NbtString.of(name));
        NbtList disabled = new NbtList();
        disabled.add(NbtString.of("HARVEST_CROP"));
        settings.put("enableSceneTask", enabled);
        settings.put("disabledTasks", disabled);
        NbtCompound source = new NbtCompound();
        source.put("settings", settings);
        NbtCompound imported = new NbtCompound();
        imported.put("sourceData", source);
        metadata.put("SparkDLCImport", imported);
        var bridged = MapTaskConfiguration.fromMetadata(metadata);
        context.assertTrue(MapTaskConfiguration.enabled(bridged, MapTaskConfiguration.Feature.LIGHT_STOVE)
                        && MapTaskConfiguration.enabled(bridged, MapTaskConfiguration.Feature.BREW_TEA),
                "an imported scene task list was not bridged");
        context.assertTrue(!MapTaskConfiguration.enabled(bridged, MapTaskConfiguration.Feature.HARVEST_CROP)
                        && !MapTaskConfiguration.enabled(bridged, MapTaskConfiguration.Feature.PRUNE_BUSH),
                "a disabled or absent imported scene task was enabled");
        context.assertTrue("brew_tea".equals(MapTaskGuidance.targetKind("brew_tea", 0))
                        && "light_stove".equals(MapTaskGuidance.targetKind("light_stove", 50)),
                "a fixture scene task has no guidance target kind");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_fixture_mechanics")
    public void sceneMechanicsStartOnAndTheEditorCanSwitchThemOff(TestContext context) {
        NbtCompound settings = new NbtCompound();
        settings.putString("mapStatusBar", "POLLUTION");
        NbtList enabled = new NbtList();
        enabled.add(NbtString.of("CLEAN_DUST"));
        settings.put("enableSceneTask", enabled);
        NbtCompound source = new NbtCompound();
        source.put("settings", settings);
        NbtCompound imported = new NbtCompound();
        imported.put("sourceData", source);
        NbtCompound metadata = new NbtCompound();
        metadata.put("SparkDLCImport", imported);

        var bridged = MapTaskConfiguration.fromMetadata(metadata);
        context.assertTrue("POLLUTION".equals(MapTaskConfiguration.statusBarKind(bridged))
                && MapTaskConfiguration.statusBarEnabled(bridged) && MapTaskConfiguration.cleanDustEnabled(bridged),
                "the source's pollution bar and dust cleaning did not start on");
        context.assertTrue(MapTaskConfiguration.effectiveSceneSettings(bridged, settings).equals(settings),
                "switched-on mechanics changed the scene settings");
        MapTaskConfiguration.setStatusBarEnabled(bridged, false);
        MapTaskConfiguration.setCleanDustEnabled(bridged, false);
        context.assertTrue(MapTaskConfiguration.validate(bridged).isEmpty(), "switched-off mechanics failed validation");
        var effective = MapTaskConfiguration.effectiveSceneSettings(bridged, settings);
        context.assertTrue(!effective.contains("mapStatusBar") && effective.getList("enableSceneTask", 8).isEmpty(),
                "a switched-off mechanic still runs: " + effective);
        context.assertTrue(MapTaskConfiguration.statusBarKind(MapTaskConfiguration.fromMetadata(metadata(bridged, imported))).equals("POLLUTION")
                        && !MapTaskConfiguration.statusBarEnabled(MapTaskConfiguration.fromMetadata(metadata(bridged, imported))),
                "a published switch was overwritten by the source on the next bridge");

        // A map whose task settings predate the mechanics still gets them from its source.
        // 任务设置早于场景机制的地图仍能从来源获得它们。
        NbtCompound older = new NbtCompound();
        NbtCompound configuration = new NbtCompound();
        configuration.put(MapTaskConfiguration.KEY, new NbtCompound());
        older.put("MapConfiguration", configuration);
        older.put("SparkDLCImport", imported.copy());
        var upgraded = MapTaskConfiguration.fromMetadata(older);
        context.assertTrue(MapTaskConfiguration.statusBarEnabled(upgraded) && MapTaskConfiguration.cleanDustEnabled(upgraded),
                "configured maps lost their source mechanics");
        context.assertTrue(MapTaskConfiguration.statusBarKind(MapTaskConfiguration.fromMetadata(new NbtCompound())).isEmpty()
                && !MapTaskConfiguration.cleanDustAvailable(MapTaskConfiguration.fromMetadata(new NbtCompound())),
                "a map without a source gained scene mechanics");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_fixture_mechanics")
    public void starRailMapsKeepTheirOriginalMoodTaskPool(TestContext context) {
        // StarRailExpress hands out the same eleven mood tasks on every map, never Wathe's outside task, minus the
        // map's own disabledTasks (its read-book constant is spelled RAED_BOOK). / 残月在每张地图发放同样的十一种理智
        // 任务（从不发放 Wathe 的外出任务），再减去地图自己的 disabledTasks（其读书常量拼作 RAED_BOOK）。
        NbtCompound settings = new NbtCompound();
        NbtList disabled = new NbtList();
        disabled.add(NbtString.of("TOILET"));
        disabled.add(NbtString.of("raed_book"));
        settings.put("disabledTasks", disabled);
        NbtCompound source = new NbtCompound();
        source.put("settings", settings);
        NbtCompound imported = new NbtCompound();
        imported.put("sourceData", source);
        NbtCompound metadata = new NbtCompound();
        metadata.put("SparkDLCImport", imported);

        var bridged = MapTaskConfiguration.fromMetadata(metadata);
        for (var type : new MapTaskConfiguration.TaskType[]{MapTaskConfiguration.TaskType.SLEEP, MapTaskConfiguration.TaskType.EAT,
                MapTaskConfiguration.TaskType.DRINK, MapTaskConfiguration.TaskType.EXERCISE, MapTaskConfiguration.TaskType.MEDITATE,
                MapTaskConfiguration.TaskType.BATHE, MapTaskConfiguration.TaskType.CHAIR, MapTaskConfiguration.TaskType.NOTE_BLOCK,
                MapTaskConfiguration.TaskType.BE_ALONE}) {
            context.assertTrue(MapTaskConfiguration.taskEnabled(bridged, type), "the original pool lost " + type);
        }
        for (var type : new MapTaskConfiguration.TaskType[]{MapTaskConfiguration.TaskType.OUTSIDE,
                MapTaskConfiguration.TaskType.TOILET, MapTaskConfiguration.TaskType.READ_BOOK}) {
            context.assertTrue(!MapTaskConfiguration.taskEnabled(bridged, type), "a task outside the original pool is on: " + type);
        }
        context.assertTrue(MapTaskConfiguration.validate(bridged).isEmpty(), "the bridged pool failed validation");

        // A map configured before the bridge gets the pool too, and an editor's explicit choice still wins.
        // 早于该桥接配置过的地图同样获得此任务池，编辑器的显式选择仍然优先。
        NbtCompound tasks = new NbtCompound();
        tasks.putBoolean("native_toilet", true);
        NbtCompound configuration = new NbtCompound();
        configuration.put(MapTaskConfiguration.KEY, tasks);
        NbtCompound configured = new NbtCompound();
        configured.put("MapConfiguration", configuration);
        configured.put("SparkDLCImport", imported.copy());
        var upgraded = MapTaskConfiguration.fromMetadata(configured);
        context.assertTrue(MapTaskConfiguration.taskEnabled(upgraded, MapTaskConfiguration.TaskType.TOILET)
                        && MapTaskConfiguration.taskEnabled(upgraded, MapTaskConfiguration.TaskType.BATHE)
                        && !MapTaskConfiguration.taskEnabled(upgraded, MapTaskConfiguration.TaskType.READ_BOOK)
                        && !MapTaskConfiguration.taskEnabled(upgraded, MapTaskConfiguration.TaskType.OUTSIDE),
                "a configured StarRailExpress map did not get its pool, or lost the editor's choice");

        // Maps from any other source keep SparkDLC's defaults. / 其他来源的地图保持 SparkDLC 默认值。
        var plain = MapTaskConfiguration.fromMetadata(new NbtCompound());
        context.assertTrue(MapTaskConfiguration.taskEnabled(plain, MapTaskConfiguration.TaskType.OUTSIDE)
                        && !MapTaskConfiguration.taskEnabled(plain, MapTaskConfiguration.TaskType.BATHE),
                "a map without a StarRailExpress source changed its task defaults");
        context.complete();
    }

    private static NbtCompound metadata(NbtCompound config, NbtCompound imported) {
        NbtCompound metadata = new NbtCompound();
        metadata.put("MapConfiguration", config.getCompound("MapConfiguration").copy());
        metadata.put("SparkDLCImport", imported.copy());
        return metadata;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_fixture_stove")
    public void stoveWarmthNeedsTheLitStoveNearbyForFiveSeconds(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        configure(world, MapTaskConfiguration.Feature.LIGHT_STOVE);
        BlockPos stove = context.getAbsolutePos(new BlockPos(2, 2, 2));
        world.setBlockState(stove, block("noellesroles", "scene_stove").getDefaultState());
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            player.refreshPositionAndAngles(stove.getX() + 0.5, stove.getY(), stove.getZ() - 2.5, 0, 0);
            context.assertTrue(MapTaskService.assign(player, "light_stove"), "the stove task could not be assigned");
            for (int i = 0; i < 20; i++) MapTaskService.tick(player);
            context.assertTrue(state(player).progress() == 0, "warmth counted before the stove was lit");
            player.use(stove);
            context.assertTrue(world.getBlockState(stove).get(SceneTaskBlocks.Stove.LIT), "using the stove did not light it");
            for (int i = 0; i < 60; i++) MapTaskService.tick(player);
            context.assertTrue(state(player).progress() == 60, "warmth near the lit stove did not accumulate");
            player.refreshPositionAndAngles(stove.getX() + 0.5, stove.getY(), stove.getZ() - 6.5, 0, 0);
            MapTaskService.tick(player);
            context.assertTrue(state(player).progress() == 0, "leaving the stove did not reset the warmth");
            player.refreshPositionAndAngles(stove.getX() + 0.5, stove.getY(), stove.getZ() - 2.5, 0, 0);
            PlayerMoodComponent.KEY.get(player).setMood(0);
            for (int i = 0; i < 99; i++) MapTaskService.tick(player);
            context.assertTrue(state(player).taskId() != null, "the stove task finished early");
            MapTaskService.tick(player);
            context.assertTrue(state(player).taskId() == null, "the stove task never finished");
            context.assertTrue(PlayerMoodComponent.KEY.get(player).getMood() == 0.5F, "the stove reward was missing or duplicated");
        } finally {
            cleanup(world, game, status, player);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_fixture_one_use")
    public void oneUseFixturesFinishOnlyTheirOwnHeldTask(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        configure(world, MapTaskConfiguration.Feature.PRUNE_BUSH, MapTaskConfiguration.Feature.BREW_TEA);
        BlockPos bush = context.getAbsolutePos(new BlockPos(1, 2, 1));
        BlockPos tea = bush.east(2);
        BlockPos rack = bush.east(4);
        world.setBlockState(bush, block("noellesroles", "scene_bush").getDefaultState());
        world.setBlockState(tea, block("starrailexpress", "jiangnan_tea_stove").getDefaultState());
        world.setBlockState(rack, block("starrailexpress", "jiangnan_dye_rack").getDefaultState());
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            player.refreshPositionAndAngles(bush.getX() + 0.5, bush.getY(), bush.getZ() - 1.5, 0, 0);
            player.use(bush);
            context.assertTrue(state(player).taskId() == null && state(player).completed() == 0,
                    "trimming without the task created or finished one");
            context.assertTrue(MapTaskService.assign(player, "brew_tea"), "the tea task could not be assigned");
            player.use(rack);
            player.use(bush);
            context.assertTrue(state(player).taskId() != null, "another fixture finished the tea task");
            PlayerMoodComponent.KEY.get(player).setMood(0);
            player.use(tea);
            context.assertTrue(state(player).taskId() == null && state(player).completed() == 1, "the tea stove did not finish the tea task");
            context.assertTrue(PlayerMoodComponent.KEY.get(player).getMood() == 0.5F, "the tea reward was missing");
            player.use(tea);
            context.assertTrue(state(player).completed() == 1, "a second use rewarded the finished task again");
            context.assertTrue(MapTaskService.assign(player, "prune_bush"), "the bush task could not be assigned");
            player.use(bush);
            context.assertTrue(state(player).taskId() == null && state(player).completed() == 2, "the bush did not finish the trim task");
        } finally {
            cleanup(world, game, status, player);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "scene_fixture_hay_mat")
    public void hayMatCountsDebouncedJumpsTakenFromTheMat(TestContext context) {
        ServerWorld world = context.getWorld();
        var game = GameWorldComponent.KEY.get(world);
        var status = game.getGameStatus();
        TestPlayer player = new TestPlayer(world);
        configure(world, MapTaskConfiguration.Feature.HARVEST_CROP);
        BlockPos mat = context.getAbsolutePos(new BlockPos(2, 1, 2));
        BlockPos floor = mat.east(2);
        world.setBlockState(mat, block("noellesroles", "scene_crop").getDefaultState());
        world.setBlockState(floor, Blocks.STONE.getDefaultState());
        // A takeoff as the server sees it: the player still stands where it left the ground when jump() runs.
        java.util.function.Consumer<BlockPos> jumpFrom = support -> {
            player.refreshPositionAndAngles(support.getX() + 0.5, support.getY() + 1.0, support.getZ() + 0.5, 0, 0);
            player.setOnGround(true);
            player.jump();
        };
        try {
            game.addRole(player.getUuid(), WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            context.assertTrue(MapTaskService.assign(player, "harvest_crop"), "the hay mat task could not be assigned");
            PlayerMoodComponent.KEY.get(player).setMood(0);
            // The test player never ticks itself, so its age stands in for the time between jumps.
            player.age = 100;
            jumpFrom.accept(mat);
            context.assertTrue(state(player).progress() == 1, "a jump off the mat was not counted");
            player.age += 3;
            jumpFrom.accept(mat);
            context.assertTrue(state(player).progress() == 1, "a jump inside the debounce counted");
            player.age += 15;
            jumpFrom.accept(floor);
            context.assertTrue(state(player).progress() == 1, "a jump from the floor counted");
            for (int count = 2; count <= 3; count++) {
                player.age += 15;
                jumpFrom.accept(mat);
            }
            context.assertTrue(state(player).progress() == 3 && state(player).taskId() != null, "the jumps were miscounted");
            player.age += 15;
            jumpFrom.accept(mat);
            context.assertTrue(state(player).taskId() == null, "the fourth jump did not finish the task");
            context.assertTrue(PlayerMoodComponent.KEY.get(player).getMood() == 0.5F, "the hay mat reward was missing");
        } finally {
            cleanup(world, game, status, player);
        }
        context.complete();
    }

    private static void configure(ServerWorld world, MapTaskConfiguration.Feature... features) {
        NbtCompound settings = new NbtCompound();
        for (var feature : features) MapTaskConfiguration.setEnabled(settings, feature, true);
        MapTaskService.configureWorld(world, settings);
    }

    private static Block block(String namespace, String path) {
        return Registries.BLOCK.get(Identifier.of(namespace, path));
    }

    private static MapTaskPlayerComponent state(ServerPlayerEntity player) {
        return MapTaskPlayerComponent.KEY.get(player);
    }

    private static void cleanup(ServerWorld world, GameWorldComponent game, GameWorldComponent.GameStatus status, TestPlayer player) {
        MapTaskService.clear(player);
        game.getRoles().remove(player.getUuid());
        game.setGameStatus(status);
        player.cleanup();
        MapTaskService.forgetWorld(world);
    }

    private static final class TestPlayer extends ServerPlayerEntity {
        TestPlayer(ServerWorld world) {
            super(world.getServer(), world, new GameProfile(UUID.randomUUID(), "scene-fixture"), SyncedClientOptions.createDefault());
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
