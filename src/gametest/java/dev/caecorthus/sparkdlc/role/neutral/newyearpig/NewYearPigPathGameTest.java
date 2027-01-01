package dev.caecorthus.sparkdlc.role.neutral.newyearpig;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.index.WatheBlocks;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;

import java.util.List;
import java.util.UUID;

/** Exercise steering with player physics, not just a list of grid cells. / 用玩家物理实际走一趟，不只检查网格路线。 */
public final class NewYearPigPathGameTest implements FabricGameTest {
    private static final int QUIET = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void opensDoorsAndClimbsOntoPlatform(TestContext test) {
        ServerWorld world = test.getWorld();
        MapVariablesWorldComponent map = MapVariablesWorldComponent.KEY.get(world);
        Box previous = map.getPlayArea();
        BlockPos start = test.getAbsolutePos(new BlockPos(1, 1, 2));
        BlockPos end = start.east(6).up(2);
        FakePlayer pig = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "PigRoute"));
        try {
            map.setPlayArea(new Box(start).union(new Box(end)));
            buildCourse(world, start);
            pig.changeGameMode(GameMode.ADVENTURE);
            pig.refreshPositionAndAngles(start.toBottomCenterPos(), 0.0F, 0.0F);
            SparkTraitsApi.restoreActiveTraitsForRuntime(pig, List.of(TraitIds.PIG), List.of());
            NewYearPigPath path = new NewYearPigPath();
            for (int tick = 0; tick < 100 && pig.squaredDistanceTo(end.toBottomCenterPos()) > 0.01D; tick++) {
                test.assertTrue(path.move(pig, end, false), "lost the route at " + pig.getPos());
                pig.playerTick();
            }
            test.assertTrue(world.getBlockState(start.east()).get(DoorBlock.OPEN), "iron door opened");
            test.assertTrue(world.getBlockState(start.east(3)).get(SmallDoorBlock.OPEN), "Wathe door opened");
            test.assertTrue(!pig.isSprinting() && pig.squaredDistanceTo(end.toBottomCenterPos()) <= 0.01D,
                    "walked up to the platform: " + pig.getPos());
            path.move(pig, start, true);
            test.assertTrue(pig.isSprinting(), "runs only when fleeing");
        } finally {
            map.setPlayArea(previous);
        }
        test.complete();
    }

    private static void buildCourse(ServerWorld world, BlockPos start) {
        for (int i = 0; i <= 4; i++) {
            world.setBlockState(start.east(i).down(), Blocks.STONE.getDefaultState(), QUIET);
        }
        BlockState iron = Blocks.IRON_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.EAST);
        BlockState room = WatheBlocks.SMALL_WOOD_DOOR.getDefaultState().with(SmallDoorBlock.FACING, Direction.EAST);
        for (int i = 0; i < 2; i++) {
            DoubleBlockHalf half = i == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER;
            world.setBlockState(start.east().up(i), iron.with(DoorBlock.HALF, half), QUIET);
            world.setBlockState(start.east(3).up(i), room.with(SmallDoorBlock.HALF, half), QUIET);
            world.setBlockState(start.east(5).up(i), Blocks.STONE.getDefaultState(), QUIET);
            world.setBlockState(start.east(4).up(i),
                    Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.WEST), QUIET);
        }
        world.setBlockState(start.east(6).up(), Blocks.STONE.getDefaultState(), QUIET);
    }
}
