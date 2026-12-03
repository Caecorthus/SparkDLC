package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.index.WatheProperties;
import java.util.LinkedHashMap;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

/**
 * The carriage outage darkens only the Charon's own interior and the shared lamp ledger restores the exact lamp state
 * once the 3 s lease runs out, on the server's own ticks.
 * 车厢熄灯只熄灭卡戎所在的内部空间，3 秒租约到期后由共享灯具账本按服务器自身的刻恢复灯具的原状态。
 */
public final class FerrymanCarriageGameTest implements FabricGameTest {
    // Its own batch: the lease runs on the shared world clock and lamp ledger for 60 ticks, which tests of the default
    // batch disturb while running beside it (they jump the clock or pass round boundaries that restore every lamp).
    // 单独成批：租约在 60 刻内依赖共享的世界时钟与灯具账本，默认批次中同时运行的测试会扰动它们（跳动时钟或经过回合边界而恢复所有灯具）。
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ferryman_carriage_outage",
            tickLimit = FerrymanCarriageLights.OUTAGE_TICKS + 60)
    public void blackoutRestoresOnlyLightsInTheCurrentInterior(TestContext test) {
        var world = test.getWorld();
        var origin = test.getAbsolutePos(new BlockPos(1, 32, 1));
        var saved = new LinkedHashMap<BlockPos, BlockState>();
        Runnable restoreArea = () -> saved.forEach((pos, state) -> world.setBlockState(pos, state, Block.NOTIFY_LISTENERS));
        var here = origin.up();
        var nextCarriage = here.east(2);
        var lit = WatheBlocks.WALL_LAMP.getDefaultState().with(Properties.LIT, true)
                .with(WatheProperties.ACTIVE, true);
        try {
            for (var cell : BlockPos.iterate(origin.add(-1, -1, -1), origin.add(3, 2, 1))) {
                BlockPos pos = cell.toImmutable();
                saved.put(pos, world.getBlockState(pos));
                boolean wall = pos.getX() != origin.getX() && pos.getX() != origin.getX() + 2;
                boolean interior = !wall && pos.getZ() == origin.getZ()
                        && pos.getY() >= origin.getY() && pos.getY() < origin.getY() + 2;
                world.setBlockState(pos, (interior ? Blocks.AIR : Blocks.STONE).getDefaultState(), Block.NOTIFY_LISTENERS);
            }
            world.setBlockState(here, lit, Block.NOTIFY_LISTENERS);
            world.setBlockState(nextCarriage, lit, Block.NOTIFY_LISTENERS);
            FerrymanCarriageLights.start(world, origin);
            test.assertFalse(world.getBlockState(here).get(Properties.LIT), "current carriage lamp goes out");
            test.assertTrue(world.getBlockState(nextCarriage).get(Properties.LIT), "adjacent carriage stays lit");
        } catch (RuntimeException failure) {
            restoreArea.run();
            throw failure;
        }
        test.runAtTick(FerrymanCarriageLights.OUTAGE_TICKS - 20, () -> {
            try {
                test.assertFalse(world.getBlockState(here).get(Properties.LIT), "lamp stays off before three seconds");
            } catch (RuntimeException failure) {
                restoreArea.run();
                throw failure;
            }
        });
        test.runAtTick(FerrymanCarriageLights.OUTAGE_TICKS + 20, () -> {
            try {
                test.assertEquals(lit, world.getBlockState(here), "lamp's original state is restored");
            } finally {
                restoreArea.run();
            }
            test.complete();
        });
    }
}
