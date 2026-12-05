package dev.caecorthus.sparkdlc.item.staticrope;

import dev.caecorthus.sparkdlc.entity.StaticRopeEntity;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * The static rope on a real server: a planted core grows one block forward and stops short of a wall, the rope hangs
 * down to the first block in the way, a thrown deployer deploys where it lands and hangs its rope from the core's end,
 * a broken rope leaves, and the climbing rules hold.
 * 在真实服务器上检查包芯静力绳：插下的钢芯向前伸出一格、遇墙提前停下；绳索垂到第一个挡住它的方块；投出的放置器在落点放置，
 * 绳索从钢芯末端垂下；损坏的绳索会消失；攀爬规则成立。
 */
public final class StaticRopeGameTest implements FabricGameTest {
    private static final double EPSILON = 1.0E-3;

    /**
     * On a 4-block pillar, a core planted on its top grows one block east past the edge and the rope reaches the floor;
     * a wall east of the pillar stops the core just short of it.
     * 在 4 格高的柱子顶上向东插下钢芯，钢芯越过边缘伸出一格，绳索垂到地面；柱子东侧有墙时，钢芯在墙前停下。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void plantedCoreAndRopeFollowTheBlocks(TestContext context) {
        ServerWorld world = context.getWorld();
        FakePlayer source = FakePlayer.get(world);
        for (int x = 0; x < 6; x++) {
            context.setBlockState(new BlockPos(x, 0, 1), Blocks.STONE);
        }
        for (int y = 1; y <= 4; y++) {
            context.setBlockState(new BlockPos(1, y, 1), Blocks.STONE);
        }
        Vec3d anchor = context.getAbsolute(new Vec3d(1.5, 5.0 + StaticRopeRules.FACE_LIFT, 1.5));
        Vec3d east = StaticRopeRules.plantedCoreDirection(Direction.EAST);
        Vec3d top = StaticRopeEntity.coreEnd(world, anchor, east, source);
        requireNear(top, anchor.add(1.0, 0.0, 0.0), "an open core grows one full block");
        double length = StaticRopeEntity.ropeLengthBelow(world, top, source);
        requireNear(length, 4.0 + StaticRopeRules.FACE_LIFT, "the rope hangs down to the floor");

        context.setBlockState(new BlockPos(2, 5, 1), Blocks.STONE);
        Vec3d blocked = StaticRopeEntity.coreEnd(world, anchor, east, source);
        double wallX = context.getAbsolute(new Vec3d(2.0, 0.0, 0.0)).x;
        if (blocked.x >= wallX || blocked.x <= anchor.x) {
            throw new GameTestException("a wall must stop the core between the anchor and the wall, got " + blocked);
        }
        context.complete();
    }

    /**
     * A deployer thrown at a wall deploys there: its core grows out of the wall along the face's normal and the rope
     * hangs from the core's end to the floor. A broken rope leaves the world.
     * 投向墙面的放置器在墙上放置：钢芯沿墙面法线伸出，绳索从钢芯末端垂到地面。损坏的绳索会离开世界。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 60)
    public void aThrownDeployerHangsItsRopeFromTheWall(TestContext context) {
        ServerWorld world = context.getWorld();
        for (int x = 0; x < 6; x++) {
            context.setBlockState(new BlockPos(x, 0, 1), Blocks.STONE);
        }
        for (int y = 1; y <= 5; y++) {
            context.setBlockState(new BlockPos(5, y, 1), Blocks.STONE);
        }
        FakePlayer thrower = FakePlayer.get(world);
        StaticRopeEntity rope = StaticRopeEntity.thrown(world, thrower);
        // Aimed in structure coordinates, so a rotated test structure still throws at the wall.
        // 按结构坐标瞄准，测试结构即使被旋转也会投向墙面。
        Vec3d start = context.getAbsolute(new Vec3d(1.5, 3.0, 1.5));
        Vec3d toWall = context.getAbsolute(new Vec3d(5.0, 3.0, 1.5)).subtract(start).normalize();
        rope.refreshPositionAndAngles(start.x, start.y, start.z, 0.0F, 0.0F);
        rope.setVelocity(toWall.multiply(StaticRopeRules.THROW_SPEED));
        world.spawnEntity(rope);
        context.waitAndRun(10, () -> {
            if (!rope.isDeployed()) {
                throw new GameTestException("the deployer should have hit the wall, at " + rope.getPos());
            }
            Vec3d face = context.getAbsolute(new Vec3d(5.0, 0.0, 1.5));
            Vec3d out = context.getAbsolute(new Vec3d(4.0, 0.0, 1.5)).subtract(face);
            Vec3d anchor = rope.getAnchor();
            Vec3d top = rope.getRopeTop();
            requireNear(anchor.subtract(face).dotProduct(out), StaticRopeRules.FACE_LIFT, "the core goes into the wall face");
            requireNear(top.subtract(face).dotProduct(out), StaticRopeRules.FACE_LIFT + StaticRopeRules.CORE_LENGTH,
                    "the core grows one block out of the wall");
            double floor = context.getAbsolute(new Vec3d(0.0, 1.0, 0.0)).y;
            requireNear(rope.getRopeBottomY(), floor, "the rope reaches the floor");
            rope.breakApart();
            if (!rope.isRemoved()) {
                throw new GameTestException("a broken rope must leave the world");
            }
            context.complete();
        });
    }

    /**
     * Pure climbing rules: reach, hanging still, the climb ceiling, letting go at either end, the hanging spot and the
     * release distance.
     * 纯攀爬规则：够取范围、悬停、攀爬上限、两端自动松开、悬挂位置与松开距离。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void climbingRules(TestContext context) {
        Vec3d top = new Vec3d(0.5, 20.0, 0.5);
        if (!StaticRopeRules.canClipOn(new Vec3d(1.5, 5.0, 0.5), 1.8, top, 18.0)) {
            throw new GameTestException("a player one block from the axis, beside the rope, may clip on");
        }
        if (StaticRopeRules.canClipOn(new Vec3d(2.5, 5.0, 0.5), 1.8, top, 18.0)) {
            throw new GameTestException("a player two blocks from the axis is out of reach");
        }
        if (StaticRopeRules.canClipOn(new Vec3d(0.5, -1.0, 0.5), 1.8, top, 18.0)) {
            throw new GameTestException("a player well below the rope's end is out of reach");
        }
        requireNear(StaticRopeRules.verticalSpeed(false, false, 10.0, 20.0), 0.0, "no key: the player hangs");
        requireNear(StaticRopeRules.verticalSpeed(true, true, 10.0, 20.0), StaticRopeRules.ASCEND_SPEED,
                "jump wins over sneak");
        requireNear(StaticRopeRules.verticalSpeed(false, true, 10.0, 20.0), -StaticRopeRules.DESCEND_SPEED,
                "sneak descends");
        requireNear(StaticRopeRules.verticalSpeed(true, false, 18.8, 20.0), 0.2, "the climb stops at the ceiling");
        if (!StaticRopeRules.releasesAtTop(true, 19.0, 20.0) || StaticRopeRules.releasesAtTop(true, 15.0, 20.0)
                || StaticRopeRules.releasesAtTop(false, 19.0, 20.0)) {
            throw new GameTestException("jump still held at the climb ceiling lets go, and only there");
        }
        if (!StaticRopeRules.releasesAtBottom(false, true, true, 5.0, 2.0)
                || !StaticRopeRules.releasesAtBottom(false, true, false, 2.0, 2.0)
                || StaticRopeRules.releasesAtBottom(false, true, false, 5.0, 2.0)
                || StaticRopeRules.releasesAtBottom(true, true, true, 5.0, 2.0)) {
            throw new GameTestException("sneak still held on the ground or at the rope's end lets go, and only there");
        }
        double[] toLedge = StaticRopeRules.ledgeDirection(new Vec3d(4.85, 77.02, 1.5), new Vec3d(3.85, 77.02, 1.5));
        requireNear(toLedge[0], -1.0, "the push goes from the rope top toward the anchor");
        double[] ceiling = StaticRopeRules.ledgeDirection(new Vec3d(0.5, 9.0, 0.5), new Vec3d(0.5, 10.0, 0.5));
        requireNear(ceiling[0] * ceiling[0] + ceiling[1] * ceiling[1], 0.0, "a vertical core pushes straight up");
        double[] inward = StaticRopeRules.axisPull(1.5, 0.5, 0.5, 0.5);
        if (inward[0] >= 0.0 || Math.abs(inward[1]) > EPSILON) {
            throw new GameTestException("a player one block east of the axis is pulled west, got " + inward[0]);
        }
        double[] settled = StaticRopeRules.axisPull(0.5 + StaticRopeRules.HANG_OFFSET, 0.5, 0.5, 0.5);
        requireNear(settled[0], 0.0, "a player at the hanging spot stays beside the rope, not on it");
        if (!StaticRopeRules.hasDriftedOff(new Vec3d(4.0, 10.0, 0.5), 1.8, top, 18.0)) {
            throw new GameTestException("a player knocked 3.5 blocks off the axis is let go");
        }
        context.complete();
    }

    private static void requireNear(Vec3d actual, Vec3d expected, String what) {
        if (actual.squaredDistanceTo(expected) > EPSILON * EPSILON) {
            throw new GameTestException(what + ": expected " + expected + ", got " + actual);
        }
    }

    private static void requireNear(double actual, double expected, String what) {
        if (Math.abs(actual - expected) > EPSILON) {
            throw new GameTestException(what + ": expected " + expected + ", got " + actual);
        }
    }
}
