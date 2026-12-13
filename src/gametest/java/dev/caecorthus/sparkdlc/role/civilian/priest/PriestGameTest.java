package dev.caecorthus.sparkdlc.role.civilian.priest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.BlackRavenDisguiseRules;
import dev.caecorthus.sparkdlc.round.clock.RoundClockHolds;
import dev.caecorthus.sparkdlc.round.end.RoundEndClaims;
import dev.caecorthus.sparkdlc.timestop.TimeStopService;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.civilian.godsmission.GodsMissionTrait;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheBlocks;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MovementType;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.RaycastContext;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Priest (神父) and the trait 神的使命: the trait's gate, the Time Keeper's conversion, the chant, the sequence's
 * phases, who may end the round when, the freeze, and movement. Every test runs inside one game-test
 * call, drives the sequence with explicit ticks and puts the world's round state back afterwards.
 * 神父与词条“神的使命”：词条门槛、计时员的转变、咏诵、流程各阶段、何时由谁结束对局、定身，以及移动。每个测试都在一次游戏
 * 测试调用内完成，用显式的 tick 驱动流程，结束后还原世界的对局状态。
 */
public final class PriestGameTest implements FabricGameTest {

    /** Hidden, unique, Time Keeper only, off with the Priest's toggle, 12 players. / 隐藏、唯一、仅计时员、随神父开关、12 人。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void traitGate(TestContext test) {
        try (Round round = new Round(test)) {
            Trait trait = TraitRegistry.get(TraitIds.GODS_MISSION);
            test.assertTrue(trait != null && trait.hiddenFromOwnerAtStart() && trait.uniquePerGame(), "registered, hidden and unique");
            test.assertTrue(GodsMissionTrait.canHold(timeKeeper(), round.game), "a Time Keeper may hold it");
            test.assertFalse(GodsMissionTrait.canHold(WatheRoles.CIVILIAN, round.game), "nobody else");
            test.assertFalse(GodsMissionTrait.canHold(SparkDlcRoles.priest(), round.game), "not the Priest itself");
            test.assertFalse(GodsMissionTrait.rollsWith(11), "not below twelve players");
            test.assertTrue(GodsMissionTrait.rollsWith(12), "from twelve players on");
            round.game.setRoleEnabled(SparkDlcRoles.priest(), false);
            test.assertFalse(GodsMissionTrait.canHold(timeKeeper(), round.game),
                    "the Priest switched off in the role list switches the trait off");
            test.assertTrue(BlackRavenDisguiseRules.DENYLIST.contains(PriestRules.ROLE_ID), "never a disguise");
        }
        test.complete();
    }

    /**
     * Only "the Time Keeper with the trait and exactly one other living civilian" converts; the conversion spends the
     * trait, changes the role, takes no item and starts the sequence.
     * 只有“持有词条的计时员与恰好一名其他存活平民”才会转变；转变消耗词条、改变身份、不拿走任何物品，并开始流程。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void conversionNeedsTheExactCensus(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity keeper = round.add("Keeper", timeKeeper());
            ServerPlayerEntity first = round.add("CivA", WatheRoles.CIVILIAN);
            ServerPlayerEntity second = round.add("CivB", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            keeper.getInventory().setStack(3, new ItemStack(SparkDlcItems.dyingWatch()));

            test.assertFalse(PriestConversion.tryConvert(round.world), "no trait, no Priest");
            SparkTraitsApi.restoreActiveTraitsForRuntime(keeper, List.of(TraitIds.GODS_MISSION), List.of());
            test.assertFalse(PriestConversion.tryConvert(round.world), "two other civilians are one too many");
            GameFunctions.killPlayer(second, true, null, GameConstants.DeathReasons.KNIFE, true);
            SparkTraitsApi.restoreActiveTraitsForRuntime(keeper, List.of(), List.of());
            test.assertFalse(PriestConversion.tryConvert(round.world), "the right census without the trait");
            SparkTraitsApi.restoreActiveTraitsForRuntime(keeper, List.of(TraitIds.GODS_MISSION), List.of());
            test.assertTrue(PriestConversion.findConvertibleTimeKeeper(round.world, round.game) == keeper,
                    "the Time Keeper and one civilian");

            test.assertTrue(PriestConversion.tryConvert(round.world), "converts");
            test.assertTrue(PriestRules.isPriest(round.game.getRole(keeper)), "the Time Keeper is the Priest");
            test.assertFalse(SparkTraitsApi.hasActiveTrait(keeper, TraitIds.GODS_MISSION), "the trait is spent");
            test.assertTrue(keeper.getInventory().getStack(3).isOf(SparkDlcItems.dyingWatch()),
                    "no item is taken from the living holder");
            test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.TRANSFORMED, "sequence began");
            test.assertTrue(PriestMobility.isMobile(keeper), "the Priest is mobile");
            test.assertFalse(PriestMobility.isMobile(first), "nobody else is");
            test.assertFalse(PriestConversion.tryConvert(round.world), "one sequence per round");

            GameFunctions.killPlayer(first, true, null, GameConstants.DeathReasons.KNIFE, true);
            test.assertFalse(PriestMobility.isMobile(first), "still nobody else");
        }
        test.complete();
    }

    /**
     * The chant in order, in any of the three languages; then 25 s, the acceleration with everyone held and the clock
     * driven to zero, the finale, and a PASSENGERS win that only the sequence gives.
     * 按顺序咏诵，三种语言均可；随后 25 秒、所有人被定住且时钟被推到零的加速、终章，以及只有流程才给出的乘客胜利。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theWholeSequence(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity priest = round.priestAndOneCivilian();
            ServerPlayerEntity civilian = round.players.get(1);
            ServerPlayerEntity killer = round.players.get(2);
            round.clock.setTime(6000);
            PriestComponent state = PriestComponent.KEY.get(priest);

            PriestHeavenService.submitLyric(civilian, PriestLyrics.ZH[0]);
            test.assertEquals(state.lyricIndex(), 0, "only the Priest chants");
            PriestHeavenService.submitLyric(priest, PriestLyrics.ZH[1]);
            test.assertEquals(state.lyricIndex(), 0, "a wrong line changes nothing");
            for (int line = 0; line < PriestLyrics.COUNT; line++) {
                String text = switch (line % 3) {
                    case 0 -> PriestLyrics.ZH[line];
                    case 1 -> "  " + PriestLyrics.EN[line].toUpperCase(java.util.Locale.ROOT) + " ";
                    default -> PriestLyrics.TW[line];
                };
                test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.TRANSFORMED,
                        "typing until the last line");
                PriestHeavenService.submitLyric(priest, text);
                test.assertEquals(state.lyricIndex(), line + 1, "line " + line + " accepted");
            }
            test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.CHANTING, "the chant began");
            test.assertFalse(RoundEndClaims.isOwned(round.world), "the round's end is not the sequence's yet");
            test.assertFalse(TimeStops.isHeld(civilian), "nobody is held while chanting");
            test.assertFalse(RoundClockHolds.holdsNaturalTick(round.world), "the clock still ticks");
            test.assertTrue(RoundEndClaims.vetoes(round.world, round.game, GameFunctions.WinStatus.KILLERS),
                    "a killer win is vetoed while the Priest lives");
            test.assertFalse(RoundEndClaims.vetoes(round.world, round.game, GameFunctions.WinStatus.PASSENGERS),
                    "a passenger win is not");
            test.assertFalse(RoundEndClaims.vetoes(round.world, round.game, GameFunctions.WinStatus.TIME),
                    "nor the clock running out");

            round.advance(PriestRules.CHANT_TICKS - 1);
            test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.CHANTING, "25 s, not less");
            round.clock.setTime(6000);
            round.advance(1);
            test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.ACCELERATING, "acceleration");
            test.assertTrue(RoundEndClaims.isOwned(round.world), "the sequence owns the round's end");
            test.assertTrue(RoundClockHolds.holdsNaturalTick(round.world), "the natural clock tick is held");
            test.assertTrue(TimeStops.isHeld(civilian) && TimeStops.isHeld(killer) && TimeStops.isHeld(priest),
                    "every living participant is held");
            test.assertTrue(PriestHeavenView.holdsStill(priest), "the view agrees");
            CheckWinCondition.WinResult blocked = CheckWinCondition.EVENT.invoker()
                    .checkWin(round.world, round.game, GameFunctions.WinStatus.KILLERS);
            test.assertTrue(blocked != null && blocked.status() == GameFunctions.WinStatus.NONE,
                    "nothing ends the round during the acceleration: " + blocked);
            GameFunctions.killPlayer(priest, true, null, GameConstants.DeathReasons.KNIFE, true);
            round.advance(1);
            test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.ACCELERATING,
                    "the Priest's death no longer stops it");

            int previous = round.clock.getTime();
            test.assertTrue(previous < 6000, "the clock already moved");
            round.advance(PriestRules.ACCEL_TICKS / 2 - 2);
            test.assertEquals(round.clock.getTime(), PriestRules.clockAt(6000, PriestRules.ACCEL_TICKS / 2 - 1),
                    "the clock follows the curve");
            test.assertTrue(round.clock.getTime() < previous, "and only goes down");
            round.advance(PriestRules.ACCEL_TICKS / 2 + 1);
            test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.FINALE, "the finale");
            test.assertEquals(round.clock.getTime(), 0, "the clock is zero");
            test.assertEquals(PriestHeavenService.currentState(round.world).accelElapsed(), PriestRules.ACCEL_TICKS,
                    "the packet keeps the full acceleration");

            round.clock.setTime(500);
            round.advance(PriestRules.FINALE_TICKS - 1);
            test.assertEquals(round.clock.getTime(), 0, "a clock write by anything else lasts one tick");
            CheckWinCondition.WinResult waiting = CheckWinCondition.EVENT.invoker()
                    .checkWin(round.world, round.game, GameFunctions.WinStatus.TIME);
            test.assertTrue(waiting != null && waiting.status() == GameFunctions.WinStatus.NONE,
                    "the zero clock does not end the round before the finale does: " + waiting);
            round.advance(1);
            CheckWinCondition.WinResult end = CheckWinCondition.EVENT.invoker()
                    .checkWin(round.world, round.game, GameFunctions.WinStatus.TIME);
            test.assertTrue(end != null && end.status() == GameFunctions.WinStatus.PASSENGERS,
                    "the passengers win: " + end);
            test.assertFalse(RoundEndClaims.vetoes(round.world, round.game, GameFunctions.WinStatus.PASSENGERS),
                    "and nothing vetoes it");
        }
        test.complete();
    }

    /**
     * Killing the Priest before the acceleration stops the sequence for good.
     * 在加速之前杀死神父会让流程永久中止。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void killingThePriestStopsIt(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity priest = round.priestAndOneCivilian();
            for (int line = 0; line < PriestLyrics.COUNT; line++) {
                PriestHeavenService.submitLyric(priest, PriestLyrics.EN[line]);
            }
            round.advance(100);
            test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.CHANTING, "chanting");

            GameFunctions.killPlayer(priest, true, null, GameConstants.DeathReasons.KNIFE, true);
            // Read after the kill: Wathe may add time on a death. / 在击杀之后读取：Wathe 可能在死亡时加时。
            int before = round.clock.getTime();
            test.assertFalse(PriestMobility.isMobile(priest), "a dead Priest is not mobile");
            test.assertFalse(RoundEndClaims.vetoes(round.world, round.game, GameFunctions.WinStatus.KILLERS),
                    "a dead Priest vetoes nothing, already in the tick of the kill");
            test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.IDLE, "the sequence is over");
            round.advance(PriestRules.CHANT_TICKS);
            test.assertTrue(PriestHeavenService.phase(round.world) == PriestHeavenPhase.IDLE, "and stays over");
            test.assertFalse(RoundEndClaims.isOwned(round.world), "nothing owns the round's end");
            test.assertEquals(round.clock.getTime(), before, "the sequence never touched the clock");
            test.assertFalse(PriestHeavenService.canStartSequence(round.world), "no second sequence this round");
        }
        test.complete();
    }

    /**
     * A result that would end the round at the very moment the census is met converts the Time Keeper instead.
     * 在恰好满足人数条件的那一刻本会结束对局的结果，改为让计时员转变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anEndingAtTheCensusConvertsInstead(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity keeper = round.add("Keeper", timeKeeper());
            round.add("Civ", WatheRoles.CIVILIAN);
            round.add("Killer", WatheRoles.KILLER);
            SparkTraitsApi.restoreActiveTraitsForRuntime(keeper, List.of(TraitIds.GODS_MISSION), List.of());

            test.assertFalse(RoundEndClaims.vetoes(round.world, round.game, GameFunctions.WinStatus.PASSENGERS),
                    "a passenger win ends the round as always");
            test.assertFalse(PriestRules.isPriest(round.game.getRole(keeper)), "and converts nobody");
            test.assertTrue(RoundEndClaims.vetoes(round.world, round.game, GameFunctions.WinStatus.NEUTRAL),
                    "another ending is vetoed");
            test.assertTrue(PriestRules.isPriest(round.game.getRole(keeper)), "by the conversion");
        }
        test.complete();
    }

    /** Speed ramp and clock. / 加速累计与时钟。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void speedRampAndClock(TestContext test) {
        test.assertTrue(PriestMobility.speedMultiplier(0, false) == 1.0F, "at rest: normal speed");
        test.assertTrue(PriestMobility.speedMultiplier(PriestMobility.SPEED_RAMP_TICKS / 2, false) == 3.0F,
                "half the ramp: 300 %");
        test.assertTrue(PriestMobility.speedMultiplier(PriestMobility.SPEED_RAMP_TICKS, false) == 5.0F,
                "the full ramp: 500 %");
        test.assertTrue(PriestMobility.speedMultiplier(10_000, false) == 5.0F, "never more");
        test.assertEquals(PriestMobility.nextSprintTicks(10, true), 11, "+1 per moving tick");
        test.assertEquals(PriestMobility.nextSprintTicks(10, false), 8, "-2 per idle tick");
        test.assertEquals(PriestMobility.nextSprintTicks(1, false), 0, "never below zero");
        test.assertEquals(PriestRules.clockAt(6000, 0), 6000, "the curve starts at the clock");
        test.assertEquals(PriestRules.clockAt(6000, PriestRules.ACCEL_TICKS), 0, "and ends at zero");
        test.complete();
    }

    /**
     * Owner 2026-12-12 ("计时员应该能在迪奥时停中移动（神父不行）"): the Time Keeper moves in Dio's time stop; converted inside
     * it, the Priest freezes at once, and the next Dio stop freezes it from the start.
     * 所有者 2026-12-12（“计时员应该能在迪奥时停中移动（神父不行）”）：计时员能在迪奥的时停中行动；在时停中转变后，神父立即冻结，
     * 下一次迪奥的时停从一开始就冻结它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTimeKeeperMovesInDiosStopButThePriestFreezes(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity keeper = round.add("Keeper", timeKeeper());
            ServerPlayerEntity civilian = round.add("Civ", WatheRoles.CIVILIAN);
            ServerPlayerEntity dio = round.add("Dio", SparkDlcRoles.dio());
            SparkTraitsApi.restoreActiveTraitsForRuntime(keeper, List.of(TraitIds.GODS_MISSION), List.of());
            try {
                test.assertTrue(TimeStops.start(dio, 100, Text.literal("test")), "Dio's time stop starts");
                test.assertFalse(TimeStops.isFrozen(keeper), "the Time Keeper moves in Dio's stop");
                test.assertTrue(TimeStops.isFrozen(civilian), "a civilian does not");
                test.assertTrue(PriestConversion.tryConvert(round.world), "the Time Keeper converts inside the stop");
                test.assertTrue(PriestRules.isPriest(round.game.getRole(keeper)), "the Time Keeper is the Priest");
                test.assertTrue(TimeStops.isFrozen(keeper), "the Priest freezes at once");
                TimeStopService.endOn(round.world.getServer());
                test.assertTrue(TimeStops.start(dio, 100, Text.literal("test")), "Dio's next time stop starts");
                test.assertTrue(TimeStops.isFrozen(keeper), "the Priest is frozen from the start");
            } finally {
                TimeStopService.endOn(round.world.getServer());
            }
        }
        test.complete();
    }

    /** A converted Priest and a civilian block each other's movement. / 转变后的神父和平民能互相挡住。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void playersBlockEachOtherAfterConversion(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity priest = round.priestAndOneCivilian();
            ServerPlayerEntity civilian = round.players.get(1);
            test.assertTrue(civilian.collidesWith(round.players.get(2)), "normal player collision is active");
            Vec3d start = priest.getPos();
            Vec3d run = civilian.getPos().subtract(start);
            priest.move(MovementType.SELF, run);
            test.assertTrue(Math.abs(priest.getBoundingBox().maxX - civilian.getBoundingBox().minX) < 1.0E-6,
                    "the civilian stops the Priest");
            priest.refreshPositionAndAngles(start.x, start.y, start.z, 0, 0);
            civilian.move(MovementType.SELF, run.negate());
            test.assertTrue(Math.abs(civilian.getBoundingBox().minX - priest.getBoundingBox().maxX) < 1.0E-6,
                    "the Priest stops the civilian");

            // Overlapping players also push each other apart. / 重叠时，两人也会互相推开。
            civilian.refreshPositionAndAngles(start.x + 0.3, start.y, start.z, 0, 0);
            priest.setVelocity(Vec3d.ZERO);
            civilian.setVelocity(Vec3d.ZERO);
            priest.tickMovement();
            test.assertTrue(priest.getVelocity().x < 0 && civilian.getVelocity().x > 0,
                    "the Priest and civilian push each other apart");
        }
        test.complete();
    }

    /** The server must reject a jump into stone. / 服务端应拒绝跳进石墙的移动包。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRisingMoveCannotEnterAWall(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity priest = round.priestAndOneCivilian();
            BlockPos floor = round.anchor.add(0, 4, 0);
            round.place(floor, Blocks.STONE.getDefaultState());
            BlockPos wall = floor.up().east();
            round.place(wall, Blocks.STONE.getDefaultState());
            Vec3d start = Vec3d.ofBottomCenter(floor.up());
            priest.refreshPositionAndAngles(start.x, start.y, start.z, 0, 0);
            move(priest, start.add(0.5, 0.45, 0.0));
            test.assertTrue(priest.getBoundingBox().maxX <= wall.getX() + 1.0E-6,
                    "the Priest must stay outside the wall: " + priest.getPos());
        }
        test.complete();
    }

    /** Cross a closed door at speed and stop at the wall behind it. / 高速穿过关着的门，在门后的墙前停下。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyDoorsLetThePriestThrough(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity priest = round.priestAndOneCivilian();
            ServerPlayerEntity civilian = round.players.get(1);
            BlockPos door = round.anchor.add(1, 5, 0);
            BlockPos wall = door.east(2);
            round.place(wall, Blocks.STONE.getDefaultState());
            round.place(wall.up(), Blocks.STONE.getDefaultState());
            Vec3d start = Vec3d.ofBottomCenter(door.west());
            Vec3d waiting = civilian.getPos();
            Vec3d run = new Vec3d(4.0, 0.0, 0.0);
            for (Block block : List.of(Blocks.OAK_DOOR, WatheBlocks.NAVY_STEEL_DOOR)) {
                BlockState closed = block.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.EAST)
                        .with(Properties.OPEN, false);
                round.place(door, closed.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
                round.place(door.up(), closed.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
                priest.refreshPositionAndAngles(start.x, start.y, start.z, 0, 0);
                Vec3d eye = priest.getEyePos();
                test.assertEquals(round.world.raycast(new RaycastContext(eye, eye.add(run),
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, priest)).getBlockPos(),
                        door.up(), "the closed door blocks the Priest's line of sight: " + block);
                priest.move(MovementType.SELF, run);
                test.assertTrue(Math.abs(priest.getBoundingBox().maxX - wall.getX()) < 1.0E-6,
                        "the Priest passes " + block + " and stops at the wall: " + priest.getPos());
                civilian.refreshPositionAndAngles(start.x, start.y, start.z, 0, 0);
                civilian.move(MovementType.SELF, run);
                test.assertTrue(civilian.getX() < door.getX() + 1, "the door stops a civilian: " + block);
                civilian.refreshPositionAndAngles(waiting.x, waiting.y, waiting.z, 0, 0);
            }
        }
        test.complete();
    }

    /** Trapdoors and fence gates keep their collision shapes. / 活板门与栅栏门保留碰撞。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void trapdoorsAndGatesStaySolid(TestContext test) {
        try (Round round = new Round(test)) {
            ServerPlayerEntity priest = round.priestAndOneCivilian();
            BlockPos pos = priest.getBlockPos().east();
            for (Block block : List.of(Blocks.OAK_TRAPDOOR, Blocks.OAK_FENCE_GATE)) {
                BlockState closed = block.getDefaultState().with(Properties.OPEN, false);
                test.assertFalse(closed.getCollisionShape(round.world, pos, ShapeContext.of(priest)).isEmpty(),
                        "the Priest still collides with " + block);
            }
        }
        test.complete();
    }

    private static void move(ServerPlayerEntity player, Vec3d to) {
        // Start the anti-cheat's last-tick position where the player stands, as the handler's tick does.
        // 让反作弊的上一刻位置从玩家所在处开始，与处理器每刻所做的相同。
        player.networkHandler.syncWithPlayerPosition();
        player.networkHandler.onPlayerMove(new PlayerMoveC2SPacket.PositionAndOnGround(to.x, to.y, to.z, false));
    }

    private static Role timeKeeper() {
        return WatheRoles.getRole(NoellesRoleIds.TIMEKEEPER);
    }

    /** Round state of one test, put back on close. / 单个测试的对局状态，关闭时还原。 */
    private static final class Round implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final GameTimeComponent clock;
        final MapVariablesWorldComponent map;
        final BlockPos anchor;
        final NbtCompound previousGame = new NbtCompound();
        final int previousTime;
        final Box previousPlayArea;
        final List<FakePlayer> players = new ArrayList<>();
        final List<BlockPos> placed = new ArrayList<>();

