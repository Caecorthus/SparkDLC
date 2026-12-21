package dev.caecorthus.sparkdlc.moodtask;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskRewards;
import dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService;
import dev.caecorthus.sparkdlc.mapedit.MapTaskConfiguration;
import dev.caecorthus.sparkdlc.mixin.wathe.PlayerMoodComponentAccessor;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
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
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The StarRailExpress mood tasks appended to Wathe's task enum: the extension itself (names, ordinals, the map task
 * types that mirror them), the map editor's opt-in switch gating the draw, and Wathe's own save and load of an
 * appended task.
 * 追加到 Wathe 任务枚举的残月理智任务：扩展本身（名称、序号、与之对应的地图任务类型）、地图编辑器的开启开关对抽取的
 * 门控，以及 Wathe 自己对追加任务的存取。
 */
public final class ExtraMoodTaskGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "extra_mood_tasks")
    public void appendedTasksFollowWatheFourWithMatchingMapTaskTypes(TestContext context) {
        PlayerMoodComponent.Task[] values = PlayerMoodComponent.Task.values();
        PlayerMoodComponent.Task[] builtIns = ExtraMoodTasks.builtIns();
        context.assertTrue(builtIns.length == 4 && builtIns[0] == PlayerMoodComponent.Task.SLEEP
                && builtIns[3] == PlayerMoodComponent.Task.DRINK, "Wathe's four built-ins changed");
        context.assertTrue(values.length == builtIns.length + ExtraMoodTaskKind.values().length,
                "the appended tasks are missing from Task.values()");
        for (ExtraMoodTaskKind kind : ExtraMoodTaskKind.values()) {
            PlayerMoodComponent.Task task = ExtraMoodTasks.task(kind);
            context.assertTrue(task.ordinal() == builtIns.length + kind.ordinal() && values[task.ordinal()] == task,
                    kind + " has the wrong ordinal");
            context.assertTrue(PlayerMoodComponent.Task.valueOf(kind.constantName()) == task,
                    kind + " is not found by valueOf");
            context.assertTrue(ExtraMoodTasks.kind(task) == kind && ExtraMoodTasks.isExtra(task),
                    kind + " does not map back to its kind");
            MapTaskConfiguration.TaskType type = MapTaskRewards.nativeType(task);
            context.assertTrue(type.key.equals(kind.key) && type.nativeTask() && type.optIn(),
                    kind + " has no opt-in native map task type");
            context.assertTrue(task.setFunction.apply(new NbtCompound()) instanceof ExtraTrainTask fresh
                    && fresh.kind() == kind && fresh.remaining() == kind.amount, kind + " builds no fresh task");
        }
        for (PlayerMoodComponent.Task builtIn : builtIns) {
            context.assertTrue(!ExtraMoodTasks.isExtra(builtIn) && !MapTaskRewards.nativeType(builtIn).optIn(),
                    builtIn + " is treated as an appended task");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "extra_mood_tasks")
    public void appendedTasksAreDealtOnlyWhereTheMapSwitchedThemOn(TestContext context) {
        ServerWorld world = context.getWorld();
        TestPlayer player = new TestPlayer(world);
        try {
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
            PlayerMoodComponentAccessor access = (PlayerMoodComponentAccessor) mood;
            NbtCompound settings = new NbtCompound();
            MapTaskService.configureWorld(world, settings);
            for (int i = 0; i < 64; i++) {
                PlayerMoodComponent.TrainTask task = access.sparkdlc$generateTask();
                context.assertTrue(task != null && !ExtraMoodTasks.isExtra(task.getType()),
                        "an appended task was dealt on a map that never switched it on");
            }
            // Only the reading task on: every deal is it, and its fresh task counts the full duration.
            // 只开启读书：每次都发它，且新任务计满时长。
            for (MapTaskConfiguration.TaskType type : MapTaskConfiguration.TaskType.values()) {
                if (type.nativeTask()) {
                    MapTaskConfiguration.setTaskEnabled(settings, type, type == MapTaskConfiguration.TaskType.READ_BOOK);
                }
            }
            MapTaskService.configureWorld(world, settings);
            PlayerMoodComponent.Task readBook = ExtraMoodTasks.task(ExtraMoodTaskKind.READ_BOOK);
            for (int i = 0; i < 16; i++) {
                PlayerMoodComponent.TrainTask task = access.sparkdlc$generateTask();
                context.assertTrue(task instanceof ExtraTrainTask extra && extra.getType() == readBook
                        && extra.remaining() == ExtraMoodTaskKind.READ_BOOK.amount, "the enabled reading task was not dealt");
            }
            mood.tasks.put(readBook, ExtraMoodTasks.create(readBook));
            context.assertTrue(access.sparkdlc$generateTask() == null, "a held appended task was dealt again");
            mood.tasks.clear();
            // Switched off again: the held task is dropped like a disabled built-in.
            // 再次关闭：已持有的任务与被禁用的内置任务一样被移除。
            mood.tasks.put(readBook, ExtraMoodTasks.create(readBook));
            MapTaskConfiguration.setTaskEnabled(settings, MapTaskConfiguration.TaskType.READ_BOOK, false);
            MapTaskService.configureWorld(world, settings);
            mood.serverTick();
            context.assertTrue(!mood.tasks.containsKey(readBook), "a switched-off appended task stayed assigned");
        } finally {
            MapTaskService.clear(player);
            player.cleanup();
            MapTaskService.forgetWorld(world);
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "extra_mood_tasks")
    public void toiletTaskLetsThePlayerStandUpInALowStall(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(new BlockPos(2, 1, 2));
        BlockState toilet = Registries.BLOCK.get(Identifier.of("trainmurdermystery", "light_toilet")).getDefaultState();
        world.setBlockState(pos.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(pos.up(2), Blocks.STONE.getDefaultState());
        world.setBlockState(pos.west().down(), Blocks.STONE.getDefaultState());
        for (BlockPos wall : new BlockPos[]{pos.north(), pos.south(), pos.east()}) {
            world.setBlockState(wall, Blocks.STONE.getDefaultState());
            world.setBlockState(wall.up(), Blocks.STONE.getDefaultState());
        }
        world.setBlockState(pos, toilet);
        TestPlayer player = new TestPlayer(world);
        try {
            player.setPosition(Vec3d.ofBottomCenter(pos.west()));
            toilet.onUse(world, player, new BlockHitResult(Vec3d.ofCenter(pos), Direction.WEST, pos, false));
            context.assertTrue(player.hasVehicle(), "the player could not sit down");
            ExtraTrainTask task = new ExtraTrainTask(ExtraMoodTaskKind.TOILET);
            for (int tick = 0; tick < ExtraMoodTaskKind.TOILET.amount; tick++) {
                player.tickRiding();
                task.tick(player);
            }
            context.assertTrue(task.isFulfilled(player), "sitting did not complete the toilet task");
            context.assertTrue(player.getBlockPos().equals(pos), "the sitter landed in the wall or floor");
            player.setSneaking(true);
            player.tickRiding();
            context.assertTrue(!player.hasVehicle() && player.getBlockPos().equals(pos.west())
                    && world.isSpaceEmpty(player, player.getBoundingBox()), "the player was trapped after dismounting");
        } finally {
            player.cleanup();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "extra_mood_tasks")
    public void appendedTaskSurvivesWatheSaveAndLoad(TestContext context) {
        ServerWorld world = context.getWorld();
        TestPlayer player = new TestPlayer(world);
        try {
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
            PlayerMoodComponent.Task note = ExtraMoodTasks.task(ExtraMoodTaskKind.NOTE_BLOCK);
            ExtraTrainTask task = new ExtraTrainTask(ExtraMoodTaskKind.NOTE_BLOCK);
            mood.tasks.put(note, task);
            ExtraMoodTasks.onNotePlayed(player);
            ExtraMoodTasks.onNotePlayed(player);
            context.assertTrue(task.remaining() == ExtraMoodTaskKind.NOTE_BLOCK.amount - 2, "played notes were not counted");
            NbtCompound saved = new NbtCompound();
            mood.writeToNbt(saved, world.getRegistryManager());
            mood.tasks.clear();
            mood.readFromNbt(saved, world.getRegistryManager());
            context.assertTrue(mood.tasks.get(note) instanceof ExtraTrainTask loaded
                    && loaded.remaining() == ExtraMoodTaskKind.NOTE_BLOCK.amount - 2,
                    "the appended task lost its progress through Wathe's save and load");
        } finally {
            PlayerMoodComponent.KEY.get(player).tasks.clear();
            player.cleanup();
        }
        context.complete();
    }

    private static final class TestPlayer extends ServerPlayerEntity {
        TestPlayer(ServerWorld world) {
            super(world.getServer(), world, new GameProfile(UUID.randomUUID(), "extra-mood"), SyncedClientOptions.createDefault());
            new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), this,
                    ConnectedClientData.createDefault(getGameProfile(), false)) {
                @Override public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) { }
            };
            world.onPlayerConnected(this);
        }

        @Override public void tick() { }

        void cleanup() { getServerWorld().removePlayer(this, RemovalReason.DISCARDED); }
    }
}
