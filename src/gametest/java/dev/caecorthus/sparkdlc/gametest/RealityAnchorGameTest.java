package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.entity.RealityAnchorEntity;
import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LightBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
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
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The placed reality stabilization anchor on a real server: it places no light block and clears the one an older
 * anchor left without costing the map a block, a shot (straight or along a bullet's polyline) or a blast breaks only
 * what it really reaches, a punch needs a clear line, and an anchor of a match that is not running leaves by itself.
 * 在真实服务器上检查已放置的现实稳定锚：它不放置光源方块，并收回旧锚留下的光源且绝不让地图损失方块；射击（直线或沿子弹折线）
 * 与爆炸只打掉真正够得到的锚；一拳需要畅通的视线；所属对局不在进行中的锚会自行消失。
 */
public final class RealityAnchorGameTest implements FabricGameTest {
    private static final BlockState LIGHT = Blocks.LIGHT.getDefaultState();
    /** The exact light block anchors placed before 2026-12-04. / 2026-12-04 之前的锚放下的确切光源方块。 */
    private static final BlockState OLD_ANCHOR_LIGHT = LIGHT.with(LightBlock.LEVEL_15, 15)
            .with(LightBlock.WATERLOGGED, false);

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 220)
    public void placementKeepsTheItemAndExpiresBeforeTheCooldown(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos floor = new BlockPos(2, 1, 2);
        context.setBlockState(floor, Blocks.STONE);
        BlockPos pos = context.getAbsolutePos(floor);
        FakePlayer holder = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "anchor-holder"));
        holder.changeGameMode(GameMode.SURVIVAL);
        holder.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.realityAnchor()));
        BlockHitResult hit = new BlockHitResult(Vec3d.ofBottomCenter(pos.up()), Direction.UP, pos, false);
        ItemUsageContext use = new ItemUsageContext(holder, Hand.MAIN_HAND, hit);
        if (!holder.getMainHandStack().useOnBlock(use).isAccepted()
                || !holder.getMainHandStack().isOf(SparkDlcItems.realityAnchor())
                || ExactItemCooldowns.remainingTicks(holder, SparkDlcItems.realityAnchor()) != 30 * 20) {
            throw new GameTestException("placement must keep the item and start a 30 s cooldown");
        }
        if (holder.getMainHandStack().useOnBlock(use).isAccepted()) {
            throw new GameTestException("the holder must not place another anchor while cooling down");
        }
        List<RealityAnchorEntity> placed = world.getEntitiesByClass(RealityAnchorEntity.class,
                new Box(pos.up()), anchor -> !anchor.isRemoved());
        if (placed.size() != 1) {
            throw new GameTestException("the two clicks must place exactly one anchor");
        }
        RealityAnchorEntity anchor = placed.getFirst();
        context.waitAndRun(10 * 20 - 1, () -> {
            if (anchor.isRemoved()) {
                throw new GameTestException("the undamaged anchor must last the full 10 s");
            }
        });
        context.waitAndRun(10 * 20, () -> {
            if (!anchor.isRemoved()) {
                throw new GameTestException("the anchor must expire after 10 s");
            }
            context.complete();
        });
    }

    /**
     * The anchor glows by itself and places no light block (owner 2026-12-04). An anchor saved before that with a
     * light block of its own takes it away on its first tick without disturbing an unsupported block next to it, and
     * leaves a block that is no longer its exact light (the map's own light block) alone.
     * 锚自身发光，不放置光源方块（所有者 2026-12-04）。此前带着自己光源方块保存的锚会在第一刻把它收回，且不惊动旁边无支撑的
     * 方块；不再是它那个确切光源的方块（地图自己的光源方块）保持不变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAnchorPlacesNoLightAndClearsAnOldOne(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos fresh = new BlockPos(1, 1, 1);
        BlockPos oldLight = new BlockPos(3, 1, 3);
        BlockPos floatingTorch = oldLight.up();
        // A torch whose support is taken away without updates, as a map maker's floating decoration.
        // 在不触发更新的情况下抽走支撑的火把，相当于地图作者的悬空装饰。
        context.setBlockState(oldLight, Blocks.STONE);
        context.setBlockState(floatingTorch, Blocks.TORCH);
        world.setBlockState(context.getAbsolutePos(oldLight), OLD_ANCHOR_LIGHT,
                Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        BlockPos mapLight = new BlockPos(5, 1, 5);
        context.setBlockState(mapLight, LIGHT.with(LightBlock.LEVEL_15, 7));

        spawn(context, new Vec3d(1.5, 1.0, 1.5), null);
        spawnSaved(context, new Vec3d(3.5, 1.0, 3.5), context.getAbsolutePos(oldLight));
        spawnSaved(context, new Vec3d(5.5, 1.0, 5.5), context.getAbsolutePos(mapLight));

        context.runAtTick(3, () -> {
            require(context, fresh, Blocks.AIR, "a new anchor places no light block");
            require(context, fresh.up(), Blocks.AIR, "a new anchor places no light block above it either");
            require(context, oldLight, Blocks.AIR, "an old anchor takes its saved light block away");
            require(context, floatingTorch, Blocks.TORCH, "removing the old light must not update its neighbours");
            require(context, mapLight, Blocks.LIGHT, "a block that is not the anchor's exact light stays");
        });
        context.runAtTick(30, () -> {
            require(context, fresh, Blocks.AIR, "no light appears later either");
            require(context, oldLight, Blocks.AIR, "the old light does not come back");
            context.complete();
        });
    }

    /**
     * A ray breaks the nearest anchor in front of the first block and nothing behind it; a blast breaks an anchor it
     * can see and spares one behind a wall; a punch needs a clear line to the anchor.
     * 射线打掉第一个方块之前最近的锚，不影响其后的任何东西；爆炸打掉它看得见的锚，放过墙后的锚；一拳需要到锚的畅通视线。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHitBreaksOnlyWhatItReaches(TestContext context) {
        ServerWorld world = context.getWorld();
        for (int y = 1; y <= 3; y++) {
            for (int z = 0; z <= 3; z++) {
                context.setBlockState(new BlockPos(4, y, z), Blocks.STONE);
            }
        }
        RealityAnchorEntity near = spawn(context, new Vec3d(2.5, 1.0, 1.5), null);
        RealityAnchorEntity far = spawn(context, new Vec3d(3.5, 1.0, 1.5), null);
        RealityAnchorEntity behindWall = spawn(context, new Vec3d(5.5, 1.0, 1.5), null);
        context.runAtTick(3, () -> {
            Vec3d from = context.getAbsolute(new Vec3d(0.5, 1.25, 1.5));
            Vec3d to = context.getAbsolute(new Vec3d(7.5, 1.25, 1.5));
            if (!RealityAnchorHits.destroyAlongRay(world, null, from, to) || !near.isRemoved() || far.isRemoved()) {
                throw new GameTestException("the first shot must break the nearest anchor and only that one");
            }
            if (!RealityAnchorHits.destroyAlongRay(world, null, from, to) || !far.isRemoved()) {
                throw new GameTestException("the second shot must break the next anchor in front of the wall");
            }
            if (RealityAnchorHits.destroyAlongRay(world, null, from, to) || behindWall.isRemoved()) {
                throw new GameTestException("a shot must not break an anchor behind a wall");
            }
            // A bullet's polyline (the AXMC's) breaks the first anchor it enters, on any segment, and none past its
            // end. / 子弹折线（AXMC）打掉它最先进入的锚（任一段上），不影响终点之后的锚。
            RealityAnchorEntity onBend = spawn(context, new Vec3d(1.5, 1.0, 3.5), null);
            RealityAnchorEntity pastEnd = spawn(context, new Vec3d(3.5, 1.0, 3.5), null);
            List<Vec3d> bent = List.of(context.getAbsolute(new Vec3d(0.5, 1.25, 0.5)),
                    context.getAbsolute(new Vec3d(1.5, 1.25, 0.5)),
                    context.getAbsolute(new Vec3d(1.5, 1.25, 3.5)),
                    context.getAbsolute(new Vec3d(2.5, 1.25, 3.5)));
            if (!RealityAnchorHits.destroyAlongPath(world, bent) || !onBend.isRemoved() || pastEnd.isRemoved()) {
                throw new GameTestException("a bullet path must break the anchor on its second segment only");
            }
            if (RealityAnchorHits.destroyAlongPath(world, bent) || pastEnd.isRemoved()) {
                throw new GameTestException("a bullet path must not break an anchor past where the bullet stopped");
            }
            pastEnd.discard();
            FakePlayer puncher = FakePlayer.get(world);
            Vec3d outside = context.getAbsolute(new Vec3d(2.5, 1.0, 1.5));
            puncher.setPosition(outside.x, outside.y, outside.z);
            if (RealityAnchorHits.onMelee(puncher, behindWall) || behindWall.isRemoved()) {
                throw new GameTestException("a punch through a wall must not break an anchor");
            }
            if (RealityAnchorHits.onBlast(world, context.getAbsolute(new Vec3d(3.5, 1.5, 1.5)), 3.0, null) != 0
                    || behindWall.isRemoved()) {
                throw new GameTestException("a blast must not break an anchor behind a wall");
            }
            Vec3d inside = context.getAbsolute(new Vec3d(6.5, 1.0, 1.5));
            puncher.setPosition(inside.x, inside.y, inside.z);
            RealityAnchorEntity second = spawn(context, new Vec3d(6.5, 1.0, 2.5), null);
            if (!RealityAnchorHits.onMelee(puncher, behindWall) || !behindWall.isRemoved()) {
                throw new GameTestException("a punch with a clear line must break the anchor");
            }
            if (RealityAnchorHits.onBlast(world, context.getAbsolute(new Vec3d(6.5, 1.5, 1.5)), 3.0, null) != 1
                    || !second.isRemoved()) {
                throw new GameTestException("a blast must break an anchor it can see");
            }
            context.complete();
        });
    }

    /**
     * An anchor that carries the id of a match that is not the running one (here: no match runs) removes itself on
     * its first tick; one placed outside a match stays.
     * 带有非当前对局 id 的锚（这里没有对局在进行）会在第一刻自行移除；对局外放下的锚保留。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAnchorLeavesWithItsMatch(TestContext context) {
        if (RealityAnchorEntity.currentMatchId() != null) {
            throw new GameTestException("the game test server must not be running a match");
        }
        RealityAnchorEntity ofAnEndedMatch = spawn(context, new Vec3d(1.5, 1.0, 1.5), UUID.randomUUID());
        RealityAnchorEntity decoration = spawn(context, new Vec3d(4.5, 1.0, 4.5), null);
        context.runAtTick(25, () -> {
            if (!ofAnEndedMatch.isRemoved()) {
                throw new GameTestException("an anchor of a match that is over must remove itself");
            }
            if (decoration.isRemoved()) {
                throw new GameTestException("an anchor placed outside a match must stay");
            }
            decoration.discard();
            context.complete();
        });
    }

    private static RealityAnchorEntity spawn(TestContext context, Vec3d relative, @Nullable UUID matchId) {
        ServerWorld world = context.getWorld();
        RealityAnchorEntity anchor = SparkDlcEntities.realityAnchor().create(world);
        if (anchor == null) {
            throw new GameTestException("the reality anchor entity type could not be created");
        }
        Vec3d pos = context.getAbsolute(relative);
        anchor.setPosition(pos.x, pos.y, pos.z);
        anchor.bindToMatch(matchId);
        world.spawnEntity(anchor);
        return anchor;
    }

    /**
     * An anchor loaded from NBT written before 2026-12-04, with its {@code LightPos}. / 从 2026-12-04 之前写下、带
     * {@code LightPos} 的 NBT 载入的锚。
     */
    private static RealityAnchorEntity spawnSaved(TestContext context, Vec3d relative, BlockPos savedLight) {
        ServerWorld world = context.getWorld();
        RealityAnchorEntity template = SparkDlcEntities.realityAnchor().create(world);
        if (template == null) {
            throw new GameTestException("the reality anchor entity type could not be created");
        }
        Vec3d pos = context.getAbsolute(relative);
        template.setPosition(pos.x, pos.y, pos.z);
        NbtCompound nbt = template.writeNbt(new NbtCompound());
        nbt.put("LightPos", NbtHelper.fromBlockPos(savedLight));
        RealityAnchorEntity anchor = SparkDlcEntities.realityAnchor().create(world);
        if (anchor == null) {
            throw new GameTestException("the reality anchor entity type could not be created");
        }
        anchor.readNbt(nbt);
        world.spawnEntity(anchor);
        return anchor;
    }

    private static void require(TestContext context, BlockPos pos, Block expected, String rule) {
        BlockState state = context.getBlockState(pos);
        if (!state.isOf(expected)) {
            throw new GameTestException(rule + ": expected " + expected + " at " + pos + ", found " + state);
        }
    }
}
