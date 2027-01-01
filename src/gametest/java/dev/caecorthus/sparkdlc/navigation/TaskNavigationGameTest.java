package dev.caecorthus.sparkdlc.navigation;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTaskKind;
import dev.caecorthus.sparkdlc.moodtask.ExtraMoodTasks;
import dev.caecorthus.sparkdlc.role.civilian.undercover.RemovedDoorsWorldComponent;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.NavBlocks;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.nav.TrainNavGrid;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.block_entity.DoorBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

/**
 * Regression tests for task navigation (PR #37 and its review fixes), run against the engine itself —
 * {@link NavigationWorld}, its {@link NavigationWorld.Query}, {@link NavigationSearch} and
 * {@link NavigationDoorAccess} — because the toggle packet needs a client that registered the snapshot channel, which a
 * fake player is not. Every test builds its own small structure inside its 8 × 8 × 8 test space and finishes within
 * the tick it starts in, so the round it opens never overlaps another test.
 * 任务导航（PR #37 及其审查修复）的回归测试，直接针对引擎本身——NavigationWorld、它的 Query、NavigationSearch 与
 * NavigationDoorAccess——因为开关数据包需要注册了快照通道的客户端，而假玩家不是。每个测试都在自己 8 × 8 × 8 的测试空间内
 * 搭建小结构，并在开始的那一刻内结束，因此它开启的对局绝不会与其他测试重叠。
 */
public final class TaskNavigationGameTest implements FabricGameTest {
    private static final int QUIET = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static final String CABIN_KEY = "Cabin 7";