        Round(TestContext test) {
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            clock = GameTimeComponent.KEY.get(world);
            map = MapVariablesWorldComponent.KEY.get(world);
            anchor = test.getAbsolutePos(new BlockPos(1, 2, 1));
            game.writeToNbt(previousGame, world.getRegistryManager());
            previousTime = clock.getTime();
            previousPlayArea = map.getPlayArea();
            map.setPlayArea(new Box(anchor));
            PriestHeavenService.reset(world.getServer(), false);
            game.setRoleEnabled(SparkDlcRoles.priest(), true);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            clock.setTime(12000);
        }

        ServerPlayerEntity add(String name, Role role) {
            FakePlayer player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name));
            Vec3d at = Vec3d.ofBottomCenter(anchor.add(players.size() * 2, 0, 0));
            player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
            player.changeGameMode(GameMode.ADVENTURE);
            world.onPlayerConnected(player);
            online(world).put(player.getUuid(), player);
            playerList(world).add(player);
            players.add(player);
            game.addRole(player, role);
            return player;
        }

        /** Keeper (index 0) with the trait, one civilian (1), one killer (2); converted. / 已转变的三人局。 */
        ServerPlayerEntity priestAndOneCivilian() {
            ServerPlayerEntity keeper = add("Keeper", timeKeeper());
            add("Civ", WatheRoles.CIVILIAN);
            add("Killer", WatheRoles.KILLER);
            SparkTraitsApi.restoreActiveTraitsForRuntime(keeper, List.of(TraitIds.GODS_MISSION), List.of());
            if (!PriestConversion.tryConvert(world)) {
                throw new IllegalStateException("the fixture's Time Keeper did not convert");
            }
            return keeper;
        }

        /** Test blocks are taken away on close. / 关闭时移除测试方块。 */
        void place(BlockPos pos, BlockState state) {
            world.setBlockState(pos, state, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            placed.add(pos);
        }

        void advance(int ticks) {
            for (int i = 0; i < ticks; i++) {
                PriestHeavenService.tick(world);
            }
        }

        @Override
        public void close() {
            PriestHeavenService.reset(world.getServer(), false);
            Map<UUID, ServerPlayerEntity> online = online(world);
            List<ServerPlayerEntity> list = playerList(world);
            for (FakePlayer player : players) {
                SparkTraitsApi.restoreActiveTraitsForRuntime(player, List.of(), List.of());
                for (Entity entity : world.iterateEntities()) {
                    if (entity instanceof dev.doctor4t.wathe.entity.PlayerBodyEntity body
                            && player.getUuid().equals(body.getPlayerUuid())) {
                        body.discard();
                    }
                }
                online.remove(player.getUuid(), player);
                list.remove(player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            for (BlockPos pos : placed) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState());
            }
            map.setPlayArea(previousPlayArea);
            clock.setTime(previousTime);
            game.readFromNbt(previousGame, world.getRegistryManager());
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerManager#players is not reachable", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> online(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerManager#playerMap is not reachable", e);
        }
    }
}
