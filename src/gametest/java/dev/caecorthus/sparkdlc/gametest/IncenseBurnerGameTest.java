package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.block.IncenseBurnerBlock;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.UUID;

/**
 * The incense burner on a real server: whoever holds the item places it, its front turns to the placer, and its shape
 * turns with it, so the long side always lies along the handles.
 * 在真实服务器上检查香炉：任何持有物品的人都能放下它，正面朝向放置者，碰撞箱随之转动，长边始终沿着把手方向。
 */
public final class IncenseBurnerGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void itFacesWhoeverPlacesItAndItsShapeTurnsAlong(TestContext context) {
        ServerWorld world = context.getWorld();
        FakePlayer placer = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "incense-placer"));
        placer.changeGameMode(GameMode.SURVIVAL);
        BlockPos seenFromSouth = new BlockPos(1, 1, 1);
        BlockPos seenFromEast = new BlockPos(4, 1, 1);

        // Yaw 180 looks north, yaw 90 looks west: the front comes back at the placer.
        // 偏航 180 面朝北，偏航 90 面朝西：正面转回来对着放置者。
        BlockState facingSouth = place(context, placer, seenFromSouth, 180.0F);
        BlockState facingEast = place(context, placer, seenFromEast, 90.0F);
        check(facingSouth.get(IncenseBurnerBlock.FACING) == Direction.SOUTH, "placed looking north: " + facingSouth);
        check(facingEast.get(IncenseBurnerBlock.FACING) == Direction.EAST, "placed looking west: " + facingEast);

        Box alongX = facingSouth.getCollisionShape(world, context.getAbsolutePos(seenFromSouth)).getBoundingBox();
        Box alongZ = facingEast.getCollisionShape(world, context.getAbsolutePos(seenFromEast)).getBoundingBox();
        check(alongX.getLengthX() == 1.0 && alongX.getLengthZ() < 1.0, "facing south, handles along x: " + alongX);
        check(alongZ.getLengthZ() == 1.0 && alongZ.getLengthX() < 1.0, "facing east, handles along z: " + alongZ);
        context.complete();
    }

    /** Places one burner on the floor below {@code target}. / 在 {@code target} 下方的地面上放下一个香炉。 */
    private static BlockState place(TestContext context, FakePlayer placer, BlockPos target, float yaw) {
        context.setBlockState(target.down(), Blocks.STONE);
        BlockPos floor = context.getAbsolutePos(target.down());
        Vec3d stand = context.getAbsolute(new Vec3d(target.getX() + 0.5, target.getY(), target.getZ() + 3.5));
        placer.refreshPositionAndAngles(stand.x, stand.y, stand.z, yaw, 30.0F);
        placer.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcBlocks.incenseBurner()));
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(floor).add(0.0, 0.5, 0.0), Direction.UP, floor, false);
        placer.getMainHandStack().useOnBlock(new ItemUsageContext(placer, Hand.MAIN_HAND, hit));
        BlockState placed = context.getBlockState(target);
        check(placed.isOf(SparkDlcBlocks.incenseBurner()), "no incense burner was placed: " + placed);
        return placed;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }
}