    /**
     * Rule 1: a door counts by its lock and the player's own keys, never by its live state. A key-locked Wathe room door
     * answers IMPASSABLE for a keyless player and FREE for the key holder alike whether it is closed, open, jammed or
     * blasted, on both halves.
     * 规则 1：门按它的锁与玩家自己的钥匙判定，绝不看它的实时状态。上锁的 Wathe 房门无论关着、开着、被卡住还是被炸开，
     * 对没有钥匙的玩家上下两半都回答 IMPASSABLE，对持钥匙者都回答 FREE。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void doorAccessReadsTheLockNotTheLiveDoorState(TestContext test) {
        try (Round round = new Round(test)) {
            BlockPos lower = test.getAbsolutePos(new BlockPos(3, 1, 3));
            placeRoomDoor(round.world, lower, CABIN_KEY);
            ServerPlayerEntity keyless = round.join(WatheRoles.CIVILIAN, "keyless", new Vec3d(1.5, 1, 3.5));
            ServerPlayerEntity holder = round.join(WatheRoles.CIVILIAN, "holder", new Vec3d(5.5, 1, 3.5));
            holder.getInventory().insertStack(roomKey(CABIN_KEY));

            for (DoorState state : DoorState.values()) {
                setDoorState(round.world, lower, state);
                for (BlockPos leaf : List.of(lower, lower.up())) {
                    String where = state + " door, " + (leaf.equals(lower) ? "lower" : "upper") + " half";
                    expect(test, NavigationDoorAccess.Passage.IMPASSABLE,
                            NavigationDoorAccess.passage(keyless, round.world, leaf),
                            "keyless passage through the " + where);
                    test.assertFalse(NavigationDoorAccess.canPass(keyless, round.world, leaf),
                            "a keyless player cannot pass the " + where);
                    expect(test, NavigationDoorAccess.Passage.FREE,
                            NavigationDoorAccess.passage(holder, round.world, leaf),
                            "key holder's passage through the " + where);
                }
            }
            setDoorState(round.world, lower, DoorState.CLOSED);
        }
        test.complete();
    }

    /**
     * Rule 2: a door the Undercover's tomahawk took ({@link RemovedDoorsWorldComponent}) keeps its lock. The air left
     * behind is still a door to the access rules and answers exactly as the door did. Plain air is no door.
     * 规则 2：卧底战术斧拆掉的门（RemovedDoorsWorldComponent）保留它的锁。留下的空气对门权限规则而言仍是门，回答与门在时
     * 完全相同。普通空气不是门。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void doorTakenByTheTomahawkKeepsItsLock(TestContext test) {
        try (Round round = new Round(test)) {
            ServerWorld world = round.world;
            BlockPos lower = test.getAbsolutePos(new BlockPos(3, 1, 3));
            BlockPos upper = lower.up();
            placeRoomDoor(world, lower, CABIN_KEY);
            ServerPlayerEntity keyless = round.join(WatheRoles.CIVILIAN, "keyless", new Vec3d(1.5, 1, 3.5));
            ServerPlayerEntity holder = round.join(WatheRoles.CIVILIAN, "holder", new Vec3d(5.5, 1, 3.5));
            holder.getInventory().insertStack(roomKey(CABIN_KEY));
            NavigationDoorAccess.Passage keylessBefore = NavigationDoorAccess.passage(keyless, world, lower);
            NavigationDoorAccess.Passage holderBefore = NavigationDoorAccess.passage(holder, world, lower);
            long doorwayBefore = NavigationDoorAccess.doorwayId(world, lower, world.getBlockState(lower));
            expect(test, NavigationDoorAccess.Passage.IMPASSABLE, keylessBefore,
                    "precondition: keyless passage through the locked door");
            expect(test, NavigationDoorAccess.Passage.FREE, holderBefore,
                    "precondition: key holder's passage through the locked door");

            RemovedDoorsWorldComponent removed = RemovedDoorsWorldComponent.KEY.get(world);
            List<RemovedDoorsWorldComponent.RemovedBlock> earlier = removed.takeAll();
            try {
                chopDoor(world, lower);
                test.assertTrue(world.getBlockState(lower).isAir() && world.getBlockState(upper).isAir(),
                        "precondition: the chopped door left air behind");
                for (BlockPos leaf : List.of(lower, upper)) {
                    String where = leaf.equals(lower) ? "lower" : "upper";
                    test.assertTrue(NavigationDoorAccess.isDoorAt(world, leaf, world.getBlockState(leaf)),
                            "the air where the " + where + " half stood is still a door to the access rules");
                    expect(test, keylessBefore, NavigationDoorAccess.passage(keyless, world, leaf),
                            "keyless passage where the " + where + " half stood (as for the door)");
                    expect(test, holderBefore, NavigationDoorAccess.passage(holder, world, leaf),
                            "key holder's passage where the " + where + " half stood (as for the door)");
                    expect(test, doorwayBefore, NavigationDoorAccess.doorwayId(world, leaf,
                            world.getBlockState(leaf)), "doorway of the chopped " + where + " half");
                }
                BlockPos plainAir = lower.south();
                test.assertFalse(NavigationDoorAccess.isDoorAt(world, plainAir, world.getBlockState(plainAir)),
                        "air where no door was taken is no door");
                expect(test, NavigationDoorAccess.Passage.FREE,
                        NavigationDoorAccess.passage(keyless, world, plainAir), "passage through plain air");
            } finally {
                removed.takeAll();
                removed.add(earlier);
            }
        }
        test.complete();
    }

    /**
     * Rule 3: bed occupancy is live state seen only within {@link NavigationWorld#OBSERVATION_RADIUS} of the player's
     * eye. Farther away an occupied bed stays a valid SLEEP target; within the radius it is not; once seen taken, the
     * player's own sighting keeps it invalid after walking away, is never shared with another player, and is
     * forgotten when the player sees the bed free again.
     * 规则 3：床的占用是只有在玩家眼睛 OBSERVATION_RADIUS 以内才看得到的实时状态。更远处被占的床仍是有效的睡觉目标；半径
     * 以内则不是；一旦亲眼看到床被占，走开后这名玩家自己的目击仍让它无效，且绝不与其他玩家共享；玩家再次看到床空出来时
     * 遗忘该目击。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bedOccupancyCountsOnlyWithinSight(TestContext test) {
        try (Round round = new Round(test)) {
            ServerWorld world = round.world;
            floor(test);
            BlockPos foot = test.getAbsolutePos(new BlockPos(3, 1, 3));
            BlockPos head = placeBed(world, foot, Direction.EAST);
            NavigationWorld nav = prepared(test, new Box(Vec3d.of(test.getAbsolutePos(new BlockPos(0, 1, 0))),
                    Vec3d.of(test.getAbsolutePos(new BlockPos(8, 3, 8)))));
            Vec3d standing = test.getAbsolute(new Vec3d(2.5, 1, 3.5));
            NavigationWorld.Goal goal = new NavigationWorld.Goal(PlayerMoodComponent.Task.SLEEP, head, standing);
            ServerPlayerEntity sleeper = round.join(WatheRoles.CIVILIAN, "sleeper", standing);
            ServerPlayerEntity stranger = round.join(WatheRoles.CIVILIAN, "stranger", standing);
            needsSleep(sleeper);
            needsSleep(stranger);

            above(sleeper, head, 8.4);
            above(stranger, head, 8.4);
            test.assertFalse(NavigationWorld.observes(sleeper, head) || NavigationWorld.observes(sleeper, foot),
                    "precondition: an eye 8.4 blocks above the bed does not see it");
            test.assertTrue(nav.valid(sleeper, goal), "precondition: a free bed is a valid SLEEP target");

            setOccupied(world, head, true);
            test.assertTrue(nav.valid(sleeper, goal),
                    "an occupied bed beyond the observation radius is still a valid SLEEP target");

            above(sleeper, head, 7.6);
            test.assertTrue(NavigationWorld.observes(sleeper, head),
                    "precondition: an eye 7.6 blocks above the bed sees it");
            test.assertFalse(nav.valid(sleeper, goal), "an occupied bed within the observation radius is not valid");

            above(sleeper, head, 8.4);
            test.assertFalse(nav.valid(sleeper, goal),
                    "after seeing the bed taken and walking away, the player's own sighting keeps it invalid");
            test.assertTrue(nav.valid(stranger, goal),
                    "another player who never saw the bed taken still finds it valid: sightings are not shared");

            setOccupied(world, head, false);
            test.assertFalse(nav.valid(sleeper, goal),
                    "a bed freed out of sight stays invalid for the player who saw it taken");

            sleeper.refreshPositionAndAngles(standing.x, standing.y, standing.z, 0, 0);
            test.assertTrue(nav.valid(sleeper, goal), "seeing the bed free up close makes it valid again");
            above(sleeper, head, 8.4);
            test.assertTrue(nav.valid(sleeper, goal), "seeing the bed free forgets the earlier sighting");
        }
        test.complete();
    }

    /**
     * Rule 4: only events near the navigation area touch the cache. {@link NavigationWorld#affects} and
     * {@link NavigationWorld#affectsChunk} are true just inside the area grown by 2 blocks in x / z and 3 in y and false
     * one block beyond; an invalidation outside changes neither the revision nor readiness, one inside the margin does.
     * 规则 4：只有导航区附近的事件才会触及缓存。affects 与 affectsChunk 在横向扩大 2 格、纵向扩大 3 格的区域边缘内侧为 true，
     * 再外一格为 false；区外的失效既不改版本也不改就绪状态，边缘内的失效才会。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void eventsOutsideTheAreaLeaveTheCacheAlone(TestContext test) {
        BlockPos min = test.getAbsolutePos(new BlockPos(0, 1, 0));
        BlockPos max = test.getAbsolutePos(new BlockPos(7, 3, 7));
        int minX = Math.min(min.getX(), max.getX());
        int maxX = Math.max(min.getX(), max.getX());
        int minZ = Math.min(min.getZ(), max.getZ());
        int maxZ = Math.max(min.getZ(), max.getZ());
        int minY = min.getY();
        int maxY = max.getY();
        NavigationWorld nav = prepared(test, new Box(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1));
        int midX = (minX + maxX) / 2;
        int midY = (minY + maxY) / 2;
        int midZ = (minZ + maxZ) / 2;

        test.assertTrue(nav.affects(new BlockPos(minX - 2, midY, midZ)), "affects: 2 blocks west of the area");
        test.assertFalse(nav.affects(new BlockPos(minX - 3, midY, midZ)), "affects: 3 blocks west of the area");
        test.assertTrue(nav.affects(new BlockPos(maxX + 2, midY, midZ)), "affects: 2 blocks east of the area");
        test.assertFalse(nav.affects(new BlockPos(maxX + 3, midY, midZ)), "affects: 3 blocks east of the area");
        test.assertTrue(nav.affects(new BlockPos(midX, midY, minZ - 2)), "affects: 2 blocks north of the area");
        test.assertFalse(nav.affects(new BlockPos(midX, midY, minZ - 3)), "affects: 3 blocks north of the area");
        test.assertTrue(nav.affects(new BlockPos(midX, midY, maxZ + 2)), "affects: 2 blocks south of the area");
        test.assertFalse(nav.affects(new BlockPos(midX, midY, maxZ + 3)), "affects: 3 blocks south of the area");
        test.assertTrue(nav.affects(new BlockPos(midX, minY - 3, midZ)), "affects: 3 blocks below the area");
        test.assertFalse(nav.affects(new BlockPos(midX, minY - 4, midZ)), "affects: 4 blocks below the area");
        test.assertTrue(nav.affects(new BlockPos(midX, maxY + 3, midZ)), "affects: 3 blocks above the area");
        test.assertFalse(nav.affects(new BlockPos(midX, maxY + 4, midZ)), "affects: 4 blocks above the area");

        int westChunk = ChunkSectionPos.getSectionCoord(minX - 2);
        int eastChunk = ChunkSectionPos.getSectionCoord(maxX + 2);
        int northChunk = ChunkSectionPos.getSectionCoord(minZ - 2);
        int southChunk = ChunkSectionPos.getSectionCoord(maxZ + 2);
        int midChunkX = ChunkSectionPos.getSectionCoord(midX);
        int midChunkZ = ChunkSectionPos.getSectionCoord(midZ);
        test.assertTrue(nav.affectsChunk(new ChunkPos(westChunk, midChunkZ)), "affectsChunk: chunk of the west margin");
        test.assertFalse(nav.affectsChunk(new ChunkPos(westChunk - 1, midChunkZ)), "affectsChunk: chunk west of it");
        test.assertTrue(nav.affectsChunk(new ChunkPos(eastChunk, midChunkZ)), "affectsChunk: chunk of the east margin");
        test.assertFalse(nav.affectsChunk(new ChunkPos(eastChunk + 1, midChunkZ)), "affectsChunk: chunk east of it");
        test.assertTrue(nav.affectsChunk(new ChunkPos(midChunkX, northChunk)), "affectsChunk: chunk of the north margin");
        test.assertFalse(nav.affectsChunk(new ChunkPos(midChunkX, northChunk - 1)), "affectsChunk: chunk north of it");
        test.assertTrue(nav.affectsChunk(new ChunkPos(midChunkX, southChunk)), "affectsChunk: chunk of the south margin");
        test.assertFalse(nav.affectsChunk(new ChunkPos(midChunkX, southChunk + 1)), "affectsChunk: chunk south of it");

        int revision = nav.revision();
        nav.invalidate(new BlockPos(maxX + 3, midY, midZ));
        nav.invalidate(new BlockPos(midX, maxY + 4, midZ));
        nav.invalidate(new BlockPos(maxX + 40, midY, maxZ + 40));
        nav.invalidateChunk(new ChunkPos(eastChunk + 1, midChunkZ));
        nav.invalidateChunk(new ChunkPos(eastChunk + 5, southChunk + 5));
        expect(test, revision, nav.revision(), "cache revision after block and chunk events outside the area");
        test.assertTrue(nav.ready(), "the cache stays ready after events outside the area");

        nav.invalidate(new BlockPos(minX - 2, midY, midZ));
        test.assertTrue(nav.revision() != revision, "a block change inside the margin bumps the cache revision");
        test.assertFalse(nav.ready(), "a block change inside the margin queues a rescan");
        drain(test, nav);
        test.complete();
    }

    /**
     * Rule 5: the search finds a route to a reachable bed down a small corridor; once the corridor's only way passes a
     * key-locked room door, the bed is unreachable for a keyless player and reachable, through that door, for one
     * holding its key.
     * 规则 5：搜索能沿一条小走廊找到通往可达床铺的路线；一旦走廊唯一的通路要经过一扇上锁房门，没有钥匙的玩家就到不了那张床，
     * 持有其钥匙的玩家则能穿过这扇门到达。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void routeReachesTheBedOnlyThroughDoorsThePlayerCanOpen(TestContext test) {
        try (Round round = new Round(test)) {
            ServerWorld world = round.world;
            corridor(test);
            BlockPos head = placeBed(world, test.getAbsolutePos(new BlockPos(6, 1, 3)), Direction.EAST);
            NavigationWorld nav = prepared(test, new Box(Vec3d.of(test.getAbsolutePos(new BlockPos(0, 1, 0))),
                    Vec3d.of(test.getAbsolutePos(new BlockPos(8, 3, 8)))));
            Vec3d start = test.getAbsolute(new Vec3d(1.5, 1, 3.5));
            ServerPlayerEntity keyless = round.join(WatheRoles.CIVILIAN, "keyless", start);
            ServerPlayerEntity holder = round.join(WatheRoles.CIVILIAN, "holder", start);
            holder.getInventory().insertStack(roomKey(CABIN_KEY));

            Route open = route(test, nav, keyless);
            expect(test, NavigationSearch.State.FOUND, open.search.state(),
                    "search state for a keyless player down a corridor with no door");
            expect(test, head, open.query.goal().point(), "goal of the open corridor");
            expect(test, PlayerMoodComponent.Task.SLEEP, open.query.goal().task(), "task of the open corridor");

            BlockPos door = test.getAbsolutePos(new BlockPos(2, 1, 3));
            placeRoomDoor(world, door, CABIN_KEY);
            nav.invalidate(door);
            nav.invalidate(door.up());
            drain(test, nav);

            Route locked = route(test, nav, keyless);
            expect(test, NavigationSearch.State.UNREACHABLE, locked.search.state(),
                    "search state for a keyless player whose only way passes a key-locked door");

            Route keyed = route(test, nav, holder);
            expect(test, NavigationSearch.State.FOUND, keyed.search.state(),
                    "search state for the key holder behind the same door");
            expect(test, head, keyed.query.goal().point(), "goal of the key holder");
            boolean throughDoor = false;
            List<Long> path = keyed.search.path();
            for (int i = 1; i < path.size(); i++) {
                throughDoor |= keyed.query.doorways(path.get(i - 1), path.get(i)).contains(door);
            }
            test.assertTrue(throughDoor, "the key holder's route passes the locked door");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void interactionReachRejectsInvalidRays(TestContext test) {
        Vec3d target = new Vec3d(11185.5, 1.5, -101.5);
        test.assertTrue(NavigationRay.inReach(target.add(4, 0, 0), target),
                "the four-block reach boundary is inclusive");
        test.assertFalse(NavigationRay.inReach(target.add(4, 0, 0.01), target),
                "a diagonal just beyond reach is rejected");
        for (double invalid : new double[]{Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY}) {
            Vec3d eye = new Vec3d(target.x - 1, invalid, target.z + 1);
            test.assertFalse(NavigationRay.inReach(eye, target),
                    "an invalid eye height must never reach vanilla ray traversal: " + invalid);
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void queuedGoalLosesItsFloorBetweenTicks(TestContext test) {
        try (Round round = new Round(test)) {
            floor(test);
            // Keep X constant: even a regression passing NaN to vanilla cannot leave an X step pending forever.
            // 固定 X，即使回归时 NaN 传给原版射线，也不会留下永远无法推进的 X 步。
            BlockPos start = test.getAbsolutePos(new BlockPos(3, 1, 1));
            placeBed(round.world, start.south(5), Direction.NORTH);
            NavigationWorld nav = prepared(test, new Box(Vec3d.of(start), Vec3d.of(start.add(1, 2, 6))));
            ServerPlayerEntity player = round.join(WatheRoles.CIVILIAN, "walker", Vec3d.ofBottomCenter(start));
            Route found = route(test, nav, player);
            List<Long> path = found.search.path();
            expect(test, 2, path.size(), "the first step puts the bed in reach");
            NavigationWorld.Query query = nav.query(player, EnumSet.of(PlayerMoodComponent.Task.SLEEP), null);
            NavigationSearch search = new NavigationSearch(query, query.start());
            expect(test, NavigationSearch.State.SEARCHING, search.advance(1), "the only step is queued");

            BlockPos support = start.south().down();
            round.world.setBlockState(support, Blocks.AIR.getDefaultState(), QUIET);
            nav.invalidate(support);
            drain(test, nav);
            test.assertTrue(found.query.position(path.getLast()) == null, "the queued cell lost its floor");
            expect(test, NavigationSearch.State.WAITING_FOR_TERRAIN, search.advance(2), "lost floor before goal check");
            test.assertFalse(found.query.isGoal(path.getLast()), "a cached goal also needs its floor");
            test.assertTrue(found.query.segment(path.getFirst(), path.getLast()).isEmpty(),
                    "lost floor before sampling must reject the edge, not emit a non-finite route");

            round.world.setBlockState(support, Blocks.STONE.getDefaultState(), QUIET);
            nav.invalidate(support);
            drain(test, nav);
            expect(test, NavigationSearch.State.FOUND, route(test, nav, player).search.state(),
                    "a fresh search can use the restored floor");
        }
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void interactionRayRejectsUnknownTerrainAndInvalidEyes(TestContext test) {
        try (Round round = new Round(test)) {
            Vec3d eye = new Vec3d(15.5, round.world.getTopY() - 2.5, 14.5);
            BlockPos target = BlockPos.ofFloored(eye).add(2, -1, 2);
            ServerPlayerEntity player = round.join(WatheRoles.CIVILIAN, "walker", test.getAbsolute(new Vec3d(3.5, 1, 3.5)));
            // Both endpoints have air; only the intervening chunk (1, 0) is unavailable.
            // 两端都有空气，只有中间经过的区块 (1, 0) 缺失。
            var air = round.world.getWorldChunk(player.getBlockPos());
            NavigationRay diagonal = new NavigationRay(round.world, pos ->
                    pos.getX() >= 16 && pos.getZ() < 16 ? null : air);
            expect(test, NavigationRay.Result.MISSING, diagonal.cast(player, eye, target, List.of(target)),
                    "loaded endpoints cannot prove a clear diagonal");
            NavigationRay invalid = new NavigationRay(round.world, pos -> {
                throw new AssertionError("an invalid ray must not read even its first block");
            });
            expect(test, NavigationRay.Result.BLOCKED,
                    invalid.cast(player, new Vec3d(eye.x, Double.NaN, eye.z), target, List.of(target)),
                    "non-finite eye height");
        }
        test.complete();
    }

    /**
     * Rule 6: generalising the grid for player bodies kept the Partygoer's own: {@link TrainNavGrid#PARTYGOER_BODY}
     * is (HALF_WIDTH, HEIGHT, STEP) and the original seven-argument constructor builds its grid with that body.
     * 规则 6：把网格推广到玩家体型时保留了派对客自己的体型：PARTYGOER_BODY 为 (HALF_WIDTH, HEIGHT, STEP)，原有的七参数构造器
     * 以该体型构建网格。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void partyAnimalGridKeepsItsBody(TestContext test) {
        expect(test, new TrainNavGrid.Body(TrainNavGrid.HALF_WIDTH, TrainNavGrid.HEIGHT, TrainNavGrid.STEP),
                TrainNavGrid.PARTYGOER_BODY, "the Partygoer's body");
        NavBlocks air = new NavBlocks() {
            @Override
            public double[][] boxes(int x, int y, int z) {
                return new double[0][];
            }

            @Override
            public int flags(int x, int y, int z) {
                return 0;
            }
        };
        TrainNavGrid grid = new TrainNavGrid(air, 0, 0, 0, 3, 3, 3);
        expect(test, TrainNavGrid.PARTYGOER_BODY.halfWidth(), grid.bodyHalfWidth(),
                "half-width of the seven-argument grid");
        expect(test, TrainNavGrid.PARTYGOER_BODY.height(), grid.bodyHeight(), "height of the seven-argument grid");
        // The step has no getter; read the grid's own field (no production hook). / 台阶高度没有 getter；读取网格自身字段（不加生产钩子）。
        double step;
        try {
            var field = TrainNavGrid.class.getDeclaredField("step");
            field.setAccessible(true);
            step = field.getDouble(grid);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("TrainNavGrid#step is gone", failure);
        }
        expect(test, TrainNavGrid.PARTYGOER_BODY.step(), step, "step of the seven-argument grid");
        test.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void standingTasksLeadOntoTheRequiredBlock(TestContext test) {
        try (Round round = new Round(test)) {
            floor(test);
            BlockPos exercise = test.getAbsolutePos(new BlockPos(6, 1, 2));
            BlockPos bath = test.getAbsolutePos(new BlockPos(6, 1, 5));
            round.world.setBlockState(exercise.down(), Blocks.BLACK_CONCRETE.getDefaultState(), QUIET);
            round.world.setBlockState(bath, Blocks.WATER.getDefaultState(), QUIET);
            NavigationWorld nav = prepared(test, new Box(Vec3d.of(test.getAbsolutePos(new BlockPos(0, 1, 0))),
                    Vec3d.of(test.getAbsolutePos(new BlockPos(8, 3, 8)))));
            ServerPlayerEntity player = round.join(WatheRoles.CIVILIAN, "walker", test.getAbsolute(new Vec3d(1.5, 1, 3.5)));
            for (ExtraMoodTaskKind kind : List.of(ExtraMoodTaskKind.EXERCISE, ExtraMoodTaskKind.BATHE)) {
                PlayerMoodComponent.Task task = ExtraMoodTasks.task(kind);
                PlayerMoodComponent.KEY.get(player).tasks.put(task, ExtraMoodTasks.create(task));
                test.assertTrue(NavigationWorld.tasks(player).contains(task), kind + " missing from navigation");
                Route route = route(test, nav, player, task);
                expect(test, NavigationSearch.State.FOUND, route.search.state(), kind + " route");
                NavigationWorld.Goal goal = route.query.goal();
                expect(test, kind == ExtraMoodTaskKind.EXERCISE ? exercise : bath, BlockPos.ofFloored(goal.standing()),
                        kind + " must be reached, not just within clicking distance");
                test.assertTrue(nav.valid(player, goal) && !nav.arrived(player, goal), kind + " marker before arrival");
            }
            round.world.setBlockState(bath, Blocks.AIR.getDefaultState(), QUIET);
            round.world.setBlockState(bath.up(3), WatheBlocks.GOLD_SPRINKLER.getDefaultState(), QUIET);
            Route shower = route(test, nav, player, ExtraMoodTasks.task(ExtraMoodTaskKind.BATHE));
            expect(test, NavigationSearch.State.FOUND, shower.search.state(), "sprinkler route without water");
            expect(test, bath, shower.query.goal().point(), "stand directly under the sprinkler");
        }
        test.complete();
    }

    /** Fake players have no client channel; drive the session before packet delivery. / 假玩家没有客户端通道，在发包前驱动会话。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void unrelatedBlockChangesDoNotStarveNavigation(TestContext test) throws ReflectiveOperationException {
        try (Round round = new Round(test)) {
            floor(test);
            BlockPos bed = placeBed(round.world, test.getAbsolutePos(new BlockPos(6, 1, 3)), Direction.EAST);
            BlockPos tray = test.getAbsolutePos(new BlockPos(4, 1, 1));
            round.world.setBlockState(tray, WatheBlocks.DRINK_TRAY.getDefaultState(), QUIET);
            ((BeveragePlateBlockEntity) round.world.getBlockEntity(tray)).addItem(WatheItems.MOJITO.getDefaultStack());
            BlockPos other = test.getAbsolutePos(new BlockPos(0, 1, 7));
            ServerPlayerEntity player = round.join(WatheRoles.CIVILIAN, "walker", test.getAbsolute(new Vec3d(1.5, 1, 3.5)));
            needsSleep(player);
            PlayerMoodComponent.KEY.get(player).tasks.put(PlayerMoodComponent.Task.DRINK, new PlayerMoodComponent.DrinkTask());
            MapVariablesWorldComponent map = MapVariablesWorldComponent.KEY.get(round.world);
            Box previous = map.getPlayArea();
            Class<TaskNavigationService> service = TaskNavigationService.class;
            var joined = service.getDeclaredMethod("joined", ServerPlayerEntity.class);
            var sessions = service.getDeclaredField("SESSIONS");
            var tick = service.getDeclaredMethod("tick", net.minecraft.server.MinecraftServer.class);
            var remove = service.getDeclaredMethod("removePlayer", UUID.class);
            var reset = service.getDeclaredMethod("resetWorld", ServerWorld.class);
            for (var member : List.of(joined, sessions, tick, remove, reset)) {
                member.setAccessible(true);
            }
            try {
                map.setPlayArea(new Box(Vec3d.of(test.getAbsolutePos(new BlockPos(0, 1, 0))),
                        Vec3d.of(test.getAbsolutePos(new BlockPos(8, 3, 8)))));
                joined.invoke(null, player);
                Object session = ((java.util.Map<?, ?>) sessions.get(null)).get(player.getUuid());
                var control = session.getClass().getDeclaredField("control");
                control.setAccessible(true);
                ((NavigationControl) control.get(session)).request(true);
                var targets = service.getDeclaredMethod("snapshotTargets", session.getClass());
                targets.setAccessible(true);
                var refresh = service.getDeclaredMethod("refresh", session.getClass());
                refresh.setAccessible(true);
                for (int i = 0; i < 20; i++) {
                    round.world.setBlockState(other, (i % 2 == 0 ? Blocks.STONE : Blocks.AIR).getDefaultState(), QUIET);
                    // The server clock stays fixed inside a GameTest tick. / 同一测试刻内服务端时钟不走。
                    if (i % 5 == 0) {
                        refresh.invoke(null, session);
                    }
                    tick.invoke(null, round.world.getServer());
                }
                test.assertTrue(TaskNavigationService.isEnabled(player), "navigation must be available");
                List<?> markers = (List<?>) targets.invoke(null, session);
                List<BlockPos> points = markers.stream().map(marker -> ((TaskNavigationPackets.Target) marker).goal()).toList();
                test.assertTrue(points.contains(bed) && points.contains(tray),
                        "expected both bed and drink markers during unrelated updates, got " + points);
            } finally {
                remove.invoke(null, player.getUuid());
                reset.invoke(null, round.world);
                map.setPlayArea(previous);
            }
        }
        test.complete();
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Expected value first. {@code TestContext#assertEquals} takes the actual value first and reports
     * "Expected name to be (second), but was (first)", so this keeps the failure messages the right way round.
     * 期望值在前。TestContext#assertEquals 的第一个参数是实际值，报告为 "Expected name to be (第二个), but was (第一个)"，
     * 这个包装让失败信息的方向正确。
     */
    private static <T> void expect(TestContext test, T expected, T actual, String name) {
        test.assertEquals(actual, expected, name);
    }

