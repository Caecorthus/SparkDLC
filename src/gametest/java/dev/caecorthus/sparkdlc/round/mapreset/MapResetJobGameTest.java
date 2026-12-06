package dev.caecorthus.sparkdlc.round.mapreset;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Clearable;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The differential map reset on a real server: only play-area positions that differ from the reset template (and
 * template block entities, always) are rewritten; an identical play area succeeds without writing a block; a template
 * of nothing but barriers fails; a block entity arrives with its data and the old content is not dropped; a rewritten
 * block sends no shape update, so a hand-set neighbour keeps its state; a large unchanged area is scanned in a few
 * ticks. Every test is in the batch {@link #BATCH}, because a finished job discards every item entity of the world.
 * 在真实服务器上检查差异式地图重置：只重写与重置模板不同的游玩区域位置（模板中的方块实体则总是重写）；游玩区域与模板完全相同时
 * 不写任何方块并成功；模板只有屏障时失败；方块实体带着数据到达且旧内容不会掉落；被重写的方块不发送形状更新，因此手动设置的邻居
 * 保持其状态；大片未改动的区域在几个 tick 内扫描完。所有测试都在批次 {@link #BATCH} 中，因为完成的重置会清除世界里的全部掉落物。
 */
public final class MapResetJobGameTest implements FabricGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    private static final String BATCH = "sparkdlc_map_reset";
    // No shape updates: a state written by a test stays exactly as written. / 不发送形状更新：测试写入的状态保持原样。
    private static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final int TICK_CALL_LIMIT = 2000;
    private static final int LARGE_AREA_TICK_CALLS = 40;

    private static final BlockState AIR = Blocks.AIR.getDefaultState();
    private static final BlockState STONE = Blocks.STONE.getDefaultState();
    private static final BlockState PLANKS = Blocks.OAK_PLANKS.getDefaultState();
    private static final BlockState GLASS = Blocks.GLASS.getDefaultState();
    private static final BlockState DIRT = Blocks.DIRT.getDefaultState();
    private static final BlockState FENCE = Blocks.OAK_FENCE.getDefaultState();

    /** Stone floor with one plank, a fence, glass and planks in the middle layer, one glass on top; the rest is air. */
    private static final Pattern MIXED = (x, y, z) -> {
        if (y == 0) {
            return x == 1 && z == 1 ? PLANKS : STONE;
        }
        if (y == 1) {
            if (x == 0 && z == 0) {
                return FENCE;
            }
            if (x == 1 && z == 1) {
                return GLASS;
            }
            return x == 2 && z == 2 ? PLANKS : AIR;
        }
        return x == 1 && z == 1 ? GLASS : AIR;
    };

    // A finished job discards every item entity, so "none is left" alone would not notice a drop made on the way.
    // These count item entities that appear inside the watched box while a test drives its job.
    // 完成的重置会清除全部掉落物，仅检查"没有剩下"发现不了途中产生的掉落。这里统计测试驱动重置期间在被监视区域内出现的掉落物。
    private static Box itemWatch;
    private static int itemsSeen;

    static {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            Box watch = itemWatch;
            if (watch != null && entity instanceof ItemEntity && watch.contains(entity.getPos())) {
                itemsSeen++;
            }
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aDifferingPlayAreaBecomesTheTemplate(TestContext context) {
        ServerWorld world = context.getWorld();
        Area area = small(context);
        area.fill(MIXED, MIXED);
        // Stone becomes dirt, planks are removed, a block appears where the template has air.
        // 石头换成泥土，木板被移除，模板为空气的位置多出一个方块。
        area.set(area.play(0, 0, 0), DIRT);
        area.set(area.play(2, 1, 2), AIR);
        area.set(area.play(0, 2, 2), Blocks.COBBLESTONE.getDefaultState());
        BlockPos outside = context.getAbsolutePos(new BlockPos(7, 1, 7));
        BlockState gold = Blocks.GOLD_BLOCK.getDefaultState();
        area.set(outside, gold);

        MapResetJob job = area.job(1);
        run(job);

        expectDone(job);
        area.expectPlayAreaIsTheTemplate();
        area.expectTemplate(MIXED);
        expect(job.placed() == 3, "only the 3 changed positions are rewritten, placed() is " + job.placed());
        expect(world.getBlockState(outside) == gold,
                "a block outside both boxes is untouched, found " + world.getBlockState(outside));
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void anIdenticalPlayAreaSucceedsWithoutWritingBlocks(TestContext context) {
        ServerWorld world = context.getWorld();
        Area area = small(context);
        area.fill(MIXED, MIXED);

        MapResetJob job = area.job(1);
        run(job);

        expect(job.phase() == MapResetJob.Phase.DONE,
                "an identical play area is a success, found " + job.phase() + ": " + job.failure());
        expect(job.placed() == 0, "nothing is rewritten, placed() is " + job.placed());
        expect(job.failure() == null, "a success has no failure text, found " + job.failure());
        BlockPos probe = job.probe();
        expect(probe != null, "the template has a block that is not a barrier, so there is a probe");
        expect(area.source().contains(probe) && !world.getBlockState(probe).isOf(Blocks.BARRIER)
                        && world.getBlockEntity(probe) == null,
                "the probe is a template block that is neither a barrier nor a block entity, found " + probe);
        area.expectPlayAreaIsTheTemplate();
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aTemplateOfOnlyBarriersFails(TestContext context) {
        Area area = small(context);
        BlockState barrier = Blocks.BARRIER.getDefaultState();
        area.fill((x, y, z) -> barrier, (x, y, z) -> STONE);

        MapResetJob job = area.job(1);
        run(job);

        expect(job.phase() == MapResetJob.Phase.FAILED, "a template of only barriers fails, found " + job.phase());
        expect(job.failure() != null, "a failed reset says why");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aTemplateBlockEntityIsAlwaysCopiedWithItsData(TestContext context) {
        ServerWorld world = context.getWorld();
        Area area = small(context);
        BlockPos templateBarrel = area.template(1, 0, 1);
        BlockPos playBarrel = area.play(1, 0, 1);
        try {
            area.fill((x, y, z) -> AIR, (x, y, z) -> AIR);
            // Same block state on both sides: only the block entity makes this position part of the copy.
            // 两侧方块状态相同：只有方块实体让这个位置进入复制。
            area.set(templateBarrel, Blocks.BARREL.getDefaultState());
            area.set(playBarrel, Blocks.BARREL.getDefaultState());
            BarrelBlockEntity source = barrel(world, templateBarrel);
            source.setStack(0, new ItemStack(Items.DIAMOND, 3));
            source.markDirty();
            BarrelBlockEntity old = barrel(world, playBarrel);
            old.setStack(5, new ItemStack(Items.DIRT));
            old.markDirty();

            BlockPos origin = context.getAbsolutePos(BlockPos.ORIGIN);
            Box structure = new Box(origin.getX(), origin.getY(), origin.getZ(),
                    origin.getX() + 8.0, origin.getY() + 8.0, origin.getZ() + 8.0);
            MapResetJob job = area.job(1);
            itemsSeen = 0;
            itemWatch = structure;
            try {
                run(job);
            } finally {
                itemWatch = null;
            }

            expectDone(job);
            BarrelBlockEntity copy = barrel(world, playBarrel);
            for (int slot = 0; slot < copy.size(); slot++) {
                ItemStack stack = copy.getStack(slot);
                if (slot == 0) {
                    expect(stack.isOf(Items.DIAMOND) && stack.getCount() == 3,
                            "slot 0 of the play-area barrel holds the template's 3 diamonds, found " + stack);
                } else {
                    expect(stack.isEmpty(),
                            "slot " + slot + " of the play-area barrel is empty like the template's, found " + stack);
                }
            }
            ItemStack kept = barrel(world, templateBarrel).getStack(0);
            expect(kept.isOf(Items.DIAMOND) && kept.getCount() == 3,
                    "the template barrel keeps its content, found " + kept);
            expect(itemsSeen == 0,
                    "the old content is not dropped, " + itemsSeen + " item entities appeared during the reset");
            List<ItemEntity> lying = world.getEntitiesByClass(ItemEntity.class, structure, item -> true);
            expect(lying.isEmpty(), "no item lies in the structure after the reset, found " + lying);
        } finally {
            // Emptied so that clearing the structure later drops nothing. / 清空内容，之后清理结构时不会掉落任何物品。
            Clearable.clear(world.getBlockEntity(templateBarrel));
            Clearable.clear(world.getBlockEntity(playBarrel));
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aHandSetNeighbourStateSurvivesTheReset(TestContext context) {
        ServerWorld world = context.getWorld();
        Area area = small(context);
        // A fence connected to the east with air to its east: any shape update would disconnect it.
        // 向东连接、东侧却是空气的栅栏：任何形状更新都会让它断开。
        BlockState connected = FENCE.with(Properties.EAST, true);
        Pattern pattern = (x, y, z) -> {
            if (y == 0) {
                return STONE;
            }
            return x == 0 && y == 1 && z == 1 ? connected : AIR;
        };
        area.fill(pattern, pattern);
        BlockPos fence = area.play(0, 1, 1);
        BlockPos east = area.play(1, 1, 1);
        area.set(east, STONE);
        expect(world.getBlockState(fence) == connected && world.getBlockState(area.template(0, 1, 1)) == connected,
                "setup: both fences keep the hand-set state");

        MapResetJob job = area.job(1);
        run(job);

        expectDone(job);
        expect(world.getBlockState(east).isAir(), "the changed block is air again, found " + world.getBlockState(east));
        expect(world.getBlockState(fence) == connected,
                "the untouched fence next to it keeps its hand-set state, found " + world.getBlockState(fence));
        expect(job.placed() == 1, "only the changed position is rewritten, placed() is " + job.placed());
        area.expectPlayAreaIsTheTemplate();
        context.complete();
    }

    /**
     * Performance guard. The area is far from every test structure and the play area is shifted by an offset that is
     * not a multiple of 16 on any axis, so template and play-area chunk sections do not line up.
     * 性能守卫。区域远离所有测试结构；游玩区域的偏移在各轴上都不是 16 的倍数，因此模板与游玩区域的区块分段互不对齐。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aLargeUnchangedAreaIsScannedInAFewTicks(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos base = context.getAbsolutePos(BlockPos.ORIGIN);
        BlockPos min = new BlockPos((base.getX() & ~15) + 4096, 100, base.getZ() & ~15);
        Area area = new Area(world, min, 48, 24, 48, new BlockPos(5, 3, 59));
        // Stone on every third position under an air layer, so every section holds both. / 空气层之下每三个位置一块石头，各分段都是混合的。
        Pattern pattern = (x, y, z) -> y < 23 && (x + y + z) % 3 == 0 ? STONE : AIR;
        int[][] changed = {{0, 0, 0}, {47, 23, 47}, {15, 11, 16}, {16, 12, 15}, {31, 7, 40}};
        List<ChunkPos> forced = new ArrayList<>();
        try {
            for (ChunkPos chunk : area.chunks(16)) {
                if (world.setChunkForced(chunk.x, chunk.z, true)) {
                    forced.add(chunk);
                }
                world.getChunk(chunk.x, chunk.z);
            }
            area.fill(pattern, pattern);
            for (int[] local : changed) {
                BlockState expected = pattern.at(local[0], local[1], local[2]);
                area.set(area.play(local[0], local[1], local[2]), expected.isAir() ? DIRT : AIR);
            }

            MapResetJob job = area.job(16);
            long start = System.nanoTime();
            int tickCalls = run(job);
            long millis = (System.nanoTime() - start) / 1_000_000L;
            LOGGER.info("MapResetJobGameTest: {} template blocks with {} changed took {} tick() calls and {} ms",
                    48 * 24 * 48, changed.length, tickCalls, millis);

            expectDone(job);
            expect(job.placed() == changed.length,
                    "only the " + changed.length + " changed positions are rewritten, placed() is " + job.placed());
            for (int[] local : changed) {
                BlockPos pos = area.play(local[0], local[1], local[2]);
                expect(world.getBlockState(pos) == pattern.at(local[0], local[1], local[2]),
                        "the changed position " + pos + " is restored, found " + world.getBlockState(pos));
            }
            area.expectPlayAreaIsTheTemplate();
            expect(tickCalls <= LARGE_AREA_TICK_CALLS, "a mostly unchanged area takes at most " + LARGE_AREA_TICK_CALLS
                    + " tick() calls, took " + tickCalls + " (" + millis + " ms)");
        } finally {
            area.fill((x, y, z) -> AIR, (x, y, z) -> AIR);
            for (ChunkPos chunk : forced) {
                world.setChunkForced(chunk.x, chunk.z, false);
            }
        }
        context.complete();
    }

    /**
     * The 3x3x3 template at relative (0,1,0) and its play area 4 blocks to the east, both inside the test structure.
     * Positions are absolute; the structure is not rotated.
     * 位于相对坐标 (0,1,0) 的 3x3x3 模板及其东侧 4 格处的游玩区域，都在测试结构内。位置为绝对坐标；结构未旋转。
     */
    private static Area small(TestContext context) {
        BlockPos min = context.getAbsolutePos(new BlockPos(0, 1, 0));
        return new Area(context.getWorld(), min, 3, 3, 3, new BlockPos(4, 0, 0));
    }

    /** Drives the job to its end and returns the number of {@code tick()} calls. / 驱动重置直到结束，返回 {@code tick()} 的调用次数。 */
    private static int run(MapResetJob job) {
        int tickCalls = 0;
        while (tickCalls < TICK_CALL_LIMIT && !job.isFinished()) {
            job.tick();
            tickCalls++;
        }
        expect(job.isFinished(),
                "the reset did not finish within " + TICK_CALL_LIMIT + " tick() calls, phase " + job.phase());
        return tickCalls;
    }

    private static void expectDone(MapResetJob job) {
        expect(job.phase() == MapResetJob.Phase.DONE,
                "the reset ends DONE, found " + job.phase() + ": " + job.failure());
    }

    private static BarrelBlockEntity barrel(ServerWorld world, BlockPos pos) {
        if (world.getBlockEntity(pos) instanceof BarrelBlockEntity barrel) {
            return barrel;
        }
        throw new GameTestException("no barrel block entity at " + pos + ", found " + world.getBlockState(pos));
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new GameTestException(message);
        }
    }

    /** A block state for each local position of a box. / 盒内每个局部位置对应的方块状态。 */
    @FunctionalInterface
    private interface Pattern {
        BlockState at(int x, int y, int z);
    }

    /**
     * A template box ({@code min} and a size) and the play area it is copied onto ({@code offset} away).
     * 一个模板盒（{@code min} 与尺寸）以及它被复制到的游玩区域（相距 {@code offset}）。
     */
    private record Area(ServerWorld world, BlockPos min, int sizeX, int sizeY, int sizeZ, BlockPos offset) {
        BlockBox source() {
            return new BlockBox(min.getX(), min.getY(), min.getZ(),
                    min.getX() + sizeX - 1, min.getY() + sizeY - 1, min.getZ() + sizeZ - 1);
        }

        BlockPos template(int x, int y, int z) {
            return min.add(x, y, z);
        }

        BlockPos play(int x, int y, int z) {
            return template(x, y, z).add(offset);
        }

        void set(BlockPos pos, BlockState state) {
            world.setBlockState(pos, state, FLAGS);
        }

        void fill(Pattern templateBlocks, Pattern playBlocks) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    for (int x = 0; x < sizeX; x++) {
                        set(template(x, y, z), templateBlocks.at(x, y, z));
                        set(play(x, y, z), playBlocks.at(x, y, z));
                    }
                }
            }
        }

        /** Chunks under both boxes and a margin of blocks around them. / 两个盒子及其周围一圈方块所覆盖的区块。 */
        List<ChunkPos> chunks(int margin) {
            Set<ChunkPos> chunks = new LinkedHashSet<>();
            BlockBox source = source();
            for (int side = 0; side < 2; side++) {
                int minX = source.getMinX() + (side == 0 ? 0 : offset.getX()) - margin;
                int minZ = source.getMinZ() + (side == 0 ? 0 : offset.getZ()) - margin;
                int maxX = source.getMaxX() + (side == 0 ? 0 : offset.getX()) + margin;
                int maxZ = source.getMaxZ() + (side == 0 ? 0 : offset.getZ()) + margin;
                for (int x = minX >> 4; x <= maxX >> 4; x++) {
                    for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
                        chunks.add(new ChunkPos(x, z));
                    }
                }
            }
            return List.copyOf(chunks);
        }

        MapResetJob job(int chunkMargin) {
            BlockBox source = source();
            // Corners like the map's reset template area: flooring them gives the source box.
            // 角点与地图的重置模板区域一致：向下取整即得到源盒。
            Box template = new Box(source.getMinX(), source.getMinY(), source.getMinZ(),
                    source.getMaxX(), source.getMaxY(), source.getMaxZ());
            return new MapResetJob(world, source, offset, chunks(chunkMargin), template, offset);
        }

        void expectPlayAreaIsTheTemplate() {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    for (int x = 0; x < sizeX; x++) {
                        BlockState wanted = world.getBlockState(template(x, y, z));
                        BlockState found = world.getBlockState(play(x, y, z));
                        expect(found == wanted, "the play area equals the template: " + play(x, y, z) + " is " + found
                                + ", the template has " + wanted);
                    }
                }
            }
        }

        void expectTemplate(Pattern pattern) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    for (int x = 0; x < sizeX; x++) {
                        BlockState found = world.getBlockState(template(x, y, z));
                        expect(found == pattern.at(x, y, z),
                                "the template is not changed: " + template(x, y, z) + " is " + found);
                    }
                }
            }
        }
    }
}
