package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.entity.M67GrenadeEntity;
import dev.caecorthus.sparkdlc.item.m67.M67Physics;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity;
import dev.doctor4t.wathe.index.WatheBlocks;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.lang.reflect.Method;

/**
 * One server motion tick with real collision shapes, independent of round and owner lifetime.
 * 用真实碰撞形状执行一刻服务端运动，不依赖回合及投掷者的生命周期。
 */
public final class M67DoorGameTest implements FabricGameTest {
    private static final int QUIET = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anObliqueThrowClearsTheJambAsSoonAsTheDoorOpens(TestContext context) throws ReflectiveOperationException {
        ServerWorld world = context.getWorld();
        BlockPos lower = context.getAbsolutePos(new BlockPos(4, 2, 4));
        BlockState door = WatheBlocks.NAVY_STEEL_DOOR.getDefaultState().with(SmallDoorBlock.FACING, Direction.SOUTH);
        world.setBlockState(lower, door.with(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER), QUIET);
        world.setBlockState(lower.up(), door.with(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER), QUIET);
        world.setBlockState(lower.west().up(), Blocks.STONE.getDefaultState(), QUIET);
        world.setBlockState(lower.east().up(), Blocks.STONE.getDefaultState(), QUIET);

        // One block back, aimed a quarter of the way across. The throw starts left of the opening.
        // 距门一格，瞄准门宽四分之一处，出手位置在门洞左侧。
        Vec3d direction = Vec3d.fromPolar(0.0F, -15.0F);
        Vec3d from = Vec3d.of(lower).add(0.25D, 1.52D, 0.5D).subtract(direction);
        M67GrenadeEntity closed = step(world, from, direction);
        context.assertTrue(closed.getZ() > lower.getZ() && closed.getVelocity().z < 0.0D,
                "the closed door itself stops the grenade");
        closed.setPosition(Vec3d.ofCenter(lower.up()));
        context.assertTrue(!closed.hasClearLaunch(), "a throw cannot start inside a closed leaf");
        SmallDoorBlockEntity leaf = (SmallDoorBlockEntity) world.getBlockEntity(lower);
        leaf.toggle(true);
        M67GrenadeEntity open = step(world, from, direction);
        context.assertTrue(open.getZ() > lower.getZ() + 1.0D && open.getVelocity().x > 0.0D,
                "the same throw clears both jambs on the opening tick");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aFastDiagonalCannotSkipASolidCorner(TestContext context) throws ReflectiveOperationException {
        BlockPos corner = context.getAbsolutePos(new BlockPos(4, 3, 4));
        context.getWorld().setBlockState(corner, Blocks.STONE.getDefaultState(), QUIET);
        Vec3d from = Vec3d.of(corner).add(-0.4D, 0.52D, -0.6D);
        M67GrenadeEntity grenade = step(context.getWorld(), from, Vec3d.fromPolar(0.0F, -45.0F));
        context.assertTrue(grenade.getZ() < corner.getZ() && grenade.getVelocity().z < 0.0D
                && grenade.getVelocity().x > 0.0D, "the near face reflects only the incoming normal");
        context.complete();
    }

    private static M67GrenadeEntity step(ServerWorld world, Vec3d from, Vec3d direction)
            throws ReflectiveOperationException {
        M67GrenadeEntity grenade = new M67GrenadeEntity(SparkDlcEntities.m67(), world);
        grenade.setPosition(from);
        grenade.setVelocity(direction.multiply(M67Physics.LAUNCH_SPEED));
        Method motion = M67GrenadeEntity.class.getDeclaredMethod("tickServerMotion", ServerWorld.class);
        motion.setAccessible(true);
        motion.invoke(grenade, world);
        return grenade;
    }
}