    private enum DoorState { CLOSED, OPEN, JAMMED, BLASTED }

    private record Route(NavigationWorld.Query query, NavigationSearch search) {
    }

    /** A Wathe room door, lower half at {@code lower}, facing east, locked to {@code keyName}. / 下半位于 lower、朝东、锁给 keyName 的 Wathe 房门。 */
    private static void placeRoomDoor(ServerWorld world, BlockPos lower, String keyName) {
        BlockState state = WatheBlocks.SMALL_WOOD_DOOR.getDefaultState().with(SmallDoorBlock.FACING, Direction.EAST);
        world.setBlockState(lower, state.with(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER), QUIET);
        world.setBlockState(lower.up(), state.with(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER), QUIET);
        door(world, lower).setKeyName(keyName);
    }

    private static DoorBlockEntity door(ServerWorld world, BlockPos lower) {
        if (world.getBlockEntity(lower) instanceof DoorBlockEntity door) {
            return door;
        }
        throw new IllegalStateException("no door entity at " + lower);
    }

    /**
     * Puts the door in one live state through its own fields and block states, without firing the door events a real
     * jam or blast would send to other features. / 通过门自身的字段与方块状态设置一种实时状态，不触发真实卡门或炸门会发给
     * 其他功能的门事件。
     */
    private static void setDoorState(ServerWorld world, BlockPos lower, DoorState state) {
        DoorBlockEntity door = door(world, lower);
        boolean open = state == DoorState.OPEN || state == DoorState.BLASTED;
        door.setOpen(open);
        door.setCloseCountdown(open ? GameConstants.DOOR_AUTOCLOSE_TIME : 0);
        door.setJammed(state == DoorState.JAMMED ? GameConstants.JAMMED_DOOR_TIME : 0);
        door.setBlasted(state == DoorState.BLASTED);
        for (BlockPos half : List.of(lower, lower.up())) {
            world.setBlockState(half, world.getBlockState(half).with(SmallDoorBlock.OPEN, open), QUIET);
        }
    }

    /**
     * Takes both halves out the way the tomahawk does: record state and block entity first, then leave air.
     * 按战术斧的方式拿走上下两半：先记录方块状态与方块实体，再留下空气。
     */
    private static void chopDoor(ServerWorld world, BlockPos lower) {
        List<RemovedDoorsWorldComponent.RemovedBlock> taken = new ArrayList<>();
        for (BlockPos half : List.of(lower, lower.up())) {
            BlockEntity entity = world.getBlockEntity(half);
            NbtCompound nbt = entity == null ? null : entity.createNbtWithIdentifyingData(world.getRegistryManager());
            taken.add(new RemovedDoorsWorldComponent.RemovedBlock(half.toImmutable(), world.getBlockState(half), nbt));
        }
        RemovedDoorsWorldComponent.KEY.get(world).add(taken);
        for (RemovedDoorsWorldComponent.RemovedBlock block : taken) {
            world.setBlockState(block.pos(), Blocks.AIR.getDefaultState(), QUIET | Block.SKIP_DROPS);
        }
    }

    private static ItemStack roomKey(String keyName) {
        ItemStack key = WatheItems.KEY.getDefaultStack();
        key.set(DataComponentTypes.LORE, new LoreComponent(List.of(Text.literal(keyName))));
        return key;
    }

    /** A bed with its foot at {@code foot}, the head one block toward {@code facing}; returns the head. / 床脚在 foot、床头朝 facing 一格的床；返回床头。 */
    private static BlockPos placeBed(ServerWorld world, BlockPos foot, Direction facing) {
        BlockState bed = Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, facing);
        BlockPos head = foot.offset(facing);
        world.setBlockState(foot, bed.with(BedBlock.PART, BedPart.FOOT), QUIET);
        world.setBlockState(head, bed.with(BedBlock.PART, BedPart.HEAD), QUIET);
        return head;
    }

    private static void setOccupied(ServerWorld world, BlockPos head, boolean occupied) {
        Direction facing = world.getBlockState(head).get(BedBlock.FACING);
        for (BlockPos half : List.of(head, head.offset(facing.getOpposite()))) {
            world.setBlockState(half, world.getBlockState(half).with(BedBlock.OCCUPIED, occupied), QUIET);
        }
    }

    /** Stone floor under the whole test space at relative y 0. / 整个测试空间相对 y 0 处的石质地面。 */
    private static void floor(TestContext test) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                test.getWorld().setBlockState(test.getAbsolutePos(new BlockPos(x, 0, z)),
                        Blocks.STONE.getDefaultState(), QUIET);
            }
        }
    }

    /**
     * Floor plus two rows of solid wall everywhere except a one-wide corridor at relative z 3 from x 1 to x 7: its only
     * exit is the corridor itself. / 地面加两排实心墙，只留相对 z 3、x 1 到 x 7 的一格宽走廊：它唯一的通路就是走廊本身。
     */
    private static void corridor(TestContext test) {
        floor(test);
        for (int x = 0; x < 8; x++) {
            for (int y = 1; y <= 2; y++) {
                for (int z = 0; z < 8; z++) {
                    boolean open = z == 3 && x >= 1;
                    test.getWorld().setBlockState(test.getAbsolutePos(new BlockPos(x, y, z)),
                            (open ? Blocks.AIR : Blocks.STONE).getDefaultState(), QUIET);
                }
            }
        }
    }

    private static NavigationWorld prepared(TestContext test, Box area) {
        NavigationWorld nav = new NavigationWorld(test.getWorld(), area);
        drain(test, nav);
        return nav;
    }

    /** Runs the bounded indexing batches until the cache is ready. / 运行有界的索引批次直到缓存就绪。 */
    private static void drain(TestContext test, NavigationWorld nav) {
        for (int batch = 0; batch < 64; batch++) {
            if (nav.prepare()) {
                return;
            }
        }
        test.assertTrue(nav.ready(), "the navigation cache finishes indexing the test area");
    }

    /**
     * One nearest-SLEEP search for the player, advanced in bounded steps the way the scheduler does, until it ends.
     * 为玩家做一次最近睡觉目标搜索，像调度器那样按有界步数推进，直到结束。
     */
    private static Route route(TestContext test, NavigationWorld nav, ServerPlayerEntity player) {
        return route(test, nav, player, PlayerMoodComponent.Task.SLEEP);
    }

    private static Route route(TestContext test, NavigationWorld nav, ServerPlayerEntity player,
                               PlayerMoodComponent.Task task) {
        NavigationWorld.Query query = nav.query(player, EnumSet.of(task), null);
        test.assertTrue(query.start() != Long.MIN_VALUE, "the player stands on a legal start cell");
        NavigationSearch search = new NavigationSearch(query, query.start());
        for (int step = 0; step < 200 && search.state() == NavigationSearch.State.SEARCHING; step++) {
            search.advance(32);
        }
        test.assertFalse(search.state() == NavigationSearch.State.SEARCHING,
                "the corridor search ends within its work budget");
        return new Route(query, search);
    }

    private static void needsSleep(ServerPlayerEntity player) {
        PlayerMoodComponent.KEY.get(player).tasks.put(PlayerMoodComponent.Task.SLEEP,
                new PlayerMoodComponent.SleepTask(200));
    }

    /** Places the player straight above the bed head with the eye {@code eyeDistance} above its centre. / 把玩家放在床头正上方，使眼睛高出床头中心 eyeDistance。 */
    private static void above(ServerPlayerEntity player, BlockPos head, double eyeDistance) {
        Vec3d centre = Vec3d.ofCenter(head);
        player.refreshPositionAndAngles(centre.x, centre.y + eyeDistance - player.getStandingEyeHeight(), centre.z,
                0, 0);
    }

    /**
     * Fake players joined to a running Wathe round for the length of one test tick; everything is put back on close.
     * 在一个测试刻内加入进行中 Wathe 对局的假玩家；关闭时一切复原。
     */
    private static final class Round implements AutoCloseable {
        final TestContext test;
        final ServerWorld world;
        final GameWorldComponent game;
        final NbtCompound saved = new NbtCompound();
        final List<ServerPlayerEntity> players = new ArrayList<>();

        Round(TestContext test) {
            this.test = test;
            this.world = test.getWorld();
            this.game = GameWorldComponent.KEY.get(world);
            game.writeToNbt(saved, world.getRegistryManager());
            game.clearRoleMap();
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity join(Role role, String name, Vec3d feet) {
            var player = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), name + "-" + players.size()));
            player.refreshPositionAndAngles(feet.x, feet.y, feet.z, 0, 0);
            player.changeGameMode(GameMode.SURVIVAL);
            world.onPlayerConnected(player);
            game.addRole(player.getUuid(), role);
            players.add(player);
            return player;
        }

        @Override
        public void close() {
            for (var player : players) {
                PlayerMoodComponent.KEY.get(player).tasks.clear();
                ResetPlayer.EVENT.invoker().onReset(player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            game.clearRoleMap();
            game.readFromNbt(saved, world.getRegistryManager());
        }
    }
}
